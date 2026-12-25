package com.example.lms.learning.service;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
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
import com.example.lms.common.paging.PageQuery;
import com.example.lms.common.paging.PageResponse;
import com.example.lms.common.util.JsonUtil;
import com.example.lms.common.util.UuidV7;
import com.example.lms.course.common.QuestionValidator;
import com.example.lms.course.repository.dto.QuestionType;
import com.example.lms.learning.common.ExamAnswerExceptions;
import com.example.lms.learning.common.ExamAnswerPermissions;
import com.example.lms.learning.common.ExamAttemptExceptions;
import com.example.lms.learning.common.ExamAttemptPermissions;
import com.example.lms.learning.common.ExamExceptions;
import com.example.lms.learning.repository.ExamAnswerMapper;
import com.example.lms.learning.repository.ExamAttemptMapper;
import com.example.lms.learning.repository.ExamMapper;
import com.example.lms.learning.repository.ExamQuestionMapper;
import com.example.lms.learning.repository.dto.AttemptStatus;
import com.example.lms.learning.repository.dto.EssayAnswerEntity;
import com.example.lms.learning.repository.dto.ExamAnswerEntity;
import com.example.lms.learning.repository.dto.ExamAnswerExportEntity;
import com.example.lms.learning.repository.dto.ExamAnswerQueryCriteria;
import com.example.lms.learning.repository.dto.ExamAttemptEntity;
import com.example.lms.learning.repository.dto.ExamAttemptOverviewEntity;
import com.example.lms.learning.repository.dto.ExamAttemptQueryCriteria;
import com.example.lms.learning.repository.dto.ExamEntity;
import com.example.lms.learning.repository.dto.ExamQuestionEntity;
import com.example.lms.learning.service.dto.ExamAnswerExportRequest;
import com.example.lms.learning.service.dto.ExamAnswerGradeRequest;
import com.example.lms.learning.service.dto.ExamAnswerGradeResponse;
import com.example.lms.learning.service.dto.ExamAnswerResponse;
import com.example.lms.learning.service.dto.ExamAnswerSaveRequest;
import com.example.lms.learning.service.dto.ExamAnswerSearchRequest;
import com.example.lms.learning.service.dto.ExamAnswerSort;
import com.example.lms.learning.service.dto.ExamAttemptExportRequest;
import com.example.lms.learning.service.dto.ExamAttemptQuestionResponse;
import com.example.lms.learning.service.dto.ExamAttemptResponse;
import com.example.lms.learning.service.dto.ExamAttemptResultResponse;
import com.example.lms.learning.service.dto.ExamAttemptSearchRequest;
import com.example.lms.learning.service.dto.ExamAttemptSort;
import com.example.lms.learning.service.dto.ExamAttemptStartRequest;
import com.example.lms.learning.service.dto.ExamAttemptSubmitResponse;
import com.example.lms.learning.service.dto.ExamResultAnswerResponse;
import com.example.lms.learning.service.dto.ExamSavedAnswerResponse;
import com.example.lms.security.RequirePermission;
import com.example.lms.security.RequireSystem;
import com.example.lms.security.UserContextUtil;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;

/**
 * 시험 응시. 학습자가 응시를 시작해 답안을 저장하고 제출하며, 담당자가 응시와 답안을 조회, 추출하고 강사가 서술형을 채점한다. 종료 시각이 지난
 * 응시의 자동 제출(시스템 처리)도 맡는다. 시험과 문항의 관리는 {@link ExamService}가 맡고 채점과 점수의 계산은
 * {@link ExamScoreCalculator}가 한다. 수료 판정은 이벤트를 받은 completion 모듈이 한다.
 *
 * <p>응시는 제출하면 객관식과 단답형이 자동 채점된다. 채점하지 않은 서술형 답안이 없으면 점수와 합격 여부가 확정되고(GRADED), 있으면 강사가
 * 모두 채점할 때 확정된다. 답안의 저장과 채점은 응시 행을 잠그고 처리해 제출이나 다른 채점과 겹치지 않게 한다.
 */
@Service
@Validated
@RequiredArgsConstructor
@Transactional
public class ExamAttemptService {

    private static final List<String> EXPORT_HEADER = List.of("examAttemptId", "enrollmentId", "userName",
            "attemptNo", "status", "score", "passed", "startedAt", "submittedAt");

