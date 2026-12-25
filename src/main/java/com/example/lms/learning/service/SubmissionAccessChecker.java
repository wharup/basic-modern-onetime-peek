package com.example.lms.learning.service;

import java.util.UUID;

import org.springframework.stereotype.Component;

import com.example.lms.classes.service.ClassChecker;
import com.example.lms.classes.service.EnrollmentChecker;
import com.example.lms.learning.repository.dto.AssignmentEntity;
import com.example.lms.learning.repository.dto.SubmissionEntity;
import com.example.lms.security.Roles;
import com.example.lms.security.UserContextUtil;

import lombok.RequiredArgsConstructor;

/**
 * 제출물의 데이터 접근 판단. 현재 사용자가 이 제출물을 다룰 수 있는가를 답한다. 학습자는 본인의 수강 건의 제출물을(본인 범위), 운영자와
 * 강사는 지정된 차수의 제출물을(담당 범위), 과정 총괄 관리자는 모든 제출물을(전체 범위) 조회한다. 제출과 재제출은 본인만, 채점은 그 차수의
 * 강사만 한다.
 *
 * <p>판단만 하고 boolean을 반환한다. 다룰 수 없을 때의 응답(404)은 묻는 Service의 본문이 정한다.
 */
@Component
@RequiredArgsConstructor
public class SubmissionAccessChecker {

    private final ClassChecker classChecker;
    private final EnrollmentChecker enrollmentChecker;

    /** 이 과제의 모든 제출물을 조회할 수 있는가. 제출 목록과 추출이 묻는다. 학습자는 본인이 제출한 과제여도 false이다. */
    public boolean canReadAll(AssignmentEntity assignment) {
        return isManager(assignment.getClassId());
    }

    /** 이 제출물과 그 이력을 조회할 수 있는가. 본인의 제출물은 수강 상태와 관계없이 조회한다. */
    public boolean canRead(SubmissionEntity submission) {
        return isOwner(submission.getEnrollmentId()) || isManager(submission.getClassId());
    }

    /** 이 수강 건으로 제출할 수 있는가. 아직 제출물이 없으므로 제출물이 아니라 수강 건으로 묻는다. */
    public boolean canCreate(UUID enrollmentId) {
        return isOwner(enrollmentId);
    }

    /** 이 제출물을 재제출할 수 있는가. 담당자와 과정 총괄 관리자도 다른 사용자의 제출물은 재제출할 수 없다. */
    public boolean canWrite(SubmissionEntity submission) {
        return isOwner(submission.getEnrollmentId());
    }

    /** 이 과제의 제출물을 채점할 수 있는가. 채점은 강사로 지정된 차수에만 허용하므로 과정 총괄 관리자인지는 확인하지 않는다. */
    public boolean canGrade(AssignmentEntity assignment) {
        return classChecker.isInstructor(assignment.getClassId(), UserContextUtil.getCurrentUserId());
    }

    private boolean isOwner(UUID enrollmentId) {
        return enrollmentChecker.isOwner(enrollmentId, UserContextUtil.getCurrentUserId());
    }

    /** 과정 총괄 관리자이거나 그 차수의 운영자 또는 강사인가. */
    private boolean isManager(UUID classId) {
        return UserContextUtil.getCurrentUser().hasRole(Roles.COURSE_MANAGER)
                || classChecker.isStaff(classId, UserContextUtil.getCurrentUserId());
    }
}
