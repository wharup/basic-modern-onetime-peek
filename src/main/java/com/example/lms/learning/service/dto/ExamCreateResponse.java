package com.example.lms.learning.service.dto;

import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 시험 등록의 응답. */
@Data
@NoArgsConstructor
@Schema(description = "시험 등록 결과")
public class ExamCreateResponse {

    @Schema(description = "등록한 시험의 ID")
    private UUID examId;
}