    private static final List<String> ANSWER_EXPORT_HEADER = List.of("examAttemptId", "userName", "attemptNo",
            "questionOrder", "type", "question", "answerText", "correct", "score", "points");

    private final ExamAttemptMapper attemptMapper;
    private final ExamAnswerMapper answerMapper;
    private final ExamMapper examMapper;
    private final ExamQuestionMapper questionMapper;
    private final ExamAccessChecker accessChecker;
    private final EnrollmentChecker enrollmentChecker;
    private final ApplicationEventPublisher eventPublisher;

    /**
     * 본인의 수강 건으로 응시를 시작한다. 종료 시각이 지났는데 아직 제출되지 않은 응시가 있으면 배치를 기다리지 않고 자동 제출한 뒤 새 응시를
     * 시작한다.
     */
    @RequirePermission(ExamAttemptPermissions.CREATE)
    public ExamAttemptResponse start(@NotNull UUID examId, @Valid ExamAttemptStartRequest request) {
        //1. 조회 및 접근 제어
        UUID currentUserId = UserContextUtil.getCurrentUserId();
        UUID enrollmentId = request.getEnrollmentId();
        if (!enrollmentChecker.isOwner(enrollmentId, currentUserId)) {
            throw EnrollmentExceptions.notFound(enrollmentId);
        }
        ExamEntity exam = examMapper.selectByIdAndEnrollmentId(examId, enrollmentId);
        if (exam == null) {
            throw ExamExceptions.notFound(examId);
        }

        //2. 요청 검증
        Instant now = Instant.now();
        //2.1 수강 상태와 응시 기간
        if (!enrollmentChecker.isOwnEnrolled(enrollmentId, currentUserId, exam.getClassId())) {
            throw EnrollmentExceptions.notEnrolled(enrollmentId);
        }
        if (!exam.isOpenAt(now)) {
            throw ExamExceptions.notOpen(exam);
        }
        //2.2 진행 중인 응시. 종료 시각이 지났으면 자동 제출한다
        List<ExamAttemptEntity> attempts = attemptMapper.selectListByExamIdAndEnrollmentId(examId, enrollmentId);
        for (ExamAttemptEntity attempt : attempts) {
            if (attempt.isInProgress() && !attempt.isExpiredAt(now)) {
                throw ExamAttemptExceptions.invalidState(attempt.getId());
            }
            if (attempt.isInProgress()) {
                submitAndGrade(attempt, now);
            }
        }
        //2.3 자동 제출로 합격해 수료했으면 새로 응시할 수 없다. 이때 자동 제출과 수료도 롤백되고 배치가 처리한다
        if (!enrollmentChecker.isOwnEnrolled(enrollmentId, currentUserId, exam.getClassId())) {
            throw EnrollmentExceptions.notEnrolled(enrollmentId);
        }
        //2.4 응시 횟수
        if (attempts.size() >= exam.getMaxAttempts()) {
            throw ExamExceptions.attemptLimitExceeded(exam);
        }

        //3. 생성
        ExamAttemptEntity attempt = insert(exam, enrollmentId, attempts.size() + 1, now);

        //4. 응답 생성 및 반환
        ExamAttemptResponse response = toResponse(attemptMapper.selectOverviewById(attempt.getId()));
        response.setQuestions(toQuestionResponses(questionMapper.selectListByExamId(examId)));
        return response;
    }

    private ExamAttemptEntity insert(ExamEntity exam, UUID enrollmentId, int attemptNo, Instant now) {
        ExamAttemptEntity attempt = new ExamAttemptEntity();
        attempt.setId(UuidV7.next());
        attempt.setExamId(exam.getId());
        attempt.setEnrollmentId(enrollmentId);
        attempt.setAttemptNo(attemptNo);
        attempt.setStatus(AttemptStatus.IN_PROGRESS);
        attempt.setStartedAt(now);
        attempt.setExpiresAt(ExamScoreCalculator.toExpiresAt(exam, now));
        attempt.setUpdatedAt(now);
        attemptMapper.insert(attempt);
        return attempt;
    }

