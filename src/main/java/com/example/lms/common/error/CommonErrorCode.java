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
    COMMON_SYSTEM_ACCOUNT_PROTECTED,
    COMMON_LAST_ADMIN_REQUIRED,

    COMMON_UNAUTHENTICATED,
    COMMON_FORBIDDEN,
    COMMON_NOT_FOUND,
    COMMON_METHOD_NOT_ALLOWED,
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
    COMMON_SORT_NOT_ALLOWED,
    COMMON_EMAIL,
    COMMON_PATTERN,
    COMMON_NOT_EMPTY,
    COMMON_POSITIVE,
    COMMON_DECIMAL_MIN,
    COMMON_DECIMAL_MAX,

    // 본문에서 확인하는 검증 실패 사유. {Entity}Exceptions가 ApiException.validation으로 생성한다
    /** 이미 사용 중인 값이거나 목록 안에서 중복된 값 */
    COMMON_DUPLICATE_VALUE,
    /** 없거나 지정할 수 없는 대상의 ID */
    COMMON_INVALID_REFERENCE,
    /** 허용하지 않는 값(형식, 선택지 밖의 값) */
    COMMON_NOT_ALLOWED_VALUE,
    /** 상한 초과(건수, 크기, 점수) */
    COMMON_LIMIT_EXCEEDED
}
