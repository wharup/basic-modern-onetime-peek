package com.example.lms.survey.common;

/** 설문 영역의 권한 코드. {@code @RequirePermission}에는 문자열 대신 이 상수를 쓴다. */
public final class SurveyPermissions {

    public static final String READ = "survey:read";

    public static final String CREATE = "survey:create";

    public static final String UPDATE = "survey:update";

    public static final String DELETE = "survey:delete";

    private SurveyPermissions() {
    }
}
