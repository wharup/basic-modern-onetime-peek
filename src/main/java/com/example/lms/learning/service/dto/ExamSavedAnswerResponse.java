package com.example.lms.learning.service.dto;

import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 응시 정보에 함께 담는 저장한 답안. */
@Data
@NoArgsConstructor
@Schema(description = "저장한 답안")
public class ExamSavedAnswerResponse {

    @Schema(description = "문항 ID")
    private UUID examQuestionId;

    @Schema(description = "답안. `MULTIPLE`은 1부터 시작하는 선택지 번호이다")
    private String answerText;
}
