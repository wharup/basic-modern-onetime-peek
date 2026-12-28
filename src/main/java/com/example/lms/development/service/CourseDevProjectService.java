package com.example.lms.development.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import com.example.lms.common.error.ApiException.FieldViolation;
import com.example.lms.common.error.CommonErrorCode;
import com.example.lms.common.paging.PageQuery;
import com.example.lms.common.paging.PageResponse;
import com.example.lms.common.util.JsonUtil;
import com.example.lms.common.util.UuidV7;
import com.example.lms.course.common.QuestionValidator;
import com.example.lms.course.repository.dto.CourseStatus;
import com.example.lms.course.repository.dto.CourseType;
import com.example.lms.course.service.CourseChecker;
import com.example.lms.course.service.CourseService;
import com.example.lms.course.service.dto.CourseAssignmentResponse;
import com.example.lms.course.service.dto.CourseContent;
import com.example.lms.course.service.dto.CourseExamQuestionResponse;
import com.example.lms.course.service.dto.CourseExamResponse;
import com.example.lms.course.service.dto.CourseLessonResponse;
import com.example.lms.course.service.dto.CoursePublishRequest;
import com.example.lms.course.service.dto.CoursePublishResponse;
import com.example.lms.course.service.dto.CourseResponse;
import com.example.lms.course.service.dto.CourseSurveyQuestionResponse;
import com.example.lms.course.service.dto.CourseSurveyResponse;
import com.example.lms.development.common.CourseDevProjectExceptions;
import com.example.lms.development.repository.CourseDevProjectMapper;
import com.example.lms.development.repository.DevCurriculumMapper;
import com.example.lms.development.repository.dto.CourseDevProjectEntity;
import com.example.lms.development.repository.dto.CourseDevProjectQueryCriteria;
import com.example.lms.development.repository.dto.DevAssignmentEntity;
import com.example.lms.development.repository.dto.DevCourseEntity;
import com.example.lms.development.repository.dto.DevCurriculumCountsEntity;
import com.example.lms.development.repository.dto.DevExamEntity;
import com.example.lms.development.repository.dto.DevExamQuestionEntity;
import com.example.lms.development.repository.dto.DevLessonEntity;
import com.example.lms.development.repository.dto.DevProjectStatus;
import com.example.lms.development.repository.dto.DevSurveyEntity;
import com.example.lms.development.repository.dto.DevSurveyQuestionEntity;
import com.example.lms.development.service.dto.CourseDevProjectApproveRequest;
import com.example.lms.development.service.dto.CourseDevProjectAssignRequest;
import com.example.lms.development.service.dto.CourseDevProjectAssigneeResponse;
import com.example.lms.development.service.dto.CourseDevProjectCreateRequest;
import com.example.lms.development.service.dto.CourseDevProjectPublishRequest;
import com.example.lms.development.service.dto.CourseDevProjectRejectRequest;
import com.example.lms.development.service.dto.CourseDevProjectResponse;
import com.example.lms.development.service.dto.CourseDevProjectReviewResponse;
import com.example.lms.development.service.dto.CourseDevProjectSearchRequest;
import com.example.lms.development.service.dto.CourseDevProjectSort;
import com.example.lms.development.service.dto.CourseDevProjectSubmitResponse;
import com.example.lms.development.service.dto.CourseDevProjectUpdateRequest;
import com.example.lms.development.service.dto.DevCourseCreateRequest;
import com.example.lms.development.service.dto.DevCourseResponse;
import com.example.lms.development.service.dto.DevCourseUpdateRequest;
import com.example.lms.development.service.dto.DevCurriculumCountsResponse;
import com.example.lms.identity.service.UserChecker;
import com.example.lms.security.Permissions;
import com.example.lms.security.RequirePermission;
import com.example.lms.security.Roles;
import com.example.lms.security.UserContextUtil;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;

/**
 * 과정 개발 프로젝트. 프로젝트를 생성하고 담당자를 지정하며, 검수 요청과 승인, 반려를 거쳐 과정으로 등록한다. 프로젝트마다 하나인
 * 개발과정(dev_course)은 프로젝트와 함께 생성하고 수정한다. 커리큘럼의 항목은 {@link DevCurriculumService}가 다룬다.
 *
 * <p>검수 중(REVIEWING)이거나 승인된(APPROVED) 프로젝트는 잠겨 있어 수정하거나 삭제할 수 없다. 승인된 프로젝트의 내용을 변경하려면
 * 등록한 과정을 개정하는 새 프로젝트를 생성한다.
 */
@Service
@Validated
@RequiredArgsConstructor
@Transactional
public class CourseDevProjectService {

    private final CourseDevProjectMapper projectMapper;
    private final DevCurriculumMapper curriculumMapper;
    private final CourseService courseService;
    private final CourseChecker courseChecker;
    private final UserChecker userChecker;
    private final CourseDevProjectAccessChecker accessChecker;

