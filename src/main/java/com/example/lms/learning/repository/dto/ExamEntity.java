package com.example.lms.learning.repository.dto;

import java.time.Instant;
import java.util.UUID;

import com.example.lms.common.util.UuidV7;

import lombok.Getter;
import lombok.Setter;

/** 시험 (exam) */
@Getter
@Setter
public class ExamEntity {

    /** 식별자 */
    private UUID id = UuidV7.next();

    /** 차수 */
    private UUID classId;

    /** 제목 */
    private String title;

    /** 제한 시간(분, 1~300) */
    private int timeLimitMin;

    /** 합격 점수(0~100 백분율) */
    private int passScore;

    /** 최대 응시 횟수(1~10) */
    private int maxAttempts = 1;

    /** 수료 조건 포함 여부. true이면 수료하려면 합격해야 한다 */
    private boolean required = true;

    /** 응시 시작 일시 */
    private Instant openAt;

    /** 응시 종료 일시 */
    private Instant closeAt;

    /** 생성 일시 */
    private Instant createdAt = Instant.now();

    /** 수정 일시 */
    private Instant updatedAt = Instant.now();

    // 상태를 묻는 메서드이다.

    /** 이 시각에 응시할 수 있는가. 응시 시작 일시는 포함하고 응시 종료 일시는 포함하지 않는다. */
    public boolean isOpenAt(Instant now) {
        return !now.isBefore(getOpenAt()) && now.isBefore(getCloseAt());
    }
}
