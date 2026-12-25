package com.example.lms.survey.service.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 설문 응답(API의 응답이며 학습자가 제출한 설문 응답이 아니다). questions는 설문 수정의 응답에만 있고 목록에서는 null이다. */
@Data
@NoArgsConstructor
@Schema(description = "설문. 문항(`questions`)은 설문 수정의 응답에만 포함된다")
public class SurveyResponse {

    @Schema(description = "설문 ID")
    private UUID id;

    @Schema(description = "차수 ID")
    private UUID classId;

    @Schema(description = "제목", example = "3기 과정 만족도 조사")
    private String title;

    @Schema(description = "수료 조건 포함 여부. true이면 수료하려면 응답해야 한다")
    private boolean required;

    @Schema(description = "응답 시작 일시. 응답의 일시는 모두 UTC(`Z`)이다", example = "2026-03-10T00:00:00Z")
    private Instant openAt;

    @Schema(description = "응답 종료 일시", example = "2026-03-31T09:00:00Z")
    private Instant closeAt;

    @Schema(description = "제출된 전체 응답의 수")
    private long responseCount;

    @Schema(description = "현재 사용자의 제출 여부. 이 차수의 학습자가 아니면 false이다")
    private boolean submitted;

    @Schema(description = "설문 문항. 정렬 순서대로이며 설문 수정의 응답이 아니면 null이다", nullable = true)
    private List<SurveyQuestionResponse> questions;
}
