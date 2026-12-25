package com.example.lms.development.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import com.example.lms.common.error.ApiException.FieldViolation;
import com.example.lms.common.error.CommonErrorCode;
import com.example.lms.common.error.ErrorMessages;
import com.example.lms.common.file.CsvUtil;
import com.example.lms.common.file.ExportFile;
import com.example.lms.common.file.ImportMode;
import com.example.lms.common.file.ImportResult;
import com.example.lms.common.file.ImportResult.RowError;
import com.example.lms.common.util.JsonUtil;
import com.example.lms.common.util.UuidV7;
import com.example.lms.course.common.QuestionValidator;
import com.example.lms.course.repository.dto.QuestionType;
import com.example.lms.course.repository.dto.SurveyQuestionType;
import com.example.lms.development.common.CourseDevProjectExceptions;
import com.example.lms.development.common.DevCurriculumExceptions;
import com.example.lms.development.repository.CourseDevProjectMapper;
import com.example.lms.development.repository.DevCurriculumMapper;
import com.example.lms.development.repository.dto.CourseDevProjectEntity;
import com.example.lms.development.repository.dto.DevAssignmentEntity;
import com.example.lms.development.repository.dto.DevExamEntity;
import com.example.lms.development.repository.dto.DevExamQuestionEntity;
import com.example.lms.development.repository.dto.DevLessonEntity;
import com.example.lms.development.repository.dto.DevProjectStatus;
import com.example.lms.development.repository.dto.DevSurveyEntity;
import com.example.lms.development.repository.dto.DevSurveyQuestionEntity;
import com.example.lms.development.service.dto.DevAssignmentCreateRequest;
import com.example.lms.development.service.dto.DevAssignmentIdResponse;
import com.example.lms.development.service.dto.DevAssignmentResponse;
import com.example.lms.development.service.dto.DevAssignmentUpdateRequest;
import com.example.lms.development.service.dto.DevCurriculumExportRequest;
import com.example.lms.development.service.dto.DevCurriculumImportRequest;
import com.example.lms.development.service.dto.DevCurriculumResponse;
import com.example.lms.development.service.dto.DevExamCreateRequest;
import com.example.lms.development.service.dto.DevExamIdResponse;
import com.example.lms.development.service.dto.DevExamQuestionCreateRequest;
import com.example.lms.development.service.dto.DevExamQuestionIdResponse;
import com.example.lms.development.service.dto.DevExamQuestionResponse;
import com.example.lms.development.service.dto.DevExamQuestionUpdateRequest;
import com.example.lms.development.service.dto.DevExamResponse;
import com.example.lms.development.service.dto.DevExamUpdateRequest;
import com.example.lms.development.service.dto.DevLessonCreateRequest;
import com.example.lms.development.service.dto.DevLessonIdResponse;
import com.example.lms.development.service.dto.DevLessonResponse;
import com.example.lms.development.service.dto.DevLessonUpdateRequest;
import com.example.lms.development.service.dto.DevSurveyCreateRequest;
import com.example.lms.development.service.dto.DevSurveyIdResponse;
import com.example.lms.development.service.dto.DevSurveyQuestionRequest;
import com.example.lms.development.service.dto.DevSurveyQuestionResponse;
import com.example.lms.development.service.dto.DevSurveyResponse;
import com.example.lms.development.service.dto.DevSurveyUpdateRequest;
import com.example.lms.security.Permissions;
import com.example.lms.security.RequirePermission;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;

/**
 * 개발 커리큘럼. 프로젝트의 차시, 과제, 시험과 문항, 설문과 문항을 등록, 수정, 삭제하고 파일로 가져오거나 추출한다.
 *
 * <p>접근 범위와 잠금은 프로젝트를 따른다. 검수 중이거나 승인된 프로젝트의 커리큘럼은 변경할 수 없다. 생성한 뒤 처음 변경하거나 반려된
 * 뒤 다시 변경하면 프로젝트를 개발 중(DEVELOPING)으로 전환한다.
 */
@Service
@Validated
@RequiredArgsConstructor
@Transactional
public class DevCurriculumService {

    private static final List<String> EXPORT_HEADER = List.of("itemType", "parentTitle", "sortOrder", "title", "type",
            "required", "durationSec", "contentUrl", "description", "maxScore", "timeLimitMin", "passScore",
            "maxAttempts", "choices", "answer", "points");

    /** 가져오기와 추출의 파일에서 선택지를 구분하는 문자 */
    private static final String CHOICE_SEPARATOR = "|";

    private final DevCurriculumMapper curriculumMapper;
    private final CourseDevProjectMapper projectMapper;
    private final CourseDevProjectAccessChecker accessChecker;
    private final DevCurriculumImportValidator importValidator;
    private final ErrorMessages errorMessages;

    /** 정답을 포함한 전체를 정렬 순서대로 조회한다. */
    @RequirePermission(Permissions.DEV_CURRICULUM_READ)
    @Transactional(readOnly = true)
    public DevCurriculumResponse get(@NotNull UUID courseDevProjectId) {
        //1. 조회 및 접근 제어
        CourseDevProjectEntity project = findProjectOrThrow(courseDevProjectId);
        if (!accessChecker.canRead(project)) {
            throw CourseDevProjectExceptions.notFound(courseDevProjectId);
        }

        //2. 개발 커리큘럼 조회
        UUID devCourseId = project.getDevCourseId();
        List<DevLessonEntity> lessons = curriculumMapper.selectLessonsByDevCourseId(devCourseId);
        List<DevAssignmentEntity> assignments = curriculumMapper.selectAssignmentsByDevCourseId(devCourseId);
        List<DevExamEntity> exams = curriculumMapper.selectExamsByDevCourseId(devCourseId);
        List<DevExamQuestionEntity> examQuestions = curriculumMapper.selectExamQuestionsByDevCourseId(devCourseId);
        List<DevSurveyEntity> surveys = curriculumMapper.selectSurveysByDevCourseId(devCourseId);
        List<DevSurveyQuestionEntity> surveyQuestions = curriculumMapper
                .selectSurveyQuestionsByDevCourseId(devCourseId);

        //3. 응답 생성 및 반환
        return toResponse(lessons, assignments, exams, examQuestions, surveys, surveyQuestions);
    }

    // ---------- 차시 ----------

    @RequirePermission(Permissions.DEV_CURRICULUM_CREATE)
    public DevLessonIdResponse createLesson(@NotNull UUID courseDevProjectId, @Valid DevLessonCreateRequest request) {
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
        //2.2 순서의 중복 확인
        if (curriculumMapper.existsLessonBySortOrder(project.getDevCourseId(), request.getSortOrder(), null)) {
            throw DevCurriculumExceptions.duplicateSortOrder(request.getSortOrder());
        }

        //3. 생성
        //3.1 프로젝트를 개발 중으로 전환
        if (!startDeveloping(project)) {
            throw CourseDevProjectExceptions.invalidState(courseDevProjectId);
        }
        //3.2 차시 생성
        DevLessonEntity lesson = insertLesson(project.getDevCourseId(), request);

        //4. 응답 생성 및 반환
        DevLessonIdResponse response = new DevLessonIdResponse();
        response.setDevLessonId(lesson.getId());
        return response;
    }

