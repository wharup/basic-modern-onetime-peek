package com.example.lms.learning.common;

import com.example.lms.common.error.ErrorCode;

/** 시험 오류 코드. */
public enum ExamErrorCode implements ErrorCode {

    /** 응시 기간이 아닌 시험에 응시하려 함. details: examId, openAt, closeAt */
    EXAM_NOT_OPEN,

    /** 최대 응시 횟수를 모두 사용한 시험에 응시하려 함. details: examId, maxAttempts */
    EXAM_ATTEMPT_LIMIT_EXCEEDED,

    /** 종료 시각이 지난 응시에 답안을 저장하려 함. details: examAttemptId, expiresAt */
    EXAM_ATTEMPT_EXPIRED
}
