package com.example.lms.survey;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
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

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import com.example.lms.classes.common.ClassPermissions;
import com.example.lms.security.AuthContextLoader;
import com.example.lms.security.CurrentUser;
import com.example.lms.security.Roles;
import com.example.lms.survey.common.SurveyPermissions;
import com.example.lms.survey.common.SurveyResponsePermissions;
import com.jayway.jsonpath.JsonPath;

/**
 * 설문의 기본 흐름을 API 호출부터 DB까지 이어서 확인한다. 사용자마다 기본 역할의 권한만 준다. 오류를 반환하는 경우는
 * {@code SurveyServiceTest}와 {@code SurveyResponseServiceTest}가 확인한다.
 */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:lms-survey-e2e;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
class SurveyE2ETest {

    private static final Set<String> LEARNER_PERMISSIONS = Set.of(ClassPermissions.READ, SurveyPermissions.READ,
            SurveyResponsePermissions.CREATE);
    private static final Set<String> OPERATOR_PERMISSIONS = Set.of(ClassPermissions.READ, SurveyPermissions.READ,
            SurveyPermissions.CREATE, SurveyPermissions.UPDATE, SurveyPermissions.DELETE,
            SurveyResponsePermissions.READ, SurveyResponsePermissions.EXPORT);

    /** 설문 관리자에게는 차수 조회 권한이 없다. */
    private static final Set<String> MANAGER_PERMISSIONS = Set.of(SurveyPermissions.READ, SurveyPermissions.CREATE,
            SurveyPermissions.UPDATE, SurveyPermissions.DELETE, SurveyResponsePermissions.READ,
            SurveyResponsePermissions.EXPORT);

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void 운영자가_등록한_설문에_학습자가_응답하고_운영자가_집계를_조회하고_추출한다() throws Exception {
        //1. 운영자가 지정된 차수와 그 차수를 수강 중인 학습자 2명 준비
        UUID classId = insertClass();
        RequestPostProcessor operator = operatorOf(classId);
        UUID firstUserId = insertUser("김학습");
        UUID secondUserId = insertUser("이학습");
        UUID firstEnrollmentId = insertEnrollment(classId, firstUserId);
        UUID secondEnrollmentId = insertEnrollment(classId, secondUserId);
        RequestPostProcessor first = login(firstUserId, Roles.LEARNER, LEARNER_PERMISSIONS);
        RequestPostProcessor second = login(secondUserId, Roles.LEARNER, LEARNER_PERMISSIONS);

        //2. 운영자가 필수 설문 등록
        String surveyId = create(operator, classId, "만족도 조사", """
                {"type": "TEXT", "question": "의견", "sortOrder": 3},
                {"type": "RATING", "question": "만족도", "sortOrder": 1},
                {"type": "CHOICE", "question": "좋았던 점", "choices": ["실습", "강의"], "sortOrder": 2}
                """);

        //3. 학습자가 목록과 문항을 조회
        assertSubmitted(first, classId, 0, false);
        String questions = mvc.perform(get("/api/v1/surveys/{surveyId}/survey-questions", surveyId).with(first))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].type").value(contains("RATING", "CHOICE", "TEXT")))
                .andExpect(jsonPath("$[1].choices").value(contains("실습", "강의")))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        List<String> questionIds = JsonPath.read(questions, "$[*].id");

        //4. 두 학습자가 응답을 제출하면 본인의 제출 여부와 응답 수가 변경되는지 확인
        submit(first, surveyId, firstEnrollmentId, questionIds, 5, "실습", "좋았습니다");
        assertSubmitted(first, classId, 1, true);
        assertSubmitted(second, classId, 1, false);
        submit(second, surveyId, secondEnrollmentId, questionIds, 4, "실습", "길었습니다");

