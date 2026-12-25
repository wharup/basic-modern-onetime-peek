package com.example.lms.survey.repository.dto;

import java.time.Instant;
import java.util.UUID;

import com.example.lms.common.util.UuidV7;

import lombok.Getter;
import lombok.Setter;

/** 설문 (survey) */
@Getter
@Setter
public class SurveyEntity {

    /** 식별자 */
    private UUID id = UuidV7.next();

    /** 차수 */
    private UUID classId;

    /** 제목 */
    private String title;

    /** 수료 조건 포함 여부 */
    private boolean required = false;

    /** 응답 시작 일시 */
    private Instant openAt;

    /** 응답 종료 일시. 이 시각부터 응답할 수 없다 */
    private Instant closeAt;

    /** 생성 일시 */
    private Instant createdAt = Instant.now();

    /** 수정 일시 */
    private Instant updatedAt = Instant.now();

    // 상태를 묻는 메서드이다.

    /** 이 시각이 응답 기간 안인가. */
    public boolean isRespondableAt(Instant now) {
        return !now.isBefore(getOpenAt()) && now.isBefore(getCloseAt());
    }
}
