package com.example.lms.identity.common;

import java.util.List;
import java.util.UUID;

import com.example.lms.common.error.ApiException;
import com.example.lms.common.error.CommonErrorCode;

/**
 * 역할 영역의 Service가 던지는 예외를 생성한다. Service는 오류 코드와 추가 정보의 이름을 몰라도 된다. 던지는 일은 Service의 본문이
 * 한다.
 */
public final class RoleExceptions {

    private RoleExceptions() {
    }

    /** 역할이 없을 때 사용한다. */
    public static ApiException notFound(UUID roleId) {
        return ApiException.notFound("roleId", roleId);
    }

    /** 이미 사용 중인 코드로는 역할을 생성할 수 없다. */
    public static ApiException duplicateCode() {
        return new ApiException(CommonErrorCode.COMMON_DUPLICATE_CODE);
    }

    /** 부여할 권한의 목록 안에서 같은 ID가 중복되었다. */
    public static ApiException duplicatePermissions(List<UUID> permissionIds) {
        return ApiException.validation("permissionIds", permissionIds, CommonErrorCode.COMMON_DUPLICATE_VALUE);
    }

    /** 부여할 권한의 목록에 존재하지 않는 권한의 ID가 있다. */
    public static ApiException invalidPermissions(List<UUID> permissionIds) {
        return ApiException.validation("permissionIds", permissionIds, CommonErrorCode.COMMON_INVALID_REFERENCE);
    }

    /** 시스템 역할을 삭제하거나, 시스템 관리자 역할에서 시스템 관리 권한을 뺄 때 사용한다. */
    public static ApiException systemRoleProtected() {
        return new ApiException(CommonErrorCode.COMMON_SYSTEM_ROLE_PROTECTED);
    }

    /** 사용자에게 부여된 역할은 삭제할 수 없다. 먼저 회수해야 한다. */
    public static ApiException inUse() {
        return new ApiException(CommonErrorCode.COMMON_ROLE_IN_USE);
    }
}
