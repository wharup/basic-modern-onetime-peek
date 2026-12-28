package com.example.lms.learning.service;

import java.time.Instant;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import com.example.lms.classes.common.ClassExceptions;
import com.example.lms.classes.service.ClassService;
import com.example.lms.classes.service.dto.ClassResponse;
import com.example.lms.common.util.UuidV7;
import com.example.lms.common.web.RequestContextUtil;
import com.example.lms.course.service.CourseService;
import com.example.lms.course.service.dto.CourseAssignmentResponse;
import com.example.lms.course.service.dto.CourseResponse;
import com.example.lms.learning.common.AssignmentExceptions;
import com.example.lms.learning.repository.AssignmentMapper;
import com.example.lms.learning.repository.SubmissionMapper;
import com.example.lms.learning.repository.dto.AssignmentEntity;
import com.example.lms.learning.repository.dto.AssignmentOverviewEntity;
import com.example.lms.learning.repository.dto.AssignmentScoreEntity;
import com.example.lms.learning.service.dto.AssignmentCreateRequest;
import com.example.lms.learning.service.dto.AssignmentCreateResponse;
import com.example.lms.learning.service.dto.AssignmentResponse;
import com.example.lms.learning.service.dto.AssignmentScoreResponse;
import com.example.lms.learning.service.dto.AssignmentUpdateRequest;
import com.example.lms.learning.service.dto.MySubmissionResponse;
import com.example.lms.security.Permissions;
import com.example.lms.security.RequirePermission;
import com.example.lms.security.RequireSystem;
import com.example.lms.security.UserContextUtil;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;

/**
 * 차수의 과제. 학습자와 담당자가 과제를 조회하고 운영자가 등록, 수정, 삭제한다. 차수를 개설할 때의 과제 복제도 맡는다.
 * 제출과 채점은 {@link SubmissionService}가 맡는다.
 */
@Service
@Validated
@RequiredArgsConstructor
@Transactional
public class AssignmentService {

    /** 복제한 과제의 마감 시각 */
    private static final LocalTime COPIED_DUE_TIME = LocalTime.of(23, 59, 59);

    private final AssignmentMapper assignmentMapper;
    private final SubmissionMapper submissionMapper;
    private final AssignmentAccessChecker accessChecker;
    private final ClassService classService;
    private final CourseService courseService;

    /**
     * 차수의 모든 과제를 마감 일시가 빠른 순서로 조회한다. 담당자와 과정 총괄 관리자, 그 차수를 수강 중이거나 수료한 학습자가 조회한다. 내
     * 제출은 수강 중이거나 수료한 가장 최근 수강 건의 제출물이다.
     */
    @RequirePermission(Permissions.ASSIGNMENT_READ)
    @Transactional(readOnly = true)
    public List<AssignmentResponse> search(@NotNull UUID classId) {
        //1. 조회 및 접근 제어
        boolean manager = accessChecker.canManage(classId);
        UUID enrollmentId = assignmentMapper.selectLearningEnrollmentId(classId, UserContextUtil.getCurrentUserId());
        if (!manager && enrollmentId == null) {
            throw ClassExceptions.notFound(classId);
        }

        //2. 과제 조회
        List<AssignmentOverviewEntity> assignments = assignmentMapper.selectListByClassId(classId, enrollmentId);

        //3. 응답 생성 및 반환. 다른 수강생의 제출 건수는 담당자와 과정 총괄 관리자에게만 응답한다
        List<AssignmentResponse> responses = assignments.stream().map(AssignmentService::toResponse).toList();
        if (!manager) {
            responses.forEach(response -> response.setSubmissionCount(response.getMySubmission() == null ? 0 : 1));
        }
        return responses;
    }

    private static AssignmentResponse toResponse(AssignmentOverviewEntity assignment) {
        AssignmentResponse response = new AssignmentResponse();
        response.setId(assignment.getId());
        response.setClassId(assignment.getClassId());
        response.setTitle(assignment.getTitle());
        response.setDescription(assignment.getDescription());
        response.setDueAt(assignment.getDueAt());
        response.setMaxScore(assignment.getMaxScore());
        response.setRequired(assignment.isRequired());
        response.setSubmissionCount(assignment.getSubmissionCount());
        response.setMySubmission(toMySubmissionResponse(assignment));
        return response;
    }

