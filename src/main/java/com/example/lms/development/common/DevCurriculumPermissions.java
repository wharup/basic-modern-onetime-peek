package com.example.lms.development.common;

/** 개발 커리큘럼 영역의 권한 코드. {@code @RequirePermission}에는 문자열 대신 이 상수를 쓴다. */
public final class DevCurriculumPermissions {

    public static final String READ = "dev_curriculum:read";

    public static final String CREATE = "dev_curriculum:create";

    public static final String UPDATE = "dev_curriculum:update";

    public static final String DELETE = "dev_curriculum:delete";

    public static final String EXPORT = "dev_curriculum:export";

    public static final String IMPORT = "dev_curriculum:import";


    private DevCurriculumPermissions() {
    }
}
