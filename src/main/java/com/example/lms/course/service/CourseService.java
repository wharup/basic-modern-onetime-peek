package com.example.lms.course.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import com.example.lms.common.file.CsvUtil;
import com.example.lms.common.file.ExportFile;
import com.example.lms.common.paging.PageQuery;
import com.example.lms.common.paging.PageResponse;
import com.example.lms.common.util.JsonUtil;
import com.example.lms.common.util.UuidV7;
import com.example.lms.course.common.CourseExceptions;
import com.example.lms.course.repository.CourseMapper;
import com.example.lms.course.repository.dto.CourseAssignmentEntity;
import com.example.lms.course.repository.dto.CourseEntity;
import com.example.lms.course.repository.dto.CourseExamEntity;
import com.example.lms.course.repository.dto.CourseExamQuestionEntity;
import com.example.lms.course.repository.dto.CourseLessonEntity;
import com.example.lms.course.repository.dto.CourseQueryCriteria;
import com.example.lms.course.repository.dto.CourseStatus;
import com.example.lms.course.repository.dto.CourseSurveyEntity;
import com.example.lms.course.repository.dto.CourseSurveyQuestionEntity;
import com.example.lms.course.service.dto.CourseAssignmentResponse;
import com.example.lms.course.service.dto.CourseContent;
import com.example.lms.course.service.dto.CourseCountsResponse;
import com.example.lms.course.service.dto.CourseExamQuestionResponse;
import com.example.lms.course.service.dto.CourseExamResponse;
import com.example.lms.course.service.dto.CourseExportRequest;
import com.example.lms.course.service.dto.CourseLessonResponse;
import com.example.lms.course.service.dto.CoursePublishRequest;
import com.example.lms.course.service.dto.CoursePublishResponse;
import com.example.lms.course.service.dto.CourseResponse;
import com.example.lms.course.service.dto.CourseSearchRequest;
import com.example.lms.course.service.dto.CourseSort;
import com.example.lms.course.service.dto.CourseSurveyQuestionResponse;
import com.example.lms.course.service.dto.CourseSurveyResponse;
import com.example.lms.course.service.dto.CourseUpdateRequest;
import com.example.lms.security.Permissions;
import com.example.lms.security.RequirePermission;
import com.example.lms.security.UserContextUtil;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;

/**
 * 과정. 과정을 표준 구성(차시, 과제, 시험, 설문)과 함께 등록하고 조회, 수정, 사용 중단, 추출한다. 과정에는 접근 범위가 없어 권한만
 * 확인한다. 표준 구성은 등록한 뒤 변경할 수 없으며, 변경하려면 개발 프로젝트로 개정해 새 버전을 등록한다.
 *
 * <p>다른 모듈은 {@link #get}으로 과정과 표준 구성을 읽는다. 과정 등록의 API와 프로젝트의 확인은 development 모듈이 맡고
 * {@link #publish}를 부른다.
 */
@Service
@Validated
@RequiredArgsConstructor
@Transactional
public class CourseService {

    private static final List<String> EXPORT_HEADER = List.of("id", "code", "versionNo", "title", "status",
            "defaultMinProgressRate", "sourceProjectId", "publishedAt", "classCount");

    /** 등록할 때 기본 최소 진도율을 지정하지 않으면 쓰는 값 */
    private static final BigDecimal DEFAULT_MIN_PROGRESS_RATE = new BigDecimal("80.00");

    private final CourseMapper mapper;

    @RequirePermission(Permissions.COURSE_READ)
    @Transactional(readOnly = true)
    public PageResponse<CourseResponse> search(@Valid CourseSearchRequest request) {
        //1. 조회
        CourseQueryCriteria queryCriteria = createQueryCriteria(request);
        List<CourseEntity> courses = mapper.selectList(queryCriteria);
        long total = mapper.selectCount(queryCriteria);

        //2. 응답 생성 및 반환
        List<CourseResponse> responses = courses.stream().map(CourseService::toResponse).toList();
        return PageResponse.of(responses, queryCriteria.getPage(), total);
    }

    private static CourseQueryCriteria createQueryCriteria(CourseSearchRequest request) {
        CourseQueryCriteria queryCriteria = new CourseQueryCriteria();
        queryCriteria.setStatus(request.getStatus());
        queryCriteria.setCode(request.getCode());
        queryCriteria.setKeyword(request.getKeyword());
        queryCriteria.setPage(PageQuery.of(request.getPage(), request.getSize(), CourseSort.class, request.getSort()));
        return queryCriteria;
    }

