package com.example.lms.learning.service;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.multipart.MultipartFile;

import com.example.lms.classes.common.EnrollmentExceptions;
import com.example.lms.classes.common.LearningActivityEvent;
import com.example.lms.classes.service.EnrollmentChecker;
import com.example.lms.common.file.CsvUtil;
import com.example.lms.common.file.ExportFile;
import com.example.lms.common.paging.PageQuery;
import com.example.lms.common.paging.PageResponse;
import com.example.lms.common.util.UuidV7;
import com.example.lms.learning.common.AssignmentExceptions;
import com.example.lms.learning.common.SubmissionExceptions;
import com.example.lms.learning.common.SubmissionPermissions;
import com.example.lms.learning.repository.AssignmentMapper;
import com.example.lms.learning.repository.SubmissionMapper;
import com.example.lms.learning.repository.dto.AssignmentEntity;
import com.example.lms.learning.repository.dto.SubmissionEntity;
import com.example.lms.learning.repository.dto.SubmissionHistoryEntity;
import com.example.lms.learning.repository.dto.SubmissionOverviewEntity;
import com.example.lms.learning.repository.dto.SubmissionQueryCriteria;
import com.example.lms.learning.repository.dto.SubmissionStatus;
import com.example.lms.learning.service.dto.SubmissionCreateRequest;
import com.example.lms.learning.service.dto.SubmissionCreateResponse;
import com.example.lms.learning.service.dto.SubmissionExportRequest;
import com.example.lms.learning.service.dto.SubmissionGradeRequest;
import com.example.lms.learning.service.dto.SubmissionGradeResponse;
import com.example.lms.learning.service.dto.SubmissionHistoryResponse;
import com.example.lms.learning.service.dto.SubmissionHistorySearchRequest;
import com.example.lms.learning.service.dto.SubmissionResponse;
import com.example.lms.learning.service.dto.SubmissionSearchRequest;
import com.example.lms.learning.service.dto.SubmissionSort;
import com.example.lms.learning.service.dto.SubmissionUpdateRequest;
import com.example.lms.security.RequirePermission;
import com.example.lms.security.UserContextUtil;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;

/**
 * 과제 제출. 학습자가 제출하고 재제출하며, 담당자가 제출물을 조회, 추출하고 강사가 채점하거나 반려한다. 제출물은 과제와 수강 건마다 한
 * 건이다. 채점되었거나 반려된 제출물을 재제출하면 이전 제출물이 이력에 남는다.
 *
 * <p>제출, 재제출, 채점, 반려를 저장하면 수료 판정을 요청한다. 수료 판정은 이벤트를 받은 completion 모듈이 한다.
 */
@Service
@Validated
@RequiredArgsConstructor
@Transactional
public class SubmissionService {

    private static final List<String> EXPORT_HEADER = List.of("submissionId", "enrollmentId", "userName", "status",
            "score", "versionNo", "submittedAt", "gradedAt", "fileName");

    private final SubmissionMapper submissionMapper;
    private final AssignmentMapper assignmentMapper;
    private final SubmissionAccessChecker accessChecker;
    private final EnrollmentChecker enrollmentChecker;
    private final SubmissionFileStorage fileStorage;
    private final ApplicationEventPublisher eventPublisher;

    @RequirePermission(SubmissionPermissions.READ)
    @Transactional(readOnly = true)
    public PageResponse<SubmissionResponse> search(@NotNull UUID assignmentId,
            @Valid SubmissionSearchRequest request) {
        //1. 조회 및 접근 제어
        AssignmentEntity assignment = findAssignmentOrThrow(assignmentId);
        if (!accessChecker.canReadAll(assignment)) {
            throw AssignmentExceptions.notFound(assignmentId);
        }

        //2. 검색
        SubmissionQueryCriteria queryCriteria = createQueryCriteria(assignmentId, request);
        List<SubmissionOverviewEntity> submissions = submissionMapper.selectList(queryCriteria);
        long total = submissionMapper.selectCount(queryCriteria);

        //3. 응답 생성 및 반환
        List<SubmissionResponse> responses = submissions.stream().map(SubmissionService::toResponse).toList();
        return PageResponse.of(responses, queryCriteria.getPage(), total);
    }

