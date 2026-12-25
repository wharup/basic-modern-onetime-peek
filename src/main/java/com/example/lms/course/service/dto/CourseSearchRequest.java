package com.example.lms.course.service.dto;

import java.util.List;

import com.example.lms.common.validation.SortOptions;
import com.example.lms.course.repository.dto.CourseStatus;

import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/** 과정 목록의 검색 조건(쿼리 파라미터). */
@Getter
@Setter
public class CourseSearchRequest {

    @Parameter(description = "과정 상태. `ACTIVE`(사용 중), `DEPRECATED`(사용 중단). 지정하지 않으면 모든 상태의 과정을 조회한다")
    private CourseStatus status;

    @Parameter(description = "과정 코드. 코드가 정확히 일치하는 과정의 모든 버전을 조회한다", example = "SPRING_BASIC")
    private String code;

    @Parameter(description = "검색어(1~50자). 과정명 또는 과정 코드에 검색어가 포함된 과정을 조회하며 대소문자는 구분하지 않는다", example = "스프링")
    @Size(max = 50)
    private String keyword;

    @Parameter(description = "페이지 번호. 0부터 시작한다", schema = @Schema(type = "integer", defaultValue = "0"))
    @Min(0)
    private int page = 0;

    @Parameter(description = "한 페이지의 항목 수", schema = @Schema(type = "integer", defaultValue = "20"))
    @Min(1)
    @Max(100)
    private int size = 20;

    @SortOptions(CourseSort.class)
    private List<String> sort;
}
