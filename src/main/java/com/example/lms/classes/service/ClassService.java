package com.example.lms.classes.service;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import com.example.lms.classes.common.ClassCreatedEvent;
import com.example.lms.classes.common.ClassExceptions;
import com.example.lms.classes.common.ClassPermissions;
import com.example.lms.classes.repository.ClassMapper;
import com.example.lms.classes.repository.EnrollmentMapper;
import com.example.lms.classes.repository.LessonMapper;
import com.example.lms.classes.repository.dto.ClassCopiedCountsEntity;
import com.example.lms.classes.repository.dto.ClassEntity;
import com.example.lms.classes.repository.dto.ClassExportEntity;
import com.example.lms.classes.repository.dto.ClassOverviewEntity;
import com.example.lms.classes.repository.dto.ClassQueryCriteria;
import com.example.lms.classes.repository.dto.ClassStaffEntity;
import com.example.lms.classes.repository.dto.ClassStaffRole;
import com.example.lms.classes.repository.dto.ClassStatus;
import com.example.lms.classes.repository.dto.LessonEntity;
import com.example.lms.classes.service.dto.ClassAssignRequest;
import com.example.lms.classes.service.dto.ClassAssigneesResponse;
import com.example.lms.classes.service.dto.ClassAssigneesResponse.Assignee;
import com.example.lms.classes.service.dto.ClassCopiedResponse;
import com.example.lms.classes.service.dto.ClassCreateRequest;
import com.example.lms.classes.service.dto.ClassExportRequest;
import com.example.lms.classes.service.dto.ClassResponse;
import com.example.lms.classes.service.dto.ClassResponse.StaffSummary;
import com.example.lms.classes.service.dto.ClassSearchRequest;
import com.example.lms.classes.service.dto.ClassSort;
import com.example.lms.classes.service.dto.ClassStatusResponse;
import com.example.lms.classes.service.dto.ClassUpdateRequest;
import com.example.lms.classes.service.dto.ClassWarning;
import com.example.lms.common.file.CsvUtil;
import com.example.lms.common.file.ExportFile;
import com.example.lms.common.paging.PageQuery;
import com.example.lms.common.paging.PageResponse;
import com.example.lms.common.web.RequestContextUtil;
import com.example.lms.course.repository.dto.CourseStatus;
import com.example.lms.course.service.CourseService;
import com.example.lms.course.service.dto.CourseLessonResponse;
import com.example.lms.course.service.dto.CourseResponse;
import com.example.lms.identity.service.UserService;
import com.example.lms.security.RequirePermission;
import com.example.lms.security.Roles;
import com.example.lms.security.UserContextUtil;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;

/**
 * 차수. 과정으로 차수를 개설하고 조회, 수정, 오픈, 마감하고 담당자를 지정한다. 다른 모듈이 담당 범위를 판단할 때 묻는 메서드도
 * 있다. 담당자가 어떻게 저장되어 있는지는 차수 모듈만 안다. 운영자와 강사는 차수마다 여러 명일 수 있다. 차시는
 * {@link LessonService}가, 수강 신청과 승인은 {@link EnrollmentService}가 맡는다.
 */
@Service
@Validated
@RequiredArgsConstructor
@Transactional
public class ClassService {

    private static final List<String> EXPORT_HEADER = List.of("id", "title", "cohortName", "status", "applyStartAt",
            "applyEndAt", "startDate", "endDate", "capacity", "enrolledCount", "waitingCount", "operators",
            "instructors");

    private final ClassMapper classMapper;
    private final LessonMapper lessonMapper;
    private final EnrollmentMapper enrollmentMapper;
    private final ClassAccessChecker accessChecker;
    private final CourseService courseService;
    private final UserService userService;
    private final ApplicationEventPublisher eventPublisher;

