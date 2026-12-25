package com.example.lms.survey.service.dto;

import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

/** 설문 집계의 추출 요청(쿼리 파라미터). */
@Getter
@Setter
public class SurveySummaryExportRequest {

    @Parameter(description = "파일 형식. `csv`만 지원한다", schema = @Schema(type = "string", defaultValue = "csv"))
    private String format;
}
