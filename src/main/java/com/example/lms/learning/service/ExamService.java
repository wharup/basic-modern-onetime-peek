package com.example.lms.learning.service;

import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import com.example.lms.classes.common.ClassExceptions;
import com.example.lms.classes.service.ClassService;
import com.example.lms.classes.service.EnrollmentChecker;
import com.example.lms.classes.service.dto.ClassResponse;
import com.example.lms.common.error.ApiException.FieldViolation;
import com.example.lms.common.util.JsonUtil;
import com.example.lms.common.util.UuidV7;
import com.example.lms.common.web.RequestContextUtil;
import com.example.lms.course.common.QuestionValidator;
import com.example.lms.course.repository.dto.QuestionType;
import com.example.lms.course.service.CourseService;
import com.example.lms.course.service.dto.CourseExamQuestionResponse;
import com.example.lms.course.service.dto.CourseExamResponse;
import com.example.lms.learning.common.ExamExceptions;
import com.example.lms.learning.repository.ExamAttemptMapper;
import com.example.lms.learning.repository.ExamMapper;
import com.example.lms.learning.repository.ExamQuestionMapper;
import com.example.lms.learning.repository.dto.ExamAttemptEntity;
import com.example.lms.learning.repository.dto.ExamEntity;
import com.example.lms.learning.repository.dto.ExamOverviewEntity;
import com.example.lms.learning.repository.dto.ExamQuestionEntity;
import com.example.lms.learning.repository.dto.ExamScoreEntity;
import com.example.lms.learning.service.dto.ExamCreateRequest;
import com.example.lms.learning.service.dto.ExamCreateResponse;
import com.example.lms.learning.service.dto.ExamMyAttemptResponse;
import com.example.lms.learning.service.dto.ExamQuestionCreateRequest;
import com.example.lms.learning.service.dto.ExamQuestionCreateResponse;
import com.example.lms.learning.service.dto.ExamQuestionResponse;
import com.example.lms.learning.service.dto.ExamQuestionUpdateRequest;
import com.example.lms.learning.service.dto.ExamResponse;
import com.example.lms.learning.service.dto.ExamScoreResponse;
import com.example.lms.learning.service.dto.ExamUpdateRequest;
import com.example.lms.security.Permissions;
import com.example.lms.security.RequirePermission;
import com.example.lms.security.RequireSystem;
import com.example.lms.security.UserContextUtil;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;

/**
 * 차수의 시험과 문항. 운영자가 등록, 수정, 삭제하고 담당자와 학습자가 조회한다. 차수가 개설될 때 과정의 시험을 복제하는 일도 맡는다.
 * 응시, 답안, 채점은 {@link ExamAttemptService}가 맡는다.
 */
@Service
@Validated
@RequiredArgsConstructor
@Transactional
public class ExamService {

    /** 복제한 시험의 응시 종료 시각. 차수 종료일의 이 시각까지이다 */
    private static final LocalTime CLOSE_TIME = LocalTime.of(23, 59, 59);

    private final ExamMapper examMapper;
    private final ExamQuestionMapper questionMapper;
    private final ExamAttemptMapper attemptMapper;
    private final ExamAccessChecker accessChecker;
    private final ClassService classService;
    private final EnrollmentChecker enrollmentChecker;
    private final CourseService courseService;

    /** 담당자에게는 미채점 답안의 수를, 학습자에게는 자기 응시 현황을 함께 응답한다. 담당자이면서 수강생이면 담당자로 응답한다. */
    @RequirePermission(Permissions.EXAM_READ)
    @Transactional(readOnly = true)
    public List<ExamResponse> search(@NotNull UUID classId) {
        //1. 접근 제어
        //1.1 담당자와 과정 총괄 관리자
        if (accessChecker.canReadByClass(classId)) {
            return examMapper.selectListByClassId(classId).stream().map(ExamService::toResponse).toList();
        }
        //1.2 수강 중이거나 수료한 학습자
        UUID currentUserId = UserContextUtil.getCurrentUserId();
        UUID enrollmentId = examMapper.selectLearningEnrollmentId(classId, currentUserId);
        if (enrollmentId == null) {
            throw ClassExceptions.notFound(classId);
        }

        //2. 시험과 응시 조회
        List<ExamOverviewEntity> exams = examMapper.selectListByClassId(classId);
        Map<UUID, List<ExamAttemptEntity>> attemptsByExamId = attemptMapper.selectListByEnrollmentId(enrollmentId)
                .stream()
                .collect(Collectors.groupingBy(ExamAttemptEntity::getExamId));
        boolean enrolled = enrollmentChecker.isEnrolled(classId, currentUserId);

        //3. 응답 생성 및 반환
        Instant now = Instant.now();
        return exams.stream()
                .map(exam -> toLearnerResponse(exam, attemptsByExamId.getOrDefault(exam.getId(), List.of()),
                        enrolled, now))
                .toList();
    }

