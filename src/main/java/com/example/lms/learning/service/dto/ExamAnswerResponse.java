package com.example.lms.learning.service.dto;

import java.time.Instant;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 채점할 서술형 답안의 응답. */
@Data
@NoArgsConstructor
@Schema(description = "서술형 답안")
public class ExamAnswerResponse {

    @Schema(description = "답안 ID")
    private UUID examAnswerId;

    @Schema(description = "응시 ID")
    private UUID examAttemptId;

    @Schema(description = "응시자의 이름", example = "홍길동")
    private String userName;

    @Schema(description = "문항 ID")
    private UUID examQuestionId;

    @Schema(description = "문항")
    private String question;

    @Schema(description = "답안. 답하지 않은 문항이면 null이다", nullable = true)
    private String answerText;

    @Schema(description = "배점(1~100)", example = "50")
    private int points;

    @Schema(description = "부여한 점수. 채점 전에는 null이다", nullable = true, example = "40")
    private Integer score;

    @Schema(description = "답안 저장 일시. 응답의 일시는 모두 UTC(`Z`)이다", example = "2026-04-01T00:40:00Z")
    private Instant answeredAt;
}
