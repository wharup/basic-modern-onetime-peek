package com.example.lms.classes.service.dto;

import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

/** 차수의 진도 추출 요청(쿼리 파라미터). */
@Getter
@Setter
public class LessonProgressExportRequest {

    @Parameter(description = "파일 형식. `csv`만 지원한다", schema = @Schema(type = "string", defaultValue = "csv"))
    private String format;
}
