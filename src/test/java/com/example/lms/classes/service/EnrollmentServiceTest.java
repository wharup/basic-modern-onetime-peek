package com.example.lms.classes.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import com.example.lms.ServiceTestConfig;
import com.example.lms.classes.common.EnrollmentErrorCode;
import com.example.lms.classes.common.EnrollmentPermissions;
import com.example.lms.classes.repository.ClassMapper;
import com.example.lms.classes.repository.EnrollmentMapper;
import com.example.lms.classes.repository.dto.CanceledBy;
import com.example.lms.classes.repository.dto.ClassEntity;
import com.example.lms.classes.repository.dto.ClassStaffRole;
import com.example.lms.classes.repository.dto.ClassStatus;
import com.example.lms.classes.repository.dto.EnrollmentEntity;
import com.example.lms.classes.repository.dto.EnrollmentOverviewEntity;
import com.example.lms.classes.repository.dto.EnrollmentQueryCriteria;
import com.example.lms.classes.repository.dto.EnrollmentStatus;
import com.example.lms.classes.service.dto.ClassEnrollmentExportRequest;
import com.example.lms.classes.service.dto.ClassEnrollmentSearchRequest;
import com.example.lms.classes.service.dto.ClassEnrollmentSort;
import com.example.lms.classes.service.dto.EnrollmentApplyResponse;
import com.example.lms.classes.service.dto.EnrollmentForceCancelRequest;
import com.example.lms.classes.service.dto.EnrollmentRejectRequest;
import com.example.lms.classes.service.dto.EnrollmentResponse;
import com.example.lms.classes.service.dto.EnrollmentSearchRequest;
import com.example.lms.classes.service.dto.EnrollmentSort;
import com.example.lms.classes.service.dto.EnrollmentStatusResponse;
import com.example.lms.common.error.ApiException;
import com.example.lms.common.error.ApiException.FieldViolation;
import com.example.lms.common.error.CommonErrorCode;
import com.example.lms.common.error.ErrorCode;
import com.example.lms.common.file.ExportFile;
import com.example.lms.common.paging.PageQuery;
import com.example.lms.common.paging.PageResponse;
import com.example.lms.security.AuthContextLoader;
import com.example.lms.security.CurrentUser;
import com.example.lms.security.Roles;
import com.example.lms.security.SystemContextUtil;

import jakarta.validation.ConstraintViolationException;

/**
 * 수강의 기능을 유스케이스별로 묶어 확인한다. 매퍼는 목으로 대체하고, Service가 매퍼에 무엇을 넘기고 응답에 무엇을 담는지를 확인한다.
 * 넘긴 조건대로 SQL이 거르고 정렬하는지는 {@code EnrollmentMapperTest}가, 겹친 요청의 처리는 {@code EnrollmentE2ETest}가
 * 확인한다. 권한 확인과 검증도 실제로 동작한다({@link ServiceTestConfig}).
 */
@SpringJUnitConfig({ServiceTestConfig.class, EnrollmentService.class, EnrollmentAccessChecker.class,
        ClassAccessChecker.class})
class EnrollmentServiceTest {

    private static final UUID CURRENT_USER_ID = UUID.fromString("019b0000-0000-7000-8000-000000000001");
    private static final UUID KIM = UUID.fromString("019b0000-0000-7000-8000-000000000002");
    private static final UUID LEE = UUID.fromString("019b0000-0000-7000-8000-000000000003");

    private static final Instant APPLIED_AT = Instant.parse("2026-01-01T00:00:00Z");
    private static final Instant APPROVED_AT = Instant.parse("2026-01-02T00:00:00Z");

    private static final Set<String> PERMISSIONS = Set.of(EnrollmentPermissions.READ, EnrollmentPermissions.CREATE,
            EnrollmentPermissions.DELETE, EnrollmentPermissions.EXPORT, EnrollmentPermissions.APPROVE,
            EnrollmentPermissions.REJECT, EnrollmentPermissions.CANCEL);

    @Autowired
    private EnrollmentService enrollmentService;

    @MockitoBean
    private EnrollmentMapper enrollmentMapper;

    @MockitoBean
    private ClassMapper classMapper;

