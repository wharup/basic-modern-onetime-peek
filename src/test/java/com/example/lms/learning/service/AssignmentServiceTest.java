package com.example.lms.learning.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;
import java.util.UUID;
import java.util.function.Consumer;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import com.example.lms.ServiceTestConfig;
import com.example.lms.SystemRunnerTestConfig;
import com.example.lms.classes.service.ClassChecker;
import com.example.lms.classes.service.ClassService;
import com.example.lms.classes.service.dto.ClassResponse;
import com.example.lms.common.error.ApiException;
import com.example.lms.common.error.CommonErrorCode;
import com.example.lms.course.service.CourseService;
import com.example.lms.course.service.dto.CourseAssignmentResponse;
import com.example.lms.course.service.dto.CourseResponse;
import com.example.lms.learning.repository.AssignmentMapper;
import com.example.lms.learning.repository.SubmissionMapper;
import com.example.lms.learning.repository.dto.AssignmentEntity;
import com.example.lms.learning.repository.dto.AssignmentOverviewEntity;
import com.example.lms.learning.repository.dto.AssignmentScoreEntity;
import com.example.lms.learning.repository.dto.SubmissionStatus;
import com.example.lms.learning.service.dto.AssignmentCreateRequest;
import com.example.lms.learning.service.dto.AssignmentCreateResponse;
import com.example.lms.learning.service.dto.AssignmentResponse;
import com.example.lms.learning.service.dto.AssignmentScoreResponse;
import com.example.lms.learning.service.dto.AssignmentUpdateRequest;
import com.example.lms.learning.service.dto.MySubmissionResponse;
import com.example.lms.security.AuthContextLoader;
import com.example.lms.security.CurrentUser;
import com.example.lms.security.Permissions;
import com.example.lms.security.Roles;
import com.example.lms.security.SystemRunner;

import jakarta.validation.ConstraintViolationException;

/**
 * 과제의 기능을 유스케이스별로 묶어 확인한다. 매퍼와 다른 모듈의 Service, Checker는 목으로 대체하고, Service가 매퍼에 무엇을 넘기고 응답에
 * 무엇을 담는지를 확인한다. 과제의 순서, 제출 건수, 학습자의 수강 건을 읽는 SQL은 {@code AssignmentMapperTest}가
 * 확인한다. 권한 확인, 검증, 접근 판단도 실제로 동작한다({@link ServiceTestConfig}).
 */
@SpringJUnitConfig({ServiceTestConfig.class, SystemRunnerTestConfig.class, AssignmentService.class,
        AssignmentAccessChecker.class})
class AssignmentServiceTest {

    private static final UUID CURRENT_USER_ID = UUID.fromString("019b0000-0000-7000-8000-000000000001");
    private static final Instant DUE_AT = Instant.parse("2099-03-31T14:59:59Z");

    private static final Set<String> PERMISSIONS = Set.of(Permissions.ASSIGNMENT_READ, Permissions.ASSIGNMENT_CREATE,
            Permissions.ASSIGNMENT_UPDATE, Permissions.ASSIGNMENT_DELETE, Permissions.CLASS_CREATE);

    @Autowired
    private SystemRunner systemRunner;

    @Autowired
    private AssignmentService assignmentService;

    @MockitoBean
    private AssignmentMapper assignmentMapper;

    @MockitoBean
    private SubmissionMapper submissionMapper;

    @MockitoBean
    private ClassService classService;

    @MockitoBean
    private ClassChecker classChecker;

    @MockitoBean
    private CourseService courseService;

