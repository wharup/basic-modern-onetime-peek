package com.example.lms.development;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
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

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import com.example.lms.identity.common.PermissionCatalog;
import com.example.lms.identity.common.PermissionCatalog.RoleDefinition;
import com.example.lms.security.AuthContextLoader;
import com.example.lms.security.CurrentUser;
import com.example.lms.security.Roles;
import com.jayway.jsonpath.JsonPath;

/**
 * 개발 프로젝트와 개발 커리큘럼의 기본 흐름을 API 호출부터 DB까지 이어서 확인한다. 오류를 반환하는 경우는
 * {@code CourseDevProjectServiceTest}와 {@code DevCurriculumServiceTest}가 확인한다. 사용자는 시드의 과정 개발자와 과정 개발
 * 관리자이고 권한은 기본 역할의 권한이다.
 */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:lms-development-e2e;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
class CourseDevProjectE2ETest {

    private static final String PROJECTS = "/api/v1/course-dev-projects";
    private static final String PROJECT = PROJECTS + "/{courseDevProjectId}";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    private UUID developerId;
    private UUID reviewerId;
    private RequestPostProcessor developer;
    private RequestPostProcessor reviewer;

    @BeforeEach
    void 과정_개발자와_검수자가_있다() {
        developerId = userId("developer@example.com");
        reviewerId = userId("devmanager@example.com");
        developer = user(developerId, Roles.COURSE_DEVELOPER);
        reviewer = user(reviewerId, Roles.COURSE_DEV_MANAGER);
    }