    /** 목록과 같은 조건의 과정 전체를 등록 일시의 최신순으로 추출한다. */
    @RequirePermission(Permissions.COURSE_EXPORT)
    @Transactional(readOnly = true)
    public ExportFile export(@Valid CourseExportRequest request) {
        //1. 조회
        List<CourseEntity> courses = mapper.selectList(createQueryCriteria(request));

        //2. 파일 생성 및 반환
        List<List<Object>> rows = courses.stream().map(CourseService::toExportRow).toList();
        return CsvUtil.toExportFile(request.getFormat(), "courses", EXPORT_HEADER, rows);
    }

    /** 상한을 초과했는지 확인할 수 있도록 상한보다 한 건 많게 조회한다. */
    private static CourseQueryCriteria createQueryCriteria(CourseExportRequest request) {
        CourseQueryCriteria queryCriteria = new CourseQueryCriteria();
        queryCriteria.setStatus(request.getStatus());
        queryCriteria.setCode(request.getCode());
        queryCriteria.setKeyword(request.getKeyword());
        queryCriteria.setPage(PageQuery.forExport(CourseSort.class));
        return queryCriteria;
    }

    /** {@link #EXPORT_HEADER}와 같은 순서의 값. */
    private static List<Object> toExportRow(CourseEntity course) {
        return Arrays.asList(course.getId(), course.getCode(), course.getVersionNo(), course.getTitle(),
                course.getStatus(), course.getDefaultMinProgressRate(), course.getSourceProjectId(),
                course.getPublishedAt(), course.getClassCount());
    }

    /** 표준 구성을 함께 조회한다. 시험 문항에는 정답이 있다. 다른 모듈이 차수나 개정 프로젝트로 복제할 때도 쓴다. */
    @RequirePermission(Permissions.COURSE_READ)
    @Transactional(readOnly = true)
    public CourseResponse get(@NotNull UUID courseId) {
        //1. 조회
        CourseEntity course = findCourseOrThrow(courseId);

        //2. 응답 생성 및 반환
        CourseResponse response = toResponse(course);
        response.setLessons(mapper.selectLessonsByCourseId(courseId).stream()
                .map(CourseService::toLessonResponse).toList());
        response.setAssignments(mapper.selectAssignmentsByCourseId(courseId).stream()
                .map(CourseService::toAssignmentResponse).toList());
        response.setExams(toExamResponses(mapper.selectExamsByCourseId(courseId),
                mapper.selectExamQuestionsByCourseId(courseId)));
        response.setSurveys(toSurveyResponses(mapper.selectSurveysByCourseId(courseId),
                mapper.selectSurveyQuestionsByCourseId(courseId)));
        return response;
    }

    /** 메타 정보만 전체 교체한다. 과정 코드, 버전, 과정 종류, 표준 구성은 변경하지 않는다. */
    @RequirePermission(Permissions.COURSE_UPDATE)
    public CourseResponse update(@NotNull UUID courseId, @Valid CourseUpdateRequest request) {
        //1. 조회
        CourseEntity course = findCourseOrThrow(courseId);

        //2. 요청 검증
        if (course.isDeprecated()) {
            throw CourseExceptions.invalidState(courseId);
        }

        //3. 수정
        if (update(request, course) == 0) {
            throw CourseExceptions.invalidState(courseId);
        }

        //4. 응답 생성 및 반환
        return toResponse(course);
    }

    private int update(CourseUpdateRequest request, CourseEntity course) {
        course.setTitle(request.getTitle().trim());
        course.setObjective(request.getObjective());
        course.setDescription(request.getDescription());
        course.setDefaultMinProgressRate(request.getDefaultMinProgressRate());
        course.setUpdatedAt(Instant.now());
        return mapper.update(course, course.getStatus());
    }

    /** 새 차수를 개설하거나 개정할 수 없게 한다. 이미 개설한 차수는 그대로 둔다. 사용 중단은 종료 상태이다. */
    @RequirePermission(Permissions.COURSE_DEPRECATE)
    public CourseResponse deprecate(@NotNull UUID courseId) {
        //1. 조회
        CourseEntity course = findCourseOrThrow(courseId);

        //2. 요청 검증
        if (course.isDeprecated()) {
            throw CourseExceptions.invalidState(courseId);
        }

        //3. 수정
        if (updateStatus(course, CourseStatus.DEPRECATED) == 0) {
            throw CourseExceptions.invalidState(courseId);
        }

        //4. 응답 생성 및 반환
        return toResponse(course);
    }

