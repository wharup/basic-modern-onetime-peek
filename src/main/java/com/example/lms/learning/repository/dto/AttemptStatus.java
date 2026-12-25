package com.example.lms.learning.repository.dto;

/** 시험 응시의 상태. */
public enum AttemptStatus {
    /** 진행 중 */
    IN_PROGRESS,
    /** 제출됨. 서술형 채점을 기다린다 */
    SUBMITTED,
    /** 채점 완료. 점수와 합격 여부가 확정되었다 */
    GRADED
}
