package com.example.lms.classes.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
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
import java.util.TimeZone;
import java.util.UUID;
import java.util.function.Consumer;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.assertj.core.groups.Tuple;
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
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import com.example.lms.ServiceTestConfig;
import com.example.lms.classes.common.ClassCreatedEvent;
import com.example.lms.classes.common.ClassPermissions;
import com.example.lms.classes.repository.ClassMapper;
import com.example.lms.classes.repository.EnrollmentMapper;
import com.example.lms.classes.repository.LessonMapper;
import com.example.lms.classes.repository.dto.ApplyStatus;
import com.example.lms.classes.repository.dto.ClassCopiedCountsEntity;
import com.example.lms.classes.repository.dto.ClassEntity;
import com.example.lms.classes.repository.dto.ClassExportEntity;
import com.example.lms.classes.repository.dto.ClassOverviewEntity;
import com.example.lms.classes.repository.dto.ClassQueryCriteria;
import com.example.lms.classes.repository.dto.ClassStaffEntity;
import com.example.lms.classes.repository.dto.ClassStaffRole;
import com.example.lms.classes.repository.dto.ClassStatus;
import com.example.lms.classes.repository.dto.EnrollmentStatus;
import com.example.lms.classes.repository.dto.LessonEntity;
import com.example.lms.classes.service.dto.ClassAssignRequest;
import com.example.lms.classes.service.dto.ClassAssigneesResponse;
import com.example.lms.classes.service.dto.ClassAssigneesResponse.Assignee;
import com.example.lms.classes.service.dto.ClassCopiedResponse;
import com.example.lms.classes.service.dto.ClassCreateRequest;
import com.example.lms.classes.service.dto.ClassExportRequest;
import com.example.lms.classes.service.dto.ClassResponse;
import com.example.lms.classes.service.dto.ClassResponse.StaffSummary;
import com.example.lms.classes.service.dto.ClassSearchRequest;
import com.example.lms.classes.service.dto.ClassSort;
import com.example.lms.classes.service.dto.ClassStatusResponse;
import com.example.lms.classes.service.dto.ClassUpdateRequest;
import com.example.lms.classes.service.dto.ClassWarning;
import com.example.lms.common.error.ApiException;
import com.example.lms.common.error.ApiException.FieldViolation;
import com.example.lms.common.error.CommonErrorCode;
import com.example.lms.common.file.ExportFile;
import com.example.lms.common.paging.PageQuery;
import com.example.lms.common.paging.PageResponse;
import com.example.lms.course.repository.dto.CourseStatus;
import com.example.lms.course.service.CourseService;
import com.example.lms.course.service.dto.CourseLessonResponse;
import com.example.lms.course.service.dto.CourseResponse;
import com.example.lms.identity.service.UserService;
import com.example.lms.security.AuthContextLoader;
import com.example.lms.security.CurrentUser;
import com.example.lms.security.Roles;

import jakarta.validation.ConstraintViolationException;

/**
 * 차수의 기능을 유스케이스별로 묶어 확인한다. 매퍼와 다른 모듈의 Service는 목으로 대체하고, Service가 매퍼에 무엇을 넘기고 응답에
 * 무엇을 담는지를 확인한다. 넘긴 조건대로 SQL이 거르고 정렬하는지는 {@code ClassMapperTest}가 확인한다. 권한 확인과 검증도
 * 실제로 동작한다({@link ServiceTestConfig}).
 */
@SpringJUnitConfig({ServiceTestConfig.class, ClassService.class, ClassAccessChecker.class})
@RecordApplicationEvents
class ClassServiceTest {

    private static final UUID CURRENT_USER_ID = UUID.fromString("019b0000-0000-7000-8000-000000000001");
    private static final UUID KIM = UUID.fromString("019b0000-0000-7000-8000-000000000002");
    private static final UUID LEE = UUID.fromString("019b0000-0000-7000-8000-000000000003");

    // 지금이 신청 기간 안이 되도록 시작은 지난 일시, 종료는 먼 미래이다
    private static final Instant APPLY_START_AT = Instant.parse("2026-01-01T00:00:00Z");
    private static final Instant APPLY_END_AT = Instant.parse("2099-01-10T00:00:00Z");
    private static final LocalDate START_DATE = LocalDate.of(2099, 2, 1);
    private static final LocalDate END_DATE = LocalDate.of(2099, 3, 31);

    private static final Set<String> PERMISSIONS = Set.of(ClassPermissions.READ, ClassPermissions.CREATE,
            ClassPermissions.UPDATE, ClassPermissions.EXPORT, ClassPermissions.ASSIGN, ClassPermissions.OPEN,
            ClassPermissions.CLOSE);

    @Autowired
    private ClassService classService;

    @MockitoBean
    private ClassMapper classMapper;

    @MockitoBean
    private LessonMapper lessonMapper;

    @MockitoBean
    private EnrollmentMapper enrollmentMapper;

    @MockitoBean
    private CourseService courseService;

    @MockitoBean
    private UserService userService;

    @BeforeEach
    void 과정_총괄_관리자이고_저장은_성공한다() {
        LocaleContextHolder.setDefaultTimeZone(TimeZone.getTimeZone("Asia/Seoul"));
        login(Roles.COURSE_MANAGER);
        when(classMapper.update(any(), any())).thenReturn(1);
        when(classMapper.selectOverviewById(any(), any(), any()))
                .thenAnswer(invocation -> overview(invocation.getArgument(0)));
        when(classMapper.selectCopiedCounts(any())).thenReturn(new ClassCopiedCountsEntity());
    }

    /** 기본 시간대는 다른 테스트가 사용하므로 삭제하지 않고 요청의 시간대만 삭제한다. */
    @AfterEach
    void clear() {
        LocaleContextHolder.resetLocaleContext();
        SecurityContextHolder.clearContext();
    }

    @Test
    void 차수나_사용자의_ID가_null이면_입력_오류를_반환한다() {
        //1. ID에 null을 넘기면 그 파라미터의 입력 오류를 반환하는지 확인
        assertInvalid(() -> classService.get(null), "get.classId");
        assertInvalid(() -> classService.update(null, updateRequest()), "update.classId");
        assertInvalid(() -> classService.open(null), "open.classId");
        assertInvalid(() -> classService.close(null), "close.classId");
        assertInvalid(() -> classService.assign(null, assignRequest(List.of(), List.of())), "assign.classId");
        assertInvalid(() -> classService.isOperator(null, KIM), "isOperator.classId");
        assertInvalid(() -> classService.isOperator(UUID.randomUUID(), null), "isOperator.userId");
        assertInvalid(() -> classService.isInstructor(null, KIM), "isInstructor.classId");
        assertInvalid(() -> classService.isInstructor(UUID.randomUUID(), null), "isInstructor.userId");
        assertInvalid(() -> classService.isStaff(null, KIM), "isStaff.classId");
        assertInvalid(() -> classService.isStaff(UUID.randomUUID(), null), "isStaff.userId");
    }

    @Nested
    @DisplayName("개설 차수 목록 조회")
    class Search {

        // ---------- 차수를 조회한다 ----------

        @Test
        void 차수가_신청_상태와_인원과_담당자의_이름과_함께_조회된다() {
            //1. 매퍼가 반환할 담당자가 있는 차수와 없는 차수, 전체 건수 준비
            ClassOverviewEntity spring = overview(UUID.randomUUID());
            spring.setEnrolledCount(30);
            spring.setWaitingCount(2);
            spring.setLessonCount(10);
            spring.setApplyStatus(ApplyStatus.APPLIED);
            spring.setMyEnrollmentStatus(EnrollmentStatus.WAITING);
            ClassOverviewEntity java = overview(UUID.randomUUID());
            java.setApplyStatus(ApplyStatus.OPEN);
            when(classMapper.selectList(any())).thenReturn(List.of(java, spring));
            when(classMapper.selectCount(any())).thenReturn(21L);
            when(classMapper.selectStaffsByClassIds(List.of(java.getId(), spring.getId()))).thenReturn(List.of(
                    staff(spring.getId(), KIM, ClassStaffRole.OPERATOR, "김운영"),
                    staff(spring.getId(), LEE, ClassStaffRole.OPERATOR, "이운영"),
                    staff(spring.getId(), KIM, ClassStaffRole.INSTRUCTOR, "김운영")));

            //2. 목록 조회
            PageResponse<ClassResponse> response = classService.search(new ClassSearchRequest());

            //3. 차수가 매퍼가 준 순서대로 인원, 차시 수와 함께 담겼는지 확인
            assertThat(response.getItems())
                    .extracting(ClassResponse::getId, ClassResponse::getEnrolledCount, ClassResponse::getWaitingCount,
                            ClassResponse::getLessonCount)
                    .containsExactly(tuple(java.getId(), 0, 0L, 0L), tuple(spring.getId(), 30, 2L, 10L));

            //4. 신청 가능 여부와 현재 사용자의 신청 상태가 담겼는지 확인. 신청 기록이 없으면 null이다
            assertThat(response.getItems())
                    .extracting(ClassResponse::getApplyStatus, ClassResponse::getMyEnrollmentStatus)
                    .containsExactly(tuple(ApplyStatus.OPEN, null),
                            tuple(ApplyStatus.APPLIED, EnrollmentStatus.WAITING));

            //5. 차수마다 자기 담당자만 자리별로 담겼는지 확인
            assertThat(response.getItems().get(0).getOperators()).isEmpty();
            assertThat(response.getItems().get(0).getInstructors()).isEmpty();
            assertThat(response.getItems().get(1).getOperators())
                    .extracting(StaffSummary::getUserId, StaffSummary::getName)
                    .containsExactly(tuple(KIM, "김운영"), tuple(LEE, "이운영"));
            assertThat(response.getItems().get(1).getInstructors())
                    .extracting(StaffSummary::getUserId, StaffSummary::getName)
                    .containsExactly(tuple(KIM, "김운영"));

            //6. 전체 건수와 페이지 수가 담겼는지 확인
            assertThat(response.getTotalElements()).isEqualTo(21);
            assertThat(response.getTotalPages()).isEqualTo(2);
        }

        @Test
        void 조회할_수_있는_차수가_없으면_빈_목록이다() {
            //1. 차수가 없는 상태에서 조회
            PageResponse<ClassResponse> response = classService.search(new ClassSearchRequest());

            //2. 오류 없이 빈 목록과 0건인지 확인
            assertThat(response.getItems()).isEmpty();
            assertThat(response.getTotalElements()).isZero();
        }

