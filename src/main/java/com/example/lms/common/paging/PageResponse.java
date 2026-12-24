package com.example.lms.common.paging;

import java.util.List;
import java.util.function.Function;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 목록 응답 공통 형식. */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "목록 응답")
public class PageResponse<T> {

    @Schema(description = "현재 페이지의 항목 목록")
    private List<T> items;

    @Schema(description = "현재 페이지 번호. 0부터 시작한다", example = "0")
    private int page;

    @Schema(description = "한 페이지의 항목 수", example = "20")
    private int size;

    @Schema(description = "전체 항목 수", example = "42")
    private long totalElements;

    @Schema(description = "전체 페이지 수", example = "3")
    private int totalPages;

    /** 한 페이지 분량의 조회 결과와 전체 항목 수로 응답을 생성한다. */
    public static <T> PageResponse<T> of(List<T> items, PageQuery<?> page, long totalElements) {
        int size = page.getSize();
        int totalPages = (int) ((totalElements + size - 1) / size);
        return new PageResponse<>(items, page.getPage(), size, totalElements, totalPages);
    }

}
