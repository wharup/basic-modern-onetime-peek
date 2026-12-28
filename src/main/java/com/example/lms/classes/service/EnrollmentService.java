package com.example.lms.classes.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import com.example.lms.classes.common.ClassExceptions;
import com.example.lms.classes.common.EnrollmentExceptions;
import com.example.lms.classes.repository.ClassMapper;
import com.example.lms.classes.repository.EnrollmentMapper;
import com.example.lms.classes.repository.dto.CanceledBy;
import com.example.lms.classes.repository.dto.ClassEntity;
import com.example.lms.classes.repository.dto.EnrollmentEntity;
import com.example.lms.classes.repository.dto.EnrollmentOverviewEntity;
import com.example.lms.classes.repository.dto.EnrollmentQueryCriteria;
import com.example.lms.classes.repository.dto.EnrollmentStatus;
import com.example.lms.classes.service.dto.ClassEnrollmentExportRequest;
import com.example.lms.classes.service.dto.ClassEnrollmentSearchRequest;
import com.example.lms.classes.service.dto.ClassEnrollmentSort;
import com.example.lms.classes.service.dto.EnrollmentApplyResponse;
import com.example.lms.classes.service.dto.EnrollmentForceCancelRequest;
import com.example.lms.classes.service.dto.EnrollmentProgressResponse;
import com.example.lms.classes.service.dto.EnrollmentRejectRequest;
import com.example.lms.classes.service.dto.EnrollmentResponse;
import com.example.lms.classes.service.dto.EnrollmentSearchRequest;
import com.example.lms.classes.service.dto.EnrollmentSort;
import com.example.lms.classes.service.dto.EnrollmentStatusResponse;
import com.example.lms.common.file.CsvUtil;
import com.example.lms.common.file.ExportFile;
import com.example.lms.common.paging.PageQuery;
import com.example.lms.common.paging.PageResponse;
import com.example.lms.common.util.UuidV7;
import com.example.lms.security.Permissions;
import com.example.lms.security.RequirePermission;
import com.example.lms.security.RequireSystem;
import com.example.lms.security.UserContextUtil;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;

/**
 * 수강. 학습자가 차수에 신청하고 자기 수강 건을 조회, 취소하며, 운영자가 신청을 승인, 반려하고 수강을 강제로 취소한다. 시스템
 * 처리(수료, 만료)도 맡는다. 학습 진도의 저장은 {@link LessonProgressService}가, 다른 모듈이 묻는 수강 판단은
 * {@link EnrollmentChecker}가 맡는다.
 *
 * <p>신청, 취소, 반려, 강제 취소는 정원 점유 인원과 대기 순번을 함께 변경하므로 차수 행을 잠그고 처리한다. 정원을 차지하던 수강
 * 건이 취소되면 대기 1순위가 신청 상태로 승급한다. 수료와 만료는 점유 인원을 줄이지 않는다.
 */
@Service
@Validated
@RequiredArgsConstructor
@Transactional
public class EnrollmentService {

    private static final List<EnrollmentStatus> ACTIVE = List.of(EnrollmentStatus.APPLIED, EnrollmentStatus.WAITING,
            EnrollmentStatus.ENROLLED);

    private static final List<String> EXPORT_HEADER = List.of("id", "userName", "email", "status", "waitingNo",
            "appliedAt", "approvedAt", "progressRate", "completedLessons", "totalLessons", "assignmentDone",
            "assignmentTotal", "examPassed", "examTotal", "surveyDone", "surveyTotal", "completed");

    private final EnrollmentMapper enrollmentMapper;
    private final ClassMapper classMapper;
    private final EnrollmentAccessChecker accessChecker;
    private final ClassAccessChecker classAccessChecker;

