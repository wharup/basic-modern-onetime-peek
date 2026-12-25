package com.example.lms.learning.common;

import java.util.List;
import java.util.UUID;

import com.example.lms.common.error.ApiException;
import com.example.lms.common.error.ApiException.FieldViolation;
import com.example.lms.common.error.CommonErrorCode;
import com.example.lms.learning.repository.dto.ExamEntity;

/**
 * 시험과 시험 문항의 예외를 생성한다. 응시의 예외는 {@link ExamAttemptExceptions}, 답안의 예외는 {@link ExamAnswerExceptions}가
 * 생성한다. 던지는 일은 Service의 본문이 한다.
 */
public final class ExamExceptions {

    private ExamExceptions() {
    }

    /** 시험이 없을 때와 범위 밖일 때 동일하게 사용한다. 응답으로 시험의 존재 여부가 드러나지 않게 한다. */
    public static ApiException notFound(UUID examId) {
        return ApiException.notFound("examId", examId);
    }

    /** 문항이 없을 때와 다른 시험의 문항일 때 동일하게 사용한다. */
    public static ApiException questionNotFound(UUID examQuestionId) {
        return ApiException.notFound("examQuestionId", examQuestionId);
    }

    /** 응시 기록이 있어 시험이나 문항을 변경하거나 삭제할 수 없다. */
    public static ApiException invalidState(UUID examId) {
        return new ApiException(CommonErrorCode.COMMON_INVALID_STATE).detail("examId", examId);
    }

    /** 응시 기간 밖에는 응시를 시작할 수 없다. */
    public static ApiException notOpen(ExamEntity exam) {
        return new ApiException(ExamErrorCode.EXAM_NOT_OPEN)
                .detail("examId", exam.getId())
                .detail("openAt", exam.getOpenAt())
                .detail("closeAt", exam.getCloseAt());
    }

    /** 최대 응시 횟수를 모두 사용한 시험에는 다시 응시할 수 없다. */
    public static ApiException attemptLimitExceeded(ExamEntity exam) {
        return new ApiException(ExamErrorCode.EXAM_ATTEMPT_LIMIT_EXCEEDED)
                .detail("examId", exam.getId())
                .detail("maxAttempts", exam.getMaxAttempts());
    }

    /** 문항의 선택지나 정답이 유형별 규칙에 어긋난다. */
    public static ApiException invalidQuestion(List<FieldViolation> violations) {
        return ApiException.validation(violations);
    }

    /** 같은 시험의 다른 문항이 이미 사용 중인 정렬 순서이다. */
    public static ApiException duplicateSortOrder(int sortOrder) {
        return ApiException.validation("sortOrder", sortOrder, CommonErrorCode.COMMON_DUPLICATE_VALUE);
    }
}
