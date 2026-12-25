package com.example.lms.learning.repository.dto;

import java.time.Instant;
import java.util.UUID;

import lombok.Getter;
import lombok.Setter;

/** 과제 (assignment) */
@Getter
@Setter
public class AssignmentEntity {

    /** 식별자 */
    private UUID id;

    /** 차수 */
    private UUID classId;

    /** 제목 */
    private String title;

    /** 설명 */
    private String description;

    /** 마감 일시 */
    private Instant dueAt;

    /** 만점(1~1000) */
    private int maxScore;

    /** 수료 조건 포함 여부 */
    private boolean required;

    /** 생성 일시 */
    private Instant createdAt;

    /** 수정 일시 */
    private Instant updatedAt;

    /** 이 시각에 마감 일시가 지났는가. 마감 일시와 같은 시각까지는 제출할 수 있다. */
    public boolean isDuePassed(Instant now) {
        return now.isAfter(dueAt);
    }
}
