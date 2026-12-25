package com.example.lms.course.service.dto;

import com.example.lms.course.repository.dto.CourseStatus;

import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/** 과정 목록 추출의 조건(쿼리 파라미터). 과정 목록과 같은 검색 조건을 쓰고 페이지와 정렬은 받지 않는다. */
@Getter
@Setter
public class CourseExportRequest {

    @Parameter(description = "과정 상태. `ACTIVE`(사용 중), `DEPRECATED`(사용 중단). 지정하지 않으면 모든 상태의 과정을 추출한다")
    private CourseStatus status;

    @Parameter(description = "과정 코드. 코드가 정확히 일치하는 과정의 모든 버전을 추출한다", example = "SPRING_BASIC")
    private String code;

    @Parameter(description = "검색어(1~50자). 과정명 또는 과정 코드에 검색어가 포함된 과정을 추출하며 대소문자는 구분하지 않는다", example = "스프링")
    @Size(max = 50)
    private String keyword;

    @Parameter(description = "파일 형식. `csv`만 지원한다", schema = @Schema(type = "string", defaultValue = "csv"))
    private String format;
}
