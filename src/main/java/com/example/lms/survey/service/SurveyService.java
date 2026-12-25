package com.example.lms.survey.service;

import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import com.example.lms.classes.common.ClassExceptions;
import com.example.lms.classes.common.ClassPermissions;
import com.example.lms.classes.service.ClassService;
import com.example.lms.classes.service.dto.ClassResponse;
import com.example.lms.common.error.ApiException.FieldViolation;
import com.example.lms.common.util.JsonUtil;
import com.example.lms.common.util.UuidV7;
import com.example.lms.common.web.RequestContextUtil;
import com.example.lms.course.repository.dto.SurveyQuestionType;
import com.example.lms.course.service.CourseService;
import com.example.lms.course.service.dto.CourseSurveyResponse;
import com.example.lms.security.RequirePermission;
import com.example.lms.security.UserContextUtil;
import com.example.lms.survey.common.SurveyExceptions;
import com.example.lms.survey.common.SurveyPermissions;
import com.example.lms.survey.repository.SurveyMapper;
import com.example.lms.survey.repository.SurveyResponseMapper;
import com.example.lms.survey.repository.dto.SurveyEntity;
import com.example.lms.survey.repository.dto.SurveyOverviewEntity;
import com.example.lms.survey.repository.dto.SurveyQuestionEntity;
import com.example.lms.survey.service.dto.SurveyCreateRequest;
import com.example.lms.survey.service.dto.SurveyCreateResponse;
import com.example.lms.survey.service.dto.SurveyQuestionRequest;
import com.example.lms.survey.service.dto.SurveyQuestionResponse;
import com.example.lms.survey.service.dto.SurveyResponse;
import com.example.lms.survey.service.dto.SurveyUpdateRequest;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;

/**
 * 설문. 차수의 설문과 문항을 조회하고 등록, 수정, 삭제한다. 차수를 개설할 때의 복제도 맡는다. 응답의 제출과 집계는
 * {@link SurveyResponseService}가 맡는다.
 *
 * <p>응답이 한 건이라도 있으면 문항을 변경하거나 설문을 삭제할 수 없다. 조회와 수정, 삭제는 응답 기간과 무관하게 할 수 있다.
 */
@Service
@Validated
@RequiredArgsConstructor
@Transactional
public class SurveyService {

    /** 복제한 설문의 응답 종료 시각. 차수의 학습 종료일에 더한다 */
    private static final LocalTime CLOSE_TIME = LocalTime.of(23, 59, 59);

    private final SurveyMapper surveyMapper;
    private final SurveyResponseMapper surveyResponseMapper;
    private final SurveyAccessChecker accessChecker;
    private final ClassService classService;
    private final CourseService courseService;

    /** 차수의 모든 설문을 응답 시작 일시의 순서로 조회한다. 응답 기간이 아닌 설문도 조회된다. */
    @RequirePermission(SurveyPermissions.READ)
    @Transactional(readOnly = true)
    public List<SurveyResponse> search(@NotNull UUID classId) {
        //1. 접근 제어
        if (!accessChecker.canSearch(classId)) {
            throw ClassExceptions.notFound(classId);
        }

        //2. 검색
        List<SurveyOverviewEntity> surveys = surveyMapper.selectListByClassId(classId,
                UserContextUtil.getCurrentUserId());

        //3. 응답 생성 및 반환
        return surveys.stream().map(SurveyService::toResponse).toList();
    }

    @RequirePermission(SurveyPermissions.READ)
    @Transactional(readOnly = true)
    public List<SurveyQuestionResponse> searchQuestions(@NotNull UUID surveyId) {
        //1. 조회 및 접근 제어
        if (!accessChecker.canRead(findSurveyOrThrow(surveyId))) {
            throw SurveyExceptions.notFound(surveyId);
        }

        //2. 응답 생성 및 반환
        return findQuestionResponses(surveyId);
    }

    /** 문항을 함께 등록한다. 등록할 수 없는 차수는 없는 차수와 동일한 오류를 반환한다. */
    @RequirePermission(SurveyPermissions.CREATE)
    public SurveyCreateResponse create(@NotNull UUID classId, @Valid SurveyCreateRequest request) {
        //1. 접근 제어
        if (!accessChecker.canCreate(classId)) {
            throw ClassExceptions.notFound(classId);
        }

        //2. 요청 검증
        List<FieldViolation> violations = SurveyRequestValidator.checkQuestions(request.getQuestions());
        if (!violations.isEmpty()) {
            throw SurveyExceptions.invalidQuestions(violations);
        }

        //3. 생성
        //3.1 설문 생성
        SurveyEntity survey = insert(classId, request);
        //3.2 문항 생성
        insertQuestions(survey.getId(), request.getQuestions());

        //4. 응답 생성 및 반환
        SurveyCreateResponse response = new SurveyCreateResponse();
        response.setSurveyId(survey.getId());
        return response;
    }

