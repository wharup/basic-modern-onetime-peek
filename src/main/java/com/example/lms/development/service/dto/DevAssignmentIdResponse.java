package com.example.lms.development.service.dto;

import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 개발 과제 등록의 결과. */
@Data
@NoArgsConstructor
@Schema(description = "개발 과제 등록의 결과")
public class DevAssignmentIdResponse {

    @Schema(description = "등록한 개발 과제의 ID")
    private UUID devAssignmentId;
}
