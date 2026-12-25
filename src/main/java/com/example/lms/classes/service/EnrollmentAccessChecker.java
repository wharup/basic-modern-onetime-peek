package com.example.lms.classes.service;

import org.springframework.stereotype.Component;

import com.example.lms.classes.repository.ClassMapper;
import com.example.lms.classes.repository.dto.ClassStaffRole;
import com.example.lms.classes.repository.dto.EnrollmentEntity;
import com.example.lms.security.Roles;
import com.example.lms.security.UserContextUtil;

import lombok.RequiredArgsConstructor;

/**
 * 수강 건의 데이터 접근 판단. 수강 상세와 취소, 학습 진도는 본인의 수강 건만(본인 범위), 승인과 반려, 강제 취소는 과정 총괄
 * 관리자(전체 범위)와 그 차수의 운영자(담당 범위)가 다룬다. 차수의 수강 목록은 {@link ClassAccessChecker}가 차수로 판단한다.
 *
 * <p>판단만 하고 boolean을 반환한다. 다룰 수 없을 때의 응답(404)은 묻는 Service의 본문이 정한다.
 */
@Component
@RequiredArgsConstructor
public class EnrollmentAccessChecker {

    private final ClassMapper classMapper;

    /** 이 수강 건과 그 진도를 조회할 수 있는가. 담당자는 차수의 수강 목록으로 조회하므로 본인만 true이다. */
    public boolean canRead(EnrollmentEntity enrollment) {
        return isOwner(enrollment);
    }

    /** 이 수강 건을 취소하거나 그 진도를 저장할 수 있는가. */
    public boolean canWrite(EnrollmentEntity enrollment) {
        return isOwner(enrollment);
    }

    /** 이 수강 건을 승인, 반려, 강제 취소할 수 있는가. */
    public boolean canManage(EnrollmentEntity enrollment) {
        return UserContextUtil.getCurrentUser().hasRole(Roles.COURSE_MANAGER) || classMapper.existsStaff(
                enrollment.getClassId(), UserContextUtil.getCurrentUserId(), ClassStaffRole.OPERATOR);
    }

    private static boolean isOwner(EnrollmentEntity enrollment) {
        return enrollment.getUserId().equals(UserContextUtil.getCurrentUserId());
    }
}