    /** 과정 총괄 관리자는 모든 차수를, 그 밖의 사용자는 준비 상태가 아닌 차수와 담당하는 차수를 조회한다. */
    @RequirePermission(ClassPermissions.READ)
    @Transactional(readOnly = true)
    public PageResponse<ClassResponse> search(@Valid ClassSearchRequest request) {
        //1. 조회 및 접근 제어
        ClassQueryCriteria queryCriteria = createQueryCriteria(request);
        List<ClassOverviewEntity> classes = classMapper.selectList(queryCriteria);
        long total = classMapper.selectCount(queryCriteria);

        //2. 응답 생성 및 반환
        List<ClassResponse> responses = toResponses(classes);
        return PageResponse.of(responses, queryCriteria.getPage(), total);
    }

    private ClassQueryCriteria createQueryCriteria(ClassSearchRequest request) {
        UUID currentUserId = UserContextUtil.getCurrentUserId();
        ClassQueryCriteria queryCriteria = new ClassQueryCriteria();
        queryCriteria.setCurrentUserId(currentUserId);
        queryCriteria.setNow(Instant.now());
        queryCriteria.setKeyword(request.getKeyword());
        queryCriteria.setStatus(request.getStatus());
        queryCriteria.setCourseId(request.getCourseId());
        queryCriteria.setApplyStatus(request.getApplyStatus());
        queryCriteria.setPage(PageQuery.of(request.getPage(), request.getSize(), ClassSort.class, request.getSort()));

        if (!accessChecker.isCourseManager()) {
            queryCriteria.setVisibleUserId(currentUserId);
        }
        if (request.isMine()) {
            queryCriteria.setStaffUserId(currentUserId);
        }
        return queryCriteria;
    }

    /** 과정 총괄 관리자는 모든 차수를, 그 밖의 사용자는 담당하는 차수만 생성 일시의 최신순으로 추출한다. */
    @RequirePermission(ClassPermissions.EXPORT)
    @Transactional(readOnly = true)
    public ExportFile export(@Valid ClassExportRequest request) {
        //1. 조회 및 접근 제어
        List<ClassExportEntity> classes = classMapper.selectExportList(createQueryCriteria(request));

        //2. 파일 생성 및 반환
        List<List<Object>> rows = classes.stream().map(ClassService::toExportRow).toList();
        return CsvUtil.toExportFile(request.getFormat(), "classes", EXPORT_HEADER, rows);
    }

    /** 상한을 초과했는지 확인할 수 있도록 상한보다 한 건 많게 조회한다. */
    private ClassQueryCriteria createQueryCriteria(ClassExportRequest request) {
        UUID currentUserId = UserContextUtil.getCurrentUserId();
        ClassQueryCriteria queryCriteria = new ClassQueryCriteria();
        queryCriteria.setCurrentUserId(currentUserId);
        queryCriteria.setNow(Instant.now());
        queryCriteria.setKeyword(request.getKeyword());
        queryCriteria.setStatus(request.getStatus());
        queryCriteria.setCourseId(request.getCourseId());
        queryCriteria.setApplyStatus(request.getApplyStatus());
        queryCriteria.setPage(PageQuery.of(0, ExportFile.MAX_ROWS + 1, ClassSort.class, null));

        if (request.isMine() || !accessChecker.isCourseManager()) {
            queryCriteria.setStaffUserId(currentUserId);
        }
        return queryCriteria;
    }

    /** {@link #EXPORT_HEADER}와 같은 순서의 값. */
    private static List<Object> toExportRow(ClassExportEntity courseClass) {
        return Arrays.asList(courseClass.getId(), courseClass.getTitle(), courseClass.getCohortName(),
                courseClass.getStatus(), courseClass.getApplyStartAt(), courseClass.getApplyEndAt(),
                courseClass.getStartDate(), courseClass.getEndDate(), courseClass.getCapacity(),
                courseClass.getEnrolledCount(), courseClass.getWaitingCount(), courseClass.getOperatorNames(),
                courseClass.getInstructorNames());
    }

    @RequirePermission(ClassPermissions.READ)
    @Transactional(readOnly = true)
    public ClassResponse get(@NotNull UUID classId) {
        //1. 조회 및 접근 제어
        ClassEntity courseClass = findClassOrThrow(classId);
        if (!accessChecker.canRead(courseClass)) {
            throw ClassExceptions.notFound(classId);
        }

        //2. 응답 생성 및 반환
        return findResponse(classId);
    }

