package com.example.lms.identity.common;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.example.lms.common.error.ApiException;
import com.example.lms.common.error.ApiException.FieldViolation;
import com.example.lms.common.error.CommonErrorCode;

/**
 * 사용자와 사용자 역할 영역의 Service가 던지는 예외를 생성한다. Service는 오류 코드와 추가 정보의 이름을 몰라도 된다. 던지는 일은
 * Service의 본문이 한다.
 */
public final class UserExceptions {

    private UserExceptions() {
    }

    /** 사용자가 없을 때 사용한다. */
    public static ApiException notFound(UUID userId) {
        return ApiException.notFound("userId", userId);
    }

    /** 사용자에게 부여되지 않은 역할을 회수할 때 사용한다. 없는 역할일 때도 같다. */
    public static ApiException roleNotGranted(UUID roleId) {
        return ApiException.notFound("roleId", roleId);
    }

    /** 이미 사용 중인 이메일로는 계정을 생성할 수 없다. */
    public static ApiException duplicateEmail(String email) {
        return ApiException.validation("email", email, CommonErrorCode.COMMON_DUPLICATE_VALUE);
    }

    /** 부여할 역할의 목록 안에서 같은 ID가 중복되었다. */
    public static ApiException duplicateRoles(List<UUID> roleIds) {
        return ApiException.validation("roleIds", roleIds, CommonErrorCode.COMMON_DUPLICATE_VALUE);
    }

    /** 부여할 역할의 목록에 존재하지 않는 역할의 ID가 있다. */
    public static ApiException invalidRoles(List<UUID> roleIds) {
        return ApiException.validation("roleIds", roleIds, CommonErrorCode.COMMON_INVALID_REFERENCE);
    }

    /**
     * 역할 수정, 역할 교체와 회수, 계정 비활성화로 권한 관리 권한({@code role:update}, {@code user_role:update})을 가진 활성 사용자가
     * 남지 않게 될 때 사용한다. 역할의 Service도 사용한다.
     */
    public static ApiException lastAdminRequired() {
        return new ApiException(CommonErrorCode.COMMON_LAST_ADMIN_REQUIRED);
    }

    /** 시스템 계정({@code SystemAccount})의 이름, 상태, 역할을 변경하려 할 때 사용한다. */
    public static ApiException systemAccountProtected() {
        return new ApiException(CommonErrorCode.COMMON_SYSTEM_ACCOUNT_PROTECTED);
    }

    /**
     * 가져오기의 저장(commit)인데 오류 행이 있다. 위반의 필드는 {@code rows[행 번호].열 이름}이다.
     *
     * @param violationsByRow 행 번호(1부터) → 그 행의 위반
     */
    public static ApiException importFailed(Map<Integer, List<FieldViolation>> violationsByRow) {
        List<FieldViolation> violations = new ArrayList<>();
        violationsByRow.forEach((row, rowViolations) -> rowViolations.forEach(v -> violations.add(
                new FieldViolation("rows[" + row + "]." + v.field(), v.value(), v.reason(), v.params()))));
        return ApiException.validation(violations);
    }
}
