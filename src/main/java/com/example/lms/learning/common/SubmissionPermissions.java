package com.example.lms.learning.common;

/** 과제 제출 영역의 권한 코드. {@code @RequirePermission}에는 문자열 대신 이 상수를 쓴다. */
public final class SubmissionPermissions {

    public static final String READ = "submission:read";

    /** 제출 */
    public static final String CREATE = "submission:create";

    /** 재제출 */
    public static final String UPDATE = "submission:update";

    public static final String EXPORT = "submission:export";

    /** 채점과 반려 */
    public static final String GRADE = "submission:grade";

    private SubmissionPermissions() {
    }
}
