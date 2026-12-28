package com.example.lms.completion.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import com.example.lms.ServiceTestConfig;
import com.example.lms.SystemRunnerTestConfig;
import com.example.lms.classes.service.EnrollmentChecker;
import com.example.lms.classes.service.EnrollmentService;
import com.example.lms.classes.service.dto.EnrollmentProgressResponse;
import com.example.lms.common.error.ApiException;
import com.example.lms.common.error.CommonErrorCode;
import com.example.lms.course.repository.dto.CourseType;
import com.example.lms.learning.service.AssignmentService;
import com.example.lms.learning.service.ExamService;
import com.example.lms.learning.service.dto.AssignmentScoreResponse;
import com.example.lms.learning.service.dto.ExamScoreResponse;
import com.example.lms.security.AuthContextLoader;
import com.example.lms.security.CurrentUser;
import com.example.lms.security.Permissions;
import com.example.lms.security.Roles;
import com.example.lms.security.SystemRunner;
import com.example.lms.survey.service.SurveyChecker;

import jakarta.validation.ConstraintViolationException;

/**
 * 수료 판정의 흐름. 수강 건의 학습 기록을 모아 차수의 과정 종류에 해당하는 수료 기준으로 판정하고 수료로 변경하는지 확인한다. 종류마다의
 * 수료 기준은 {@code completion.policy}의 테스트가, 학습 기록의 조회는 그 값을 가진 모듈의 테스트가 확인한다. 학습 활동에서 판정까지
 * 이어지는 흐름은 {@code CompletionE2ETest}가 확인한다.
 */
@SpringJUnitConfig({ServiceTestConfig.class, SystemRunnerTestConfig.class, CompletionService.class})
class CompletionServiceTest {

    private static final UUID ENROLLMENT_ID = UUID.randomUUID();

    @Autowired
    private SystemRunner systemRunner;

    @Autowired
    private CompletionService completionService;

    @MockitoBean
    private EnrollmentService enrollmentService;

    @MockitoBean
    private EnrollmentChecker enrollmentChecker;

    @MockitoBean
    private AssignmentService assignmentService;

    @MockitoBean
    private ExamService examService;

    @MockitoBean
    private SurveyChecker surveyChecker;

