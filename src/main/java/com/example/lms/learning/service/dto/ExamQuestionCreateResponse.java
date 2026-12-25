package com.example.lms.learning.service.dto;

import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 시험 문항 등록의 응답. */
@Data
@NoArgsConstructor
@Schema(description = "시험 문항 등록 결과")
public class ExamQuestionCreateResponse {

    @Schema(description = "등록한 문항의 ID")
    private UUID examQuestionId;
}