    /** 전체 교체이다. */
    @RequirePermission(Permissions.DEV_CURRICULUM_UPDATE)
    public DevLessonResponse updateLesson(@NotNull UUID courseDevProjectId, @NotNull UUID devLessonId,
            @Valid DevLessonUpdateRequest request) {
        //1. 조회 및 접근 제어
        CourseDevProjectEntity project = findProjectOrThrow(courseDevProjectId);
        if (!accessChecker.canWrite(project)) {
            throw CourseDevProjectExceptions.notFound(courseDevProjectId);
        }
        DevLessonEntity lesson = findLessonOrThrow(project, devLessonId);

        //2. 요청 검증
        //2.1 상태 확인
        if (project.isLocked()) {
            throw CourseDevProjectExceptions.invalidState(courseDevProjectId);
        }
        //2.2 순서의 중복 확인
        if (curriculumMapper.existsLessonBySortOrder(project.getDevCourseId(), request.getSortOrder(), devLessonId)) {
            throw DevCurriculumExceptions.duplicateSortOrder(request.getSortOrder());
        }

        //3. 수정
        //3.1 프로젝트를 개발 중으로 전환
        if (!startDeveloping(project)) {
            throw CourseDevProjectExceptions.invalidState(courseDevProjectId);
        }
        //3.2 차시 수정
        updateLesson(request, lesson);

        //4. 응답 생성 및 반환
        return toLessonResponse(lesson);
    }

    private void updateLesson(DevLessonUpdateRequest request, DevLessonEntity lesson) {
        lesson.setTitle(request.getTitle().trim());
        lesson.setSortOrder(request.getSortOrder());
        lesson.setDurationSec(request.getDurationSec());
        lesson.setContentUrl(request.getContentUrl());
        lesson.setUpdatedAt(Instant.now());
        curriculumMapper.updateLesson(lesson);
    }

    @RequirePermission(Permissions.DEV_CURRICULUM_DELETE)
    public void deleteLesson(@NotNull UUID courseDevProjectId, @NotNull UUID devLessonId) {
        //1. 조회 및 접근 제어
        CourseDevProjectEntity project = findProjectOrThrow(courseDevProjectId);
        if (!accessChecker.canWrite(project)) {
            throw CourseDevProjectExceptions.notFound(courseDevProjectId);
        }
        findLessonOrThrow(project, devLessonId);

        //2. 요청 검증
        if (project.isLocked()) {
            throw CourseDevProjectExceptions.invalidState(courseDevProjectId);
        }

        //3. 삭제
        //3.1 프로젝트를 개발 중으로 전환
        if (!startDeveloping(project)) {
            throw CourseDevProjectExceptions.invalidState(courseDevProjectId);
        }
        //3.2 차시 삭제
        curriculumMapper.deleteLesson(devLessonId);
    }

    /** 차시가 없거나 이 프로젝트의 차시가 아니면 예외를 던진다. */
    private DevLessonEntity findLessonOrThrow(CourseDevProjectEntity project, UUID devLessonId) {
        DevLessonEntity lesson = curriculumMapper.selectLessonById(devLessonId);
        if (lesson == null || !lesson.getDevCourseId().equals(project.getDevCourseId())) {
            throw DevCurriculumExceptions.lessonNotFound(devLessonId);
        }
        return lesson;
    }

    /**
     * 파일의 차시를 등록한다. 열은 title, sortOrder, durationSec, contentUrl이다.
     * {@code validate}는 행별 오류를 반환하고 저장하지 않으며, {@code commit}은 모든 행이 유효할 때만 저장한다.
     */
    @RequirePermission(Permissions.DEV_CURRICULUM_IMPORT)
    public ImportResult importLessons(@NotNull UUID courseDevProjectId, @Valid DevCurriculumImportRequest request) {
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
        //2.2 파일 읽기
        ImportMode mode = CsvUtil.toImportMode(request.getMode());
        List<Map<String, String>> rows = CsvUtil.read(request.getFile());
        List<DevLessonCreateRequest> lessons = rows.stream()
                .map(DevCurriculumService::toLessonCreateRequest)
                .toList();
        //2.3 행 검증
        Map<Integer, List<FieldViolation>> violationsByRow = validateLessons(project.getDevCourseId(), rows, lessons);
        if (mode == ImportMode.VALIDATE) {
            return toImportResult(mode, rows.size(), violationsByRow);
        }
        if (!violationsByRow.isEmpty()) {
            throw DevCurriculumExceptions.importFailed(violationsByRow);
        }

        //3. 생성
        //3.1 등록할 행이 있으면 프로젝트를 개발 중으로 전환
        if (!rows.isEmpty() && !startDeveloping(project)) {
            throw CourseDevProjectExceptions.invalidState(courseDevProjectId);
        }
        //3.2 차시 생성
        lessons.forEach(lesson -> insertLesson(project.getDevCourseId(), lesson));

        //4. 응답 생성 및 반환
        ImportResult result = toImportResult(mode, rows.size(), violationsByRow);
        result.setCreatedCount(rows.size());
        return result;
    }

    private static DevLessonCreateRequest toLessonCreateRequest(Map<String, String> row) {
        DevLessonCreateRequest request = new DevLessonCreateRequest();
        request.setTitle(row.get("title"));
        request.setSortOrder(DevCurriculumImportValidator.toInteger(row.get("sortOrder")));
        request.setDurationSec(DevCurriculumImportValidator.toInteger(row.get("durationSec")));
        request.setContentUrl(row.get("contentUrl"));
        return request;
    }

    /** 행 번호(열 이름 행 다음이 1) → 그 행의 위반. 오류가 없는 행은 담지 않는다. 파일 안에서 순서가 중복되면 뒤에 나온 행이 오류이다. */
    private Map<Integer, List<FieldViolation>> validateLessons(UUID devCourseId, List<Map<String, String>> rows,
            List<DevLessonCreateRequest> lessons) {
        Map<Integer, List<FieldViolation>> violationsByRow = new LinkedHashMap<>();
        Set<Integer> sortOrders = new HashSet<>();
        for (int i = 0; i < rows.size(); i++) {
            Integer sortOrder = lessons.get(i).getSortOrder();
            List<FieldViolation> violations = new ArrayList<>(
                    importValidator.validateLesson(rows.get(i), lessons.get(i)));
            if (!hasSortOrderViolation(violations) && (!sortOrders.add(sortOrder)
                    || curriculumMapper.existsLessonBySortOrder(devCourseId, sortOrder, null))) {
                violations.add(DevCurriculumImportValidator.duplicateSortOrder(sortOrder));
            }
            if (!violations.isEmpty()) {
                violationsByRow.put(i + 1, violations);
            }
        }
        return violationsByRow;
    }

