package com.example.lms.course.service.dto;

import java.util.List;
import java.util.UUID;

import com.example.lms.course.repository.dto.QuestionType;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 표준 시험의 문항 응답. 정답을 포함한다. */
@Data
@NoArgsConstructor
@Schema(description = "표준 시험의 문항. 정답을 포함한다")
public class CourseExamQuestionResponse {

    @Schema(description = "과정 시험 문항 ID")
    private UUID id;

    @Schema(description = "문항 유형. `MULTIPLE`(객관식), `SHORT`(단답형), `ESSAY`(서술형)")
    private QuestionType type;

    @Schema(description = "문항")
    private String question;

    @Schema(description = "선택지. `MULTIPLE`이 아니면 null이다", nullable = true)
    private List<String> choices;

    @Schema(description = "정답. `MULTIPLE`은 1부터 시작하는 선택지 번호이고 `ESSAY`는 null이다", nullable = true)
    private String answer;

    @Schema(description = "배점(1~100)")
    private int points;

    @Schema(description = "정렬 순서")
    private int sortOrder;
}
