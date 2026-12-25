package com.example.lms.development.service.dto;

import org.springframework.web.multipart.MultipartFile;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 개발 차시, 개발 시험 문항의 일괄 가져오기 요청(multipart/form-data). 파일의 형식, 크기, 행 수는 파일을 읽을 때 검사한다. */
@Data
@NoArgsConstructor
@Schema(description = "개발 차시, 개발 시험 문항의 일괄 가져오기 요청")
public class DevCurriculumImportRequest {

    @Schema(description = "csv 파일(최대 10MB, 1,000행). 첫 줄은 열 이름이다", requiredMode = Schema.RequiredMode.REQUIRED)
    private MultipartFile file;

    @Schema(description = "실행 모드. `validate`(검증만), `commit`(저장). 기본값은 `validate`이다", defaultValue = "validate")
    private String mode;
}
