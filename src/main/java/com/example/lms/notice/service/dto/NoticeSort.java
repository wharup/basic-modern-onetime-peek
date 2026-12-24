package com.example.lms.notice.service.dto;

import java.util.List;

import com.example.lms.common.paging.SortOption;

import lombok.Getter;

@Getter
public enum NoticeSort implements SortOption {

    CREATED_AT_DESC(true, "createdAt,desc");

    private final boolean defaultSort;
    private final List<String> orders;

    NoticeSort(boolean defaultSort, String... orders) {
        this.defaultSort = defaultSort;
        this.orders = List.of(orders);
    }
}
