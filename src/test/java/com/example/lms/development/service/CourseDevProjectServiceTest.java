package com.example.lms.development.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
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
import org.mockito.InOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import com.example.lms.ServiceTestConfig;
import com.example.lms.common.error.ApiException;
import com.example.lms.common.error.ApiException.FieldViolation;
import com.example.lms.common.error.CommonErrorCode;
import com.example.lms.common.paging.PageQuery;
import com.example.lms.common.paging.PageResponse;
import com.example.lms.common.util.UuidV7;
import com.example.lms.course.repository.dto.CourseStatus;
import com.example.lms.course.repository.dto.CourseType;
import com.example.lms.course.repository.dto.QuestionType;
import com.example.lms.course.repository.dto.SurveyQuestionType;
import com.example.lms.course.service.CourseChecker;
import com.example.lms.course.service.CourseService;
import com.example.lms.course.service.dto.CourseAssignmentResponse;
import com.example.lms.course.service.dto.CourseContent;
import com.example.lms.course.service.dto.CourseExamQuestionResponse;
import com.example.lms.course.service.dto.CourseExamResponse;
import com.example.lms.course.service.dto.CourseLessonResponse;
import com.example.lms.course.service.dto.CoursePublishRequest;
import com.example.lms.course.service.dto.CoursePublishResponse;
import com.example.lms.course.service.dto.CourseResponse;
import com.example.lms.course.service.dto.CourseSurveyQuestionResponse;
import com.example.lms.course.service.dto.CourseSurveyResponse;
import com.example.lms.development.repository.CourseDevProjectMapper;
import com.example.lms.development.repository.DevCurriculumMapper;
import com.example.lms.development.repository.dto.CourseDevProjectEntity;
import com.example.lms.development.repository.dto.CourseDevProjectQueryCriteria;
import com.example.lms.development.repository.dto.DevAssignmentEntity;
import com.example.lms.development.repository.dto.DevCourseEntity;
import com.example.lms.development.repository.dto.DevCurriculumCountsEntity;
import com.example.lms.development.repository.dto.DevExamEntity;
import com.example.lms.development.repository.dto.DevExamQuestionEntity;
import com.example.lms.development.repository.dto.DevLessonEntity;
import com.example.lms.development.repository.dto.DevProjectStatus;
import com.example.lms.development.repository.dto.DevSurveyEntity;
import com.example.lms.development.repository.dto.DevSurveyQuestionEntity;
import com.example.lms.development.service.dto.CourseDevProjectApproveRequest;
import com.example.lms.development.service.dto.CourseDevProjectAssignRequest;
import com.example.lms.development.service.dto.CourseDevProjectCreateRequest;
import com.example.lms.development.service.dto.CourseDevProjectPublishRequest;
import com.example.lms.development.service.dto.CourseDevProjectRejectRequest;
import com.example.lms.development.service.dto.CourseDevProjectResponse;
import com.example.lms.development.service.dto.CourseDevProjectReviewResponse;
import com.example.lms.development.service.dto.CourseDevProjectSearchRequest;
import com.example.lms.development.service.dto.CourseDevProjectSort;
import com.example.lms.development.service.dto.CourseDevProjectSubmitResponse;
import com.example.lms.development.service.dto.CourseDevProjectUpdateRequest;
import com.example.lms.development.service.dto.DevCourseCreateRequest;
import com.example.lms.development.service.dto.DevCourseUpdateRequest;
import com.example.lms.identity.service.UserChecker;
import com.example.lms.security.AuthContextLoader;
import com.example.lms.security.CurrentUser;
import com.example.lms.security.Permissions;
import com.example.lms.security.Roles;

import jakarta.validation.ConstraintViolationException;

/**
 * 과정 개발 프로젝트의 기능을 유스케이스별로 묶어 확인한다. 매퍼와 다른 모듈의 Service, Checker는 목으로 대체하고, 접근 판단은 실제 클래스를
 * 사용한다. 넘긴 조건대로 SQL이 거르고 정렬하는지는 {@code CourseDevProjectMapperTest}가, 과정이 생성되는 쪽은 과정 모듈의
 * 테스트가 확인한다. 권한 확인과 검증도 실제로 동작한다({@link ServiceTestConfig}).
 */
@SpringJUnitConfig({ServiceTestConfig.class, CourseDevProjectService.class, CourseDevProjectAccessChecker.class})
class CourseDevProjectServiceTest {

    private static final UUID CURRENT_USER_ID = UUID.fromString("019b0000-0000-7000-8000-000000000001");
    private static final UUID DEVELOPER_ID = UUID.fromString("019b0000-0000-7000-8000-000000000002");
    private static final UUID REVIEWER_ID = UUID.fromString("019b0000-0000-7000-8000-000000000003");
    private static final Instant PAST = Instant.parse("2026-01-10T00:00:00Z");

    private static final Set<String> PERMISSIONS = Set.of(Permissions.DEV_PROJECT_READ, Permissions.DEV_PROJECT_CREATE,
            Permissions.DEV_PROJECT_UPDATE, Permissions.DEV_PROJECT_DELETE, Permissions.DEV_PROJECT_SUBMIT,
            Permissions.DEV_PROJECT_APPROVE, Permissions.DEV_PROJECT_REJECT, Permissions.DEV_PROJECT_ASSIGN,
            Permissions.COURSE_PUBLISH);

    @Autowired
    private CourseDevProjectService courseDevProjectService;

    @MockitoBean
    private CourseDevProjectMapper projectMapper;

    @MockitoBean
    private DevCurriculumMapper curriculumMapper;

    @MockitoBean
    private CourseService courseService;

    @MockitoBean
    private CourseChecker courseChecker;

    @MockitoBean
    private UserChecker userChecker;

