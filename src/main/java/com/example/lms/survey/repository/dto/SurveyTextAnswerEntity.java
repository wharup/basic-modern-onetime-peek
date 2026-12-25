package com.example.lms.survey.repository.dto;

import java.util.UUID;

import lombok.Getter;
import lombok.Setter;

/** 서술 문항의 답변. 응답자를 알 수 있는 값은 없다. 저장에는 쓰지 않는다. */
@Getter
@Setter
public class SurveyTextAnswerEntity {

    private UUID questionId;

    private String textValue;
}
