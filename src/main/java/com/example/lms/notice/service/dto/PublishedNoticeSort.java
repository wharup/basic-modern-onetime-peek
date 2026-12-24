package com.example.lms.notice.service.dto;

import java.util.List;

import com.example.lms.common.paging.SortOption;

import lombok.Getter;

/** 게시된 공지 목록이 허용하는 정렬. 정렬을 지정하지 않으면 상단 고정 공지가 먼저 조회되고 나머지는 게시 시작 일시의 최신순이다. */
@Getter
public enum PublishedNoticeSort implements SortOption {

    PINNED_LATEST(true, "pinned,desc", "startAt,desc"),
    LATEST(false, "startAt,desc"),
    OLDEST(false, "startAt,asc");

    private final boolean defaultSort;
    private final List<String> orders;

    PublishedNoticeSort(boolean defaultSort, String... orders) {
        this.defaultSort = defaultSort;
        this.orders = List.of(orders);
    }
}
