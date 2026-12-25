package com.example.lms.survey.common;

/** 설문 응답 영역의 권한 코드. {@code @RequirePermission}에는 문자열 대신 이 상수를 쓴다. */
public final class SurveyResponsePermissions {

    /** 응답 집계의 조회 */
    public static final String READ = "survey_response:read";

    /** 응답 제출 */
    public static final String CREATE = "survey_response:create";

    /** 응답 집계의 추출 */
    public static final String EXPORT = "survey_response:export";

    private SurveyResponsePermissions() {
    }
}