    @RequirePermission(Permissions.DEV_PROJECT_READ)
    @Transactional(readOnly = true)
    public PageResponse<CourseDevProjectResponse> search(@Valid CourseDevProjectSearchRequest request) {
        //1. 조회 및 접근 제어
        CourseDevProjectQueryCriteria queryCriteria = createQueryCriteria(request);
        List<CourseDevProjectEntity> projects = projectMapper.selectList(queryCriteria);
        long total = projectMapper.selectCount(queryCriteria);

        //2. 응답 생성 및 반환
        List<CourseDevProjectResponse> responses = projects.stream()
                .map(CourseDevProjectService::toResponse)
                .toList();
        return PageResponse.of(responses, queryCriteria.getPage(), total);
    }

    /** 과정 개발 관리자가 아니면 과정 개발자로 지정된 프로젝트만 조회한다. */
    private CourseDevProjectQueryCriteria createQueryCriteria(CourseDevProjectSearchRequest request) {
        CourseDevProjectQueryCriteria queryCriteria = new CourseDevProjectQueryCriteria();
        if (!accessChecker.isCourseDevManager()) {
            queryCriteria.setDeveloperId(UserContextUtil.getCurrentUserId());
        }
        if (request.isMine()) {
            queryCriteria.setAssigneeId(UserContextUtil.getCurrentUserId());
        }
        queryCriteria.setStatuses(request.getStatus());
        queryCriteria.setKeyword(request.getKeyword());
        queryCriteria.setPage(PageQuery.of(request.getPage(), request.getSize(), CourseDevProjectSort.class,
                request.getSort()));
        return queryCriteria;
    }

    /** targetCourseId가 있으면 그 과정의 개정이다. 개정은 과정의 표준 구성을 복사한 상태로 시작한다. */
    @RequirePermission(Permissions.DEV_PROJECT_CREATE)
    public CourseDevProjectResponse create(@Valid CourseDevProjectCreateRequest request) {
        //1. 요청 검증
        String code = request.getCourse().getCode();
        UUID targetCourseId = request.getTargetCourseId();
        CourseResponse targetCourse = targetCourseId == null ? null : courseService.get(targetCourseId);
        //1.1 신규 개발이면 과정 코드의 중복 확인
        if (targetCourse == null && (courseChecker.isCodeUsed(code) || projectMapper.existsDevCourseByCode(code))) {
            throw CourseDevProjectExceptions.duplicateCode();
        }
        //1.2 개정이면 개정할 과정의 상태와 과정 코드 확인
        if (targetCourse != null && targetCourse.getStatus() == CourseStatus.DEPRECATED) {
            throw CourseDevProjectExceptions.targetCourseDeprecated(targetCourseId);
        }
        if (targetCourse != null && !targetCourse.getCode().equals(code)) {
            throw CourseDevProjectExceptions.courseCodeMismatch(code);
        }

        //2. 생성
        //2.1 프로젝트 생성
        CourseDevProjectEntity project = insert(request);
        //2.2 개발과정 생성. 개정이면 요청의 과정 종류를 쓰지 않고 개정할 과정의 종류를 따른다
        CourseType courseType = targetCourse == null ? request.getCourse().getCourseType()
                : targetCourse.getCourseType();
        DevCourseEntity devCourse = insertDevCourse(project.getId(), request.getCourse(), courseType);
        //2.3 개정이면 표준 구성 복사
        if (targetCourse != null) {
            copyStandardItems(devCourse.getId(), targetCourse);
        }

        //3. 응답 생성 및 반환. 담당자의 이름을 함께 조회한다
        return toResponse(projectMapper.selectById(project.getId()));
    }

    /** 과정 개발자가 생성하면 본인을 과정 개발자로 지정한다. 과정 개발 관리자가 생성하면 지정하지 않는다. */
    private CourseDevProjectEntity insert(CourseDevProjectCreateRequest request) {
        UUID currentUserId = UserContextUtil.getCurrentUserId();
        Instant now = Instant.now();
        CourseDevProjectEntity project = new CourseDevProjectEntity();
        project.setId(UuidV7.next());
        project.setTitle(request.getTitle().trim());
        project.setTargetCourseId(request.getTargetCourseId());
        if (accessChecker.isCourseDeveloper()) {
            project.setCourseDeveloperId(currentUserId);
        }
        project.setStatus(DevProjectStatus.DRAFT);
        project.setCreatedBy(currentUserId);
        project.setCreatedAt(now);
        project.setUpdatedAt(now);
        projectMapper.insert(project);
        return project;
    }