    /**
     * 과정의 현재 버전으로 준비 상태의 차수를 개설하고 과정의 커리큘럼을 복제한다. 복제한 뒤 차수의 커리큘럼은 과정과 독립이다. 차시는
     * 여기서 복제하고, 과제와 시험, 설문은 그 데이터를 가진 모듈이 이벤트를 받아 같은 트랜잭션에서 복제한다.
     */
    @RequirePermission(ClassPermissions.CREATE)
    public ClassResponse create(@Valid ClassCreateRequest request) {
        //1. 접근 제어
        if (!accessChecker.canCreate()) {
            throw ClassExceptions.createForbidden();
        }

        //2. 요청 검증
        //2.1 신청 종료 일시와 학습 종료일 확인
        if (isAfterEndDate(request.getApplyEndAt(), request.getEndDate())) {
            throw ClassExceptions.applyEndAfterEndDate(request.getEndDate());
        }
        //2.2 과정의 상태 확인. 과정이 없으면 과정 Service가 오류를 반환한다
        CourseResponse course = courseService.get(request.getCourseId());
        if (course.getStatus() != CourseStatus.ACTIVE) {
            throw ClassExceptions.courseDeprecated(course.getId());
        }
        //2.3 담당자 확인
        checkAssignees(ClassStaffRole.OPERATOR, request.getOperatorIds());
        checkAssignees(ClassStaffRole.INSTRUCTOR, request.getInstructorIds());

        //3. 생성
        //3.1 차수 생성
        ClassEntity courseClass = insert(request, course);
        //3.2 담당자 지정
        request.getOperatorIds().forEach(id -> insertStaff(courseClass.getId(), id, ClassStaffRole.OPERATOR));
        request.getInstructorIds().forEach(id -> insertStaff(courseClass.getId(), id, ClassStaffRole.INSTRUCTOR));
        //3.3 차시 복제
        course.getLessons().forEach(lesson -> insertLesson(courseClass.getId(), lesson));

        //4. 과제, 시험, 설문 복제 요청
        eventPublisher.publishEvent(new ClassCreatedEvent(courseClass.getId(), course.getId()));

        //5. 응답 생성 및 반환
        ClassResponse response = findResponse(courseClass.getId());
        response.setCopied(toCopiedResponse(classMapper.selectCopiedCounts(courseClass.getId())));
        return response;
    }

    private ClassEntity insert(ClassCreateRequest request, CourseResponse course) {
        ClassEntity courseClass = new ClassEntity();
        courseClass.setCourseId(course.getId());
        courseClass.setCourseVersion(course.getVersionNo());
        courseClass.setCohortName(request.getCohortName().trim());
        courseClass.setTitle(request.getTitle().trim());
        courseClass.setDescription(request.getDescription());
        courseClass.setApplyStartAt(request.getApplyStartAt());
        courseClass.setApplyEndAt(request.getApplyEndAt());
        courseClass.setCapacity(request.getCapacity());
        courseClass.setMinProgressRate(request.getMinProgressRate() == null ? course.getDefaultMinProgressRate()
                : request.getMinProgressRate());
        courseClass.setStartDate(request.getStartDate());
        courseClass.setEndDate(request.getEndDate());
        courseClass.setCreatedBy(UserContextUtil.getCurrentUserId());
        classMapper.insert(courseClass);
        return courseClass;
    }

    private void insertLesson(UUID classId, CourseLessonResponse source) {
        LessonEntity lesson = new LessonEntity();
        lesson.setClassId(classId);
        lesson.setTitle(source.getTitle());
        lesson.setSortOrder(source.getSortOrder());
        lesson.setDurationSec(source.getDurationSec());
        lesson.setContentUrl(source.getContentUrl());
        lessonMapper.insert(lesson);
    }

