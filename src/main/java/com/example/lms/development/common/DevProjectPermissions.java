package com.example.lms.development.common;

/** 개발 프로젝트 영역의 권한 코드. {@code @RequirePermission}에는 문자열 대신 이 상수를 쓴다. */
public final class DevProjectPermissions {

    public static final String READ = "dev_project:read";

    public static final String CREATE = "dev_project:create";

    public static final String UPDATE = "dev_project:update";

    public static final String DELETE = "dev_project:delete";

    public static final String SUBMIT = "dev_project:submit";

    public static final String APPROVE = "dev_project:approve";

    public static final String REJECT = "dev_project:reject";

    public static final String ASSIGN = "dev_project:assign";


    private DevProjectPermissions() {
    }
}
