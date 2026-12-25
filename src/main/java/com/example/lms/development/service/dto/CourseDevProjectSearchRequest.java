package com.example.lms.development.service.dto;

import java.util.List;

import com.example.lms.common.validation.SortOptions;
import com.example.lms.development.repository.dto.DevProjectStatus;

import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/** 개발 프로젝트 목록의 검색 조건(쿼리 파라미터). */
@Getter
@Setter
public class CourseDevProjectSearchRequest {

    @Parameter(description = "프로젝트 상태. `DRAFT`(생성), `DEVELOPING`(개발 중), `REVIEWING`(검수 중), `APPROVED`(승인), `REJECTED`(반려). 여러 개를 지정하면 그 가운데 하나에 해당하는 프로젝트를 조회한다. 지정하지 않으면 모든 상태의 프로젝트를 조회한다")
    private List<DevProjectStatus> status;

    @Parameter(description = "검색어(1~50자). 프로젝트명, 과정명, 과정 코드 가운데 하나에 검색어가 포함된 프로젝트를 조회하며 대소문자는 구분하지 않는다", example = "스프링")
    @Size(max = 50)
    private String keyword;

    @Parameter(description = "true이면 접근 범위 안에서 현재 사용자가 과정 개발자나 검수자로 지정된 프로젝트만 조회한다", schema = @Schema(type = "boolean", defaultValue = "false"))
    private boolean mine;

    @Parameter(description = "페이지 번호. 0부터 시작한다", schema = @Schema(type = "integer", defaultValue = "0"))
    @Min(0)
    private int page = 0;

    @Parameter(description = "한 페이지의 항목 수", schema = @Schema(type = "integer", defaultValue = "20"))
    @Min(1)
    @Max(100)
    private int size = 20;

    @SortOptions(CourseDevProjectSort.class)
    private List<String> sort;
}