    /** 제출하지 않았으면 null이다. */
    private static MySubmissionResponse toMySubmissionResponse(AssignmentOverviewEntity assignment) {
        if (assignment.getMySubmissionId() == null) {
            return null;
        }
        MySubmissionResponse response = new MySubmissionResponse();
        response.setSubmissionId(assignment.getMySubmissionId());
        response.setStatus(assignment.getMySubmissionStatus());
        response.setScore(assignment.getMySubmissionScore());
        return response;
    }

    @RequirePermission(Permissions.ASSIGNMENT_CREATE)
    public AssignmentCreateResponse create(@NotNull UUID classId, @Valid AssignmentCreateRequest request) {
        //1. 접근 제어
        if (!accessChecker.canCreate(classId)) {
            throw ClassExceptions.notFound(classId);
        }

        //2. 요청 검증
        if (!request.getDueAt().isAfter(Instant.now())) {
            throw AssignmentExceptions.dueAtNotFuture(request.getDueAt());
        }

        //3. 생성
        AssignmentEntity assignment = insert(classId, request);

        //4. 응답 생성 및 반환
        AssignmentCreateResponse response = new AssignmentCreateResponse();
        response.setAssignmentId(assignment.getId());
        return response;
    }

    private AssignmentEntity insert(UUID classId, AssignmentCreateRequest request) {
        Instant now = Instant.now();
        AssignmentEntity assignment = new AssignmentEntity();
        assignment.setId(UuidV7.next());
        assignment.setClassId(classId);
        assignment.setTitle(request.getTitle().trim());
        assignment.setDescription(request.getDescription());
        assignment.setDueAt(request.getDueAt());
        assignment.setMaxScore(request.getMaxScore());
        assignment.setRequired(request.isRequired());
        assignment.setCreatedAt(now);
        assignment.setUpdatedAt(now);
        assignmentMapper.insert(assignment);
        return assignment;
    }

    /**
     * 전체 교체이다. 제출물이 있는 과제는 만점을 변경하거나 마감 일시를 앞당길 수 없다. 마감 일시가 지난 과제의 제목이나 설명도 수정할 수
     * 있도록, 마감 일시가 현재 이후인지는 확인하지 않는다.
     */
    @RequirePermission(Permissions.ASSIGNMENT_UPDATE)
    public AssignmentResponse update(@NotNull UUID assignmentId, @Valid AssignmentUpdateRequest request) {
        //1. 조회 및 접근 제어
        AssignmentEntity assignment = findAssignmentOrThrow(assignmentId);
        if (!accessChecker.canWrite(assignment)) {
            throw AssignmentExceptions.notFound(assignmentId);
        }

        //2. 요청 검증
        long submissionCount = submissionMapper.selectCountByAssignmentId(assignmentId);
        if (submissionCount > 0 && (request.getMaxScore() != assignment.getMaxScore()
                || request.getDueAt().isBefore(assignment.getDueAt()))) {
            throw AssignmentExceptions.invalidState(assignmentId);
        }

        //3. 수정
        if (update(request, assignment) == 0) {
            throw AssignmentExceptions.notFound(assignmentId);
        }

        //4. 응답 생성 및 반환
        return toResponse(assignment, submissionCount);
    }

    private int update(AssignmentUpdateRequest request, AssignmentEntity assignment) {
        assignment.setTitle(request.getTitle().trim());
        assignment.setDescription(request.getDescription());
        assignment.setDueAt(request.getDueAt());
        assignment.setMaxScore(request.getMaxScore());
        assignment.setRequired(request.isRequired());
        assignment.setUpdatedAt(Instant.now());
        return assignmentMapper.update(assignment);
    }

