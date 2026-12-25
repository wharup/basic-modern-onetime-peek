package com.example.lms.learning.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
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
import com.example.lms.SystemRunnerTestConfig;
import com.example.lms.classes.common.EnrollmentErrorCode;
import com.example.lms.classes.common.LearningActivityEvent;
import com.example.lms.classes.service.ClassChecker;
import com.example.lms.classes.service.EnrollmentChecker;
import com.example.lms.common.error.ApiException;
import com.example.lms.common.error.ApiException.FieldViolation;
import com.example.lms.common.error.CommonErrorCode;
import com.example.lms.common.error.ErrorCode;
import com.example.lms.common.file.ExportFile;
import com.example.lms.common.paging.PageQuery;
import com.example.lms.common.paging.PageResponse;
import com.example.lms.common.util.JsonUtil;
import com.example.lms.course.repository.dto.QuestionType;
import com.example.lms.learning.common.ExamErrorCode;
import com.example.lms.learning.repository.ExamAnswerMapper;
import com.example.lms.learning.repository.ExamAttemptMapper;
import com.example.lms.learning.repository.ExamMapper;
import com.example.lms.learning.repository.ExamQuestionMapper;
import com.example.lms.learning.repository.dto.AttemptStatus;
import com.example.lms.learning.repository.dto.EssayAnswerEntity;
import com.example.lms.learning.repository.dto.ExamAnswerEntity;
import com.example.lms.learning.repository.dto.ExamAnswerExportEntity;
import com.example.lms.learning.repository.dto.ExamAnswerQueryCriteria;
import com.example.lms.learning.repository.dto.ExamAttemptEntity;
import com.example.lms.learning.repository.dto.ExamAttemptOverviewEntity;
import com.example.lms.learning.repository.dto.ExamAttemptQueryCriteria;
import com.example.lms.learning.repository.dto.ExamEntity;
import com.example.lms.learning.repository.dto.ExamQuestionEntity;
import com.example.lms.learning.service.dto.ExamAnswerExportRequest;
import com.example.lms.learning.service.dto.ExamAnswerGradeRequest;
import com.example.lms.learning.service.dto.ExamAnswerGradeResponse;
import com.example.lms.learning.service.dto.ExamAnswerResponse;
import com.example.lms.learning.service.dto.ExamAnswerSaveRequest;
import com.example.lms.learning.service.dto.ExamAnswerSearchRequest;
import com.example.lms.learning.service.dto.ExamAnswerSort;
import com.example.lms.learning.service.dto.ExamAttemptExportRequest;
import com.example.lms.learning.service.dto.ExamAttemptQuestionResponse;
import com.example.lms.learning.service.dto.ExamAttemptResponse;
import com.example.lms.learning.service.dto.ExamAttemptResultResponse;
import com.example.lms.learning.service.dto.ExamAttemptSearchRequest;
import com.example.lms.learning.service.dto.ExamAttemptSort;
import com.example.lms.learning.service.dto.ExamAttemptStartRequest;
import com.example.lms.learning.service.dto.ExamAttemptSubmitResponse;
import com.example.lms.learning.service.dto.ExamResultAnswerResponse;
import com.example.lms.learning.service.dto.ExamSavedAnswerResponse;
import com.example.lms.security.AuthContextLoader;
import com.example.lms.security.CurrentUser;
import com.example.lms.security.Permissions;
import com.example.lms.security.Roles;
import com.example.lms.security.SystemRunner;

import jakarta.validation.ConstraintViolationException;

/**
 * 응시, 답안, 채점의 기능을 유스케이스별로 묶어 확인한다. 매퍼와 다른 모듈의 Checker는 목으로 대체하고, Service가 매퍼에 무엇을 넘기고
 * 응답에 무엇을 담는지를 확인한다. SQL이 거르고 정렬하는지는 {@code ExamAttemptMapperTest}와 {@code ExamAnswerMapperTest}가,
 * 겹친 요청의 처리는 {@code ExamE2ETest}가 확인한다. 권한 확인과 검증, 접근 판단도 실제로 동작한다({@link ServiceTestConfig}).
 */
@SpringJUnitConfig({ServiceTestConfig.class, SystemRunnerTestConfig.class, ExamAttemptService.class,
        ExamAccessChecker.class})
@RecordApplicationEvents
class ExamAttemptServiceTest {

    private static final UUID CURRENT_USER_ID = UUID.fromString("019b0000-0000-7000-8000-000000000001");
    private static final UUID CLASS_ID = UUID.fromString("019b0000-0000-7000-8000-000000000002");
    private static final UUID ENROLLMENT_ID = UUID.fromString("019b0000-0000-7000-8000-000000000003");

    private static final Set<String> PERMISSIONS = Set.of(Permissions.EXAM_ATTEMPT_READ,
            Permissions.EXAM_ATTEMPT_CREATE, Permissions.EXAM_ATTEMPT_UPDATE, Permissions.EXAM_ATTEMPT_EXPORT,
            Permissions.EXAM_ATTEMPT_SUBMIT,
            Permissions.EXAM_ANSWER_READ, Permissions.EXAM_ANSWER_EXPORT, Permissions.EXAM_ANSWER_GRADE);

    @Autowired
    private SystemRunner systemRunner;

    @Autowired
    private ExamAttemptService examAttemptService;

    @MockitoBean
    private ExamAttemptMapper attemptMapper;

    @MockitoBean
    private ExamAnswerMapper answerMapper;

    @MockitoBean
    private ExamMapper examMapper;

    @MockitoBean
    private ExamQuestionMapper questionMapper;

    @MockitoBean
    private ClassChecker classChecker;

    @MockitoBean
    private EnrollmentChecker enrollmentChecker;

    /** 저장된 답안. 채점은 저장한 답안을 다시 조회하므로 매퍼의 목이 저장한 것을 함께 반환하게 한다 */
    private final List<ExamAnswerEntity> savedAnswers = new ArrayList<>();

