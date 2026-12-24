package com.example.lms.security;

import com.example.lms.common.error.ApiException;

/**
 * 권한 확인. 이 기능을 사용할 수 있는가를 확인한다. 보유한 모든 역할의 권한을 합친 집합에 필요한 권한이 있는지
 * 확인하며 역할은 따지지 않는다. 권한이 없으면 403이다. 이 대상을 다룰 수 있는가(데이터 접근)는 그 대상을 가진 모듈의
 * {@code {Entity}AccessChecker}가 판단한다. 현재 사용자가 누구인지는 {@link UserContextUtil}가 제공한다. 빈이 아니며
 * static 메서드로 쓴다.
 */
public final class PermissionChecker {

    private PermissionChecker() {
    }

    public static boolean hasPermission(String permission) {
        return UserContextUtil.getCurrentUser().has(permission);
    }

    /** 권한이 없으면 403이다. */
    public static void requirePermission(String permission) {
        if (!hasPermission(permission)) {
            throw ApiException.forbidden(permission);
        }
    }
}
