package com.example.lms.development.service.dto;

import java.util.List;

import com.example.lms.common.paging.SortOption;

import lombok.Getter;

/** 개발 프로젝트 목록이 허용하는 정렬. 정렬을 지정하지 않으면 생성 일시의 최신순이다. */
@Getter
public enum CourseDevProjectSort implements SortOption {

    CREATED_AT_DESC(true, "createdAt,desc"),
    CREATED_AT_ASC(false, "createdAt,asc"),
    UPDATED_AT_DESC(false, "updatedAt,desc"),
    UPDATED_AT_ASC(false, "updatedAt,asc"),
    TITLE_DESC(false, "title,desc"),
    TITLE_ASC(false, "title,asc");

    private final boolean defaultSort;
    private final List<String> orders;

    CourseDevProjectSort(boolean defaultSort, String... orders) {
        this.defaultSort = defaultSort;
        this.orders = List.of(orders);
    }
}
