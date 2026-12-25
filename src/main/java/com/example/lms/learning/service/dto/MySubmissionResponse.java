package com.example.lms.learning.service.dto;

import java.util.UUID;

import com.example.lms.learning.repository.dto.SubmissionStatus;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 과제 목록에 포함되는 현재 사용자의 제출. */
@Data
@NoArgsConstructor
@Schema(description = "현재 사용자의 제출")
public class MySubmissionResponse {

    @Schema(description = "제출물 ID")
    private UUID submissionId;

    @Schema(description = "제출물의 상태. `SUBMITTED`(제출), `GRADED`(채점 완료), `REJECTED`(반려)")
    private SubmissionStatus status;

    @Schema(description = "점수. 채점 전이면 null이다", nullable = true)
    private Integer score;
}
