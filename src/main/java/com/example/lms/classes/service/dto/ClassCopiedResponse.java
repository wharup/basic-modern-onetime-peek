package com.example.lms.classes.service.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 차수를 개설하며 과정에서 복제한 커리큘럼의 건수. */
@Data
@NoArgsConstructor
@Schema(description = "과정에서 복제한 커리큘럼의 건수")
public class ClassCopiedResponse {

    @Schema(description = "차시의 수")
    private int lessons;

    @Schema(description = "과제의 수")
    private int assignments;

    @Schema(description = "시험의 수")
    private int exams;

    @Schema(description = "시험 문항의 수")
    private int examQuestions;

    @Schema(description = "설문의 수")
    private int surveys;

    @Schema(description = "설문 문항의 수")
    private int surveyQuestions;
}
