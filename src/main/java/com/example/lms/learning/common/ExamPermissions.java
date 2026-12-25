package com.example.lms.learning.common;

/** 시험 영역의 권한 코드. 시험 문항의 등록, 수정, 삭제도 시험 수정 권한이다. {@code @RequirePermission}에는 문자열 대신 이 상수를 쓴다. */
public final class ExamPermissions {

    public static final String READ = "exam:read";

    public static final String CREATE = "exam:create";

    public static final String UPDATE = "exam:update";

    public static final String DELETE = "exam:delete";

    private ExamPermissions() {
    }
}