    @BeforeEach
    void 수강_중인_학습자이고_저장은_성공한다() {
        login(Roles.LEARNER);
        when(enrollmentChecker.isOwner(ENROLLMENT_ID, CURRENT_USER_ID)).thenReturn(true);
        when(enrollmentChecker.isOwnEnrolled(ENROLLMENT_ID, CURRENT_USER_ID, CLASS_ID)).thenReturn(true);
        when(attemptMapper.update(any(), any())).thenReturn(1);
        when(attemptMapper.insert(any())).thenAnswer(invocation -> {
            stub(invocation.getArgument(0));
            return 1;
        });
        when(answerMapper.insert(any())).thenAnswer(invocation -> {
            savedAnswers.add(invocation.getArgument(0));
            return 1;
        });
        when(answerMapper.selectListByAttemptId(any())).thenAnswer(invocation -> savedAnswers.stream()
                .filter(answer -> answer.getAttemptId().equals(invocation.getArgument(0))).toList());
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void ID가_null이면_입력_오류를_반환한다() {
        //1. ID에 null을 넘기면 그 파라미터의 입력 오류를 반환하는지 확인
        assertInvalid(() -> examAttemptService.start(null, startRequest()), "start.examId");
        assertInvalid(() -> examAttemptService.get(null), "get.examAttemptId");
        assertInvalid(() -> examAttemptService.saveAnswer(null, null, saveRequest("답")), "saveAnswer.examAttemptId",
                "saveAnswer.examQuestionId");
        assertInvalid(() -> examAttemptService.submit(null), "submit.examAttemptId");
        assertInvalid(() -> examAttemptService.getResult(null), "getResult.examAttemptId");
        assertInvalid(() -> examAttemptService.search(null, new ExamAttemptSearchRequest()), "search.examId");
        assertInvalid(() -> examAttemptService.export(null, new ExamAttemptExportRequest()), "export.examId");
        assertInvalid(() -> examAttemptService.searchAnswers(null, new ExamAnswerSearchRequest()),
                "searchAnswers.examId");
        assertInvalid(() -> examAttemptService.exportAnswers(null, new ExamAnswerExportRequest()),
                "exportAnswers.examId");
        assertInvalid(() -> examAttemptService.gradeAnswer(null, gradeRequest(10)), "gradeAnswer.examAnswerId");

        //2. 시스템 처리도 같은지 확인
        systemRunner.run(() -> assertInvalid(() -> examAttemptService.submitExpired(null),
                "submitExpired.examAttemptId"));
    }

    @Nested
    @DisplayName("시험 응시 시작")
    class Start {

        @Test
        void 응시를_시작하면_진행_중인_응시가_생성된다() {
            //1. 응시한 적이 없는 시험의 응시 시작
            ExamEntity exam = exam();
            Instant before = Instant.now();
            ExamAttemptResponse response = start(exam);

            //2. 첫 회차가 진행 중으로 저장되었는지 확인
            ExamAttemptEntity saved = savedAttempt();
            assertThat(saved.getExamId()).isEqualTo(exam.getId());
            assertThat(saved.getEnrollmentId()).isEqualTo(ENROLLMENT_ID);
            assertThat(saved.getAttemptNo()).isEqualTo(1);
            assertThat(saved.getStatus()).isEqualTo(AttemptStatus.IN_PROGRESS);
            assertThat(saved.getId()).isNotNull();
            assertThat(saved.getStartedAt()).isBetween(before, Instant.now());
            assertThat(saved.getUpdatedAt()).isEqualTo(saved.getStartedAt());
            assertThat(saved.getScore()).isNull();
            assertThat(saved.getPassed()).isNull();
            assertThat(saved.getSubmittedAt()).isNull();

            //3. 저장한 응시를 반환하는지 확인
            assertAttempt(response, saved);
            assertThat(response.getSavedAnswers()).isNull();
        }

        @Test
        void 종료_시각은_제한_시간과_응시_종료_일시_가운데_빠른_쪽이다() {
            //1. 제한 시간이 30분이고 응시 종료까지 1시간이면 시작하고 30분 뒤인지 확인
            ExamEntity exam = exam();
            ExamAttemptResponse response = start(exam);
            assertThat(response.getExpiresAt()).isEqualTo(response.getStartedAt().plus(30, ChronoUnit.MINUTES));

            //2. 응시 종료까지 10분이면 응시 종료 일시인지 확인
            exam.setCloseAt(Instant.now().plus(10, ChronoUnit.MINUTES));
            assertThat(start(exam).getExpiresAt()).isEqualTo(exam.getCloseAt());
        }

        @Test
        void 정답을_제외한_문항이_함께_조회된다() {
            //1. 유형이 다른 문항이 있는 시험의 응시 시작
            ExamEntity exam = exam();
            ExamQuestionEntity multiple = multiple("2", 30);
            ExamQuestionEntity shortAnswer = shortAnswer("숨겨야 하는 정답", 70);
            questions(exam, multiple, shortAnswer);
            ExamAttemptResponse response = start(exam);

            //2. 매퍼가 준 순서대로 문항이 담겼는지 확인
            assertQuestions(response, multiple, shortAnswer);

            //3. 응답의 어디에도 정답이 없는지 확인
            assertThat(JsonUtil.toJson(response)).doesNotContain("숨겨야 하는 정답", "\"answer\"");
        }

        @Test
        void 이전_응시를_제출했고_횟수가_남았으면_다음_회차로_다시_응시한다() {
            //1. 최대 2회인 시험에 한 번 응시해 합격한 상태에서 응시 시작
            ExamEntity exam = exam();
            attempts(exam, attempt(exam, AttemptStatus.GRADED));
            assertThat(start(exam).getAttemptNo()).isEqualTo(2);
        }

        @Test
        void 종료_시각이_지난_진행_중인_응시는_자동_제출하고_새_응시를_시작한다(ApplicationEvents events) {
            //1. 정답을 저장하고 종료 시각이 지난 응시 준비
            ExamEntity exam = exam();
            ExamQuestionEntity question = multiple("2", 100);
            questions(exam, question);
            ExamAttemptEntity expired = expiredAttempt(exam);
            answer(expired, question, "2");
            attempts(exam, expired);

            //2. 새 응시 시작. 자동 제출한 응시도 횟수에 포함해 2회차이다
            assertThat(start(exam).getAttemptNo()).isEqualTo(2);

            //3. 남아 있던 응시가 저장된 답안으로 채점되고 수료 판정을 요청했는지 확인
            assertGraded(expired, 100, true);
            assertThat(expired.getSubmittedAt()).isEqualTo(expired.getExpiresAt());
            assertCompletionRequested(events);
        }

        // ---------- 응시할 수 없는 상태이면 오류를 반환한다 ----------

        @Test
        void 응시_기간이_아니면_시작할_수_없다() {
            //1. 응시 시작 일시 전이면 오류를 반환하는지 확인
            ExamEntity notYet = exam();
            notYet.setOpenAt(Instant.now().plus(1, ChronoUnit.MINUTES));
            assertNotOpen(notYet);

            //2. 응시 종료 일시가 지났으면 오류를 반환하는지 확인
            ExamEntity closed = exam();
            closed.setCloseAt(Instant.now().minusSeconds(1));
            assertNotOpen(closed);
            assertNotStarted();
        }

        @Test
        void 응시_횟수를_모두_사용했으면_시작할_수_없다() {
            //1. 최대 2회인 시험에 두 번 응시한 경우
            ExamEntity exam = exam();
            attempts(exam, attempt(exam, AttemptStatus.GRADED), attempt(exam, AttemptStatus.SUBMITTED));
            assertRejected(() -> start(exam), ExamErrorCode.EXAM_ATTEMPT_LIMIT_EXCEEDED,
                    Map.of("examId", exam.getId(), "maxAttempts", 2));

            //2. 마지막 회차의 종료 시각이 지난 경우도 같은지 확인
            attempts(exam, attempt(exam, AttemptStatus.GRADED), expiredAttempt(exam));
            assertRejected(() -> start(exam), ExamErrorCode.EXAM_ATTEMPT_LIMIT_EXCEEDED,
                    Map.of("examId", exam.getId(), "maxAttempts", 2));
            assertNotStarted();
        }

        @Test
        void 진행_중인_응시가_있으면_시작할_수_없고_그_응시의_ID를_응답에_포함한다() {
            //1. 마지막 회차를 진행 중이면 횟수 초과가 아니라 진행 중이라는 오류인지 확인
            ExamEntity exam = exam();
            ExamAttemptEntity running = attempt(exam, AttemptStatus.IN_PROGRESS);
            attempts(exam, attempt(exam, AttemptStatus.GRADED), running);
            assertInvalidState(() -> start(exam), "examAttemptId", running.getId());
            assertNotStarted();
        }

        @Test
        void 수강_중이_아닌_수강_건으로는_시작할_수_없다() {
            //1. 수료, 만료, 취소되어 수강 중이 아닌 본인의 수강 건
            when(enrollmentChecker.isOwnEnrolled(ENROLLMENT_ID, CURRENT_USER_ID, CLASS_ID)).thenReturn(false);
            assertRejected(() -> start(exam()), EnrollmentErrorCode.ENROLLMENT_NOT_ENROLLED,
                    Map.of("enrollmentId", ENROLLMENT_ID));
            assertNotStarted();
        }

        @Test
        void 종료_시각이_지난_응시의_자동_제출로_수료했으면_시작할_수_없다() {
            //1. 처음에는 수강 중이었으나 자동 제출한 뒤에는 수강 중이 아닌 상황 준비
            ExamEntity exam = exam();
            attempts(exam, expiredAttempt(exam));
            when(enrollmentChecker.isOwnEnrolled(ENROLLMENT_ID, CURRENT_USER_ID, CLASS_ID)).thenReturn(true, false);

            //2. 시작하면 오류를 반환하고 새 응시를 저장하지 않는지 확인
            assertRejected(() -> start(exam), EnrollmentErrorCode.ENROLLMENT_NOT_ENROLLED,
                    Map.of("enrollmentId", ENROLLMENT_ID));
            assertNotStarted();
        }

        @Test
        void 수강_건_ID가_누락된_경우_오류를_반환한다() {
            //1. enrollmentId가 없는 요청
            assertInvalid(() -> examAttemptService.start(exam().getId(), new ExamAttemptStartRequest()),
                    "start.request.enrollmentId");
        }

        // ---------- 권한이나 본인의 범위를 벗어나면 오류를 반환한다 ----------

        @Test
        void 다른_사용자의_수강_건은_없는_수강_건과_같은_404이다() {
            //1. 본인의 것이 아닌 수강 건
            when(enrollmentChecker.isOwner(ENROLLMENT_ID, CURRENT_USER_ID)).thenReturn(false);
            assertNotFound(() -> start(exam()), "enrollmentId", ENROLLMENT_ID);
            assertNotStarted();
        }

        @Test
        void 수강_건의_차수에_속하지_않는_시험은_없는_시험과_같은_404이다() {
            //1. 수강 중이 아니어도 수강 상태보다 먼저 404인지 확인
            when(enrollmentChecker.isOwnEnrolled(ENROLLMENT_ID, CURRENT_USER_ID, CLASS_ID)).thenReturn(false);
            UUID examId = UUID.randomUUID();
            assertNotFound(() -> examAttemptService.start(examId, startRequest()), "examId", examId);
            assertNotStarted();
        }

        @Test
        void 응시_권한이_없으면_403이다() {
            //1. 응시 권한이 없는 사용자로 로그인
            loginWithout(Permissions.EXAM_ATTEMPT_CREATE);

            //2. 시작하면 403인지 확인
            assertForbidden(() -> start(exam()), Permissions.EXAM_ATTEMPT_CREATE);
        }

        private ExamAttemptResponse start(ExamEntity exam) {
            return examAttemptService.start(exam.getId(), startRequest());
        }

        /** 이 수강 건이 이 시험에 응시한 기록 */
        private void attempts(ExamEntity exam, ExamAttemptEntity... attempts) {
            when(attemptMapper.selectListByExamIdAndEnrollmentId(exam.getId(), ENROLLMENT_ID))
                    .thenReturn(List.of(attempts));
        }

        private ExamAttemptEntity savedAttempt() {
            ArgumentCaptor<ExamAttemptEntity> captor = ArgumentCaptor.forClass(ExamAttemptEntity.class);
            verify(attemptMapper).insert(captor.capture());
            return captor.getValue();
        }

        private void assertNotOpen(ExamEntity exam) {
            assertRejected(() -> start(exam), ExamErrorCode.EXAM_NOT_OPEN,
                    Map.of("examId", exam.getId(), "openAt", exam.getOpenAt(), "closeAt", exam.getCloseAt()));
        }

        private void assertNotStarted() {
            verify(attemptMapper, never()).insert(any());
        }
    }

    @Nested
    @DisplayName("응시 정보 조회")
    class Get {

        @Test
        void 응시_정보와_정답을_제외한_문항과_저장한_답안이_조회된다() {
            //1. 세 문항 가운데 둘에만 답한 진행 중인 응시 준비. 답안은 문항의 순서와 다르게 저장한다
            ExamEntity exam = exam();
            ExamQuestionEntity first = multiple("2", 30);
            ExamQuestionEntity unanswered = shortAnswer("숨겨야 하는 정답", 30);
            ExamQuestionEntity third = essay(40);
            questions(exam, first, unanswered, third);
            ExamAttemptEntity attempt = attempt(exam, AttemptStatus.IN_PROGRESS);
            answer(attempt, third, "서술");
            answer(attempt, first, "1");

            //2. 응시와 문항이 담겼는지 확인
            ExamAttemptResponse response = examAttemptService.get(attempt.getId());
            assertAttempt(response, attempt);
            assertQuestions(response, first, unanswered, third);

            //3. 답한 문항의 답안만 문항의 순서대로 담겼는지 확인
            assertThat(response.getSavedAnswers())
                    .extracting(ExamSavedAnswerResponse::getExamQuestionId, ExamSavedAnswerResponse::getAnswerText)
                    .containsExactly(tuple(first.getId(), "1"), tuple(third.getId(), "서술"));

            //4. 응답의 어디에도 정답이 없는지 확인
            assertThat(JsonUtil.toJson(response)).doesNotContain("숨겨야 하는 정답", "\"answer\"");
        }

        @Test
        void 제출한_응시도_점수와_함께_조회된다() {
            //1. 답하지 않은 문항에 빈 답안이 저장된 채점 완료 응시 준비
            ExamEntity exam = exam();
            ExamQuestionEntity question = multiple("2", 100);
            questions(exam, question);
            ExamAttemptEntity attempt = gradedAttempt(exam, 0, false);
            answer(attempt, question, null);

            //2. 점수와 제출 일시가 조회되고 답하지 않은 문항의 답안은 없는지 확인
            ExamAttemptResponse response = examAttemptService.get(attempt.getId());
            assertAttempt(response, attempt);
            assertThat(response.getStatus()).isEqualTo(AttemptStatus.GRADED);
            assertThat(response.getSavedAnswers()).isEmpty();
        }

        @Test
        void 다른_사용자의_응시는_없는_응시와_같은_404이다() {
            //1. 다른 사용자의 응시와 없는 응시가 모두 404인지 확인
            assertOthersNotFound(examAttemptService::get);

            //2. 담당하는 차수의 응시도 응시자 본인이 아니면 404인지 확인
            UUID attemptId = attempt(exam(), AttemptStatus.IN_PROGRESS).getId();
            loginAsInstructor();
            assertNotFound(() -> examAttemptService.get(attemptId), "examAttemptId", attemptId);
            loginAsManager();
            assertNotFound(() -> examAttemptService.get(attemptId), "examAttemptId", attemptId);
        }

        @Test
        void 조회_권한이_없으면_403이다() {
            //1. 조회 권한이 없는 사용자로 로그인
            loginWithout(Permissions.EXAM_ATTEMPT_READ);

            //2. 조회하면 403인지 확인
            assertForbidden(() -> examAttemptService.get(UUID.randomUUID()), Permissions.EXAM_ATTEMPT_READ);
        }
    }

    @Nested
    @DisplayName("답안 임시 저장")
    class SaveAnswer {

        @Test
        void 문항의_답안을_저장한다() {
            //1. 유형이 다른 문항마다 답안 저장. 앞뒤 공백은 제거한다
            ExamEntity exam = exam();
            ExamQuestionEntity multiple = multiple("2", 30);
            ExamQuestionEntity shortAnswer = shortAnswer("서울", 30);
            ExamQuestionEntity essay = essay(40);
            questions(exam, multiple, shortAnswer, essay);
            UUID attemptId = attempt(exam, AttemptStatus.IN_PROGRESS).getId();
            Instant before = Instant.now();
            examAttemptService.saveAnswer(attemptId, multiple.getId(), saveRequest("1"));
            examAttemptService.saveAnswer(attemptId, shortAnswer.getId(), saveRequest(" 부산 "));
            examAttemptService.saveAnswer(attemptId, essay.getId(), saveRequest("서술"));

            //2. 채점하지 않은 답안으로 저장되었는지 확인
            assertThat(savedAnswers).extracting(ExamAnswerEntity::getAttemptId, ExamAnswerEntity::getQuestionId,
                            ExamAnswerEntity::getAnswerText, ExamAnswerEntity::getCorrect, ExamAnswerEntity::getScore)
                    .containsExactly(tuple(attemptId, multiple.getId(), "1", null, null),
                            tuple(attemptId, shortAnswer.getId(), "부산", null, null),
                            tuple(attemptId, essay.getId(), "서술", null, null));

            //3. 답안마다 다른 ID를 생성하고 저장 일시와 수정 일시에 같은 시각을 넣었는지 확인
            assertThat(savedAnswers).extracting(ExamAnswerEntity::getId).doesNotContainNull().doesNotHaveDuplicates();
            assertThat(savedAnswers).allSatisfy(saved -> {
                assertThat(saved.getAnsweredAt()).isBetween(before, Instant.now());
                assertThat(saved.getUpdatedAt()).isEqualTo(saved.getAnsweredAt());
            });
        }

        @Test
        void 같은_문항에_다시_저장하면_답안이_교체된다() {
            //1. 답안 1을 저장한 응시 준비
            ExamEntity exam = exam();
            ExamQuestionEntity question = multiple("2", 100);
            questions(exam, question);
            ExamAttemptEntity attempt = attempt(exam, AttemptStatus.IN_PROGRESS);
            ExamAnswerEntity answer = answer(attempt, question, "1");
            Instant before = Instant.now().minusSeconds(60);
            answer.setAnsweredAt(before);

            //2. 답안 2를 저장하면 새 답안을 추가하지 않고 답안과 저장 일시가 변경되는지 확인
            examAttemptService.saveAnswer(attempt.getId(), question.getId(), saveRequest("2"));
            verify(answerMapper).update(answer);
            verify(answerMapper, never()).insert(any());
            assertThat(answer.getAnswerText()).isEqualTo("2");
            assertThat(answer.getAnsweredAt()).isAfter(before);
        }

        // ---------- 답안의 형식이 올바르지 않으면 오류를 반환한다 ----------

        @Test
        void 답안이_누락되었거나_공백뿐이거나_5000자를_초과하면_저장할_수_없다() {
            //1. 누락, 공백, 5,001자는 오류를 반환하는지 확인
            ExamEntity exam = exam();
            ExamQuestionEntity essay = essay(100);
            questions(exam, essay);
            UUID attemptId = attempt(exam, AttemptStatus.IN_PROGRESS).getId();
            for (String answerText : new String[] { null, " ", "가".repeat(5001) }) {
                assertInvalid(() -> examAttemptService.saveAnswer(attemptId, essay.getId(), saveRequest(answerText)),
                        "saveAnswer.request.answerText");
            }
            assertNotSaved();

            //2. 서술형은 5,000자까지 저장되는지 확인
            examAttemptService.saveAnswer(attemptId, essay.getId(), saveRequest("가".repeat(5000)));
            assertThat(savedAnswers).hasSize(1);
        }

        @Test
        void 객관식_답안이_선택지의_번호가_아니면_저장할_수_없다() {
            //1. 선택지가 2개인 문항에 0, 3, 글자를 저장하면 오류를 반환하는지 확인
            ExamEntity exam = exam();
            ExamQuestionEntity question = multiple("2", 100);
            questions(exam, question);
            UUID attemptId = attempt(exam, AttemptStatus.IN_PROGRESS).getId();
            for (String answerText : List.of("0", "3", "가")) {
                assertViolation(() -> examAttemptService.saveAnswer(attemptId, question.getId(),
                        saveRequest(answerText)), "answerText", CommonErrorCode.COMMON_NOT_ALLOWED_VALUE);
            }
            assertNotSaved();
        }

        @Test
        void 단답_답안이_500자를_초과하면_저장할_수_없다() {
            //1. 501자는 오류를 반환하는지 확인
            ExamEntity exam = exam();
            ExamQuestionEntity question = shortAnswer("서울", 100);
            questions(exam, question);
            UUID attemptId = attempt(exam, AttemptStatus.IN_PROGRESS).getId();
            assertViolation(() -> examAttemptService.saveAnswer(attemptId, question.getId(),
                    saveRequest("가".repeat(501))), "answerText", CommonErrorCode.COMMON_SIZE);
            assertNotSaved();

            //2. 500자는 저장되는지 확인
            examAttemptService.saveAnswer(attemptId, question.getId(), saveRequest("가".repeat(500)));
            assertThat(savedAnswers).hasSize(1);
        }

        // ---------- 저장할 수 없는 상태이면 오류를 반환한다 ----------

        @Test
        void 제출한_응시에는_저장할_수_없다() {
            //1. 제출된 응시와 채점이 완료된 응시는 오류를 반환하는지 확인
            ExamEntity exam = exam();
            ExamQuestionEntity question = multiple("2", 100);
            questions(exam, question);
            for (AttemptStatus status : List.of(AttemptStatus.SUBMITTED, AttemptStatus.GRADED)) {
                UUID attemptId = attempt(exam, status).getId();
                assertInvalidState(() -> examAttemptService.saveAnswer(attemptId, question.getId(), saveRequest("1")),
                        "examAttemptId", attemptId);
            }
            assertNotSaved();
        }

        @Test
        void 조회한_뒤_다른_요청이_제출한_응시에는_저장할_수_없다() {
            //1. 조회할 때는 진행 중이고 잠근 뒤에는 제출된 응시 준비
            ExamEntity exam = exam();
            ExamQuestionEntity question = multiple("2", 100);
            questions(exam, question);
            ExamAttemptEntity attempt = attempt(exam, AttemptStatus.IN_PROGRESS);
            ExamAttemptEntity submitted = attempt(exam, AttemptStatus.SUBMITTED);
            when(attemptMapper.selectByIdForUpdate(attempt.getId())).thenReturn(submitted);

            //2. 잠근 뒤의 상태로 판단하는지 확인
            assertInvalidState(() -> examAttemptService.saveAnswer(attempt.getId(), question.getId(),
                    saveRequest("1")), "examAttemptId", attempt.getId());
            assertNotSaved();
        }

        @Test
        void 종료_시각이_지났으면_저장할_수_없다() {
            //1. 종료 시각이 지난 진행 중인 응시에 저장하면 오류를 반환하는지 확인
            ExamEntity exam = exam();
            ExamQuestionEntity question = multiple("2", 100);
            questions(exam, question);
            ExamAttemptEntity attempt = expiredAttempt(exam);
            assertRejected(() -> examAttemptService.saveAnswer(attempt.getId(), question.getId(), saveRequest("1")),
                    ExamErrorCode.EXAM_ATTEMPT_EXPIRED,
                    Map.of("examAttemptId", attempt.getId(), "expiresAt", attempt.getExpiresAt()));
            assertNotSaved();
        }

        // ---------- 권한이나 본인의 범위를 벗어나면 오류를 반환한다 ----------

        @Test
        void 다른_사용자의_응시는_없는_응시와_같은_404이다() {
            //1. 다른 사용자의 응시와 없는 응시가 모두 404이고 응시를 잠그지 않는지 확인
            assertOthersNotFound(
                    attemptId -> examAttemptService.saveAnswer(attemptId, UUID.randomUUID(), saveRequest("1")));
            verify(attemptMapper, never()).selectByIdForUpdate(any());
        }

        @Test
        void 다른_시험의_문항은_없는_문항과_같은_404이다() {
            //1. 다른 시험의 문항 준비
            ExamQuestionEntity others = multiple("2", 100);
            questions(exam(), others);

            //2. 이미 제출한 응시여도 상태보다 먼저 404인지 확인
            UUID attemptId = attempt(exam(), AttemptStatus.GRADED).getId();
            for (UUID questionId : List.of(others.getId(), UUID.randomUUID())) {
                assertNotFound(() -> examAttemptService.saveAnswer(attemptId, questionId, saveRequest("1")),
                        "examQuestionId", questionId);
            }
            assertNotSaved();
        }

        @Test
        void 저장_권한이_없으면_403이다() {
            //1. 저장 권한이 없는 사용자로 로그인
            loginWithout(Permissions.EXAM_ATTEMPT_UPDATE);

            //2. 저장하면 403인지 확인
            assertForbidden(() -> examAttemptService.saveAnswer(UUID.randomUUID(), UUID.randomUUID(),
                    saveRequest("1")), Permissions.EXAM_ATTEMPT_UPDATE);
        }

        private void assertNotSaved() {
            verify(answerMapper, never()).insert(any());
            verify(answerMapper, never()).update(any());
        }
    }

    @Nested
    @DisplayName("시험 제출")
    class Submit {

        @Test
        void 객관식과_단답을_자동_채점하고_답하지_않은_문항은_0점이다() {
            //1. 정답, 오답, 앞뒤 공백과 대소문자만 다른 단답, 답하지 않은 문항이 있는 응시 준비
            ExamEntity exam = exam();
            ExamQuestionEntity right = multiple("2", 10);
            ExamQuestionEntity wrong = multiple("2", 20);
            ExamQuestionEntity word = shortAnswer("Seoul", 30);
            ExamQuestionEntity unanswered = shortAnswer("부산", 40);
            questions(exam, right, wrong, word, unanswered);
            ExamAttemptEntity attempt = attempt(exam, AttemptStatus.IN_PROGRESS);
            answer(attempt, right, "2");
            answer(attempt, wrong, "1");
            answer(attempt, word, " SEOUL ");

            //2. 제출
            Instant before = Instant.now();
            examAttemptService.submit(attempt.getId());

            //3. 문항마다 정답 여부와 점수가 저장되었는지 확인. 답하지 않은 문항에는 빈 답안이 저장된다
            assertThat(savedAnswers).extracting(ExamAnswerEntity::getQuestionId, ExamAnswerEntity::getAnswerText,
                            ExamAnswerEntity::getCorrect, ExamAnswerEntity::getScore)
                    .containsExactly(tuple(right.getId(), "2", true, 10), tuple(wrong.getId(), "1", false, 0),
                            tuple(word.getId(), " SEOUL ", true, 30), tuple(unanswered.getId(), null, false, 0));
            for (ExamAnswerEntity answered : savedAnswers.subList(0, 3)) {
                verify(answerMapper).update(answered);
            }
            ExamAnswerEntity empty = savedAnswers.get(3);
            verify(answerMapper).insert(empty);

            //4. 빈 답안에 ID를 생성하고 저장 일시와 수정 일시에 같은 시각을 넣었는지 확인
            assertThat(empty.getId()).isNotNull();
            assertThat(empty.getAnsweredAt()).isBetween(before, Instant.now());
            assertThat(empty.getUpdatedAt()).isEqualTo(empty.getAnsweredAt());
        }

        @Test
        void 저장된_객관식_답안이_숫자가_아니면_오류_없이_오답으로_채점한다() {
            //1. 저장할 때의 형식 검사를 거치지 않은 답안이 있는 응시 준비
            ExamEntity exam = exam();
            ExamQuestionEntity broken = multiple("2", 40);
            ExamQuestionEntity right = multiple("2", 60);
            questions(exam, broken, right);
            ExamAttemptEntity attempt = attempt(exam, AttemptStatus.IN_PROGRESS);
            ExamAnswerEntity brokenAnswer = answer(attempt, broken, "나");
            answer(attempt, right, "2");

            //2. 제출하면 그 문항만 0점이고 점수가 확정되는지 확인
            examAttemptService.submit(attempt.getId());
            assertThat(brokenAnswer.getCorrect()).isFalse();
            assertThat(brokenAnswer.getScore()).isZero();
            assertGraded(attempt, 60, false);
        }

        @Test
        void 서술형이_없으면_점수와_합격_여부를_확정하고_수료_판정을_요청한다(ApplicationEvents events) {
            //1. 배점이 30, 70인 문항 가운데 70점을 얻는 응시 준비. 합격 점수는 70이다
            ExamAttemptEntity attempt = attemptWith70Points(exam());

            //2. 제출
            Instant before = Instant.now();
            ExamAttemptSubmitResponse response = examAttemptService.submit(attempt.getId());

            //3. 합격 점수와 같으므로 합격으로 확정되고 제출 일시가 남았는지 확인
            assertGraded(attempt, 70, true);
            assertThat(attempt.getSubmittedAt()).isBetween(before, Instant.now());
            assertThat(response.getExamAttemptId()).isEqualTo(attempt.getId());
            assertThat(response.getStatus()).isEqualTo(AttemptStatus.GRADED);
            assertThat(response.getScore()).isEqualTo(70);
            assertThat(response.getPassed()).isTrue();

            //4. 그 수강 건의 수료 판정을 한 번 요청했는지 확인
            assertCompletionRequested(events);
        }

        @Test
        void 점수가_합격_점수보다_낮으면_불합격이다() {
            //1. 합격 점수가 71인 시험에서 70점을 얻는 응시 제출
            ExamEntity exam = exam();
            exam.setPassScore(71);
            ExamAttemptEntity attempt = attemptWith70Points(exam);
            examAttemptService.submit(attempt.getId());

            //2. 불합격으로 확정되었는지 확인
            assertGraded(attempt, 70, false);
        }

        @Test
        void 점수는_총_배점의_백분율이고_소수점_아래를_버린다() {
            //1. 배점이 같은 세 문항 가운데 둘이 정답인 응시 제출
            ExamEntity exam = exam();
            ExamQuestionEntity[] questions = { multiple("2", 10), multiple("2", 10), multiple("2", 10) };
            questions(exam, questions);
            ExamAttemptEntity attempt = attempt(exam, AttemptStatus.IN_PROGRESS);
            answer(attempt, questions[0], "2");
            answer(attempt, questions[1], "2");
            answer(attempt, questions[2], "1");
            examAttemptService.submit(attempt.getId());

            //2. 66.6이 66으로 저장되었는지 확인
            assertThat(attempt.getScore()).isEqualTo(66);
        }

        @Test
        void 서술형_답안이_있으면_제출_상태로_두고_채점을_기다린다(ApplicationEvents events) {
            //1. 객관식과 서술형에 답한 응시 준비
            ExamEntity exam = exam();
            ExamQuestionEntity question = multiple("2", 50);
            ExamQuestionEntity essay = essay(50);
            questions(exam, question, essay);
            ExamAttemptEntity attempt = attempt(exam, AttemptStatus.IN_PROGRESS);
            ExamAnswerEntity answer = answer(attempt, question, "2");
            ExamAnswerEntity essayAnswer = answer(attempt, essay, "서술");

            //2. 제출하면 점수와 합격 여부가 null인 제출 상태인지 확인
            ExamAttemptSubmitResponse response = examAttemptService.submit(attempt.getId());
            assertThat(response.getStatus()).isEqualTo(AttemptStatus.SUBMITTED);
            assertThat(response.getScore()).isNull();
            assertThat(response.getPassed()).isNull();
            assertThat(attempt.getSubmittedAt()).isNotNull();

            //3. 객관식은 채점되고 서술형은 채점되지 않았는지 확인
            assertThat(answer.getScore()).isEqualTo(50);
            assertThat(essayAnswer.getScore()).isNull();
            assertThat(essayAnswer.getCorrect()).isNull();

            //4. 확정되지 않았으므로 수료 판정을 요청하지 않았는지 확인
            assertThat(events.stream(LearningActivityEvent.class)).isEmpty();
        }

        @Test
        void 서술형에_모두_답하지_않았으면_0점으로_처리하고_확정한다() {
            //1. 객관식에만 답한 응시 제출
            ExamEntity exam = exam();
            ExamQuestionEntity question = multiple("2", 50);
            ExamQuestionEntity essay = essay(50);
            questions(exam, question, essay);
            ExamAttemptEntity attempt = attempt(exam, AttemptStatus.IN_PROGRESS);
            answer(attempt, question, "2");
            examAttemptService.submit(attempt.getId());

            //2. 서술형이 정답 여부 없이 0점인 빈 답안으로 저장되고 확정되었는지 확인
            ExamAnswerEntity essayAnswer = savedAnswers.get(1);
            assertThat(essayAnswer.getQuestionId()).isEqualTo(essay.getId());
            assertThat(essayAnswer.getAnswerText()).isNull();
            assertThat(essayAnswer.getCorrect()).isNull();
            assertThat(essayAnswer.getScore()).isZero();
            assertGraded(attempt, 50, false);
        }

        @Test
        void 종료_시각이_지난_뒤에도_저장된_답안으로_제출되고_제출_일시는_종료_시각이다() {
            //1. 정답을 저장하고 종료 시각이 지난 응시 제출
            ExamEntity exam = exam();
            ExamQuestionEntity question = multiple("2", 100);
            questions(exam, question);
            ExamAttemptEntity attempt = expiredAttempt(exam);
            answer(attempt, question, "2");
            examAttemptService.submit(attempt.getId());

            //2. 저장된 답안으로 채점되고 제출 일시가 종료 시각인지 확인
            assertGraded(attempt, 100, true);
            assertThat(attempt.getSubmittedAt()).isEqualTo(attempt.getExpiresAt());
        }

        // ---------- 제출할 수 없는 상태이면 오류를 반환한다 ----------

        @Test
        void 이미_제출한_응시는_다시_제출할_수_없다() {
            //1. 제출된 응시와 채점이 완료된 응시는 오류를 반환하는지 확인
            for (AttemptStatus status : List.of(AttemptStatus.SUBMITTED, AttemptStatus.GRADED)) {
                UUID attemptId = attempt(exam(), status).getId();
                assertInvalidState(() -> examAttemptService.submit(attemptId), "examAttemptId", attemptId);
            }
            verify(attemptMapper, never()).update(any(), any());
        }

        @Test
        void 조회한_뒤_다른_요청이_제출했으면_채점하지_않고_400이다(ApplicationEvents events) {
            //1. 답안이 있는 응시가 조회한 뒤 제출되어 저장되지 않는 상황 준비
            ExamAttemptEntity attempt = attemptWith70Points(exam());
            when(attemptMapper.update(attempt, AttemptStatus.IN_PROGRESS)).thenReturn(0);

            //2. 오류를 반환하고 답안의 채점과 수료 판정이 두 번 처리되지 않는지 확인
            assertInvalidState(() -> examAttemptService.submit(attempt.getId()), "examAttemptId", attempt.getId());
            assertNotGraded(events);
        }

        // ---------- 권한이나 본인의 범위를 벗어나면 오류를 반환한다 ----------

        @Test
        void 다른_사용자의_응시는_없는_응시와_같은_404이다() {
            //1. 다른 사용자의 응시와 없는 응시가 모두 404인지 확인
            assertOthersNotFound(examAttemptService::submit);
            verify(attemptMapper, never()).update(any(), any());
        }

        @Test
        void 제출_권한이_없으면_403이다() {
            //1. 제출 권한이 없는 사용자로 로그인
            loginWithout(Permissions.EXAM_ATTEMPT_SUBMIT);

            //2. 제출하면 403인지 확인
            assertForbidden(() -> examAttemptService.submit(UUID.randomUUID()), Permissions.EXAM_ATTEMPT_SUBMIT);
        }
    }

    @Nested
    @DisplayName("시험 시간 만료 자동 제출")
    class SubmitExpired {

        @BeforeEach
        void 로그인한_사용자는_없다() {
            SecurityContextHolder.clearContext();
        }

        @Test
        void 종료_시각이_지난_응시를_저장된_답안으로_제출하고_확정한다(ApplicationEvents events) {
            //1. 답안을 저장하고 종료 시각이 지난 응시 준비
            ExamAttemptEntity attempt = attemptWith70Points(exam());
            attempt.setExpiresAt(Instant.now().minusSeconds(1));

            //2. 사용자 없이 시스템 계정으로 처리
            submitExpired(attempt);

            //3. 확정되고 제출 일시가 종료 시각이며 수료 판정을 요청했는지 확인
            assertGraded(attempt, 70, true);
            assertThat(attempt.getSubmittedAt()).isEqualTo(attempt.getExpiresAt());
            assertCompletionRequested(events);
        }

        @Test
        void 서술형_답안이_있으면_제출_상태로_두고_채점을_기다린다(ApplicationEvents events) {
            //1. 서술형에 답하고 종료 시각이 지난 응시 처리
            ExamEntity exam = exam();
            ExamQuestionEntity essay = essay(100);
            questions(exam, essay);
            ExamAttemptEntity attempt = expiredAttempt(exam);
            answer(attempt, essay, "서술");
            submitExpired(attempt);

            //2. 제출 상태이고 점수가 없으며 수료 판정을 요청하지 않았는지 확인
            assertThat(attempt.getStatus()).isEqualTo(AttemptStatus.SUBMITTED);
            assertThat(attempt.getScore()).isNull();
            assertThat(events.stream(LearningActivityEvent.class)).isEmpty();
        }

        @Test
        void 종료_시각이_지나지_않았거나_이미_제출한_응시는_변경하지_않는다(ApplicationEvents events) {
            //1. 종료 시각이 지나지 않은 응시와 대상을 조회한 뒤 학습자가 먼저 제출한 응시 처리
            submitExpired(attempt(exam(), AttemptStatus.IN_PROGRESS));
            ExamAttemptEntity submitted = attempt(exam(), AttemptStatus.SUBMITTED);
            submitted.setExpiresAt(Instant.now().minusSeconds(1));
            submitExpired(submitted);

            //2. 오류 없이 넘어가고 저장하지 않았는지 확인
            verify(attemptMapper, never()).update(any(), any());
            assertNotGraded(events);
        }

        @Test
        void 처리하는_동안_학습자가_제출한_응시는_다시_채점하지_않는다(ApplicationEvents events) {
            //1. 조회한 뒤 제출되어 저장되지 않는 응시 준비
            ExamAttemptEntity attempt = attemptWith70Points(exam());
            attempt.setExpiresAt(Instant.now().minusSeconds(1));
            when(attemptMapper.update(attempt, AttemptStatus.IN_PROGRESS)).thenReturn(0);

            //2. 오류 없이 넘어가고 채점하지 않았는지 확인
            submitExpired(attempt);
            assertNotGraded(events);
        }

        @Test
        void 지금_종료_시각이_지난_응시의_ID를_조회한다() {
            //1. 매퍼가 반환할 만료된 응시 준비
            List<UUID> expiredIds = List.of(UUID.randomUUID(), UUID.randomUUID());
            when(attemptMapper.selectExpiredIds(any())).thenReturn(expiredIds);

            //2. 지금을 기준으로 조회한 ID를 그대로 반환하는지 확인
            Instant before = Instant.now();
            assertThat(systemRunner.<List<UUID>>call(examAttemptService::searchExpired))
                    .isEqualTo(expiredIds);
            ArgumentCaptor<Instant> now = ArgumentCaptor.forClass(Instant.class);
            verify(attemptMapper).selectExpiredIds(now.capture());
            assertThat(now.getValue()).isBetween(before, Instant.now());
        }

        @Test
        void 사용자는_시스템_처리를_실행할_수_없다() {
            //1. 모든 권한을 가진 과정 총괄 관리자가 불러도 403인지 확인
            loginAsManager();
            for (ThrowingCallable call : List.<ThrowingCallable>of(examAttemptService::searchExpired,
                    () -> examAttemptService.submitExpired(UUID.randomUUID()))) {
                assertThatThrownBy(call).isInstanceOfSatisfying(ApiException.class,
                        e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
            }
        }

        private void submitExpired(ExamAttemptEntity attempt) {
            systemRunner.run(() -> examAttemptService.submitExpired(attempt.getId()));
        }
    }

    @Nested
    @DisplayName("시험 결과 조회")
    class GetResult {

        @Test
        void 본인의_점수와_합격_여부와_문항별_채점_결과가_조회된다() {
            //1. 정답인 객관식, 답하지 않은 단답, 피드백이 있는 서술형이 있는 채점 완료 응시 준비
            ExamEntity exam = exam();
            ExamQuestionEntity multiple = multiple("2", 40);
            ExamQuestionEntity unanswered = shortAnswer("숨겨야 하는 정답", 10);
            ExamQuestionEntity essay = essay(50);
            questions(exam, multiple, unanswered, essay);
            ExamAttemptEntity attempt = gradedAttempt(exam, 85, true);
            grade(answer(attempt, essay, "서술"), null, 45, "좋습니다");
            grade(answer(attempt, unanswered, null), false, 0, null);
            grade(answer(attempt, multiple, "2"), true, 40, null);

            //2. 응시의 결과가 조회되는지 확인
            ExamAttemptResultResponse response = examAttemptService.getResult(attempt.getId());
            assertThat(response.getAttemptNo()).isEqualTo(attempt.getAttemptNo());
            assertThat(response.getScore()).isEqualTo(85);
            assertThat(response.getPassed()).isTrue();
            assertThat(response.getSubmittedAt()).isEqualTo(attempt.getSubmittedAt());

            //3. 답하지 않은 문항을 포함해 문항의 순서대로 채점 결과가 조회되는지 확인
            assertThat(response.getAnswers()).extracting(ExamResultAnswerResponse::getExamQuestionId,
                            ExamResultAnswerResponse::getQuestion, ExamResultAnswerResponse::getAnswerText,
                            ExamResultAnswerResponse::getCorrect, ExamResultAnswerResponse::getScore,
                            ExamResultAnswerResponse::getPoints, ExamResultAnswerResponse::getFeedback)
                    .containsExactly(tuple(multiple.getId(), "문항", "2", true, 40, 40, null),
                            tuple(unanswered.getId(), "문항", null, false, 0, 10, null),
                            tuple(essay.getId(), "문항", "서술", null, 45, 50, "좋습니다"));

            //4. 응답의 어디에도 정답이 없는지 확인
            assertThat(JsonUtil.toJson(response)).doesNotContain("숨겨야 하는 정답", "\"answer\"");
        }

        @Test
        void 서술형_채점이_끝나지_않았으면_점수와_합격_여부는_null이다() {
            //1. 채점을 기다리는 응시 준비
            ExamEntity exam = exam();
            ExamQuestionEntity essay = essay(100);
            questions(exam, essay);
            ExamAttemptEntity attempt = attempt(exam, AttemptStatus.SUBMITTED);
            answer(attempt, essay, "서술");

            //2. 응시와 답안의 점수가 모두 null인지 확인
            ExamAttemptResultResponse response = examAttemptService.getResult(attempt.getId());
            assertThat(response.getScore()).isNull();
            assertThat(response.getPassed()).isNull();
            assertThat(response.getAnswers()).singleElement()
                    .satisfies(answer -> assertThat(answer.getScore()).isNull());
        }

        @Test
        void 수강이_취소된_뒤에도_본인의_결과가_조회된다() {
            //1. 수강 중이 아닌 본인의 수강 건 준비
            when(enrollmentChecker.isOwnEnrolled(ENROLLMENT_ID, CURRENT_USER_ID, CLASS_ID)).thenReturn(false);
            when(enrollmentChecker.isEnrolled(CLASS_ID, CURRENT_USER_ID)).thenReturn(false);

            //2. 결과가 조회되는지 확인
            assertThat(examAttemptService.getResult(gradedAttempt(exam(), 90, true).getId()).getScore())
                    .isEqualTo(90);
        }

        @Test
        void 운영자와_강사는_담당하는_차수의_결과를_조회하고_과정_총괄_관리자는_모든_차수의_결과를_조회한다() {
            //1. 다른 사용자의 응시 준비
            UUID attemptId = gradedAttempt(exam(), 90, true).getId();

            //2. 담당자와 과정 총괄 관리자에게 조회되는지 확인
            loginAsManager();
            assertThat(examAttemptService.getResult(attemptId).getScore()).isEqualTo(90);
            loginAsOperator();
            assertThat(examAttemptService.getResult(attemptId).getScore()).isEqualTo(90);
            loginAsInstructor();
            assertThat(examAttemptService.getResult(attemptId).getScore()).isEqualTo(90);
        }

        @Test
        void 아직_제출하지_않은_응시의_결과는_조회할_수_없다() {
            //1. 진행 중인 응시의 결과를 조회하면 오류를 반환하는지 확인
            UUID attemptId = attempt(exam(), AttemptStatus.IN_PROGRESS).getId();
            assertInvalidState(() -> examAttemptService.getResult(attemptId), "examAttemptId", attemptId);
        }

        @Test
        void 다른_사용자의_응시와_담당하지_않는_차수의_응시는_없는_응시와_같은_404이다() {
            //1. 다른 수강생, 담당하지 않는 운영자와 강사에게 모두 404인지 확인
            for (String role : List.of(Roles.LEARNER, Roles.COURSE_OPERATOR, Roles.COURSE_INSTRUCTOR)) {
                login(role);
                assertOthersNotFound(examAttemptService::getResult);
            }
        }

        @Test
        void 조회_권한이_없으면_403이다() {
            //1. 조회 권한이 없는 사용자로 로그인
            loginWithout(Permissions.EXAM_ATTEMPT_READ);

            //2. 조회하면 403인지 확인
            assertForbidden(() -> examAttemptService.getResult(UUID.randomUUID()), Permissions.EXAM_ATTEMPT_READ);
        }

        private void grade(ExamAnswerEntity answer, Boolean correct, int score, String feedback) {
            answer.setCorrect(correct);
            answer.setScore(score);
            answer.setFeedback(feedback);
        }
    }

    @Nested
    @DisplayName("시험 응시 현황 조회")
    class Search {

        @Test
        void 응시가_응시자의_이름과_함께_조회된다() {
            //1. 매퍼가 반환할 채점 완료와 진행 중인 응시, 전체 건수 준비
            loginAsManager();
            ExamEntity exam = exam();
            ExamAttemptEntity graded = gradedAttempt(exam, 90, true);
            ExamAttemptEntity running = attempt(exam, AttemptStatus.IN_PROGRESS);
            when(attemptMapper.selectList(any())).thenReturn(List.of(overview(graded), overview(running)));
            when(attemptMapper.selectCount(any())).thenReturn(21L);

            //2. 매퍼가 준 순서대로 응시와 응시자가 담겼는지 확인
            PageResponse<ExamAttemptResponse> response = examAttemptService.search(exam.getId(),
                    new ExamAttemptSearchRequest());
            assertThat(response.getItems()).hasSize(2);
            assertAttempt(response.getItems().get(0), graded);
            assertAttempt(response.getItems().get(1), running);
            assertThat(response.getTotalElements()).isEqualTo(21);

            //3. 문항과 저장한 답안은 담지 않는지 확인
            assertThat(response.getItems().get(0).getQuestions()).isNull();
            assertThat(response.getItems().get(0).getSavedAnswers()).isNull();
        }

        @Test
        void 운영자와_강사는_담당하는_차수의_응시를_조회한다() {
            //1. 그 차수의 운영자와 강사가 조회할 수 있는지 확인
            UUID examId = exam().getId();
            loginAsOperator();
            assertThat(examAttemptService.search(examId, new ExamAttemptSearchRequest()).getItems()).isEmpty();
            loginAsInstructor();
            assertThat(examAttemptService.search(examId, new ExamAttemptSearchRequest()).getItems()).isEmpty();
        }

        @Test
        void 상태와_응시자의_이름으로_조회하고_선택한_정렬과_페이지로_조회한다() {
            //1. 모든 조건을 선택하여 조회
            loginAsManager();
            UUID examId = exam().getId();
            ExamAttemptSearchRequest request = new ExamAttemptSearchRequest();
            request.setStatus(AttemptStatus.GRADED);
            request.setKeyword("김");
            request.setPage(2);
            request.setSize(10);
            request.setSort(List.of("score,asc"));
            ExamAttemptQueryCriteria criteria = search(examId, request);

            //2. 선택한 값을 모두 조건으로 넘겼는지 확인
            assertThat(criteria.getExamId()).isEqualTo(examId);
            assertThat(criteria.getStatus()).isEqualTo(AttemptStatus.GRADED);
            assertThat(criteria.getKeyword()).isEqualTo("김");
            assertThat(criteria.getPage()).isEqualTo(new PageQuery<>(2, 10, ExamAttemptSort.SCORE_ASC));
        }

        @Test
        void 조건을_선택하지_않으면_최근에_제출한_응시부터_첫_페이지에_20건을_조회한다() {
            //1. 아무것도 선택하지 않고 조회
            loginAsManager();
            ExamAttemptQueryCriteria criteria = search(exam().getId(), new ExamAttemptSearchRequest());

            //2. 기본 정렬과 페이지이고 조건은 없는지 확인
            assertThat(criteria.getStatus()).isNull();
            assertThat(criteria.getKeyword()).isNull();
            assertThat(criteria.getPage()).isEqualTo(new PageQuery<>(0, 20, ExamAttemptSort.SUBMITTED_AT_DESC));
        }

        @Test
        void 검색어나_페이지나_정렬이_허용_범위_밖이면_오류를_반환한다() {
            //1. 검색어 51자, 음수 페이지, 0건과 101건, 시작 시각 정렬은 오류를 반환하는지 확인
            loginAsManager();
            UUID examId = exam().getId();
            assertInvalidWhen(examId, request -> request.setKeyword("가".repeat(51)), "keyword");
            assertInvalidWhen(examId, request -> request.setPage(-1), "page");
            assertInvalidWhen(examId, request -> request.setSize(0), "size");
            assertInvalidWhen(examId, request -> request.setSize(101), "size");
            assertInvalidWhen(examId, request -> request.setSort(List.of("startedAt,desc")), "sort");
            verify(attemptMapper, never()).selectList(any());

            //2. 검색어 50자와 100건은 조회되는지 확인
            ExamAttemptSearchRequest request = new ExamAttemptSearchRequest();
            request.setKeyword("가".repeat(50));
            request.setSize(100);
            search(examId, request);
        }

        @Test
        void 담당하지_않는_차수의_시험은_없는_시험과_같은_404이다() {
            //1. 수강생과 담당하지 않는 담당자에게 모두 404인지 확인
            assertUnassignedNotFound(examId -> examAttemptService.search(examId, new ExamAttemptSearchRequest()));
        }

        @Test
        void 조회_권한이_없으면_403이다() {
            //1. 조회 권한이 없는 사용자로 로그인
            loginWithout(Permissions.EXAM_ATTEMPT_READ);

            //2. 조회하면 403인지 확인
            assertForbidden(() -> examAttemptService.search(UUID.randomUUID(), new ExamAttemptSearchRequest()),
                    Permissions.EXAM_ATTEMPT_READ);
        }

        /** 목록을 조회하고 매퍼에 넘어간 조회 조건을 반환한다. 건수도 같은 조건으로 세는지 함께 확인한다. */
        private ExamAttemptQueryCriteria search(UUID examId, ExamAttemptSearchRequest request) {
            examAttemptService.search(examId, request);
            ExamAttemptQueryCriteria criteria = selectedCriteria();
            verify(attemptMapper).selectCount(criteria);
            return criteria;
        }

        private void assertInvalidWhen(UUID examId, Consumer<ExamAttemptSearchRequest> values, String field) {
            ExamAttemptSearchRequest request = new ExamAttemptSearchRequest();
            values.accept(request);
            assertInvalid(() -> examAttemptService.search(examId, request), "search.request." + field);
        }
    }

    @Nested
    @DisplayName("응시, 점수 추출")
    class Export {

        private static final String HEADER = "examAttemptId,enrollmentId,userName,attemptNo,status,score,passed,"
                + "startedAt,submittedAt";

        @Test
        void 응시와_점수를_csv_파일로_추출한다() {
            //1. 매퍼가 반환할 채점 완료와 진행 중인 응시 준비
            loginAsOperator();
            ExamEntity exam = exam();
            ExamAttemptEntity graded = gradedAttempt(exam, 90, true);
            graded.setStartedAt(Instant.parse("2026-03-01T00:00:00Z"));
            graded.setSubmittedAt(Instant.parse("2026-03-01T00:20:00Z"));
            ExamAttemptEntity running = attempt(exam, AttemptStatus.IN_PROGRESS);
            running.setStartedAt(Instant.parse("2026-03-02T00:00:00Z"));
            when(attemptMapper.selectList(any())).thenReturn(List.of(overview(graded), overview(running)));

            //2. 추출
            ExportFile file = examAttemptService.export(exam.getId(), new ExamAttemptExportRequest());

            //3. 열 이름과 응시마다 한 줄이 있는 csv인지 확인. 값이 없는 칸은 비어 있다
            assertThat(file.getFileName()).isEqualTo("exam-attempts.csv");
            assertThat(lines(file)).containsExactly(HEADER,
                    graded.getId() + "," + ENROLLMENT_ID
                            + ",김학습,1,GRADED,90,true,2026-03-01T00:00:00Z,2026-03-01T00:20:00Z",
                    running.getId() + "," + ENROLLMENT_ID + ",김학습,1,IN_PROGRESS,,,2026-03-02T00:00:00Z,");
        }

        @Test
        void 목록과_같은_조건으로_페이지_없이_추출한다() {
            //1. 모든 조건을 선택하여 추출
            loginAsManager();
            UUID examId = exam().getId();
            ExamAttemptExportRequest request = new ExamAttemptExportRequest();
            request.setFormat("csv");
            request.setStatus(AttemptStatus.GRADED);
            request.setKeyword("김");
            examAttemptService.export(examId, request);

            //2. 선택한 조건을 넘기고, 상한을 초과하는지 확인할 수 있게 상한보다 한 건 많게 조회했는지 확인
            ExamAttemptQueryCriteria criteria = selectedCriteria();
            assertThat(criteria.getExamId()).isEqualTo(examId);
            assertThat(criteria.getStatus()).isEqualTo(AttemptStatus.GRADED);
            assertThat(criteria.getKeyword()).isEqualTo("김");
            assertThat(criteria.getPage())
                    .isEqualTo(PageQuery.forExport(ExamAttemptSort.class));
        }

        @Test
        void 지원하지_않는_형식이거나_상한을_초과하거나_검색어가_50자를_초과하면_오류를_반환한다() {
            //1. xlsx를 선택한 경우
            loginAsManager();
            ExamEntity exam = exam();
            ExamAttemptExportRequest xlsx = new ExamAttemptExportRequest();
            xlsx.setFormat("xlsx");
            assertViolation(() -> examAttemptService.export(exam.getId(), xlsx), "format",
                    CommonErrorCode.COMMON_NOT_ALLOWED_VALUE);

            //2. 검색어가 51자인 경우
            ExamAttemptExportRequest tooLong = new ExamAttemptExportRequest();
            tooLong.setKeyword("가".repeat(51));
            assertInvalid(() -> examAttemptService.export(exam.getId(), tooLong), "export.request.keyword");

            //3. 응시가 상한보다 한 건 많은 경우
            ExamAttemptOverviewEntity attempt = overview(attempt(exam, AttemptStatus.IN_PROGRESS));
            when(attemptMapper.selectList(any())).thenReturn(Collections.nCopies(ExportFile.MAX_ROWS + 1, attempt));
            assertViolation(() -> examAttemptService.export(exam.getId(), new ExamAttemptExportRequest()), "format",
                    CommonErrorCode.COMMON_LIMIT_EXCEEDED);
        }

        @Test
        void 담당하지_않는_차수의_시험은_없는_시험과_같은_404이다() {
            //1. 수강생과 담당하지 않는 담당자에게 모두 404인지 확인
            assertUnassignedNotFound(examId -> examAttemptService.export(examId, new ExamAttemptExportRequest()));
        }

        @Test
        void 추출_권한이_없으면_403이다() {
            //1. 조회 권한은 있고 추출 권한만 없는 사용자로 로그인
            loginWithout(Permissions.EXAM_ATTEMPT_EXPORT);

            //2. 추출하면 403인지 확인
            assertForbidden(() -> examAttemptService.export(UUID.randomUUID(), new ExamAttemptExportRequest()),
                    Permissions.EXAM_ATTEMPT_EXPORT);
        }
    }

    @Nested
    @DisplayName("서술형 답안 조회")
    class SearchAnswers {

        @Test
        void 서술형_답안이_응시자의_이름과_문항과_함께_조회된다() {
            //1. 매퍼가 반환할 채점 대기인 답안과 전체 건수 준비
            loginAsInstructor();
            EssayAnswerEntity answer = new EssayAnswerEntity();
            answer.setId(UUID.randomUUID());
            answer.setAttemptId(UUID.randomUUID());
            answer.setUserName("김학습");
            answer.setQuestionId(UUID.randomUUID());
            answer.setQuestion("서술하라");
            answer.setAnswerText("서술");
            answer.setPoints(50);
            answer.setAnsweredAt(Instant.parse("2026-03-01T00:00:00Z"));
            when(answerMapper.selectEssayList(any())).thenReturn(List.of(answer));
            when(answerMapper.selectEssayCount(any())).thenReturn(21L);

            //2. 모든 값이 담겼는지 확인
            PageResponse<ExamAnswerResponse> response = examAttemptService.searchAnswers(exam().getId(),
                    new ExamAnswerSearchRequest());
            assertThat(response.getItems()).extracting(ExamAnswerResponse::getExamAnswerId,
                            ExamAnswerResponse::getExamAttemptId, ExamAnswerResponse::getUserName,
                            ExamAnswerResponse::getExamQuestionId, ExamAnswerResponse::getQuestion,
                            ExamAnswerResponse::getAnswerText, ExamAnswerResponse::getPoints,
                            ExamAnswerResponse::getScore, ExamAnswerResponse::getAnsweredAt)
                    .containsExactly(tuple(answer.getId(), answer.getAttemptId(), "김학습", answer.getQuestionId(),
                            "서술하라", "서술", 50, null, answer.getAnsweredAt()));
            assertThat(response.getTotalElements()).isEqualTo(21);
        }

        @Test
        void 채점_여부와_정렬과_페이지를_선택하여_조회한다() {
            //1. 채점 대기인 답안을 최근 것부터 조회
            loginAsManager();
            UUID examId = exam().getId();
            ExamAnswerSearchRequest request = new ExamAnswerSearchRequest();
            request.setGraded(false);
            request.setPage(1);
            request.setSize(10);
            request.setSort(List.of("answeredAt,desc"));
            ExamAnswerQueryCriteria criteria = searchAnswers(examId, request);

            //2. 선택한 값을 모두 조건으로 넘겼는지 확인
            assertThat(criteria.getExamId()).isEqualTo(examId);
            assertThat(criteria.getGraded()).isFalse();
            assertThat(criteria.getPage()).isEqualTo(new PageQuery<>(1, 10, ExamAnswerSort.ANSWERED_AT_DESC));
        }

        @Test
        void 조건을_선택하지_않으면_먼저_저장한_답안부터_첫_페이지에_20건을_조회한다() {
            //1. 아무것도 선택하지 않고 조회
            loginAsOperator();
            ExamAnswerQueryCriteria criteria = searchAnswers(exam().getId(), new ExamAnswerSearchRequest());

            //2. 기본 정렬과 페이지이고 조건은 없는지 확인
            assertThat(criteria.getGraded()).isNull();
            assertThat(criteria.getPage()).isEqualTo(new PageQuery<>(0, 20, ExamAnswerSort.ANSWERED_AT_ASC));
        }

        @Test
        void 페이지나_정렬이_허용_범위_밖이면_오류를_반환한다() {
            //1. 음수 페이지, 0건과 101건, 점수 정렬은 오류를 반환하는지 확인
            loginAsManager();
            UUID examId = exam().getId();
            assertInvalidWhen(examId, request -> request.setPage(-1), "page");
            assertInvalidWhen(examId, request -> request.setSize(0), "size");
            assertInvalidWhen(examId, request -> request.setSize(101), "size");
            assertInvalidWhen(examId, request -> request.setSort(List.of("score,desc")), "sort");
            verify(answerMapper, never()).selectEssayList(any());
        }

        @Test
        void 담당하지_않는_차수의_시험은_없는_시험과_같은_404이다() {
            //1. 수강생과 담당하지 않는 담당자에게 모두 404인지 확인
            assertUnassignedNotFound(
                    examId -> examAttemptService.searchAnswers(examId, new ExamAnswerSearchRequest()));
        }

        @Test
        void 조회_권한이_없으면_403이다() {
            //1. 답안 조회 권한이 없는 사용자로 로그인
            loginWithout(Permissions.EXAM_ANSWER_READ);

            //2. 조회하면 403인지 확인
            assertForbidden(() -> examAttemptService.searchAnswers(UUID.randomUUID(), new ExamAnswerSearchRequest()),
                    Permissions.EXAM_ANSWER_READ);
        }

        /** 목록을 조회하고 매퍼에 넘어간 조회 조건을 반환한다. 건수도 같은 조건으로 세는지 함께 확인한다. */
        private ExamAnswerQueryCriteria searchAnswers(UUID examId, ExamAnswerSearchRequest request) {
            examAttemptService.searchAnswers(examId, request);
            ArgumentCaptor<ExamAnswerQueryCriteria> captor = ArgumentCaptor.forClass(ExamAnswerQueryCriteria.class);
            verify(answerMapper).selectEssayList(captor.capture());
            verify(answerMapper).selectEssayCount(captor.getValue());
            return captor.getValue();
        }

        private void assertInvalidWhen(UUID examId, Consumer<ExamAnswerSearchRequest> values, String field) {
            ExamAnswerSearchRequest request = new ExamAnswerSearchRequest();
            values.accept(request);
            assertInvalid(() -> examAttemptService.searchAnswers(examId, request), "searchAnswers.request." + field);
        }
    }

    @Nested
    @DisplayName("문항별 답안 추출")
    class ExportAnswers {

        private static final String HEADER = "examAttemptId,userName,attemptNo,questionOrder,type,question,answerText,"
                + "correct,score,points";

        @Test
        void 문항별_답안을_csv_파일로_추출한다() {
            //1. 매퍼가 반환할 객관식 답안과 답하지 않은 서술형 답안 준비
            loginAsInstructor();
            ExamAnswerExportEntity multiple = exportEntity(1, QuestionType.MULTIPLE);
            multiple.setAnswerText("2");
            multiple.setCorrect(true);
            multiple.setScore(50);
            ExamAnswerExportEntity essay = exportEntity(2, QuestionType.ESSAY);
            when(answerMapper.selectExportList(any(), any(), any())).thenReturn(List.of(multiple, essay));

            //2. 추출
            ExportFile file = examAttemptService.exportAnswers(exam().getId(), new ExamAnswerExportRequest());

            //3. 열 이름과 답안마다 한 줄이 있는 csv인지 확인. 값이 없는 칸은 비어 있다
            assertThat(file.getFileName()).isEqualTo("exam-answers.csv");
            assertThat(lines(file)).containsExactly(HEADER,
                    multiple.getAttemptId() + ",김학습,2,1,MULTIPLE,문항,2,true,50,50",
                    essay.getAttemptId() + ",김학습,2,2,ESSAY,문항,,,,50");
        }

        @Test
        void 채점_여부를_선택하여_추출한다() {
            //1. 채점이 완료된 답안을 추출
            loginAsManager();
            UUID examId = exam().getId();
            ExamAnswerExportRequest request = new ExamAnswerExportRequest();
            request.setGraded(true);
            request.setFormat("csv");
            examAttemptService.exportAnswers(examId, request);

            //2. 선택한 조건을 넘기고 상한보다 한 건 많게 조회했는지 확인
            verify(answerMapper).selectExportList(examId, true, PageQuery.forExport());
        }

        @Test
        void 지원하지_않는_형식이거나_상한을_초과하면_오류를_반환한다() {
            //1. xlsx를 선택한 경우
            loginAsManager();
            UUID examId = exam().getId();
            ExamAnswerExportRequest xlsx = new ExamAnswerExportRequest();
            xlsx.setFormat("xlsx");
            assertViolation(() -> examAttemptService.exportAnswers(examId, xlsx), "format",
                    CommonErrorCode.COMMON_NOT_ALLOWED_VALUE);

            //2. 답안이 상한보다 한 건 많은 경우
            when(answerMapper.selectExportList(any(), any(), any())).thenReturn(
                    Collections.nCopies(ExportFile.MAX_ROWS + 1, exportEntity(1, QuestionType.ESSAY)));
            assertViolation(() -> examAttemptService.exportAnswers(examId, new ExamAnswerExportRequest()), "format",
                    CommonErrorCode.COMMON_LIMIT_EXCEEDED);
        }

        @Test
        void 담당하지_않는_차수의_시험은_없는_시험과_같은_404이다() {
            //1. 수강생과 담당하지 않는 담당자에게 모두 404인지 확인
            assertUnassignedNotFound(
                    examId -> examAttemptService.exportAnswers(examId, new ExamAnswerExportRequest()));
        }

        @Test
        void 추출_권한이_없으면_403이다() {
            //1. 답안 조회 권한은 있고 추출 권한만 없는 사용자로 로그인
            loginWithout(Permissions.EXAM_ANSWER_EXPORT);

            //2. 추출하면 403인지 확인
            assertForbidden(() -> examAttemptService.exportAnswers(UUID.randomUUID(), new ExamAnswerExportRequest()),
                    Permissions.EXAM_ANSWER_EXPORT);
        }

        private ExamAnswerExportEntity exportEntity(int questionOrder, QuestionType type) {
            ExamAnswerExportEntity answer = new ExamAnswerExportEntity();
            answer.setAttemptId(UUID.randomUUID());
            answer.setUserName("김학습");
            answer.setAttemptNo(2);
            answer.setQuestionOrder(questionOrder);
            answer.setType(type);
            answer.setQuestion("문항");
            answer.setPoints(50);
            return answer;
        }
    }

    @Nested
    @DisplayName("서술형 채점")
    class GradeAnswer {

        private ExamEntity exam;
        private ExamQuestionEntity multiple;
        private ExamQuestionEntity essay;
        private ExamAttemptEntity attempt;
        private ExamAnswerEntity essayAnswer;

        /** 배점 50인 객관식은 만점이고 배점 50인 서술형은 채점 대기이다. */
        @BeforeEach
        void 강사이고_서술형_하나가_채점을_기다린다() {
            loginAsInstructor();
            exam = exam();
            multiple = multiple("2", 50);
            essay = essay(50);
            questions(exam, multiple, essay);
            attempt = attempt(exam, AttemptStatus.SUBMITTED);
            answer(attempt, multiple, "2").setScore(50);
            essayAnswer = answer(attempt, essay, "서술");
        }

        @Test
        void 점수와_피드백을_채점자와_함께_저장한다() {
            //1. 점수와 피드백 저장
            ExamAnswerGradeRequest request = gradeRequest(40);
            request.setFeedback("좋습니다");
            Instant before = essayAnswer.getUpdatedAt();
            examAttemptService.gradeAnswer(essayAnswer.getId(), request);

            //2. 현재 사용자가 채점자로 저장되고 정답 여부는 null인지 확인
            verify(answerMapper).update(essayAnswer);
            assertThat(essayAnswer.getScore()).isEqualTo(40);
            assertThat(essayAnswer.getFeedback()).isEqualTo("좋습니다");
            assertThat(essayAnswer.getGradedBy()).isEqualTo(CURRENT_USER_ID);
            assertThat(essayAnswer.getCorrect()).isNull();
            assertThat(essayAnswer.getUpdatedAt()).isAfterOrEqualTo(before);
        }

        @Test
        void 서술형을_모두_채점하면_점수와_합격_여부를_확정하고_수료_판정을_요청한다(ApplicationEvents events) {
            //1. 자동 채점 50점인 응시의 서술형에 40점 부여
            ExamAnswerGradeResponse response = examAttemptService.gradeAnswer(essayAnswer.getId(), gradeRequest(40));

            //2. 90점 합격으로 확정되었는지 확인
            assertThat(attempt.getStatus()).isEqualTo(AttemptStatus.GRADED);
            assertThat(attempt.getScore()).isEqualTo(90);
            assertThat(attempt.getPassed()).isTrue();
            verify(attemptMapper).update(attempt, AttemptStatus.SUBMITTED);

            //3. 응답에 부여한 점수와 응시의 점수, 상태가 담겼는지 확인
            assertThat(response.getExamAnswerId()).isEqualTo(essayAnswer.getId());
            assertThat(response.getScore()).isEqualTo(40);
            assertThat(response.getAttemptScore()).isEqualTo(90);
            assertThat(response.getAttemptStatus()).isEqualTo(AttemptStatus.GRADED);

            //4. 그 수강 건의 수료 판정을 요청했는지 확인
            assertCompletionRequested(events);
        }

        @Test
        void 채점하지_않은_서술형_답안이_남아_있으면_확정하지_않는다() {
            //1. 채점하지 않은 서술형을 하나 더 준비
            ExamQuestionEntity another = essay(50);
            questions(exam, multiple, essay, another);
            answer(attempt, another, "다른 서술");

            //2. 하나만 채점하면 제출 상태로 남고 응시의 점수는 null인지 확인
            ExamAnswerGradeResponse response = examAttemptService.gradeAnswer(essayAnswer.getId(), gradeRequest(40));
            assertThat(response.getScore()).isEqualTo(40);
            assertThat(response.getAttemptScore()).isNull();
            assertThat(response.getAttemptStatus()).isEqualTo(AttemptStatus.SUBMITTED);
            verify(attemptMapper, never()).update(any(), any());
        }

        @Test
        void 이미_채점한_답안을_다시_채점하면_점수와_피드백을_교체하고_응시의_점수를_다시_계산한다() {
            //1. 40점과 피드백으로 채점해 90점 합격으로 확정된 응시 준비
            essayAnswer.setScore(40);
            essayAnswer.setFeedback("좋습니다");
            attempt.setStatus(AttemptStatus.GRADED);
            attempt.setScore(90);
            attempt.setPassed(true);

            //2. 피드백 없이 10점으로 다시 채점
            ExamAnswerGradeResponse response = examAttemptService.gradeAnswer(essayAnswer.getId(), gradeRequest(10));

            //3. 피드백이 null로 교체되고 60점 불합격으로 다시 계산되었는지 확인
            assertThat(essayAnswer.getScore()).isEqualTo(10);
            assertThat(essayAnswer.getFeedback()).isNull();
            assertThat(response.getAttemptScore()).isEqualTo(60);
            assertThat(attempt.getPassed()).isFalse();
            verify(attemptMapper).update(attempt, AttemptStatus.GRADED);
        }

        @Test
        void 잠금을_기다리는_동안_다른_답안이_채점되었으면_확정한다() {
            //1. 응시를 잠그는 동안 다른 서술형의 채점이 끝나는 상황 준비
            ExamQuestionEntity another = essay(100);
            questions(exam, multiple, essay, another);
            ExamAnswerEntity anotherAnswer = answer(attempt, another, "다른 서술");
            when(attemptMapper.selectByIdForUpdate(attempt.getId())).thenAnswer(invocation -> {
                anotherAnswer.setScore(100);
                return attempt;
            });

            //2. 잠근 뒤의 값으로 판단해 확정하는지 확인
            ExamAnswerGradeResponse response = examAttemptService.gradeAnswer(essayAnswer.getId(), gradeRequest(50));
            assertThat(response.getAttemptStatus()).isEqualTo(AttemptStatus.GRADED);
            assertThat(response.getAttemptScore()).isEqualTo(100);
        }

        // ---------- 입력이 올바르지 않으면 오류를 반환한다 ----------

        @Test
        void 점수가_누락되었거나_음수이거나_배점을_초과하면_채점할_수_없다() {
            //1. 점수가 누락되었거나 음수인 경우
            UUID answerId = essayAnswer.getId();
            assertInvalid(() -> examAttemptService.gradeAnswer(answerId, new ExamAnswerGradeRequest()),
                    "gradeAnswer.request.score");
            assertInvalid(() -> examAttemptService.gradeAnswer(answerId, gradeRequest(-1)),
                    "gradeAnswer.request.score");

            //2. 배점이 50인 문항에 51점을 부여한 경우
            assertViolation(() -> examAttemptService.gradeAnswer(answerId, gradeRequest(51)), "score",
                    CommonErrorCode.COMMON_MAX);
            assertNotSaved();

            //3. 0점과 배점과 같은 점수는 저장되는지 확인
            examAttemptService.gradeAnswer(answerId, gradeRequest(0));
            assertThat(essayAnswer.getScore()).isZero();
            examAttemptService.gradeAnswer(answerId, gradeRequest(50));
            assertThat(essayAnswer.getScore()).isEqualTo(50);
        }

        @Test
        void 피드백이_2000자를_초과하면_채점할_수_없다() {
            //1. 2,001자는 오류를 반환하는지 확인
            ExamAnswerGradeRequest request = gradeRequest(40);
            request.setFeedback("가".repeat(2001));
            assertInvalid(() -> examAttemptService.gradeAnswer(essayAnswer.getId(), request),
                    "gradeAnswer.request.feedback");
            assertNotSaved();

            //2. 2,000자는 저장되는지 확인
            request.setFeedback("가".repeat(2000));
            examAttemptService.gradeAnswer(essayAnswer.getId(), request);
            assertThat(essayAnswer.getFeedback()).hasSize(2000);
        }

        // ---------- 채점할 수 없는 상태이면 오류를 반환한다 ----------

        @Test
        void 서술형이_아닌_문항의_답안은_채점할_수_없다() {
            //1. 단답 문항의 답안을 채점하면 오류를 반환하는지 확인
            ExamQuestionEntity word = shortAnswer("서울", 50);
            questions(exam, multiple, word);
            UUID answerId = answer(attempt, word, "부산").getId();
            assertInvalidState(() -> examAttemptService.gradeAnswer(answerId, gradeRequest(10)), "examAnswerId",
                    answerId);
            assertNotSaved();
        }

        @Test
        void 아직_제출하지_않은_응시의_답안은_채점할_수_없다() {
            //1. 진행 중인 응시의 답안을 채점하면 오류를 반환하는지 확인
            attempt.setStatus(AttemptStatus.IN_PROGRESS);
            assertInvalidState(() -> examAttemptService.gradeAnswer(essayAnswer.getId(), gradeRequest(10)),
                    "examAnswerId", essayAnswer.getId());
            assertNotSaved();
        }

        // ---------- 권한이나 담당 범위를 벗어나면 오류를 반환한다 ----------

        @Test
        void 강사로_지정되지_않은_차수의_답안은_없는_답안과_같은_404이다() {
            //1. 운영자로만 지정된 사용자와 과정 총괄 관리자는 404인지 확인
            UUID answerId = essayAnswer.getId();
            loginAsOperator();
            assertNotFound(() -> examAttemptService.gradeAnswer(answerId, gradeRequest(10)), "examAnswerId", answerId);
            loginAsManager();
            assertNotFound(() -> examAttemptService.gradeAnswer(answerId, gradeRequest(10)), "examAnswerId", answerId);

            //2. 다른 강사가 담당하는 차수의 답안과 없는 답안이 같은 404인지 확인
            login(Roles.COURSE_INSTRUCTOR);
            for (UUID id : List.of(answerId, UUID.randomUUID())) {
                assertNotFound(() -> examAttemptService.gradeAnswer(id, gradeRequest(10)), "examAnswerId", id);
            }
            assertNotSaved();
        }

        @Test
        void 채점_권한이_없으면_403이다() {
            //1. 채점 권한이 없는 사용자로 로그인
            loginWithout(Permissions.EXAM_ANSWER_GRADE);

            //2. 채점하면 403인지 확인
            assertForbidden(() -> examAttemptService.gradeAnswer(essayAnswer.getId(), gradeRequest(10)),
                    Permissions.EXAM_ANSWER_GRADE);
        }

        private void assertNotSaved() {
            verify(answerMapper, never()).update(any());
            verify(attemptMapper, never()).update(any(), any());
        }
    }

    // ---------- 확인 ----------

    /** 응시와 응시자의 정보가 응답에 담겼는지 확인한다. */
    private static void assertAttempt(ExamAttemptResponse response, ExamAttemptEntity attempt) {
        assertThat(response.getId()).isEqualTo(attempt.getId());
        assertThat(response.getExamId()).isEqualTo(attempt.getExamId());
        assertThat(response.getEnrollmentId()).isEqualTo(attempt.getEnrollmentId());
        assertThat(response.getUserId()).isEqualTo(CURRENT_USER_ID);
        assertThat(response.getUserName()).isEqualTo("김학습");
        assertThat(response.getAttemptNo()).isEqualTo(attempt.getAttemptNo());
        assertThat(response.getStatus()).isEqualTo(attempt.getStatus());
        assertThat(response.getScore()).isEqualTo(attempt.getScore());
        assertThat(response.getPassed()).isEqualTo(attempt.getPassed());
        assertThat(response.getStartedAt()).isEqualTo(attempt.getStartedAt());
        assertThat(response.getExpiresAt()).isEqualTo(attempt.getExpiresAt());
        assertThat(response.getSubmittedAt()).isEqualTo(attempt.getSubmittedAt());
    }

    /** 응시자에게 응답하는 문항이 이 순서대로 담겼는지 확인한다. */
    private static void assertQuestions(ExamAttemptResponse response, ExamQuestionEntity... questions) {
        assertThat(response.getQuestions()).hasSize(questions.length);
        for (int i = 0; i < questions.length; i++) {
            ExamAttemptQuestionResponse actual = response.getQuestions().get(i);
            assertThat(actual.getId()).isEqualTo(questions[i].getId());
            assertThat(actual.getType()).isEqualTo(questions[i].getType());
            assertThat(actual.getQuestion()).isEqualTo(questions[i].getQuestion());
            assertThat(actual.getChoices())
                    .isEqualTo(questions[i].getType() == QuestionType.MULTIPLE ? List.of("가", "나") : null);
            assertThat(actual.getPoints()).isEqualTo(questions[i].getPoints());
            assertThat(actual.getSortOrder()).isEqualTo(questions[i].getSortOrder());
        }
    }

    /** 진행 중인 응시가 제출된 뒤 이 점수로 확정되어 저장되었는지 확인한다. */
    private void assertGraded(ExamAttemptEntity attempt, int score, boolean passed) {
        verify(attemptMapper).update(attempt, AttemptStatus.IN_PROGRESS);
        verify(attemptMapper).update(attempt, AttemptStatus.SUBMITTED);
        assertThat(attempt.getStatus()).isEqualTo(AttemptStatus.GRADED);
        assertThat(attempt.getScore()).isEqualTo(score);
        assertThat(attempt.getPassed()).isEqualTo(passed);
    }

    /** 답안을 채점하지 않고 수료 판정도 요청하지 않았는지 확인한다. */
    private void assertNotGraded(ApplicationEvents events) {
        verify(answerMapper, never()).insert(any());
        verify(answerMapper, never()).update(any());
        assertThat(events.stream(LearningActivityEvent.class)).isEmpty();
    }

    private static void assertCompletionRequested(ApplicationEvents events) {
        assertThat(events.stream(LearningActivityEvent.class)).extracting(LearningActivityEvent::getEnrollmentId)
                .containsExactly(ENROLLMENT_ID);
    }

    private static void assertInvalid(ThrowingCallable call, String... paths) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ConstraintViolationException.class,
                e -> assertThat(e.getConstraintViolations()).extracting(v -> v.getPropertyPath().toString())
                        .containsExactlyInAnyOrder(paths));
    }

