package com.example.lms.classes.service.dto;

/** 차수를 오픈하거나 마감할 때의 경고. 요청은 처리되며 운영자가 확인할 것을 알 수 있게 응답에 포함한다. */
public enum ClassWarning {
    /** 강사가 한 명도 지정되지 않았다. 과제와 서술형 답안을 채점할 사람이 없다 */
    INSTRUCTOR_NOT_ASSIGNED,
    /** 처리하지 않은 신청이나 대기가 남아 있다 */
    PENDING_ENROLLMENTS_EXIST
}
