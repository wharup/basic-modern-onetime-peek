package com.example.lms.classes.service;

import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import com.example.lms.classes.repository.ClassMapper;
import com.example.lms.classes.repository.EnrollmentMapper;
import com.example.lms.classes.repository.dto.ClassEntity;
import com.example.lms.classes.repository.dto.EnrollmentEntity;
import com.example.lms.classes.repository.dto.EnrollmentStatus;

import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;

/**
 * 다른 모듈이 수강에 대해 묻는 판단에 답한다. 권한을 확인하지 않으며 누구에 대해 묻는지는 묻는 쪽이 넘긴다.
 */
@Component
@Validated
@RequiredArgsConstructor
public class EnrollmentChecker {

    private final EnrollmentMapper enrollmentMapper;
    private final ClassMapper classMapper;

    /**
     * 이 사용자가 이 차수를 수강 중(ENROLLED)인가. 다른 모듈이 학습자의 접근 범위를 판단할 때 쓴다. 판단만 답하며, 아닐 때 어떻게
     * 응답할지는 묻는 쪽이 정한다. 차수가 없을 때도 false이다.
     */
    @Transactional(readOnly = true)
    public boolean isEnrolled(@NotNull UUID classId, @NotNull UUID userId) {
        return enrollmentMapper.existsByStatuses(classId, userId, List.of(EnrollmentStatus.ENROLLED));
    }

    /** 이 수강 건이 이 사용자의 것이고 이 차수의 것이며 수강 중(ENROLLED)인가. 쓰는 방법은 {@link #isEnrolled}와 같다. */
    @Transactional(readOnly = true)
    public boolean isOwnEnrolled(@NotNull UUID enrollmentId, @NotNull UUID userId, @NotNull UUID classId) {
        EnrollmentEntity enrollment = enrollmentMapper.selectById(enrollmentId);
        return enrollment != null && enrollment.getUserId().equals(userId) && enrollment.getClassId().equals(classId)
                && enrollment.isEnrolled();
    }

    /** 이 수강 건이 이 사용자의 것인가. 수강 상태는 확인하지 않는다. 쓰는 방법은 {@link #isEnrolled}와 같다. */
    @Transactional(readOnly = true)
    public boolean isOwner(@NotNull UUID enrollmentId, @NotNull UUID userId) {
        EnrollmentEntity enrollment = enrollmentMapper.selectById(enrollmentId);
        return enrollment != null && enrollment.getUserId().equals(userId);
    }

    /** 수료 조건 가운데 진도를 충족하는가. 수강 중이고 진도율이 차수의 수료 최소 진도율 이상이면 true이다. 수강 중이 아니면 false이다. */
    @Transactional(readOnly = true)
    public boolean isProgressSatisfied(@NotNull UUID enrollmentId) {
        EnrollmentEntity enrollment = enrollmentMapper.selectById(enrollmentId);
        if (enrollment == null || !enrollment.isEnrolled()) {
            return false;
        }
        ClassEntity courseClass = classMapper.selectById(enrollment.getClassId());
        return enrollment.getProgressRate().compareTo(courseClass.getMinProgressRate()) >= 0;
    }
}
