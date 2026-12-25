package com.example.lms.classes.repository.dto;

/** 수강 건의 상태. */
public enum EnrollmentStatus {
    /** 신청. 정원을 차지하고 승인을 기다린다 */
    APPLIED,
    /** 대기. 정원이 차서 순번을 기다린다 */
    WAITING,
    /** 수강 중 */
    ENROLLED,
    /** 수료 */
    COMPLETED,
    /** 수료하지 못하고 학습 기간이 끝남 */
    EXPIRED,
    /** 본인 취소, 반려, 강제 취소 */
    CANCELED
}
