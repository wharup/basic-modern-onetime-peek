package com.example.lms.course.repository.dto;

/** 시험 문항의 유형. 과정, 개발 커리큘럼, 차수의 시험 문항이 함께 쓴다. */
public enum QuestionType {
    /** 객관식 */
    MULTIPLE,
    /** 단답형 */
    SHORT,
    /** 서술형 */
    ESSAY
}
