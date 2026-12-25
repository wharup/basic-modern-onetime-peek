package com.example.lms.learning.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.web.multipart.MultipartFile;

import com.example.lms.ServiceTestConfig;
import com.example.lms.classes.common.EnrollmentErrorCode;
import com.example.lms.classes.common.LearningActivityEvent;
import com.example.lms.classes.service.ClassChecker;
import com.example.lms.classes.service.EnrollmentChecker;
import com.example.lms.common.error.ApiException;
import com.example.lms.common.error.CommonErrorCode;
import com.example.lms.common.error.ErrorCode;
import com.example.lms.common.file.ExportFile;
import com.example.lms.common.paging.PageQuery;
import com.example.lms.common.paging.PageResponse;
import com.example.lms.learning.common.AssignmentErrorCode;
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
import com.example.lms.security.AuthContextLoader;
import com.example.lms.security.CurrentUser;
import com.example.lms.security.Permissions;
import com.example.lms.security.Roles;

import jakarta.validation.ConstraintViolationException;

/**
 * 과제 제출의 기능을 유스케이스별로 묶어 확인한다. 매퍼, 다른 모듈의 Checker, 파일 저장은 목으로 대체하고, Service가 매퍼에 무엇을
 * 넘기고 응답에 무엇을 담는지를 확인한다. 넘긴 조건대로 SQL이 거르고 정렬하는지는 {@code SubmissionMapperTest}가, 파일의 확장자,
 * 크기, 이름의 규칙은 {@code SubmissionFileStorageTest}가 확인한다. 권한 확인, 검증, 접근 판단도 실제로 동작한다
 * ({@link ServiceTestConfig}).
 */
@SpringJUnitConfig({ServiceTestConfig.class, SubmissionService.class, SubmissionAccessChecker.class})
@RecordApplicationEvents
class SubmissionServiceTest {

    private static final UUID CURRENT_USER_ID = UUID.fromString("019b0000-0000-7000-8000-000000000001");
    private static final UUID INSTRUCTOR_ID = UUID.fromString("019b0000-0000-7000-8000-000000000002");
    private static final Instant DUE_AT = Instant.parse("2099-03-31T14:59:59Z");
    private static final Instant PAST = Instant.parse("2020-01-01T00:00:00Z");
    private static final Instant SUBMITTED_AT = Instant.parse("2026-03-01T00:00:00Z");
    private static final Instant GRADED_AT = Instant.parse("2026-03-02T00:00:00Z");

    private static final Set<String> PERMISSIONS = Set.of(Permissions.SUBMISSION_READ, Permissions.SUBMISSION_CREATE,
            Permissions.SUBMISSION_UPDATE, Permissions.SUBMISSION_EXPORT, Permissions.SUBMISSION_GRADE);

    @Autowired
    private SubmissionService submissionService;

    @MockitoBean
    private SubmissionMapper submissionMapper;

    @MockitoBean
    private AssignmentMapper assignmentMapper;

    @MockitoBean
    private ClassChecker classChecker;

    @MockitoBean
    private EnrollmentChecker enrollmentChecker;

    @MockitoBean
    private SubmissionFileStorage fileStorage;

