package com.example.lms.classes.common;

/** 수강 영역의 권한 코드. {@code @RequirePermission}에는 문자열 대신 이 상수를 쓴다. */
public final class EnrollmentPermissions {

    public static final String READ = "enrollment:read";

    /** 수강 신청 */
    public static final String CREATE = "enrollment:create";

    /** 본인의 신청, 대기 취소 */
    public static final String DELETE = "enrollment:delete";

    public static final String EXPORT = "enrollment:export";

    public static final String APPROVE = "enrollment:approve";

    public static final String REJECT = "enrollment:reject";

    /** 운영자의 강제 취소 */
    public static final String CANCEL = "enrollment:cancel";

    private EnrollmentPermissions() {
    }
}
