package com.example.lms.classes.repository.dto;

/** 차수 담당자의 자리. 한 차수에 자리마다 여러 명을 지정할 수 있다. */
public enum ClassStaffRole {
    /** 운영자(`COURSE_OPERATOR` 역할 보유자) */
    OPERATOR,
    /** 강사(`COURSE_INSTRUCTOR` 역할 보유자) */
    INSTRUCTOR
}
