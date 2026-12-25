package com.example.lms.development.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.IntStream;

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
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import com.example.lms.ServiceTestConfig;
import com.example.lms.common.error.ApiException;
import com.example.lms.common.error.ApiException.FieldViolation;
import com.example.lms.common.error.CommonErrorCode;
import com.example.lms.common.error.ErrorMessages;
import com.example.lms.common.file.ExportFile;
import com.example.lms.common.file.ImportMode;
import com.example.lms.common.file.ImportResult;
import com.example.lms.common.file.ImportResult.RowError;
import com.example.lms.common.util.UuidV7;
import com.example.lms.course.repository.dto.QuestionType;
import com.example.lms.course.repository.dto.SurveyQuestionType;
import com.example.lms.development.repository.CourseDevProjectMapper;
import com.example.lms.development.repository.DevCurriculumMapper;
import com.example.lms.development.repository.dto.CourseDevProjectEntity;
import com.example.lms.development.repository.dto.DevAssignmentEntity;
import com.example.lms.development.repository.dto.DevExamEntity;
import com.example.lms.development.repository.dto.DevExamQuestionEntity;
import com.example.lms.development.repository.dto.DevLessonEntity;
import com.example.lms.development.repository.dto.DevProjectStatus;
import com.example.lms.development.repository.dto.DevSurveyEntity;
import com.example.lms.development.repository.dto.DevSurveyQuestionEntity;
import com.example.lms.development.service.dto.DevAssignmentCreateRequest;
import com.example.lms.development.service.dto.DevAssignmentResponse;
import com.example.lms.development.service.dto.DevAssignmentUpdateRequest;
import com.example.lms.development.service.dto.DevCurriculumExportRequest;
import com.example.lms.development.service.dto.DevCurriculumImportRequest;
import com.example.lms.development.service.dto.DevCurriculumResponse;
import com.example.lms.development.service.dto.DevExamCreateRequest;
import com.example.lms.development.service.dto.DevExamQuestionCreateRequest;
import com.example.lms.development.service.dto.DevExamQuestionResponse;
import com.example.lms.development.service.dto.DevExamQuestionUpdateRequest;
import com.example.lms.development.service.dto.DevExamResponse;
import com.example.lms.development.service.dto.DevExamUpdateRequest;
import com.example.lms.development.service.dto.DevLessonCreateRequest;
import com.example.lms.development.service.dto.DevLessonResponse;
import com.example.lms.development.service.dto.DevLessonUpdateRequest;
import com.example.lms.development.service.dto.DevSurveyCreateRequest;
import com.example.lms.development.service.dto.DevSurveyQuestionRequest;
import com.example.lms.development.service.dto.DevSurveyQuestionResponse;
import com.example.lms.development.service.dto.DevSurveyResponse;
import com.example.lms.development.service.dto.DevSurveyUpdateRequest;
import com.example.lms.security.AuthContextLoader;
import com.example.lms.security.CurrentUser;
import com.example.lms.security.Permissions;
import com.example.lms.security.Roles;

import jakarta.validation.ConstraintViolationException;

/**
 * 개발 커리큘럼의 기능을 유스케이스별로 묶어 확인한다. 매퍼는 목으로 대체하고, 접근 판단은 실제 클래스를 사용한다. SQL이 거르고
 * 정렬하는지는 {@code DevCurriculumMapperTest}가, 문항의 유형별 규칙의 세부는 {@code QuestionValidatorTest}가 확인한다. 권한
 * 확인과 검증도 실제로 동작한다({@link ServiceTestConfig}).
 */
@SpringJUnitConfig({ServiceTestConfig.class, DevCurriculumService.class, DevCurriculumImportValidator.class,
        CourseDevProjectAccessChecker.class, ErrorMessages.class, DevCurriculumServiceTest.Config.class})
class DevCurriculumServiceTest {

    /** 가져오기의 행별 오류의 문장은 실제 메시지 파일에서 읽는다. */
    @TestConfiguration
    static class Config {

        @Bean
        MessageSource messageSource() {
            ResourceBundleMessageSource messageSource = new ResourceBundleMessageSource();
            messageSource.setBasename("messages/common");
            messageSource.setDefaultEncoding(StandardCharsets.UTF_8.name());
            messageSource.setFallbackToSystemLocale(false);
            return messageSource;
        }
    }

    private static final UUID CURRENT_USER_ID = UUID.fromString("019b0000-0000-7000-8000-000000000001");
    private static final UUID DEVELOPER_ID = UUID.fromString("019b0000-0000-7000-8000-000000000002");
    private static final Instant PAST = Instant.parse("2026-01-10T00:00:00Z");

    private static final List<DevProjectStatus> LOCKED = List.of(DevProjectStatus.REVIEWING,
            DevProjectStatus.APPROVED);

    private static final Set<String> PERMISSIONS = Set.of(Permissions.DEV_CURRICULUM_READ,
            Permissions.DEV_CURRICULUM_CREATE, Permissions.DEV_CURRICULUM_UPDATE, Permissions.DEV_CURRICULUM_DELETE,
            Permissions.DEV_CURRICULUM_EXPORT, Permissions.DEV_CURRICULUM_IMPORT);

    @Autowired
    private DevCurriculumService devCurriculumService;

    @MockitoBean
    private DevCurriculumMapper curriculumMapper;

    @MockitoBean
    private CourseDevProjectMapper projectMapper;