    private DevCourseEntity insertDevCourse(UUID projectId, DevCourseCreateRequest request, CourseType courseType) {
        Instant now = Instant.now();
        DevCourseEntity devCourse = new DevCourseEntity();
        devCourse.setId(UuidV7.next());
        devCourse.setProjectId(projectId);
        devCourse.setCode(request.getCode());
        devCourse.setTitle(request.getTitle().trim());
        devCourse.setObjective(request.getObjective());
        devCourse.setDescription(request.getDescription());
        devCourse.setCourseType(courseType);
        devCourse.setCreatedAt(now);
        devCourse.setUpdatedAt(now);
        projectMapper.insertDevCourse(devCourse);
        return devCourse;
    }

    /** 과정의 차시, 과제, 시험, 설문을 개발 커리큘럼의 항목으로 새로 저장한다. */
    private void copyStandardItems(UUID devCourseId, CourseResponse course) {
        course.getLessons().forEach(lesson -> copyLesson(devCourseId, lesson));
        course.getAssignments().forEach(assignment -> copyAssignment(devCourseId, assignment));
        course.getExams().forEach(exam -> copyExam(devCourseId, exam));
        course.getSurveys().forEach(survey -> copySurvey(devCourseId, survey));
    }

    private void copyLesson(UUID devCourseId, CourseLessonResponse source) {
        Instant now = Instant.now();
        DevLessonEntity lesson = new DevLessonEntity();
        lesson.setId(UuidV7.next());
        lesson.setDevCourseId(devCourseId);
        lesson.setTitle(source.getTitle());
        lesson.setSortOrder(source.getSortOrder());
        lesson.setDurationSec(source.getDurationSec());
        lesson.setContentUrl(source.getContentUrl());
        lesson.setCreatedAt(now);
        lesson.setUpdatedAt(now);
        curriculumMapper.insertLesson(lesson);
    }

    private void copyAssignment(UUID devCourseId, CourseAssignmentResponse source) {
        Instant now = Instant.now();
        DevAssignmentEntity assignment = new DevAssignmentEntity();
        assignment.setId(UuidV7.next());
        assignment.setDevCourseId(devCourseId);
        assignment.setTitle(source.getTitle());
        assignment.setDescription(source.getDescription());
        assignment.setMaxScore(source.getMaxScore());
        assignment.setRequired(source.isRequired());
        assignment.setSortOrder(source.getSortOrder());
        assignment.setCreatedAt(now);
        assignment.setUpdatedAt(now);
        curriculumMapper.insertAssignment(assignment);
    }

    private void copyExam(UUID devCourseId, CourseExamResponse source) {
        Instant now = Instant.now();
        DevExamEntity exam = new DevExamEntity();
        exam.setId(UuidV7.next());
        exam.setDevCourseId(devCourseId);
        exam.setTitle(source.getTitle());
        exam.setTimeLimitMin(source.getTimeLimitMin());
        exam.setPassScore(source.getPassScore());
        exam.setMaxAttempts(source.getMaxAttempts());
        exam.setRequired(source.isRequired());
        exam.setSortOrder(source.getSortOrder());
        exam.setCreatedAt(now);
        exam.setUpdatedAt(now);
        curriculumMapper.insertExam(exam);
        source.getQuestions().forEach(question -> copyExamQuestion(exam.getId(), question));
    }

    private void copyExamQuestion(UUID devExamId, CourseExamQuestionResponse source) {
        DevExamQuestionEntity question = new DevExamQuestionEntity();
        question.setId(UuidV7.next());
        question.setDevExamId(devExamId);
        question.setType(source.getType());
        question.setQuestion(source.getQuestion());
        question.setChoicesJson(toChoicesJson(source.getChoices()));
        question.setAnswer(source.getAnswer());
        question.setPoints(source.getPoints());
        question.setSortOrder(source.getSortOrder());
        question.setCreatedAt(Instant.now());
        curriculumMapper.insertExamQuestion(question);
    }

    private void copySurvey(UUID devCourseId, CourseSurveyResponse source) {
        Instant now = Instant.now();
        DevSurveyEntity survey = new DevSurveyEntity();
        survey.setId(UuidV7.next());
        survey.setDevCourseId(devCourseId);
        survey.setTitle(source.getTitle());
        survey.setRequired(source.isRequired());
        survey.setSortOrder(source.getSortOrder());
        survey.setCreatedAt(now);
        survey.setUpdatedAt(now);
        curriculumMapper.insertSurvey(survey);
        source.getQuestions().forEach(question -> copySurveyQuestion(survey.getId(), question));
    }

    private void copySurveyQuestion(UUID devSurveyId, CourseSurveyQuestionResponse source) {
        DevSurveyQuestionEntity question = new DevSurveyQuestionEntity();
        question.setId(UuidV7.next());
        question.setDevSurveyId(devSurveyId);
        question.setType(source.getType());
        question.setQuestion(source.getQuestion());
        question.setChoicesJson(toChoicesJson(source.getChoices()));
        question.setSortOrder(source.getSortOrder());
        question.setCreatedAt(Instant.now());
        curriculumMapper.insertSurveyQuestion(question);
    }