    private static SubmissionQueryCriteria createQueryCriteria(UUID assignmentId, SubmissionSearchRequest request) {
        SubmissionQueryCriteria queryCriteria = new SubmissionQueryCriteria();
        queryCriteria.setAssignmentId(assignmentId);
        queryCriteria.setStatus(request.getStatus());
        queryCriteria.setKeyword(request.getKeyword());
        queryCriteria.setPage(PageQuery.of(request.getPage(), request.getSize(), SubmissionSort.class,
                request.getSort()));
        return queryCriteria;
    }

    /** 제출 내용, 파일, 피드백은 제출물 조회에만 있다. */
    private static SubmissionResponse toResponse(SubmissionOverviewEntity submission) {
        SubmissionResponse response = new SubmissionResponse();
        response.setSubmissionId(submission.getId());
        response.setEnrollmentId(submission.getEnrollmentId());
        response.setUserName(submission.getUserName());
        response.setStatus(submission.getStatus());
        response.setScore(submission.getScore());
        response.setVersionNo(submission.getVersionNo());
        response.setSubmittedAt(submission.getSubmittedAt());
        response.setGradedAt(submission.getGradedAt());
        return response;
    }

    /** 제출 목록과 같은 조건의 제출물 전체를 최근에 제출한 순서로 추출한다. */
    @RequirePermission(SubmissionPermissions.EXPORT)
    @Transactional(readOnly = true)
    public ExportFile export(@NotNull UUID assignmentId, @Valid SubmissionExportRequest request) {
        //1. 조회 및 접근 제어
        AssignmentEntity assignment = findAssignmentOrThrow(assignmentId);
        if (!accessChecker.canReadAll(assignment)) {
            throw AssignmentExceptions.notFound(assignmentId);
        }

        //2. 검색
        List<SubmissionOverviewEntity> submissions = submissionMapper
                .selectList(createQueryCriteria(assignmentId, request));

        //3. 파일 생성 및 반환
        List<List<Object>> rows = submissions.stream().map(SubmissionService::toExportRow).toList();
        return CsvUtil.toExportFile(request.getFormat(), "submissions", EXPORT_HEADER, rows);
    }

    private static SubmissionQueryCriteria createQueryCriteria(UUID assignmentId, SubmissionExportRequest request) {
        SubmissionQueryCriteria queryCriteria = new SubmissionQueryCriteria();
        queryCriteria.setAssignmentId(assignmentId);
        queryCriteria.setStatus(request.getStatus());
        queryCriteria.setKeyword(request.getKeyword());
        queryCriteria.setPage(PageQuery.forExport(SubmissionSort.class));
        return queryCriteria;
    }

    /** {@link #EXPORT_HEADER}와 같은 순서의 값. */
    private static List<Object> toExportRow(SubmissionOverviewEntity submission) {
        return Arrays.asList(submission.getId(), submission.getEnrollmentId(), submission.getUserName(),
                submission.getStatus(), submission.getScore(), submission.getVersionNo(),
                submission.getSubmittedAt(), submission.getGradedAt(), submission.getFileName());
    }

    @RequirePermission(SubmissionPermissions.READ)
    @Transactional(readOnly = true)
    public SubmissionResponse get(@NotNull UUID assignmentId, @NotNull UUID submissionId) {
        //1. 조회 및 접근 제어
        SubmissionEntity submission = findSubmissionOrThrow(assignmentId, submissionId);
        if (!accessChecker.canRead(submission)) {
            throw SubmissionExceptions.notFound(submissionId);
        }

        //2. 응답 생성 및 반환
        return toResponse(submission);
    }

