package com.example.lms.survey.service.dto;

import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 설문 등록의 응답. */
@Data
@NoArgsConstructor
@Schema(description = "설문 등록 결과")
public class SurveyCreateResponse {

    @Schema(description = "등록한 설문의 ID")
    private UUID surveyId;
}
