package com.example.lms.learning.job;

import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.example.lms.learning.service.ExamAttemptService;
import com.example.lms.security.SystemRunner;

import lombok.RequiredArgsConstructor;

/**
 * 시험 만료 자동 제출 배치. 정해진 간격마다 종료 시각이 지난 응시의 제출과 채점을 시스템 계정으로 실행한다. 제출은
 * {@link ExamAttemptService#submitExpired}가 하며 응시마다 트랜잭션을 따로 쓴다. 한 응시의 처리가 실패해도 나머지를 처리하고, 실패한
 * 응시는 진행 중으로 남아 다음 실행에서 다시 처리한다.
 */
@Component
@RequiredArgsConstructor
public class ExamExpiryJob {

    private static final Logger log = LoggerFactory.getLogger(ExamExpiryJob.class);

    private final ExamAttemptService examAttemptService;
    private final SystemRunner systemRunner;

    @Scheduled(fixedDelayString = "${app.job.exam-expiry-delay-ms}",
            initialDelayString = "${app.job.exam-expiry-delay-ms}")
    public void submitExpiredAttempts() {
        systemRunner.run(() -> examAttemptService.searchExpired().forEach(this::submit));
    }

    private void submit(UUID examAttemptId) {
        try {
            examAttemptService.submitExpired(examAttemptId);
        } catch (RuntimeException e) {
            log.warn("시험 만료 자동 제출 실패: examAttemptId={}", examAttemptId, e);
        }
    }
}