    /**
     * 승인된 개발 프로젝트의 내용으로 과정을 등록하고 표준 구성을 새 ID로 저장한다. 신규이면 버전 1, 개정이면 같은 코드의 가장 큰 버전
     * 다음 번호이다. 프로젝트가 승인되었는지는 부르는 쪽(development)이 확인한다.
     */
    @RequirePermission(Permissions.COURSE_PUBLISH)
    public CoursePublishResponse publish(@Valid CoursePublishRequest request) {
        //1. 요청 검증
        //1.1 이미 등록한 프로젝트인지 확인
        if (mapper.existsBySourceProjectId(request.getCourseDevProjectId())) {
            throw CourseExceptions.alreadyPublished(request.getCourseDevProjectId());
        }
        //1.2 개정 대상 과정의 상태 확인
        UUID targetCourseId = request.getTargetCourseId();
        if (targetCourseId != null && findCourseOrThrow(targetCourseId).isDeprecated()) {
            throw CourseExceptions.invalidState(targetCourseId);
        }

        //2. 이전 버전 사용 중단. 새 버전이 포함되지 않도록 생성하기 전에 한다
        if (request.isDeprecatePrevious()) {
            deprecateActiveVersions(request.getContent().getCode());
        }

        //3. 생성
        //3.1 과정 생성
        CourseEntity course = insert(request);
        //3.2 표준 구성 생성
        CourseCountsResponse counts = insertStandardItems(course.getId(), request.getContent());

        //4. 응답 생성 및 반환
        return toPublishResponse(course, counts);
    }

    /** 조회한 뒤 다른 요청이 먼저 사용 중단한 버전은 이미 원하는 상태이므로 오류로 다루지 않는다. */
    private void deprecateActiveVersions(String code) {
        for (CourseEntity course : mapper.selectListByCodeAndStatus(code, CourseStatus.ACTIVE)) {
            updateStatus(course, CourseStatus.DEPRECATED);
        }
    }

    private CourseEntity insert(CoursePublishRequest request) {
        CourseContent content = request.getContent();
        Instant now = Instant.now();
        CourseEntity course = new CourseEntity();
        course.setId(UuidV7.next());
        course.setSourceProjectId(request.getCourseDevProjectId());
        course.setCode(content.getCode());
        course.setVersionNo(request.getTargetCourseId() == null ? 1
                : mapper.selectMaxVersionNoByCode(content.getCode()) + 1);
        course.setTitle(content.getTitle());
        course.setObjective(content.getObjective());
        course.setDescription(content.getDescription());
        course.setCourseType(content.getCourseType());
        course.setDefaultMinProgressRate(request.getDefaultMinProgressRate() == null ? DEFAULT_MIN_PROGRESS_RATE
                : request.getDefaultMinProgressRate());
        course.setStatus(CourseStatus.ACTIVE);
        course.setPublishedAt(now);
        course.setCreatedBy(UserContextUtil.getCurrentUserId());
        course.setCreatedAt(now);
        course.setUpdatedAt(now);
        mapper.insert(course);
        return course;
    }

    /** 차시, 과제, 시험, 설문을 저장하고 종류별 건수를 반환한다. */
    private CourseCountsResponse insertStandardItems(UUID courseId, CourseContent content) {
        content.getLessons().forEach(lesson -> insertLesson(courseId, lesson));
        content.getAssignments().forEach(assignment -> insertAssignment(courseId, assignment));
        content.getExams().forEach(exam -> insertExam(courseId, exam));
        content.getSurveys().forEach(survey -> insertSurvey(courseId, survey));

        CourseCountsResponse counts = new CourseCountsResponse();
        counts.setLessons(content.getLessons().size());
        counts.setAssignments(content.getAssignments().size());
        counts.setExams(content.getExams().size());
        counts.setExamQuestions(content.getExams().stream().mapToInt(exam -> exam.getQuestions().size()).sum());
        counts.setSurveys(content.getSurveys().size());
        counts.setSurveyQuestions(content.getSurveys().stream().mapToInt(survey -> survey.getQuestions().size()).sum());
        return counts;
    }

