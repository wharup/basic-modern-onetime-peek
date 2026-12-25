package com.example.lms.classes.common;

import com.example.lms.common.error.ErrorCode;

/** 수강 오류 코드. */
public enum EnrollmentErrorCode implements ErrorCode {

    /** 모집 중이 아니거나 신청 기간이 아닌 차수에 수강을 신청하려 함. details: classId */
    ENROLLMENT_APPLY_PERIOD_CLOSED,

    /** 활성 신청(신청, 대기, 수강 중)이 있는 차수에 다시 신청하려 함. details: classId */
    ENROLLMENT_ALREADY_APPLIED,

    /** 수강 중(ENROLLED)이 아닌 수강 건으로 학습하려 함. details: enrollmentId */
    ENROLLMENT_NOT_ENROLLED
}
