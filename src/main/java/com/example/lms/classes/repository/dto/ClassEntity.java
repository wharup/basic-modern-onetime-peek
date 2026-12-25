package com.example.lms.classes.repository.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import com.example.lms.common.util.UuidV7;

import lombok.Getter;
import lombok.Setter;

/** 차수 (class) */
@Getter
@Setter
public class ClassEntity {

    /** 식별자 */
    private UUID id = UuidV7.next();

    /** 개설 근거 과정 */
    private UUID courseId;

    /** 개설 시점의 과정 버전 */
    private int courseVersion = 1;

    /** 차수명 */
    private String cohortName;

    /** 과정명 */
    private String title;

    /** 설명 */
    private String description;

    /** DRAFT, OPEN, CLOSED */
    private ClassStatus status = ClassStatus.DRAFT;

    /** 신청 시작 일시 */
    private Instant applyStartAt;

    /** 신청 종료 일시. 이 시각부터 신청할 수 없다 */
    private Instant applyEndAt;

    /** 정원(1 이상) */
    private int capacity;

    /** 정원 점유 인원. 신청, 취소, 승급이 차수 행을 잠그고 변경하며 차수의 수정은 저장하지 않는다 */
    private int enrolledCount;

    /** 수료 최소 진도율(0~100) */
    private BigDecimal minProgressRate = new BigDecimal("80.00");

    /** 학습 시작일 */
    private LocalDate startDate;

    /** 학습 종료일. 당일을 포함한다 */
    private LocalDate endDate;

    /** 개설자 */
    private UUID createdBy;

    /** 생성 일시 */
    private Instant createdAt = Instant.now();

    /** 수정 일시 */
    private Instant updatedAt = Instant.now();

    // 상태를 묻는 메서드이다.

    public boolean isDraft() {
        return getStatus() == ClassStatus.DRAFT;
    }

    public boolean isOpen() {
        return getStatus() == ClassStatus.OPEN;
    }

    public boolean isClosed() {
        return getStatus() == ClassStatus.CLOSED;
    }

    /** 모집 중이고 신청 기간 안인가. */
    public boolean isApplicableAt(Instant now) {
        return isOpen() && !now.isBefore(getApplyStartAt()) && now.isBefore(getApplyEndAt());
    }

    /** 정원에 빈자리가 있는가. */
    public boolean hasVacancy() {
        return getEnrolledCount() < getCapacity();
    }
}