    private void insertLesson(UUID courseId, CourseContent.Lesson source) {
        CourseLessonEntity lesson = new CourseLessonEntity();
        lesson.setId(UuidV7.next());
        lesson.setCourseId(courseId);
        lesson.setTitle(source.getTitle());
        lesson.setSortOrder(source.getSortOrder());
        lesson.setDurationSec(source.getDurationSec());
        lesson.setContentUrl(source.getContentUrl());
        mapper.insertLesson(lesson);
    }

    private void insertAssignment(UUID courseId, CourseContent.Assignment source) {
        CourseAssignmentEntity assignment = new CourseAssignmentEntity();
        assignment.setId(UuidV7.next());
        assignment.setCourseId(courseId);
        assignment.setTitle(source.getTitle());
        assignment.setDescription(source.getDescription());
        assignment.setMaxScore(source.getMaxScore());
        assignment.setRequired(source.isRequired());
        assignment.setSortOrder(source.getSortOrder());
        mapper.insertAssignment(assignment);
    }

    private void insertExam(UUID courseId, CourseContent.Exam source) {
        CourseExamEntity exam = new CourseExamEntity();
        exam.setId(UuidV7.next());
        exam.setCourseId(courseId);
        exam.setTitle(source.getTitle());
        exam.setTimeLimitMin(source.getTimeLimitMin());
        exam.setPassScore(source.getPassScore());
        exam.setMaxAttempts(source.getMaxAttempts());
        exam.setRequired(source.isRequired());
        exam.setSortOrder(source.getSortOrder());
        mapper.insertExam(exam);
        source.getQuestions().forEach(question -> insertExamQuestion(exam.getId(), question));
    }

    private void insertExamQuestion(UUID courseExamId, CourseContent.ExamQuestion source) {
        CourseExamQuestionEntity question = new CourseExamQuestionEntity();
        question.setId(UuidV7.next());
        question.setCourseExamId(courseExamId);
        question.setType(source.getType());
        question.setQuestion(source.getQuestion());
        question.setChoicesJson(toChoicesJson(source.getChoices()));
        question.setAnswer(source.getAnswer());
        question.setPoints(source.getPoints());
        question.setSortOrder(source.getSortOrder());
        mapper.insertExamQuestion(question);
    }

    private void insertSurvey(UUID courseId, CourseContent.Survey source) {
        CourseSurveyEntity survey = new CourseSurveyEntity();
        survey.setId(UuidV7.next());
        survey.setCourseId(courseId);
        survey.setTitle(source.getTitle());
        survey.setRequired(source.isRequired());
        survey.setSortOrder(source.getSortOrder());
        mapper.insertSurvey(survey);
        source.getQuestions().forEach(question -> insertSurveyQuestion(survey.getId(), question));
    }

    private void insertSurveyQuestion(UUID courseSurveyId, CourseContent.SurveyQuestion source) {
        CourseSurveyQuestionEntity question = new CourseSurveyQuestionEntity();
        question.setId(UuidV7.next());
        question.setCourseSurveyId(courseSurveyId);
        question.setType(source.getType());
        question.setQuestion(source.getQuestion());
        question.setChoicesJson(toChoicesJson(source.getChoices()));
        question.setSortOrder(source.getSortOrder());
        mapper.insertSurveyQuestion(question);
    }

    private static CoursePublishResponse toPublishResponse(CourseEntity course, CourseCountsResponse counts) {
        CoursePublishResponse response = new CoursePublishResponse();
        response.setId(course.getId());
        response.setCode(course.getCode());
        response.setVersionNo(course.getVersionNo());
        response.setTitle(course.getTitle());
        response.setStatus(course.getStatus());
        response.setPublishedAt(course.getPublishedAt());
        response.setCounts(counts);
        return response;
    }

    private int updateStatus(CourseEntity course, CourseStatus to) {
        CourseStatus from = course.getStatus();
        course.setStatus(to);
        course.setUpdatedAt(Instant.now());
        return mapper.update(course, from);
    }

    private CourseEntity findCourseOrThrow(UUID courseId) {
        CourseEntity course = mapper.selectById(courseId);
        if (course == null) {
            throw CourseExceptions.notFound(courseId);
        }
        return course;
    }

    /** 표준 구성은 채우지 않는다. */
    private static CourseResponse toResponse(CourseEntity course) {
        CourseResponse response = new CourseResponse();
        response.setId(course.getId());
        response.setCode(course.getCode());
        response.setVersionNo(course.getVersionNo());
        response.setTitle(course.getTitle());
        response.setObjective(course.getObjective());
        response.setDescription(course.getDescription());
        response.setCourseType(course.getCourseType());
        response.setStatus(course.getStatus());
        response.setDefaultMinProgressRate(course.getDefaultMinProgressRate());
        response.setSourceProjectId(course.getSourceProjectId());
        response.setPublishedAt(course.getPublishedAt());
        response.setClassCount(course.getClassCount());
        return response;
    }

