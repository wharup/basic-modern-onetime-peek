package com.example.lms.development.repository.dto;

import java.time.Instant;
import java.util.UUID;

import com.example.lms.common.util.UuidV7;

import lombok.Getter;
import lombok.Setter;

/** 개발 설문 (dev_survey). 일정은 개발 단계에 없고 차수를 개설할 때 정한다 */
@Getter
@Setter
public class DevSurveyEntity {

    /** 식별자 */
    private UUID id = UuidV7.next();

    /** 개발과정 */
    private UUID devCourseId;

    /** 제목 */
    private String title;

    /** 수료 조건 포함 여부 */
    private boolean required = false;

    /** 정렬 순서 */
    private int sortOrder = 1;

    /** 생성 일시 */
    private Instant createdAt = Instant.now();

    /** 수정 일시 */
    private Instant updatedAt = Instant.now();
}
