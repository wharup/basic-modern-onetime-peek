package com.example.lms.survey.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.assertj.core.groups.Tuple;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import com.example.lms.ServiceTestConfig;
import com.example.lms.classes.common.EnrollmentErrorCode;
import com.example.lms.classes.common.LearningActivityEvent;
import com.example.lms.classes.service.ClassChecker;
import com.example.lms.classes.service.EnrollmentChecker;
import com.example.lms.common.error.ApiException;
import com.example.lms.common.error.ApiException.FieldViolation;
import com.example.lms.common.error.CommonErrorCode;
import com.example.lms.common.error.ErrorCode;
import com.example.lms.common.file.ExportFile;
import com.example.lms.course.repository.dto.SurveyQuestionType;
import com.example.lms.security.AuthContextLoader;
import com.example.lms.security.CurrentUser;
import com.example.lms.security.Roles;
import com.example.lms.survey.common.SurveyErrorCode;
import com.example.lms.survey.common.SurveyResponsePermissions;
import com.example.lms.survey.repository.SurveyMapper;
import com.example.lms.survey.repository.SurveyResponseMapper;
import com.example.lms.survey.repository.dto.SurveyAnswerCountEntity;
import com.example.lms.survey.repository.dto.SurveyAnswerEntity;
import com.example.lms.survey.repository.dto.SurveyEntity;
import com.example.lms.survey.repository.dto.SurveyQuestionEntity;
import com.example.lms.survey.repository.dto.SurveyResponseEntity;
import com.example.lms.survey.repository.dto.SurveyTextAnswerEntity;
import com.example.lms.survey.service.dto.SurveyAnswerRequest;
import com.example.lms.survey.service.dto.SurveyQuestionSummaryResponse;
import com.example.lms.survey.service.dto.SurveyResponseCreateRequest;
import com.example.lms.survey.service.dto.SurveyResponseCreateResponse;
import com.example.lms.survey.service.dto.SurveySummaryExportRequest;
import com.example.lms.survey.service.dto.SurveySummaryResponse;

import jakarta.validation.ConstraintViolationException;

/**
 * 설문 응답의 제출과 집계를 유스케이스별로 묶어 확인한다. 매퍼와 다른 모듈의 Checker는 목으로 대체하고 접근 판단
 * ({@link SurveyAccessChecker})은 실제 클래스를 사용한다. 권한 확인과 검증도 실제로 동작한다({@link ServiceTestConfig}). 값별 건수와 서술
 * 답변을 세고 고르는 일은 SQL이 하므로 {@code SurveyResponseMapperTest}가 확인한다.
 */
@SpringJUnitConfig({ServiceTestConfig.class, SurveyResponseService.class, SurveyAccessChecker.class})
@RecordApplicationEvents
class SurveyResponseServiceTest {

    private static final UUID CURRENT_USER_ID = UUID.fromString("019b0000-0000-7000-8000-000000000001");

    private static final Set<String> PERMISSIONS = Set.of(SurveyResponsePermissions.READ,
            SurveyResponsePermissions.CREATE, SurveyResponsePermissions.EXPORT);

    @Autowired
    private SurveyResponseService surveyResponseService;

    @MockitoBean
    private SurveyResponseMapper surveyResponseMapper;

    @MockitoBean
    private SurveyMapper surveyMapper;

    @MockitoBean
    private ClassChecker classChecker;

    @MockitoBean
    private EnrollmentChecker enrollmentChecker;

