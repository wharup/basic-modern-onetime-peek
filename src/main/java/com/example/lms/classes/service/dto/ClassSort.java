package com.example.lms.classes.service.dto;

import java.util.List;

import com.example.lms.common.paging.SortOption;

import lombok.Getter;

/** 차수 목록이 허용하는 정렬. 정렬을 지정하지 않으면 생성 일시의 최신순이다. */
@Getter
public enum ClassSort implements SortOption {

    CREATED_AT_DESC(true, "createdAt,desc"),
    CREATED_AT_ASC(false, "createdAt,asc"),
    APPLY_END_AT_DESC(false, "applyEndAt,desc"),
    APPLY_END_AT_ASC(false, "applyEndAt,asc"),
    START_DATE_DESC(false, "startDate,desc"),
    START_DATE_ASC(false, "startDate,asc"),
    TITLE_DESC(false, "title,desc"),
    TITLE_ASC(false, "title,asc");

    private final boolean defaultSort;
    private final List<String> orders;

    ClassSort(boolean defaultSort, String... orders) {
        this.defaultSort = defaultSort;
        this.orders = List.of(orders);
    }
}
