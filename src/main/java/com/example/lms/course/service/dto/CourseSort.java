package com.example.lms.course.service.dto;

import java.util.List;

import com.example.lms.common.paging.SortOption;

import lombok.Getter;

/** 과정 목록이 허용하는 정렬. 정렬을 지정하지 않으면 등록 일시의 최신순이다. */
@Getter
public enum CourseSort implements SortOption {

    PUBLISHED_AT_DESC(true, "publishedAt,desc"),
    PUBLISHED_AT_ASC(false, "publishedAt,asc"),
    TITLE_DESC(false, "title,desc"),
    TITLE_ASC(false, "title,asc"),
    VERSION_NO_DESC(false, "versionNo,desc"),
    VERSION_NO_ASC(false, "versionNo,asc");

    private final boolean defaultSort;
    private final List<String> orders;

    CourseSort(boolean defaultSort, String... orders) {
        this.defaultSort = defaultSort;
        this.orders = List.of(orders);
    }
}
