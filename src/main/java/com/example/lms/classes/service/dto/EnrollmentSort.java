package com.example.lms.classes.service.dto;

import java.util.List;

import com.example.lms.common.paging.SortOption;

import lombok.Getter;

/** 내 수강 목록이 허용하는 정렬. 정렬을 지정하지 않으면 신청 일시의 최신순이다. */
@Getter
public enum EnrollmentSort implements SortOption {

    APPLIED_AT_DESC(true, "appliedAt,desc"),
    APPLIED_AT_ASC(false, "appliedAt,asc"),
    APPROVED_AT_DESC(false, "approvedAt,desc"),
    APPROVED_AT_ASC(false, "approvedAt,asc"),
    END_DATE_DESC(false, "endDate,desc"),
    END_DATE_ASC(false, "endDate,asc");

    private final boolean defaultSort;
    private final List<String> orders;

    EnrollmentSort(boolean defaultSort, String... orders) {
        this.defaultSort = defaultSort;
        this.orders = List.of(orders);
    }
}
