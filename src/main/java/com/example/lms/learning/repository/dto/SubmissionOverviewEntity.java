package com.example.lms.learning.repository.dto;

import java.time.Instant;
import java.util.UUID;

import lombok.Getter;
import lombok.Setter;

/** 제출 목록과 추출의 조회 결과. 제출 내용과 피드백은 읽지 않는다. 저장에는 쓰지 않는다. */
@Getter
@Setter
public class SubmissionOverviewEntity {

    private UUID id;

    private UUID enrollmentId;

    /** 제출자의 이름 */
    private String userName;

    private SubmissionStatus status;

    private Integer score;

    private int versionNo;

    private Instant submittedAt;

    private Instant gradedAt;

    /** 원본 파일 이름 */
    private String fileName;
}
