package com.example.lms.learning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import com.example.lms.identity.common.PermissionCatalog;
import com.example.lms.identity.common.PermissionCatalog.RoleDefinition;
import com.example.lms.security.AuthContextLoader;
import com.example.lms.security.CurrentUser;
import com.example.lms.security.Roles;
import com.jayway.jsonpath.JsonPath;

/**
 * 과제 제출과 채점의 기본 흐름을 API 호출부터 DB와 파일 저장까지 이어서 확인한다. 오류를 반환하는 경우는
 * {@code SubmissionServiceTest}가 확인한다. 사용자는 기본 데이터의 강사와 학습자이고 권한은 기본 역할의 권한이다. 첨부 파일은
 * build 폴더에 저장한다.
 */
@SpringBootTest(properties = { "app.upload-dir=build/test-uploads",
        "spring.datasource.url=jdbc:h2:mem:lms-submission-e2e;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1" })
@AutoConfigureMockMvc
class SubmissionE2ETest {

    private static final String SUBMISSIONS = "/api/v1/assignments/{assignmentId}/submissions";
    private static final String SUBMISSION = SUBMISSIONS + "/{submissionId}";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Value("${app.upload-dir}")
    private Path uploadDir;

    private RequestPostProcessor instructor;
    private RequestPostProcessor learner;
    private UUID enrollmentId;
    private UUID assignmentId;