        @Test
        void 과정_총괄_관리자에게는_모든_차수가_조회된다() {
            //1. 조건 없이 조회
            ClassQueryCriteria criteria = search(new ClassSearchRequest());

            //2. 범위와 거르는 조건이 없고 기본 페이지와 기본 정렬인지 확인
            assertThat(criteria.getVisibleUserId()).isNull();
            assertThat(criteria.getStaffUserId()).isNull();
            assertThat(criteria.getKeyword()).isNull();
            assertThat(criteria.getStatus()).isNull();
            assertThat(criteria.getCourseId()).isNull();
            assertThat(criteria.getApplyStatus()).isNull();
            assertThat(criteria.getPage()).isEqualTo(new PageQuery<>(0, 20, ClassSort.CREATED_AT_DESC));

            //3. 신청 상태를 현재 사용자와 지금을 기준으로 정하는지 확인
            assertThat(criteria.getCurrentUserId()).isEqualTo(CURRENT_USER_ID);
            assertThat(criteria.getNow()).isBetween(Instant.now().minusSeconds(60), Instant.now());
        }

        @Test
        void 그_밖의_사용자에게는_준비_상태가_아닌_차수와_담당하는_차수만_조회된다() {
            for (String role : List.of(Roles.LEARNER, Roles.COURSE_OPERATOR, Roles.COURSE_INSTRUCTOR)) {
                //1. 전체 범위가 아닌 역할로 로그인
                clearInvocations(classMapper);
                login(role);

                //2. 현재 사용자가 조회할 수 있는 차수로 한정했는지 확인
                assertThat(search(new ClassSearchRequest()).getVisibleUserId()).isEqualTo(CURRENT_USER_ID);
            }
        }

        // ---------- 검색하여 조회한다 ----------

        @Test
        void 과정명과_상태와_과정과_신청_가능_여부로_조회한다() {
            //1. 검색어, 상태, 과정, 신청 가능 여부를 선택한 요청 준비
            ClassSearchRequest request = new ClassSearchRequest();
            request.setKeyword("스프링");
            request.setStatus(ClassStatus.OPEN);
            request.setCourseId(UUID.randomUUID());
            request.setApplyStatus(ApplyStatus.FULL);

            //2. 조회
            ClassQueryCriteria criteria = search(request);

            //3. 선택한 값을 모두 조건으로 넘겼는지 확인
            assertThat(criteria.getKeyword()).isEqualTo("스프링");
            assertThat(criteria.getStatus()).isEqualTo(ClassStatus.OPEN);
            assertThat(criteria.getCourseId()).isEqualTo(request.getCourseId());
            assertThat(criteria.getApplyStatus()).isEqualTo(ApplyStatus.FULL);
        }

        @Test
        void 담당자로_지정된_차수만_조회한다() {
            //1. 담당 차수만 선택한 요청 준비
            ClassSearchRequest request = new ClassSearchRequest();
            request.setMine(true);

            //2. 과정 총괄 관리자도 담당자로 지정된 차수로 한정하는지 확인
            assertThat(search(request).getStaffUserId()).isEqualTo(CURRENT_USER_ID);
        }

        // ---------- 정렬과 페이지를 선택하여 조회한다 ----------

        @Test
        void 선택한_정렬로_페이지_단위로_조회한다() {
            //1. 신청 종료가 빠른 순으로 10건씩 나눈 두 번째 페이지 요청 준비
            ClassSearchRequest request = new ClassSearchRequest();
            request.setPage(1);
            request.setSize(10);
            request.setSort(List.of("applyEndAt,asc"));

            //2. 페이지와 정렬을 조건으로 넘겼는지 확인
            assertThat(search(request).getPage()).isEqualTo(new PageQuery<>(1, 10, ClassSort.APPLY_END_AT_ASC));
        }

        // ---------- 허용 범위를 벗어난 요청에는 오류를 반환한다 ----------

        @Test
        void 검색어가_50자를_초과하면_오류를_반환한다() {
            //1. 51자이면 입력 오류를 반환하는지 확인
            ClassSearchRequest tooLong = new ClassSearchRequest();
            tooLong.setKeyword("가".repeat(51));
            assertInvalid(() -> classService.search(tooLong), "search.request.keyword");

            //2. 50자는 조회되는지 확인
            ClassSearchRequest max = new ClassSearchRequest();
            max.setKeyword("가".repeat(50));
            assertThat(search(max).getKeyword()).hasSize(50);
        }

        @Test
        void 페이지가_허용_범위_밖이면_오류를_반환한다() {
            //1. 페이지 번호가 음수이거나 건수가 1~100을 벗어나면 입력 오류를 반환하는지 확인
            ClassSearchRequest negativePage = new ClassSearchRequest();
            negativePage.setPage(-1);
            assertInvalid(() -> classService.search(negativePage), "search.request.page");
            for (int size : new int[] { 0, 101 }) {
                ClassSearchRequest request = new ClassSearchRequest();
                request.setSize(size);
                assertInvalid(() -> classService.search(request), "search.request.size");
            }
        }

        @Test
        void 허용하지_않는_정렬이면_오류를_반환한다() {
            //1. 정원순을 선택하면 입력 오류를 반환하는지 확인
            ClassSearchRequest request = new ClassSearchRequest();
            request.setSort(List.of("capacity,asc"));
            assertInvalid(() -> classService.search(request), "search.request.sort");
        }

        @Test
        void 조회_권한이_없으면_403이다() {
            //1. 조회 권한이 없는 사용자로 로그인
            loginWithout(ClassPermissions.READ);

            //2. 목록을 조회하면 403인지 확인
            assertForbidden(() -> classService.search(new ClassSearchRequest()), ClassPermissions.READ);
        }

        /** 목록을 조회하고 매퍼에 넘어간 조회 조건을 반환한다. 건수도 같은 조건으로 세는지 함께 확인한다. */
        private ClassQueryCriteria search(ClassSearchRequest request) {
            classService.search(request);

            ArgumentCaptor<ClassQueryCriteria> captor = ArgumentCaptor.forClass(ClassQueryCriteria.class);
            verify(classMapper).selectList(captor.capture());
            verify(classMapper).selectCount(captor.getValue());
            return captor.getValue();
        }
    }

    @Nested
    @DisplayName("차수 상세 조회")
    class Get {

        @Test
        void 차수의_소개와_기간과_정원과_수료_기준과_담당자가_조회된다() {
            //1. 학습자로 로그인하고 모집 중인 차수와 담당자 준비
            login(Roles.LEARNER);
            UUID classId = courseClass(ClassStatus.OPEN).getId();
            ClassOverviewEntity overview = overview(classId);
            overview.setApplyStatus(ApplyStatus.APPLIED);
            overview.setMyEnrollmentStatus(EnrollmentStatus.APPLIED);
            when(classMapper.selectOverviewById(any(), any(), any())).thenReturn(overview);
            staffs(classId, staff(classId, KIM, ClassStaffRole.OPERATOR, "김운영"),
                    staff(classId, LEE, ClassStaffRole.INSTRUCTOR, "이강사"));

            //2. 상세 조회
            ClassResponse response = classService.get(classId);

            //3. 차수의 값이 담겼는지 확인
            assertThat(response.getId()).isEqualTo(classId);
            assertThat(response.getCourseId()).isEqualTo(overview.getCourseId());
            assertThat(response.getCourseVersion()).isEqualTo(3);
            assertThat(response.getTitle()).isEqualTo("스프링 기초");
            assertThat(response.getCohortName()).isEqualTo("1기");
            assertThat(response.getDescription()).isEqualTo("설명");
            assertThat(response.getStatus()).isEqualTo(ClassStatus.OPEN);
            assertThat(response.getApplyStartAt()).isEqualTo(APPLY_START_AT);
            assertThat(response.getApplyEndAt()).isEqualTo(APPLY_END_AT);
            assertThat(response.getStartDate()).isEqualTo(START_DATE);
            assertThat(response.getEndDate()).isEqualTo(END_DATE);
            assertThat(response.getCapacity()).isEqualTo(30);
            assertThat(response.getMinProgressRate()).isEqualByComparingTo("80");
            assertThat(response.getCreatedBy()).isEqualTo(overview.getCreatedBy());

            //4. 담당자의 이름과 현재 사용자의 신청 상태가 담겼는지 확인
            assertThat(response.getOperators()).extracting(StaffSummary::getName).containsExactly("김운영");
            assertThat(response.getInstructors()).extracting(StaffSummary::getName).containsExactly("이강사");
            assertThat(response.getApplyStatus()).isEqualTo(ApplyStatus.APPLIED);
            assertThat(response.getMyEnrollmentStatus()).isEqualTo(EnrollmentStatus.APPLIED);

            //5. 신청 상태를 현재 사용자를 기준으로 조회했는지, 복제 건수는 개설할 때만 담는지 확인
            verify(classMapper).selectOverviewById(any(), eq(CURRENT_USER_ID), any());
            assertThat(response.getCopied()).isNull();
        }

        @Test
        void 준비_상태의_차수는_과정_총괄_관리자와_그_차수의_담당자가_조회한다() {
            //1. 준비 상태의 차수 준비
            UUID operating = courseClass(ClassStatus.DRAFT).getId();
            UUID teaching = courseClass(ClassStatus.DRAFT).getId();
            assign(operating, ClassStaffRole.OPERATOR);
            assign(teaching, ClassStaffRole.INSTRUCTOR);

            //2. 과정 총괄 관리자는 담당자가 아니어도 조회하는지 확인
            UUID notAssigned = courseClass(ClassStatus.DRAFT).getId();
            assertThat(classService.get(notAssigned).getId()).isEqualTo(notAssigned);

            //3. 운영자와 강사는 지정된 차수를 조회하는지 확인
            login(Roles.COURSE_OPERATOR);
            assertThat(classService.get(operating).getId()).isEqualTo(operating);
            login(Roles.COURSE_INSTRUCTOR);
            assertThat(classService.get(teaching).getId()).isEqualTo(teaching);
        }

        @Test
        void 마감된_차수는_담당자가_아니어도_조회된다() {
            //1. 학습자가 마감된 차수를 조회하면 조회되는지 확인
            login(Roles.LEARNER);
            UUID classId = courseClass(ClassStatus.CLOSED).getId();
            assertThat(classService.get(classId).getId()).isEqualTo(classId);
        }

