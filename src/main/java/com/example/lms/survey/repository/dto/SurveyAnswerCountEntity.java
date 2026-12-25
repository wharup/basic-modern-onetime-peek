package com.example.lms.survey.repository.dto;

import java.util.UUID;

import lombok.Getter;
import lombok.Setter;

/** 평점 문항과 선택 문항의 값별 건수. 응답자를 알 수 있는 값은 없다. 저장에는 쓰지 않는다. */
@Getter
@Setter
public class SurveyAnswerCountEntity {

    private UUID questionId;

    /** 평점. 선택 문항이면 null */
    private Integer ratingValue;

    /** 선택한 값. 평점 문항이면 null */
    private String textValue;

    private long answerCount;
}