    @BeforeEach
    void 과정_총괄_관리자이고_저장은_성공한다() {
        login(Roles.COURSE_MANAGER);
        when(assignmentMapper.update(any())).thenReturn(1);
        when(assignmentMapper.delete(any())).thenReturn(1);
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void ID가_null이면_입력_오류를_반환한다() {
        //1. ID에 null을 넘기면 그 파라미터의 입력 오류를 반환하는지 확인
        UUID id = UUID.randomUUID();
        assertInvalid(() -> assignmentService.search(null), "search.classId");
        assertInvalid(() -> assignmentService.create(null, createRequest()), "create.classId");
        assertInvalid(() -> assignmentService.update(null, updateRequest()), "update.assignmentId");
        assertInvalid(() -> assignmentService.delete(null), "delete.assignmentId");
        assertInvalid(() -> assignmentService.copyFromCourse(null, id), "copyFromCourse.classId");
        assertInvalid(() -> assignmentService.copyFromCourse(id, null), "copyFromCourse.courseId");

        //2. 시스템 처리도 같은지 확인
        systemRunner.run(() -> assertInvalid(() -> assignmentService.searchRequiredScores(null),
                "searchRequiredScores.enrollmentId"));
    }

    @Nested
    @DisplayName("과제 목록 조회")
    class Search {

        private final UUID classId = UUID.randomUUID();
        private final UUID enrollmentId = UUID.randomUUID();

        @Test
        void 학습자에게_과제와_내_제출의_상태와_점수가_조회된다() {
            //1. 이 차수의 수강 건이 있는 학습자와 채점된 과제, 채점 전인 과제, 제출하지 않은 과제 준비
            learning();
            AssignmentOverviewEntity graded = overview("채점된 과제", SubmissionStatus.GRADED, 90);
            AssignmentOverviewEntity submitted = overview("채점 전인 과제", SubmissionStatus.SUBMITTED, null);
            AssignmentOverviewEntity none = overview("제출하지 않은 과제", null, null);
            when(assignmentMapper.selectListByClassId(classId, enrollmentId))
                    .thenReturn(List.of(graded, submitted, none));

            //2. 목록 조회
            List<AssignmentResponse> response = assignmentService.search(classId);

            //3. 과제의 정보가 매퍼가 조회한 순서대로 담겼는지 확인
            assertThat(response)
                    .extracting(AssignmentResponse::getId, AssignmentResponse::getClassId,
                            AssignmentResponse::getTitle, AssignmentResponse::getDescription,
                            AssignmentResponse::getDueAt, AssignmentResponse::getMaxScore,
                            AssignmentResponse::isRequired)
                    .containsExactly(tuple(graded.getId(), classId, "채점된 과제", "설명", DUE_AT, 100, true),
                            tuple(submitted.getId(), classId, "채점 전인 과제", "설명", DUE_AT, 100, true),
                            tuple(none.getId(), classId, "제출하지 않은 과제", "설명", DUE_AT, 100, true));

            //4. 제출한 과제에만 내 제출이 담겼는지 확인
            assertThat(response.subList(0, 2)).extracting(AssignmentResponse::getMySubmission)
                    .extracting(MySubmissionResponse::getSubmissionId, MySubmissionResponse::getStatus,
                            MySubmissionResponse::getScore)
                    .containsExactly(tuple(graded.getMySubmissionId(), SubmissionStatus.GRADED, 90),
                            tuple(submitted.getMySubmissionId(), SubmissionStatus.SUBMITTED, null));
            assertThat(response.get(2).getMySubmission()).isNull();
        }

        @Test
        void 학습자에게는_본인의_제출_건수만_응답한다() {
            //1. 모든 수강생의 제출이 각각 7건인, 본인이 제출한 과제와 제출하지 않은 과제 준비
            learning();
            AssignmentOverviewEntity submitted = overview("제출한 과제", SubmissionStatus.SUBMITTED, null);
            AssignmentOverviewEntity none = overview("제출하지 않은 과제", null, null);
            submitted.setSubmissionCount(7);
            none.setSubmissionCount(7);
            when(assignmentMapper.selectListByClassId(classId, enrollmentId)).thenReturn(List.of(submitted, none));

            //2. 본인의 제출 건수가 담겼는지 확인
            assertThat(assignmentService.search(classId)).extracting(AssignmentResponse::getSubmissionCount)
                    .containsExactly(1L, 0L);
        }

        @Test
        void 담당자와_과정_총괄_관리자에게는_모든_수강생의_제출_건수와_함께_조회된다() {
            //1. 제출이 7건인 과제 준비
            AssignmentOverviewEntity assignment = overview("과제", null, null);
            assignment.setSubmissionCount(7);
            when(assignmentMapper.selectListByClassId(classId, null)).thenReturn(List.of(assignment));

            //2. 과정 총괄 관리자에게 담당하지 않는 차수의 과제가 조회되는지 확인
            assertThat(assignmentService.search(classId)).singleElement().satisfies(response -> {
                assertThat(response.getSubmissionCount()).isEqualTo(7);
                assertThat(response.getMySubmission()).isNull();
            });

            //3. 운영자나 강사로 지정된 차수의 과제도 같은지 확인
            login(Roles.COURSE_INSTRUCTOR);
            when(classChecker.isStaff(classId, CURRENT_USER_ID)).thenReturn(true);
            assertThat(assignmentService.search(classId)).singleElement().satisfies(response -> {
                assertThat(response.getSubmissionCount()).isEqualTo(7);
                assertThat(response.getMySubmission()).isNull();
            });
        }

        @Test
        void 과제가_없으면_빈_목록이다() {
            //1. 과제가 없는 차수가 오류 없이 조회되는지 확인
            learning();
            assertThat(assignmentService.search(classId)).isEmpty();
        }

        @Test
        void 담당자도_아니고_수강_중이거나_수료한_수강_건도_없으면_차수의_404이다() {
            //1. 담당하지도 수강하지도 않는 사용자로 조회
            login(Roles.COURSE_OPERATOR);
            assertNotFound(() -> assignmentService.search(classId), "classId", classId);

            //2. 과제를 읽지 않았는지 확인
            verify(assignmentMapper, never()).selectListByClassId(any(), any());
        }

        @Test
        void 조회_권한이_없으면_403이다() {
            //1. 조회 권한이 없는 사용자로 로그인
            loginWithout(Permissions.ASSIGNMENT_READ);

            //2. 403인지 확인
            assertForbidden(() -> assignmentService.search(classId), Permissions.ASSIGNMENT_READ);
        }

        /** 이 차수의 수강 건이 있는 학습자로 로그인한다. */
        private void learning() {
            login(Roles.LEARNER);
            when(assignmentMapper.selectLearningEnrollmentId(classId, CURRENT_USER_ID)).thenReturn(enrollmentId);
        }

        /** @param status 내 제출의 상태. null이면 제출하지 않은 과제이다 */
        private AssignmentOverviewEntity overview(String title, SubmissionStatus status, Integer score) {
            AssignmentOverviewEntity assignment = new AssignmentOverviewEntity();
            assignment.setId(UUID.randomUUID());
            assignment.setClassId(classId);
            assignment.setTitle(title);
            assignment.setDescription("설명");
            assignment.setDueAt(DUE_AT);
            assignment.setMaxScore(100);
            assignment.setRequired(true);
            assignment.setMySubmissionId(status == null ? null : UUID.randomUUID());
            assignment.setMySubmissionStatus(status);
            assignment.setMySubmissionScore(score);
            return assignment;
        }
    }

    @Nested
    @DisplayName("과제 등록")
    class Create {

        @Test
        void 운영자는_운영하는_차수에_과제를_등록한다() {
            //1. 운영하는 차수에 앞뒤 공백이 있는 제목으로 등록
            UUID classId = operatingClass();
            AssignmentCreateRequest request = createRequest();
            request.setTitle("  1주차 과제  ");
            request.setMaxScore(50);
            request.setRequired(false);
            Instant before = Instant.now();
            AssignmentCreateResponse response = assignmentService.create(classId, request);

            //2. 요청한 값으로 저장하고 그 과제의 ID를 응답하는지 확인
            AssignmentEntity saved = savedAssignment();
            assertThat(response.getAssignmentId()).isEqualTo(saved.getId());
            assertThat(saved.getClassId()).isEqualTo(classId);
            assertThat(saved.getTitle()).isEqualTo("1주차 과제");
            assertThat(saved.getDescription()).isEqualTo("설명");
            assertThat(saved.getDueAt()).isEqualTo(DUE_AT);
            assertThat(saved.getMaxScore()).isEqualTo(50);
            assertThat(saved.isRequired()).isFalse();

            //3. ID를 생성하고 등록 일시와 수정 일시에 같은 시각을 넣었는지 확인
            assertThat(saved.getId()).isNotNull();
            assertThat(saved.getCreatedAt()).isBetween(before, Instant.now());
            assertThat(saved.getUpdatedAt()).isEqualTo(saved.getCreatedAt());
        }

        @Test
        void 과정_총괄_관리자는_운영하지_않는_차수에도_등록한다() {
            //1. 운영하지 않는 차수에 등록되는지 확인
            UUID classId = UUID.randomUUID();
            assignmentService.create(classId, createRequest());
            assertThat(savedAssignment().getClassId()).isEqualTo(classId);
        }

        @Test
        void 운영자로_지정되지_않은_차수는_404이다() {
            //1. 강사로만 지정된 차수에 등록하면 404인지 확인
            login(Roles.COURSE_OPERATOR);
            UUID teaching = teachingClass();
            assertNotFound(() -> assignmentService.create(teaching, createRequest()), "classId", teaching);

            //2. 다른 운영자의 차수와 없는 차수도 같은 응답인지 확인
            UUID others = UUID.randomUUID();
            assertNotFound(() -> assignmentService.create(others, createRequest()), "classId", others);
            verify(assignmentMapper, never()).insert(any());
        }

        @Test
        void 필수_항목이_누락된_경우_등록할_수_없다() {
            //1. 빈 요청이면 필수 항목마다 입력 오류를 반환하는지 확인
            UUID classId = UUID.randomUUID();
            assertInvalid(() -> assignmentService.create(classId, new AssignmentCreateRequest()),
                    "create.request.title", "create.request.description", "create.request.dueAt",
                    "create.request.maxScore");

            //2. 제목과 설명이 공백뿐이어도 같은지 확인
            assertInvalid(() -> create(r -> {
                r.setTitle(" ");
                r.setDescription(" ");
            }), "create.request.title", "create.request.description");
            verify(assignmentMapper, never()).insert(any());
        }

        @Test
        void 제목이나_설명이_길이_제한을_초과하면_등록할_수_없다() {
            //1. 200자와 10,000자를 초과하면 입력 오류를 반환하는지 확인
            assertInvalid(() -> create(r -> r.setTitle("가".repeat(201))), "create.request.title");
            assertInvalid(() -> create(r -> r.setDescription("가".repeat(10_001))), "create.request.description");

            //2. 제한과 같은 길이는 등록되는지 확인
            create(r -> {
                r.setTitle("가".repeat(200));
                r.setDescription("가".repeat(10_000));
            });
            verify(assignmentMapper).insert(any());
        }

        @Test
        void 만점이_1에서_1000을_벗어나면_등록할_수_없다() {
            //1. 0점과 1001점이면 입력 오류를 반환하는지 확인
            assertInvalid(() -> create(r -> r.setMaxScore(0)), "create.request.maxScore");
            assertInvalid(() -> create(r -> r.setMaxScore(1_001)), "create.request.maxScore");

            //2. 1점과 1000점은 등록되는지 확인
            create(r -> r.setMaxScore(1));
            create(r -> r.setMaxScore(1_000));
            verify(assignmentMapper, times(2)).insert(any());
        }

        @Test
        void 마감_일시가_현재_이후가_아니면_등록할_수_없다() {
            //1. 이미 지난 일시로 등록하면 마감 일시의 입력 오류를 반환하는지 확인
            Instant past = Instant.now().minusSeconds(1);
            assertThatThrownBy(() -> create(r -> r.setDueAt(past))).isInstanceOfSatisfying(ApiException.class, e -> {
                assertThat(e.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                assertThat(e.getCode()).isEqualTo(CommonErrorCode.COMMON_VALIDATION_FAILED);
                assertThat(e.getViolations())
                        .extracting(v -> v.field(), v -> v.value(), v -> v.reason())
                        .containsExactly(tuple("dueAt", past, CommonErrorCode.COMMON_NOT_ALLOWED_VALUE));
            });
            verify(assignmentMapper, never()).insert(any());
        }

        @Test
        void 등록_권한이_없으면_입력_오류가_있어도_403이다() {
            //1. 등록 권한이 없는 사용자로 로그인
            loginWithout(Permissions.ASSIGNMENT_CREATE);

            //2. 요청이 올바르지 않아도 403인지 확인
            assertForbidden(() -> assignmentService.create(UUID.randomUUID(), new AssignmentCreateRequest()),
                    Permissions.ASSIGNMENT_CREATE);
        }

        private void create(Consumer<AssignmentCreateRequest> values) {
            AssignmentCreateRequest request = createRequest();
            values.accept(request);
            assignmentService.create(UUID.randomUUID(), request);
        }
    }

    @Nested
    @DisplayName("과제 수정")
    class Update {

        @Test
        void 운영자는_운영하는_차수의_과제의_모든_항목을_교체한다() {
            //1. 운영하는 차수의 과제를 모든 항목을 변경하여 수정
            AssignmentEntity assignment = assignment(operatingClass());
            Instant updatedAt = assignment.getUpdatedAt();
            AssignmentUpdateRequest request = updateRequest();
            request.setTitle("  수정한 제목  ");
            request.setDescription("수정한 설명");
            request.setDueAt(DUE_AT.minus(Duration.ofDays(1)));
            request.setMaxScore(50);
            request.setRequired(false);
            AssignmentResponse response = assignmentService.update(assignment.getId(), request);

            //2. 요청한 값과 수정 일시로 저장했는지 확인
            // 제출물이 없으므로 만점을 변경하고 마감 일시를 앞당길 수 있다
            verify(assignmentMapper).update(assignment);
            assertThat(assignment.getTitle()).isEqualTo("수정한 제목");
            assertThat(assignment.getDescription()).isEqualTo("수정한 설명");
            assertThat(assignment.getDueAt()).isEqualTo(DUE_AT.minus(Duration.ofDays(1)));
            assertThat(assignment.getMaxScore()).isEqualTo(50);
            assertThat(assignment.isRequired()).isFalse();
            assertThat(assignment.getUpdatedAt()).isAfter(updatedAt);

            //3. 변경된 과제가 응답에 담겼는지 확인
            assertThat(response.getId()).isEqualTo(assignment.getId());
            assertThat(response.getClassId()).isEqualTo(assignment.getClassId());
            assertThat(response.getTitle()).isEqualTo("수정한 제목");
            assertThat(response.getDescription()).isEqualTo("수정한 설명");
            assertThat(response.getDueAt()).isEqualTo(DUE_AT.minus(Duration.ofDays(1)));
            assertThat(response.getMaxScore()).isEqualTo(50);
            assertThat(response.isRequired()).isFalse();
            assertThat(response.getSubmissionCount()).isZero();
        }

        @Test
        void 제출물이_있는_과제는_만점을_그대로_두고_마감_일시를_연장한다() {
            //1. 제출물이 있는 과제의 마감 일시를 하루 연장
            AssignmentEntity assignment = submittedAssignment();
            Instant extended = DUE_AT.plus(Duration.ofDays(1));
            AssignmentUpdateRequest request = updateRequest();
            request.setTitle("수정한 제목");
            request.setDueAt(extended);
            AssignmentResponse response = assignmentService.update(assignment.getId(), request);

            //2. 연장한 일시로 저장하고 제출 건수와 함께 응답하는지 확인
            verify(assignmentMapper).update(assignment);
            assertThat(assignment.getDueAt()).isEqualTo(extended);
            assertThat(response.getSubmissionCount()).isEqualTo(3);
        }

        @Test
        void 제출물이_있어도_마감_일시가_그대로이면_다른_항목을_수정한다() {
            //1. 제출물이 있는 과제의 설명만 변경되는지 확인
            AssignmentEntity assignment = submittedAssignment();
            AssignmentUpdateRequest request = updateRequest();
            request.setDescription("수정한 설명");
            assignmentService.update(assignment.getId(), request);
            verify(assignmentMapper).update(assignment);
            assertThat(assignment.getDescription()).isEqualTo("수정한 설명");
        }

        @Test
        void 마감_일시가_지난_과제의_제목과_설명을_수정한다() {
            //1. 마감 일시가 지난 과제 준비
            AssignmentEntity assignment = submittedAssignment();
            Instant past = Instant.parse("2020-01-01T00:00:00Z");
            assignment.setDueAt(past);

            //2. 마감 일시를 그대로 두고 제목을 수정하면 저장되는지 확인
            AssignmentUpdateRequest request = updateRequest();
            request.setTitle("수정한 제목");
            request.setDueAt(past);
            assignmentService.update(assignment.getId(), request);
            verify(assignmentMapper).update(assignment);
            assertThat(assignment.getTitle()).isEqualTo("수정한 제목");
        }

        @Test
        void 제출물이_있는_과제의_만점은_변경할_수_없다() {
            //1. 만점을 높이거나 낮추면 오류를 반환하는지 확인
            UUID assignmentId = submittedAssignment().getId();
            for (int maxScore : new int[] { 99, 101 }) {
                AssignmentUpdateRequest request = updateRequest();
                request.setMaxScore(maxScore);
                assertInvalidState(() -> assignmentService.update(assignmentId, request), assignmentId);
            }
            verify(assignmentMapper, never()).update(any());
        }

        @Test
        void 제출물이_있는_과제의_마감_일시는_앞당길_수_없다() {
            //1. 마감 일시를 1초 앞당기면 오류를 반환하는지 확인
            UUID assignmentId = submittedAssignment().getId();
            AssignmentUpdateRequest request = updateRequest();
            request.setDueAt(DUE_AT.minusSeconds(1));
            assertInvalidState(() -> assignmentService.update(assignmentId, request), assignmentId);
            verify(assignmentMapper, never()).update(any());
        }

        @Test
        void 입력값이_허용_범위를_벗어나면_수정할_수_없다() {
            //1. 빈 요청이면 필수 항목마다 입력 오류를 반환하는지 확인
            UUID assignmentId = assignment(UUID.randomUUID()).getId();
            assertInvalid(() -> assignmentService.update(assignmentId, new AssignmentUpdateRequest()),
                    "update.request.title", "update.request.description", "update.request.dueAt",
                    "update.request.maxScore");

            //2. 제목과 설명의 길이, 만점의 범위를 벗어나도 같은지 확인
            AssignmentUpdateRequest over = updateRequest();
            over.setTitle("가".repeat(201));
            over.setDescription("가".repeat(10_001));
            over.setMaxScore(1_001);
            assertInvalid(() -> assignmentService.update(assignmentId, over), "update.request.title",
                    "update.request.description", "update.request.maxScore");
            AssignmentUpdateRequest zero = updateRequest();
            zero.setMaxScore(0);
            assertInvalid(() -> assignmentService.update(assignmentId, zero), "update.request.maxScore");
            verify(assignmentMapper, never()).update(any());
        }

        @Test
        void 운영자로_지정되지_않은_차수의_과제는_없는_과제와_같은_404이다() {
            //1. 범위 밖의 과제와 없는 과제가 같은 404인지 확인
            assertOutOfScopeNotFound(assignmentId -> assignmentService.update(assignmentId, updateRequest()));
            verify(assignmentMapper, never()).update(any());
        }

        @Test
        void 조회한_뒤_다른_요청이_과제를_삭제한_경우_404이다() {
            //1. 저장할 때 과제가 없으면 없는 과제와 같은 오류를 반환하는지 확인
            UUID assignmentId = assignment(UUID.randomUUID()).getId();
            when(assignmentMapper.update(any())).thenReturn(0);
            assertNotFound(() -> assignmentService.update(assignmentId, updateRequest()), "assignmentId",
                    assignmentId);
        }

        @Test
        void 수정_권한이_없으면_403이다() {
            //1. 수정 권한이 없는 사용자로 로그인
            UUID assignmentId = assignment(UUID.randomUUID()).getId();
            loginWithout(Permissions.ASSIGNMENT_UPDATE);

            //2. 403인지 확인
            assertForbidden(() -> assignmentService.update(assignmentId, updateRequest()),
                    Permissions.ASSIGNMENT_UPDATE);
        }
    }

    @Nested
    @DisplayName("과제 삭제")
    class Delete {

        @Test
        void 운영자는_운영하는_차수의_제출물이_없는_과제를_삭제한다() {
            //1. 운영하는 차수의 과제가 삭제되는지 확인
            UUID assignmentId = assignment(operatingClass()).getId();
            assignmentService.delete(assignmentId);
            verify(assignmentMapper).delete(assignmentId);
        }

        @Test
        void 제출물이_있는_과제는_삭제할_수_없다() {
            //1. 제출물이 있는 과제를 삭제하면 오류를 반환하고 그대로 두는지 확인
            UUID assignmentId = submittedAssignment().getId();
            assertInvalidState(() -> assignmentService.delete(assignmentId), assignmentId);
            verify(assignmentMapper, never()).delete(any());
        }

        @Test
        void 운영자로_지정되지_않은_차수의_과제는_없는_과제와_같은_404이다() {
            //1. 범위 밖의 과제와 없는 과제가 같은 404인지 확인
            assertOutOfScopeNotFound(assignmentService::delete);
            verify(assignmentMapper, never()).delete(any());
        }

        @Test
        void 조회한_뒤_다른_요청이_과제를_삭제한_경우_404이다() {
            //1. 삭제할 때 과제가 없으면 없는 과제와 같은 오류를 반환하는지 확인
            UUID assignmentId = assignment(UUID.randomUUID()).getId();
            when(assignmentMapper.delete(any())).thenReturn(0);
            assertNotFound(() -> assignmentService.delete(assignmentId), "assignmentId", assignmentId);
        }

        @Test
        void 삭제_권한이_없으면_403이다() {
            //1. 삭제 권한이 없는 사용자로 로그인
            UUID assignmentId = assignment(UUID.randomUUID()).getId();
            loginWithout(Permissions.ASSIGNMENT_DELETE);

            //2. 403인지 확인
            assertForbidden(() -> assignmentService.delete(assignmentId), Permissions.ASSIGNMENT_DELETE);
        }
    }

    @Nested
    @DisplayName("차수를 개설할 때의 과제 복제")
    class CopyFromCourse {

        private final UUID classId = UUID.randomUUID();
        private final UUID courseId = UUID.randomUUID();

        // 전체 컨텍스트를 띄우지 않으므로 서버의 기본 시간대를 직접 넣는다. 다른 테스트가 사용하므로 삭제하지 않는다.
        @BeforeEach
        void setDefaultTimeZone() {
            LocaleContextHolder.setDefaultTimeZone(TimeZone.getTimeZone("Asia/Seoul"));
        }

        @AfterEach
        void clearTimeZone() {
            LocaleContextHolder.resetLocaleContext();
        }

        @Test
        void 과정의_표준_과제를_학습_종료일에_마감하는_과제로_복제한다() {
            //1. 3월 31일에 끝나는 차수와 표준 과제가 2개인 과정 준비
            prepare(courseAssignment("1주차 과제", 100, true), courseAssignment("2주차 과제", 50, false));

            //2. 복제
            Instant before = Instant.now();
            assignmentService.copyFromCourse(classId, courseId);

            //3. 표준 과제의 값으로 저장했는지 확인
            // 마감 일시는 서울의 3월 31일 23시 59분 59초이다
            Instant dueAt = Instant.parse("2026-03-31T14:59:59Z");
            ArgumentCaptor<AssignmentEntity> captor = ArgumentCaptor.forClass(AssignmentEntity.class);
            verify(assignmentMapper, times(2)).insert(captor.capture());
            assertThat(captor.getAllValues())
                    .extracting(AssignmentEntity::getClassId, AssignmentEntity::getTitle,
                            AssignmentEntity::getDescription, AssignmentEntity::getMaxScore,
                            AssignmentEntity::isRequired, AssignmentEntity::getDueAt)
                    .containsExactly(tuple(classId, "1주차 과제", "1주차 과제의 설명", 100, true, dueAt),
                            tuple(classId, "2주차 과제", "2주차 과제의 설명", 50, false, dueAt));

            //4. 과제마다 다른 ID를 생성하고 등록 일시와 수정 일시에 같은 시각을 넣었는지 확인
            assertThat(captor.getAllValues()).extracting(AssignmentEntity::getId).doesNotContainNull()
                    .doesNotHaveDuplicates();
            assertThat(captor.getAllValues()).allSatisfy(saved -> {
                assertThat(saved.getCreatedAt()).isBetween(before, Instant.now());
                assertThat(saved.getUpdatedAt()).isEqualTo(saved.getCreatedAt());
            });
        }

        @Test
        void 마감_일시는_요청의_시간대로_정한다() {
            //1. 요청의 시간대를 뉴욕으로 지정하고 복제
            LocaleContextHolder.setTimeZone(TimeZone.getTimeZone("America/New_York"));
            prepare(courseAssignment("과제", 100, true));
            assignmentService.copyFromCourse(classId, courseId);

            //2. 뉴욕의 3월 31일 23시 59분 59초인지 확인
            assertThat(savedAssignment().getDueAt()).isEqualTo(Instant.parse("2026-04-01T03:59:59Z"));
        }

        @Test
        void 표준_과제가_없는_과정은_복제하지_않는다() {
            //1. 표준 과제가 없으면 오류 없이 저장하지 않는지 확인
            prepare();
            assignmentService.copyFromCourse(classId, courseId);
            verify(assignmentMapper, never()).insert(any());
        }

        @Test
        void 운영자로_지정되지_않은_차수는_404이다() {
            //1. 운영하지 않는 차수에 복제하면 404인지 확인
            login(Roles.COURSE_OPERATOR);
            assertNotFound(() -> assignmentService.copyFromCourse(classId, courseId), "classId", classId);
            verify(assignmentMapper, never()).insert(any());
        }

        @Test
        void 차수_개설_권한이_없으면_403이다() {
            //1. 차수 개설 권한이 없는 사용자로 로그인
            loginWithout(Permissions.CLASS_CREATE);

            //2. 403인지 확인
            assertForbidden(() -> assignmentService.copyFromCourse(classId, courseId), Permissions.CLASS_CREATE);
        }

        /** 2026년 3월 31일에 끝나는 차수와 표준 과제가 있는 과정을 준비한다. */
        private void prepare(CourseAssignmentResponse... assignments) {
            ClassResponse courseClass = new ClassResponse();
            courseClass.setEndDate(LocalDate.of(2026, 3, 31));
            when(classService.get(classId)).thenReturn(courseClass);
            CourseResponse course = new CourseResponse();
            course.setAssignments(List.of(assignments));
            when(courseService.get(courseId)).thenReturn(course);
        }

        private static CourseAssignmentResponse courseAssignment(String title, int maxScore, boolean required) {
            CourseAssignmentResponse assignment = new CourseAssignmentResponse();
            assignment.setTitle(title);
            assignment.setDescription(title + "의 설명");
            assignment.setMaxScore(maxScore);
            assignment.setRequired(required);
            return assignment;
        }
    }

    @Nested
    @DisplayName("수료 판정에 쓰는 필수 과제의 성적 조회")
    class SearchRequiredScores {

        private final UUID enrollmentId = UUID.randomUUID();

        @Test
        void 필수_과제마다_제출_상태와_점수를_반환한다() {
            //1. 채점이 끝난 과제와 제출하지 않은 과제 준비
            AssignmentScoreEntity graded = score(50, true, true, 45);
            AssignmentScoreEntity notSubmitted = score(100, false, false, 0);
            when(assignmentMapper.selectRequiredScoresByEnrollmentId(enrollmentId))
                    .thenReturn(List.of(graded, notSubmitted));

            //2. 조회
            List<AssignmentScoreResponse> responses = systemRunner
                    .call(() -> assignmentService.searchRequiredScores(enrollmentId));

            //3. 과제마다 조회한 값 그대로인지 확인
            assertThat(responses)
                    .extracting(AssignmentScoreResponse::getAssignmentId, AssignmentScoreResponse::getMaxScore,
                            AssignmentScoreResponse::isSubmitted, AssignmentScoreResponse::isGraded,
                            AssignmentScoreResponse::getScore)
                    .containsExactly(tuple(graded.getAssignmentId(), 50, true, true, 45),
                            tuple(notSubmitted.getAssignmentId(), 100, false, false, 0));
        }

        @Test
        void 필수_과제가_없으면_빈_목록을_반환한다() {
            //1. 필수 과제가 없는 차수의 수강 건을 조회하면 빈 목록인지 확인
            when(assignmentMapper.selectRequiredScoresByEnrollmentId(enrollmentId)).thenReturn(List.of());
            List<AssignmentScoreResponse> responses = systemRunner
                    .call(() -> assignmentService.searchRequiredScores(enrollmentId));
            assertThat(responses).isEmpty();
        }

        @Test
        void 사용자는_조회할_수_없다() {
            //1. 과제의 권한을 모두 가진 과정 총괄 관리자도 403인지 확인
            assertThatThrownBy(() -> assignmentService.searchRequiredScores(enrollmentId))
                    .isInstanceOfSatisfying(ApiException.class,
                            e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
            verify(assignmentMapper, never()).selectRequiredScoresByEnrollmentId(any());
        }

        private static AssignmentScoreEntity score(int maxScore, boolean submitted, boolean graded, int score) {
            AssignmentScoreEntity entity = new AssignmentScoreEntity();
            entity.setAssignmentId(UUID.randomUUID());
            entity.setMaxScore(maxScore);
            entity.setSubmitted(submitted);
            entity.setGraded(graded);
            entity.setScore(score);
            return entity;
        }
    }

    /**
     * 운영자로 로그인해 강사로만 지정된 차수의 과제, 다른 운영자의 차수의 과제, 없는 과제가 모두 같은 404인지 확인한다. 변경하는 묶음마다 한
     * 번씩 부른다.
     */
    private void assertOutOfScopeNotFound(Consumer<UUID> call) {
        login(Roles.COURSE_OPERATOR);
        UUID teaching = assignment(teachingClass()).getId();
        UUID others = assignment(UUID.randomUUID()).getId();
        UUID missing = UUID.randomUUID();
        for (UUID assignmentId : List.of(teaching, others, missing)) {
            assertNotFound(() -> call.accept(assignmentId), "assignmentId", assignmentId);
        }
    }

    private static void assertNotFound(ThrowingCallable call, String idName, UUID id) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ApiException.class, e -> {
            assertThat(e.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
            assertThat(e.getDetails()).containsExactly(Map.entry(idName, id));
        });
    }

    private static void assertInvalidState(ThrowingCallable call, UUID assignmentId) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ApiException.class, e -> {
            assertThat(e.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
            assertThat(e.getCode()).isEqualTo(CommonErrorCode.COMMON_INVALID_STATE);
            assertThat(e.getDetails()).containsEntry("assignmentId", assignmentId);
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

    /** 저장한 과제 */
    private AssignmentEntity savedAssignment() {
        ArgumentCaptor<AssignmentEntity> captor = ArgumentCaptor.forClass(AssignmentEntity.class);
        verify(assignmentMapper).insert(captor.capture());
        return captor.getValue();
    }

    private static AssignmentCreateRequest createRequest() {
        AssignmentCreateRequest request = new AssignmentCreateRequest();
        request.setTitle("과제");
        request.setDescription("설명");
        request.setDueAt(DUE_AT);
        request.setMaxScore(100);
        return request;
    }

    /** {@link #assignment}와 같은 값의 수정 요청 */
    private static AssignmentUpdateRequest updateRequest() {
        AssignmentUpdateRequest request = new AssignmentUpdateRequest();
        request.setTitle("과제");
        request.setDescription("설명");
        request.setDueAt(DUE_AT);
        request.setMaxScore(100);
        return request;
    }

    /** 매퍼가 반환할 제출물이 없는 과제 */
    private AssignmentEntity assignment(UUID classId) {
        AssignmentEntity assignment = new AssignmentEntity();
        assignment.setId(UUID.randomUUID());
        assignment.setClassId(classId);
        assignment.setTitle("과제");
        assignment.setDescription("설명");
        assignment.setDueAt(DUE_AT);
        assignment.setMaxScore(100);
        assignment.setRequired(true);
        assignment.setCreatedAt(Instant.parse("2026-03-01T00:00:00Z"));
        assignment.setUpdatedAt(Instant.parse("2026-03-01T00:00:00Z"));
        when(assignmentMapper.selectById(assignment.getId())).thenReturn(assignment);
        return assignment;
    }

    /** 매퍼가 반환할 제출물이 3건인 과제 */
    private AssignmentEntity submittedAssignment() {
        AssignmentEntity assignment = assignment(UUID.randomUUID());
        when(submissionMapper.selectCountByAssignmentId(assignment.getId())).thenReturn(3L);
        return assignment;
    }

    /** 현재 사용자를 운영자로 로그인하고 운영하는 차수를 준비한다. */
    private UUID operatingClass() {
        login(Roles.COURSE_OPERATOR);
        UUID classId = UUID.randomUUID();
        when(classChecker.isOperator(classId, CURRENT_USER_ID)).thenReturn(true);
        when(classChecker.isStaff(classId, CURRENT_USER_ID)).thenReturn(true);
        return classId;
    }

    /** 현재 사용자가 강사로만 지정된 차수 */
    private UUID teachingClass() {
        UUID classId = UUID.randomUUID();
        when(classChecker.isInstructor(classId, CURRENT_USER_ID)).thenReturn(true);
        when(classChecker.isStaff(classId, CURRENT_USER_ID)).thenReturn(true);
        return classId;
    }

    /** 과제의 모든 권한과 차수 개설 권한을 가진 사용자로 로그인한다. 역할은 다룰 수 있는 범위만 정한다. */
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
