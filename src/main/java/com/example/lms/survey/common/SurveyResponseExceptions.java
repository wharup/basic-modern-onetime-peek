package com.example.lms.survey.common;

import java.util.List;
import java.util.UUID;

import com.example.lms.common.error.ApiException;
import com.example.lms.common.error.ApiException.FieldViolation;

/**
 * 설문 응답의 Service가 던지는 예외를 생성한다. 설문을 찾을 수 없을 때의 예외는 {@link SurveyExceptions}가, 수강 건의 예외는 차수
 * 모듈의 EnrollmentExceptions가 생성한다. 던지는 일은 Service의 본문이 한다.
 */
public final class SurveyResponseExceptions {

    private SurveyResponseExceptions() {
    }

    /** 응답 기간이 아닌 설문에는 응답할 수 없다. */
    public static ApiException notOpen(UUID surveyId) {
        return new ApiException(SurveyErrorCode.SURVEY_NOT_OPEN).detail("surveyId", surveyId);
    }

    /** 수강 건마다 한 번만 응답할 수 있다. */
    public static ApiException alreadySubmitted(UUID surveyId) {
        return new ApiException(SurveyErrorCode.SURVEY_ALREADY_SUBMITTED).detail("surveyId", surveyId);
    }

    /** 답변의 값이 문항의 유형에 맞지 않거나, 설문에 없는 문항에 답했거나, 답하지 않은 문항이 있다. */
    public static ApiException invalidAnswers(List<FieldViolation> violations) {
        return ApiException.validation(violations);
    }
}
