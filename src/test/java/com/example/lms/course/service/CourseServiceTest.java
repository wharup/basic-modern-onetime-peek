package com.example.lms.course.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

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
import com.example.lms.common.error.ApiException;
import com.example.lms.common.error.CommonErrorCode;
import com.example.lms.common.file.ExportFile;
import com.example.lms.common.paging.PageQuery;
import com.example.lms.common.paging.PageResponse;
import com.example.lms.common.util.UuidV7;
import com.example.lms.course.repository.CourseMapper;
import com.example.lms.course.repository.dto.CourseAssignmentEntity;
import com.example.lms.course.repository.dto.CourseEntity;
import com.example.lms.course.repository.dto.CourseExamEntity;
import com.example.lms.course.repository.dto.CourseExamQuestionEntity;
import com.example.lms.course.repository.dto.CourseLessonEntity;
import com.example.lms.course.repository.dto.CourseQueryCriteria;
import com.example.lms.course.repository.dto.CourseStatus;
import com.example.lms.course.repository.dto.CourseType;
import com.example.lms.course.repository.dto.CourseSurveyEntity;
import com.example.lms.course.repository.dto.CourseSurveyQuestionEntity;
import com.example.lms.course.repository.dto.QuestionType;
import com.example.lms.course.repository.dto.SurveyQuestionType;
import com.example.lms.course.service.dto.CourseAssignmentResponse;
import com.example.lms.course.service.dto.CourseContent;
import com.example.lms.course.service.dto.CourseCountsResponse;
import com.example.lms.course.service.dto.CourseExamQuestionResponse;
import com.example.lms.course.service.dto.CourseExamResponse;
import com.example.lms.course.service.dto.CourseExportRequest;
import com.example.lms.course.service.dto.CourseLessonResponse;
import com.example.lms.course.service.dto.CoursePublishRequest;
import com.example.lms.course.service.dto.CoursePublishResponse;
import com.example.lms.course.service.dto.CourseResponse;
import com.example.lms.course.service.dto.CourseSearchRequest;
import com.example.lms.course.service.dto.CourseSort;
import com.example.lms.course.service.dto.CourseSurveyQuestionResponse;
import com.example.lms.course.service.dto.CourseSurveyResponse;
import com.example.lms.course.service.dto.CourseUpdateRequest;
import com.example.lms.security.AuthContextLoader;
import com.example.lms.security.CurrentUser;
import com.example.lms.security.Permissions;
import com.example.lms.security.Roles;

import jakarta.validation.ConstraintViolationException;

/**
 * 과정의 기능을 유스케이스별로 묶어 확인한다. 매퍼는 목으로 대체하고, Service가 매퍼에 무엇을 넘기고 응답에 무엇을 담는지를 확인한다.
 * 넘긴 조건대로 SQL이 거르고 정렬하는지는 {@code CourseMapperTest}가 확인한다. 권한 확인과 검증도 실제로 동작한다
 * ({@link ServiceTestConfig}). 과정에는 접근 범위가 없어 범위 밖의 404는 없다.
 */
@SpringJUnitConfig({ServiceTestConfig.class, CourseService.class})
class CourseServiceTest {

    private static final UUID CURRENT_USER_ID = UUID.fromString("019b0000-0000-7000-8000-000000000001");
    private static final Instant PUBLISHED_AT = Instant.parse("2026-03-01T00:00:00Z");

    private static final Set<String> PERMISSIONS = Set.of(Permissions.COURSE_READ, Permissions.COURSE_UPDATE,
            Permissions.COURSE_EXPORT, Permissions.COURSE_PUBLISH, Permissions.COURSE_DEPRECATE);

    @Autowired
    private CourseService courseService;

    @MockitoBean
    private CourseMapper courseMapper;