    /** 응시자 본인만 조회한다. 이어서 응시할 수 있도록 저장한 답안을 함께 응답한다. */
    @RequirePermission(ExamAttemptPermissions.READ)
    @Transactional(readOnly = true)
    public ExamAttemptResponse get(@NotNull UUID examAttemptId) {
        //1. 조회 및 접근 제어
        ExamAttemptEntity attempt = findAttemptOrThrow(examAttemptId);
        if (!accessChecker.canWrite(attempt)) {
            throw ExamAttemptExceptions.notFound(examAttemptId);
        }

        //2. 문항과 답안 조회
        List<ExamQuestionEntity> questions = questionMapper.selectListByExamId(attempt.getExamId());
        Map<UUID, ExamAnswerEntity> answerByQuestionId = findAnswersByQuestionId(examAttemptId);

        //3. 응답 생성 및 반환
        ExamAttemptResponse response = toResponse(attemptMapper.selectOverviewById(examAttemptId));
        response.setQuestions(toQuestionResponses(questions));
        response.setSavedAnswers(toSavedAnswerResponses(questions, answerByQuestionId));
        return response;
    }

    /** 답한 문항만 문항의 정렬 순서대로 응답한다. */
    private static List<ExamSavedAnswerResponse> toSavedAnswerResponses(List<ExamQuestionEntity> questions,
            Map<UUID, ExamAnswerEntity> answerByQuestionId) {
        return questions.stream()
                .map(question -> answerByQuestionId.get(question.getId()))
                .filter(answer -> answer != null && answer.getAnswerText() != null)
                .map(ExamAttemptService::toSavedAnswerResponse)
                .toList();
    }

    private static ExamSavedAnswerResponse toSavedAnswerResponse(ExamAnswerEntity answer) {
        ExamSavedAnswerResponse response = new ExamSavedAnswerResponse();
        response.setExamQuestionId(answer.getQuestionId());
        response.setAnswerText(answer.getAnswerText());
        return response;
    }

    /** 진행 중인 응시의 문항 하나에 답안을 저장한다. 이미 저장한 답안은 교체한다. */
    @RequirePermission(ExamAttemptPermissions.UPDATE)
    public void saveAnswer(@NotNull UUID examAttemptId, @NotNull UUID examQuestionId,
            @Valid ExamAnswerSaveRequest request) {
        //1. 조회 및 접근 제어
        if (!accessChecker.canWrite(findAttemptOrThrow(examAttemptId))) {
            throw ExamAttemptExceptions.notFound(examAttemptId);
        }

        //2. 응시 잠금. 잠금을 기다리는 동안 제출되었을 수 있으므로 잠근 뒤의 상태로 판단한다
        ExamAttemptEntity attempt = attemptMapper.selectByIdForUpdate(examAttemptId);
        ExamQuestionEntity question = findQuestionOrThrow(attempt.getExamId(), examQuestionId);

        //3. 요청 검증
        if (!attempt.isInProgress()) {
            throw ExamAttemptExceptions.invalidState(examAttemptId);
        }
        if (attempt.isExpiredAt(Instant.now())) {
            throw ExamAttemptExceptions.expired(attempt);
        }
        List<FieldViolation> violations = QuestionValidator.checkAnswer(question.getType(),
                toChoices(question.getChoicesJson()), request.getAnswerText());
        if (!violations.isEmpty()) {
            throw ExamAnswerExceptions.invalidAnswer(violations);
        }

        //4. 저장
        upsertAnswer(examAttemptId, examQuestionId, request);
    }

    private void upsertAnswer(UUID examAttemptId, UUID examQuestionId, ExamAnswerSaveRequest request) {
        Instant now = Instant.now();
        String answerText = request.getAnswerText().trim();
        ExamAnswerEntity answer = answerMapper.selectByAttemptIdAndQuestionId(examAttemptId, examQuestionId);
        if (answer == null) {
            answer = createAnswer(examAttemptId, examQuestionId, now);
            answer.setAnswerText(answerText);
            answerMapper.insert(answer);
            return;
        }
        answer.setAnswerText(answerText);
        answer.setAnsweredAt(now);
        answer.setUpdatedAt(now);
        answerMapper.update(answer);
    }

