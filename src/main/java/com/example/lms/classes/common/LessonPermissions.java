package com.example.lms.classes.common;

/** 차시 영역의 권한 코드. {@code @RequirePermission}에는 문자열 대신 이 상수를 쓴다. */
public final class LessonPermissions {

    public static final String READ = "lesson:read";

    public static final String CREATE = "lesson:create";

    public static final String UPDATE = "lesson:update";

    public static final String DELETE = "lesson:delete";

    public static final String IMPORT = "lesson:import";

    private LessonPermissions() {
    }
}
