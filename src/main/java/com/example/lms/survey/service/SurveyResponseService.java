package com.example.lms.survey.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import com.example.lms.classes.common.EnrollmentExceptions;
import com.example.lms.classes.common.LearningActivityEvent;
import com.example.lms.classes.service.EnrollmentChecker;
import com.example.lms.common.error.ApiException.FieldViolation;
import com.example.lms.common.file.CsvUtil;
import com.example.lms.common.file.ExportFile;
import com.example.lms.common.util.UuidV7;
import com.example.lms.course.repository.dto.SurveyQuestionType;
import com.example.lms.security.RequirePermission;
import com.example.lms.security.UserContextUtil;
import com.example.lms.survey.common.SurveyExceptions;
import com.example.lms.survey.common.SurveyResponseExceptions;
import com.example.lms.survey.common.SurveyResponsePermissions;
import com.example.lms.survey.repository.SurveyMapper;
import com.example.lms.survey.repository.SurveyResponseMapper;
import com.example.lms.survey.repository.dto.SurveyAnswerCountEntity;
import com.example.lms.survey.repository.dto.SurveyAnswerEntity;
import com.example.lms.survey.repository.dto.SurveyEntity;
import com.example.lms.survey.repository.dto.SurveyQuestionEntity;
import com.example.lms.survey.repository.dto.SurveyResponseEntity;
import com.example.lms.survey.repository.dto.SurveyTextAnswerEntity;
import com.example.lms.survey.service.dto.SurveyAnswerRequest;
import com.example.lms.survey.service.dto.SurveyQuestionSummaryResponse;
import com.example.lms.survey.service.dto.SurveyResponseCreateRequest;
import com.example.lms.survey.service.dto.SurveyResponseCreateResponse;
import com.example.lms.survey.service.dto.SurveySummaryExportRequest;
import com.example.lms.survey.service.dto.SurveySummaryResponse;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;

/**
 * 설문 응답. 학습자가 응답을 제출하고, 운영자와 설문 관리자가 응답 집계를 조회하고 추출한다. 설문과 문항의 관리는
 * {@link SurveyService}가 맡는다.
 *
 * <p>응답은 수강 건마다 한 번이고 제출한 뒤에는 수정할 수 없다. 집계는 익명이다. 응답자를 알 수 있는 값(사용자, 수강 건, 응답 ID, 제출
 * 일시)은 집계의 응답과 추출한 파일에 담지 않는다.
 */
@Service
@Validated
@RequiredArgsConstructor
@Transactional
public class SurveyResponseService {

    /** 집계에 포함하는 서술 답변의 문항별 최대 건수 */
    private static final int MAX_TEXT_ANSWERS = 100;

    private static final List<String> EXPORT_HEADER = List.of("questionOrder", "type", "question", "value", "count");

    private final SurveyResponseMapper surveyResponseMapper;
    private final SurveyMapper surveyMapper;
    private final SurveyAccessChecker accessChecker;
    private final EnrollmentChecker enrollmentChecker;
    private final ApplicationEventPublisher eventPublisher;