    @BeforeEach
    void 과정_총괄_관리자이고_저장은_성공한다() {
        login(Roles.COURSE_MANAGER);
        when(enrollmentMapper.update(any(), any())).thenReturn(1);
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void ID가_null이면_입력_오류를_반환한다() {
        //1. ID에 null을 넘기면 그 파라미터의 입력 오류를 반환하는지 확인
        UUID id = UUID.randomUUID();
        assertInvalid(() -> enrollmentService.apply(null), "apply.classId");
        assertInvalid(() -> enrollmentService.get(null), "get.enrollmentId");
        assertInvalid(() -> enrollmentService.searchByClass(null, new ClassEnrollmentSearchRequest()),
                "searchByClass.classId");
        assertInvalid(() -> enrollmentService.exportByClass(null, new ClassEnrollmentExportRequest()),
                "exportByClass.classId");
        assertInvalid(() -> enrollmentService.cancel(null), "cancel.enrollmentId");
        assertInvalid(() -> enrollmentService.approve(null), "approve.enrollmentId");
        assertInvalid(() -> enrollmentService.reject(null, rejectRequest("사유")), "reject.enrollmentId");
        assertInvalid(() -> enrollmentService.forceCancel(null, forceCancelRequest("사유")),
                "forceCancel.enrollmentId");
        assertInvalid(() -> enrollmentService.isEnrolled(null, null), "isEnrolled.classId", "isEnrolled.userId");
        assertInvalid(() -> enrollmentService.isOwnEnrolled(null, null, null), "isOwnEnrolled.enrollmentId",
                "isOwnEnrolled.userId", "isOwnEnrolled.classId");
        assertInvalid(() -> enrollmentService.isOwner(id, null), "isOwner.userId");
        assertInvalid(() -> enrollmentService.isOwner(null, id), "isOwner.enrollmentId");

        //2. 시스템 처리도 같은지 확인
        SystemContextUtil.runAsSystem(() -> {
            assertInvalid(() -> enrollmentService.isProgressSatisfied(null), "isProgressSatisfied.enrollmentId");
            assertInvalid(() -> enrollmentService.complete(null), "complete.enrollmentId");
            assertInvalid(() -> enrollmentService.expire(null), "expire.today");
        });
    }

    @Nested
    @DisplayName("수강 신청")
    class Apply {

        @BeforeEach
        void 학습자이다() {
            login(Roles.LEARNER);
        }

        @Test
        void 정원에_여유가_있으면_신청_상태로_저장하고_점유_인원을_늘린다() {
            //1. 한 자리가 남은 차수에 신청
            ClassEntity courseClass = courseClass(30, 29);
            EnrollmentApplyResponse response = enrollmentService.apply(courseClass.getId());

            //2. 현재 사용자의 신청으로 저장했는지 확인
            EnrollmentEntity saved = savedEnrollment();
            assertThat(saved.getUserId()).isEqualTo(CURRENT_USER_ID);
            assertThat(saved.getClassId()).isEqualTo(courseClass.getId());
            assertThat(saved.getStatus()).isEqualTo(EnrollmentStatus.APPLIED);
            assertThat(saved.getWaitingNo()).isNull();
            assertThat(saved.getProgressRate()).isEqualByComparingTo("0");
            assertThat(saved.getAppliedAt()).isNotNull();

            //3. 점유 인원이 한 명 늘었는지 확인
            verify(classMapper).updateEnrolledCount(courseClass.getId(), 30);

            //4. 저장한 수강 건의 상태를 반환하는지 확인
            assertThat(response.getEnrollmentId()).isEqualTo(saved.getId());
            assertThat(response.getStatus()).isEqualTo(EnrollmentStatus.APPLIED);
            assertThat(response.getWaitingNo()).isNull();
        }

        @Test
        void 정원이_찼으면_마지막_대기_순번의_다음으로_대기한다() {
            //1. 정원이 찬 차수에 대기자가 없을 때와 두 명일 때 신청
            ClassEntity courseClass = courseClass(30, 30);
            EnrollmentApplyResponse first = enrollmentService.apply(courseClass.getId());
            when(enrollmentMapper.selectMaxWaitingNo(courseClass.getId())).thenReturn(2);
            EnrollmentApplyResponse third = enrollmentService.apply(courseClass.getId());

            //2. 대기 상태와 순번을 반환하는지 확인
            assertThat(first.getStatus()).isEqualTo(EnrollmentStatus.WAITING);
            assertThat(first.getWaitingNo()).isEqualTo(1);
            assertThat(third.getWaitingNo()).isEqualTo(3);

            //3. 대기는 정원을 차지하지 않는지 확인
            verify(classMapper, never()).updateEnrolledCount(any(), anyInt());
        }

        @Test
        void 점유_인원과_활성_신청은_차수를_잠근_뒤의_값으로_판단한다() {
            //1. 잠금을 기다리는 동안 다른 신청이 마지막 자리를 차지한 상태 준비
            ClassEntity before = courseClass(30, 29);
            ClassEntity locked = new ClassEntity();
            locked.setId(before.getId());
            locked.setStatus(ClassStatus.OPEN);
            locked.setApplyStartAt(before.getApplyStartAt());
            locked.setApplyEndAt(before.getApplyEndAt());
            locked.setCapacity(30);
            locked.setEnrolledCount(30);
            when(classMapper.selectByIdForUpdate(before.getId())).thenReturn(locked);

            //2. 신청하면 대기가 되는지 확인
            assertThat(enrollmentService.apply(before.getId()).getStatus()).isEqualTo(EnrollmentStatus.WAITING);

            //3. 잠근 뒤에 활성 신청이 있는지 확인했는지 확인
            InOrder order = inOrder(classMapper, enrollmentMapper);
            order.verify(classMapper).selectByIdForUpdate(before.getId());
            order.verify(enrollmentMapper).existsByStatuses(any(), any(), any());
        }

        @Test
        void 취소되거나_만료되거나_수료한_뒤에는_새_수강_건으로_다시_신청한다() {
            //1. 활성 신청만 다시 신청할 수 없는 상태로 조회하는지 확인
            ClassEntity courseClass = courseClass(30, 0);
            enrollmentService.apply(courseClass.getId());
            verify(enrollmentMapper).existsByStatuses(courseClass.getId(), CURRENT_USER_ID,
                    List.of(EnrollmentStatus.APPLIED, EnrollmentStatus.WAITING, EnrollmentStatus.ENROLLED));

            //2. 이전 수강 건을 변경하지 않고 새로 저장했는지 확인
            savedEnrollment();
            verify(enrollmentMapper, never()).update(any(), any());
        }

        @Test
        void 이미_신청했거나_수강_중이면_신청할_수_없다() {
            //1. 활성 신청이 있는 차수에 신청하면 오류를 반환하는지 확인
            UUID classId = courseClass(30, 1).getId();
            when(enrollmentMapper.existsByStatuses(eq(classId), eq(CURRENT_USER_ID), any())).thenReturn(true);
            assertRejected(() -> enrollmentService.apply(classId), EnrollmentErrorCode.ENROLLMENT_ALREADY_APPLIED,
                    "classId", classId);
            assertNotApplied();
        }

        @Test
        void 모집_중이_아니거나_신청_기간이_아니면_신청할_수_없다() {
            //1. 마감된 차수와, 담당자여서 조회할 수 있는 준비 상태의 차수 준비
            ClassEntity closed = courseClass(30, 0);
            closed.setStatus(ClassStatus.CLOSED);
            ClassEntity draft = courseClass(30, 0);
            draft.setStatus(ClassStatus.DRAFT);
            assign(draft.getId(), ClassStaffRole.INSTRUCTOR);

            //2. 신청 시작 전이거나 신청 종료가 지난 차수 준비
            ClassEntity notStarted = courseClass(30, 0);
            notStarted.setApplyStartAt(Instant.now().plusSeconds(3600));
            ClassEntity ended = courseClass(30, 0);
            ended.setApplyEndAt(Instant.now().minusSeconds(1));

            //3. 신청하면 신청 기간의 오류를 반환하는지 확인
            for (ClassEntity courseClass : List.of(closed, draft, notStarted, ended)) {
                assertRejected(() -> enrollmentService.apply(courseClass.getId()),
                        EnrollmentErrorCode.ENROLLMENT_APPLY_PERIOD_CLOSED, "classId", courseClass.getId());
            }
            assertNotApplied();
        }

        @Test
        void 준비_상태의_차수는_없는_차수와_같은_404이다() {
            //1. 준비 상태의 차수에 신청하면 찾을 수 없는지 확인
            ClassEntity draft = courseClass(30, 0);
            draft.setStatus(ClassStatus.DRAFT);
            assertNotFound(() -> enrollmentService.apply(draft.getId()), "classId", draft.getId());

            //2. 없는 차수도 같은 응답인지 확인
            UUID missing = UUID.randomUUID();
            assertNotFound(() -> enrollmentService.apply(missing), "classId", missing);
            assertNotApplied();
        }

        @Test
        void 신청_권한이_없으면_403이다() {
            //1. 신청 권한이 없는 사용자로 로그인
            loginWithout(EnrollmentPermissions.CREATE);

            //2. 신청하면 403인지 확인
            assertForbidden(() -> enrollmentService.apply(UUID.randomUUID()), EnrollmentPermissions.CREATE);
        }

        private void assertNotApplied() {
            verify(enrollmentMapper, never()).insert(any());
            verify(classMapper, never()).updateEnrolledCount(any(), anyInt());
        }

        private EnrollmentEntity savedEnrollment() {
            ArgumentCaptor<EnrollmentEntity> enrollment = ArgumentCaptor.forClass(EnrollmentEntity.class);
            verify(enrollmentMapper).insert(enrollment.capture());
            return enrollment.getValue();
        }
    }

    @Nested
    @DisplayName("내 수강 목록 조회")
    class Search {

        @Test
        void 수강_건이_진도와_과제와_시험과_설문의_현황과_함께_조회된다() {
            //1. 매퍼가 반환할 수강 중인 건과 전체 건수 준비
            EnrollmentOverviewEntity overview = overview(EnrollmentStatus.ENROLLED);
            when(enrollmentMapper.selectList(any())).thenReturn(List.of(overview));
            when(enrollmentMapper.selectCount(any())).thenReturn(21L);

            //2. 목록 조회
            PageResponse<EnrollmentResponse> response = enrollmentService.search(new EnrollmentSearchRequest());

            //3. 매퍼가 준 값이 모두 담겼는지 확인
            assertThat(response.getItems()).singleElement().usingRecursiveComparison().ignoringFields("canCancel")
                    .isEqualTo(overview);
            assertThat(response.getItems().getFirst().getCompletedLessons()).isEqualTo(3);

            //4. 전체 건수와 페이지 수가 담겼는지 확인
            assertThat(response.getTotalElements()).isEqualTo(21);
            assertThat(response.getTotalPages()).isEqualTo(2);
        }

        @Test
        void 신청과_대기만_취소할_수_있는_것으로_응답한다() {
            //1. 상태마다 수강 건 하나씩 준비
            when(enrollmentMapper.selectList(any()))
                    .thenReturn(List.of(EnrollmentStatus.values()).stream().map(s -> overview(s)).toList());

            //2. 신청과 대기만 취소할 수 있는지 확인
            assertThat(enrollmentService.search(new EnrollmentSearchRequest()).getItems())
                    .filteredOn(EnrollmentResponse::isCanCancel).extracting(EnrollmentResponse::getStatus)
                    .containsExactly(EnrollmentStatus.APPLIED, EnrollmentStatus.WAITING);
        }

        @Test
        void 관리자도_자기_수강_건만_조회한다() {
            //1. 조건 없이 조회하면 현재 사용자로 한정하고 최근에 신청한 순서인지 확인
            EnrollmentQueryCriteria criteria = search(new EnrollmentSearchRequest());
            assertThat(criteria.getUserId()).isEqualTo(CURRENT_USER_ID);
            assertThat(criteria.getClassId()).isNull();
            assertThat(criteria.getStatuses()).isNull();
            assertThat(criteria.getTitleKeyword()).isNull();
            assertThat(criteria.getPage()).isEqualTo(new PageQuery<>(0, 20, EnrollmentSort.APPLIED_AT_DESC));
        }

        @Test
        void 상태를_여러_개_선택하고_과정명으로_검색한다() {
            //1. 상태 둘, 검색어, 정렬, 페이지를 선택한 요청 준비
            EnrollmentSearchRequest request = new EnrollmentSearchRequest();
            request.setStatus(List.of(EnrollmentStatus.ENROLLED, EnrollmentStatus.COMPLETED));
            request.setKeyword("스프링");
            request.setPage(1);
            request.setSize(10);
            request.setSort(List.of("endDate,asc"));

            //2. 선택한 값을 모두 조건으로 넘겼는지 확인
            EnrollmentQueryCriteria criteria = search(request);
            assertThat(criteria.getStatuses())
                    .containsExactly(EnrollmentStatus.ENROLLED, EnrollmentStatus.COMPLETED);
            assertThat(criteria.getTitleKeyword()).isEqualTo("스프링");
            assertThat(criteria.getPage()).isEqualTo(new PageQuery<>(1, 10, EnrollmentSort.END_DATE_ASC));
        }

        @Test
        void 검색어나_페이지나_정렬이_허용_범위_밖이면_오류를_반환한다() {
            //1. 허용 범위 밖의 값마다 입력 오류를 반환하는지 확인
            EnrollmentSearchRequest request = new EnrollmentSearchRequest();
            request.setKeyword("가".repeat(51));
            request.setPage(-1);
            request.setSize(101);
            request.setSort(List.of("progressRate,asc"));
            assertInvalid(() -> enrollmentService.search(request), "search.request.keyword", "search.request.page",
                    "search.request.size", "search.request.sort");
        }

        @Test
        void 조회_권한이_없으면_403이다() {
            //1. 조회 권한이 없는 사용자로 로그인
            loginWithout(EnrollmentPermissions.READ);

            //2. 조회하면 403인지 확인
            assertForbidden(() -> enrollmentService.search(new EnrollmentSearchRequest()),
                    EnrollmentPermissions.READ);
        }

        private EnrollmentQueryCriteria search(EnrollmentSearchRequest request) {
            enrollmentService.search(request);
            return searchedCriteria();
        }
    }

    @Nested
    @DisplayName("수강 상세 조회")
    class Get {

        @Test
        void 수강_상태와_학습_기간과_학습_현황이_조회된다() {
            //1. 현재 사용자의 대기 중인 수강 건 준비
            login(Roles.LEARNER);
            UUID enrollmentId = enrollment(CURRENT_USER_ID, EnrollmentStatus.WAITING).getId();
            EnrollmentOverviewEntity overview = overview(EnrollmentStatus.WAITING);
            overview.setWaitingNo(2);
            when(enrollmentMapper.selectOverviewById(enrollmentId)).thenReturn(overview);

            //2. 매퍼가 준 값이 모두 담기고 취소할 수 있는지 확인
            EnrollmentResponse response = enrollmentService.get(enrollmentId);
            assertThat(response).usingRecursiveComparison().ignoringFields("canCancel").isEqualTo(overview);
            assertThat(response.getWaitingNo()).isEqualTo(2);
            assertThat(response.isCanCancel()).isTrue();
        }

        @Test
        void 다른_사용자의_수강_건은_없는_수강_건과_같은_404이다() {
            //1. 과정 총괄 관리자도 다른 사용자의 수강 건을 찾을 수 없는지 확인
            UUID others = enrollment(KIM, EnrollmentStatus.ENROLLED).getId();
            assertNotFound(() -> enrollmentService.get(others), "enrollmentId", others);

            //2. 없는 수강 건도 같은 응답인지 확인
            UUID missing = UUID.randomUUID();
            assertNotFound(() -> enrollmentService.get(missing), "enrollmentId", missing);
        }

        @Test
        void 조회_권한이_없으면_403이다() {
            //1. 조회 권한이 없는 사용자로 로그인
            loginWithout(EnrollmentPermissions.READ);

            //2. 조회하면 403인지 확인
            assertForbidden(() -> enrollmentService.get(UUID.randomUUID()), EnrollmentPermissions.READ);
        }
    }

    @Nested
    @DisplayName("신청자 목록 조회")
    class SearchByClass {

        @Test
        void 차수의_수강_건이_신청자와_학습_현황과_함께_조회된다() {
            //1. 매퍼가 반환할 수강 건 준비
            UUID classId = courseClass(30, 1).getId();
            EnrollmentOverviewEntity overview = overview(EnrollmentStatus.ENROLLED);
            when(enrollmentMapper.selectList(any())).thenReturn(List.of(overview));
            when(enrollmentMapper.selectCount(any())).thenReturn(1L);

            //2. 매퍼가 준 값이 모두 담겼는지 확인
            PageResponse<EnrollmentResponse> response = enrollmentService.searchByClass(classId,
                    new ClassEnrollmentSearchRequest());
            assertThat(response.getItems()).singleElement().usingRecursiveComparison().ignoringFields("canCancel")
                    .isEqualTo(overview);
            assertThat(response.getTotalElements()).isEqualTo(1);
        }

        @Test
        void 수강_건이_없으면_빈_목록이다() {
            //1. 수강 건이 없는 차수를 조회
            PageResponse<EnrollmentResponse> response = enrollmentService.searchByClass(courseClass(30, 0).getId(),
                    new ClassEnrollmentSearchRequest());

            //2. 오류 없이 빈 목록과 0건인지 확인
            assertThat(response.getItems()).isEmpty();
            assertThat(response.getTotalElements()).isZero();
        }

        @Test
        void 조건을_선택하지_않으면_그_차수의_모든_수강_건을_먼저_신청한_순서로_조회한다() {
            //1. 조건 없이 조회하면 차수로만 한정하는지 확인
            UUID classId = courseClass(30, 1).getId();
            EnrollmentQueryCriteria criteria = search(classId, new ClassEnrollmentSearchRequest());
            assertThat(criteria.getClassId()).isEqualTo(classId);
            assertThat(criteria.getUserId()).isNull();
            assertThat(criteria.getStatuses()).isNull();
            assertThat(criteria.getUserKeyword()).isNull();
            assertThat(criteria.getCompleted()).isNull();
            assertThat(criteria.getPage()).isEqualTo(new PageQuery<>(0, 20, ClassEnrollmentSort.APPLIED_AT_ASC));
        }

        @Test
        void 상태와_이름이나_이메일과_수료_여부로_조회한다() {
            //1. 상태 둘, 검색어, 수료 여부, 정렬, 페이지를 선택한 요청 준비
            ClassEnrollmentSearchRequest request = new ClassEnrollmentSearchRequest();
            request.setStatus(List.of(EnrollmentStatus.APPLIED, EnrollmentStatus.WAITING));
            request.setKeyword("kim@");
            request.setCompleted(false);
            request.setPage(1);
            request.setSize(100);
            request.setSort(List.of("progressRate,desc"));

            //2. 선택한 값을 모두 조건으로 넘겼는지 확인
            EnrollmentQueryCriteria criteria = search(courseClass(30, 1).getId(), request);
            assertThat(criteria.getStatuses())
                    .containsExactly(EnrollmentStatus.APPLIED, EnrollmentStatus.WAITING);
            assertThat(criteria.getUserKeyword()).isEqualTo("kim@");
            assertThat(criteria.getCompleted()).isFalse();
            assertThat(criteria.getPage())
                    .isEqualTo(new PageQuery<>(1, 100, ClassEnrollmentSort.PROGRESS_RATE_DESC));
        }

        @Test
        void 운영자와_강사는_담당하는_차수를_조회한다() {
            //1. 운영자와 강사가 지정된 차수를 조회하는지 확인
            login(Roles.COURSE_OPERATOR);
            UUID operating = courseClass(30, 0).getId();
            assign(operating, ClassStaffRole.OPERATOR);
            enrollmentService.searchByClass(operating, new ClassEnrollmentSearchRequest());
            login(Roles.COURSE_INSTRUCTOR);
            UUID teaching = courseClass(30, 0).getId();
            assign(teaching, ClassStaffRole.INSTRUCTOR);
            enrollmentService.searchByClass(teaching, new ClassEnrollmentSearchRequest());
        }

        @Test
        void 담당하지_않는_차수는_없는_차수와_같은_404이다() {
            //1. 학습자와 다른 차수의 담당자는 모집 중인 차수의 신청자도 조회할 수 없는지 확인
            UUID classId = courseClass(30, 0).getId();
            for (String role : List.of(Roles.LEARNER, Roles.COURSE_OPERATOR, Roles.COURSE_INSTRUCTOR)) {
                login(role);
                assertNotFound(() -> enrollmentService.searchByClass(classId, new ClassEnrollmentSearchRequest()),
                        "classId", classId);
            }

            //2. 없는 차수도 같은 응답인지 확인
            login(Roles.COURSE_MANAGER);
            UUID missing = UUID.randomUUID();
            assertNotFound(() -> enrollmentService.searchByClass(missing, new ClassEnrollmentSearchRequest()),
                    "classId", missing);
            verify(enrollmentMapper, never()).selectList(any());
        }

        @Test
        void 검색어나_페이지나_정렬이_허용_범위_밖이면_오류를_반환한다() {
            //1. 허용 범위 밖의 값마다 입력 오류를 반환하는지 확인
            ClassEnrollmentSearchRequest request = new ClassEnrollmentSearchRequest();
            request.setKeyword("가".repeat(51));
            request.setPage(-1);
            request.setSize(0);
            request.setSort(List.of("endDate,asc"));
            assertInvalid(() -> enrollmentService.searchByClass(UUID.randomUUID(), request),
                    "searchByClass.request.keyword", "searchByClass.request.page", "searchByClass.request.size",
                    "searchByClass.request.sort");
        }

        @Test
        void 조회_권한이_없으면_403이다() {
            //1. 조회 권한이 없는 사용자로 로그인
            loginWithout(EnrollmentPermissions.READ);

            //2. 조회하면 403인지 확인
            assertForbidden(
                    () -> enrollmentService.searchByClass(UUID.randomUUID(), new ClassEnrollmentSearchRequest()),
                    EnrollmentPermissions.READ);
        }

        private EnrollmentQueryCriteria search(UUID classId, ClassEnrollmentSearchRequest request) {
            enrollmentService.searchByClass(classId, request);
            return searchedCriteria();
        }
    }

    @Nested
    @DisplayName("수강 현황 추출")
    class ExportByClass {

        private static final String HEADER = "id,userName,email,status,waitingNo,appliedAt,approvedAt,progressRate,"
                + "completedLessons,totalLessons,assignmentDone,assignmentTotal,examPassed,examTotal,surveyDone,"
                + "surveyTotal,completed";

        @Test
        void 수강_건을_학습_현황과_함께_csv_파일로_추출한다() {
            //1. 매퍼가 반환할 수강 중인 건과 대기 중인 건 준비
            EnrollmentOverviewEntity enrolled = overview(EnrollmentStatus.ENROLLED);
            EnrollmentOverviewEntity waiting = overview(EnrollmentStatus.WAITING);
            waiting.setWaitingNo(1);
            waiting.setApprovedAt(null);
            when(enrollmentMapper.selectList(any())).thenReturn(List.of(enrolled, waiting));

            //2. 추출
            ExportFile file = enrollmentService.exportByClass(courseClass(30, 1).getId(),
                    new ClassEnrollmentExportRequest());

            //3. 열 이름과 수강 건마다 한 줄이 있는 csv인지 확인. 값이 없는 칸은 비어 있다
            assertThat(file.getFileName()).isEqualTo("enrollments.csv");
            assertThat(lines(file)).containsExactly(HEADER,
                    enrolled.getId() + ",김학습,kim@example.com,ENROLLED,,2026-01-01T00:00:00Z,"
                            + "2026-01-02T00:00:00Z,30.00,3,10,1,2,4,5,6,7,false",
                    waiting.getId() + ",김학습,kim@example.com,WAITING,1,2026-01-01T00:00:00Z,,"
                            + "30.00,3,10,1,2,4,5,6,7,false");
        }

        @Test
        void 목록과_같은_조건으로_페이지_없이_추출한다() {
            //1. 모든 조건을 선택하여 추출
            UUID classId = courseClass(30, 1).getId();
            ClassEnrollmentExportRequest request = new ClassEnrollmentExportRequest();
            request.setFormat("csv");
            request.setStatus(List.of(EnrollmentStatus.COMPLETED));
            request.setKeyword("김");
            request.setCompleted(true);
            enrollmentService.exportByClass(classId, request);

            //2. 선택한 값을 모두 조건으로 넘겼는지 확인
            ArgumentCaptor<EnrollmentQueryCriteria> captor = ArgumentCaptor.forClass(EnrollmentQueryCriteria.class);
            verify(enrollmentMapper).selectList(captor.capture());
            EnrollmentQueryCriteria criteria = captor.getValue();
            assertThat(criteria.getClassId()).isEqualTo(classId);
            assertThat(criteria.getStatuses()).containsExactly(EnrollmentStatus.COMPLETED);
            assertThat(criteria.getUserKeyword()).isEqualTo("김");
            assertThat(criteria.getCompleted()).isTrue();

            //3. 상한을 초과하는지 확인할 수 있게 상한보다 한 건 많게 조회했는지 확인
            assertThat(criteria.getPage())
                    .isEqualTo(new PageQuery<>(0, ExportFile.MAX_ROWS + 1, ClassEnrollmentSort.APPLIED_AT_ASC));
        }

        @Test
        void 추출할_수강_건이_상한을_초과하면_오류를_반환한다() {
            //1. 상한보다 한 건 많은 수강 건을 추출하면 오류를 반환하는지 확인
            UUID classId = courseClass(30, 1).getId();
            when(enrollmentMapper.selectList(any())).thenReturn(
                    Collections.nCopies(ExportFile.MAX_ROWS + 1, overview(EnrollmentStatus.ENROLLED)));
            assertViolation(() -> enrollmentService.exportByClass(classId, new ClassEnrollmentExportRequest()),
                    "format", CommonErrorCode.COMMON_LIMIT_EXCEEDED);
        }

        @Test
        void 지원하지_않는_형식이거나_검색어가_50자를_초과하면_오류를_반환한다() {
            //1. xlsx를 선택하면 오류를 반환하는지 확인
            UUID classId = courseClass(30, 1).getId();
            ClassEnrollmentExportRequest xlsx = new ClassEnrollmentExportRequest();
            xlsx.setFormat("xlsx");
            assertViolation(() -> enrollmentService.exportByClass(classId, xlsx), "format",
                    CommonErrorCode.COMMON_NOT_ALLOWED_VALUE);

            //2. 검색어가 51자이면 입력 오류를 반환하는지 확인
            ClassEnrollmentExportRequest tooLong = new ClassEnrollmentExportRequest();
            tooLong.setKeyword("가".repeat(51));
            assertInvalid(() -> enrollmentService.exportByClass(classId, tooLong), "exportByClass.request.keyword");
        }

        @Test
        void 담당하지_않는_차수는_없는_차수와_같은_404이다() {
            //1. 담당하지 않는 차수와 없는 차수가 모두 404인지 확인
            login(Roles.COURSE_OPERATOR);
            for (UUID classId : List.of(courseClass(30, 0).getId(), UUID.randomUUID())) {
                assertNotFound(() -> enrollmentService.exportByClass(classId, new ClassEnrollmentExportRequest()),
                        "classId", classId);
            }
        }

        @Test
        void 추출_권한이_없으면_403이다() {
            //1. 추출 권한이 없는 사용자로 로그인
            loginWithout(EnrollmentPermissions.EXPORT);

            //2. 추출하면 403인지 확인
            assertForbidden(
                    () -> enrollmentService.exportByClass(UUID.randomUUID(), new ClassEnrollmentExportRequest()),
                    EnrollmentPermissions.EXPORT);
        }
    }

    @Nested
    @DisplayName("신청, 대기 취소")
    class Cancel {

        @BeforeEach
        void 학습자이다() {
            login(Roles.LEARNER);
        }

        @Test
        void 신청이나_대기를_본인이_취소한다() {
            for (EnrollmentStatus status : List.of(EnrollmentStatus.APPLIED, EnrollmentStatus.WAITING)) {
                //1. 현재 사용자의 수강 건을 취소
                EnrollmentEntity enrollment = enrollment(CURRENT_USER_ID, status);
                enrollmentService.cancel(enrollment.getId());

                //2. 취소 일시와 취소 주체를 남기고 대기 순번을 비워 저장했는지 확인
                verify(enrollmentMapper).update(enrollment, status);
                assertThat(enrollment.getStatus()).isEqualTo(EnrollmentStatus.CANCELED);
                assertThat(enrollment.getCanceledBy()).isEqualTo(CanceledBy.LEARNER);
                assertThat(enrollment.getCanceledAt()).isNotNull();
                assertThat(enrollment.getWaitingNo()).isNull();
                assertThat(enrollment.getUpdatedAt()).isAfter(APPLIED_AT);
            }
        }

        @Test
        void 수강_중이거나_종료된_수강_건은_취소할_수_없다() {
            //1. 신청과 대기가 아닌 상태마다 오류를 반환하는지 확인
            for (EnrollmentStatus status : List.of(EnrollmentStatus.ENROLLED, EnrollmentStatus.COMPLETED,
                    EnrollmentStatus.EXPIRED, EnrollmentStatus.CANCELED)) {
                UUID enrollmentId = enrollment(CURRENT_USER_ID, status).getId();
                assertRejected(() -> enrollmentService.cancel(enrollmentId), CommonErrorCode.COMMON_INVALID_STATE,
                        "enrollmentId", enrollmentId);
            }
            assertNothingChanged();
        }

        @Test
        void 차수를_잠그는_동안_다른_요청이_상태를_변경했으면_취소할_수_없다() {
            //1. 처음 조회할 때는 신청이고 잠근 뒤에는 이미 취소된 수강 건 준비
            EnrollmentEntity applied = enrollment(CURRENT_USER_ID, EnrollmentStatus.APPLIED);
            EnrollmentEntity canceled = new EnrollmentEntity();
            canceled.setId(applied.getId());
            canceled.setUserId(CURRENT_USER_ID);
            canceled.setClassId(applied.getClassId());
            canceled.setStatus(EnrollmentStatus.CANCELED);
            when(enrollmentMapper.selectById(applied.getId())).thenReturn(applied, canceled);

            //2. 취소하면 오류를 반환하고 자리도 변경하지 않는지 확인
            assertRejected(() -> enrollmentService.cancel(applied.getId()), CommonErrorCode.COMMON_INVALID_STATE,
                    "enrollmentId", applied.getId());
            assertNothingChanged();
        }

        @Test
        void 저장할_때_상태가_달라져_저장되지_않으면_400이다() {
            //1. 승인이 먼저 저장되어 변경된 행이 없는 상태 준비
            UUID enrollmentId = enrollment(CURRENT_USER_ID, EnrollmentStatus.APPLIED).getId();
            when(enrollmentMapper.update(any(), any())).thenReturn(0);

            //2. 오류를 반환하고 점유 인원을 변경하지 않는지 확인
            assertRejected(() -> enrollmentService.cancel(enrollmentId), CommonErrorCode.COMMON_INVALID_STATE,
                    "enrollmentId", enrollmentId);
            verify(classMapper, never()).updateEnrolledCount(any(), anyInt());
        }

        @Test
        void 다른_사용자의_수강_건은_없는_수강_건과_같은_404이다() {
            //1. 과정 총괄 관리자도 다른 사용자의 신청을 이 기능으로 취소할 수 없는지 확인
            login(Roles.COURSE_MANAGER);
            UUID others = enrollment(KIM, EnrollmentStatus.APPLIED).getId();
            assertNotFound(() -> enrollmentService.cancel(others), "enrollmentId", others);

            //2. 없는 수강 건도 같은 응답인지 확인
            UUID missing = UUID.randomUUID();
            assertNotFound(() -> enrollmentService.cancel(missing), "enrollmentId", missing);
            assertNothingChanged();
        }

        @Test
        void 취소_권한이_없으면_403이다() {
            //1. 취소 권한이 없는 사용자로 로그인
            loginWithout(EnrollmentPermissions.DELETE);

            //2. 취소하면 403인지 확인
            assertForbidden(() -> enrollmentService.cancel(UUID.randomUUID()), EnrollmentPermissions.DELETE);
        }
    }

    @Nested
    @DisplayName("신청 승인")
    class Approve {

        @Test
        void 신청을_수강_중으로_변경하고_승인자와_승인_일시를_남긴다() {
            //1. 신청 상태의 수강 건을 승인
            EnrollmentEntity applied = enrollment(KIM, EnrollmentStatus.APPLIED);
            EnrollmentStatusResponse response = enrollmentService.approve(applied.getId());

            //2. 수강 중으로 저장했는지 확인
            verify(enrollmentMapper).update(applied, EnrollmentStatus.APPLIED);
            assertThat(applied.getStatus()).isEqualTo(EnrollmentStatus.ENROLLED);
            assertThat(applied.getApprovedBy()).isEqualTo(CURRENT_USER_ID);
            assertThat(applied.getApprovedAt()).isNotNull().isEqualTo(applied.getUpdatedAt());

            //3. 변경된 상태를 반환하고 점유 인원은 그대로인지 확인
            assertThat(response.getEnrollmentId()).isEqualTo(applied.getId());
            assertThat(response.getStatus()).isEqualTo(EnrollmentStatus.ENROLLED);
            verify(classMapper, never()).updateEnrolledCount(any(), anyInt());
        }

        @Test
        void 운영자는_운영하는_차수의_신청을_승인한다() {
            //1. 운영자로 지정된 차수의 신청이 승인되는지 확인
            login(Roles.COURSE_OPERATOR);
            EnrollmentEntity applied = enrollment(KIM, EnrollmentStatus.APPLIED);
            assign(applied.getClassId(), ClassStaffRole.OPERATOR);
            assertThat(enrollmentService.approve(applied.getId()).getStatus()).isEqualTo(EnrollmentStatus.ENROLLED);
        }

        @Test
        void 마감된_차수의_신청도_승인한다() {
            //1. 신청이 남은 채 마감된 차수의 신청이 승인되는지 확인
            EnrollmentEntity applied = enrollment(KIM, EnrollmentStatus.APPLIED);
            classMapper.selectById(applied.getClassId()).setStatus(ClassStatus.CLOSED);
            assertThat(enrollmentService.approve(applied.getId()).getStatus()).isEqualTo(EnrollmentStatus.ENROLLED);
        }

        @Test
        void 신청_상태가_아니면_승인할_수_없다() {
            //1. 대기를 포함해 신청이 아닌 상태마다 오류를 반환하는지 확인
            for (EnrollmentStatus status : EnrollmentStatus.values()) {
                if (status != EnrollmentStatus.APPLIED) {
                    UUID enrollmentId = enrollment(KIM, status).getId();
                    assertRejected(() -> enrollmentService.approve(enrollmentId),
                            CommonErrorCode.COMMON_INVALID_STATE, "enrollmentId", enrollmentId);
                }
            }
            assertNothingChanged();
        }

        @Test
        void 저장할_때_상태가_달라져_저장되지_않으면_400이다() {
            //1. 취소가 먼저 저장되어 변경된 행이 없으면 오류를 반환하는지 확인
            UUID enrollmentId = enrollment(KIM, EnrollmentStatus.APPLIED).getId();
            when(enrollmentMapper.update(any(), any())).thenReturn(0);
            assertRejected(() -> enrollmentService.approve(enrollmentId), CommonErrorCode.COMMON_INVALID_STATE,
                    "enrollmentId", enrollmentId);
        }

        @Test
        void 범위_밖의_수강_건은_없는_수강_건과_같은_404이다() {
            //1. 담당하지 않거나 강사로만 지정된 차수, 자기 수강 건, 없는 수강 건이 모두 404인지 확인
            assertOutOfScopeNotFound(enrollmentService::approve);
        }

        @Test
        void 승인_권한이_없으면_403이다() {
            //1. 승인 권한이 없는 사용자로 로그인
            loginWithout(EnrollmentPermissions.APPROVE);

            //2. 승인하면 403인지 확인
            assertForbidden(() -> enrollmentService.approve(UUID.randomUUID()), EnrollmentPermissions.APPROVE);
        }
    }

    @Nested
    @DisplayName("신청 반려")
    class Reject {

        @Test
        void 신청이나_대기를_사유와_함께_반려한다() {
            for (EnrollmentStatus status : List.of(EnrollmentStatus.APPLIED, EnrollmentStatus.WAITING)) {
                //1. 사유를 입력하여 반려
                EnrollmentEntity enrollment = enrollment(KIM, status);
                EnrollmentStatusResponse response = enrollmentService.reject(enrollment.getId(),
                        rejectRequest("선수 과정 미이수"));

                //2. 반려 사유와 함께 취소로 저장했는지 확인. 취소 주체와 취소 사유는 남기지 않는다
                verify(enrollmentMapper).update(enrollment, status);
                assertThat(enrollment.getStatus()).isEqualTo(EnrollmentStatus.CANCELED);
                assertThat(enrollment.getRejectReason()).isEqualTo("선수 과정 미이수");
                assertThat(enrollment.getCanceledAt()).isNotNull();
                assertThat(enrollment.getCanceledBy()).isNull();
                assertThat(enrollment.getCancelReason()).isNull();
                assertThat(enrollment.getWaitingNo()).isNull();

                //3. 변경된 상태를 반환하는지 확인
                assertThat(response.getEnrollmentId()).isEqualTo(enrollment.getId());
                assertThat(response.getStatus()).isEqualTo(EnrollmentStatus.CANCELED);
            }
        }

        @Test
        void 신청이나_대기가_아니면_반려할_수_없다() {
            //1. 신청과 대기가 아닌 상태마다 오류를 반환하는지 확인
            for (EnrollmentStatus status : List.of(EnrollmentStatus.ENROLLED, EnrollmentStatus.COMPLETED,
                    EnrollmentStatus.EXPIRED, EnrollmentStatus.CANCELED)) {
                UUID enrollmentId = enrollment(KIM, status).getId();
                assertRejected(() -> enrollmentService.reject(enrollmentId, rejectRequest("사유")),
                        CommonErrorCode.COMMON_INVALID_STATE, "enrollmentId", enrollmentId);
            }
            assertNothingChanged();
        }

        @Test
        void 사유가_누락되거나_500자를_초과하면_반려할_수_없다() {
            //1. 사유가 null이거나 공백뿐이거나 501자이면 입력 오류를 반환하는지 확인
            UUID enrollmentId = enrollment(KIM, EnrollmentStatus.APPLIED).getId();
            for (String reason : new String[] { null, " ", "가".repeat(501) }) {
                assertInvalid(() -> enrollmentService.reject(enrollmentId, rejectRequest(reason)),
                        "reject.request.reason");
            }
            assertNothingChanged();

            //2. 500자는 반려되는지 확인
            enrollmentService.reject(enrollmentId, rejectRequest("가".repeat(500)));
            verify(enrollmentMapper).update(any(), any());
        }

        @Test
        void 저장할_때_상태가_달라져_저장되지_않으면_400이다() {
            //1. 승인이 먼저 저장되어 변경된 행이 없으면 오류를 반환하고 자리를 변경하지 않는지 확인
            UUID enrollmentId = enrollment(KIM, EnrollmentStatus.APPLIED).getId();
            when(enrollmentMapper.update(any(), any())).thenReturn(0);
            assertRejected(() -> enrollmentService.reject(enrollmentId, rejectRequest("사유")),
                    CommonErrorCode.COMMON_INVALID_STATE, "enrollmentId", enrollmentId);
            verify(classMapper, never()).updateEnrolledCount(any(), anyInt());
        }

        @Test
        void 범위_밖의_수강_건은_없는_수강_건과_같은_404이다() {
            //1. 담당하지 않거나 강사로만 지정된 차수, 자기 수강 건, 없는 수강 건이 모두 404인지 확인
            assertOutOfScopeNotFound(enrollmentId -> enrollmentService.reject(enrollmentId, rejectRequest("사유")));
        }

        @Test
        void 반려_권한이_없으면_403이다() {
            //1. 반려 권한이 없는 사용자로 로그인
            loginWithout(EnrollmentPermissions.REJECT);

            //2. 반려하면 403인지 확인
            assertForbidden(() -> enrollmentService.reject(UUID.randomUUID(), new EnrollmentRejectRequest()),
                    EnrollmentPermissions.REJECT);
        }
    }

    @Nested
    @DisplayName("수강 강제 취소")
    class ForceCancel {

        @Test
        void 신청과_대기와_수강_중인_건을_사유와_함께_취소한다() {
            for (EnrollmentStatus status : List.of(EnrollmentStatus.APPLIED, EnrollmentStatus.WAITING,
                    EnrollmentStatus.ENROLLED)) {
                //1. 사유를 입력하여 강제 취소
                EnrollmentEntity enrollment = enrollment(KIM, status);
                enrollment.setProgressRate(new BigDecimal("50.00"));
                EnrollmentStatusResponse response = enrollmentService.forceCancel(enrollment.getId(),
                        forceCancelRequest("운영 정책 위반"));

                //2. 취소 사유와 취소 주체를 남기고 저장했는지 확인. 진도율은 유지한다
                verify(enrollmentMapper).update(enrollment, status);
                assertThat(enrollment.getStatus()).isEqualTo(EnrollmentStatus.CANCELED);
                assertThat(enrollment.getCancelReason()).isEqualTo("운영 정책 위반");
                assertThat(enrollment.getCanceledBy()).isEqualTo(CanceledBy.MANAGER);
                assertThat(enrollment.getCanceledAt()).isNotNull();
                assertThat(enrollment.getRejectReason()).isNull();
                assertThat(enrollment.getWaitingNo()).isNull();
                assertThat(enrollment.getProgressRate()).isEqualByComparingTo("50");

                //3. 변경된 상태를 반환하는지 확인
                assertThat(response.getEnrollmentId()).isEqualTo(enrollment.getId());
                assertThat(response.getStatus()).isEqualTo(EnrollmentStatus.CANCELED);
            }
        }

        @Test
        void 수료하거나_만료되거나_취소된_수강_건은_강제_취소할_수_없다() {
            //1. 종료된 상태마다 오류를 반환하는지 확인
            for (EnrollmentStatus status : List.of(EnrollmentStatus.COMPLETED, EnrollmentStatus.EXPIRED,
                    EnrollmentStatus.CANCELED)) {
                UUID enrollmentId = enrollment(KIM, status).getId();
                assertRejected(() -> enrollmentService.forceCancel(enrollmentId, forceCancelRequest("사유")),
                        CommonErrorCode.COMMON_INVALID_STATE, "enrollmentId", enrollmentId);
            }
            assertNothingChanged();
        }

        @Test
        void 사유가_누락되거나_500자를_초과하면_강제_취소할_수_없다() {
            //1. 사유가 null이거나 공백뿐이거나 501자이면 입력 오류를 반환하는지 확인
            UUID enrollmentId = enrollment(KIM, EnrollmentStatus.ENROLLED).getId();
            for (String reason : new String[] { null, " ", "가".repeat(501) }) {
                assertInvalid(() -> enrollmentService.forceCancel(enrollmentId, forceCancelRequest(reason)),
                        "forceCancel.request.reason");
            }
            assertNothingChanged();
        }

        @Test
        void 저장할_때_상태가_달라져_저장되지_않으면_400이다() {
            //1. 수료가 먼저 저장되어 변경된 행이 없으면 오류를 반환하고 자리를 변경하지 않는지 확인
            UUID enrollmentId = enrollment(KIM, EnrollmentStatus.ENROLLED).getId();
            when(enrollmentMapper.update(any(), any())).thenReturn(0);
            assertRejected(() -> enrollmentService.forceCancel(enrollmentId, forceCancelRequest("사유")),
                    CommonErrorCode.COMMON_INVALID_STATE, "enrollmentId", enrollmentId);
            verify(classMapper, never()).updateEnrolledCount(any(), anyInt());
        }

        @Test
        void 범위_밖의_수강_건은_없는_수강_건과_같은_404이다() {
            //1. 담당하지 않거나 강사로만 지정된 차수, 자기 수강 건, 없는 수강 건이 모두 404인지 확인
            assertOutOfScopeNotFound(
                    enrollmentId -> enrollmentService.forceCancel(enrollmentId, forceCancelRequest("사유")));
        }

        @Test
        void 강제_취소_권한이_없으면_403이다() {
            //1. 강제 취소 권한이 없는 사용자로 로그인
            loginWithout(EnrollmentPermissions.CANCEL);

            //2. 강제 취소하면 403인지 확인
            assertForbidden(
                    () -> enrollmentService.forceCancel(UUID.randomUUID(), new EnrollmentForceCancelRequest()),
                    EnrollmentPermissions.CANCEL);
        }
    }

    @Nested
    @DisplayName("대기자 자동 승급")
    class Promotion {

        @Test
        void 자리를_차지하던_수강_건이_취소되면_대기_1순위가_신청으로_승급한다() {
            //1. 본인 취소, 반려, 강제 취소마다 대기 1순위가 있는 차수 준비
            for (Consumer<UUID> cancel : cancellations()) {
                EnrollmentEntity applied = enrollment(CURRENT_USER_ID, EnrollmentStatus.APPLIED);
                UUID classId = applied.getClassId();
                EnrollmentEntity first = enrollment(KIM, EnrollmentStatus.WAITING);
                when(enrollmentMapper.selectFirstWaiting(classId)).thenReturn(first);

                //2. 취소
                cancel.accept(applied.getId());

                //3. 1순위를 대기 순번 없는 신청으로 저장했는지 확인
                assertThat(first.getStatus()).isEqualTo(EnrollmentStatus.APPLIED);
                assertThat(first.getWaitingNo()).isNull();
                assertThat(first.getUpdatedAt()).isAfter(APPLIED_AT);
                verify(enrollmentMapper).update(first, EnrollmentStatus.WAITING);

                //4. 뒤의 대기자를 당기고 점유 인원은 그대로인지 확인
                verify(enrollmentMapper).updateWaitingNos(eq(classId), eq(1), any());
                verify(classMapper, never()).updateEnrolledCount(any(), anyInt());
            }
        }

        @Test
        void 수강_중인_건이_강제_취소되어도_승급한다() {
            //1. 수강 중인 건과 대기 1순위 준비
            EnrollmentEntity enrolled = enrollment(KIM, EnrollmentStatus.ENROLLED);
            EnrollmentEntity first = enrollment(LEE, EnrollmentStatus.WAITING);
            when(enrollmentMapper.selectFirstWaiting(enrolled.getClassId())).thenReturn(first);

            //2. 강제 취소하면 1순위가 승급하는지 확인
            enrollmentService.forceCancel(enrolled.getId(), forceCancelRequest("사유"));
            assertThat(first.getStatus()).isEqualTo(EnrollmentStatus.APPLIED);
        }

        @Test
        void 대기자가_없으면_점유_인원이_줄어든다() {
            //1. 취소하는 방법마다 점유 인원이 10명에서 9명이 되는지 확인
            for (Consumer<UUID> cancel : cancellations()) {
                EnrollmentEntity applied = enrollment(CURRENT_USER_ID, EnrollmentStatus.APPLIED);
                cancel.accept(applied.getId());
                verify(classMapper).updateEnrolledCount(applied.getClassId(), 9);
            }
            verify(enrollmentMapper, never()).updateWaitingNos(any(), anyInt(), any());
        }

        @Test
        void 대기가_취소되면_뒤의_대기_순번만_당긴다() {
            //1. 대기 2번을 취소
            for (Consumer<UUID> cancel : cancellations()) {
                EnrollmentEntity waiting = enrollment(CURRENT_USER_ID, EnrollmentStatus.WAITING);
                waiting.setWaitingNo(2);
                cancel.accept(waiting.getId());

                //2. 2번 뒤의 순번을 당기는지 확인
                verify(enrollmentMapper).updateWaitingNos(eq(waiting.getClassId()), eq(2), any());
            }

            //3. 빈자리가 아니므로 승급하지 않고 점유 인원도 그대로인지 확인
            verify(enrollmentMapper, never()).selectFirstWaiting(any());
            verify(classMapper, never()).updateEnrolledCount(any(), anyInt());
        }

        @Test
        void 차수를_잠그는_동안_승급된_대기는_신청의_취소로_처리한다() {
            for (Consumer<UUID> cancel : cancellations()) {
                //1. 처음 조회할 때는 대기이고 잠근 뒤에는 신청으로 승급된 수강 건 준비
                EnrollmentEntity waiting = enrollment(CURRENT_USER_ID, EnrollmentStatus.WAITING);
                EnrollmentEntity promoted = new EnrollmentEntity();
                promoted.setId(waiting.getId());
                promoted.setUserId(CURRENT_USER_ID);
                promoted.setClassId(waiting.getClassId());
                promoted.setStatus(EnrollmentStatus.APPLIED);
                when(enrollmentMapper.selectById(waiting.getId())).thenReturn(waiting, promoted);

                //2. 취소하면 신청이 차지하던 자리가 비는지 확인
                cancel.accept(waiting.getId());
                verify(enrollmentMapper).update(promoted, EnrollmentStatus.APPLIED);
                verify(classMapper).updateEnrolledCount(waiting.getClassId(), 9);
            }
        }

        private List<Consumer<UUID>> cancellations() {
            return List.of(id -> enrollmentService.cancel(id),
                    id -> enrollmentService.reject(id, rejectRequest("사유")),
                    id -> enrollmentService.forceCancel(id, forceCancelRequest("사유")));
        }
    }

    @Nested
    @DisplayName("다른 모듈이 묻는 수강 판단")
    class Judgment {

        @Test
        void 수강_중인지는_그_차수에_수강_중인_건이_있는지로_판단한다() {
            //1. KIM이 수강 중인 차수 준비
            UUID classId = UUID.randomUUID();
            when(enrollmentMapper.existsByStatuses(classId, KIM, List.of(EnrollmentStatus.ENROLLED)))
                    .thenReturn(true);

            //2. 그 사용자와 그 차수만 참인지 확인
            assertThat(enrollmentService.isEnrolled(classId, KIM)).isTrue();
            assertThat(enrollmentService.isEnrolled(classId, LEE)).isFalse();
            assertThat(enrollmentService.isEnrolled(UUID.randomUUID(), KIM)).isFalse();
        }

        @Test
        void 자기_수강_건인지는_사용자와_차수와_수강_중인_상태가_모두_맞아야_한다() {
            //1. KIM의 수강 중인 건 준비
            EnrollmentEntity enrolled = enrollment(KIM, EnrollmentStatus.ENROLLED);
            UUID classId = enrolled.getClassId();

            //2. 모두 맞으면 참이고 하나라도 다르면 거짓인지 확인
            assertThat(enrollmentService.isOwnEnrolled(enrolled.getId(), KIM, classId)).isTrue();
            assertThat(enrollmentService.isOwnEnrolled(enrolled.getId(), LEE, classId)).isFalse();
            assertThat(enrollmentService.isOwnEnrolled(enrolled.getId(), KIM, UUID.randomUUID())).isFalse();
            assertThat(enrollmentService.isOwnEnrolled(UUID.randomUUID(), KIM, classId)).isFalse();

            //3. 수강 중이 아닌 상태는 모두 거짓인지 확인
            for (EnrollmentStatus status : EnrollmentStatus.values()) {
                if (status != EnrollmentStatus.ENROLLED) {
                    EnrollmentEntity other = enrollment(KIM, status);
                    assertThat(enrollmentService.isOwnEnrolled(other.getId(), KIM, other.getClassId())).isFalse();
                }
            }
        }

        @Test
        void 수강_건의_본인인지는_상태와_상관없이_판단한다() {
            //1. KIM의 취소된 수강 건은 KIM만 참인지 확인
            UUID canceled = enrollment(KIM, EnrollmentStatus.CANCELED).getId();
            assertThat(enrollmentService.isOwner(canceled, KIM)).isTrue();
            assertThat(enrollmentService.isOwner(canceled, LEE)).isFalse();

            //2. 없는 수강 건은 거짓인지 확인
            assertThat(enrollmentService.isOwner(UUID.randomUUID(), KIM)).isFalse();
        }

        @Test
        void 수강_권한이_없는_사용자의_요청에서도_판단한다() {
            //1. 아무 권한이 없는 사용자로 로그인
            login(Roles.LEARNER, Set.of());

            //2. 오류 없이 판단하는지 확인
            EnrollmentEntity enrolled = enrollment(KIM, EnrollmentStatus.ENROLLED);
            assertThat(enrollmentService.isEnrolled(enrolled.getClassId(), LEE)).isFalse();
            assertThat(enrollmentService.isOwnEnrolled(enrolled.getId(), KIM, enrolled.getClassId())).isTrue();
            assertThat(enrollmentService.isOwner(enrolled.getId(), KIM)).isTrue();
        }
    }

    @Nested
    @DisplayName("수료 판정, 수강 기간 만료 처리")
    class SystemProcess {

        @Test
        void 진도율이_수료_최소_진도율_이상이면_진도를_충족한다() {
            //1. 최소 진도율이 80%인 차수의 수강 건 준비
            EnrollmentEntity enrolled = enrollment(KIM, EnrollmentStatus.ENROLLED);

            //2. 80%부터 충족하는지 확인
            enrolled.setProgressRate(new BigDecimal("79.99"));
            assertThat(isProgressSatisfied(enrolled.getId())).isFalse();
            enrolled.setProgressRate(new BigDecimal("80.00"));
            assertThat(isProgressSatisfied(enrolled.getId())).isTrue();
            enrolled.setProgressRate(new BigDecimal("100.00"));
            assertThat(isProgressSatisfied(enrolled.getId())).isTrue();
        }

        @Test
        void 수강_중이_아니거나_없는_수강_건은_진도를_충족하지_않는다() {
            //1. 진도율이 100%여도 수강 중이 아니면 거짓인지 확인
            EnrollmentEntity expired = enrollment(KIM, EnrollmentStatus.EXPIRED);
            expired.setProgressRate(new BigDecimal("100.00"));
            assertThat(isProgressSatisfied(expired.getId())).isFalse();

            //2. 없는 수강 건도 거짓인지 확인
            assertThat(isProgressSatisfied(UUID.randomUUID())).isFalse();
        }

        @Test
        void 수강_중인_건을_수료로_변경하고_수료_일시를_남긴다() {
            //1. 수강 중인 건을 수료 처리
            EnrollmentEntity enrolled = enrollment(KIM, EnrollmentStatus.ENROLLED);
            SystemContextUtil.runAsSystem(() -> enrollmentService.complete(enrolled.getId()));

            //2. 수료로 저장했는지 확인
            verify(enrollmentMapper).update(enrolled, EnrollmentStatus.ENROLLED);
            assertThat(enrolled.getStatus()).isEqualTo(EnrollmentStatus.COMPLETED);
            assertThat(enrolled.isCompleted()).isTrue();
            assertThat(enrolled.getCompletedAt()).isNotNull();

            //3. 점유 인원을 변경하거나 대기자를 승급하지 않는지 확인
            verify(classMapper, never()).updateEnrolledCount(any(), anyInt());
            verify(enrollmentMapper, never()).selectFirstWaiting(any());
        }

        @Test
        void 수강_중이_아니면_수료로_변경하지_않고_넘어간다() {
            //1. 이미 수료했거나 만료된 건, 없는 수강 건을 수료 처리
            UUID completed = enrollment(KIM, EnrollmentStatus.COMPLETED).getId();
            UUID expired = enrollment(KIM, EnrollmentStatus.EXPIRED).getId();
            for (UUID enrollmentId : List.of(completed, expired, UUID.randomUUID())) {
                SystemContextUtil.runAsSystem(() -> enrollmentService.complete(enrollmentId));
            }

            //2. 오류 없이 넘어가고 저장하지 않는지 확인
            verify(enrollmentMapper, never()).update(any(), any());
        }

        @Test
        void 오늘을_기준으로_만료로_변경하고_건수를_반환한다() {
            //1. 매퍼가 두 건을 변경하는 상태에서 만료 처리
            LocalDate today = LocalDate.of(2026, 4, 1);
            when(enrollmentMapper.updateExpired(eq(today), any())).thenReturn(2);

            //2. 변경한 건수를 반환하는지 확인
            assertThat(SystemContextUtil.<Integer>callAsSystem(() -> enrollmentService.expire(today))).isEqualTo(2);
        }

        @Test
        void 사용자는_시스템_처리를_실행할_수_없다() {
            //1. 모든 수강 권한을 가진 과정 총괄 관리자도 403인지 확인
            UUID enrollmentId = enrollment(KIM, EnrollmentStatus.ENROLLED).getId();
            for (ThrowingCallable call : List.<ThrowingCallable>of(
                    () -> enrollmentService.isProgressSatisfied(enrollmentId),
                    () -> enrollmentService.complete(enrollmentId),
                    () -> enrollmentService.expire(LocalDate.now()))) {
                assertThatThrownBy(call).isInstanceOfSatisfying(ApiException.class,
                        e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
            }
            verify(enrollmentMapper, never()).update(any(), any());
            verify(enrollmentMapper, never()).updateExpired(any(), any());
        }

        private boolean isProgressSatisfied(UUID enrollmentId) {
            return SystemContextUtil.<Boolean>callAsSystem(
                    () -> enrollmentService.isProgressSatisfied(enrollmentId));
        }
    }

    /**
     * 신청을 처리하는 요청의 범위 밖. 담당하지 않거나 강사로만 지정된 차수의 수강 건과 운영자 자신의 수강 건은 없는 수강 건과 같은
     * 404이다.
     */
    private void assertOutOfScopeNotFound(Consumer<UUID> call) {
        login(Roles.COURSE_OPERATOR);
        UUID notAssigned = enrollment(KIM, EnrollmentStatus.APPLIED).getId();
        UUID own = enrollment(CURRENT_USER_ID, EnrollmentStatus.APPLIED).getId();
        EnrollmentEntity teaching = enrollment(KIM, EnrollmentStatus.APPLIED);
        assign(teaching.getClassId(), ClassStaffRole.INSTRUCTOR);
        for (UUID enrollmentId : List.of(notAssigned, own, teaching.getId(), UUID.randomUUID())) {
            assertNotFound(() -> call.accept(enrollmentId), "enrollmentId", enrollmentId);
        }
        assertNothingChanged();
    }

    private void assertNothingChanged() {
        verify(enrollmentMapper, never()).update(any(), any());
        verify(enrollmentMapper, never()).updateWaitingNos(any(), anyInt(), any());
        verify(classMapper, never()).updateEnrolledCount(any(), anyInt());
    }

    /** 목록 조회에서 매퍼에 넘어간 조회 조건. 건수도 같은 조건으로 세는지 함께 확인한다. */
    private EnrollmentQueryCriteria searchedCriteria() {
        ArgumentCaptor<EnrollmentQueryCriteria> captor = ArgumentCaptor.forClass(EnrollmentQueryCriteria.class);
        verify(enrollmentMapper).selectList(captor.capture());
        verify(enrollmentMapper).selectCount(captor.getValue());
        return captor.getValue();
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

    /** 요청 객체의 검증에서 난 입력 오류 */
    private static void assertInvalid(ThrowingCallable call, String... paths) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ConstraintViolationException.class,
                e -> assertThat(e.getConstraintViolations()).extracting(v -> v.getPropertyPath().toString())
                        .containsExactlyInAnyOrder(paths));
    }

    /** Service의 본문에서 난 입력 오류 */
    private static void assertViolation(ThrowingCallable call, String field, ErrorCode reason) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ApiException.class, e -> {
            assertThat(e.getCode()).isEqualTo(CommonErrorCode.COMMON_VALIDATION_FAILED);
            assertThat(e.getViolations()).extracting(FieldViolation::field, FieldViolation::reason)
                    .containsExactly(tuple(field, reason));
        });
    }

    private static void assertForbidden(ThrowingCallable call, String permission) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ApiException.class, e -> {
            assertThat(e.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
            assertThat(e.getCode()).isEqualTo(CommonErrorCode.COMMON_FORBIDDEN);
            assertThat(e.getDetails()).containsEntry("permission", permission);
        });
    }

    /** BOM을 뺀 파일의 줄 */
    private static List<String> lines(ExportFile file) {
        return new String(file.getContent(), StandardCharsets.UTF_8).substring(1).lines().toList();
    }

    /** 신청을 받는 모집 중인 차수를 준비한다. 수료 최소 진도율은 80%이다. */
    private ClassEntity courseClass(int capacity, int enrolledCount) {
        ClassEntity courseClass = new ClassEntity();
        courseClass.setStatus(ClassStatus.OPEN);
        courseClass.setApplyStartAt(Instant.now().minusSeconds(3600));
        courseClass.setApplyEndAt(Instant.now().plusSeconds(3600));
        courseClass.setCapacity(capacity);
        courseClass.setEnrolledCount(enrolledCount);
        courseClass.setMinProgressRate(new BigDecimal("80.00"));
        when(classMapper.selectById(courseClass.getId())).thenReturn(courseClass);
        when(classMapper.selectByIdForUpdate(courseClass.getId())).thenReturn(courseClass);
        return courseClass;
    }

    /** 점유 인원이 10명인 새 차수의 수강 건을 준비한다. 대기이면 순번은 1이다. */
    private EnrollmentEntity enrollment(UUID userId, EnrollmentStatus status) {
        EnrollmentEntity enrollment = new EnrollmentEntity();
        enrollment.setUserId(userId);
        enrollment.setClassId(courseClass(10, 10).getId());
        enrollment.setStatus(status);
        enrollment.setWaitingNo(status == EnrollmentStatus.WAITING ? 1 : null);
        enrollment.setAppliedAt(APPLIED_AT);
        enrollment.setUpdatedAt(APPLIED_AT);
        when(enrollmentMapper.selectById(enrollment.getId())).thenReturn(enrollment);
        return enrollment;
    }

    /** 매퍼가 신청자와 차수, 학습 현황을 함께 읽어 반환할 수강 건 */
    private static EnrollmentOverviewEntity overview(EnrollmentStatus status) {
        EnrollmentOverviewEntity enrollment = new EnrollmentOverviewEntity();
        enrollment.setId(UUID.randomUUID());
        enrollment.setUserId(KIM);
        enrollment.setUserName("김학습");
        enrollment.setEmail("kim@example.com");
        enrollment.setClassId(UUID.randomUUID());
        enrollment.setClassTitle("스프링 기초");
        enrollment.setStatus(status);
        enrollment.setAppliedAt(APPLIED_AT);
        enrollment.setApprovedAt(APPROVED_AT);
        enrollment.setStartDate(LocalDate.of(2026, 2, 1));
        enrollment.setEndDate(LocalDate.of(2026, 3, 31));
        enrollment.setProgressRate(new BigDecimal("30.00"));
        enrollment.setCompletedLessons(3);
        enrollment.setTotalLessons(10);
        enrollment.setAssignmentDone(1);
        enrollment.setAssignmentTotal(2);
        enrollment.setExamPassed(4);
        enrollment.setExamTotal(5);
        enrollment.setSurveyDone(6);
        enrollment.setSurveyTotal(7);
        return enrollment;
    }

    private static EnrollmentRejectRequest rejectRequest(String reason) {
        EnrollmentRejectRequest request = new EnrollmentRejectRequest();
        request.setReason(reason);
        return request;
    }

    private static EnrollmentForceCancelRequest forceCancelRequest(String reason) {
        EnrollmentForceCancelRequest request = new EnrollmentForceCancelRequest();
        request.setReason(reason);
        return request;
    }

    /** 현재 사용자를 그 차수의 담당자로 지정한다. */
    private void assign(UUID classId, ClassStaffRole staffRole) {
        when(classMapper.existsStaff(classId, CURRENT_USER_ID, staffRole)).thenReturn(true);
    }

    /** 수강의 권한을 모두 가진 사용자로 로그인한다. 역할은 다룰 수 있는 범위만 정한다. */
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