        @Test
        void 담당하지_않는_준비_상태의_차수는_없는_차수와_같은_404이다() {
            //1. 학습자와 다른 차수의 운영자는 준비 상태의 차수를 찾을 수 없는지 확인
            UUID classId = courseClass(ClassStatus.DRAFT).getId();
            for (String role : List.of(Roles.LEARNER, Roles.COURSE_OPERATOR)) {
                login(role);
                assertNotFound(() -> classService.get(classId), classId);
            }

            //2. 없는 차수도 같은 응답인지 확인
            UUID missing = UUID.randomUUID();
            assertNotFound(() -> classService.get(missing), missing);
        }

        @Test
        void 조회_권한이_없으면_403이다() {
            //1. 조회 권한이 없는 사용자로 로그인
            loginWithout(ClassPermissions.READ);

            //2. 상세를 조회하면 403인지 확인
            assertForbidden(() -> classService.get(UUID.randomUUID()), ClassPermissions.READ);
        }
    }

    @Nested
    @DisplayName("차수 개설")
    class Create {

        @Test
        void 준비_상태의_차수를_과정의_버전과_개설자와_함께_저장한다() {
            //1. 앞뒤 공백이 있는 요청으로 개설
            CourseResponse course = course(CourseStatus.ACTIVE);
            ClassCreateRequest request = createRequest(course.getId());
            request.setCohortName(" 1기 ");
            request.setTitle(" 스프링 기초 ");
            ClassResponse response = classService.create(request);

            //2. 요청의 값이 저장되었는지 확인. 이름의 앞뒤 공백은 제거한다
            ClassEntity saved = savedClass();
            assertThat(saved.getCohortName()).isEqualTo("1기");
            assertThat(saved.getTitle()).isEqualTo("스프링 기초");
            assertThat(saved.getDescription()).isEqualTo("설명");
            assertThat(saved.getApplyStartAt()).isEqualTo(APPLY_START_AT);
            assertThat(saved.getApplyEndAt()).isEqualTo(APPLY_END_AT);
            assertThat(saved.getCapacity()).isEqualTo(30);
            assertThat(saved.getMinProgressRate()).isEqualByComparingTo("70");
            assertThat(saved.getStartDate()).isEqualTo(START_DATE);
            assertThat(saved.getEndDate()).isEqualTo(END_DATE);

            //3. 과정의 버전과 개설자를 남기고 점유 인원이 없는 준비 상태인지 확인
            assertThat(saved.getCourseId()).isEqualTo(course.getId());
            assertThat(saved.getCourseVersion()).isEqualTo(3);
            assertThat(saved.getStatus()).isEqualTo(ClassStatus.DRAFT);
            assertThat(saved.getEnrolledCount()).isZero();
            assertThat(saved.getCreatedBy()).isEqualTo(CURRENT_USER_ID);
            assertThat(response.getId()).isEqualTo(saved.getId());
        }

        @Test
        void 과정의_표준_차시를_차수의_차시로_복제한다() {
            //1. 차시가 둘인 과정 준비
            CourseResponse course = course(CourseStatus.ACTIVE);
            course.setLessons(List.of(courseLesson("1강", 1, 600, "/1.mp4"), courseLesson("2강", 2, 300, null)));

            //2. 개설
            classService.create(createRequest(course.getId()));

            //3. 차시마다 새 차수의 차시로 저장했는지 확인
            ArgumentCaptor<LessonEntity> lessons = ArgumentCaptor.forClass(LessonEntity.class);
            verify(lessonMapper, times(2)).insert(lessons.capture());
            UUID classId = savedClass().getId();
            assertThat(lessons.getAllValues())
                    .extracting(LessonEntity::getClassId, LessonEntity::getTitle, LessonEntity::getSortOrder,
                            LessonEntity::getDurationSec, LessonEntity::getContentUrl)
                    .containsExactly(tuple(classId, "1강", 1, 600, "/1.mp4"), tuple(classId, "2강", 2, 300, null));

            //4. 과정 차시와 다른 ID인지 확인
            assertThat(lessons.getAllValues()).extracting(LessonEntity::getId)
                    .doesNotContainAnyElementsOf(course.getLessons().stream().map(CourseLessonResponse::getId).toList());
        }

        @Test
        void 과제와_시험과_설문의_복제를_요청하고_복제한_건수를_반환한다(ApplicationEvents events) {
            //1. 복제한 뒤의 건수 준비
            ClassCopiedCountsEntity counts = new ClassCopiedCountsEntity();
            counts.setLessons(1);
            counts.setAssignments(2);
            counts.setExams(3);
            counts.setExamQuestions(4);
            counts.setSurveys(5);
            counts.setSurveyQuestions(6);
            when(classMapper.selectCopiedCounts(any())).thenReturn(counts);
            CourseResponse course = course(CourseStatus.ACTIVE);

            //2. 개설
            ClassCopiedResponse copied = classService.create(createRequest(course.getId())).getCopied();

            //3. 저장한 차수와 원본 과정으로 복제를 한 번 요청했는지 확인
            UUID classId = savedClass().getId();
            assertThat(events.stream(ClassCreatedEvent.class))
                    .extracting(ClassCreatedEvent::getClassId, ClassCreatedEvent::getCourseId)
                    .containsExactly(tuple(classId, course.getId()));

            //4. 그 차수의 건수가 응답에 담겼는지 확인
            verify(classMapper).selectCopiedCounts(classId);
            assertThat(copied)
                    .extracting(ClassCopiedResponse::getLessons, ClassCopiedResponse::getAssignments,
                            ClassCopiedResponse::getExams, ClassCopiedResponse::getExamQuestions,
                            ClassCopiedResponse::getSurveys, ClassCopiedResponse::getSurveyQuestions)
                    .containsExactly(1, 2, 3, 4, 5, 6);
        }

        @Test
        void 운영자와_강사를_함께_지정한다() {
            //1. 한 사용자를 운영자와 강사로 함께 지정한 요청 준비
            assignable(KIM, Roles.COURSE_OPERATOR);
            assignable(KIM, Roles.COURSE_INSTRUCTOR);
            assignable(LEE, Roles.COURSE_INSTRUCTOR);
            ClassCreateRequest request = createRequest(course(CourseStatus.ACTIVE).getId());
            request.setOperatorIds(List.of(KIM));
            request.setInstructorIds(List.of(KIM, LEE));

            //2. 개설
            classService.create(request);

            //3. 자리마다 현재 사용자가 지정한 것으로 저장했는지 확인
            UUID classId = savedClass().getId();
            assertThat(savedStaffs(3))
                    .extracting(ClassStaffEntity::getClassId, ClassStaffEntity::getUserId,
                            ClassStaffEntity::getStaffRole, ClassStaffEntity::getAssignedBy)
                    .containsExactlyInAnyOrder(tuple(classId, KIM, ClassStaffRole.OPERATOR, CURRENT_USER_ID),
                            tuple(classId, KIM, ClassStaffRole.INSTRUCTOR, CURRENT_USER_ID),
                            tuple(classId, LEE, ClassStaffRole.INSTRUCTOR, CURRENT_USER_ID));
        }

        @Test
        void 담당자와_최소_진도율이_누락된_경우_담당자_없이_과정의_기본값으로_개설한다() {
            //1. 최소 진도율과 담당자가 누락된 요청으로 개설
            ClassCreateRequest request = createRequest(course(CourseStatus.ACTIVE).getId());
            request.setMinProgressRate(null);
            classService.create(request);

            //2. 과정의 기본 최소 진도율로 저장하고 담당자는 저장하지 않았는지 확인
            assertThat(savedClass().getMinProgressRate()).isEqualByComparingTo("75.5");
            verify(classMapper, never()).insertStaff(any());
        }

        @Test
        void 필수_항목이_누락된_경우_개설할_수_없다() {
            //1. 빈 요청이면 필수 항목마다 입력 오류를 반환하는지 확인
            assertInvalid(() -> classService.create(new ClassCreateRequest()), "create.request.courseId",
                    "create.request.cohortName", "create.request.title", "create.request.applyStartAt",
                    "create.request.applyEndAt", "create.request.capacity", "create.request.startDate",
                    "create.request.endDate");

            //2. 차수명과 과정명은 공백뿐이어도 오류를 반환하는지 확인
            ClassCreateRequest blank = createRequest(UUID.randomUUID());
            blank.setCohortName(" ");
            blank.setTitle(" ");
            assertInvalid(() -> classService.create(blank), "create.request.cohortName", "create.request.title");
            assertNotCreated();
        }

        @Test
        void 길이나_범위가_올바르지_않으면_개설할_수_없다() {
            //1. 최대보다 1 큰 값이면 입력 오류를 반환하는지 확인
            ClassCreateRequest tooLong = createRequest(UUID.randomUUID());
            tooLong.setCohortName("가".repeat(101));
            tooLong.setTitle("가".repeat(201));
            tooLong.setDescription("가".repeat(10_001));
            tooLong.setMinProgressRate(new BigDecimal("100.01"));
            assertInvalid(() -> classService.create(tooLong), "create.request.cohortName", "create.request.title",
                    "create.request.description", "create.request.minProgressRate");

            //2. 최소보다 작은 값이면 입력 오류를 반환하는지 확인
            ClassCreateRequest tooSmall = createRequest(UUID.randomUUID());
            tooSmall.setCapacity(0);
            tooSmall.setMinProgressRate(new BigDecimal("-1"));
            assertInvalid(() -> classService.create(tooSmall), "create.request.capacity",
                    "create.request.minProgressRate");
            assertNotCreated();

            //3. 경계의 값은 저장되는지 확인
            ClassCreateRequest max = createRequest(course(CourseStatus.ACTIVE).getId());
            max.setCohortName("가".repeat(100));
            max.setTitle("가".repeat(200));
            max.setDescription("가".repeat(10_000));
            max.setMinProgressRate(new BigDecimal("100"));
            max.setCapacity(1);
            classService.create(max);
            assertThat(savedClass().getTitle()).hasSize(200);
        }

        @Test
        void 신청_시작이_신청_종료보다_빠르지_않거나_학습_시작일이_종료일보다_늦으면_개설할_수_없다() {
            //1. 신청 시작과 종료가 같으면 신청 종료의 입력 오류를 반환하는지 확인
            ClassCreateRequest samePeriod = createRequest(UUID.randomUUID());
            samePeriod.setApplyStartAt(APPLY_END_AT);
            assertInvalid(() -> classService.create(samePeriod), "create.request.applyEndAt");

            //2. 학습 시작일이 종료일보다 늦으면 학습 종료일의 입력 오류를 반환하는지 확인
            ClassCreateRequest reversed = createRequest(UUID.randomUUID());
            reversed.setStartDate(END_DATE.plusDays(1));
            assertInvalid(() -> classService.create(reversed), "create.request.endDate");
            assertNotCreated();

            //3. 학습 시작일과 종료일은 같아도 개설되는지 확인
            ClassCreateRequest oneDay = createRequest(course(CourseStatus.ACTIVE).getId());
            oneDay.setStartDate(END_DATE);
            classService.create(oneDay);
            assertThat(savedClass().getStartDate()).isEqualTo(END_DATE);
        }