    private SurveyEntity insert(UUID classId, SurveyCreateRequest request) {
        Instant now = Instant.now();
        SurveyEntity survey = new SurveyEntity();
        survey.setId(UuidV7.next());
        survey.setClassId(classId);
        survey.setTitle(request.getTitle().trim());
        survey.setRequired(request.isRequired());
        survey.setOpenAt(request.getOpenAt());
        survey.setCloseAt(request.getCloseAt());
        survey.setCreatedAt(now);
        survey.setUpdatedAt(now);
        surveyMapper.insert(survey);
        return survey;
    }

    /**
     * 전체 교체이다. 응답이 있으면 문항은 저장된 것과 같아야 하고 제목, 필수 여부, 응답 기간만 변경된다. 응답이 없으면 문항을 모두 삭제하고
     * 다시 등록하므로 문항의 ID가 변경된다.
     */
    @RequirePermission(SurveyPermissions.UPDATE)
    public SurveyResponse update(@NotNull UUID surveyId, @Valid SurveyUpdateRequest request) {
        //1. 조회 및 접근 제어
        SurveyEntity survey = findSurveyOrThrow(surveyId);
        if (!accessChecker.canWrite(survey)) {
            throw SurveyExceptions.notFound(surveyId);
        }

        //2. 요청 검증
        //2.1 문항의 선택지와 순서 확인
        List<FieldViolation> violations = SurveyRequestValidator.checkQuestions(request.getQuestions());
        if (!violations.isEmpty()) {
            throw SurveyExceptions.invalidQuestions(violations);
        }
        //2.2 응답이 있으면 문항이 그대로인지 확인
        boolean responded = surveyResponseMapper.existsBySurveyId(surveyId);
        if (responded && !isSameQuestions(surveyMapper.selectQuestionsBySurveyId(surveyId), request.getQuestions())) {
            throw SurveyExceptions.invalidState(surveyId);
        }

        //3. 수정
        //3.1 설문 수정
        if (update(request, survey) == 0) {
            throw SurveyExceptions.invalidState(surveyId);
        }
        //3.2 문항 교체. 응답이 있으면 문항이 그대로이므로 교체하지 않는다
        if (!responded) {
            surveyMapper.deleteQuestionsBySurveyId(surveyId);
            insertQuestions(surveyId, request.getQuestions());
        }

        //4. 응답 생성 및 반환
        SurveyResponse response = toResponse(
                surveyMapper.selectOverviewById(surveyId, UserContextUtil.getCurrentUserId()));
        response.setQuestions(findQuestionResponses(surveyId));
        return response;
    }

    /** 정렬 순서가 같은 문항끼리 유형, 문항, 선택지(순서 포함)를 비교한다. 요청에 적힌 문항의 순서는 비교하지 않는다. */
    private static boolean isSameQuestions(List<SurveyQuestionEntity> questions, List<SurveyQuestionRequest> requests) {
        if (questions.size() != requests.size()) {
            return false;
        }
        Map<Integer, SurveyQuestionRequest> requestsBySortOrder = requests.stream()
                .collect(Collectors.toMap(SurveyQuestionRequest::getSortOrder, Function.identity()));
        return questions.stream()
                .allMatch(question -> isSameQuestion(question, requestsBySortOrder.get(question.getSortOrder())));
    }

    private static boolean isSameQuestion(SurveyQuestionEntity question, SurveyQuestionRequest request) {
        if (request == null || request.getType() != question.getType()
                || !request.getQuestion().equals(question.getQuestion())) {
            return false;
        }
        return question.getType() != SurveyQuestionType.CHOICE
                || toChoices(question.getChoicesJson()).equals(request.getChoices());
    }

    private int update(SurveyUpdateRequest request, SurveyEntity survey) {
        Instant expectedUpdatedAt = survey.getUpdatedAt();
        survey.setTitle(request.getTitle().trim());
        survey.setRequired(request.isRequired());
        survey.setOpenAt(request.getOpenAt());
        survey.setCloseAt(request.getCloseAt());
        survey.setUpdatedAt(Instant.now());
        return surveyMapper.update(survey, expectedUpdatedAt);
    }

    /** 소속된 문항을 함께 삭제한다. */
    @RequirePermission(SurveyPermissions.DELETE)
    public void delete(@NotNull UUID surveyId) {
        //1. 조회 및 접근 제어
        if (!accessChecker.canWrite(findSurveyOrThrow(surveyId))) {
            throw SurveyExceptions.notFound(surveyId);
        }

        //2. 요청 검증
        if (surveyResponseMapper.existsBySurveyId(surveyId)) {
            throw SurveyExceptions.invalidState(surveyId);
        }

        //3. 삭제
        //3.1 문항 삭제
        surveyMapper.deleteQuestionsBySurveyId(surveyId);
        //3.2 설문 삭제
        if (surveyMapper.delete(surveyId) == 0) {
            throw SurveyExceptions.notFound(surveyId);
        }
    }

