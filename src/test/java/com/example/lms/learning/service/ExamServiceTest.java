package com.example.lms.learning.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;
import java.util.UUID;
import java.util.function.Consumer;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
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
import com.example.lms.SystemRunnerTestConfig;
import com.example.lms.classes.service.ClassChecker;
import com.example.lms.classes.service.ClassService;
import com.example.lms.classes.service.EnrollmentChecker;
import com.example.lms.classes.service.dto.ClassResponse;
import com.example.lms.common.error.ApiException;
import com.example.lms.common.error.ApiException.FieldViolation;
import com.example.lms.common.error.CommonErrorCode;
import com.example.lms.course.repository.dto.QuestionType;
import com.example.lms.course.service.CourseService;
import com.example.lms.course.service.dto.CourseExamQuestionResponse;
import com.example.lms.course.service.dto.CourseExamResponse;
import com.example.lms.course.service.dto.CourseResponse;
import com.example.lms.learning.repository.ExamAttemptMapper;
import com.example.lms.learning.repository.ExamMapper;
import com.example.lms.learning.repository.ExamQuestionMapper;
import com.example.lms.learning.repository.dto.AttemptStatus;
import com.example.lms.learning.repository.dto.ExamAttemptEntity;
import com.example.lms.learning.repository.dto.ExamEntity;
import com.example.lms.learning.repository.dto.ExamOverviewEntity;
import com.example.lms.learning.repository.dto.ExamQuestionEntity;
import com.example.lms.learning.repository.dto.ExamScoreEntity;
import com.example.lms.learning.service.dto.ExamCreateRequest;
import com.example.lms.learning.service.dto.ExamMyAttemptResponse;
import com.example.lms.learning.service.dto.ExamQuestionCreateRequest;
import com.example.lms.learning.service.dto.ExamQuestionResponse;
import com.example.lms.learning.service.dto.ExamQuestionUpdateRequest;
import com.example.lms.learning.service.dto.ExamResponse;
import com.example.lms.learning.service.dto.ExamScoreResponse;
import com.example.lms.learning.service.dto.ExamUpdateRequest;
import com.example.lms.security.AuthContextLoader;
import com.example.lms.security.CurrentUser;
import com.example.lms.security.Permissions;
import com.example.lms.security.Roles;
import com.example.lms.security.SystemRunner;

import jakarta.validation.ConstraintViolationException;

/**
 * 시험과 문항의 기능을 유스케이스별로 묶어 확인한다. 매퍼와 다른 모듈의 Service, Checker는 목으로 대체하고, Service가 매퍼에 무엇을 넘기고 응답에
 * 무엇을 담는지를 확인한다. SQL이 거르고 정렬하는지는 {@code ExamMapperTest}와 {@code ExamQuestionMapperTest}가, 응시와 채점은
 * {@code ExamAttemptServiceTest}가 확인한다. 권한 확인과 검증, 접근 판단도 실제로 동작한다({@link ServiceTestConfig}).
 */
@SpringJUnitConfig({ServiceTestConfig.class, SystemRunnerTestConfig.class, ExamService.class,
        ExamAccessChecker.class})
class ExamServiceTest {

    private static final UUID CURRENT_USER_ID = UUID.fromString("019b0000-0000-7000-8000-000000000001");
    private static final UUID CLASS_ID = UUID.fromString("019b0000-0000-7000-8000-000000000002");
    private static final Instant OPEN_AT = Instant.parse("2026-03-01T00:00:00Z");
    private static final Instant CLOSE_AT = Instant.parse("2026-03-31T00:00:00Z");

    private static final Set<String> PERMISSIONS = Set.of(Permissions.EXAM_READ, Permissions.EXAM_CREATE,
            Permissions.EXAM_UPDATE, Permissions.EXAM_DELETE, Permissions.CLASS_CREATE);

    @Autowired
    private SystemRunner systemRunner;

    @Autowired
    private ExamService examService;

    @MockitoBean
    private ExamMapper examMapper;

    @MockitoBean
    private ExamQuestionMapper questionMapper;

    @MockitoBean
    private ExamAttemptMapper attemptMapper;

    @MockitoBean
    private ClassService classService;

    @MockitoBean
    private ClassChecker classChecker;

    @MockitoBean
    private EnrollmentChecker enrollmentChecker;

    @MockitoBean
    private CourseService courseService;