    private DevLessonEntity insertLesson(UUID devCourseId, DevLessonCreateRequest request) {
        Instant now = Instant.now();
        DevLessonEntity lesson = new DevLessonEntity();
        lesson.setId(UuidV7.next());
        lesson.setDevCourseId(devCourseId);
        lesson.setTitle(request.getTitle().trim());
        lesson.setSortOrder(request.getSortOrder());
        lesson.setDurationSec(request.getDurationSec());
        lesson.setContentUrl(request.getContentUrl());
        lesson.setCreatedAt(now);
        lesson.setUpdatedAt(now);
        curriculumMapper.insertLesson(lesson);
        return lesson;
    }

    // ---------- 과제 ----------

    @RequirePermission(Permissions.DEV_CURRICULUM_CREATE)
    public DevAssignmentIdResponse createAssignment(@NotNull UUID courseDevProjectId,
            @Valid DevAssignmentCreateRequest request) {
        //1. 조회 및 접근 제어
        CourseDevProjectEntity project = findProjectOrThrow(courseDevProjectId);
        if (!accessChecker.canWrite(project)) {
            throw CourseDevProjectExceptions.notFound(courseDevProjectId);
        }

        //2. 요청 검증
        if (project.isLocked()) {
            throw CourseDevProjectExceptions.invalidState(courseDevProjectId);
        }

        //3. 생성
        //3.1 프로젝트를 개발 중으로 전환
        if (!startDeveloping(project)) {
            throw CourseDevProjectExceptions.invalidState(courseDevProjectId);
        }
        //3.2 과제 생성
        DevAssignmentEntity assignment = insertAssignment(project.getDevCourseId(), request);

        //4. 응답 생성 및 반환
        DevAssignmentIdResponse response = new DevAssignmentIdResponse();
        response.setDevAssignmentId(assignment.getId());
        return response;
    }

    private DevAssignmentEntity insertAssignment(UUID devCourseId, DevAssignmentCreateRequest request) {
        Instant now = Instant.now();
        DevAssignmentEntity assignment = new DevAssignmentEntity();
        assignment.setId(UuidV7.next());
        assignment.setDevCourseId(devCourseId);
        assignment.setTitle(request.getTitle().trim());
        assignment.setDescription(request.getDescription());
        assignment.setMaxScore(request.getMaxScore());
        assignment.setRequired(request.isRequired());
        assignment.setSortOrder(request.getSortOrder());
        assignment.setCreatedAt(now);
        assignment.setUpdatedAt(now);
        curriculumMapper.insertAssignment(assignment);
        return assignment;
    }

    /** 전체 교체이다. */
    @RequirePermission(Permissions.DEV_CURRICULUM_UPDATE)
    public DevAssignmentResponse updateAssignment(@NotNull UUID courseDevProjectId, @NotNull UUID devAssignmentId,
            @Valid DevAssignmentUpdateRequest request) {
        //1. 조회 및 접근 제어
        CourseDevProjectEntity project = findProjectOrThrow(courseDevProjectId);
        if (!accessChecker.canWrite(project)) {
            throw CourseDevProjectExceptions.notFound(courseDevProjectId);
        }
        DevAssignmentEntity assignment = findAssignmentOrThrow(project, devAssignmentId);

        //2. 요청 검증
        if (project.isLocked()) {
            throw CourseDevProjectExceptions.invalidState(courseDevProjectId);
        }

        //3. 수정
        //3.1 프로젝트를 개발 중으로 전환
        if (!startDeveloping(project)) {
            throw CourseDevProjectExceptions.invalidState(courseDevProjectId);
        }
        //3.2 과제 수정
        updateAssignment(request, assignment);

        //4. 응답 생성 및 반환
        return toAssignmentResponse(assignment);
    }

    private void updateAssignment(DevAssignmentUpdateRequest request, DevAssignmentEntity assignment) {
        assignment.setTitle(request.getTitle().trim());
        assignment.setDescription(request.getDescription());
        assignment.setMaxScore(request.getMaxScore());
        assignment.setRequired(request.isRequired());
        assignment.setSortOrder(request.getSortOrder());
        assignment.setUpdatedAt(Instant.now());
        curriculumMapper.updateAssignment(assignment);
    }

    @RequirePermission(Permissions.DEV_CURRICULUM_DELETE)
    public void deleteAssignment(@NotNull UUID courseDevProjectId, @NotNull UUID devAssignmentId) {
        //1. 조회 및 접근 제어
        CourseDevProjectEntity project = findProjectOrThrow(courseDevProjectId);
        if (!accessChecker.canWrite(project)) {
            throw CourseDevProjectExceptions.notFound(courseDevProjectId);
        }
        findAssignmentOrThrow(project, devAssignmentId);

        //2. 요청 검증
        if (project.isLocked()) {
            throw CourseDevProjectExceptions.invalidState(courseDevProjectId);
        }

        //3. 삭제
        //3.1 프로젝트를 개발 중으로 전환
        if (!startDeveloping(project)) {
            throw CourseDevProjectExceptions.invalidState(courseDevProjectId);
        }
        //3.2 과제 삭제
        curriculumMapper.deleteAssignment(devAssignmentId);
    }

    /** 과제가 없거나 이 프로젝트의 과제가 아니면 예외를 던진다. */
    private DevAssignmentEntity findAssignmentOrThrow(CourseDevProjectEntity project, UUID devAssignmentId) {
        DevAssignmentEntity assignment = curriculumMapper.selectAssignmentById(devAssignmentId);
        if (assignment == null || !assignment.getDevCourseId().equals(project.getDevCourseId())) {
            throw DevCurriculumExceptions.assignmentNotFound(devAssignmentId);
        }
        return assignment;
    }

    // ---------- 시험 ----------

    @RequirePermission(Permissions.DEV_CURRICULUM_CREATE)
    public DevExamIdResponse createExam(@NotNull UUID courseDevProjectId, @Valid DevExamCreateRequest request) {
        //1. 조회 및 접근 제어
        CourseDevProjectEntity project = findProjectOrThrow(courseDevProjectId);
        if (!accessChecker.canWrite(project)) {
            throw CourseDevProjectExceptions.notFound(courseDevProjectId);
        }

        //2. 요청 검증
        if (project.isLocked()) {
            throw CourseDevProjectExceptions.invalidState(courseDevProjectId);
        }

        //3. 생성
        //3.1 프로젝트를 개발 중으로 전환
        if (!startDeveloping(project)) {
            throw CourseDevProjectExceptions.invalidState(courseDevProjectId);
        }
        //3.2 시험 생성
        DevExamEntity exam = insertExam(project.getDevCourseId(), request);

        //4. 응답 생성 및 반환
        DevExamIdResponse response = new DevExamIdResponse();
        response.setDevExamId(exam.getId());
        return response;
    }

