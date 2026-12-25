package com.example.lms.development.repository.dto;

import java.time.Instant;
import java.util.UUID;

import com.example.lms.common.util.UuidV7;

import lombok.Getter;
import lombok.Setter;

/** 개발 차시 (dev_lesson) */
@Getter
@Setter
public class DevLessonEntity {

    /** 식별자 */
    private UUID id = UuidV7.next();

    /** 개발과정 */
    private UUID devCourseId;

    /** 차시명 */
    private String title;

    /** 정렬 순서. 개발과정 안에서 중복될 수 없다 */
    private int sortOrder;

    /** 재생 시간(초) */
    private int durationSec;

    /** 콘텐츠 경로 */
    private String contentUrl;

    /** 생성 일시 */
    private Instant createdAt = Instant.now();

    /** 수정 일시 */
    private Instant updatedAt = Instant.now();
}
