package com.example.lms.learning.service.dto;

import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 과제 등록의 응답. */
@Data
@NoArgsConstructor
@Schema(description = "과제 등록 결과")
public class AssignmentCreateResponse {

    @Schema(description = "등록한 과제의 ID")
    private UUID assignmentId;
}