    @BeforeEach
    void 과정_총괄_관리자이고_저장은_성공한다() {
        login(Roles.COURSE_MANAGER);
        when(submissionMapper.insert(any())).thenReturn(1);
        when(submissionMapper.update(any(), any())).thenReturn(1);
        when(submissionMapper.updateGrade(any())).thenReturn(1);
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void ID가_null이면_입력_오류를_반환한다() {
        //1. 과제 ID가 null이면 입력 오류를 반환하는지 확인
        UUID id = UUID.randomUUID();
        assertInvalid(() -> submissionService.search(null, new SubmissionSearchRequest()), "search.assignmentId");
        assertInvalid(() -> submissionService.export(null, new SubmissionExportRequest()), "export.assignmentId");
        assertInvalid(() -> submissionService.submit(null, createRequest(id)), "submit.assignmentId");

        //2. 과제 ID와 제출물 ID가 null이면 둘 다 입력 오류를 반환하는지 확인
        assertInvalid(() -> submissionService.get(null, null), "get.assignmentId", "get.submissionId");
        assertInvalid(() -> submissionService.resubmit(null, null, updateRequest()), "resubmit.assignmentId",
                "resubmit.submissionId");
        assertInvalid(() -> submissionService.searchHistories(null, null, new SubmissionHistorySearchRequest()),
                "searchHistories.assignmentId", "searchHistories.submissionId");
        assertInvalid(() -> submissionService.grade(null, null, gradeRequest(90)), "grade.assignmentId",
                "grade.submissionId");
    }

    @Nested
    @DisplayName("과제 제출 목록 조회")
    class Search {

        @Test
        void 과제의_제출물이_제출자의_이름과_함께_조회된다() {
            //1. 채점된 제출물과 채점 전인 제출물 준비
            UUID assignmentId = assignment(UUID.randomUUID()).getId();
            SubmissionOverviewEntity graded = overview("김학습", SubmissionStatus.GRADED, 90, GRADED_AT);
            SubmissionOverviewEntity submitted = overview("이학습", SubmissionStatus.SUBMITTED, null, null);
            when(submissionMapper.selectList(any())).thenReturn(List.of(graded, submitted));
            when(submissionMapper.selectCount(any())).thenReturn(21L);

            //2. 목록 조회
            PageResponse<SubmissionResponse> response = submissionService.search(assignmentId,
                    new SubmissionSearchRequest());

            //3. 항목과 전체 건수가 담겼는지 확인
            assertThat(response.getItems())
                    .extracting(SubmissionResponse::getSubmissionId, SubmissionResponse::getEnrollmentId,
                            SubmissionResponse::getUserName, SubmissionResponse::getStatus,
                            SubmissionResponse::getScore, SubmissionResponse::getVersionNo,
                            SubmissionResponse::getSubmittedAt, SubmissionResponse::getGradedAt)
                    .containsExactly(
                            tuple(graded.getId(), graded.getEnrollmentId(), "김학습", SubmissionStatus.GRADED, 90, 2,
                                    SUBMITTED_AT, GRADED_AT),
                            tuple(submitted.getId(), submitted.getEnrollmentId(), "이학습",
                                    SubmissionStatus.SUBMITTED, null, 2, SUBMITTED_AT, null));
            assertThat(response.getTotalElements()).isEqualTo(21);
            assertThat(response.getTotalPages()).isEqualTo(2);
        }

        @Test
        void 조건을_선택하지_않으면_최근에_제출한_순서로_첫_페이지에_20건을_조회한다() {
            //1. 조건 없이 조회
            UUID assignmentId = assignment(UUID.randomUUID()).getId();
            SubmissionQueryCriteria criteria = search(assignmentId, new SubmissionSearchRequest());

            //2. 그 과제의 제출물만 기본 정렬로 조회하는지 확인
            assertThat(criteria.getAssignmentId()).isEqualTo(assignmentId);
            assertThat(criteria.getStatus()).isNull();
            assertThat(criteria.getKeyword()).isNull();
            assertThat(criteria.getPage()).isEqualTo(new PageQuery<>(0, 20, SubmissionSort.SUBMITTED_AT_DESC));
        }

        @Test
        void 상태와_이름과_정렬과_페이지를_선택하여_조회한다() {
            //1. 모든 조건을 선택한 요청으로 조회
            SubmissionSearchRequest request = new SubmissionSearchRequest();
            request.setStatus(SubmissionStatus.REJECTED);
            request.setKeyword("김");
            request.setPage(2);
            request.setSize(10);
            request.setSort(List.of("submittedAt,asc"));
            SubmissionQueryCriteria criteria = search(assignment(UUID.randomUUID()).getId(), request);

            //2. 선택한 값을 조건으로 넘겼는지 확인
            assertThat(criteria.getStatus()).isEqualTo(SubmissionStatus.REJECTED);
            assertThat(criteria.getKeyword()).isEqualTo("김");
            assertThat(criteria.getPage()).isEqualTo(new PageQuery<>(2, 10, SubmissionSort.SUBMITTED_AT_ASC));
        }

        @Test
        void 제출물이_없으면_빈_목록이다() {
            //1. 오류 없이 빈 목록과 0건인지 확인
            PageResponse<SubmissionResponse> response = submissionService
                    .search(assignment(UUID.randomUUID()).getId(), new SubmissionSearchRequest());
            assertThat(response.getItems()).isEmpty();
            assertThat(response.getTotalElements()).isZero();
        }

        @Test
        void 담당자는_담당하는_차수의_과제의_제출물을_조회한다() {
            //1. 운영자나 강사로 지정된 차수의 과제가 오류 없이 조회되는지 확인
            login(Roles.COURSE_INSTRUCTOR);
            search(assignment(staffClass()).getId(), new SubmissionSearchRequest());
        }

        @Test
        void 검색어와_페이지와_정렬이_허용_범위_밖이면_오류를_반환한다() {
            UUID assignmentId = assignment(UUID.randomUUID()).getId();

            //1. 검색어가 50자를 초과하면 오류를 반환하고 50자이면 조회되는지 확인
            assertSearchInvalid(assignmentId, r -> r.setKeyword("가".repeat(51)), "keyword");
            SubmissionSearchRequest longest = new SubmissionSearchRequest();
            longest.setKeyword("가".repeat(50));
            submissionService.search(assignmentId, longest);

            //2. 페이지 번호가 음수이거나 건수가 1~100을 벗어나면 오류를 반환하는지 확인
            assertSearchInvalid(assignmentId, r -> r.setPage(-1), "page");
            assertSearchInvalid(assignmentId, r -> r.setSize(0), "size");
            assertSearchInvalid(assignmentId, r -> r.setSize(101), "size");

            //3. 점수로 정렬하면 오류를 반환하는지 확인
            assertSearchInvalid(assignmentId, r -> r.setSort(List.of("score,desc")), "sort");
        }

        @Test
        void 담당하지_않는_차수의_과제는_없는_과제와_같은_404이다() {
            //1. 담당하지 않는 차수의 과제와 없는 과제가 같은 404인지 확인
            assertAssignmentNotFound(
                    assignmentId -> submissionService.search(assignmentId, new SubmissionSearchRequest()));
            verify(submissionMapper, never()).selectList(any());
        }

        @Test
        void 그_과제를_제출한_학습자에게도_404이다() {
            //1. 본인이 제출한 과제여도 제출 목록은 조회할 수 없는지 확인
            SubmissionEntity mine = mySubmission(SubmissionStatus.SUBMITTED);
            UUID assignmentId = mine.getAssignmentId();
            assertNotFound(() -> submissionService.search(assignmentId, new SubmissionSearchRequest()),
                    "assignmentId", assignmentId);
        }

        @Test
        void 조회_권한이_없으면_403이다() {
            //1. 조회 권한이 없는 사용자로 로그인
            UUID assignmentId = assignment(UUID.randomUUID()).getId();
            loginWithout(Permissions.SUBMISSION_READ);

            //2. 403인지 확인
            assertForbidden(() -> submissionService.search(assignmentId, new SubmissionSearchRequest()),
                    Permissions.SUBMISSION_READ);
        }

        /** 목록을 조회하고 매퍼에 넘어간 조회 조건을 반환한다. 건수도 같은 조건으로 세는지 함께 확인한다. */
        private SubmissionQueryCriteria search(UUID assignmentId, SubmissionSearchRequest request) {
            submissionService.search(assignmentId, request);
            SubmissionQueryCriteria criteria = selectedCriteria();
            verify(submissionMapper).selectCount(criteria);
            return criteria;
        }

        private void assertSearchInvalid(UUID assignmentId, Consumer<SubmissionSearchRequest> values, String field) {
            SubmissionSearchRequest request = new SubmissionSearchRequest();
            values.accept(request);
            assertInvalid(() -> submissionService.search(assignmentId, request), "search.request." + field);
        }
    }

    @Nested
    @DisplayName("제출물, 성적 추출")
    class Export {

        @Test
        void 제출물이_한_행씩_점수와_파일_이름과_함께_추출된다() {
            //1. 파일을 제출하고 채점된 제출물과 채점 전인 제출물 준비
            UUID assignmentId = assignment(UUID.randomUUID()).getId();
            SubmissionOverviewEntity graded = overview("김학습", SubmissionStatus.GRADED, 90, GRADED_AT);
            graded.setFileName("보고서, 최종.pdf");
            SubmissionOverviewEntity submitted = overview("이학습", SubmissionStatus.SUBMITTED, null, null);
            when(submissionMapper.selectList(any())).thenReturn(List.of(graded, submitted));

            //2. 추출
            ExportFile file = submissionService.export(assignmentId, new SubmissionExportRequest());

            //3. 열 이름과 값이 순서대로 담겼는지 확인
            assertThat(file.getFileName()).isEqualTo("submissions.csv");
            assertThat(new String(file.getContent(), StandardCharsets.UTF_8).lines()).containsExactly(
                    "\uFEFFsubmissionId,enrollmentId,userName,status,score,versionNo,submittedAt,gradedAt,fileName",
                    graded.getId() + "," + graded.getEnrollmentId()
                            + ",김학습,GRADED,90,2,2026-03-01T00:00:00Z,2026-03-02T00:00:00Z,\"보고서, 최종.pdf\"",
                    submitted.getId() + "," + submitted.getEnrollmentId()
                            + ",이학습,SUBMITTED,,2,2026-03-01T00:00:00Z,,");
        }

        @Test
        void 목록과_같은_조건의_제출물을_페이지를_나누지_않고_최근에_제출한_순서로_추출한다() {
            //1. 상태와 검색어를 선택하여 추출
            UUID assignmentId = assignment(UUID.randomUUID()).getId();
            SubmissionExportRequest request = new SubmissionExportRequest();
            request.setStatus(SubmissionStatus.GRADED);
            request.setKeyword("김");
            request.setFormat("csv");
            submissionService.export(assignmentId, request);

            //2. 선택한 값을 조건으로 넘겼는지 확인
            SubmissionQueryCriteria criteria = selectedCriteria();
            assertThat(criteria.getAssignmentId()).isEqualTo(assignmentId);
            assertThat(criteria.getStatus()).isEqualTo(SubmissionStatus.GRADED);
            assertThat(criteria.getKeyword()).isEqualTo("김");

            //3. 첫 페이지에서 상한보다 한 건 많게 조회하는지 확인
            // 상한을 초과했는지 확인하려고 한 건 더 조회한다
            assertThat(criteria.getPage())
                    .isEqualTo(PageQuery.forExport(SubmissionSort.class));
        }

        @Test
        void 지원하지_않는_형식이거나_추출할_제출물이_상한을_초과하면_오류를_반환한다() {
            //1. xlsx를 요청하면 형식의 오류를 반환하는지 확인
            UUID assignmentId = assignment(UUID.randomUUID()).getId();
            SubmissionExportRequest xlsx = new SubmissionExportRequest();
            xlsx.setFormat("xlsx");
            assertViolation(() -> submissionService.export(assignmentId, xlsx), "format",
                    CommonErrorCode.COMMON_NOT_ALLOWED_VALUE);

            //2. 50,000건을 초과하면 오류를 반환하는지 확인
            when(submissionMapper.selectList(any())).thenReturn(Collections.nCopies(ExportFile.MAX_ROWS + 1,
                    overview("김학습", SubmissionStatus.SUBMITTED, null, null)));
            assertViolation(() -> submissionService.export(assignmentId, new SubmissionExportRequest()), "format",
                    CommonErrorCode.COMMON_LIMIT_EXCEEDED);
        }

        @Test
        void 검색어가_50자를_초과하면_오류를_반환한다() {
            //1. 51자이면 입력 오류를 반환하는지 확인
            SubmissionExportRequest request = new SubmissionExportRequest();
            request.setKeyword("가".repeat(51));
            assertInvalid(() -> submissionService.export(UUID.randomUUID(), request), "export.request.keyword");
        }

        @Test
        void 담당자는_담당하는_차수의_제출물을_추출한다() {
            //1. 운영자나 강사로 지정된 차수의 제출물이 추출되는지 확인
            login(Roles.COURSE_OPERATOR);
            submissionService.export(assignment(staffClass()).getId(), new SubmissionExportRequest());
            verify(submissionMapper).selectList(any());
        }

        @Test
        void 담당하지_않는_차수의_과제는_없는_과제와_같은_404이다() {
            //1. 담당하지 않는 차수의 과제와 없는 과제가 같은 404인지 확인
            assertAssignmentNotFound(
                    assignmentId -> submissionService.export(assignmentId, new SubmissionExportRequest()));
            verify(submissionMapper, never()).selectList(any());
        }

        @Test
        void 추출_권한이_없으면_403이다() {
            //1. 추출 권한이 없는 사용자로 로그인
            UUID assignmentId = assignment(UUID.randomUUID()).getId();
            loginWithout(Permissions.SUBMISSION_EXPORT);

            //2. 403인지 확인
            assertForbidden(() -> submissionService.export(assignmentId, new SubmissionExportRequest()),
                    Permissions.SUBMISSION_EXPORT);
        }
    }

    @Nested
    @DisplayName("제출물 조회")
    class Get {

        @Test
        void 학습자는_본인의_제출물을_채점_결과와_함께_조회한다() {
            //1. 채점된 본인의 제출물 조회
            // 본인의 수강 건인지만 확인하므로 수강이 끝난 뒤에도 조회된다
            SubmissionEntity mine = mySubmission(SubmissionStatus.GRADED);
            when(enrollmentChecker.isOwnEnrolled(any(), any(), any())).thenReturn(false);
            SubmissionResponse response = submissionService.get(mine.getAssignmentId(), mine.getId());

            //2. 모든 항목이 담겼는지 확인
            assertThat(response.getSubmissionId()).isEqualTo(mine.getId());
            assertThat(response.getAssignmentId()).isEqualTo(mine.getAssignmentId());
            assertThat(response.getEnrollmentId()).isEqualTo(mine.getEnrollmentId());
            assertThat(response.getUserName()).isEqualTo("김학습");
            assertThat(response.getContent()).isEqualTo("이전 내용");
            assertThat(response.getFileUrl()).isEqualTo("submissions/old.pdf");
            assertThat(response.getFileName()).isEqualTo("이전.pdf");
            assertThat(response.getStatus()).isEqualTo(SubmissionStatus.GRADED);
            assertThat(response.getScore()).isEqualTo(80);
            assertThat(response.getFeedback()).isEqualTo("이전 피드백");
            assertThat(response.getVersionNo()).isEqualTo(1);
            assertThat(response.getSubmittedAt()).isEqualTo(SUBMITTED_AT);
            assertThat(response.getGradedAt()).isEqualTo(GRADED_AT);
        }

        @Test
        void 채점_전이면_점수와_피드백과_채점_일시는_null이다() {
            //1. 채점 전인 제출물의 채점 항목이 비어 있는지 확인
            SubmissionEntity mine = mySubmission(SubmissionStatus.SUBMITTED);
            SubmissionResponse response = submissionService.get(mine.getAssignmentId(), mine.getId());
            assertThat(response.getScore()).isNull();
            assertThat(response.getFeedback()).isNull();
            assertThat(response.getGradedAt()).isNull();
        }

        @Test
        void 담당자는_담당하는_차수의_제출물을_과정_총괄_관리자는_모든_제출물을_조회한다() {
            //1. 과정 총괄 관리자가 담당하지 않는 차수의 제출물을 조회하는지 확인
            SubmissionEntity others = submission(UUID.randomUUID(), SubmissionStatus.SUBMITTED);
            assertThat(submissionService.get(others.getAssignmentId(), others.getId()).getSubmissionId())
                    .isEqualTo(others.getId());

            //2. 담당자가 담당하는 차수의 제출물을 조회하는지 확인
            login(Roles.COURSE_OPERATOR);
            SubmissionEntity staffed = submission(staffClass(), SubmissionStatus.SUBMITTED);
            assertThat(submissionService.get(staffed.getAssignmentId(), staffed.getId()).getSubmissionId())
                    .isEqualTo(staffed.getId());
        }

        @Test
        void 다른_사용자의_제출물과_담당하지_않는_차수의_제출물은_없는_제출물과_같은_404이다() {
            //1. 범위 밖의 제출물과 없는 제출물이 같은 404인지 확인
            assertSubmissionNotFound(submissionService::get);
        }

        @Test
        void 경로의_과제에_속하지_않는_제출물은_404이다() {
            //1. 다른 과제의 ID로 조회하면 404인지 확인
            SubmissionEntity submission = submission(UUID.randomUUID(), SubmissionStatus.SUBMITTED);
            assertNotFound(() -> submissionService.get(UUID.randomUUID(), submission.getId()), "submissionId",
                    submission.getId());
        }

        @Test
        void 조회_권한이_없으면_403이다() {
            //1. 조회 권한이 없는 사용자로 로그인
            loginWithout(Permissions.SUBMISSION_READ);

            //2. 403인지 확인
            assertForbidden(() -> submissionService.get(UUID.randomUUID(), UUID.randomUUID()),
                    Permissions.SUBMISSION_READ);
        }
    }

    @Nested
    @DisplayName("과제 제출")
    class Submit {

        private UUID classId;
        private UUID enrollmentId;
        private UUID assignmentId;

        @BeforeEach
        void 수강_중인_학습자이고_마감_전인_과제가_있다() {
            login(Roles.LEARNER);
            classId = UUID.randomUUID();
            enrollmentId = myEnrollment(classId);
            assignmentId = assignment(classId).getId();
            enrolledAssignment(assignmentId, enrollmentId);
        }

        @Test
        void 내용만으로_제출하면_1회차의_제출_상태로_저장된다() {
            //1. 내용만으로 제출
            Instant before = Instant.now();
            SubmissionCreateResponse response = submissionService.submit(assignmentId, createRequest(enrollmentId));

            //2. 채점 전인 1회차로 저장했는지 확인
            SubmissionEntity saved = savedSubmission();
            assertThat(saved.getAssignmentId()).isEqualTo(assignmentId);
            assertThat(saved.getEnrollmentId()).isEqualTo(enrollmentId);
            assertThat(saved.getContent()).isEqualTo("제출 내용");
            assertThat(saved.getStatus()).isEqualTo(SubmissionStatus.SUBMITTED);
            assertThat(saved.getVersionNo()).isEqualTo(1);
            assertThat(saved.getSubmittedAt()).isBetween(before, Instant.now());
            assertThat(saved.getUpdatedAt()).isEqualTo(saved.getSubmittedAt());
            assertThat(saved.getScore()).isNull();
            assertThat(saved.getGradedAt()).isNull();

            //3. 파일은 저장하지 않았는지 확인
            assertThat(saved.getFileUrl()).isNull();
            assertThat(saved.getFileName()).isNull();
            verify(fileStorage, never()).store(any(), any());

            //4. 제출물의 ID, 상태, 제출 일시를 응답하는지 확인
            assertThat(response.getSubmissionId()).isNotNull().isEqualTo(saved.getId());
            assertThat(response.getStatus()).isEqualTo(SubmissionStatus.SUBMITTED);
            assertThat(response.getSubmittedAt()).isEqualTo(saved.getSubmittedAt());
        }

        @Test
        void 파일만으로_제출하면_서버가_생성한_경로에_저장되고_원본_이름이_남는다() {
            //1. 내용이 공백뿐인 요청에 파일을 첨부하여 제출
            MultipartFile file = file("보고서.pdf");
            SubmissionCreateRequest request = createRequest(enrollmentId);
            request.setContent(" ");
            request.setFile(file);
            submissionService.submit(assignmentId, request);

            //2. 원본 이름은 경로가 아니라 파일 이름에 저장했는지 확인
            SubmissionEntity saved = savedSubmission();
            assertThat(saved.getContent()).isNull();
            assertThat(saved.getFileName()).isEqualTo("보고서.pdf");
            assertThat(saved.getFileUrl()).startsWith("submissions/").endsWith(".pdf").doesNotContain("보고서");

            //3. 그 경로에 파일을 저장했는지 확인
            verify(fileStorage).store(file, saved.getFileUrl());
        }

        @Test
        void 내용과_파일을_함께_제출한다() {
            //1. 내용과 파일이 모두 저장되는지 확인
            SubmissionCreateRequest request = createRequest(enrollmentId);
            request.setFile(file("보고서.pdf"));
            submissionService.submit(assignmentId, request);
            SubmissionEntity saved = savedSubmission();
            assertThat(saved.getContent()).isEqualTo("제출 내용");
            assertThat(saved.getFileName()).isEqualTo("보고서.pdf");
        }

        @Test
        void 제출하면_그_수강_건의_수료_판정을_요청한다(ApplicationEvents events) {
            //1. 제출한 뒤 그 수강 건의 이벤트가 한 번 발행되었는지 확인
            submissionService.submit(assignmentId, createRequest(enrollmentId));
            assertJudgeRequested(events, enrollmentId);
        }

        @Test
        void 내용과_파일이_모두_없으면_제출할_수_없다() {
            //1. 내용과 파일이 모두 누락된 경우 오류를 반환하는지 확인
            assertRejectedBody(r -> r.setContent(null), "content", CommonErrorCode.COMMON_REQUIRED);

            //2. 내용이 공백뿐이고 파일이 비어 있어도 같은지 확인
            assertRejectedBody(r -> {
                r.setContent(" ");
                r.setFile(new MockMultipartFile("file", "보고서.pdf", "application/pdf", new byte[0]));
            }, "content", CommonErrorCode.COMMON_REQUIRED);
        }

        @Test
        void 허용하지_않는_확장자이거나_20MB를_초과하는_파일이면_제출할_수_없다() {
            //1. 허용하지 않는 확장자이면 오류를 반환하는지 확인
            assertRejectedBody(r -> r.setFile(file("실행.exe")), "file", CommonErrorCode.COMMON_NOT_ALLOWED_VALUE);

            //2. 20MB를 초과하면 오류를 반환하는지 확인
            MultipartFile large = mock(MultipartFile.class);
            when(large.getOriginalFilename()).thenReturn("보고서.pdf");
            when(large.getSize()).thenReturn(20L * 1024 * 1024 + 1);
            assertRejectedBody(r -> r.setFile(large), "file", CommonErrorCode.COMMON_LIMIT_EXCEEDED);
        }

        @Test
        void 수강_건_ID가_누락되거나_내용이_10000자를_초과하면_제출할_수_없다() {
            //1. 수강 건 ID가 누락된 경우 입력 오류를 반환하는지 확인
            assertInvalid(() -> submissionService.submit(assignmentId, createRequest(null)),
                    "submit.request.enrollmentId");

            //2. 내용이 10,001자이면 오류를 반환하고 10,000자이면 제출되는지 확인
            SubmissionCreateRequest request = createRequest(enrollmentId);
            request.setContent("가".repeat(10_001));
            assertInvalid(() -> submissionService.submit(assignmentId, request), "submit.request.content");
            request.setContent("가".repeat(10_000));
            submissionService.submit(assignmentId, request);
            verify(submissionMapper).insert(any());
        }

        @Test
        void 마감_일시가_지난_과제는_제출할_수_없다() {
            //1. 마감 일시가 지난 과제를 제출하면 오류를 반환하는지 확인
            assignmentMapper.selectById(assignmentId).setDueAt(PAST);
            assertRejected(() -> submissionService.submit(assignmentId, createRequest(enrollmentId)),
                    AssignmentErrorCode.ASSIGNMENT_DUE_DATE_PASSED, "assignmentId", assignmentId);
            verify(submissionMapper, never()).insert(any());
        }

        @Test
        void 수강_중이_아니면_제출할_수_없다() {
            //1. 본인의 수강 건이지만 수강 중이 아니면 오류를 반환하는지 확인
            when(enrollmentChecker.isOwnEnrolled(enrollmentId, CURRENT_USER_ID, classId)).thenReturn(false);
            assertRejected(() -> submissionService.submit(assignmentId, createRequest(enrollmentId)),
                    EnrollmentErrorCode.ENROLLMENT_NOT_ENROLLED, "enrollmentId", enrollmentId);
            verify(submissionMapper, never()).insert(any());
        }

        @Test
        void 이미_제출한_과제는_다시_제출할_수_없다(ApplicationEvents events) {
            //1. 같은 수강 건의 제출물이 있어 저장되지 않으면 오류를 반환하는지 확인
            when(submissionMapper.insert(any())).thenReturn(0);
            SubmissionCreateRequest request = createRequest(enrollmentId);
            request.setFile(file("보고서.pdf"));
            assertRejected(() -> submissionService.submit(assignmentId, request),
                    AssignmentErrorCode.ASSIGNMENT_ALREADY_SUBMITTED, "assignmentId", assignmentId);

            //2. 파일을 저장하거나 수료 판정을 요청하지 않았는지 확인
            verify(fileStorage, never()).store(any(), any());
            assertThat(events.stream(LearningActivityEvent.class)).isEmpty();
        }

        @Test
        void 다른_사용자의_수강_건은_수강_건의_404이다() {
            //1. 과정 총괄 관리자도 다른 사용자의 수강 건으로 제출할 수 없는지 확인
            login(Roles.COURSE_MANAGER);
            UUID others = UUID.randomUUID();
            assertNotFound(() -> submissionService.submit(assignmentId, createRequest(others)), "enrollmentId",
                    others);
            verify(submissionMapper, never()).insert(any());
        }

        @Test
        void 수강_건의_차수에_속하지_않는_과제는_없는_과제와_같은_404이다() {
            //1. 다른 차수의 과제와 없는 과제가 같은 404인지 확인
            UUID otherClass = assignment(UUID.randomUUID()).getId();
            for (UUID id : List.of(otherClass, UUID.randomUUID())) {
                assertNotFound(() -> submissionService.submit(id, createRequest(enrollmentId)), "assignmentId", id);
            }

            //2. 수강 중이 아니어도 같은 404인지 확인
            // 과제가 있는지를 수강 상태보다 먼저 확인한다
            when(enrollmentChecker.isOwnEnrolled(enrollmentId, CURRENT_USER_ID, classId)).thenReturn(false);
            assertNotFound(() -> submissionService.submit(otherClass, createRequest(enrollmentId)), "assignmentId",
                    otherClass);
        }

        @Test
        void 제출_권한이_없으면_입력_오류가_있어도_403이다() {
            //1. 제출 권한이 없는 사용자로 로그인
            loginWithout(Permissions.SUBMISSION_CREATE);

            //2. 요청이 올바르지 않아도 403인지 확인
            assertForbidden(() -> submissionService.submit(assignmentId, new SubmissionCreateRequest()),
                    Permissions.SUBMISSION_CREATE);
        }

        private void assertRejectedBody(Consumer<SubmissionCreateRequest> values, String field, ErrorCode reason) {
            SubmissionCreateRequest request = createRequest(enrollmentId);
            values.accept(request);
            assertViolation(() -> submissionService.submit(assignmentId, request), field, reason);
            verify(submissionMapper, never()).insert(any());
        }
    }

    @Nested
    @DisplayName("과제 재제출")
    class Resubmit {

        @Test
        void 채점_전의_제출물은_회차를_유지하고_이력_없이_덮어쓴다() {
            //1. 채점 전인 제출물을 내용만으로 재제출
            SubmissionEntity mine = mySubmission(SubmissionStatus.SUBMITTED);
            SubmissionResponse response = submissionService.resubmit(mine.getAssignmentId(), mine.getId(),
                    updateRequest());

            //2. 내용을 교체하고 누락된 파일을 제거했는지 확인
            verify(submissionMapper).update(mine, SubmissionStatus.SUBMITTED);
            assertThat(mine.getContent()).isEqualTo("새 내용");
            assertThat(mine.getFileUrl()).isNull();
            assertThat(mine.getFileName()).isNull();

            //3. 회차는 그대로이고 제출 일시가 갱신되었는지 확인
            assertThat(mine.getVersionNo()).isEqualTo(1);
            assertThat(mine.getSubmittedAt()).isAfter(SUBMITTED_AT);

            //4. 이력을 남기지 않고 변경된 제출물을 응답하는지 확인
            verify(submissionMapper, never()).insertHistory(any());
            assertThat(response.getSubmissionId()).isEqualTo(mine.getId());
            assertThat(response.getContent()).isEqualTo("새 내용");
            assertThat(response.getVersionNo()).isEqualTo(1);
        }

        @Test
        void 파일만으로_재제출하면_내용이_제거되고_새_경로에_저장된다() {
            //1. 파일만으로 재제출
            SubmissionEntity mine = mySubmission(SubmissionStatus.SUBMITTED);
            MultipartFile file = file("새 보고서.docx");
            SubmissionUpdateRequest request = new SubmissionUpdateRequest();
            request.setFile(file);
            submissionService.resubmit(mine.getAssignmentId(), mine.getId(), request);

            //2. 내용이 제거되고 새 파일이 이전과 다른 경로에 저장되었는지 확인
            assertThat(mine.getContent()).isNull();
            assertThat(mine.getFileName()).isEqualTo("새 보고서.docx");
            assertThat(mine.getFileUrl()).startsWith("submissions/").endsWith(".docx");
            verify(fileStorage).store(file, mine.getFileUrl());
        }

        @Test
        void 채점되었거나_반려된_제출물은_이전_제출물을_이력에_남기고_다음_회차의_제출_상태가_된다() {
            for (SubmissionStatus status : List.of(SubmissionStatus.GRADED, SubmissionStatus.REJECTED)) {
                //1. 채점된 제출물과 반려된 제출물을 차례로 재제출
                SubmissionEntity mine = mySubmission(status);
                SubmissionResponse response = submissionService.resubmit(mine.getAssignmentId(), mine.getId(),
                        updateRequest());

                //2. 채점 결과를 비우고 다음 회차의 제출 상태로 저장했는지 확인
                verify(submissionMapper).update(mine, status);
                assertThat(mine.getStatus()).isEqualTo(SubmissionStatus.SUBMITTED);
                assertThat(mine.getVersionNo()).isEqualTo(2);
                assertThat(mine.getScore()).isNull();
                assertThat(mine.getFeedback()).isNull();
                assertThat(mine.getGradedAt()).isNull();
                assertThat(mine.getGradedBy()).isNull();
                assertThat(response.getStatus()).isEqualTo(SubmissionStatus.SUBMITTED);
                assertThat(response.getVersionNo()).isEqualTo(2);
                assertThat(response.getScore()).isNull();

                //3. 이전 제출물의 모든 값이 이력에 남았는지 확인
                SubmissionHistoryEntity history = savedHistory(mine.getId());
                assertThat(history.getId()).isNotNull().isNotEqualTo(mine.getId());
                assertThat(history.getVersionNo()).isEqualTo(1);
                assertThat(history.getContent()).isEqualTo("이전 내용");
                assertThat(history.getFileUrl()).isEqualTo("submissions/old.pdf");
                assertThat(history.getFileName()).isEqualTo("이전.pdf");
                assertThat(history.getScore()).isEqualTo(80);
                assertThat(history.getFeedback()).isEqualTo("이전 피드백");
                assertThat(history.getStatus()).isEqualTo(status);
                assertThat(history.getSubmittedAt()).isEqualTo(SUBMITTED_AT);
                assertThat(history.getGradedAt()).isEqualTo(GRADED_AT);
                assertThat(history.getGradedBy()).isEqualTo(INSTRUCTOR_ID);
                assertThat(history.getArchivedAt()).isEqualTo(mine.getSubmittedAt());
            }
        }

        @Test
        void 재제출하면_그_수강_건의_수료_판정을_요청한다(ApplicationEvents events) {
            //1. 재제출한 뒤 그 수강 건의 이벤트가 한 번 발행되었는지 확인
            SubmissionEntity mine = mySubmission(SubmissionStatus.REJECTED);
            submissionService.resubmit(mine.getAssignmentId(), mine.getId(), updateRequest());
            assertJudgeRequested(events, mine.getEnrollmentId());
        }

        @Test
        void 내용이나_파일이_올바르지_않으면_재제출할_수_없다() {
            SubmissionEntity mine = mySubmission(SubmissionStatus.SUBMITTED);
            SubmissionUpdateRequest request = new SubmissionUpdateRequest();

            //1. 내용과 파일이 모두 누락된 경우 오류를 반환하는지 확인
            assertViolation(() -> submissionService.resubmit(mine.getAssignmentId(), mine.getId(), request),
                    "content", CommonErrorCode.COMMON_REQUIRED);

            //2. 허용하지 않는 확장자이면 오류를 반환하는지 확인
            request.setFile(file("실행.exe"));
            assertViolation(() -> submissionService.resubmit(mine.getAssignmentId(), mine.getId(), request), "file",
                    CommonErrorCode.COMMON_NOT_ALLOWED_VALUE);

            //3. 내용이 10,000자를 초과하면 입력 오류를 반환하는지 확인
            request.setFile(null);
            request.setContent("가".repeat(10_001));
            assertInvalid(() -> submissionService.resubmit(mine.getAssignmentId(), mine.getId(), request),
                    "resubmit.request.content");
            verify(submissionMapper, never()).update(any(), any());
        }

        @Test
        void 마감_일시가_지난_과제는_재제출할_수_없다() {
            //1. 마감 일시가 지난 과제를 재제출하면 오류를 반환하는지 확인
            SubmissionEntity mine = mySubmission(SubmissionStatus.REJECTED);
            assignmentMapper.selectById(mine.getAssignmentId()).setDueAt(PAST);
            assertRejected(() -> submissionService.resubmit(mine.getAssignmentId(), mine.getId(), updateRequest()),
                    AssignmentErrorCode.ASSIGNMENT_DUE_DATE_PASSED, "assignmentId", mine.getAssignmentId());
            verify(submissionMapper, never()).update(any(), any());
        }

        @Test
        void 수강_중이_아니면_재제출할_수_없다() {
            //1. 수료했거나 만료된 수강 건의 제출물이면 오류를 반환하는지 확인
            SubmissionEntity mine = mySubmission(SubmissionStatus.GRADED);
            when(enrollmentChecker.isOwnEnrolled(any(), any(), any())).thenReturn(false);
            assertRejected(() -> submissionService.resubmit(mine.getAssignmentId(), mine.getId(), updateRequest()),
                    EnrollmentErrorCode.ENROLLMENT_NOT_ENROLLED, "enrollmentId", mine.getEnrollmentId());
            verify(submissionMapper, never()).update(any(), any());
        }

        @Test
        void 조회한_뒤_다른_요청이_상태를_변경한_경우_이력도_파일도_남기지_않고_400이다(ApplicationEvents events) {
            //1. 저장되지 않으면 오류를 반환하는지 확인
            SubmissionEntity mine = mySubmission(SubmissionStatus.GRADED);
            when(submissionMapper.update(any(), any())).thenReturn(0);
            SubmissionUpdateRequest request = updateRequest();
            request.setFile(file("새 보고서.pdf"));
            assertRejected(() -> submissionService.resubmit(mine.getAssignmentId(), mine.getId(), request),
                    CommonErrorCode.COMMON_INVALID_STATE, "submissionId", mine.getId());

            //2. 이력과 파일을 남기거나 수료 판정을 요청하지 않았는지 확인
            verify(submissionMapper, never()).insertHistory(any());
            verify(fileStorage, never()).store(any(), any());
            assertThat(events.stream(LearningActivityEvent.class)).isEmpty();
        }

        @Test
        void 다른_사용자의_제출물은_담당자와_과정_총괄_관리자에게도_404이다() {
            //1. 과정 총괄 관리자가 다른 사용자의 제출물을 재제출하면 404인지 확인
            SubmissionEntity others = submission(staffClass(), SubmissionStatus.SUBMITTED);
            assertNotFound(
                    () -> submissionService.resubmit(others.getAssignmentId(), others.getId(), updateRequest()),
                    "submissionId", others.getId());

            //2. 그 차수의 담당자와 다른 학습자도 같은지 확인
            for (String role : List.of(Roles.COURSE_INSTRUCTOR, Roles.LEARNER)) {
                login(role);
                assertNotFound(
                        () -> submissionService.resubmit(others.getAssignmentId(), others.getId(), updateRequest()),
                        "submissionId", others.getId());
            }

            //3. 없는 제출물과 경로의 과제에 속하지 않는 제출물도 같은지 확인
            UUID missing = UUID.randomUUID();
            assertNotFound(() -> submissionService.resubmit(others.getAssignmentId(), missing, updateRequest()),
                    "submissionId", missing);
            SubmissionEntity mine = mySubmission(SubmissionStatus.SUBMITTED);
            assertNotFound(() -> submissionService.resubmit(UUID.randomUUID(), mine.getId(), updateRequest()),
                    "submissionId", mine.getId());
            verify(submissionMapper, never()).update(any(), any());
        }

        @Test
        void 재제출_권한이_없으면_403이다() {
            //1. 재제출 권한이 없는 사용자로 로그인
            SubmissionEntity mine = mySubmission(SubmissionStatus.SUBMITTED);
            loginWithout(Permissions.SUBMISSION_UPDATE);

            //2. 403인지 확인
            assertForbidden(() -> submissionService.resubmit(mine.getAssignmentId(), mine.getId(), updateRequest()),
                    Permissions.SUBMISSION_UPDATE);
        }

        /** 그 제출물의 이력으로 저장한 값 */
        private SubmissionHistoryEntity savedHistory(UUID submissionId) {
            ArgumentCaptor<SubmissionHistoryEntity> captor = ArgumentCaptor.forClass(SubmissionHistoryEntity.class);
            verify(submissionMapper, atLeastOnce()).insertHistory(captor.capture());
            List<SubmissionHistoryEntity> histories = captor.getAllValues().stream()
                    .filter(history -> history.getSubmissionId().equals(submissionId)).toList();
            assertThat(histories).hasSize(1);
            return histories.getFirst();
        }
    }

    @Nested
    @DisplayName("제출 이력 조회")
    class SearchHistories {

        @Test
        void 이전_제출물이_채점_결과와_함께_조회된다() {
            //1. 이력이 있는 본인의 제출물 준비
            SubmissionEntity mine = mySubmission(SubmissionStatus.SUBMITTED);
            SubmissionHistoryEntity history = history(mine.getId());
            when(submissionMapper.selectHistoriesBySubmissionId(mine.getId(), PageQuery.of(0, 20)))
                    .thenReturn(List.of(history));
            when(submissionMapper.selectHistoryCountBySubmissionId(mine.getId())).thenReturn(1L);

            //2. 이력 조회
            PageResponse<SubmissionHistoryResponse> response = submissionService
                    .searchHistories(mine.getAssignmentId(), mine.getId(), new SubmissionHistorySearchRequest());

            //3. 모든 항목과 전체 건수가 담겼는지 확인
            assertThat(response.getTotalElements()).isEqualTo(1);
            assertThat(response.getItems()).singleElement().satisfies(item -> {
                assertThat(item.getVersionNo()).isEqualTo(3);
                assertThat(item.getContent()).isEqualTo("이력 내용");
                assertThat(item.getFileUrl()).isEqualTo("submissions/history.pdf");
                assertThat(item.getFileName()).isEqualTo("이력.pdf");
                assertThat(item.getScore()).isEqualTo(40);
                assertThat(item.getFeedback()).isEqualTo("이력 피드백");
                assertThat(item.getStatus()).isEqualTo(SubmissionStatus.REJECTED);
                assertThat(item.getSubmittedAt()).isEqualTo(SUBMITTED_AT);
                assertThat(item.getGradedAt()).isEqualTo(GRADED_AT);
                assertThat(item.getArchivedAt()).isEqualTo(history.getArchivedAt());
            });
        }

        @Test
        void 이력이_없으면_빈_목록이다() {
            //1. 오류 없이 빈 목록과 0건인지 확인
            SubmissionEntity mine = mySubmission(SubmissionStatus.SUBMITTED);
            PageResponse<SubmissionHistoryResponse> response = submissionService
                    .searchHistories(mine.getAssignmentId(), mine.getId(), new SubmissionHistorySearchRequest());
            assertThat(response.getItems()).isEmpty();
            assertThat(response.getTotalElements()).isZero();
        }

        @Test
        void 페이지_단위로_조회한다() {
            //1. 세 번째 페이지를 10건씩 조회하면 그 페이지를 넘기는지 확인
            SubmissionEntity submission = submission(UUID.randomUUID(), SubmissionStatus.SUBMITTED);
            SubmissionHistorySearchRequest request = new SubmissionHistorySearchRequest();
            request.setPage(2);
            request.setSize(10);
            submissionService.searchHistories(submission.getAssignmentId(), submission.getId(), request);
            verify(submissionMapper).selectHistoriesBySubmissionId(submission.getId(), PageQuery.of(2, 10));
        }

        @Test
        void 페이지가_허용_범위_밖이면_오류를_반환한다() {
            //1. 페이지 번호가 음수이면 입력 오류를 반환하는지 확인
            UUID id = UUID.randomUUID();
            SubmissionHistorySearchRequest negative = new SubmissionHistorySearchRequest();
            negative.setPage(-1);
            assertInvalid(() -> submissionService.searchHistories(id, id, negative), "searchHistories.request.page");

            //2. 건수가 1~100을 벗어나면 입력 오류를 반환하는지 확인
            for (int size : new int[] { 0, 101 }) {
                SubmissionHistorySearchRequest request = new SubmissionHistorySearchRequest();
                request.setSize(size);
                assertInvalid(() -> submissionService.searchHistories(id, id, request),
                        "searchHistories.request.size");
            }
        }

        @Test
        void 조회할_수_없는_제출물의_이력은_없는_제출물과_같은_404이다() {
            //1. 범위 밖의 제출물과 없는 제출물이 같은 404인지 확인
            assertSubmissionNotFound((assignmentId, submissionId) -> submissionService.searchHistories(assignmentId,
                    submissionId, new SubmissionHistorySearchRequest()));
            verify(submissionMapper, never()).selectHistoriesBySubmissionId(any(), any());
        }

        @Test
        void 조회_권한이_없으면_403이다() {
            //1. 조회 권한이 없는 사용자로 로그인
            loginWithout(Permissions.SUBMISSION_READ);

            //2. 403인지 확인
            assertForbidden(() -> submissionService.searchHistories(UUID.randomUUID(), UUID.randomUUID(),
                    new SubmissionHistorySearchRequest()), Permissions.SUBMISSION_READ);
        }

        private static SubmissionHistoryEntity history(UUID submissionId) {
            SubmissionHistoryEntity history = new SubmissionHistoryEntity();
            history.setId(UUID.randomUUID());
            history.setSubmissionId(submissionId);
            history.setVersionNo(3);
            history.setContent("이력 내용");
            history.setFileUrl("submissions/history.pdf");
            history.setFileName("이력.pdf");
            history.setScore(40);
            history.setFeedback("이력 피드백");
            history.setStatus(SubmissionStatus.REJECTED);
            history.setSubmittedAt(SUBMITTED_AT);
            history.setGradedAt(GRADED_AT);
            history.setGradedBy(INSTRUCTOR_ID);
            return history;
        }
    }

    @Nested
    @DisplayName("과제 채점, 반려")
    class Grade {

        private UUID classId;
        private SubmissionEntity submission;

        @BeforeEach
        void 강사로_지정된_차수의_채점_전인_제출물이_있다() {
            login(Roles.COURSE_INSTRUCTOR);
            classId = UUID.randomUUID();
            when(classChecker.isInstructor(classId, CURRENT_USER_ID)).thenReturn(true);
            submission = submission(classId, SubmissionStatus.SUBMITTED);
        }

        @Test
        void 점수와_피드백으로_채점한다() {
            //1. 상태가 누락된 요청으로 채점
            SubmissionGradeRequest request = gradeRequest(90);
            request.setFeedback("잘했다");
            Instant before = Instant.now();
            SubmissionGradeResponse response = grade(request);

            //2. 채점 완료 상태와 채점자, 채점 일시로 저장했는지 확인
            verify(submissionMapper).updateGrade(submission);
            assertThat(submission.getStatus()).isEqualTo(SubmissionStatus.GRADED);
            assertThat(submission.getScore()).isEqualTo(90);
            assertThat(submission.getFeedback()).isEqualTo("잘했다");
            assertThat(submission.getGradedBy()).isEqualTo(CURRENT_USER_ID);
            assertThat(submission.getGradedAt()).isBetween(before, Instant.now());

            //3. 채점 결과를 응답하는지 확인
            assertThat(response.getSubmissionId()).isEqualTo(submission.getId());
            assertThat(response.getStatus()).isEqualTo(SubmissionStatus.GRADED);
            assertThat(response.getScore()).isEqualTo(90);
            assertThat(response.getGradedAt()).isEqualTo(submission.getGradedAt());
        }

        @Test
        void 제출물을_반려한다() {
            //1. 반려 상태로 저장하고 응답하는지 확인
            SubmissionGradeRequest request = gradeRequest(10);
            request.setFeedback("다시 제출한다");
            request.setStatus(SubmissionStatus.REJECTED);
            assertThat(grade(request).getStatus()).isEqualTo(SubmissionStatus.REJECTED);
            assertThat(submission.getStatus()).isEqualTo(SubmissionStatus.REJECTED);
            assertThat(submission.getScore()).isEqualTo(10);
            assertThat(submission.getFeedback()).isEqualTo("다시 제출한다");
            assertThat(submission.getGradedBy()).isEqualTo(CURRENT_USER_ID);
        }

        @Test
        void 채점과_반려_모두_그_수강_건의_수료_판정을_요청한다(ApplicationEvents events) {
            //1. 채점한 뒤 이벤트가 발행되었는지 확인
            grade(gradeRequest(90));
            assertJudgeRequested(events, submission.getEnrollmentId());

            //2. 반려한 뒤에도 발행되었는지 확인
            events.clear();
            SubmissionGradeRequest reject = gradeRequest(10);
            reject.setStatus(SubmissionStatus.REJECTED);
            grade(reject);
            assertJudgeRequested(events, submission.getEnrollmentId());
        }

        @Test
        void 다시_채점하면_이력_없이_요청한_값으로_덮어쓴다() {
            //1. 피드백이 있는 채점 완료 상태에서 피드백 없이 반려
            submission = submission(classId, SubmissionStatus.GRADED);
            SubmissionGradeRequest reject = gradeRequest(20);
            reject.setStatus(SubmissionStatus.REJECTED);
            grade(reject);
            assertThat(submission.getStatus()).isEqualTo(SubmissionStatus.REJECTED);
            assertThat(submission.getScore()).isEqualTo(20);
            assertThat(submission.getFeedback()).isNull();
            assertThat(submission.getGradedBy()).isEqualTo(CURRENT_USER_ID);

            //2. 반려된 제출물을 다시 채점 완료로 변경
            grade(gradeRequest(70));
            assertThat(submission.getStatus()).isEqualTo(SubmissionStatus.GRADED);
            assertThat(submission.getScore()).isEqualTo(70);

            //3. 이력을 남기지 않았는지 확인
            verify(submissionMapper, never()).insertHistory(any());
        }

        @Test
        void 점수가_0에서_만점을_벗어나면_채점할_수_없다() {
            //1. 점수가 누락되었거나 음수이면 입력 오류를 반환하는지 확인
            assertInvalid(() -> grade(gradeRequest(null)), "grade.request.score");
            assertInvalid(() -> grade(gradeRequest(-1)), "grade.request.score");

            //2. 과제의 만점을 초과하면 만점과 함께 오류를 반환하는지 확인
            assertThatThrownBy(() -> grade(gradeRequest(101))).isInstanceOfSatisfying(ApiException.class,
                    e -> assertThat(e.getViolations()).singleElement().satisfies(violation -> {
                        assertThat(violation.field()).isEqualTo("score");
                        assertThat(violation.reason()).isEqualTo(CommonErrorCode.COMMON_MAX);
                        assertThat(violation.params().get("value")).isEqualTo(100);
                    }));
            verify(submissionMapper, never()).updateGrade(any());

            //3. 0점과 만점으로는 채점되는지 확인
            assertThat(grade(gradeRequest(0)).getScore()).isZero();
            assertThat(grade(gradeRequest(100)).getScore()).isEqualTo(100);
        }

        @Test
        void 피드백이_2000자를_초과하거나_상태가_제출이면_채점할_수_없다() {
            //1. 피드백이 2,001자이면 입력 오류를 반환하는지 확인
            SubmissionGradeRequest request = gradeRequest(90);
            request.setFeedback("가".repeat(2_001));
            assertInvalid(() -> grade(request), "grade.request.feedback");

            //2. 상태가 제출이면 오류를 반환하는지 확인
            request.setFeedback("가".repeat(2_000));
            request.setStatus(SubmissionStatus.SUBMITTED);
            assertViolation(() -> grade(request), "status", CommonErrorCode.COMMON_NOT_ALLOWED_VALUE);
            verify(submissionMapper, never()).updateGrade(any());

            //3. 피드백이 2,000자이고 상태가 채점 완료이면 채점되는지 확인
            request.setStatus(SubmissionStatus.GRADED);
            assertThat(grade(request).getStatus()).isEqualTo(SubmissionStatus.GRADED);
        }

        @Test
        void 조회한_뒤_다른_요청이_재제출한_경우_400이다(ApplicationEvents events) {
            //1. 저장되지 않으면 오류를 반환하고 수료 판정을 요청하지 않는지 확인
            when(submissionMapper.updateGrade(any())).thenReturn(0);
            assertRejected(() -> grade(gradeRequest(90)), CommonErrorCode.COMMON_INVALID_STATE, "submissionId",
                    submission.getId());
            assertThat(events.stream(LearningActivityEvent.class)).isEmpty();
        }

        @Test
        void 강사로_지정되지_않은_차수의_과제는_없는_과제와_같은_404이다() {
            //1. 운영자로만 지정된 차수와 다른 강사의 차수의 과제가 404인지 확인
            UUID operating = staffClass();
            when(classChecker.isOperator(operating, CURRENT_USER_ID)).thenReturn(true);
            SubmissionEntity operated = submission(operating, SubmissionStatus.SUBMITTED);
            SubmissionEntity others = submission(UUID.randomUUID(), SubmissionStatus.SUBMITTED);
            for (SubmissionEntity target : List.of(operated, others)) {
                assertNotFound(
                        () -> submissionService.grade(target.getAssignmentId(), target.getId(), gradeRequest(90)),
                        "assignmentId", target.getAssignmentId());
            }

            //2. 없는 과제도 같은지 확인
            UUID missing = UUID.randomUUID();
            assertNotFound(() -> submissionService.grade(missing, submission.getId(), gradeRequest(90)),
                    "assignmentId", missing);

            //3. 강사로 지정되지 않은 과정 총괄 관리자도 채점할 수 없는지 확인
            login(Roles.COURSE_MANAGER);
            assertNotFound(
                    () -> submissionService.grade(others.getAssignmentId(), others.getId(), gradeRequest(90)),
                    "assignmentId", others.getAssignmentId());
            verify(submissionMapper, never()).updateGrade(any());
        }

        @Test
        void 없는_제출물과_경로의_과제에_속하지_않는_제출물은_404이다() {
            //1. 담당하는 차수의 다른 과제의 제출물과 없는 제출물이 같은 404인지 확인
            UUID other = submission(classId, SubmissionStatus.SUBMITTED).getId();
            for (UUID submissionId : List.of(other, UUID.randomUUID())) {
                assertNotFound(() -> submissionService.grade(submission.getAssignmentId(), submissionId,
                        gradeRequest(90)), "submissionId", submissionId);
            }
            verify(submissionMapper, never()).updateGrade(any());
        }

        @Test
        void 채점_권한이_없으면_403이다() {
            //1. 채점 권한이 없는 사용자로 로그인
            loginWithout(Permissions.SUBMISSION_GRADE);

            //2. 강사로 지정되어 있어도 403인지 확인
            assertForbidden(() -> grade(gradeRequest(90)), Permissions.SUBMISSION_GRADE);
        }

        private SubmissionGradeResponse grade(SubmissionGradeRequest request) {
            return submissionService.grade(submission.getAssignmentId(), submission.getId(), request);
        }
    }

    /** 담당자로 로그인해 담당하지 않는 차수의 과제와 없는 과제가 같은 404인지 확인한다. */
    private void assertAssignmentNotFound(Consumer<UUID> call) {
        login(Roles.COURSE_INSTRUCTOR);
        UUID others = assignment(UUID.randomUUID()).getId();
        for (UUID assignmentId : List.of(others, UUID.randomUUID())) {
            assertNotFound(() -> call.accept(assignmentId), "assignmentId", assignmentId);
        }
    }

    /** 학습자와 담당자에게 범위 밖의 제출물과 없는 제출물이 같은 404인지 확인한다. */
    private void assertSubmissionNotFound(BiConsumer<UUID, UUID> call) {
        SubmissionEntity others = submission(UUID.randomUUID(), SubmissionStatus.SUBMITTED);
        for (String role : List.of(Roles.LEARNER, Roles.COURSE_OPERATOR, Roles.COURSE_INSTRUCTOR)) {
            login(role);
            for (UUID submissionId : List.of(others.getId(), UUID.randomUUID())) {
                assertNotFound(() -> call.accept(others.getAssignmentId(), submissionId), "submissionId",
                        submissionId);
            }
        }
    }

    private static void assertJudgeRequested(ApplicationEvents events, UUID enrollmentId) {
        assertThat(events.stream(LearningActivityEvent.class)).extracting(LearningActivityEvent::getEnrollmentId)
                .containsExactly(enrollmentId);
    }

    private static void assertNotFound(ThrowingCallable call, String idName, UUID id) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ApiException.class, e -> {
            assertThat(e.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
            assertThat(e.getDetails()).containsExactly(Map.entry(idName, id));
        });
    }

