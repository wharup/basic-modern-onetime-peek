package com.example.lms.learning.service.dto;

import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

/** 문항별 답안 추출의 조건(쿼리 파라미터). 모든 유형의 답안을 추출하며 페이지와 정렬은 받지 않는다. */
@Getter
@Setter
public class ExamAnswerExportRequest {

    @Parameter(description = "채점 여부. false이면 채점 대기인 답안만, true이면 채점이 완료된 답안만 추출한다. 지정하지 않으면 모두 추출한다")
    private Boolean graded;

    @Parameter(description = "파일 형식. `csv`만 지원한다", schema = @Schema(type = "string", defaultValue = "csv"))
    private String format;
}
