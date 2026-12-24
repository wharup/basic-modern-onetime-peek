package com.example.lms.common.error;

/** 시스템과 업무 공통 오류 코드. */
public enum CommonErrorCode implements ErrorCode {

    // 업무 공통
    COMMON_VALIDATION_FAILED,
    COMMON_INVALID_STATE,
    COMMON_DUPLICATE_CODE,

    // 시스템 공통
    COMMON_ROLE_IN_USE,
    COMMON_SYSTEM_ROLE_PROTECTED,
    COMMON_LAST_ADMIN_REQUIRED,

    COMMON_UNAUTHENTICATED,
    COMMON_FORBIDDEN,
    COMMON_NOT_FOUND,
    COMMON_INTERNAL_ERROR,

    // 필드 검증 실패 사유(errors[].code). 애너테이션 검증은 제약 이름에서 코드를 정한다(@NotBlank는 COMMON_NOT_BLANK)
    COMMON_REQUIRED,
    COMMON_TYPE_MISMATCH,
    COMMON_BODY_UNREADABLE,
    COMMON_CONSTRAINT_VIOLATION,
    COMMON_NOT_NULL,
    COMMON_NOT_BLANK,
    COMMON_SIZE,
    COMMON_MIN,
    COMMON_MAX,
    COMMON_ORDERED,
    COMMON_SORT_NOT_ALLOWED
}
