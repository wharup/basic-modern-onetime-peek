package com.example.lms.learning.repository.dto;

import java.time.Instant;
import java.util.UUID;

import lombok.Getter;
import lombok.Setter;

/** 시험과 응답에 표시하는 미채점 답안의 수를 함께 읽은 조회 결과. 저장에는 쓰지 않는다. */
@Getter
@Setter
public class ExamOverviewEntity {

    private UUID id;

    private UUID classId;

    private String title;

    private int timeLimitMin;

    private int passScore;

    private int maxAttempts;

    private boolean required;

    private Instant openAt;

    private Instant closeAt;

    /** 제출된 응시의 서술형 답안 가운데 채점하지 않은 답안의 수 */
    private int ungradedAnswerCount;

    // 상태를 묻는 메서드이다.

    /** 이 시각에 응시할 수 있는가. 응시 시작 일시는 포함하고 응시 종료 일시는 포함하지 않는다. */
    public boolean isOpenAt(Instant now) {
        return !now.isBefore(getOpenAt()) && now.isBefore(getCloseAt());
    }
}
