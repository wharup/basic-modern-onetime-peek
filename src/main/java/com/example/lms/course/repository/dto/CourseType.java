package com.example.lms.course.repository.dto;

/** 과정의 종류. 과정, 개발과정, 차수가 함께 쓴다. */
public enum CourseType {
    /** 일반 과정 */
    GENERAL,
    /** 법정 의무 교육 */
    MANDATORY,
    /** 자격 과정 */
    CERTIFICATION
}