    /** 종료 시각이 지났어도 오류 없이 그때까지 저장된 답안으로 제출한다. 이때 제출 일시는 종료 일시이다. */
    @RequirePermission(ExamAttemptPermissions.SUBMIT)
    public ExamAttemptSubmitResponse submit(@NotNull UUID examAttemptId) {
        //1. 조회 및 접근 제어
        ExamAttemptEntity attempt = findAttemptOrThrow(examAttemptId);
        if (!accessChecker.canWrite(attempt)) {
            throw ExamAttemptExceptions.notFound(examAttemptId);
        }

        //2. 요청 검증
        if (!attempt.isInProgress()) {
            throw ExamAttemptExceptions.invalidState(examAttemptId);
        }

        //3. 제출과 채점, 수료 판정 요청
        if (submitAndGrade(attempt, Instant.now()) == 0) {
            throw ExamAttemptExceptions.invalidState(examAttemptId);
        }

        //4. 응답 생성 및 반환
        return toSubmitResponse(attempt);
    }

    private static ExamAttemptSubmitResponse toSubmitResponse(ExamAttemptEntity attempt) {
        ExamAttemptSubmitResponse response = new ExamAttemptSubmitResponse();
        response.setExamAttemptId(attempt.getId());
        response.setStatus(attempt.getStatus());
        response.setScore(attempt.getScore());
        response.setPassed(attempt.getPassed());
        return response;
    }

    /** 종료 시각이 지났는데 제출하지 않은 응시의 ID를 조회한다. */
    @RequireSystem
    @Transactional(readOnly = true)
    public List<UUID> searchExpired() {
        return attemptMapper.selectExpiredIds(Instant.now());
    }

    /**
     * 종료 시각이 지난 응시를 그때까지 저장된 답안으로 자동 제출한다. 그 사이 제출되었거나 아직 종료 시각이 지나지 않은 응시는 변경하지 않는다.
     */
    @RequireSystem
    public void submitExpired(@NotNull UUID examAttemptId) {
        //1. 조회
        ExamAttemptEntity attempt = findAttemptOrThrow(examAttemptId);
        Instant now = Instant.now();
        if (!attempt.isInProgress() || !attempt.isExpiredAt(now)) {
            return;
        }

        //2. 제출과 채점, 수료 판정 요청
        submitAndGrade(attempt, now);
    }

    /**
     * 진행 중인 응시를 제출하고 채점한다. 두 요청이 함께 채점하지 않도록 답안을 채점하기 전에 응시의 상태를 먼저 변경한다. 채점하지 않은 서술형
     * 답안이 없으면 점수를 확정하고 수료 판정을 요청한다.
     *
     * @return 변경된 행의 수. 조회한 뒤 다른 요청이 제출했으면 0이고 채점하지 않는다
     */
    private int submitAndGrade(ExamAttemptEntity attempt, Instant now) {
        attempt.setStatus(AttemptStatus.SUBMITTED);
        attempt.setSubmittedAt(ExamScoreCalculator.toSubmittedAt(now, attempt.getExpiresAt()));
        attempt.setUpdatedAt(now);
        if (attemptMapper.update(attempt, AttemptStatus.IN_PROGRESS) == 0) {
            return 0;
        }
        List<ExamQuestionEntity> questions = questionMapper.selectListByExamId(attempt.getExamId());
        gradeAnswers(attempt.getId(), questions, now);
        if (confirmScore(attempt, questions)) {
            eventPublisher.publishEvent(new LearningActivityEvent(attempt.getEnrollmentId()));
        }
        return 1;
    }

    /** 객관식과 단답형은 정답과 비교해 채점한다. 서술형은 강사가 채점하도록 점수를 비워 둔다. 답하지 않은 문항은 0점인 빈 답안을 저장한다. */
    private void gradeAnswers(UUID examAttemptId, List<ExamQuestionEntity> questions, Instant now) {
        Map<UUID, ExamAnswerEntity> answerByQuestionId = findAnswersByQuestionId(examAttemptId);
        for (ExamQuestionEntity question : questions) {
            ExamAnswerEntity answer = answerByQuestionId.get(question.getId());
            boolean essay = question.getType() == QuestionType.ESSAY;
            if (answer == null) {
                answer = createAnswer(examAttemptId, question.getId(), now);
                answer.setCorrect(essay ? null : false);
                answer.setScore(0);
                answerMapper.insert(answer);
            } else if (!essay) {
                boolean correct = ExamScoreCalculator.isCorrect(question, answer.getAnswerText());
                answer.setCorrect(correct);
                answer.setScore(correct ? question.getPoints() : 0);
                answer.setUpdatedAt(now);
                answerMapper.update(answer);
            }
        }
    }

