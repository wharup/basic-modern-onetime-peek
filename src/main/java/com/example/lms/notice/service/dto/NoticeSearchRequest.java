package com.example.lms.notice.service.dto;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.format.annotation.DateTimeFormat;

import com.example.lms.common.validation.Ordered;
import com.example.lms.common.validation.SortOptions;
import com.example.lms.notice.repository.dto.NoticeStatus;
import com.example.lms.notice.repository.dto.NoticeType;

import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/** 공지 목록의 검색 조건(쿼리 파라미터). from, to는 게시 시작일 기준이며 요청의 시간대(X-Time-Zone 헤더)의 날짜로 해석한다. */
@Getter
@Setter
@Ordered(first = "from", second = "to")
public class NoticeSearchRequest {

    @Parameter(description = "조회할 차수의 ID. 지정하지 않으면 접근 범위 안의 모든 공지를 조회한다")
    private UUID classId;

    @Parameter(description = "제목 검색어(1~50자). 제목에 검색어가 포함된 공지를 조회하며 대소문자는 구분하지 않는다", example = "점검")
    @Size(max = 50)
    private String keyword;

    @Parameter(description = "공지 상태. `DRAFT`(작성 중), `PUBLISHED`(게시), `ARCHIVED`(보관)")
    private NoticeStatus status;

    @Parameter(description = "공지 유형. `GENERAL`(일반), `URGENT`(긴급), `MAINTENANCE`(점검)")
    private NoticeType type;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    @Parameter(description = "게시 시작일의 조회 시작 날짜(`X-Time-Zone` 헤더의 시간대의 날짜, 당일 포함). `to` 이전이어야 한다", example = "2026-03-01")
    private LocalDate from;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    @Parameter(description = "게시 시작일의 조회 종료 날짜(`X-Time-Zone` 헤더의 시간대의 날짜, 당일 포함)", example = "2026-03-31")
    private LocalDate to;

    @Parameter(description = "페이지 번호. 0부터 시작한다", schema = @Schema(type = "integer", defaultValue = "0"))
    @Min(0)
    private int page = 0;

    @Parameter(description = "한 페이지의 항목 수", schema = @Schema(type = "integer", defaultValue = "20"))
    @Min(1)
    @Max(100)
    private int size = 20;

    @SortOptions(NoticeSort.class)
    private List<String> sort;

}