        @Test
        void 신청_종료가_학습_종료일이_끝난_뒤이면_개설할_수_없다() {
            //1. 서버의 기본 시간대에서 학습 종료일의 다음 날 0시이면 오류를 반환하는지 확인
            ClassCreateRequest nextDay = createRequest(course(CourseStatus.ACTIVE).getId());
            nextDay.setApplyEndAt(Instant.parse("2099-04-01T00:00:00+09:00"));
            assertViolations(() -> classService.create(nextDay), tuple("endDate", CommonErrorCode.COMMON_ORDERED));
            assertNotCreated();

            //2. 학습 종료일의 마지막 시각은 개설되는지 확인
            ClassCreateRequest lastMoment = createRequest(course(CourseStatus.ACTIVE).getId());
            lastMoment.setApplyEndAt(Instant.parse("2099-03-31T23:59:59.999+09:00"));
            classService.create(lastMoment);
            verify(classMapper).insert(any());
        }

        @Test
        void 학습_종료일은_요청의_시간대의_날짜로_해석한다() {
            //1. 요청의 시간대를 뉴욕으로 지정
            // 서울의 4월 1일 0시는 뉴욕의 3월 31일이므로 학습 종료일이 끝나기 전이다
            LocaleContextHolder.setTimeZone(TimeZone.getTimeZone("America/New_York"));
            ClassCreateRequest request = createRequest(course(CourseStatus.ACTIVE).getId());
            request.setApplyEndAt(Instant.parse("2099-04-01T00:00:00+09:00"));

            //2. 개설되는지 확인
            classService.create(request);
            verify(classMapper).insert(any());
        }

        @Test
        void 지정할_수_없는_사용자를_담당자로_지정하면_개설할_수_없다() {
            //1. 강사 역할만 가진 사용자 준비
            assignable(KIM, Roles.COURSE_INSTRUCTOR);

            //2. 운영자로 지정하면 오류를 반환하는지 확인
            ClassCreateRequest operator = createRequest(course(CourseStatus.ACTIVE).getId());
            operator.setOperatorIds(List.of(KIM));
            assertViolations(() -> classService.create(operator),
                    tuple("operatorIds", CommonErrorCode.COMMON_INVALID_REFERENCE));

            //3. 같은 사용자가 중복되면 오류를 반환하는지 확인
            ClassCreateRequest duplicate = createRequest(course(CourseStatus.ACTIVE).getId());
            duplicate.setInstructorIds(List.of(KIM, KIM));
            assertViolations(() -> classService.create(duplicate),
                    tuple("instructorIds", CommonErrorCode.COMMON_DUPLICATE_VALUE));
            assertNotCreated();
        }

        @Test
        void 사용_중단된_과정으로는_개설할_수_없다(ApplicationEvents events) {
            //1. 사용 중단된 과정으로 개설하면 오류를 반환하는지 확인
            UUID courseId = course(CourseStatus.DEPRECATED).getId();
            assertRejected(() -> classService.create(createRequest(courseId)), "courseId", courseId);

            //2. 저장도 복제 요청도 하지 않았는지 확인
            assertNotCreated();
            assertThat(events.stream(ClassCreatedEvent.class)).isEmpty();
        }

        @Test
        void 없는_과정이면_404이다() {
            //1. 과정 Service가 찾을 수 없다고 응답하는 과정 준비
            UUID courseId = UUID.randomUUID();
            when(courseService.get(courseId)).thenThrow(ApiException.notFound("courseId", courseId));

            //2. 같은 404를 반환하고 저장하지 않는지 확인
            assertNotFound(() -> classService.create(createRequest(courseId)), "courseId", courseId);
            assertNotCreated();
        }

        @Test
        void 과정_총괄_관리자가_아니면_개설_권한이_있어도_403이다() {
            //1. 개설 권한이 있는 운영자로 로그인
            login(Roles.COURSE_OPERATOR);

            //2. 개설하면 403이고 권한은 있으므로 필요한 권한을 응답에 포함하지 않는지 확인
            UUID courseId = course(CourseStatus.ACTIVE).getId();
            assertThatThrownBy(() -> classService.create(createRequest(courseId)))
                    .isInstanceOfSatisfying(ApiException.class, e -> {
                        assertThat(e.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                        assertThat(e.getCode()).isEqualTo(CommonErrorCode.COMMON_FORBIDDEN);
                        assertThat(e.getDetails()).isEmpty();
                    });
            assertNotCreated();
        }

        @Test
        void 개설_권한이_없으면_입력_오류가_있어도_403이다() {
            //1. 개설 권한이 없는 사용자로 로그인
            loginWithout(ClassPermissions.CREATE);

            //2. 빈 요청으로 개설해도 403인지 확인
            assertForbidden(() -> classService.create(new ClassCreateRequest()), ClassPermissions.CREATE);
        }

        private void assertNotCreated() {
            verify(classMapper, never()).insert(any());
            verify(classMapper, never()).insertStaff(any());
            verify(lessonMapper, never()).insert(any());
        }

        /** 버전 3이고 기본 최소 진도율이 75.5인 과정을 준비한다. */
        private CourseResponse course(CourseStatus status) {
            CourseResponse course = new CourseResponse();
            course.setId(UUID.randomUUID());
            course.setVersionNo(3);
            course.setStatus(status);
            course.setDefaultMinProgressRate(new BigDecimal("75.5"));
            course.setLessons(List.of());
            when(courseService.get(course.getId())).thenReturn(course);
            return course;
        }

        private static CourseLessonResponse courseLesson(String title, int sortOrder, int durationSec, String url) {
            CourseLessonResponse lesson = new CourseLessonResponse();
            lesson.setId(UUID.randomUUID());
            lesson.setTitle(title);
            lesson.setSortOrder(sortOrder);
            lesson.setDurationSec(durationSec);
            lesson.setContentUrl(url);
            return lesson;
        }

        private static ClassCreateRequest createRequest(UUID courseId) {
            ClassCreateRequest request = new ClassCreateRequest();
            request.setCourseId(courseId);
            request.setCohortName("1기");
            request.setTitle("스프링 기초");
            request.setDescription("설명");
            request.setApplyStartAt(APPLY_START_AT);
            request.setApplyEndAt(APPLY_END_AT);
            request.setCapacity(30);
            request.setMinProgressRate(new BigDecimal("70"));
            request.setStartDate(START_DATE);
            request.setEndDate(END_DATE);
            return request;
        }
    }

    @Nested
    @DisplayName("차수 정보 수정")
    class Update {

        @Test
        void 준비_상태의_차수는_모든_필드를_수정한다() {
            //1. 준비 상태의 차수와 모든 필드를 변경하는 요청 준비
            ClassEntity draft = courseClass(ClassStatus.DRAFT);
            Instant updatedAt = draft.getUpdatedAt();
            ClassUpdateRequest request = new ClassUpdateRequest();
            request.setCohortName(" 2기 ");
            request.setTitle(" 스프링 심화 ");
            request.setDescription("변경한 설명");
            request.setApplyStartAt(APPLY_START_AT.plusSeconds(60));
            request.setApplyEndAt(APPLY_END_AT.minusSeconds(60));
            request.setCapacity(10);
            request.setMinProgressRate(new BigDecimal("60"));
            request.setStartDate(START_DATE.minusDays(1));
            request.setEndDate(END_DATE.minusDays(1));

            //2. 수정
            ClassResponse response = classService.update(draft.getId(), request);

            //3. 변경한 값과 수정 일시를 저장했는지 확인. 상태는 그대로이다
            assertThat(draft.getCohortName()).isEqualTo("2기");
            assertThat(draft.getTitle()).isEqualTo("스프링 심화");
            assertThat(draft.getDescription()).isEqualTo("변경한 설명");
            assertThat(draft.getApplyStartAt()).isEqualTo(request.getApplyStartAt());
            assertThat(draft.getApplyEndAt()).isEqualTo(request.getApplyEndAt());
            assertThat(draft.getCapacity()).isEqualTo(10);
            assertThat(draft.getMinProgressRate()).isEqualByComparingTo("60");
            assertThat(draft.getStartDate()).isEqualTo(request.getStartDate());
            assertThat(draft.getEndDate()).isEqualTo(request.getEndDate());
            assertThat(draft.getUpdatedAt()).isAfter(updatedAt);
            verify(classMapper).update(draft, ClassStatus.DRAFT);

            //4. 저장한 뒤 다시 조회한 차수를 반환하는지 확인
            assertThat(response.getId()).isEqualTo(draft.getId());
            verify(classMapper).selectOverviewById(any(), any(), any());
        }

        @Test
        void 운영자는_운영하는_차수를_수정한다() {
            //1. 운영자로 지정된 차수 준비
            login(Roles.COURSE_OPERATOR);
            ClassEntity draft = courseClass(ClassStatus.DRAFT);
            assign(draft.getId(), ClassStaffRole.OPERATOR);

            //2. 수정되는지 확인
            classService.update(draft.getId(), updateRequest());
            verify(classMapper).update(draft, ClassStatus.DRAFT);
        }

        @Test
        void 모집_중인_차수는_과정명과_설명과_정원을_수정하고_신청_종료와_학습_종료일을_연장한다() {
            //1. 모집 중인 차수와 수정할 수 있는 필드만 변경하는 요청 준비
            ClassEntity open = courseClass(ClassStatus.OPEN);
            ClassUpdateRequest request = updateRequest();
            request.setTitle("변경한 과정명");
            request.setDescription("변경한 설명");
            request.setCapacity(50);
            request.setApplyEndAt(APPLY_END_AT.plusSeconds(1));
            request.setEndDate(END_DATE.plusDays(1));

            //2. 수정
            classService.update(open.getId(), request);

            //3. 모집 중인 채로 저장했는지 확인
            assertThat(open.getTitle()).isEqualTo("변경한 과정명");
            assertThat(open.getDescription()).isEqualTo("변경한 설명");
            assertThat(open.getCapacity()).isEqualTo(50);
            assertThat(open.getApplyEndAt()).isEqualTo(APPLY_END_AT.plusSeconds(1));
            assertThat(open.getEndDate()).isEqualTo(END_DATE.plusDays(1));
            assertThat(open.getStatus()).isEqualTo(ClassStatus.OPEN);
            verify(classMapper).update(open, ClassStatus.OPEN);
        }

