package com.example.lms.course.common;

import java.util.UUID;

import com.example.lms.common.error.ApiException;
import com.example.lms.common.error.CommonErrorCode;

/**
 * 과정 영역의 Service가 던지는 예외를 생성한다. 과정에는 전용 오류 코드가 없어 공통 오류 코드만 쓴다. 던지는 일은 Service의 본문이 한다.
 */
public final class CourseExceptions {

    private CourseExceptions() {
    }

    /** 과정이 없다. 개정 대상 과정을 찾을 수 없을 때도 사용한다. */
    public static ApiException notFound(UUID courseId) {
        return ApiException.notFound("courseId", courseId);
    }

    /**
     * 지금의 상태에서는 할 수 없는 요청이다. 사용 중단된 과정을 수정하거나 다시 사용 중단할 때, 개정 대상 과정이 사용 중단되었을 때,
     * 과정을 조회한 뒤 다른 요청이 상태를 변경했을 때 사용한다.
     */
    public static ApiException invalidState(UUID courseId) {
        return new ApiException(CommonErrorCode.COMMON_INVALID_STATE).detail("courseId", courseId);
    }

    /** 이미 과정을 등록한 개발 프로젝트로는 다시 등록할 수 없다. */
    public static ApiException alreadyPublished(UUID courseDevProjectId) {
        return new ApiException(CommonErrorCode.COMMON_INVALID_STATE).detail("courseDevProjectId", courseDevProjectId);
    }
}