    private static ExamResponse toLearnerResponse(ExamOverviewEntity exam, List<ExamAttemptEntity> attempts,
            boolean enrolled, Instant now) {
        ExamResponse response = toResponse(exam);
        // 미채점 답안의 수는 다른 응시자의 정보이므로 학습자에게 응답하지 않는다
        response.setUngradedAnswerCount(0);
        response.setMyAttempt(toMyAttemptResponse(exam, attempts, enrolled, now));
        return response;
    }

    private static ExamMyAttemptResponse toMyAttemptResponse(ExamOverviewEntity exam,
            List<ExamAttemptEntity> attempts, boolean enrolled, Instant now) {
        List<ExamAttemptEntity> graded = attempts.stream().filter(attempt -> attempt.getScore() != null).toList();
        // 종료 시각이 지난 응시는 새로 시작할 때 자동 제출되므로 진행 중인 응시에서 제외한다
        boolean running = attempts.stream().anyMatch(attempt -> attempt.isInProgress() && !attempt.isExpiredAt(now));
        ExamMyAttemptResponse response = new ExamMyAttemptResponse();
        response.setAttemptCount(attempts.size());
        if (!graded.isEmpty()) {
            response.setBestScore(graded.stream().mapToInt(ExamAttemptEntity::getScore).max().getAsInt());
            response.setPassed(graded.stream().anyMatch(ExamAttemptEntity::getPassed));
        }
        response.setCanAttempt(enrolled && exam.isOpenAt(now) && attempts.size() < exam.getMaxAttempts() && !running);
        return response;
    }

    @RequirePermission(Permissions.EXAM_CREATE)
    public ExamCreateResponse create(@NotNull UUID classId, @Valid ExamCreateRequest request) {
        //1. 접근 제어
        if (!accessChecker.canCreate(classId)) {
            throw ClassExceptions.notFound(classId);
        }

        //2. 생성
        ExamEntity exam = insert(classId, request);

        //3. 응답 생성 및 반환
        ExamCreateResponse response = new ExamCreateResponse();
        response.setExamId(exam.getId());
        return response;
    }

    private ExamEntity insert(UUID classId, ExamCreateRequest request) {
        Instant now = Instant.now();
        ExamEntity exam = new ExamEntity();
        exam.setId(UuidV7.next());
        exam.setClassId(classId);
        exam.setTitle(request.getTitle().trim());
        exam.setTimeLimitMin(request.getTimeLimitMin());
        exam.setPassScore(request.getPassScore());
        exam.setMaxAttempts(request.getMaxAttempts());
        exam.setRequired(request.isRequired());
        exam.setOpenAt(request.getOpenAt());
        exam.setCloseAt(request.getCloseAt());
        exam.setCreatedAt(now);
        exam.setUpdatedAt(now);
        examMapper.insert(exam);
        return exam;
    }

    /** 응시 기록이 있으면 제목의 수정과 응시 종료 일시의 연장만 할 수 있다. 이미 시작한 응시의 종료 시각은 변경하지 않는다. */
    @RequirePermission(Permissions.EXAM_UPDATE)
    public ExamResponse update(@NotNull UUID examId, @Valid ExamUpdateRequest request) {
        //1. 조회 및 접근 제어
        ExamEntity exam = findExamOrThrow(examId);
        if (!accessChecker.canWrite(exam)) {
            throw ExamExceptions.notFound(examId);
        }

        //2. 요청 검증
        if (attemptMapper.existsByExamId(examId) && !isAllowedAfterAttempt(request, exam)) {
            throw ExamExceptions.invalidState(examId);
        }

        //3. 수정
        update(request, exam);

        //4. 응답 생성 및 반환
        return toResponse(examMapper.selectOverviewById(examId));
    }

