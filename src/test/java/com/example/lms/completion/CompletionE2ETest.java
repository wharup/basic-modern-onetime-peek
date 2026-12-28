package com.example.lms.completion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.is;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import com.example.lms.course.repository.dto.CourseType;
import com.example.lms.learning.job.ExamExpiryJob;
import com.example.lms.security.AuthContextLoader;
import com.example.lms.security.Roles;
import com.jayway.jsonpath.JsonPath;

/**
 * 여러 모듈에 걸친 흐름을 API 호출부터 DB까지 이어서 확인한다. 과정의 구성이 차수로 복제되는 것과, 학습 활동이 저장될 때마다 수료를
 * 판정하는 것이다. 사용자는 기본 역할 하나의 권한만 가진다. 모듈마다의 규칙과 오류를 반환하는 경우는 그 모듈의 테스트가 확인한다. 과정
 * 종류마다의 수료 기준은 정상 흐름 하나씩만 확인하고 경계값은 {@code completion.policy}의 테스트가 확인한다.
 *
 * <p>과정은 차시 2개와, 필수와 선택이 하나씩인 과제, 시험, 설문으로 이루어진다. 선택인 것은 수행하지 않아도 수료해야 한다. 만료 배치는
 * 테스트가 직접 실행하므로 정해진 간격의 실행은 일어나지 않게 한다.
 */
@SpringBootTest(properties = { "app.job.exam-expiry-delay-ms=86400000",
        "spring.datasource.url=jdbc:h2:mem:lms-completion-e2e;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1" })
