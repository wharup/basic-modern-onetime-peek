package com.example.lms.course.service.dto;

import java.util.List;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 표준 설문 응답. 문항을 함께 담는다. */
@Data
@NoArgsConstructor
@Schema(description = "표준 설문")
public class CourseSurveyResponse {

    @Schema(description = "과정 설문 ID")
    private UUID id;

    @Schema(description = "제목")
    private String title;

    @Schema(description = "수료 조건 포함 여부. true이면 수료하려면 응답해야 한다")
    private boolean required;

    @Schema(description = "정렬 순서")
    private int sortOrder;

    @Schema(description = "설문 문항. 정렬 순서대로이다")
    private List<CourseSurveyQuestionResponse> questions;
}
