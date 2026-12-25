package com.example.lms.learning.service.dto;

import java.util.UUID;

import com.example.lms.learning.repository.dto.AttemptStatus;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 시험 제출의 응답. */
@Data
@NoArgsConstructor
@Schema(description = "시험 제출 결과")
public class ExamAttemptSubmitResponse {

    @Schema(description = "응시 ID")
    private UUID examAttemptId;

    @Schema(description = "응시 상태. `SUBMITTED`(서술형 채점 대기), `GRADED`(채점 완료)")
    private AttemptStatus status;

    @Schema(description = "점수(0~100). 확정 전에는 null이다", nullable = true, example = "85")
    private Integer score;

    @Schema(description = "합격 여부. 확정 전에는 null이다", nullable = true)
    private Boolean passed;
}
