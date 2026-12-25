package com.example.lms.learning.service.dto;

import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 응시 결과의 문항별 채점 결과. 정답은 포함하지 않는다. */
@Data
@NoArgsConstructor
@Schema(description = "문항별 채점 결과. 정답은 포함하지 않는다")
public class ExamResultAnswerResponse {

    @Schema(description = "문항 ID")
    private UUID examQuestionId;

    @Schema(description = "문항")
    private String question;

    @Schema(description = "답안. 답하지 않은 문항이면 null이다", nullable = true)
    private String answerText;

    @Schema(description = "정답 여부. 서술형이면 null이다", nullable = true)
    private Boolean correct;

    @Schema(description = "점수. 채점 전에는 null이다", nullable = true, example = "10")
    private Integer score;

    @Schema(description = "배점(1~100)", example = "10")
    private int points;

    @Schema(description = "서술형 피드백", nullable = true)
    private String feedback;
}