    /** 개발 커리큘럼의 종류별 건수와 총 재생 시간을 함께 조회한다. */
    @RequirePermission(Permissions.DEV_PROJECT_READ)
    @Transactional(readOnly = true)
    public CourseDevProjectResponse get(@NotNull UUID courseDevProjectId) {
        //1. 조회 및 접근 제어
        CourseDevProjectEntity project = findProjectOrThrow(courseDevProjectId);
        if (!accessChecker.canRead(project)) {
            throw CourseDevProjectExceptions.notFound(courseDevProjectId);
        }
        DevCurriculumCountsEntity counts = curriculumMapper.selectCounts(project.getDevCourseId());

        //2. 응답 생성 및 반환
        CourseDevProjectResponse response = toResponse(project);
        response.setCounts(toCountsResponse(counts));
        response.setTotalDurationSec(counts.getTotalDurationSec());
        return response;
    }

    private static DevCurriculumCountsResponse toCountsResponse(DevCurriculumCountsEntity counts) {
        DevCurriculumCountsResponse response = new DevCurriculumCountsResponse();
        response.setLessons(counts.getLessons());
        response.setAssignments(counts.getAssignments());
        response.setExams(counts.getExams());
        response.setExamQuestions(counts.getExamQuestions());
        response.setSurveys(counts.getSurveys());
        response.setSurveyQuestions(counts.getSurveyQuestions());
        return response;
    }

    /** 전체 교체이다. 과정 코드, 과정 종류, 개정 대상은 변경하지 않는다. 반려된 프로젝트를 수정하면 개발 중으로 전환한다. */
    @RequirePermission(Permissions.DEV_PROJECT_UPDATE)
    public CourseDevProjectResponse update(@NotNull UUID courseDevProjectId,
            @Valid CourseDevProjectUpdateRequest request) {
        //1. 조회 및 접근 제어
        CourseDevProjectEntity project = findProjectOrThrow(courseDevProjectId);
        if (!accessChecker.canWrite(project)) {
            throw CourseDevProjectExceptions.notFound(courseDevProjectId);
        }

        //2. 요청 검증
        if (project.isLocked()) {
            throw CourseDevProjectExceptions.invalidState(courseDevProjectId);
        }

        //3. 수정
        //3.1 프로젝트 수정
        if (update(request, project) == 0) {
            throw CourseDevProjectExceptions.invalidState(courseDevProjectId);
        }
        //3.2 개발과정 수정
        updateDevCourse(project.getDevCourseId(), request.getCourse());

        //4. 응답 생성 및 반환
        return toResponse(projectMapper.selectById(courseDevProjectId));
    }

    private int update(CourseDevProjectUpdateRequest request, CourseDevProjectEntity project) {
        project.setTitle(request.getTitle().trim());
        return updateWithStatus(project, project.isRejected() ? DevProjectStatus.DEVELOPING : project.getStatus());
    }

    private void updateDevCourse(UUID devCourseId, DevCourseUpdateRequest request) {
        DevCourseEntity devCourse = new DevCourseEntity();
        devCourse.setId(devCourseId);
        devCourse.setTitle(request.getTitle().trim());
        devCourse.setObjective(request.getObjective());
        devCourse.setDescription(request.getDescription());
        devCourse.setUpdatedAt(Instant.now());
        projectMapper.updateDevCourse(devCourse);
    }

    /** 두 담당자를 함께 교체한다. 이미 지정되어 있는 담당자는 역할을 다시 확인하지 않는다. */
    @RequirePermission(Permissions.DEV_PROJECT_ASSIGN)
    public CourseDevProjectResponse assign(@NotNull UUID courseDevProjectId,
            @Valid CourseDevProjectAssignRequest request) {
        //1. 조회 및 접근 제어
        CourseDevProjectEntity project = findProjectOrThrow(courseDevProjectId);
        if (!accessChecker.canWrite(project)) {
            throw CourseDevProjectExceptions.notFound(courseDevProjectId);
        }

        //2. 요청 검증
        //2.1 상태 확인. 검수 중에도 검수자를 변경할 수 있다
        if (project.isApproved()) {
            throw CourseDevProjectExceptions.invalidState(courseDevProjectId);
        }
        //2.2 지정할 수 있는 사용자인지 확인
        UUID courseDeveloperId = request.getCourseDeveloperId();
        UUID reviewerId = request.getReviewerId();
        if (!canAssign(courseDeveloperId, project.getCourseDeveloperId(), Roles.COURSE_DEVELOPER)) {
            throw CourseDevProjectExceptions.invalidCourseDeveloper(courseDeveloperId);
        }
        if (!canAssign(reviewerId, project.getReviewerId(), Roles.COURSE_DEV_MANAGER)) {
            throw CourseDevProjectExceptions.invalidReviewer(reviewerId);
        }

        //3. 수정
        project.setCourseDeveloperId(courseDeveloperId);
        project.setReviewerId(reviewerId);
        if (updateWithStatus(project, project.getStatus()) == 0) {
            throw CourseDevProjectExceptions.invalidState(courseDevProjectId);
        }

        //4. 응답 생성 및 반환. 담당자의 이름을 함께 조회한다
        return toResponse(projectMapper.selectById(courseDevProjectId));
    }

