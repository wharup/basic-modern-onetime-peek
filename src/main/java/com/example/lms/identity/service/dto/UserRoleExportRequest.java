package com.example.lms.identity.service.dto;

import io.swagger.v3.oas.annotations.Parameter;
import lombok.Getter;
import lombok.Setter;

/** 사용자 역할 부여 현황 추출의 조건(쿼리 파라미터). */
@Getter
@Setter
public class UserRoleExportRequest {

    @Parameter(description = "파일 형식. `csv`만 지원하며 기본값은 `csv`이다", example = "csv")
    private String format;
}
