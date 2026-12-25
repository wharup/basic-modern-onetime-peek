package com.example.lms.identity.common;

/** 사용자 역할 영역의 권한 코드. {@code @RequirePermission}에는 문자열 대신 이 상수를 쓴다. */
public final class UserRolePermissions {

    public static final String READ = "user_role:read";

    public static final String UPDATE = "user_role:update";

    public static final String DELETE = "user_role:delete";

    public static final String EXPORT = "user_role:export";

    private UserRolePermissions() {
    }
}
