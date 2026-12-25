package com.example.lms.learning.repository.dto;

import java.time.Instant;
import java.util.UUID;

import com.example.lms.common.util.UuidV7;

import lombok.Getter;
import lombok.Setter;

/** 과제 제출 이력 (submission_history). 채점되었거나 반려된 뒤 재제출하기 전의 제출물이다. */
@Getter
@Setter
public class SubmissionHistoryEntity {

    /** 식별자 */
    private UUID id = UuidV7.next();

    /** 과제 제출 */
    private UUID submissionId;

    /** 보관된 회차 */
    private int versionNo;

    /** 제출 내용 */
    private String content;

    /** 첨부 파일 경로 */
    private String fileUrl;

    /** 원본 파일 이름 */
    private String fileName;

    /** 점수 */
    private Integer score;

    /** 피드백 */
    private String feedback;

    /** GRADED, REJECTED */
    private SubmissionStatus status;

    /** 제출 일시 */
    private Instant submittedAt;

    /** 채점 일시 */
    private Instant gradedAt;

    /** 채점자 */
    private UUID gradedBy;

    /** 보관 일시 */
    private Instant archivedAt = Instant.now();
}