        /** 전체 교체이므로 변경할 수 없는 필드도 요청에 포함된다. */
        @Test
        void 모집_중인_차수의_변경할_수_없는_필드도_지금과_같은_값이면_수정된다() {
            //1. 표기만 다르고 값은 같은 요청 준비
            ClassEntity open = courseClass(ClassStatus.OPEN);
            ClassUpdateRequest request = updateRequest();
            request.setCohortName(" 1기 ");
            request.setMinProgressRate(new BigDecimal("80"));

            //2. 수정되는지 확인
            classService.update(open.getId(), request);
            verify(classMapper).update(open, ClassStatus.OPEN);
        }

        @Test
        void 설명이_누락된_경우_null로_저장한다() {
            //1. 설명이 있는 차수를 설명이 누락된 요청으로 수정
            ClassEntity draft = courseClass(ClassStatus.DRAFT);
            ClassUpdateRequest request = updateRequest();
            request.setDescription(null);
            classService.update(draft.getId(), request);

            //2. 설명이 null인지 확인
            assertThat(draft.getDescription()).isNull();
        }

        @Test
        void 마감된_차수는_수정할_수_없다() {
            //1. 마감된 차수를 수정하면 오류를 반환하는지 확인
            UUID classId = courseClass(ClassStatus.CLOSED).getId();
            assertRejected(() -> classService.update(classId, updateRequest()), "classId", classId);
            verify(classMapper, never()).update(any(), any());
        }

        @Test
        void 모집_중인_차수의_차수명과_신청_시작과_학습_시작일과_최소_진도율은_변경할_수_없다() {
            //1. 필드 하나만 변경하면 그 필드의 오류를 반환하는지 확인
            assertNotEditable("cohortName", request -> request.setCohortName("2기"));
            assertNotEditable("applyStartAt", request -> request.setApplyStartAt(APPLY_START_AT.plusSeconds(1)));
            assertNotEditable("startDate", request -> request.setStartDate(START_DATE.plusDays(1)));
            assertNotEditable("minProgressRate", request -> request.setMinProgressRate(new BigDecimal("79.99")));
        }

        @Test
        void 모집_중인_차수의_신청_종료와_학습_종료일은_앞당길_수_없다() {
            //1. 신청 종료를 앞당기면 지금의 값을 포함한 오류를 반환하는지 확인
            UUID classId = courseClass(ClassStatus.OPEN).getId();
            ClassUpdateRequest applyEnd = updateRequest();
            applyEnd.setApplyEndAt(APPLY_END_AT.minusSeconds(1));
            assertViolations(() -> classService.update(classId, applyEnd),
                    tuple("applyEndAt", CommonErrorCode.COMMON_MIN));

            //2. 학습 종료일을 앞당기면 오류를 반환하는지 확인
            ClassUpdateRequest end = updateRequest();
            end.setEndDate(END_DATE.minusDays(1));
            assertViolations(() -> classService.update(classId, end), tuple("endDate", CommonErrorCode.COMMON_MIN));
            verify(classMapper, never()).update(any(), any());
        }

        @Test
        void 정원은_점유_인원보다_적을_수_없다() {
            //1. 점유 인원이 20명인 차수 준비
            ClassEntity open = courseClass(ClassStatus.OPEN);
            open.setEnrolledCount(20);

            //2. 정원을 19명으로 줄이면 오류를 반환하는지 확인
            ClassUpdateRequest tooSmall = updateRequest();
            tooSmall.setCapacity(19);
            assertViolations(() -> classService.update(open.getId(), tooSmall),
                    tuple("capacity", CommonErrorCode.COMMON_MIN));
            verify(classMapper, never()).update(any(), any());

            //3. 점유 인원과 같은 20명은 저장되는지 확인
            ClassUpdateRequest same = updateRequest();
            same.setCapacity(20);
            classService.update(open.getId(), same);
            assertThat(open.getCapacity()).isEqualTo(20);
        }

        @Test
        void 필수_항목이_누락된_경우_수정할_수_없다() {
            //1. 빈 요청이면 필수 항목마다 입력 오류를 반환하는지 확인
            UUID classId = courseClass(ClassStatus.DRAFT).getId();
            assertInvalid(() -> classService.update(classId, new ClassUpdateRequest()), "update.request.cohortName",
                    "update.request.title", "update.request.applyStartAt", "update.request.applyEndAt",
                    "update.request.capacity", "update.request.minProgressRate", "update.request.startDate",
                    "update.request.endDate");
            verify(classMapper, never()).update(any(), any());
        }

        @Test
        void 길이나_범위나_기간의_순서가_올바르지_않으면_수정할_수_없다() {
            //1. 길이와 범위를 벗어난 값이면 입력 오류를 반환하는지 확인
            UUID classId = courseClass(ClassStatus.DRAFT).getId();
            ClassUpdateRequest range = updateRequest();
            range.setCohortName("가".repeat(101));
            range.setTitle("가".repeat(201));
            range.setDescription("가".repeat(10_001));
            range.setCapacity(0);
            range.setMinProgressRate(new BigDecimal("101"));
            assertInvalid(() -> classService.update(classId, range), "update.request.cohortName",
                    "update.request.title", "update.request.description", "update.request.capacity",
                    "update.request.minProgressRate");

            //2. 신청 기간과 학습 기간의 끝이 시작보다 빠르면 입력 오류를 반환하는지 확인
            ClassUpdateRequest order = updateRequest();
            order.setApplyEndAt(APPLY_START_AT);
            order.setEndDate(START_DATE.minusDays(1));
            assertInvalid(() -> classService.update(classId, order), "update.request.applyEndAt",
                    "update.request.endDate");

            //3. 신청 종료가 학습 종료일이 끝난 뒤이면 오류를 반환하는지 확인
            ClassUpdateRequest afterEnd = updateRequest();
            afterEnd.setApplyEndAt(Instant.parse("2099-04-01T00:00:00+09:00"));
            assertViolations(() -> classService.update(classId, afterEnd),
                    tuple("endDate", CommonErrorCode.COMMON_ORDERED));
            verify(classMapper, never()).update(any(), any());
        }

        @Test
        void 조회한_뒤_다른_요청이_상태를_변경하여_저장되지_않으면_400이다() {
            //1. 저장할 때 상태나 점유 인원이 달라져 변경된 행이 없는 상태 준비
            UUID classId = courseClass(ClassStatus.DRAFT).getId();
            when(classMapper.update(any(), any())).thenReturn(0);

            //2. 오류를 반환하는지 확인
            assertRejected(() -> classService.update(classId, updateRequest()), "classId", classId);
        }

        @Test
        void 범위_밖의_차수는_없는_차수와_같은_404이다() {
            //1. 담당하지 않거나 강사로만 지정된 차수, 없는 차수가 모두 404인지 확인
            assertOutOfScopeNotFound(classId -> classService.update(classId, updateRequest()));
        }

        @Test
        void 수정_권한이_없으면_입력_오류가_있어도_403이다() {
            //1. 수정 권한이 없는 사용자로 로그인
            loginWithout(ClassPermissions.UPDATE);

            //2. 빈 요청으로 수정해도 403인지 확인
            assertForbidden(() -> classService.update(UUID.randomUUID(), new ClassUpdateRequest()),
                    ClassPermissions.UPDATE);
        }

        private void assertNotEditable(String field, Consumer<ClassUpdateRequest> change) {
            UUID classId = courseClass(ClassStatus.OPEN).getId();
            ClassUpdateRequest request = updateRequest();
            change.accept(request);
            assertViolations(() -> classService.update(classId, request),
                    tuple(field, CommonErrorCode.COMMON_NOT_ALLOWED_VALUE));
            verify(classMapper, never()).update(any(), any());
        }
    }

    @Nested
    @DisplayName("모집 시작")
    class Open {

        @Test
        void 준비_상태의_차수를_모집_중으로_변경한다() {
            //1. 차시와 강사가 있는 준비 상태의 차수 준비
            ClassEntity draft = draftWithLesson();
            staffs(draft.getId(), staff(draft.getId(), KIM, ClassStaffRole.INSTRUCTOR, "김강사"));

            //2. 오픈
            ClassStatusResponse response = classService.open(draft.getId());

            //3. 모집 중으로 저장했는지 확인
            assertThat(draft.getStatus()).isEqualTo(ClassStatus.OPEN);
            verify(classMapper).update(draft, ClassStatus.DRAFT);

            //4. 변경된 상태를 경고 없이 반환하는지 확인
            assertThat(response.getClassId()).isEqualTo(draft.getId());
            assertThat(response.getStatus()).isEqualTo(ClassStatus.OPEN);
            assertThat(response.getWarnings()).isEmpty();
        }

        @Test
        void 강사가_없으면_경고와_함께_오픈한다() {
            //1. 운영자만 있는 차수 준비
            ClassEntity draft = draftWithLesson();
            staffs(draft.getId(), staff(draft.getId(), KIM, ClassStaffRole.OPERATOR, "김운영"));

            //2. 오픈하면 경고를 반환하고 상태는 변경되는지 확인
            assertThat(classService.open(draft.getId()).getWarnings())
                    .containsExactly(ClassWarning.INSTRUCTOR_NOT_ASSIGNED);
            assertThat(draft.getStatus()).isEqualTo(ClassStatus.OPEN);
        }

        @Test
        void 준비_상태가_아닌_차수는_오픈할_수_없다() {
            //1. 모집 중이거나 마감된 차수를 오픈하면 오류를 반환하는지 확인
            for (ClassStatus status : List.of(ClassStatus.OPEN, ClassStatus.CLOSED)) {
                UUID classId = courseClass(status).getId();
                when(lessonMapper.selectCountByClassId(classId)).thenReturn(1L);
                assertRejected(() -> classService.open(classId), "classId", classId);
            }
            verify(classMapper, never()).update(any(), any());
        }

        @Test
        void 차시가_없는_차수는_오픈할_수_없다() {
            //1. 차시가 없는 차수를 오픈하면 오류를 반환하는지 확인
            UUID classId = courseClass(ClassStatus.DRAFT).getId();
            assertRejected(() -> classService.open(classId), "classId", classId);
            verify(classMapper, never()).update(any(), any());
        }