    private static ExamAnswerEntity createAnswer(UUID examAttemptId, UUID examQuestionId, Instant now) {
        ExamAnswerEntity answer = new ExamAnswerEntity();
        answer.setId(UuidV7.next());
        answer.setAttemptId(examAttemptId);
        answer.setQuestionId(examQuestionId);
        answer.setAnsweredAt(now);
        answer.setUpdatedAt(now);
        return answer;
    }

    /**
     * 모든 답안이 채점되었으면 응시의 점수와 합격 여부를 확정한다. 이미 확정된 응시이면 다시 계산해 저장한다.
     *
     * @return 확정했으면 true, 채점하지 않은 답안이 남아 있으면 false
     */
    private boolean confirmScore(ExamAttemptEntity attempt, List<ExamQuestionEntity> questions) {
        List<ExamAnswerEntity> answers = answerMapper.selectListByAttemptId(attempt.getId());
        if (answers.stream().anyMatch(answer -> answer.getScore() == null)) {
            return false;
        }
        int earnedPoints = answers.stream().mapToInt(ExamAnswerEntity::getScore).sum();
        int totalPoints = questions.stream().mapToInt(ExamQuestionEntity::getPoints).sum();
        AttemptStatus from = attempt.getStatus();
        attempt.setScore(ExamScoreCalculator.toScore(earnedPoints, totalPoints));
        attempt.setPassed(attempt.getScore() >= examMapper.selectById(attempt.getExamId()).getPassScore());
        attempt.setStatus(AttemptStatus.GRADED);
        attempt.setUpdatedAt(Instant.now());
        attemptMapper.update(attempt, from);
        return true;
    }

    /** 응시자 본인과 담당자, 과정 총괄 관리자가 조회한다. 채점이 끝나지 않았으면 점수와 합격 여부는 null이다. */
    @RequirePermission(ExamAttemptPermissions.READ)
    @Transactional(readOnly = true)
    public ExamAttemptResultResponse getResult(@NotNull UUID examAttemptId) {
        //1. 조회 및 접근 제어
        ExamAttemptEntity attempt = findAttemptOrThrow(examAttemptId);
        if (!accessChecker.canReadResult(attempt, examMapper.selectById(attempt.getExamId()))) {
            throw ExamAttemptExceptions.notFound(examAttemptId);
        }

        //2. 요청 검증
        if (attempt.isInProgress()) {
            throw ExamAttemptExceptions.invalidState(examAttemptId);
        }

        //3. 응답 생성 및 반환
        return toResultResponse(attempt, questionMapper.selectListByExamId(attempt.getExamId()),
                findAnswersByQuestionId(examAttemptId));
    }

    private static ExamAttemptResultResponse toResultResponse(ExamAttemptEntity attempt,
            List<ExamQuestionEntity> questions, Map<UUID, ExamAnswerEntity> answerByQuestionId) {
        ExamAttemptResultResponse response = new ExamAttemptResultResponse();
        response.setAttemptNo(attempt.getAttemptNo());
        response.setScore(attempt.getScore());
        response.setPassed(attempt.getPassed());
        response.setSubmittedAt(attempt.getSubmittedAt());
        response.setAnswers(questions.stream()
                .map(question -> toResultAnswerResponse(question, answerByQuestionId.get(question.getId())))
                .toList());
        return response;
    }

    /** 제출할 때 답하지 않은 문항에도 답안을 저장하므로 answer는 항상 있다. */
    private static ExamResultAnswerResponse toResultAnswerResponse(ExamQuestionEntity question,
            ExamAnswerEntity answer) {
        ExamResultAnswerResponse response = new ExamResultAnswerResponse();
        response.setExamQuestionId(question.getId());
        response.setQuestion(question.getQuestion());
        response.setPoints(question.getPoints());
        response.setAnswerText(answer.getAnswerText());
        response.setCorrect(answer.getCorrect());
        response.setScore(answer.getScore());
        response.setFeedback(answer.getFeedback());
        return response;
    }

