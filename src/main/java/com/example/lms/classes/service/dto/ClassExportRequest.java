package com.example.lms.classes.service.dto;

import java.util.UUID;

import com.example.lms.classes.repository.dto.ApplyStatus;
import com.example.lms.classes.repository.dto.ClassStatus;

import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/** 차수 목록 추출의 조건(쿼리 파라미터). 차수 목록과 같은 검색 조건을 쓰고 페이지와 정렬은 받지 않는다. */
@Getter
@Setter
public class ClassExportRequest {

    @Parameter(description = "검색어(1~50자). 과정명에 검색어가 포함된 차수를 추출하며 대소문자는 구분하지 않는다", example = "스프링")
    @Size(max = 50)
    private String keyword;

    @Parameter(description = "true이면 본인이 담당자(운영자, 강사)로 지정된 차수만 추출한다", schema = @Schema(type = "boolean", defaultValue = "false"))
    private boolean mine;

    @Parameter(description = "차수 상태. `DRAFT`(준비), `OPEN`(모집 중), `CLOSED`(마감)")
    private ClassStatus status;

    @Parameter(description = "과정 ID. 이 과정으로 개설한 차수만 추출한다")
    private UUID courseId;

    @Parameter(description = "현재 사용자의 신청 상태. `OPEN`(신청할 수 있음), `FULL`(정원이 차서 대기가 됨), `CLOSED`(신청할 수 없음), `APPLIED`(이미 신청함)")
    private ApplyStatus applyStatus;

    @Parameter(description = "파일 형식. `csv`만 지원한다", schema = @Schema(type = "string", defaultValue = "csv"))
    private String format;
}
