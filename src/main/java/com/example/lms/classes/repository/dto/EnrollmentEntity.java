package com.example.lms.classes.repository.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import com.example.lms.common.util.UuidV7;

import lombok.Getter;
import lombok.Setter;

/** 수강 등록 (enrollment) */
@Getter
@Setter
public class EnrollmentEntity {

    /** 식별자 */
    private UUID id = UuidV7.next();

    /** 수강생 */
    private UUID userId;

    /** 차수 */
    private UUID classId;

    /** APPLIED, WAITING, ENROLLED, COMPLETED, EXPIRED, CANCELED */
    private EnrollmentStatus status = EnrollmentStatus.APPLIED;

    /** 대기 순번(1 이상). 대기 중이 아니면 null */
    private Integer waitingNo;

    /** LEARNER, MANAGER. 반려는 null이다 */
    private CanceledBy canceledBy;

    /** 반려 사유 */
    private String rejectReason;

    /** 강제 취소 사유 */
    private String cancelReason;

    /** 진도율(0~100). 차시가 완료될 때 갱신한다 */
    private BigDecimal progressRate = new BigDecimal("0.00");

    /** 수료 여부 */
    private boolean completed;

    /** 신청 일시 */
    private Instant appliedAt = Instant.now();

    /** 승인 일시 */
    private Instant approvedAt;

    /** 승인자 */
    private UUID approvedBy;

    /** 취소 일시 */
    private Instant canceledAt;

    /** 수료 일시 */
    private Instant completedAt;

    /** 수정 일시 */
    private Instant updatedAt = Instant.now();

    // 상태를 묻는 메서드이다.

    public boolean isApplied() {
        return getStatus() == EnrollmentStatus.APPLIED;
    }

    public boolean isWaiting() {
        return getStatus() == EnrollmentStatus.WAITING;
    }

    public boolean isEnrolled() {
        return getStatus() == EnrollmentStatus.ENROLLED;
    }
}