    @BeforeEach
    void 과정_개발_관리자이고_저장은_성공한다() {
        login(Roles.COURSE_DEV_MANAGER, PERMISSIONS);
        when(projectMapper.update(any(), any())).thenReturn(1);
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void 프로젝트나_항목의_ID가_null이면_입력_오류를_반환한다() {
        UUID id = UUID.randomUUID();

        //1. 프로젝트 ID에 null을 넘기면 입력 오류를 반환하는지 확인
        assertInvalid(() -> devCurriculumService.get(null), "get.courseDevProjectId");
        assertInvalid(() -> devCurriculumService.createLesson(null, lessonCreate()),
                "createLesson.courseDevProjectId");
        assertInvalid(() -> devCurriculumService.createAssignment(null, assignmentCreate()),
                "createAssignment.courseDevProjectId");
        assertInvalid(() -> devCurriculumService.createExam(null, examCreate()), "createExam.courseDevProjectId");
        assertInvalid(() -> devCurriculumService.createSurvey(null, surveyCreate()),
                "createSurvey.courseDevProjectId");
        assertInvalid(() -> devCurriculumService.importLessons(null, new DevCurriculumImportRequest()),
                "importLessons.courseDevProjectId");
        assertInvalid(() -> devCurriculumService.export(null, new DevCurriculumExportRequest()),
                "export.courseDevProjectId");

        //2. 항목의 ID에 null을 넘기면 입력 오류를 반환하는지 확인
        assertInvalid(() -> devCurriculumService.updateLesson(id, null, lessonUpdate()), "updateLesson.devLessonId");
        assertInvalid(() -> devCurriculumService.deleteLesson(id, null), "deleteLesson.devLessonId");
        assertInvalid(() -> devCurriculumService.updateAssignment(id, null, assignmentUpdate()),
                "updateAssignment.devAssignmentId");
        assertInvalid(() -> devCurriculumService.deleteAssignment(id, null), "deleteAssignment.devAssignmentId");
        assertInvalid(() -> devCurriculumService.updateExam(id, null, examUpdate()), "updateExam.devExamId");
        assertInvalid(() -> devCurriculumService.deleteExam(id, null), "deleteExam.devExamId");
        assertInvalid(() -> devCurriculumService.createExamQuestion(id, null, questionCreate()),
                "createExamQuestion.devExamId");
        assertInvalid(() -> devCurriculumService.updateExamQuestion(id, null, null, questionUpdate()),
                "updateExamQuestion.devExamId", "updateExamQuestion.devExamQuestionId");
        assertInvalid(() -> devCurriculumService.deleteExamQuestion(id, null, null),
                "deleteExamQuestion.devExamId", "deleteExamQuestion.devExamQuestionId");
        assertInvalid(
                () -> devCurriculumService.importExamQuestions(id, null, new DevCurriculumImportRequest()),
                "importExamQuestions.devExamId");
        assertInvalid(() -> devCurriculumService.updateSurvey(id, null, surveyUpdate()), "updateSurvey.devSurveyId");
        assertInvalid(() -> devCurriculumService.deleteSurvey(id, null), "deleteSurvey.devSurveyId");
    }

    @Nested
    @DisplayName("UC-D04 개발 커리큘럼 조회")
    class Get {

        @Test
        void 차시와_과제가_조회된다() {
            //1. 차시와 과제가 있는 프로젝트 준비
            CourseDevProjectEntity project = project(DevProjectStatus.DEVELOPING);
            DevLessonEntity lesson = lesson(project);
            when(curriculumMapper.selectLessonsByDevCourseId(project.getDevCourseId())).thenReturn(List.of(lesson));
            DevAssignmentEntity assignment = assignment(project);
            when(curriculumMapper.selectAssignmentsByDevCourseId(project.getDevCourseId()))
                    .thenReturn(List.of(assignment));

            //2. 조회
            DevCurriculumResponse response = devCurriculumService.get(project.getId());

            //3. 차시와 과제의 모든 값이 담겼는지 확인
            assertThat(response.getLessons())
                    .extracting(DevLessonResponse::getId, DevLessonResponse::getTitle,
                            DevLessonResponse::getSortOrder, DevLessonResponse::getDurationSec,
                            DevLessonResponse::getContentUrl)
                    .containsExactly(tuple(lesson.getId(), "1강", 3, 600, "https://cdn.example.com/1.mp4"));
            assertThat(response.getAssignments())
                    .extracting(DevAssignmentResponse::getId, DevAssignmentResponse::getTitle,
                            DevAssignmentResponse::getDescription, DevAssignmentResponse::getMaxScore,
                            DevAssignmentResponse::isRequired, DevAssignmentResponse::getSortOrder)
                    .containsExactly(tuple(assignment.getId(), "과제", "과제 설명", 50, false, 4));
        }

        @Test
        void 시험마다_그_시험의_문항이_정답과_함께_조회된다() {
            //1. 시험이 두 개이고 문항이 시험마다 다른 프로젝트 준비
            CourseDevProjectEntity project = project(DevProjectStatus.DEVELOPING);
            DevExamEntity midterm = exam(project);
            DevExamEntity finalExam = exam(project);
            when(curriculumMapper.selectExamsByDevCourseId(project.getDevCourseId()))
                    .thenReturn(List.of(midterm, finalExam));
            DevExamQuestionEntity multiple = question(midterm, QuestionType.MULTIPLE, "[\"가\",\"나\"]", "2");
            DevExamQuestionEntity shortAnswer = question(midterm, QuestionType.SHORT, null, "자바");
            DevExamQuestionEntity essay = question(finalExam, QuestionType.ESSAY, null, null);
            when(curriculumMapper.selectExamQuestionsByDevCourseId(project.getDevCourseId()))
                    .thenReturn(List.of(essay, multiple, shortAnswer));

            //2. 조회
            List<DevExamResponse> exams = devCurriculumService.get(project.getId()).getExams();

            //3. 시험의 모든 값이 담겼는지 확인
            assertThat(exams)
                    .extracting(DevExamResponse::getId, DevExamResponse::getTitle, DevExamResponse::getTimeLimitMin,
                            DevExamResponse::getPassScore, DevExamResponse::getMaxAttempts,
                            DevExamResponse::isRequired, DevExamResponse::getSortOrder)
                    .containsExactly(tuple(midterm.getId(), "시험", 30, 60, 3, false, 5),
                            tuple(finalExam.getId(), "시험", 30, 60, 3, false, 5));

            //4. 문항이 자기 시험에만 선택지, 정답과 함께 담겼는지 확인
            // 선택지가 없는 유형의 선택지는 null이다
            assertThat(exams.get(0).getQuestions())
                    .extracting(DevExamQuestionResponse::getId, DevExamQuestionResponse::getType,
                            DevExamQuestionResponse::getQuestion, DevExamQuestionResponse::getChoices,
                            DevExamQuestionResponse::getAnswer, DevExamQuestionResponse::getPoints,
                            DevExamQuestionResponse::getSortOrder)
                    .containsExactly(
                            tuple(multiple.getId(), QuestionType.MULTIPLE, "문항", List.of("가", "나"), "2", 10, 6),
                            tuple(shortAnswer.getId(), QuestionType.SHORT, "문항", null, "자바", 10, 6));
            assertThat(exams.get(1).getQuestions())
                    .extracting(DevExamQuestionResponse::getId, DevExamQuestionResponse::getAnswer)
                    .containsExactly(tuple(essay.getId(), null));
        }

        @Test
        void 설문마다_그_설문의_문항이_조회된다() {
            //1. 설문이 두 개이고 문항이 설문마다 다른 프로젝트 준비
            CourseDevProjectEntity project = project(DevProjectStatus.DEVELOPING);
            DevSurveyEntity satisfaction = survey(project);
            DevSurveyEntity opinion = survey(project);
            when(curriculumMapper.selectSurveysByDevCourseId(project.getDevCourseId()))
                    .thenReturn(List.of(satisfaction, opinion));
            DevSurveyQuestionEntity choice = question(satisfaction, SurveyQuestionType.CHOICE, "[\"예\",\"아니오\"]");
            DevSurveyQuestionEntity text = question(opinion, SurveyQuestionType.TEXT, null);
            when(curriculumMapper.selectSurveyQuestionsByDevCourseId(project.getDevCourseId()))
                    .thenReturn(List.of(text, choice));

            //2. 조회
            List<DevSurveyResponse> surveys = devCurriculumService.get(project.getId()).getSurveys();

            //3. 설문의 모든 값이 담겼는지 확인
            assertThat(surveys)
                    .extracting(DevSurveyResponse::getId, DevSurveyResponse::getTitle, DevSurveyResponse::isRequired,
                            DevSurveyResponse::getSortOrder)
                    .containsExactly(tuple(satisfaction.getId(), "설문", true, 7),
                            tuple(opinion.getId(), "설문", true, 7));

            //4. 문항이 자기 설문에만 담겼는지 확인
            assertThat(surveys.get(0).getQuestions())
                    .extracting(DevSurveyQuestionResponse::getId, DevSurveyQuestionResponse::getType,
                            DevSurveyQuestionResponse::getQuestion, DevSurveyQuestionResponse::getChoices,
                            DevSurveyQuestionResponse::getSortOrder)
                    .containsExactly(
                            tuple(choice.getId(), SurveyQuestionType.CHOICE, "문항", List.of("예", "아니오"), 8));
            assertThat(surveys.get(1).getQuestions())
                    .extracting(DevSurveyQuestionResponse::getId, DevSurveyQuestionResponse::getChoices)
                    .containsExactly(tuple(text.getId(), null));
        }

        @Test
        void 항목이_없는_종류와_문항이_없는_시험은_빈_배열이다() {
            //1. 항목이 없는 프로젝트를 조회하면 모두 빈 배열인지 확인
            CourseDevProjectEntity project = project(DevProjectStatus.DRAFT);
            DevCurriculumResponse empty = devCurriculumService.get(project.getId());
            assertThat(empty.getLessons()).isNotNull().isEmpty();
            assertThat(empty.getAssignments()).isNotNull().isEmpty();
            assertThat(empty.getExams()).isNotNull().isEmpty();
            assertThat(empty.getSurveys()).isNotNull().isEmpty();

            //2. 문항이 없는 시험의 문항도 빈 배열인지 확인
            DevExamEntity exam = exam(project);
            when(curriculumMapper.selectExamsByDevCourseId(project.getDevCourseId())).thenReturn(List.of(exam));
            assertThat(devCurriculumService.get(project.getId()).getExams().get(0).getQuestions())
                    .isNotNull().isEmpty();
        }

        @Test
        void 과정_개발자는_담당하는_프로젝트의_커리큘럼을_상태와_관계없이_조회한다() {
            //1. 과정 개발자로 로그인
            login(Roles.COURSE_DEVELOPER, PERMISSIONS);

            //2. 상태마다 본인이 과정 개발자인 프로젝트의 커리큘럼이 조회되는지 확인
            for (DevProjectStatus status : DevProjectStatus.values()) {
                CourseDevProjectEntity project = project(status);
                project.setCourseDeveloperId(CURRENT_USER_ID);
                assertThat(devCurriculumService.get(project.getId())).isNotNull();
            }
        }

        @Test
        void 없거나_담당하지_않는_프로젝트는_404이다() {
            //1. 없는 프로젝트와 접근 범위 밖의 프로젝트가 동일한 404인지 확인
            assertOutOfScope(devCurriculumService::get);
        }

        @Test
        void 조회_권한이_없으면_403이다() {
            //1. 조회 권한이 없는 사용자로 로그인
            UUID projectId = project(DevProjectStatus.DRAFT).getId();
            loginWithout(Permissions.DEV_CURRICULUM_READ);

            //2. 조회하면 403인지 확인
            assertForbidden(() -> devCurriculumService.get(projectId), Permissions.DEV_CURRICULUM_READ);
        }
    }

    /** 항목의 종류와 관계없이 등록, 수정, 삭제에 동일하게 적용되는 규칙을 15개 기능 모두에서 확인한다. */
    @Nested
    @DisplayName("UC-D04 항목의 등록, 수정, 삭제에 공통인 규칙")
    class ItemRules {

        /**
         * 항목을 등록, 수정, 삭제하는 기능 하나.
         *
         * @param idName 대상 항목의 ID 이름. 대상 항목이 없는 등록은 null이다
         */
        private record Operation(String name, String permission, String idName, UUID itemId, ThrowingCallable call) {
        }

        @Test
        void DRAFT이거나_반려된_프로젝트의_항목을_변경하면_개발_중으로_전환된다() {
            for (DevProjectStatus status : List.of(DevProjectStatus.DRAFT, DevProjectStatus.REJECTED)) {
                for (int i = 0; i < 15; i++) {
                    //1. 프로젝트를 새로 준비하고 기능 하나를 실행
                    CourseDevProjectEntity project = project(status);
                    Operation operation = operations(project, project).get(i);
                    run(operation);

                    //2. 개발 중으로 전환되어 저장되었는지 확인
                    verify(projectMapper).update(project, status);
                    assertThat(project.getStatus()).as(operation.name()).isEqualTo(DevProjectStatus.DEVELOPING);
                    assertThat(project.getUpdatedAt()).as(operation.name()).isAfter(PAST);
                }
            }
        }

        @Test
        void 개발_중인_프로젝트의_항목을_변경하면_상태가_그대로이다() {
            //1. 개발 중인 프로젝트에 모든 기능을 실행
            CourseDevProjectEntity project = project(DevProjectStatus.DEVELOPING);
            operations(project, project).forEach(ItemRules::run);

            //2. 프로젝트를 저장하지 않았는지 확인
            verify(projectMapper, never()).update(any(), any());
            assertThat(project.getStatus()).isEqualTo(DevProjectStatus.DEVELOPING);
        }

        @Test
        void 검수_중이거나_승인된_프로젝트의_항목은_변경할_수_없다() {
            //1. 잠긴 상태마다 모든 기능이 오류를 반환하는지 확인
            for (DevProjectStatus status : LOCKED) {
                CourseDevProjectEntity project = project(status);
                operations(project, project)
                        .forEach(operation -> assertInvalidState(operation.call(), project.getId()));
            }

            //2. 프로젝트와 항목을 저장하지 않았는지 확인
            verify(projectMapper, never()).update(any(), any());
            verifyNoItemChanged();
        }

        @Test
        void 조회한_뒤_다른_요청이_상태를_변경한_경우_오류를_반환한다() {
            //1. 전환을 저장할 때 상태가 달라 한 행도 변경되지 않는 상황 준비
            when(projectMapper.update(any(), any())).thenReturn(0);

            //2. 모든 기능이 오류를 반환하고 항목을 저장하지 않는지 확인
            for (int i = 0; i < 15; i++) {
                CourseDevProjectEntity project = project(DevProjectStatus.DRAFT);
                assertInvalidState(operations(project, project).get(i).call(), project.getId());
            }
            verifyNoItemChanged();
        }

        @Test
        void 다른_프로젝트의_항목은_404이다() {
            //1. 상태마다 다른 프로젝트의 항목을 지정하면 그 항목의 404인지 확인
            // 잠긴 프로젝트도 404이다. 상태 오류보다 먼저 확인한다
            for (DevProjectStatus status : List.of(DevProjectStatus.DRAFT, DevProjectStatus.REVIEWING)) {
                CourseDevProjectEntity project = project(status);
                CourseDevProjectEntity other = project(DevProjectStatus.DEVELOPING);
                operations(project, other).stream().filter(operation -> operation.idName() != null)
                        .forEach(operation -> assertNotFound(operation.call(), operation.idName(),
                                operation.itemId()));
            }

            //2. 프로젝트를 전환하지 않고 항목도 저장하지 않았는지 확인
            verify(projectMapper, never()).update(any(), any());
            verifyNoItemChanged();
        }

        @Test
        void 없는_항목은_404이다() {
            UUID projectId = project(DevProjectStatus.DEVELOPING).getId();
            UUID unknownId = UUID.randomUUID();

            //1. 종류마다 없는 항목을 수정하거나 삭제하면 404인지 확인
            assertNotFound(() -> devCurriculumService.updateLesson(projectId, unknownId, lessonUpdate()),
                    "devLessonId", unknownId);
            assertNotFound(() -> devCurriculumService.deleteLesson(projectId, unknownId), "devLessonId", unknownId);
            assertNotFound(() -> devCurriculumService.updateAssignment(projectId, unknownId, assignmentUpdate()),
                    "devAssignmentId", unknownId);
            assertNotFound(() -> devCurriculumService.deleteAssignment(projectId, unknownId), "devAssignmentId",
                    unknownId);
            assertNotFound(() -> devCurriculumService.updateExam(projectId, unknownId, examUpdate()), "devExamId",
                    unknownId);
            assertNotFound(() -> devCurriculumService.deleteExam(projectId, unknownId), "devExamId", unknownId);
            assertNotFound(() -> devCurriculumService.updateSurvey(projectId, unknownId, surveyUpdate()),
                    "devSurveyId", unknownId);
            assertNotFound(() -> devCurriculumService.deleteSurvey(projectId, unknownId), "devSurveyId", unknownId);
        }

        @Test
        void 없거나_담당하지_않는_프로젝트는_404이다() {
            //1. 항목이 있는 프로젝트를 준비하고 과정 개발자로 로그인
            login(Roles.COURSE_DEVELOPER, PERMISSIONS);

            //2. 본인이 과정 개발자가 아닌 프로젝트는 상태와 관계없이 모든 기능이 404인지 확인
            for (DevProjectStatus status : List.of(DevProjectStatus.DRAFT, DevProjectStatus.APPROVED)) {
                CourseDevProjectEntity project = project(status);
                project.setReviewerId(CURRENT_USER_ID);
                operations(project, project).forEach(
                        operation -> assertNotFound(operation.call(), "courseDevProjectId", project.getId()));
            }

            //3. 없는 프로젝트도 모든 기능이 404인지 확인
            CourseDevProjectEntity unknown = project(DevProjectStatus.DRAFT);
            when(projectMapper.selectById(unknown.getId())).thenReturn(null);
            operations(unknown, unknown).forEach(
                    operation -> assertNotFound(operation.call(), "courseDevProjectId", unknown.getId()));
            verifyNoItemChanged();
        }

        @Test
        void 과정_개발자는_담당하는_프로젝트의_항목을_변경할_수_있다() {
            //1. 본인이 과정 개발자인 프로젝트에 모든 기능을 실행하면 오류가 없는지 확인
            login(Roles.COURSE_DEVELOPER, PERMISSIONS);
            CourseDevProjectEntity project = project(DevProjectStatus.DEVELOPING);
            project.setCourseDeveloperId(CURRENT_USER_ID);
            operations(project, project).forEach(ItemRules::run);
        }

        /** 권한은 가진 모든 역할의 합집합이다. 과정 개발 관리자의 권한에는 등록, 수정, 삭제가 없다. */
        @Test
        void 두_역할을_함께_가진_사용자는_담당하지_않는_프로젝트의_항목도_변경할_수_있다() {
            //1. 변경 권한은 과정 개발자 역할에만 있고 전체 범위인 역할을 함께 가진 사용자로 로그인
            login(Map.of(Roles.COURSE_DEVELOPER, PERMISSIONS,
                    Roles.COURSE_DEV_MANAGER, Set.of(Permissions.DEV_CURRICULUM_READ)));

            //2. 다른 사용자가 과정 개발자인 프로젝트에 모든 기능을 실행하면 오류가 없는지 확인
            CourseDevProjectEntity project = project(DevProjectStatus.DEVELOPING);
            operations(project, project).forEach(ItemRules::run);
        }

        @Test
        void 등록과_수정과_삭제_권한이_없으면_403이다() {
            //1. 기능마다 필요한 권한만 없는 사용자로 로그인하면 403인지 확인
            CourseDevProjectEntity project = project(DevProjectStatus.DRAFT);
            for (Operation operation : operations(project, project)) {
                loginWithout(operation.permission());
                assertForbidden(operation.call(), operation.permission());
            }
            verifyNoItemChanged();
        }

        /** 프로젝트에 실행할 15개 기능. 대상 항목은 itemOwner의 프로젝트에 속한다. */
        private List<Operation> operations(CourseDevProjectEntity project, CourseDevProjectEntity itemOwner) {
            UUID projectId = project.getId();
            UUID lessonId = lesson(itemOwner).getId();
            UUID assignmentId = assignment(itemOwner).getId();
            DevExamEntity exam = exam(itemOwner);
            UUID examId = exam.getId();
            UUID questionId = question(exam, QuestionType.SHORT, null, "자바").getId();
            UUID surveyId = survey(itemOwner).getId();
            String create = Permissions.DEV_CURRICULUM_CREATE;
            String update = Permissions.DEV_CURRICULUM_UPDATE;
            String delete = Permissions.DEV_CURRICULUM_DELETE;
            return List.of(
                    new Operation("차시 등록", create, null, null,
                            () -> devCurriculumService.createLesson(projectId, lessonCreate())),
                    new Operation("차시 수정", update, "devLessonId", lessonId,
                            () -> devCurriculumService.updateLesson(projectId, lessonId, lessonUpdate())),
                    new Operation("차시 삭제", delete, "devLessonId", lessonId,
                            () -> devCurriculumService.deleteLesson(projectId, lessonId)),
                    new Operation("과제 등록", create, null, null,
                            () -> devCurriculumService.createAssignment(projectId, assignmentCreate())),
                    new Operation("과제 수정", update, "devAssignmentId", assignmentId,
                            () -> devCurriculumService.updateAssignment(projectId, assignmentId, assignmentUpdate())),
                    new Operation("과제 삭제", delete, "devAssignmentId", assignmentId,
                            () -> devCurriculumService.deleteAssignment(projectId, assignmentId)),
                    new Operation("시험 등록", create, null, null,
                            () -> devCurriculumService.createExam(projectId, examCreate())),
                    new Operation("시험 수정", update, "devExamId", examId,
                            () -> devCurriculumService.updateExam(projectId, examId, examUpdate())),
                    new Operation("시험 삭제", delete, "devExamId", examId,
                            () -> devCurriculumService.deleteExam(projectId, examId)),
                    new Operation("시험 문항 등록", create, "devExamId", examId,
                            () -> devCurriculumService.createExamQuestion(projectId, examId, questionCreate())),
                    new Operation("시험 문항 수정", update, "devExamId", examId,
                            () -> devCurriculumService.updateExamQuestion(projectId, examId, questionId,
                                    questionUpdate())),
                    new Operation("시험 문항 삭제", delete, "devExamId", examId,
                            () -> devCurriculumService.deleteExamQuestion(projectId, examId, questionId)),
                    new Operation("설문 등록", create, null, null,
                            () -> devCurriculumService.createSurvey(projectId, surveyCreate())),
                    new Operation("설문 수정", update, "devSurveyId", surveyId,
                            () -> devCurriculumService.updateSurvey(projectId, surveyId, surveyUpdate())),
                    new Operation("설문 삭제", delete, "devSurveyId", surveyId,
                            () -> devCurriculumService.deleteSurvey(projectId, surveyId)));
        }

        private static void run(Operation operation) {
            assertThatCode(operation.call()).as(operation.name())
                    .doesNotThrowAnyException();
        }

        private void verifyNoItemChanged() {
            verifyNothingInserted();
            verify(curriculumMapper, never()).updateLesson(any());
            verify(curriculumMapper, never()).updateAssignment(any());
            verify(curriculumMapper, never()).updateExam(any());
            verify(curriculumMapper, never()).updateExamQuestion(any());
            verify(curriculumMapper, never()).updateSurvey(any());
            verify(curriculumMapper, never()).deleteLesson(any());
            verify(curriculumMapper, never()).deleteAssignment(any());
            verify(curriculumMapper, never()).deleteExam(any());
            verify(curriculumMapper, never()).deleteExamQuestion(any());
            verify(curriculumMapper, never()).deleteExamQuestionsByDevExamId(any());
            verify(curriculumMapper, never()).deleteSurvey(any());
            verify(curriculumMapper, never()).deleteSurveyQuestionsByDevSurveyId(any());
        }
    }

    @Nested
    @DisplayName("UC-D04 개발 차시의 등록, 수정, 삭제")
    class Lesson {

        @Test
        void 차시를_등록하면_생성된_ID를_반환한다() {
            //1. 앞뒤에 공백이 있는 제목으로 등록
            CourseDevProjectEntity project = project(DevProjectStatus.DEVELOPING);
            DevLessonCreateRequest request = lessonCreate();
            request.setTitle(" 1강 ");
            UUID lessonId = devCurriculumService.createLesson(project.getId(), request).getDevLessonId();

            //2. 요청의 값이 이 개발과정에 저장되고 그 ID를 반환했는지 확인
            DevLessonEntity saved = savedLessons(1).get(0);
            assertThat(lessonId).isEqualTo(saved.getId());
            assertCreated(saved.getId(), saved.getCreatedAt(), saved.getUpdatedAt());
            assertThat(saved.getDevCourseId()).isEqualTo(project.getDevCourseId());
            assertThat(saved.getTitle()).isEqualTo("1강");
            assertThat(saved.getSortOrder()).isEqualTo(1);
            assertThat(saved.getDurationSec()).isEqualTo(900);
            assertThat(saved.getContentUrl()).isEqualTo("https://cdn.example.com/new.mp4");
        }

        @Test
        void 콘텐츠_주소가_누락된_경우_null로_저장된다() {
            //1. 콘텐츠 주소 없이 등록하고 수정하면 null로 저장되는지 확인
            CourseDevProjectEntity project = project(DevProjectStatus.DEVELOPING);
            DevLessonCreateRequest create = lessonCreate();
            create.setContentUrl(null);
            devCurriculumService.createLesson(project.getId(), create);
            assertThat(savedLessons(1).get(0).getContentUrl()).isNull();

            DevLessonEntity lesson = lesson(project);
            DevLessonUpdateRequest update = lessonUpdate();
            update.setContentUrl(null);
            devCurriculumService.updateLesson(project.getId(), lesson.getId(), update);
            assertThat(lesson.getContentUrl()).isNull();
        }

        @Test
        void 차시를_수정하면_모든_값이_교체되고_수정된_차시를_반환한다() {
            //1. 차시 수정
            CourseDevProjectEntity project = project(DevProjectStatus.DEVELOPING);
            DevLessonEntity lesson = lesson(project);
            DevLessonResponse response = devCurriculumService.updateLesson(project.getId(), lesson.getId(),
                    lessonUpdate());

            //2. 요청의 값과 수정 일시가 저장되었는지 확인
            verify(curriculumMapper).updateLesson(lesson);
            assertThat(lesson.getTitle()).isEqualTo("바꾼 차시");
            assertThat(lesson.getUpdatedAt()).isAfter(PAST);

            //3. 응답에 수정된 값이 담겼는지 확인
            assertThat(response.getId()).isEqualTo(lesson.getId());
            assertThat(response.getTitle()).isEqualTo("바꾼 차시");
            assertThat(response.getSortOrder()).isEqualTo(9);
            assertThat(response.getDurationSec()).isEqualTo(1_200);
            assertThat(response.getContentUrl()).isEqualTo("https://cdn.example.com/changed.mp4");
        }

        @Test
        void 차시를_삭제한다() {
            //1. 삭제하면 그 차시만 삭제하는지 확인
            CourseDevProjectEntity project = project(DevProjectStatus.DEVELOPING);
            DevLessonEntity lesson = lesson(project);
            devCurriculumService.deleteLesson(project.getId(), lesson.getId());
            verify(curriculumMapper).deleteLesson(lesson.getId());
        }

        @Test
        void 순서가_다른_차시와_중복되면_등록할_수_없다() {
            //1. 이미 사용 중인 순서로 등록하면 순서의 오류를 반환하는지 확인
            CourseDevProjectEntity project = project(DevProjectStatus.DRAFT);
            when(curriculumMapper.existsLessonBySortOrder(project.getDevCourseId(), 1, null)).thenReturn(true);
            assertViolations(() -> devCurriculumService.createLesson(project.getId(), lessonCreate()),
                    tuple("sortOrder", CommonErrorCode.COMMON_DUPLICATE_VALUE));

            //2. 차시를 저장하지 않고 프로젝트도 전환하지 않았는지 확인
            verifyNothingInserted();
            verify(projectMapper, never()).update(any(), any());
        }

        /** 자신을 제외하고 확인하므로 순서를 그대로 두고 수정할 수 있다. */
        @Test
        void 수정할_때는_자신을_제외한_차시와_순서가_중복되면_오류를_반환한다() {
            //1. 자신을 제외하고 같은 순서의 차시가 있는 상황 준비
            CourseDevProjectEntity project = project(DevProjectStatus.DRAFT);
            DevLessonEntity lesson = lesson(project);
            when(curriculumMapper.existsLessonBySortOrder(project.getDevCourseId(), 9, lesson.getId()))
                    .thenReturn(true);

            //2. 순서의 오류를 반환하고 저장하지 않는지 확인
            assertViolations(
                    () -> devCurriculumService.updateLesson(project.getId(), lesson.getId(), lessonUpdate()),
                    tuple("sortOrder", CommonErrorCode.COMMON_DUPLICATE_VALUE));
            verify(curriculumMapper, never()).updateLesson(any());
            verify(projectMapper, never()).update(any(), any());
        }

        @Test
        void 입력이_올바르지_않으면_없는_프로젝트여도_오류를_반환한다() {
            //1. 제목이 누락되었거나 공백뿐이거나 200자를 초과하면 입력 오류를 반환하는지 확인
            for (String title : new String[] { null, " ", "가".repeat(201) }) {
                assertInvalidCreate(request -> request.setTitle(title), "title");
            }

            //2. 순서나 재생 시간이 누락되었거나 1 미만이면 입력 오류를 반환하는지 확인
            for (Integer value : new Integer[] { null, 0 }) {
                assertInvalidCreate(request -> request.setSortOrder(value), "sortOrder");
                assertInvalidCreate(request -> request.setDurationSec(value), "durationSec");
            }

            //3. 콘텐츠 주소가 500자를 초과하면 입력 오류를 반환하는지 확인
            assertInvalidCreate(request -> request.setContentUrl("a".repeat(501)), "contentUrl");
        }

        @Test
        void 수정의_입력이_올바르지_않으면_오류를_반환한다() {
            //1. 필수 값이 누락된 경우 입력 오류를 반환하는지 확인
            assertInvalidUpdate(new DevLessonUpdateRequest(), "title", "sortOrder", "durationSec");

            //2. 모든 값이 허용 범위 밖이면 값마다 입력 오류를 반환하는지 확인
            DevLessonUpdateRequest request = new DevLessonUpdateRequest();
            request.setTitle("가".repeat(201));
            request.setSortOrder(0);
            request.setDurationSec(0);
            request.setContentUrl("a".repeat(501));
            assertInvalidUpdate(request, "title", "sortOrder", "durationSec", "contentUrl");
        }

        private void assertInvalidCreate(Consumer<DevLessonCreateRequest> change, String field) {
            DevLessonCreateRequest request = lessonCreate();
            change.accept(request);
            assertInvalid(() -> devCurriculumService.createLesson(UUID.randomUUID(), request),
                    "createLesson.request." + field);
        }

        private void assertInvalidUpdate(DevLessonUpdateRequest request, String... fields) {
            assertInvalid(() -> devCurriculumService.updateLesson(UUID.randomUUID(), UUID.randomUUID(), request),
                    paths("updateLesson.request.", fields));
        }
    }

    @Nested
    @DisplayName("UC-D04 개발 과제의 등록, 수정, 삭제")
    class Assignment {

        @Test
        void 과제를_등록하면_생성된_ID를_반환한다() {
            //1. 앞뒤에 공백이 있는 제목으로 등록
            CourseDevProjectEntity project = project(DevProjectStatus.DEVELOPING);
            DevAssignmentCreateRequest request = assignmentCreate();
            request.setTitle(" 과제 ");
            request.setMaxScore(1_000);
            request.setRequired(false);
            UUID assignmentId = devCurriculumService.createAssignment(project.getId(), request).getDevAssignmentId();

            //2. 요청의 값이 이 개발과정에 저장되고 그 ID를 반환했는지 확인
            DevAssignmentEntity saved = savedAssignment();
            assertThat(assignmentId).isEqualTo(saved.getId());
            assertCreated(saved.getId(), saved.getCreatedAt(), saved.getUpdatedAt());
            assertThat(saved.getDevCourseId()).isEqualTo(project.getDevCourseId());
            assertThat(saved.getTitle()).isEqualTo("과제");
            assertThat(saved.getDescription()).isEqualTo("과제 설명");
            assertThat(saved.getMaxScore()).isEqualTo(1_000);
            assertThat(saved.isRequired()).isFalse();
            assertThat(saved.getSortOrder()).isEqualTo(1);
        }

        @Test
        void 만점과_필수_여부가_누락된_경우_100점의_필수_과제로_저장된다() {
            //1. 만점과 필수 여부를 지정하지 않고 등록하면 기본값으로 저장되는지 확인
            CourseDevProjectEntity project = project(DevProjectStatus.DEVELOPING);
            devCurriculumService.createAssignment(project.getId(), assignmentCreate());
            assertThat(savedAssignment().getMaxScore()).isEqualTo(100);
            assertThat(savedAssignment().isRequired()).isTrue();

            //2. 수정할 때 누락되어도 저장된 값이 아니라 기본값으로 저장되는지 확인
            DevAssignmentEntity assignment = assignment(project);
            devCurriculumService.updateAssignment(project.getId(), assignment.getId(), assignmentUpdate());
            assertThat(assignment.getMaxScore()).isEqualTo(100);
            assertThat(assignment.isRequired()).isTrue();
        }

        @Test
        void 과제를_수정하면_모든_값이_교체되고_수정된_과제를_반환한다() {
            //1. 과제 수정
            CourseDevProjectEntity project = project(DevProjectStatus.DEVELOPING);
            DevAssignmentEntity assignment = assignment(project);
            DevAssignmentUpdateRequest request = assignmentUpdate();
            request.setMaxScore(30);
            DevAssignmentResponse response = devCurriculumService.updateAssignment(project.getId(),
                    assignment.getId(), request);

            //2. 요청의 값과 수정 일시가 저장되었는지 확인
            verify(curriculumMapper).updateAssignment(assignment);
            assertThat(assignment.getTitle()).isEqualTo("바꾼 과제");
            assertThat(assignment.getUpdatedAt()).isAfter(PAST);

            //3. 응답에 수정된 값이 담겼는지 확인
            assertThat(response.getId()).isEqualTo(assignment.getId());
            assertThat(response.getTitle()).isEqualTo("바꾼 과제");
            assertThat(response.getDescription()).isEqualTo("바꾼 설명");
            assertThat(response.getMaxScore()).isEqualTo(30);
            assertThat(response.isRequired()).isTrue();
            assertThat(response.getSortOrder()).isEqualTo(9);
        }

        @Test
        void 과제를_삭제한다() {
            //1. 삭제하면 그 과제만 삭제하는지 확인
            CourseDevProjectEntity project = project(DevProjectStatus.DEVELOPING);
            DevAssignmentEntity assignment = assignment(project);
            devCurriculumService.deleteAssignment(project.getId(), assignment.getId());
            verify(curriculumMapper).deleteAssignment(assignment.getId());
        }

        @Test
        void 입력이_올바르지_않으면_없는_프로젝트여도_오류를_반환한다() {
            //1. 제목이 누락되었거나 공백뿐이거나 200자를 초과하면 입력 오류를 반환하는지 확인
            for (String title : new String[] { null, " ", "가".repeat(201) }) {
                assertInvalidCreate(request -> request.setTitle(title), "title");
            }

            //2. 설명이 누락되었거나 공백뿐이거나 10,000자를 초과하면 입력 오류를 반환하는지 확인
            for (String description : new String[] { null, " ", "가".repeat(10_001) }) {
                assertInvalidCreate(request -> request.setDescription(description), "description");
            }

            //3. 만점이 1~1000을 벗어나거나 순서가 누락되었거나 1 미만이면 입력 오류를 반환하는지 확인
            assertInvalidCreate(request -> request.setMaxScore(0), "maxScore");
            assertInvalidCreate(request -> request.setMaxScore(1_001), "maxScore");
            assertInvalidCreate(request -> request.setSortOrder(null), "sortOrder");
            assertInvalidCreate(request -> request.setSortOrder(0), "sortOrder");
        }

        @Test
        void 수정의_입력이_올바르지_않으면_오류를_반환한다() {
            //1. 필수 값이 누락된 경우 입력 오류를 반환하는지 확인
            assertInvalidUpdate(new DevAssignmentUpdateRequest(), "title", "description", "sortOrder");

            //2. 모든 값이 허용 범위 밖이면 값마다 입력 오류를 반환하는지 확인
            DevAssignmentUpdateRequest request = new DevAssignmentUpdateRequest();
            request.setTitle("가".repeat(201));
            request.setDescription("가".repeat(10_001));
            request.setMaxScore(1_001);
            request.setSortOrder(0);
            assertInvalidUpdate(request, "title", "description", "maxScore", "sortOrder");
        }

        private void assertInvalidCreate(Consumer<DevAssignmentCreateRequest> change, String field) {
            DevAssignmentCreateRequest request = assignmentCreate();
            change.accept(request);
            assertInvalid(() -> devCurriculumService.createAssignment(UUID.randomUUID(), request),
                    "createAssignment.request." + field);
        }

        private void assertInvalidUpdate(DevAssignmentUpdateRequest request, String... fields) {
            assertInvalid(
                    () -> devCurriculumService.updateAssignment(UUID.randomUUID(), UUID.randomUUID(), request),
                    paths("updateAssignment.request.", fields));
        }

        private DevAssignmentEntity savedAssignment() {
            ArgumentCaptor<DevAssignmentEntity> captor = ArgumentCaptor.forClass(DevAssignmentEntity.class);
            verify(curriculumMapper).insertAssignment(captor.capture());
            return captor.getValue();
        }
    }

    @Nested
    @DisplayName("UC-D04 개발 시험의 등록, 수정, 삭제")
    class Exam {

        @Test
        void 시험을_등록하면_생성된_ID를_반환한다() {
            //1. 앞뒤에 공백이 있는 제목으로 등록
            CourseDevProjectEntity project = project(DevProjectStatus.DEVELOPING);
            DevExamCreateRequest request = examCreate();
            request.setTitle(" 시험 ");
            request.setRequired(false);
            UUID examId = devCurriculumService.createExam(project.getId(), request).getDevExamId();

            //2. 요청의 값이 이 개발과정에 저장되고 그 ID를 반환했는지 확인
            DevExamEntity saved = savedExam();
            assertThat(examId).isEqualTo(saved.getId());
            assertCreated(saved.getId(), saved.getCreatedAt(), saved.getUpdatedAt());
            assertThat(saved.getDevCourseId()).isEqualTo(project.getDevCourseId());
            assertThat(saved.getTitle()).isEqualTo("시험");
            assertThat(saved.getTimeLimitMin()).isEqualTo(300);
            assertThat(saved.getPassScore()).isEqualTo(100);
            assertThat(saved.getMaxAttempts()).isEqualTo(10);
            assertThat(saved.isRequired()).isFalse();
            assertThat(saved.getSortOrder()).isEqualTo(1);
        }

        @Test
        void 필수_여부가_누락된_경우_필수_시험으로_저장된다() {
            //1. 필수 여부를 지정하지 않고 등록하면 필수로 저장되는지 확인
            CourseDevProjectEntity project = project(DevProjectStatus.DEVELOPING);
            devCurriculumService.createExam(project.getId(), examCreate());
            assertThat(savedExam().isRequired()).isTrue();

            //2. 수정할 때 누락되어도 저장된 값이 아니라 필수로 저장되는지 확인
            DevExamEntity exam = exam(project);
            devCurriculumService.updateExam(project.getId(), exam.getId(), examUpdate());
            assertThat(exam.isRequired()).isTrue();
        }

        @Test
        void 시험을_수정하면_문항을_제외한_모든_값이_교체되고_수정된_시험을_반환한다() {
            //1. 시험 수정
            CourseDevProjectEntity project = project(DevProjectStatus.DEVELOPING);
            DevExamEntity exam = exam(project);
            DevExamResponse response = devCurriculumService.updateExam(project.getId(), exam.getId(), examUpdate());

            //2. 요청의 값과 수정 일시가 저장되었는지 확인
            verify(curriculumMapper).updateExam(exam);
            assertThat(exam.getTitle()).isEqualTo("바꾼 시험");
            assertThat(exam.getUpdatedAt()).isAfter(PAST);

            //3. 응답에 수정된 값이 담겼는지 확인
            assertThat(response.getId()).isEqualTo(exam.getId());
            assertThat(response.getTitle()).isEqualTo("바꾼 시험");
            assertThat(response.getTimeLimitMin()).isEqualTo(1);
            assertThat(response.getPassScore()).isZero();
            assertThat(response.getMaxAttempts()).isEqualTo(1);
            assertThat(response.isRequired()).isTrue();
            assertThat(response.getSortOrder()).isEqualTo(9);

            //4. 문항은 변경하지 않았는지 확인
            verify(curriculumMapper, never()).deleteExamQuestionsByDevExamId(any());
            verify(curriculumMapper, never()).updateExamQuestion(any());
        }

        @Test
        void 시험을_삭제하면_소속_문항도_함께_삭제한다() {
            //1. 시험 삭제
            CourseDevProjectEntity project = project(DevProjectStatus.DEVELOPING);
            DevExamEntity exam = exam(project);
            devCurriculumService.deleteExam(project.getId(), exam.getId());

            //2. 문항을 시험보다 먼저 삭제하는지 확인
            InOrder order = inOrder(curriculumMapper);
            order.verify(curriculumMapper).deleteExamQuestionsByDevExamId(exam.getId());
            order.verify(curriculumMapper).deleteExam(exam.getId());
        }

        @Test
        void 입력이_올바르지_않으면_없는_프로젝트여도_오류를_반환한다() {
            //1. 제목이 누락되었거나 공백뿐이거나 200자를 초과하면 입력 오류를 반환하는지 확인
            for (String title : new String[] { null, " ", "가".repeat(201) }) {
                assertInvalidCreate(request -> request.setTitle(title), "title");
            }

            //2. 제한 시간이 1~300, 합격 점수가 0~100, 응시 횟수가 1~10을 벗어나거나 누락되면 입력 오류를 반환하는지 확인
            for (Integer value : new Integer[] { null, 0, 301 }) {
                assertInvalidCreate(request -> request.setTimeLimitMin(value), "timeLimitMin");
            }
            for (Integer value : new Integer[] { null, -1, 101 }) {
                assertInvalidCreate(request -> request.setPassScore(value), "passScore");
            }
            for (Integer value : new Integer[] { null, 0, 11 }) {
                assertInvalidCreate(request -> request.setMaxAttempts(value), "maxAttempts");
            }

            //3. 순서가 누락되었거나 1 미만이면 입력 오류를 반환하는지 확인
            for (Integer value : new Integer[] { null, 0 }) {
                assertInvalidCreate(request -> request.setSortOrder(value), "sortOrder");
            }
        }

        @Test
        void 수정의_입력이_올바르지_않으면_오류를_반환한다() {
            //1. 필수 값이 누락된 경우 입력 오류를 반환하는지 확인
            assertInvalidUpdate(new DevExamUpdateRequest(), "title", "timeLimitMin", "passScore", "maxAttempts",
                    "sortOrder");

            //2. 모든 값이 허용 범위 밖이면 값마다 입력 오류를 반환하는지 확인
            DevExamUpdateRequest request = new DevExamUpdateRequest();
            request.setTitle("가".repeat(201));
            request.setTimeLimitMin(301);
            request.setPassScore(101);
            request.setMaxAttempts(11);
            request.setSortOrder(0);
            assertInvalidUpdate(request, "title", "timeLimitMin", "passScore", "maxAttempts", "sortOrder");
        }

        private void assertInvalidCreate(Consumer<DevExamCreateRequest> change, String field) {
            DevExamCreateRequest request = examCreate();
            change.accept(request);
            assertInvalid(() -> devCurriculumService.createExam(UUID.randomUUID(), request),
                    "createExam.request." + field);
        }

        private void assertInvalidUpdate(DevExamUpdateRequest request, String... fields) {
            assertInvalid(() -> devCurriculumService.updateExam(UUID.randomUUID(), UUID.randomUUID(), request),
                    paths("updateExam.request.", fields));
        }

        private DevExamEntity savedExam() {
            ArgumentCaptor<DevExamEntity> captor = ArgumentCaptor.forClass(DevExamEntity.class);
            verify(curriculumMapper).insertExam(captor.capture());
            return captor.getValue();
        }
    }

    @Nested
    @DisplayName("UC-D04 개발 시험 문항의 등록, 수정, 삭제")
    class ExamQuestion {

        private CourseDevProjectEntity project;
        private DevExamEntity exam;

        @BeforeEach
        void 개발_중인_프로젝트에_시험이_있다() {
            project = project(DevProjectStatus.DEVELOPING);
            exam = exam(project);
        }

        @Test
        void 객관식_문항을_등록하면_생성된_ID를_반환한다() {
            //1. 선택지와 정답인 선택지의 번호로 등록
            UUID questionId = create(QuestionType.MULTIPLE, List.of("가", "나"), "2");

            //2. 요청의 값이 이 시험에 저장되고 그 ID를 반환했는지 확인
            DevExamQuestionEntity saved = savedExamQuestions(1).get(0);
            assertThat(questionId).isNotNull().isEqualTo(saved.getId());
            assertThat(saved.getCreatedAt()).isNotNull();
            assertThat(saved.getDevExamId()).isEqualTo(exam.getId());
            assertThat(saved.getType()).isEqualTo(QuestionType.MULTIPLE);
            assertThat(saved.getQuestion()).isEqualTo("문제");
            assertThat(saved.getChoicesJson()).isEqualTo("[\"가\",\"나\"]");
            assertThat(saved.getAnswer()).isEqualTo("2");
            assertThat(saved.getPoints()).isEqualTo(100);
            assertThat(saved.getSortOrder()).isEqualTo(1);
        }

        @Test
        void 단답형은_정답만으로_서술형은_선택지와_정답_없이_등록한다() {
            //1. 단답형과 서술형 문항을 등록하고 저장된 값 확인
            // 단답형의 정답은 앞뒤 공백을 제거한다
            create(QuestionType.SHORT, null, " 자바 ");
            create(QuestionType.ESSAY, null, null);
            assertThat(savedExamQuestions(2))
                    .extracting(DevExamQuestionEntity::getType, DevExamQuestionEntity::getChoicesJson,
                            DevExamQuestionEntity::getAnswer)
                    .containsExactly(tuple(QuestionType.SHORT, null, "자바"), tuple(QuestionType.ESSAY, null, null));
        }

        @Test
        void 유형이_쓰지_않는_선택지와_정답은_저장하지_않는다() {
            //1. 선택지가 있는 단답형과, 선택지와 정답이 있는 서술형을 등록
            create(QuestionType.SHORT, List.of("가", "나"), " 자바 ");
            create(QuestionType.ESSAY, List.of("가", "나"), "모범 답안");

            //2. 쓰지 않는 값이 null로 저장되었는지 확인
            assertThat(savedExamQuestions(2))
                    .extracting(DevExamQuestionEntity::getChoicesJson, DevExamQuestionEntity::getAnswer)
                    .containsExactly(tuple(null, "자바"), tuple(null, null));
        }

        @Test
        void 문항을_수정하면_유형을_포함한_모든_값이_교체되고_수정된_문항을_반환한다() {
            //1. 단답형 문항을 객관식으로 수정
            DevExamQuestionEntity question = question(exam, QuestionType.SHORT, null, "자바");
            DevExamQuestionResponse response = devCurriculumService.updateExamQuestion(project.getId(), exam.getId(),
                    question.getId(), questionUpdate());

            //2. 요청의 값이 저장되었는지 확인
            verify(curriculumMapper).updateExamQuestion(question);
            assertThat(question.getChoicesJson()).isEqualTo("[\"가\",\"나\",\"다\"]");

            //3. 응답에 수정된 값이 담겼는지 확인
            assertThat(response.getId()).isEqualTo(question.getId());
            assertThat(response.getType()).isEqualTo(QuestionType.MULTIPLE);
            assertThat(response.getQuestion()).isEqualTo("바꾼 문제");
            assertThat(response.getChoices()).containsExactly("가", "나", "다");
            assertThat(response.getAnswer()).isEqualTo("3");
            assertThat(response.getPoints()).isEqualTo(20);
            assertThat(response.getSortOrder()).isEqualTo(9);
        }

        @Test
        void 문항을_삭제한다() {
            //1. 삭제하면 그 문항만 삭제하는지 확인
            DevExamQuestionEntity question = question(exam, QuestionType.SHORT, null, "자바");
            devCurriculumService.deleteExamQuestion(project.getId(), exam.getId(), question.getId());
            verify(curriculumMapper).deleteExamQuestion(question.getId());
            verify(curriculumMapper, never()).deleteExamQuestionsByDevExamId(any());
        }

        @Test
        void 객관식의_선택지나_정답이_올바르지_않으면_오류를_반환한다() {
            //1. 선택지가 누락되었거나 2~10개가 아니면 오류를 반환하는지 확인
            assertInvalidQuestion(QuestionType.MULTIPLE, null, "1",
                    tuple("choices", CommonErrorCode.COMMON_REQUIRED));
            assertInvalidQuestion(QuestionType.MULTIPLE, List.of("가"), "1",
                    tuple("choices", CommonErrorCode.COMMON_NOT_ALLOWED_VALUE));
            assertInvalidQuestion(QuestionType.MULTIPLE, Collections.nCopies(11, "가"), "1",
                    tuple("choices", CommonErrorCode.COMMON_LIMIT_EXCEEDED));

            //2. 공백뿐이거나 500자를 초과하는 선택지가 있으면 오류를 반환하는지 확인
            assertInvalidQuestion(QuestionType.MULTIPLE, List.of(" ", "가".repeat(501)), "1",
                    tuple("choices[0]", CommonErrorCode.COMMON_NOT_BLANK),
                    tuple("choices[1]", CommonErrorCode.COMMON_SIZE));

            //3. 정답이 누락되었거나 선택지의 번호가 아니면 오류를 반환하는지 확인
            assertInvalidQuestion(QuestionType.MULTIPLE, List.of("가", "나"), null,
                    tuple("answer", CommonErrorCode.COMMON_REQUIRED));
            for (String answer : new String[] { "0", "3", "가" }) {
                assertInvalidQuestion(QuestionType.MULTIPLE, List.of("가", "나"), answer,
                        tuple("answer", CommonErrorCode.COMMON_NOT_ALLOWED_VALUE));
            }
        }

        @Test
        void 단답형의_정답이_올바르지_않으면_오류를_반환한다() {
            //1. 정답이 누락되었거나 공백뿐이면 오류를 반환하는지 확인
            assertInvalidQuestion(QuestionType.SHORT, null, null, tuple("answer", CommonErrorCode.COMMON_REQUIRED));
            assertInvalidQuestion(QuestionType.SHORT, null, " ", tuple("answer", CommonErrorCode.COMMON_NOT_BLANK));

            //2. 500자를 초과하면 입력 오류를 반환하는지 확인
            assertInvalidCreate(request -> request.setAnswer("가".repeat(501)), "answer");
        }

        @Test
        void 선택지와_정답이_모두_올바르지_않으면_함께_반환한다() {
            //1. 선택지와 정답이 모두 누락된 객관식이면 두 오류를 함께 반환하는지 확인
            assertInvalidQuestion(QuestionType.MULTIPLE, null, null,
                    tuple("choices", CommonErrorCode.COMMON_REQUIRED),
                    tuple("answer", CommonErrorCode.COMMON_REQUIRED));
        }

        @Test
        void 순서가_같은_시험의_다른_문항과_중복되면_오류를_반환한다() {
            //1. 등록할 순서와, 자신을 제외한 수정할 순서를 이미 사용 중인 상황 준비
            DevExamQuestionEntity question = question(exam, QuestionType.SHORT, null, "자바");
            when(curriculumMapper.existsExamQuestionBySortOrder(exam.getId(), 1, null)).thenReturn(true);
            when(curriculumMapper.existsExamQuestionBySortOrder(exam.getId(), 9, question.getId())).thenReturn(true);

            //2. 등록과 수정이 순서의 오류를 반환하고 저장하지 않는지 확인
            assertViolations(
                    () -> devCurriculumService.createExamQuestion(project.getId(), exam.getId(), questionCreate()),
                    tuple("sortOrder", CommonErrorCode.COMMON_DUPLICATE_VALUE));
            assertViolations(
                    () -> devCurriculumService.updateExamQuestion(project.getId(), exam.getId(), question.getId(),
                            questionUpdate()),
                    tuple("sortOrder", CommonErrorCode.COMMON_DUPLICATE_VALUE));
            verifyNothingInserted();
            verify(curriculumMapper, never()).updateExamQuestion(any());
        }

        @Test
        void 입력이_올바르지_않으면_오류를_반환한다() {
            //1. 유형이 누락되거나 문제가 누락되었거나 공백뿐이거나 2,000자를 초과하면 입력 오류를 반환하는지 확인
            assertInvalidCreate(request -> request.setType(null), "type");
            for (String question : new String[] { null, " ", "가".repeat(2_001) }) {
                assertInvalidCreate(request -> request.setQuestion(question), "question");
            }

            //2. 배점이 누락되었거나 1~100을 벗어나면 입력 오류를 반환하는지 확인
            for (Integer points : new Integer[] { null, 0, 101 }) {
                assertInvalidCreate(request -> request.setPoints(points), "points");
            }

            //3. 순서가 누락되었거나 1 미만이면 입력 오류를 반환하는지 확인
            for (Integer sortOrder : new Integer[] { null, 0 }) {
                assertInvalidCreate(request -> request.setSortOrder(sortOrder), "sortOrder");
            }
        }

        @Test
        void 수정의_입력이_올바르지_않으면_오류를_반환한다() {
            DevExamQuestionEntity question = question(exam, QuestionType.SHORT, null, "자바");

            //1. 필수 값이 누락된 경우 입력 오류를 반환하는지 확인
            assertInvalid(
                    () -> devCurriculumService.updateExamQuestion(project.getId(), exam.getId(), question.getId(),
                            new DevExamQuestionUpdateRequest()),
                    paths("updateExamQuestion.request.", "type", "question", "points", "sortOrder"));

            //2. 정답이 선택지의 번호가 아니면 오류를 반환하고 저장하지 않는지 확인
            DevExamQuestionUpdateRequest request = questionUpdate();
            request.setAnswer("4");
            assertViolations(
                    () -> devCurriculumService.updateExamQuestion(project.getId(), exam.getId(), question.getId(),
                            request),
                    tuple("answer", CommonErrorCode.COMMON_NOT_ALLOWED_VALUE));
            verify(curriculumMapper, never()).updateExamQuestion(any());
        }

        @Test
        void 없거나_다른_시험의_문항은_404이다() {
            //1. 없는 문항과, 같은 프로젝트의 다른 시험에 속한 문항 준비
            UUID unknownId = UUID.randomUUID();
            UUID othersId = question(exam(project), QuestionType.SHORT, null, "자바").getId();

            //2. 수정과 삭제가 그 문항의 404인지 확인
            for (UUID questionId : List.of(unknownId, othersId)) {
                assertNotFound(() -> devCurriculumService.updateExamQuestion(project.getId(), exam.getId(),
                        questionId, questionUpdate()), "devExamQuestionId", questionId);
                assertNotFound(() -> devCurriculumService.deleteExamQuestion(project.getId(), exam.getId(),
                        questionId), "devExamQuestionId", questionId);
            }
        }

        private UUID create(QuestionType type, List<String> choices, String answer) {
            return devCurriculumService.createExamQuestion(project.getId(), exam.getId(),
                    request(type, choices, answer)).getDevExamQuestionId();
        }

        private void assertInvalidQuestion(QuestionType type, List<String> choices, String answer,
                Tuple... violations) {
            assertViolations(() -> create(type, choices, answer), violations);
            verifyNothingInserted();
        }

        private void assertInvalidCreate(Consumer<DevExamQuestionCreateRequest> change, String field) {
            DevExamQuestionCreateRequest request = questionCreate();
            change.accept(request);
            assertInvalid(() -> devCurriculumService.createExamQuestion(project.getId(), exam.getId(), request),
                    "createExamQuestion.request." + field);
        }

        private static DevExamQuestionCreateRequest request(QuestionType type, List<String> choices, String answer) {
            DevExamQuestionCreateRequest request = questionCreate();
            request.setType(type);
            request.setChoices(choices);
            request.setAnswer(answer);
            return request;
        }
    }

    @Nested
    @DisplayName("UC-D04 개발 설문의 등록, 수정, 삭제")
    class Survey {

        private CourseDevProjectEntity project;

        @BeforeEach
        void 개발_중인_프로젝트가_있다() {
            project = project(DevProjectStatus.DEVELOPING);
        }

        @Test
        void 설문을_문항과_함께_등록하면_생성된_ID를_반환한다() {
            //1. 앞뒤에 공백이 있는 제목과 순서가 뒤바뀐 문항으로 등록
            DevSurveyCreateRequest request = surveyCreate();
            request.setTitle(" 설문 ");
            request.setRequired(true);
            request.setQuestions(List.of(surveyQuestion(SurveyQuestionType.TEXT, null, 2),
                    surveyQuestion(SurveyQuestionType.CHOICE, List.of("예", "아니오"), 1)));
            UUID surveyId = devCurriculumService.createSurvey(project.getId(), request).getDevSurveyId();

            //2. 설문이 이 개발과정에 저장되고 그 ID를 반환했는지 확인
            DevSurveyEntity saved = savedSurvey();
            assertThat(surveyId).isEqualTo(saved.getId());
            assertCreated(saved.getId(), saved.getCreatedAt(), saved.getUpdatedAt());
            assertThat(saved.getDevCourseId()).isEqualTo(project.getDevCourseId());
            assertThat(saved.getTitle()).isEqualTo("설문");
            assertThat(saved.isRequired()).isTrue();
            assertThat(saved.getSortOrder()).isEqualTo(1);

            //3. 문항이 그 설문에 저장되었는지 확인
            assertThat(savedSurveyQuestions(2))
                    .extracting(DevSurveyQuestionEntity::getDevSurveyId, DevSurveyQuestionEntity::getType,
                            DevSurveyQuestionEntity::getQuestion, DevSurveyQuestionEntity::getChoicesJson,
                            DevSurveyQuestionEntity::getSortOrder)
                    .containsExactlyInAnyOrder(
                            tuple(surveyId, SurveyQuestionType.CHOICE, "문항 1", "[\"예\",\"아니오\"]", 1),
                            tuple(surveyId, SurveyQuestionType.TEXT, "문항 2", null, 2));
            assertThat(savedSurveyQuestions(2)).extracting(DevSurveyQuestionEntity::getId).doesNotContainNull().doesNotHaveDuplicates();
            assertThat(savedSurveyQuestions(2)).extracting(DevSurveyQuestionEntity::getCreatedAt).doesNotContainNull();
        }

        @Test
        void 필수_여부가_누락된_경우_필수가_아닌_설문으로_저장된다() {
            //1. 필수 여부를 지정하지 않고 등록하면 필수가 아닌지 확인
            devCurriculumService.createSurvey(project.getId(), surveyCreate());
            assertThat(savedSurvey().isRequired()).isFalse();

            //2. 필수인 설문을 수정할 때 누락되어도 필수가 아닌 설문으로 저장되는지 확인
            DevSurveyEntity survey = survey(project);
            devCurriculumService.updateSurvey(project.getId(), survey.getId(), surveyUpdate());
            assertThat(survey.isRequired()).isFalse();
        }

        @Test
        void 평점과_주관식_문항의_선택지는_저장하지_않는다() {
            //1. 선택지가 있는 평점, 주관식 문항으로 등록하면 선택지가 null로 저장되는지 확인
            DevSurveyCreateRequest request = surveyCreate();
            request.setQuestions(List.of(surveyQuestion(SurveyQuestionType.RATING, List.of("예", "아니오"), 1),
                    surveyQuestion(SurveyQuestionType.TEXT, List.of("예", "아니오"), 2)));
            devCurriculumService.createSurvey(project.getId(), request);
            assertThat(savedSurveyQuestions(2)).extracting(DevSurveyQuestionEntity::getChoicesJson)
                    .containsOnlyNulls();
        }

        @Test
        void 설문을_수정하면_문항_전체가_교체되고_문항이_순서대로_담긴_설문을_반환한다() {
            //1. 순서가 뒤바뀐 두 문항으로 수정
            DevSurveyEntity survey = survey(project);
            DevSurveyUpdateRequest request = surveyUpdate();
            request.setQuestions(List.of(surveyQuestion(SurveyQuestionType.TEXT, null, 2),
                    surveyQuestion(SurveyQuestionType.CHOICE, List.of("예", "아니오"), 1)));
            DevSurveyResponse response = devCurriculumService.updateSurvey(project.getId(), survey.getId(), request);

            //2. 설문을 저장하고 기존 문항을 삭제한 뒤 새 문항을 저장했는지 확인
            InOrder order = inOrder(curriculumMapper);
            order.verify(curriculumMapper).updateSurvey(survey);
            order.verify(curriculumMapper).deleteSurveyQuestionsByDevSurveyId(survey.getId());
            order.verify(curriculumMapper, times(2)).insertSurveyQuestion(any());
            assertThat(survey.getUpdatedAt()).isAfter(PAST);

            //3. 응답에 수정된 설문의 값이 담겼는지 확인
            assertThat(response.getId()).isEqualTo(survey.getId());
            assertThat(response.getTitle()).isEqualTo("바꾼 설문");
            assertThat(response.getSortOrder()).isEqualTo(9);

            //4. 응답에 새 문항이 순서대로 담겼는지 확인
            List<UUID> savedIds = savedSurveyQuestions(2).stream().map(DevSurveyQuestionEntity::getId).toList();
            assertThat(savedIds).doesNotContainNull().doesNotHaveDuplicates();
            assertThat(response.getQuestions()).extracting(DevSurveyQuestionResponse::getId)
                    .containsExactlyInAnyOrderElementsOf(savedIds);
            assertThat(response.getQuestions())
                    .extracting(DevSurveyQuestionResponse::getType, DevSurveyQuestionResponse::getQuestion,
                            DevSurveyQuestionResponse::getChoices, DevSurveyQuestionResponse::getSortOrder)
                    .containsExactly(tuple(SurveyQuestionType.CHOICE, "문항 1", List.of("예", "아니오"), 1),
                            tuple(SurveyQuestionType.TEXT, "문항 2", null, 2));
        }

        @Test
        void 설문을_삭제하면_소속_문항도_함께_삭제한다() {
            //1. 설문 삭제
            DevSurveyEntity survey = survey(project);
            devCurriculumService.deleteSurvey(project.getId(), survey.getId());

            //2. 문항을 설문보다 먼저 삭제하는지 확인
            InOrder order = inOrder(curriculumMapper);
            order.verify(curriculumMapper).deleteSurveyQuestionsByDevSurveyId(survey.getId());
            order.verify(curriculumMapper).deleteSurvey(survey.getId());
        }

        @Test
        void 문항이_1개에서_50개가_아니면_오류를_반환한다() {
            //1. 문항이 누락되었거나 0개이거나 51개이면 입력 오류를 반환하는지 확인
            assertInvalidCreate(request -> request.setQuestions(null), "questions");
            assertInvalidCreate(request -> request.setQuestions(List.of()), "questions");
            assertInvalidCreate(request -> request.setQuestions(questions(51)), "questions");

            //2. 50개는 등록되는지 확인
            DevSurveyCreateRequest max = surveyCreate();
            max.setQuestions(questions(50));
            devCurriculumService.createSurvey(project.getId(), max);
            assertThat(savedSurveyQuestions(50)).hasSize(50);
        }

        @Test
        void 문항의_선택지나_순서가_올바르지_않으면_모두_모아_반환한다() {
            //1. 선택지가 누락되거나 하나뿐인 선택형 문항과 순서가 중복된 문항 준비
            List<DevSurveyQuestionRequest> questions = List.of(surveyQuestion(SurveyQuestionType.CHOICE, null, 1),
                    surveyQuestion(SurveyQuestionType.CHOICE, List.of("예"), 2),
                    surveyQuestion(SurveyQuestionType.CHOICE, Collections.nCopies(11, "예"), 3),
                    surveyQuestion(SurveyQuestionType.TEXT, null, 1));
            Tuple[] violations = { tuple("questions[0].choices", CommonErrorCode.COMMON_REQUIRED),
                    tuple("questions[1].choices", CommonErrorCode.COMMON_NOT_ALLOWED_VALUE),
                    tuple("questions[2].choices", CommonErrorCode.COMMON_LIMIT_EXCEEDED),
                    tuple("questions[3].sortOrder", CommonErrorCode.COMMON_DUPLICATE_VALUE) };

            //2. 등록하면 문항의 위치와 함께 모두 반환하는지 확인
            DevSurveyCreateRequest create = surveyCreate();
            create.setQuestions(questions);
            assertViolations(() -> devCurriculumService.createSurvey(project.getId(), create), violations);

            //3. 수정해도 동일한 오류를 반환하는지 확인
            UUID surveyId = survey(project).getId();
            DevSurveyUpdateRequest update = surveyUpdate();
            update.setQuestions(questions);
            assertViolations(() -> devCurriculumService.updateSurvey(project.getId(), surveyId, update), violations);

            //4. 저장하거나 기존 문항을 삭제하지 않았는지 확인
            verifyNothingInserted();
            verify(curriculumMapper, never()).updateSurvey(any());
            verify(curriculumMapper, never()).deleteSurveyQuestionsByDevSurveyId(any());
        }

        @Test
        void 문항이_null이면_오류를_반환한다() {
            //1. 두 번째 문항이 null이면 그 위치의 오류를 반환하는지 확인
            DevSurveyCreateRequest request = surveyCreate();
            request.setQuestions(new ArrayList<>(request.getQuestions()));
            request.getQuestions().add(null);
            assertViolations(() -> devCurriculumService.createSurvey(project.getId(), request),
                    tuple("questions[1]", CommonErrorCode.COMMON_REQUIRED));
        }

        @Test
        void 문항의_입력이_올바르지_않으면_오류를_반환한다() {
            //1. 유형이 누락되거나 문제가 누락되었거나 공백뿐이거나 500자를 초과하면 입력 오류를 반환하는지 확인
            assertInvalidQuestion(question -> question.setType(null), "type");
            for (String text : new String[] { null, " ", "가".repeat(501) }) {
                assertInvalidQuestion(question -> question.setQuestion(text), "question");
            }

            //2. 순서가 누락되었거나 1 미만이면 입력 오류를 반환하는지 확인
            for (Integer sortOrder : new Integer[] { null, 0 }) {
                assertInvalidQuestion(question -> question.setSortOrder(sortOrder), "sortOrder");
            }
        }

        @Test
        void 설문의_입력이_올바르지_않으면_오류를_반환한다() {
            //1. 제목이 누락되었거나 공백뿐이거나 200자를 초과하면 입력 오류를 반환하는지 확인
            for (String title : new String[] { null, " ", "가".repeat(201) }) {
                assertInvalidCreate(request -> request.setTitle(title), "title");
            }

            //2. 순서가 누락되었거나 1 미만이면 입력 오류를 반환하는지 확인
            for (Integer sortOrder : new Integer[] { null, 0 }) {
                assertInvalidCreate(request -> request.setSortOrder(sortOrder), "sortOrder");
            }

            //3. 수정할 때 필수 값이 누락된 경우 입력 오류를 반환하는지 확인
            assertInvalid(
                    () -> devCurriculumService.updateSurvey(project.getId(), UUID.randomUUID(),
                            new DevSurveyUpdateRequest()),
                    paths("updateSurvey.request.", "title", "sortOrder", "questions"));
        }

        private void assertInvalidCreate(Consumer<DevSurveyCreateRequest> change, String field) {
            DevSurveyCreateRequest request = surveyCreate();
            change.accept(request);
            assertInvalid(() -> devCurriculumService.createSurvey(project.getId(), request),
                    "createSurvey.request." + field);
        }

        private void assertInvalidQuestion(Consumer<DevSurveyQuestionRequest> change, String field) {
            DevSurveyQuestionRequest question = surveyQuestion(SurveyQuestionType.TEXT, null, 1);
            change.accept(question);
            assertInvalidCreate(request -> request.setQuestions(List.of(question)), "questions[0]." + field);
        }

        private static List<DevSurveyQuestionRequest> questions(int count) {
            return IntStream.rangeClosed(1, count).mapToObj(i -> surveyQuestion(SurveyQuestionType.TEXT, null, i))
                    .toList();
        }

        private DevSurveyEntity savedSurvey() {
            ArgumentCaptor<DevSurveyEntity> captor = ArgumentCaptor.forClass(DevSurveyEntity.class);
            verify(curriculumMapper).insertSurvey(captor.capture());
            return captor.getValue();
        }

        private List<DevSurveyQuestionEntity> savedSurveyQuestions(int count) {
            ArgumentCaptor<DevSurveyQuestionEntity> captor = ArgumentCaptor.forClass(DevSurveyQuestionEntity.class);
            verify(curriculumMapper, times(count)).insertSurveyQuestion(captor.capture());
            return captor.getAllValues();
        }
    }

    @Nested
    @DisplayName("UC-D05 개발 차시 일괄 가져오기")
    class ImportLessons {

        private static final String HEADER = "title,sortOrder,durationSec,contentUrl";

        @Test
        void 검증만_하면_행_수를_반환하고_저장하지_않는다() {
            //1. 유효한 두 행의 파일을 검증
            CourseDevProjectEntity project = project(DevProjectStatus.DRAFT);
            ImportResult result = importLessons(project, "validate", "1강,1,600,https://cdn.example.com/1.mp4",
                    "2강,2,900,");

            //2. 행 수가 담기고 생성 건수는 없는지 확인
            assertValidated(result, 2);

            //3. 저장하지 않고 프로젝트도 전환하지 않았는지 확인
            verifyNothingInserted();
            verify(projectMapper, never()).update(any(), any());
        }

        @Test
        void 모드를_선택하지_않으면_검증만_한다() {
            //1. 모드가 누락된 요청이면 검증만 하고 저장하지 않는지 확인
            assertValidated(importLessons(project(DevProjectStatus.DRAFT), null, "1강,1,600,"), 1);
            verifyNothingInserted();
        }

        @Test
        void 저장하면_행마다_차시를_등록하고_프로젝트를_개발_중으로_전환한다() {
            for (DevProjectStatus status : List.of(DevProjectStatus.DRAFT, DevProjectStatus.REJECTED)) {
                //1. 유효한 두 행의 파일을 저장
                CourseDevProjectEntity project = project(status);
                ImportResult result = importLessons(project, "commit",
                        "1강,1,600,https://cdn.example.com/1.mp4", "2강,2,900,");

                //2. 생성한 건수가 담겼는지 확인
                assertThat(result.getMode()).isEqualTo(ImportMode.COMMIT);
                assertThat(result.getTotalRows()).isEqualTo(2);
                assertThat(result.getValidRows()).isEqualTo(2);
                assertThat(result.getErrorRows()).isZero();
                assertThat(result.getCreatedCount()).isEqualTo(2);

                //3. 프로젝트가 개발 중으로 전환되었는지 확인
                verify(projectMapper).update(project, status);
                assertThat(project.getStatus()).isEqualTo(DevProjectStatus.DEVELOPING);
            }

            //4. 행의 값이 차시로 저장되었는지 확인
            assertThat(savedLessons(4).subList(0, 2))
                    .extracting(DevLessonEntity::getTitle, DevLessonEntity::getSortOrder,
                            DevLessonEntity::getDurationSec, DevLessonEntity::getContentUrl)
                    .containsExactly(tuple("1강", 1, 600, "https://cdn.example.com/1.mp4"),
                            tuple("2강", 2, 900, null));
            assertThat(savedLessons(4)).extracting(DevLessonEntity::getId).doesNotContainNull()
                    .doesNotHaveDuplicates();
        }

        @Test
        void 오류_행을_행_번호와_필드와_사유와_함께_반환한다() {
            //1. 유효한 행 사이에 오류 행이 있는 파일을 검증
            ImportResult result = importLessons(project(DevProjectStatus.DRAFT), "validate", "1강,1,600,",
                    ",두번째,0,", "3강,3,900,", "가".repeat(201) + ",,1.5," + "a".repeat(501));

            //2. 한 행에 오류가 여러 개여도 오류 행은 한 번만 세는지 확인
            assertThat(result.getTotalRows()).isEqualTo(4);
            assertThat(result.getValidRows()).isEqualTo(2);
            assertThat(result.getErrorRows()).isEqualTo(2);

            //3. 행 번호는 열 이름 다음 행이 1이고 위반마다 필드와 사유가 담겼는지 확인
            assertThat(result.getErrors()).extracting(RowError::getRow, RowError::getField, RowError::getReason)
                    .containsExactlyInAnyOrder(tuple(2, "title", "비어 있을 수 없습니다."),
                            tuple(2, "sortOrder", "형식이 올바르지 않습니다."),
                            tuple(2, "durationSec", "1 이상이어야 합니다."),
                            tuple(4, "title", "200자 이하여야 합니다."), tuple(4, "sortOrder", "필수 값입니다."),
                            tuple(4, "durationSec", "형식이 올바르지 않습니다."),
                            tuple(4, "contentUrl", "500자 이하여야 합니다."));
        }

        @Test
        void 이미_사용_중이거나_파일_안에서_중복된_순서의_행은_오류_행이다() {
            //1. 첫 행의 순서를 이미 사용하는 차시가 있는 프로젝트 준비
            CourseDevProjectEntity project = project(DevProjectStatus.DRAFT);
            when(curriculumMapper.existsLessonBySortOrder(project.getDevCourseId(), 1, null)).thenReturn(true);

            //2. 이미 사용 중인 행과 앞선 행과 중복된 행이 오류 행인지 확인
            ImportResult result = importLessons(project, "validate", "1강,1,600,", "2강,2,600,", "3강,2,600,");
            assertThat(result.getErrors()).extracting(RowError::getRow, RowError::getField, RowError::getReason)
                    .containsExactly(tuple(1, "sortOrder", "이미 사용 중이거나 중복된 값입니다."),
                            tuple(3, "sortOrder", "이미 사용 중이거나 중복된 값입니다."));
        }

        /** 열 이름이 다르면 그 열의 값이 누락된 것으로 처리한다. */
        @Test
        void 열_이름이_올바르지_않으면_모든_행이_오류_행이다() {
            //1. 재생 시간의 열 이름이 다른 파일을 검증하면 모든 행이 재생 시간의 오류인지 확인
            UUID projectId = project(DevProjectStatus.DRAFT).getId();
            ImportResult result = devCurriculumService.importLessons(projectId, fileRequest("validate", "lessons.csv",
                    "title,sortOrder,duration,contentUrl\n1강,1,600,\n2강,2,600,"));
            assertThat(result.getValidRows()).isZero();
            assertThat(result.getErrors()).extracting(RowError::getRow, RowError::getField, RowError::getReason)
                    .containsExactly(tuple(1, "durationSec", "필수 값입니다."),
                            tuple(2, "durationSec", "필수 값입니다."));
        }

        @Test
        void 순서가_허용_범위_밖이면_중복되어도_오류는_하나이다() {
            //1. 차시 파일에서 순서가 0인 행이 두 개이면 행마다 범위의 오류만 있는지 확인
            CourseDevProjectEntity project = project(DevProjectStatus.DRAFT);
            assertThat(importLessons(project, "validate", "1강,0,600,", "2강,0,600,").getErrors())
                    .extracting(RowError::getRow, RowError::getField, RowError::getReason)
                    .containsExactly(tuple(1, "sortOrder", "1 이상이어야 합니다."),
                            tuple(2, "sortOrder", "1 이상이어야 합니다."));
        }

        @Test
        void 저장할_때_오류_행이_하나라도_있으면_한_건도_저장하지_않고_오류를_반환한다() {
            //1. 유효한 행과 오류 행이 있는 파일을 저장하면 행 번호가 있는 필드의 오류를 반환하는지 확인
            CourseDevProjectEntity project = project(DevProjectStatus.DRAFT);
            assertViolations(() -> importLessons(project, "commit", "1강,1,600,", "2강,1,오분,"),
                    tuple("rows[2].durationSec", CommonErrorCode.COMMON_TYPE_MISMATCH),
                    tuple("rows[2].sortOrder", CommonErrorCode.COMMON_DUPLICATE_VALUE));

            //2. 유효한 행도 저장하지 않고 프로젝트도 전환하지 않았는지 확인
            verifyNothingInserted();
            verify(projectMapper, never()).update(any(), any());
        }

        @Test
        void 파일이나_모드가_올바르지_않으면_오류를_반환한다() {
            CourseDevProjectEntity project = project(DevProjectStatus.DRAFT);

            //1. 파일이 누락되었거나 비었거나 csv가 아니면 오류를 반환하는지 확인
            assertViolations(
                    () -> devCurriculumService.importLessons(project.getId(), new DevCurriculumImportRequest()),
                    tuple("file", CommonErrorCode.COMMON_REQUIRED));
            assertViolations(
                    () -> devCurriculumService.importLessons(project.getId(), fileRequest("commit", "a.csv", "")),
                    tuple("file", CommonErrorCode.COMMON_REQUIRED));
            assertViolations(
                    () -> devCurriculumService.importLessons(project.getId(), fileRequest("commit", "a.xlsx", HEADER)),
                    tuple("file", CommonErrorCode.COMMON_NOT_ALLOWED_VALUE));

            //2. 파일의 크기가 10MB를 초과하거나 1,000행을 초과하면 오류를 반환하는지 확인
            assertViolations(
                    () -> devCurriculumService.importLessons(project.getId(),
                            fileRequest("validate", "a.csv", "a".repeat(10 * 1024 * 1024 + 1))),
                    tuple("file", CommonErrorCode.COMMON_LIMIT_EXCEEDED));
            String[] rows = IntStream.rangeClosed(1, 1_001).mapToObj(i -> i + "강," + i + ",600,")
                    .toArray(String[]::new);
            assertViolations(() -> importLessons(project, "validate", rows),
                    tuple("file", CommonErrorCode.COMMON_LIMIT_EXCEEDED));

            //3. validate와 commit이 아닌 모드이면 오류를 반환하는지 확인
            assertViolations(() -> importLessons(project, "save", "1강,1,600,"),
                    tuple("mode", CommonErrorCode.COMMON_NOT_ALLOWED_VALUE));
        }

        @Test
        void 검수_중이거나_승인된_프로젝트에는_검증도_할_수_없다() {
            //1. 잠긴 상태마다 검증과 저장이 모두 오류를 반환하는지 확인
            for (DevProjectStatus status : LOCKED) {
                CourseDevProjectEntity project = project(status);
                for (String mode : List.of("validate", "commit")) {
                    assertInvalidState(() -> importLessons(project, mode, "1강,1,600,"), project.getId());
                }
            }
            verifyNothingInserted();
        }

        @Test
        void 조회한_뒤_다른_요청이_상태를_변경한_경우_오류를_반환한다() {
            //1. 전환을 저장할 때 상태가 달라 한 행도 변경되지 않으면 오류를 반환하고 저장하지 않는지 확인
            CourseDevProjectEntity project = project(DevProjectStatus.DRAFT);
            when(projectMapper.update(any(), any())).thenReturn(0);
            assertInvalidState(() -> importLessons(project, "commit", "1강,1,600,"), project.getId());
            verifyNothingInserted();
        }

        @Test
        void 없거나_담당하지_않는_프로젝트는_404이다() {
            //1. 없는 프로젝트와 접근 범위 밖의 프로젝트가 동일한 404인지 확인
            assertOutOfScope(projectId -> devCurriculumService.importLessons(projectId,
                    fileRequest("validate", "lessons.csv", HEADER)));
        }

        @Test
        void 가져오기_권한이_없으면_403이다() {
            //1. 가져오기 권한이 없는 사용자로 로그인하면 403인지 확인
            CourseDevProjectEntity project = project(DevProjectStatus.DRAFT);
            loginWithout(Permissions.DEV_CURRICULUM_IMPORT);
            assertForbidden(() -> importLessons(project, "validate", "1강,1,600,"), Permissions.DEV_CURRICULUM_IMPORT);
        }

        /** 열 이름 다음에 주어진 행이 있는 csv 파일을 가져온다. */
        private ImportResult importLessons(CourseDevProjectEntity project, String mode, String... rows) {
            return devCurriculumService.importLessons(project.getId(),
                    fileRequest(mode, "lessons.csv", HEADER + "\n" + String.join("\n", rows)));
        }
    }

    @Nested
    @DisplayName("UC-D05 개발 시험 문항 일괄 가져오기")
    class ImportExamQuestions {

        private static final String HEADER = "type,question,choices,answer,points,sortOrder";

        @Test
        void 검증만_하면_행_수를_반환하고_저장하지_않는다() {
            //1. 유효한 행의 파일을 검증하면 저장하지 않고 프로젝트도 전환하지 않는지 확인
            CourseDevProjectEntity project = project(DevProjectStatus.DRAFT);
            DevExamEntity exam = exam(project);
            assertValidated(importQuestions(project, exam, "validate", "SHORT,문제,,자바,10,1"), 1);
            verifyNothingInserted();
            verify(projectMapper, never()).update(any(), any());
        }

        @Test
        void 저장하면_행마다_유형에_맞는_문항을_등록하고_프로젝트를_개발_중으로_전환한다() {
            //1. 유형이 다른 세 행의 파일을 저장
            CourseDevProjectEntity project = project(DevProjectStatus.REJECTED);
            DevExamEntity exam = exam(project);
            ImportResult result = importQuestions(project, exam, "commit", "MULTIPLE,문제 1,가 | 나,2,10,1",
                    "short,문제 2,,자바,20,2", "ESSAY,\"문제 3, 서술\",,,30,3");

            //2. 생성한 건수가 담기고 프로젝트가 전환되었는지 확인
            assertThat(result.getMode()).isEqualTo(ImportMode.COMMIT);
            assertThat(result.getCreatedCount()).isEqualTo(3);
            verify(projectMapper).update(project, DevProjectStatus.REJECTED);
            assertThat(project.getStatus()).isEqualTo(DevProjectStatus.DEVELOPING);

            //3. 행의 값이 이 시험의 문항으로 저장되었는지 확인
            // 유형은 대소문자를 구분하지 않고, 선택지는 앞뒤 공백을 제거한다
            assertThat(savedExamQuestions(3))
                    .extracting(DevExamQuestionEntity::getDevExamId, DevExamQuestionEntity::getType,
                            DevExamQuestionEntity::getQuestion, DevExamQuestionEntity::getChoicesJson,
                            DevExamQuestionEntity::getAnswer, DevExamQuestionEntity::getPoints,
                            DevExamQuestionEntity::getSortOrder)
                    .containsExactly(tuple(exam.getId(), QuestionType.MULTIPLE, "문제 1", "[\"가\",\"나\"]", "2", 10, 1),
                            tuple(exam.getId(), QuestionType.SHORT, "문제 2", null, "자바", 20, 2),
                            tuple(exam.getId(), QuestionType.ESSAY, "문제 3, 서술", null, null, 30, 3));
            assertThat(savedExamQuestions(3)).extracting(DevExamQuestionEntity::getId).doesNotContainNull().doesNotHaveDuplicates();
            assertThat(savedExamQuestions(3)).extracting(DevExamQuestionEntity::getCreatedAt).doesNotContainNull();
        }

        @Test
        void 등록할_때와_같은_규칙을_위반한_행은_오류_행이다() {
            //1. 유형, 배점, 순서, 선택지, 정답이 올바르지 않은 파일을 검증
            CourseDevProjectEntity project = project(DevProjectStatus.DRAFT);
            ImportResult result = importQuestions(project, exam(project), "validate",
                    "QUIZ,문제,,,101,1", ",,,,열점,", "MULTIPLE,문제,가,1,10,3", "MULTIPLE,문제,가||다,4,10,4",
                    "SHORT,문제,,,10,5", "ESSAY,문제,,,10,6");

            //2. 위반마다 행 번호, 필드, 사유가 담겼는지 확인
            // 빈 선택지는 버리지 않고 오류로 처리한다
            assertThat(result.getErrors()).extracting(RowError::getRow, RowError::getField, RowError::getReason)
                    .containsExactlyInAnyOrder(tuple(1, "type", "형식이 올바르지 않습니다."),
                            tuple(1, "points", "100 이하여야 합니다."), tuple(2, "type", "필수 값입니다."),
                            tuple(2, "question", "비어 있을 수 없습니다."), tuple(2, "points", "형식이 올바르지 않습니다."),
                            tuple(2, "sortOrder", "필수 값입니다."), tuple(3, "choices", "허용되지 않는 값입니다."),
                            tuple(4, "choices", "비어 있을 수 없습니다."), tuple(5, "answer", "필수 값입니다."));
            assertThat(result.getErrorRows()).isEqualTo(5);
            assertThat(result.getValidRows()).isEqualTo(1);
        }

        @Test
        void 이미_사용_중이거나_파일_안에서_중복된_순서의_행은_오류_행이다() {
            //1. 첫 행의 순서를 이미 사용하는 문항이 있는 시험 준비
            CourseDevProjectEntity project = project(DevProjectStatus.DRAFT);
            DevExamEntity exam = exam(project);
            when(curriculumMapper.existsExamQuestionBySortOrder(exam.getId(), 1, null)).thenReturn(true);

            //2. 이미 사용 중인 행과 앞선 행과 중복된 행이 오류 행인지 확인
            assertThat(importQuestions(project, exam, "validate", "ESSAY,문제,,,10,1", "ESSAY,문제,,,10,2",
                    "ESSAY,문제,,,10,2").getErrors()).extracting(RowError::getRow, RowError::getField)
                    .containsExactly(tuple(1, "sortOrder"), tuple(3, "sortOrder"));
        }

        @Test
        void 순서가_허용_범위_밖이면_중복되어도_오류는_하나이다() {
            //1. 문항 파일에서 순서가 0인 행이 두 개이면 행마다 범위의 오류만 있는지 확인
            CourseDevProjectEntity project = project(DevProjectStatus.DRAFT);
            assertThat(importQuestions(project, exam(project), "validate", "ESSAY,문제,,,10,0", "ESSAY,문제,,,10,0")
                    .getErrors()).extracting(RowError::getRow, RowError::getField, RowError::getReason)
                    .containsExactly(tuple(1, "sortOrder", "1 이상이어야 합니다."),
                            tuple(2, "sortOrder", "1 이상이어야 합니다."));
        }

        @Test
        void 저장할_때_오류_행이_하나라도_있으면_한_건도_저장하지_않고_오류를_반환한다() {
            //1. 유효한 행과 오류 행이 있는 파일을 저장하면 행 번호가 있는 필드의 오류를 반환하는지 확인
            CourseDevProjectEntity project = project(DevProjectStatus.DRAFT);
            DevExamEntity exam = exam(project);
            assertViolations(
                    () -> importQuestions(project, exam, "commit", "ESSAY,문제,,,10,1", "MULTIPLE,문제,가|나,3,10,2"),
                    tuple("rows[2].answer", CommonErrorCode.COMMON_NOT_ALLOWED_VALUE));

            //2. 유효한 행도 저장하지 않고 프로젝트도 전환하지 않았는지 확인
            verifyNothingInserted();
            verify(projectMapper, never()).update(any(), any());
        }

        @Test
        void 파일이나_모드가_올바르지_않으면_오류를_반환한다() {
            CourseDevProjectEntity project = project(DevProjectStatus.DRAFT);
            DevExamEntity exam = exam(project);

            //1. 파일이 누락되었거나 csv가 아니면 오류를 반환하는지 확인
            assertViolations(
                    () -> devCurriculumService.importExamQuestions(project.getId(), exam.getId(),
                            new DevCurriculumImportRequest()),
                    tuple("file", CommonErrorCode.COMMON_REQUIRED));
            assertViolations(
                    () -> devCurriculumService.importExamQuestions(project.getId(), exam.getId(),
                            fileRequest("commit", "a.xlsx", HEADER)),
                    tuple("file", CommonErrorCode.COMMON_NOT_ALLOWED_VALUE));

            //2. validate와 commit이 아닌 모드이면 오류를 반환하는지 확인
            assertViolations(() -> importQuestions(project, exam, "save", "ESSAY,문제,,,10,1"),
                    tuple("mode", CommonErrorCode.COMMON_NOT_ALLOWED_VALUE));
        }

        @Test
        void 검수_중이거나_승인된_프로젝트에는_검증도_할_수_없다() {
            //1. 잠긴 상태마다 검증과 저장이 모두 오류를 반환하는지 확인
            for (DevProjectStatus status : LOCKED) {
                CourseDevProjectEntity project = project(status);
                DevExamEntity exam = exam(project);
                for (String mode : List.of("validate", "commit")) {
                    assertInvalidState(() -> importQuestions(project, exam, mode, "ESSAY,문제,,,10,1"), project.getId());
                }
            }
        }

        @Test
        void 조회한_뒤_다른_요청이_상태를_변경한_경우_오류를_반환한다() {
            //1. 전환을 저장할 때 상태가 달라 한 행도 변경되지 않으면 오류를 반환하고 저장하지 않는지 확인
            CourseDevProjectEntity project = project(DevProjectStatus.DRAFT);
            DevExamEntity exam = exam(project);
            when(projectMapper.update(any(), any())).thenReturn(0);
            assertInvalidState(() -> importQuestions(project, exam, "commit", "ESSAY,문제,,,10,1"), project.getId());
            verifyNothingInserted();
        }

        @Test
        void 없거나_다른_프로젝트의_시험은_404이다() {
            //1. 없는 시험과 다른 프로젝트의 시험이 동일한 404인지 확인
            UUID projectId = project(DevProjectStatus.DRAFT).getId();
            for (UUID examId : List.of(UUID.randomUUID(), exam(project(DevProjectStatus.DRAFT)).getId())) {
                assertNotFound(() -> devCurriculumService.importExamQuestions(projectId, examId,
                        fileRequest("validate", "questions.csv", HEADER)), "devExamId", examId);
            }
        }

        @Test
        void 없거나_담당하지_않는_프로젝트는_404이다() {
            //1. 없는 프로젝트와 접근 범위 밖의 프로젝트가 동일한 404인지 확인
            assertOutOfScope(projectId -> devCurriculumService.importExamQuestions(projectId, UUID.randomUUID(),
                    fileRequest("validate", "questions.csv", HEADER)));
        }

        @Test
        void 가져오기_권한이_없으면_403이다() {
            //1. 가져오기 권한이 없는 사용자로 로그인하면 403인지 확인
            CourseDevProjectEntity project = project(DevProjectStatus.DRAFT);
            DevExamEntity exam = exam(project);
            loginWithout(Permissions.DEV_CURRICULUM_IMPORT);
            assertForbidden(() -> importQuestions(project, exam, "validate", "ESSAY,문제,,,10,1"),
                    Permissions.DEV_CURRICULUM_IMPORT);
        }

        /** 열 이름 다음에 주어진 행이 있는 csv 파일을 그 시험의 문항으로 가져온다. */
        private ImportResult importQuestions(CourseDevProjectEntity project, DevExamEntity exam, String mode,
                String... rows) {
            return devCurriculumService.importExamQuestions(project.getId(), exam.getId(),
                    fileRequest(mode, "questions.csv", HEADER + "\n" + String.join("\n", rows)));
        }
    }

    @Nested
    @DisplayName("UC-M24 개발 커리큘럼 추출")
    class Export {

        private static final String HEADER = "itemType,parentTitle,sortOrder,title,type,required,durationSec,"
                + "contentUrl,description,maxScore,timeLimitMin,passScore,maxAttempts,choices,answer,points";

        @Test
        void 모든_항목을_종류와_소속과_함께_추출한다() {
            //1. 종류마다 항목이 있는 프로젝트 준비
            CourseDevProjectEntity project = project(DevProjectStatus.DEVELOPING);
            UUID devCourseId = project.getDevCourseId();
            DevLessonEntity lesson = lesson(project);
            when(curriculumMapper.selectLessonsByDevCourseId(devCourseId)).thenReturn(List.of(lesson));
            DevAssignmentEntity assignment = assignment(project);
            when(curriculumMapper.selectAssignmentsByDevCourseId(devCourseId)).thenReturn(List.of(assignment));
            DevExamEntity exam = exam(project);
            when(curriculumMapper.selectExamsByDevCourseId(devCourseId)).thenReturn(List.of(exam));
            DevExamQuestionEntity question = question(exam, QuestionType.MULTIPLE, "[\"가\",\"나\"]", "2");
            when(curriculumMapper.selectExamQuestionsByDevCourseId(devCourseId)).thenReturn(List.of(question));
            DevSurveyEntity survey = survey(project);
            when(curriculumMapper.selectSurveysByDevCourseId(devCourseId)).thenReturn(List.of(survey));
            when(curriculumMapper.selectSurveyQuestionsByDevCourseId(devCourseId))
                    .thenReturn(List.of(question(survey, SurveyQuestionType.CHOICE, "[\"예\",\"아니오\"]")));

            //2. 형식을 선택하지 않고 추출
            ExportFile file = devCurriculumService.export(project.getId(), new DevCurriculumExportRequest());

            //3. 파일 이름이 과정 코드의 csv인지 확인
            assertThat(file.getFileName()).isEqualTo("dev-curriculum-SPRING_BASIC.csv");

            //4. 항목마다 한 행이고 문항이 소속 시험과 설문의 바로 다음에 있는지 확인
            assertThat(lines(file)).containsExactly(HEADER,
                    "LESSON,,3,1강,,,600,https://cdn.example.com/1.mp4,,,,,,,,",
                    "ASSIGNMENT,,4,과제,,false,,,과제 설명,50,,,,,,",
                    "EXAM,,5,시험,,false,,,,,30,60,3,,,",
                    "EXAM_QUESTION,시험,6,문항,MULTIPLE,,,,,,,,,가|나,2,10",
                    "SURVEY,,7,설문,,true,,,,,,,,,,",
                    "SURVEY_QUESTION,설문,8,문항,CHOICE,,,,,,,,,예|아니오,,");
        }

        @Test
        void 항목이_없으면_열_이름만_있는_파일이다() {
            //1. 상태마다 csv를 선택해 추출하면 열 이름만 있는지 확인
            // 검수 중이거나 승인된 프로젝트도 추출할 수 있다
            DevCurriculumExportRequest request = new DevCurriculumExportRequest();
            request.setFormat("csv");
            for (DevProjectStatus status : DevProjectStatus.values()) {
                assertThat(lines(devCurriculumService.export(project(status).getId(), request)))
                        .containsExactly(HEADER);
            }
        }

        @Test
        void csv가_아닌_형식이면_오류를_반환한다() {
            //1. xlsx를 선택하면 오류를 반환하는지 확인
            UUID projectId = project(DevProjectStatus.DEVELOPING).getId();
            DevCurriculumExportRequest request = new DevCurriculumExportRequest();
            request.setFormat("xlsx");
            assertViolations(() -> devCurriculumService.export(projectId, request),
                    tuple("format", CommonErrorCode.COMMON_NOT_ALLOWED_VALUE));
        }

        @Test
        void 없거나_담당하지_않는_프로젝트는_404이다() {
            //1. 없는 프로젝트와 접근 범위 밖의 프로젝트가 동일한 404인지 확인
            assertOutOfScope(projectId -> devCurriculumService.export(projectId, new DevCurriculumExportRequest()));
        }

        @Test
        void 추출_권한이_없으면_403이다() {
            //1. 조회 권한은 있고 추출 권한만 없는 사용자로 로그인하면 403인지 확인
            UUID projectId = project(DevProjectStatus.DEVELOPING).getId();
            loginWithout(Permissions.DEV_CURRICULUM_EXPORT);
            assertForbidden(() -> devCurriculumService.export(projectId, new DevCurriculumExportRequest()),
                    Permissions.DEV_CURRICULUM_EXPORT);
        }

        /** 파일의 줄. 첫 글자인 BOM은 제외한다. */
        private static List<String> lines(ExportFile file) {
            return new String(file.getContent(), StandardCharsets.UTF_8).substring(1).lines().toList();
        }
    }

    /** 저장하지 않고 모든 행이 유효하다고 응답했는지 확인한다. */
    private static void assertValidated(ImportResult result, int rows) {
        assertThat(result.getMode()).isEqualTo(ImportMode.VALIDATE);
        assertThat(result.getTotalRows()).isEqualTo(rows);
        assertThat(result.getValidRows()).isEqualTo(rows);
        assertThat(result.getErrorRows()).isZero();
        assertThat(result.getErrors()).isEmpty();
        assertThat(result.getCreatedCount()).isNull();
    }

    /**
     * 없는 프로젝트, 다른 사용자가 과정 개발자인 프로젝트, 본인이 검수자로만 지정된 프로젝트가 모두 같은 404인지 확인한다. 상태마다
     * 확인하므로 상태 오류(400)보다 404가 먼저인지도 함께 확인한다.
     */
    private void assertOutOfScope(Consumer<UUID> call) {
        UUID unknownId = UUID.randomUUID();
        assertNotFound(() -> call.accept(unknownId), "courseDevProjectId", unknownId);

        login(Roles.COURSE_DEVELOPER, PERMISSIONS);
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
        assertThatThrownBy(call).isInstanceOfSatisfying(ApiException.class, e -> {
            assertThat(e.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
            assertThat(e.getCode()).isEqualTo(CommonErrorCode.COMMON_INVALID_STATE);
            assertThat(e.getDetails()).containsEntry("courseDevProjectId", courseDevProjectId);
        });
    }

    private static void assertInvalid(ThrowingCallable call, String... paths) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ConstraintViolationException.class,
                e -> assertThat(e.getConstraintViolations()).extracting(v -> v.getPropertyPath().toString())
                        .containsExactlyInAnyOrder(paths));
    }

