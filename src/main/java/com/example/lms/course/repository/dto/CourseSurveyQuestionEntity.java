package com.example.lms.course.repository.dto;

import java.util.UUID;

import com.example.lms.common.util.UuidV7;

import lombok.Getter;
import lombok.Setter;

/** 과정 설문 문항 (course_survey_question). 과정을 등록할 때 저장하고 이후 변경하지 않는다 */
@Getter
@Setter
public class CourseSurveyQuestionEntity {

    /** 식별자 */
    private UUID id = UuidV7.next();

    /** 과정 설문 */
    private UUID courseSurveyId;

    /** RATING, CHOICE, TEXT */
    private SurveyQuestionType type;

    /** 문항 */
    private String question;

    /** 선택지의 JSON 배열. CHOICE가 아니면 null */
    private String choicesJson;

    /** 정렬 순서 */
    private int sortOrder;
}
