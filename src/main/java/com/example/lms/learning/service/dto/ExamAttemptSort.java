package com.example.lms.learning.service.dto;

import java.util.List;

import com.example.lms.common.paging.SortOption;

import lombok.Getter;

/** 시험 응시 현황이 허용하는 정렬. 정렬을 지정하지 않으면 제출 일시의 최신순이며, 아직 제출하지 않은 응시가 먼저 조회된다. */
@Getter
public enum ExamAttemptSort implements SortOption {

    SUBMITTED_AT_DESC(true, "submittedAt,desc"),
    SUBMITTED_AT_ASC(false, "submittedAt,asc"),
    SCORE_DESC(false, "score,desc"),
    SCORE_ASC(false, "score,asc");

    private final boolean defaultSort;
    private final List<String> orders;

    ExamAttemptSort(boolean defaultSort, String... orders) {
        this.defaultSort = defaultSort;
        this.orders = List.of(orders);
    }
}
