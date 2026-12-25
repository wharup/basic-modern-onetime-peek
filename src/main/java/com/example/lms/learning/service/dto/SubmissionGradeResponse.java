package com.example.lms.learning.service.dto;

import java.time.Instant;
import java.util.UUID;

import com.example.lms.learning.repository.dto.SubmissionStatus;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 과제 채점, 반려의 응답. */
@Data
@NoArgsConstructor
@Schema(description = "과제 채점, 반려 결과")
public class SubmissionGradeResponse {

    @Schema(description = "제출물 ID")
    private UUID submissionId;

    @Schema(description = "처리한 뒤의 상태. `GRADED`(채점 완료), `REJECTED`(반려)")
    private SubmissionStatus status;

    @Schema(description = "점수", example = "90")
    private Integer score;

    @Schema(description = "채점 일시")
    private Instant gradedAt;
}
