package com.example.lms.learning.service.dto;

import java.util.UUID;

import com.example.lms.learning.repository.dto.AttemptStatus;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 서술형 채점의 응답. */
@Data
@NoArgsConstructor
@Schema(description = "서술형 채점 결과")
public class ExamAnswerGradeResponse {

    @Schema(description = "답안 ID")
    private UUID examAnswerId;

    @Schema(description = "부여한 점수", example = "40")
    private int score;

    @Schema(description = "응시의 점수(0~100). 채점하지 않은 서술형 답안이 남아 있으면 null이다", nullable = true, example = "90")
    private Integer attemptScore;

    @Schema(description = "응시 상태. `SUBMITTED`(서술형 채점 대기), `GRADED`(채점 완료)")
    private AttemptStatus attemptStatus;
}
