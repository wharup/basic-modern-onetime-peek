package com.example.lms.learning.service.dto;

import java.util.List;

import com.example.lms.common.validation.SortOptions;

import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Getter;
import lombok.Setter;

/** 서술형 답안 목록의 검색 조건(쿼리 파라미터). */
@Getter
@Setter
public class ExamAnswerSearchRequest {

    @Parameter(description = "채점 여부. false이면 채점 대기인 답안만, true이면 채점이 완료된 답안만 조회한다. 지정하지 않으면 모두 조회한다")
    private Boolean graded;

    @Parameter(description = "페이지 번호. 0부터 시작한다", schema = @Schema(type = "integer", defaultValue = "0"))
    @Min(0)
    private int page = 0;

    @Parameter(description = "한 페이지의 항목 수", schema = @Schema(type = "integer", defaultValue = "20"))
    @Min(1)
    @Max(100)
    private int size = 20;

    @SortOptions(ExamAnswerSort.class)
    private List<String> sort;
}
