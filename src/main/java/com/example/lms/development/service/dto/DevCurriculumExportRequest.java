package com.example.lms.development.service.dto;

import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

/** 개발 커리큘럼 추출의 조건(쿼리 파라미터). */
@Getter
@Setter
public class DevCurriculumExportRequest {

    @Parameter(description = "파일 형식. `csv`만 지원한다", schema = @Schema(type = "string", defaultValue = "csv"))
    private String format;
}