    private static CourseLessonResponse toLessonResponse(CourseLessonEntity lesson) {
        CourseLessonResponse response = new CourseLessonResponse();
        response.setId(lesson.getId());
        response.setTitle(lesson.getTitle());
        response.setSortOrder(lesson.getSortOrder());
        response.setDurationSec(lesson.getDurationSec());
        response.setContentUrl(lesson.getContentUrl());
        return response;
    }

    private static CourseAssignmentResponse toAssignmentResponse(CourseAssignmentEntity assignment) {
        CourseAssignmentResponse response = new CourseAssignmentResponse();
        response.setId(assignment.getId());
        response.setTitle(assignment.getTitle());
        response.setDescription(assignment.getDescription());
        response.setMaxScore(assignment.getMaxScore());
        response.setRequired(assignment.isRequired());
        response.setSortOrder(assignment.getSortOrder());
        return response;
    }

    private static List<CourseExamResponse> toExamResponses(List<CourseExamEntity> exams,
            List<CourseExamQuestionEntity> questions) {
        Map<UUID, List<CourseExamQuestionResponse>> questionsByExamId = questions.stream()
                .collect(Collectors.groupingBy(CourseExamQuestionEntity::getCourseExamId,
                        Collectors.mapping(CourseService::toExamQuestionResponse, Collectors.toList())));
        return exams.stream()
                .map(exam -> toExamResponse(exam, questionsByExamId.getOrDefault(exam.getId(), List.of())))
                .toList();
    }

    private static CourseExamResponse toExamResponse(CourseExamEntity exam,
            List<CourseExamQuestionResponse> questions) {
        CourseExamResponse response = new CourseExamResponse();
        response.setId(exam.getId());
        response.setTitle(exam.getTitle());
        response.setTimeLimitMin(exam.getTimeLimitMin());
        response.setPassScore(exam.getPassScore());
        response.setMaxAttempts(exam.getMaxAttempts());
        response.setRequired(exam.isRequired());
        response.setSortOrder(exam.getSortOrder());
        response.setQuestions(questions);
        return response;
    }

    private static CourseExamQuestionResponse toExamQuestionResponse(CourseExamQuestionEntity question) {
        CourseExamQuestionResponse response = new CourseExamQuestionResponse();
        response.setId(question.getId());
        response.setType(question.getType());
        response.setQuestion(question.getQuestion());
        response.setChoices(toChoices(question.getChoicesJson()));
        response.setAnswer(question.getAnswer());
        response.setPoints(question.getPoints());
        response.setSortOrder(question.getSortOrder());
        return response;
    }

    private static List<CourseSurveyResponse> toSurveyResponses(List<CourseSurveyEntity> surveys,
            List<CourseSurveyQuestionEntity> questions) {
        Map<UUID, List<CourseSurveyQuestionResponse>> questionsBySurveyId = questions.stream()
                .collect(Collectors.groupingBy(CourseSurveyQuestionEntity::getCourseSurveyId,
                        Collectors.mapping(CourseService::toSurveyQuestionResponse, Collectors.toList())));
        return surveys.stream()
                .map(survey -> toSurveyResponse(survey, questionsBySurveyId.getOrDefault(survey.getId(), List.of())))
                .toList();
    }

    private static CourseSurveyResponse toSurveyResponse(CourseSurveyEntity survey,
            List<CourseSurveyQuestionResponse> questions) {
        CourseSurveyResponse response = new CourseSurveyResponse();
        response.setId(survey.getId());
        response.setTitle(survey.getTitle());
        response.setRequired(survey.isRequired());
        response.setSortOrder(survey.getSortOrder());
        response.setQuestions(questions);
        return response;
    }

    private static CourseSurveyQuestionResponse toSurveyQuestionResponse(CourseSurveyQuestionEntity question) {
        CourseSurveyQuestionResponse response = new CourseSurveyQuestionResponse();
        response.setId(question.getId());
        response.setType(question.getType());
        response.setQuestion(question.getQuestion());
        response.setChoices(toChoices(question.getChoicesJson()));
        response.setSortOrder(question.getSortOrder());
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
