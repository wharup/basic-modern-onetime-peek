package com.example.lms.identity.service.dto;

import java.util.List;

import com.example.lms.common.paging.SortOption;

import lombok.Getter;

/** 사용자 목록이 허용하는 정렬. 정렬을 지정하지 않으면 생성 일시의 최신순이다. */
@Getter
public enum UserSort implements SortOption {

    CREATED_AT_DESC(true, "createdAt,desc"),
    CREATED_AT_ASC(false, "createdAt,asc"),
    NAME_ASC(false, "name,asc"),
    NAME_DESC(false, "name,desc");

    private final boolean defaultSort;
    private final List<String> orders;

    UserSort(boolean defaultSort, String... orders) {
        this.defaultSort = defaultSort;
        this.orders = List.of(orders);
    }
}