    /** 최소 진도율이 80%인 일반 과정 차수에서 진도율 80%, 과제 제출, 시험 합격, 설문 응답인 수강 건 */
    @BeforeEach
    void 일반_과정의_수료_기준을_모두_충족한_수강_중인_건이_있다() {
        when(enrollmentChecker.isEnrolled(ENROLLMENT_ID)).thenReturn(true);
        progress(CourseType.GENERAL, "80.00", "80.00");
        assignments(assignment(true, false, 0));
        exams(exam(true, 70));
        survey(true);
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Nested
    @DisplayName("수료 판정")
    class Judge {

        @Test
        void 수료_기준을_모두_충족하면_수료로_변경한다() {
            //1. 판정
            systemRunner.run(() -> completionService.judge(ENROLLMENT_ID));

            //2. 그 수강 건을 수료로 변경했는지 확인
            verify(enrollmentService).complete(ENROLLMENT_ID);
        }

        @Test
        void 수료_기준을_하나라도_충족하지_않으면_변경하지_않고_넘어간다() {
            //1. 진도율만 충족하지 않은 경우 확인
            progress(CourseType.GENERAL, "79.99", "80.00");
            assertNotCompleted();
            progress(CourseType.GENERAL, "80.00", "80.00");

            //2. 필수 과제만 제출하지 않은 경우 확인
            assignments(assignment(false, false, 0));
            assertNotCompleted();
            assignments(assignment(true, false, 0));

            //3. 필수 시험만 합격하지 않은 경우 확인
            exams(exam(false, 69));
            assertNotCompleted();
            exams(exam(true, 70));

            //4. 필수 설문만 응답하지 않은 경우 확인
            survey(false);
            assertNotCompleted();
        }

        @Test
        void 수강_중이_아니거나_없는_수강_건은_학습_기록을_조회하지_않고_넘어간다() {
            //1. 수강 중이 아닌 수강 건을 판정
            when(enrollmentChecker.isEnrolled(ENROLLMENT_ID)).thenReturn(false);
            systemRunner.run(() -> completionService.judge(ENROLLMENT_ID));

            //2. 학습 기록을 조회하지 않고 수료로 변경하지도 않았는지 확인
            verify(enrollmentService, never()).getProgress(any());
            verify(assignmentService, never()).searchRequiredScores(any());
            verify(examService, never()).searchRequiredScores(any());
            verify(enrollmentService, never()).complete(any());
        }

        @Test
        void 시스템_계정으로_실행하지_않으면_모든_권한을_가진_사용자도_판정할_수_없다() {
            //1. 모든 권한을 가진 사용자로 로그인해 판정하면 403인지 확인
            loginWithAllPermissions();
            assertForbidden();

            //2. 인증 정보가 없으면 권한을 확인하기 전에 오류를 반환하는지 확인
            SecurityContextHolder.clearContext();
            assertThatThrownBy(() -> completionService.judge(ENROLLMENT_ID))
                    .isInstanceOf(AuthenticationCredentialsNotFoundException.class);

            //3. 수료로 변경하지 않았는지 확인
            verify(enrollmentService, never()).complete(any());
        }

        @Test
        void 수강_건의_ID가_null이면_입력_오류를_반환한다() {
            //1. ID에 null을 넘기면 그 파라미터의 입력 오류를 반환하는지 확인
            assertThatThrownBy(() -> systemRunner.run(() -> completionService.judge(null)))
                    .isInstanceOfSatisfying(ConstraintViolationException.class,
                            e -> assertThat(e.getConstraintViolations())
                                    .extracting(violation -> violation.getPropertyPath().toString())
                                    .containsExactly("judge.enrollmentId"));

            //2. 수료로 변경하지 않았는지 확인
            verify(enrollmentService, never()).complete(any());
        }
    }

    @Nested
    @DisplayName("과정 종류에 따른 수료 기준")
    class ByCourseType {

        @Test
        void 법정_의무_교육은_진도율이_100퍼센트이고_설문에_응답했으면_과제와_시험과_상관없이_수료로_변경한다() {
            //1. 과제를 제출하지 않고 시험에 합격하지 않았지만 진도율이 100%인 법정 의무 교육의 수강 건 준비
            progress(CourseType.MANDATORY, "100.00", "80.00");
            assignments(assignment(false, false, 0));
            exams(exam(false, 0));

            //2. 판정하면 수료로 변경하는지 확인
            systemRunner.run(() -> completionService.judge(ENROLLMENT_ID));
            verify(enrollmentService).complete(ENROLLMENT_ID);
        }

        @Test
        void 법정_의무_교육은_차수의_최소_진도율을_충족해도_진도율이_100퍼센트가_아니면_변경하지_않는다() {
            //1. 최소 진도율이 80%인 차수에서 진도율이 99.99%인 법정 의무 교육의 수강 건 준비
            progress(CourseType.MANDATORY, "99.99", "80.00");

            //2. 일반 과정이면 수료였을 수강 건을 수료로 변경하지 않는지 확인
            assertNotCompleted();
        }

        @Test
        void 자격_과정은_과락이_없고_총점이_기준_이상이면_시험의_합격_여부와_설문과_상관없이_수료로_변경한다() {
            //1. 시험마다의 합격 점수에 이르지 못했고 설문에 응답하지 않은 자격 과정의 수강 건 준비
            progress(CourseType.CERTIFICATION, "80.00", "80.00");
            assignments(assignment(true, true, 100));
            exams(exam(false, 50));
            survey(false);

            //2. 총점이 100 * 0.3 + 50 * 0.7 = 65점이므로 수료로 변경하는지 확인
            systemRunner.run(() -> completionService.judge(ENROLLMENT_ID));
            verify(enrollmentService).complete(ENROLLMENT_ID);
        }

        @Test
        void 자격_과정은_일반_과정의_조건을_충족해도_과락이거나_총점이_기준에_이르지_못하면_변경하지_않는다() {
            //1. 시험 2개에 모두 합격했지만 하나가 39점인 자격 과정의 수강 건은 과락이므로 변경하지 않는지 확인
            progress(CourseType.CERTIFICATION, "100.00", "80.00");
            assignments(assignment(true, true, 100));
            exams(exam(true, 100), exam(true, 39));
            assertNotCompleted();

            //2. 과제를 제출했지만 채점되지 않은 수강 건은 총점을 계산할 수 없으므로 변경하지 않는지 확인
            assignments(assignment(true, false, 0));
            exams(exam(true, 100));
            assertNotCompleted();
        }
    }

    private void progress(CourseType courseType, String progressRate, String minProgressRate) {
        EnrollmentProgressResponse progress = new EnrollmentProgressResponse();
        progress.setEnrollmentId(ENROLLMENT_ID);
        progress.setCourseType(courseType);
        progress.setProgressRate(new BigDecimal(progressRate));
        progress.setMinProgressRate(new BigDecimal(minProgressRate));
        when(enrollmentService.getProgress(ENROLLMENT_ID)).thenReturn(progress);
    }

    private void assignments(AssignmentScoreResponse... scores) {
        when(assignmentService.searchRequiredScores(ENROLLMENT_ID)).thenReturn(List.of(scores));
    }

    private void exams(ExamScoreResponse... scores) {
        when(examService.searchRequiredScores(ENROLLMENT_ID)).thenReturn(List.of(scores));
    }

    private void survey(boolean submitted) {
        when(surveyChecker.isRequiredAllSubmitted(ENROLLMENT_ID)).thenReturn(submitted);
    }

    /** 만점이 100점인 필수 과제의 성적 */
    private static AssignmentScoreResponse assignment(boolean submitted, boolean graded, int score) {
        AssignmentScoreResponse response = new AssignmentScoreResponse();
        response.setAssignmentId(UUID.randomUUID());
        response.setMaxScore(100);
        response.setSubmitted(submitted);
        response.setGraded(graded);
        response.setScore(score);
        return response;
    }

    private static ExamScoreResponse exam(boolean passed, int bestScore) {
        ExamScoreResponse response = new ExamScoreResponse();
        response.setExamId(UUID.randomUUID());
        response.setPassed(passed);
        response.setBestScore(bestScore);
        return response;
    }

    private void assertNotCompleted() {
        systemRunner.run(() -> completionService.judge(ENROLLMENT_ID));
        verify(enrollmentService, never()).complete(any());
    }

    private void assertForbidden() {
        assertThatThrownBy(() -> completionService.judge(ENROLLMENT_ID)).isInstanceOfSatisfying(ApiException.class,
                e -> {
                    assertThat(e.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(e.getCode()).isEqualTo(CommonErrorCode.COMMON_FORBIDDEN);
                });
    }

    /** 권한 목록에 있는 권한을 모두 가진 사용자로 로그인한다. */
    private static void loginWithAllPermissions() {
        CurrentUser user = new CurrentUser(UUID.randomUUID(), "tester", List.of(),
                Map.of(Roles.COURSE_MANAGER, Set.copyOf(Permissions.ALL)));
        SecurityContextHolder.getContext().setAuthentication(AuthContextLoader.authenticationOf(user));
    }
}
