package com.example.lms.learning.repository.dto;

/** 과제 제출물의 상태. */
public enum SubmissionStatus {
    /** 제출. 채점을 기다린다 */
    SUBMITTED,
    /** 채점 완료 */
    GRADED,
    /** 반려. 수료 조건에서 제출한 것으로 계산하지 않는다 */
    REJECTED
}
