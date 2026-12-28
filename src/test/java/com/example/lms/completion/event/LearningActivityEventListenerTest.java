package com.example.lms.completion.event;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import com.example.lms.ServiceTestConfig;
import com.example.lms.SystemRunnerTestConfig;
import com.example.lms.classes.common.LearningActivityEvent;
import com.example.lms.classes.service.EnrollmentChecker;
import com.example.lms.classes.service.EnrollmentService;
import com.example.lms.classes.service.dto.EnrollmentProgressResponse;
import com.example.lms.completion.service.CompletionService;
import com.example.lms.course.repository.dto.CourseType;
import com.example.lms.learning.service.AssignmentService;
import com.example.lms.learning.service.ExamService;
import com.example.lms.security.AuthContextLoader;
import com.example.lms.security.CurrentUser;
import com.example.lms.security.Roles;
import com.example.lms.survey.service.SurveyChecker;

/**
 * 학습 활동의 이벤트를 받으면 시스템 계정으로 수료를 판정하는지 확인한다. {@link CompletionService}는 실제 클래스를 사용하므로 SYSTEM
 * 주체가 아니면 실패한다. 어떤 조건에서 수료로 변경하는지는 {@code CompletionServiceTest}가 확인한다.
 */
@SpringJUnitConfig({ServiceTestConfig.class, SystemRunnerTestConfig.class, LearningActivityEventListener.class,
        CompletionService.class})
class LearningActivityEventListenerTest {

    @Autowired
    private ApplicationEventPublisher eventPublisher;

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

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void 이벤트를_받으면_시스템_계정으로_판정하고_끝나면_원래_사용자로_돌아온다() {
        //1. 아무 권한이 없는 학습자로 로그인하고 조건을 모두 충족한 수강 건 준비
        CurrentUser learner = new CurrentUser(UUID.randomUUID(), "tester", List.of(),
                Map.of(Roles.LEARNER, Set.of()));
        Authentication authentication = AuthContextLoader.authenticationOf(learner);
        SecurityContextHolder.getContext().setAuthentication(authentication);
        UUID enrollmentId = UUID.randomUUID();
        EnrollmentProgressResponse progress = new EnrollmentProgressResponse();
        progress.setCourseType(CourseType.GENERAL);
        progress.setProgressRate(new BigDecimal("80.00"));
        progress.setMinProgressRate(new BigDecimal("80.00"));
        when(enrollmentChecker.isEnrolled(enrollmentId)).thenReturn(true);
        when(enrollmentService.getProgress(enrollmentId)).thenReturn(progress);
        when(assignmentService.searchRequiredScores(enrollmentId)).thenReturn(List.of());
        when(examService.searchRequiredScores(enrollmentId)).thenReturn(List.of());
        when(surveyChecker.isRequiredAllSubmitted(enrollmentId)).thenReturn(true);

        //2. 이벤트를 발행하면 오류 없이 그 수강 건을 수료로 변경하는지 확인
        eventPublisher.publishEvent(new LearningActivityEvent(enrollmentId));
        verify(enrollmentService).complete(enrollmentId);

        //3. 현재 사용자가 학습자 그대로인지 확인
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isSameAs(authentication);
    }
}
