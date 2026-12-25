package com.example.lms.classes.service.dto;

import java.util.List;

import com.example.lms.classes.repository.dto.EnrollmentStatus;
import com.example.lms.common.validation.SortOptions;

import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/** 내 수강 목록의 검색 조건(쿼리 파라미터). */
@Getter
@Setter
public class EnrollmentSearchRequest {

    @Parameter(description = "수강 상태. `APPLIED`(신청), `WAITING`(대기), `ENROLLED`(수강 중), `COMPLETED`(수료), `EXPIRED`(기간 만료), `CANCELED`(취소). 여러 번 지정하면 하나라도 일치하는 수강 건을 조회한다")
    private List<EnrollmentStatus> status;

    @Parameter(description = "검색어(1~50자). 과정명에 검색어가 포함된 수강 건을 조회하며 대소문자는 구분하지 않는다", example = "스프링")
    @Size(max = 50)
    private String keyword;

    @Parameter(description = "페이지 번호. 0부터 시작한다", schema = @Schema(type = "integer", defaultValue = "0"))
    @Min(0)
    private int page = 0;

    @Parameter(description = "한 페이지의 항목 수", schema = @Schema(type = "integer", defaultValue = "20"))
    @Min(1)
    @Max(100)
    private int size = 20;

    @SortOptions(EnrollmentSort.class)
    private List<String> sort;
}