    @BeforeEach
    void 과정_개발_관리자이고_저장은_성공한다() {
        login(Roles.COURSE_DEV_MANAGER);
        when(projectMapper.update(any(), any())).thenReturn(1);
        when(projectMapper.delete(any(), any())).thenReturn(1);
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void 프로젝트_ID가_null이면_입력_오류를_반환한다() {
        //1. 프로젝트 ID를 받는 기능에 null을 넘기면 입력 오류를 반환하는지 확인
        assertInvalid(() -> courseDevProjectService.get(null), "get.courseDevProjectId");
        assertInvalid(() -> courseDevProjectService.update(null, updateRequest()), "update.courseDevProjectId");
        assertInvalid(() -> courseDevProjectService.assign(null, assignRequest(null, null)),
                "assign.courseDevProjectId");
        assertInvalid(() -> courseDevProjectService.delete(null), "delete.courseDevProjectId");
        assertInvalid(() -> courseDevProjectService.submit(null), "submit.courseDevProjectId");
        assertInvalid(() -> courseDevProjectService.approve(null, new CourseDevProjectApproveRequest()),
                "approve.courseDevProjectId");
        assertInvalid(() -> courseDevProjectService.reject(null, rejectRequest("사유")), "reject.courseDevProjectId");
        assertInvalid(() -> courseDevProjectService.publishCourse(null, new CourseDevProjectPublishRequest()),
                "publishCourse.courseDevProjectId");
    }

    @Nested
    @DisplayName("프로젝트 목록 조회")
    class Search {

        @Test
        void 프로젝트가_개발과정과_담당자의_이름과_함께_조회된다() {
            //1. 매퍼가 반환할 반려된 프로젝트, 담당자가 없는 프로젝트, 전체 건수 준비
            CourseDevProjectEntity rejected = project(DevProjectStatus.REJECTED);
            rejected.setTargetCourseId(UUID.randomUUID());
            rejected.setRejectReason("문항을 보완해야 한다");
            rejected.setSubmittedAt(PAST.plusSeconds(1));
            rejected.setReviewedAt(PAST.plusSeconds(2));
            rejected.setPublishedCourseId(UUID.randomUUID());
            CourseDevProjectEntity unassigned = project(DevProjectStatus.DRAFT);
            unassigned.setCourseDeveloperId(null);
            unassigned.setReviewerId(null);
            when(projectMapper.selectList(any())).thenReturn(List.of(rejected, unassigned));
            when(projectMapper.selectCount(any())).thenReturn(21L);

            //2. 목록 조회
            PageResponse<CourseDevProjectResponse> response = courseDevProjectService
                    .search(new CourseDevProjectSearchRequest());

            //3. 프로젝트의 값이 매퍼가 준 순서대로 담겼는지 확인
            assertThat(response.getItems()).extracting(CourseDevProjectResponse::getId)
                    .containsExactly(rejected.getId(), unassigned.getId());
            assertProject(response.getItems().get(0), rejected);

            //4. 지정되지 않은 담당자는 null인지 확인
            assertThat(response.getItems().get(1).getCourseDeveloper()).isNull();
            assertThat(response.getItems().get(1).getReviewer()).isNull();

            //5. 전체 건수와 페이지 수가 담겼는지 확인
            assertThat(response.getTotalElements()).isEqualTo(21);
            assertThat(response.getTotalPages()).isEqualTo(2);
        }

        @Test
        void 과정_개발_관리자는_모든_프로젝트를_최근에_생성한_순서로_20건씩_조회한다() {
            //1. 조건 없이 조회
            CourseDevProjectQueryCriteria criteria = search(new CourseDevProjectSearchRequest());

            //2. 조회 범위와 검색 조건이 없는지 확인
            assertThat(criteria.getDeveloperId()).isNull();
            assertThat(criteria.getAssigneeId()).isNull();
            assertThat(criteria.getStatuses()).isNull();
            assertThat(criteria.getKeyword()).isNull();

            //3. 기본 페이지와 정렬인지 확인
            assertThat(criteria.getPage()).isEqualTo(new PageQuery<>(0, 20, CourseDevProjectSort.CREATED_AT_DESC));
        }

        @Test
        void 과정_개발자는_본인이_과정_개발자인_프로젝트만_조회한다() {
            //1. 과정 개발자로 로그인하고 조회
            login(Roles.COURSE_DEVELOPER);
            CourseDevProjectQueryCriteria criteria = search(new CourseDevProjectSearchRequest());

            //2. 조회 범위가 현재 사용자가 과정 개발자인 프로젝트인지 확인
            assertThat(criteria.getDeveloperId()).isEqualTo(CURRENT_USER_ID);
            assertThat(criteria.getAssigneeId()).isNull();
        }

        @Test
        void 조회할_수_있는_프로젝트가_없으면_빈_목록이다() {
            //1. 매퍼가 아무것도 반환하지 않을 때 조회
            login(Roles.COURSE_DEVELOPER);
            PageResponse<CourseDevProjectResponse> response = courseDevProjectService
                    .search(new CourseDevProjectSearchRequest());

            //2. 오류 없이 빈 목록과 0건인지 확인
            assertThat(response.getItems()).isEmpty();
            assertThat(response.getTotalElements()).isZero();
        }

        @Test
        void 상태와_검색어로_조회한다() {
            //1. 상태 두 개와 검색어를 선택한 요청 준비
            CourseDevProjectSearchRequest request = new CourseDevProjectSearchRequest();
            request.setStatus(List.of(DevProjectStatus.REVIEWING, DevProjectStatus.APPROVED));
            request.setKeyword("스프링");

            //2. 조회
            CourseDevProjectQueryCriteria criteria = search(request);

            //3. 선택한 값을 모두 조건으로 넘겼는지 확인
            assertThat(criteria.getStatuses()).containsExactly(DevProjectStatus.REVIEWING, DevProjectStatus.APPROVED);
            assertThat(criteria.getKeyword()).isEqualTo("스프링");
        }

        @Test
        void 본인이_담당하는_프로젝트만_선택하여_조회한다() {
            //1. 본인의 프로젝트만 선택한 요청 준비
            CourseDevProjectSearchRequest request = new CourseDevProjectSearchRequest();
            request.setMine(true);

            //2. 현재 사용자가 과정 개발자이거나 검수자인 조건을 넘겼는지 확인
            CourseDevProjectQueryCriteria criteria = search(request);
            assertThat(criteria.getAssigneeId()).isEqualTo(CURRENT_USER_ID);
            assertThat(criteria.getDeveloperId()).isNull();
        }

        @Test
        void 선택한_정렬로_페이지_단위로_조회한다() {
            //1. 프로젝트명 순으로 10건씩 나눈 두 번째 페이지 요청 준비
            CourseDevProjectSearchRequest request = new CourseDevProjectSearchRequest();
            request.setPage(1);
            request.setSize(10);
            request.setSort(List.of("title,asc"));

            //2. 선택한 페이지와 정렬을 조건으로 넘겼는지 확인
            assertThat(search(request).getPage()).isEqualTo(new PageQuery<>(1, 10, CourseDevProjectSort.TITLE_ASC));
        }

        @Test
        void 검색어가_50자를_초과하면_오류를_반환한다() {
            //1. 51자이면 입력 오류를 반환하는지 확인
            CourseDevProjectSearchRequest tooLong = new CourseDevProjectSearchRequest();
            tooLong.setKeyword("가".repeat(51));
            assertInvalid(() -> courseDevProjectService.search(tooLong), "search.request.keyword");

            //2. 50자는 조회되는지 확인
            CourseDevProjectSearchRequest max = new CourseDevProjectSearchRequest();
            max.setKeyword("가".repeat(50));
            assertThat(search(max).getKeyword()).hasSize(50);
        }

        @Test
        void 페이지가_허용_범위_밖이면_오류를_반환한다() {
            //1. 페이지 번호가 음수이거나 건수가 1~100을 벗어나면 입력 오류를 반환하는지 확인
            CourseDevProjectSearchRequest negativePage = new CourseDevProjectSearchRequest();
            negativePage.setPage(-1);
            assertInvalid(() -> courseDevProjectService.search(negativePage), "search.request.page");
            for (int size : new int[] { 0, 101 }) {
                CourseDevProjectSearchRequest request = new CourseDevProjectSearchRequest();
                request.setSize(size);
                assertInvalid(() -> courseDevProjectService.search(request), "search.request.size");
            }
        }

        @Test
        void 허용하지_않는_정렬이면_오류를_반환한다() {
            //1. 상태순을 선택하면 입력 오류를 반환하는지 확인
            CourseDevProjectSearchRequest request = new CourseDevProjectSearchRequest();
            request.setSort(List.of("status,asc"));
            assertInvalid(() -> courseDevProjectService.search(request), "search.request.sort");
        }

        @Test
        void 조회_권한이_없으면_403이다() {
            //1. 조회 권한이 없는 사용자로 로그인
            loginWithout(Permissions.DEV_PROJECT_READ);

            //2. 목록을 조회하면 403인지 확인
            assertForbidden(() -> courseDevProjectService.search(new CourseDevProjectSearchRequest()),
                    Permissions.DEV_PROJECT_READ);
        }

        /** 목록을 조회하고 매퍼에 넘어간 조회 조건을 반환한다. 건수도 같은 조건으로 세는지 함께 확인한다. */
        private CourseDevProjectQueryCriteria search(CourseDevProjectSearchRequest request) {
            courseDevProjectService.search(request);

            ArgumentCaptor<CourseDevProjectQueryCriteria> captor = ArgumentCaptor
                    .forClass(CourseDevProjectQueryCriteria.class);
            verify(projectMapper).selectList(captor.capture());
            verify(projectMapper).selectCount(captor.getValue());
            return captor.getValue();
        }
    }

    @Nested
    @DisplayName("UC-D01 개발 프로젝트 생성 - 신규")
    class Create {

        @Test
        void 프로젝트와_빈_개발과정이_DRAFT_상태로_함께_저장된다() {
            //1. 앞뒤에 공백이 있는 제목으로 생성
            CourseDevProjectCreateRequest request = createRequest();
            request.setTitle(" 스프링 개발 ");
            request.getCourse().setTitle(" 스프링 기초 ");
            create(request);

            //2. 프로젝트가 DRAFT 상태로 저장되고 생성자가 현재 사용자인지 확인
            CourseDevProjectEntity project = savedProject();
            assertCreated(project.getId(), project.getCreatedAt(), project.getUpdatedAt());
            assertThat(project.getTitle()).isEqualTo("스프링 개발");
            assertThat(project.getStatus()).isEqualTo(DevProjectStatus.DRAFT);
            assertThat(project.getCreatedBy()).isEqualTo(CURRENT_USER_ID);
            assertThat(project.getTargetCourseId()).isNull();
            assertThat(project.getReviewerId()).isNull();

            //3. 개발과정이 그 프로젝트에 저장되었는지 확인
            DevCourseEntity devCourse = savedDevCourse();
            assertCreated(devCourse.getId(), devCourse.getCreatedAt(), devCourse.getUpdatedAt());
            assertThat(devCourse.getProjectId()).isEqualTo(project.getId());
            assertThat(devCourse.getCode()).isEqualTo("SPRING_BASIC");
            assertThat(devCourse.getTitle()).isEqualTo("스프링 기초");
            assertThat(devCourse.getObjective()).isEqualTo("교육 목표");
            assertThat(devCourse.getDescription()).isEqualTo("설명");

            //4. 개발 커리큘럼은 비어 있는지 확인
            verifyNoInteractions(curriculumMapper);
        }

        @Test
        void 응답에_개발과정과_담당자의_이름이_포함된다() {
            //1. 저장한 뒤 다시 조회될 프로젝트를 준비하고 생성
            CourseDevProjectEntity saved = project(DevProjectStatus.DRAFT);
            when(projectMapper.selectById(any())).thenReturn(saved);
            CourseDevProjectResponse response = courseDevProjectService.create(createRequest());

            //2. 저장한 프로젝트를 다시 조회해 응답에 담았는지 확인
            UUID projectId = savedProject().getId();
            verify(projectMapper).selectById(projectId);
            assertProject(response, saved);
        }

        @Test
        void 과정_개발자가_생성하면_본인이_과정_개발자로_지정된다() {
            //1. 과정 개발자로 로그인하고 생성
            login(Roles.COURSE_DEVELOPER);
            create(createRequest());

            //2. 과정 개발자만 본인으로 지정되었는지 확인
            CourseDevProjectEntity project = savedProject();
            assertThat(project.getCourseDeveloperId()).isEqualTo(CURRENT_USER_ID);
            assertThat(project.getReviewerId()).isNull();
        }

        @Test
        void 과정_개발_관리자가_생성하면_과정_개발자를_지정하지_않는다() {
            //1. 과정 개발 관리자로 생성하면 과정 개발자가 비어 있는지 확인
            create(createRequest());
            assertThat(savedProject().getCourseDeveloperId()).isNull();
        }

        @Test
        void 두_역할을_함께_가진_사용자가_생성하면_본인이_과정_개발자로_지정된다() {
            //1. 과정 개발자이면서 과정 개발 관리자인 사용자로 생성하면 본인이 지정되는지 확인
            login(Map.of(Roles.COURSE_DEVELOPER, PERMISSIONS, Roles.COURSE_DEV_MANAGER, PERMISSIONS));
            create(createRequest());
            assertThat(savedProject().getCourseDeveloperId()).isEqualTo(CURRENT_USER_ID);
        }

        @Test
        void 교육_목표와_설명이_누락된_경우_null로_저장된다() {
            //1. 필수 값만 있는 요청으로 생성
            CourseDevProjectCreateRequest request = createRequest();
            request.getCourse().setObjective(null);
            request.getCourse().setDescription(null);
            create(request);

            //2. null로 저장되었는지 확인
            assertThat(savedDevCourse().getObjective()).isNull();
            assertThat(savedDevCourse().getDescription()).isNull();
        }

        @Test
        void 선택한_과정_종류가_개발과정에_저장된다() {
            //1. 자격 과정으로 생성
            CourseDevProjectCreateRequest request = createRequest();
            request.getCourse().setCourseType(CourseType.CERTIFICATION);
            create(request);

            //2. 선택한 종류로 저장되었는지 확인
            assertThat(savedDevCourse().getCourseType()).isEqualTo(CourseType.CERTIFICATION);
        }

        @Test
        void 과정_종류가_누락된_경우_일반_과정으로_저장된다() {
            //1. 과정 종류가 없는 요청으로 생성하면 일반 과정으로 저장되는지 확인
            create(createRequest());
            assertThat(savedDevCourse().getCourseType()).isEqualTo(CourseType.GENERAL);
        }

        @Test
        void 과정_코드를_쓰는_과정이_있으면_오류를_반환한다() {
            //1. 과정이 사용 중인 코드로 생성하면 중복 오류를 반환하는지 확인
            when(courseChecker.isCodeUsed("SPRING_BASIC")).thenReturn(true);
            assertDuplicateCode(() -> courseDevProjectService.create(createRequest()));
            verifyNothingCreated();
        }

        @Test
        void 과정_코드를_쓰는_개발과정이_있으면_오류를_반환한다() {
            //1. 다른 프로젝트의 개발과정이 사용 중인 코드로 생성하면 중복 오류를 반환하는지 확인
            when(projectMapper.existsDevCourseByCode("SPRING_BASIC")).thenReturn(true);
            assertDuplicateCode(() -> courseDevProjectService.create(createRequest()));
            verifyNothingCreated();
        }

        @Test
        void 프로젝트명이_올바르지_않으면_오류를_반환한다() {
            //1. 누락되었거나 공백뿐이거나 200자를 초과하면 입력 오류를 반환하는지 확인
            for (String title : new String[] { null, " ", "가".repeat(201) }) {
                assertInvalidCreate(request -> request.setTitle(title), "title");
            }

            //2. 200자는 저장되는지 확인
            CourseDevProjectCreateRequest max = createRequest();
            max.setTitle("가".repeat(200));
            create(max);
            assertThat(savedProject().getTitle()).hasSize(200);
        }

        @Test
        void 개발과정이_누락되었거나_값이_올바르지_않으면_오류를_반환한다() {
            //1. 개발과정이 누락된 경우 입력 오류를 반환하는지 확인
            assertInvalidCreate(request -> request.setCourse(null), "course");

            //2. 과정명이 누락되었거나 공백뿐이거나 200자를 초과하면 입력 오류를 반환하는지 확인
            for (String title : new String[] { null, " ", "가".repeat(201) }) {
                assertInvalidCreate(request -> request.getCourse().setTitle(title), "course.title");
            }

            //3. 과정 종류가 null이거나 교육 목표가 5,000자, 설명이 10,000자를 초과하면 입력 오류를 반환하는지 확인
            assertInvalidCreate(request -> request.getCourse().setCourseType(null), "course.courseType");
            assertInvalidCreate(request -> request.getCourse().setObjective("가".repeat(5_001)), "course.objective");
            assertInvalidCreate(request -> request.getCourse().setDescription("가".repeat(10_001)),
                    "course.description");
            verifyNothingCreated();
        }

        @Test
        void 과정_코드의_형식이_올바르지_않으면_오류를_반환한다() {
            //1. 누락되었거나 2~50자의 영문 대문자, 숫자, 밑줄이 아니면 입력 오류를 반환하는지 확인
            for (String code : new String[] { null, "", "A", "A".repeat(51), "spring", "SPRING-1", "스프링" }) {
                assertInvalidCreate(request -> request.getCourse().setCode(code), "course.code");
            }
            verifyNothingCreated();

            //2. 허용하는 문자로 된 50자는 저장되는지 확인
            CourseDevProjectCreateRequest max = createRequest();
            max.getCourse().setCode("A_1" + "B".repeat(47));
            create(max);
            assertThat(savedDevCourse().getCode()).hasSize(50);
        }

        @Test
        void 생성_권한이_없으면_입력_오류가_있어도_403이다() {
            //1. 생성 권한이 없는 사용자로 로그인
            loginWithout(Permissions.DEV_PROJECT_CREATE);

            //2. 필수 값이 없는 요청으로 생성하면 403인지 확인
            assertForbidden(() -> courseDevProjectService.create(new CourseDevProjectCreateRequest()),
                    Permissions.DEV_PROJECT_CREATE);
        }

        private void assertInvalidCreate(Consumer<CourseDevProjectCreateRequest> change, String field) {
            CourseDevProjectCreateRequest request = createRequest();
            change.accept(request);
            assertInvalid(() -> courseDevProjectService.create(request), "create.request." + field);
        }

        private static void assertDuplicateCode(ThrowingCallable call) {
            assertThatThrownBy(call).isInstanceOfSatisfying(ApiException.class, e -> {
                assertThat(e.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                assertThat(e.getCode()).isEqualTo(CommonErrorCode.COMMON_DUPLICATE_CODE);
            });
        }
    }

    @Nested
    @DisplayName("UC-D02 개발 프로젝트 생성 - 기존 과정 개정")
    class CreateRevision {

        @Test
        void 개정할_과정이_기록되고_DRAFT_상태로_생성된다() {
            //1. 사용 중인 과정을 개정하는 프로젝트 생성
            CourseResponse target = targetCourse(CourseStatus.ACTIVE);
            create(revisionRequest(target));

            //2. 개정 대상과 상태가 저장되었는지 확인
            assertThat(savedProject().getTargetCourseId()).isEqualTo(target.getId());
            assertThat(savedProject().getStatus()).isEqualTo(DevProjectStatus.DRAFT);
        }

        @Test
        void 요청의_과정_종류와_무관하게_개정할_과정의_종류를_따른다() {
            //1. 자격 과정을 개정하는 요청에 다른 종류를 지정하여 생성
            CourseResponse target = targetCourse(CourseStatus.ACTIVE);
            target.setCourseType(CourseType.CERTIFICATION);
            CourseDevProjectCreateRequest request = revisionRequest(target);
            request.getCourse().setCourseType(CourseType.MANDATORY);
            create(request);

            //2. 오류 없이 개정할 과정의 종류로 저장되었는지 확인
            assertThat(savedDevCourse().getCourseType()).isEqualTo(CourseType.CERTIFICATION);
        }

        @Test
        void 과정의_차시와_과제가_복사된다() {
            //1. 차시와 과제가 있는 과정 준비
            CourseResponse target = targetCourse(CourseStatus.ACTIVE);
            CourseLessonResponse lesson = new CourseLessonResponse();
            lesson.setId(UUID.randomUUID());
            lesson.setTitle("1강");
            lesson.setSortOrder(3);
            lesson.setDurationSec(600);
            lesson.setContentUrl("https://cdn.example.com/1.mp4");
            target.setLessons(List.of(lesson));
            CourseAssignmentResponse assignment = new CourseAssignmentResponse();
            assignment.setId(UUID.randomUUID());
            assignment.setTitle("과제");
            assignment.setDescription("과제 설명");
            assignment.setMaxScore(50);
            assignment.setRequired(true);
            assignment.setSortOrder(2);
            target.setAssignments(List.of(assignment));

            //2. 개정 프로젝트 생성
            create(revisionRequest(target));

            //3. 차시가 새 ID로 개발과정에 복사되었는지 확인
            ArgumentCaptor<DevLessonEntity> lessons = ArgumentCaptor.forClass(DevLessonEntity.class);
            verify(curriculumMapper).insertLesson(lessons.capture());
            DevLessonEntity copiedLesson = lessons.getValue();
            assertCreated(copiedLesson.getId(), copiedLesson.getCreatedAt(), copiedLesson.getUpdatedAt());
            assertThat(copiedLesson.getId()).isNotEqualTo(lesson.getId());
            assertThat(copiedLesson.getDevCourseId()).isEqualTo(savedDevCourse().getId());
            assertThat(copiedLesson.getTitle()).isEqualTo("1강");
            assertThat(copiedLesson.getSortOrder()).isEqualTo(3);
            assertThat(copiedLesson.getDurationSec()).isEqualTo(600);
            assertThat(copiedLesson.getContentUrl()).isEqualTo("https://cdn.example.com/1.mp4");

            //4. 과제가 새 ID로 개발과정에 복사되었는지 확인
            ArgumentCaptor<DevAssignmentEntity> assignments = ArgumentCaptor.forClass(DevAssignmentEntity.class);
            verify(curriculumMapper).insertAssignment(assignments.capture());
            DevAssignmentEntity copiedAssignment = assignments.getValue();
            assertCreated(copiedAssignment.getId(), copiedAssignment.getCreatedAt(), copiedAssignment.getUpdatedAt());
            assertThat(copiedAssignment.getId()).isNotEqualTo(assignment.getId());
            assertThat(copiedAssignment.getDevCourseId()).isEqualTo(savedDevCourse().getId());
            assertThat(copiedAssignment.getTitle()).isEqualTo("과제");
            assertThat(copiedAssignment.getDescription()).isEqualTo("과제 설명");
            assertThat(copiedAssignment.getMaxScore()).isEqualTo(50);
            assertThat(copiedAssignment.isRequired()).isTrue();
            assertThat(copiedAssignment.getSortOrder()).isEqualTo(2);
        }

        @Test
        void 과정의_시험과_문항이_선택지와_정답과_함께_복사된다() {
            //1. 객관식과 서술형 문항이 있는 시험의 과정 준비
            CourseResponse target = targetCourse(CourseStatus.ACTIVE);
            CourseExamResponse exam = new CourseExamResponse();
            exam.setId(UUID.randomUUID());
            exam.setTitle("시험");
            exam.setTimeLimitMin(30);
            exam.setPassScore(60);
            exam.setMaxAttempts(3);
            exam.setRequired(true);
            exam.setSortOrder(2);
            exam.setQuestions(List.of(courseQuestion(QuestionType.MULTIPLE, List.of("가", "나"), "2", 1),
                    courseQuestion(QuestionType.ESSAY, null, null, 2)));
            target.setExams(List.of(exam));

            //2. 개정 프로젝트 생성
            create(revisionRequest(target));

            //3. 시험이 새 ID로 개발과정에 복사되었는지 확인
            ArgumentCaptor<DevExamEntity> exams = ArgumentCaptor.forClass(DevExamEntity.class);
            verify(curriculumMapper).insertExam(exams.capture());
            DevExamEntity copied = exams.getValue();
            assertCreated(copied.getId(), copied.getCreatedAt(), copied.getUpdatedAt());
            assertThat(copied.getId()).isNotEqualTo(exam.getId());
            assertThat(copied.getDevCourseId()).isEqualTo(savedDevCourse().getId());
            assertThat(copied.getTitle()).isEqualTo("시험");
            assertThat(copied.getTimeLimitMin()).isEqualTo(30);
            assertThat(copied.getPassScore()).isEqualTo(60);
            assertThat(copied.getMaxAttempts()).isEqualTo(3);
            assertThat(copied.isRequired()).isTrue();
            assertThat(copied.getSortOrder()).isEqualTo(2);

            //4. 문항이 복사된 시험에 저장되고 선택지가 없는 문항은 null인지 확인
            ArgumentCaptor<DevExamQuestionEntity> questions = ArgumentCaptor.forClass(DevExamQuestionEntity.class);
            verify(curriculumMapper, times(2)).insertExamQuestion(questions.capture());
            assertThat(questions.getAllValues())
                    .extracting(DevExamQuestionEntity::getDevExamId, DevExamQuestionEntity::getType,
                            DevExamQuestionEntity::getQuestion, DevExamQuestionEntity::getChoicesJson,
                            DevExamQuestionEntity::getAnswer, DevExamQuestionEntity::getPoints,
                            DevExamQuestionEntity::getSortOrder)
                    .containsExactly(tuple(copied.getId(), QuestionType.MULTIPLE, "문항 1", "[\"가\",\"나\"]", "2", 10, 1),
                            tuple(copied.getId(), QuestionType.ESSAY, "문항 2", null, null, 10, 2));
            assertThat(questions.getAllValues()).extracting(DevExamQuestionEntity::getId).doesNotContainNull().doesNotHaveDuplicates();
            assertThat(questions.getAllValues()).extracting(DevExamQuestionEntity::getCreatedAt).doesNotContainNull();
        }

        @Test
        void 과정의_설문과_문항이_선택지와_함께_복사된다() {
            //1. 선택형과 평점 문항이 있는 설문의 과정 준비
            CourseResponse target = targetCourse(CourseStatus.ACTIVE);
            CourseSurveyResponse survey = new CourseSurveyResponse();
            survey.setId(UUID.randomUUID());
            survey.setTitle("설문");
            survey.setRequired(true);
            survey.setSortOrder(2);
            survey.setQuestions(List.of(courseQuestion(SurveyQuestionType.CHOICE, List.of("예", "아니오"), 1),
                    courseQuestion(SurveyQuestionType.RATING, null, 2)));
            target.setSurveys(List.of(survey));

            //2. 개정 프로젝트 생성
            create(revisionRequest(target));

            //3. 설문이 새 ID로 개발과정에 복사되었는지 확인
            ArgumentCaptor<DevSurveyEntity> surveys = ArgumentCaptor.forClass(DevSurveyEntity.class);
            verify(curriculumMapper).insertSurvey(surveys.capture());
            DevSurveyEntity copied = surveys.getValue();
            assertCreated(copied.getId(), copied.getCreatedAt(), copied.getUpdatedAt());
            assertThat(copied.getId()).isNotEqualTo(survey.getId());
            assertThat(copied.getDevCourseId()).isEqualTo(savedDevCourse().getId());
            assertThat(copied.getTitle()).isEqualTo("설문");
            assertThat(copied.isRequired()).isTrue();
            assertThat(copied.getSortOrder()).isEqualTo(2);

            //4. 문항이 복사된 설문에 저장되고 선택지가 없는 문항은 null인지 확인
            ArgumentCaptor<DevSurveyQuestionEntity> questions = ArgumentCaptor
                    .forClass(DevSurveyQuestionEntity.class);
            verify(curriculumMapper, times(2)).insertSurveyQuestion(questions.capture());
            assertThat(questions.getAllValues())
                    .extracting(DevSurveyQuestionEntity::getDevSurveyId, DevSurveyQuestionEntity::getType,
                            DevSurveyQuestionEntity::getQuestion, DevSurveyQuestionEntity::getChoicesJson,
                            DevSurveyQuestionEntity::getSortOrder)
                    .containsExactly(tuple(copied.getId(), SurveyQuestionType.CHOICE, "문항 1", "[\"예\",\"아니오\"]", 1),
                            tuple(copied.getId(), SurveyQuestionType.RATING, "문항 2", null, 2));
            assertThat(questions.getAllValues()).extracting(DevSurveyQuestionEntity::getId).doesNotContainNull().doesNotHaveDuplicates();
            assertThat(questions.getAllValues()).extracting(DevSurveyQuestionEntity::getCreatedAt).doesNotContainNull();
        }

        @Test
        void 같은_코드를_쓰는_과정과_개발과정이_있어도_생성된다() {
            //1. 개정할 과정의 코드를 과정과 개발과정이 모두 사용 중인 상태 준비
            CourseResponse target = targetCourse(CourseStatus.ACTIVE);
            when(courseChecker.isCodeUsed(any())).thenReturn(true);
            when(projectMapper.existsDevCourseByCode(any())).thenReturn(true);

            //2. 생성되는지 확인
            create(revisionRequest(target));
            assertThat(savedDevCourse().getCode()).isEqualTo(target.getCode());
        }

        @Test
        void 사용_중단된_과정은_개정할_수_없다() {
            //1. 사용 중단된 과정을 선택하면 오류를 반환하고 저장하지 않는지 확인
            CourseResponse target = targetCourse(CourseStatus.DEPRECATED);
            assertInvalidState(() -> courseDevProjectService.create(revisionRequest(target)), "courseId",
                    target.getId());
            verifyNothingCreated();
        }

        @Test
        void 과정_코드가_개정할_과정과_다르면_오류를_반환한다() {
            //1. 개정할 과정과 다른 코드의 요청 준비
            CourseResponse target = targetCourse(CourseStatus.ACTIVE);
            CourseDevProjectCreateRequest request = revisionRequest(target);
            request.getCourse().setCode("JAVA_BASIC");

            //2. 과정 코드의 오류를 반환하고 저장하지 않는지 확인
            assertViolations(() -> courseDevProjectService.create(request),
                    tuple("course.code", CommonErrorCode.COMMON_NOT_ALLOWED_VALUE));
            verifyNothingCreated();
        }

        /** 없는 과정의 404는 과정의 Service가 던진다. */
        @Test
        void 개정할_과정이_없으면_404이다() {
            //1. 과정의 Service가 404를 던지는 과정 ID 준비
            UUID courseId = UUID.randomUUID();
            when(courseService.get(courseId)).thenThrow(ApiException.notFound("courseId", courseId));
            CourseDevProjectCreateRequest request = createRequest();
            request.setTargetCourseId(courseId);

            //2. 같은 오류를 반환하고 저장하지 않는지 확인
            assertNotFound(() -> courseDevProjectService.create(request), "courseId", courseId);
            verifyNothingCreated();
        }

        /** 과정의 Service가 반환할 개정 대상 과정. 표준 구성은 비어 있다. */
        private CourseResponse targetCourse(CourseStatus status) {
            CourseResponse course = new CourseResponse();
            course.setId(UUID.randomUUID());
            course.setCode("SPRING_BASIC");
            course.setStatus(status);
            course.setLessons(List.of());
            course.setAssignments(List.of());
            course.setExams(List.of());
            course.setSurveys(List.of());
            when(courseService.get(course.getId())).thenReturn(course);
            return course;
        }

        private static CourseDevProjectCreateRequest revisionRequest(CourseResponse target) {
            CourseDevProjectCreateRequest request = createRequest();
            request.setTargetCourseId(target.getId());
            return request;
        }

        private static CourseExamQuestionResponse courseQuestion(QuestionType type, List<String> choices,
                String answer, int sortOrder) {
            CourseExamQuestionResponse question = new CourseExamQuestionResponse();
            question.setId(UUID.randomUUID());
            question.setType(type);
            question.setQuestion("문항 " + sortOrder);
            question.setChoices(choices);
            question.setAnswer(answer);
            question.setPoints(10);
            question.setSortOrder(sortOrder);
            return question;
        }

        private static CourseSurveyQuestionResponse courseQuestion(SurveyQuestionType type, List<String> choices,
                int sortOrder) {
            CourseSurveyQuestionResponse question = new CourseSurveyQuestionResponse();
            question.setId(UUID.randomUUID());
            question.setType(type);
            question.setQuestion("문항 " + sortOrder);
            question.setChoices(choices);
            question.setSortOrder(sortOrder);
            return question;
        }
    }

    @Nested
    @DisplayName("프로젝트 상세 조회")
    class Get {

        @Test
        void 프로젝트가_항목의_건수와_총_재생_시간과_함께_조회된다() {
            //1. 항목이 있는 프로젝트 준비
            CourseDevProjectEntity project = project(DevProjectStatus.DEVELOPING);
            project.setPublishedCourseId(UUID.randomUUID());
            DevCurriculumCountsEntity counts = new DevCurriculumCountsEntity();
            counts.setLessons(1);
            counts.setAssignments(2);
            counts.setExams(3);
            counts.setExamQuestions(4);
            counts.setSurveys(5);
            counts.setSurveyQuestions(6);
            counts.setTotalDurationSec(3_600);
            when(curriculumMapper.selectCounts(project.getDevCourseId())).thenReturn(counts);

            //2. 조회
            CourseDevProjectResponse response = courseDevProjectService.get(project.getId());

            //3. 프로젝트의 값과 종류별 건수, 총 재생 시간이 담겼는지 확인
            assertProject(response, project);
            assertThat(response.getCounts().getLessons()).isEqualTo(1);
            assertThat(response.getCounts().getAssignments()).isEqualTo(2);
            assertThat(response.getCounts().getExams()).isEqualTo(3);
            assertThat(response.getCounts().getExamQuestions()).isEqualTo(4);
            assertThat(response.getCounts().getSurveys()).isEqualTo(5);
            assertThat(response.getCounts().getSurveyQuestions()).isEqualTo(6);
            assertThat(response.getTotalDurationSec()).isEqualTo(3_600);
        }

        @Test
        void 과정_개발자는_담당하는_프로젝트를_상태와_관계없이_조회한다() {
            //1. 과정 개발자로 로그인
            login(Roles.COURSE_DEVELOPER);
            when(curriculumMapper.selectCounts(any())).thenReturn(new DevCurriculumCountsEntity());

            //2. 상태마다 본인이 과정 개발자인 프로젝트가 조회되는지 확인
            for (DevProjectStatus status : DevProjectStatus.values()) {
                CourseDevProjectEntity project = project(status, CURRENT_USER_ID);
                assertThat(courseDevProjectService.get(project.getId()).getStatus()).isEqualTo(status);
            }
        }

        @Test
        void 없거나_담당하지_않는_프로젝트는_404이다() {
            //1. 없는 프로젝트와 접근 범위 밖의 프로젝트가 동일한 404인지 확인
            assertOutOfScope(courseDevProjectService::get);
        }

        @Test
        void 조회_권한이_없으면_403이다() {
            //1. 조회 권한이 없는 사용자로 로그인
            UUID projectId = project(DevProjectStatus.DRAFT).getId();
            loginWithout(Permissions.DEV_PROJECT_READ);

            //2. 조회하면 403인지 확인
            assertForbidden(() -> courseDevProjectService.get(projectId), Permissions.DEV_PROJECT_READ);
        }
    }

    @Nested
    @DisplayName("프로젝트 기본 정보 수정")
    class Update {

        @Test
        void 프로젝트명과_개발과정의_값이_교체된다() {
            //1. 개발 중인 프로젝트를 앞뒤에 공백이 있는 제목으로 수정
            CourseDevProjectEntity project = project(DevProjectStatus.DEVELOPING);
            CourseDevProjectUpdateRequest request = updateRequest();
            request.setTitle(" 바꾼 프로젝트명 ");
            request.getCourse().setTitle(" 바꾼 과정명 ");
            CourseDevProjectResponse response = courseDevProjectService.update(project.getId(), request);

            //2. 프로젝트명과 수정 일시가 변경되어 저장되었는지 확인
            verify(projectMapper).update(project, DevProjectStatus.DEVELOPING);
            assertThat(project.getTitle()).isEqualTo("바꾼 프로젝트명");
            assertThat(project.getUpdatedAt()).isAfter(PAST);

            //3. 개발과정의 값과 수정 일시가 저장되었는지 확인
            DevCourseEntity devCourse = updatedDevCourse();
            assertThat(devCourse.getId()).isEqualTo(project.getDevCourseId());
            assertThat(devCourse.getTitle()).isEqualTo("바꾼 과정명");
            assertThat(devCourse.getObjective()).isEqualTo("바꾼 교육 목표");
            assertThat(devCourse.getDescription()).isEqualTo("바꾼 설명");
            assertThat(devCourse.getUpdatedAt()).isAfter(PAST);

            //4. 응답에 프로젝트가 담겼는지 확인
            assertProject(response, project);
        }

        @Test
        void 프로젝트_기본_정보를_수정해도_과정_종류는_변경되지_않는다() {
            //1. 자격 과정의 프로젝트를 수정
            CourseDevProjectEntity project = project(DevProjectStatus.DEVELOPING);
            CourseDevProjectResponse response = courseDevProjectService.update(project.getId(), updateRequest());

            //2. 응답의 과정 종류가 그대로인지 확인
            assertThat(response.getCourse().getCourseType()).isEqualTo(CourseType.CERTIFICATION);
        }

        @Test
        void DRAFT이거나_개발_중인_프로젝트는_상태가_그대로이다() {
            //1. 상태마다 수정하면 같은 상태로 저장하는지 확인
            for (DevProjectStatus status : List.of(DevProjectStatus.DRAFT, DevProjectStatus.DEVELOPING)) {
                CourseDevProjectEntity project = project(status);
                courseDevProjectService.update(project.getId(), updateRequest());
                verify(projectMapper).update(project, status);
                assertThat(project.getStatus()).isEqualTo(status);
            }
        }

        @Test
        void 반려된_프로젝트를_수정하면_개발_중으로_전환되고_반려_사유는_남는다() {
            //1. 반려된 프로젝트를 과정 개발자가 수정
            login(Roles.COURSE_DEVELOPER);
            CourseDevProjectEntity project = project(DevProjectStatus.REJECTED, CURRENT_USER_ID);
            project.setRejectReason("문항을 보완해야 한다");
            courseDevProjectService.update(project.getId(), updateRequest());

            //2. 개발 중으로 전환되고 반려 사유가 남는지 확인
            verify(projectMapper).update(project, DevProjectStatus.REJECTED);
            assertThat(project.getStatus()).isEqualTo(DevProjectStatus.DEVELOPING);
            assertThat(project.getRejectReason()).isEqualTo("문항을 보완해야 한다");
        }

        @Test
        void 교육_목표와_설명이_누락된_경우_null로_저장된다() {
            //1. 필수 값만 있는 요청으로 수정
            CourseDevProjectUpdateRequest request = updateRequest();
            request.getCourse().setObjective(null);
            request.getCourse().setDescription(null);
            courseDevProjectService.update(project(DevProjectStatus.DRAFT).getId(), request);

            //2. null로 저장되었는지 확인
            assertThat(updatedDevCourse().getObjective()).isNull();
            assertThat(updatedDevCourse().getDescription()).isNull();
        }

        @Test
        void 검수_중이거나_승인된_프로젝트는_수정할_수_없다() {
            //1. 잠긴 상태마다 오류를 반환하는지 확인
            for (DevProjectStatus status : List.of(DevProjectStatus.REVIEWING, DevProjectStatus.APPROVED)) {
                UUID projectId = project(status).getId();
                assertInvalidState(() -> courseDevProjectService.update(projectId, updateRequest()), projectId);
            }

            //2. 저장하지 않았는지 확인
            verify(projectMapper, never()).update(any(), any());
            verify(projectMapper, never()).updateDevCourse(any());
        }

        @Test
        void 조회한_뒤_다른_요청이_상태를_변경한_경우_오류를_반환한다() {
            //1. 저장할 때 상태가 달라 한 행도 변경되지 않으면 오류를 반환하는지 확인
            UUID projectId = project(DevProjectStatus.DEVELOPING).getId();
            when(projectMapper.update(any(), any())).thenReturn(0);
            assertInvalidState(() -> courseDevProjectService.update(projectId, updateRequest()), projectId);

            //2. 개발과정은 저장하지 않았는지 확인
            verify(projectMapper, never()).updateDevCourse(any());
        }

        @Test
        void 입력이_올바르지_않으면_없는_프로젝트여도_오류를_반환한다() {
            //1. 프로젝트명과 과정명이 누락되었거나 공백뿐이거나 200자를 초과하면 입력 오류를 반환하는지 확인
            for (String title : new String[] { null, " ", "가".repeat(201) }) {
                assertInvalidUpdate(request -> request.setTitle(title), "title");
                assertInvalidUpdate(request -> request.getCourse().setTitle(title), "course.title");
            }

            //2. 개발과정이 누락되었거나 교육 목표가 5,000자, 설명이 10,000자를 초과하면 입력 오류를 반환하는지 확인
            assertInvalidUpdate(request -> request.setCourse(null), "course");
            assertInvalidUpdate(request -> request.getCourse().setObjective("가".repeat(5_001)), "course.objective");
            assertInvalidUpdate(request -> request.getCourse().setDescription("가".repeat(10_001)),
                    "course.description");
        }

        @Test
        void 없거나_담당하지_않는_프로젝트는_404이다() {
            //1. 없는 프로젝트와 접근 범위 밖의 프로젝트가 동일한 404인지 확인
            assertOutOfScope(projectId -> courseDevProjectService.update(projectId, updateRequest()));
            verify(projectMapper, never()).update(any(), any());
        }

        @Test
        void 수정_권한이_없으면_403이다() {
            //1. 수정 권한이 없는 사용자로 로그인
            UUID projectId = project(DevProjectStatus.DRAFT).getId();
            loginWithout(Permissions.DEV_PROJECT_UPDATE);

            //2. 수정하면 403인지 확인
            assertForbidden(() -> courseDevProjectService.update(projectId, updateRequest()),
                    Permissions.DEV_PROJECT_UPDATE);
        }

        private void assertInvalidUpdate(Consumer<CourseDevProjectUpdateRequest> change, String field) {
            CourseDevProjectUpdateRequest request = updateRequest();
            change.accept(request);
            assertInvalid(() -> courseDevProjectService.update(UUID.randomUUID(), request),
                    "update.request." + field);
        }

        private DevCourseEntity updatedDevCourse() {
            ArgumentCaptor<DevCourseEntity> captor = ArgumentCaptor.forClass(DevCourseEntity.class);
            verify(projectMapper).updateDevCourse(captor.capture());
            return captor.getValue();
        }
    }

    @Nested
    @DisplayName("UC-D03 개발 프로젝트 담당자 지정")
    class Assign {

        private final UUID newDeveloperId = UUID.randomUUID();
        private final UUID newReviewerId = UUID.randomUUID();

        @BeforeEach
        void 새_담당자는_지정할_수_있는_사용자이다() {
            when(userChecker.isAssignable(newDeveloperId, Roles.COURSE_DEVELOPER)).thenReturn(true);
            when(userChecker.isAssignable(newReviewerId, Roles.COURSE_DEV_MANAGER)).thenReturn(true);
        }

        @Test
        void 과정_개발자와_검수자를_지정한다() {
            //1. 개발 중인 프로젝트에 두 담당자를 지정
            CourseDevProjectEntity project = project(DevProjectStatus.DEVELOPING);
            CourseDevProjectResponse response = courseDevProjectService.assign(project.getId(),
                    assignRequest(newDeveloperId, newReviewerId));

            //2. 상태는 그대로이고 두 담당자가 저장되었는지 확인
            verify(projectMapper).update(project, DevProjectStatus.DEVELOPING);
            assertThat(project.getStatus()).isEqualTo(DevProjectStatus.DEVELOPING);
            assertThat(project.getCourseDeveloperId()).isEqualTo(newDeveloperId);
            assertThat(project.getReviewerId()).isEqualTo(newReviewerId);

            //3. 응답에 두 담당자의 ID와 이름이 담겼는지 확인
            assertProject(response, project);
        }

        @Test
        void null이면_담당자를_비운다() {
            //1. 두 담당자가 지정된 프로젝트에 null을 지정하면 모두 비우는지 확인
            CourseDevProjectEntity project = project(DevProjectStatus.DEVELOPING);
            courseDevProjectService.assign(project.getId(), assignRequest(null, null));
            verify(projectMapper).update(project, DevProjectStatus.DEVELOPING);
            assertThat(project.getCourseDeveloperId()).isNull();
            assertThat(project.getReviewerId()).isNull();
        }

        @Test
        void 검수_중인_프로젝트의_검수자를_변경할_수_있다() {
            //1. 검수 중인 프로젝트의 검수자만 변경
            CourseDevProjectEntity project = project(DevProjectStatus.REVIEWING);
            courseDevProjectService.assign(project.getId(), assignRequest(DEVELOPER_ID, newReviewerId));

            //2. 검수자가 변경되고 상태는 그대로인지 확인
            verify(projectMapper).update(project, DevProjectStatus.REVIEWING);
            assertThat(project.getStatus()).isEqualTo(DevProjectStatus.REVIEWING);
            assertThat(project.getReviewerId()).isEqualTo(newReviewerId);
        }

        /** 지정한 뒤 역할이 회수되거나 비활성이 된 담당자가 있어도 다른 담당자를 변경할 수 있어야 한다. */
        @Test
        void 이미_지정된_담당자는_역할을_다시_확인하지_않는다() {
            //1. 지금의 담당자가 지정할 수 없는 사용자인 상태에서 같은 담당자를 지정
            CourseDevProjectEntity project = project(DevProjectStatus.DEVELOPING);
            courseDevProjectService.assign(project.getId(), assignRequest(DEVELOPER_ID, REVIEWER_ID));

            //2. 오류 없이 저장되었는지 확인
            verify(projectMapper).update(project, DevProjectStatus.DEVELOPING);
            assertThat(project.getCourseDeveloperId()).isEqualTo(DEVELOPER_ID);
            assertThat(project.getReviewerId()).isEqualTo(REVIEWER_ID);
        }

        /** 없는 사용자, 비활성 사용자, 역할이 없는 사용자의 구분은 사용자의 Service가 한다. */
        @Test
        void 지정할_수_없는_사용자를_지정하면_오류를_반환한다() {
            UUID projectId = project(DevProjectStatus.DEVELOPING).getId();

            //1. 과정 개발 관리자 역할만 있는 사용자를 과정 개발자로 지정하면 오류를 반환하는지 확인
            assertViolations(
                    () -> courseDevProjectService.assign(projectId, assignRequest(newReviewerId, newReviewerId)),
                    tuple("courseDeveloperId", CommonErrorCode.COMMON_INVALID_REFERENCE));

            //2. 과정 개발자 역할만 있는 사용자를 검수자로 지정하면 오류를 반환하는지 확인
            assertViolations(
                    () -> courseDevProjectService.assign(projectId, assignRequest(newDeveloperId, newDeveloperId)),
                    tuple("reviewerId", CommonErrorCode.COMMON_INVALID_REFERENCE));

            //3. 저장하지 않았는지 확인
            verify(projectMapper, never()).update(any(), any());
        }

        @Test
        void 승인된_프로젝트는_담당자를_지정할_수_없다() {
            //1. 승인된 프로젝트에 지정하면 오류를 반환하고 저장하지 않는지 확인
            UUID projectId = project(DevProjectStatus.APPROVED).getId();
            assertInvalidState(
                    () -> courseDevProjectService.assign(projectId, assignRequest(newDeveloperId, newReviewerId)),
                    projectId);
            verify(projectMapper, never()).update(any(), any());
        }

        @Test
        void 조회한_뒤_다른_요청이_상태를_변경한_경우_오류를_반환한다() {
            //1. 저장할 때 상태가 달라 한 행도 변경되지 않으면 오류를 반환하는지 확인
            UUID projectId = project(DevProjectStatus.REVIEWING).getId();
            when(projectMapper.update(any(), any())).thenReturn(0);
            assertInvalidState(
                    () -> courseDevProjectService.assign(projectId, assignRequest(newDeveloperId, newReviewerId)),
                    projectId);
        }

        @Test
        void 없거나_담당하지_않는_프로젝트는_404이다() {
            //1. 없는 프로젝트와 접근 범위 밖의 프로젝트가 동일한 404인지 확인
            assertOutOfScope(projectId -> courseDevProjectService.assign(projectId, assignRequest(null, null)));
        }

        @Test
        void 지정_권한이_없으면_403이다() {
            //1. 지정 권한이 없는 사용자로 로그인
            UUID projectId = project(DevProjectStatus.DRAFT).getId();
            loginWithout(Permissions.DEV_PROJECT_ASSIGN);

            //2. 지정하면 403인지 확인
            assertForbidden(() -> courseDevProjectService.assign(projectId, assignRequest(null, null)),
                    Permissions.DEV_PROJECT_ASSIGN);
        }
    }

    @Nested
    @DisplayName("프로젝트 삭제")
    class Delete {

        @Test
        void 프로젝트를_개발과정과_커리큘럼과_함께_삭제한다() {
            //1. 삭제할 수 있는 상태마다 삭제
            for (DevProjectStatus status : List.of(DevProjectStatus.DRAFT, DevProjectStatus.DEVELOPING,
                    DevProjectStatus.REJECTED)) {
                CourseDevProjectEntity project = project(status);
                UUID devCourseId = project.getDevCourseId();
                courseDevProjectService.delete(project.getId());

                //2. 문항을 시험과 설문보다, 항목을 개발과정과 프로젝트보다 먼저 삭제하는지 확인
                InOrder order = inOrder(curriculumMapper, projectMapper);
                order.verify(curriculumMapper).deleteExamQuestionsByDevCourseId(devCourseId);
                order.verify(curriculumMapper).deleteExamsByDevCourseId(devCourseId);
                order.verify(projectMapper).deleteDevCourseByProjectId(project.getId());
                order.verify(projectMapper).delete(project.getId(), status);
                order = inOrder(curriculumMapper, projectMapper);
                order.verify(curriculumMapper).deleteSurveyQuestionsByDevCourseId(devCourseId);
                order.verify(curriculumMapper).deleteSurveysByDevCourseId(devCourseId);
                order.verify(projectMapper).deleteDevCourseByProjectId(project.getId());
                order = inOrder(curriculumMapper, projectMapper);
                order.verify(curriculumMapper).deleteAssignmentsByDevCourseId(devCourseId);
                order.verify(curriculumMapper).deleteLessonsByDevCourseId(devCourseId);
                order.verify(projectMapper).deleteDevCourseByProjectId(project.getId());
            }
        }

        @Test
        void 검수_중이거나_승인된_프로젝트는_삭제할_수_없다() {
            //1. 잠긴 상태마다 오류를 반환하는지 확인
            for (DevProjectStatus status : List.of(DevProjectStatus.REVIEWING, DevProjectStatus.APPROVED)) {
                UUID projectId = project(status).getId();
                assertInvalidState(() -> courseDevProjectService.delete(projectId), projectId);
            }

            //2. 아무것도 삭제하지 않았는지 확인
            verifyNoInteractions(curriculumMapper);
            verify(projectMapper, never()).deleteDevCourseByProjectId(any());
            verify(projectMapper, never()).delete(any(), any());
        }

        @Test
        void 조회한_뒤_다른_요청이_상태를_변경한_경우_오류를_반환한다() {
            //1. 삭제할 때 상태가 달라 한 행도 삭제되지 않으면 오류를 반환하는지 확인
            UUID projectId = project(DevProjectStatus.DRAFT).getId();
            when(projectMapper.delete(any(), any())).thenReturn(0);
            assertInvalidState(() -> courseDevProjectService.delete(projectId), projectId);
        }

        @Test
        void 없거나_담당하지_않는_프로젝트는_404이다() {
            //1. 없는 프로젝트와 접근 범위 밖의 프로젝트가 동일한 404인지 확인
            assertOutOfScope(courseDevProjectService::delete);
            verify(projectMapper, never()).delete(any(), any());
        }

        @Test
        void 삭제_권한이_없으면_403이다() {
            //1. 삭제 권한이 없는 사용자로 로그인
            UUID projectId = project(DevProjectStatus.DRAFT).getId();
            loginWithout(Permissions.DEV_PROJECT_DELETE);

            //2. 삭제하면 403인지 확인
            assertForbidden(() -> courseDevProjectService.delete(projectId), Permissions.DEV_PROJECT_DELETE);
        }
    }

    @Nested
    @DisplayName("UC-D06 검수 요청")
    class Submit {

        @Test
        void 검수를_요청하면_검수_중이_되고_요청_일시가_기록된다() {
            //1. 과정 개발자가 차시, 시험과 문항, 설문과 문항이 있는 프로젝트의 검수를 요청
            login(Roles.COURSE_DEVELOPER);
            CourseDevProjectEntity project = project(DevProjectStatus.DEVELOPING, CURRENT_USER_ID);
            lesson(project);
            DevExamEntity exam = exam("시험");
            when(curriculumMapper.selectExamsByDevCourseId(project.getDevCourseId())).thenReturn(List.of(exam));
            when(curriculumMapper.selectExamQuestionsByDevCourseId(project.getDevCourseId()))
                    .thenReturn(List.of(question(exam, QuestionType.MULTIPLE, "[\"가\",\"나\"]", "2"),
                            question(exam, QuestionType.SHORT, null, "자바"),
                            question(exam, QuestionType.ESSAY, null, null)));
            DevSurveyEntity survey = survey("설문");
            when(curriculumMapper.selectSurveysByDevCourseId(project.getDevCourseId())).thenReturn(List.of(survey));
            when(curriculumMapper.selectSurveyQuestionsByDevCourseId(project.getDevCourseId()))
                    .thenReturn(List.of(question(survey, SurveyQuestionType.RATING, null)));
            Instant before = Instant.now();
            CourseDevProjectSubmitResponse response = courseDevProjectService.submit(project.getId());

            //2. 상태와 검수 요청 일시가 저장되었는지 확인
            verify(projectMapper).update(project, DevProjectStatus.DEVELOPING);
            assertThat(project.getStatus()).isEqualTo(DevProjectStatus.REVIEWING);
            assertThat(project.getSubmittedAt()).isBetween(before, Instant.now());

            //3. 응답에 프로젝트의 ID, 상태, 검수 요청 일시가 담겼는지 확인
            assertThat(response.getCourseDevProjectId()).isEqualTo(project.getId());
            assertThat(response.getStatus()).isEqualTo(DevProjectStatus.REVIEWING);
            assertThat(response.getSubmittedAt()).isEqualTo(project.getSubmittedAt());
        }

        @Test
        void DRAFT인_프로젝트도_차시만_있으면_검수를_요청할_수_있다() {
            //1. 차시만 있는 DRAFT 상태의 프로젝트의 검수를 요청하면 검수 중이 되는지 확인
            CourseDevProjectEntity project = project(DevProjectStatus.DRAFT);
            lesson(project);
            assertThat(courseDevProjectService.submit(project.getId()).getStatus())
                    .isEqualTo(DevProjectStatus.REVIEWING);
            verify(projectMapper).update(project, DevProjectStatus.DRAFT);
        }

        @Test
        void 반려된_프로젝트를_다시_요청하면_이전_반려_사유가_비워진다() {
            //1. 반려된 프로젝트의 검수를 다시 요청
            CourseDevProjectEntity project = project(DevProjectStatus.REJECTED);
            project.setRejectReason("문항을 보완해야 한다");
            lesson(project);
            courseDevProjectService.submit(project.getId());

            //2. 반려 사유가 비워지고 검수 중으로 저장되었는지 확인
            verify(projectMapper).update(project, DevProjectStatus.REJECTED);
            assertThat(project.getStatus()).isEqualTo(DevProjectStatus.REVIEWING);
            assertThat(project.getRejectReason()).isNull();
        }

        @Test
        void 차시가_없으면_오류를_반환한다() {
            //1. 항목이 없는 프로젝트의 검수를 요청하면 차시의 오류를 반환하고 상태를 변경하지 않는지 확인
            UUID projectId = project(DevProjectStatus.DEVELOPING).getId();
            assertViolations(() -> courseDevProjectService.submit(projectId),
                    tuple("lessons", CommonErrorCode.COMMON_REQUIRED));
            verify(projectMapper, never()).update(any(), any());
        }

        @Test
        void 완성되지_않은_항목이_여러_개이면_모두_반환한다() {
            //1. 차시가 없고, 두 번째 시험의 문항이 완성되지 않았고, 문항이 없는 시험과 설문이 있는 프로젝트 준비
            CourseDevProjectEntity project = project(DevProjectStatus.DEVELOPING);
            UUID devCourseId = project.getDevCourseId();
            DevExamEntity empty = exam("문항이 없는 시험");
            DevExamEntity incomplete = exam("선택지나 정답이 없는 시험");
            when(curriculumMapper.selectExamsByDevCourseId(devCourseId)).thenReturn(List.of(empty, incomplete));
            when(curriculumMapper.selectExamQuestionsByDevCourseId(devCourseId))
                    .thenReturn(List.of(question(incomplete, QuestionType.MULTIPLE, "[\"가\",\"나\"]", "1"),
                            question(incomplete, QuestionType.MULTIPLE, null, "1"),
                            question(incomplete, QuestionType.MULTIPLE, "[\"가\",\"나\"]", null)));
            DevSurveyEntity complete = survey("문항이 있는 설문");
            when(curriculumMapper.selectSurveysByDevCourseId(devCourseId))
                    .thenReturn(List.of(complete, survey("문항이 없는 설문")));
            when(curriculumMapper.selectSurveyQuestionsByDevCourseId(devCourseId))
                    .thenReturn(List.of(question(complete, SurveyQuestionType.TEXT, null)));

            //2. 항목마다 커리큘럼 조회 응답의 위치와 함께 오류를 반환하는지 확인
            assertViolations(() -> courseDevProjectService.submit(project.getId()),
                    tuple("lessons", CommonErrorCode.COMMON_REQUIRED),
                    tuple("exams[0].questions", CommonErrorCode.COMMON_REQUIRED),
                    tuple("exams[1].questions[1].choices", CommonErrorCode.COMMON_REQUIRED),
                    tuple("exams[1].questions[2].answer", CommonErrorCode.COMMON_REQUIRED),
                    tuple("surveys[1].questions", CommonErrorCode.COMMON_REQUIRED));

            //3. 상태를 변경하지 않았는지 확인
            verify(projectMapper, never()).update(any(), any());
        }

        @Test
        void 검수_중이거나_승인된_프로젝트는_완성되지_않았어도_상태_오류를_반환한다() {
            //1. 잠긴 상태마다 항목이 없는 프로젝트의 검수를 요청하면 상태 오류를 반환하는지 확인
            for (DevProjectStatus status : List.of(DevProjectStatus.REVIEWING, DevProjectStatus.APPROVED)) {
                UUID projectId = project(status).getId();
                assertInvalidState(() -> courseDevProjectService.submit(projectId), projectId);
            }
        }

        @Test
        void 조회한_뒤_다른_요청이_상태를_변경한_경우_오류를_반환한다() {
            //1. 저장할 때 상태가 달라 한 행도 변경되지 않으면 오류를 반환하는지 확인
            CourseDevProjectEntity project = project(DevProjectStatus.DEVELOPING);
            lesson(project);
            when(projectMapper.update(any(), any())).thenReturn(0);
            assertInvalidState(() -> courseDevProjectService.submit(project.getId()), project.getId());
        }

        @Test
        void 없거나_담당하지_않는_프로젝트는_404이다() {
            //1. 없는 프로젝트와 접근 범위 밖의 프로젝트가 동일한 404인지 확인
            assertOutOfScope(courseDevProjectService::submit);
        }

        @Test
        void 검수_요청_권한이_없으면_403이다() {
            //1. 검수 요청 권한이 없는 사용자로 로그인
            UUID projectId = project(DevProjectStatus.DEVELOPING).getId();
            loginWithout(Permissions.DEV_PROJECT_SUBMIT);

            //2. 요청하면 403인지 확인
            assertForbidden(() -> courseDevProjectService.submit(projectId), Permissions.DEV_PROJECT_SUBMIT);
        }

        /** 이 프로젝트에 차시가 하나 있다. */
        private void lesson(CourseDevProjectEntity project) {
            when(curriculumMapper.selectLessonsByDevCourseId(project.getDevCourseId()))
                    .thenReturn(List.of(new DevLessonEntity()));
        }
    }

    @Nested
    @DisplayName("UC-D07 검수 승인")
    class Approve {

        @Test
        void 승인하면_승인된_상태가_되고_검수_일시가_기록된다() {
            //1. 검수자로 지정되지 않은 과정 개발 관리자가 의견 없이 승인
            CourseDevProjectEntity project = project(DevProjectStatus.REVIEWING);
            Instant before = Instant.now();
            CourseDevProjectReviewResponse response = courseDevProjectService.approve(project.getId(),
                    new CourseDevProjectApproveRequest());

            //2. 상태와 검수 일시가 저장되었는지 확인
            verify(projectMapper).update(project, DevProjectStatus.REVIEWING);
            assertThat(project.getStatus()).isEqualTo(DevProjectStatus.APPROVED);
            assertThat(project.getReviewedAt()).isBetween(before, Instant.now());

            //3. 응답에 프로젝트의 ID, 상태, 검수 일시가 담겼는지 확인
            assertThat(response.getCourseDevProjectId()).isEqualTo(project.getId());
            assertThat(response.getStatus()).isEqualTo(DevProjectStatus.APPROVED);
            assertThat(response.getReviewedAt()).isEqualTo(project.getReviewedAt());
        }

        @Test
        void 과정_개발자가_지정되지_않은_프로젝트도_승인할_수_있다() {
            //1. 과정 개발자가 없는 프로젝트를 승인하면 승인된 상태가 되는지 확인
            CourseDevProjectEntity project = project(DevProjectStatus.REVIEWING, null);
            assertThat(courseDevProjectService.approve(project.getId(), new CourseDevProjectApproveRequest())
                    .getStatus()).isEqualTo(DevProjectStatus.APPROVED);
        }

        @Test
        void 과정_개발자_본인은_승인할_수_없다() {
            //1. 현재 사용자가 과정 개발자이면 상태와 관계없이 403인지 확인
            for (DevProjectStatus status : List.of(DevProjectStatus.REVIEWING, DevProjectStatus.DEVELOPING)) {
                UUID projectId = project(status, CURRENT_USER_ID).getId();
                assertThatThrownBy(() -> courseDevProjectService.approve(projectId,
                        new CourseDevProjectApproveRequest())).isInstanceOfSatisfying(ApiException.class, e -> {
                            assertThat(e.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                            assertThat(e.getCode()).isEqualTo(CommonErrorCode.COMMON_FORBIDDEN);
                            assertThat(e.getDetails()).containsOnly(Map.entry("courseDevProjectId", projectId));
                        });
            }

            //2. 저장하지 않았는지 확인
            verify(projectMapper, never()).update(any(), any());
        }

        @Test
        void 검수_중이_아닌_프로젝트는_승인할_수_없다() {
            //1. 검수 중이 아닌 상태마다 오류를 반환하는지 확인
            for (DevProjectStatus status : List.of(DevProjectStatus.DRAFT, DevProjectStatus.DEVELOPING,
                    DevProjectStatus.APPROVED, DevProjectStatus.REJECTED)) {
                UUID projectId = project(status).getId();
                assertInvalidState(
                        () -> courseDevProjectService.approve(projectId, new CourseDevProjectApproveRequest()),
                        projectId);
            }

            //2. 저장하지 않았는지 확인
            verify(projectMapper, never()).update(any(), any());
        }

        @Test
        void 의견이_500자를_초과하면_오류를_반환한다() {
            UUID projectId = project(DevProjectStatus.REVIEWING).getId();
            CourseDevProjectApproveRequest request = new CourseDevProjectApproveRequest();

            //1. 501자이면 입력 오류를 반환하는지 확인
            request.setComment("가".repeat(501));
            assertInvalid(() -> courseDevProjectService.approve(projectId, request), "approve.request.comment");

            //2. 500자는 승인되는지 확인
            request.setComment("가".repeat(500));
            assertThat(courseDevProjectService.approve(projectId, request).getStatus())
                    .isEqualTo(DevProjectStatus.APPROVED);
        }

        @Test
        void 조회한_뒤_다른_요청이_상태를_변경한_경우_오류를_반환한다() {
            //1. 저장할 때 상태가 달라 한 행도 변경되지 않으면 오류를 반환하는지 확인
            UUID projectId = project(DevProjectStatus.REVIEWING).getId();
            when(projectMapper.update(any(), any())).thenReturn(0);
            assertInvalidState(
                    () -> courseDevProjectService.approve(projectId, new CourseDevProjectApproveRequest()), projectId);
        }

        @Test
        void 없거나_담당하지_않는_프로젝트는_404이다() {
            //1. 없는 프로젝트와 접근 범위 밖의 프로젝트가 동일한 404인지 확인
            assertOutOfScope(
                    projectId -> courseDevProjectService.approve(projectId, new CourseDevProjectApproveRequest()));
        }

        @Test
        void 승인_권한이_없으면_403이다() {
            //1. 승인 권한이 없는 사용자로 로그인
            UUID projectId = project(DevProjectStatus.REVIEWING).getId();
            loginWithout(Permissions.DEV_PROJECT_APPROVE);

            //2. 승인하면 필요한 권한이 담긴 403인지 확인
            assertForbidden(() -> courseDevProjectService.approve(projectId, new CourseDevProjectApproveRequest()),
                    Permissions.DEV_PROJECT_APPROVE);
        }
    }

    @Nested
    @DisplayName("UC-D08 검수 반려")
    class Reject {

        @Test
        void 반려하면_반려된_상태가_되고_사유와_검수_일시가_기록된다() {
            //1. 검수 중인 프로젝트를 반려
            CourseDevProjectEntity project = project(DevProjectStatus.REVIEWING);
            Instant before = Instant.now();
            CourseDevProjectReviewResponse response = courseDevProjectService.reject(project.getId(),
                    rejectRequest("문항을 보완해야 한다"));

            //2. 상태, 반려 사유, 검수 일시가 저장되었는지 확인
            verify(projectMapper).update(project, DevProjectStatus.REVIEWING);
            assertThat(project.getStatus()).isEqualTo(DevProjectStatus.REJECTED);
            assertThat(project.getRejectReason()).isEqualTo("문항을 보완해야 한다");
            assertThat(project.getReviewedAt()).isBetween(before, Instant.now());

            //3. 응답에 프로젝트의 ID, 상태, 검수 일시가 담겼는지 확인
            assertThat(response.getCourseDevProjectId()).isEqualTo(project.getId());
            assertThat(response.getStatus()).isEqualTo(DevProjectStatus.REJECTED);
            assertThat(response.getReviewedAt()).isEqualTo(project.getReviewedAt());
        }

        @Test
        void 과정_개발자_본인도_반려할_수_있다() {
            //1. 현재 사용자가 과정 개발자인 프로젝트를 반려하면 반려된 상태가 되는지 확인
            CourseDevProjectEntity project = project(DevProjectStatus.REVIEWING, CURRENT_USER_ID);
            assertThat(courseDevProjectService.reject(project.getId(), rejectRequest("사유")).getStatus())
                    .isEqualTo(DevProjectStatus.REJECTED);
        }

        @Test
        void 반려_사유가_올바르지_않으면_오류를_반환한다() {
            UUID projectId = project(DevProjectStatus.REVIEWING).getId();

            //1. 누락되었거나 공백뿐이거나 500자를 초과하면 입력 오류를 반환하는지 확인
            for (String reason : new String[] { null, " ", "가".repeat(501) }) {
                assertInvalid(() -> courseDevProjectService.reject(projectId, rejectRequest(reason)),
                        "reject.request.reason");
            }
            verify(projectMapper, never()).update(any(), any());

            //2. 500자는 반려되는지 확인
            assertThat(courseDevProjectService.reject(projectId, rejectRequest("가".repeat(500))).getStatus())
                    .isEqualTo(DevProjectStatus.REJECTED);
        }

        @Test
        void 검수_중이_아닌_프로젝트는_반려할_수_없다() {
            //1. 검수 중이 아닌 상태마다 오류를 반환하는지 확인
            for (DevProjectStatus status : List.of(DevProjectStatus.DRAFT, DevProjectStatus.DEVELOPING,
                    DevProjectStatus.APPROVED, DevProjectStatus.REJECTED)) {
                UUID projectId = project(status).getId();
                assertInvalidState(() -> courseDevProjectService.reject(projectId, rejectRequest("사유")), projectId);
            }

            //2. 저장하지 않았는지 확인
            verify(projectMapper, never()).update(any(), any());
        }

        @Test
        void 조회한_뒤_다른_요청이_상태를_변경한_경우_오류를_반환한다() {
            //1. 저장할 때 상태가 달라 한 행도 변경되지 않으면 오류를 반환하는지 확인
            UUID projectId = project(DevProjectStatus.REVIEWING).getId();
            when(projectMapper.update(any(), any())).thenReturn(0);
            assertInvalidState(() -> courseDevProjectService.reject(projectId, rejectRequest("사유")), projectId);
        }

        @Test
        void 없거나_담당하지_않는_프로젝트는_404이다() {
            //1. 없는 프로젝트와 접근 범위 밖의 프로젝트가 동일한 404인지 확인
            assertOutOfScope(projectId -> courseDevProjectService.reject(projectId, rejectRequest("사유")));
        }

        @Test
        void 반려_권한이_없으면_403이다() {
            //1. 반려 권한이 없는 사용자로 로그인
            UUID projectId = project(DevProjectStatus.REVIEWING).getId();
            loginWithout(Permissions.DEV_PROJECT_REJECT);

            //2. 반려하면 403인지 확인
            assertForbidden(() -> courseDevProjectService.reject(projectId, rejectRequest("사유")),
                    Permissions.DEV_PROJECT_REJECT);
        }
    }

    @Nested
    @DisplayName("UC-D09 과정 등록")
    class PublishCourse {

        @Test
        void 승인된_프로젝트의_개발과정과_등록_옵션으로_과정을_등록한다() {
            //1. 개정 프로젝트와 등록 옵션, 과정의 Service가 반환할 응답 준비
            CourseDevProjectEntity project = project(DevProjectStatus.APPROVED);
            project.setTargetCourseId(UUID.randomUUID());
            CourseDevProjectPublishRequest request = new CourseDevProjectPublishRequest();
            request.setDefaultMinProgressRate(new BigDecimal("70"));
            request.setDeprecatePrevious(true);
            CoursePublishResponse published = new CoursePublishResponse();
            when(courseService.publish(any())).thenReturn(published);

            //2. 과정의 Service가 반환한 응답을 그대로 반환하는지 확인
            assertThat(courseDevProjectService.publishCourse(project.getId(), request)).isSameAs(published);

            //3. 프로젝트의 ID, 개정 대상, 개발과정의 값과 등록 옵션을 넘겼는지 확인
            CoursePublishRequest passed = passedRequest();
            assertThat(passed.getCourseDevProjectId()).isEqualTo(project.getId());
            assertThat(passed.getTargetCourseId()).isEqualTo(project.getTargetCourseId());
            assertThat(passed.getDefaultMinProgressRate()).isEqualTo(new BigDecimal("70"));
            assertThat(passed.isDeprecatePrevious()).isTrue();
            CourseContent content = passed.getContent();
            assertThat(content.getCode()).isEqualTo("SPRING_BASIC");
            assertThat(content.getTitle()).isEqualTo("스프링 기초");
            assertThat(content.getObjective()).isEqualTo("교육 목표");
            assertThat(content.getDescription()).isEqualTo("설명");
            assertThat(content.getCourseType()).isEqualTo(CourseType.CERTIFICATION);

            //4. 프로젝트는 변경하지 않았는지 확인
            verify(projectMapper, never()).update(any(), any());
        }

        @Test
        void 개발_커리큘럼의_모든_항목과_값을_넘긴다() {
            //1. 차시, 과제, 시험과 문항, 설문과 문항이 있는 승인된 프로젝트 준비
            CourseDevProjectEntity project = project(DevProjectStatus.APPROVED);
            UUID devCourseId = project.getDevCourseId();
            DevLessonEntity lesson = new DevLessonEntity();
            lesson.setTitle("1강");
            lesson.setSortOrder(3);
            lesson.setDurationSec(600);
            lesson.setContentUrl("https://cdn.example.com/1.mp4");
            when(curriculumMapper.selectLessonsByDevCourseId(devCourseId)).thenReturn(List.of(lesson));
            DevAssignmentEntity assignment = new DevAssignmentEntity();
            assignment.setTitle("과제");
            assignment.setDescription("과제 설명");
            assignment.setMaxScore(50);
            assignment.setRequired(false);
            assignment.setSortOrder(4);
            when(curriculumMapper.selectAssignmentsByDevCourseId(devCourseId)).thenReturn(List.of(assignment));
            DevExamEntity exam = exam("시험");
            exam.setTimeLimitMin(30);
            exam.setPassScore(60);
            exam.setMaxAttempts(3);
            exam.setRequired(false);
            exam.setSortOrder(5);
            DevExamEntity otherExam = exam("문항이 다른 시험");
            when(curriculumMapper.selectExamsByDevCourseId(devCourseId)).thenReturn(List.of(exam, otherExam));
            DevExamQuestionEntity multiple = question(exam, QuestionType.MULTIPLE, "[\"가\",\"나\"]", "2");
            multiple.setPoints(10);
            multiple.setSortOrder(6);
            when(curriculumMapper.selectExamQuestionsByDevCourseId(devCourseId))
                    .thenReturn(List.of(multiple, question(otherExam, QuestionType.ESSAY, null, null)));
            DevSurveyEntity survey = survey("설문");
            survey.setRequired(true);
            survey.setSortOrder(7);
            when(curriculumMapper.selectSurveysByDevCourseId(devCourseId)).thenReturn(List.of(survey));
            DevSurveyQuestionEntity choice = question(survey, SurveyQuestionType.CHOICE, "[\"예\",\"아니오\"]");
            choice.setSortOrder(8);
            when(curriculumMapper.selectSurveyQuestionsByDevCourseId(devCourseId))
                    .thenReturn(List.of(choice, question(survey, SurveyQuestionType.TEXT, null)));

            //2. 과정 등록
            courseDevProjectService.publishCourse(project.getId(), new CourseDevProjectPublishRequest());
            CourseContent content = passedRequest().getContent();

            //3. 차시와 과제의 값을 넘겼는지 확인
            assertThat(content.getLessons())
                    .extracting(CourseContent.Lesson::getTitle, CourseContent.Lesson::getSortOrder,
                            CourseContent.Lesson::getDurationSec, CourseContent.Lesson::getContentUrl)
                    .containsExactly(tuple("1강", 3, 600, "https://cdn.example.com/1.mp4"));
            assertThat(content.getAssignments())
                    .extracting(CourseContent.Assignment::getTitle,
                            CourseContent.Assignment::getDescription,
                            CourseContent.Assignment::getMaxScore, CourseContent.Assignment::isRequired,
                            CourseContent.Assignment::getSortOrder)
                    .containsExactly(tuple("과제", "과제 설명", 50, false, 4));

            //4. 시험마다 자기 문항을 넘겼는지 확인
            assertThat(content.getExams())
                    .extracting(CourseContent.Exam::getTitle, CourseContent.Exam::getTimeLimitMin,
                            CourseContent.Exam::getPassScore, CourseContent.Exam::getMaxAttempts,
                            CourseContent.Exam::isRequired, CourseContent.Exam::getSortOrder)
                    .contains(tuple("시험", 30, 60, 3, false, 5));
            assertThat(content.getExams().get(0).getQuestions())
                    .extracting(CourseContent.ExamQuestion::getType,
                            CourseContent.ExamQuestion::getQuestion,
                            CourseContent.ExamQuestion::getChoices, CourseContent.ExamQuestion::getAnswer,
                            CourseContent.ExamQuestion::getPoints,
                            CourseContent.ExamQuestion::getSortOrder)
                    .containsExactly(tuple(QuestionType.MULTIPLE, "문항", List.of("가", "나"), "2", 10, 6));
            assertThat(content.getExams().get(1).getQuestions())
                    .extracting(CourseContent.ExamQuestion::getType,
                            CourseContent.ExamQuestion::getChoices, CourseContent.ExamQuestion::getAnswer)
                    .containsExactly(tuple(QuestionType.ESSAY, null, null));

            //5. 설문과 문항의 값을 넘겼는지 확인
            assertThat(content.getSurveys())
                    .extracting(CourseContent.Survey::getTitle, CourseContent.Survey::isRequired,
                            CourseContent.Survey::getSortOrder)
                    .containsExactly(tuple("설문", true, 7));
            assertThat(content.getSurveys().get(0).getQuestions())
                    .extracting(CourseContent.SurveyQuestion::getType,
                            CourseContent.SurveyQuestion::getQuestion,
                            CourseContent.SurveyQuestion::getChoices,
                            CourseContent.SurveyQuestion::getSortOrder)
                    .containsExactly(tuple(SurveyQuestionType.CHOICE, "문항", List.of("예", "아니오"), 8),
                            tuple(SurveyQuestionType.TEXT, "문항", null, 0));
        }

        @Test
        void 기본_최소_진도율이_0에서_100을_벗어나면_등록할_수_없다() {
            //1. -1과 101이면 입력 오류를 반환하는지 확인
            UUID projectId = project(DevProjectStatus.APPROVED).getId();
            for (String rate : List.of("-1", "101")) {
                CourseDevProjectPublishRequest request = new CourseDevProjectPublishRequest();
                request.setDefaultMinProgressRate(new BigDecimal(rate));
                assertInvalid(() -> courseDevProjectService.publishCourse(projectId, request),
                        "publishCourse.request.defaultMinProgressRate");
            }

            //2. 과정을 등록하지 않았는지 확인
            verifyNoInteractions(courseService);
        }

        @Test
        void 승인되지_않은_프로젝트는_과정으로_등록할_수_없다() {
            //1. 승인되지 않은 상태마다 오류를 반환하는지 확인
            for (DevProjectStatus status : List.of(DevProjectStatus.DRAFT, DevProjectStatus.DEVELOPING,
                    DevProjectStatus.REVIEWING, DevProjectStatus.REJECTED)) {
                UUID projectId = project(status).getId();
                assertInvalidState(
                        () -> courseDevProjectService.publishCourse(projectId, new CourseDevProjectPublishRequest()), projectId);
            }

            //2. 과정을 등록하지 않았는지 확인
            verifyNoInteractions(courseService);
        }

        @Test
        void 없거나_담당하지_않는_프로젝트는_404이다() {
            //1. 없는 프로젝트와 접근 범위 밖의 프로젝트가 동일한 404인지 확인
            assertOutOfScope(
                    projectId -> courseDevProjectService.publishCourse(projectId, new CourseDevProjectPublishRequest()));
            verifyNoInteractions(courseService);
        }

        @Test
        void 과정_등록_권한이_없으면_403이다() {
            //1. 과정 등록 권한이 없는 사용자로 로그인
            UUID projectId = project(DevProjectStatus.APPROVED).getId();
            loginWithout(Permissions.COURSE_PUBLISH);

            //2. 등록하면 403인지 확인
            assertForbidden(() -> courseDevProjectService.publishCourse(projectId, new CourseDevProjectPublishRequest()),
                    Permissions.COURSE_PUBLISH);
        }

        /** 과정의 Service에 넘긴 과정 등록 요청 */
        private CoursePublishRequest passedRequest() {
            ArgumentCaptor<CoursePublishRequest> captor = ArgumentCaptor.forClass(CoursePublishRequest.class);
            verify(courseService).publish(captor.capture());
            return captor.getValue();
        }
    }

    /** 커리큘럼의 건수와 총 재생 시간을 제외한 프로젝트의 정보가 응답에 담겼는지 확인한다. */
    private static void assertProject(CourseDevProjectResponse response, CourseDevProjectEntity project) {
        assertThat(response.getId()).isEqualTo(project.getId());
        assertThat(response.getTitle()).isEqualTo(project.getTitle());
        assertThat(response.getStatus()).isEqualTo(project.getStatus());
        assertThat(response.getCourse().getId()).isEqualTo(project.getDevCourseId());
        assertThat(response.getCourse().getCode()).isEqualTo(project.getCourseCode());
        assertThat(response.getCourse().getTitle()).isEqualTo(project.getCourseTitle());
        assertThat(response.getCourse().getObjective()).isEqualTo(project.getCourseObjective());
        assertThat(response.getCourse().getDescription()).isEqualTo(project.getCourseDescription());
        assertThat(response.getCourse().getCourseType()).isEqualTo(project.getCourseType());
        assertThat(response.getCourseDeveloper().getUserId()).isEqualTo(project.getCourseDeveloperId());
        assertThat(response.getCourseDeveloper().getName()).isEqualTo(project.getCourseDeveloperName());
        assertThat(response.getReviewer().getUserId()).isEqualTo(project.getReviewerId());
        assertThat(response.getReviewer().getName()).isEqualTo(project.getReviewerName());
        assertThat(response.getTargetCourseId()).isEqualTo(project.getTargetCourseId());
        assertThat(response.getRejectReason()).isEqualTo(project.getRejectReason());
        assertThat(response.getSubmittedAt()).isEqualTo(project.getSubmittedAt());
        assertThat(response.getReviewedAt()).isEqualTo(project.getReviewedAt());
        assertThat(response.getUpdatedAt()).isEqualTo(project.getUpdatedAt());
        assertThat(response.getPublishedCourseId()).isEqualTo(project.getPublishedCourseId());
    }

    /**
     * 없는 프로젝트, 다른 사용자가 과정 개발자인 프로젝트, 본인이 검수자로만 지정된 프로젝트가 모두 같은 404인지 확인한다. 상태마다
     * 확인하므로 상태 오류(400)보다 404가 먼저인지도 함께 확인한다.
     */
    private void assertOutOfScope(Consumer<UUID> call) {
        UUID unknownId = UUID.randomUUID();
        assertNotFound(() -> call.accept(unknownId), "courseDevProjectId", unknownId);

        login(Roles.COURSE_DEVELOPER);
        for (DevProjectStatus status : DevProjectStatus.values()) {
            UUID othersId = project(status).getId();
            assertNotFound(() -> call.accept(othersId), "courseDevProjectId", othersId);

            CourseDevProjectEntity reviewing = project(status);
            reviewing.setReviewerId(CURRENT_USER_ID);
            assertNotFound(() -> call.accept(reviewing.getId()), "courseDevProjectId", reviewing.getId());
        }
    }

    private static void assertNotFound(ThrowingCallable call, String idName, UUID id) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ApiException.class, e -> {
            assertThat(e.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
            assertThat(e.getCode()).isEqualTo(CommonErrorCode.COMMON_NOT_FOUND);
            assertThat(e.getDetails()).containsOnly(Map.entry(idName, id));
        });
    }

    private static void assertInvalidState(ThrowingCallable call, UUID courseDevProjectId) {
        assertInvalidState(call, "courseDevProjectId", courseDevProjectId);
    }

    private static void assertInvalidState(ThrowingCallable call, String idName, UUID id) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ApiException.class, e -> {
            assertThat(e.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
            assertThat(e.getCode()).isEqualTo(CommonErrorCode.COMMON_INVALID_STATE);
            assertThat(e.getDetails()).containsEntry(idName, id);
        });
    }

    private static void assertInvalid(ThrowingCallable call, String... paths) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ConstraintViolationException.class,
                e -> assertThat(e.getConstraintViolations()).extracting(v -> v.getPropertyPath().toString())
                        .containsExactlyInAnyOrder(paths));
    }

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

    /** 새 ID와, 서로 같은 생성 일시와 수정 일시가 저장되었는지 확인한다. */
    private static void assertCreated(UUID id, Instant createdAt, Instant updatedAt) {
        assertThat(id).isNotNull();
        assertThat(createdAt).isCloseTo(Instant.now(), within(1, ChronoUnit.MINUTES));
        assertThat(updatedAt).isEqualTo(createdAt);
    }

    /** 프로젝트를 생성한다. 저장한 뒤 다시 조회되는 프로젝트의 값은 확인하지 않는다. */
    private void create(CourseDevProjectCreateRequest request) {
        when(projectMapper.selectById(any())).thenReturn(new CourseDevProjectEntity());
        courseDevProjectService.create(request);
    }

    private CourseDevProjectEntity savedProject() {
        ArgumentCaptor<CourseDevProjectEntity> captor = ArgumentCaptor.forClass(CourseDevProjectEntity.class);
        verify(projectMapper).insert(captor.capture());
        return captor.getValue();
    }

    private DevCourseEntity savedDevCourse() {
        ArgumentCaptor<DevCourseEntity> captor = ArgumentCaptor.forClass(DevCourseEntity.class);
        verify(projectMapper).insertDevCourse(captor.capture());
        return captor.getValue();
    }

    private void verifyNothingCreated() {
        verify(projectMapper, never()).insert(any());
        verify(projectMapper, never()).insertDevCourse(any());
        verifyNoInteractions(curriculumMapper);
    }

    private static CourseDevProjectCreateRequest createRequest() {
        DevCourseCreateRequest course = new DevCourseCreateRequest();
        course.setCode("SPRING_BASIC");
        course.setTitle("스프링 기초");
        course.setObjective("교육 목표");
        course.setDescription("설명");
        CourseDevProjectCreateRequest request = new CourseDevProjectCreateRequest();
        request.setTitle("스프링 개발");
        request.setCourse(course);
        return request;
    }

    private static CourseDevProjectUpdateRequest updateRequest() {
        DevCourseUpdateRequest course = new DevCourseUpdateRequest();
        course.setTitle("바꾼 과정명");
        course.setObjective("바꾼 교육 목표");
        course.setDescription("바꾼 설명");
        CourseDevProjectUpdateRequest request = new CourseDevProjectUpdateRequest();
        request.setTitle("바꾼 프로젝트명");
        request.setCourse(course);
        return request;
    }

    private static CourseDevProjectAssignRequest assignRequest(UUID courseDeveloperId, UUID reviewerId) {
        CourseDevProjectAssignRequest request = new CourseDevProjectAssignRequest();
        request.setCourseDeveloperId(courseDeveloperId);
        request.setReviewerId(reviewerId);
        return request;
    }

    private static CourseDevProjectRejectRequest rejectRequest(String reason) {
        CourseDevProjectRejectRequest request = new CourseDevProjectRejectRequest();
        request.setReason(reason);
        return request;
    }

    /** 매퍼가 반환할 프로젝트. 과정 개발자와 검수자는 현재 사용자가 아니다. */
    private CourseDevProjectEntity project(DevProjectStatus status) {
        return project(status, DEVELOPER_ID);
    }

    private CourseDevProjectEntity project(DevProjectStatus status, UUID courseDeveloperId) {
        CourseDevProjectEntity project = new CourseDevProjectEntity();
        project.setId(UuidV7.next());
        project.setTitle("스프링 개발");
        project.setStatus(status);
        project.setCourseDeveloperId(courseDeveloperId);
        project.setCourseDeveloperName("김개발");
        project.setReviewerId(REVIEWER_ID);
        project.setReviewerName("이검수");
        project.setCreatedAt(PAST);
        project.setUpdatedAt(PAST);
        project.setDevCourseId(UUID.randomUUID());
        project.setCourseCode("SPRING_BASIC");
        project.setCourseTitle("스프링 기초");
        project.setCourseObjective("교육 목표");
        project.setCourseDescription("설명");
        project.setCourseType(CourseType.CERTIFICATION);
        when(projectMapper.selectById(project.getId())).thenReturn(project);
        return project;
    }

    private static DevExamEntity exam(String title) {
        DevExamEntity exam = new DevExamEntity();
        exam.setId(UuidV7.next());
        exam.setTitle(title);
        return exam;
    }

    private static DevExamQuestionEntity question(DevExamEntity exam, QuestionType type, String choicesJson,
            String answer) {
        DevExamQuestionEntity question = new DevExamQuestionEntity();
        question.setId(UuidV7.next());
        question.setDevExamId(exam.getId());
        question.setType(type);
        question.setQuestion("문항");
        question.setChoicesJson(choicesJson);
        question.setAnswer(answer);
        return question;
    }

    private static DevSurveyEntity survey(String title) {
        DevSurveyEntity survey = new DevSurveyEntity();
        survey.setId(UuidV7.next());
        survey.setTitle(title);
        return survey;
    }

    private static DevSurveyQuestionEntity question(DevSurveyEntity survey, SurveyQuestionType type,
            String choicesJson) {
        DevSurveyQuestionEntity question = new DevSurveyQuestionEntity();
        question.setId(UuidV7.next());
        question.setDevSurveyId(survey.getId());
        question.setType(type);
        question.setQuestion("문항");
        question.setChoicesJson(choicesJson);
        return question;
    }

    /** 모든 권한을 가진 사용자로 로그인한다. 역할은 다룰 수 있는 범위만 정한다. */
    private static void login(String role) {
        login(Map.of(role, PERMISSIONS));
    }

    /** 그 권한만 없는 과정 개발 관리자로 로그인한다. */
    private static void loginWithout(String permission) {
        Set<String> permissions = new HashSet<>(PERMISSIONS);
        permissions.remove(permission);
        login(Map.of(Roles.COURSE_DEV_MANAGER, permissions));
    }

    private static void login(Map<String, Set<String>> permissionsByRole) {
        CurrentUser user = new CurrentUser(CURRENT_USER_ID, "tester", List.of(), new HashMap<>(permissionsByRole));
        SecurityContextHolder.getContext().setAuthentication(AuthContextLoader.authenticationOf(user));
    }
}