    /** 준비 상태이면 모든 필드를, 모집 중이면 과정명, 설명, 신청 종료 일시, 정원, 학습 종료일만 변경할 수 있다. */
    @RequirePermission(ClassPermissions.UPDATE)
    public ClassResponse update(@NotNull UUID classId, @Valid ClassUpdateRequest request) {
        //1. 조회 및 접근 제어
        ClassEntity courseClass = findClassOrThrow(classId);
        if (!accessChecker.canWrite(courseClass)) {
            throw ClassExceptions.notFound(classId);
        }

        //2. 요청 검증
        if (courseClass.isClosed()) {
            throw ClassExceptions.invalidState(classId);
        }
        if (isAfterEndDate(request.getApplyEndAt(), request.getEndDate())) {
            throw ClassExceptions.applyEndAfterEndDate(request.getEndDate());
        }
        if (courseClass.isOpen()) {
            checkOpenClassUpdate(request, courseClass);
        }
        if (request.getCapacity() < courseClass.getEnrolledCount()) {
            throw ClassExceptions.capacityBelowEnrolled(request.getCapacity(), courseClass.getEnrolledCount());
        }

        //3. 수정
        if (update(request, courseClass) == 0) {
            throw ClassExceptions.invalidState(classId);
        }

        //4. 응답 생성 및 반환
        return findResponse(classId);
    }

    /** 모집 중인 차수의 수정 규칙. 변경할 수 없는 필드도 지금과 같은 값이면 허용한다. 신청 종료 일시와 학습 종료일은 연장만 할 수 있다. */
    private static void checkOpenClassUpdate(ClassUpdateRequest request, ClassEntity courseClass) {
        if (!request.getCohortName().trim().equals(courseClass.getCohortName())) {
            throw ClassExceptions.notEditable("cohortName", request.getCohortName());
        }
        if (!request.getApplyStartAt().equals(courseClass.getApplyStartAt())) {
            throw ClassExceptions.notEditable("applyStartAt", request.getApplyStartAt());
        }
        if (!request.getStartDate().equals(courseClass.getStartDate())) {
            throw ClassExceptions.notEditable("startDate", request.getStartDate());
        }
        if (request.getMinProgressRate().compareTo(courseClass.getMinProgressRate()) != 0) {
            throw ClassExceptions.notEditable("minProgressRate", request.getMinProgressRate());
        }
        if (request.getApplyEndAt().isBefore(courseClass.getApplyEndAt())) {
            throw ClassExceptions.applyEndShortened(request.getApplyEndAt(), courseClass.getApplyEndAt());
        }
        if (request.getEndDate().isBefore(courseClass.getEndDate())) {
            throw ClassExceptions.endDateShortened(request.getEndDate(), courseClass.getEndDate());
        }
    }

    private int update(ClassUpdateRequest request, ClassEntity courseClass) {
        courseClass.setCohortName(request.getCohortName().trim());
        courseClass.setTitle(request.getTitle().trim());
        courseClass.setDescription(request.getDescription());
        courseClass.setApplyStartAt(request.getApplyStartAt());
        courseClass.setApplyEndAt(request.getApplyEndAt());
        courseClass.setCapacity(request.getCapacity());
        courseClass.setMinProgressRate(request.getMinProgressRate());
        courseClass.setStartDate(request.getStartDate());
        courseClass.setEndDate(request.getEndDate());
        courseClass.setUpdatedAt(Instant.now());
        return classMapper.update(courseClass, courseClass.getStatus());
    }

    /** 신청 종료 일시가 학습 종료일이 끝난 뒤인가. 학습 종료일은 요청의 시간대의 날짜로 해석한다. */
    private static boolean isAfterEndDate(Instant applyEndAt, LocalDate endDate) {
        Instant nextDay = endDate.plusDays(1).atStartOfDay(RequestContextUtil.getTimeZone()).toInstant();
        return !applyEndAt.isBefore(nextDay);
    }

