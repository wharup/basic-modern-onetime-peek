package com.example.lms.learning.service.dto;

import java.util.List;

import com.example.lms.common.validation.SortOptions;
import com.example.lms.learning.repository.dto.AttemptStatus;

import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/** 시험 응시 현황의 검색 조건(쿼리 파라미터). */
@Getter
@Setter
public class ExamAttemptSearchRequest {

    @Parameter(description = "응시 상태. `IN_PROGRESS`(진행 중), `SUBMITTED`(제출됨, 채점 대기), `GRADED`(채점 완료). 지정하지 않으면 모두 조회한다")
    private AttemptStatus status;

    @Parameter(description = "응시자의 이름 검색어(1~50자). 이름에 검색어가 포함된 응시를 조회하며 대소문자는 구분하지 않는다", example = "홍길동")
    @Size(max = 50)
    private String keyword;

    @Parameter(description = "페이지 번호. 0부터 시작한다", schema = @Schema(type = "integer", defaultValue = "0"))
    @Min(0)
    private int page = 0;

    @Parameter(description = "한 페이지의 항목 수", schema = @Schema(type = "integer", defaultValue = "20"))
    @Min(1)
    @Max(100)
    private int size = 20;

    @SortOptions(ExamAttemptSort.class)
    private List<String> sort;
}