        @Test
        void 신청_기간이_종료된_차수는_오픈할_수_없다() {
            //1. 신청 종료가 지난 차수를 오픈하면 오류를 반환하는지 확인
            ClassEntity ended = draftWithLesson();
            ended.setApplyEndAt(Instant.now().minusSeconds(1));
            assertRejected(() -> classService.open(ended.getId()), "classId", ended.getId());
            verify(classMapper, never()).update(any(), any());

            //2. 신청 시작 전의 차수는 오픈되는지 확인
            ClassEntity notStarted = draftWithLesson();
            notStarted.setApplyStartAt(Instant.now().plusSeconds(3600));
            assertThat(classService.open(notStarted.getId()).getStatus()).isEqualTo(ClassStatus.OPEN);
        }

        @Test
        void 조회한_뒤_다른_요청이_상태를_변경하여_저장되지_않으면_400이다() {
            //1. 저장할 때 상태가 달라져 변경된 행이 없는 상태 준비
            UUID classId = draftWithLesson().getId();
            when(classMapper.update(any(), any())).thenReturn(0);

            //2. 오류를 반환하는지 확인
            assertRejected(() -> classService.open(classId), "classId", classId);
        }

        @Test
        void 범위_밖의_차수는_없는_차수와_같은_404이다() {
            //1. 담당하지 않거나 강사로만 지정된 차수, 없는 차수가 모두 404인지 확인
            assertOutOfScopeNotFound(classService::open);
        }

        @Test
        void 오픈_권한이_없으면_403이다() {
            //1. 오픈 권한이 없는 사용자로 로그인
            loginWithout(ClassPermissions.OPEN);

            //2. 오픈하면 403인지 확인
            assertForbidden(() -> classService.open(UUID.randomUUID()), ClassPermissions.OPEN);
        }

        private ClassEntity draftWithLesson() {
            ClassEntity draft = courseClass(ClassStatus.DRAFT);
            when(lessonMapper.selectCountByClassId(draft.getId())).thenReturn(1L);
            return draft;
        }
    }

    @Nested
    @DisplayName("모집 마감")
    class Close {

        @Test
        void 모집_중인_차수를_마감하고_수강_건은_변경하지_않는다() {
            //1. 모집 중인 차수를 마감
            ClassEntity open = courseClass(ClassStatus.OPEN);
            ClassStatusResponse response = classService.close(open.getId());

            //2. 마감으로 저장하고 경고 없이 반환하는지 확인
            assertThat(open.getStatus()).isEqualTo(ClassStatus.CLOSED);
            verify(classMapper).update(open, ClassStatus.OPEN);
            assertThat(response.getClassId()).isEqualTo(open.getId());
            assertThat(response.getStatus()).isEqualTo(ClassStatus.CLOSED);
            assertThat(response.getWarnings()).isEmpty();

            //3. 수강 건은 남은 신청이 있는지 조회만 했는지 확인
            verify(enrollmentMapper).existsPending(open.getId());
            verifyNoMoreInteractions(enrollmentMapper);
        }

        @Test
        void 처리하지_않은_신청이나_대기가_있으면_경고와_함께_마감한다() {
            //1. 신청이나 대기가 남은 차수 준비
            ClassEntity open = courseClass(ClassStatus.OPEN);
            when(enrollmentMapper.existsPending(open.getId())).thenReturn(true);

            //2. 마감하면 경고를 반환하고 상태는 변경되는지 확인
            assertThat(classService.close(open.getId()).getWarnings())
                    .containsExactly(ClassWarning.PENDING_ENROLLMENTS_EXIST);
            assertThat(open.getStatus()).isEqualTo(ClassStatus.CLOSED);
        }

        @Test
        void 모집_중이_아닌_차수는_마감할_수_없다() {
            //1. 준비 상태이거나 이미 마감된 차수를 마감하면 오류를 반환하는지 확인
            for (ClassStatus status : List.of(ClassStatus.DRAFT, ClassStatus.CLOSED)) {
                UUID classId = courseClass(status).getId();
                assertRejected(() -> classService.close(classId), "classId", classId);
            }
            verify(classMapper, never()).update(any(), any());
        }

        @Test
        void 조회한_뒤_다른_요청이_상태를_변경하여_저장되지_않으면_400이다() {
            //1. 저장할 때 상태가 달라져 변경된 행이 없는 상태 준비
            UUID classId = courseClass(ClassStatus.OPEN).getId();
            when(classMapper.update(any(), any())).thenReturn(0);

            //2. 오류를 반환하는지 확인
            assertRejected(() -> classService.close(classId), "classId", classId);
        }

        @Test
        void 범위_밖의_차수는_없는_차수와_같은_404이다() {
            //1. 담당하지 않거나 강사로만 지정된 차수, 없는 차수가 모두 404인지 확인
            assertOutOfScopeNotFound(classService::close);
        }

        @Test
        void 마감_권한이_없으면_403이다() {
            //1. 마감 권한이 없는 사용자로 로그인
            loginWithout(ClassPermissions.CLOSE);

            //2. 마감하면 403인지 확인
            assertForbidden(() -> classService.close(UUID.randomUUID()), ClassPermissions.CLOSE);
        }
    }

    @Nested
    @DisplayName("담당자 지정")
    class Assign {

        @Test
        void 운영자와_강사를_여러_명_지정하고_이름과_이메일을_반환한다() {
            //1. 담당자가 없는 차수와 지정할 수 있는 사용자 준비
            UUID classId = courseClass(ClassStatus.DRAFT).getId();
            assignable(KIM, Roles.COURSE_OPERATOR);
            assignable(LEE, Roles.COURSE_OPERATOR);
            assignable(KIM, Roles.COURSE_INSTRUCTOR);
            when(classMapper.selectStaffsByClassIds(List.of(classId))).thenReturn(List.of(), List.of(
                    staff(classId, KIM, ClassStaffRole.OPERATOR, "김운영"),
                    staff(classId, KIM, ClassStaffRole.INSTRUCTOR, "김운영"),
                    staff(classId, LEE, ClassStaffRole.OPERATOR, "이운영")));

            //2. 한 사용자를 운영자와 강사로 함께 지정
            ClassAssigneesResponse response = classService.assign(classId,
                    assignRequest(List.of(KIM, LEE), List.of(KIM)));

            //3. 자리마다 지정 일시와 지정한 사용자를 남겼는지 확인
            List<ClassStaffEntity> saved = savedStaffs(3);
            assertThat(saved)
                    .extracting(ClassStaffEntity::getClassId, ClassStaffEntity::getUserId,
                            ClassStaffEntity::getStaffRole, ClassStaffEntity::getAssignedBy)
                    .containsExactlyInAnyOrder(tuple(classId, KIM, ClassStaffRole.OPERATOR, CURRENT_USER_ID),
                            tuple(classId, LEE, ClassStaffRole.OPERATOR, CURRENT_USER_ID),
                            tuple(classId, KIM, ClassStaffRole.INSTRUCTOR, CURRENT_USER_ID));
            assertThat(saved).extracting(ClassStaffEntity::getAssignedAt).doesNotContainNull();

            //4. 저장한 뒤의 담당자가 이름, 이메일과 함께 담겼는지 확인
            assertThat(response.getClassId()).isEqualTo(classId);
            assertThat(response.getOperators())
                    .extracting(Assignee::getUserId, Assignee::getName, Assignee::getEmail)
                    .containsExactly(tuple(KIM, "김운영", KIM + "@example.com"),
                            tuple(LEE, "이운영", LEE + "@example.com"));
            assertThat(response.getInstructors()).extracting(Assignee::getUserId).containsExactly(KIM);
        }

        @Test
        void 목록에_없는_담당자는_해제하고_유지되는_담당자는_그대로_둔다() {
            //1. 운영자가 KIM, 강사가 KIM인 차수 준비
            UUID classId = courseClass(ClassStatus.OPEN).getId();
            staffs(classId, staff(classId, KIM, ClassStaffRole.OPERATOR, "김운영"),
                    staff(classId, KIM, ClassStaffRole.INSTRUCTOR, "김운영"));
            assignable(LEE, Roles.COURSE_OPERATOR);
            assignable(KIM, Roles.COURSE_INSTRUCTOR);

            //2. 운영자만 LEE로 교체
            classService.assign(classId, assignRequest(List.of(LEE), List.of(KIM)));

            //3. 운영자 KIM만 해제하고 LEE만 저장했는지 확인. 강사 KIM은 다시 저장하지 않는다
            verify(classMapper).deleteStaff(classId, KIM, ClassStaffRole.OPERATOR);
            verify(classMapper, times(1)).deleteStaff(any(), any(), any());
            assertThat(savedStaffs(1)).extracting(ClassStaffEntity::getUserId, ClassStaffEntity::getStaffRole)
                    .containsExactly(tuple(LEE, ClassStaffRole.OPERATOR));
        }

        @Test
        void 이미_한_자리에_지정된_사용자를_다른_자리에도_지정한다() {
            //1. 운영자가 KIM인 차수 준비
            UUID classId = courseClass(ClassStatus.DRAFT).getId();
            staffs(classId, staff(classId, KIM, ClassStaffRole.OPERATOR, "김운영"));
            assignable(KIM, Roles.COURSE_OPERATOR);
            assignable(KIM, Roles.COURSE_INSTRUCTOR);

            //2. 운영자는 그대로 두고 강사로도 지정하면 강사 자리만 저장하는지 확인
            classService.assign(classId, assignRequest(List.of(KIM), List.of(KIM)));
            assertThat(savedStaffs(1)).extracting(ClassStaffEntity::getUserId, ClassStaffEntity::getStaffRole)
                    .containsExactly(tuple(KIM, ClassStaffRole.INSTRUCTOR));
            verify(classMapper, never()).deleteStaff(any(), any(), any());
        }

        @Test
        void 빈_목록이면_그_자리의_담당자를_모두_해제한다() {
            //1. 운영자와 강사가 있는 차수 준비
            UUID classId = courseClass(ClassStatus.DRAFT).getId();
            when(classMapper.selectStaffsByClassIds(List.of(classId))).thenReturn(
                    List.of(staff(classId, KIM, ClassStaffRole.OPERATOR, "김운영"),
                            staff(classId, LEE, ClassStaffRole.INSTRUCTOR, "이강사")), List.of());

            //2. 두 자리를 모두 비우면 모두 해제하고 빈 목록을 반환하는지 확인
            ClassAssigneesResponse response = classService.assign(classId, assignRequest(List.of(), List.of()));
            verify(classMapper).deleteStaff(classId, KIM, ClassStaffRole.OPERATOR);
            verify(classMapper).deleteStaff(classId, LEE, ClassStaffRole.INSTRUCTOR);
            verify(classMapper, never()).insertStaff(any());
            assertThat(response.getOperators()).isEmpty();
            assertThat(response.getInstructors()).isEmpty();
        }

