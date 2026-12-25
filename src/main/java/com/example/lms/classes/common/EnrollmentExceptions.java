package com.example.lms.classes.common;

import java.util.UUID;

import com.example.lms.common.error.ApiException;
import com.example.lms.common.error.CommonErrorCode;

/**
 * 수강 영역의 Service가 던지는 예외를 생성한다. 과제, 시험, 설문의 Service도 수강 중이 아닌 수강 건의 오류({@link #notEnrolled})를
 * 여기서 생성한다. 던지는 일은 Service의 본문이 한다.
 */
public final class EnrollmentExceptions {

    private EnrollmentExceptions() {
    }

    /** 수강 건이 없을 때와 범위 밖일 때 동일하게 사용한다. 응답으로 수강 건의 존재 여부가 드러나지 않게 한다. */
    public static ApiException notFound(UUID enrollmentId) {
        return ApiException.notFound("enrollmentId", enrollmentId);
    }

    /** 지금의 상태에서는 할 수 없는 변경이다. 수강 건을 조회한 뒤 다른 요청이 상태를 변경했을 때도 사용한다. */
    public static ApiException invalidState(UUID enrollmentId) {
        return new ApiException(CommonErrorCode.COMMON_INVALID_STATE).detail("enrollmentId", enrollmentId);
    }

    /** 모집 중이 아니거나 신청 기간이 아닌 차수에는 신청할 수 없다. */
    public static ApiException applyPeriodClosed(UUID classId) {
        return new ApiException(EnrollmentErrorCode.ENROLLMENT_APPLY_PERIOD_CLOSED).detail("classId", classId);
    }

    /** 활성 신청(신청, 대기, 수강 중)이 있는 차수에는 다시 신청할 수 없다. */
    public static ApiException alreadyApplied(UUID classId) {
        return new ApiException(EnrollmentErrorCode.ENROLLMENT_ALREADY_APPLIED).detail("classId", classId);
    }

    /** 수강 중(ENROLLED)이 아닌 수강 건으로는 학습할 수 없다. */
    public static ApiException notEnrolled(UUID enrollmentId) {
        return new ApiException(EnrollmentErrorCode.ENROLLMENT_NOT_ENROLLED).detail("enrollmentId", enrollmentId);
    }
}
