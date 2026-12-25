package com.example.lms.learning.service;

import java.util.UUID;

import org.springframework.stereotype.Component;

import com.example.lms.classes.service.ClassService;
import com.example.lms.classes.service.EnrollmentService;
import com.example.lms.learning.repository.dto.ExamAttemptEntity;
import com.example.lms.learning.repository.dto.ExamEntity;
import com.example.lms.security.Roles;
import com.example.lms.security.UserContextUtil;

import lombok.RequiredArgsConstructor;

/**
 * 시험과 응시의 데이터 접근 판단. 현재 사용자가 이 시험이나 응시를 다룰 수 있는가를 답한다. 과정 총괄 관리자는 모든 차수의 시험을(전체
 * 범위), 운영자와 강사는 지정된 차수의 시험을(담당 범위), 학습자는 자기 수강 건의 응시를(본인 범위) 다룬다. 조회와 추출은 운영자와 강사 두
 * 자리로, 시험과 문항의 변경은 운영자 자리로, 서술형 채점은 강사 자리로 판단한다.
 *
 * <p>판단만 하고 boolean을 반환한다. 다룰 수 없을 때의 응답(404)은 묻는 Service의 본문이 정한다.
 */
@Component
@RequiredArgsConstructor
public class ExamAccessChecker {

    private final ClassService classService;
    private final EnrollmentService enrollmentService;

    /** 이 차수에 시험을 등록할 수 있는가. 과정 총괄 관리자이거나 그 차수의 운영자이면 true이다. */
    public boolean canCreate(UUID classId) {
        return isCourseManager() || classService.isOperator(classId, UserContextUtil.getCurrentUserId());
    }

    /** 이 차수의 시험을 정답과 응시 현황까지 조회할 수 있는가. 과정 총괄 관리자이거나 그 차수의 운영자 또는 강사이면 true이다. */
    public boolean canReadByClass(UUID classId) {
        return isCourseManager() || classService.isStaff(classId, UserContextUtil.getCurrentUserId());
    }

    /** 이 시험의 문항(정답 포함), 응시 현황, 답안을 조회하고 추출할 수 있는가. 응시자는 자기 응시로만 문항을 조회한다. */
    public boolean canRead(ExamEntity exam) {
        return canReadByClass(exam.getClassId());
    }

    /** 이 시험과 문항을 변경할 수 있는가. 과정 총괄 관리자이거나 그 차수의 운영자이면 true이다. */
    public boolean canWrite(ExamEntity exam) {
        return canCreate(exam.getClassId());
    }

    /** 이 시험의 답안을 채점할 수 있는가. 채점은 강사로 지정된 차수에서만 하므로 과정 총괄 관리자와 운영자도 강사가 아니면 false이다. */
    public boolean canGrade(ExamEntity exam) {
        return classService.isInstructor(exam.getClassId(), UserContextUtil.getCurrentUserId());
    }

    /** 이 응시의 문항을 조회하고 답안을 저장하고 제출할 수 있는가. 응시자 본인이면 true이다. */
    public boolean canWrite(ExamAttemptEntity attempt) {
        return enrollmentService.isOwner(attempt.getEnrollmentId(), UserContextUtil.getCurrentUserId());
    }

    /** 이 응시의 결과를 조회할 수 있는가. 응시자 본인이거나 그 시험의 응시 현황을 조회할 수 있으면 true이다. */
    public boolean canReadResult(ExamAttemptEntity attempt, ExamEntity exam) {
        return canWrite(attempt) || canRead(exam);
    }

    private boolean isCourseManager() {
        return UserContextUtil.getCurrentUser().hasRole(Roles.COURSE_MANAGER);
    }
}