    /** 담당자를 비우거나 그대로 두는 것은 언제나 할 수 있다. 새로 지정하는 사용자는 활성이고 그 역할을 가져야 한다. */
    private boolean canAssign(UUID userId, UUID currentAssigneeId, String roleCode) {
        return userId == null || userId.equals(currentAssigneeId) || userChecker.isAssignable(userId, roleCode);
    }

    /** 개발과정과 개발 커리큘럼을 함께 삭제한다. 과정을 등록한 프로젝트는 승인된 상태이므로 상태만 확인하면 된다. */
    @RequirePermission(Permissions.DEV_PROJECT_DELETE)
    public void delete(@NotNull UUID courseDevProjectId) {
        //1. 조회 및 접근 제어
        CourseDevProjectEntity project = findProjectOrThrow(courseDevProjectId);
        if (!accessChecker.canWrite(project)) {
            throw CourseDevProjectExceptions.notFound(courseDevProjectId);
        }

        //2. 요청 검증
        if (project.isLocked()) {
            throw CourseDevProjectExceptions.invalidState(courseDevProjectId);
        }

        //3. 삭제
        //3.1 개발 커리큘럼 삭제
        deleteCurriculum(project.getDevCourseId());
        //3.2 개발과정 삭제
        projectMapper.deleteDevCourseByProjectId(courseDevProjectId);
        //3.3 프로젝트 삭제
        if (projectMapper.delete(courseDevProjectId, project.getStatus()) == 0) {
            throw CourseDevProjectExceptions.invalidState(courseDevProjectId);
        }
    }

    /** 문항을 시험과 설문보다 먼저 삭제한다. */
    private void deleteCurriculum(UUID devCourseId) {
        curriculumMapper.deleteExamQuestionsByDevCourseId(devCourseId);
        curriculumMapper.deleteSurveyQuestionsByDevCourseId(devCourseId);
        curriculumMapper.deleteExamsByDevCourseId(devCourseId);
        curriculumMapper.deleteSurveysByDevCourseId(devCourseId);
        curriculumMapper.deleteAssignmentsByDevCourseId(devCourseId);
        curriculumMapper.deleteLessonsByDevCourseId(devCourseId);
    }

    /** 개발 커리큘럼이 완성되었는지 확인하고 검수 중으로 전환한다. 검수 중에는 프로젝트와 개발 커리큘럼을 변경할 수 없다. */
    @RequirePermission(Permissions.DEV_PROJECT_SUBMIT)
    public CourseDevProjectSubmitResponse submit(@NotNull UUID courseDevProjectId) {
        //1. 조회 및 접근 제어
        CourseDevProjectEntity project = findProjectOrThrow(courseDevProjectId);
        if (!accessChecker.canWrite(project)) {
            throw CourseDevProjectExceptions.notFound(courseDevProjectId);
        }

        //2. 요청 검증
        //2.1 상태 확인
        if (project.isLocked()) {
            throw CourseDevProjectExceptions.invalidState(courseDevProjectId);
        }
        //2.2 개발 커리큘럼의 완결성 확인
        List<FieldViolation> violations = checkCompleteness(project.getDevCourseId());
        if (!violations.isEmpty()) {
            throw CourseDevProjectExceptions.incomplete(violations);
        }

        //3. 수정
        project.setSubmittedAt(Instant.now());
        project.setRejectReason(null);
        if (updateWithStatus(project, DevProjectStatus.REVIEWING) == 0) {
            throw CourseDevProjectExceptions.invalidState(courseDevProjectId);
        }

        //4. 응답 생성 및 반환
        return toSubmitResponse(project);
    }

    /**
     * 차시가 한 건 이상 있고, 모든 시험과 설문에 문항이 한 건 이상 있으며, 시험 문항의 선택지와 정답이 유형에 맞는지 확인한다. 위반의
     * 필드는 {@code exams[0].questions[1].answer}처럼 개발 커리큘럼 조회 응답의 위치이다.
     */
    private List<FieldViolation> checkCompleteness(UUID devCourseId) {
        List<FieldViolation> violations = new ArrayList<>();
        if (curriculumMapper.selectLessonsByDevCourseId(devCourseId).isEmpty()) {
            violations.add(required("lessons"));
        }
        violations.addAll(checkExams(devCourseId));
        violations.addAll(checkSurveys(devCourseId));
        return violations;
    }

