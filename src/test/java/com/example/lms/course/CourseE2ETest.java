package com.example.lms.course;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import com.example.lms.course.repository.dto.CourseType;
import com.example.lms.course.repository.dto.QuestionType;
import com.example.lms.course.repository.dto.SurveyQuestionType;
import com.example.lms.course.service.CourseService;
import com.example.lms.course.service.dto.CourseContent;
import com.example.lms.course.service.dto.CoursePublishRequest;
import com.example.lms.course.service.dto.CoursePublishResponse;
import com.example.lms.security.AuthContextLoader;
import com.example.lms.security.CurrentUser;
import com.example.lms.security.Permissions;
import com.example.lms.security.Roles;

/**
 * 과정의 기본 흐름을 API 호출부터 DB까지 이어서 확인한다. 오류를 반환하는 경우는 {@code CourseServiceTest}가 확인한다. 과정 등록
 * API는 development 모듈에 있으므로 여기서는 {@link CourseService#publish}를 직접 불러 과정을 등록한다.
 */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:lms-course-e2e;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
class CourseE2ETest {

    private static final Set<String> PERMISSIONS = Set.of(Permissions.COURSE_READ, Permissions.COURSE_UPDATE,
            Permissions.COURSE_EXPORT, Permissions.COURSE_PUBLISH, Permissions.COURSE_DEPRECATE);

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private CourseService courseService;

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void 과정을_표준_구성과_함께_조회하고_수정하고_사용_중단한다() throws Exception {
        //1. 검수자로 로그인하고 과정 등록
        Authentication reviewer = login();
        String code = randomCode();
        UUID courseId = publish(reviewer, publishRequest(code, null)).getId();

        //2. 상세에서 과정과 표준 구성이 조회되는지 확인
        mvc.perform(get("/api/v1/courses/{courseId}", courseId).with(user(reviewer)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(code))
                .andExpect(jsonPath("$.versionNo").value(1))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.defaultMinProgressRate").value(80.0))
                .andExpect(jsonPath("$.classCount").value(0))
                .andExpect(jsonPath("$.lessons[*].title").value(contains("1강", "2강")))
                .andExpect(jsonPath("$.assignments[0].title").value("과제"))
                .andExpect(jsonPath("$.exams[0].questions[0].choices").value(contains("가", "나")))
                .andExpect(jsonPath("$.exams[0].questions[0].answer").value("2"))
                .andExpect(jsonPath("$.surveys[0].questions[0].type").value("RATING"));

        //3. 메타 정보 수정
        mvc.perform(put("/api/v1/courses/{courseId}", courseId).with(user(reviewer))
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"title": "바꾼 과정명", "objective": "바꾼 교육 목표", "defaultMinProgressRate": 70}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("바꾼 과정명"));

        //4. 사용 중단
        mvc.perform(post("/api/v1/courses/{courseId}/deprecate", courseId).with(user(reviewer)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DEPRECATED"));

        //5. 변경된 내용이 조회되고 표준 구성은 그대로인지 확인
        mvc.perform(get("/api/v1/courses/{courseId}", courseId).with(user(reviewer)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("바꾼 과정명"))
                .andExpect(jsonPath("$.objective").value("바꾼 교육 목표"))
                .andExpect(jsonPath("$.defaultMinProgressRate").value(70.0))
                .andExpect(jsonPath("$.status").value("DEPRECATED"))
                .andExpect(jsonPath("$.lessons[*].title").value(contains("1강", "2강")));
    }

    @Test
    void 개정하여_등록한_새_버전과_사용_중단된_이전_버전을_목록에서_조회하고_추출한다() throws Exception {
        //1. 과정을 등록하고, 이전 버전을 사용 중단하며 개정
        Authentication reviewer = login();
        String code = randomCode();
        UUID version1 = publish(reviewer, publishRequest(code, null)).getId();
        CoursePublishRequest request = publishRequest(code, version1);
        request.setDeprecatePrevious(true);
        CoursePublishResponse version2 = publish(reviewer, request);
        assertThat(version2.getVersionNo()).isEqualTo(2);

        //2. 목록에 두 버전이 상태와 함께 버전의 역순으로 조회되는지 확인
        mvc.perform(get("/api/v1/courses").param("code", code).param("sort", "versionNo,desc").with(user(reviewer)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].id").value(contains(version2.getId().toString(), version1.toString())))
                .andExpect(jsonPath("$.items[*].status").value(contains("ACTIVE", "DEPRECATED")))
                .andExpect(jsonPath("$.totalElements").value(2));

        //3. 사용 중인 과정만 첨부 파일로 추출되는지 확인
        String csv = mvc.perform(get("/api/v1/courses/export").param("code", code).param("status", "ACTIVE")
                        .with(user(reviewer)))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, startsWith("attachment")))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, containsString("courses.csv")))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(csv.lines()).hasSize(2);
        assertThat(csv.lines().toList().get(1)).startsWith(version2.getId() + "," + code + ",2,스프링 기초,ACTIVE,");
    }