    /** 차시가 있고 신청 기간이 끝나지 않은 준비 상태의 차수만 오픈할 수 있다. 강사가 없으면 경고를 응답한다. */
    @RequirePermission(ClassPermissions.OPEN)
    public ClassStatusResponse open(@NotNull UUID classId) {
        //1. 조회 및 접근 제어
        ClassEntity courseClass = findClassOrThrow(classId);
        if (!accessChecker.canWrite(courseClass)) {
            throw ClassExceptions.notFound(classId);
        }

        //2. 요청 검증
        if (!courseClass.isDraft()) {
            throw ClassExceptions.invalidState(classId);
        }
        if (lessonMapper.selectCountByClassId(classId) == 0) {
            throw ClassExceptions.invalidState(classId);
        }
        if (!Instant.now().isBefore(courseClass.getApplyEndAt())) {
            throw ClassExceptions.invalidState(classId);
        }

        //3. 수정
        if (updateStatus(courseClass, ClassStatus.OPEN) == 0) {
            throw ClassExceptions.invalidState(classId);
        }

        //4. 응답 생성 및 반환
        boolean instructorAssigned = classMapper.selectStaffsByClassIds(List.of(classId)).stream()
                .anyMatch(staff -> staff.getStaffRole() == ClassStaffRole.INSTRUCTOR);
        return toStatusResponse(courseClass,
                instructorAssigned ? List.of() : List.of(ClassWarning.INSTRUCTOR_NOT_ASSIGNED));
    }

    /** 신규 신청만 막는다. 수강 중인 학습은 학습 종료일까지 유지되고, 남은 신청과 대기는 운영자가 계속 처리한다. */
    @RequirePermission(ClassPermissions.CLOSE)
    public ClassStatusResponse close(@NotNull UUID classId) {
        //1. 조회 및 접근 제어
        ClassEntity courseClass = findClassOrThrow(classId);
        if (!accessChecker.canWrite(courseClass)) {
            throw ClassExceptions.notFound(classId);
        }

        //2. 요청 검증
        if (!courseClass.isOpen()) {
            throw ClassExceptions.invalidState(classId);
        }

        //3. 수정
        if (updateStatus(courseClass, ClassStatus.CLOSED) == 0) {
            throw ClassExceptions.invalidState(classId);
        }

        //4. 응답 생성 및 반환
        return toStatusResponse(courseClass, enrollmentMapper.existsPending(classId)
                ? List.of(ClassWarning.PENDING_ENROLLMENTS_EXIST) : List.of());
    }

    private int updateStatus(ClassEntity courseClass, ClassStatus to) {
        ClassStatus from = courseClass.getStatus();
        courseClass.setStatus(to);
        courseClass.setUpdatedAt(Instant.now());
        return classMapper.update(courseClass, from);
    }

    private static ClassStatusResponse toStatusResponse(ClassEntity courseClass, List<ClassWarning> warnings) {
        ClassStatusResponse response = new ClassStatusResponse();
        response.setClassId(courseClass.getId());
        response.setStatus(courseClass.getStatus());
        response.setWarnings(warnings);
        return response;
    }

    /** 전체 교체이다. 빈 목록이면 그 자리의 담당자를 모두 해제한다. 이미 지정된 담당자는 지정 일시와 지정한 사용자를 유지한다. */
    @RequirePermission(ClassPermissions.ASSIGN)
    public ClassAssigneesResponse assign(@NotNull UUID classId, @Valid ClassAssignRequest request) {
        //1. 조회 및 접근 제어
        ClassEntity courseClass = findClassOrThrow(classId);
        if (!accessChecker.canAssign(courseClass)) {
            throw ClassExceptions.notFound(classId);
        }

        //2. 요청 검증
        checkAssignees(ClassStaffRole.OPERATOR, request.getOperatorIds());
        checkAssignees(ClassStaffRole.INSTRUCTOR, request.getInstructorIds());

        //3. 수정
        List<ClassStaffEntity> before = classMapper.selectStaffsByClassIds(List.of(classId));
        replaceStaffs(classId, ClassStaffRole.OPERATOR, before, request.getOperatorIds());
        replaceStaffs(classId, ClassStaffRole.INSTRUCTOR, before, request.getInstructorIds());

        //4. 응답 생성 및 반환
        return toAssigneesResponse(classId, classMapper.selectStaffsByClassIds(List.of(classId)));
    }

