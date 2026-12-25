package com.example.lms.learning.repository.dto;

import java.time.Instant;
import java.util.UUID;

import com.example.lms.common.util.UuidV7;

import lombok.Getter;
import lombok.Setter;

/** 시험 응시 (exam_attempt) */
@Getter
@Setter
public class ExamAttemptEntity {

    /** 식별자 */
    private UUID id = UuidV7.next();

    /** 시험 */
    private UUID examId;

    /** 수강 등록. 응시자는 수강 등록의 수강생이다 */
    private UUID enrollmentId;

    /** 응시 회차. 1부터 시작한다 */
    private int attemptNo;

    /** 점수(0~100 백분율). 확정 전에는 null */
    private Integer score;

    /** 합격 여부. 확정 전에는 null */
    private Boolean passed;

    /** IN_PROGRESS, SUBMITTED, GRADED */
    private AttemptStatus status = AttemptStatus.IN_PROGRESS;

    /** 시작 일시 */
    private Instant startedAt;

    /** 종료 일시. 시작 일시에 제한 시간을 더한 시각과 응시 종료 일시 가운데 빠른 쪽 */
    private Instant expiresAt;

    /** 제출 일시. 만료 자동 제출이면 종료 일시 */
    private Instant submittedAt;

    /** 수정 일시 */
    private Instant updatedAt = Instant.now();

    // 상태를 묻는 메서드이다.

    public boolean isInProgress() {
        return getStatus() == AttemptStatus.IN_PROGRESS;
    }

    /** 종료 시각과 같은 시각까지는 만료가 아니다. */
    public boolean isExpiredAt(Instant now) {
        return now.isAfter(getExpiresAt());
    }
}