    @BeforeEach
    void 과정_총괄_관리자로_로그인한다() {
        login(Roles.COURSE_MANAGER);
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void ID가_null이면_입력_오류를_반환한다() {
        //1. ID에 null을 넘기면 그 파라미터의 입력 오류를 반환하는지 확인
        UUID id = UUID.randomUUID();
        assertInvalid(() -> examService.search(null), "search.classId");
        assertInvalid(() -> examService.create(null, createRequest()), "create.classId");
        assertInvalid(() -> examService.update(null, updateRequest()), "update.examId");
        assertInvalid(() -> examService.delete(null), "delete.examId");
        assertInvalid(() -> examService.searchQuestions(null), "searchQuestions.examId");
        assertInvalid(() -> examService.createQuestion(null, essayRequest()), "createQuestion.examId");
        assertInvalid(() -> examService.updateQuestion(null, null, questionUpdateRequest()), "updateQuestion.examId",
                "updateQuestion.examQuestionId");
        assertInvalid(() -> examService.deleteQuestion(id, null), "deleteQuestion.examQuestionId");
        assertInvalid(() -> examService.copyFromCourse(null, null), "copyFromCourse.classId",
                "copyFromCourse.courseId");

        //2. 시스템 처리도 같은지 확인
        systemRunner.run(() -> assertInvalid(() -> examService.searchRequiredScores(null),
                "searchRequiredScores.enrollmentId"));
    }

    @Nested
    @DisplayName("시험 목록 조회")
    class Search {

        // ---------- 담당자와 과정 총괄 관리자가 조회한다 ----------

        @Test
        void 과정_총괄_관리자에게는_모든_차수의_시험이_미채점_답안의_수와_함께_조회된다() {
            //1. 담당자로 지정되지 않은 차수의 시험 둘 준비
            ExamOverviewEntity first = overview("중간 시험");
            first.setUngradedAnswerCount(3);
            ExamOverviewEntity second = overview("기말 시험");
            exams(first, second);

            //2. 목록 조회
            List<ExamResponse> response = examService.search(CLASS_ID);

            //3. 매퍼가 준 순서대로 미채점 답안의 수와 함께 담겼는지 확인
            assertThat(response).extracting(ExamResponse::getTitle, ExamResponse::getUngradedAnswerCount)
                    .containsExactly(tuple("중간 시험", 3), tuple("기말 시험", 0));

            //4. 시험의 정보가 담기고 응시 현황은 null인지 확인
            assertExam(response.get(0), first);
            assertThat(response.get(0).getMyAttempt()).isNull();
        }

        @Test
        void 운영자와_강사에게는_담당하는_차수의_시험이_조회된다() {
            //1. 시험이 있는 차수 준비
            exams(overview("중간 시험"));

            //2. 그 차수의 운영자나 강사이면 조회되고 응시 현황은 null인지 확인
            for (Runnable loginAsStaff : List.<Runnable>of(ExamServiceTest.this::loginAsOperator,
                    ExamServiceTest.this::loginAsInstructor)) {
                loginAsStaff.run();
                assertThat(examService.search(CLASS_ID)).singleElement()
                        .satisfies(exam -> assertThat(exam.getMyAttempt()).isNull());
            }
        }

        @Test
        void 담당자이면서_수강생이면_담당자로_조회된다() {
            //1. 강사로 지정된 차수를 수강 중인 사용자 준비
            loginAsInstructor();
            when(examMapper.selectLearningEnrollmentId(CLASS_ID, CURRENT_USER_ID)).thenReturn(UUID.randomUUID());
            ExamOverviewEntity exam = overview("중간 시험");
            exam.setUngradedAnswerCount(3);
            exams(exam);

            //2. 미채점 답안의 수가 있고 응시 현황은 null인지 확인
            ExamResponse response = examService.search(CLASS_ID).get(0);
            assertThat(response.getUngradedAnswerCount()).isEqualTo(3);
            assertThat(response.getMyAttempt()).isNull();
        }

        // ---------- 학습자가 조회한다 ----------

        @Test
        void 학습자에게는_본인의_응시_횟수와_최고_점수와_합격_여부가_함께_조회된다() {
            //1. 불합격 뒤 합격하고 다시 응시 중인 시험, 불합격만 한 시험, 채점을 기다리는 시험 준비
            UUID enrollmentId = loginAsLearner();
            ExamOverviewEntity passed = overview("합격한 시험");
            passed.setUngradedAnswerCount(3);
            ExamOverviewEntity failed = overview("불합격한 시험");
            ExamOverviewEntity waiting = overview("채점을 기다리는 시험");
            exams(passed, failed, waiting);
            when(attemptMapper.selectListByEnrollmentId(enrollmentId)).thenReturn(List.of(
                    graded(passed, 50, false), graded(passed, 90, true), graded(passed, 80, true),
                    attempt(passed, AttemptStatus.IN_PROGRESS), graded(failed, 40, false),
                    attempt(waiting, AttemptStatus.SUBMITTED)));

            //2. 목록 조회
            List<ExamResponse> response = examService.search(CLASS_ID);

            //3. 시험마다 응시를 모두 세고, 확정된 응시의 최고 점수와 합격 여부가 담겼는지 확인
            assertThat(response).extracting(ExamResponse::getMyAttempt)
                    .extracting(ExamMyAttemptResponse::getAttemptCount, ExamMyAttemptResponse::getBestScore,
                            ExamMyAttemptResponse::getPassed)
                    .containsExactly(tuple(4, 90, true), tuple(1, 40, false), tuple(1, null, null));

            //4. 시험의 정보는 담기고, 다른 응시자의 정보인 미채점 답안의 수는 0인지 확인
            assertThat(response.get(0).getTitle()).isEqualTo("합격한 시험");
            assertThat(response.get(0).getUngradedAnswerCount()).isZero();
        }

        @Test
        void 응시한_적이_없는_시험은_응시_횟수가_0이고_점수와_합격_여부는_null이다() {
            //1. 응시 기록이 없는 시험 준비
            loginAsLearner();
            exams(overview("중간 시험"));

            //2. 응시 현황이 null이 아니라 0회인지 확인
            ExamMyAttemptResponse myAttempt = examService.search(CLASS_ID).get(0).getMyAttempt();
            assertThat(myAttempt.getAttemptCount()).isZero();
            assertThat(myAttempt.getBestScore()).isNull();
            assertThat(myAttempt.getPassed()).isNull();
        }

        @Test
        void 응시_기간이고_횟수가_남았고_진행_중인_응시가_없으면_응시할_수_있다() {
            //1. 최대 2회이고 지금이 응시 기간인 시험 준비
            UUID enrollmentId = loginAsLearner();
            ExamOverviewEntity exam = openExam(2);

            //2. 응시한 적이 없거나 한 번 제출했으면 응시할 수 있는지 확인
            assertThat(canAttempt(enrollmentId, exam)).isTrue();
            assertThat(canAttempt(enrollmentId, exam, graded(exam, 90, true))).isTrue();

            //3. 종료 시각이 지난 진행 중인 응시는 새로 시작할 때 자동 제출되므로 응시할 수 있는지 확인
            ExamAttemptEntity expired = attempt(exam, AttemptStatus.IN_PROGRESS);
            expired.setExpiresAt(Instant.now().minusSeconds(1));
            assertThat(canAttempt(enrollmentId, exam, expired)).isTrue();
        }

        @Test
        void 응시_기간이_아니거나_횟수를_모두_사용했거나_진행_중인_응시가_있으면_응시할_수_없다() {
            //1. 응시 기간의 전과 후이면 응시할 수 없는지 확인
            UUID enrollmentId = loginAsLearner();
            ExamOverviewEntity notYet = openExam(2);
            notYet.setOpenAt(Instant.now().plus(1, ChronoUnit.HOURS));
            assertThat(canAttempt(enrollmentId, notYet)).isFalse();
            ExamOverviewEntity closed = openExam(2);
            closed.setCloseAt(Instant.now().minusSeconds(1));
            assertThat(canAttempt(enrollmentId, closed)).isFalse();

            //2. 최대 횟수만큼 응시했으면 응시할 수 없는지 확인
            ExamOverviewEntity exam = openExam(2);
            assertThat(canAttempt(enrollmentId, exam, graded(exam, 40, false), graded(exam, 50, false))).isFalse();

            //3. 종료 시각이 지나지 않은 진행 중인 응시가 있으면 응시할 수 없는지 확인
            assertThat(canAttempt(enrollmentId, exam, attempt(exam, AttemptStatus.IN_PROGRESS))).isFalse();
        }

        @Test
        void 수료한_수강생에게도_시험이_조회되지만_응시할_수는_없다() {
            //1. 수강 중이 아니라 수료한 수강생으로 로그인
            UUID enrollmentId = loginAsLearner();
            when(enrollmentChecker.isEnrolled(CLASS_ID, CURRENT_USER_ID)).thenReturn(false);
            ExamOverviewEntity exam = openExam(2);
            exams(exam);
            when(attemptMapper.selectListByEnrollmentId(enrollmentId)).thenReturn(List.of(graded(exam, 90, true)));

            //2. 본인의 응시 결과가 조회되고 응시할 수 없는지 확인
            ExamMyAttemptResponse myAttempt = examService.search(CLASS_ID).get(0).getMyAttempt();
            assertThat(myAttempt.getBestScore()).isEqualTo(90);
            assertThat(myAttempt.isCanAttempt()).isFalse();
        }

        @Test
        void 시험이_없는_차수는_빈_목록이다() {
            //1. 담당자와 학습자에게 빈 목록이 조회되는지 확인
            assertThat(examService.search(CLASS_ID)).isEmpty();
            loginAsLearner();
            assertThat(examService.search(CLASS_ID)).isEmpty();
        }

        // ---------- 권한이나 조회 범위를 벗어나면 오류를 반환한다 ----------

        @Test
        void 담당하지도_수강하지도_않는_차수는_404이다() {
            //1. 수강 중이거나 수료한 수강 건이 없는 학습자, 담당하지 않는 운영자와 강사는 404인지 확인
            for (String role : List.of(Roles.LEARNER, Roles.COURSE_OPERATOR, Roles.COURSE_INSTRUCTOR)) {
                login(role);
                assertNotFound(() -> examService.search(CLASS_ID), "classId", CLASS_ID);
            }
        }

        @Test
        void 조회_권한이_없으면_403이다() {
            //1. 조회 권한이 없는 사용자로 로그인
            loginWithout(Permissions.EXAM_READ);

            //2. 조회하면 403인지 확인
            assertForbidden(() -> examService.search(CLASS_ID), Permissions.EXAM_READ);
        }

        /** 이 응시 기록이 있을 때 응시할 수 있다고 응답하는가 */
        private boolean canAttempt(UUID enrollmentId, ExamOverviewEntity exam, ExamAttemptEntity... attempts) {
            exams(exam);
            when(attemptMapper.selectListByEnrollmentId(enrollmentId)).thenReturn(List.of(attempts));
            return examService.search(CLASS_ID).get(0).getMyAttempt().isCanAttempt();
        }

        /** 지금이 응시 기간인 시험 */
        private ExamOverviewEntity openExam(int maxAttempts) {
            ExamOverviewEntity exam = overview("중간 시험");
            exam.setMaxAttempts(maxAttempts);
            exam.setOpenAt(Instant.now().minus(1, ChronoUnit.HOURS));
            exam.setCloseAt(Instant.now().plus(1, ChronoUnit.HOURS));
            return exam;
        }

        private void exams(ExamOverviewEntity... exams) {
            when(examMapper.selectListByClassId(CLASS_ID)).thenReturn(List.of(exams));
        }

        private ExamAttemptEntity graded(ExamOverviewEntity exam, int score, boolean passed) {
            ExamAttemptEntity attempt = attempt(exam, AttemptStatus.GRADED);
            attempt.setScore(score);
            attempt.setPassed(passed);
            return attempt;
        }

        private ExamAttemptEntity attempt(ExamOverviewEntity exam, AttemptStatus status) {
            ExamAttemptEntity attempt = new ExamAttemptEntity();
            attempt.setId(UUID.randomUUID());
            attempt.setExamId(exam.getId());
            attempt.setStatus(status);
            attempt.setExpiresAt(Instant.now().plus(10, ChronoUnit.MINUTES));
            return attempt;
        }

        /** 그 차수를 수강 중인 학습자로 로그인하고 수강 건의 ID를 반환한다. */
        private UUID loginAsLearner() {
            UUID enrollmentId = UUID.randomUUID();
            login(Roles.LEARNER);
            when(examMapper.selectLearningEnrollmentId(CLASS_ID, CURRENT_USER_ID)).thenReturn(enrollmentId);
            when(enrollmentChecker.isEnrolled(CLASS_ID, CURRENT_USER_ID)).thenReturn(true);
            return enrollmentId;
        }
    }

    @Nested
    @DisplayName("시험 등록")
    class Create {

        @Test
        void 운영자가_담당하는_차수에_시험을_등록한다() {
            //1. 앞뒤에 공백이 있는 제목으로 등록
            loginAsOperator();
            ExamCreateRequest request = createRequest();
            request.setTitle("  중간 시험  ");
            Instant before = Instant.now();
            UUID examId = examService.create(CLASS_ID, request).getExamId();

            //2. 요청한 값이 그 차수의 시험으로 저장되었는지 확인
            ExamEntity saved = savedExam();
            assertThat(saved.getClassId()).isEqualTo(CLASS_ID);
            assertThat(saved.getTitle()).isEqualTo("중간 시험");
            assertThat(saved.getTimeLimitMin()).isEqualTo(30);
            assertThat(saved.getPassScore()).isEqualTo(70);
            assertThat(saved.getMaxAttempts()).isEqualTo(2);
            assertThat(saved.isRequired()).isFalse();
            assertThat(saved.getOpenAt()).isEqualTo(OPEN_AT);
            assertThat(saved.getCloseAt()).isEqualTo(CLOSE_AT);

            //3. 생성한 ID를 응답하고 등록 일시와 수정 일시에 같은 시각을 넣었는지 확인
            assertThat(saved.getId()).isNotNull().isEqualTo(examId);
            assertThat(saved.getCreatedAt()).isBetween(before, Instant.now());
            assertThat(saved.getUpdatedAt()).isEqualTo(saved.getCreatedAt());
        }

        @Test
        void 과정_총괄_관리자는_운영하지_않는_차수에도_등록한다() {
            //1. 담당자로 지정되지 않은 차수에 등록
            examService.create(CLASS_ID, createRequest());

            //2. 그 차수의 시험으로 저장되었는지 확인
            assertThat(savedExam().getClassId()).isEqualTo(CLASS_ID);
        }

        // ---------- 입력이 올바르지 않으면 오류를 반환한다 ----------

        @Test
        void 필수_항목이_누락된_경우_등록할_수_없다() {
            //1. 모든 필수 항목이 없는 요청
            assertInvalid(() -> examService.create(CLASS_ID, new ExamCreateRequest()), "create.request.title",
                    "create.request.timeLimitMin", "create.request.passScore", "create.request.maxAttempts",
                    "create.request.openAt", "create.request.closeAt");

            //2. 제목이 공백뿐인 요청
            assertInvalidWhen(request -> request.setTitle(" "), "title");
            verify(examMapper, never()).insert(any());
        }

        @Test
        void 제목과_제한_시간과_합격_점수와_응시_횟수가_허용_범위를_벗어나면_등록할_수_없다() {
            //1. 범위를 1씩 벗어난 값은 오류를 반환하는지 확인
            assertInvalidWhen(request -> request.setTitle("가".repeat(201)), "title");
            assertInvalidWhen(request -> request.setTimeLimitMin(0), "timeLimitMin");
            assertInvalidWhen(request -> request.setTimeLimitMin(301), "timeLimitMin");
            assertInvalidWhen(request -> request.setPassScore(-1), "passScore");
            assertInvalidWhen(request -> request.setPassScore(101), "passScore");
            assertInvalidWhen(request -> request.setMaxAttempts(0), "maxAttempts");
            assertInvalidWhen(request -> request.setMaxAttempts(11), "maxAttempts");
            verify(examMapper, never()).insert(any());

            //2. 범위의 양 끝은 등록되는지 확인
            ExamCreateRequest request = createRequest();
            request.setTitle("가".repeat(200));
            request.setTimeLimitMin(1);
            request.setPassScore(0);
            request.setMaxAttempts(1);
            examService.create(CLASS_ID, request);
            request.setTimeLimitMin(300);
            request.setPassScore(100);
            request.setMaxAttempts(10);
            examService.create(CLASS_ID, request);
            verify(examMapper, times(2)).insert(any());
        }

        @Test
        void 응시_종료가_응시_시작과_같거나_빠르면_등록할_수_없다() {
            //1. 같은 일시와 1초 빠른 일시는 오류를 반환하는지 확인
            assertInvalidWhen(request -> request.setCloseAt(OPEN_AT), "closeAt");
            assertInvalidWhen(request -> request.setCloseAt(OPEN_AT.minusSeconds(1)), "closeAt");
            verify(examMapper, never()).insert(any());
        }

        // ---------- 권한이나 관리 범위를 벗어나면 오류를 반환한다 ----------

        @Test
        void 운영하지_않는_차수에는_등록할_수_없고_404이다() {
            //1. 다른 운영자가 담당하는 차수이면 404인지 확인
            login(Roles.COURSE_OPERATOR);
            assertNotFound(() -> examService.create(CLASS_ID, createRequest()), "classId", CLASS_ID);

            //2. 강사로만 지정된 차수도 같은지 확인
            loginAsInstructor();
            assertNotFound(() -> examService.create(CLASS_ID, createRequest()), "classId", CLASS_ID);
            verify(examMapper, never()).insert(any());
        }

        @Test
        void 등록_권한이_없으면_입력_오류가_있어도_403이다() {
            //1. 등록 권한이 없는 사용자로 로그인
            loginWithout(Permissions.EXAM_CREATE);

            //2. 필수 항목이 없는 요청이어도 403인지 확인
            assertForbidden(() -> examService.create(CLASS_ID, new ExamCreateRequest()), Permissions.EXAM_CREATE);
        }

        private void assertInvalidWhen(Consumer<ExamCreateRequest> values, String field) {
            ExamCreateRequest request = createRequest();
            values.accept(request);
            assertInvalid(() -> examService.create(CLASS_ID, request), "create.request." + field);
        }
    }

    @Nested
    @DisplayName("시험 수정")
    class Update {

        @Test
        void 응시_기록이_없는_시험은_모든_항목을_수정한다() {
            //1. 응시 기록이 없는 시험 준비
            loginAsOperator();
            ExamEntity exam = exam();
            Instant before = exam.getUpdatedAt();
            ExamOverviewEntity overview = overview("변경한 시험");
            when(examMapper.selectOverviewById(exam.getId())).thenReturn(overview);

            //2. 모든 항목 수정
            ExamUpdateRequest request = updateRequest();
            request.setTitle(" 변경한 시험 ");
            request.setTimeLimitMin(60);
            request.setPassScore(80);
            request.setMaxAttempts(5);
            request.setRequired(false);
            request.setOpenAt(OPEN_AT.plusSeconds(1));
            request.setCloseAt(CLOSE_AT.minusSeconds(1));
            ExamResponse response = examService.update(exam.getId(), request);

            //3. 변경한 값과 수정 일시로 저장하고 소속 차수는 그대로인지 확인
            verify(examMapper).update(exam);
            assertThat(exam.getTitle()).isEqualTo("변경한 시험");
            assertThat(exam.getTimeLimitMin()).isEqualTo(60);
            assertThat(exam.getPassScore()).isEqualTo(80);
            assertThat(exam.getMaxAttempts()).isEqualTo(5);
            assertThat(exam.isRequired()).isFalse();
            assertThat(exam.getOpenAt()).isEqualTo(OPEN_AT.plusSeconds(1));
            assertThat(exam.getCloseAt()).isEqualTo(CLOSE_AT.minusSeconds(1));
            assertThat(exam.getUpdatedAt()).isAfter(before);
            assertThat(exam.getClassId()).isEqualTo(CLASS_ID);

            //4. 저장한 뒤 다시 조회한 시험을 반환하는지 확인
            assertExam(response, overview);
        }

        @Test
        void 응시_기록이_있는_시험은_제목을_수정하고_응시_종료_일시를_연장한다() {
            //1. 응시 기록이 있는 시험 준비
            ExamEntity exam = attemptedExam();
            when(examMapper.selectOverviewById(exam.getId())).thenReturn(overview("변경한 시험"));

            //2. 제목만 변경
            ExamUpdateRequest request = updateRequest();
            request.setTitle("변경한 시험");
            examService.update(exam.getId(), request);
            assertThat(exam.getTitle()).isEqualTo("변경한 시험");

            //3. 응시 종료 일시를 연장
            request.setCloseAt(CLOSE_AT.plusSeconds(1));
            examService.update(exam.getId(), request);
            assertThat(exam.getCloseAt()).isEqualTo(CLOSE_AT.plusSeconds(1));
            verify(examMapper, times(2)).update(exam);
        }

        // ---------- 입력이 올바르지 않으면 오류를 반환한다 ----------

        @Test
        void 필수_항목이_누락되었거나_허용_범위를_벗어나면_수정할_수_없다() {
            //1. 모든 필수 항목이 없는 요청
            UUID examId = exam().getId();
            assertInvalid(() -> examService.update(examId, new ExamUpdateRequest()), "update.request.title",
                    "update.request.timeLimitMin", "update.request.passScore", "update.request.maxAttempts",
                    "update.request.openAt", "update.request.closeAt");

            //2. 범위를 1씩 벗어난 요청
            assertInvalidWhen(examId, request -> request.setTitle("가".repeat(201)), "title");
            assertInvalidWhen(examId, request -> request.setTimeLimitMin(0), "timeLimitMin");
            assertInvalidWhen(examId, request -> request.setTimeLimitMin(301), "timeLimitMin");
            assertInvalidWhen(examId, request -> request.setPassScore(-1), "passScore");
            assertInvalidWhen(examId, request -> request.setPassScore(101), "passScore");
            assertInvalidWhen(examId, request -> request.setMaxAttempts(0), "maxAttempts");
            assertInvalidWhen(examId, request -> request.setMaxAttempts(11), "maxAttempts");
            verify(examMapper, never()).update(any());
        }

        @Test
        void 응시_종료가_응시_시작과_같거나_빠르면_수정할_수_없다() {
            //1. 같은 일시와 1초 빠른 일시는 오류를 반환하는지 확인
            UUID examId = exam().getId();
            assertInvalidWhen(examId, request -> request.setCloseAt(OPEN_AT), "closeAt");
            assertInvalidWhen(examId, request -> request.setCloseAt(OPEN_AT.minusSeconds(1)), "closeAt");
            verify(examMapper, never()).update(any());
        }

        // ---------- 허용되지 않는 상태이면 오류를 반환한다 ----------

        @Test
        void 응시_기록이_있는_시험의_제한_시간과_합격_점수와_최대_응시_횟수와_필수_여부는_변경할_수_없다() {
            //1. 하나씩만 변경해도 오류를 반환하는지 확인
            assertInvalidStateWhen(request -> request.setTimeLimitMin(31));
            assertInvalidStateWhen(request -> request.setPassScore(69));
            assertInvalidStateWhen(request -> request.setMaxAttempts(3));
            assertInvalidStateWhen(request -> request.setRequired(false));
        }

        @Test
        void 응시_기록이_있는_시험의_응시_시작은_변경할_수_없고_응시_종료는_앞당길_수_없다() {
            //1. 응시 시작을 앞이나 뒤로 변경하면 오류를 반환하는지 확인
            assertInvalidStateWhen(request -> request.setOpenAt(OPEN_AT.minusSeconds(1)));
            assertInvalidStateWhen(request -> request.setOpenAt(OPEN_AT.plusSeconds(1)));

            //2. 응시 종료를 1초 앞당기면 오류를 반환하는지 확인
            assertInvalidStateWhen(request -> request.setCloseAt(CLOSE_AT.minusSeconds(1)));
        }

        // ---------- 권한이나 관리 범위를 벗어나면 오류를 반환한다 ----------

        @Test
        void 범위_밖의_시험은_없는_시험과_같은_404이다() {
            //1. 범위 밖의 시험과 없는 시험이 모두 404이고 저장하지 않는지 확인
            assertOutOfScopeNotFound(examId -> examService.update(examId, updateRequest()));
            verify(examMapper, never()).update(any());
        }

        @Test
        void 수정_권한이_없으면_403이다() {
            //1. 수정 권한이 없는 사용자로 로그인
            loginWithout(Permissions.EXAM_UPDATE);

            //2. 수정하면 403인지 확인
            assertForbidden(() -> examService.update(exam().getId(), updateRequest()), Permissions.EXAM_UPDATE);
        }

        private void assertInvalidWhen(UUID examId, Consumer<ExamUpdateRequest> values, String field) {
            ExamUpdateRequest request = updateRequest();
            values.accept(request);
            assertInvalid(() -> examService.update(examId, request), "update.request." + field);
        }

        /** 응시 기록이 있는 시험을 이렇게 변경하면 저장하지 않고 오류를 반환하는지 확인한다. */
        private void assertInvalidStateWhen(Consumer<ExamUpdateRequest> values) {
            UUID examId = attemptedExam().getId();
            ExamUpdateRequest request = updateRequest();
            values.accept(request);
            assertInvalidState(() -> examService.update(examId, request), examId);
            verify(examMapper, never()).update(any());
        }
    }

    @Nested
    @DisplayName("시험 삭제")
    class Delete {

        @Test
        void 응시_기록이_없는_시험을_문항과_함께_삭제한다() {
            //1. 운영하는 차수의 시험 삭제
            loginAsOperator();
            UUID examId = exam().getId();
            examService.delete(examId);

            //2. 외래키가 있으므로 문항을 먼저 삭제했는지 확인
            InOrder order = inOrder(questionMapper, examMapper);
            order.verify(questionMapper).deleteByExamId(examId);
            order.verify(examMapper).delete(examId);
        }

        @Test
        void 응시_기록이_있는_시험은_삭제할_수_없다() {
            //1. 응시 기록이 있는 시험을 삭제하면 오류를 반환하는지 확인
            UUID examId = attemptedExam().getId();
            assertInvalidState(() -> examService.delete(examId), examId);

            //2. 시험과 문항을 삭제하지 않았는지 확인
            assertNotDeleted();
        }

        @Test
        void 범위_밖의_시험은_없는_시험과_같은_404이다() {
            //1. 범위 밖의 시험과 없는 시험이 모두 404이고 삭제하지 않는지 확인
            assertOutOfScopeNotFound(examService::delete);
            assertNotDeleted();
        }

        @Test
        void 삭제_권한이_없으면_403이다() {
            //1. 삭제 권한이 없는 사용자로 로그인
            loginWithout(Permissions.EXAM_DELETE);

            //2. 삭제하면 403인지 확인
            assertForbidden(() -> examService.delete(exam().getId()), Permissions.EXAM_DELETE);
        }

        private void assertNotDeleted() {
            verify(questionMapper, never()).deleteByExamId(any());
            verify(examMapper, never()).delete(any());
        }
    }

    @Nested
    @DisplayName("시험 문항 목록 조회")
    class SearchQuestions {

        @Test
        void 문항이_정답과_함께_조회된다() {
            //1. 객관식과 서술형 문항이 있는 시험 준비
            ExamEntity exam = exam();
            ExamQuestionEntity multiple = question(exam);
            ExamQuestionEntity essay = question(exam);
            essay.setType(QuestionType.ESSAY);
            essay.setChoicesJson(null);
            essay.setAnswer(null);
            when(questionMapper.selectListByExamId(exam.getId())).thenReturn(List.of(multiple, essay));

            //2. 문항 목록 조회
            List<ExamQuestionResponse> response = examService.searchQuestions(exam.getId());

            //3. 매퍼가 준 순서대로 선택지, 정답과 함께 담겼는지 확인
            assertThat(response).extracting(ExamQuestionResponse::getId, ExamQuestionResponse::getExamId,
                            ExamQuestionResponse::getType, ExamQuestionResponse::getQuestion,
                            ExamQuestionResponse::getChoices, ExamQuestionResponse::getAnswer,
                            ExamQuestionResponse::getPoints, ExamQuestionResponse::getSortOrder)
                    .containsExactly(
                            tuple(multiple.getId(), exam.getId(), QuestionType.MULTIPLE, "문항", List.of("가", "나"),
                                    "2", 10, 1),
                            tuple(essay.getId(), exam.getId(), QuestionType.ESSAY, "문항", null, null, 10, 1));
        }

        @Test
        void 운영자와_강사는_담당하는_차수의_문항을_조회한다() {
            //1. 문항이 하나 있는 시험 준비
            ExamEntity exam = exam();
            ExamQuestionEntity question = question(exam);
            when(questionMapper.selectListByExamId(exam.getId())).thenReturn(List.of(question));

            //2. 그 차수의 운영자와 강사가 조회할 수 있는지 확인
            loginAsOperator();
            assertThat(examService.searchQuestions(exam.getId())).hasSize(1);
            loginAsInstructor();
            assertThat(examService.searchQuestions(exam.getId())).hasSize(1);
        }

        @Test
        void 문항이_없는_시험은_빈_목록이다() {
            //1. 문항이 없는 시험의 문항 목록이 비어 있는지 확인
            assertThat(examService.searchQuestions(exam().getId())).isEmpty();
        }

        @Test
        void 담당하지_않는_차수의_시험은_없는_시험과_같은_404이다() {
            //1. 담당하지 않는 차수의 시험과 없는 시험이 모두 404인지 확인
            assertUnassignedNotFound(examService::searchQuestions);
        }

        @Test
        void 수강생은_정답이_포함된_문항_목록을_조회할_수_없다() {
            //1. 그 차수를 수강 중인 학습자로 로그인
            UUID examId = exam().getId();
            login(Roles.LEARNER);
            when(enrollmentChecker.isEnrolled(CLASS_ID, CURRENT_USER_ID)).thenReturn(true);
            when(examMapper.selectLearningEnrollmentId(CLASS_ID, CURRENT_USER_ID)).thenReturn(UUID.randomUUID());

            //2. 조회 권한이 있어도 404인지 확인
            assertNotFound(() -> examService.searchQuestions(examId), "examId", examId);
        }

        @Test
        void 조회_권한이_없으면_403이다() {
            //1. 조회 권한이 없는 사용자로 로그인
            loginWithout(Permissions.EXAM_READ);

            //2. 조회하면 403인지 확인
            assertForbidden(() -> examService.searchQuestions(exam().getId()), Permissions.EXAM_READ);
        }
    }

    @Nested
    @DisplayName("시험 문항 등록")
    class CreateQuestion {

        @Test
        void 객관식_문항을_선택지와_정답과_함께_등록한다() {
            //1. 운영하는 차수의 시험에 등록
            loginAsOperator();
            UUID examId = exam().getId();
            Instant before = Instant.now();
            UUID questionId = examService.createQuestion(examId, multipleRequest(List.of("가", "나"), "2"))
                    .getExamQuestionId();

            //2. 요청한 값이 그 시험의 문항으로 저장되었는지 확인
            ExamQuestionEntity saved = savedQuestion();
            assertThat(saved.getExamId()).isEqualTo(examId);
            assertThat(saved.getType()).isEqualTo(QuestionType.MULTIPLE);
            assertThat(saved.getQuestion()).isEqualTo("문항");
            assertThat(saved.getChoicesJson()).isEqualTo("[\"가\",\"나\"]");
            assertThat(saved.getAnswer()).isEqualTo("2");
            assertThat(saved.getPoints()).isEqualTo(20);
            assertThat(saved.getSortOrder()).isEqualTo(3);

            //3. 생성한 ID를 응답하고 등록 일시를 넣었는지 확인
            assertThat(saved.getId()).isNotNull().isEqualTo(questionId);
            assertThat(saved.getCreatedAt()).isBetween(before, Instant.now());
        }

        @Test
        void 단답_문항은_정답의_앞뒤_공백을_제거하고_선택지_없이_저장한다() {
            //1. 앞뒤에 공백이 있는 정답과 선택지를 요청
            ExamQuestionCreateRequest request = shortRequest(" 서울 ");
            request.setChoices(List.of("가", "나"));
            examService.createQuestion(exam().getId(), request);

            //2. 공백을 제거한 정답만 저장되었는지 확인
            ExamQuestionEntity saved = savedQuestion();
            assertThat(saved.getType()).isEqualTo(QuestionType.SHORT);
            assertThat(saved.getAnswer()).isEqualTo("서울");
            assertThat(saved.getChoicesJson()).isNull();
        }

        @Test
        void 서술형_문항은_선택지와_정답_없이_저장한다() {
            //1. 선택지와 정답이 있는 서술형을 요청
            ExamQuestionCreateRequest request = essayRequest();
            request.setChoices(List.of("가", "나"));
            request.setAnswer("정답");
            examService.createQuestion(exam().getId(), request);

            //2. 선택지와 정답이 저장되지 않았는지 확인
            ExamQuestionEntity saved = savedQuestion();
            assertThat(saved.getType()).isEqualTo(QuestionType.ESSAY);
            assertThat(saved.getChoicesJson()).isNull();
            assertThat(saved.getAnswer()).isNull();
        }

        // ---------- 입력이 올바르지 않으면 오류를 반환한다 ----------

        @Test
        void 필수_항목이_누락되었거나_허용_범위를_벗어나면_등록할_수_없다() {
            //1. 모든 필수 항목이 없는 요청
            UUID examId = exam().getId();
            assertInvalid(() -> examService.createQuestion(examId, new ExamQuestionCreateRequest()),
                    "createQuestion.request.type", "createQuestion.request.question", "createQuestion.request.points",
                    "createQuestion.request.sortOrder");

            //2. 범위를 1씩 벗어난 요청
            assertInvalidWhen(examId, request -> request.setQuestion(" "), "question");
            assertInvalidWhen(examId, request -> request.setQuestion("가".repeat(2001)), "question");
            assertInvalidWhen(examId, request -> request.setPoints(0), "points");
            assertInvalidWhen(examId, request -> request.setPoints(101), "points");
            assertInvalidWhen(examId, request -> request.setSortOrder(0), "sortOrder");
            assertNotCreated();

            //3. 범위의 양 끝은 등록되는지 확인
            ExamQuestionCreateRequest request = essayRequest();
            request.setQuestion("가".repeat(2000));
            request.setPoints(1);
            request.setSortOrder(1);
            examService.createQuestion(examId, request);
            request.setPoints(100);
            examService.createQuestion(examId, request);
            verify(questionMapper, times(2)).insert(any());
        }

        @Test
        void 객관식의_선택지가_2개에서_10개가_아니거나_각_항목이_1자에서_500자가_아니면_등록할_수_없다() {
            //1. 선택지가 누락되었거나 1개이거나 11개인 경우
            assertInvalidQuestion(multipleRequest(null, "1"), "choices", CommonErrorCode.COMMON_REQUIRED);
            assertInvalidQuestion(multipleRequest(List.of("가"), "1"), "choices",
                    CommonErrorCode.COMMON_NOT_ALLOWED_VALUE);
            assertInvalidQuestion(multipleRequest(Collections.nCopies(11, "가"), "1"), "choices",
                    CommonErrorCode.COMMON_LIMIT_EXCEEDED);

            //2. 공백뿐이거나 501자인 항목이 있는 경우
            assertInvalidQuestion(multipleRequest(List.of("가", " "), "1"), "choices[1]",
                    CommonErrorCode.COMMON_NOT_BLANK);
            assertInvalidQuestion(multipleRequest(List.of("가".repeat(501), "나"), "1"), "choices[0]",
                    CommonErrorCode.COMMON_SIZE);
        }

        @Test
        void 객관식의_정답이_선택지의_번호가_아니면_등록할_수_없다() {
            //1. 정답이 누락된 경우
            assertInvalidQuestion(multipleRequest(List.of("가", "나"), null), "answer",
                    CommonErrorCode.COMMON_REQUIRED);

            //2. 선택지가 2개인데 정답이 0, 3, 글자인 경우
            for (String answer : List.of("0", "3", "가")) {
                assertInvalidQuestion(multipleRequest(List.of("가", "나"), answer), "answer",
                        CommonErrorCode.COMMON_NOT_ALLOWED_VALUE);
            }
        }

        @Test
        void 단답의_정답이_누락되었거나_500자를_초과하면_등록할_수_없다() {
            //1. 정답이 누락되었거나 공백뿐인 경우
            assertInvalidQuestion(shortRequest(null), "answer", CommonErrorCode.COMMON_REQUIRED);
            assertInvalidQuestion(shortRequest(" "), "answer", CommonErrorCode.COMMON_NOT_BLANK);

            //2. 정답이 501자인 경우
            assertInvalid(() -> examService.createQuestion(exam().getId(), shortRequest("가".repeat(501))),
                    "createQuestion.request.answer");
            assertNotCreated();
        }

        @Test
        void 정렬_순서가_시험_안에서_중복되면_등록할_수_없다() {
            //1. 정렬 순서 3을 이미 사용 중인 시험에 같은 순서로 등록하면 오류를 반환하는지 확인
            UUID examId = exam().getId();
            when(questionMapper.existsBySortOrder(examId, 3, null)).thenReturn(true);
            assertViolation(() -> examService.createQuestion(examId, essayRequest()), "sortOrder",
                    CommonErrorCode.COMMON_DUPLICATE_VALUE);
            assertNotCreated();
        }

        // ---------- 허용되지 않는 상태이거나 범위를 벗어나면 오류를 반환한다 ----------

        @Test
        void 응시_기록이_있는_시험에는_문항을_등록할_수_없다() {
            //1. 응시 기록이 있는 시험에 등록하면 오류를 반환하는지 확인
            UUID examId = attemptedExam().getId();
            assertInvalidState(() -> examService.createQuestion(examId, essayRequest()), examId);
            assertNotCreated();
        }

        @Test
        void 범위_밖의_시험은_없는_시험과_같은_404이다() {
            //1. 범위 밖의 시험과 없는 시험이 모두 404이고 저장하지 않는지 확인
            assertOutOfScopeNotFound(examId -> examService.createQuestion(examId, essayRequest()));
            assertNotCreated();
        }

        @Test
        void 시험_수정_권한이_없으면_403이다() {
            //1. 시험 수정 권한이 없는 사용자로 로그인
            loginWithout(Permissions.EXAM_UPDATE);

            //2. 등록하면 403인지 확인
            assertForbidden(() -> examService.createQuestion(exam().getId(), essayRequest()),
                    Permissions.EXAM_UPDATE);
        }

        private void assertInvalidWhen(UUID examId, Consumer<ExamQuestionCreateRequest> values, String field) {
            ExamQuestionCreateRequest request = essayRequest();
            values.accept(request);
            assertInvalid(() -> examService.createQuestion(examId, request), "createQuestion.request." + field);
        }

        private void assertInvalidQuestion(ExamQuestionCreateRequest request, String field, CommonErrorCode reason) {
            assertViolation(() -> examService.createQuestion(exam().getId(), request), field, reason);
            assertNotCreated();
        }

        private void assertNotCreated() {
            verify(questionMapper, never()).insert(any());
        }
    }

    @Nested
    @DisplayName("시험 문항 수정")
    class UpdateQuestion {

        @Test
        void 문항의_모든_항목을_교체하고_정답과_함께_반환한다() {
            //1. 객관식 문항을 단답으로 변경
            loginAsOperator();
            ExamEntity exam = exam();
            ExamQuestionEntity question = question(exam);
            ExamQuestionResponse response = examService.updateQuestion(exam.getId(), question.getId(),
                    questionUpdateRequest());

            //2. 요청한 값으로 저장하고 단답이므로 선택지를 삭제했는지 확인
            verify(questionMapper).update(question);
            assertThat(question.getType()).isEqualTo(QuestionType.SHORT);
            assertThat(question.getQuestion()).isEqualTo("변경한 문항");
            assertThat(question.getChoicesJson()).isNull();
            assertThat(question.getAnswer()).isEqualTo("서울");
            assertThat(question.getPoints()).isEqualTo(30);
            assertThat(question.getSortOrder()).isEqualTo(2);

            //3. 변경한 문항이 정답과 함께 반환되는지 확인
            assertThat(response.getId()).isEqualTo(question.getId());
            assertThat(response.getType()).isEqualTo(QuestionType.SHORT);
            assertThat(response.getAnswer()).isEqualTo("서울");
            assertThat(response.getChoices()).isNull();
        }

        @Test
        void 정렬_순서의_중복은_자신을_제외하고_확인한다() {
            //1. 다른 문항이 정렬 순서 2를 사용하지 않으면 수정되는지 확인
            ExamEntity exam = exam();
            ExamQuestionEntity question = question(exam);
            examService.updateQuestion(exam.getId(), question.getId(), questionUpdateRequest());
            verify(questionMapper).update(question);

            //2. 자신을 제외한 다른 문항이 사용 중이면 오류를 반환하는지 확인
            when(questionMapper.existsBySortOrder(exam.getId(), 2, question.getId())).thenReturn(true);
            assertViolation(() -> examService.updateQuestion(exam.getId(), question.getId(), questionUpdateRequest()),
                    "sortOrder", CommonErrorCode.COMMON_DUPLICATE_VALUE);
            verify(questionMapper, times(1)).update(any());
        }

        @Test
        void 필수_항목이_누락되었거나_유형별_규칙에_어긋나면_수정할_수_없다() {
            //1. 모든 필수 항목이 없는 요청
            ExamEntity exam = exam();
            UUID questionId = question(exam).getId();
            assertInvalid(() -> examService.updateQuestion(exam.getId(), questionId, new ExamQuestionUpdateRequest()),
                    "updateQuestion.request.type", "updateQuestion.request.question", "updateQuestion.request.points",
                    "updateQuestion.request.sortOrder");

            //2. 범위를 1씩 벗어난 요청
            ExamQuestionUpdateRequest outOfRange = questionUpdateRequest();
            outOfRange.setQuestion("가".repeat(2001));
            outOfRange.setAnswer("가".repeat(501));
            outOfRange.setPoints(101);
            outOfRange.setSortOrder(0);
            assertInvalid(() -> examService.updateQuestion(exam.getId(), questionId, outOfRange),
                    "updateQuestion.request.question", "updateQuestion.request.answer",
                    "updateQuestion.request.points", "updateQuestion.request.sortOrder");

            //3. 단답의 정답이 누락되었거나 객관식의 선택지가 1개인 요청
            ExamQuestionUpdateRequest noAnswer = questionUpdateRequest();
            noAnswer.setAnswer(null);
            assertViolation(() -> examService.updateQuestion(exam.getId(), questionId, noAnswer), "answer",
                    CommonErrorCode.COMMON_REQUIRED);
            ExamQuestionUpdateRequest oneChoice = questionUpdateRequest();
            oneChoice.setType(QuestionType.MULTIPLE);
            oneChoice.setChoices(List.of("가"));
            oneChoice.setAnswer("1");
            assertViolation(() -> examService.updateQuestion(exam.getId(), questionId, oneChoice), "choices",
                    CommonErrorCode.COMMON_NOT_ALLOWED_VALUE);
            verify(questionMapper, never()).update(any());
        }

        @Test
        void 응시_기록이_있는_시험의_문항은_수정할_수_없다() {
            //1. 응시 기록이 있는 시험의 문항을 수정하면 오류를 반환하는지 확인
            ExamEntity exam = attemptedExam();
            UUID questionId = question(exam).getId();
            assertInvalidState(() -> examService.updateQuestion(exam.getId(), questionId, questionUpdateRequest()),
                    exam.getId());
            verify(questionMapper, never()).update(any());
        }

        @Test
        void 범위_밖의_시험은_없는_시험과_같은_404이다() {
            //1. 범위 밖의 시험과 없는 시험이 모두 404인지 확인
            assertOutOfScopeNotFound(
                    examId -> examService.updateQuestion(examId, UUID.randomUUID(), questionUpdateRequest()));
        }

        @Test
        void 다른_시험의_문항은_없는_문항과_같은_404이다() {
            //1. 응시 기록이 있어도 상태보다 먼저 404인지 확인
            UUID examId = attemptedExam().getId();
            assertQuestionNotFound(
                    questionId -> examService.updateQuestion(examId, questionId, questionUpdateRequest()));
            verify(questionMapper, never()).update(any());
        }

        @Test
        void 시험_수정_권한이_없으면_403이다() {
            //1. 시험 수정 권한이 없는 사용자로 로그인
            loginWithout(Permissions.EXAM_UPDATE);

            //2. 수정하면 403인지 확인
            assertForbidden(() -> examService.updateQuestion(UUID.randomUUID(), UUID.randomUUID(),
                    questionUpdateRequest()), Permissions.EXAM_UPDATE);
        }
    }

    @Nested
    @DisplayName("시험 문항 삭제")
    class DeleteQuestion {

        @Test
        void 문항을_삭제한다() {
            //1. 운영하는 차수의 문항 삭제
            loginAsOperator();
            ExamEntity exam = exam();
            UUID questionId = question(exam).getId();
            examService.deleteQuestion(exam.getId(), questionId);

            //2. 그 문항만 삭제했는지 확인
            verify(questionMapper).delete(questionId);
            verify(questionMapper, never()).deleteByExamId(any());
        }

        @Test
        void 응시_기록이_있는_시험의_문항은_삭제할_수_없다() {
            //1. 응시 기록이 있는 시험의 문항을 삭제하면 오류를 반환하는지 확인
            ExamEntity exam = attemptedExam();
            UUID questionId = question(exam).getId();
            assertInvalidState(() -> examService.deleteQuestion(exam.getId(), questionId), exam.getId());
            verify(questionMapper, never()).delete(any());
        }

        @Test
        void 범위_밖의_시험은_없는_시험과_같은_404이다() {
            //1. 범위 밖의 시험과 없는 시험이 모두 404인지 확인
            assertOutOfScopeNotFound(examId -> examService.deleteQuestion(examId, UUID.randomUUID()));
        }

        @Test
        void 다른_시험의_문항은_없는_문항과_같은_404이다() {
            //1. 응시 기록이 있어도 상태보다 먼저 404인지 확인
            UUID examId = attemptedExam().getId();
            assertQuestionNotFound(questionId -> examService.deleteQuestion(examId, questionId));
            verify(questionMapper, never()).delete(any());
        }

        @Test
        void 시험_수정_권한이_없으면_403이다() {
            //1. 시험 삭제 권한은 있고 수정 권한만 없는 사용자로 로그인
            loginWithout(Permissions.EXAM_UPDATE);

            //2. 삭제하면 403인지 확인
            assertForbidden(() -> examService.deleteQuestion(UUID.randomUUID(), UUID.randomUUID()),
                    Permissions.EXAM_UPDATE);
        }
    }

    @Nested
    @DisplayName("과정의 시험 복제")
    class CopyFromCourse {

        private final UUID courseId = UUID.randomUUID();

        @BeforeEach
        void 차수의_기간은_3월이고_기본_시간대는_서울이다() {
            // MessageConfig를 띄우지 않으므로 직접 넣는다. 다른 테스트가 사용하므로 삭제하지 않는다
            LocaleContextHolder.setDefaultTimeZone(TimeZone.getTimeZone("Asia/Seoul"));
            ClassResponse courseClass = new ClassResponse();
            courseClass.setStartDate(LocalDate.of(2026, 3, 1));
            courseClass.setEndDate(LocalDate.of(2026, 3, 31));
            when(classService.get(CLASS_ID)).thenReturn(courseClass);
        }

        @AfterEach
        void clearTimeZone() {
            LocaleContextHolder.resetLocaleContext();
        }

        @Test
        void 과정의_시험이_문항과_함께_차수의_시험으로_복제된다() {
            //1. 문항이 둘인 시험과 문항이 없는 시험이 있는 과정 준비
            CourseExamResponse midterm = courseExam("중간 시험",
                    courseQuestion(QuestionType.MULTIPLE, List.of("가", "나"), "2", 1),
                    courseQuestion(QuestionType.ESSAY, null, null, 2));
            course(midterm, courseExam("기말 시험"));

            //2. 복제
            Instant before = Instant.now();
            examService.copyFromCourse(CLASS_ID, courseId);

            //3. 시험이 새 ID로 그 차수에 저장되었는지 확인
            ArgumentCaptor<ExamEntity> exams = ArgumentCaptor.forClass(ExamEntity.class);
            verify(examMapper, times(2)).insert(exams.capture());
            assertThat(exams.getAllValues()).extracting(ExamEntity::getTitle).containsExactly("중간 시험", "기말 시험");
            ExamEntity copy = exams.getAllValues().get(0);
            assertThat(exams.getAllValues()).extracting(ExamEntity::getId)
                    .doesNotContain(null, midterm.getId()).doesNotHaveDuplicates();
            assertThat(copy.getClassId()).isEqualTo(CLASS_ID);
            assertThat(copy.getTimeLimitMin()).isEqualTo(45);
            assertThat(copy.getPassScore()).isEqualTo(60);
            assertThat(copy.getMaxAttempts()).isEqualTo(3);
            assertThat(copy.isRequired()).isFalse();

            //4. 문항이 정답, 배점, 순서와 함께 복제한 시험에 저장되었는지 확인
            ArgumentCaptor<ExamQuestionEntity> questions = ArgumentCaptor.forClass(ExamQuestionEntity.class);
            verify(questionMapper, times(2)).insert(questions.capture());
            assertThat(questions.getAllValues()).extracting(ExamQuestionEntity::getExamId, ExamQuestionEntity::getType,
                            ExamQuestionEntity::getQuestion, ExamQuestionEntity::getChoicesJson,
                            ExamQuestionEntity::getAnswer, ExamQuestionEntity::getPoints,
                            ExamQuestionEntity::getSortOrder)
                    .containsExactly(
                            tuple(copy.getId(), QuestionType.MULTIPLE, "과정 문항", "[\"가\",\"나\"]", "2", 50, 1),
                            tuple(copy.getId(), QuestionType.ESSAY, "과정 문항", null, null, 50, 2));
            assertThat(questions.getAllValues()).extracting(ExamQuestionEntity::getId).doesNotContainNull()
                    .doesNotHaveDuplicates();

            //5. 등록 일시와 수정 일시에 같은 시각을 넣었는지 확인. 문항은 등록 일시만 있다
            assertThat(exams.getAllValues()).allSatisfy(saved -> {
                assertThat(saved.getCreatedAt()).isBetween(before, Instant.now());
                assertThat(saved.getUpdatedAt()).isEqualTo(saved.getCreatedAt());
            });
            assertThat(questions.getAllValues()).allSatisfy(
                    saved -> assertThat(saved.getCreatedAt()).isBetween(before, Instant.now()));
        }

        @Test
        void 응시_기간은_요청_시간대로_차수의_시작일_0시부터_종료일_23시_59분_59초까지이다() {
            //1. 요청에 시간대가 없으면 기본 시간대(서울)인지 확인
            course(courseExam("중간 시험"));
            examService.copyFromCourse(CLASS_ID, courseId);
            assertThat(savedExam().getOpenAt()).isEqualTo("2026-02-28T15:00:00Z");
            assertThat(savedExam().getCloseAt()).isEqualTo("2026-03-31T14:59:59Z");

            //2. 요청의 시간대가 뉴욕이면 뉴욕의 날짜인지 확인. 종료일에는 서머타임이 적용된다
            LocaleContextHolder.setTimeZone(TimeZone.getTimeZone("America/New_York"));
            examService.copyFromCourse(CLASS_ID, courseId);
            ArgumentCaptor<ExamEntity> exams = ArgumentCaptor.forClass(ExamEntity.class);
            verify(examMapper, times(2)).insert(exams.capture());
            assertThat(exams.getValue().getOpenAt()).isEqualTo("2026-03-01T05:00:00Z");
            assertThat(exams.getValue().getCloseAt()).isEqualTo("2026-04-01T03:59:59Z");
        }

        @Test
        void 과정에_시험이_없으면_저장하지_않는다() {
            //1. 시험이 없는 과정을 복제하면 시험과 문항을 저장하지 않는지 확인
            course();
            examService.copyFromCourse(CLASS_ID, courseId);
            verify(examMapper, never()).insert(any());
            verify(questionMapper, never()).insert(any());
        }

        @Test
        void 시험_등록_권한이_없어도_차수_개설_권한이_있으면_복제된다() {
            //1. 차수 개설 권한만 있는 사용자로 로그인
            login(Roles.COURSE_MANAGER, Set.of(Permissions.CLASS_CREATE));

            //2. 복제되는지 확인
            course(courseExam("중간 시험"));
            examService.copyFromCourse(CLASS_ID, courseId);
            assertThat(savedExam().getTitle()).isEqualTo("중간 시험");
        }

        @Test
        void 차수_개설_권한이_없으면_403이다() {
            //1. 시험 등록 권한은 있고 차수 개설 권한만 없는 사용자로 로그인
            loginWithout(Permissions.CLASS_CREATE);

            //2. 복제하면 403인지 확인
            assertForbidden(() -> examService.copyFromCourse(CLASS_ID, courseId), Permissions.CLASS_CREATE);
        }

        private void course(CourseExamResponse... exams) {
            CourseResponse course = new CourseResponse();
            course.setExams(List.of(exams));
            when(courseService.get(courseId)).thenReturn(course);
        }

        private CourseExamResponse courseExam(String title, CourseExamQuestionResponse... questions) {
            CourseExamResponse exam = new CourseExamResponse();
            exam.setId(UUID.randomUUID());
            exam.setTitle(title);
            exam.setTimeLimitMin(45);
            exam.setPassScore(60);
            exam.setMaxAttempts(3);
            exam.setRequired(false);
            exam.setQuestions(Arrays.asList(questions));
            return exam;
        }

        private CourseExamQuestionResponse courseQuestion(QuestionType type, List<String> choices, String answer,
                int sortOrder) {
            CourseExamQuestionResponse question = new CourseExamQuestionResponse();
            question.setType(type);
            question.setQuestion("과정 문항");
            question.setChoices(choices);
            question.setAnswer(answer);
            question.setPoints(50);
            question.setSortOrder(sortOrder);
            return question;
        }
    }

    @Nested
    @DisplayName("수료 판정에 쓰는 필수 시험의 성적 조회")
    class SearchRequiredScores {

        private final UUID enrollmentId = UUID.randomUUID();

        @Test
        void 필수_시험마다_합격_여부와_최고_점수를_반환한다() {
            //1. 합격한 시험과 응시하지 않은 시험 준비
            ExamScoreEntity passed = score(true, 85);
            ExamScoreEntity notTaken = score(false, 0);
            when(examMapper.selectRequiredScoresByEnrollmentId(enrollmentId)).thenReturn(List.of(passed, notTaken));

            //2. 조회
            List<ExamScoreResponse> responses = systemRunner
                    .call(() -> examService.searchRequiredScores(enrollmentId));

            //3. 시험마다 조회한 값 그대로인지 확인
            assertThat(responses)
                    .extracting(ExamScoreResponse::getExamId, ExamScoreResponse::isPassed,
                            ExamScoreResponse::getBestScore)
                    .containsExactly(tuple(passed.getExamId(), true, 85), tuple(notTaken.getExamId(), false, 0));
        }

        @Test
        void 필수_시험이_없으면_빈_목록을_반환한다() {
            //1. 필수 시험이 없는 차수의 수강 건을 조회하면 빈 목록인지 확인
            when(examMapper.selectRequiredScoresByEnrollmentId(enrollmentId)).thenReturn(List.of());
            List<ExamScoreResponse> responses = systemRunner
                    .call(() -> examService.searchRequiredScores(enrollmentId));
            assertThat(responses).isEmpty();
        }

        @Test
        void 사용자는_조회할_수_없다() {
            //1. 시험의 권한을 모두 가진 과정 총괄 관리자도 403인지 확인
            assertThatThrownBy(() -> examService.searchRequiredScores(enrollmentId))
                    .isInstanceOfSatisfying(ApiException.class,
                            e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
            verify(examMapper, never()).selectRequiredScoresByEnrollmentId(any());
        }

        private static ExamScoreEntity score(boolean passed, int bestScore) {
            ExamScoreEntity entity = new ExamScoreEntity();
            entity.setExamId(UUID.randomUUID());
            entity.setPassed(passed);
            entity.setBestScore(bestScore);
            return entity;
        }
    }

    private static void assertExam(ExamResponse response, ExamOverviewEntity exam) {
        assertThat(response.getId()).isEqualTo(exam.getId());
        assertThat(response.getClassId()).isEqualTo(exam.getClassId());
        assertThat(response.getTitle()).isEqualTo(exam.getTitle());
        assertThat(response.getTimeLimitMin()).isEqualTo(exam.getTimeLimitMin());
        assertThat(response.getPassScore()).isEqualTo(exam.getPassScore());
        assertThat(response.getMaxAttempts()).isEqualTo(exam.getMaxAttempts());
        assertThat(response.isRequired()).isEqualTo(exam.isRequired());
        assertThat(response.getOpenAt()).isEqualTo(exam.getOpenAt());
        assertThat(response.getCloseAt()).isEqualTo(exam.getCloseAt());
        assertThat(response.getUngradedAnswerCount()).isEqualTo(exam.getUngradedAnswerCount());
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

    private static void assertInvalidState(ThrowingCallable call, UUID examId) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ApiException.class, e -> {
            assertThat(e.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
            assertThat(e.getCode()).isEqualTo(CommonErrorCode.COMMON_INVALID_STATE);
            assertThat(e.getDetails()).containsEntry("examId", examId);
        });
    }

    /** 변경할 수 없는 시험이 모두 같은 404인지 확인한다. 다른 운영자의 차수, 강사로만 지정된 차수, 없는 시험 */
    private void assertOutOfScopeNotFound(Consumer<UUID> call) {
        assertUnassignedNotFound(call);
        UUID examId = exam().getId();
        loginAsInstructor();
        assertNotFound(() -> call.accept(examId), "examId", examId);
    }

    /** 담당하지 않는 차수의 시험과 없는 시험이 같은 404인지 확인한다. */
    private void assertUnassignedNotFound(Consumer<UUID> call) {
        for (String role : List.of(Roles.COURSE_OPERATOR, Roles.COURSE_INSTRUCTOR)) {
            login(role);
            for (UUID examId : List.of(exam().getId(), UUID.randomUUID())) {
                assertNotFound(() -> call.accept(examId), "examId", examId);
            }
        }
    }

    /** 다른 시험의 문항과 없는 문항이 같은 404인지 확인한다. */
    private void assertQuestionNotFound(Consumer<UUID> call) {
        for (UUID questionId : List.of(question(exam()).getId(), UUID.randomUUID())) {
            assertNotFound(() -> call.accept(questionId), "examQuestionId", questionId);
        }
    }

    private ExamEntity savedExam() {
        ArgumentCaptor<ExamEntity> captor = ArgumentCaptor.forClass(ExamEntity.class);
        verify(examMapper).insert(captor.capture());
        return captor.getValue();
    }

    private ExamQuestionEntity savedQuestion() {
        ArgumentCaptor<ExamQuestionEntity> captor = ArgumentCaptor.forClass(ExamQuestionEntity.class);
        verify(questionMapper).insert(captor.capture());
        return captor.getValue();
    }

    private static ExamCreateRequest createRequest() {
        ExamCreateRequest request = new ExamCreateRequest();
        request.setTitle("중간 시험");
        request.setTimeLimitMin(30);
        request.setPassScore(70);
        request.setMaxAttempts(2);
        request.setRequired(false);
        request.setOpenAt(OPEN_AT);
        request.setCloseAt(CLOSE_AT);
        return request;
    }

    /** {@link #exam()}과 같은 값의 수정 요청 */
    private static ExamUpdateRequest updateRequest() {
        ExamUpdateRequest request = new ExamUpdateRequest();
        request.setTitle("중간 시험");
        request.setTimeLimitMin(30);
        request.setPassScore(70);
        request.setMaxAttempts(2);
        request.setRequired(true);
        request.setOpenAt(OPEN_AT);
        request.setCloseAt(CLOSE_AT);
        return request;
    }

    private static ExamQuestionCreateRequest multipleRequest(List<String> choices, String answer) {
        ExamQuestionCreateRequest request = questionRequest(QuestionType.MULTIPLE);
        request.setChoices(choices);
        request.setAnswer(answer);
        return request;
    }

    private static ExamQuestionCreateRequest shortRequest(String answer) {
        ExamQuestionCreateRequest request = questionRequest(QuestionType.SHORT);
        request.setAnswer(answer);
        return request;
    }

    private static ExamQuestionCreateRequest essayRequest() {
        return questionRequest(QuestionType.ESSAY);
    }

    private static ExamQuestionCreateRequest questionRequest(QuestionType type) {
        ExamQuestionCreateRequest request = new ExamQuestionCreateRequest();
        request.setType(type);
        request.setQuestion("문항");
        request.setPoints(20);
        request.setSortOrder(3);
        return request;
    }

    /** 단답으로 변경하는 문항 수정 요청 */
    private static ExamQuestionUpdateRequest questionUpdateRequest() {
        ExamQuestionUpdateRequest request = new ExamQuestionUpdateRequest();
        request.setType(QuestionType.SHORT);
        request.setQuestion("변경한 문항");
        request.setAnswer(" 서울 ");
        request.setPoints(30);
        request.setSortOrder(2);
        return request;
    }

    /** 응시 기록이 있는 시험 */
    private ExamEntity attemptedExam() {
        ExamEntity exam = exam();
        when(attemptMapper.existsByExamId(exam.getId())).thenReturn(true);
        return exam;
    }

    /** 매퍼가 반환할 시험. 응시 기록이 없다 */
    private ExamEntity exam() {
        ExamEntity exam = new ExamEntity();
        exam.setId(UUID.randomUUID());
        exam.setClassId(CLASS_ID);
        exam.setTitle("중간 시험");
        exam.setTimeLimitMin(30);
        exam.setPassScore(70);
        exam.setMaxAttempts(2);
        exam.setRequired(true);
        exam.setOpenAt(OPEN_AT);
        exam.setCloseAt(CLOSE_AT);
        exam.setCreatedAt(OPEN_AT);
        exam.setUpdatedAt(OPEN_AT);
        when(examMapper.selectById(exam.getId())).thenReturn(exam);
        return exam;
    }

    private static ExamOverviewEntity overview(String title) {
        ExamOverviewEntity exam = new ExamOverviewEntity();
        exam.setId(UUID.randomUUID());
        exam.setClassId(CLASS_ID);
        exam.setTitle(title);
        exam.setTimeLimitMin(30);
        exam.setPassScore(70);
        exam.setMaxAttempts(2);
        exam.setRequired(true);
        exam.setOpenAt(OPEN_AT);
        exam.setCloseAt(CLOSE_AT);
        return exam;
    }

    /** 매퍼가 반환할 객관식 문항 */
    private ExamQuestionEntity question(ExamEntity exam) {
        ExamQuestionEntity question = new ExamQuestionEntity();
        question.setId(UUID.randomUUID());
        question.setExamId(exam.getId());
        question.setType(QuestionType.MULTIPLE);
        question.setQuestion("문항");
        question.setChoicesJson("[\"가\",\"나\"]");
        question.setAnswer("2");
        question.setPoints(10);
        question.setSortOrder(1);
        question.setCreatedAt(OPEN_AT);
        when(questionMapper.selectById(question.getId())).thenReturn(question);
        return question;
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

    private void staff(boolean operator, boolean instructor) {
        when(classChecker.isOperator(CLASS_ID, CURRENT_USER_ID)).thenReturn(operator);
        when(classChecker.isInstructor(CLASS_ID, CURRENT_USER_ID)).thenReturn(instructor);
        when(classChecker.isStaff(CLASS_ID, CURRENT_USER_ID)).thenReturn(true);
    }

    /** 시험의 권한을 모두 가진 사용자로 로그인한다. 역할은 다룰 수 있는 범위만 정한다. */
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