    /** 응시 기록이 있어도 할 수 있는 수정인가. 응시 조건과 합격 기준이 그대로이고 응시 종료 일시를 앞당기지 않으면 true이다. */
    private static boolean isAllowedAfterAttempt(ExamUpdateRequest request, ExamEntity exam) {
        return request.getTimeLimitMin() == exam.getTimeLimitMin()
                && request.getPassScore() == exam.getPassScore()
                && request.getMaxAttempts() == exam.getMaxAttempts()
                && request.isRequired() == exam.isRequired()
                && request.getOpenAt().equals(exam.getOpenAt())
                && !request.getCloseAt().isBefore(exam.getCloseAt());
    }

    private void update(ExamUpdateRequest request, ExamEntity exam) {
        exam.setTitle(request.getTitle().trim());
        exam.setTimeLimitMin(request.getTimeLimitMin());
        exam.setPassScore(request.getPassScore());
        exam.setMaxAttempts(request.getMaxAttempts());
        exam.setRequired(request.isRequired());
        exam.setOpenAt(request.getOpenAt());
        exam.setCloseAt(request.getCloseAt());
        exam.setUpdatedAt(Instant.now());
        examMapper.update(exam);
    }

    /** 응시 기록이 없는 시험만 삭제한다. 문항도 함께 삭제한다. */
    @RequirePermission(Permissions.EXAM_DELETE)
    public void delete(@NotNull UUID examId) {
        //1. 조회 및 접근 제어
        ExamEntity exam = findExamOrThrow(examId);
        if (!accessChecker.canWrite(exam)) {
            throw ExamExceptions.notFound(examId);
        }

        //2. 요청 검증
        if (attemptMapper.existsByExamId(examId)) {
            throw ExamExceptions.invalidState(examId);
        }

        //3. 삭제
        questionMapper.deleteByExamId(examId);
        examMapper.delete(examId);
    }

    /** 정답을 포함하므로 담당자와 과정 총괄 관리자만 조회한다. 응시자는 응시 정보로 문항을 조회한다. */
    @RequirePermission(Permissions.EXAM_READ)
    @Transactional(readOnly = true)
    public List<ExamQuestionResponse> searchQuestions(@NotNull UUID examId) {
        //1. 조회 및 접근 제어
        ExamEntity exam = findExamOrThrow(examId);
        if (!accessChecker.canRead(exam)) {
            throw ExamExceptions.notFound(examId);
        }

        //2. 응답 생성 및 반환
        return questionMapper.selectListByExamId(examId).stream().map(ExamService::toQuestionResponse).toList();
    }

    @RequirePermission(Permissions.EXAM_UPDATE)
    public ExamQuestionCreateResponse createQuestion(@NotNull UUID examId,
            @Valid ExamQuestionCreateRequest request) {
        //1. 조회 및 접근 제어
        ExamEntity exam = findExamOrThrow(examId);
        if (!accessChecker.canWrite(exam)) {
            throw ExamExceptions.notFound(examId);
        }

        //2. 요청 검증
        //2.1 응시 기록
        if (attemptMapper.existsByExamId(examId)) {
            throw ExamExceptions.invalidState(examId);
        }
        //2.2 유형별 선택지와 정답
        List<FieldViolation> violations = QuestionValidator.checkQuestion(request.getType(), request.getChoices(),
                request.getAnswer());
        if (!violations.isEmpty()) {
            throw ExamExceptions.invalidQuestion(violations);
        }
        //2.3 정렬 순서
        if (questionMapper.existsBySortOrder(examId, request.getSortOrder(), null)) {
            throw ExamExceptions.duplicateSortOrder(request.getSortOrder());
        }

        //3. 생성
        ExamQuestionEntity question = insertQuestion(examId, request);

        //4. 응답 생성 및 반환
        ExamQuestionCreateResponse response = new ExamQuestionCreateResponse();
        response.setExamQuestionId(question.getId());
        return response;
    }

