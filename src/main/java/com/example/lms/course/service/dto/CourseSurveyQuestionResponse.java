package com.example.lms.course.service.dto;

import java.util.List;
import java.util.UUID;

import com.example.lms.course.repository.dto.SurveyQuestionType;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 표준 설문의 문항 응답. */
@Data
@NoArgsConstructor
@Schema(description = "표준 설문의 문항")
public class CourseSurveyQuestionResponse {

    @Schema(description = "과정 설문 문항 ID")
    private UUID id;

    @Schema(description = "문항 유형. `RATING`(평점), `CHOICE`(선택형), `TEXT`(서술형)")
    private SurveyQuestionType type;

    @Schema(description = "문항")
    private String question;

    @Schema(description = "선택지. `CHOICE`가 아니면 null이다", nullable = true)
    private List<String> choices;

    @Schema(description = "정렬 순서")
    private int sortOrder;
}
