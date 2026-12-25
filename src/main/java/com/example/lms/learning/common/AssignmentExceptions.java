package com.example.lms.learning.common;

import java.time.Instant;
import java.util.UUID;

import com.example.lms.common.error.ApiException;
import com.example.lms.common.error.CommonErrorCode;

/**
 * 과제 영역의 Service가 던지는 예외를 생성한다. 한 곳에서만 사용하는 예외도 여기서 생성해, Service는 오류 코드와 추가 정보의 이름을
 * 몰라도 되게 한다. 던지는 일은 Service의 본문이 한다.
 */
public final class AssignmentExceptions {

    private AssignmentExceptions() {
    }

    /** 과제가 없을 때와 범위 밖일 때, 수강 건의 차수에 속하지 않을 때 동일하게 사용한다. 응답으로 과제의 존재 여부가 드러나지 않게 한다. */
    public static ApiException notFound(UUID assignmentId) {
        return ApiException.notFound("assignmentId", assignmentId);
    }

    /** 제출물이 있는 과제는 만점을 변경하거나 마감 일시를 앞당기거나 삭제할 수 없다. */
    public static ApiException invalidState(UUID assignmentId) {
        return new ApiException(CommonErrorCode.COMMON_INVALID_STATE).detail("assignmentId", assignmentId);
    }

    /** 등록하는 과제의 마감 일시는 현재 이후여야 한다. */
    public static ApiException dueAtNotFuture(Instant dueAt) {
        return ApiException.validation("dueAt", dueAt, CommonErrorCode.COMMON_NOT_ALLOWED_VALUE);
    }

    /** 마감 일시가 지난 과제는 제출하거나 재제출할 수 없다. */
    public static ApiException dueDatePassed(UUID assignmentId) {
        return new ApiException(AssignmentErrorCode.ASSIGNMENT_DUE_DATE_PASSED).detail("assignmentId", assignmentId);
    }

    /** 같은 수강 건으로 이미 제출한 과제이다. 이후의 변경은 재제출로 한다. */
    public static ApiException alreadySubmitted(UUID assignmentId) {
        return new ApiException(AssignmentErrorCode.ASSIGNMENT_ALREADY_SUBMITTED)
                .detail("assignmentId", assignmentId);
    }
}