    /** 정원에 여유가 있으면 신청, 정원이 찼으면 대기로 저장한다. 취소, 만료, 수료한 뒤의 재신청은 새 수강 건이다. */
    @RequirePermission(Permissions.ENROLLMENT_CREATE)
    public EnrollmentApplyResponse apply(@NotNull UUID classId) {
        //1. 조회 및 접근 제어
        if (!classAccessChecker.canRead(findClassOrThrow(classId))) {
            throw ClassExceptions.notFound(classId);
        }

        //2. 차수 잠금. 점유 인원과 활성 신청은 잠근 뒤의 값으로 판단한다
        ClassEntity courseClass = classMapper.selectByIdForUpdate(classId);

        //3. 요청 검증
        UUID currentUserId = UserContextUtil.getCurrentUserId();
        if (!courseClass.isApplicableAt(Instant.now())) {
            throw EnrollmentExceptions.applyPeriodClosed(classId);
        }
        if (enrollmentMapper.existsByStatuses(classId, currentUserId, ACTIVE)) {
            throw EnrollmentExceptions.alreadyApplied(classId);
        }

        //4. 생성
        EnrollmentEntity enrollment = insert(courseClass, currentUserId);

        //5. 응답 생성 및 반환
        return toApplyResponse(enrollment);
    }

    private EnrollmentEntity insert(ClassEntity courseClass, UUID userId) {
        Instant now = Instant.now();
        EnrollmentEntity enrollment = new EnrollmentEntity();
        enrollment.setId(UuidV7.next());
        enrollment.setUserId(userId);
        enrollment.setClassId(courseClass.getId());
        enrollment.setProgressRate(new BigDecimal("0.00"));
        enrollment.setAppliedAt(now);
        enrollment.setUpdatedAt(now);
        if (courseClass.hasVacancy()) {
            enrollment.setStatus(EnrollmentStatus.APPLIED);
            classMapper.updateEnrolledCount(courseClass.getId(), courseClass.getEnrolledCount() + 1);
        } else {
            enrollment.setStatus(EnrollmentStatus.WAITING);
            enrollment.setWaitingNo(enrollmentMapper.selectMaxWaitingNo(courseClass.getId()) + 1);
        }
        enrollmentMapper.insert(enrollment);
        return enrollment;
    }

    private static EnrollmentApplyResponse toApplyResponse(EnrollmentEntity enrollment) {
        EnrollmentApplyResponse response = new EnrollmentApplyResponse();
        response.setEnrollmentId(enrollment.getId());
        response.setStatus(enrollment.getStatus());
        response.setWaitingNo(enrollment.getWaitingNo());
        return response;
    }

    /** 현재 사용자의 수강 건만 조회한다. */
    @RequirePermission(Permissions.ENROLLMENT_READ)
    @Transactional(readOnly = true)
    public PageResponse<EnrollmentResponse> search(@Valid EnrollmentSearchRequest request) {
        //1. 조회 및 접근 제어
        EnrollmentQueryCriteria queryCriteria = createQueryCriteria(request);
        List<EnrollmentOverviewEntity> enrollments = enrollmentMapper.selectList(queryCriteria);
        long total = enrollmentMapper.selectCount(queryCriteria);

        //2. 응답 생성 및 반환
        List<EnrollmentResponse> responses = enrollments.stream().map(EnrollmentService::toResponse).toList();
        return PageResponse.of(responses, queryCriteria.getPage(), total);
    }

    private static EnrollmentQueryCriteria createQueryCriteria(EnrollmentSearchRequest request) {
        EnrollmentQueryCriteria queryCriteria = new EnrollmentQueryCriteria();
        queryCriteria.setUserId(UserContextUtil.getCurrentUserId());
        queryCriteria.setStatuses(request.getStatus());
        queryCriteria.setTitleKeyword(request.getKeyword());
        queryCriteria.setPage(PageQuery.of(request.getPage(), request.getSize(), EnrollmentSort.class,
                request.getSort()));
        return queryCriteria;
    }

    @RequirePermission(Permissions.ENROLLMENT_READ)
    @Transactional(readOnly = true)
    public EnrollmentResponse get(@NotNull UUID enrollmentId) {
        //1. 조회 및 접근 제어
        if (!accessChecker.canRead(findEnrollmentOrThrow(enrollmentId))) {
            throw EnrollmentExceptions.notFound(enrollmentId);
        }

        //2. 응답 생성 및 반환
        return toResponse(enrollmentMapper.selectOverviewById(enrollmentId));
    }

