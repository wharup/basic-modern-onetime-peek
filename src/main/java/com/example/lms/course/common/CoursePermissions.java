package com.example.lms.course.common;

/** 과정 영역의 권한 코드. {@code @RequirePermission}에는 문자열 대신 이 상수를 쓴다. */
public final class CoursePermissions {

    public static final String READ = "course:read";

    public static final String UPDATE = "course:update";

    public static final String EXPORT = "course:export";

    public static final String PUBLISH = "course:publish";

    public static final String DEPRECATE = "course:deprecate";

    private CoursePermissions() {
    }
}
