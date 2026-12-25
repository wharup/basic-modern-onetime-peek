package com.example.lms.learning.service.dto;

import java.time.Instant;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 응시 결과 응답. 서술형 채점이 끝나지 않았으면 score와 passed가 null이다. */
@Data
@NoArgsConstructor
@Schema(description = "응시 결과")
public class ExamAttemptResultResponse {

    @Schema(description = "응시 회차. 1부터 시작한다", example = "1")
    private int attemptNo;

    @Schema(description = "점수(0~100). 서술형 채점이 끝나지 않았으면 null이다", nullable = true, example = "85")
    private Integer score;

    @Schema(description = "합격 여부. 서술형 채점이 끝나지 않았으면 null이다", nullable = true)
    private Boolean passed;

    @Schema(description = "제출 일시. 응답의 일시는 모두 UTC(`Z`)이다", example = "2026-04-01T00:50:00Z")
    private Instant submittedAt;

    @Schema(description = "문항별 채점 결과. 문항의 정렬 순서대로이며 답하지 않은 문항도 포함한다")
    private List<ExamResultAnswerResponse> answers;
}