    private List<FieldViolation> checkExams(UUID devCourseId) {
        List<DevExamEntity> exams = curriculumMapper.selectExamsByDevCourseId(devCourseId);
        Map<UUID, List<DevExamQuestionEntity>> questionsByExamId = findExamQuestions(devCourseId);
        List<FieldViolation> violations = new ArrayList<>();
        for (int i = 0; i < exams.size(); i++) {
            String field = "exams[" + i + "].questions";
            List<DevExamQuestionEntity> questions = questionsByExamId.getOrDefault(exams.get(i).getId(), List.of());
            if (questions.isEmpty()) {
                violations.add(required(field));
            }
            for (int j = 0; j < questions.size(); j++) {
                violations.addAll(checkExamQuestion(field + "[" + j + "].", questions.get(j)));
            }
        }
        return violations;
    }

    private static List<FieldViolation> checkExamQuestion(String fieldPrefix, DevExamQuestionEntity question) {
        return QuestionValidator.checkQuestion(question.getType(), toChoices(question.getChoicesJson()),
                question.getAnswer()).stream()
                .map(v -> new FieldViolation(fieldPrefix + v.field(), v.value(), v.reason(), v.params()))
                .toList();
    }

    private List<FieldViolation> checkSurveys(UUID devCourseId) {
        List<DevSurveyEntity> surveys = curriculumMapper.selectSurveysByDevCourseId(devCourseId);
        Map<UUID, List<DevSurveyQuestionEntity>> questionsBySurveyId = findSurveyQuestions(devCourseId);
        List<FieldViolation> violations = new ArrayList<>();
        for (int i = 0; i < surveys.size(); i++) {
            if (!questionsBySurveyId.containsKey(surveys.get(i).getId())) {
                violations.add(required("surveys[" + i + "].questions"));
            }
        }
        return violations;
    }

    private static FieldViolation required(String field) {
        return new FieldViolation(field, null, CommonErrorCode.COMMON_REQUIRED, Map.of());
    }

    private static CourseDevProjectSubmitResponse toSubmitResponse(CourseDevProjectEntity project) {
        CourseDevProjectSubmitResponse response = new CourseDevProjectSubmitResponse();
        response.setCourseDevProjectId(project.getId());
        response.setStatus(project.getStatus());
        response.setSubmittedAt(project.getSubmittedAt());
        return response;
    }

    /** 의견(comment)은 저장할 컬럼이 없어 저장하지 않는다. */
    @RequirePermission(Permissions.DEV_PROJECT_APPROVE)
    public CourseDevProjectReviewResponse approve(@NotNull UUID courseDevProjectId,
            @Valid CourseDevProjectApproveRequest request) {
        //1. 조회 및 접근 제어
        CourseDevProjectEntity project = findProjectOrThrow(courseDevProjectId);
        if (!accessChecker.canWrite(project)) {
            throw CourseDevProjectExceptions.notFound(courseDevProjectId);
        }
        if (!accessChecker.canApprove(project)) {
            throw CourseDevProjectExceptions.selfApprovalForbidden(courseDevProjectId);
        }

        //2. 요청 검증
        if (!project.isReviewing()) {
            throw CourseDevProjectExceptions.invalidState(courseDevProjectId);
        }

        //3. 수정
        project.setReviewedAt(Instant.now());
        if (updateWithStatus(project, DevProjectStatus.APPROVED) == 0) {
            throw CourseDevProjectExceptions.invalidState(courseDevProjectId);
        }

        //4. 응답 생성 및 반환
        return toReviewResponse(project);
    }

    /** 반려하면 잠금이 해제되어 프로젝트와 개발 커리큘럼을 다시 수정할 수 있다. */
    @RequirePermission(Permissions.DEV_PROJECT_REJECT)
    public CourseDevProjectReviewResponse reject(@NotNull UUID courseDevProjectId,
            @Valid CourseDevProjectRejectRequest request) {
        //1. 조회 및 접근 제어
        CourseDevProjectEntity project = findProjectOrThrow(courseDevProjectId);
        if (!accessChecker.canWrite(project)) {
            throw CourseDevProjectExceptions.notFound(courseDevProjectId);
        }

        //2. 요청 검증
        if (!project.isReviewing()) {
            throw CourseDevProjectExceptions.invalidState(courseDevProjectId);
        }

        //3. 수정
        project.setRejectReason(request.getReason());
        project.setReviewedAt(Instant.now());
        if (updateWithStatus(project, DevProjectStatus.REJECTED) == 0) {
            throw CourseDevProjectExceptions.invalidState(courseDevProjectId);
        }

        //4. 응답 생성 및 반환
        return toReviewResponse(project);
    }

    private static CourseDevProjectReviewResponse toReviewResponse(CourseDevProjectEntity project) {
        CourseDevProjectReviewResponse response = new CourseDevProjectReviewResponse();
        response.setCourseDevProjectId(project.getId());
        response.setStatus(project.getStatus());
        response.setReviewedAt(project.getReviewedAt());
        return response;
    }

