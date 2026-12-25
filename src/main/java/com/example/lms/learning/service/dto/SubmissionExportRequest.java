package com.example.lms.learning.service.dto;

import com.example.lms.learning.repository.dto.SubmissionStatus;

import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/** 과제 제출물과 성적 추출의 조건(쿼리 파라미터). 제출 목록과 같은 검색 조건을 쓰고 페이지와 정렬은 받지 않는다. */
@Getter
@Setter
public class SubmissionExportRequest {

    @Parameter(description = "제출물의 상태. `SUBMITTED`(제출), `GRADED`(채점 완료), `REJECTED`(반려)")
    private SubmissionStatus status;

    @Parameter(description = "검색어(1~50자). 제출자의 이름에 검색어가 포함된 제출물을 추출하며 대소문자는 구분하지 않는다", example = "홍길동")
    @Size(max = 50)
    private String keyword;

    @Parameter(description = "파일 형식. `csv`만 지원한다", schema = @Schema(type = "string", defaultValue = "csv"))
    private String format;
}
