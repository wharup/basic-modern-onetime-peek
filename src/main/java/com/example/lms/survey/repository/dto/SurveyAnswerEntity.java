package com.example.lms.survey.repository.dto;

import java.util.UUID;

import com.example.lms.common.util.UuidV7;

import lombok.Getter;
import lombok.Setter;

/** 설문 답변 (survey_answer). 한 응답자의 답변이 응답으로 묶이므로 집계에는 쓰지 않는다 */
@Getter
@Setter
public class SurveyAnswerEntity {

    /** 식별자 */
    private UUID id = UuidV7.next();

    /** 설문 응답 */
    private UUID responseId;

    /** 설문 문항 */
    private UUID questionId;

    /** 평점(1~5). RATING이 아니면 null */
    private Integer ratingValue;

    /** 선택한 값(CHOICE)이나 서술 답변(TEXT). RATING이면 null */
    private String textValue;
}
