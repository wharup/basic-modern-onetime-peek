package com.example.lms.notice.repository.dto;

import java.time.Instant;
import java.util.UUID;

import com.example.lms.common.paging.PageQuery;
import com.example.lms.common.paging.SortOption;

import lombok.Getter;
import lombok.Setter;

/**
 * 사용자가 조회할 수 있는 현재 게시 중인 공지 목록의 조회 조건. 누가 언제 조회하는지와 필터, 페이지와 정렬을 함께 담는다.
 * 값이 null인 필터는 적용하지 않는다.
 */
@Getter
@Setter
public class PublishedNoticeQueryCriteria {

    /** 조회하는 사용자. 전체 공지와 이 사용자가 수강하거나 담당하는 차수의 공지만 조회되고, 읽음 여부도 이 사용자 기준이다. */
    private UUID userId;

    /** 조회 시각. 이 시각이 게시 기간에 해당하는 공지만 조회된다. */
    private Instant now;

    /** 차수로 좁힐 때만 준다. */
    private UUID classId;

    /** 제목 검색어. 비어 있으면 적용하지 않는다. */
    private String keyword;

    /** 페이지와 정렬. 목록 조회에 쓰고 건수 조회에는 쓰지 않는다. */
    private PageQuery<? extends SortOption> page;
}
