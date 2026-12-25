package com.example.lms.classes.repository.dto;

/** 차수의 상태. 준비, 모집, 마감의 순서로만 변경된다. */
public enum ClassStatus {
    /** 준비 상태. 담당자와 과정 총괄 관리자에게만 조회된다 */
    DRAFT,
    /** 모집 중 */
    OPEN,
    /** 마감. 신규 신청만 막고 수강 중인 학습은 학습 종료일까지 유지된다 */
    CLOSED
}
