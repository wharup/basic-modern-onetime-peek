package com.example.lms.learning.common;

/** 과제 영역의 권한 코드. {@code @RequirePermission}에는 문자열 대신 이 상수를 쓴다. */
public final class AssignmentPermissions {

    public static final String READ = "assignment:read";

    public static final String CREATE = "assignment:create";

    public static final String UPDATE = "assignment:update";

    public static final String DELETE = "assignment:delete";

    private AssignmentPermissions() {
    }
}
