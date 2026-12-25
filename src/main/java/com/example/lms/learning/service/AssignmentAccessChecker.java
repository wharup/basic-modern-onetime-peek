package com.example.lms.learning.service;

import java.util.UUID;

import org.springframework.stereotype.Component;

import com.example.lms.classes.service.ClassChecker;
import com.example.lms.learning.repository.dto.AssignmentEntity;
import com.example.lms.security.Roles;
import com.example.lms.security.UserContextUtil;

import lombok.RequiredArgsConstructor;

/**
 * 과제의 데이터 접근 판단. 현재 사용자가 이 과제를 다룰 수 있는가를 답한다. 과정 총괄 관리자는 모든 차수의 과제를(전체 범위), 운영자와
 * 강사는 지정된 차수의 과제를(담당 범위) 다룬다. 조회는 운영자와 강사 두 자리로, 등록과 변경은 운영자 자리로 판단한다.
 *
 * <p>판단만 하고 boolean을 반환한다. 다룰 수 없을 때의 응답(404)은 묻는 Service의 본문이 정한다. 과제 목록을 조회하는 학습자의 범위는
 * 수강 건으로 정해지므로 {@link AssignmentService#search}가 조회 결과로 판단한다.
 */
@Component
@RequiredArgsConstructor
public class AssignmentAccessChecker {

    private final ClassChecker classChecker;

    /** 이 차수의 과제와 제출 현황을 담당자로서 조회할 수 있는가. 과정 총괄 관리자이거나 그 차수의 운영자 또는 강사이면 true이다. */
    public boolean canManage(UUID classId) {
        return isCourseManager() || classChecker.isStaff(classId, UserContextUtil.getCurrentUserId());
    }

    /** 이 차수에 과제를 등록할 수 있는가. 아직 과제가 없으므로 과제가 아니라 등록할 차수로 묻는다. */
    public boolean canCreate(UUID classId) {
        return isInScope(classId);
    }

    /** 이 과제를 수정하거나 삭제할 수 있는가. */
    public boolean canWrite(AssignmentEntity assignment) {
        return isInScope(assignment.getClassId());
    }

    /** 과정 총괄 관리자이거나 그 차수의 운영자인가. */
    private boolean isInScope(UUID classId) {
        return isCourseManager() || classChecker.isOperator(classId, UserContextUtil.getCurrentUserId());
    }

    private static boolean isCourseManager() {
        return UserContextUtil.getCurrentUser().hasRole(Roles.COURSE_MANAGER);
    }
}
