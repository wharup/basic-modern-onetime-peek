package com.example.lms.classes.service;

import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Component;

import com.example.lms.classes.repository.ClassMapper;
import com.example.lms.classes.repository.EnrollmentMapper;
import com.example.lms.classes.repository.dto.ClassEntity;
import com.example.lms.classes.repository.dto.ClassStaffRole;
import com.example.lms.classes.repository.dto.EnrollmentStatus;
import com.example.lms.security.Roles;
import com.example.lms.security.UserContextUtil;

import lombok.RequiredArgsConstructor;

/**
 * 차수의 데이터 접근 판단. 현재 사용자가 이 차수를 다룰 수 있는가를 답한다. 과정 총괄 관리자는 모든 차수를(전체 범위), 운영자와 강사는
 * 지정된 차수를(담당 범위) 다룬다. 조회와 추출은 운영자와 강사 두 자리로, 변경은 운영자 자리로 판단한다. 준비 상태가 아닌 차수는 차수
 * 조회 권한이 있는 모든 사용자가 조회한다. 차시와 차시 진도의 추출도 그 차수로 판단한다.
 *
 * <p>판단만 하고 boolean을 반환한다. 다룰 수 없을 때의 응답(404, 403)은 묻는 Service의 본문이 정한다. {@link ClassService}가 이
 * 클래스를 쓰므로 담당자인지는 매퍼로 직접 확인한다.
 */
@Component
@RequiredArgsConstructor
public class ClassAccessChecker {

    private static final List<EnrollmentStatus> LEARNING = List.of(EnrollmentStatus.ENROLLED,
            EnrollmentStatus.COMPLETED);

    private final ClassMapper classMapper;
    private final EnrollmentMapper enrollmentMapper;

    /** 모든 차수를 다루는 전체 범위인가. 목록 조회가 조회 조건을 한정할지 정할 때도 묻는다. */
    public boolean isCourseManager() {
        return UserContextUtil.getCurrentUser().hasRole(Roles.COURSE_MANAGER);
    }

    /** 이 차수를 조회할 수 있는가. 준비 상태의 차수는 과정 총괄 관리자와 담당자만 조회한다. */
    public boolean canRead(ClassEntity courseClass) {
        return !courseClass.isDraft() || canManage(courseClass);
    }

    /** 이 차수의 수강생과 학습 현황을 조회할 수 있는가. 과정 총괄 관리자이거나 그 차수의 운영자 또는 강사이면 true이다. */
    public boolean canManage(ClassEntity courseClass) {
        return isCourseManager() || isStaff(courseClass, ClassStaffRole.OPERATOR)
                || isStaff(courseClass, ClassStaffRole.INSTRUCTOR);
    }

    /** 이 차수의 콘텐츠 경로를 조회할 수 있는가. 담당자와 과정 총괄 관리자, 그 차수를 수강 중이거나 수료한 학습자이면 true이다. */
    public boolean canReadContent(ClassEntity courseClass) {
        return canManage(courseClass) || enrollmentMapper.existsByStatuses(courseClass.getId(),
                UserContextUtil.getCurrentUserId(), LEARNING);
    }

    /** 이 차수와 그 차시를 변경할 수 있는가. 과정 총괄 관리자이거나 그 차수의 운영자이면 true이다. */
    public boolean canWrite(ClassEntity courseClass) {
        return isCourseManager() || isStaff(courseClass, ClassStaffRole.OPERATOR);
    }

    /** 차수를 개설할 수 있는가. 아직 차수가 없어 담당자로 판단할 수 없으므로 전체 범위인지만 확인한다. */
    public boolean canCreate() {
        return isCourseManager();
    }

    /** 이 차수의 담당자를 지정할 수 있는가. 담당자는 자기 차수의 담당자도 변경할 수 없다. */
    public boolean canAssign(ClassEntity courseClass) {
        return isCourseManager();
    }

    private boolean isStaff(ClassEntity courseClass, ClassStaffRole staffRole) {
        UUID currentUserId = UserContextUtil.getCurrentUserId();
        return classMapper.existsStaff(courseClass.getId(), currentUserId, staffRole);
    }
}