    /** 본문에서 검사한 입력 오류의 필드와 사유를 확인한다. */
    private static void assertViolation(ThrowingCallable call, String field, CommonErrorCode reason) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ApiException.class, e -> {
            assertThat(e.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
            assertThat(e.getCode()).isEqualTo(CommonErrorCode.COMMON_VALIDATION_FAILED);
            assertThat(e.getViolations()).extracting(FieldViolation::field, FieldViolation::reason)
                    .containsExactly(tuple(field, reason));
        });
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

    private static void assertInvalidState(ThrowingCallable call, String idName, UUID id) {
        assertRejected(call, CommonErrorCode.COMMON_INVALID_STATE, Map.of(idName, id));
    }

    private static void assertRejected(ThrowingCallable call, ErrorCode code, Map<String, Object> details) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ApiException.class, e -> {
            assertThat(e.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
            assertThat(e.getCode()).isEqualTo(code);
            assertThat(e.getDetails()).containsExactlyInAnyOrderEntriesOf(details);
        });
    }

    /** 다른 사용자의 응시와 없는 응시가 같은 404인지 확인한다. */
    private void assertOthersNotFound(Consumer<UUID> call) {
        ExamAttemptEntity others = attempt(exam(), AttemptStatus.IN_PROGRESS);
        others.setEnrollmentId(UUID.randomUUID());
        for (UUID attemptId : List.of(others.getId(), UUID.randomUUID())) {
            assertNotFound(() -> call.accept(attemptId), "examAttemptId", attemptId);
        }
    }

    /** 수강생과 담당하지 않는 운영자, 강사에게 그 차수의 시험과 없는 시험이 같은 404인지 확인한다. */
    private void assertUnassignedNotFound(Consumer<UUID> call) {
        for (String role : List.of(Roles.LEARNER, Roles.COURSE_OPERATOR, Roles.COURSE_INSTRUCTOR)) {
            login(role);
            for (UUID examId : List.of(exam().getId(), UUID.randomUUID())) {
                assertNotFound(() -> call.accept(examId), "examId", examId);
            }
        }
    }

    /** 응시 목록 조회로 매퍼에 넘어간 조회 조건 */
    private ExamAttemptQueryCriteria selectedCriteria() {
        ArgumentCaptor<ExamAttemptQueryCriteria> captor = ArgumentCaptor.forClass(ExamAttemptQueryCriteria.class);
        verify(attemptMapper).selectList(captor.capture());
        return captor.getValue();
    }

    private static List<String> lines(ExportFile file) {
        return new String(file.getContent(), StandardCharsets.UTF_8).substring(1).lines().toList();
    }

    // ---------- 요청 ----------

    private static ExamAttemptStartRequest startRequest() {
        ExamAttemptStartRequest request = new ExamAttemptStartRequest();
        request.setEnrollmentId(ENROLLMENT_ID);
        return request;
    }

    private static ExamAnswerSaveRequest saveRequest(String answerText) {
        ExamAnswerSaveRequest request = new ExamAnswerSaveRequest();
        request.setAnswerText(answerText);
        return request;
    }

    private static ExamAnswerGradeRequest gradeRequest(int score) {
        ExamAnswerGradeRequest request = new ExamAnswerGradeRequest();
        request.setScore(score);
        return request;
    }

    // ---------- 매퍼가 반환할 데이터 ----------

    /** 지금이 응시 기간이고 제한 시간 30분, 합격 점수 70, 최대 2회인 시험 */
    private ExamEntity exam() {
        ExamEntity exam = new ExamEntity();
        exam.setId(UUID.randomUUID());
        exam.setClassId(CLASS_ID);
        exam.setTitle("중간 시험");
        exam.setTimeLimitMin(30);
        exam.setPassScore(70);
        exam.setMaxAttempts(2);
        exam.setRequired(true);
        exam.setOpenAt(Instant.now().minus(1, ChronoUnit.HOURS));
        exam.setCloseAt(Instant.now().plus(1, ChronoUnit.HOURS));
        when(examMapper.selectById(exam.getId())).thenReturn(exam);
        when(examMapper.selectByIdAndEnrollmentId(exam.getId(), ENROLLMENT_ID)).thenReturn(exam);
        return exam;
    }

    /** 시험의 문항을 이 순서로 정한다. */
    private void questions(ExamEntity exam, ExamQuestionEntity... questions) {
        for (int i = 0; i < questions.length; i++) {
            questions[i].setExamId(exam.getId());
            questions[i].setSortOrder(i + 1);
        }
        when(questionMapper.selectListByExamId(exam.getId())).thenReturn(List.of(questions));
    }

    /** 선택지가 2개인 객관식 문항 */
    private ExamQuestionEntity multiple(String answer, int points) {
        ExamQuestionEntity question = question(QuestionType.MULTIPLE, answer, points);
        question.setChoicesJson("[\"가\",\"나\"]");
        return question;
    }

    private ExamQuestionEntity shortAnswer(String answer, int points) {
        return question(QuestionType.SHORT, answer, points);
    }

    private ExamQuestionEntity essay(int points) {
        return question(QuestionType.ESSAY, null, points);
    }

    private ExamQuestionEntity question(QuestionType type, String answer, int points) {
        ExamQuestionEntity question = new ExamQuestionEntity();
        question.setId(UUID.randomUUID());
        question.setType(type);
        question.setQuestion("문항");
        question.setAnswer(answer);
        question.setPoints(points);
        when(questionMapper.selectById(question.getId())).thenReturn(question);
        return question;
    }

    /** 배점이 30, 70인 문항 가운데 70점인 문항만 정답인 진행 중인 응시 */
    private ExamAttemptEntity attemptWith70Points(ExamEntity exam) {
        ExamQuestionEntity wrong = multiple("2", 30);
        ExamQuestionEntity right = shortAnswer("서울", 70);
        questions(exam, wrong, right);
        ExamAttemptEntity attempt = attempt(exam, AttemptStatus.IN_PROGRESS);
        answer(attempt, wrong, "1");
        answer(attempt, right, "서울");
        return attempt;
    }

    /** 종료 시각이 지났는데 제출하지 않은 응시 */
    private ExamAttemptEntity expiredAttempt(ExamEntity exam) {
        ExamAttemptEntity attempt = attempt(exam, AttemptStatus.IN_PROGRESS);
        attempt.setExpiresAt(Instant.now().minusSeconds(1));
        return attempt;
    }

    private ExamAttemptEntity gradedAttempt(ExamEntity exam, int score, boolean passed) {
        ExamAttemptEntity attempt = attempt(exam, AttemptStatus.GRADED);
        attempt.setScore(score);
        attempt.setPassed(passed);
        attempt.setSubmittedAt(Instant.now());
        return attempt;
    }

    /** 본인의 첫 회차 응시. 종료 시각까지 20분이 남았다 */
    private ExamAttemptEntity attempt(ExamEntity exam, AttemptStatus status) {
        ExamAttemptEntity attempt = new ExamAttemptEntity();
        attempt.setId(UUID.randomUUID());
        attempt.setExamId(exam.getId());
        attempt.setEnrollmentId(ENROLLMENT_ID);
        attempt.setAttemptNo(1);
        attempt.setStatus(status);
        attempt.setStartedAt(Instant.now().minus(10, ChronoUnit.MINUTES));
        attempt.setExpiresAt(Instant.now().plus(20, ChronoUnit.MINUTES));
        attempt.setUpdatedAt(attempt.getStartedAt());
        stub(attempt);
        return attempt;
    }

    private void stub(ExamAttemptEntity attempt) {
        when(attemptMapper.selectById(attempt.getId())).thenReturn(attempt);
        when(attemptMapper.selectByIdForUpdate(attempt.getId())).thenReturn(attempt);
        when(attemptMapper.selectOverviewById(attempt.getId())).thenAnswer(invocation -> overview(attempt));
    }

    private static ExamAttemptOverviewEntity overview(ExamAttemptEntity attempt) {
        ExamAttemptOverviewEntity overview = new ExamAttemptOverviewEntity();
        overview.setId(attempt.getId());
        overview.setExamId(attempt.getExamId());
        overview.setEnrollmentId(attempt.getEnrollmentId());
        overview.setUserId(CURRENT_USER_ID);
        overview.setUserName("김학습");
        overview.setAttemptNo(attempt.getAttemptNo());
        overview.setStatus(attempt.getStatus());
        overview.setScore(attempt.getScore());
        overview.setPassed(attempt.getPassed());
        overview.setStartedAt(attempt.getStartedAt());
        overview.setExpiresAt(attempt.getExpiresAt());
        overview.setSubmittedAt(attempt.getSubmittedAt());
        return overview;
    }

    /** 저장된 답안. answerText가 null이면 답하지 않은 문항의 빈 답안이다 */
    private ExamAnswerEntity answer(ExamAttemptEntity attempt, ExamQuestionEntity question, String answerText) {
        ExamAnswerEntity answer = new ExamAnswerEntity();
        answer.setId(UUID.randomUUID());
        answer.setAttemptId(attempt.getId());
        answer.setQuestionId(question.getId());
        answer.setAnswerText(answerText);
        answer.setAnsweredAt(attempt.getStartedAt());
        answer.setUpdatedAt(attempt.getStartedAt());
        savedAnswers.add(answer);
        when(answerMapper.selectById(answer.getId())).thenReturn(answer);
        when(answerMapper.selectByAttemptIdAndQuestionId(attempt.getId(), question.getId())).thenReturn(answer);
        return answer;
    }

    // ---------- 로그인 ----------

    private void loginAsManager() {
        login(Roles.COURSE_MANAGER);
        staff(false, false);
    }

    /** 그 차수의 운영자로만 지정된 사용자로 로그인한다. */
    private void loginAsOperator() {
        login(Roles.COURSE_OPERATOR);
        staff(true, false);
    }

    /** 그 차수의 강사로만 지정된 사용자로 로그인한다. */
    private void loginAsInstructor() {
        login(Roles.COURSE_INSTRUCTOR);
        staff(false, true);
    }

    /** 담당 여부를 정한다. 담당자와 관리자는 그 차수의 수강생이 아니다 */
    private void staff(boolean operator, boolean instructor) {
        when(classChecker.isOperator(CLASS_ID, CURRENT_USER_ID)).thenReturn(operator);
        when(classChecker.isInstructor(CLASS_ID, CURRENT_USER_ID)).thenReturn(instructor);
        when(classChecker.isStaff(CLASS_ID, CURRENT_USER_ID)).thenReturn(operator || instructor);
        when(enrollmentChecker.isOwner(ENROLLMENT_ID, CURRENT_USER_ID)).thenReturn(false);
    }

    /** 응시와 답안의 권한을 모두 가진 사용자로 로그인한다. 역할은 다룰 수 있는 범위만 정한다. */
    private static void login(String role) {
        login(role, PERMISSIONS);
    }

    /** 그 권한만 없는 과정 총괄 관리자로 로그인한다. */
    private static void loginWithout(String permission) {
        Set<String> permissions = new HashSet<>(PERMISSIONS);
        permissions.remove(permission);
        login(Roles.COURSE_MANAGER, permissions);
    }

    private static void login(String role, Set<String> permissions) {
        CurrentUser user = new CurrentUser(CURRENT_USER_ID, "tester", List.of(), Map.of(role, permissions));
        SecurityContextHolder.getContext().setAuthentication(AuthContextLoader.authenticationOf(user));
    }
}