    /** 빠진 담당자만 해제하고 새 담당자만 지정한다. */
    private void replaceStaffs(UUID classId, ClassStaffRole staffRole, List<ClassStaffEntity> staffs,
            List<UUID> userIds) {
        Set<UUID> before = staffs.stream()
                .filter(staff -> staff.getStaffRole() == staffRole)
                .map(ClassStaffEntity::getUserId)
                .collect(Collectors.toSet());
        before.stream().filter(id -> !userIds.contains(id))
                .forEach(id -> classMapper.deleteStaff(classId, id, staffRole));
        userIds.stream().filter(id -> !before.contains(id)).forEach(id -> insertStaff(classId, id, staffRole));
    }

    private void insertStaff(UUID classId, UUID userId, ClassStaffRole staffRole) {
        ClassStaffEntity staff = new ClassStaffEntity();
        staff.setClassId(classId);
        staff.setUserId(userId);
        staff.setStaffRole(staffRole);
        staff.setAssignedBy(UserContextUtil.getCurrentUserId());
        classMapper.insertStaff(staff);
    }

    /** 담당자는 그 자리에 필요한 역할을 가진 활성 사용자여야 하고 같은 목록 안에서 중복될 수 없다. */
    private void checkAssignees(ClassStaffRole staffRole, List<UUID> userIds) {
        if (new HashSet<>(userIds).size() != userIds.size()) {
            throw ClassExceptions.duplicateAssignees(staffRole, userIds);
        }
        String roleCode = staffRole == ClassStaffRole.OPERATOR ? Roles.COURSE_OPERATOR : Roles.COURSE_INSTRUCTOR;
        if (!userIds.stream().allMatch(id -> id != null && userService.isAssignable(id, roleCode))) {
            throw ClassExceptions.invalidAssignees(staffRole, userIds);
        }
    }

    private static ClassAssigneesResponse toAssigneesResponse(UUID classId, List<ClassStaffEntity> staffs) {
        ClassAssigneesResponse response = new ClassAssigneesResponse();
        response.setClassId(classId);
        response.setOperators(toAssignees(staffs, ClassStaffRole.OPERATOR));
        response.setInstructors(toAssignees(staffs, ClassStaffRole.INSTRUCTOR));
        return response;
    }

    private static List<Assignee> toAssignees(List<ClassStaffEntity> staffs, ClassStaffRole staffRole) {
        return staffs.stream()
                .filter(staff -> staff.getStaffRole() == staffRole)
                .map(ClassService::toAssignee)
                .toList();
    }

    private static Assignee toAssignee(ClassStaffEntity staff) {
        Assignee assignee = new Assignee();
        assignee.setUserId(staff.getUserId());
        assignee.setName(staff.getUserName());
        assignee.setEmail(staff.getUserEmail());
        return assignee;
    }

    /**
     * 이 사용자가 이 차수의 운영자로 지정되어 있는가. 다른 모듈이 담당 범위를 판단할 때 쓴다. 차수의 담당자가 어떻게 저장되어
     * 있는지는 차수 모듈만 안다. 판단만 답하며, 아닐 때 어떻게 응답할지는 묻는 쪽이 정한다. 차수가 없을 때도 false이다.
     */
    @RequirePermission(ClassPermissions.READ)
    @Transactional(readOnly = true)
    public boolean isOperator(@NotNull UUID classId, @NotNull UUID userId) {
        return classMapper.existsStaff(classId, userId, ClassStaffRole.OPERATOR);
    }

    /** 이 사용자가 이 차수의 강사로 지정되어 있는가. 쓰는 방법은 {@link #isOperator}와 같다. */
    @RequirePermission(ClassPermissions.READ)
    @Transactional(readOnly = true)
    public boolean isInstructor(@NotNull UUID classId, @NotNull UUID userId) {
        return classMapper.existsStaff(classId, userId, ClassStaffRole.INSTRUCTOR);
    }

    /** 이 사용자가 이 차수의 담당자(운영자 또는 강사)로 지정되어 있는가. 쓰는 방법은 {@link #isOperator}와 같다. */
    @RequirePermission(ClassPermissions.READ)
    @Transactional(readOnly = true)
    public boolean isStaff(@NotNull UUID classId, @NotNull UUID userId) {
        return classMapper.existsStaff(classId, userId, ClassStaffRole.OPERATOR)
                || classMapper.existsStaff(classId, userId, ClassStaffRole.INSTRUCTOR);
    }