    private DevExamEntity insertExam(UUID devCourseId, DevExamCreateRequest request) {
        Instant now = Instant.now();
        DevExamEntity exam = new DevExamEntity();
        exam.setId(UuidV7.next());
        exam.setDevCourseId(devCourseId);
        exam.setTitle(request.getTitle().trim());
        exam.setTimeLimitMin(request.getTimeLimitMin());
        exam.setPassScore(request.getPassScore());
        exam.setMaxAttempts(request.getMaxAttempts());
        exam.setRequired(request.isRequired());
        exam.setSortOrder(request.getSortOrder());
        exam.setCreatedAt(now);
        exam.setUpdatedAt(now);
        curriculumMapper.insertExam(exam);
        return exam;
    }

    /** 전체 교체이다. 문항은 변경하지 않는다. */
    @RequirePermission(Permissions.DEV_CURRICULUM_UPDATE)
    public DevExamResponse updateExam(@NotNull UUID courseDevProjectId, @NotNull UUID devExamId,
            @Valid DevExamUpdateRequest request) {
        //1. 조회 및 접근 제어
        CourseDevProjectEntity project = findProjectOrThrow(courseDevProjectId);
        if (!accessChecker.canWrite(project)) {
            throw CourseDevProjectExceptions.notFound(courseDevProjectId);
        }
        DevExamEntity exam = findExamOrThrow(project, devExamId);

        //2. 요청 검증
        if (project.isLocked()) {
            throw CourseDevProjectExceptions.invalidState(courseDevProjectId);
        }

        //3. 수정
        //3.1 프로젝트를 개발 중으로 전환
        if (!startDeveloping(project)) {
            throw CourseDevProjectExceptions.invalidState(courseDevProjectId);
        }
        //3.2 시험 수정
        updateExam(request, exam);

        //4. 응답 생성 및 반환. 문항은 포함하지 않는다
        return toExamResponse(exam);
    }

    private void updateExam(DevExamUpdateRequest request, DevExamEntity exam) {
        exam.setTitle(request.getTitle().trim());
        exam.setTimeLimitMin(request.getTimeLimitMin());
        exam.setPassScore(request.getPassScore());
        exam.setMaxAttempts(request.getMaxAttempts());
        exam.setRequired(request.isRequired());
        exam.setSortOrder(request.getSortOrder());
        exam.setUpdatedAt(Instant.now());
        curriculumMapper.updateExam(exam);
    }

    /** 소속된 문항을 함께 삭제한다. */
    @RequirePermission(Permissions.DEV_CURRICULUM_DELETE)
    public void deleteExam(@NotNull UUID courseDevProjectId, @NotNull UUID devExamId) {
        //1. 조회 및 접근 제어
        CourseDevProjectEntity project = findProjectOrThrow(courseDevProjectId);
        if (!accessChecker.canWrite(project)) {
            throw CourseDevProjectExceptions.notFound(courseDevProjectId);
        }
        findExamOrThrow(project, devExamId);

        //2. 요청 검증
        if (project.isLocked()) {
            throw CourseDevProjectExceptions.invalidState(courseDevProjectId);
        }

        //3. 삭제
        //3.1 프로젝트를 개발 중으로 전환
        if (!startDeveloping(project)) {
            throw CourseDevProjectExceptions.invalidState(courseDevProjectId);
        }
        //3.2 문항 삭제
        curriculumMapper.deleteExamQuestionsByDevExamId(devExamId);
        //3.3 시험 삭제
        curriculumMapper.deleteExam(devExamId);
    }

    // ---------- 시험 문항 ----------

    @RequirePermission(Permissions.DEV_CURRICULUM_CREATE)
    public DevExamQuestionIdResponse createExamQuestion(@NotNull UUID courseDevProjectId, @NotNull UUID devExamId,
            @Valid DevExamQuestionCreateRequest request) {
        //1. 조회 및 접근 제어
        CourseDevProjectEntity project = findProjectOrThrow(courseDevProjectId);
        if (!accessChecker.canWrite(project)) {
            throw CourseDevProjectExceptions.notFound(courseDevProjectId);
        }
        findExamOrThrow(project, devExamId);

        //2. 요청 검증
        //2.1 상태 확인
        if (project.isLocked()) {
            throw CourseDevProjectExceptions.invalidState(courseDevProjectId);
        }
        //2.2 선택지와 정답 확인
        List<FieldViolation> violations = QuestionValidator.checkQuestion(request.getType(), request.getChoices(),
                request.getAnswer());
        if (!violations.isEmpty()) {
            throw DevCurriculumExceptions.invalidQuestion(violations);
        }
        //2.3 순서의 중복 확인
        if (curriculumMapper.existsExamQuestionBySortOrder(devExamId, request.getSortOrder(), null)) {
            throw DevCurriculumExceptions.duplicateSortOrder(request.getSortOrder());
        }

        //3. 생성
        //3.1 프로젝트를 개발 중으로 전환
        if (!startDeveloping(project)) {
            throw CourseDevProjectExceptions.invalidState(courseDevProjectId);
        }
        //3.2 문항 생성
        DevExamQuestionEntity question = insertExamQuestion(devExamId, request);

        //4. 응답 생성 및 반환
        DevExamQuestionIdResponse response = new DevExamQuestionIdResponse();
        response.setDevExamQuestionId(question.getId());
        return response;
    }

    /** 전체 교체이다. */
    @RequirePermission(Permissions.DEV_CURRICULUM_UPDATE)
    public DevExamQuestionResponse updateExamQuestion(@NotNull UUID courseDevProjectId, @NotNull UUID devExamId,
            @NotNull UUID devExamQuestionId, @Valid DevExamQuestionUpdateRequest request) {
        //1. 조회 및 접근 제어
        CourseDevProjectEntity project = findProjectOrThrow(courseDevProjectId);
        if (!accessChecker.canWrite(project)) {
            throw CourseDevProjectExceptions.notFound(courseDevProjectId);
        }
        findExamOrThrow(project, devExamId);
        DevExamQuestionEntity question = findExamQuestionOrThrow(devExamId, devExamQuestionId);

        //2. 요청 검증
        //2.1 상태 확인
        if (project.isLocked()) {
            throw CourseDevProjectExceptions.invalidState(courseDevProjectId);
        }
        //2.2 선택지와 정답 확인
        List<FieldViolation> violations = QuestionValidator.checkQuestion(request.getType(), request.getChoices(),
                request.getAnswer());
        if (!violations.isEmpty()) {
            throw DevCurriculumExceptions.invalidQuestion(violations);
        }
        //2.3 순서의 중복 확인
        if (curriculumMapper.existsExamQuestionBySortOrder(devExamId, request.getSortOrder(), devExamQuestionId)) {
            throw DevCurriculumExceptions.duplicateSortOrder(request.getSortOrder());
        }

        //3. 수정
        //3.1 프로젝트를 개발 중으로 전환
        if (!startDeveloping(project)) {
            throw CourseDevProjectExceptions.invalidState(courseDevProjectId);
        }
        //3.2 문항 수정
        updateExamQuestion(request, question);

        //4. 응답 생성 및 반환
        return toExamQuestionResponse(question);
    }

