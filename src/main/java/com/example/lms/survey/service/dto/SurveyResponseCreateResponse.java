package com.example.lms.survey.service.dto;

import java.time.Instant;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 설문 응답 제출의 응답. */
@Data
@NoArgsConstructor
@Schema(description = "설문 응답 제출 결과")
public class SurveyResponseCreateResponse {

    @Schema(description = "제출한 설문 응답의 ID")
    private UUID surveyResponseId;

    @Schema(description = "제출 일시. 응답의 일시는 모두 UTC(`Z`)이다", example = "2026-03-10T00:00:00Z")
    private Instant submittedAt;
}
