package com.example.lms.learning.service.dto;

import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 응시 시작 요청. */
@Data
@NoArgsConstructor
@Schema(description = "응시 시작 요청")
public class ExamAttemptStartRequest {

    @NotNull
    @Schema(description = "응시할 수강 건의 ID. 본인의 수강 건이고 수강 중(`ENROLLED`)이어야 한다")
    private UUID enrollmentId;
}