    private ExamQuestionEntity insertQuestion(UUID examId, ExamQuestionCreateRequest request) {
        ExamQuestionEntity question = new ExamQuestionEntity();
        question.setId(UuidV7.next());
        question.setExamId(examId);
        question.setType(request.getType());
        question.setQuestion(request.getQuestion());
        question.setChoicesJson(toChoicesJson(request.getType(), request.getChoices()));
        question.setAnswer(toAnswer(request.getType(), request.getAnswer()));
        question.setPoints(request.getPoints());
        question.setSortOrder(request.getSortOrder());
        question.setCreatedAt(Instant.now());
        questionMapper.insert(question);
        return question;
    }

    @RequirePermission(Permissions.EXAM_UPDATE)
    public ExamQuestionResponse updateQuestion(@NotNull UUID examId, @NotNull UUID examQuestionId,
            @Valid ExamQuestionUpdateRequest request) {
        //1. 조회 및 접근 제어
        ExamEntity exam = findExamOrThrow(examId);
        if (!accessChecker.canWrite(exam)) {
            throw ExamExceptions.notFound(examId);
        }
        ExamQuestionEntity question = findQuestionOrThrow(examId, examQuestionId);

        //2. 요청 검증
        //2.1 응시 기록
        if (attemptMapper.existsByExamId(examId)) {
            throw ExamExceptions.invalidState(examId);
        }
        //2.2 유형별 선택지와 정답
        List<FieldViolation> violations = QuestionValidator.checkQuestion(request.getType(), request.getChoices(),
                request.getAnswer());
        if (!violations.isEmpty()) {
            throw ExamExceptions.invalidQuestion(violations);
        }
        //2.3 정렬 순서. 자신은 제외한다
        if (questionMapper.existsBySortOrder(examId, request.getSortOrder(), examQuestionId)) {
            throw ExamExceptions.duplicateSortOrder(request.getSortOrder());
        }

        //3. 수정
        updateQuestion(request, question);

        //4. 응답 생성 및 반환
        return toQuestionResponse(question);
    }

    private void updateQuestion(ExamQuestionUpdateRequest request, ExamQuestionEntity question) {
        question.setType(request.getType());
        question.setQuestion(request.getQuestion());
        question.setChoicesJson(toChoicesJson(request.getType(), request.getChoices()));
        question.setAnswer(toAnswer(request.getType(), request.getAnswer()));
        question.setPoints(request.getPoints());
        question.setSortOrder(request.getSortOrder());
        questionMapper.update(question);
    }

    @RequirePermission(Permissions.EXAM_UPDATE)
    public void deleteQuestion(@NotNull UUID examId, @NotNull UUID examQuestionId) {
        //1. 조회 및 접근 제어
        ExamEntity exam = findExamOrThrow(examId);
        if (!accessChecker.canWrite(exam)) {
            throw ExamExceptions.notFound(examId);
        }
        findQuestionOrThrow(examId, examQuestionId);

        //2. 요청 검증
        if (attemptMapper.existsByExamId(examId)) {
            throw ExamExceptions.invalidState(examId);
        }

        //3. 삭제
        questionMapper.delete(examQuestionId);
    }

    /**
     * 과정의 시험과 문항을 차수로 복제한다. 차수를 개설한 요청에서 이벤트로 실행되므로 차수 개설 권한을 확인한다. 응시 기간은 요청
     * 시간대로 차수 시작일의 0시부터 종료일의 23시 59분 59초까지이고, 운영자가 수정한다.
     */
    @RequirePermission(Permissions.CLASS_CREATE)
    public void copyFromCourse(@NotNull UUID classId, @NotNull UUID courseId) {
        //1. 응시 기간 계산
        ClassResponse courseClass = classService.get(classId);
        ZoneId timeZone = RequestContextUtil.getTimeZone();
        Instant openAt = courseClass.getStartDate().atStartOfDay(timeZone).toInstant();
        Instant closeAt = courseClass.getEndDate().atTime(CLOSE_TIME).atZone(timeZone).toInstant();

        //2. 생성
        for (CourseExamResponse courseExam : courseService.get(courseId).getExams()) {
            ExamEntity exam = insertCopy(classId, courseExam, openAt, closeAt);
            courseExam.getQuestions().forEach(courseQuestion -> insertQuestionCopy(exam.getId(), courseQuestion));
        }
    }

