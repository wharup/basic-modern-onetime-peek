package com.example.lms.survey.service.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.example.lms.course.repository.dto.SurveyQuestionType;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 문항 하나의 응답 집계. 유형에 해당하지 않는 average와 textAnswers는 null이고 distribution은 비어 있다. */
@Data
@NoArgsConstructor
@Schema(description = "문항별 응답 집계")
public class SurveyQuestionSummaryResponse {

    @Schema(description = "설문 문항 ID")
    private UUID surveyQuestionId;

    @Schema(description = "문항 유형. `RATING`(평점), `CHOICE`(선택형), `TEXT`(서술형)")
    private SurveyQuestionType type;

    @Schema(description = "평점의 평균(1.0~5.0). 소수 첫째 자리까지 반올림한다. `RATING`이 아니거나 응답이 없으면 null이다", nullable = true, example = "4.5")
    private BigDecimal average;

    @Schema(description = "값별 건수. 평점(`1`~`5`)이나 선택한 값이 이름이고 건수가 값이다. 응답이 없는 값은 포함하지 않으며 `TEXT`이면 비어 있다", example = "{\"4\": 1, \"5\": 1}")
    private Map<String, Long> distribution;

    @Schema(description = "서술 답변(최대 100건). 제출한 순서와 무관하게 내용의 순서로 정렬한다. `TEXT`가 아니면 null이다", nullable = true)
    private List<String> textAnswers;
}
