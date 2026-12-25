package com.example.lms.classes.job;

import java.time.LocalDate;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.example.lms.classes.service.EnrollmentService;
import com.example.lms.common.web.RequestContextUtil;
import com.example.lms.security.SystemRunner;

import lombok.RequiredArgsConstructor;

/**
 * 수강 기간 만료 배치. 매일 정해진 시각에 학습 종료일이 지난 수강 건의 만료 처리를 시스템 계정으로 실행한다. 만료 처리는
 * {@link EnrollmentService#expire}가 한다. 오늘은 서버의 기본 시간대의 날짜이다.
 */
@Component
@RequiredArgsConstructor
public class EnrollmentExpiryJob {

    private final EnrollmentService enrollmentService;
    private final SystemRunner systemRunner;

    @Scheduled(cron = "${app.job.enrollment-expiry-cron}", zone = "${app.default-time-zone}")
    public void expireEnrollments() {
        LocalDate today = LocalDate.now(RequestContextUtil.getTimeZone());
        systemRunner.run(() -> enrollmentService.expire(today));
    }
}