    private void updateExamQuestion(DevExamQuestionUpdateRequest request, DevExamQuestionEntity question) {
        question.setType(request.getType());
        question.setQuestion(request.getQuestion());
        question.setChoicesJson(toChoicesJson(request.getType(), request.getChoices()));
        question.setAnswer(toAnswer(request.getType(), request.getAnswer()));
        question.setPoints(request.getPoints());
        question.setSortOrder(request.getSortOrder());
        curriculumMapper.updateExamQuestion(question);
    }

    @RequirePermission(Permissions.DEV_CURRICULUM_DELETE)
    public void deleteExamQuestion(@NotNull UUID courseDevProjectId, @NotNull UUID devExamId,
            @NotNull UUID devExamQuestionId) {
        //1. 조회 및 접근 제어
        CourseDevProjectEntity project = findProjectOrThrow(courseDevProjectId);
        if (!accessChecker.canWrite(project)) {
            throw CourseDevProjectExceptions.notFound(courseDevProjectId);
        }
        findExamOrThrow(project, devExamId);
        findExamQuestionOrThrow(devExamId, devExamQuestionId);

        //2. 요청 검증
        if (project.isLocked()) {
            throw CourseDevProjectExceptions.invalidState(courseDevProjectId);
        }

        //3. 삭제
        //3.1 프로젝트를 개발 중으로 전환
        if (!startDeveloping(project)) {
            throw CourseDevProjectExceptions.invalidState(courseDevProjectId);
        }
        //3.2 문항 삭제
        curriculumMapper.deleteExamQuestion(devExamQuestionId);
    }

    /** 문항이 없거나 이 시험의 문항이 아니면 예외를 던진다. */
    private DevExamQuestionEntity findExamQuestionOrThrow(UUID devExamId, UUID devExamQuestionId) {
        DevExamQuestionEntity question = curriculumMapper.selectExamQuestionById(devExamQuestionId);
        if (question == null || !question.getDevExamId().equals(devExamId)) {
            throw DevCurriculumExceptions.examQuestionNotFound(devExamQuestionId);
        }
        return question;
    }

    /**
     * 파일의 시험 문항을 등록한다. 열은 type, question, choices(`|`로 구분), answer, points, sortOrder이다.
     * {@code validate}는 행별 오류를 반환하고 저장하지 않으며, {@code commit}은 모든 행이 유효할 때만 저장한다.
     */
    @RequirePermission(Permissions.DEV_CURRICULUM_IMPORT)
    public ImportResult importExamQuestions(@NotNull UUID courseDevProjectId, @NotNull UUID devExamId,
            @Valid DevCurriculumImportRequest request) {
        //1. 조회 및 접근 제어
        CourseDevProjectEntity project = findProjectOrThrow(courseDevProjectId);
        if (!accessChecker.canWrite(project)) {
            throw CourseDevProjectExceptions.notFound(courseDevProjectId);
        }
        findExamOrThrow(project, devExamId);

        //2. 요청 검증
        //2.1 상태 확인
        if (project.isLocked()) {
            throw CourseDevProjectExceptions.invalidState(courseDevProjectId);
        }
        //2.2 파일 읽기
        ImportMode mode = CsvUtil.toImportMode(request.getMode());
        List<Map<String, String>> rows = CsvUtil.read(request.getFile());
        List<DevExamQuestionCreateRequest> questions = rows.stream()
                .map(DevCurriculumService::toExamQuestionCreateRequest)
                .toList();
        //2.3 행 검증
        Map<Integer, List<FieldViolation>> violationsByRow = validateExamQuestions(devExamId, rows, questions);
        if (mode == ImportMode.VALIDATE) {
            return toImportResult(mode, rows.size(), violationsByRow);
        }
        if (!violationsByRow.isEmpty()) {
            throw DevCurriculumExceptions.importFailed(violationsByRow);
        }

        //3. 생성
        //3.1 등록할 행이 있으면 프로젝트를 개발 중으로 전환
        if (!rows.isEmpty() && !startDeveloping(project)) {
            throw CourseDevProjectExceptions.invalidState(courseDevProjectId);
        }
        //3.2 문항 생성
        questions.forEach(question -> insertExamQuestion(devExamId, question));

        //4. 응답 생성 및 반환
        ImportResult result = toImportResult(mode, rows.size(), violationsByRow);
        result.setCreatedCount(rows.size());
        return result;
    }

    private static DevExamQuestionCreateRequest toExamQuestionCreateRequest(Map<String, String> row) {
        DevExamQuestionCreateRequest request = new DevExamQuestionCreateRequest();
        request.setType(DevCurriculumImportValidator.toQuestionType(row.get("type")));
        request.setQuestion(row.get("question"));
        request.setChoices(splitChoices(row.get("choices")));
        request.setAnswer(row.get("answer"));
        request.setPoints(DevCurriculumImportValidator.toInteger(row.get("points")));
        request.setSortOrder(DevCurriculumImportValidator.toInteger(row.get("sortOrder")));
        return request;
    }

    /** 빈 선택지도 버리지 않아 검증에서 오류가 된다. */
    private static List<String> splitChoices(String choices) {
        if (choices == null) {
            return null;
        }
        return Arrays.stream(choices.split("\\|", -1)).map(String::trim).toList();
    }

    /** 순서에 이미 위반이 있는지 확인한다. 위반은 열마다 하나이므로 이때는 중복을 확인하지 않는다. 값이 없거나 정수가 아닌 것도 위반이다. */
    private static boolean hasSortOrderViolation(List<FieldViolation> violations) {
        return violations.stream().anyMatch(violation -> violation.field().equals("sortOrder"));
    }

    /** 행 번호(열 이름 행 다음이 1) → 그 행의 위반. 오류가 없는 행은 담지 않는다. 파일 안에서 순서가 중복되면 뒤에 나온 행이 오류이다. */
    private Map<Integer, List<FieldViolation>> validateExamQuestions(UUID devExamId, List<Map<String, String>> rows,
            List<DevExamQuestionCreateRequest> questions) {
        Map<Integer, List<FieldViolation>> violationsByRow = new LinkedHashMap<>();
        Set<Integer> sortOrders = new HashSet<>();
        for (int i = 0; i < rows.size(); i++) {
            Integer sortOrder = questions.get(i).getSortOrder();
            List<FieldViolation> violations = new ArrayList<>(
                    importValidator.validateExamQuestion(rows.get(i), questions.get(i)));
            if (!hasSortOrderViolation(violations) && (!sortOrders.add(sortOrder)
                    || curriculumMapper.existsExamQuestionBySortOrder(devExamId, sortOrder, null))) {
                violations.add(DevCurriculumImportValidator.duplicateSortOrder(sortOrder));
            }
            if (!violations.isEmpty()) {
                violationsByRow.put(i + 1, violations);
            }
        }
        return violationsByRow;
    }

