package com.example.lms.learning.service.dto;

import java.util.List;

import com.example.lms.common.validation.SortOptions;
import com.example.lms.learning.repository.dto.SubmissionStatus;

import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/** 과제 제출 목록의 검색 조건(쿼리 파라미터). */
@Getter
@Setter
public class SubmissionSearchRequest {

    @Parameter(description = "제출물의 상태. `SUBMITTED`(제출), `GRADED`(채점 완료), `REJECTED`(반려)")
    private SubmissionStatus status;

    @Parameter(description = "검색어(1~50자). 제출자의 이름에 검색어가 포함된 제출물을 조회하며 대소문자는 구분하지 않는다", example = "홍길동")
    @Size(max = 50)
    private String keyword;

    @Parameter(description = "페이지 번호. 0부터 시작한다", schema = @Schema(type = "integer", defaultValue = "0"))
    @Min(0)
    private int page = 0;

    @Parameter(description = "한 페이지의 항목 수", schema = @Schema(type = "integer", defaultValue = "20"))
    @Min(1)
    @Max(100)
    private int size = 20;

    @SortOptions(SubmissionSort.class)
    private List<String> sort;
}