    private static String[] paths(String prefix, String... fields) {
        return List.of(fields).stream().map(field -> prefix + field).toArray(String[]::new);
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

    private void verifyNothingInserted() {
        verify(curriculumMapper, never()).insertLesson(any());
        verify(curriculumMapper, never()).insertAssignment(any());
        verify(curriculumMapper, never()).insertExam(any());
        verify(curriculumMapper, never()).insertExamQuestion(any());
        verify(curriculumMapper, never()).insertSurvey(any());
        verify(curriculumMapper, never()).insertSurveyQuestion(any());
    }

    private List<DevLessonEntity> savedLessons(int count) {
        ArgumentCaptor<DevLessonEntity> captor = ArgumentCaptor.forClass(DevLessonEntity.class);
        verify(curriculumMapper, times(count)).insertLesson(captor.capture());
        return captor.getAllValues();
    }

    private List<DevExamQuestionEntity> savedExamQuestions(int count) {
        ArgumentCaptor<DevExamQuestionEntity> captor = ArgumentCaptor.forClass(DevExamQuestionEntity.class);
        verify(curriculumMapper, times(count)).insertExamQuestion(captor.capture());
        return captor.getAllValues();
    }

    // 요청. 선택 값(만점, 필수 여부)은 지정하지 않는다.

    private static DevLessonCreateRequest lessonCreate() {
        DevLessonCreateRequest request = new DevLessonCreateRequest();
        request.setTitle("1강");
        request.setSortOrder(1);
        request.setDurationSec(900);
        request.setContentUrl("https://cdn.example.com/new.mp4");
        return request;
    }

    private static DevLessonUpdateRequest lessonUpdate() {
        DevLessonUpdateRequest request = new DevLessonUpdateRequest();
        request.setTitle(" 바꾼 차시 ");
        request.setSortOrder(9);
        request.setDurationSec(1_200);
        request.setContentUrl("https://cdn.example.com/changed.mp4");
        return request;
    }

    private static DevAssignmentCreateRequest assignmentCreate() {
        DevAssignmentCreateRequest request = new DevAssignmentCreateRequest();
        request.setTitle("과제");
        request.setDescription("과제 설명");
        request.setSortOrder(1);
        return request;
    }

    private static DevAssignmentUpdateRequest assignmentUpdate() {
        DevAssignmentUpdateRequest request = new DevAssignmentUpdateRequest();
        request.setTitle(" 바꾼 과제 ");
        request.setDescription("바꾼 설명");
        request.setSortOrder(9);
        return request;
    }

    private static DevExamCreateRequest examCreate() {
        DevExamCreateRequest request = new DevExamCreateRequest();
        request.setTitle("시험");
        request.setTimeLimitMin(300);
        request.setPassScore(100);
        request.setMaxAttempts(10);
        request.setSortOrder(1);
        return request;
    }

    private static DevExamUpdateRequest examUpdate() {
        DevExamUpdateRequest request = new DevExamUpdateRequest();
        request.setTitle(" 바꾼 시험 ");
        request.setTimeLimitMin(1);
        request.setPassScore(0);
        request.setMaxAttempts(1);
        request.setSortOrder(9);
        return request;
    }

    private static DevExamQuestionCreateRequest questionCreate() {
        DevExamQuestionCreateRequest request = new DevExamQuestionCreateRequest();
        request.setType(QuestionType.SHORT);
        request.setQuestion("문제");
        request.setAnswer("자바");
        request.setPoints(100);
        request.setSortOrder(1);
        return request;
    }

    private static DevExamQuestionUpdateRequest questionUpdate() {
        DevExamQuestionUpdateRequest request = new DevExamQuestionUpdateRequest();
        request.setType(QuestionType.MULTIPLE);
        request.setQuestion("바꾼 문제");
        request.setChoices(List.of("가", "나", "다"));
        request.setAnswer("3");
        request.setPoints(20);
        request.setSortOrder(9);
        return request;
    }

    private static DevSurveyCreateRequest surveyCreate() {
        DevSurveyCreateRequest request = new DevSurveyCreateRequest();
        request.setTitle("설문");
        request.setSortOrder(1);
        request.setQuestions(List.of(surveyQuestion(SurveyQuestionType.RATING, null, 1)));
        return request;
    }

    private static DevSurveyUpdateRequest surveyUpdate() {
        DevSurveyUpdateRequest request = new DevSurveyUpdateRequest();
        request.setTitle(" 바꾼 설문 ");
        request.setSortOrder(9);
        request.setQuestions(List.of(surveyQuestion(SurveyQuestionType.RATING, null, 1)));
        return request;
    }

    private static DevSurveyQuestionRequest surveyQuestion(SurveyQuestionType type, List<String> choices,
            int sortOrder) {
        DevSurveyQuestionRequest question = new DevSurveyQuestionRequest();
        question.setType(type);
        question.setQuestion("문항 " + sortOrder);
        question.setChoices(choices);
        question.setSortOrder(sortOrder);
        return question;
    }

    private static DevCurriculumImportRequest fileRequest(String mode, String fileName, String content) {
        DevCurriculumImportRequest request = new DevCurriculumImportRequest();
        request.setFile(new MockMultipartFile("file", fileName, "text/csv",
                content.getBytes(StandardCharsets.UTF_8)));
        request.setMode(mode);
        return request;
    }

    // 매퍼가 반환할 프로젝트와 항목. 항목은 모든 값을 채운다. 필수 여부는 요청의 기본값과 다르다.

    /** 과정 개발자가 현재 사용자가 아닌 프로젝트 */
    private CourseDevProjectEntity project(DevProjectStatus status) {
        CourseDevProjectEntity project = new CourseDevProjectEntity();
        project.setId(UuidV7.next());
        project.setCreatedAt(PAST);
        project.setTitle("스프링 개발");
        project.setStatus(status);
        project.setCourseDeveloperId(DEVELOPER_ID);
        project.setUpdatedAt(PAST);
        project.setDevCourseId(UUID.randomUUID());
        project.setCourseCode("SPRING_BASIC");
        when(projectMapper.selectById(project.getId())).thenReturn(project);
        return project;
    }

    private DevLessonEntity lesson(CourseDevProjectEntity project) {
        DevLessonEntity lesson = new DevLessonEntity();
        lesson.setId(UuidV7.next());
        lesson.setCreatedAt(PAST);
        lesson.setDevCourseId(project.getDevCourseId());
        lesson.setTitle("1강");
        lesson.setSortOrder(3);
        lesson.setDurationSec(600);
        lesson.setContentUrl("https://cdn.example.com/1.mp4");
        lesson.setUpdatedAt(PAST);
        when(curriculumMapper.selectLessonById(lesson.getId())).thenReturn(lesson);
        return lesson;
    }

    private DevAssignmentEntity assignment(CourseDevProjectEntity project) {
        DevAssignmentEntity assignment = new DevAssignmentEntity();
        assignment.setId(UuidV7.next());
        assignment.setCreatedAt(PAST);
        assignment.setDevCourseId(project.getDevCourseId());
        assignment.setTitle("과제");
        assignment.setDescription("과제 설명");
        assignment.setMaxScore(50);
        assignment.setRequired(false);
        assignment.setSortOrder(4);
        assignment.setUpdatedAt(PAST);
        when(curriculumMapper.selectAssignmentById(assignment.getId())).thenReturn(assignment);
        return assignment;
    }

    private DevExamEntity exam(CourseDevProjectEntity project) {
        DevExamEntity exam = new DevExamEntity();
        exam.setId(UuidV7.next());
        exam.setCreatedAt(PAST);
        exam.setDevCourseId(project.getDevCourseId());
        exam.setTitle("시험");
        exam.setTimeLimitMin(30);
        exam.setPassScore(60);
        exam.setMaxAttempts(3);
        exam.setRequired(false);
        exam.setSortOrder(5);
        exam.setUpdatedAt(PAST);
        when(curriculumMapper.selectExamById(exam.getId())).thenReturn(exam);
        return exam;
    }

    private DevExamQuestionEntity question(DevExamEntity exam, QuestionType type, String choicesJson, String answer) {
        DevExamQuestionEntity question = new DevExamQuestionEntity();
        question.setId(UuidV7.next());
        question.setCreatedAt(PAST);
        question.setDevExamId(exam.getId());
        question.setType(type);
        question.setQuestion("문항");
        question.setChoicesJson(choicesJson);
        question.setAnswer(answer);
        question.setPoints(10);
        question.setSortOrder(6);
        when(curriculumMapper.selectExamQuestionById(question.getId())).thenReturn(question);
        return question;
    }

    private DevSurveyEntity survey(CourseDevProjectEntity project) {
        DevSurveyEntity survey = new DevSurveyEntity();
        survey.setId(UuidV7.next());
        survey.setCreatedAt(PAST);
        survey.setDevCourseId(project.getDevCourseId());
        survey.setTitle("설문");
        survey.setRequired(true);
        survey.setSortOrder(7);
        survey.setUpdatedAt(PAST);
        when(curriculumMapper.selectSurveyById(survey.getId())).thenReturn(survey);
        return survey;
    }

    private static DevSurveyQuestionEntity question(DevSurveyEntity survey, SurveyQuestionType type,
            String choicesJson) {
        DevSurveyQuestionEntity question = new DevSurveyQuestionEntity();
        question.setId(UuidV7.next());
        question.setCreatedAt(PAST);
        question.setDevSurveyId(survey.getId());
        question.setType(type);
        question.setQuestion("문항");
        question.setChoicesJson(choicesJson);
        question.setSortOrder(8);
        return question;
    }

    /** 그 권한만 없는 과정 개발 관리자로 로그인한다. */
    private static void loginWithout(String permission) {
        Set<String> permissions = new HashSet<>(PERMISSIONS);
        permissions.remove(permission);
        login(Roles.COURSE_DEV_MANAGER, permissions);
    }

    /** 역할은 다룰 수 있는 범위만 정한다. */
    private static void login(String role, Set<String> permissions) {
        login(Map.of(role, permissions));
    }

    private static void login(Map<String, Set<String>> permissionsByRole) {
        CurrentUser user = new CurrentUser(CURRENT_USER_ID, "tester", List.of(), permissionsByRole);
        SecurityContextHolder.getContext().setAuthentication(AuthContextLoader.authenticationOf(user));
    }
}
