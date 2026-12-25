package com.example.lms.learning.common;

import com.example.lms.common.error.ErrorCode;

/** 과제 오류 코드. */
public enum AssignmentErrorCode implements ErrorCode {

    /** 마감 일시가 지난 과제를 제출하거나 재제출하려 함. details: assignmentId */
    ASSIGNMENT_DUE_DATE_PASSED,

    /** 이미 제출한 과제를 같은 수강 건으로 다시 제출하려 함. details: assignmentId */
    ASSIGNMENT_ALREADY_SUBMITTED
}
