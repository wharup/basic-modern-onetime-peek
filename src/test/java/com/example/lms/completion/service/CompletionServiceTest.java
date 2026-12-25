package com.example.lms.completion.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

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
import com.example.lms.common.error.ApiException;
import com.example.lms.common.error.CommonErrorCode;
import com.example.lms.learning.service.AssignmentChecker;
import com.example.lms.learning.service.ExamChecker;
import com.example.lms.security.AuthContextLoader;
import com.example.lms.security.CurrentUser;
import com.example.lms.security.Permissions;
import com.example.lms.security.Roles;
import com.example.lms.security.SystemRunner;
import com.example.lms.survey.service.SurveyChecker;

import jakarta.validation.ConstraintViolationException;

/**
 * 수료 판정의 업무 규칙. 조건마다 충족하는지는 그 조건을 가진 모듈의 테스트가 확인하고, 여기서는 네 조건을 모아 수료로 변경하는지만
 * 확인한다. 학습 활동에서 판정까지 이어지는 흐름은 {@code CompletionE2ETest}가 확인한다.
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
    private AssignmentChecker assignmentChecker;

    @MockitoBean
    private ExamChecker examChecker;

    @MockitoBean
    private SurveyChecker surveyChecker;

    @BeforeEach
    void 네_조건을_모두_충족한_수강_건이_있다() {
        conditions(true, true, true, true);
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Nested
    @DisplayName("수료 판정")
    class Judge {

        @Test
        void 네_조건을_모두_충족하면_수료로_변경한다() {
            //1. 판정
            systemRunner.run(() -> completionService.judge(ENROLLMENT_ID));

            //2. 그 수강 건을 수료로 변경했는지 확인
            verify(enrollmentService).complete(ENROLLMENT_ID);
        }

        @Test
        void 조건을_하나라도_충족하지_않으면_변경하지_않고_넘어간다() {
            //1. 진도, 과제, 시험, 설문 가운데 하나만 충족하지 않은 경우 확인
            assertNotCompleted(false, true, true, true);
            assertNotCompleted(true, false, true, true);
            assertNotCompleted(true, true, false, true);
            assertNotCompleted(true, true, true, false);

            //2. 모두 충족하지 않은 경우 확인
            assertNotCompleted(false, false, false, false);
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

    private void conditions(boolean progress, boolean assignment, boolean exam, boolean survey) {
        when(enrollmentChecker.isProgressSatisfied(ENROLLMENT_ID)).thenReturn(progress);
        when(assignmentChecker.isRequiredAllSubmitted(ENROLLMENT_ID)).thenReturn(assignment);
        when(examChecker.isRequiredAllPassed(ENROLLMENT_ID)).thenReturn(exam);
        when(surveyChecker.isRequiredAllSubmitted(ENROLLMENT_ID)).thenReturn(survey);
    }

    private void assertNotCompleted(boolean progress, boolean assignment, boolean exam, boolean survey) {
        conditions(progress, assignment, exam, survey);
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
