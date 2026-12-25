package com.example.lms.survey.service.dto;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 설문 응답 집계. 응답자를 알 수 있는 값은 담지 않는다. */
@Data
@NoArgsConstructor
@Schema(description = "설문 응답 집계. 응답자를 알 수 있는 값은 포함하지 않는다")
public class SurveySummaryResponse {

    @Schema(description = "제출된 전체 응답의 수")
    private long responseCount;

    @Schema(description = "문항별 집계. 문항의 정렬 순서대로이다")
    private List<SurveyQuestionSummaryResponse> questions;
}
