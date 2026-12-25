package com.example.lms.learning.common;

/** 시험 응시 영역의 권한 코드. {@code @RequirePermission}에는 문자열 대신 이 상수를 쓴다. */
public final class ExamAttemptPermissions {

    public static final String READ = "exam_attempt:read";

    /** 응시 시작 */
    public static final String CREATE = "exam_attempt:create";

    /** 답안 임시 저장 */
    public static final String UPDATE = "exam_attempt:update";

    public static final String EXPORT = "exam_attempt:export";

    public static final String SUBMIT = "exam_attempt:submit";

    private ExamAttemptPermissions() {
    }
}