    /** 본인의 수강 건으로 그 차수의 설문에 응답한다. 필수 설문이면 수료 조건이 달라지므로 수료 판정을 요청한다. */
    @RequirePermission(SurveyResponsePermissions.CREATE)
    public SurveyResponseCreateResponse create(@NotNull UUID surveyId, @Valid SurveyResponseCreateRequest request) {
        //1. 조회 및 접근 제어
        //1.1 본인의 수강 건인지 확인
        UUID enrollmentId = request.getEnrollmentId();
        UUID currentUserId = UserContextUtil.getCurrentUserId();
        if (!enrollmentChecker.isOwner(enrollmentId, currentUserId)) {
            throw EnrollmentExceptions.notFound(enrollmentId);
        }
        //1.2 수강 건의 차수의 설문인지 확인
        SurveyEntity survey = surveyMapper.selectByIdAndEnrollmentId(surveyId, enrollmentId);
        if (survey == null) {
            throw SurveyExceptions.notFound(surveyId);
        }

        //2. 요청 검증
        //2.1 수강 상태, 응답 기간, 중복 제출 확인
        if (!enrollmentChecker.isOwnEnrolled(enrollmentId, currentUserId, survey.getClassId())) {
            throw EnrollmentExceptions.notEnrolled(enrollmentId);
        }
        Instant now = Instant.now();
        if (!survey.isRespondableAt(now)) {
            throw SurveyResponseExceptions.notOpen(surveyId);
        }
        if (surveyResponseMapper.existsBySurveyIdAndEnrollmentId(surveyId, enrollmentId)) {
            throw SurveyResponseExceptions.alreadySubmitted(surveyId);
        }
        //2.2 답변 확인
        List<SurveyQuestionEntity> questions = surveyMapper.selectQuestionsBySurveyId(surveyId);
        List<FieldViolation> violations = SurveyRequestValidator.checkAnswers(questions, request.getAnswers());
        if (!violations.isEmpty()) {
            throw SurveyResponseExceptions.invalidAnswers(violations);
        }

        //3. 생성
        //3.1 응답 생성. 확인한 뒤 같은 수강 건의 다른 요청이 먼저 저장했으면 0이다
        SurveyResponseEntity surveyResponse = new SurveyResponseEntity();
        surveyResponse.setId(UuidV7.next());
        surveyResponse.setSurveyId(surveyId);
        surveyResponse.setEnrollmentId(enrollmentId);
        surveyResponse.setSubmittedAt(now);
        if (surveyResponseMapper.insert(surveyResponse) == 0) {
            throw SurveyResponseExceptions.alreadySubmitted(surveyId);
        }
        //3.2 답변 생성
        insertAnswers(surveyResponse.getId(), questions, request.getAnswers());

        //4. 수료 판정 요청
        if (survey.isRequired()) {
            eventPublisher.publishEvent(new LearningActivityEvent(enrollmentId));
        }

        //5. 응답 생성 및 반환
        SurveyResponseCreateResponse response = new SurveyResponseCreateResponse();
        response.setSurveyResponseId(surveyResponse.getId());
        response.setSubmittedAt(surveyResponse.getSubmittedAt());
        return response;
    }

    /** 평점 문항은 평점만, 그 밖의 문항은 본문만 저장한다. 유형에 해당하지 않는 값은 저장하지 않는다. */
    private void insertAnswers(UUID responseId, List<SurveyQuestionEntity> questions,
            List<SurveyAnswerRequest> requests) {
        Map<UUID, SurveyQuestionType> typesById = questions.stream()
                .collect(Collectors.toMap(SurveyQuestionEntity::getId, SurveyQuestionEntity::getType));
        for (SurveyAnswerRequest request : requests) {
            SurveyAnswerEntity answer = new SurveyAnswerEntity();
            answer.setId(UuidV7.next());
            answer.setResponseId(responseId);
            answer.setQuestionId(request.getSurveyQuestionId());
            if (typesById.get(request.getSurveyQuestionId()) == SurveyQuestionType.RATING) {
                answer.setRatingValue(request.getRatingValue());
            } else {
                answer.setTextValue(request.getTextValue());
            }
            surveyResponseMapper.insertAnswer(answer);
        }
    }

    /** 응답이 없는 설문도 오류가 아니라 비어 있는 집계를 반환한다. */
    @RequirePermission(SurveyResponsePermissions.READ)
    @Transactional(readOnly = true)
    public SurveySummaryResponse getSummary(@NotNull UUID surveyId) {
        //1. 조회 및 접근 제어
        if (!accessChecker.canReadSummary(findSurveyOrThrow(surveyId))) {
            throw SurveyExceptions.notFound(surveyId);
        }

        //2. 집계
        List<SurveyQuestionEntity> questions = surveyMapper.selectQuestionsBySurveyId(surveyId);

        //3. 응답 생성 및 반환
        SurveySummaryResponse response = new SurveySummaryResponse();
        response.setResponseCount(surveyResponseMapper.selectCountBySurveyId(surveyId));
        response.setQuestions(summarize(surveyId, questions));
        return response;
    }

    /** 집계와 같은 내용을 추출한다. 문항마다 평균, 값별 건수, 서술 답변이 한 행씩이다. */
    @RequirePermission(SurveyResponsePermissions.EXPORT)
    @Transactional(readOnly = true)
    public ExportFile exportSummary(@NotNull UUID surveyId, @Valid SurveySummaryExportRequest request) {
        //1. 조회 및 접근 제어
        if (!accessChecker.canReadSummary(findSurveyOrThrow(surveyId))) {
            throw SurveyExceptions.notFound(surveyId);
        }

        //2. 집계
        List<SurveyQuestionEntity> questions = surveyMapper.selectQuestionsBySurveyId(surveyId);
        List<SurveyQuestionSummaryResponse> summaries = summarize(surveyId, questions);

        //3. 파일 생성 및 반환
        List<List<Object>> rows = new ArrayList<>();
        for (int i = 0; i < questions.size(); i++) {
            rows.addAll(toExportRows(questions.get(i), summaries.get(i)));
        }
        return CsvUtil.toExportFile(request.getFormat(), "survey-summary", EXPORT_HEADER, rows);
    }

