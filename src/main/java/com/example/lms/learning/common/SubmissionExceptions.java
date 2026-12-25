package com.example.lms.learning.common;

import java.util.Map;
import java.util.UUID;

import com.example.lms.common.error.ApiException;
import com.example.lms.common.error.CommonErrorCode;
import com.example.lms.learning.repository.dto.SubmissionStatus;

/**
 * 과제 제출 영역의 Service가 던지는 예외를 생성한다. 마감과 중복 제출의 예외는 {@link AssignmentExceptions}가 생성한다. 던지는 일은
 * Service의 본문이 한다.
 */
public final class SubmissionExceptions {

    private SubmissionExceptions() {
    }

    /** 제출물이 없을 때와 범위 밖일 때, 경로의 과제에 속하지 않을 때 동일하게 사용한다. 응답으로 제출물의 존재 여부가 드러나지 않게 한다. */
    public static ApiException notFound(UUID submissionId) {
        return ApiException.notFound("submissionId", submissionId);
    }

    /** 제출물을 조회한 뒤 다른 요청이 재제출하거나 채점했다. */
    public static ApiException invalidState(UUID submissionId) {
        return new ApiException(CommonErrorCode.COMMON_INVALID_STATE).detail("submissionId", submissionId);
    }

    /** 내용과 파일이 모두 누락되었다. 둘 가운데 하나 이상이 있어야 한다. */
    public static ApiException bodyRequired() {
        return ApiException.validation("content", null, CommonErrorCode.COMMON_REQUIRED);
    }

    /** 허용하지 않는 확장자의 파일이다. */
    public static ApiException fileNotAllowed(String fileName) {
        return ApiException.validation("file", fileName, CommonErrorCode.COMMON_NOT_ALLOWED_VALUE);
    }

    /** 파일의 크기가 상한을 초과했다. */
    public static ApiException fileTooLarge(String fileName) {
        return ApiException.validation("file", fileName, CommonErrorCode.COMMON_LIMIT_EXCEEDED);
    }

    /** 점수가 과제의 만점을 초과했다. */
    public static ApiException scoreExceeded(int score, int maxScore) {
        return ApiException.validation("score", score, CommonErrorCode.COMMON_MAX, Map.of("value", maxScore));
    }

    /** 채점의 결과로 지정할 수 없는 상태이다. 채점 완료와 반려만 지정할 수 있다. */
    public static ApiException gradeStatusNotAllowed(SubmissionStatus status) {
        return ApiException.validation("status", status, CommonErrorCode.COMMON_NOT_ALLOWED_VALUE);
    }
}
