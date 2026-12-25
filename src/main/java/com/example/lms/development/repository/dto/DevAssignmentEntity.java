package com.example.lms.development.repository.dto;

import java.time.Instant;
import java.util.UUID;

import com.example.lms.common.util.UuidV7;

import lombok.Getter;
import lombok.Setter;

/** 개발 과제 (dev_assignment) */
@Getter
@Setter
public class DevAssignmentEntity {

    /** 식별자 */
    private UUID id = UuidV7.next();

    /** 개발과정 */
    private UUID devCourseId;

    /** 제목 */
    private String title;

    /** 설명 */
    private String description;

    /** 만점(1~1000) */
    private int maxScore = 100;

    /** 수료 조건 포함 여부 */
    private boolean required = true;

    /** 정렬 순서 */
    private int sortOrder = 1;

    /** 생성 일시 */
    private Instant createdAt = Instant.now();

    /** 수정 일시 */
    private Instant updatedAt = Instant.now();
}
