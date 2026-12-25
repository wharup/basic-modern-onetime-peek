package com.example.lms.development.service.dto;

import java.time.Instant;
import java.util.UUID;

import com.example.lms.development.repository.dto.DevProjectStatus;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 검수 승인, 반려의 결과. */
@Data
@NoArgsConstructor
@Schema(description = "검수 승인, 반려의 결과")
public class CourseDevProjectReviewResponse {

    @Schema(description = "프로젝트 ID")
    private UUID courseDevProjectId;

    @Schema(description = "프로젝트 상태. `APPROVED`(승인) 또는 `REJECTED`(반려)이다")
    private DevProjectStatus status;

    @Schema(description = "승인, 반려 일시. UTC(`Z`)이다", example = "2026-03-11T00:00:00Z")
    private Instant reviewedAt;
}