    /** 차수의 수강 건을 조회한다. 차수의 학습 현황도 이것으로 조회한다. */
    @RequirePermission(Permissions.ENROLLMENT_READ)
    @Transactional(readOnly = true)
    public PageResponse<EnrollmentResponse> searchByClass(@NotNull UUID classId,
            @Valid ClassEnrollmentSearchRequest request) {
        //1. 조회 및 접근 제어
        if (!classAccessChecker.canManage(findClassOrThrow(classId))) {
            throw ClassExceptions.notFound(classId);
        }

        //2. 검색
        EnrollmentQueryCriteria queryCriteria = createQueryCriteria(classId, request);
        List<EnrollmentOverviewEntity> enrollments = enrollmentMapper.selectList(queryCriteria);
        long total = enrollmentMapper.selectCount(queryCriteria);

        //3. 응답 생성 및 반환
        List<EnrollmentResponse> responses = enrollments.stream().map(EnrollmentService::toResponse).toList();
        return PageResponse.of(responses, queryCriteria.getPage(), total);
    }

    private static EnrollmentQueryCriteria createQueryCriteria(UUID classId, ClassEnrollmentSearchRequest request) {
        EnrollmentQueryCriteria queryCriteria = new EnrollmentQueryCriteria();
        queryCriteria.setClassId(classId);
        queryCriteria.setStatuses(request.getStatus());
        queryCriteria.setUserKeyword(request.getKeyword());
        queryCriteria.setCompleted(request.getCompleted());
        queryCriteria.setPage(PageQuery.of(request.getPage(), request.getSize(), ClassEnrollmentSort.class,
                request.getSort()));
        return queryCriteria;
    }

    /** 차수의 수강 목록과 같은 조건의 수강 건 전체를 먼저 신청한 순서로 추출한다. */
    @RequirePermission(Permissions.ENROLLMENT_EXPORT)
    @Transactional(readOnly = true)
    public ExportFile exportByClass(@NotNull UUID classId, @Valid ClassEnrollmentExportRequest request) {
        //1. 조회 및 접근 제어
        if (!classAccessChecker.canManage(findClassOrThrow(classId))) {
            throw ClassExceptions.notFound(classId);
        }

        //2. 검색
        List<EnrollmentOverviewEntity> enrollments = enrollmentMapper.selectList(createQueryCriteria(classId, request));

        //3. 파일 생성 및 반환
        List<List<Object>> rows = enrollments.stream().map(EnrollmentService::toExportRow).toList();
        return CsvUtil.toExportFile(request.getFormat(), "enrollments", EXPORT_HEADER, rows);
    }

    /** 상한을 초과했는지 확인할 수 있도록 상한보다 한 건 많게 조회한다. */
    private static EnrollmentQueryCriteria createQueryCriteria(UUID classId, ClassEnrollmentExportRequest request) {
        EnrollmentQueryCriteria queryCriteria = new EnrollmentQueryCriteria();
        queryCriteria.setClassId(classId);
        queryCriteria.setStatuses(request.getStatus());
        queryCriteria.setUserKeyword(request.getKeyword());
        queryCriteria.setCompleted(request.getCompleted());
        queryCriteria.setPage(PageQuery.forExport(ClassEnrollmentSort.class));
        return queryCriteria;
    }

    /** {@link #EXPORT_HEADER}와 같은 순서의 값. */
    private static List<Object> toExportRow(EnrollmentOverviewEntity enrollment) {
        return Arrays.asList(enrollment.getId(), enrollment.getUserName(), enrollment.getEmail(),
                enrollment.getStatus(), enrollment.getWaitingNo(), enrollment.getAppliedAt(),
                enrollment.getApprovedAt(), enrollment.getProgressRate(), enrollment.getCompletedLessons(),
                enrollment.getTotalLessons(), enrollment.getAssignmentDone(), enrollment.getAssignmentTotal(),
                enrollment.getExamPassed(), enrollment.getExamTotal(), enrollment.getSurveyDone(),
                enrollment.getSurveyTotal(), enrollment.isCompleted());
    }