    @Test
    void 프로젝트를_생성하고_설계하여_검수를_거쳐_과정으로_등록한다() throws Exception {
        //1. 과정 개발자가 프로젝트를 생성하고 관리자가 검수자를 지정
        String code = randomCode();
        String projectId = create(code, null);
        mvc.perform(json(put(PROJECT + "/assignees", projectId), """
                        {"courseDeveloperId": "%s", "reviewerId": "%s"}
                        """.formatted(developerId, reviewerId)).with(reviewer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.courseDeveloper.name").value("과정개발자"))
                .andExpect(jsonPath("$.reviewer.name").value("개발관리자"));

        //2. 종류마다 항목 등록
        register(projectId, "dev-lessons", """
                {"title": "2강", "sortOrder": 2, "durationSec": 900}
                """, "$.devLessonId");
        register(projectId, "dev-lessons", """
                {"title": "1강", "sortOrder": 1, "durationSec": 600, "contentUrl": "https://cdn.example.com/1.mp4"}
                """, "$.devLessonId");
        register(projectId, "dev-assignments", """
                {"title": "과제", "description": "과제 설명", "sortOrder": 1}
                """, "$.devAssignmentId");
        String examId = register(projectId, "dev-exams", """
                {"title": "시험", "timeLimitMin": 30, "passScore": 60, "maxAttempts": 2, "sortOrder": 1}
                """, "$.devExamId");
        register(projectId, "dev-exams/" + examId + "/dev-exam-questions", """
                {"type": "MULTIPLE", "question": "문항", "choices": ["가", "나"], "answer": "2", "points": 10,
                 "sortOrder": 1}
                """, "$.devExamQuestionId");
        register(projectId, "dev-surveys", """
                {"title": "설문", "sortOrder": 1,
                 "questions": [{"type": "RATING", "question": "만족도", "sortOrder": 1}]}
                """, "$.devSurveyId");

        //3. 상세에 건수와 총 재생 시간이 집계되고 개발 중으로 전환되었는지 확인
        mvc.perform(get(PROJECT, projectId).with(developer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DEVELOPING"))
                .andExpect(jsonPath("$.course.code").value(code))
                .andExpect(jsonPath("$.course.courseType").value("CERTIFICATION"))
                .andExpect(jsonPath("$.counts.lessons").value(2))
                .andExpect(jsonPath("$.counts.assignments").value(1))
                .andExpect(jsonPath("$.counts.exams").value(1))
                .andExpect(jsonPath("$.counts.examQuestions").value(1))
                .andExpect(jsonPath("$.counts.surveys").value(1))
                .andExpect(jsonPath("$.counts.surveyQuestions").value(1))
                .andExpect(jsonPath("$.totalDurationSec").value(1_500));

        //4. 과정 개발자가 검수를 요청하고 검수자가 커리큘럼을 조회한 뒤 승인
        mvc.perform(post(PROJECT + "/submit", projectId).with(developer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REVIEWING"));
        mvc.perform(get(PROJECT + "/curriculum", projectId).with(reviewer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lessons[*].title").value(contains("1강", "2강")))
                .andExpect(jsonPath("$.exams[0].questions[0].choices").value(contains("가", "나")))
                .andExpect(jsonPath("$.surveys[0].questions[0].type").value("RATING"));
        mvc.perform(json(post(PROJECT + "/approve", projectId), "{}").with(reviewer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));

        //5. 과정으로 등록하면 버전 1의 과정에 과정 종류와 표준 구성이 복제되는지 확인
        String courseId = publish(projectId, 1);
        mvc.perform(get("/api/v1/courses/{courseId}", courseId).with(reviewer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(code))
                .andExpect(jsonPath("$.courseType").value("CERTIFICATION"))
                .andExpect(jsonPath("$.lessons[*].title").value(contains("1강", "2강")))
                .andExpect(jsonPath("$.exams[0].questions[0].answer").value("2"));

        //6. 승인된 프로젝트의 목록에 등록한 과정과 함께 조회되는지 확인
        mvc.perform(get(PROJECTS).param("keyword", code).param("status", "APPROVED").param("mine", "true")
                        .with(developer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].id").value(contains(projectId)))
                .andExpect(jsonPath("$.items[0].publishedCourseId").value(courseId));
    }

    @Test
    void 등록한_과정을_개정하면_표준_구성이_복사되고_반려된_뒤_수정하여_새_버전으로_등록한다() throws Exception {
        //1. 차시와 시험이 있는 프로젝트를 과정으로 등록
        String code = randomCode();
        String firstId = create(code, null);
        register(firstId, "dev-lessons", """
                {"title": "1강", "sortOrder": 1, "durationSec": 600}
                """, "$.devLessonId");
        String examId = register(firstId, "dev-exams", """
                {"title": "시험", "timeLimitMin": 30, "passScore": 60, "maxAttempts": 2, "sortOrder": 1}
                """, "$.devExamId");
        register(firstId, "dev-exams/" + examId + "/dev-exam-questions", """
                {"type": "SHORT", "question": "문항", "answer": "자바", "points": 10, "sortOrder": 1}
                """, "$.devExamQuestionId");
        submit(firstId);
        approve(firstId);
        String courseId = publish(firstId, 1);

        //2. 개정 프로젝트를 생성하면 표준 구성이 복사되는지 확인
        String revisionId = create(code, courseId);
        String curriculum = mvc.perform(get(PROJECT + "/curriculum", revisionId).with(developer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lessons[*].title").value(contains("1강")))
                .andExpect(jsonPath("$.exams[0].questions[0].answer").value("자바"))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        //3. 검수를 요청하고 반려
        submit(revisionId);
        mvc.perform(json(post(PROJECT + "/reject", revisionId), """
                        {"reason": "차시명을 보완해야 한다"}
                        """).with(reviewer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"));

        //4. 복사된 차시를 수정하면 다시 개발 중이 되는지 확인
        mvc.perform(json(put(PROJECT + "/dev-lessons/{devLessonId}", revisionId,
                        JsonPath.<String>read(curriculum, "$.lessons[0].id")), """
                        {"title": "바꾼 1강", "sortOrder": 1, "durationSec": 700}
                        """).with(developer))
                .andExpect(status().isOk());
        mvc.perform(get(PROJECT, revisionId).with(developer))
                .andExpect(jsonPath("$.status").value("DEVELOPING"))
                .andExpect(jsonPath("$.targetCourseId").value(courseId));

        //5. 다시 검수를 거쳐 버전 2로 등록되고 이전 버전의 차시는 그대로인지 확인
        submit(revisionId);
        approve(revisionId);
        String revisedCourseId = publish(revisionId, 2);
        assertLessonTitle(revisedCourseId, "바꾼 1강");
        assertLessonTitle(courseId, "1강");
    }

    @Test
    void 파일로_차시와_문항을_등록하고_커리큘럼을_추출한_뒤_프로젝트를_삭제한다() throws Exception {
        //1. 과제, 시험, 설문이 있는 프로젝트 생성
        String code = randomCode();
        String projectId = create(code, null);
        String examId = register(projectId, "dev-exams", """
                {"title": "시험", "timeLimitMin": 30, "passScore": 60, "maxAttempts": 2, "sortOrder": 1}
                """, "$.devExamId");
        register(projectId, "dev-assignments", """
                {"title": "과제", "description": "과제 설명", "sortOrder": 1}
                """, "$.devAssignmentId");
        register(projectId, "dev-surveys", """
                {"title": "설문", "sortOrder": 1,
                 "questions": [{"type": "CHOICE", "question": "만족도", "choices": ["예", "아니오"], "sortOrder": 1}]}
                """, "$.devSurveyId");

        //2. 차시 파일을 검증한 뒤 저장
        MockMultipartFile lessons = csv("""
                title,sortOrder,durationSec,contentUrl
                1강,1,600,https://cdn.example.com/1.mp4
                2강,2,900,
                """);
        mvc.perform(multipart(PROJECT + "/dev-lessons/import", projectId).file(lessons).with(developer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mode").value("validate"))
                .andExpect(jsonPath("$.validRows").value(2));
        mvc.perform(multipart(PROJECT + "/dev-lessons/import", projectId).file(lessons).param("mode", "commit")
                        .with(developer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.createdCount").value(2));

        //3. 시험 문항 파일 저장
        mvc.perform(multipart(PROJECT + "/dev-exams/{devExamId}/dev-exam-questions/import", projectId, examId)
                        .file(csv("""
                                type,question,choices,answer,points,sortOrder
                                MULTIPLE,문항,가|나,2,10,1
                                """)).param("mode", "commit").with(developer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.createdCount").value(1));

        //4. 관리자가 추출한 파일에 저장한 항목이 있는지 확인
        String exported = mvc.perform(get(PROJECT + "/export", projectId).with(reviewer))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION,
                        containsString("dev-curriculum-" + code + ".csv")))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(exported.lines()).hasSize(8);
        assertThat(exported).contains("LESSON,,1,1강,", "LESSON,,2,2강,", "ASSIGNMENT,,1,과제,",
                "EXAM,,1,시험,", "EXAM_QUESTION,시험,1,문항,MULTIPLE,", "SURVEY,,1,설문,",
                "SURVEY_QUESTION,설문,1,만족도,CHOICE,");

        //5. 관리자가 프로젝트를 삭제하면 개발과정과 항목까지 모두 삭제되는지 확인
        mvc.perform(delete(PROJECT, projectId).with(reviewer)).andExpect(status().isNoContent());
        mvc.perform(get(PROJECT, projectId).with(reviewer)).andExpect(status().isNotFound());
        assertThat(count("SELECT COUNT(*) FROM DEV_COURSE WHERE CODE = ?", code)).isZero();
        assertThat(count("SELECT COUNT(*) FROM DEV_EXAM_QUESTION WHERE DEV_EXAM_ID = ?", UUID.fromString(examId)))
                .isZero();
    }

    /** 과정 개발자가 프로젝트를 생성한다. 개정할 과정의 ID가 null이면 신규 개발이다. */
    private String create(String code, String targetCourseId) throws Exception {
        String target = targetCourseId == null ? "null" : "\"" + targetCourseId + "\"";
        String response = mvc.perform(json(post(PROJECTS), """
                        {"title": "스프링 기초 개발", "targetCourseId": %s,
                         "course": {"code": "%s", "title": "스프링 기초", "objective": "교육 목표",
                                    "courseType": "CERTIFICATION"}}
                        """.formatted(target, code)).with(developer))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.courseDeveloper.userId").value(developerId.toString()))
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(response, "$.id");
    }

    /** 과정 개발자가 항목을 등록하고 응답에서 그 항목의 ID를 읽는다. */
    private String register(String projectId, String path, String body, String idPath) throws Exception {
        String response = mvc.perform(json(post(PROJECTS + "/" + projectId + "/" + path), body).with(developer))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(response, idPath);
    }

    private void submit(String projectId) throws Exception {
        mvc.perform(post(PROJECT + "/submit", projectId).with(developer)).andExpect(status().isOk());
    }

    private void approve(String projectId) throws Exception {
        mvc.perform(json(post(PROJECT + "/approve", projectId), "{}").with(reviewer)).andExpect(status().isOk());
    }

    /** 과정으로 등록하고 그 과정의 ID를 읽는다. */
    private String publish(String projectId, int versionNo) throws Exception {
        ResultActions result = mvc.perform(json(post(PROJECT + "/publish-course", projectId), "{}").with(reviewer))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.versionNo").value(versionNo));
        return JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.id");
    }

    private void assertLessonTitle(String courseId, String title) throws Exception {
        mvc.perform(get("/api/v1/courses/{courseId}", courseId).with(reviewer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lessons[*].title").value(contains(title)));
    }

    private Integer count(String sql, Object value) {
        return jdbc.queryForObject(sql, Integer.class, value);
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private static MockMultipartFile csv(String content) {
        return new MockMultipartFile("file", "import.csv", "text/csv", content.getBytes(StandardCharsets.UTF_8));
    }

    /** 과정 코드는 영문 대문자, 숫자, 밑줄로 이루어진다. */
    private static String randomCode() {
        return "C_" + UUID.randomUUID().toString().replace('-', '_').toUpperCase();
    }

    private UUID userId(String email) {
        return jdbc.queryForObject("SELECT ID FROM USERS WHERE EMAIL = ?", UUID.class, email);
    }

    /** 기본 역할의 권한을 그대로 가진 사용자 */
    private static RequestPostProcessor user(UUID userId, String role) {
        List<String> permissions = PermissionCatalog.ROLES.stream().filter(r -> r.getCode().equals(role))
                .findFirst().map(RoleDefinition::getPermissions).orElseThrow();
        return authentication(AuthContextLoader.authenticationOf(
                new CurrentUser(userId, "tester", List.of(), Map.of(role, Set.copyOf(permissions)))));
    }
}
