package com.example.lms.learning.service.dto;

import java.util.List;
import java.util.UUID;

import com.example.lms.course.repository.dto.QuestionType;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 응시자에게 응답하는 문항. 정답이 드러나지 않도록 정답 필드를 두지 않는다. */
@Data
@NoArgsConstructor
@Schema(description = "응시 문항. 정답은 포함하지 않는다")
public class ExamAttemptQuestionResponse {

    @Schema(description = "문항 ID")
    private UUID id;

    @Schema(description = "문항 유형. `MULTIPLE`(객관식), `SHORT`(단답형), `ESSAY`(서술형)")
    private QuestionType type;

    @Schema(description = "문항")
    private String question;

    @Schema(description = "선택지. `MULTIPLE`이 아니면 null이다", nullable = true)
    private List<String> choices;

    @Schema(description = "배점(1~100)", example = "10")
    private int points;

    @Schema(description = "정렬 순서", example = "1")
    private int sortOrder;
}
