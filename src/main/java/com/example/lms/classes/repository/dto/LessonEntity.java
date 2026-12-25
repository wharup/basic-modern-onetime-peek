package com.example.lms.classes.repository.dto;

import java.time.Instant;
import java.util.UUID;

import com.example.lms.common.util.UuidV7;

import lombok.Getter;
import lombok.Setter;

/** 차시 (lesson) */
@Getter
@Setter
public class LessonEntity {

    /** 식별자 */
    private UUID id = UuidV7.next();

    /** 차수 */
    private UUID classId;

    /** 차시명 */
    private String title;

    /** 정렬 순서(1 이상). 차수 안에서 중복될 수 없다 */
    private int sortOrder;

    /** 재생 시간(초, 1 이상) */
    private int durationSec;

    /** 콘텐츠 경로 */
    private String contentUrl;

    /** 생성 일시 */
    private Instant createdAt = Instant.now();

    /** 수정 일시 */
    private Instant updatedAt = Instant.now();
}