    @BeforeEach
    void 설문_관리자이고_저장은_성공한다() {
        login(Roles.SURVEY_MANAGER);
        when(surveyResponseMapper.insert(any())).thenReturn(1);
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void 설문_ID가_null이면_입력_오류를_반환한다() {
        //1. 설문 ID를 받는 기능에 null을 넘기면 입력 오류를 반환하는지 확인
        SurveyResponseCreateRequest request = new SurveyResponseCreateRequest();
        request.setEnrollmentId(UUID.randomUUID());
        request.setAnswers(List.of(answer(UUID.randomUUID(), 5, null)));
        assertInvalid(() -> surveyResponseService.create(null, request), "create.surveyId");
        assertInvalid(() -> surveyResponseService.getSummary(null), "getSummary.surveyId");
        assertInvalid(() -> surveyResponseService.exportSummary(null, new SurveySummaryExportRequest()),
                "exportSummary.surveyId");
    }

    @Nested
    @DisplayName("설문 응답 제출")
    class Create {

        private final UUID classId = UUID.randomUUID();
        private final UUID enrollmentId = UUID.randomUUID();
        private SurveyEntity survey;
        private SurveyQuestionEntity rating;
        private SurveyQuestionEntity choice;
        private SurveyQuestionEntity text;

        /** 평점, 선택, 서술 문항이 하나씩 있고 응답 기간인 설문이다. */
        @BeforeEach
        void 학습자가_수강_중인_차수에_응답할_수_있는_설문이_있다() {
            login(Roles.LEARNER);
            survey = survey(classId);
            rating = question(survey, SurveyQuestionType.RATING, "만족도", null, 1);
            choice = question(survey, SurveyQuestionType.CHOICE, "좋았던 점", "[\"실습\",\"강의\"]", 2);
            text = question(survey, SurveyQuestionType.TEXT, "의견", null, 3);
            saveQuestions(survey, rating, choice, text);
            enroll(enrollmentId, survey);
        }

        // ---------- 응답을 제출한다 ----------

        @Test
        void 모든_문항에_답하면_응답_한_건과_문항마다_답변_한_건을_저장한다() {
            //1. 세 문항에 모두 답하여 제출
            Instant before = Instant.now();
            SurveyResponseCreateResponse response = surveyResponseService.create(survey.getId(), request());

            //2. 수강 건의 응답으로 저장했는지 확인
            SurveyResponseEntity surveyResponse = insertedResponse();
            assertThat(surveyResponse.getId()).isNotNull();
            assertThat(surveyResponse.getSurveyId()).isEqualTo(survey.getId());
            assertThat(surveyResponse.getEnrollmentId()).isEqualTo(enrollmentId);
            assertThat(surveyResponse.getSubmittedAt()).isBetween(before, Instant.now());

            //3. 문항마다 답변을 저장했는지 확인
            List<SurveyAnswerEntity> answers = insertedAnswers(3);
            assertThat(answers).extracting(SurveyAnswerEntity::getId).doesNotContainNull().doesNotHaveDuplicates();
            assertThat(answers)
                    .extracting(SurveyAnswerEntity::getResponseId, SurveyAnswerEntity::getQuestionId,
                            SurveyAnswerEntity::getRatingValue, SurveyAnswerEntity::getTextValue)
                    .containsExactly(tuple(surveyResponse.getId(), rating.getId(), 5, null),
                            tuple(surveyResponse.getId(), choice.getId(), null, "실습"),
                            tuple(surveyResponse.getId(), text.getId(), null, "좋았습니다"));

            //4. 저장한 응답의 ID와 제출 일시를 반환했는지 확인
            assertThat(response.getSurveyResponseId()).isEqualTo(surveyResponse.getId());
            assertThat(response.getSubmittedAt()).isEqualTo(surveyResponse.getSubmittedAt());
        }

        @Test
        void 유형에_해당하지_않는_값은_저장하지_않는다() {
            //1. 문항마다 평점과 본문을 모두 넣어 제출
            surveyResponseService.create(survey.getId(), request(answer(rating.getId(), 3, "평점의 본문"),
                    answer(choice.getId(), 9, "강의"), answer(text.getId(), 9, "의견")));

            //2. 평점 문항은 평점만, 그 밖의 문항은 본문만 저장했는지 확인
            assertThat(insertedAnswers(3))
                    .extracting(SurveyAnswerEntity::getRatingValue, SurveyAnswerEntity::getTextValue)
                    .containsExactly(tuple(3, null), tuple(null, "강의"), tuple(null, "의견"));
        }

        @Test
        void 답변의_순서가_문항의_순서와_달라도_저장된다() {
            //1. 문항의 역순으로 답하여 제출
            surveyResponseService.create(survey.getId(), request(answer(text.getId(), null, "의견"),
                    answer(choice.getId(), null, "강의"), answer(rating.getId(), 1, null)));

            //2. 답변이 자기 문항에 저장되었는지 확인
            assertThat(insertedAnswers(3))
                    .extracting(SurveyAnswerEntity::getQuestionId, SurveyAnswerEntity::getRatingValue,
                            SurveyAnswerEntity::getTextValue)
                    .containsExactly(tuple(text.getId(), null, "의견"), tuple(choice.getId(), null, "강의"),
                            tuple(rating.getId(), 1, null));
        }

        @Test
        void 필수_설문에_응답하면_수료_판정을_요청한다(ApplicationEvents events) {
            //1. 필수 설문에 응답
            survey.setRequired(true);
            surveyResponseService.create(survey.getId(), request());

            //2. 응답한 수강 건의 수료 판정을 한 번 요청했는지 확인
            assertThat(events.stream(LearningActivityEvent.class)).extracting(LearningActivityEvent::getEnrollmentId)
                    .containsExactly(enrollmentId);
        }

        @Test
        void 필수가_아닌_설문에_응답하면_수료_판정을_요청하지_않는다(ApplicationEvents events) {
            //1. 필수가 아닌 설문에 응답
            surveyResponseService.create(survey.getId(), request());

            //2. 수료 판정을 요청하지 않았는지 확인
            assertThat(events.stream(LearningActivityEvent.class)).isEmpty();
        }

        @Test
        void 다시_수강한_차수의_설문에는_새_수강_건으로_응답할_수_있다() {
            //1. 예전 수강 건으로 이미 응답한 설문과 새 수강 건 준비
            when(surveyResponseMapper.existsBySurveyIdAndEnrollmentId(survey.getId(), enrollmentId)).thenReturn(true);
            UUID newEnrollmentId = UUID.randomUUID();
            enroll(newEnrollmentId, survey);

            //2. 새 수강 건으로 제출하면 저장되는지 확인
            SurveyResponseCreateRequest request = request();
            request.setEnrollmentId(newEnrollmentId);
            surveyResponseService.create(survey.getId(), request);
            assertThat(insertedResponse().getEnrollmentId()).isEqualTo(newEnrollmentId);
        }

        // ---------- 응답할 수 없는 상태이면 오류를 반환한다 ----------

        @Test
        void 응답_기간이_아니면_응답할_수_없다() {
            //1. 응답 시작 전의 설문이면 오류를 반환하는지 확인
            Instant now = Instant.now();
            survey.setOpenAt(now.plusSeconds(3600));
            survey.setCloseAt(now.plusSeconds(7200));
            assertRejected(SurveyErrorCode.SURVEY_NOT_OPEN, "surveyId", survey.getId());

            //2. 응답이 종료된 설문이면 오류를 반환하는지 확인
            survey.setOpenAt(now.minusSeconds(7200));
            survey.setCloseAt(now.minusSeconds(3600));
            assertRejected(SurveyErrorCode.SURVEY_NOT_OPEN, "surveyId", survey.getId());
        }

        @Test
        void 이미_응답한_수강_건으로는_다시_응답할_수_없다() {
            //1. 이미 응답한 수강 건 준비
            when(surveyResponseMapper.existsBySurveyIdAndEnrollmentId(survey.getId(), enrollmentId)).thenReturn(true);

            //2. 다시 제출하면 오류를 반환하는지 확인
            assertRejected(SurveyErrorCode.SURVEY_ALREADY_SUBMITTED, "surveyId", survey.getId());
        }

        @Test
        void 확인한_뒤_다른_요청이_먼저_응답하여_저장되지_않으면_답변을_저장하지_않고_400이다(ApplicationEvents events) {
            //1. 저장하려는 시점에 같은 수강 건의 응답이 이미 있는 상황 준비
            survey.setRequired(true);
            when(surveyResponseMapper.insert(any())).thenReturn(0);

            //2. 제출하면 오류를 반환하는지 확인
            assertApiError(() -> surveyResponseService.create(survey.getId(), request()),
                    SurveyErrorCode.SURVEY_ALREADY_SUBMITTED, "surveyId", survey.getId());

            //3. 답변을 저장하지 않고 수료 판정도 요청하지 않았는지 확인
            verify(surveyResponseMapper, never()).insertAnswer(any());
            assertThat(events.stream(LearningActivityEvent.class)).isEmpty();
        }

        @Test
        void 수강_중이_아닌_수강_건으로는_응답할_수_없다() {
            //1. 본인의 수강 건이지만 수강 중이 아닌 상황 준비
            when(enrollmentChecker.isOwnEnrolled(enrollmentId, CURRENT_USER_ID, classId)).thenReturn(false);

            //2. 제출하면 오류를 반환하는지 확인
            assertRejected(EnrollmentErrorCode.ENROLLMENT_NOT_ENROLLED, "enrollmentId", enrollmentId);
        }

        // ---------- 답변이 올바르지 않으면 오류를 반환한다 ----------

        @Test
        void 답하지_않은_문항이_있으면_제출할_수_없다() {
            //1. 문항 3개 가운데 2개만 답하면 오류를 반환하는지 확인
            assertInvalidAnswers(request(answer(rating.getId(), 5, null), answer(choice.getId(), null, "실습")),
                    tuple("answers", CommonErrorCode.COMMON_REQUIRED));
        }

        @Test
        void 수강_건_ID나_답변이_누락된_경우_제출할_수_없다() {
            //1. 빈 요청이면 필수 항목마다 입력 오류를 반환하는지 확인
            assertInvalid(() -> surveyResponseService.create(survey.getId(), new SurveyResponseCreateRequest()),
                    "create.request.enrollmentId", "create.request.answers");

            //2. 답변 목록이 비어 있으면 오류를 반환하는지 확인
            assertInvalid(() -> surveyResponseService.create(survey.getId(), request(new SurveyAnswerRequest[0])),
                    "create.request.answers");

            //3. 답변의 문항 ID가 누락된 경우 오류를 반환하는지 확인
            assertInvalid(() -> surveyResponseService.create(survey.getId(), request(answer(null, 5, null))),
                    "create.request.answers[0].surveyQuestionId");
            assertNothingInserted();
        }

        @Test
        void 설문에_없는_문항에_답하면_제출할_수_없다() {
            //1. 세 문항에 답하고 다른 설문의 문항에도 답한 요청 준비
            SurveyResponseCreateRequest request = request(answer(rating.getId(), 5, null),
                    answer(choice.getId(), null, "실습"), answer(text.getId(), null, "의견"),
                    answer(UUID.randomUUID(), 5, null));

            //2. 그 답변의 오류를 반환하는지 확인
            assertInvalidAnswers(request,
                    tuple("answers[3].surveyQuestionId", CommonErrorCode.COMMON_INVALID_REFERENCE));
        }

        @Test
        void 같은_문항에_두_번_답하면_제출할_수_없다() {
            //1. 평점 문항에 두 번 답한 요청 준비
            SurveyResponseCreateRequest request = request(answer(rating.getId(), 5, null),
                    answer(choice.getId(), null, "실습"), answer(text.getId(), null, "의견"),
                    answer(rating.getId(), 4, null));

            //2. 뒤의 답변의 오류를 반환하는지 확인
            assertInvalidAnswers(request,
                    tuple("answers[3].surveyQuestionId", CommonErrorCode.COMMON_DUPLICATE_VALUE));
        }

        @Test
        void 평점이_누락되었거나_1에서_5를_벗어나면_제출할_수_없다() {
            //1. 평점이 누락되었거나 0이거나 6이면 오류를 반환하는지 확인
            assertRating(null, CommonErrorCode.COMMON_REQUIRED);
            assertRating(0, CommonErrorCode.COMMON_MIN);
            assertRating(6, CommonErrorCode.COMMON_MAX);

            //2. 1은 제출되는지 확인
            surveyResponseService.create(survey.getId(), request(answer(rating.getId(), 1, null),
                    answer(choice.getId(), null, "실습"), answer(text.getId(), null, "의견")));
            assertThat(insertedAnswers(3).get(0).getRatingValue()).isEqualTo(1);
        }

        @Test
        void 선택한_값이_누락되었거나_선택지에_없으면_제출할_수_없다() {
            //1. 선택한 값이 누락되었거나 선택지에 없으면 오류를 반환하는지 확인
            assertChoice(null, CommonErrorCode.COMMON_REQUIRED);
            assertChoice("교재", CommonErrorCode.COMMON_NOT_ALLOWED_VALUE);
        }

        @Test
        void 서술_답변이_비어_있거나_2000자를_초과하면_제출할_수_없다() {
            //1. 서술 답변이 누락되었거나 공백뿐이거나 2,001자이면 오류를 반환하는지 확인
            assertText(null, CommonErrorCode.COMMON_REQUIRED);
            assertText("  ", CommonErrorCode.COMMON_NOT_BLANK);
            assertText("가".repeat(2_001), CommonErrorCode.COMMON_SIZE);

            //2. 2,000자는 제출되는지 확인
            surveyResponseService.create(survey.getId(), request(answer(rating.getId(), 5, null),
                    answer(choice.getId(), null, "실습"), answer(text.getId(), null, "가".repeat(2_000))));
            assertThat(insertedAnswers(3).get(2).getTextValue()).hasSize(2_000);
        }

        @Test
        void 답변의_여러_오류를_한_번에_반환한다() {
            //1. 평점이 범위를 벗어나고, 비어 있는 답변이 있고, 서술 문항에 답하지 않은 요청 준비
            SurveyResponseCreateRequest request = request(answer(rating.getId(), 6, null), null,
                    answer(choice.getId(), null, "교재"));

            //2. 답변의 위치와 함께 모두 반환하는지 확인
            assertInvalidAnswers(request, tuple("answers[0].ratingValue", CommonErrorCode.COMMON_MAX),
                    tuple("answers[1]", CommonErrorCode.COMMON_REQUIRED),
                    tuple("answers[2].textValue", CommonErrorCode.COMMON_NOT_ALLOWED_VALUE),
                    tuple("answers", CommonErrorCode.COMMON_REQUIRED));
        }

        // ---------- 권한이나 본인 범위를 벗어나면 오류를 반환한다 ----------

        @Test
        void 본인의_수강_건이_아니면_없는_수강_건과_같은_404이다() {
            //1. 다른 학습자의 수강 건 준비
            when(enrollmentChecker.isOwner(enrollmentId, CURRENT_USER_ID)).thenReturn(false);

            //2. 제출하면 수강 건 ID를 담은 404인지 확인
            assertNotFound(() -> surveyResponseService.create(survey.getId(), request()), "enrollmentId",
                    enrollmentId);
            assertNothingInserted();
        }

        @Test
        void 수강_건의_차수의_설문이_아니면_없는_설문과_같은_404이다() {
            //1. 다른 차수의 설문과 없는 설문 준비
            UUID otherSurveyId = survey(UUID.randomUUID()).getId();

            //2. 두 경우 모두 설문 ID를 담은 404인지 확인
            for (UUID surveyId : List.of(otherSurveyId, UUID.randomUUID())) {
                assertNotFound(() -> surveyResponseService.create(surveyId, request()), "surveyId", surveyId);
            }
            assertNothingInserted();
        }

        @Test
        void 응답_권한이_없으면_입력_오류가_있어도_403이다() {
            //1. 응답 권한이 없는 학습자로 로그인
            loginWithout(Roles.LEARNER, SurveyResponsePermissions.CREATE);

            //2. 빈 요청으로 제출해도 403인지 확인
            assertForbidden(() -> surveyResponseService.create(survey.getId(), new SurveyResponseCreateRequest()),
                    SurveyResponsePermissions.CREATE);
        }

        /** 세 문항에 모두 올바르게 답한 요청 */
        private SurveyResponseCreateRequest request() {
            return request(answer(rating.getId(), 5, null), answer(choice.getId(), null, "실습"),
                    answer(text.getId(), null, "좋았습니다"));
        }

        private SurveyResponseCreateRequest request(SurveyAnswerRequest... answers) {
            SurveyResponseCreateRequest request = new SurveyResponseCreateRequest();
            request.setEnrollmentId(enrollmentId);
            // 비어 있는 답변(null)도 넣을 수 있게 한다
            request.setAnswers(Arrays.asList(answers));
            return request;
        }

        /** 현재 사용자가 그 설문의 차수를 수강 중인 수강 건 */
        private void enroll(UUID id, SurveyEntity survey) {
            when(enrollmentChecker.isOwner(id, CURRENT_USER_ID)).thenReturn(true);
            when(enrollmentChecker.isOwnEnrolled(id, CURRENT_USER_ID, survey.getClassId())).thenReturn(true);
            when(surveyMapper.selectByIdAndEnrollmentId(survey.getId(), id)).thenReturn(survey);
        }

        private void assertRating(Integer value, CommonErrorCode reason) {
            assertInvalidAnswers(request(answer(rating.getId(), value, null), answer(choice.getId(), null, "실습"),
                    answer(text.getId(), null, "의견")), tuple("answers[0].ratingValue", reason));
        }

        private void assertChoice(String value, CommonErrorCode reason) {
            assertInvalidAnswers(request(answer(rating.getId(), 5, null), answer(choice.getId(), null, value),
                    answer(text.getId(), null, "의견")), tuple("answers[1].textValue", reason));
        }

        private void assertText(String value, CommonErrorCode reason) {
            assertInvalidAnswers(request(answer(rating.getId(), 5, null), answer(choice.getId(), null, "실습"),
                    answer(text.getId(), null, value)), tuple("answers[2].textValue", reason));
        }

        /** 본문에서 검사하는 답변의 오류. 위반은 필드와 사유이다. */
        private void assertInvalidAnswers(SurveyResponseCreateRequest request, Tuple... violations) {
            assertThatThrownBy(() -> surveyResponseService.create(survey.getId(), request))
                    .isInstanceOfSatisfying(ApiException.class, e -> {
                        assertThat(e.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                        assertThat(e.getCode()).isEqualTo(CommonErrorCode.COMMON_VALIDATION_FAILED);
                        assertThat(e.getViolations()).extracting(FieldViolation::field, FieldViolation::reason)
                                .containsExactly(violations);
                    });
            assertNothingInserted();
        }

        private void assertRejected(ErrorCode code, String idName, UUID id) {
            assertApiError(() -> surveyResponseService.create(survey.getId(), request()), code, idName, id);
            assertNothingInserted();
        }

        private void assertNothingInserted() {
            verify(surveyResponseMapper, never()).insert(any());
            verify(surveyResponseMapper, never()).insertAnswer(any());
        }

        private SurveyResponseEntity insertedResponse() {
            ArgumentCaptor<SurveyResponseEntity> captor = ArgumentCaptor.forClass(SurveyResponseEntity.class);
            verify(surveyResponseMapper).insert(captor.capture());
            return captor.getValue();
        }

        private List<SurveyAnswerEntity> insertedAnswers(int count) {
            ArgumentCaptor<SurveyAnswerEntity> captor = ArgumentCaptor.forClass(SurveyAnswerEntity.class);
            verify(surveyResponseMapper, times(count)).insertAnswer(captor.capture());
            return captor.getAllValues();
        }
    }

    @Nested
    @DisplayName("설문 결과 집계 조회")
    class GetSummary {

        @Test
        void 전체_응답_수와_문항별_집계가_조회된다() {
            //1. 응답이 3건이고 유형이 다른 문항이 있는 설문 준비
            SurveyEntity survey = survey(UUID.randomUUID());
            SurveyQuestionEntity rating = question(survey, SurveyQuestionType.RATING, "만족도", null, 1);
            SurveyQuestionEntity choice = question(survey, SurveyQuestionType.CHOICE, "좋았던 점",
                    "[\"실습\",\"강의\"]", 2);
            SurveyQuestionEntity text = question(survey, SurveyQuestionType.TEXT, "의견", null, 3);
            saveQuestions(survey, rating, choice, text);
            when(surveyResponseMapper.selectCountBySurveyId(survey.getId())).thenReturn(3L);
            when(surveyResponseMapper.selectAnswerCounts(survey.getId())).thenReturn(List.of(
                    count(rating, 5, null, 1), count(rating, 4, null, 2), count(choice, null, "실습", 2),
                    count(choice, null, "강의", 1)));
            when(surveyResponseMapper.selectTextAnswers(eq(survey.getId()), anyInt()))
                    .thenReturn(List.of(textAnswer(text, "좋았습니다"), textAnswer(text, "길었습니다")));

            //2. 집계 조회
            SurveySummaryResponse summary = surveyResponseService.getSummary(survey.getId());

            //3. 전체 응답 수와 문항의 순서가 담겼는지 확인
            assertThat(summary.getResponseCount()).isEqualTo(3);
            assertThat(summary.getQuestions())
                    .extracting(SurveyQuestionSummaryResponse::getSurveyQuestionId,
                            SurveyQuestionSummaryResponse::getType)
                    .containsExactly(tuple(rating.getId(), SurveyQuestionType.RATING),
                            tuple(choice.getId(), SurveyQuestionType.CHOICE),
                            tuple(text.getId(), SurveyQuestionType.TEXT));

            //4. 평점 문항은 평균과 값별 건수가 담겼는지 확인
            SurveyQuestionSummaryResponse ratingSummary = summary.getQuestions().get(0);
            assertThat(ratingSummary.getAverage()).isEqualTo(new BigDecimal("4.3"));
            assertThat(ratingSummary.getDistribution()).containsExactly(Map.entry("4", 2L), Map.entry("5", 1L));
            assertThat(ratingSummary.getTextAnswers()).isNull();

            //5. 선택 문항은 선택한 값별 건수만 담겼는지 확인
            SurveyQuestionSummaryResponse choiceSummary = summary.getQuestions().get(1);
            assertThat(choiceSummary.getAverage()).isNull();
            assertThat(choiceSummary.getDistribution()).containsOnly(Map.entry("실습", 2L), Map.entry("강의", 1L));
            assertThat(choiceSummary.getTextAnswers()).isNull();

            //6. 서술 문항은 서술 답변만 담겼는지 확인
            SurveyQuestionSummaryResponse textSummary = summary.getQuestions().get(2);
            assertThat(textSummary.getAverage()).isNull();
            assertThat(textSummary.getDistribution()).isEmpty();
            assertThat(textSummary.getTextAnswers()).containsExactly("좋았습니다", "길었습니다");
        }

        @Test
        void 평점의_평균은_소수_첫째_자리까지_반올림한다() {
            //1. 4와 5의 평균은 4.5인지 확인
            assertThat(averageOf(Map.of(4, 1, 5, 1))).isEqualTo(new BigDecimal("4.5"));

            //2. 4, 4, 5, 5, 5, 5, 5, 5의 평균 4.75는 4.8로 올리는지 확인
            assertThat(averageOf(Map.of(4, 2, 5, 6))).isEqualTo(new BigDecimal("4.8"));

            //3. 1, 1, 2의 평균 1.33은 1.3으로 내리는지 확인
            assertThat(averageOf(Map.of(1, 2, 2, 1))).isEqualTo(new BigDecimal("1.3"));
        }

        @Test
        void 서술_답변은_문항마다_최대_100건을_조회한다() {
            //1. 집계 조회
            UUID surveyId = survey(UUID.randomUUID()).getId();
            surveyResponseService.getSummary(surveyId);

            //2. 매퍼에 100건을 상한으로 넘겼는지 확인
            verify(surveyResponseMapper).selectTextAnswers(surveyId, 100);
        }

        @Test
        void 응답이_없는_설문은_비어_있는_집계가_조회된다() {
            //1. 응답이 없는 설문 준비
            SurveyEntity survey = survey(UUID.randomUUID());
            saveQuestions(survey, question(survey, SurveyQuestionType.RATING, "만족도", null, 1),
                    question(survey, SurveyQuestionType.TEXT, "의견", null, 2));

            //2. 집계 조회
            SurveySummaryResponse summary = surveyResponseService.getSummary(survey.getId());

            //3. 응답 수는 0이고 문항의 집계는 비어 있는지 확인
            assertThat(summary.getResponseCount()).isZero();
            assertThat(summary.getQuestions()).hasSize(2);
            assertThat(summary.getQuestions().get(0).getAverage()).isNull();
            assertThat(summary.getQuestions().get(0).getDistribution()).isEmpty();
            assertThat(summary.getQuestions().get(1).getTextAnswers()).isEmpty();
        }

        @Test
        void 운영자는_운영하는_차수의_설문_집계를_조회한다() {
            //1. 운영자로 로그인하고 운영하는 차수의 설문 준비
            login(Roles.COURSE_OPERATOR);
            UUID surveyId = survey(operatingClass()).getId();
            when(surveyResponseMapper.selectCountBySurveyId(surveyId)).thenReturn(3L);

            //2. 집계가 조회되는지 확인
            assertThat(surveyResponseService.getSummary(surveyId).getResponseCount()).isEqualTo(3);
        }

        @Test
        void 설문_관리자는_담당하지_않는_차수의_설문_집계도_조회한다() {
            //1. 설문 관리자가 운영하지 않는 차수의 설문 준비
            UUID surveyId = survey(UUID.randomUUID()).getId();
            when(surveyResponseMapper.selectCountBySurveyId(surveyId)).thenReturn(3L);

            //2. 집계가 조회되고 차수의 담당 여부는 묻지 않았는지 확인
            assertThat(surveyResponseService.getSummary(surveyId).getResponseCount()).isEqualTo(3);
            verifyNoInteractions(classChecker);
        }

        @Test
        void 범위_밖의_설문은_없는_설문과_같은_404이다() {
            //1. 운영하지 않는 차수, 수강하는 차수의 설문과 없는 설문의 집계를 조회하면 404인지 확인
            assertOutOfScopeNotFound(surveyResponseService::getSummary);
        }

        @Test
        void 집계_조회_권한이_없으면_403이다() {
            //1. 추출 권한은 있고 조회 권한만 없는 사용자로 로그인
            UUID surveyId = survey(UUID.randomUUID()).getId();
            loginWithout(Roles.SURVEY_MANAGER, SurveyResponsePermissions.READ);

            //2. 집계를 조회하면 403인지 확인
            assertForbidden(() -> surveyResponseService.getSummary(surveyId), SurveyResponsePermissions.READ);
        }

        /** 평점과 그 건수로 집계한 평균 */
        private BigDecimal averageOf(Map<Integer, Integer> counts) {
            SurveyEntity survey = survey(UUID.randomUUID());
            SurveyQuestionEntity rating = question(survey, SurveyQuestionType.RATING, "만족도", null, 1);
            saveQuestions(survey, rating);
            List<SurveyAnswerCountEntity> answerCounts = counts.entrySet().stream()
                    .map(entry -> count(rating, entry.getKey(), null, entry.getValue())).toList();
            when(surveyResponseMapper.selectAnswerCounts(survey.getId())).thenReturn(answerCounts);
            return surveyResponseService.getSummary(survey.getId()).getQuestions().get(0).getAverage();
        }
    }

    @Nested
    @DisplayName("설문 집계 추출")
    class ExportSummary {

        @Test
        void 문항별_평균과_값별_건수와_서술_답변을_파일로_추출한다() {
            //1. 유형이 다른 문항과 그 답변이 있는 설문 준비
            SurveyEntity survey = survey(UUID.randomUUID());
            SurveyQuestionEntity rating = question(survey, SurveyQuestionType.RATING, "만족도", null, 1);
            SurveyQuestionEntity choice = question(survey, SurveyQuestionType.CHOICE, "좋았던 점",
                    "[\"실습\",\"강의\"]", 2);
            SurveyQuestionEntity text = question(survey, SurveyQuestionType.TEXT, "의견", null, 3);
            saveQuestions(survey, rating, choice, text);
            when(surveyResponseMapper.selectAnswerCounts(survey.getId())).thenReturn(List.of(
                    count(rating, 4, null, 1), count(rating, 5, null, 1), count(choice, null, "실습", 2)));
            when(surveyResponseMapper.selectTextAnswers(survey.getId(), 100))
                    .thenReturn(List.of(textAnswer(text, "짧고, 좋았습니다")));

            //2. 추출
            ExportFile file = surveyResponseService.exportSummary(survey.getId(), new SurveySummaryExportRequest());

            //3. 문항의 순서대로 평균, 값별 건수, 서술 답변이 한 행씩인지 확인
            assertThat(file.getFileName()).isEqualTo("survey-summary.csv");
            assertThat(lines(file)).containsExactly("questionOrder,type,question,value,count",
                    "1,RATING,만족도,average,4.5", "1,RATING,만족도,4,1", "1,RATING,만족도,5,1",
                    "2,CHOICE,좋았던 점,실습,2", "3,TEXT,의견,\"짧고, 좋았습니다\",1");
        }

        @Test
        void 응답이_없는_설문은_열_이름만_추출된다() {
            //1. 응답이 없는 설문 준비
            SurveyEntity survey = survey(UUID.randomUUID());
            saveQuestions(survey, question(survey, SurveyQuestionType.RATING, "만족도", null, 1),
                    question(survey, SurveyQuestionType.TEXT, "의견", null, 2));

            //2. 열 이름만 있는지 확인
            assertThat(lines(surveyResponseService.exportSummary(survey.getId(), new SurveySummaryExportRequest())))
                    .containsExactly("questionOrder,type,question,value,count");
        }

        @Test
        void csv가_아닌_형식이면_오류를_반환한다() {
            //1. xlsx를 선택하면 형식의 오류를 반환하는지 확인
            UUID surveyId = survey(UUID.randomUUID()).getId();
            SurveySummaryExportRequest request = new SurveySummaryExportRequest();
            request.setFormat("xlsx");
            assertThatThrownBy(() -> surveyResponseService.exportSummary(surveyId, request))
                    .isInstanceOfSatisfying(ApiException.class, e -> {
                        assertThat(e.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                        assertThat(e.getViolations()).extracting(FieldViolation::field, FieldViolation::reason)
                                .containsExactly(tuple("format", CommonErrorCode.COMMON_NOT_ALLOWED_VALUE));
                    });

            //2. csv를 선택하면 추출되는지 확인
            request.setFormat("csv");
            assertThat(lines(surveyResponseService.exportSummary(surveyId, request))).hasSize(1);
        }

        @Test
        void 운영자는_운영하는_차수의_설문_집계를_추출한다() {
            //1. 운영자로 로그인하고 운영하는 차수의 설문 준비
            login(Roles.COURSE_OPERATOR);
            UUID surveyId = survey(operatingClass()).getId();

            //2. 추출되는지 확인
            assertThat(lines(surveyResponseService.exportSummary(surveyId, new SurveySummaryExportRequest())))
                    .hasSize(1);
        }

        @Test
        void 범위_밖의_설문은_없는_설문과_같은_404이다() {
            //1. 운영하지 않는 차수, 수강하는 차수의 설문과 없는 설문의 집계를 추출하면 404인지 확인
            assertOutOfScopeNotFound(
                    surveyId -> surveyResponseService.exportSummary(surveyId, new SurveySummaryExportRequest()));
        }

        @Test
        void 추출_권한이_없으면_403이다() {
            //1. 조회 권한은 있고 추출 권한만 없는 사용자로 로그인
            UUID surveyId = survey(UUID.randomUUID()).getId();
            loginWithout(Roles.SURVEY_MANAGER, SurveyResponsePermissions.EXPORT);

            //2. 추출하면 403인지 확인
            assertForbidden(() -> surveyResponseService.exportSummary(surveyId, new SurveySummaryExportRequest()),
                    SurveyResponsePermissions.EXPORT);
        }

        /** 파일의 줄. 첫 글자인 BOM은 제외한다. */
        private List<String> lines(ExportFile file) {
            return new String(file.getContent(), StandardCharsets.UTF_8).substring(1).lines().toList();
        }
    }

    // ---------- 확인 ----------

    private static void assertInvalid(ThrowingCallable call, String... paths) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ConstraintViolationException.class,
                e -> assertThat(e.getConstraintViolations()).extracting(v -> v.getPropertyPath().toString())
                        .containsExactlyInAnyOrder(paths));
    }

    private static void assertForbidden(ThrowingCallable call, String permission) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ApiException.class, e -> {
            assertThat(e.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
            assertThat(e.getCode()).isEqualTo(CommonErrorCode.COMMON_FORBIDDEN);
            assertThat(e.getDetails()).containsEntry("permission", permission);
        });
    }