    /** 과정을 등록한다. Service를 직접 부르므로 현재 사용자를 직접 넣는다. */
    private CoursePublishResponse publish(Authentication user, CoursePublishRequest request) {
        SecurityContextHolder.getContext().setAuthentication(user);
        try {
            return courseService.publish(request);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private CoursePublishRequest publishRequest(String code, UUID targetCourseId) {
        CoursePublishRequest request = new CoursePublishRequest();
        request.setCourseDevProjectId(insertProject(targetCourseId));
        request.setTargetCourseId(targetCourseId);
        request.setContent(content(code));
        return request;
    }

    /** 차시 2, 과제 1, 시험 1(문항 1), 설문 1(문항 1)이 있는 등록 내용 */
    private static CourseContent content(String code) {
        CourseContent content = new CourseContent();
        content.setCode(code);
        content.setTitle("스프링 기초");
        content.setCourseType(CourseType.GENERAL);
        // 정렬 순서대로 조회되는지 확인하려고 순서를 뒤바꿔 넣는다
        content.setLessons(List.of(lesson("2강", 2), lesson("1강", 1)));

        CourseContent.Assignment assignment = new CourseContent.Assignment();
        assignment.setTitle("과제");
        assignment.setDescription("과제 설명");
        assignment.setMaxScore(100);
        assignment.setSortOrder(1);
        content.setAssignments(List.of(assignment));

        CourseContent.ExamQuestion question = new CourseContent.ExamQuestion();
        question.setType(QuestionType.MULTIPLE);
        question.setQuestion("문항");
        question.setChoices(List.of("가", "나"));
        question.setAnswer("2");
        question.setPoints(10);
        question.setSortOrder(1);
        CourseContent.Exam exam = new CourseContent.Exam();
        exam.setTitle("시험");
        exam.setTimeLimitMin(30);
        exam.setPassScore(60);
        exam.setMaxAttempts(1);
        exam.setSortOrder(1);
        exam.setQuestions(List.of(question));
        content.setExams(List.of(exam));

        CourseContent.SurveyQuestion surveyQuestion = new CourseContent.SurveyQuestion();
        surveyQuestion.setType(SurveyQuestionType.RATING);
        surveyQuestion.setQuestion("만족도");
        surveyQuestion.setSortOrder(1);
        CourseContent.Survey survey = new CourseContent.Survey();
        survey.setTitle("설문");
        survey.setSortOrder(1);
        survey.setQuestions(List.of(surveyQuestion));
        content.setSurveys(List.of(survey));
        return content;
    }

    private static CourseContent.Lesson lesson(String title, int sortOrder) {
        CourseContent.Lesson lesson = new CourseContent.Lesson();
        lesson.setTitle(title);
        lesson.setSortOrder(sortOrder);
        lesson.setDurationSec(600);
        return lesson;
    }

    private UUID insertProject(UUID targetCourseId) {
        UUID projectId = UUID.randomUUID();
        jdbc.update("INSERT INTO COURSE_DEV_PROJECT (ID, TITLE, TARGET_COURSE_ID, STATUS) VALUES (?, '스프링 기초 개발', ?, 'APPROVED')",
                projectId, targetCourseId);
        return projectId;
    }

    private static String randomCode() {
        return "C_" + UUID.randomUUID();
    }

    /** 과정의 권한을 모두 가진 검수자 */
    private Authentication login() {
        UUID userId = UUID.randomUUID();
        jdbc.update("INSERT INTO USERS (ID, EMAIL, PASSWORD_HASH, NAME) VALUES (?, ?, '-', '김검수')", userId,
                userId + "@example.com");
        return AuthContextLoader.authenticationOf(new CurrentUser(userId, "tester", List.of(),
                Map.of(Roles.COURSE_DEV_MANAGER, PERMISSIONS)));
    }

    private static RequestPostProcessor user(Authentication user) {
        return authentication(user);
    }
}
