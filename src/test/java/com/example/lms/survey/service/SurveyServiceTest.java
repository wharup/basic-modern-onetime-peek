package com.example.lms.survey.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.IntStream;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.assertj.core.groups.Tuple;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import com.example.lms.ServiceTestConfig;
import com.example.lms.classes.common.ClassPermissions;
import com.example.lms.classes.service.ClassService;
import com.example.lms.classes.service.dto.ClassResponse;
import com.example.lms.common.error.ApiException;
import com.example.lms.common.error.ApiException.FieldViolation;
import com.example.lms.common.error.CommonErrorCode;
import com.example.lms.course.repository.dto.SurveyQuestionType;
import com.example.lms.course.service.CourseService;
import com.example.lms.course.service.dto.CourseResponse;
import com.example.lms.course.service.dto.CourseSurveyQuestionResponse;
import com.example.lms.course.service.dto.CourseSurveyResponse;
import com.example.lms.security.AuthContextLoader;
import com.example.lms.security.CurrentUser;
import com.example.lms.security.Roles;
import com.example.lms.security.SystemContextUtil;
import com.example.lms.survey.common.SurveyPermissions;
import com.example.lms.survey.repository.SurveyMapper;
import com.example.lms.survey.repository.SurveyResponseMapper;
import com.example.lms.survey.repository.dto.SurveyEntity;
import com.example.lms.survey.repository.dto.SurveyOverviewEntity;
import com.example.lms.survey.repository.dto.SurveyQuestionEntity;
import com.example.lms.survey.service.dto.SurveyCreateRequest;
import com.example.lms.survey.service.dto.SurveyQuestionRequest;
import com.example.lms.survey.service.dto.SurveyQuestionResponse;
import com.example.lms.survey.service.dto.SurveyResponse;
import com.example.lms.survey.service.dto.SurveyUpdateRequest;

import jakarta.validation.ConstraintViolationException;

/**
 * 설문과 문항의 기능을 유스케이스별로 묶어 확인한다. 매퍼와 다른 모듈의 Service는 목으로 대체하고 접근 판단
 * ({@link SurveyAccessChecker})은 실제 클래스를 사용한다. 권한 확인과 검증도 실제로 동작한다({@link ServiceTestConfig}). 응답 수와 제출
 * 여부의 계산, 학습자의 수강 상태, 조회 순서는 SQL이 정하므로 {@code SurveyMapperTest}가 확인한다.
 */
@SpringJUnitConfig({ServiceTestConfig.class, SurveyService.class, SurveyAccessChecker.class})
class SurveyServiceTest {

    private static final UUID CURRENT_USER_ID = UUID.fromString("019b0000-0000-7000-8000-000000000001");
    private static final Instant OPEN_AT = Instant.parse("2026-03-10T00:00:00Z");
    private static final Instant CLOSE_AT = Instant.parse("2026-03-31T09:00:00Z");
    private static final Instant UPDATED_AT = Instant.parse("2026-03-01T00:00:00Z");

    private static final Set<String> PERMISSIONS = Set.of(SurveyPermissions.READ, SurveyPermissions.CREATE,
            SurveyPermissions.UPDATE, SurveyPermissions.DELETE);

    @Autowired
    private SurveyService surveyService;

    @MockitoBean
    private SurveyMapper surveyMapper;

    @MockitoBean
    private SurveyResponseMapper surveyResponseMapper;

    @MockitoBean
    private ClassService classService;

    @MockitoBean
    private CourseService courseService;