    @RequirePermission(ExamAttemptPermissions.READ)
    @Transactional(readOnly = true)
    public PageResponse<ExamAttemptResponse> search(@NotNull UUID examId, @Valid ExamAttemptSearchRequest request) {
        //1. 조회 및 접근 제어
        if (!accessChecker.canRead(findExamOrThrow(examId))) {
            throw ExamExceptions.notFound(examId);
        }

        //2. 검색
        ExamAttemptQueryCriteria queryCriteria = createQueryCriteria(examId, request);
        List<ExamAttemptOverviewEntity> attempts = attemptMapper.selectList(queryCriteria);
        long total = attemptMapper.selectCount(queryCriteria);

        //3. 응답 생성 및 반환
        List<ExamAttemptResponse> responses = attempts.stream().map(ExamAttemptService::toResponse).toList();
        return PageResponse.of(responses, queryCriteria.getPage(), total);
    }

    private static ExamAttemptQueryCriteria createQueryCriteria(UUID examId, ExamAttemptSearchRequest request) {
        ExamAttemptQueryCriteria queryCriteria = new ExamAttemptQueryCriteria();
        queryCriteria.setExamId(examId);
        queryCriteria.setStatus(request.getStatus());
        queryCriteria.setKeyword(request.getKeyword());
        queryCriteria.setPage(PageQuery.of(request.getPage(), request.getSize(), ExamAttemptSort.class,
                request.getSort()));
        return queryCriteria;
    }

    /** 시험 응시 현황과 같은 조건의 응시 전체를 추출한다. */
    @RequirePermission(ExamAttemptPermissions.EXPORT)
    @Transactional(readOnly = true)
    public ExportFile export(@NotNull UUID examId, @Valid ExamAttemptExportRequest request) {
        //1. 조회 및 접근 제어
        if (!accessChecker.canRead(findExamOrThrow(examId))) {
            throw ExamExceptions.notFound(examId);
        }

        //2. 검색
        List<ExamAttemptOverviewEntity> attempts = attemptMapper.selectList(createQueryCriteria(examId, request));

        //3. 파일 생성 및 반환
        List<List<Object>> rows = attempts.stream().map(ExamAttemptService::toExportRow).toList();
        return CsvUtil.toExportFile(request.getFormat(), "exam-attempts", EXPORT_HEADER, rows);
    }

    private static ExamAttemptQueryCriteria createQueryCriteria(UUID examId, ExamAttemptExportRequest request) {
        ExamAttemptQueryCriteria queryCriteria = new ExamAttemptQueryCriteria();
        queryCriteria.setExamId(examId);
        queryCriteria.setStatus(request.getStatus());
        queryCriteria.setKeyword(request.getKeyword());
        queryCriteria.setPage(PageQuery.forExport(ExamAttemptSort.class));
        return queryCriteria;
    }

    /** {@link #EXPORT_HEADER}와 같은 순서의 값. */
    private static List<Object> toExportRow(ExamAttemptOverviewEntity attempt) {
        return Arrays.asList(attempt.getId(), attempt.getEnrollmentId(), attempt.getUserName(),
                attempt.getAttemptNo(), attempt.getStatus(), attempt.getScore(), attempt.getPassed(),
                attempt.getStartedAt(), attempt.getSubmittedAt());
    }

    /** 제출된 응시의 서술형 답안을 조회한다. 채점 화면이 사용한다. */
    @RequirePermission(ExamAnswerPermissions.READ)
    @Transactional(readOnly = true)
    public PageResponse<ExamAnswerResponse> searchAnswers(@NotNull UUID examId,
            @Valid ExamAnswerSearchRequest request) {
        //1. 조회 및 접근 제어
        if (!accessChecker.canRead(findExamOrThrow(examId))) {
            throw ExamExceptions.notFound(examId);
        }

        //2. 검색
        ExamAnswerQueryCriteria queryCriteria = createAnswerQueryCriteria(examId, request);
        List<EssayAnswerEntity> answers = answerMapper.selectEssayList(queryCriteria);
        long total = answerMapper.selectEssayCount(queryCriteria);

        //3. 응답 생성 및 반환
        List<ExamAnswerResponse> responses = answers.stream().map(ExamAttemptService::toAnswerResponse).toList();
        return PageResponse.of(responses, queryCriteria.getPage(), total);
    }

