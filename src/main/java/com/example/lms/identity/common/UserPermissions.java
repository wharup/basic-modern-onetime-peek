package com.example.lms.identity.common;

/** 사용자 영역의 권한 코드. {@code @RequirePermission}에는 문자열 대신 이 상수를 쓴다. */
public final class UserPermissions {

    public static final String READ = "user:read";

    public static final String CREATE = "user:create";

    public static final String UPDATE = "user:update";

    public static final String EXPORT = "user:export";

    public static final String IMPORT = "user:import";

    private UserPermissions() {
    }
}
