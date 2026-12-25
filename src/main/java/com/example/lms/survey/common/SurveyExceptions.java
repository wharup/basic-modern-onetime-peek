package com.example.lms.survey.common;

import java.util.List;
import java.util.UUID;

import com.example.lms.common.error.ApiException;
import com.example.lms.common.error.ApiException.FieldViolation;
import com.example.lms.common.error.CommonErrorCode;

/**
 * 설문의 Service가 던지는 예외를 생성한다. 응답 제출의 예외는 {@link SurveyResponseExceptions}가, 차수를 찾을 수 없을 때의 예외는
 * 차수 모듈의 ClassExceptions가 생성한다. 던지는 일은 Service의 본문이 한다.
 */
public final class SurveyExceptions {

    private SurveyExceptions() {
    }

    /** 설문이 없을 때와 범위 밖일 때 동일하게 사용한다. 응답으로 설문의 존재 여부가 드러나지 않게 한다. */
    public static ApiException notFound(UUID surveyId) {
        return ApiException.notFound("surveyId", surveyId);
    }

    /** 응답이 있는 설문의 문항은 변경할 수 없고 설문도 삭제할 수 없다. 설문을 조회한 뒤 다른 요청이 설문을 변경했을 때도 사용한다. */
    public static ApiException invalidState(UUID surveyId) {
        return new ApiException(CommonErrorCode.COMMON_INVALID_STATE).detail("surveyId", surveyId);
    }

    /** 문항의 선택지가 유형에 맞지 않거나 설문 안에서 정렬 순서가 중복되었다. */
    public static ApiException invalidQuestions(List<FieldViolation> violations) {
        return ApiException.validation(violations);
    }
}
