package com.example.lms.learning.service.dto;

import java.time.Instant;
import java.util.UUID;

import com.example.lms.learning.repository.dto.SubmissionStatus;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 과제 제출의 응답. */
@Data
@NoArgsConstructor
@Schema(description = "과제 제출 결과")
public class SubmissionCreateResponse {

    @Schema(description = "제출물 ID")
    private UUID submissionId;

    @Schema(description = "제출물의 상태. 항상 `SUBMITTED`(제출)이다")
    private SubmissionStatus status;

    @Schema(description = "제출 일시")
    private Instant submittedAt;
}