    private static void assertRejected(ThrowingCallable call, ErrorCode code, String idName, UUID id) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ApiException.class, e -> {
            assertThat(e.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
            assertThat(e.getCode()).isEqualTo(code);
            assertThat(e.getDetails()).containsEntry(idName, id);
        });
    }

    /** Service의 본문이 반환하는 검증 오류를 확인한다. */
    private static void assertViolation(ThrowingCallable call, String field, ErrorCode reason) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ApiException.class, e -> {
            assertThat(e.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
            assertThat(e.getCode()).isEqualTo(CommonErrorCode.COMMON_VALIDATION_FAILED);
            assertThat(e.getViolations()).extracting(v -> v.field(), v -> v.reason())
                    .containsExactly(tuple(field, reason));
        });
    }

    private static void assertInvalid(ThrowingCallable call, String... paths) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ConstraintViolationException.class,
                e -> assertThat(e.getConstraintViolations()).extracting(v -> v.getPropertyPath().toString())
                        .containsExactlyInAnyOrder(paths));
    }

    private static void assertForbidden(ThrowingCallable call, String permission) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ApiException.class, e -> {
            assertThat(e.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
            assertThat(e.getCode()).isEqualTo(CommonErrorCode.COMMON_FORBIDDEN);
            assertThat(e.getDetails()).containsEntry("permission", permission);
        });
    }

    /** 목록 조회로 매퍼에 넘어간 조회 조건 */
    private SubmissionQueryCriteria selectedCriteria() {
        ArgumentCaptor<SubmissionQueryCriteria> captor = ArgumentCaptor.forClass(SubmissionQueryCriteria.class);
        verify(submissionMapper).selectList(captor.capture());
        return captor.getValue();
    }

    /** 처음 제출하여 저장한 제출물 */
    private SubmissionEntity savedSubmission() {
        ArgumentCaptor<SubmissionEntity> captor = ArgumentCaptor.forClass(SubmissionEntity.class);
        verify(submissionMapper).insert(captor.capture());
        return captor.getValue();
    }

    private static MultipartFile file(String name) {
        return new MockMultipartFile("file", name, "application/octet-stream", new byte[] { 1, 2, 3 });
    }

    private static SubmissionCreateRequest createRequest(UUID enrollmentId) {
        SubmissionCreateRequest request = new SubmissionCreateRequest();
        request.setEnrollmentId(enrollmentId);
        request.setContent("제출 내용");
        return request;
    }

    private static SubmissionUpdateRequest updateRequest() {
        SubmissionUpdateRequest request = new SubmissionUpdateRequest();
        request.setContent("새 내용");
        return request;
    }

    private static SubmissionGradeRequest gradeRequest(Integer score) {
        SubmissionGradeRequest request = new SubmissionGradeRequest();
        request.setScore(score);
        return request;
    }

    private static SubmissionOverviewEntity overview(String userName, SubmissionStatus status, Integer score,
            Instant gradedAt) {
        SubmissionOverviewEntity submission = new SubmissionOverviewEntity();
        submission.setId(UUID.randomUUID());
        submission.setEnrollmentId(UUID.randomUUID());
        submission.setUserName(userName);
        submission.setStatus(status);
        submission.setScore(score);
        submission.setVersionNo(2);
        submission.setSubmittedAt(SUBMITTED_AT);
        submission.setGradedAt(gradedAt);
        return submission;
    }

    /** 매퍼가 반환할 만점이 100점이고 마감 전인 과제 */
    private AssignmentEntity assignment(UUID classId) {
        AssignmentEntity assignment = new AssignmentEntity();
        assignment.setId(UUID.randomUUID());
        assignment.setClassId(classId);
        assignment.setTitle("과제");
        assignment.setDueAt(DUE_AT);
        assignment.setMaxScore(100);
        assignment.setRequired(true);
        when(assignmentMapper.selectById(assignment.getId())).thenReturn(assignment);
        return assignment;
    }

    /** 이 과제가 이 수강 건의 차수에 속하게 한다. */
    private void enrolledAssignment(UUID assignmentId, UUID enrollmentId) {
        AssignmentEntity assignment = assignmentMapper.selectById(assignmentId);
        when(assignmentMapper.selectByIdAndEnrollmentId(assignmentId, enrollmentId)).thenReturn(assignment);
    }

    /** 현재 사용자가 이 차수를 수강 중인 수강 건 */
    private UUID myEnrollment(UUID classId) {
        UUID enrollmentId = UUID.randomUUID();
        when(enrollmentChecker.isOwner(enrollmentId, CURRENT_USER_ID)).thenReturn(true);
        when(enrollmentChecker.isOwnEnrolled(enrollmentId, CURRENT_USER_ID, classId)).thenReturn(true);
        return enrollmentId;
    }

    /** 학습자로 로그인하고 수강 중인 차수의 과제에 제출한 본인의 제출물을 준비한다. */
    private SubmissionEntity mySubmission(SubmissionStatus status) {
        login(Roles.LEARNER);
        UUID classId = UUID.randomUUID();
        SubmissionEntity submission = submission(classId, status);
        submission.setEnrollmentId(myEnrollment(classId));
        return submission;
    }

    /** 매퍼가 반환할 다른 사용자의 1회차 제출물. 새 과제에 속하며, 제출 상태가 아니면 채점 결과가 있다. */
    private SubmissionEntity submission(UUID classId, SubmissionStatus status) {
        SubmissionEntity submission = new SubmissionEntity();
        submission.setId(UUID.randomUUID());
        submission.setAssignmentId(assignment(classId).getId());
        submission.setClassId(classId);
        submission.setEnrollmentId(UUID.randomUUID());
        submission.setUserName("김학습");
        submission.setContent("이전 내용");
        submission.setFileUrl("submissions/old.pdf");
        submission.setFileName("이전.pdf");
        submission.setStatus(status);
        submission.setVersionNo(1);
        submission.setSubmittedAt(SUBMITTED_AT);
        submission.setUpdatedAt(SUBMITTED_AT);
        if (status != SubmissionStatus.SUBMITTED) {
            submission.setScore(80);
            submission.setFeedback("이전 피드백");
            submission.setGradedAt(GRADED_AT);
            submission.setGradedBy(INSTRUCTOR_ID);
        }
        when(submissionMapper.selectById(submission.getId())).thenReturn(submission);
        return submission;
    }

    /** 현재 사용자가 담당자(운영자 또는 강사)로 지정된 차수 */
    private UUID staffClass() {
        UUID classId = UUID.randomUUID();
        when(classChecker.isStaff(classId, CURRENT_USER_ID)).thenReturn(true);
        return classId;
    }

    /** 제출의 모든 권한을 가진 사용자로 로그인한다. 역할은 다룰 수 있는 범위만 정한다. */
    private static void login(String role) {
        login(role, PERMISSIONS);
    }

    /** 그 권한만 없는 과정 총괄 관리자로 로그인한다. */
    private static void loginWithout(String permission) {
        Set<String> permissions = new HashSet<>(PERMISSIONS);
        permissions.remove(permission);
        login(Roles.COURSE_MANAGER, permissions);
    }

    private static void login(String role, Set<String> permissions) {
        CurrentUser user = new CurrentUser(CURRENT_USER_ID, "tester", List.of(), Map.of(role, permissions));
        SecurityContextHolder.getContext().setAuthentication(AuthContextLoader.authenticationOf(user));
    }
}