    private static List<List<Object>> toExportRows(SurveyQuestionEntity question,
            SurveyQuestionSummaryResponse summary) {
        List<List<Object>> rows = new ArrayList<>();
        if (summary.getAverage() != null) {
            rows.add(toExportRow(question, "average", summary.getAverage()));
        }
        summary.getDistribution().forEach((value, count) -> rows.add(toExportRow(question, value, count)));
        if (summary.getTextAnswers() != null) {
            summary.getTextAnswers().forEach(text -> rows.add(toExportRow(question, text, 1)));
        }
        return rows;
    }

    /** {@link #EXPORT_HEADER}와 같은 순서의 값. */
    private static List<Object> toExportRow(SurveyQuestionEntity question, String value, Number count) {
        return List.of(question.getSortOrder(), question.getType(), question.getQuestion(), value, count);
    }

    // ---------- 내부 ----------

    private SurveyEntity findSurveyOrThrow(UUID surveyId) {
        SurveyEntity survey = surveyMapper.selectById(surveyId);
        if (survey == null) {
            throw SurveyExceptions.notFound(surveyId);
        }
        return survey;
    }

    /** 문항별 집계를 문항과 같은 순서로 생성한다. */
    private List<SurveyQuestionSummaryResponse> summarize(UUID surveyId, List<SurveyQuestionEntity> questions) {
        Map<UUID, List<SurveyAnswerCountEntity>> countsByQuestion = surveyResponseMapper.selectAnswerCounts(surveyId)
                .stream()
                .collect(Collectors.groupingBy(SurveyAnswerCountEntity::getQuestionId));
        Map<UUID, List<String>> textsByQuestion = surveyResponseMapper.selectTextAnswers(surveyId, MAX_TEXT_ANSWERS)
                .stream()
                .collect(Collectors.groupingBy(SurveyTextAnswerEntity::getQuestionId,
                        Collectors.mapping(SurveyTextAnswerEntity::getTextValue, Collectors.toList())));
        return questions.stream()
                .map(question -> toQuestionSummaryResponse(question,
                        countsByQuestion.getOrDefault(question.getId(), List.of()),
                        textsByQuestion.getOrDefault(question.getId(), List.of())))
                .toList();
    }

    private static SurveyQuestionSummaryResponse toQuestionSummaryResponse(SurveyQuestionEntity question,
            List<SurveyAnswerCountEntity> counts, List<String> textAnswers) {
        SurveyQuestionSummaryResponse response = new SurveyQuestionSummaryResponse();
        response.setSurveyQuestionId(question.getId());
        response.setType(question.getType());
        response.setDistribution(toDistribution(question.getType(), counts));
        if (question.getType() == SurveyQuestionType.RATING) {
            response.setAverage(calculateAverage(counts));
        }
        if (question.getType() == SurveyQuestionType.TEXT) {
            response.setTextAnswers(textAnswers);
        }
        return response;
    }

    /** 값 → 건수. 값의 순서로 정렬한다. */
    private static Map<String, Long> toDistribution(SurveyQuestionType type, List<SurveyAnswerCountEntity> counts) {
        Map<String, Long> distribution = new TreeMap<>();
        for (SurveyAnswerCountEntity count : counts) {
            String value = type == SurveyQuestionType.RATING ? String.valueOf(count.getRatingValue())
                    : count.getTextValue();
            distribution.put(value, count.getAnswerCount());
        }
        return distribution;
    }

    /** 평점의 평균을 소수 첫째 자리까지 반올림한다. 응답이 없으면 null이다. */
    private static BigDecimal calculateAverage(List<SurveyAnswerCountEntity> counts) {
        long answerCount = counts.stream().mapToLong(SurveyAnswerCountEntity::getAnswerCount).sum();
        if (answerCount == 0) {
            return null;
        }
        long total = counts.stream().mapToLong(count -> count.getRatingValue() * count.getAnswerCount()).sum();
        return BigDecimal.valueOf(total).divide(BigDecimal.valueOf(answerCount), 1, RoundingMode.HALF_UP);
    }
}