    /** 신청이나 대기만 본인이 취소할 수 있다. 수강이 시작된 뒤에는 운영자의 강제 취소만 가능하다. */
    @RequirePermission(Permissions.ENROLLMENT_DELETE)
    public void cancel(@NotNull UUID enrollmentId) {
        //1. 조회 및 접근 제어
        EnrollmentEntity enrollment = findEnrollmentOrThrow(enrollmentId);
        if (!accessChecker.canWrite(enrollment)) {
            throw EnrollmentExceptions.notFound(enrollmentId);
        }

        //2. 차수 잠금. 잠금을 기다리는 동안 변경된 상태로 판단하도록 수강 건을 다시 조회한다
        ClassEntity courseClass = classMapper.selectByIdForUpdate(enrollment.getClassId());
        enrollment = findEnrollmentOrThrow(enrollmentId);

        //3. 요청 검증
        if (!enrollment.isApplied() && !enrollment.isWaiting()) {
            throw EnrollmentExceptions.invalidState(enrollmentId);
        }

        //4. 수정
        EnrollmentStatus from = enrollment.getStatus();
        Integer waitingNo = enrollment.getWaitingNo();
        //4.1 취소
        enrollment.setCanceledBy(CanceledBy.LEARNER);
        if (updateToCanceled(enrollment) == 0) {
            throw EnrollmentExceptions.invalidState(enrollmentId);
        }
        //4.2 빈자리 정리와 대기자 승급
        releaseSeat(courseClass, from, waitingNo);
    }

    /** 신청 상태만 승인할 수 있다. 대기자는 신청 상태로 승급된 뒤에 승인한다. */
    @RequirePermission(Permissions.ENROLLMENT_APPROVE)
    public EnrollmentStatusResponse approve(@NotNull UUID enrollmentId) {
        //1. 조회 및 접근 제어
        EnrollmentEntity enrollment = findEnrollmentOrThrow(enrollmentId);
        if (!accessChecker.canManage(enrollment)) {
            throw EnrollmentExceptions.notFound(enrollmentId);
        }

        //2. 요청 검증
        if (!enrollment.isApplied()) {
            throw EnrollmentExceptions.invalidState(enrollmentId);
        }

        //3. 수정
        if (updateToEnrolled(enrollment) == 0) {
            throw EnrollmentExceptions.invalidState(enrollmentId);
        }

        //4. 응답 생성 및 반환
        return toStatusResponse(enrollment);
    }

    private int updateToEnrolled(EnrollmentEntity enrollment) {
        EnrollmentStatus from = enrollment.getStatus();
        Instant now = Instant.now();
        enrollment.setStatus(EnrollmentStatus.ENROLLED);
        enrollment.setApprovedAt(now);
        enrollment.setApprovedBy(UserContextUtil.getCurrentUserId());
        enrollment.setUpdatedAt(now);
        return enrollmentMapper.update(enrollment, from);
    }

    /** 신청이나 대기를 사유와 함께 반려한다. 취소 주체(canceledBy)는 기록하지 않는다. */
    @RequirePermission(Permissions.ENROLLMENT_REJECT)
    public EnrollmentStatusResponse reject(@NotNull UUID enrollmentId, @Valid EnrollmentRejectRequest request) {
        //1. 조회 및 접근 제어
        EnrollmentEntity enrollment = findEnrollmentOrThrow(enrollmentId);
        if (!accessChecker.canManage(enrollment)) {
            throw EnrollmentExceptions.notFound(enrollmentId);
        }

        //2. 차수 잠금. 잠금을 기다리는 동안 변경된 상태로 판단하도록 수강 건을 다시 조회한다
        ClassEntity courseClass = classMapper.selectByIdForUpdate(enrollment.getClassId());
        enrollment = findEnrollmentOrThrow(enrollmentId);

        //3. 요청 검증
        if (!enrollment.isApplied() && !enrollment.isWaiting()) {
            throw EnrollmentExceptions.invalidState(enrollmentId);
        }

        //4. 수정
        EnrollmentStatus from = enrollment.getStatus();
        Integer waitingNo = enrollment.getWaitingNo();
        //4.1 반려
        enrollment.setRejectReason(request.getReason());
        if (updateToCanceled(enrollment) == 0) {
            throw EnrollmentExceptions.invalidState(enrollmentId);
        }
        //4.2 빈자리 정리와 대기자 승급
        releaseSeat(courseClass, from, waitingNo);

        //5. 응답 생성 및 반환
        return toStatusResponse(enrollment);
    }

