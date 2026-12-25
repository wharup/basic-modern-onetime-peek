package com.example.lms.development.service.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 개발 커리큘럼의 종류별 건수. */
@Data
@NoArgsConstructor
@Schema(description = "개발 커리큘럼의 종류별 건수")
public class DevCurriculumCountsResponse {

    @Schema(description = "차시 수")
    private int lessons;

    @Schema(description = "과제 수")
    private int assignments;

    @Schema(description = "시험 수")
    private int exams;

    @Schema(description = "모든 시험의 문항 수")
    private int examQuestions;

    @Schema(description = "설문 수")
    private int surveys;

    @Schema(description = "모든 설문의 문항 수")
    private int surveyQuestions;
}
