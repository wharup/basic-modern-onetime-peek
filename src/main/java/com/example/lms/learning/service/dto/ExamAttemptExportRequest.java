package com.example.lms.learning.service.dto;

import com.example.lms.learning.repository.dto.AttemptStatus;

import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/** 응시, 점수 추출의 조건(쿼리 파라미터). 시험 응시 현황과 같은 검색 조건을 쓰고 페이지와 정렬은 받지 않는다. */
@Getter
@Setter
public class ExamAttemptExportRequest {

    @Parameter(description = "응시 상태. `IN_PROGRESS`(진행 중), `SUBMITTED`(제출됨, 채점 대기), `GRADED`(채점 완료). 지정하지 않으면 모두 추출한다")
    private AttemptStatus status;

    @Parameter(description = "응시자의 이름 검색어(1~50자). 이름에 검색어가 포함된 응시를 추출하며 대소문자는 구분하지 않는다", example = "홍길동")
    @Size(max = 50)
    private String keyword;

    @Parameter(description = "파일 형식. `csv`만 지원한다", schema = @Schema(type = "string", defaultValue = "csv"))
    private String format;
}
