package com.example.lms.learning.common;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.example.lms.common.error.ApiException;
import com.example.lms.common.error.ApiException.FieldViolation;
import com.example.lms.common.error.CommonErrorCode;

/** 시험 답안의 예외를 생성한다. 던지는 일은 Service의 본문이 한다. */
public final class ExamAnswerExceptions {

    private ExamAnswerExceptions() {
    }

    /** 답안이 없을 때와 범위 밖일 때 동일하게 사용한다. 응답으로 답안의 존재 여부가 드러나지 않게 한다. */
    public static ApiException notFound(UUID examAnswerId) {
        return ApiException.notFound("examAnswerId", examAnswerId);
    }

    /** 채점할 수 없는 답안이다. 서술형 문항의 답안이 아니거나 응시가 아직 제출되지 않았을 때 사용한다. */
    public static ApiException invalidState(UUID examAnswerId) {
        return new ApiException(CommonErrorCode.COMMON_INVALID_STATE).detail("examAnswerId", examAnswerId);
    }

    /** 답안의 형식이 문항의 유형에 맞지 않는다. */
    public static ApiException invalidAnswer(List<FieldViolation> violations) {
        return ApiException.validation(violations);
    }

    /** 부여한 점수가 문항의 배점을 초과했다. */
    public static ApiException scoreExceeded(int score, int points) {
        return ApiException.validation("score", score, CommonErrorCode.COMMON_MAX, Map.of("value", points));
    }
}