@AutoConfigureMockMvc
class CompletionE2ETest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private AuthContextLoader authContextLoader;

    @Autowired
    private ExamExpiryJob examExpiryJob;

    private UUID managerId;
    private UUID operatorId;
    private UUID instructorId;
    private UUID learnerId;

    @BeforeEach
    void 역할마다_사용자를_준비한다() {
        managerId = insertUser("김총괄", Roles.COURSE_MANAGER);
        operatorId = insertUser("이운영", Roles.COURSE_OPERATOR);
        instructorId = insertUser("박강사", Roles.COURSE_INSTRUCTOR);
        learnerId = insertUser("최학습", Roles.LEARNER);
    }

    @Test
    void 차수를_개설하면_과정의_차시와_과제와_시험과_설문이_문항까지_복제된다() throws Exception {
        //1. 과정 총괄 관리자가 차수를 개설하면 응답의 건수가 과정의 구성과 같은지 확인
        String response = createClass();
        assertThat(JsonPath.<Integer>read(response, "$.copied.lessons")).isEqualTo(2);
        assertThat(JsonPath.<Integer>read(response, "$.copied.assignments")).isEqualTo(2);
        assertThat(JsonPath.<Integer>read(response, "$.copied.exams")).isEqualTo(2);
        assertThat(JsonPath.<Integer>read(response, "$.copied.examQuestions")).isEqualTo(3);
        assertThat(JsonPath.<Integer>read(response, "$.copied.surveys")).isEqualTo(2);
        assertThat(JsonPath.<Integer>read(response, "$.copied.surveyQuestions")).isEqualTo(3);
        String classId = read(response, "$.id");

        //2. 운영자에게 차시와 과제가 과정의 값으로 조회되는지 확인. 과제는 학습 종료일이 끝날 때 마감한다
        mvc.perform(get("/api/v1/classes/{classId}/lessons", classId).with(user(operatorId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].title").value(contains("1강", "2강")))
                .andExpect(jsonPath("$[*].durationSec").value(contains(10, 10)))
                .andExpect(jsonPath("$[*].contentUrl").value(contains("/1.mp4", "/2.mp4")));
        mvc.perform(get("/api/v1/classes/{classId}/assignments", classId).with(user(operatorId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].title").value(containsInAnyOrder("필수 과제", "선택 과제")))
                .andExpect(jsonPath("$[?(@.required == true)].title").value(contains("필수 과제")))
                .andExpect(jsonPath("$[*].description").value(everyItem(is("과제 설명"))))
                .andExpect(jsonPath("$[*].maxScore").value(everyItem(is(50))))
                .andExpect(jsonPath("$[*].dueAt").value(everyItem(is("2099-03-31T14:59:59Z"))));

        //3. 시험과 문항이 조회되는지 확인. 응시 기간은 학습 기간이다
        mvc.perform(get("/api/v1/classes/{classId}/exams", classId).with(user(operatorId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].title").value(containsInAnyOrder("필수 시험", "선택 시험")))
                .andExpect(jsonPath("$[?(@.required == true)].title").value(contains("필수 시험")))
                .andExpect(jsonPath("$[*].timeLimitMin").value(everyItem(is(30))))
                .andExpect(jsonPath("$[*].passScore").value(everyItem(is(60))))
                .andExpect(jsonPath("$[*].maxAttempts").value(everyItem(is(2))))
                .andExpect(jsonPath("$[*].openAt").value(everyItem(is("2026-01-31T15:00:00Z"))))
                .andExpect(jsonPath("$[*].closeAt").value(everyItem(is("2099-03-31T14:59:59Z"))));
        mvc.perform(get("/api/v1/exams/{examId}/exam-questions", idOf(classId, "exams", "필수 시험"))
                        .with(user(operatorId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].type").value(contains("MULTIPLE", "ESSAY")))
                .andExpect(jsonPath("$[*].question").value(contains("고르라", "서술하라")))
                .andExpect(jsonPath("$[0].choices").value(contains("가", "나")))
                .andExpect(jsonPath("$[0].answer").value("2"))
                .andExpect(jsonPath("$[*].points").value(contains(60, 40)));

        //4. 설문과 문항이 조회되는지 확인
        mvc.perform(get("/api/v1/classes/{classId}/surveys", classId).with(user(operatorId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].title").value(containsInAnyOrder("필수 설문", "선택 설문")))
                .andExpect(jsonPath("$[?(@.required == true)].title").value(contains("필수 설문")))
                .andExpect(jsonPath("$[*].openAt").value(everyItem(is("2026-01-31T15:00:00Z"))))
                .andExpect(jsonPath("$[*].closeAt").value(everyItem(is("2099-03-31T14:59:59Z"))));
        mvc.perform(get("/api/v1/surveys/{surveyId}/survey-questions", idOf(classId, "surveys", "필수 설문"))
                        .with(user(operatorId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].type").value(contains("RATING", "CHOICE")))
                .andExpect(jsonPath("$[1].choices").value(contains("실습", "강의")));
    }

    @Test
    void 진도와_과제와_시험을_충족한_뒤_필수_설문에_응답하면_수료한다() throws Exception {
        //1. 차수에 신청하고 승인을 받아 수강 시작
        String classId = openClass();
        String enrollmentId = enroll(classId);

        //2. 모든 차시를 시청하고 필수 과제를 제출해도 수강 중인지 확인
        watch(classId, enrollmentId, "1강");
        assertStudying(enrollmentId);
        watch(classId, enrollmentId, "2강");
        assertStudying(enrollmentId);
        submitAssignment(classId, enrollmentId);
        assertStudying(enrollmentId);

        //3. 필수 시험을 제출하고 강사의 채점으로 합격해도 수강 중인지 확인
        takeExam(classId, enrollmentId);
        assertStudying(enrollmentId);
        gradeExam(classId);
        assertStudying(enrollmentId);

        //4. 필수 설문에 응답한 직후 수료했고 선택인 과제, 시험, 설문은 학습 현황에 포함되지 않는지 확인
        answerSurvey(classId, enrollmentId);
        assertCompleted(enrollmentId);
        mvc.perform(get("/api/v1/enrollments/{id}", enrollmentId).with(user(learnerId)))
                .andExpect(jsonPath("$.progressRate").value(100.0))
                .andExpect(jsonPath("$.assignmentDone").value(1))
                .andExpect(jsonPath("$.assignmentTotal").value(1))
                .andExpect(jsonPath("$.examPassed").value(1))
                .andExpect(jsonPath("$.examTotal").value(1))
                .andExpect(jsonPath("$.surveyDone").value(1))
                .andExpect(jsonPath("$.surveyTotal").value(1));

        //5. 운영자의 수강 목록에서 수료한 수강 건으로 조회되는지 확인
        mvc.perform(get("/api/v1/classes/{classId}/enrollments", classId).param("completed", "true")
                        .with(user(operatorId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].id").value(contains(enrollmentId)));
    }

    @Test
    void 설문과_과제와_시험을_충족한_뒤_진도율이_기준_이상이_되면_수료한다() throws Exception {
        //1. 필수 설문, 필수 과제, 필수 시험을 차례로 충족해도 수강 중인지 확인
        String classId = openClass();
        String enrollmentId = enroll(classId);
        answerSurvey(classId, enrollmentId);
        assertStudying(enrollmentId);
        submitAssignment(classId, enrollmentId);
        assertStudying(enrollmentId);
        takeExam(classId, enrollmentId);
        gradeExam(classId);
        assertStudying(enrollmentId);

        //2. 두 차시 가운데 하나만 완료하면 진도율이 기준인 80%보다 낮아 수강 중인지 확인
        watch(classId, enrollmentId, "1강");
        assertStudying(enrollmentId);

        //3. 나머지 차시를 완료한 직후 수료했는지 확인
        watch(classId, enrollmentId, "2강");
        assertCompleted(enrollmentId);
    }

    @Test
    void 필수_과제가_반려되면_수료하지_않고_재제출하면_수료한다() throws Exception {
        //1. 진도와 설문을 충족하고 과제와 시험을 제출
        String classId = openClass();
        String enrollmentId = enroll(classId);
        watch(classId, enrollmentId, "1강");
        watch(classId, enrollmentId, "2강");
        answerSurvey(classId, enrollmentId);
        String submissionId = submitAssignment(classId, enrollmentId);
        takeExam(classId, enrollmentId);

        //2. 강사가 과제를 반려한 뒤 시험을 채점하면 합격이 확정되어도 수강 중인지 확인
        String assignmentId = idOf(classId, "assignments", "필수 과제");
        call(post("/api/v1/assignments/{assignmentId}/submissions/{id}/grade", assignmentId, submissionId),
                instructorId, """
                        {"score": 10, "feedback": "근거를 보충한다", "status": "REJECTED"}
                        """, 200);
        gradeExam(classId);
        assertStudying(enrollmentId);

        //3. 학습자가 과제를 재제출한 직후 수료했는지 확인
        mvc.perform(multipart(HttpMethod.PUT, "/api/v1/assignments/{assignmentId}/submissions/{id}", assignmentId,
                        submissionId).param("content", "보충한 내용").with(user(learnerId)))
                .andExpect(status().isOk());
        assertCompleted(enrollmentId);
    }

    @Test
    void 강사가_서술형을_채점해_필수_시험의_합격이_확정되면_수료한다() throws Exception {
        //1. 시험을 뺀 조건을 모두 충족하고 시험을 제출해 채점을 기다리는 동안 수강 중인지 확인
        String classId = openClass();
        String enrollmentId = enroll(classId);
        satisfyAllButExam(classId, enrollmentId);
        takeExam(classId, enrollmentId);
        assertStudying(enrollmentId);

        //2. 강사가 채점한 직후 수료했는지 확인
        gradeExam(classId);
        assertCompleted(enrollmentId);
    }

    @Test
    void 법정_의무_교육은_과제와_시험을_수행하지_않아도_모든_차시를_학습하고_필수_설문에_응답하면_수료한다() throws Exception {
        //1. 법정 의무 교육인 과정으로 개설한 차수가 과정의 종류를 따르는지 확인
        String classId = openClass(CourseType.MANDATORY);
        mvc.perform(get("/api/v1/classes/{classId}", classId).with(user(operatorId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.courseType").value("MANDATORY"));

        //2. 필수 설문에 응답하고 두 차시 가운데 하나만 완료하면 수강 중인지 확인
        String enrollmentId = enroll(classId);
        answerSurvey(classId, enrollmentId);
        watch(classId, enrollmentId, "1강");
        assertStudying(enrollmentId);

        //3. 필수 과제와 필수 시험을 수행하지 않고 나머지 차시를 완료한 직후 수료했는지 확인
        watch(classId, enrollmentId, "2강");
        assertCompleted(enrollmentId);
    }

    @Test
    void 자격_과정은_과제와_시험의_채점이_끝나_총점이_기준_이상이면_필수_설문에_응답하지_않아도_수료한다() throws Exception {
        //1. 자격 과정의 차수에서 모든 차시를 학습하고 과제와 시험을 제출하면 채점 전이므로 수강 중인지 확인
        String classId = openClass(CourseType.CERTIFICATION);
        String enrollmentId = enroll(classId);
        watch(classId, enrollmentId, "1강");
        watch(classId, enrollmentId, "2강");
        String submissionId = submitAssignment(classId, enrollmentId);
        takeExam(classId, enrollmentId);
        assertStudying(enrollmentId);

        //2. 강사가 시험을 90점으로 채점해도 과제가 채점되지 않아 수강 중인지 확인
        gradeExam(classId);
        assertStudying(enrollmentId);

        //3. 강사가 만점이 50점인 과제를 40점으로 채점한 직후 수료했는지 확인. 총점은 80 * 0.3 + 90 * 0.7 = 87점이다
        call(post("/api/v1/assignments/{assignmentId}/submissions/{id}/grade",
                idOf(classId, "assignments", "필수 과제"), submissionId), instructorId, """
                        {"score": 40, "feedback": "근거가 충분하다"}
                        """, 200);
        assertCompleted(enrollmentId);
    }

    @Test
    void 종료_시각이_지난_필수_시험을_배치가_제출해_합격하면_수료한다() throws Exception {
        //1. 시험을 뺀 조건을 모두 충족하고 객관식에만 정답을 저장한 응시의 종료 시각이 지난 상황 준비
        String classId = openClass();
        String enrollmentId = enroll(classId);
        satisfyAllButExam(classId, enrollmentId);
        expireAttempt(startExam(classId, enrollmentId));
        assertStudying(enrollmentId);

        //2. 배치를 실행한 직후 수료했는지 확인
        examExpiryJob.submitExpiredAttempts();
        assertCompleted(enrollmentId);
    }

    @Test
    void 종료_시각이_지난_응시로_수료하게_되면_새_응시를_시작할_수_없다() throws Exception {
        //1. 자동 제출하면 합격해 수료하게 되는 응시 준비
        String classId = openClass();
        String enrollmentId = enroll(classId);
        satisfyAllButExam(classId, enrollmentId);
        expireAttempt(startExam(classId, enrollmentId));

        //2. 배치가 실행되기 전에 다시 응시를 시작하면 오류를 반환하고 새 응시가 생성되지 않는지 확인
        String response = call(post("/api/v1/exams/{examId}/exam-attempts", idOf(classId, "exams", "필수 시험")),
                learnerId, "{\"enrollmentId\": \"" + enrollmentId + "\"}", 400);
        assertThat(read(response, "$.code")).isEqualTo("ENROLLMENT_NOT_ENROLLED");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM EXAM_ATTEMPT WHERE ENROLLMENT_ID = ?", Integer.class,
                UUID.fromString(enrollmentId))).isEqualTo(1);

        //3. 자동 제출은 배치가 처리해 수료하는지 확인
        examExpiryJob.submitExpiredAttempts();
        assertCompleted(enrollmentId);
    }

    // ---------- 차수와 수강 ----------

    /** 일반 과정의 차수를 개설한다. */
    private String createClass() throws Exception {
        return createClass(CourseType.GENERAL);
    }

    /** 과정 총괄 관리자가 운영자와 강사를 지정해 지금 신청하고 학습할 수 있는 차수를 개설한다. 최소 진도율은 과정의 기본값(80%)이다. */
    private String createClass(CourseType courseType) throws Exception {
        return call(post("/api/v1/classes"), managerId, """
                {"courseId": "%s", "cohortName": "1기", "title": "스프링 기초",
                 "applyStartAt": "2026-01-01T00:00:00+09:00", "applyEndAt": "2099-01-31T00:00:00+09:00",
                 "capacity": 30, "startDate": "2026-02-01", "endDate": "2099-03-31",
                 "operatorIds": ["%s"], "instructorIds": ["%s"]}
                """.formatted(insertCourse(courseType), operatorId, instructorId), 201);
    }

    /** 일반 과정의 차수를 개설하고 모집을 시작한다. */
    private String openClass() throws Exception {
        return openClass(CourseType.GENERAL);
    }

    /** 그 종류의 과정으로 차수를 개설하고 운영자가 모집을 시작한다. */
    private String openClass(CourseType courseType) throws Exception {
        String classId = read(createClass(courseType), "$.id");
        mvc.perform(post("/api/v1/classes/{classId}/open", classId).with(user(operatorId))).andExpect(status().isOk());
        return classId;
    }

    /** 학습자가 신청하고 운영자가 승인한다. */
    private String enroll(String classId) throws Exception {
        String response = mvc.perform(post("/api/v1/classes/{classId}/enrollments", classId).with(user(learnerId)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String enrollmentId = read(response, "$.enrollmentId");
        mvc.perform(post("/api/v1/enrollments/{id}/approve", enrollmentId).with(user(operatorId)))
                .andExpect(status().isOk());
        assertStudying(enrollmentId);
        return enrollmentId;
    }

    private void assertStudying(String enrollmentId) throws Exception {
        assertEnrollment(enrollmentId, "ENROLLED", false);
    }

    private void assertCompleted(String enrollmentId) throws Exception {
        assertEnrollment(enrollmentId, "COMPLETED", true);
    }

    /** 학습자에게 조회되는 수강 상태와 수료 여부, 수료 일시의 저장 여부를 확인한다. */
    private void assertEnrollment(String enrollmentId, String status, boolean completed) throws Exception {
        mvc.perform(get("/api/v1/enrollments/{id}", enrollmentId).with(user(learnerId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(status))
                .andExpect(jsonPath("$.completed").value(completed));
        assertThat(jdbc.queryForObject("SELECT COMPLETED_AT IS NOT NULL FROM ENROLLMENT WHERE ID = ?", Boolean.class,
                UUID.fromString(enrollmentId))).isEqualTo(completed);
    }

    // ---------- 학습 활동 ----------

    private void satisfyAllButExam(String classId, String enrollmentId) throws Exception {
        watch(classId, enrollmentId, "1강");
        watch(classId, enrollmentId, "2강");
        submitAssignment(classId, enrollmentId);
        answerSurvey(classId, enrollmentId);
    }

    /** 차시를 처음부터 끝까지 시청한다. 저장 간격을 기다리지 않도록 직전 저장 일시를 DB에서 앞당긴다. */
    private void watch(String classId, String enrollmentId, String title) throws Exception {
        String lessonId = idOf(classId, "lessons", title);
        savePosition(enrollmentId, lessonId, 0);
        jdbc.update("""
                UPDATE LESSON_PROGRESS SET LAST_HEARTBEAT_AT = DATEADD(SECOND, -10, LAST_HEARTBEAT_AT)
                WHERE ENROLLMENT_ID = ? AND LESSON_ID = ?
                """, UUID.fromString(enrollmentId), UUID.fromString(lessonId));
        String response = savePosition(enrollmentId, lessonId, 10);
        assertThat(JsonPath.<Boolean>read(response, "$.completed")).isTrue();
    }

    private String savePosition(String enrollmentId, String lessonId, int positionSec) throws Exception {
        return call(put("/api/v1/enrollments/{id}/lesson-progresses/{lessonId}", enrollmentId, lessonId), learnerId,
                "{\"positionSec\": " + positionSec + "}", 200);
    }

    private String submitAssignment(String classId, String enrollmentId) throws Exception {
        String response = mvc.perform(multipart("/api/v1/assignments/{assignmentId}/submissions",
                        idOf(classId, "assignments", "필수 과제"))
                        .param("enrollmentId", enrollmentId).param("content", "제출 내용").with(user(learnerId)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return read(response, "$.submissionId");
    }

    /** 필수 시험의 응시를 시작하고 60점인 객관식에만 정답을 저장한다. */
    private String startExam(String classId, String enrollmentId) throws Exception {
        String attempt = call(post("/api/v1/exams/{examId}/exam-attempts", idOf(classId, "exams", "필수 시험")),
                learnerId, "{\"enrollmentId\": \"" + enrollmentId + "\"}", 201);
        saveAnswer(attempt, 0, "2");
        return attempt;
    }

    private void saveAnswer(String attempt, int index, String answerText) throws Exception {
        call(put("/api/v1/exam-attempts/{id}/exam-answers/{questionId}", read(attempt, "$.id"),
                read(attempt, "$.questions[" + index + "].id")), learnerId,
                "{\"answerText\": \"" + answerText + "\"}", 204);
    }

    /** 필수 시험의 모든 문항에 답하고 제출한다. 서술형이 있어 강사의 채점을 기다린다. */
    private void takeExam(String classId, String enrollmentId) throws Exception {
        String attempt = startExam(classId, enrollmentId);
        saveAnswer(attempt, 1, "서술한 답안");
        mvc.perform(post("/api/v1/exam-attempts/{id}/submit", read(attempt, "$.id")).with(user(learnerId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUBMITTED"));
    }

    /** 강사가 채점을 기다리는 서술형 답안을 찾아 채점하고 응시의 점수를 90점으로 확정한다. */
    private void gradeExam(String classId) throws Exception {
        String answers = mvc.perform(get("/api/v1/exams/{examId}/exam-answers", idOf(classId, "exams", "필수 시험"))
                        .param("graded", "false").with(user(instructorId)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String response = call(post("/api/v1/exam-answers/{id}/grade", read(answers, "$.items[0].examAnswerId")),
                instructorId, "{\"score\": 30}", 200);
        assertThat(JsonPath.<Integer>read(response, "$.attemptScore")).isEqualTo(90);
    }

    /** 응시의 종료 시각을 지난 시각으로 변경한다. */
    private void expireAttempt(String attempt) {
        jdbc.update("""
                UPDATE EXAM_ATTEMPT
                SET STARTED_AT = DATEADD(HOUR, -1, STARTED_AT), EXPIRES_AT = DATEADD(HOUR, -1, EXPIRES_AT)
                WHERE ID = ?
                """, UUID.fromString(read(attempt, "$.id")));
    }

    private void answerSurvey(String classId, String enrollmentId) throws Exception {
        String surveyId = idOf(classId, "surveys", "필수 설문");
        String questions = mvc.perform(get("/api/v1/surveys/{surveyId}/survey-questions", surveyId)
                        .with(user(learnerId)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        call(post("/api/v1/surveys/{surveyId}/survey-responses", surveyId), learnerId, """
                {"enrollmentId": "%s", "answers": [{"surveyQuestionId": "%s", "ratingValue": 5},
                                                   {"surveyQuestionId": "%s", "textValue": "실습"}]}
                """.formatted(enrollmentId, read(questions, "$[0].id"), read(questions, "$[1].id")), 201);
    }

    // ---------- API 호출 ----------

    /** 차수의 차시, 과제, 시험, 설문의 목록에서 제목이 같은 것의 ID를 조회한다. */
    private String idOf(String classId, String resource, String title) throws Exception {
        String response = mvc.perform(get("/api/v1/classes/{classId}/" + resource, classId).with(user(operatorId)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        List<String> ids = JsonPath.read(response, "$[?(@.title == '" + title + "')].id");
        assertThat(ids).hasSize(1);
        return ids.getFirst();
    }

    /** 본문을 담아 호출하고 HTTP 상태를 확인한 뒤 응답을 반환한다. */
    private String call(MockHttpServletRequestBuilder request, UUID userId, String body, int status) throws Exception {
        return mvc.perform(request.with(user(userId)).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().is(status))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private static String read(String response, String path) {
        return JsonPath.read(response, path);
    }

    // ---------- 데이터 ----------

    /** 차시 2개와, 필수와 선택이 하나씩인 과제, 시험, 설문이 있는 과정. 기본 최소 진도율은 80%이다. */
    private UUID insertCourse(CourseType courseType) {
        UUID courseId = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO COURSE (ID, CODE, VERSION_NO, TITLE, COURSE_TYPE, DEFAULT_MIN_PROGRESS_RATE, STATUS)
                VALUES (?, ?, 1, '스프링 기초', ?, 80, 'ACTIVE')
                """, courseId, "C_" + courseId, courseType.name());
        for (int i = 1; i <= 2; i++) {
            jdbc.update("""
                    INSERT INTO COURSE_LESSON (ID, COURSE_ID, TITLE, SORT_ORDER, DURATION_SEC, CONTENT_URL)
                    VALUES (?, ?, ?, ?, 10, ?)
                    """, UUID.randomUUID(), courseId, i + "강", i, "/" + i + ".mp4");
        }
        insertCourseAssignment(courseId, "필수 과제", true, 1);
        insertCourseAssignment(courseId, "선택 과제", false, 2);
        UUID examId = insertCourseExam(courseId, "필수 시험", true, 1);
        insertCourseExamQuestion(examId, "MULTIPLE", "고르라", "[\"가\",\"나\"]", "2", 60, 1);
        insertCourseExamQuestion(examId, "ESSAY", "서술하라", null, null, 40, 2);
        insertCourseExamQuestion(insertCourseExam(courseId, "선택 시험", false, 2), "SHORT", "쓰라", null, "서울", 100, 1);
        UUID surveyId = insertCourseSurvey(courseId, "필수 설문", true, 1);
        insertCourseSurveyQuestion(surveyId, "RATING", "만족도", null, 1);
        insertCourseSurveyQuestion(surveyId, "CHOICE", "좋았던 점", "[\"실습\",\"강의\"]", 2);
        insertCourseSurveyQuestion(insertCourseSurvey(courseId, "선택 설문", false, 2), "TEXT", "의견", null, 1);
        return courseId;
    }

    private void insertCourseAssignment(UUID courseId, String title, boolean required, int sortOrder) {
        jdbc.update("""
                INSERT INTO COURSE_ASSIGNMENT (ID, COURSE_ID, TITLE, DESCRIPTION, MAX_SCORE, REQUIRED, SORT_ORDER)
                VALUES (?, ?, ?, '과제 설명', 50, ?, ?)
                """, UUID.randomUUID(), courseId, title, required, sortOrder);
    }

    /** 합격 점수가 60점이고 두 번 응시할 수 있는 시험 */
    private UUID insertCourseExam(UUID courseId, String title, boolean required, int sortOrder) {
        UUID examId = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO COURSE_EXAM (ID, COURSE_ID, TITLE, TIME_LIMIT_MIN, PASS_SCORE, MAX_ATTEMPTS, REQUIRED, SORT_ORDER)
                VALUES (?, ?, ?, 30, 60, 2, ?, ?)
                """, examId, courseId, title, required, sortOrder);
        return examId;
    }

    private void insertCourseExamQuestion(UUID examId, String type, String question, String choicesJson, String answer,
            int points, int sortOrder) {
        jdbc.update("""
                INSERT INTO COURSE_EXAM_QUESTION (ID, COURSE_EXAM_ID, TYPE, QUESTION, CHOICES_JSON, ANSWER, POINTS, SORT_ORDER)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """, UUID.randomUUID(), examId, type, question, choicesJson, answer, points, sortOrder);
    }

    private UUID insertCourseSurvey(UUID courseId, String title, boolean required, int sortOrder) {
        UUID surveyId = UUID.randomUUID();
        jdbc.update("INSERT INTO COURSE_SURVEY (ID, COURSE_ID, TITLE, REQUIRED, SORT_ORDER) VALUES (?, ?, ?, ?, ?)",
                surveyId, courseId, title, required, sortOrder);
        return surveyId;
    }

    private void insertCourseSurveyQuestion(UUID surveyId, String type, String question, String choicesJson,
            int sortOrder) {
        jdbc.update("""
                INSERT INTO COURSE_SURVEY_QUESTION (ID, COURSE_SURVEY_ID, TYPE, QUESTION, CHOICES_JSON, SORT_ORDER)
                VALUES (?, ?, ?, ?, ?, ?)
                """, UUID.randomUUID(), surveyId, type, question, choicesJson, sortOrder);
    }

    private UUID insertUser(String name, String roleCode) {
        UUID userId = UUID.randomUUID();
        jdbc.update("INSERT INTO USERS (ID, EMAIL, PASSWORD_HASH, NAME) VALUES (?, ?, '-', ?)", userId,
                userId + "@example.com", name);
        jdbc.update("INSERT INTO USER_ROLE (USER_ID, ROLE_ID) SELECT ?, ID FROM ROLE WHERE CODE = ?", userId,
                roleCode);
        return userId;
    }

    /** DB에 저장된 역할과 권한으로 로그인한다. */
    private RequestPostProcessor user(UUID userId) {
        return authentication(AuthContextLoader.authenticationOf(authContextLoader.load(userId)));
    }
}