    /** 과제마다 한 번만 제출한다. 이후의 변경은 재제출로 한다. */
    @RequirePermission(SubmissionPermissions.CREATE)
    public SubmissionCreateResponse submit(@NotNull UUID assignmentId, @Valid SubmissionCreateRequest request) {
        //1. 조회 및 접근 제어
        UUID enrollmentId = request.getEnrollmentId();
        if (!accessChecker.canCreate(enrollmentId)) {
            throw EnrollmentExceptions.notFound(enrollmentId);
        }
        AssignmentEntity assignment = assignmentMapper.selectByIdAndEnrollmentId(assignmentId, enrollmentId);
        if (assignment == null) {
            throw AssignmentExceptions.notFound(assignmentId);
        }

        //2. 요청 검증
        Instant now = Instant.now();
        checkEnrolled(enrollmentId, assignment.getClassId());
        checkBody(request.getContent(), request.getFile());
        if (assignment.isDuePassed(now)) {
            throw AssignmentExceptions.dueDatePassed(assignmentId);
        }

        //3. 생성
        //3.1 제출물 저장. 이미 제출한 과제이면 저장되지 않는다
        SubmissionEntity submission = createSubmission(assignmentId, request, now);
        if (submissionMapper.insert(submission) == 0) {
            throw AssignmentExceptions.alreadySubmitted(assignmentId);
        }
        //3.2 첨부 파일 저장
        storeFile(request.getFile(), submission);

        //4. 수료 판정 요청
        eventPublisher.publishEvent(new LearningActivityEvent(enrollmentId));

        //5. 응답 생성 및 반환
        SubmissionCreateResponse response = new SubmissionCreateResponse();
        response.setSubmissionId(submission.getId());
        response.setStatus(submission.getStatus());
        response.setSubmittedAt(submission.getSubmittedAt());
        return response;
    }

    private static SubmissionEntity createSubmission(UUID assignmentId, SubmissionCreateRequest request,
            Instant now) {
        SubmissionEntity submission = new SubmissionEntity();
        submission.setId(UuidV7.next());
        submission.setAssignmentId(assignmentId);
        submission.setEnrollmentId(request.getEnrollmentId());
        setBody(submission, request.getContent(), request.getFile());
        submission.setStatus(SubmissionStatus.SUBMITTED);
        submission.setVersionNo(1);
        submission.setSubmittedAt(now);
        submission.setUpdatedAt(now);
        return submission;
    }

    /**
     * 내용과 파일을 전체 교체한다. 채점 전의 제출물은 덮어쓰고 이력을 남기지 않는다. 채점되었거나 반려된 제출물은 이전 제출물을 이력에 남기고
     * 회차를 1 증가시켜 다시 제출 상태로 변경한다. 이전 첨부 파일은 삭제하지 않는다.
     */
    @RequirePermission(SubmissionPermissions.UPDATE)
    public SubmissionResponse resubmit(@NotNull UUID assignmentId, @NotNull UUID submissionId,
            @Valid SubmissionUpdateRequest request) {
        //1. 조회 및 접근 제어
        SubmissionEntity submission = findSubmissionOrThrow(assignmentId, submissionId);
        if (!accessChecker.canWrite(submission)) {
            throw SubmissionExceptions.notFound(submissionId);
        }
        AssignmentEntity assignment = findAssignmentOrThrow(assignmentId);

        //2. 요청 검증
        Instant now = Instant.now();
        checkEnrolled(submission.getEnrollmentId(), submission.getClassId());
        checkBody(request.getContent(), request.getFile());
        if (assignment.isDuePassed(now)) {
            throw AssignmentExceptions.dueDatePassed(assignmentId);
        }

        //3. 수정
        //3.1 이력 저장용 현재 데이터 보관
        SubmissionHistoryEntity before = submission.isSubmitted() ? null : createHistory(submission, now);
        //3.2 수정
        if (update(request, submission, now) == 0) {
            throw SubmissionExceptions.invalidState(submissionId);
        }
        //3.3 이력 저장
        if (before != null) {
            submissionMapper.insertHistory(before);
        }
        //3.4 첨부 파일 저장
        storeFile(request.getFile(), submission);

        //4. 수료 판정 요청
        eventPublisher.publishEvent(new LearningActivityEvent(submission.getEnrollmentId()));

        //5. 응답 생성 및 반환
        return toResponse(submission);
    }

    private static SubmissionHistoryEntity createHistory(SubmissionEntity submission, Instant now) {
        SubmissionHistoryEntity history = new SubmissionHistoryEntity();
        history.setId(UuidV7.next());
        history.setSubmissionId(submission.getId());
        history.setVersionNo(submission.getVersionNo());
        history.setContent(submission.getContent());
        history.setFileUrl(submission.getFileUrl());
        history.setFileName(submission.getFileName());
        history.setScore(submission.getScore());
        history.setFeedback(submission.getFeedback());
        history.setStatus(submission.getStatus());
        history.setSubmittedAt(submission.getSubmittedAt());
        history.setGradedAt(submission.getGradedAt());
        history.setGradedBy(submission.getGradedBy());
        history.setArchivedAt(now);
        return history;
    }