    /** 신청, 대기, 수강 중인 건을 운영자가 사유와 함께 취소한다. 진도와 제출 같은 학습 기록은 남긴다. */
    @RequirePermission(Permissions.ENROLLMENT_CANCEL)
    public EnrollmentStatusResponse forceCancel(@NotNull UUID enrollmentId,
            @Valid EnrollmentForceCancelRequest request) {
        //1. 조회 및 접근 제어
        EnrollmentEntity enrollment = findEnrollmentOrThrow(enrollmentId);
        if (!accessChecker.canManage(enrollment)) {
            throw EnrollmentExceptions.notFound(enrollmentId);
        }

        //2. 차수 잠금. 잠금을 기다리는 동안 변경된 상태로 판단하도록 수강 건을 다시 조회한다
        ClassEntity courseClass = classMapper.selectByIdForUpdate(enrollment.getClassId());
        enrollment = findEnrollmentOrThrow(enrollmentId);

        //3. 요청 검증
        if (!ACTIVE.contains(enrollment.getStatus())) {
            throw EnrollmentExceptions.invalidState(enrollmentId);
        }

        //4. 수정
        EnrollmentStatus from = enrollment.getStatus();
        Integer waitingNo = enrollment.getWaitingNo();
        //4.1 취소
        enrollment.setCancelReason(request.getReason());
        enrollment.setCanceledBy(CanceledBy.MANAGER);
        if (updateToCanceled(enrollment) == 0) {
            throw EnrollmentExceptions.invalidState(enrollmentId);
        }
        //4.2 빈자리 정리와 대기자 승급
        releaseSeat(courseClass, from, waitingNo);

        //5. 응답 생성 및 반환
        return toStatusResponse(enrollment);
    }

    private int updateToCanceled(EnrollmentEntity enrollment) {
        EnrollmentStatus from = enrollment.getStatus();
        Instant now = Instant.now();
        enrollment.setStatus(EnrollmentStatus.CANCELED);
        enrollment.setWaitingNo(null);
        enrollment.setCanceledAt(now);
        enrollment.setUpdatedAt(now);
        return enrollmentMapper.update(enrollment, from);
    }

    /**
     * 취소된 수강 건이 차지하던 자리를 정리한다. 대기였으면 뒤의 대기자를 당긴다. 정원을 차지했으면 대기 1순위가 그 자리에 신청 상태로
     * 승급하고, 대기자가 없으면 점유 인원이 줄어든다. 차수 행을 잠근 뒤에 부른다.
     *
     * @param from      취소되기 전의 상태
     * @param waitingNo 취소되기 전의 대기 순번
     */
    private void releaseSeat(ClassEntity courseClass, EnrollmentStatus from, Integer waitingNo) {
        UUID classId = courseClass.getId();
        if (from == EnrollmentStatus.WAITING) {
            enrollmentMapper.updateWaitingNos(classId, waitingNo, Instant.now());
            return;
        }
        EnrollmentEntity first = enrollmentMapper.selectFirstWaiting(classId);
        if (first == null) {
            classMapper.updateEnrolledCount(classId, courseClass.getEnrolledCount() - 1);
            return;
        }
        // 한 자리가 비고 승급한 사람이 그 자리를 차지하므로 점유 인원은 그대로이다
        int promotedNo = first.getWaitingNo();
        first.setStatus(EnrollmentStatus.APPLIED);
        first.setWaitingNo(null);
        first.setUpdatedAt(Instant.now());
        enrollmentMapper.update(first, EnrollmentStatus.WAITING);
        enrollmentMapper.updateWaitingNos(classId, promotedNo, Instant.now());
    }

    private static EnrollmentStatusResponse toStatusResponse(EnrollmentEntity enrollment) {
        EnrollmentStatusResponse response = new EnrollmentStatusResponse();
        response.setEnrollmentId(enrollment.getId());
        response.setStatus(enrollment.getStatus());
        return response;
    }

    // ---------- 시스템 처리 ----------

