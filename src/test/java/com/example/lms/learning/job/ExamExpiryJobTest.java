package com.example.lms.learning.job;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import com.example.lms.ServiceTestConfig;
import com.example.lms.SystemRunnerTestConfig;
import com.example.lms.classes.service.ClassChecker;
import com.example.lms.classes.service.EnrollmentChecker;
import com.example.lms.learning.repository.ExamAnswerMapper;
import com.example.lms.learning.repository.ExamAttemptMapper;
import com.example.lms.learning.repository.ExamMapper;
import com.example.lms.learning.repository.ExamQuestionMapper;
import com.example.lms.learning.repository.dto.AttemptStatus;
import com.example.lms.learning.repository.dto.ExamAttemptEntity;
import com.example.lms.learning.repository.dto.ExamEntity;
import com.example.lms.learning.service.ExamAccessChecker;
import com.example.lms.learning.service.ExamAttemptService;

/**
 * 만료 배치가 로그인한 사용자 없이 시스템 계정으로 자동 제출을 실행하는지 확인한다. Service는 실제 클래스를 사용하므로 시스템 계정으로
 * 실행하지 않으면 실패한다. 응시 하나의 제출과 채점은 {@code ExamAttemptServiceTest}가 확인한다.
 */
@SpringJUnitConfig({ServiceTestConfig.class, SystemRunnerTestConfig.class, ExamExpiryJob.class,
        ExamAttemptService.class, ExamAccessChecker.class})
class ExamExpiryJobTest {

    @Autowired
    private ExamExpiryJob examExpiryJob;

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

    @BeforeEach
    void 로그인한_사용자는_없고_저장은_성공한다() {
        SecurityContextHolder.clearContext();
        when(attemptMapper.update(any(), any())).thenReturn(1);
    }

    @Test
    void 만료된_응시를_모두_제출하고_한_응시의_처리가_실패해도_나머지를_처리한다() {
        //1. 만료된 응시 셋 가운데 둘째의 저장이 실패하는 상황 준비
        ExamAttemptEntity first = expiredAttempt();
        ExamAttemptEntity failing = expiredAttempt();
        ExamAttemptEntity last = expiredAttempt();
        when(attemptMapper.selectExpiredIds(any())).thenReturn(List.of(first.getId(), failing.getId(), last.getId()));
        when(attemptMapper.update(failing, AttemptStatus.IN_PROGRESS))
                .thenThrow(new DataAccessResourceFailureException("저장 실패"));

        //2. 배치를 실행하면 오류 없이 끝나고 첫째와 셋째가 제출되었는지 확인
        examExpiryJob.submitExpiredAttempts();
        verify(attemptMapper).update(first, AttemptStatus.IN_PROGRESS);
        verify(attemptMapper).update(last, AttemptStatus.IN_PROGRESS);
        assertThat(first.getStatus()).isEqualTo(AttemptStatus.GRADED);
        assertThat(last.getStatus()).isEqualTo(AttemptStatus.GRADED);

        //3. 끝난 뒤 시스템 계정의 인증 정보가 남아 있지 않은지 확인
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    /** 문항이 없는 시험의 종료 시각이 지난 응시 */
    private ExamAttemptEntity expiredAttempt() {
        ExamEntity exam = new ExamEntity();
        exam.setId(UUID.randomUUID());
        ExamAttemptEntity attempt = new ExamAttemptEntity();
        attempt.setId(UUID.randomUUID());
        attempt.setExamId(exam.getId());
        attempt.setEnrollmentId(UUID.randomUUID());
        attempt.setStatus(AttemptStatus.IN_PROGRESS);
        attempt.setExpiresAt(Instant.now().minusSeconds(1));
        when(examMapper.selectById(exam.getId())).thenReturn(exam);
        when(attemptMapper.selectById(attempt.getId())).thenReturn(attempt);
        return attempt;
    }
}