    /** 채점 전의 제출물은 채점 값이 이미 비어 있고 회차도 그대로이다. */
    private int update(SubmissionUpdateRequest request, SubmissionEntity submission, Instant now) {
        SubmissionStatus from = submission.getStatus();
        if (!submission.isSubmitted()) {
            submission.setVersionNo(submission.getVersionNo() + 1);
            submission.setStatus(SubmissionStatus.SUBMITTED);
            submission.setScore(null);
            submission.setFeedback(null);
            submission.setGradedAt(null);
            submission.setGradedBy(null);
        }
        setBody(submission, request.getContent(), request.getFile());
        submission.setSubmittedAt(now);
        submission.setUpdatedAt(now);
        return submissionMapper.update(submission, from);
    }

    /** 학습은 수강 중에만 할 수 있다. 수료한 뒤에도 제출하거나 재제출할 수 없다. */
    private void checkEnrolled(UUID enrollmentId, UUID classId) {
        if (!enrollmentChecker.isOwnEnrolled(enrollmentId, UserContextUtil.getCurrentUserId(), classId)) {
            throw EnrollmentExceptions.notEnrolled(enrollmentId);
        }
    }

    /** 내용과 파일 가운데 하나 이상이 있어야 한다. 공백뿐인 내용과 빈 파일은 누락된 것으로 처리한다. */
    private static void checkBody(String content, MultipartFile file) {
        if (!hasFile(file)) {
            if (content == null || content.isBlank()) {
                throw SubmissionExceptions.bodyRequired();
            }
            return;
        }
        if (!SubmissionFileStorage.isAllowed(file)) {
            throw SubmissionExceptions.fileNotAllowed(SubmissionFileStorage.getFileName(file));
        }
        if (SubmissionFileStorage.isTooLarge(file)) {
            throw SubmissionExceptions.fileTooLarge(SubmissionFileStorage.getFileName(file));
        }
    }

    /** 파일의 경로와 이름만 넣는다. 파일은 제출물을 저장한 뒤 {@link #storeFile}이 저장한다. */
    private static void setBody(SubmissionEntity submission, String content, MultipartFile file) {
        submission.setContent(content == null || content.isBlank() ? null : content);
        submission.setFileUrl(hasFile(file) ? SubmissionFileStorage.createPath(file) : null);
        submission.setFileName(hasFile(file) ? SubmissionFileStorage.getFileName(file) : null);
    }

    /** 제출물을 저장하지 못한 요청의 파일이 남지 않도록 제출물을 저장한 뒤에 부른다. */
    private void storeFile(MultipartFile file, SubmissionEntity submission) {
        if (hasFile(file)) {
            fileStorage.store(file, submission.getFileUrl());
        }
    }

    private static boolean hasFile(MultipartFile file) {
        return file != null && !file.isEmpty();
    }

    /** 재제출하기 전의 제출물을 최근 회차부터 조회한다. */
    @RequirePermission(SubmissionPermissions.READ)
    @Transactional(readOnly = true)
    public PageResponse<SubmissionHistoryResponse> searchHistories(@NotNull UUID assignmentId,
            @NotNull UUID submissionId, @Valid SubmissionHistorySearchRequest request) {
        //1. 조회 및 접근 제어
        SubmissionEntity submission = findSubmissionOrThrow(assignmentId, submissionId);
        if (!accessChecker.canRead(submission)) {
            throw SubmissionExceptions.notFound(submissionId);
        }

        //2. 검색
        PageQuery<Void> page = PageQuery.of(request.getPage(), request.getSize());
        List<SubmissionHistoryEntity> histories = submissionMapper.selectHistoriesBySubmissionId(submissionId, page);
        long total = submissionMapper.selectHistoryCountBySubmissionId(submissionId);

        //3. 응답 생성 및 반환
        List<SubmissionHistoryResponse> responses = histories.stream().map(SubmissionService::toHistoryResponse)
                .toList();
        return PageResponse.of(responses, page, total);
    }