    /**
     * 수료 판정에 쓰는 수강 건의 진도율과 그 차수의 수료 기준(과정 종류, 최소 진도율)을 조회한다. 누구의 수강 건인지는 확인하지 않는다.
     */
    @RequireSystem
    @Transactional(readOnly = true)
    public EnrollmentProgressResponse getProgress(@NotNull UUID enrollmentId) {
        //1. 조회
        EnrollmentEntity enrollment = findEnrollmentOrThrow(enrollmentId);
        ClassEntity courseClass = classMapper.selectById(enrollment.getClassId());

        //2. 응답 생성 및 반환
        return toProgressResponse(enrollment, courseClass);
    }

    private static EnrollmentProgressResponse toProgressResponse(EnrollmentEntity enrollment,
            ClassEntity courseClass) {
        EnrollmentProgressResponse response = new EnrollmentProgressResponse();
        response.setEnrollmentId(enrollment.getId());
        response.setProgressRate(enrollment.getProgressRate());
        response.setCourseType(courseClass.getCourseType());
        response.setMinProgressRate(courseClass.getMinProgressRate());
        return response;
    }

    /**
     * 수강 중인 건을 수료로 변경한다. 수료 조건을 모두 충족했는지는 부르는 쪽(completion)이 확인한다. 수강 중이 아니거나 다른 요청이
     * 먼저 상태를 변경했으면 변경하지 않고 넘어간다.
     */
    @RequireSystem
    public void complete(@NotNull UUID enrollmentId) {
        //1. 조회
        EnrollmentEntity enrollment = enrollmentMapper.selectById(enrollmentId);
        if (enrollment == null || !enrollment.isEnrolled()) {
            return;
        }

        //2. 수정
        Instant now = Instant.now();
        enrollment.setStatus(EnrollmentStatus.COMPLETED);
        enrollment.setCompleted(true);
        enrollment.setCompletedAt(now);
        enrollment.setUpdatedAt(now);
        enrollmentMapper.update(enrollment, EnrollmentStatus.ENROLLED);
    }

    /** 학습 종료일이 지난 차수의 수강 중인 건을 만료로 변경하고 변경한 건수를 반환한다. 수료한 건은 변경하지 않는다. */
    @RequireSystem
    public int expire(@NotNull LocalDate today) {
        return enrollmentMapper.updateExpired(today, Instant.now());
    }

    // ---------- 내부 ----------

    private ClassEntity findClassOrThrow(UUID classId) {
        ClassEntity courseClass = classMapper.selectById(classId);
        if (courseClass == null) {
            throw ClassExceptions.notFound(classId);
        }
        return courseClass;
    }

    private EnrollmentEntity findEnrollmentOrThrow(UUID enrollmentId) {
        EnrollmentEntity enrollment = enrollmentMapper.selectById(enrollmentId);
        if (enrollment == null) {
            throw EnrollmentExceptions.notFound(enrollmentId);
        }
        return enrollment;
    }

    private static EnrollmentResponse toResponse(EnrollmentOverviewEntity enrollment) {
        EnrollmentResponse response = new EnrollmentResponse();
        response.setId(enrollment.getId());
        response.setUserId(enrollment.getUserId());
        response.setUserName(enrollment.getUserName());
        response.setEmail(enrollment.getEmail());
        response.setClassId(enrollment.getClassId());
        response.setClassTitle(enrollment.getClassTitle());
        response.setStatus(enrollment.getStatus());
        response.setWaitingNo(enrollment.getWaitingNo());
        response.setAppliedAt(enrollment.getAppliedAt());
        response.setApprovedAt(enrollment.getApprovedAt());
        response.setStartDate(enrollment.getStartDate());
        response.setEndDate(enrollment.getEndDate());
        response.setProgressRate(enrollment.getProgressRate());
        response.setCompletedLessons(enrollment.getCompletedLessons());
        response.setTotalLessons(enrollment.getTotalLessons());
        response.setAssignmentDone(enrollment.getAssignmentDone());
        response.setAssignmentTotal(enrollment.getAssignmentTotal());
        response.setExamPassed(enrollment.getExamPassed());
        response.setExamTotal(enrollment.getExamTotal());
        response.setSurveyDone(enrollment.getSurveyDone());
        response.setSurveyTotal(enrollment.getSurveyTotal());
        response.setCompleted(enrollment.isCompleted());
        response.setCanCancel(enrollment.getStatus() == EnrollmentStatus.APPLIED
                || enrollment.getStatus() == EnrollmentStatus.WAITING);
        return response;
    }
}