    // ---------- 차수 개설 ----------

    /**
     * 과정의 설문과 문항을 차수의 설문으로 복제한다. 차수가 개설될 때 한 번 실행되며 개설한 사용자의 권한을 확인한다. 응답 기간은 요청
     * 시간대로 차수의 학습 시작일 0시부터 학습 종료일 23시 59분 59초까지이다.
     */
    @RequirePermission(ClassPermissions.CREATE)
    public void copyFromCourse(@NotNull UUID classId, @NotNull UUID courseId) {
        //1. 조회. 차수나 과정이 없으면 그 모듈의 Service가 오류를 반환한다
        ClassResponse courseClass = classService.get(classId);
        List<CourseSurveyResponse> sources = courseService.get(courseId).getSurveys();

        //2. 생성
        for (CourseSurveyResponse source : sources) {
            //2.1 설문 복제
            SurveyEntity survey = insertCopy(courseClass, source);
            //2.2 문항 복제
            source.getQuestions().forEach(question -> insertQuestion(survey.getId(), question.getType(),
                    question.getQuestion(), question.getChoices(), question.getSortOrder()));
        }
    }

    private SurveyEntity insertCopy(ClassResponse courseClass, CourseSurveyResponse source) {
        ZoneId timeZone = RequestContextUtil.getTimeZone();
        Instant now = Instant.now();
        SurveyEntity survey = new SurveyEntity();
        survey.setId(UuidV7.next());
        survey.setClassId(courseClass.getId());
        survey.setTitle(source.getTitle());
        survey.setRequired(source.isRequired());
        survey.setOpenAt(courseClass.getStartDate().atStartOfDay(timeZone).toInstant());
        survey.setCloseAt(courseClass.getEndDate().atTime(CLOSE_TIME).atZone(timeZone).toInstant());
        survey.setCreatedAt(now);
        survey.setUpdatedAt(now);
        surveyMapper.insert(survey);
        return survey;
    }

    // ---------- 내부 ----------

    private SurveyEntity findSurveyOrThrow(UUID surveyId) {
        SurveyEntity survey = surveyMapper.selectById(surveyId);
        if (survey == null) {
            throw SurveyExceptions.notFound(surveyId);
        }
        return survey;
    }

    private List<SurveyQuestionResponse> findQuestionResponses(UUID surveyId) {
        return surveyMapper.selectQuestionsBySurveyId(surveyId).stream()
                .map(SurveyService::toQuestionResponse)
                .toList();
    }

    private void insertQuestions(UUID surveyId, List<SurveyQuestionRequest> requests) {
        requests.forEach(request -> insertQuestion(surveyId, request.getType(), request.getQuestion(),
                request.getChoices(), request.getSortOrder()));
    }

    /** 선택지는 선택지를 쓰는 유형(CHOICE)만 저장한다. */
    private void insertQuestion(UUID surveyId, SurveyQuestionType type, String text, List<String> choices,
            int sortOrder) {
        SurveyQuestionEntity question = new SurveyQuestionEntity();
        question.setId(UuidV7.next());
        question.setSurveyId(surveyId);
        question.setType(type);
        question.setQuestion(text);
        question.setChoicesJson(type == SurveyQuestionType.CHOICE ? JsonUtil.toJson(choices) : null);
        question.setSortOrder(sortOrder);
        question.setCreatedAt(Instant.now());
        surveyMapper.insertQuestion(question);
    }

    private static SurveyResponse toResponse(SurveyOverviewEntity survey) {
        SurveyResponse response = new SurveyResponse();
        response.setId(survey.getId());
        response.setClassId(survey.getClassId());
        response.setTitle(survey.getTitle());
        response.setRequired(survey.isRequired());
        response.setOpenAt(survey.getOpenAt());
        response.setCloseAt(survey.getCloseAt());
        response.setResponseCount(survey.getResponseCount());
        response.setSubmitted(survey.isSubmitted());
        return response;
    }

    private static SurveyQuestionResponse toQuestionResponse(SurveyQuestionEntity question) {
        SurveyQuestionResponse response = new SurveyQuestionResponse();
        response.setId(question.getId());
        response.setSurveyId(question.getSurveyId());
        response.setType(question.getType());
        response.setQuestion(question.getQuestion());
        response.setChoices(toChoices(question.getChoicesJson()));
        response.setSortOrder(question.getSortOrder());
        return response;
    }

    /** 선택지가 없는 유형은 null이다. */
    private static List<String> toChoices(String choicesJson) {
        return choicesJson == null ? null : JsonUtil.toList(choicesJson, String.class);
    }
}