    private DevExamQuestionEntity insertExamQuestion(UUID devExamId, DevExamQuestionCreateRequest request) {
        DevExamQuestionEntity question = new DevExamQuestionEntity();
        question.setId(UuidV7.next());
        question.setDevExamId(devExamId);
        question.setType(request.getType());
        question.setQuestion(request.getQuestion());
        question.setChoicesJson(toChoicesJson(request.getType(), request.getChoices()));
        question.setAnswer(toAnswer(request.getType(), request.getAnswer()));
        question.setPoints(request.getPoints());
        question.setSortOrder(request.getSortOrder());
        question.setCreatedAt(Instant.now());
        curriculumMapper.insertExamQuestion(question);
        return question;
    }

    /** 시험이 없거나 이 프로젝트의 시험이 아니면 예외를 던진다. */
    private DevExamEntity findExamOrThrow(CourseDevProjectEntity project, UUID devExamId) {
        DevExamEntity exam = curriculumMapper.selectExamById(devExamId);
        if (exam == null || !exam.getDevCourseId().equals(project.getDevCourseId())) {
            throw DevCurriculumExceptions.examNotFound(devExamId);
        }
        return exam;
    }

    // ---------- 설문 ----------

    /** 문항을 함께 등록한다. */
    @RequirePermission(Permissions.DEV_CURRICULUM_CREATE)
    public DevSurveyIdResponse createSurvey(@NotNull UUID courseDevProjectId, @Valid DevSurveyCreateRequest request) {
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
        //2.2 문항의 선택지와 순서 확인
        List<FieldViolation> violations = checkSurveyQuestions(request.getQuestions());
        if (!violations.isEmpty()) {
            throw DevCurriculumExceptions.invalidQuestion(violations);
        }

        //3. 생성
        //3.1 프로젝트를 개발 중으로 전환
        if (!startDeveloping(project)) {
            throw CourseDevProjectExceptions.invalidState(courseDevProjectId);
        }
        //3.2 설문 생성
        DevSurveyEntity survey = insertSurvey(project.getDevCourseId(), request);

        //4. 응답 생성 및 반환
        DevSurveyIdResponse response = new DevSurveyIdResponse();
        response.setDevSurveyId(survey.getId());
        return response;
    }

    private DevSurveyEntity insertSurvey(UUID devCourseId, DevSurveyCreateRequest request) {
        Instant now = Instant.now();
        DevSurveyEntity survey = new DevSurveyEntity();
        survey.setId(UuidV7.next());
        survey.setDevCourseId(devCourseId);
        survey.setTitle(request.getTitle().trim());
        survey.setRequired(request.isRequired());
        survey.setSortOrder(request.getSortOrder());
        survey.setCreatedAt(now);
        survey.setUpdatedAt(now);
        curriculumMapper.insertSurvey(survey);
        insertSurveyQuestions(survey.getId(), request.getQuestions());
        return survey;
    }

    /** 전체 교체이다. 문항도 모두 삭제하고 다시 등록하므로 문항의 ID가 변경된다. */
    @RequirePermission(Permissions.DEV_CURRICULUM_UPDATE)
    public DevSurveyResponse updateSurvey(@NotNull UUID courseDevProjectId, @NotNull UUID devSurveyId,
            @Valid DevSurveyUpdateRequest request) {
        //1. 조회 및 접근 제어
        CourseDevProjectEntity project = findProjectOrThrow(courseDevProjectId);
        if (!accessChecker.canWrite(project)) {
            throw CourseDevProjectExceptions.notFound(courseDevProjectId);
        }
        DevSurveyEntity survey = findSurveyOrThrow(project, devSurveyId);

        //2. 요청 검증
        //2.1 상태 확인
        if (project.isLocked()) {
            throw CourseDevProjectExceptions.invalidState(courseDevProjectId);
        }
        //2.2 문항의 선택지와 순서 확인
        List<FieldViolation> violations = checkSurveyQuestions(request.getQuestions());
        if (!violations.isEmpty()) {
            throw DevCurriculumExceptions.invalidQuestion(violations);
        }

        //3. 수정
        //3.1 프로젝트를 개발 중으로 전환
        if (!startDeveloping(project)) {
            throw CourseDevProjectExceptions.invalidState(courseDevProjectId);
        }
        //3.2 설문 수정
        updateSurvey(request, survey);
        //3.3 문항 교체
        curriculumMapper.deleteSurveyQuestionsByDevSurveyId(devSurveyId);
        List<DevSurveyQuestionEntity> questions = insertSurveyQuestions(devSurveyId, request.getQuestions());

        //4. 응답 생성 및 반환
        return toSurveyResponse(survey, questions);
    }

    private void updateSurvey(DevSurveyUpdateRequest request, DevSurveyEntity survey) {
        survey.setTitle(request.getTitle().trim());
        survey.setRequired(request.isRequired());
        survey.setSortOrder(request.getSortOrder());
        survey.setUpdatedAt(Instant.now());
        curriculumMapper.updateSurvey(survey);
    }

    /** 문항마다 선택지가 유형에 맞는지, 순서가 설문 안에서 중복되지 않는지 확인한다. 위반의 필드는 {@code questions[n]}으로 시작한다. */
    private static List<FieldViolation> checkSurveyQuestions(List<DevSurveyQuestionRequest> questions) {
        List<FieldViolation> violations = new ArrayList<>();
        Set<Integer> sortOrders = new HashSet<>();
        for (int i = 0; i < questions.size(); i++) {
            DevSurveyQuestionRequest question = questions.get(i);
            if (question == null) {
                violations.add(new FieldViolation("questions[" + i + "]", null, CommonErrorCode.COMMON_REQUIRED,
                        Map.of()));
                continue;
            }
            String fieldPrefix = "questions[" + i + "].";
            QuestionValidator.checkSurveyQuestion(question.getType(), question.getChoices()).forEach(v -> violations
                    .add(new FieldViolation(fieldPrefix + v.field(), v.value(), v.reason(), v.params())));
            if (!sortOrders.add(question.getSortOrder())) {
                violations.add(new FieldViolation(fieldPrefix + "sortOrder", question.getSortOrder(),
                        CommonErrorCode.COMMON_DUPLICATE_VALUE, Map.of()));
            }
        }
        return violations;
    }

    /** 저장한 문항을 정렬 순서대로 반환한다. */
    private List<DevSurveyQuestionEntity> insertSurveyQuestions(UUID devSurveyId,
            List<DevSurveyQuestionRequest> requests) {
        return requests.stream()
                .sorted(Comparator.comparing(DevSurveyQuestionRequest::getSortOrder))
                .map(request -> insertSurveyQuestion(devSurveyId, request))
                .toList();
    }

    private DevSurveyQuestionEntity insertSurveyQuestion(UUID devSurveyId, DevSurveyQuestionRequest request) {
        DevSurveyQuestionEntity question = new DevSurveyQuestionEntity();
        question.setId(UuidV7.next());
        question.setDevSurveyId(devSurveyId);
        question.setType(request.getType());
        question.setQuestion(request.getQuestion());
        question.setChoicesJson(toChoicesJson(request.getType(), request.getChoices()));
        question.setSortOrder(request.getSortOrder());
        question.setCreatedAt(Instant.now());
        curriculumMapper.insertSurveyQuestion(question);
        return question;
    }

