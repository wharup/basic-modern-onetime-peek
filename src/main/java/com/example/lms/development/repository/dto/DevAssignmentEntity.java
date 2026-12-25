package com.example.lms.development.repository.dto;

import java.time.Instant;
import java.util.UUID;

import lombok.Getter;
import lombok.Setter;

/** 개발 과제 (dev_assignment) */
@Getter
@Setter
public class DevAssignmentEntity {

    /** 식별자 */
    private UUID id;

    /** 개발과정 */
    private UUID devCourseId;

    /** 제목 */
    private String title;

    /** 설명 */
    private String description;

    /** 만점(1~1000) */
    private int maxScore;

    /** 수료 조건 포함 여부 */
    private boolean required;

    /** 정렬 순서 */
    private int sortOrder;

    /** 생성 일시 */
    private Instant createdAt;

    /** 수정 일시 */
    private Instant updatedAt;
}
