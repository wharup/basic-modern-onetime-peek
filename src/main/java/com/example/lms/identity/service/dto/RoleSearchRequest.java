package com.example.lms.identity.service.dto;

import java.util.List;

import com.example.lms.common.validation.SortOptions;

import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/** 역할 목록의 검색 조건(쿼리 파라미터). */
@Getter
@Setter
public class RoleSearchRequest {

    @Parameter(description = "이름 또는 코드 검색어(1~50자). 이름이나 코드에 검색어가 포함된 역할을 조회하며 대소문자는 구분하지 않는다", example = "관리자")
    @Size(max = 50)
    private String keyword;

    @Parameter(description = "페이지 번호. 0부터 시작한다", schema = @Schema(type = "integer", defaultValue = "0"))
    @Min(0)
    private int page = 0;

    @Parameter(description = "한 페이지의 항목 수", schema = @Schema(type = "integer", defaultValue = "20"))
    @Min(1)
    @Max(100)
    private int size = 20;

    @SortOptions(RoleSort.class)
    private List<String> sort;
}