    @BeforeEach
    void 강사가_담당하는_차수를_수강_중인_학습자와_과제가_있다() {
        UUID instructorId = userId("instructor@example.com");
        UUID learnerId = userId("learner1@example.com");
        instructor = user(instructorId, Roles.COURSE_INSTRUCTOR);
        learner = user(learnerId, Roles.LEARNER);
        UUID classId = insertClass();
        jdbc.update("INSERT INTO CLASS_STAFF (CLASS_ID, USER_ID, STAFF_ROLE) VALUES (?, ?, 'INSTRUCTOR')", classId,
                instructorId);
        enrollmentId = UUID.randomUUID();
        jdbc.update("INSERT INTO ENROLLMENT (ID, CLASS_ID, USER_ID, STATUS) VALUES (?, ?, ?, 'ENROLLED')",
                enrollmentId, classId, learnerId);
        assignmentId = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO ASSIGNMENT (ID, CLASS_ID, TITLE, DESCRIPTION, DUE_AT, MAX_SCORE)
                VALUES (?, ?, '과제', '설명', '2099-03-31 14:59:59+00', 100)
                """, assignmentId, classId);
    }

    @Test
    void 파일로_제출한_과제를_반려하면_재제출하고_이전_제출물이_이력에_남는다() throws Exception {
        //1. 학습자가 내용과 파일로 제출
        MockMultipartFile report = new MockMultipartFile("file", "보고서.pdf", "application/pdf",
                "보고서 내용".getBytes(StandardCharsets.UTF_8));
        String response = mvc.perform(multipart(SUBMISSIONS, assignmentId).file(report)
                        .param("enrollmentId", enrollmentId.toString()).param("content", "첫 제출").with(learner))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("SUBMITTED"))
                .andReturn().getResponse().getContentAsString();
        String submissionId = JsonPath.read(response, "$.submissionId");

        //2. 제출물이 조회되고 첨부 파일이 응답의 경로에 저장되었는지 확인
        String submission = mvc.perform(get(SUBMISSION, assignmentId, submissionId).with(learner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").value("첫 제출"))
                .andExpect(jsonPath("$.fileName").value("보고서.pdf"))
                .andExpect(jsonPath("$.versionNo").value(1))
                .andReturn().getResponse().getContentAsString();
        String fileUrl = JsonPath.read(submission, "$.fileUrl");
        assertThat(uploadDir.resolve(fileUrl)).hasContent("보고서 내용");

        //3. 강사가 반려하고 학습자가 내용만으로 재제출
        grade(submissionId, """
                {"score": 10, "feedback": "근거를 보충한다", "status": "REJECTED"}
                """).andExpect(jsonPath("$.status").value("REJECTED"));
        mvc.perform(multipart(HttpMethod.PUT, SUBMISSION, assignmentId, submissionId).param("content", "다시 제출")
                        .with(learner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").value("다시 제출"))
                .andExpect(jsonPath("$.fileUrl").isEmpty())
                .andExpect(jsonPath("$.status").value("SUBMITTED"))
                .andExpect(jsonPath("$.score").isEmpty())
                .andExpect(jsonPath("$.versionNo").value(2));

        //4. 반려된 제출물이 이력에 남고 첨부 파일도 그대로인지 확인
        mvc.perform(get(SUBMISSION + "/submission-histories", assignmentId, submissionId).with(learner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].versionNo").value(1))
                .andExpect(jsonPath("$.items[0].content").value("첫 제출"))
                .andExpect(jsonPath("$.items[0].fileUrl").value(fileUrl))
                .andExpect(jsonPath("$.items[0].score").value(10))
                .andExpect(jsonPath("$.items[0].feedback").value("근거를 보충한다"))
                .andExpect(jsonPath("$.items[0].status").value("REJECTED"));
        assertThat(uploadDir.resolve(fileUrl)).exists();
    }

    @Test
    void 강사가_채점할_제출물을_찾아_채점하고_성적을_추출한다() throws Exception {
        //1. 학습자가 내용만으로 제출
        String response = mvc.perform(multipart(SUBMISSIONS, assignmentId)
                        .param("enrollmentId", enrollmentId.toString()).param("content", "제출 내용").with(learner))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String submissionId = JsonPath.read(response, "$.submissionId");

        //2. 강사가 채점 전인 제출물을 조회하고 채점
        mvc.perform(get(SUBMISSIONS, assignmentId).param("status", "SUBMITTED").with(instructor))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].submissionId").value(submissionId))
                .andExpect(jsonPath("$.items[0].userName").value("학습자일"));
        grade(submissionId, """
                {"score": 90, "feedback": "잘했다"}
                """).andExpect(jsonPath("$.status").value("GRADED"));

        //3. 학습자의 과제 목록에 상태와 점수가 조회되는지 확인
        UUID classId = jdbc.queryForObject("SELECT CLASS_ID FROM ASSIGNMENT WHERE ID = ?", UUID.class, assignmentId);
        mvc.perform(get("/api/v1/classes/{classId}/assignments", classId).with(learner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].mySubmission.submissionId").value(submissionId))
                .andExpect(jsonPath("$[0].mySubmission.status").value("GRADED"))
                .andExpect(jsonPath("$[0].mySubmission.score").value(90));

        //4. 강사가 성적을 첨부 파일로 추출하는지 확인
        String csv = mvc.perform(get(SUBMISSIONS + "/export", assignmentId).with(instructor))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, containsString("submissions.csv")))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(csv.lines()).hasSize(2);
        assertThat(csv.lines().toList().get(1))
                .startsWith(submissionId + "," + enrollmentId + ",학습자일,GRADED,90,1,");
    }

    private ResultActions grade(String submissionId, String body) throws Exception {
        return mvc.perform(post(SUBMISSION + "/grade", assignmentId, submissionId).with(instructor)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk());
    }

    private UUID insertClass() {
        UUID courseId = UUID.randomUUID();
        jdbc.update("INSERT INTO COURSE (ID, CODE, TITLE) VALUES (?, ?, '스프링 기초')", courseId, "C_" + courseId);
        UUID classId = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO CLASS (ID, COURSE_ID, COHORT_NAME, TITLE, STATUS, APPLY_START_AT, APPLY_END_AT, CAPACITY, START_DATE, END_DATE)
                VALUES (?, ?, '1기', '스프링 기초', 'OPEN', '2026-01-01 00:00:00+00', '2099-01-31 00:00:00+00', 10, '2026-02-01', '2099-03-31')
                """, classId, courseId);
        return classId;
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