    private ExamEntity insertCopy(UUID classId, CourseExamResponse courseExam, Instant openAt, Instant closeAt) {
        Instant now = Instant.now();
        ExamEntity exam = new ExamEntity();
        exam.setId(UuidV7.next());
        exam.setClassId(classId);
        exam.setTitle(courseExam.getTitle());
        exam.setTimeLimitMin(courseExam.getTimeLimitMin());
        exam.setPassScore(courseExam.getPassScore());
        exam.setMaxAttempts(courseExam.getMaxAttempts());
        exam.setRequired(courseExam.isRequired());
        exam.setOpenAt(openAt);
        exam.setCloseAt(closeAt);
        exam.setCreatedAt(now);
        exam.setUpdatedAt(now);
        examMapper.insert(exam);
        return exam;
    }

    private void insertQuestionCopy(UUID examId, CourseExamQuestionResponse courseQuestion) {
        ExamQuestionEntity question = new ExamQuestionEntity();
        question.setId(UuidV7.next());
        question.setExamId(examId);
        question.setType(courseQuestion.getType());
        question.setQuestion(courseQuestion.getQuestion());
        question.setChoicesJson(toChoicesJson(courseQuestion.getType(), courseQuestion.getChoices()));
        question.setAnswer(courseQuestion.getAnswer());
        question.setPoints(courseQuestion.getPoints());
        question.setSortOrder(courseQuestion.getSortOrder());
        question.setCreatedAt(Instant.now());
        questionMapper.insert(question);
    }

    // ---------- 시스템 처리 ----------

    /**
     * 수료 판정에 쓰는 성적을 조회한다. 이 수강 건의 차수에 있는 필수 시험마다 합격 여부와 최고 점수를 반환하며, 필수 시험이 없으면 빈
     * 목록이다. 누구의 수강 건인지는 확인하지 않는다.
     */
    @RequireSystem
    @Transactional(readOnly = true)
    public List<ExamScoreResponse> searchRequiredScores(@NotNull UUID enrollmentId) {
        //1. 조회
        List<ExamScoreEntity> scores = examMapper.selectRequiredScoresByEnrollmentId(enrollmentId);

        //2. 응답 생성 및 반환
        return scores.stream().map(ExamService::toScoreResponse).toList();
    }

    private static ExamScoreResponse toScoreResponse(ExamScoreEntity score) {
        ExamScoreResponse response = new ExamScoreResponse();
        response.setExamId(score.getExamId());
        response.setPassed(score.isPassed());
        response.setBestScore(score.getBestScore());
        return response;
    }

    // ---------- 내부 ----------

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

    private static ExamResponse toResponse(ExamOverviewEntity exam) {
        ExamResponse response = new ExamResponse();
        response.setId(exam.getId());
        response.setClassId(exam.getClassId());
        response.setTitle(exam.getTitle());
        response.setTimeLimitMin(exam.getTimeLimitMin());
        response.setPassScore(exam.getPassScore());
        response.setMaxAttempts(exam.getMaxAttempts());
        response.setRequired(exam.isRequired());
        response.setOpenAt(exam.getOpenAt());
        response.setCloseAt(exam.getCloseAt());
        response.setUngradedAnswerCount(exam.getUngradedAnswerCount());
        return response;
    }

    private static ExamQuestionResponse toQuestionResponse(ExamQuestionEntity question) {
        ExamQuestionResponse response = new ExamQuestionResponse();
        response.setId(question.getId());
        response.setExamId(question.getExamId());
        response.setType(question.getType());
        response.setQuestion(question.getQuestion());
        response.setChoices(toChoices(question.getChoicesJson()));
        response.setAnswer(question.getAnswer());
        response.setPoints(question.getPoints());
        response.setSortOrder(question.getSortOrder());
        return response;
    }

    /** 선택지를 쓰는 유형(MULTIPLE)만 저장하고 다른 유형은 null이다. */
    private static String toChoicesJson(QuestionType type, List<String> choices) {
        return type == QuestionType.MULTIPLE ? JsonUtil.toJson(choices) : null;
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