    private static AssignmentResponse toResponse(AssignmentEntity assignment, long submissionCount) {
        AssignmentResponse response = new AssignmentResponse();
        response.setId(assignment.getId());
        response.setClassId(assignment.getClassId());
        response.setTitle(assignment.getTitle());
        response.setDescription(assignment.getDescription());
        response.setDueAt(assignment.getDueAt());
        response.setMaxScore(assignment.getMaxScore());
        response.setRequired(assignment.isRequired());
        response.setSubmissionCount(submissionCount);
        return response;
    }

    @RequirePermission(Permissions.ASSIGNMENT_DELETE)
    public void delete(@NotNull UUID assignmentId) {
        //1. 조회 및 접근 제어
        AssignmentEntity assignment = findAssignmentOrThrow(assignmentId);
        if (!accessChecker.canWrite(assignment)) {
            throw AssignmentExceptions.notFound(assignmentId);
        }

        //2. 요청 검증
        if (submissionMapper.selectCountByAssignmentId(assignmentId) > 0) {
            throw AssignmentExceptions.invalidState(assignmentId);
        }

        //3. 삭제
        if (assignmentMapper.delete(assignmentId) == 0) {
            throw AssignmentExceptions.notFound(assignmentId);
        }
    }

    private AssignmentEntity findAssignmentOrThrow(UUID assignmentId) {
        AssignmentEntity assignment = assignmentMapper.selectById(assignmentId);
        if (assignment == null) {
            throw AssignmentExceptions.notFound(assignmentId);
        }
        return assignment;
    }

    /**
     * 과정의 표준 과제를 차수의 과제로 복제한다. 차수를 개설할 때 이벤트를 받아 실행된다. 마감 일시는 학습 종료일의 23시 59분 59초(요청의
     * 시간대)이며, 복제한 뒤에는 과정과 독립이다.
     */
    @RequirePermission(Permissions.CLASS_CREATE)
    public void copyFromCourse(@NotNull UUID classId, @NotNull UUID courseId) {
        //1. 조회 및 접근 제어
        if (!accessChecker.canCreate(classId)) {
            throw ClassExceptions.notFound(classId);
        }
        ClassResponse courseClass = classService.get(classId);
        CourseResponse course = courseService.get(courseId);

        //2. 과제 복제
        Instant dueAt = courseClass.getEndDate().atTime(COPIED_DUE_TIME).atZone(RequestContextUtil.getTimeZone())
                .toInstant();
        course.getAssignments().forEach(source -> insertCopy(classId, source, dueAt));
    }

    private void insertCopy(UUID classId, CourseAssignmentResponse source, Instant dueAt) {
        Instant now = Instant.now();
        AssignmentEntity assignment = new AssignmentEntity();
        assignment.setId(UuidV7.next());
        assignment.setClassId(classId);
        assignment.setTitle(source.getTitle());
        assignment.setDescription(source.getDescription());
        assignment.setDueAt(dueAt);
        assignment.setMaxScore(source.getMaxScore());
        assignment.setRequired(source.isRequired());
        assignment.setCreatedAt(now);
        assignment.setUpdatedAt(now);
        assignmentMapper.insert(assignment);
    }

    // ---------- 시스템 처리 ----------

    /**
     * 수료 판정에 쓰는 성적을 조회한다. 이 수강 건의 차수에 있는 필수 과제마다 제출 상태와 점수를 반환하며, 필수 과제가 없으면 빈
     * 목록이다. 누구의 수강 건인지는 확인하지 않는다.
     */
    @RequireSystem
    @Transactional(readOnly = true)
    public List<AssignmentScoreResponse> searchRequiredScores(@NotNull UUID enrollmentId) {
        //1. 조회
        List<AssignmentScoreEntity> scores = assignmentMapper.selectRequiredScoresByEnrollmentId(enrollmentId);

        //2. 응답 생성 및 반환
        return scores.stream().map(AssignmentService::toScoreResponse).toList();
    }

    private static AssignmentScoreResponse toScoreResponse(AssignmentScoreEntity score) {
        AssignmentScoreResponse response = new AssignmentScoreResponse();
        response.setAssignmentId(score.getAssignmentId());
        response.setMaxScore(score.getMaxScore());
        response.setSubmitted(score.isSubmitted());
        response.setGraded(score.isGraded());
        response.setScore(score.getScore());
        return response;
    }
}
