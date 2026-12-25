package com.example.lms.classes.service.dto;

import java.time.Instant;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 차시별 진도 응답. 진도 기록이 없는 차시는 재생 위치와 시청 시간이 0이고 완료되지 않은 것으로 응답한다. */
@Data
@NoArgsConstructor
@Schema(description = "차시별 진도")
public class LessonProgressResponse {

    @Schema(description = "차시 ID")
    private UUID lessonId;

    @Schema(description = "차시명", example = "스프링 소개")
    private String title;

    @Schema(description = "정렬 순서", example = "1")
    private int sortOrder;

    @Schema(description = "재생 시간(초)", example = "600")
    private int durationSec;

    @Schema(description = "마지막 재생 위치(초)", example = "120")
    private int lastPositionSec;

    @Schema(description = "실제 시청 시간(초). 같은 구간을 반복해 시청해도 한 번만 센다", example = "120")
    private int watchedSec;

    @Schema(description = "완료 여부")
    private boolean completed;

    @Schema(description = "완료 일시. 완료되지 않았으면 null이다. 응답의 일시는 모두 UTC(`Z`)이다", nullable = true, example = "2026-03-20T01:00:00Z")
    private Instant completedAt;
}