        @Test
        void 어느_상태의_차수에도_지정한다() {
            //1. 상태마다 지정되는지 확인
            assignable(KIM, Roles.COURSE_OPERATOR);
            for (ClassStatus status : ClassStatus.values()) {
                classService.assign(courseClass(status).getId(), assignRequest(List.of(KIM), List.of()));
            }
            savedStaffs(ClassStatus.values().length);
        }

        @Test
        void 그_자리의_역할을_가진_활성_사용자가_아니면_지정할_수_없다() {
            //1. 운영자 역할만 가진 활성 사용자와, 역할이 없거나 비활성인 사용자 준비
            UUID classId = courseClass(ClassStatus.DRAFT).getId();
            assignable(KIM, Roles.COURSE_OPERATOR);

            //2. 지정할 수 없는 사용자가 하나라도 있으면 그 목록의 오류를 반환하는지 확인
            assertViolations(() -> classService.assign(classId, assignRequest(List.of(KIM, LEE), List.of())),
                    tuple("operatorIds", CommonErrorCode.COMMON_INVALID_REFERENCE));
            assertViolations(() -> classService.assign(classId, assignRequest(List.of(KIM), List.of(KIM))),
                    tuple("instructorIds", CommonErrorCode.COMMON_INVALID_REFERENCE));
            assertViolations(
                    () -> classService.assign(classId, assignRequest(Collections.singletonList(null), List.of())),
                    tuple("operatorIds", CommonErrorCode.COMMON_INVALID_REFERENCE));
            assertNotChanged();
        }

        @Test
        void 같은_목록에_같은_사용자가_중복되면_지정할_수_없다() {
            //1. 운영자나 강사의 목록에 같은 사용자가 두 번 있으면 오류를 반환하는지 확인
            UUID classId = courseClass(ClassStatus.DRAFT).getId();
            assignable(KIM, Roles.COURSE_OPERATOR);
            assignable(KIM, Roles.COURSE_INSTRUCTOR);
            assertViolations(() -> classService.assign(classId, assignRequest(List.of(KIM, KIM), List.of())),
                    tuple("operatorIds", CommonErrorCode.COMMON_DUPLICATE_VALUE));
            assertViolations(() -> classService.assign(classId, assignRequest(List.of(), List.of(KIM, KIM))),
                    tuple("instructorIds", CommonErrorCode.COMMON_DUPLICATE_VALUE));
            assertNotChanged();
        }

        @Test
        void 운영자나_강사의_목록이_누락된_경우_지정할_수_없다() {
            //1. 두 목록이 누락된 요청이면 입력 오류를 반환하는지 확인
            UUID classId = courseClass(ClassStatus.DRAFT).getId();
            assertInvalid(() -> classService.assign(classId, new ClassAssignRequest()), "assign.request.operatorIds",
                    "assign.request.instructorIds");
            assertNotChanged();
        }

        @Test
        void 과정_총괄_관리자가_아니면_담당하는_차수도_없는_차수와_같은_404이다() {
            //1. 운영자로 지정된 차수 준비
            UUID classId = courseClass(ClassStatus.DRAFT).getId();
            assign(classId, ClassStaffRole.OPERATOR);

            //2. 지정 권한이 있는 운영자도 찾을 수 없는지 확인
            login(Roles.COURSE_OPERATOR);
            assertNotFound(() -> classService.assign(classId, assignRequest(List.of(), List.of())), classId);

            //3. 없는 차수도 같은 응답인지 확인
            login(Roles.COURSE_MANAGER);
            UUID missing = UUID.randomUUID();
            assertNotFound(() -> classService.assign(missing, assignRequest(List.of(), List.of())), missing);
        }

        @Test
        void 지정_권한이_없으면_403이다() {
            //1. 지정 권한이 없는 사용자로 로그인
            loginWithout(ClassPermissions.ASSIGN);

            //2. 지정하면 403인지 확인
            assertForbidden(() -> classService.assign(UUID.randomUUID(), new ClassAssignRequest()),
                    ClassPermissions.ASSIGN);
        }

        private void assertNotChanged() {
            verify(classMapper, never()).insertStaff(any());
            verify(classMapper, never()).deleteStaff(any(), any(), any());
        }
    }

    @Nested
    @DisplayName("차수 목록 추출")
    class Export {

        private static final String HEADER = "id,title,cohortName,status,applyStartAt,applyEndAt,startDate,endDate,"
                + "capacity,enrolledCount,waitingCount,operators,instructors";

        @Test
        void 차수를_담당자의_이름과_함께_csv_파일로_추출한다() {
            //1. 매퍼가 반환할 담당자가 있는 차수와 없는 차수 준비
            ClassExportEntity spring = exportClass("김운영;이운영", "박강사");
            ClassExportEntity java = exportClass(null, null);
            when(classMapper.selectExportList(any())).thenReturn(List.of(spring, java));

            //2. 형식을 선택하지 않고 추출
            ExportFile file = classService.export(new ClassExportRequest());

            //3. 열 이름과 차수마다 한 줄이 있는 csv인지 확인
            String values = ",스프링 기초,1기,OPEN,2026-01-01T00:00:00Z,2099-01-10T00:00:00Z,2099-02-01,2099-03-31,30,30,2,";
            assertThat(file.getFileName()).isEqualTo("classes.csv");
            assertThat(lines(file)).containsExactly(HEADER, spring.getId() + values + "김운영;이운영,박강사",
                    java.getId() + values + ",");
        }

        @Test
        void 목록과_같은_조건으로_페이지_없이_추출한다() {
            //1. 모든 조건을 선택한 요청 준비
            ClassExportRequest request = new ClassExportRequest();
            request.setFormat("csv");
            request.setKeyword("스프링");
            request.setStatus(ClassStatus.CLOSED);
            request.setCourseId(UUID.randomUUID());
            request.setApplyStatus(ApplyStatus.CLOSED);

            //2. 선택한 값을 모두 조건으로 넘겼는지 확인
            ClassQueryCriteria criteria = export(request);
            assertThat(criteria.getKeyword()).isEqualTo("스프링");
            assertThat(criteria.getStatus()).isEqualTo(ClassStatus.CLOSED);
            assertThat(criteria.getCourseId()).isEqualTo(request.getCourseId());
            assertThat(criteria.getApplyStatus()).isEqualTo(ApplyStatus.CLOSED);
            assertThat(criteria.getCurrentUserId()).isEqualTo(CURRENT_USER_ID);
            assertThat(criteria.getNow()).isNotNull();

            //3. 상한을 초과하는지 확인할 수 있게 상한보다 한 건 많게 조회했는지 확인
            assertThat(criteria.getPage())
                    .isEqualTo(new PageQuery<>(0, ExportFile.MAX_ROWS + 1, ClassSort.CREATED_AT_DESC));
        }

        @Test
        void 과정_총괄_관리자는_모든_차수를_추출하고_담당_차수만_선택할_수도_있다() {
            //1. 조건이 없으면 담당자로 한정하지 않는지 확인
            assertThat(export(new ClassExportRequest()).getStaffUserId()).isNull();

            //2. 담당 차수만 선택하면 현재 사용자로 한정하는지 확인
            clearInvocations(classMapper);
            ClassExportRequest mine = new ClassExportRequest();
            mine.setMine(true);
            assertThat(export(mine).getStaffUserId()).isEqualTo(CURRENT_USER_ID);
        }

        @Test
        void 그_밖의_사용자는_담당하는_차수만_추출한다() {
            //1. 운영자로 로그인하고 조건 없이 추출하면 담당하는 차수로 한정하는지 확인
            login(Roles.COURSE_OPERATOR);
            assertThat(export(new ClassExportRequest()).getStaffUserId()).isEqualTo(CURRENT_USER_ID);
        }

        @Test
        void 일치하는_차수가_없으면_열_이름만_있는_파일이다() {
            //1. 일치하는 차수가 없는 상태에서 추출하면 열 이름만 있는지 확인
            assertThat(lines(classService.export(new ClassExportRequest()))).containsExactly(HEADER);
        }

        @Test
        void 추출할_차수가_상한을_초과하면_오류를_반환한다() {
            //1. 상한보다 한 건 많은 차수 준비
            when(classMapper.selectExportList(any()))
                    .thenReturn(Collections.nCopies(ExportFile.MAX_ROWS + 1, exportClass(null, null)));

            //2. 추출하면 상한 초과의 오류를 반환하는지 확인
            assertViolations(() -> classService.export(new ClassExportRequest()),
                    tuple("format", CommonErrorCode.COMMON_LIMIT_EXCEEDED));
        }

        @Test
        void 지원하지_않는_형식이거나_검색어가_50자를_초과하면_오류를_반환한다() {
            //1. xlsx를 선택하면 오류를 반환하는지 확인
            ClassExportRequest xlsx = new ClassExportRequest();
            xlsx.setFormat("xlsx");
            assertViolations(() -> classService.export(xlsx),
                    tuple("format", CommonErrorCode.COMMON_NOT_ALLOWED_VALUE));

            //2. 검색어가 51자이면 입력 오류를 반환하는지 확인
            ClassExportRequest tooLong = new ClassExportRequest();
            tooLong.setKeyword("가".repeat(51));
            assertInvalid(() -> classService.export(tooLong), "export.request.keyword");
        }

        @Test
        void 추출_권한이_없으면_403이다() {
            //1. 추출 권한이 없는 사용자로 로그인
            loginWithout(ClassPermissions.EXPORT);

            //2. 추출하면 403인지 확인
            assertForbidden(() -> classService.export(new ClassExportRequest()), ClassPermissions.EXPORT);
        }

        /** 추출하고 매퍼에 넘어간 조회 조건을 반환한다. */
        private ClassQueryCriteria export(ClassExportRequest request) {
            classService.export(request);

            ArgumentCaptor<ClassQueryCriteria> captor = ArgumentCaptor.forClass(ClassQueryCriteria.class);
            verify(classMapper).selectExportList(captor.capture());
            return captor.getValue();
        }