    private static SubmissionHistoryResponse toHistoryResponse(SubmissionHistoryEntity history) {
        SubmissionHistoryResponse response = new SubmissionHistoryResponse();
        response.setVersionNo(history.getVersionNo());
        response.setContent(history.getContent());
        response.setFileUrl(history.getFileUrl());
        response.setFileName(history.getFileName());
        response.setScore(history.getScore());
        response.setFeedback(history.getFeedback());
        response.setStatus(history.getStatus());
        response.setSubmittedAt(history.getSubmittedAt());
        response.setGradedAt(history.getGradedAt());
        response.setArchivedAt(history.getArchivedAt());
        return response;
    }

    /** 점수를 부여하거나 반려한다. 이미 채점되었거나 반려된 제출물도 요청한 값으로 덮어쓰며 이력은 남기지 않는다. */
    @RequirePermission(SubmissionPermissions.GRADE)
    public SubmissionGradeResponse grade(@NotNull UUID assignmentId, @NotNull UUID submissionId,
            @Valid SubmissionGradeRequest request) {
        //1. 조회 및 접근 제어
        AssignmentEntity assignment = findAssignmentOrThrow(assignmentId);
        if (!accessChecker.canGrade(assignment)) {
            throw AssignmentExceptions.notFound(assignmentId);
        }
        SubmissionEntity submission = findSubmissionOrThrow(assignmentId, submissionId);

        //2. 요청 검증
        if (request.getScore() > assignment.getMaxScore()) {
            throw SubmissionExceptions.scoreExceeded(request.getScore(), assignment.getMaxScore());
        }
        if (request.getStatus() == SubmissionStatus.SUBMITTED) {
            throw SubmissionExceptions.gradeStatusNotAllowed(request.getStatus());
        }

        //3. 채점 저장
        if (updateGrade(request, submission) == 0) {
            throw SubmissionExceptions.invalidState(submissionId);
        }

        //4. 수료 판정 요청
        eventPublisher.publishEvent(new LearningActivityEvent(submission.getEnrollmentId()));

        //5. 응답 생성 및 반환
        SubmissionGradeResponse response = new SubmissionGradeResponse();
        response.setSubmissionId(submission.getId());
        response.setStatus(submission.getStatus());
        response.setScore(submission.getScore());
        response.setGradedAt(submission.getGradedAt());
        return response;
    }

    private int updateGrade(SubmissionGradeRequest request, SubmissionEntity submission) {
        Instant now = Instant.now();
        submission.setScore(request.getScore());
        submission.setFeedback(request.getFeedback());
        submission.setStatus(request.getStatus() == null ? SubmissionStatus.GRADED : request.getStatus());
        submission.setGradedAt(now);
        submission.setGradedBy(UserContextUtil.getCurrentUserId());
        submission.setUpdatedAt(now);
        return submissionMapper.updateGrade(submission);
    }

    private AssignmentEntity findAssignmentOrThrow(UUID assignmentId) {
        AssignmentEntity assignment = assignmentMapper.selectById(assignmentId);
        if (assignment == null) {
            throw AssignmentExceptions.notFound(assignmentId);
        }
        return assignment;
    }

    /** 다른 과제의 제출물도 없는 제출물과 같은 오류이다. */
    private SubmissionEntity findSubmissionOrThrow(UUID assignmentId, UUID submissionId) {
        SubmissionEntity submission = submissionMapper.selectById(submissionId);
        if (submission == null || !submission.getAssignmentId().equals(assignmentId)) {
            throw SubmissionExceptions.notFound(submissionId);
        }
        return submission;
    }

    private static SubmissionResponse toResponse(SubmissionEntity submission) {
        SubmissionResponse response = new SubmissionResponse();
        response.setSubmissionId(submission.getId());
        response.setAssignmentId(submission.getAssignmentId());
        response.setEnrollmentId(submission.getEnrollmentId());
        response.setUserName(submission.getUserName());
        response.setContent(submission.getContent());
        response.setFileUrl(submission.getFileUrl());
        response.setFileName(submission.getFileName());
        response.setStatus(submission.getStatus());
        response.setScore(submission.getScore());
        response.setFeedback(submission.getFeedback());
        response.setVersionNo(submission.getVersionNo());
        response.setSubmittedAt(submission.getSubmittedAt());
        response.setGradedAt(submission.getGradedAt());
        return response;
    }
}