    @BeforeEach
    void 설문_관리자이고_저장은_성공한다() {
        login(Roles.SURVEY_MANAGER);
        when(surveyMapper.update(any(), any())).thenReturn(1);
        when(surveyMapper.delete(any())).thenReturn(1);
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void 차수_ID나_설문_ID가_null이면_입력_오류를_반환한다() {
        //1. 차수 ID를 받는 기능에 null을 넘기면 입력 오류를 반환하는지 확인
        assertInvalid(() -> surveyService.search(null), "search.classId");
        assertInvalid(() -> surveyService.create(null, createRequest()), "create.classId");

        //2. 설문 ID를 받는 기능에 null을 넘기면 입력 오류를 반환하는지 확인
        assertInvalid(() -> surveyService.searchQuestions(null), "searchQuestions.surveyId");
        assertInvalid(() -> surveyService.update(null, updateRequest()), "update.surveyId");
        assertInvalid(() -> surveyService.delete(null), "delete.surveyId");
    }

    @Nested
    @DisplayName("설문 목록 조회")
    class Search {

        @Test
        void 차수의_설문이_응답_수와_제출_여부와_함께_조회된다() {
            //1. 매퍼가 반환할 응답한 설문과 응답하지 않은 설문 준비
            UUID classId = UUID.randomUUID();
            SurveyOverviewEntity submitted = overview(classId, "만족도 조사");
            submitted.setRequired(true);
            submitted.setResponseCount(3);
            submitted.setSubmitted(true);
            SurveyOverviewEntity unsubmitted = overview(classId, "강의 평가");
            when(surveyMapper.selectListByClassId(classId, CURRENT_USER_ID))
                    .thenReturn(List.of(submitted, unsubmitted));

            //2. 목록 조회
            List<SurveyResponse> response = surveyService.search(classId);

            //3. 매퍼가 준 순서대로 응답 수, 제출 여부와 함께 담겼는지 확인
            assertThat(response)
                    .extracting(SurveyResponse::getId, SurveyResponse::getTitle, SurveyResponse::isRequired,
                            SurveyResponse::getResponseCount, SurveyResponse::isSubmitted)
                    .containsExactly(tuple(submitted.getId(), "만족도 조사", true, 3L, true),
                            tuple(unsubmitted.getId(), "강의 평가", false, 0L, false));

            //4. 차수와 응답 기간은 담고 문항은 담지 않았는지 확인
            assertThat(response.get(0).getClassId()).isEqualTo(classId);
            assertThat(response.get(0).getOpenAt()).isEqualTo(OPEN_AT);
            assertThat(response.get(0).getCloseAt()).isEqualTo(CLOSE_AT);
            assertThat(response.get(0).getQuestions()).isNull();
        }

        @Test
        void 설문이_없는_차수는_빈_목록이다() {
            //1. 매퍼가 아무것도 반환하지 않을 때 오류 없이 빈 목록인지 확인
            assertThat(surveyService.search(UUID.randomUUID())).isEmpty();
        }

        @Test
        void 학습자는_수강하는_차수의_설문_목록을_조회한다() {
            //1. 학습자로 로그인하고 수강하는 차수 준비
            login(Roles.LEARNER);
            UUID classId = learningClass();
            when(surveyMapper.selectListByClassId(classId, CURRENT_USER_ID))
                    .thenReturn(List.of(overview(classId, "만족도 조사")));

            //2. 그 차수의 설문이 조회되는지 확인
            assertThat(surveyService.search(classId)).extracting(SurveyResponse::getTitle).containsExactly("만족도 조사");
        }

        @Test
        void 운영자는_운영하는_차수의_설문_목록을_조회한다() {
            //1. 운영자로 로그인하고 운영하는 차수 준비
            login(Roles.COURSE_OPERATOR);
            UUID classId = operatingClass();
            when(surveyMapper.selectListByClassId(classId, CURRENT_USER_ID))
                    .thenReturn(List.of(overview(classId, "만족도 조사")));

            //2. 그 차수의 설문이 조회되는지 확인
            assertThat(surveyService.search(classId)).extracting(SurveyResponse::getTitle).containsExactly("만족도 조사");
        }

        @Test
        void 설문_관리자는_담당하지도_수강하지도_않는_차수의_설문_목록을_조회한다() {
            //1. 설문 관리자가 운영하지도 수강하지도 않는 차수 준비
            UUID classId = UUID.randomUUID();
            when(surveyMapper.selectListByClassId(classId, CURRENT_USER_ID))
                    .thenReturn(List.of(overview(classId, "만족도 조사")));

            //2. 그 차수의 설문이 조회되는지 확인
            assertThat(surveyService.search(classId)).extracting(SurveyResponse::getTitle).containsExactly("만족도 조사");

            //3. 차수의 담당 여부를 묻지 않았는지 확인
            // 설문 관리자에게는 차수 조회 권한이 없어 물으면 403이 된다
            verifyNoInteractions(classService);
        }

        @Test
        void 수강하지도_운영하지도_않는_차수는_찾을_수_없다() {
            //1. 학습자가 수강하지 않는 차수를 조회하면 차수 ID를 담은 404인지 확인
            UUID classId = UUID.randomUUID();
            login(Roles.LEARNER);
            assertNotFound(() -> surveyService.search(classId), "classId", classId);

            //2. 운영자가 운영하지 않는 차수를 조회해도 404인지 확인
            login(Roles.COURSE_OPERATOR);
            assertNotFound(() -> surveyService.search(classId), "classId", classId);

            //3. 강사로만 지정된 차수도 404인지 확인
            assertNotFound(() -> surveyService.search(teachingClass()));
        }

        @Test
        void 조회_권한이_없으면_403이다() {
            //1. 조회 권한이 없는 사용자로 로그인
            loginWithout(SurveyPermissions.READ);

            //2. 목록을 조회하면 403인지 확인
            assertForbidden(() -> surveyService.search(UUID.randomUUID()), SurveyPermissions.READ);
        }
    }

    @Nested
    @DisplayName("설문 문항 조회")
    class SearchQuestions {

        @Test
        void 문항이_유형과_선택지와_함께_조회된다() {
            //1. 유형이 다른 문항이 있는 설문 준비
            SurveyEntity survey = survey(UUID.randomUUID());
            SurveyQuestionEntity rating = question(survey, SurveyQuestionType.RATING, "만족도", null, 1);
            SurveyQuestionEntity choice = question(survey, SurveyQuestionType.CHOICE, "좋았던 점",
                    "[\"실습\",\"강의\"]", 2);
            SurveyQuestionEntity text = question(survey, SurveyQuestionType.TEXT, "의견", null, 3);
            saveQuestions(survey, rating, choice, text);

            //2. 문항 조회
            List<SurveyQuestionResponse> response = surveyService.searchQuestions(survey.getId());

            //3. 매퍼가 준 순서대로 유형, 문항, 정렬 순서가 담겼는지 확인
            assertThat(response)
                    .extracting(SurveyQuestionResponse::getId, SurveyQuestionResponse::getSurveyId,
                            SurveyQuestionResponse::getType, SurveyQuestionResponse::getQuestion,
                            SurveyQuestionResponse::getSortOrder)
                    .containsExactly(tuple(rating.getId(), survey.getId(), SurveyQuestionType.RATING, "만족도", 1),
                            tuple(choice.getId(), survey.getId(), SurveyQuestionType.CHOICE, "좋았던 점", 2),
                            tuple(text.getId(), survey.getId(), SurveyQuestionType.TEXT, "의견", 3));

            //4. 선택지는 선택 문항에만 저장한 순서대로 담겼는지 확인
            assertThat(response.get(0).getChoices()).isNull();
            assertThat(response.get(1).getChoices()).containsExactly("실습", "강의");
            assertThat(response.get(2).getChoices()).isNull();
        }

        @Test
        void 응답_기간이_아닌_설문의_문항도_조회된다() {
            //1. 응답이 시작되지 않은 설문과 종료된 설문 준비
            Instant now = Instant.now();
            SurveyEntity upcoming = survey(UUID.randomUUID());
            upcoming.setOpenAt(now.plusSeconds(3600));
            upcoming.setCloseAt(now.plusSeconds(7200));
            saveQuestions(upcoming, question(upcoming, SurveyQuestionType.RATING, "만족도", null, 1));
            SurveyEntity closed = survey(UUID.randomUUID());
            closed.setOpenAt(now.minusSeconds(7200));
            closed.setCloseAt(now.minusSeconds(3600));
            saveQuestions(closed, question(closed, SurveyQuestionType.TEXT, "의견", null, 1));

            //2. 두 설문의 문항이 모두 조회되는지 확인
            assertThat(surveyService.searchQuestions(upcoming.getId()))
                    .extracting(SurveyQuestionResponse::getQuestion).containsExactly("만족도");
            assertThat(surveyService.searchQuestions(closed.getId()))
                    .extracting(SurveyQuestionResponse::getQuestion).containsExactly("의견");
        }

        @Test
        void 학습자는_수강하는_차수의_설문_문항을_조회한다() {
            //1. 학습자로 로그인하고 수강하는 차수의 설문 준비
            login(Roles.LEARNER);
            SurveyEntity survey = survey(learningClass());
            saveQuestions(survey, question(survey, SurveyQuestionType.RATING, "만족도", null, 1));

            //2. 문항이 조회되는지 확인
            assertThat(surveyService.searchQuestions(survey.getId())).hasSize(1);
        }

        @Test
        void 운영자는_운영하는_차수의_설문_문항을_조회한다() {
            //1. 운영자로 로그인하고 운영하는 차수의 설문 준비
            login(Roles.COURSE_OPERATOR);
            SurveyEntity survey = survey(operatingClass());
            saveQuestions(survey, question(survey, SurveyQuestionType.RATING, "만족도", null, 1));

            //2. 문항이 조회되는지 확인
            assertThat(surveyService.searchQuestions(survey.getId())).hasSize(1);
        }

        @Test
        void 범위_밖의_설문은_없는_설문과_같은_404이다() {
            //1. 학습자가 수강하지 않는 차수의 설문을 조회하면 404인지 확인
            login(Roles.LEARNER);
            UUID surveyId = survey(UUID.randomUUID()).getId();
            assertNotFound(() -> surveyService.searchQuestions(surveyId), "surveyId", surveyId);

            //2. 운영자가 운영하지 않는 차수의 설문과 없는 설문도 404인지 확인
            assertOutOfScopeNotFound(surveyService::searchQuestions);
        }

        @Test
        void 조회_권한이_없으면_403이다() {
            //1. 조회 권한이 없는 사용자로 로그인
            UUID surveyId = survey(UUID.randomUUID()).getId();
            loginWithout(SurveyPermissions.READ);

            //2. 문항을 조회하면 403인지 확인
            assertForbidden(() -> surveyService.searchQuestions(surveyId), SurveyPermissions.READ);
        }
    }

    @Nested
    @DisplayName("설문 등록")
    class Create {

        @Test
        void 제목과_필수_여부와_응답_기간을_저장하고_설문_ID를_반환한다() {
            //1. 제목의 앞뒤에 공백이 있는 필수 설문의 등록 요청 준비
            UUID classId = UUID.randomUUID();
            SurveyCreateRequest request = createRequest();
            request.setTitle("  만족도 조사 ");
            request.setRequired(true);

            //2. 등록
            UUID surveyId = surveyService.create(classId, request).getSurveyId();

            //3. 요청한 값이 저장되고 제목의 앞뒤 공백은 제거되었는지 확인
            SurveyEntity survey = insertedSurvey();
            assertThat(survey.getId()).isEqualTo(surveyId);
            assertThat(survey.getClassId()).isEqualTo(classId);
            assertThat(survey.getTitle()).isEqualTo("만족도 조사");
            assertThat(survey.isRequired()).isTrue();
            assertThat(survey.getOpenAt()).isEqualTo(OPEN_AT);
            assertThat(survey.getCloseAt()).isEqualTo(CLOSE_AT);
        }

        @Test
        void 문항의_유형과_내용과_선택지와_정렬_순서를_저장한다() {
            //1. 유형이 다른 문항 3개로 등록
            SurveyCreateRequest request = createRequest();
            request.setQuestions(List.of(question(SurveyQuestionType.RATING, "만족도", null, 1),
                    question(SurveyQuestionType.CHOICE, "좋았던 점", List.of("실습", "강의"), 2),
                    question(SurveyQuestionType.TEXT, "의견", null, 3)));
            UUID surveyId = surveyService.create(UUID.randomUUID(), request).getSurveyId();

            //2. 등록한 설문의 문항으로 저장되고 선택지는 요청한 순서인지 확인
            assertThat(insertedQuestions(3))
                    .extracting(SurveyQuestionEntity::getSurveyId, SurveyQuestionEntity::getType,
                            SurveyQuestionEntity::getQuestion, SurveyQuestionEntity::getChoicesJson,
                            SurveyQuestionEntity::getSortOrder)
                    .containsExactly(tuple(surveyId, SurveyQuestionType.RATING, "만족도", null, 1),
                            tuple(surveyId, SurveyQuestionType.CHOICE, "좋았던 점", "[\"실습\",\"강의\"]", 2),
                            tuple(surveyId, SurveyQuestionType.TEXT, "의견", null, 3));
        }

        @Test
        void 선택_문항이_아닌_문항의_선택지는_저장하지_않는다() {
            //1. 평점 문항과 서술 문항에 선택지를 넣어 등록
            SurveyCreateRequest request = createRequest();
            request.setQuestions(List.of(question(SurveyQuestionType.RATING, "만족도", List.of("좋음", "나쁨"), 1),
                    question(SurveyQuestionType.TEXT, "의견", List.of("하나"), 2)));
            surveyService.create(UUID.randomUUID(), request);

            //2. 선택지 없이 저장했는지 확인
            assertThat(insertedQuestions(2)).extracting(SurveyQuestionEntity::getChoicesJson)
                    .containsExactly(null, null);
        }

        @Test
        void 운영자는_운영하는_차수에_설문을_등록한다() {
            //1. 운영자로 로그인하고 운영하는 차수 준비
            login(Roles.COURSE_OPERATOR);
            UUID classId = operatingClass();

            //2. 그 차수의 설문으로 저장되는지 확인
            surveyService.create(classId, createRequest());
            assertThat(insertedSurvey().getClassId()).isEqualTo(classId);
        }

        @Test
        void 설문_관리자는_담당하지_않는_차수에도_설문을_등록한다() {
            //1. 설문 관리자가 운영하지 않는 차수에 등록
            UUID classId = UUID.randomUUID();
            surveyService.create(classId, createRequest());

            //2. 저장되고 차수의 담당 여부는 묻지 않았는지 확인
            assertThat(insertedSurvey().getClassId()).isEqualTo(classId);
            verifyNoInteractions(classService);
        }

        @Test
        void 이미_지난_기간으로도_등록할_수_있다() {
            //1. 응답 기간이 어제 끝난 설문 등록
            SurveyCreateRequest request = createRequest();
            Instant closeAt = Instant.now().minusSeconds(86_400);
            request.setOpenAt(closeAt.minusSeconds(86_400));
            request.setCloseAt(closeAt);
            surveyService.create(UUID.randomUUID(), request);

            //2. 요청한 기간으로 저장했는지 확인
            assertThat(insertedSurvey().getCloseAt()).isEqualTo(closeAt);
        }

        @Test
        void 필수_항목이_누락된_경우_등록할_수_없다() {
            //1. 빈 요청으로 등록하면 필수 항목마다 입력 오류를 반환하는지 확인
            assertRejected(new SurveyCreateRequest(), "title", "openAt", "closeAt", "questions");

            //2. 제목이 공백뿐이어도 오류를 반환하는지 확인
            SurveyCreateRequest blankTitle = createRequest();
            blankTitle.setTitle("  ");
            assertRejected(blankTitle, "title");

            //3. 문항의 유형, 내용, 정렬 순서가 누락된 경우도 오류를 반환하는지 확인
            assertRejected(createRequest(new SurveyQuestionRequest()), "questions[0].type", "questions[0].question",
                    "questions[0].sortOrder");

            //4. 문항의 내용이 공백뿐이어도 오류를 반환하는지 확인
            assertRejected(createRequest(question(SurveyQuestionType.RATING, " ", null, 1)), "questions[0].question");
        }

        @Test
        void 제목이나_문항이_길이_제한을_초과하면_등록할_수_없다() {
            //1. 제목이 201자이면 오류를 반환하는지 확인
            SurveyCreateRequest longTitle = createRequest();
            longTitle.setTitle("가".repeat(201));
            assertRejected(longTitle, "title");

            //2. 문항의 내용이 501자이면 오류를 반환하는지 확인
            assertRejected(createRequest(question(SurveyQuestionType.TEXT, "가".repeat(501), null, 1)),
                    "questions[0].question");

            //3. 제한과 같은 길이는 등록되는지 확인
            SurveyCreateRequest max = createRequest(question(SurveyQuestionType.TEXT, "가".repeat(500), null, 1));
            max.setTitle("가".repeat(200));
            surveyService.create(UUID.randomUUID(), max);
            assertThat(insertedSurvey().getTitle()).hasSize(200);
        }

        @Test
        void 응답_종료_일시가_응답_시작_일시와_같거나_빠르면_등록할_수_없다() {
            //1. 두 일시가 같으면 종료 일시의 오류를 반환하는지 확인
            SurveyCreateRequest same = createRequest();
            same.setCloseAt(OPEN_AT);
            assertRejected(same, "closeAt");

            //2. 종료 일시가 더 빠르면 오류를 반환하는지 확인
            SurveyCreateRequest reversed = createRequest();
            reversed.setCloseAt(OPEN_AT.minusSeconds(1));
            assertRejected(reversed, "closeAt");
        }

        @Test
        void 문항_수가_1에서_50개를_벗어나면_등록할_수_없다() {
            //1. 문항이 없거나 51개이면 오류를 반환하는지 확인
            assertRejected(createRequest(questions(0)), "questions");
            assertRejected(createRequest(questions(51)), "questions");

            //2. 50개는 모두 등록되는지 확인
            surveyService.create(UUID.randomUUID(), createRequest(questions(50)));
            assertThat(insertedQuestions(50)).hasSize(50);
        }

        @Test
        void 정렬_순서가_1보다_작으면_등록할_수_없다() {
            //1. 정렬 순서가 0이면 오류를 반환하는지 확인
            assertRejected(createRequest(question(SurveyQuestionType.RATING, "만족도", null, 0)),
                    "questions[0].sortOrder");
        }

        @Test
        void 정렬_순서가_중복되면_등록할_수_없다() {
            //1. 세 번째 문항의 정렬 순서가 첫 번째 문항과 같은 요청 준비
            SurveyCreateRequest request = createRequest(question(SurveyQuestionType.RATING, "만족도", null, 1),
                    question(SurveyQuestionType.TEXT, "의견", null, 2),
                    question(SurveyQuestionType.TEXT, "바라는 점", null, 1));

            //2. 뒤의 문항의 중복 오류를 반환하는지 확인
            assertInvalidQuestions(() -> surveyService.create(UUID.randomUUID(), request),
                    tuple("questions[2].sortOrder", CommonErrorCode.COMMON_DUPLICATE_VALUE));
            verify(surveyMapper, never()).insert(any());
        }

        @Test
        void 선택_문항의_선택지가_올바르지_않으면_등록할_수_없다() {
            //1. 선택지가 누락되었거나 2~10개를 벗어나면 오류를 반환하는지 확인
            assertChoices(null, tuple("questions[0].choices", CommonErrorCode.COMMON_REQUIRED));
            assertChoices(List.of("하나"), tuple("questions[0].choices", CommonErrorCode.COMMON_NOT_ALLOWED_VALUE));
            assertChoices(Collections.nCopies(11, "선택지"),
                    tuple("questions[0].choices", CommonErrorCode.COMMON_LIMIT_EXCEEDED));

            //2. 선택지가 공백뿐이거나 500자를 초과하면 그 선택지의 오류를 반환하는지 확인
            assertChoices(List.of("실습", " "), tuple("questions[0].choices[1]", CommonErrorCode.COMMON_NOT_BLANK));
            assertChoices(List.of("가".repeat(501), "강의"),
                    tuple("questions[0].choices[0]", CommonErrorCode.COMMON_SIZE));

            //3. 저장하지 않았는지 확인
            verify(surveyMapper, never()).insert(any());
        }

        @Test
        void 문항의_여러_오류를_한_번에_반환한다() {
            //1. 비어 있는 문항, 선택지가 없는 선택 문항, 정렬 순서가 중복된 문항이 있는 요청 준비
            SurveyCreateRequest request = createRequest(question(SurveyQuestionType.RATING, "만족도", null, 1), null,
                    question(SurveyQuestionType.CHOICE, "좋았던 점", null, 1));

            //2. 문항의 위치와 함께 모두 반환하는지 확인
            assertInvalidQuestions(() -> surveyService.create(UUID.randomUUID(), request),
                    tuple("questions[1]", CommonErrorCode.COMMON_REQUIRED),
                    tuple("questions[2].choices", CommonErrorCode.COMMON_REQUIRED),
                    tuple("questions[2].sortOrder", CommonErrorCode.COMMON_DUPLICATE_VALUE));
        }

        @Test
        void 운영하지_않는_차수는_찾을_수_없다() {
            //1. 운영자로 로그인하고 운영하지 않는 차수에 등록하면 차수 ID를 담은 404인지 확인
            login(Roles.COURSE_OPERATOR);
            UUID classId = UUID.randomUUID();
            assertNotFound(() -> surveyService.create(classId, createRequest()), "classId", classId);

            //2. 강사로만 지정된 차수와 수강하는 차수도 404인지 확인
            assertNotFound(() -> surveyService.create(teachingClass(), createRequest()));
            assertNotFound(() -> surveyService.create(learningClass(), createRequest()));

            //3. 저장하지 않았는지 확인
            verify(surveyMapper, never()).insert(any());
        }

        @Test
        void 등록_권한이_없으면_입력_오류가_있어도_403이다() {
            //1. 등록 권한이 없는 사용자로 로그인
            loginWithout(SurveyPermissions.CREATE);

            //2. 빈 요청으로 등록해도 403인지 확인
            assertForbidden(() -> surveyService.create(UUID.randomUUID(), new SurveyCreateRequest()),
                    SurveyPermissions.CREATE);
        }

        private void assertRejected(SurveyCreateRequest request, String... fields) {
            assertInvalid(() -> surveyService.create(UUID.randomUUID(), request), paths("create.request.", fields));
            verify(surveyMapper, never()).insert(any());
        }

        /** 선택 문항 하나를 그 선택지로 등록하면 그 오류를 반환하는지 확인한다. */
        private void assertChoices(List<String> choices, Tuple violation) {
            SurveyCreateRequest request = createRequest(
                    question(SurveyQuestionType.CHOICE, "좋았던 점", choices, 1));
            assertInvalidQuestions(() -> surveyService.create(UUID.randomUUID(), request), violation);
        }
    }

    @Nested
    @DisplayName("설문 수정")
    class Update {

        @Test
        void 제목과_필수_여부와_응답_기간을_수정한다() {
            //1. 저장된 설문과 모든 값을 변경하는 요청 준비
            UUID classId = UUID.randomUUID();
            SurveyEntity survey = survey(classId);
            SurveyUpdateRequest request = updateRequest();
            request.setTitle(" 수정한 제목 ");
            request.setRequired(true);
            request.setOpenAt(OPEN_AT.plusSeconds(60));
            request.setCloseAt(CLOSE_AT.plusSeconds(60));

            //2. 수정
            surveyService.update(survey.getId(), request);

            //3. 요청한 값으로 변경하고 조회했을 때의 수정 일시를 조건으로 저장했는지 확인
            assertThat(survey.getTitle()).isEqualTo("수정한 제목");
            assertThat(survey.isRequired()).isTrue();
            assertThat(survey.getOpenAt()).isEqualTo(OPEN_AT.plusSeconds(60));
            assertThat(survey.getCloseAt()).isEqualTo(CLOSE_AT.plusSeconds(60));
            assertThat(survey.getUpdatedAt()).isAfter(UPDATED_AT);
            verify(surveyMapper).update(survey, UPDATED_AT);

            //4. 차수는 그대로인지 확인
            assertThat(survey.getClassId()).isEqualTo(classId);
        }

        @Test
        void 응답이_없는_설문은_문항을_요청한_문항으로_교체한다() {
            //1. 문항이 하나인 설문과 다른 문항 2개로 수정하는 요청 준비
            SurveyEntity survey = survey(UUID.randomUUID());
            saveQuestions(survey, question(survey, SurveyQuestionType.TEXT, "의견", null, 1));

            //2. 수정
            surveyService.update(survey.getId(), updateRequest(question(SurveyQuestionType.RATING, "만족도", null, 1),
                    question(SurveyQuestionType.CHOICE, "좋았던 점", List.of("실습", "강의"), 2)));

            //3. 기존 문항을 삭제한 뒤 요청한 문항을 저장했는지 확인
            // 정렬 순서가 설문 안에서 중복될 수 없으므로 삭제가 먼저여야 한다
            InOrder inOrder = inOrder(surveyMapper);
            inOrder.verify(surveyMapper).deleteQuestionsBySurveyId(survey.getId());
            inOrder.verify(surveyMapper, times(2)).insertQuestion(any());
            assertThat(insertedQuestions(2))
                    .extracting(SurveyQuestionEntity::getSurveyId, SurveyQuestionEntity::getType,
                            SurveyQuestionEntity::getQuestion, SurveyQuestionEntity::getChoicesJson,
                            SurveyQuestionEntity::getSortOrder)
                    .containsExactly(tuple(survey.getId(), SurveyQuestionType.RATING, "만족도", null, 1),
                            tuple(survey.getId(), SurveyQuestionType.CHOICE, "좋았던 점", "[\"실습\",\"강의\"]", 2));
        }

        @Test
        void 수정한_설문이_응답_수와_문항과_함께_반환된다() {
            //1. 수정한 뒤 다시 조회될 설문과 문항 준비
            SurveyEntity survey = survey(UUID.randomUUID());
            SurveyOverviewEntity updated = overview(survey.getClassId(), "수정한 제목");
            updated.setId(survey.getId());
            updated.setResponseCount(2);
            when(surveyMapper.selectOverviewById(survey.getId(), CURRENT_USER_ID)).thenReturn(updated);
            SurveyQuestionEntity question = question(survey, SurveyQuestionType.RATING, "만족도", null, 1);
            saveQuestions(survey, question);

            //2. 수정
            SurveyResponse response = surveyService.update(survey.getId(), updateRequest());

            //3. 다시 조회한 설문과 문항이 담겼는지 확인
            assertThat(response.getId()).isEqualTo(survey.getId());
            assertThat(response.getTitle()).isEqualTo("수정한 제목");
            assertThat(response.getResponseCount()).isEqualTo(2);
            assertThat(response.getQuestions()).extracting(SurveyQuestionResponse::getId)
                    .containsExactly(question.getId());
        }

        @Test
        void 운영자는_운영하는_차수의_설문을_수정한다() {
            //1. 운영자로 로그인하고 운영하는 차수의 설문 준비
            login(Roles.COURSE_OPERATOR);
            SurveyEntity survey = survey(operatingClass());

            //2. 수정되는지 확인
            surveyService.update(survey.getId(), updateRequest());
            verify(surveyMapper).update(survey, UPDATED_AT);
        }

        // ---------- 응답이 있는 설문 ----------

        @Test
        void 응답이_있어도_문항이_그대로이면_제목과_필수_여부와_기간을_수정한다() {
            //1. 응답이 있는 설문 준비
            SurveyEntity survey = respondedSurvey();

            //2. 문항은 그대로 두고 제목, 필수 여부, 응답 기간 수정
            SurveyUpdateRequest request = updateRequest(storedQuestions());
            request.setTitle("수정한 제목");
            request.setRequired(true);
            request.setCloseAt(CLOSE_AT.plusSeconds(60));
            surveyService.update(survey.getId(), request);

            //3. 설문은 저장하고 문항은 그대로 두었는지 확인
            verify(surveyMapper).update(survey, UPDATED_AT);
            assertThat(survey.getTitle()).isEqualTo("수정한 제목");
            assertThat(survey.isRequired()).isTrue();
            assertThat(survey.getCloseAt()).isEqualTo(CLOSE_AT.plusSeconds(60));
            assertQuestionsUntouched();
        }

        @Test
        void 요청에_적힌_문항의_순서가_달라도_정렬_순서가_같으면_같은_문항이다() {
            //1. 응답이 있는 설문을 문항이 적힌 순서만 뒤바꿔 수정
            SurveyEntity survey = respondedSurvey();
            SurveyQuestionRequest[] questions = storedQuestions();
            surveyService.update(survey.getId(), updateRequest(questions[2], questions[0], questions[1]));

            //2. 수정되고 문항은 그대로인지 확인
            verify(surveyMapper).update(survey, UPDATED_AT);
            assertQuestionsUntouched();
        }

        @Test
        void 응답이_있는_설문에는_문항을_추가하거나_삭제할_수_없다() {
            //1. 응답이 있는 설문 준비
            UUID surveyId = respondedSurvey().getId();
            SurveyQuestionRequest[] questions = storedQuestions();

            //2. 문항을 추가하면 오류를 반환하는지 확인
            assertQuestionsNotEditable(surveyId, questions[0], questions[1], questions[2],
                    question(SurveyQuestionType.TEXT, "바라는 점", null, 4));

            //3. 문항을 삭제하면 오류를 반환하는지 확인
            assertQuestionsNotEditable(surveyId, questions[0], questions[1]);
        }

        @Test
        void 응답이_있는_설문의_문항은_유형과_내용과_정렬_순서를_변경할_수_없다() {
            //1. 응답이 있는 설문 준비
            UUID surveyId = respondedSurvey().getId();
            SurveyQuestionRequest[] questions = storedQuestions();

            //2. 유형을 변경하면 오류를 반환하는지 확인
            assertQuestionsNotEditable(surveyId, question(SurveyQuestionType.TEXT, "만족도", null, 1), questions[1],
                    questions[2]);

            //3. 내용을 변경하면 오류를 반환하는지 확인
            assertQuestionsNotEditable(surveyId, question(SurveyQuestionType.RATING, "수정한 문항", null, 1),
                    questions[1], questions[2]);

            //4. 정렬 순서를 다른 값으로 변경하면 오류를 반환하는지 확인
            assertQuestionsNotEditable(surveyId, question(SurveyQuestionType.RATING, "만족도", null, 4), questions[1],
                    questions[2]);

            //5. 두 문항의 정렬 순서를 서로 교환해도 오류를 반환하는지 확인
            assertQuestionsNotEditable(surveyId, question(SurveyQuestionType.RATING, "만족도", null, 3), questions[1],
                    question(SurveyQuestionType.TEXT, "의견", null, 1));
        }

        @Test
        void 응답이_있는_설문의_선택지는_변경할_수_없다() {
            //1. 응답이 있는 설문 준비
            UUID surveyId = respondedSurvey().getId();
            SurveyQuestionRequest[] questions = storedQuestions();

            //2. 선택지를 추가하거나 삭제하거나 순서를 변경하면 오류를 반환하는지 확인
            for (List<String> choices : List.of(List.of("실습", "강의", "교재", "질의응답"), List.of("실습", "강의"),
                    List.of("강의", "실습", "교재"))) {
                assertQuestionsNotEditable(surveyId, questions[0],
                        question(SurveyQuestionType.CHOICE, "좋았던 점", choices, 2), questions[2]);
            }
        }

        // ---------- 오류를 반환하는 경우 ----------

        @Test
        void 조회한_뒤_다른_요청이_설문을_변경하여_저장되지_않으면_문항을_그대로_두고_400이다() {
            //1. 저장하려는 시점에 다른 요청이 이미 설문을 변경한 상황 준비
            UUID surveyId = survey(UUID.randomUUID()).getId();
            when(surveyMapper.update(any(), any())).thenReturn(0);

            //2. 수정하면 오류를 반환하고 문항은 그대로인지 확인
            assertInvalidState(() -> surveyService.update(surveyId, updateRequest()), surveyId);
            assertQuestionsUntouched();
        }

        @Test
        void 필수_항목이_누락되었거나_길이와_기간과_문항_수가_올바르지_않으면_수정할_수_없다() {
            //1. 빈 요청으로 수정하면 필수 항목마다 입력 오류를 반환하는지 확인
            assertRejected(new SurveyUpdateRequest(), "title", "openAt", "closeAt", "questions");

            //2. 제목이 201자이면 오류를 반환하는지 확인
            SurveyUpdateRequest longTitle = updateRequest();
            longTitle.setTitle("가".repeat(201));
            assertRejected(longTitle, "title");

            //3. 응답 종료 일시가 응답 시작 일시와 같으면 오류를 반환하는지 확인
            SurveyUpdateRequest same = updateRequest();
            same.setCloseAt(OPEN_AT);
            assertRejected(same, "closeAt");

            //4. 문항이 없거나 51개이면 오류를 반환하는지 확인
            assertRejected(updateRequest(questions(0)), "questions");
            assertRejected(updateRequest(questions(51)), "questions");

            //5. 문항의 항목이 올바르지 않으면 오류를 반환하는지 확인
            assertRejected(updateRequest(question(null, "가".repeat(501), null, 0)), "questions[0].type",
                    "questions[0].question", "questions[0].sortOrder");
        }

        @Test
        void 응답이_있는_설문이어도_문항의_입력_오류를_먼저_반환한다() {
            //1. 응답이 있는 설문을 정렬 순서가 중복되고 선택지가 누락된 요청으로 수정
            UUID surveyId = respondedSurvey().getId();
            SurveyUpdateRequest request = updateRequest(question(SurveyQuestionType.RATING, "만족도", null, 1),
                    question(SurveyQuestionType.CHOICE, "좋았던 점", null, 1));

            //2. 상태 오류가 아니라 입력 오류를 반환하는지 확인
            assertInvalidQuestions(() -> surveyService.update(surveyId, request),
                    tuple("questions[1].choices", CommonErrorCode.COMMON_REQUIRED),
                    tuple("questions[1].sortOrder", CommonErrorCode.COMMON_DUPLICATE_VALUE));
            verify(surveyMapper, never()).update(any(), any());
        }

        @Test
        void 범위_밖의_설문은_없는_설문과_같은_404이다() {
            //1. 운영하지 않는 차수의 설문과 없는 설문을 수정하면 404인지 확인
            assertOutOfScopeNotFound(surveyId -> surveyService.update(surveyId, updateRequest()));

            //2. 저장하지 않았는지 확인
            verify(surveyMapper, never()).update(any(), any());
        }

        @Test
        void 수정_권한이_없으면_403이다() {
            //1. 수정 권한이 없는 사용자로 로그인
            UUID surveyId = survey(UUID.randomUUID()).getId();
            loginWithout(SurveyPermissions.UPDATE);

            //2. 수정하면 403인지 확인
            assertForbidden(() -> surveyService.update(surveyId, updateRequest()), SurveyPermissions.UPDATE);
        }

        /** 응답이 있고 문항이 {@link #storedQuestions()}와 같은 설문 */
        private SurveyEntity respondedSurvey() {
            SurveyEntity survey = survey(UUID.randomUUID());
            saveQuestions(survey, question(survey, SurveyQuestionType.RATING, "만족도", null, 1),
                    question(survey, SurveyQuestionType.CHOICE, "좋았던 점", "[\"실습\",\"강의\",\"교재\"]", 2),
                    question(survey, SurveyQuestionType.TEXT, "의견", null, 3));
            when(surveyResponseMapper.existsBySurveyId(survey.getId())).thenReturn(true);
            return survey;
        }

        /** 응답이 있는 설문에 저장된 것과 같은 문항 */
        private SurveyQuestionRequest[] storedQuestions() {
            return new SurveyQuestionRequest[] { question(SurveyQuestionType.RATING, "만족도", null, 1),
                    question(SurveyQuestionType.CHOICE, "좋았던 점", List.of("실습", "강의", "교재"), 2),
                    question(SurveyQuestionType.TEXT, "의견", null, 3) };
        }

        private void assertQuestionsNotEditable(UUID surveyId, SurveyQuestionRequest... questions) {
            assertInvalidState(() -> surveyService.update(surveyId, updateRequest(questions)), surveyId);
            verify(surveyMapper, never()).update(any(), any());
            assertQuestionsUntouched();
        }

        private void assertQuestionsUntouched() {
            verify(surveyMapper, never()).deleteQuestionsBySurveyId(any());
            verify(surveyMapper, never()).insertQuestion(any());
        }

        private void assertRejected(SurveyUpdateRequest request, String... fields) {
            UUID surveyId = survey(UUID.randomUUID()).getId();
            assertInvalid(() -> surveyService.update(surveyId, request), paths("update.request.", fields));
            verify(surveyMapper, never()).update(any(), any());
        }
    }

    @Nested
    @DisplayName("설문 삭제")
    class Delete {

        @Test
        void 응답이_없는_설문을_문항과_함께_삭제한다() {
            //1. 응답이 없는 설문 준비
            UUID surveyId = survey(UUID.randomUUID()).getId();

            //2. 삭제
            surveyService.delete(surveyId);

            //3. 문항을 먼저 삭제하고 설문을 삭제했는지 확인
            InOrder inOrder = inOrder(surveyMapper);
            inOrder.verify(surveyMapper).deleteQuestionsBySurveyId(surveyId);
            inOrder.verify(surveyMapper).delete(surveyId);
        }

        @Test
        void 운영자는_운영하는_차수의_설문을_삭제한다() {
            //1. 운영자로 로그인하고 운영하는 차수의 설문 준비
            login(Roles.COURSE_OPERATOR);
            UUID surveyId = survey(operatingClass()).getId();

            //2. 삭제되는지 확인
            surveyService.delete(surveyId);
            verify(surveyMapper).delete(surveyId);
        }

        @Test
        void 응답이_있는_설문은_삭제할_수_없다() {
            //1. 응답이 있는 설문 준비
            UUID surveyId = survey(UUID.randomUUID()).getId();
            when(surveyResponseMapper.existsBySurveyId(surveyId)).thenReturn(true);

            //2. 삭제하면 오류를 반환하고 설문과 문항은 그대로인지 확인
            assertInvalidState(() -> surveyService.delete(surveyId), surveyId);
            assertNothingDeleted();
        }

        @Test
        void 조회한_뒤_다른_요청이_먼저_삭제하면_404이다() {
            //1. 삭제하려는 시점에 설문이 이미 없는 상황 준비
            UUID surveyId = survey(UUID.randomUUID()).getId();
            when(surveyMapper.delete(surveyId)).thenReturn(0);

            //2. 삭제하면 없는 설문과 같은 404인지 확인
            assertNotFound(() -> surveyService.delete(surveyId), "surveyId", surveyId);
        }

        @Test
        void 범위_밖의_설문은_없는_설문과_같은_404이다() {
            //1. 운영하지 않는 차수의 설문과 없는 설문을 삭제하면 404인지 확인
            assertOutOfScopeNotFound(surveyService::delete);

            //2. 삭제하지 않았는지 확인
            assertNothingDeleted();
        }

        @Test
        void 삭제_권한이_없으면_403이다() {
            //1. 삭제 권한이 없는 사용자로 로그인
            UUID surveyId = survey(UUID.randomUUID()).getId();
            loginWithout(SurveyPermissions.DELETE);

            //2. 삭제하면 403인지 확인
            assertForbidden(() -> surveyService.delete(surveyId), SurveyPermissions.DELETE);
        }

        private void assertNothingDeleted() {
            verify(surveyMapper, never()).deleteQuestionsBySurveyId(any());
            verify(surveyMapper, never()).delete(any());
        }
    }

    @Nested
    @DisplayName("차수 개설 시 과정의 설문 복제")
    class CopyFromCourse {

        private final UUID classId = UUID.randomUUID();
        private final UUID courseId = UUID.randomUUID();

        /** MessageConfig를 띄우지 않으므로 서버의 기본 시간대를 직접 넣는다. */
        @BeforeEach
        void 차수를_개설할_권한이_있고_학습_기간은_3월_16일부터_4월_30일까지이다() {
            LocaleContextHolder.setDefaultTimeZone(TimeZone.getTimeZone("Asia/Seoul"));
            login(Roles.COURSE_MANAGER, Set.of(ClassPermissions.CREATE));
            ClassResponse courseClass = new ClassResponse();
            courseClass.setId(classId);
            courseClass.setStartDate(LocalDate.of(2026, 3, 16));
            courseClass.setEndDate(LocalDate.of(2026, 4, 30));
            when(classService.get(classId)).thenReturn(courseClass);
        }

        /** 기본 시간대는 다른 테스트가 사용하므로 삭제하지 않는다. */
        @AfterEach
        void clearTimeZone() {
            LocaleContextHolder.resetLocaleContext();
        }

        @Test
        void 과정의_설문과_문항이_차수의_설문으로_복제된다() {
            //1. 문항이 2개인 필수 설문과 문항이 1개인 설문이 있는 과정 준비
            CourseSurveyResponse satisfaction = courseSurvey("만족도 조사", true,
                    courseQuestion(SurveyQuestionType.RATING, "만족도", null, 1),
                    courseQuestion(SurveyQuestionType.CHOICE, "좋았던 점", List.of("실습", "강의"), 2));
            CourseSurveyResponse opinion = courseSurvey("의견 조사", false,
                    courseQuestion(SurveyQuestionType.TEXT, "의견", null, 1));
            courseWith(satisfaction, opinion);

            //2. 복제
            surveyService.copyFromCourse(classId, courseId);

            //3. 설문마다 차수의 설문이 새 ID로 생성되었는지 확인
            List<SurveyEntity> surveys = insertedSurveys(2);
            assertThat(surveys)
                    .extracting(SurveyEntity::getClassId, SurveyEntity::getTitle, SurveyEntity::isRequired)
                    .containsExactly(tuple(classId, "만족도 조사", true), tuple(classId, "의견 조사", false));
            assertThat(surveys).extracting(SurveyEntity::getId).doesNotContain(satisfaction.getId(), opinion.getId());

            //4. 문항이 자기 설문의 문항으로 생성되었는지 확인
            UUID satisfactionId = surveys.get(0).getId();
            UUID opinionId = surveys.get(1).getId();
            assertThat(insertedQuestions(3))
                    .extracting(SurveyQuestionEntity::getSurveyId, SurveyQuestionEntity::getType,
                            SurveyQuestionEntity::getQuestion, SurveyQuestionEntity::getChoicesJson,
                            SurveyQuestionEntity::getSortOrder)
                    .containsExactly(tuple(satisfactionId, SurveyQuestionType.RATING, "만족도", null, 1),
                            tuple(satisfactionId, SurveyQuestionType.CHOICE, "좋았던 점", "[\"실습\",\"강의\"]", 2),
                            tuple(opinionId, SurveyQuestionType.TEXT, "의견", null, 1));
        }

        @Test
        void 응답_기간은_서버의_기본_시간대로_학습_시작일_0시부터_종료일_23시_59분_59초까지이다() {
            //1. 시간대 없이 복제
            courseWith(courseSurvey("만족도 조사", false));
            surveyService.copyFromCourse(classId, courseId);

            //2. 한국 시간의 3월 16일 0시부터 4월 30일 23시 59분 59초까지인지 확인
            SurveyEntity survey = insertedSurvey();
            assertThat(survey.getOpenAt()).isEqualTo(Instant.parse("2026-03-15T15:00:00Z"));
            assertThat(survey.getCloseAt()).isEqualTo(Instant.parse("2026-04-30T14:59:59Z"));
        }

        @Test
        void 요청에_시간대가_있으면_응답_기간은_그_시간대를_기준으로_한다() {
            //1. 요청의 시간대가 뉴욕일 때 복제
            LocaleContextHolder.setTimeZone(TimeZone.getTimeZone("America/New_York"));
            courseWith(courseSurvey("만족도 조사", false));
            surveyService.copyFromCourse(classId, courseId);

            //2. 뉴욕 시간의 3월 16일 0시부터 4월 30일 23시 59분 59초까지인지 확인
            SurveyEntity survey = insertedSurvey();
            assertThat(survey.getOpenAt()).isEqualTo(Instant.parse("2026-03-16T04:00:00Z"));
            assertThat(survey.getCloseAt()).isEqualTo(Instant.parse("2026-05-01T03:59:59Z"));
        }

        @Test
        void 과정에_설문이_없으면_아무것도_저장하지_않는다() {
            //1. 설문이 없는 과정으로 복제
            courseWith();
            surveyService.copyFromCourse(classId, courseId);

            //2. 저장하지 않았는지 확인
            verify(surveyMapper, never()).insert(any());
            verify(surveyMapper, never()).insertQuestion(any());
        }

        @Test
        void 차수_ID나_과정_ID가_null이면_입력_오류를_반환한다() {
            //1. null을 넘기면 입력 오류를 반환하는지 확인
            assertInvalid(() -> surveyService.copyFromCourse(null, courseId), "copyFromCourse.classId");
            assertInvalid(() -> surveyService.copyFromCourse(classId, null), "copyFromCourse.courseId");
        }

        @Test
        void 차수_개설_권한이_없으면_403이다() {
            //1. 설문의 권한만 있는 설문 관리자로 로그인
            login(Roles.SURVEY_MANAGER);

            //2. 복제하면 403인지 확인
            assertForbidden(() -> surveyService.copyFromCourse(classId, courseId), ClassPermissions.CREATE);
        }

        private void courseWith(CourseSurveyResponse... surveys) {
            CourseResponse course = new CourseResponse();
            course.setId(courseId);
            course.setSurveys(List.of(surveys));
            when(courseService.get(courseId)).thenReturn(course);
        }

        private CourseSurveyResponse courseSurvey(String title, boolean required,
                CourseSurveyQuestionResponse... questions) {
            CourseSurveyResponse survey = new CourseSurveyResponse();
            survey.setId(UUID.randomUUID());
            survey.setTitle(title);
            survey.setRequired(required);
            survey.setQuestions(List.of(questions));
            return survey;
        }

        private CourseSurveyQuestionResponse courseQuestion(SurveyQuestionType type, String text,
                List<String> choices, int sortOrder) {
            CourseSurveyQuestionResponse question = new CourseSurveyQuestionResponse();
            question.setId(UUID.randomUUID());
            question.setType(type);
            question.setQuestion(text);
            question.setChoices(choices);
            question.setSortOrder(sortOrder);
            return question;
        }
    }

    @Nested
    @DisplayName("수료 판정의 필수 설문 조건")
    class IsRequiredAllSubmitted {

        @Test
        void 응답하지_않은_필수_설문이_없으면_충족한다() {
            //1. 응답하지 않은 필수 설문이 있는 수강 건과 없는 수강 건 준비
            UUID unsubmitted = UUID.randomUUID();
            UUID submitted = UUID.randomUUID();
            when(surveyMapper.existsRequiredUnsubmitted(unsubmitted)).thenReturn(true);

            //2. 시스템 처리로 물으면 없는 수강 건만 충족하는지 확인
            assertThat(SystemContextUtil.callAsSystem(() -> surveyService.isRequiredAllSubmitted(submitted))).isTrue();
            assertThat(SystemContextUtil.callAsSystem(() -> surveyService.isRequiredAllSubmitted(unsubmitted)))
                    .isFalse();
        }

        @Test
        void 수강_건_ID가_null이면_입력_오류를_반환한다() {
            //1. null을 넘기면 입력 오류를 반환하는지 확인
            assertInvalid(() -> SystemContextUtil.callAsSystem(() -> surveyService.isRequiredAllSubmitted(null)),
                    "isRequiredAllSubmitted.enrollmentId");
        }

        @Test
        void 사용자는_설문의_모든_권한이_있어도_403이다() {
            //1. 설문 관리자로 물으면 403인지 확인
            assertThatThrownBy(() -> surveyService.isRequiredAllSubmitted(UUID.randomUUID()))
                    .isInstanceOfSatisfying(ApiException.class, e -> {
                        assertThat(e.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                        assertThat(e.getCode()).isEqualTo(CommonErrorCode.COMMON_FORBIDDEN);
                    });
        }
    }

    // ---------- 확인 ----------

    private static void assertInvalid(ThrowingCallable call, String... paths) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ConstraintViolationException.class,
                e -> assertThat(e.getConstraintViolations()).extracting(v -> v.getPropertyPath().toString())
                        .containsExactlyInAnyOrder(paths));
    }

