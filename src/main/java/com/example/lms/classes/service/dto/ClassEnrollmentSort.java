package com.example.lms.classes.service.dto;

import java.util.List;

import com.example.lms.common.paging.SortOption;

import lombok.Getter;

/** 차수의 수강 목록이 허용하는 정렬. 정렬을 지정하지 않으면 먼저 신청한 순서이다. */
@Getter
public enum ClassEnrollmentSort implements SortOption {

    APPLIED_AT_ASC(true, "appliedAt,asc"),
    APPLIED_AT_DESC(false, "appliedAt,desc"),
    WAITING_NO_DESC(false, "waitingNo,desc"),
    WAITING_NO_ASC(false, "waitingNo,asc"),
    NAME_DESC(false, "name,desc"),
    NAME_ASC(false, "name,asc"),
    PROGRESS_RATE_DESC(false, "progressRate,desc"),
    PROGRESS_RATE_ASC(false, "progressRate,asc");

    private final boolean defaultSort;
    private final List<String> orders;

    ClassEnrollmentSort(boolean defaultSort, String... orders) {
        this.defaultSort = defaultSort;
        this.orders = List.of(orders);
    }
}
