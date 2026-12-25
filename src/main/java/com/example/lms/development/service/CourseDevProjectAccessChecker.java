package com.example.lms.development.service;

import org.springframework.stereotype.Component;

import com.example.lms.development.repository.dto.CourseDevProjectEntity;
import com.example.lms.security.Roles;
import com.example.lms.security.UserContextUtil;

/**
 * 개발 프로젝트의 데이터 접근 판단. 현재 사용자가 이 프로젝트를 다룰 수 있는가를 답한다. 과정 개발 관리자는 모든 프로젝트를(전체 범위),
 * 과정 개발자는 자신이 과정 개발자로 지정된 프로젝트를(담당 범위) 다룬다. 검수자로 지정된 것만으로는 범위가 생기지 않는다. 개발
 * 커리큘럼의 범위는 프로젝트의 범위와 같다.
 *
 * <p>
 * 판단만 하고 boolean을 반환한다. 다룰 수 없을 때의 응답(404, 403)은 묻는 Service의 본문이 정한다. 이 기능을 쓸 수 있는가(권한)는
 * {@code @RequirePermission}이 따로 확인한다.
 */
@Component
public class CourseDevProjectAccessChecker {

    /** 모든 프로젝트를 다루는 전체 범위인가. 목록 조회가 조회 조건을 한정할지 정할 때도 묻는다. */
    public boolean isCourseDevManager() {
        return UserContextUtil.getCurrentUser().hasRole(Roles.COURSE_DEV_MANAGER);
    }

    /** 과정 개발자 역할이 있는가. 생성한 프로젝트의 과정 개발자로 본인을 지정할지 정할 때 묻는다. */
    public boolean isCourseDeveloper() {
        return UserContextUtil.getCurrentUser().hasRole(Roles.COURSE_DEVELOPER);
    }

    /** 이 프로젝트를 읽을 수 있는가. 프로젝트는 읽을 수 있는 범위와 수정할 수 있는 범위가 같다. */
    public boolean canRead(CourseDevProjectEntity project) {
        return isInScope(project);
    }

    /** 이 프로젝트를 수정할 수 있는가. 프로젝트와 개발 커리큘럼의 변경, 검수, 과정 등록이 묻는다. */
    public boolean canWrite(CourseDevProjectEntity project) {
        return isInScope(project);
    }

    /** 이 프로젝트를 승인할 수 있는가. 과정 개발자는 자신이 담당하는 프로젝트를 승인할 수 없다. 범위는 canWrite로 따로 묻는다. */
    public boolean canApprove(CourseDevProjectEntity project) {
        return !isAssignedDeveloper(project);
    }

    private boolean isInScope(CourseDevProjectEntity project) {
        return isCourseDevManager() || isAssignedDeveloper(project);
    }

    private boolean isAssignedDeveloper(CourseDevProjectEntity project) {
        return UserContextUtil.getCurrentUserId().equals(project.getCourseDeveloperId());
    }
}
