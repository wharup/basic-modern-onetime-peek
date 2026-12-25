package com.example.lms.learning.repository.dto;

import java.time.Instant;
import java.util.UUID;

import lombok.Getter;
import lombok.Setter;

/** 응시와 응답에 표시하는 응시자를 함께 읽은 조회 결과. 저장에는 쓰지 않는다. */
@Getter
@Setter
public class ExamAttemptOverviewEntity {

    private UUID id;

    private UUID examId;

    private UUID enrollmentId;

    /** 응시자 */
    private UUID userId;

    private String userName;

    private int attemptNo;

    private AttemptStatus status;

    /** 확정 전에는 null */
    private Integer score;

    /** 확정 전에는 null */
    private Boolean passed;

    private Instant startedAt;

    private Instant expiresAt;

    /** 제출 전에는 null */
    private Instant submittedAt;
}
