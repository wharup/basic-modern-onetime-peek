package com.example.lms.learning.service.dto;

import java.util.List;

import com.example.lms.common.paging.SortOption;

import lombok.Getter;

/** 서술형 답안 목록이 허용하는 정렬. 정렬을 지정하지 않으면 먼저 저장한 답안부터이다. */
@Getter
public enum ExamAnswerSort implements SortOption {

    ANSWERED_AT_ASC(true, "answeredAt,asc"),
    ANSWERED_AT_DESC(false, "answeredAt,desc");

    private final boolean defaultSort;
    private final List<String> orders;

    ExamAnswerSort(boolean defaultSort, String... orders) {
        this.defaultSort = defaultSort;
        this.orders = List.of(orders);
    }
}
