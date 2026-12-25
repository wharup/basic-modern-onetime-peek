package com.example.lms.identity.common;

/** 역할 영역의 권한 코드. {@code @RequirePermission}에는 문자열 대신 이 상수를 쓴다. */
public final class RolePermissions {

    public static final String READ = "role:read";

    public static final String CREATE = "role:create";

    public static final String UPDATE = "role:update";

    public static final String DELETE = "role:delete";

    private RolePermissions() {
    }
}
