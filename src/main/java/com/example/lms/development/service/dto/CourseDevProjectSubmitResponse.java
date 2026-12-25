package com.example.lms.development.service.dto;

import java.time.Instant;
import java.util.UUID;

import com.example.lms.development.repository.dto.DevProjectStatus;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 검수 요청의 결과. */
@Data
@NoArgsConstructor
@Schema(description = "검수 요청의 결과")
public class CourseDevProjectSubmitResponse {

    @Schema(description = "프로젝트 ID")
    private UUID courseDevProjectId;

    @Schema(description = "프로젝트 상태. `REVIEWING`(검수 중)이다")
    private DevProjectStatus status;

    @Schema(description = "검수 요청 일시. UTC(`Z`)이다", example = "2026-03-10T00:00:00Z")
    private Instant submittedAt;
}
