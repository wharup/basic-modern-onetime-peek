package com.example.lms.classes.common;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.example.lms.classes.repository.dto.ClassStaffRole;
import com.example.lms.common.error.ApiException;
import com.example.lms.common.error.CommonErrorCode;

/**
 * 차수 영역의 Service가 던지는 예외를 생성한다. 차수에는 전용 오류 코드가 없어 공통 오류 코드만 쓴다. 차시와 수강의 예외는
 * {@link LessonExceptions}와 {@link EnrollmentExceptions}가 생성한다. 던지는 일은 Service의 본문이 한다.
 */
public final class ClassExceptions {

    private ClassExceptions() {
    }

    /** 차수가 없을 때와 범위 밖일 때 동일하게 사용한다. 응답으로 차수의 존재 여부가 드러나지 않게 한다. */
    public static ApiException notFound(UUID classId) {
        return ApiException.notFound("classId", classId);
    }

    /**
     * 지금의 상태에서는 할 수 없는 요청이다. 오픈, 마감, 수정할 수 없는 상태일 때와 차수의 상태 때문에 차시를 변경할 수 없을 때, 차수를
     * 조회한 뒤 다른 요청이 상태나 점유 인원을 변경했을 때 사용한다.
     */
    public static ApiException invalidState(UUID classId) {
        return new ApiException(CommonErrorCode.COMMON_INVALID_STATE).detail("classId", classId);
    }

    /** 사용 중단된 과정으로는 차수를 개설할 수 없다. */
    public static ApiException courseDeprecated(UUID courseId) {
        return new ApiException(CommonErrorCode.COMMON_INVALID_STATE).detail("courseId", courseId);
    }

    /** 차수 개설 권한은 있지만 전체 범위가 아니다. 아직 대상이 없어 404를 쓸 수 없다. */
    public static ApiException createForbidden() {
        return ApiException.forbidden();
    }

    /** 신청 종료 일시가 학습 종료일의 마지막 시각 이후이다. */
    public static ApiException applyEndAfterEndDate(LocalDate endDate) {
        return ApiException.validation("endDate", endDate, CommonErrorCode.COMMON_ORDERED,
                Map.of("first", "applyEndAt", "second", "endDate"));
    }

    /** 모집 중인 차수에서 수정할 수 없는 필드를 변경했다. */
    public static ApiException notEditable(String field, Object value) {
        return ApiException.validation(field, value, CommonErrorCode.COMMON_NOT_ALLOWED_VALUE);
    }

    /** 모집 중인 차수의 신청 종료 일시는 연장만 할 수 있다. */
    public static ApiException applyEndShortened(Instant applyEndAt, Instant current) {
        return ApiException.validation("applyEndAt", applyEndAt, CommonErrorCode.COMMON_MIN, Map.of("value", current));
    }

    /** 모집 중인 차수의 학습 종료일은 연장만 할 수 있다. */
    public static ApiException endDateShortened(LocalDate endDate, LocalDate current) {
        return ApiException.validation("endDate", endDate, CommonErrorCode.COMMON_MIN, Map.of("value", current));
    }

    /** 정원이 점유 인원보다 적다. */
    public static ApiException capacityBelowEnrolled(int capacity, int enrolledCount) {
        return ApiException.validation("capacity", capacity, CommonErrorCode.COMMON_MIN,
                Map.of("value", enrolledCount));
    }

    /** 같은 자리의 담당자 목록 안에서 같은 사용자가 중복되었다. */
    public static ApiException duplicateAssignees(ClassStaffRole staffRole, List<UUID> userIds) {
        return ApiException.validation(assigneeField(staffRole), userIds, CommonErrorCode.COMMON_DUPLICATE_VALUE);
    }

    /** 담당자 목록에 없는 사용자, 비활성 사용자, 그 자리에 필요한 역할이 없는 사용자가 있다. */
    public static ApiException invalidAssignees(ClassStaffRole staffRole, List<UUID> userIds) {
        return ApiException.validation(assigneeField(staffRole), userIds, CommonErrorCode.COMMON_INVALID_REFERENCE);
    }

    private static String assigneeField(ClassStaffRole staffRole) {
        return staffRole == ClassStaffRole.OPERATOR ? "operatorIds" : "instructorIds";
    }
}