    private ClassEntity findClassOrThrow(UUID classId) {
        ClassEntity courseClass = classMapper.selectById(classId);
        if (courseClass == null) {
            throw ClassExceptions.notFound(classId);
        }
        return courseClass;
    }

    /** 응답에는 집계 값과 현재 사용자의 신청 상태가 있으므로 저장한 뒤에도 다시 조회해 생성한다. */
    private ClassResponse findResponse(UUID classId) {
        ClassOverviewEntity courseClass = classMapper.selectOverviewById(classId, UserContextUtil.getCurrentUserId(),
                Instant.now());
        return toResponse(courseClass, classMapper.selectStaffsByClassIds(List.of(classId)));
    }

    /** 차수마다 담당자를 함께 담는다. 담당자는 차수의 수와 관계없이 한 번에 조회한다. */
    private List<ClassResponse> toResponses(List<ClassOverviewEntity> classes) {
        if (classes.isEmpty()) {
            return List.of();
        }
        List<UUID> classIds = classes.stream().map(ClassOverviewEntity::getId).toList();
        Map<UUID, List<ClassStaffEntity>> staffsByClassId = classMapper.selectStaffsByClassIds(classIds).stream()
                .collect(Collectors.groupingBy(ClassStaffEntity::getClassId));
        return classes.stream()
                .map(courseClass -> toResponse(courseClass,
                        staffsByClassId.getOrDefault(courseClass.getId(), List.of())))
                .toList();
    }

    private static ClassResponse toResponse(ClassOverviewEntity courseClass, List<ClassStaffEntity> staffs) {
        ClassResponse response = new ClassResponse();
        response.setId(courseClass.getId());
        response.setCourseId(courseClass.getCourseId());
        response.setCourseVersion(courseClass.getCourseVersion());
        response.setTitle(courseClass.getTitle());
        response.setCohortName(courseClass.getCohortName());
        response.setDescription(courseClass.getDescription());
        response.setStatus(courseClass.getStatus());
        response.setApplyStartAt(courseClass.getApplyStartAt());
        response.setApplyEndAt(courseClass.getApplyEndAt());
        response.setStartDate(courseClass.getStartDate());
        response.setEndDate(courseClass.getEndDate());
        response.setCapacity(courseClass.getCapacity());
        response.setEnrolledCount(courseClass.getEnrolledCount());
        response.setWaitingCount(courseClass.getWaitingCount());
        response.setMinProgressRate(courseClass.getMinProgressRate());
        response.setLessonCount(courseClass.getLessonCount());
        response.setOperators(toStaffSummaries(staffs, ClassStaffRole.OPERATOR));
        response.setInstructors(toStaffSummaries(staffs, ClassStaffRole.INSTRUCTOR));
        response.setCreatedBy(courseClass.getCreatedBy());
        response.setApplyStatus(courseClass.getApplyStatus());
        response.setMyEnrollmentStatus(courseClass.getMyEnrollmentStatus());
        return response;
    }

    private static List<StaffSummary> toStaffSummaries(List<ClassStaffEntity> staffs, ClassStaffRole staffRole) {
        return staffs.stream()
                .filter(staff -> staff.getStaffRole() == staffRole)
                .map(ClassService::toStaffSummary)
                .toList();
    }

    private static StaffSummary toStaffSummary(ClassStaffEntity staff) {
        StaffSummary summary = new StaffSummary();
        summary.setUserId(staff.getUserId());
        summary.setName(staff.getUserName());
        return summary;
    }

    private static ClassCopiedResponse toCopiedResponse(ClassCopiedCountsEntity counts) {
        ClassCopiedResponse response = new ClassCopiedResponse();
        response.setLessons(counts.getLessons());
        response.setAssignments(counts.getAssignments());
        response.setExams(counts.getExams());
        response.setExamQuestions(counts.getExamQuestions());
        response.setSurveys(counts.getSurveys());
        response.setSurveyQuestions(counts.getSurveyQuestions());
        return response;
    }
}
