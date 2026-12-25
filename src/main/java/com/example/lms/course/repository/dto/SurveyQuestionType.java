package com.example.lms.course.repository.dto;

/** 설문 문항의 유형. 과정, 개발 커리큘럼, 차수의 설문 문항이 함께 쓴다. */
public enum SurveyQuestionType {
    /** 평점 */
    RATING,
    /** 선택형 */
    CHOICE,
    /** 서술형 */
    TEXT
}