    /**
     * 승인된 프로젝트의 개발 커리큘럼을 과정으로 등록한다. 프로젝트는 변경하지 않는다. 이미 등록한 프로젝트인지, 개정할 과정이 사용
     * 중단되었는지는 과정의 Service가 확인한다.
     */
    @RequirePermission(Permissions.COURSE_PUBLISH)
    public CoursePublishResponse publishCourse(@NotNull UUID courseDevProjectId,
            @Valid CourseDevProjectPublishRequest request) {
        //1. 조회 및 접근 제어
        CourseDevProjectEntity project = findProjectOrThrow(courseDevProjectId);
        if (!accessChecker.canWrite(project)) {
            throw CourseDevProjectExceptions.notFound(courseDevProjectId);
        }

        //2. 요청 검증
        if (!project.isApproved()) {
            throw CourseDevProjectExceptions.invalidState(courseDevProjectId);
        }

        //3. 과정 등록
        return courseService.publish(createPublishRequest(project, request));
    }

    private CoursePublishRequest createPublishRequest(CourseDevProjectEntity project,
            CourseDevProjectPublishRequest request) {
        CoursePublishRequest publishRequest = new CoursePublishRequest();
        publishRequest.setCourseDevProjectId(project.getId());
        publishRequest.setTargetCourseId(project.getTargetCourseId());
        publishRequest.setDefaultMinProgressRate(request.getDefaultMinProgressRate());
        publishRequest.setDeprecatePrevious(request.isDeprecatePrevious());
        publishRequest.setContent(createContent(project));
        return publishRequest;
    }

    /** 개발과정과 개발 커리큘럼의 모든 항목을 조회해 담는다. */
    private CourseContent createContent(CourseDevProjectEntity project) {
        UUID devCourseId = project.getDevCourseId();
        Map<UUID, List<DevExamQuestionEntity>> questionsByExamId = findExamQuestions(devCourseId);
        Map<UUID, List<DevSurveyQuestionEntity>> questionsBySurveyId = findSurveyQuestions(devCourseId);

        CourseContent content = new CourseContent();
        content.setCode(project.getCourseCode());
        content.setTitle(project.getCourseTitle());
        content.setObjective(project.getCourseObjective());
        content.setDescription(project.getCourseDescription());
        content.setCourseType(project.getCourseType());
        content.setLessons(curriculumMapper.selectLessonsByDevCourseId(devCourseId).stream()
                .map(CourseDevProjectService::toLessonContent)
                .toList());
        content.setAssignments(curriculumMapper.selectAssignmentsByDevCourseId(devCourseId).stream()
                .map(CourseDevProjectService::toAssignmentContent)
                .toList());
        content.setExams(curriculumMapper.selectExamsByDevCourseId(devCourseId).stream()
                .map(exam -> toExamContent(exam, questionsByExamId.getOrDefault(exam.getId(), List.of())))
                .toList());
        content.setSurveys(curriculumMapper.selectSurveysByDevCourseId(devCourseId).stream()
                .map(survey -> toSurveyContent(survey, questionsBySurveyId.getOrDefault(survey.getId(), List.of())))
                .toList());
        return content;
    }

    private static CourseContent.Lesson toLessonContent(DevLessonEntity lesson) {
        CourseContent.Lesson content = new CourseContent.Lesson();
        content.setTitle(lesson.getTitle());
        content.setSortOrder(lesson.getSortOrder());
        content.setDurationSec(lesson.getDurationSec());
        content.setContentUrl(lesson.getContentUrl());
        return content;
    }

    private static CourseContent.Assignment toAssignmentContent(DevAssignmentEntity assignment) {
        CourseContent.Assignment content = new CourseContent.Assignment();
        content.setTitle(assignment.getTitle());
        content.setDescription(assignment.getDescription());
        content.setMaxScore(assignment.getMaxScore());
        content.setRequired(assignment.isRequired());
        content.setSortOrder(assignment.getSortOrder());
        return content;
    }

    private static CourseContent.Exam toExamContent(DevExamEntity exam, List<DevExamQuestionEntity> questions) {
        CourseContent.Exam content = new CourseContent.Exam();
        content.setTitle(exam.getTitle());
        content.setTimeLimitMin(exam.getTimeLimitMin());
        content.setPassScore(exam.getPassScore());
        content.setMaxAttempts(exam.getMaxAttempts());
        content.setRequired(exam.isRequired());
        content.setSortOrder(exam.getSortOrder());
        content.setQuestions(questions.stream().map(CourseDevProjectService::toExamQuestionContent).toList());
        return content;
    }

    private static CourseContent.ExamQuestion toExamQuestionContent(DevExamQuestionEntity question) {
        CourseContent.ExamQuestion content = new CourseContent.ExamQuestion();
        content.setType(question.getType());
        content.setQuestion(question.getQuestion());
        content.setChoices(toChoices(question.getChoicesJson()));
        content.setAnswer(question.getAnswer());
        content.setPoints(question.getPoints());
        content.setSortOrder(question.getSortOrder());
        return content;
    }

