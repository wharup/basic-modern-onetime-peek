package com.example.lms.classes.service.dto;

import java.util.List;
import java.util.UUID;

import com.example.lms.classes.repository.dto.ApplyStatus;
import com.example.lms.classes.repository.dto.ClassStatus;
import com.example.lms.common.validation.SortOptions;

import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/** 차수 목록의 검색 조건(쿼리 파라미터). */
@Getter
@Setter
public class ClassSearchRequest {

    @Parameter(description = "검색어(1~50자). 과정명에 검색어가 포함된 차수를 조회하며 대소문자는 구분하지 않는다", example = "스프링")
    @Size(max = 50)
    private String keyword;

    @Parameter(description = "true이면 본인이 담당자(운영자, 강사)로 지정된 차수만 조회한다", schema = @Schema(type = "boolean", defaultValue = "false"))
    private boolean mine;

    @Parameter(description = "차수 상태. `DRAFT`(준비), `OPEN`(모집 중), `CLOSED`(마감)")
    private ClassStatus status;

    @Parameter(description = "과정 ID. 이 과정으로 개설한 차수만 조회한다")
    private UUID courseId;

    @Parameter(description = "현재 사용자의 신청 상태. `OPEN`(신청할 수 있음), `FULL`(정원이 차서 대기가 됨), `CLOSED`(신청할 수 없음), `APPLIED`(이미 신청함)")
    private ApplyStatus applyStatus;

    @Parameter(description = "페이지 번호. 0부터 시작한다", schema = @Schema(type = "integer", defaultValue = "0"))
    @Min(0)
    private int page = 0;

    @Parameter(description = "한 페이지의 항목 수", schema = @Schema(type = "integer", defaultValue = "20"))
    @Min(1)
    @Max(100)
    private int size = 20;

    @SortOptions(ClassSort.class)
    private List<String> sort;
}
