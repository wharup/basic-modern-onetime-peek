package com.example.lms.development.common;

import java.util.List;
import java.util.UUID;

import com.example.lms.common.error.ApiException;
import com.example.lms.common.error.ApiException.FieldViolation;
import com.example.lms.common.error.CommonErrorCode;

/**
 * 개발 프로젝트의 Service가 던지는 예외를 생성한다. 전용 오류 코드가 없어 공통 오류 코드만 쓴다. 던지는 일은 Service의 본문이 한다.
 */
public final class CourseDevProjectExceptions {

    private CourseDevProjectExceptions() {
    }

    /**
     * 프로젝트가 없다. 프로젝트가 있지만 접근 범위 밖일 때도 사용한다. 두 경우의 응답이 같아야 프로젝트의 존재 여부가 드러나지 않는다.
     */
    public static ApiException notFound(UUID courseDevProjectId) {
        return ApiException.notFound("courseDevProjectId", courseDevProjectId);
    }

    /**
     * 지금의 상태에서는 할 수 없는 요청이다. 검수 중이거나 승인된 프로젝트를 수정할 때, 검수 중이 아닌 프로젝트를 승인하거나 반려할 때,
     * 승인되지 않은 프로젝트로 과정을 등록할 때, 프로젝트를 조회한 뒤 다른 요청이 상태를 변경했을 때 사용한다.
     */
    public static ApiException invalidState(UUID courseDevProjectId) {
        return new ApiException(CommonErrorCode.COMMON_INVALID_STATE).detail("courseDevProjectId", courseDevProjectId);
    }

    /** 신규 개발의 과정 코드를 다른 과정이나 개발과정이 이미 사용 중이다. */
    public static ApiException duplicateCode() {
        return new ApiException(CommonErrorCode.COMMON_DUPLICATE_CODE);
    }

    /** 개정할 과정이 사용 중단되었다. */
    public static ApiException targetCourseDeprecated(UUID courseId) {
        return new ApiException(CommonErrorCode.COMMON_INVALID_STATE).detail("courseId", courseId);
    }

    /** 개정의 과정 코드는 개정할 과정의 코드와 같아야 한다. */
    public static ApiException courseCodeMismatch(String code) {
        return ApiException.validation("course.code", code, CommonErrorCode.COMMON_NOT_ALLOWED_VALUE);
    }

    /** 과정 개발자로 지정할 수 없는 사용자이다. 사용자가 없거나, 비활성이거나, 과정 개발자 역할이 없을 때 사용한다. */
    public static ApiException invalidCourseDeveloper(UUID userId) {
        return ApiException.validation("courseDeveloperId", userId, CommonErrorCode.COMMON_INVALID_REFERENCE);
    }

    /** 검수자로 지정할 수 없는 사용자이다. 사용자가 없거나, 비활성이거나, 과정 개발 관리자 역할이 없을 때 사용한다. */
    public static ApiException invalidReviewer(UUID userId) {
        return ApiException.validation("reviewerId", userId, CommonErrorCode.COMMON_INVALID_REFERENCE);
    }

    /** 개발 커리큘럼이 검수를 요청할 수 있을 만큼 완성되지 않았다. 부족한 항목을 모두 담는다. */
    public static ApiException incomplete(List<FieldViolation> violations) {
        return ApiException.validation(violations);
    }

    /** 과정 개발자는 자신이 담당하는 프로젝트를 승인할 수 없다. */
    public static ApiException selfApprovalForbidden(UUID courseDevProjectId) {
        return ApiException.forbidden().detail("courseDevProjectId", courseDevProjectId);
    }
}