    @BeforeEach
    void 과정의_모든_권한이_있고_저장은_성공한다() {
        login(PERMISSIONS);
        when(courseMapper.update(any(), any())).thenReturn(1);
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void 과정_ID가_null이면_입력_오류를_반환한다() {
        //1. 과정 ID를 받는 기능에 null을 넘기면 입력 오류를 반환하는지 확인
        assertInvalid(() -> courseService.get(null), "get.courseId");
        assertInvalid(() -> courseService.update(null, updateRequest()), "update.courseId");
        assertInvalid(() -> courseService.deprecate(null), "deprecate.courseId");
    }

    @Nested
    @DisplayName("과정 목록 조회")
    class Search {

        @Test
        void 과정이_개설한_차수의_건수와_함께_조회된다() {
            //1. 매퍼가 반환할 상태가 다른 과정과 전체 건수 준비
            CourseEntity active = course(CourseStatus.ACTIVE);
            active.setClassCount(3);
            CourseEntity deprecated = course(CourseStatus.DEPRECATED);
            when(courseMapper.selectList(any())).thenReturn(List.of(active, deprecated));
            when(courseMapper.selectCount(any())).thenReturn(21L);

            //2. 목록 조회
            PageResponse<CourseResponse> response = courseService.search(new CourseSearchRequest());

            //3. 과정이 매퍼가 준 순서대로 상태, 차수의 건수와 함께 담겼는지 확인
            assertThat(response.getItems())
                    .extracting(CourseResponse::getId, CourseResponse::getStatus, CourseResponse::getClassCount)
                    .containsExactly(tuple(active.getId(), CourseStatus.ACTIVE, 3L),
                            tuple(deprecated.getId(), CourseStatus.DEPRECATED, 0L));
            assertBasicInfo(response.getItems().get(0), active);

            //4. 표준 구성은 담지 않았는지 확인
            assertThat(response.getItems().get(0).getLessons()).isNull();
            assertThat(response.getItems().get(0).getExams()).isNull();

            //5. 전체 건수와 페이지 수가 담겼는지 확인
            assertThat(response.getTotalElements()).isEqualTo(21);
            assertThat(response.getTotalPages()).isEqualTo(2);
        }

        @Test
        void 조건에_일치하는_과정이_없으면_빈_목록이다() {
            //1. 매퍼가 아무것도 반환하지 않을 때 조회
            PageResponse<CourseResponse> response = courseService.search(new CourseSearchRequest());

            //2. 오류 없이 빈 목록과 0건인지 확인
            assertThat(response.getItems()).isEmpty();
            assertThat(response.getTotalElements()).isZero();
        }

        @Test
        void 조건을_선택하지_않으면_최근에_등록한_과정부터_첫_페이지에_20건을_조회한다() {
            //1. 조건 없이 조회
            CourseQueryCriteria criteria = search(new CourseSearchRequest());

            //2. 검색 조건이 없는지 확인
            assertThat(criteria.getStatus()).isNull();
            assertThat(criteria.getCode()).isNull();
            assertThat(criteria.getKeyword()).isNull();

            //3. 기본 페이지와 정렬인지 확인
            assertThat(criteria.getPage()).isEqualTo(new PageQuery<>(0, 20, CourseSort.PUBLISHED_AT_DESC));
        }

        @Test
        void 상태와_과정_코드와_검색어로_조회한다() {
            //1. 상태, 과정 코드, 검색어를 선택한 요청 준비
            CourseSearchRequest request = new CourseSearchRequest();
            request.setStatus(CourseStatus.DEPRECATED);
            request.setCode("SPRING_BASIC");
            request.setKeyword("스프링");

            //2. 조회
            CourseQueryCriteria criteria = search(request);

            //3. 선택한 값을 모두 조건으로 넘겼는지 확인
            assertThat(criteria.getStatus()).isEqualTo(CourseStatus.DEPRECATED);
            assertThat(criteria.getCode()).isEqualTo("SPRING_BASIC");
            assertThat(criteria.getKeyword()).isEqualTo("스프링");
        }

        @Test
        void 선택한_정렬로_페이지_단위로_조회한다() {
            //1. 과정명 순으로 10건씩 나눈 두 번째 페이지 요청 준비
            CourseSearchRequest request = new CourseSearchRequest();
            request.setPage(1);
            request.setSize(10);
            request.setSort(List.of("title,asc"));

            //2. 선택한 페이지와 정렬을 조건으로 넘겼는지 확인
            assertThat(search(request).getPage()).isEqualTo(new PageQuery<>(1, 10, CourseSort.TITLE_ASC));
        }

        @Test
        void 검색어가_50자를_초과하면_오류를_반환한다() {
            //1. 51자이면 입력 오류를 반환하는지 확인
            CourseSearchRequest tooLong = new CourseSearchRequest();
            tooLong.setKeyword("가".repeat(51));
            assertInvalid(() -> courseService.search(tooLong), "search.request.keyword");

            //2. 50자는 조회되는지 확인
            CourseSearchRequest max = new CourseSearchRequest();
            max.setKeyword("가".repeat(50));
            assertThat(search(max).getKeyword()).hasSize(50);
        }

        @Test
        void 페이지가_허용_범위_밖이면_오류를_반환한다() {
            //1. 페이지 번호가 음수이거나 건수가 1~100을 벗어나면 입력 오류를 반환하는지 확인
            CourseSearchRequest negativePage = new CourseSearchRequest();
            negativePage.setPage(-1);
            assertInvalid(() -> courseService.search(negativePage), "search.request.page");
            for (int size : new int[] { 0, 101 }) {
                CourseSearchRequest request = new CourseSearchRequest();
                request.setSize(size);
                assertInvalid(() -> courseService.search(request), "search.request.size");
            }

            //2. 100건은 조회되는지 확인
            CourseSearchRequest max = new CourseSearchRequest();
            max.setSize(100);
            assertThat(search(max).getPage().getSize()).isEqualTo(100);
        }

        @Test
        void 허용하지_않는_정렬이면_오류를_반환한다() {
            //1. 생성 일시순을 선택하면 입력 오류를 반환하는지 확인
            CourseSearchRequest request = new CourseSearchRequest();
            request.setSort(List.of("createdAt,desc"));
            assertInvalid(() -> courseService.search(request), "search.request.sort");
        }

        @Test
        void 조회_권한이_없으면_403이다() {
            //1. 조회 권한이 없는 사용자로 로그인
            loginWithout(Permissions.COURSE_READ);

            //2. 목록을 조회하면 403인지 확인
            assertForbidden(() -> courseService.search(new CourseSearchRequest()), Permissions.COURSE_READ);
        }

        /** 목록을 조회하고 매퍼에 넘어간 조회 조건을 반환한다. 건수도 같은 조건으로 세는지 함께 확인한다. */
        private CourseQueryCriteria search(CourseSearchRequest request) {
            courseService.search(request);

            CourseQueryCriteria criteria = selectedCriteria();
            verify(courseMapper).selectCount(criteria);
            return criteria;
        }
    }

    @Nested
    @DisplayName("과정 상세 조회")
    class Get {

        @Test
        void 과정의_기본_정보가_개설한_차수의_건수와_함께_조회된다() {
            //1. 차수를 2개 개설한 과정 준비
            CourseEntity course = course(CourseStatus.ACTIVE);
            course.setClassCount(2);

            //2. 조회
            CourseResponse response = courseService.get(course.getId());

            //3. 기본 정보와 차수의 건수가 담겼는지 확인
            assertBasicInfo(response, course);
            assertThat(response.getClassCount()).isEqualTo(2);
        }

        @Test
        void 표준_차시와_과제가_조회된다() {
            //1. 차시와 과제가 있는 과정 준비
            UUID courseId = course(CourseStatus.ACTIVE).getId();
            CourseLessonEntity lesson = new CourseLessonEntity();
            lesson.setId(UuidV7.next());
            lesson.setTitle("1강");
            lesson.setSortOrder(3);
            lesson.setDurationSec(600);
            lesson.setContentUrl("https://cdn.example.com/1.mp4");
            when(courseMapper.selectLessonsByCourseId(courseId)).thenReturn(List.of(lesson));
            CourseAssignmentEntity assignment = new CourseAssignmentEntity();
            assignment.setId(UuidV7.next());
            assignment.setTitle("과제 1");
            assignment.setDescription("과제 설명");
            assignment.setMaxScore(50);
            assignment.setRequired(true);
            assignment.setSortOrder(2);
            when(courseMapper.selectAssignmentsByCourseId(courseId)).thenReturn(List.of(assignment));

            //2. 조회
            CourseResponse response = courseService.get(courseId);

            //3. 차시의 모든 값이 담겼는지 확인
            assertThat(response.getLessons())
                    .extracting(CourseLessonResponse::getId, CourseLessonResponse::getTitle,
                            CourseLessonResponse::getSortOrder, CourseLessonResponse::getDurationSec,
                            CourseLessonResponse::getContentUrl)
                    .containsExactly(tuple(lesson.getId(), "1강", 3, 600, "https://cdn.example.com/1.mp4"));

            //4. 과제의 모든 값이 담겼는지 확인
            assertThat(response.getAssignments())
                    .extracting(CourseAssignmentResponse::getId, CourseAssignmentResponse::getTitle,
                            CourseAssignmentResponse::getDescription, CourseAssignmentResponse::getMaxScore,
                            CourseAssignmentResponse::isRequired, CourseAssignmentResponse::getSortOrder)
                    .containsExactly(tuple(assignment.getId(), "과제 1", "과제 설명", 50, true, 2));
        }

        @Test
        void 시험마다_그_시험의_문항이_정답과_함께_조회된다() {
            //1. 시험이 두 개이고 문항이 시험마다 다른 과정 준비
            UUID courseId = course(CourseStatus.ACTIVE).getId();
            CourseExamEntity midterm = exam("중간 시험");
            midterm.setTimeLimitMin(30);
            midterm.setPassScore(60);
            midterm.setMaxAttempts(2);
            midterm.setRequired(true);
            midterm.setSortOrder(4);
            CourseExamEntity finalExam = exam("기말 시험");
            when(courseMapper.selectExamsByCourseId(courseId)).thenReturn(List.of(midterm, finalExam));
            CourseExamQuestionEntity multiple = question(midterm, QuestionType.MULTIPLE, "[\"가\",\"나\"]", "2");
            multiple.setPoints(10);
            multiple.setSortOrder(5);
            CourseExamQuestionEntity shortAnswer = question(midterm, QuestionType.SHORT, null, "자바");
            CourseExamQuestionEntity essay = question(finalExam, QuestionType.ESSAY, null, null);
            when(courseMapper.selectExamQuestionsByCourseId(courseId))
                    .thenReturn(List.of(multiple, essay, shortAnswer));

            //2. 조회
            List<CourseExamResponse> exams = courseService.get(courseId).getExams();

            //3. 시험의 모든 값이 담겼는지 확인
            assertThat(exams).extracting(CourseExamResponse::getId).containsExactly(midterm.getId(), finalExam.getId());
            CourseExamResponse first = exams.get(0);
            assertThat(first.getTitle()).isEqualTo("중간 시험");
            assertThat(first.getTimeLimitMin()).isEqualTo(30);
            assertThat(first.getPassScore()).isEqualTo(60);
            assertThat(first.getMaxAttempts()).isEqualTo(2);
            assertThat(first.isRequired()).isTrue();
            assertThat(first.getSortOrder()).isEqualTo(4);

            //4. 문항이 자기 시험에만 선택지, 정답과 함께 담겼는지 확인
            // 선택지가 없는 유형의 선택지는 null이다
            assertThat(first.getQuestions())
                    .extracting(CourseExamQuestionResponse::getId, CourseExamQuestionResponse::getType,
                            CourseExamQuestionResponse::getChoices, CourseExamQuestionResponse::getAnswer)
                    .containsExactly(tuple(multiple.getId(), QuestionType.MULTIPLE, List.of("가", "나"), "2"),
                            tuple(shortAnswer.getId(), QuestionType.SHORT, null, "자바"));
            assertThat(first.getQuestions().get(0).getQuestion()).isEqualTo("문항");
            assertThat(first.getQuestions().get(0).getPoints()).isEqualTo(10);
            assertThat(first.getQuestions().get(0).getSortOrder()).isEqualTo(5);
            assertThat(exams.get(1).getQuestions())
                    .extracting(CourseExamQuestionResponse::getId, CourseExamQuestionResponse::getAnswer)
                    .containsExactly(tuple(essay.getId(), null));
        }

        @Test
        void 설문마다_그_설문의_문항이_조회된다() {
            //1. 설문이 두 개이고 문항이 설문마다 다른 과정 준비
            UUID courseId = course(CourseStatus.ACTIVE).getId();
            CourseSurveyEntity satisfaction = survey("만족도");
            satisfaction.setRequired(true);
            satisfaction.setSortOrder(2);
            CourseSurveyEntity opinion = survey("의견");
            opinion.setSortOrder(1);
            when(courseMapper.selectSurveysByCourseId(courseId)).thenReturn(List.of(satisfaction, opinion));
            CourseSurveyQuestionEntity choice = question(satisfaction, SurveyQuestionType.CHOICE, "[\"예\",\"아니오\"]");
            choice.setSortOrder(3);
            CourseSurveyQuestionEntity rating = question(satisfaction, SurveyQuestionType.RATING, null);
            CourseSurveyQuestionEntity text = question(opinion, SurveyQuestionType.TEXT, null);
            when(courseMapper.selectSurveyQuestionsByCourseId(courseId)).thenReturn(List.of(text, choice, rating));

            //2. 조회
            List<CourseSurveyResponse> surveys = courseService.get(courseId).getSurveys();

            //3. 설문의 모든 값이 담겼는지 확인
            assertThat(surveys)
                    .extracting(CourseSurveyResponse::getId, CourseSurveyResponse::getTitle,
                            CourseSurveyResponse::isRequired, CourseSurveyResponse::getSortOrder)
                    .containsExactly(tuple(satisfaction.getId(), "만족도", true, 2),
                            tuple(opinion.getId(), "의견", false, 1));

            //4. 문항이 자기 설문에만 담겼는지 확인
            // 선택지가 없는 유형의 선택지는 null이다
            assertThat(surveys.get(0).getQuestions())
                    .extracting(CourseSurveyQuestionResponse::getId, CourseSurveyQuestionResponse::getType,
                            CourseSurveyQuestionResponse::getQuestion, CourseSurveyQuestionResponse::getChoices)
                    .containsExactly(tuple(choice.getId(), SurveyQuestionType.CHOICE, "문항", List.of("예", "아니오")),
                            tuple(rating.getId(), SurveyQuestionType.RATING, "문항", null));
            assertThat(surveys.get(0).getQuestions().get(0).getSortOrder()).isEqualTo(3);
            assertThat(surveys.get(1).getQuestions()).extracting(CourseSurveyQuestionResponse::getId)
                    .containsExactly(text.getId());
        }

        @Test
        void 항목이_없는_종류와_문항이_없는_시험은_빈_배열이다() {
            //1. 문항이 없는 시험과 설문만 있는 과정 준비
            UUID courseId = course(CourseStatus.ACTIVE).getId();
            when(courseMapper.selectExamsByCourseId(courseId)).thenReturn(List.of(exam("시험")));
            when(courseMapper.selectSurveysByCourseId(courseId)).thenReturn(List.of(survey("설문")));

            //2. 조회
            CourseResponse response = courseService.get(courseId);

            //3. null이 아니라 빈 배열인지 확인
            assertThat(response.getLessons()).isNotNull().isEmpty();
            assertThat(response.getAssignments()).isNotNull().isEmpty();
            assertThat(response.getExams().get(0).getQuestions()).isNotNull().isEmpty();
            assertThat(response.getSurveys().get(0).getQuestions()).isNotNull().isEmpty();
        }

        @Test
        void 사용_중단된_과정도_조회된다() {
            //1. 사용 중단된 과정 준비
            UUID courseId = course(CourseStatus.DEPRECATED).getId();

            //2. 조회되는지 확인
            assertThat(courseService.get(courseId).getStatus()).isEqualTo(CourseStatus.DEPRECATED);
        }

        @Test
        void 없는_과정은_404이다() {
            //1. 없는 과정을 조회하면 404인지 확인
            UUID courseId = UUID.randomUUID();
            assertNotFound(() -> courseService.get(courseId), courseId);
        }

        @Test
        void 조회_권한이_없으면_403이다() {
            //1. 조회 권한이 없는 사용자로 로그인
            loginWithout(Permissions.COURSE_READ);

            //2. 조회하면 403인지 확인
            assertForbidden(() -> courseService.get(UUID.randomUUID()), Permissions.COURSE_READ);
        }
    }

    @Nested
    @DisplayName("과정 등록")
    class Publish {

        // ---------- 과정을 등록한다 ----------

        @Test
        void 신규_프로젝트를_등록하면_버전_1의_사용_중인_과정이_생성된다() {
            //1. 신규 프로젝트의 등록 요청 준비
            CoursePublishRequest request = publishRequest();

            //2. 등록
            Instant before = Instant.now();
            CoursePublishResponse response = courseService.publish(request);

            //3. 새 ID를 가진 버전 1의 ACTIVE 과정으로 저장했는지 확인
            CourseEntity saved = savedCourse();
            assertThat(saved.getId()).isNotNull();
            assertThat(saved.getVersionNo()).isEqualTo(1);
            assertThat(saved.getStatus()).isEqualTo(CourseStatus.ACTIVE);

            //4. 프로젝트의 내용과 등록자, 서로 같은 등록 일시, 생성 일시, 수정 일시를 저장했는지 확인
            assertThat(saved.getSourceProjectId()).isEqualTo(request.getCourseDevProjectId());
            assertThat(saved.getCode()).isEqualTo("SPRING_BASIC");
            assertThat(saved.getTitle()).isEqualTo("스프링 기초");
            assertThat(saved.getObjective()).isEqualTo("교육 목표");
            assertThat(saved.getDescription()).isEqualTo("설명");
            assertThat(saved.getCreatedBy()).isEqualTo(CURRENT_USER_ID);
            assertThat(saved.getPublishedAt()).isBetween(before, Instant.now());
            assertThat(saved.getCreatedAt()).isEqualTo(saved.getPublishedAt());
            assertThat(saved.getUpdatedAt()).isEqualTo(saved.getPublishedAt());

            //5. 등록한 과정이 응답에 담겼는지 확인
            assertThat(response.getId()).isEqualTo(saved.getId());
            assertThat(response.getCode()).isEqualTo("SPRING_BASIC");
            assertThat(response.getVersionNo()).isEqualTo(1);
            assertThat(response.getTitle()).isEqualTo("스프링 기초");
            assertThat(response.getStatus()).isEqualTo(CourseStatus.ACTIVE);
            assertThat(response.getPublishedAt()).isEqualTo(saved.getPublishedAt());
        }

        @Test
        void 차시와_과제를_복제한다() {
            //1. 차시와 과제가 있는 등록 내용 준비
            CoursePublishRequest request = publishRequest();
            CourseContent.Lesson lesson = new CourseContent.Lesson();
            lesson.setTitle("1강");
            lesson.setSortOrder(3);
            lesson.setDurationSec(600);
            lesson.setContentUrl("https://cdn.example.com/1.mp4");
            request.getContent().setLessons(List.of(lesson));
            CourseContent.Assignment assignment = new CourseContent.Assignment();
            assignment.setTitle("과제 1");
            assignment.setDescription("과제 설명");
            assignment.setMaxScore(50);
            assignment.setRequired(true);
            assignment.setSortOrder(2);
            request.getContent().setAssignments(List.of(assignment));

            //2. 등록
            UUID courseId = courseService.publish(request).getId();

            //3. 차시의 모든 값을 새 과정의 차시로 저장했는지 확인
            ArgumentCaptor<CourseLessonEntity> savedLesson = ArgumentCaptor.forClass(CourseLessonEntity.class);
            verify(courseMapper).insertLesson(savedLesson.capture());
            assertThat(savedLesson.getValue()).usingRecursiveComparison().ignoringFields("id", "courseId")
                    .isEqualTo(lesson);
            assertThat(savedLesson.getValue().getId()).isNotNull();
            assertThat(savedLesson.getValue().getCourseId()).isEqualTo(courseId);

            //4. 과제의 모든 값을 새 과정의 과제로 저장했는지 확인
            ArgumentCaptor<CourseAssignmentEntity> savedAssignment = ArgumentCaptor.forClass(CourseAssignmentEntity.class);
            verify(courseMapper).insertAssignment(savedAssignment.capture());
            assertThat(savedAssignment.getValue()).usingRecursiveComparison().ignoringFields("id", "courseId")
                    .isEqualTo(assignment);
            assertThat(savedAssignment.getValue().getId()).isNotNull();
            assertThat(savedAssignment.getValue().getCourseId()).isEqualTo(courseId);
        }

        @Test
        void 시험과_문항을_복제한다() {
            //1. 문항이 하나씩 있는 시험 두 개 준비
            CoursePublishRequest request = publishRequest();
            CourseContent.Exam midterm = contentExam(contentQuestion(QuestionType.MULTIPLE, List.of("가", "나"), "2"));
            CourseContent.Exam finalExam = contentExam(contentQuestion(QuestionType.SHORT, null, "자바"));
            finalExam.setTitle("기말 시험");
            request.getContent().setExams(List.of(midterm, finalExam));

            //2. 등록
            UUID courseId = courseService.publish(request).getId();

            //3. 시험의 모든 값을 새 과정의 시험으로 저장했는지 확인
            ArgumentCaptor<CourseExamEntity> exams = ArgumentCaptor.forClass(CourseExamEntity.class);
            verify(courseMapper, times(2)).insertExam(exams.capture());
            assertThat(exams.getAllValues()).extracting(CourseExamEntity::getTitle).containsExactly("시험", "기말 시험");
            assertThat(exams.getAllValues()).extracting(CourseExamEntity::getId).doesNotContainNull()
                    .doesNotHaveDuplicates();
            assertThat(exams.getAllValues()).extracting(CourseExamEntity::getCourseId).containsOnly(courseId);
            CourseExamEntity first = exams.getAllValues().get(0);
            assertThat(first).usingRecursiveComparison().ignoringFields("id", "courseId", "questions")
                    .isEqualTo(midterm);

            //4. 문항을 새로 생성한 시험의 문항으로 저장했는지 확인
            // 선택지가 없는 유형은 null로 저장한다
            ArgumentCaptor<CourseExamQuestionEntity> questions = ArgumentCaptor.forClass(CourseExamQuestionEntity.class);
            verify(courseMapper, times(2)).insertExamQuestion(questions.capture());
            assertThat(questions.getAllValues())
                    .extracting(CourseExamQuestionEntity::getCourseExamId, CourseExamQuestionEntity::getType,
                            CourseExamQuestionEntity::getChoicesJson, CourseExamQuestionEntity::getAnswer)
                    .containsExactly(tuple(first.getId(), QuestionType.MULTIPLE, "[\"가\",\"나\"]", "2"),
                            tuple(exams.getAllValues().get(1).getId(), QuestionType.SHORT, null, "자바"));
            assertThat(questions.getAllValues()).extracting(CourseExamQuestionEntity::getId).doesNotContainNull()
                    .doesNotHaveDuplicates();
            assertThat(questions.getAllValues().get(0).getQuestion()).isEqualTo("문항");
            assertThat(questions.getAllValues().get(0).getPoints()).isEqualTo(10);
            assertThat(questions.getAllValues().get(0).getSortOrder()).isEqualTo(7);
        }

        @Test
        void 설문과_문항을_복제한다() {
            //1. 선택형과 평점 문항이 있는 설문 준비
            CoursePublishRequest request = publishRequest();
            CourseContent.Survey survey = contentSurvey(
                    contentQuestion(SurveyQuestionType.CHOICE, List.of("예", "아니오")),
                    contentQuestion(SurveyQuestionType.RATING, null));
            request.getContent().setSurveys(List.of(survey));

            //2. 등록
            UUID courseId = courseService.publish(request).getId();

            //3. 설문의 모든 값을 새 과정의 설문으로 저장했는지 확인
            ArgumentCaptor<CourseSurveyEntity> savedSurvey = ArgumentCaptor.forClass(CourseSurveyEntity.class);
            verify(courseMapper).insertSurvey(savedSurvey.capture());
            CourseSurveyEntity saved = savedSurvey.getValue();
            assertThat(saved).usingRecursiveComparison().ignoringFields("id", "courseId", "questions")
                    .isEqualTo(survey);
            assertThat(saved.getId()).isNotNull();
            assertThat(saved.getCourseId()).isEqualTo(courseId);

            //4. 문항을 새로 생성한 설문의 문항으로 저장했는지 확인
            // 선택지가 없는 유형은 null로 저장한다
            ArgumentCaptor<CourseSurveyQuestionEntity> questions = ArgumentCaptor.forClass(CourseSurveyQuestionEntity.class);
            verify(courseMapper, times(2)).insertSurveyQuestion(questions.capture());
            assertThat(questions.getAllValues())
                    .extracting(CourseSurveyQuestionEntity::getCourseSurveyId, CourseSurveyQuestionEntity::getType,
                            CourseSurveyQuestionEntity::getQuestion, CourseSurveyQuestionEntity::getChoicesJson,
                            CourseSurveyQuestionEntity::getSortOrder)
                    .containsExactly(tuple(saved.getId(), SurveyQuestionType.CHOICE, "문항", "[\"예\",\"아니오\"]", 7),
                            tuple(saved.getId(), SurveyQuestionType.RATING, "문항", null, 7));
            assertThat(questions.getAllValues()).extracting(CourseSurveyQuestionEntity::getId).doesNotContainNull()
                    .doesNotHaveDuplicates();
        }

        @Test
        void 종류별_복제_건수를_반환한다() {
            //1. 종류마다 건수가 다른 등록 내용 준비
            // 차시 3, 과제 1, 시험 2, 시험 문항 3, 설문 1, 설문 문항 2
            CoursePublishRequest request = publishRequest();
            request.getContent().setLessons(Collections.nCopies(3, new CourseContent.Lesson()));
            request.getContent().setAssignments(List.of(new CourseContent.Assignment()));
            CourseContent.ExamQuestion question = contentQuestion(QuestionType.ESSAY, null, null);
            request.getContent().setExams(List.of(contentExam(question, question), contentExam(question)));
            CourseContent.SurveyQuestion surveyQuestion = contentQuestion(SurveyQuestionType.TEXT, null);
            request.getContent().setSurveys(List.of(contentSurvey(surveyQuestion, surveyQuestion)));

            //2. 등록
            CourseCountsResponse counts = courseService.publish(request).getCounts();

            //3. 종류별 건수가 담겼는지 확인
            assertThat(counts.getLessons()).isEqualTo(3);
            assertThat(counts.getAssignments()).isEqualTo(1);
            assertThat(counts.getExams()).isEqualTo(2);
            assertThat(counts.getExamQuestions()).isEqualTo(3);
            assertThat(counts.getSurveys()).isEqualTo(1);
            assertThat(counts.getSurveyQuestions()).isEqualTo(2);
        }

        @Test
        void 개발과정의_종류가_신규_과정과_개정한_과정에_저장된다() {
            //1. 자격 과정의 내용으로 신규 과정을, 법정 의무 교육의 내용으로 개정한 과정을 등록
            CoursePublishRequest created = publishRequest();
            created.getContent().setCourseType(CourseType.CERTIFICATION);
            courseService.publish(created);
            CoursePublishRequest revised = revisionRequest(course(CourseStatus.ACTIVE));
            revised.getContent().setCourseType(CourseType.MANDATORY);
            courseService.publish(revised);

            //2. 과정마다 등록할 내용의 종류로 저장했는지 확인
            ArgumentCaptor<CourseEntity> courses = ArgumentCaptor.forClass(CourseEntity.class);
            verify(courseMapper, times(2)).insert(courses.capture());
            assertThat(courses.getAllValues()).extracting(CourseEntity::getCourseType)
                    .containsExactly(CourseType.CERTIFICATION, CourseType.MANDATORY);
        }

        @Test
        void 항목이_없는_종류는_0건으로_등록한다() {
            //1. 표준 구성이 없는 내용으로 등록
            CourseCountsResponse counts = courseService.publish(publishRequest()).getCounts();

            //2. 모두 0건인지 확인
            assertThat(counts).isEqualTo(new CourseCountsResponse());
        }

        @Test
        void 기본_최소_진도율이_누락된_경우_80으로_저장한다() {
            //1. 기본 최소 진도율 없이 등록
            courseService.publish(publishRequest());

            //2. 80으로 저장했는지 확인
            assertThat(savedCourse().getDefaultMinProgressRate()).isEqualByComparingTo("80");
        }

        @Test
        void 지정한_기본_최소_진도율로_저장한다() {
            //1. 0과 100을 지정하여 등록
            for (String rate : List.of("0", "100")) {
                courseService.publish(publishRequest(rate));
            }

            //2. 지정한 값으로 저장했는지 확인
            ArgumentCaptor<CourseEntity> courses = ArgumentCaptor.forClass(CourseEntity.class);
            verify(courseMapper, times(2)).insert(courses.capture());
            assertThat(courses.getAllValues()).extracting(CourseEntity::getDefaultMinProgressRate)
                    .containsExactly(new BigDecimal("0"), new BigDecimal("100"));
        }

        // ---------- 개정한다 ----------

        @Test
        void 개정_프로젝트를_등록하면_가장_큰_버전의_다음_버전으로_생성된다() {
            //1. 같은 코드의 가장 큰 버전이 2인 개정 대상 과정 준비
            CoursePublishRequest request = revisionRequest(course(CourseStatus.ACTIVE));
            when(courseMapper.selectMaxVersionNoByCode("SPRING_BASIC")).thenReturn(2);

            //2. 등록
            CoursePublishResponse response = courseService.publish(request);

            //3. 버전 3으로 저장했는지 확인
            assertThat(savedCourse().getVersionNo()).isEqualTo(3);
            assertThat(savedCourse().getCode()).isEqualTo("SPRING_BASIC");
            assertThat(response.getVersionNo()).isEqualTo(3);
        }

        @Test
        void 요청하면_같은_코드의_사용_중인_이전_버전을_모두_사용_중단한다() {
            //1. 사용 중인 이전 버전 두 개 준비
            CourseEntity version1 = course(CourseStatus.ACTIVE);
            CourseEntity version2 = course(CourseStatus.ACTIVE);
            when(courseMapper.selectListByCodeAndStatus("SPRING_BASIC", CourseStatus.ACTIVE))
                    .thenReturn(List.of(version1, version2));

            //2. 이전 버전의 사용 중단을 요청하며 등록
            CoursePublishResponse response = courseService.publish(deprecatePrevious(revisionRequest(version2)));

            //3. 이전 버전을 모두 사용 중단한 뒤 새 과정을 저장했는지 확인
            // 순서가 뒤바뀌면 새 과정도 사용 중단된다
            assertThat(List.of(version1, version2)).extracting(CourseEntity::getStatus)
                    .containsOnly(CourseStatus.DEPRECATED);
            InOrder order = inOrder(courseMapper);
            order.verify(courseMapper).update(version1, CourseStatus.ACTIVE);
            order.verify(courseMapper).update(version2, CourseStatus.ACTIVE);
            order.verify(courseMapper).insert(any());

            //4. 새 과정은 사용 중인지 확인
            assertThat(response.getStatus()).isEqualTo(CourseStatus.ACTIVE);
        }

        @Test
        void 요청하지_않으면_이전_버전을_그대로_둔다() {
            //1. 사용 중인 이전 버전 준비
            CourseEntity previous = course(CourseStatus.ACTIVE);
            when(courseMapper.selectListByCodeAndStatus("SPRING_BASIC", CourseStatus.ACTIVE))
                    .thenReturn(List.of(previous));

            //2. 이전 버전의 사용 중단을 요청하지 않고 등록
            courseService.publish(revisionRequest(previous));

            //3. 이전 버전을 변경하지 않았는지 확인
            assertThat(previous.getStatus()).isEqualTo(CourseStatus.ACTIVE);
            verify(courseMapper, never()).update(any(), any());
        }

        @Test
        void 다른_요청이_이전_버전을_먼저_사용_중단했어도_등록한다() {
            //1. 이전 버전을 준비하고, 저장하면 0행이 되게 설정
            CourseEntity previous = course(CourseStatus.ACTIVE);
            when(courseMapper.selectListByCodeAndStatus("SPRING_BASIC", CourseStatus.ACTIVE))
                    .thenReturn(List.of(previous));
            when(courseMapper.update(any(), any())).thenReturn(0);

            //2. 오류 없이 등록되는지 확인
            courseService.publish(deprecatePrevious(revisionRequest(previous)));
            verify(courseMapper).insert(any());
        }

        // ---------- 등록할 수 없는 요청에는 오류를 반환한다 ----------

        @Test
        void 이미_과정을_등록한_프로젝트는_다시_등록할_수_없다() {
            //1. 이미 과정을 등록한 프로젝트 준비
            CoursePublishRequest request = publishRequest();
            when(courseMapper.existsBySourceProjectId(request.getCourseDevProjectId())).thenReturn(true);

            //2. 다시 등록하면 400이고 프로젝트 ID가 details에 있는지 확인
            assertInvalidState(() -> courseService.publish(deprecatePrevious(request)), "courseDevProjectId",
                    request.getCourseDevProjectId());

            //3. 아무것도 저장하지 않았는지 확인
            verify(courseMapper, never()).insert(any());
            verify(courseMapper, never()).update(any(), any());
        }

        @Test
        void 개정_대상_과정이_사용_중단되었으면_등록할_수_없다() {
            //1. 사용 중단된 개정 대상 과정 준비
            CourseEntity target = course(CourseStatus.DEPRECATED);

            //2. 등록하면 400인지 확인
            assertInvalidState(() -> courseService.publish(deprecatePrevious(revisionRequest(target))), "courseId",
                    target.getId());

            //3. 새 과정도 이전 버전도 저장하지 않았는지 확인
            verify(courseMapper, never()).insert(any());
            verify(courseMapper, never()).update(any(), any());
        }

        @Test
        void 개정_대상_과정이_없으면_404이다() {
            //1. 없는 과정을 개정 대상으로 지정
            CoursePublishRequest request = publishRequest();
            request.setTargetCourseId(UUID.randomUUID());

            //2. 등록하면 404인지 확인
            assertNotFound(() -> courseService.publish(request), request.getTargetCourseId());
        }

        @Test
        void 기본_최소_진도율이_0에서_100을_벗어나면_등록할_수_없다() {
            //1. -1과 101이면 입력 오류를 반환하는지 확인
            for (String rate : List.of("-1", "101")) {
                assertInvalid(() -> courseService.publish(publishRequest(rate)),
                        "publish.request.defaultMinProgressRate");
            }

            //2. 저장하지 않았는지 확인
            verify(courseMapper, never()).insert(any());
        }

        @Test
        void 등록할_내용에_필수_항목이_누락된_경우_등록할_수_없다() {
            //1. 프로젝트와 등록할 내용이 없으면 입력 오류를 반환하는지 확인
            assertInvalid(() -> courseService.publish(new CoursePublishRequest()),
                    "publish.request.courseDevProjectId", "publish.request.content");

            //2. 등록할 내용에 과정 코드와 과정명, 과정 종류가 없으면 입력 오류를 반환하는지 확인
            CoursePublishRequest request = publishRequest();
            request.setContent(new CourseContent());
            assertInvalid(() -> courseService.publish(request), "publish.request.content.code",
                    "publish.request.content.title", "publish.request.content.courseType");

            //3. 저장하지 않았는지 확인
            verify(courseMapper, never()).insert(any());
        }

        @Test
        void 등록_권한이_없으면_403이다() {
            //1. 등록 권한이 없는 사용자로 로그인
            loginWithout(Permissions.COURSE_PUBLISH);

            //2. 등록하면 403인지 확인
            assertForbidden(() -> courseService.publish(publishRequest()), Permissions.COURSE_PUBLISH);
        }

        /** 신규 과정의 등록 요청. 표준 구성은 없다. */
        private CoursePublishRequest publishRequest() {
            CourseContent content = new CourseContent();
            content.setCode("SPRING_BASIC");
            content.setTitle("스프링 기초");
            content.setObjective("교육 목표");
            content.setDescription("설명");
            content.setCourseType(CourseType.GENERAL);
            CoursePublishRequest request = new CoursePublishRequest();
            request.setCourseDevProjectId(UUID.randomUUID());
            request.setContent(content);
            return request;
        }

        private CoursePublishRequest publishRequest(String defaultMinProgressRate) {
            CoursePublishRequest request = publishRequest();
            request.setDefaultMinProgressRate(new BigDecimal(defaultMinProgressRate));
            return request;
        }

        /** 그 과정을 개정하는 등록 요청 */
        private CoursePublishRequest revisionRequest(CourseEntity target) {
            CoursePublishRequest request = publishRequest();
            request.setTargetCourseId(target.getId());
            return request;
        }

        /** 이전 버전의 사용 중단을 함께 요청한다. */
        private CoursePublishRequest deprecatePrevious(CoursePublishRequest request) {
            request.setDeprecatePrevious(true);
            return request;
        }

        private CourseContent.Exam contentExam(CourseContent.ExamQuestion... questions) {
            CourseContent.Exam exam = new CourseContent.Exam();
            exam.setTitle("시험");
            exam.setTimeLimitMin(30);
            exam.setPassScore(60);
            exam.setMaxAttempts(2);
            exam.setRequired(true);
            exam.setSortOrder(4);
            exam.setQuestions(List.of(questions));
            return exam;
        }

        private CourseContent.ExamQuestion contentQuestion(QuestionType type, List<String> choices, String answer) {
            CourseContent.ExamQuestion question = new CourseContent.ExamQuestion();
            question.setType(type);
            question.setQuestion("문항");
            question.setChoices(choices);
            question.setAnswer(answer);
            question.setPoints(10);
            question.setSortOrder(7);
            return question;
        }

        private CourseContent.Survey contentSurvey(CourseContent.SurveyQuestion... questions) {
            CourseContent.Survey survey = new CourseContent.Survey();
            survey.setTitle("설문");
            survey.setRequired(true);
            survey.setSortOrder(3);
            survey.setQuestions(List.of(questions));
            return survey;
        }

        private CourseContent.SurveyQuestion contentQuestion(SurveyQuestionType type, List<String> choices) {
            CourseContent.SurveyQuestion question = new CourseContent.SurveyQuestion();
            question.setType(type);
            question.setQuestion("문항");
            question.setChoices(choices);
            question.setSortOrder(7);
            return question;
        }

        /** 매퍼에 저장한 과정 */
        private CourseEntity savedCourse() {
            ArgumentCaptor<CourseEntity> course = ArgumentCaptor.forClass(CourseEntity.class);
            verify(courseMapper).insert(course.capture());
            return course.getValue();
        }
    }

    @Nested
    @DisplayName("과정 수정")
    class Update {

        @Test
        void 과정명과_교육_목표와_설명과_기본_최소_진도율을_수정한다() {
            //1. 차수를 2개 개설한 과정과 수정 전의 값 준비
            CourseEntity course = course(CourseStatus.ACTIVE);
            course.setClassCount(2);
            UUID sourceProjectId = course.getSourceProjectId();

            //2. 수정
            Instant before = Instant.now();
            CourseUpdateRequest request = updateRequest();
            request.setTitle("  바꾼 과정명 ");
            CourseResponse response = courseService.update(course.getId(), request);

            //3. 입력한 값과 수정 일시를 저장했는지 확인
            // 과정명의 앞뒤 공백은 제거한다
            assertThat(course.getTitle()).isEqualTo("바꾼 과정명");
            assertThat(course.getObjective()).isEqualTo("바꾼 교육 목표");
            assertThat(course.getDescription()).isEqualTo("바꾼 설명");
            assertThat(course.getDefaultMinProgressRate()).isEqualByComparingTo("70");
            assertThat(course.getUpdatedAt()).isAfterOrEqualTo(before);
            verify(courseMapper).update(course, CourseStatus.ACTIVE);

            //4. 나머지는 그대로인지 확인
            assertThat(course.getCode()).isEqualTo("SPRING_BASIC");
            assertThat(course.getVersionNo()).isEqualTo(2);
            assertThat(course.getStatus()).isEqualTo(CourseStatus.ACTIVE);
            assertThat(course.getSourceProjectId()).isEqualTo(sourceProjectId);
            assertThat(course.getPublishedAt()).isEqualTo(PUBLISHED_AT);

            //5. 수정된 과정이 차수의 건수와 함께 응답에 담겼는지 확인
            assertBasicInfo(response, course);
            assertThat(response.getClassCount()).isEqualTo(2);
        }

        @Test
        void 교육_목표와_설명이_누락된_경우_null로_저장한다() {
            //1. 교육 목표와 설명이 있는 과정 준비
            CourseEntity course = course(CourseStatus.ACTIVE);

            //2. 두 항목이 없는 요청으로 수정
            CourseUpdateRequest request = updateRequest();
            request.setObjective(null);
            request.setDescription(null);
            courseService.update(course.getId(), request);

            //3. null로 저장했는지 확인
            assertThat(course.getObjective()).isNull();
            assertThat(course.getDescription()).isNull();
        }

        @Test
        void 사용_중단된_과정은_수정할_수_없다() {
            //1. 사용 중단된 과정 준비
            UUID courseId = course(CourseStatus.DEPRECATED).getId();

            //2. 수정하면 400인지 확인
            assertInvalidState(() -> courseService.update(courseId, updateRequest()), "courseId", courseId);

            //3. 저장하지 않았는지 확인
            verify(courseMapper, never()).update(any(), any());
        }

        @Test
        void 조회한_뒤_상태가_변경되어_저장되지_않으면_400이다() {
            //1. 사용 중인 과정을 준비하고, 저장하면 0행이 되게 설정
            UUID courseId = course(CourseStatus.ACTIVE).getId();
            when(courseMapper.update(any(), any())).thenReturn(0);

            //2. 수정하면 400인지 확인
            assertInvalidState(() -> courseService.update(courseId, updateRequest()), "courseId", courseId);
        }

        @Test
        void 필수_항목이_누락된_경우_수정할_수_없다() {
            //1. 아무것도 입력하지 않으면 필수 항목이 모두 입력 오류를 반환하는지 확인
            UUID courseId = course(CourseStatus.ACTIVE).getId();
            assertInvalid(() -> courseService.update(courseId, new CourseUpdateRequest()), "update.request.title",
                    "update.request.defaultMinProgressRate");

            //2. 과정명이 공백뿐이어도 입력 오류를 반환하는지 확인
            CourseUpdateRequest blank = updateRequest();
            blank.setTitle(" ");
            assertInvalid(() -> courseService.update(courseId, blank), "update.request.title");

            //3. 저장하지 않았는지 확인
            verify(courseMapper, never()).update(any(), any());
        }

        @Test
        void 과정명이나_교육_목표나_설명이_길이_제한을_초과하면_수정할_수_없다() {
            //1. 과정명 201자, 교육 목표 5001자, 설명 10001자이면 입력 오류를 반환하는지 확인
            UUID courseId = course(CourseStatus.ACTIVE).getId();
            CourseUpdateRequest tooLong = updateRequest();
            tooLong.setTitle("가".repeat(201));
            tooLong.setObjective("가".repeat(5001));
            tooLong.setDescription("가".repeat(10001));
            assertInvalid(() -> courseService.update(courseId, tooLong), "update.request.title",
                    "update.request.objective", "update.request.description");

            //2. 제한과 같은 길이는 수정되는지 확인
            CourseUpdateRequest max = updateRequest();
            max.setTitle("가".repeat(200));
            max.setObjective("가".repeat(5000));
            max.setDescription("가".repeat(10000));
            assertThat(courseService.update(courseId, max).getTitle()).hasSize(200);
        }

        @Test
        void 기본_최소_진도율이_0에서_100을_벗어나면_수정할_수_없다() {
            //1. -1과 101이면 입력 오류를 반환하는지 확인
            UUID courseId = course(CourseStatus.ACTIVE).getId();
            for (String rate : List.of("-1", "101")) {
                CourseUpdateRequest request = updateRequest();
                request.setDefaultMinProgressRate(new BigDecimal(rate));
                assertInvalid(() -> courseService.update(courseId, request), "update.request.defaultMinProgressRate");
            }

            //2. 0과 100은 수정되는지 확인
            for (String rate : List.of("0", "100")) {
                CourseUpdateRequest request = updateRequest();
                request.setDefaultMinProgressRate(new BigDecimal(rate));
                assertThat(courseService.update(courseId, request).getDefaultMinProgressRate())
                        .isEqualByComparingTo(rate);
            }
        }

        @Test
        void 없는_과정은_404이다() {
            //1. 없는 과정을 수정하면 404인지 확인
            UUID courseId = UUID.randomUUID();
            assertNotFound(() -> courseService.update(courseId, updateRequest()), courseId);
        }

        @Test
        void 수정_권한이_없으면_입력_오류가_있어도_403이다() {
            //1. 수정 권한이 없는 사용자로 로그인
            loginWithout(Permissions.COURSE_UPDATE);

            //2. 아무것도 입력하지 않은 요청이어도 403인지 확인
            assertForbidden(() -> courseService.update(UUID.randomUUID(), new CourseUpdateRequest()),
                    Permissions.COURSE_UPDATE);
        }
    }

    @Nested
    @DisplayName("과정 사용 중단")
    class Deprecate {

        @Test
        void 사용_중인_과정을_사용_중단한다() {
            //1. 사용 중인 과정 준비
            CourseEntity course = course(CourseStatus.ACTIVE);

            //2. 사용 중단
            Instant before = Instant.now();
            CourseResponse response = courseService.deprecate(course.getId());

            //3. DEPRECATED로 저장하고 수정 일시도 변경했는지 확인
            assertThat(course.getStatus()).isEqualTo(CourseStatus.DEPRECATED);
            assertThat(course.getUpdatedAt()).isAfterOrEqualTo(before);
            verify(courseMapper).update(course, CourseStatus.ACTIVE);

            //4. 사용 중단된 과정이 응답에 담겼는지 확인
            assertBasicInfo(response, course);
            assertThat(response.getStatus()).isEqualTo(CourseStatus.DEPRECATED);
        }

        @Test
        void 이미_사용_중단된_과정은_다시_사용_중단할_수_없다() {
            //1. 사용 중단된 과정 준비
            UUID courseId = course(CourseStatus.DEPRECATED).getId();

            //2. 사용 중단하면 400인지 확인
            assertInvalidState(() -> courseService.deprecate(courseId), "courseId", courseId);

            //3. 저장하지 않았는지 확인
            verify(courseMapper, never()).update(any(), any());
        }

        @Test
        void 조회한_뒤_상태가_변경되어_저장되지_않으면_400이다() {
            //1. 사용 중인 과정을 준비하고, 저장하면 0행이 되게 설정
            UUID courseId = course(CourseStatus.ACTIVE).getId();
            when(courseMapper.update(any(), any())).thenReturn(0);

            //2. 사용 중단하면 400인지 확인
            assertInvalidState(() -> courseService.deprecate(courseId), "courseId", courseId);
        }

        @Test
        void 없는_과정은_404이다() {
            //1. 없는 과정을 사용 중단하면 404인지 확인
            UUID courseId = UUID.randomUUID();
            assertNotFound(() -> courseService.deprecate(courseId), courseId);
        }

        @Test
        void 사용_중단_권한이_없으면_403이다() {
            //1. 사용 중단 권한이 없는 사용자로 로그인
            loginWithout(Permissions.COURSE_DEPRECATE);

            //2. 사용 중단하면 403인지 확인
            assertForbidden(() -> courseService.deprecate(UUID.randomUUID()), Permissions.COURSE_DEPRECATE);
        }
    }

    @Nested
    @DisplayName("과정 목록 추출")
    class Export {

        private static final String HEADER = "id,code,versionNo,title,status,defaultMinProgressRate,sourceProjectId,publishedAt,classCount";

        @Test
        void 과정을_csv_파일로_추출한다() {
            //1. 모든 값이 있는 과정과 프로젝트가 없는 과정 준비
            CourseEntity course = course(CourseStatus.ACTIVE);
            course.setClassCount(2);
            CourseEntity other = course(CourseStatus.DEPRECATED);
            other.setTitle("자바, 기초");
            other.setSourceProjectId(null);
            when(courseMapper.selectList(any())).thenReturn(List.of(course, other));

            //2. 형식을 지정하지 않고 추출
            ExportFile file = courseService.export(new CourseExportRequest());

            //3. 파일 이름과 내용 확인
            assertThat(file.getFileName()).isEqualTo("courses.csv");
            assertThat(lines(file)).containsExactly(HEADER,
                    course.getId() + ",SPRING_BASIC,2,스프링 기초,ACTIVE,80.00," + course.getSourceProjectId()
                            + ",2026-03-01T00:00:00Z,2",
                    other.getId() + ",SPRING_BASIC,2,\"자바, 기초\",DEPRECATED,80.00,,2026-03-01T00:00:00Z,0");
        }

        @Test
        void 목록과_같은_조건의_과정을_페이지를_나누지_않고_최근에_등록한_순서로_추출한다() {
            //1. 상태, 과정 코드, 검색어를 선택한 요청 준비
            CourseExportRequest request = new CourseExportRequest();
            request.setStatus(CourseStatus.ACTIVE);
            request.setCode("SPRING_BASIC");
            request.setKeyword("스프링");
            request.setFormat("csv");

            //2. 추출
            courseService.export(request);

            //3. 선택한 값을 모두 조건으로 넘겼는지 확인
            CourseQueryCriteria criteria = selectedCriteria();
            assertThat(criteria.getStatus()).isEqualTo(CourseStatus.ACTIVE);
            assertThat(criteria.getCode()).isEqualTo("SPRING_BASIC");
            assertThat(criteria.getKeyword()).isEqualTo("스프링");

            //4. 추출의 조회 범위로 조회하는지 확인
            // 상한을 초과했는지 확인하려고 상한보다 한 건 많게 조회한다
            assertThat(criteria.getPage()).isEqualTo(PageQuery.forExport(CourseSort.class));
        }

        @Test
        void 일치하는_과정이_없으면_열_이름만_있는_파일이다() {
            //1. 매퍼가 아무것도 반환하지 않을 때 추출하면 열 이름만 있는지 확인
            assertThat(lines(courseService.export(new CourseExportRequest()))).containsExactly(HEADER);
        }

        @Test
        void 결과가_50000건을_초과하면_오류를_반환한다() {
            //1. 50001건이면 오류를 반환하는지 확인
            CourseEntity course = course(CourseStatus.ACTIVE);
            when(courseMapper.selectList(any())).thenReturn(Collections.nCopies(50_001, course));
            assertViolation(() -> courseService.export(new CourseExportRequest()), CommonErrorCode.COMMON_LIMIT_EXCEEDED);

            //2. 50000건은 모두 추출되는지 확인
            when(courseMapper.selectList(any())).thenReturn(Collections.nCopies(50_000, course));
            assertThat(lines(courseService.export(new CourseExportRequest()))).hasSize(50_001);
        }

        @Test
        void csv가_아닌_형식이면_오류를_반환한다() {
            //1. xlsx를 선택하면 오류를 반환하는지 확인
            CourseExportRequest request = new CourseExportRequest();
            request.setFormat("xlsx");
            assertViolation(() -> courseService.export(request), CommonErrorCode.COMMON_NOT_ALLOWED_VALUE);
        }

        @Test
        void 검색어가_50자를_초과하면_오류를_반환한다() {
            //1. 51자이면 입력 오류를 반환하는지 확인
            CourseExportRequest request = new CourseExportRequest();
            request.setKeyword("가".repeat(51));
            assertInvalid(() -> courseService.export(request), "export.request.keyword");
        }

        @Test
        void 추출_권한이_없으면_403이다() {
            //1. 조회 권한은 있고 추출 권한만 없는 사용자로 로그인
            loginWithout(Permissions.COURSE_EXPORT);

            //2. 추출하면 403인지 확인
            assertForbidden(() -> courseService.export(new CourseExportRequest()), Permissions.COURSE_EXPORT);
        }

        /** 파일의 줄. 첫 글자인 BOM은 제외한다. */
        private List<String> lines(ExportFile file) {
            return new String(file.getContent(), StandardCharsets.UTF_8).substring(1).lines().toList();
        }

        private void assertViolation(ThrowingCallable call, CommonErrorCode reason) {
            assertThatThrownBy(call).isInstanceOfSatisfying(ApiException.class, e -> {
                assertThat(e.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                assertThat(e.getCode()).isEqualTo(CommonErrorCode.COMMON_VALIDATION_FAILED);
                assertThat(e.getViolations()).extracting(ApiException.FieldViolation::field,
                        ApiException.FieldViolation::reason).containsExactly(tuple("format", reason));
            });
        }
    }

    /** 표준 구성과 차수의 건수를 제외한 과정의 정보가 응답에 담겼는지 확인한다. */
    private static void assertBasicInfo(CourseResponse response, CourseEntity course) {
        assertThat(response.getId()).isEqualTo(course.getId());
        assertThat(response.getCode()).isEqualTo(course.getCode());
        assertThat(response.getVersionNo()).isEqualTo(course.getVersionNo());
        assertThat(response.getTitle()).isEqualTo(course.getTitle());
        assertThat(response.getObjective()).isEqualTo(course.getObjective());
        assertThat(response.getDescription()).isEqualTo(course.getDescription());
        assertThat(response.getCourseType()).isEqualTo(course.getCourseType());
        assertThat(response.getStatus()).isEqualTo(course.getStatus());
        assertThat(response.getDefaultMinProgressRate()).isEqualTo(course.getDefaultMinProgressRate());
        assertThat(response.getSourceProjectId()).isEqualTo(course.getSourceProjectId());
        assertThat(response.getPublishedAt()).isEqualTo(course.getPublishedAt());
    }

    private static void assertNotFound(ThrowingCallable call, UUID courseId) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ApiException.class, e -> {
            assertThat(e.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
            assertThat(e.getDetails()).containsEntry("courseId", courseId);
        });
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

    private static void assertForbidden(ThrowingCallable call, String permission) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ApiException.class, e -> {
            assertThat(e.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
            assertThat(e.getCode()).isEqualTo(CommonErrorCode.COMMON_FORBIDDEN);
            assertThat(e.getDetails()).containsEntry("permission", permission);
        });
    }

    /** 목록 조회로 매퍼에 넘어간 조회 조건 */
    private CourseQueryCriteria selectedCriteria() {
        ArgumentCaptor<CourseQueryCriteria> captor = ArgumentCaptor.forClass(CourseQueryCriteria.class);
        verify(courseMapper).selectList(captor.capture());
        return captor.getValue();
    }

    private static CourseUpdateRequest updateRequest() {
        CourseUpdateRequest request = new CourseUpdateRequest();
        request.setTitle("바꾼 과정명");
        request.setObjective("바꾼 교육 목표");
        request.setDescription("바꾼 설명");
        request.setDefaultMinProgressRate(new BigDecimal("70"));
        return request;
    }

    /** 매퍼가 반환할 과정 */
    private CourseEntity course(CourseStatus status) {
        CourseEntity course = new CourseEntity();
        course.setId(UuidV7.next());
        course.setSourceProjectId(UUID.randomUUID());
        course.setCode("SPRING_BASIC");
        course.setVersionNo(2);
        course.setTitle("스프링 기초");
        course.setObjective("교육 목표");
        course.setDescription("설명");
        course.setCourseType(CourseType.CERTIFICATION);
        course.setDefaultMinProgressRate(new BigDecimal("80.00"));
        course.setStatus(status);
        course.setPublishedAt(PUBLISHED_AT);
        course.setUpdatedAt(PUBLISHED_AT);
        when(courseMapper.selectById(course.getId())).thenReturn(course);
        return course;
    }

    private static CourseExamEntity exam(String title) {
        CourseExamEntity exam = new CourseExamEntity();
        exam.setId(UuidV7.next());
        exam.setTitle(title);
        return exam;
    }

    private static CourseExamQuestionEntity question(CourseExamEntity exam, QuestionType type, String choicesJson,
            String answer) {
        CourseExamQuestionEntity question = new CourseExamQuestionEntity();
        question.setId(UuidV7.next());
        question.setCourseExamId(exam.getId());
        question.setType(type);
        question.setQuestion("문항");
        question.setChoicesJson(choicesJson);
        question.setAnswer(answer);
        return question;
    }

    private static CourseSurveyEntity survey(String title) {
        CourseSurveyEntity survey = new CourseSurveyEntity();
        survey.setId(UuidV7.next());
        survey.setTitle(title);
        return survey;
    }

    private static CourseSurveyQuestionEntity question(CourseSurveyEntity survey, SurveyQuestionType type,
            String choicesJson) {
        CourseSurveyQuestionEntity question = new CourseSurveyQuestionEntity();
        question.setId(UuidV7.next());
        question.setCourseSurveyId(survey.getId());
        question.setType(type);
        question.setQuestion("문항");
        question.setChoicesJson(choicesJson);
        return question;
    }

    /** 그 권한만 없는 사용자로 로그인한다. */
    private static void loginWithout(String permission) {
        Set<String> permissions = new HashSet<>(PERMISSIONS);
        permissions.remove(permission);
        login(permissions);
    }

    private static void login(Set<String> permissions) {
        CurrentUser user = new CurrentUser(CURRENT_USER_ID, "tester", List.of(),
                Map.of(Roles.COURSE_DEV_MANAGER, permissions));
        SecurityContextHolder.getContext().setAuthentication(AuthContextLoader.authenticationOf(user));
    }
}
