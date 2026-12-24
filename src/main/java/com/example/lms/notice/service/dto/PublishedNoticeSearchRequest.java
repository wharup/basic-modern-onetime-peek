package com.example.lms.notice.service.dto;

import java.util.List;
import java.util.UUID;

import com.example.lms.common.validation.SortOptions;

import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/** 게시된 공지 목록의 검색 조건(쿼리 파라미터). */
@Getter
@Setter
public class PublishedNoticeSearchRequest {

    @Parameter(description = "조회할 차수의 ID. 지정하지 않으면 전체 공지와, 수강 중이거나 수료한 모든 차수의 공지, 운영자나 강사로 담당하는 모든 차수의 공지를 조회한다")
    private UUID classId;

    @Parameter(description = "제목 검색어(1~50자). 제목에 검색어가 포함된 공지를 조회하며 대소문자는 구분하지 않는다", example = "점검")
    @Size(max = 50)
    private String keyword;

    @Parameter(description = "페이지 번호. 0부터 시작한다", schema = @Schema(type = "integer", defaultValue = "0"))
    @Min(0)
    private int page = 0;

    @Parameter(description = "한 페이지의 항목 수", schema = @Schema(type = "integer", defaultValue = "20"))
    @Min(1)
    @Max(100)
    private int size = 20;

    @SortOptions(PublishedNoticeSort.class)
    private List<String> sort;
}
