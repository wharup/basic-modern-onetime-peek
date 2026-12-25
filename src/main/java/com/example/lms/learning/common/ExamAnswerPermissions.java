package com.example.lms.learning.common;

/** 시험 답안 영역의 권한 코드. {@code @RequirePermission}에는 문자열 대신 이 상수를 쓴다. */
public final class ExamAnswerPermissions {

    public static final String READ = "exam_answer:read";

    public static final String EXPORT = "exam_answer:export";

    /** 서술형 채점 */
    public static final String GRADE = "exam_answer:grade";

    private ExamAnswerPermissions() {
    }
}