        private static ClassExportEntity exportClass(String operatorNames, String instructorNames) {
            ClassExportEntity courseClass = new ClassExportEntity();
            courseClass.setId(UUID.randomUUID());
            courseClass.setTitle("스프링 기초");
            courseClass.setCohortName("1기");
            courseClass.setStatus(ClassStatus.OPEN);
            courseClass.setApplyStartAt(APPLY_START_AT);
            courseClass.setApplyEndAt(APPLY_END_AT);
            courseClass.setStartDate(START_DATE);
            courseClass.setEndDate(END_DATE);
            courseClass.setCapacity(30);
            courseClass.setEnrolledCount(30);
            courseClass.setWaitingCount(2);
            courseClass.setOperatorNames(operatorNames);
            courseClass.setInstructorNames(instructorNames);
            return courseClass;
        }
    }

    @Nested
    @DisplayName("다른 모듈이 묻는 담당자 판단")
    class Staff {

        @Test
        void 담당자인지는_그_사용자가_지정된_자리만으로_판단한다() {
            //1. KIM이 운영자로 지정된 차수와 강사로 지정된 차수 준비
            // 현재 사용자나 역할, 권한과 상관없이 받은 사용자가 그 차수에 지정되어 있는지만 확인한다
            UUID operating = UUID.randomUUID();
            UUID teaching = UUID.randomUUID();
            when(classMapper.existsStaff(operating, KIM, ClassStaffRole.OPERATOR)).thenReturn(true);
            when(classMapper.existsStaff(teaching, KIM, ClassStaffRole.INSTRUCTOR)).thenReturn(true);

            //2. 운영자와 강사를 자리별로 판단하는지 확인
            assertThat(classService.isOperator(operating, KIM)).isTrue();
            assertThat(classService.isInstructor(operating, KIM)).isFalse();
            assertThat(classService.isOperator(teaching, KIM)).isFalse();
            assertThat(classService.isInstructor(teaching, KIM)).isTrue();

            //3. 담당자는 어느 자리든 지정되어 있으면 참인지 확인
            assertThat(classService.isStaff(operating, KIM)).isTrue();
            assertThat(classService.isStaff(teaching, KIM)).isTrue();

            //4. 지정되지 않은 사용자와 없는 차수는 거짓인지 확인
            assertThat(classService.isOperator(operating, LEE)).isFalse();
            assertThat(classService.isInstructor(teaching, LEE)).isFalse();
            assertThat(classService.isStaff(operating, LEE)).isFalse();
            assertThat(classService.isStaff(UUID.randomUUID(), KIM)).isFalse();
        }

        @Test
        void 조회_권한이_없으면_403이다() {
            //1. 조회 권한이 없는 사용자로 로그인
            loginWithout(ClassPermissions.READ);

            //2. 담당자인지 물으면 403인지 확인
            UUID classId = UUID.randomUUID();
            assertForbidden(() -> classService.isOperator(classId, KIM), ClassPermissions.READ);
            assertForbidden(() -> classService.isInstructor(classId, KIM), ClassPermissions.READ);
            assertForbidden(() -> classService.isStaff(classId, KIM), ClassPermissions.READ);
        }
    }

    /** 차수를 변경하는 요청의 범위 밖. 담당하지 않거나 강사로만 지정된 차수는 없는 차수와 같은 404이다. */
    private void assertOutOfScopeNotFound(Consumer<UUID> call) {
        login(Roles.COURSE_OPERATOR);
        UUID notAssigned = courseClass(ClassStatus.OPEN).getId();
        UUID teaching = courseClass(ClassStatus.OPEN).getId();
        assign(teaching, ClassStaffRole.INSTRUCTOR);
        for (UUID classId : List.of(notAssigned, teaching, UUID.randomUUID())) {
            assertNotFound(() -> call.accept(classId), classId);
        }
        verify(classMapper, never()).update(any(), any());
    }

    private static void assertNotFound(ThrowingCallable call, UUID classId) {
        assertNotFound(call, "classId", classId);
    }

    private static void assertNotFound(ThrowingCallable call, String idName, UUID id) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ApiException.class, e -> {
            assertThat(e.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
            assertThat(e.getDetails()).containsExactly(Map.entry(idName, id));
        });
    }

    /** 지금의 상태에서는 할 수 없는 요청의 오류 */
    private static void assertRejected(ThrowingCallable call, String idName, UUID id) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ApiException.class, e -> {
            assertThat(e.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
            assertThat(e.getCode()).isEqualTo(CommonErrorCode.COMMON_INVALID_STATE);
            assertThat(e.getDetails()).containsEntry(idName, id);
        });
    }

    /** 요청 객체의 검증에서 난 입력 오류 */
    private static void assertInvalid(ThrowingCallable call, String... paths) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ConstraintViolationException.class,
                e -> assertThat(e.getConstraintViolations()).extracting(v -> v.getPropertyPath().toString())
                        .containsExactlyInAnyOrder(paths));
    }

    /** Service의 본문에서 난 입력 오류. 위반은 필드와 사유 코드이다. */
    private static void assertViolations(ThrowingCallable call, Tuple... violations) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ApiException.class, e -> {
            assertThat(e.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
            assertThat(e.getCode()).isEqualTo(CommonErrorCode.COMMON_VALIDATION_FAILED);
            assertThat(e.getViolations()).extracting(FieldViolation::field, FieldViolation::reason)
                    .containsExactly(violations);
        });
    }

    private static void assertForbidden(ThrowingCallable call, String permission) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ApiException.class, e -> {
            assertThat(e.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
            assertThat(e.getCode()).isEqualTo(CommonErrorCode.COMMON_FORBIDDEN);
            assertThat(e.getDetails()).containsEntry("permission", permission);
        });
    }

    /** 매퍼에 저장한 차수 */
    private ClassEntity savedClass() {
        ArgumentCaptor<ClassEntity> courseClass = ArgumentCaptor.forClass(ClassEntity.class);
        verify(classMapper).insert(courseClass.capture());
        return courseClass.getValue();
    }

    /** 매퍼에 저장한 담당자 */
    private List<ClassStaffEntity> savedStaffs(int count) {
        ArgumentCaptor<ClassStaffEntity> staffs = ArgumentCaptor.forClass(ClassStaffEntity.class);
        verify(classMapper, times(count)).insertStaff(staffs.capture());
        return staffs.getAllValues();
    }

    /** BOM을 뺀 파일의 줄 */
    private static List<String> lines(ExportFile file) {
        return new String(file.getContent(), StandardCharsets.UTF_8).substring(1).lines().toList();
    }

    /** 그 상태의 차수를 준비한다. 지금은 신청 기간 안이고 정원 30명에 점유 인원은 없다. */
    private ClassEntity courseClass(ClassStatus status) {
        ClassEntity courseClass = new ClassEntity();
        courseClass.setCourseId(UUID.randomUUID());
        courseClass.setCohortName("1기");
        courseClass.setTitle("스프링 기초");
        courseClass.setDescription("설명");
        courseClass.setStatus(status);
        courseClass.setApplyStartAt(APPLY_START_AT);
        courseClass.setApplyEndAt(APPLY_END_AT);
        courseClass.setCapacity(30);
        courseClass.setStartDate(START_DATE);
        courseClass.setEndDate(END_DATE);
        courseClass.setUpdatedAt(APPLY_START_AT);
        when(classMapper.selectById(courseClass.getId())).thenReturn(courseClass);
        return courseClass;
    }

    /** {@link #courseClass}의 차수와 같은 값의 수정 요청 */
    private static ClassUpdateRequest updateRequest() {
        ClassUpdateRequest request = new ClassUpdateRequest();
        request.setCohortName("1기");
        request.setTitle("스프링 기초");
        request.setDescription("설명");
        request.setApplyStartAt(APPLY_START_AT);
        request.setApplyEndAt(APPLY_END_AT);
        request.setCapacity(30);
        request.setMinProgressRate(new BigDecimal("80.00"));
        request.setStartDate(START_DATE);
        request.setEndDate(END_DATE);
        return request;
    }

    private static ClassAssignRequest assignRequest(List<UUID> operatorIds, List<UUID> instructorIds) {
        ClassAssignRequest request = new ClassAssignRequest();
        request.setOperatorIds(operatorIds);
        request.setInstructorIds(instructorIds);
        return request;
    }

    private static ClassOverviewEntity overview(UUID classId) {
        ClassOverviewEntity courseClass = new ClassOverviewEntity();
        courseClass.setId(classId);
        courseClass.setCourseId(UUID.randomUUID());
        courseClass.setCourseVersion(3);
        courseClass.setCohortName("1기");
        courseClass.setTitle("스프링 기초");
        courseClass.setDescription("설명");
        courseClass.setStatus(ClassStatus.OPEN);
        courseClass.setApplyStartAt(APPLY_START_AT);
        courseClass.setApplyEndAt(APPLY_END_AT);
        courseClass.setCapacity(30);
        courseClass.setMinProgressRate(new BigDecimal("80.00"));
        courseClass.setStartDate(START_DATE);
        courseClass.setEndDate(END_DATE);
        courseClass.setCreatedBy(KIM);
        return courseClass;
    }

    /** 그 차수의 담당자를 준비한다. */
    private void staffs(UUID classId, ClassStaffEntity... staffs) {
        when(classMapper.selectStaffsByClassIds(List.of(classId))).thenReturn(List.of(staffs));
    }

    /** 매퍼가 이름과 이메일을 함께 읽어 반환할 담당자 */
    private static ClassStaffEntity staff(UUID classId, UUID userId, ClassStaffRole staffRole, String name) {
        ClassStaffEntity staff = new ClassStaffEntity();
        staff.setClassId(classId);
        staff.setUserId(userId);
        staff.setStaffRole(staffRole);
        staff.setUserName(name);
        staff.setUserEmail(userId + "@example.com");
        return staff;
    }

    /** 현재 사용자를 그 차수의 담당자로 지정한다. */
    private void assign(UUID classId, ClassStaffRole staffRole) {
        when(classMapper.existsStaff(classId, CURRENT_USER_ID, staffRole)).thenReturn(true);
    }

    /** 그 역할을 가진 활성 사용자로 준비한다. */
    private void assignable(UUID userId, String roleCode) {
        when(userService.isAssignable(userId, roleCode)).thenReturn(true);
    }

    /** 차수의 권한을 모두 가진 사용자로 로그인한다. 역할은 다룰 수 있는 범위만 정한다. */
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