        //5. 운영자가 집계 조회
        String summary = mvc.perform(get("/api/v1/surveys/{surveyId}/survey-responses/summary", surveyId)
                        .with(operator))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.responseCount").value(2))
                .andExpect(jsonPath("$.questions[*].surveyQuestionId").value(questionIds))
                .andExpect(jsonPath("$.questions[0].average").value(4.5))
                .andExpect(jsonPath("$.questions[0].distribution['4']").value(1))
                .andExpect(jsonPath("$.questions[0].distribution['5']").value(1))
                .andExpect(jsonPath("$.questions[1].distribution['실습']").value(2))
                .andExpect(jsonPath("$.questions[2].textAnswers").value(contains("길었습니다", "좋았습니다")))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        //6. 집계를 첨부 파일로 추출
        String csv = mvc.perform(get("/api/v1/surveys/{surveyId}/survey-responses/summary/export", surveyId)
                        .with(operator))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, startsWith("attachment")))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, containsString("survey-summary.csv")))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(csv.substring(1).lines()).containsExactly("questionOrder,type,question,value,count",
                "1,RATING,만족도,average,4.5", "1,RATING,만족도,4,1", "1,RATING,만족도,5,1", "2,CHOICE,좋았던 점,실습,2",
                "3,TEXT,의견,길었습니다,1", "3,TEXT,의견,좋았습니다,1");

        //7. 집계에 정해진 항목만 있고 응답자를 식별할 수 있는 값은 없는지 확인
        assertThat(JsonPath.<Map<String, Object>>read(summary, "$")).containsOnlyKeys("responseCount", "questions");
        assertThat(JsonPath.<Map<String, Object>>read(summary, "$.questions[0]")).containsOnlyKeys(
                "surveyQuestionId", "type", "average", "distribution", "textAnswers");
        for (String identifier : List.of(firstUserId.toString(), firstEnrollmentId.toString(), "김학습",
                responseId(firstEnrollmentId))) {
            assertThat(summary).doesNotContain(identifier);
            assertThat(csv).doesNotContain(identifier);
        }
    }

    @Test
    void 설문_관리자가_담당하지_않는_차수의_설문을_등록하고_수정하고_삭제한다() throws Exception {
        //1. 설문 관리자가 담당하지 않는 차수에 설문 등록
        UUID classId = insertClass();
        RequestPostProcessor manager = login(insertUser("박관리"), Roles.SURVEY_MANAGER, MANAGER_PERMISSIONS);
        String surveyId = create(manager, classId, "만족도 조사", """
                {"type": "RATING", "question": "만족도", "sortOrder": 1}
                """);

        //2. 제목, 필수 여부, 문항 수정. 필수 여부가 누락된 경우 false가 된다
        mvc.perform(put("/api/v1/surveys/{surveyId}", surveyId).with(manager)
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"title": "수정한 제목", "openAt": "2026-03-10T09:00:00+09:00", "closeAt": "2026-03-31T18:00:00+09:00",
                                 "questions": [{"type": "TEXT", "question": "의견", "sortOrder": 1}, {"type": "RATING", "question": "만족도", "sortOrder": 2}]}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("수정한 제목"))
                .andExpect(jsonPath("$.required").value(false))
                .andExpect(jsonPath("$.openAt").value("2026-03-10T00:00:00Z"))
                .andExpect(jsonPath("$.questions[*].question").value(contains("의견", "만족도")));

        //3. 수정한 내용이 목록에서 조회되는지 확인
        mvc.perform(get("/api/v1/classes/{classId}/surveys", classId).with(manager))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].title").value(contains("수정한 제목")));

        //4. 삭제하면 목록에서 조회되지 않는지 확인
        mvc.perform(delete("/api/v1/surveys/{surveyId}", surveyId).with(manager)).andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/classes/{classId}/surveys", classId).with(manager))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());
    }

    /** 지금이 응답 기간인 필수 설문을 등록하고 그 ID를 반환한다. */
    private String create(RequestPostProcessor user, UUID classId, String title, String questions) throws Exception {
        String response = mvc.perform(post("/api/v1/classes/{classId}/surveys", classId).with(user)
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"title": "%s", "required": true, "openAt": "2000-01-01T00:00:00Z", "closeAt": "2999-12-31T00:00:00Z", "questions": [%s]}
                                """.formatted(title, questions)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(response, "$.surveyId");
    }

    private void submit(RequestPostProcessor user, String surveyId, UUID enrollmentId, List<String> questionIds,
            int rating, String choice, String text) throws Exception {
        mvc.perform(post("/api/v1/surveys/{surveyId}/survey-responses", surveyId).with(user)
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"enrollmentId": "%s", "answers": [
                                 {"surveyQuestionId": "%s", "ratingValue": %d},
                                 {"surveyQuestionId": "%s", "textValue": "%s"},
                                 {"surveyQuestionId": "%s", "textValue": "%s"}]}
                                """.formatted(enrollmentId, questionIds.get(0), rating, questionIds.get(1), choice,
                                questionIds.get(2), text)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.surveyResponseId").isNotEmpty())
                .andExpect(jsonPath("$.submittedAt").isNotEmpty());
    }

    private void assertSubmitted(RequestPostProcessor user, UUID classId, int responseCount, boolean submitted)
            throws Exception {
        mvc.perform(get("/api/v1/classes/{classId}/surveys", classId).with(user))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].title").value(contains("만족도 조사")))
                .andExpect(jsonPath("$[0].responseCount").value(responseCount))
                .andExpect(jsonPath("$[0].submitted").value(submitted));
    }

    private String responseId(UUID enrollmentId) {
        return jdbc.queryForObject("SELECT ID FROM SURVEY_RESPONSE WHERE ENROLLMENT_ID = ?", UUID.class, enrollmentId)
                .toString();
    }

    private RequestPostProcessor operatorOf(UUID classId) {
        UUID userId = insertUser("최운영");
        jdbc.update("INSERT INTO CLASS_STAFF (CLASS_ID, USER_ID, STAFF_ROLE) VALUES (?, ?, 'OPERATOR')", classId, userId);
        return login(userId, Roles.COURSE_OPERATOR, OPERATOR_PERMISSIONS);
    }

    private UUID insertUser(String name) {
        UUID userId = UUID.randomUUID();
        jdbc.update("INSERT INTO USERS (ID, EMAIL, PASSWORD_HASH, NAME) VALUES (?, ?, '-', ?)", userId,
                userId + "@example.com", name);
        return userId;
    }

    private UUID insertClass() {
        UUID courseId = UUID.randomUUID();
        UUID classId = UUID.randomUUID();
        jdbc.update("INSERT INTO COURSE (ID, CODE, TITLE) VALUES (?, ?, '자바')", courseId, courseId.toString());
        jdbc.update("""
                INSERT INTO CLASS (ID, COURSE_ID, COHORT_NAME, TITLE, APPLY_START_AT, APPLY_END_AT, CAPACITY, START_DATE, END_DATE)
                VALUES (?, ?, '1기', '자바 입문', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 10, CURRENT_DATE, CURRENT_DATE)
                """, classId, courseId);
        return classId;
    }

    private UUID insertEnrollment(UUID classId, UUID userId) {
        UUID enrollmentId = UUID.randomUUID();
        jdbc.update("INSERT INTO ENROLLMENT (ID, USER_ID, CLASS_ID, STATUS) VALUES (?, ?, ?, 'ENROLLED')", enrollmentId,
                userId, classId);
        return enrollmentId;
    }

    private static RequestPostProcessor login(UUID userId, String role, Set<String> permissions) {
        CurrentUser user = new CurrentUser(userId, "tester", List.of(), Map.of(role, permissions));
        return authentication(AuthContextLoader.authenticationOf(user));
    }
}
