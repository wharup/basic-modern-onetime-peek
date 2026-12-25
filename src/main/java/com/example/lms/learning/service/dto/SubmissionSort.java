package com.example.lms.learning.service.dto;

import java.util.List;

import com.example.lms.common.paging.SortOption;

import lombok.Getter;

/** 과제 제출 목록이 허용하는 정렬. 정렬을 지정하지 않으면 최근에 제출한 순서이다. */
@Getter
public enum SubmissionSort implements SortOption {

    SUBMITTED_AT_DESC(true, "submittedAt,desc"),
    SUBMITTED_AT_ASC(false, "submittedAt,asc");

    private final boolean defaultSort;
    private final List<String> orders;

    SubmissionSort(boolean defaultSort, String... orders) {
        this.defaultSort = defaultSort;
        this.orders = List.of(orders);
    }
}