    private static String[] paths(String prefix, String... fields) {
        return List.of(fields).stream().map(prefix::concat).toArray(String[]::new);
    }

    /** 본문에서 검사하는 문항의 오류. 위반은 필드와 사유이다. */
    private static void assertInvalidQuestions(ThrowingCallable call, Tuple... violations) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ApiException.class, e -> {
            assertThat(e.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
            assertThat(e.getCode()).isEqualTo(CommonErrorCode.COMMON_VALIDATION_FAILED);
            assertThat(e.getViolations()).extracting(FieldViolation::field, FieldViolation::reason)
                    .containsExactly(violations);
        });
    }

    private static void assertForbidden(ThrowingCallable call, String permission) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ApiException.class, e -> {
            assertThat(e.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
            assertThat(e.getCode()).isEqualTo(CommonErrorCode.COMMON_FORBIDDEN);
            assertThat(e.getDetails()).containsEntry("permission", permission);
        });
    }

    private static void assertNotFound(ThrowingCallable call) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ApiException.class,
                e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.NOT_FOUND));
    }

    private static void assertNotFound(ThrowingCallable call, String idName, UUID id) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ApiException.class, e -> {
            assertThat(e.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
            assertThat(e.getDetails()).containsOnly(Map.entry(idName, id));
        });
    }

    private static void assertInvalidState(ThrowingCallable call, UUID surveyId) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ApiException.class, e -> {
            assertThat(e.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
            assertThat(e.getCode()).isEqualTo(CommonErrorCode.COMMON_INVALID_STATE);
            assertThat(e.getDetails()).containsEntry("surveyId", surveyId);
        });
    }

    /** 운영자에게 운영하지 않는 차수의 설문, 강사로만 지정된 차수의 설문, 없는 설문이 모두 같은 404인지 확인한다. */
    private void assertOutOfScopeNotFound(Consumer<UUID> call) {
        login(Roles.COURSE_OPERATOR);
        for (UUID surveyId : List.of(survey(UUID.randomUUID()).getId(), survey(teachingClass()).getId(),
                UUID.randomUUID())) {
            assertNotFound(() -> call.accept(surveyId), "surveyId", surveyId);
        }
    }

    private SurveyEntity insertedSurvey() {
        return insertedSurveys(1).get(0);
    }

    private List<SurveyEntity> insertedSurveys(int count) {
        ArgumentCaptor<SurveyEntity> captor = ArgumentCaptor.forClass(SurveyEntity.class);
        verify(surveyMapper, times(count)).insert(captor.capture());
        return captor.getAllValues();
    }

    private List<SurveyQuestionEntity> insertedQuestions(int count) {
        ArgumentCaptor<SurveyQuestionEntity> captor = ArgumentCaptor.forClass(SurveyQuestionEntity.class);
        verify(surveyMapper, times(count)).insertQuestion(captor.capture());
        return captor.getAllValues();
    }

    // ---------- 준비 ----------

    /** 평점 문항이 하나인 등록 요청 */
    private static SurveyCreateRequest createRequest() {
        return createRequest(questions(1));
    }

    private static SurveyCreateRequest createRequest(SurveyQuestionRequest... questions) {
        SurveyCreateRequest request = new SurveyCreateRequest();
        request.setTitle("만족도 조사");
        request.setOpenAt(OPEN_AT);
        request.setCloseAt(CLOSE_AT);
        // 비어 있는 문항(null)도 넣을 수 있게 한다
        request.setQuestions(Arrays.asList(questions));
        return request;
    }

    /** 평점 문항이 하나인 수정 요청 */
    private static SurveyUpdateRequest updateRequest() {
        return updateRequest(questions(1));
    }

    private static SurveyUpdateRequest updateRequest(SurveyQuestionRequest... questions) {
        SurveyUpdateRequest request = new SurveyUpdateRequest();
        request.setTitle("만족도 조사");
        request.setOpenAt(OPEN_AT);
        request.setCloseAt(CLOSE_AT);
        request.setQuestions(List.of(questions));
        return request;
    }

    /** 정렬 순서가 1부터 시작하는 평점 문항 */
    private static SurveyQuestionRequest[] questions(int count) {
        return IntStream.rangeClosed(1, count)
                .mapToObj(sortOrder -> question(SurveyQuestionType.RATING, "만족도", null, sortOrder))
                .toArray(SurveyQuestionRequest[]::new);
    }

    private static SurveyQuestionRequest question(SurveyQuestionType type, String text, List<String> choices,
            int sortOrder) {
        SurveyQuestionRequest question = new SurveyQuestionRequest();
        question.setType(type);
        question.setQuestion(text);
        question.setChoices(choices);
        question.setSortOrder(sortOrder);
        return question;
    }

    /** 매퍼가 반환할 설문. 수정한 뒤 다시 조회하는 설문도 함께 준비한다. */
    private SurveyEntity survey(UUID classId) {
        SurveyEntity survey = new SurveyEntity();
        survey.setClassId(classId);
        survey.setTitle("만족도 조사");
        survey.setOpenAt(OPEN_AT);
        survey.setCloseAt(CLOSE_AT);
        survey.setUpdatedAt(UPDATED_AT);
        when(surveyMapper.selectById(survey.getId())).thenReturn(survey);
        SurveyOverviewEntity overview = overview(classId, survey.getTitle());
        overview.setId(survey.getId());
        when(surveyMapper.selectOverviewById(survey.getId(), CURRENT_USER_ID)).thenReturn(overview);
        return survey;
    }

    private static SurveyOverviewEntity overview(UUID classId, String title) {
        SurveyOverviewEntity survey = new SurveyOverviewEntity();
        survey.setId(UUID.randomUUID());
        survey.setClassId(classId);
        survey.setTitle(title);
        survey.setOpenAt(OPEN_AT);
        survey.setCloseAt(CLOSE_AT);
        return survey;
    }

    private static SurveyQuestionEntity question(SurveyEntity survey, SurveyQuestionType type, String text,
            String choicesJson, int sortOrder) {
        SurveyQuestionEntity question = new SurveyQuestionEntity();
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

    /** 현재 사용자가 운영자로 지정된 차수 */
    private UUID operatingClass() {
        UUID classId = UUID.randomUUID();
        when(classService.isOperator(classId, CURRENT_USER_ID)).thenReturn(true);
        return classId;
    }

    /** 현재 사용자가 강사로만 지정된 차수 */
    private UUID teachingClass() {
        UUID classId = UUID.randomUUID();
        when(classService.isInstructor(classId, CURRENT_USER_ID)).thenReturn(true);
        when(classService.isStaff(classId, CURRENT_USER_ID)).thenReturn(true);
        return classId;
    }

    /** 현재 사용자가 수강 중이거나 수료한 차수 */
    private UUID learningClass() {
        UUID classId = UUID.randomUUID();
        when(surveyMapper.existsLearner(classId, CURRENT_USER_ID)).thenReturn(true);
        return classId;
    }

    /** 설문의 권한을 모두 가진 사용자로 로그인한다. 역할은 다룰 수 있는 범위만 정한다. */
    private static void login(String role) {
        login(role, PERMISSIONS);
    }

    /** 그 권한만 없는 설문 관리자로 로그인한다. */
    private static void loginWithout(String permission) {
        Set<String> permissions = new HashSet<>(PERMISSIONS);
        permissions.remove(permission);
        login(Roles.SURVEY_MANAGER, permissions);
    }

    private static void login(String role, Set<String> permissions) {
        CurrentUser user = new CurrentUser(CURRENT_USER_ID, "tester", List.of(), Map.of(role, permissions));
        SecurityContextHolder.getContext().setAuthentication(AuthContextLoader.authenticationOf(user));
    }
}