    private static void assertNotFound(ThrowingCallable call, String idName, UUID id) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ApiException.class, e -> {
            assertThat(e.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
            assertThat(e.getDetails()).containsOnly(Map.entry(idName, id));
        });
    }

    private static void assertApiError(ThrowingCallable call, ErrorCode code, String idName, UUID id) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ApiException.class, e -> {
            assertThat(e.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
            assertThat(e.getCode()).isEqualTo(code);
            assertThat(e.getDetails()).containsEntry(idName, id);
        });
    }

    /** 운영하지 않는 차수의 설문, 수강만 하는 차수의 설문, 없는 설문이 모두 같은 404인지 확인한다. */
    private void assertOutOfScopeNotFound(Consumer<UUID> call) {
        login(Roles.COURSE_OPERATOR);
        UUID learningClassId = UUID.randomUUID();
        when(surveyMapper.existsLearner(learningClassId, CURRENT_USER_ID)).thenReturn(true);
        for (UUID surveyId : List.of(survey(UUID.randomUUID()).getId(), survey(learningClassId).getId(),
                UUID.randomUUID())) {
            assertNotFound(() -> call.accept(surveyId), "surveyId", surveyId);
        }
    }

    // ---------- 준비 ----------

    private static SurveyAnswerRequest answer(UUID questionId, Integer ratingValue, String textValue) {
        SurveyAnswerRequest answer = new SurveyAnswerRequest();
        answer.setSurveyQuestionId(questionId);
        answer.setRatingValue(ratingValue);
        answer.setTextValue(textValue);
        return answer;
    }

    /** 매퍼가 반환할 설문. 지금이 응답 기간이고 필수가 아니다. */
    private SurveyEntity survey(UUID classId) {
        SurveyEntity survey = new SurveyEntity();
        survey.setId(UUID.randomUUID());
        survey.setClassId(classId);
        survey.setTitle("만족도 조사");
        survey.setOpenAt(Instant.now().minusSeconds(3600));
        survey.setCloseAt(Instant.now().plusSeconds(3600));
        when(surveyMapper.selectById(survey.getId())).thenReturn(survey);
        return survey;
    }

    private static SurveyQuestionEntity question(SurveyEntity survey, SurveyQuestionType type, String text,
            String choicesJson, int sortOrder) {
        SurveyQuestionEntity question = new SurveyQuestionEntity();
        question.setId(UUID.randomUUID());
        question.setSurveyId(survey.getId());
        question.setType(type);
        question.setQuestion(text);
        question.setChoicesJson(choicesJson);
        question.setSortOrder(sortOrder);
        return question;
    }

    private void saveQuestions(SurveyEntity survey, SurveyQuestionEntity... questions) {
        when(surveyMapper.selectQuestionsBySurveyId(survey.getId())).thenReturn(List.of(questions));
    }

    private static SurveyAnswerCountEntity count(SurveyQuestionEntity question, Integer ratingValue, String textValue,
            long answerCount) {
        SurveyAnswerCountEntity count = new SurveyAnswerCountEntity();
        count.setQuestionId(question.getId());
        count.setRatingValue(ratingValue);
        count.setTextValue(textValue);
        count.setAnswerCount(answerCount);
        return count;
    }

    private static SurveyTextAnswerEntity textAnswer(SurveyQuestionEntity question, String textValue) {
        SurveyTextAnswerEntity answer = new SurveyTextAnswerEntity();
        answer.setQuestionId(question.getId());
        answer.setTextValue(textValue);
        return answer;
    }

    /** 현재 사용자가 운영자로 지정된 차수 */
    private UUID operatingClass() {
        UUID classId = UUID.randomUUID();
        when(classChecker.isOperator(classId, CURRENT_USER_ID)).thenReturn(true);
        return classId;
    }

    /** 설문 응답의 권한을 모두 가진 사용자로 로그인한다. 역할은 다룰 수 있는 범위만 정한다. */
    private static void login(String role) {
        login(role, PERMISSIONS);
    }

    /** 그 역할이 있고 그 권한만 없는 사용자로 로그인한다. */
    private static void loginWithout(String role, String permission) {
        Set<String> permissions = new HashSet<>(PERMISSIONS);
        permissions.remove(permission);
        login(role, permissions);
    }

    private static void login(String role, Set<String> permissions) {
        CurrentUser user = new CurrentUser(CURRENT_USER_ID, "tester", List.of(), Map.of(role, permissions));
        SecurityContextHolder.getContext().setAuthentication(AuthContextLoader.authenticationOf(user));
    }
}
