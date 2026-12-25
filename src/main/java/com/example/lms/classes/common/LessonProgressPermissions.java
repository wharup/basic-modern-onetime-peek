package com.example.lms.classes.common;

/** 차시 진도 영역의 권한 코드. {@code @RequirePermission}에는 문자열 대신 이 상수를 쓴다. */
public final class LessonProgressPermissions {

    public static final String READ = "progress:read";

    public static final String UPDATE = "progress:update";

    public static final String EXPORT = "progress:export";

    private LessonProgressPermissions() {
    }
}