    /** 소속된 문항을 함께 삭제한다. */
    @RequirePermission(Permissions.DEV_CURRICULUM_DELETE)
    public void deleteSurvey(@NotNull UUID courseDevProjectId, @NotNull UUID devSurveyId) {
        //1. 조회 및 접근 제어
        CourseDevProjectEntity project = findProjectOrThrow(courseDevProjectId);
        if (!accessChecker.canWrite(project)) {
            throw CourseDevProjectExceptions.notFound(courseDevProjectId);
        }
        findSurveyOrThrow(project, devSurveyId);

        //2. 요청 검증
        if (project.isLocked()) {
            throw CourseDevProjectExceptions.invalidState(courseDevProjectId);
        }

        //3. 삭제
        //3.1 프로젝트를 개발 중으로 전환
        if (!startDeveloping(project)) {
            throw CourseDevProjectExceptions.invalidState(courseDevProjectId);
        }
        //3.2 문항 삭제
        curriculumMapper.deleteSurveyQuestionsByDevSurveyId(devSurveyId);
        //3.3 설문 삭제
        curriculumMapper.deleteSurvey(devSurveyId);
    }

    /** 설문이 없거나 이 프로젝트의 설문이 아니면 예외를 던진다. */
    private DevSurveyEntity findSurveyOrThrow(CourseDevProjectEntity project, UUID devSurveyId) {
        DevSurveyEntity survey = curriculumMapper.selectSurveyById(devSurveyId);
        if (survey == null || !survey.getDevCourseId().equals(project.getDevCourseId())) {
            throw DevCurriculumExceptions.surveyNotFound(devSurveyId);
        }
        return survey;
    }

    // ---------- 추출 ----------

    /** 모든 항목을 파일 하나에 추출한다. 항목마다 한 행이고 시험과 설문의 문항은 그 시험과 설문의 바로 다음에 온다. */
    @RequirePermission(Permissions.DEV_CURRICULUM_EXPORT)
    @Transactional(readOnly = true)
    public ExportFile export(@NotNull UUID courseDevProjectId, @Valid DevCurriculumExportRequest request) {
        //1. 조회 및 접근 제어
        CourseDevProjectEntity project = findProjectOrThrow(courseDevProjectId);
        if (!accessChecker.canRead(project)) {
            throw CourseDevProjectExceptions.notFound(courseDevProjectId);
        }

        //2. 개발 커리큘럼 조회
        UUID devCourseId = project.getDevCourseId();
        List<DevLessonEntity> lessons = curriculumMapper.selectLessonsByDevCourseId(devCourseId);
        List<DevAssignmentEntity> assignments = curriculumMapper.selectAssignmentsByDevCourseId(devCourseId);
        List<DevExamEntity> exams = curriculumMapper.selectExamsByDevCourseId(devCourseId);
        List<DevExamQuestionEntity> examQuestions = curriculumMapper.selectExamQuestionsByDevCourseId(devCourseId);
        List<DevSurveyEntity> surveys = curriculumMapper.selectSurveysByDevCourseId(devCourseId);
        List<DevSurveyQuestionEntity> surveyQuestions = curriculumMapper
                .selectSurveyQuestionsByDevCourseId(devCourseId);

        //3. 파일 생성 및 반환
        DevCurriculumResponse curriculum = toResponse(lessons, assignments, exams, examQuestions, surveys,
                surveyQuestions);
        return CsvUtil.toExportFile(request.getFormat(), "dev-curriculum-" + project.getCourseCode(), EXPORT_HEADER,
                toExportRows(curriculum));
    }

    private static List<List<Object>> toExportRows(DevCurriculumResponse curriculum) {
        List<List<Object>> rows = new ArrayList<>();
        curriculum.getLessons().forEach(lesson -> rows.add(toExportRow(lesson)));
        curriculum.getAssignments().forEach(assignment -> rows.add(toExportRow(assignment)));
        curriculum.getExams().forEach(exam -> {
            rows.add(toExportRow(exam));
            exam.getQuestions().forEach(question -> rows.add(toExportRow(exam, question)));
        });
        curriculum.getSurveys().forEach(survey -> {
            rows.add(toExportRow(survey));
            survey.getQuestions().forEach(question -> rows.add(toExportRow(survey, question)));
        });
        return rows;
    }

    /** {@link #EXPORT_HEADER}와 같은 순서의 값. 항목에 없는 값은 null이다. 아래의 toExportRow도 같다. */
    private static List<Object> toExportRow(DevLessonResponse lesson) {
        return Arrays.asList("LESSON", null, lesson.getSortOrder(), lesson.getTitle(), null, null,
                lesson.getDurationSec(), lesson.getContentUrl(), null, null, null, null, null, null, null, null);
    }

    private static List<Object> toExportRow(DevAssignmentResponse assignment) {
        return Arrays.asList("ASSIGNMENT", null, assignment.getSortOrder(), assignment.getTitle(), null,
                assignment.isRequired(), null, null, assignment.getDescription(), assignment.getMaxScore(), null, null,
                null, null, null, null);
    }

    private static List<Object> toExportRow(DevExamResponse exam) {
        return Arrays.asList("EXAM", null, exam.getSortOrder(), exam.getTitle(), null, exam.isRequired(), null, null,
                null, null, exam.getTimeLimitMin(), exam.getPassScore(), exam.getMaxAttempts(), null, null, null);
    }

    private static List<Object> toExportRow(DevExamResponse exam, DevExamQuestionResponse question) {
        return Arrays.asList("EXAM_QUESTION", exam.getTitle(), question.getSortOrder(), question.getQuestion(),
                question.getType(), null, null, null, null, null, null, null, null,
                joinChoices(question.getChoices()), question.getAnswer(), question.getPoints());
    }

    private static List<Object> toExportRow(DevSurveyResponse survey) {
        return Arrays.asList("SURVEY", null, survey.getSortOrder(), survey.getTitle(), null, survey.isRequired(), null,
                null, null, null, null, null, null, null, null, null);
    }

    private static List<Object> toExportRow(DevSurveyResponse survey, DevSurveyQuestionResponse question) {
        return Arrays.asList("SURVEY_QUESTION", survey.getTitle(), question.getSortOrder(), question.getQuestion(),
                question.getType(), null, null, null, null, null, null, null, null,
                joinChoices(question.getChoices()), null, null);
    }

    private static String joinChoices(List<String> choices) {
        return choices == null ? null : String.join(CHOICE_SEPARATOR, choices);
    }

    // ---------- 공통 ----------

    private CourseDevProjectEntity findProjectOrThrow(UUID courseDevProjectId) {
        CourseDevProjectEntity project = projectMapper.selectById(courseDevProjectId);
        if (project == null) {
            throw CourseDevProjectExceptions.notFound(courseDevProjectId);
        }
        return project;
    }

