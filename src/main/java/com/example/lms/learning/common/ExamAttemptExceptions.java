package com.example.lms.learning.common;

import java.util.UUID;

import com.example.lms.common.error.ApiException;
import com.example.lms.common.error.CommonErrorCode;
import com.example.lms.learning.repository.dto.ExamAttemptEntity;

/** 시험 응시의 예외를 생성한다. 던지는 일은 Service의 본문이 한다. */
public final class ExamAttemptExceptions {

    private ExamAttemptExceptions() {
    }

    /** 응시가 없을 때와 범위 밖일 때 동일하게 사용한다. 응답으로 응시의 존재 여부가 드러나지 않게 한다. */
    public static ApiException notFound(UUID examAttemptId) {
        return ApiException.notFound("examAttemptId", examAttemptId);
    }

    /**
     * 응시의 지금 상태에서는 할 수 없는 요청이다. 진행 중인 응시가 있는데 새로 시작할 때, 이미 제출한 응시에 답안을 저장하거나 다시 제출할
     * 때, 아직 제출하지 않은 응시의 결과를 조회할 때, 조회한 뒤 다른 요청이 상태를 변경했을 때 사용한다.
     */
    public static ApiException invalidState(UUID examAttemptId) {
        return new ApiException(CommonErrorCode.COMMON_INVALID_STATE).detail("examAttemptId", examAttemptId);
    }

    /** 종료 시각이 지난 응시에는 답안을 저장할 수 없다. */
    public static ApiException expired(ExamAttemptEntity attempt) {
        return new ApiException(ExamErrorCode.EXAM_ATTEMPT_EXPIRED)
                .detail("examAttemptId", attempt.getId())
                .detail("expiresAt", attempt.getExpiresAt());
    }
}