    private static ExamAnswerQueryCriteria createAnswerQueryCriteria(UUID examId, ExamAnswerSearchRequest request) {
        ExamAnswerQueryCriteria queryCriteria = new ExamAnswerQueryCriteria();
        queryCriteria.setExamId(examId);
        queryCriteria.setGraded(request.getGraded());
        queryCriteria.setPage(PageQuery.of(request.getPage(), request.getSize(), ExamAnswerSort.class,
                request.getSort()));
        return queryCriteria;
    }

    private static ExamAnswerResponse toAnswerResponse(EssayAnswerEntity answer) {
        ExamAnswerResponse response = new ExamAnswerResponse();
        response.setExamAnswerId(answer.getId());
        response.setExamAttemptId(answer.getAttemptId());
        response.setUserName(answer.getUserName());
        response.setExamQuestionId(answer.getQuestionId());
        response.setQuestion(answer.getQuestion());
        response.setAnswerText(answer.getAnswerText());
        response.setPoints(answer.getPoints());
        response.setScore(answer.getScore());
        response.setAnsweredAt(answer.getAnsweredAt());
        return response;
    }

    /** 제출된 응시의 답안을 유형과 관계없이 응시와 문항마다 한 행으로 추출한다. */
    @RequirePermission(ExamAnswerPermissions.EXPORT)
    @Transactional(readOnly = true)
    public ExportFile exportAnswers(@NotNull UUID examId, @Valid ExamAnswerExportRequest request) {
        //1. 조회 및 접근 제어
        if (!accessChecker.canRead(findExamOrThrow(examId))) {
            throw ExamExceptions.notFound(examId);
        }

        //2. 검색
        List<ExamAnswerExportEntity> answers = answerMapper.selectExportList(examId, request.getGraded(),
                PageQuery.forExport());

        //3. 파일 생성 및 반환
        List<List<Object>> rows = answers.stream().map(ExamAttemptService::toAnswerExportRow).toList();
        return CsvUtil.toExportFile(request.getFormat(), "exam-answers", ANSWER_EXPORT_HEADER, rows);
    }

    /** {@link #ANSWER_EXPORT_HEADER}와 같은 순서의 값. */
    private static List<Object> toAnswerExportRow(ExamAnswerExportEntity answer) {
        return Arrays.asList(answer.getAttemptId(), answer.getUserName(), answer.getAttemptNo(),
                answer.getQuestionOrder(), answer.getType(), answer.getQuestion(), answer.getAnswerText(),
                answer.getCorrect(), answer.getScore(), answer.getPoints());
    }

    /**
     * 제출된 서술형 답안에 점수와 피드백을 저장한다. 응시의 모든 서술형이 채점되면 점수와 합격 여부를 확정한다. 이미 채점한 답안도 다시 채점할 수
     * 있고 확정된 응시이면 점수를 다시 계산한다.
     */
    @RequirePermission(ExamAnswerPermissions.GRADE)
    public ExamAnswerGradeResponse gradeAnswer(@NotNull UUID examAnswerId, @Valid ExamAnswerGradeRequest request) {
        //1. 조회 및 접근 제어
        ExamAnswerEntity answer = findAnswerOrThrow(examAnswerId);
        ExamAttemptEntity attempt = attemptMapper.selectById(answer.getAttemptId());
        if (!accessChecker.canGrade(examMapper.selectById(attempt.getExamId()))) {
            throw ExamAnswerExceptions.notFound(examAnswerId);
        }

        //2. 응시 잠금. 같은 응시의 채점이 겹치면 확정되지 않을 수 있으므로 잠근 뒤의 값으로 판단한다
        attempt = attemptMapper.selectByIdForUpdate(attempt.getId());
        answer = findAnswerOrThrow(examAnswerId);

        //3. 요청 검증
        ExamQuestionEntity question = questionMapper.selectById(answer.getQuestionId());
        if (question.getType() != QuestionType.ESSAY || attempt.isInProgress()) {
            throw ExamAnswerExceptions.invalidState(examAnswerId);
        }
        if (request.getScore() > question.getPoints()) {
            throw ExamAnswerExceptions.scoreExceeded(request.getScore(), question.getPoints());
        }

        //4. 수정
        //4.1 답안의 점수와 피드백
        updateScore(request, answer);
        //4.2 응시의 점수 확정
        confirmScore(attempt, questionMapper.selectListByExamId(attempt.getExamId()));

        //5. 수료 판정 요청
        eventPublisher.publishEvent(new LearningActivityEvent(attempt.getEnrollmentId()));

        //6. 응답 생성 및 반환
        return toGradeResponse(answer, attempt);
    }

