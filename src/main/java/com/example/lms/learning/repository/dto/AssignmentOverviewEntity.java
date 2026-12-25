package com.example.lms.learning.repository.dto;

import java.time.Instant;
import java.util.UUID;

import lombok.Getter;
import lombok.Setter;

/** 과제와 응답에 표시하는 제출 건수, 한 수강 건의 제출물을 함께 읽은 조회 결과. 저장에는 쓰지 않는다. */
@Getter
@Setter
public class AssignmentOverviewEntity {

    private UUID id;

    private UUID classId;

    private String title;

    private String description;

    private Instant dueAt;

    private int maxScore;

    private boolean required;

    /** 모든 수강생의 제출 건수 */
    private long submissionCount;

    /** 그 수강 건의 제출물 ID. 제출하지 않았으면 null이고 아래의 두 값도 null이다 */
    private UUID mySubmissionId;

    private SubmissionStatus mySubmissionStatus;

    private Integer mySubmissionScore;
}
