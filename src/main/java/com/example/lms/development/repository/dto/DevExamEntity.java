package com.example.lms.development.repository.dto;

import java.time.Instant;
import java.util.UUID;

import com.example.lms.common.util.UuidV7;

import lombok.Getter;
import lombok.Setter;

/** 개발 시험 (dev_exam). 일정은 개발 단계에 없고 차수를 개설할 때 정한다 */
@Getter
@Setter
public class DevExamEntity {

    /** 식별자 */
    private UUID id = UuidV7.next();

    /** 개발과정 */
    private UUID devCourseId;

    /** 제목 */
    private String title;

    /** 제한 시간(분) */
    private int timeLimitMin;

    /** 합격 점수(0~100) */
    private int passScore;

    /** 최대 응시 횟수 */
    private int maxAttempts = 1;

    /** 수료 조건 포함 여부 */
    private boolean required = true;

    /** 정렬 순서 */
    private int sortOrder = 1;

    /** 생성 일시 */
    private Instant createdAt = Instant.now();

    /** 수정 일시 */
    private Instant updatedAt = Instant.now();
}
