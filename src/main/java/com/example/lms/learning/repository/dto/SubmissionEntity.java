package com.example.lms.learning.repository.dto;

import java.time.Instant;
import java.util.UUID;

import com.example.lms.common.util.UuidV7;

import lombok.Getter;
import lombok.Setter;

/** 과제 제출 (submission) */
@Getter
@Setter
public class SubmissionEntity {

    /** 식별자 */
    private UUID id = UuidV7.next();

    /** 과제 */
    private UUID assignmentId;

    /** 과제의 차수. 저장하지 않으며 조회할 때 ASSIGNMENT를 조인해 채운다 */
    private UUID classId;

    /** 수강 등록 */
    private UUID enrollmentId;

    /** 제출자의 이름. 저장하지 않으며 조회할 때 ENROLLMENT와 USERS를 조인해 채운다 */
    private String userName;

    /** 제출 내용 */
    private String content;

    /** 첨부 파일 경로 */
    private String fileUrl;

    /** 원본 파일 이름 */
    private String fileName;

    /** 점수(0~과제의 만점) */
    private Integer score;

    /** 피드백 */
    private String feedback;

    /** SUBMITTED, GRADED, REJECTED */
    private SubmissionStatus status = SubmissionStatus.SUBMITTED;

    /** 현재 본의 회차. 채점 후 재제출할 때마다 1 증가한다 */
    private int versionNo = 1;

    /** 제출 일시. 재제출하면 갱신한다 */
    private Instant submittedAt = Instant.now();

    /** 채점 일시 */
    private Instant gradedAt;

    /** 채점자 */
    private UUID gradedBy;

    /** 수정 일시 */
    private Instant updatedAt = Instant.now();

    // 상태를 묻는 메서드이다.

    public boolean isSubmitted() {
        return getStatus() == SubmissionStatus.SUBMITTED;
    }
}