    /**
     * 생성된 상태이거나 반려된 프로젝트를 개발 중으로 전환한다. 이미 개발 중이면 저장하지 않는다. 조회한 뒤 다른 요청이 상태를 변경했으면
     * false이다.
     */
    private boolean startDeveloping(CourseDevProjectEntity project) {
        if (project.isDeveloping()) {
            return true;
        }
        DevProjectStatus from = project.getStatus();
        project.setStatus(DevProjectStatus.DEVELOPING);
        project.setUpdatedAt(Instant.now());
        return projectMapper.update(project, from) > 0;
    }

    private ImportResult toImportResult(ImportMode mode, int totalRows,
            Map<Integer, List<FieldViolation>> violationsByRow) {
        ImportResult result = new ImportResult();
        result.setMode(mode);
        result.setTotalRows(totalRows);
        result.setValidRows(totalRows - violationsByRow.size());
        result.setErrorRows(violationsByRow.size());
        violationsByRow.forEach((row, violations) -> violations.forEach(
                violation -> result.getErrors().add(toRowError(row, violation))));
        return result;
    }

    private RowError toRowError(int row, FieldViolation violation) {
        RowError error = new RowError();
        error.setRow(row);
        error.setField(violation.field());
        error.setReason(errorMessages.fieldError(violation.field(), violation.value(), violation.reason(),
                violation.params()).getReason());
        return error;
    }

    private static DevCurriculumResponse toResponse(List<DevLessonEntity> lessons,
            List<DevAssignmentEntity> assignments, List<DevExamEntity> exams,
            List<DevExamQuestionEntity> examQuestions, List<DevSurveyEntity> surveys,
            List<DevSurveyQuestionEntity> surveyQuestions) {
        DevCurriculumResponse response = new DevCurriculumResponse();
        response.setLessons(lessons.stream().map(DevCurriculumService::toLessonResponse).toList());
        response.setAssignments(assignments.stream().map(DevCurriculumService::toAssignmentResponse).toList());
        response.setExams(toExamResponses(exams, examQuestions));
        response.setSurveys(toSurveyResponses(surveys, surveyQuestions));
        return response;
    }

    private static DevLessonResponse toLessonResponse(DevLessonEntity lesson) {
        DevLessonResponse response = new DevLessonResponse();
        response.setId(lesson.getId());
        response.setTitle(lesson.getTitle());
        response.setSortOrder(lesson.getSortOrder());
        response.setDurationSec(lesson.getDurationSec());
        response.setContentUrl(lesson.getContentUrl());
        return response;
    }

    private static DevAssignmentResponse toAssignmentResponse(DevAssignmentEntity assignment) {
        DevAssignmentResponse response = new DevAssignmentResponse();
        response.setId(assignment.getId());
        response.setTitle(assignment.getTitle());
        response.setDescription(assignment.getDescription());
        response.setMaxScore(assignment.getMaxScore());
        response.setRequired(assignment.isRequired());
        response.setSortOrder(assignment.getSortOrder());
        return response;
    }

    /** 시험마다 소속된 문항을 함께 담는다. */
    private static List<DevExamResponse> toExamResponses(List<DevExamEntity> exams,
            List<DevExamQuestionEntity> questions) {
        Map<UUID, List<DevExamQuestionResponse>> questionsByExamId = questions.stream()
                .collect(Collectors.groupingBy(DevExamQuestionEntity::getDevExamId,
                        Collectors.mapping(DevCurriculumService::toExamQuestionResponse, Collectors.toList())));
        List<DevExamResponse> responses = exams.stream().map(DevCurriculumService::toExamResponse).toList();
        responses.forEach(response -> response.setQuestions(
                questionsByExamId.getOrDefault(response.getId(), List.of())));
        return responses;
    }

    /** 문항은 채우지 않는다. */
    private static DevExamResponse toExamResponse(DevExamEntity exam) {
        DevExamResponse response = new DevExamResponse();
        response.setId(exam.getId());
        response.setTitle(exam.getTitle());
        response.setTimeLimitMin(exam.getTimeLimitMin());
        response.setPassScore(exam.getPassScore());
        response.setMaxAttempts(exam.getMaxAttempts());
        response.setRequired(exam.isRequired());
        response.setSortOrder(exam.getSortOrder());
        return response;
    }

    private static DevExamQuestionResponse toExamQuestionResponse(DevExamQuestionEntity question) {
        DevExamQuestionResponse response = new DevExamQuestionResponse();
        response.setId(question.getId());
        response.setType(question.getType());
        response.setQuestion(question.getQuestion());
        response.setChoices(toChoices(question.getChoicesJson()));
        response.setAnswer(question.getAnswer());
        response.setPoints(question.getPoints());
        response.setSortOrder(question.getSortOrder());
        return response;
    }

    private static List<DevSurveyResponse> toSurveyResponses(List<DevSurveyEntity> surveys,
            List<DevSurveyQuestionEntity> questions) {
        Map<UUID, List<DevSurveyQuestionEntity>> questionsBySurveyId = questions.stream()
                .collect(Collectors.groupingBy(DevSurveyQuestionEntity::getDevSurveyId));
        return surveys.stream()
                .map(survey -> toSurveyResponse(survey, questionsBySurveyId.getOrDefault(survey.getId(), List.of())))
                .toList();
    }

    private static DevSurveyResponse toSurveyResponse(DevSurveyEntity survey,
            List<DevSurveyQuestionEntity> questions) {
        DevSurveyResponse response = new DevSurveyResponse();
        response.setId(survey.getId());
        response.setTitle(survey.getTitle());
        response.setRequired(survey.isRequired());
        response.setSortOrder(survey.getSortOrder());
        response.setQuestions(questions.stream().map(DevCurriculumService::toSurveyQuestionResponse).toList());
        return response;
    }

    private static DevSurveyQuestionResponse toSurveyQuestionResponse(DevSurveyQuestionEntity question) {
        DevSurveyQuestionResponse response = new DevSurveyQuestionResponse();
        response.setId(question.getId());
        response.setType(question.getType());
        response.setQuestion(question.getQuestion());
        response.setChoices(toChoices(question.getChoicesJson()));
        response.setSortOrder(question.getSortOrder());
        return response;
    }

    /** 선택지를 쓰는 유형(MULTIPLE)만 저장하고 다른 유형은 null이다. */
    private static String toChoicesJson(QuestionType type, List<String> choices) {
        return type == QuestionType.MULTIPLE ? JsonUtil.toJson(choices) : null;
    }

    /** 선택지를 쓰는 유형(CHOICE)만 저장하고 다른 유형은 null이다. */
    private static String toChoicesJson(SurveyQuestionType type, List<String> choices) {
        return type == SurveyQuestionType.CHOICE ? JsonUtil.toJson(choices) : null;
    }

    /** 선택지가 없는 유형은 null이다. */
    private static List<String> toChoices(String choicesJson) {
        return choicesJson == null ? null : JsonUtil.toList(choicesJson, String.class);
    }

    /** 서술형(ESSAY)은 정답이 없으므로 null이다. */
    private static String toAnswer(QuestionType type, String answer) {
        return type == QuestionType.ESSAY ? null : answer.trim();
    }
}