    private static CourseContent.Survey toSurveyContent(DevSurveyEntity survey,
            List<DevSurveyQuestionEntity> questions) {
        CourseContent.Survey content = new CourseContent.Survey();
        content.setTitle(survey.getTitle());
        content.setRequired(survey.isRequired());
        content.setSortOrder(survey.getSortOrder());
        content.setQuestions(questions.stream().map(CourseDevProjectService::toSurveyQuestionContent).toList());
        return content;
    }

    private static CourseContent.SurveyQuestion toSurveyQuestionContent(DevSurveyQuestionEntity question) {
        CourseContent.SurveyQuestion content = new CourseContent.SurveyQuestion();
        content.setType(question.getType());
        content.setQuestion(question.getQuestion());
        content.setChoices(toChoices(question.getChoicesJson()));
        content.setSortOrder(question.getSortOrder());
        return content;
    }

    private CourseDevProjectEntity findProjectOrThrow(UUID courseDevProjectId) {
        CourseDevProjectEntity project = projectMapper.selectById(courseDevProjectId);
        if (project == null) {
            throw CourseDevProjectExceptions.notFound(courseDevProjectId);
        }
        return project;
    }

    /** 시험 ID → 정렬 순서대로인 문항. 문항이 없는 시험은 담지 않는다. */
    private Map<UUID, List<DevExamQuestionEntity>> findExamQuestions(UUID devCourseId) {
        return curriculumMapper.selectExamQuestionsByDevCourseId(devCourseId).stream()
                .collect(Collectors.groupingBy(DevExamQuestionEntity::getDevExamId));
    }

    /** 설문 ID → 정렬 순서대로인 문항. 문항이 없는 설문은 담지 않는다. */
    private Map<UUID, List<DevSurveyQuestionEntity>> findSurveyQuestions(UUID devCourseId) {
        return curriculumMapper.selectSurveyQuestionsByDevCourseId(devCourseId).stream()
                .collect(Collectors.groupingBy(DevSurveyQuestionEntity::getDevSurveyId));
    }

    /** 상태와 함께 변경한 값을 저장한다. 조회한 뒤 다른 요청이 상태를 변경했으면 한 행도 변경하지 않고 0을 반환한다. */
    private int updateWithStatus(CourseDevProjectEntity project, DevProjectStatus to) {
        DevProjectStatus from = project.getStatus();
        project.setStatus(to);
        project.setUpdatedAt(Instant.now());
        return projectMapper.update(project, from);
    }

    /** 커리큘럼의 건수와 총 재생 시간은 채우지 않는다. */
    private static CourseDevProjectResponse toResponse(CourseDevProjectEntity project) {
        CourseDevProjectResponse response = new CourseDevProjectResponse();
        response.setId(project.getId());
        response.setTitle(project.getTitle());
        response.setStatus(project.getStatus());
        response.setCourse(toCourseResponse(project));
        response.setCourseDeveloper(toAssigneeResponse(project.getCourseDeveloperId(),
                project.getCourseDeveloperName()));
        response.setReviewer(toAssigneeResponse(project.getReviewerId(), project.getReviewerName()));
        response.setTargetCourseId(project.getTargetCourseId());
        response.setRejectReason(project.getRejectReason());
        response.setSubmittedAt(project.getSubmittedAt());
        response.setReviewedAt(project.getReviewedAt());
        response.setUpdatedAt(project.getUpdatedAt());
        response.setPublishedCourseId(project.getPublishedCourseId());
        return response;
    }

    private static DevCourseResponse toCourseResponse(CourseDevProjectEntity project) {
        DevCourseResponse response = new DevCourseResponse();
        response.setId(project.getDevCourseId());
        response.setCode(project.getCourseCode());
        response.setTitle(project.getCourseTitle());
        response.setObjective(project.getCourseObjective());
        response.setDescription(project.getCourseDescription());
        response.setCourseType(project.getCourseType());
        return response;
    }

    /** 지정되지 않았으면 null이다. */
    private static CourseDevProjectAssigneeResponse toAssigneeResponse(UUID userId, String name) {
        if (userId == null) {
            return null;
        }
        CourseDevProjectAssigneeResponse response = new CourseDevProjectAssigneeResponse();
        response.setUserId(userId);
        response.setName(name);
        return response;
    }

    /** 선택지가 없는 유형은 null이다. */
    private static String toChoicesJson(List<String> choices) {
        return choices == null ? null : JsonUtil.toJson(choices);
    }

    /** 선택지가 없는 유형은 null이다. */
    private static List<String> toChoices(String choicesJson) {
        return choicesJson == null ? null : JsonUtil.toList(choicesJson, String.class);
    }
}
