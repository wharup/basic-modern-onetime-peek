package com.example.lms.classes.common;

/** 차수 영역의 권한 코드. {@code @RequirePermission}에는 문자열 대신 이 상수를 쓴다. */
public final class ClassPermissions {

    public static final String READ = "class:read";

    public static final String CREATE = "class:create";

    public static final String UPDATE = "class:update";

    public static final String EXPORT = "class:export";

    /** 담당자(운영자, 강사) 지정 */
    public static final String ASSIGN = "class:assign";

    public static final String OPEN = "class:open";

    public static final String CLOSE = "class:close";

    private ClassPermissions() {
    }
}
