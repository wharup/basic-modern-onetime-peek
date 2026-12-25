package com.example.lms.classes.repository.dto;

/** 현재 사용자가 그 차수에 신청할 수 있는지를 나타내는 조회용 값. 저장하지 않고 조회할 때 계산한다(ClassMapper.xml의 applyStatus). */
public enum ApplyStatus {
    /** 신청할 수 있고 정원에 여유가 있다 */
    OPEN,
    /** 신청할 수 있지만 정원이 차서 대기가 된다 */
    FULL,
    /** 모집 중이 아니거나 신청 기간이 아니다 */
    CLOSED,
    /** 이미 신청, 대기, 수강 중이다 */
    APPLIED
}
