package com.example.lms.survey.common;

import com.example.lms.common.error.ErrorCode;

/** 설문 오류 코드. */
public enum SurveyErrorCode implements ErrorCode {

    /** 응답 기간이 아닌 설문에 응답하려 함. details: surveyId */
    SURVEY_NOT_OPEN,

    /** 이미 응답한 수강 건으로 다시 응답하려 함. details: surveyId */
    SURVEY_ALREADY_SUBMITTED
}