    private void updateScore(ExamAnswerGradeRequest request, ExamAnswerEntity answer) {
        answer.setScore(request.getScore());
        answer.setFeedback(request.getFeedback());
        answer.setGradedBy(UserContextUtil.getCurrentUserId());
        answer.setUpdatedAt(Instant.now());
        answerMapper.update(answer);
    }

    private static ExamAnswerGradeResponse toGradeResponse(ExamAnswerEntity answer, ExamAttemptEntity attempt) {
        ExamAnswerGradeResponse response = new ExamAnswerGradeResponse();
        response.setExamAnswerId(answer.getId());
        response.setScore(answer.getScore());
        response.setAttemptScore(attempt.getScore());
        response.setAttemptStatus(attempt.getStatus());
        return response;
    }

    private ExamEntity findExamOrThrow(UUID examId) {
        ExamEntity exam = examMapper.selectById(examId);
        if (exam == null) {
            throw ExamExceptions.notFound(examId);
        }
        return exam;
    }

    /** 다른 시험의 문항도 없는 문항과 같은 오류이다. */
    private ExamQuestionEntity findQuestionOrThrow(UUID examId, UUID examQuestionId) {
        ExamQuestionEntity question = questionMapper.selectById(examQuestionId);
        if (question == null || !question.getExamId().equals(examId)) {
            throw ExamExceptions.questionNotFound(examQuestionId);
        }
        return question;
    }

    private ExamAttemptEntity findAttemptOrThrow(UUID examAttemptId) {
        ExamAttemptEntity attempt = attemptMapper.selectById(examAttemptId);
        if (attempt == null) {
            throw ExamAttemptExceptions.notFound(examAttemptId);
        }
        return attempt;
    }

    private ExamAnswerEntity findAnswerOrThrow(UUID examAnswerId) {
        ExamAnswerEntity answer = answerMapper.selectById(examAnswerId);
        if (answer == null) {
            throw ExamAnswerExceptions.notFound(examAnswerId);
        }
        return answer;
    }

    private Map<UUID, ExamAnswerEntity> findAnswersByQuestionId(UUID examAttemptId) {
        return answerMapper.selectListByAttemptId(examAttemptId).stream()
                .collect(Collectors.toMap(ExamAnswerEntity::getQuestionId, Function.identity()));
    }

    /** 문항과 저장한 답안은 담지 않는다. 필요한 API가 따로 채운다. */
    private static ExamAttemptResponse toResponse(ExamAttemptOverviewEntity attempt) {
        ExamAttemptResponse response = new ExamAttemptResponse();
        response.setId(attempt.getId());
        response.setExamId(attempt.getExamId());
        response.setEnrollmentId(attempt.getEnrollmentId());
        response.setUserId(attempt.getUserId());
        response.setUserName(attempt.getUserName());
        response.setAttemptNo(attempt.getAttemptNo());
        response.setStatus(attempt.getStatus());
        response.setScore(attempt.getScore());
        response.setPassed(attempt.getPassed());
        response.setStartedAt(attempt.getStartedAt());
        response.setExpiresAt(attempt.getExpiresAt());
        response.setSubmittedAt(attempt.getSubmittedAt());
        return response;
    }

    private static List<ExamAttemptQuestionResponse> toQuestionResponses(List<ExamQuestionEntity> questions) {
        return questions.stream().map(ExamAttemptService::toQuestionResponse).toList();
    }

    /** 정답은 응답하지 않는다. */
    private static ExamAttemptQuestionResponse toQuestionResponse(ExamQuestionEntity question) {
        ExamAttemptQuestionResponse response = new ExamAttemptQuestionResponse();
        response.setId(question.getId());
        response.setType(question.getType());
        response.setQuestion(question.getQuestion());
        response.setChoices(toChoices(question.getChoicesJson()));
        response.setPoints(question.getPoints());
        response.setSortOrder(question.getSortOrder());
        return response;
    }

    /** 선택지가 없는 유형은 null이다. */
    private static List<String> toChoices(String choicesJson) {
        return choicesJson == null ? null : JsonUtil.toList(choicesJson, String.class);
    }
}
