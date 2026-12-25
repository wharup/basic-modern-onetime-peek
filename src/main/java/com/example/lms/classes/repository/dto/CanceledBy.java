package com.example.lms.classes.repository.dto;

/** 수강을 취소한 주체. 반려는 기록하지 않는다. */
public enum CanceledBy {
    /** 학습자 본인 */
    LEARNER,
    /** 운영자의 강제 취소 */
    MANAGER
}
