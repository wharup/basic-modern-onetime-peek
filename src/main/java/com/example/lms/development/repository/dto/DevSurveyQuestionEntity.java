package com.example.lms.development.repository.dto;

import java.time.Instant;
import java.util.UUID;

import com.example.lms.common.util.UuidV7;
import com.example.lms.course.repository.dto.SurveyQuestionType;

import lombok.Getter;
import lombok.Setter;

/** 개발 설문 문항 (dev_survey_question). 설문을 수정하면 문항 전체를 교체하므로 문항만 따로 수정하지 않는다 */
@Getter
@Setter
public class DevSurveyQuestionEntity {

    /** 식별자 */
    private UUID id = UuidV7.next();

    /** 개발 설문 */
    private UUID devSurveyId;

    /** RATING, CHOICE, TEXT */
    private SurveyQuestionType type;

    /** 문항 */
    private String question;

    /** 선택지의 JSON 배열. CHOICE가 아니면 null */
    private String choicesJson;

    /** 정렬 순서. 설문 안에서 중복될 수 없다 */
    private int sortOrder;

    /** 생성 일시 */
    private Instant createdAt = Instant.now();
}
