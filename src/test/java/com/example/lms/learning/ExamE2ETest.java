package com.example.lms.learning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import com.example.lms.course.repository.dto.QuestionType;
import com.example.lms.learning.job.ExamExpiryJob;
import com.example.lms.security.AuthContextLoader;
import com.example.lms.security.Roles;
import com.jayway.jsonpath.JsonPath;

/**
 * 시험의 등록부터 응시, 제출, 채점, 결과 조회까지의 기본 흐름을 API 호출부터 DB까지 이어서 확인한다. 요청이 겹칠 때의 처리와 만료 배치의
 * 응시별 처리는 실제 트랜잭션과 잠금이 필요하므로 여기서 확인한다. 그 밖의 오류를 반환하는 경우는 {@code ExamServiceTest}와
 * {@code ExamAttemptServiceTest}가 확인한다. 만료 배치는 테스트가 직접 실행하므로 정해진 간격의 실행은 일어나지 않게 한다.
 */
@SpringBootTest(properties = { "app.job.exam-expiry-delay-ms=86400000",
        "spring.datasource.url=jdbc:h2:mem:lms-exam-e2e;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1" })
@AutoConfigureMockMvc
class ExamE2ETest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private AuthContextLoader authContextLoader;

    @Autowired
    private ExamExpiryJob examExpiryJob;

    private UUID operatorId;
    private UUID instructorId;
    private UUID learnerId;
    private UUID classId;
    private UUID enrollmentId;

    @BeforeEach
    void 담당자와_수강생이_있는_차수를_준비한다() {
        operatorId = insertUser("이운영", Roles.COURSE_OPERATOR);
        instructorId = insertUser("박강사", Roles.COURSE_INSTRUCTOR);
        learnerId = insertUser("김학습", Roles.LEARNER);
        classId = insertClass();
        enrollmentId = insertEnrollment(learnerId);
    }

    @Test
    void 시험과_문항을_등록하고_수정하고_삭제한다() throws Exception {
        //1. 운영자가 시험을 등록. 수료 조건 포함 여부는 생략한다
        String examId = read(call(post("/api/v1/classes/{classId}/exams", classId), operatorId, """
                {"title": "중간 시험", "timeLimitMin": 30, "passScore": 70, "maxAttempts": 2,
                 "openAt": "2026-01-01T09:00:00+09:00", "closeAt": "2099-01-01T09:00:00+09:00"}
                """, 201), "$.examId");

        //2. 문항 둘을 등록
        String first = createQuestion(examId, """
                {"type": "MULTIPLE", "question": "고르라", "choices": ["가", "나"], "answer": "2",
                 "points": 40, "sortOrder": 1}
                """);
        String second = createQuestion(examId, """
                {"type": "SHORT", "question": "쓰라", "answer": "서울", "points": 60, "sortOrder": 2}
                """);

        //3. 담당자의 문항 목록에 정답과 함께 순서대로 조회되는지 확인
        mvc.perform(get("/api/v1/exams/{examId}/exam-questions", examId).with(user(instructorId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id").value(contains(first, second)))
                .andExpect(jsonPath("$[0].choices").value(contains("가", "나")))
                .andExpect(jsonPath("$[*].answer").value(contains("2", "서울")));

        //4. 문항을 수정하고 다른 문항을 삭제
        call(put("/api/v1/exams/{examId}/exam-questions/{id}", examId, first), operatorId, """
                {"type": "ESSAY", "question": "서술하라", "points": 100, "sortOrder": 1}
                """, 200);
        mvc.perform(delete("/api/v1/exams/{examId}/exam-questions/{id}", examId, second).with(user(operatorId)))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/exams/{examId}/exam-questions", examId).with(user(operatorId)))
                .andExpect(jsonPath("$[*].question").value(contains("서술하라")));

        //5. 수료 조건 포함 여부를 생략하고 시험을 수정하면 목록에 수정한 값이 조회되는지 확인
        call(put("/api/v1/exams/{examId}", examId), operatorId, """
                {"title": "기말 시험", "timeLimitMin": 40, "passScore": 80, "maxAttempts": 1,
                 "openAt": "2026-01-01T09:00:00+09:00", "closeAt": "2099-01-01T09:00:00+09:00"}
                """, 200);
        mvc.perform(get("/api/v1/classes/{classId}/exams", classId).with(user(operatorId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].title").value(contains("기말 시험")))
                .andExpect(jsonPath("$[0].required").value(true))
                .andExpect(jsonPath("$[0].openAt").value("2026-01-01T00:00:00Z"));

        //6. 시험을 삭제하면 문항도 함께 삭제되는지 확인
        mvc.perform(delete("/api/v1/exams/{examId}", examId).with(user(operatorId)))
                .andExpect(status().isNoContent());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM EXAM_QUESTION WHERE EXAM_ID = ?", Integer.class,
                UUID.fromString(examId))).isZero();
    }

    @Test
    void 응시하고_답안을_저장하고_제출하면_강사가_채점해_점수가_확정된다() throws Exception {
        //1. 객관식 40점과 서술형 60점인 시험 준비
        UUID examId = insertExam();
        UUID multiple = insertQuestion(examId, QuestionType.MULTIPLE, 40, 1);
        UUID essay = insertQuestion(examId, QuestionType.ESSAY, 60, 2);

        //2. 학습자의 시험 목록에서 응시할 수 있는지 확인하고 응시 시작
        mvc.perform(get("/api/v1/classes/{classId}/exams", classId).with(user(learnerId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].myAttempt.attemptCount").value(0))
                .andExpect(jsonPath("$[0].myAttempt.canAttempt").value(true));
        String attemptId = start(examId);

        //3. 답안을 저장하고 객관식은 정답으로 교체한 뒤 응시 정보에서 이어서 조회
        saveAnswer(attemptId, multiple, "1");
        saveAnswer(attemptId, multiple, "2");
        saveAnswer(attemptId, essay, "서술한 답안");
        mvc.perform(get("/api/v1/exam-attempts/{id}", attemptId).with(user(learnerId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.questions[*].id").value(contains(multiple.toString(), essay.toString())))
                .andExpect(jsonPath("$.savedAnswers[*].answerText").value(contains("2", "서술한 답안")));

        //4. 제출하면 서술형의 채점을 기다리는지 확인
        mvc.perform(post("/api/v1/exam-attempts/{id}/submit", attemptId).with(user(learnerId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUBMITTED"))
                .andExpect(jsonPath("$.score").value((Object) null));

        //5. 강사가 채점 대기인 답안을 조회해 채점하면 점수가 확정되는지 확인
        String answers = mvc.perform(get("/api/v1/exams/{examId}/exam-answers", examId).param("graded", "false")
                        .with(user(instructorId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].userName").value(contains("김학습")))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        String graded = call(post("/api/v1/exam-answers/{id}/grade", read(answers, "$.items[0].examAnswerId")),
                instructorId, """
                        {"score": 45, "feedback": "좋습니다"}
                        """, 200);
        assertThat(JsonPath.<Integer>read(graded, "$.attemptScore")).isEqualTo(85);
        assertThat(JsonPath.<String>read(graded, "$.attemptStatus")).isEqualTo("GRADED");

        //6. 학습자의 결과에 점수와 피드백이, 시험 목록에 합격이 조회되는지 확인
        mvc.perform(get("/api/v1/exam-attempts/{id}/result", attemptId).with(user(learnerId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.score").value(85))
                .andExpect(jsonPath("$.passed").value(true))
                .andExpect(jsonPath("$.answers[*].score").value(contains(40, 45)))
                .andExpect(jsonPath("$.answers[1].feedback").value("좋습니다"));
        mvc.perform(get("/api/v1/classes/{classId}/exams", classId).with(user(learnerId)))
                .andExpect(jsonPath("$[0].myAttempt.bestScore").value(85))
                .andExpect(jsonPath("$[0].myAttempt.passed").value(true));

        //7. 운영자의 응시 현황에서 이름으로 조회되고 응시와 답안이 첨부 파일로 추출되는지 확인
        mvc.perform(get("/api/v1/exams/{examId}/exam-attempts", examId).param("status", "GRADED")
                        .param("keyword", "김").with(user(operatorId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].id").value(contains(attemptId)))
                .andExpect(jsonPath("$.items[0].userName").value("김학습"));
        assertThat(export(examId, "exam-attempts")).hasSize(2);
        assertThat(export(examId, "exam-answers")).hasSize(3);
    }

    @Test
    void 종료_시각이_지난_응시는_배치가_제출하고_처리에_실패한_응시는_진행_중으로_남는다() throws Exception {
        //1. 정답을 저장하고 종료 시각이 지난 응시 둘 준비
        UUID examId = insertExam();
        UUID question = insertQuestion(examId, QuestionType.MULTIPLE, 100, 1);
        UUID first = insertExpiredAttempt(examId, enrollmentId, question, "2", 3);
        UUID last = insertExpiredAttempt(examId, insertEnrollment(insertUser("최학습", Roles.LEARNER)), question, "2",
                1);

        //2. 두 응시 사이에 처리할 응시는 정답이 저장되지 않은 단답형 문항에 답해 채점이 실패하게 한다
        UUID brokenExamId = insertExam();
        UUID failing = insertExpiredAttempt(brokenExamId, insertEnrollment(insertUser("이학습", Roles.LEARNER)),
                insertQuestion(brokenExamId, QuestionType.SHORT, 100, 1), "답", 2);

        //3. 배치를 실행하면 두 응시가 100점으로 확정되고 제출 일시가 종료 시각인지 확인
        examExpiryJob.submitExpiredAttempts();
        for (UUID attemptId : List.of(first, last)) {
            assertThat(jdbc.queryForObject("""
                    SELECT COUNT(*) FROM EXAM_ATTEMPT
                    WHERE ID = ? AND STATUS = 'GRADED' AND SCORE = 100 AND PASSED = TRUE AND SUBMITTED_AT = EXPIRES_AT
                    """, Integer.class, attemptId)).isEqualTo(1);
        }

        //4. 실패한 응시는 제출한 기록 없이 진행 중으로 남는지 확인
        assertThat(attemptStatus(failing)).isEqualTo("IN_PROGRESS");
        assertThat(jdbc.queryForObject("SELECT SUBMITTED_AT FROM EXAM_ATTEMPT WHERE ID = ?", Object.class, failing))
                .isNull();
    }

    @Test
    void 동시에_시작해도_응시는_하나만_생성된다() throws Exception {
        //1. 같은 수강 건으로 동시에 5번 시작
        UUID examId = insertExam();
        RequestPostProcessor learner = user(learnerId);
        List<Integer> statuses = runTogether(Collections.nCopies(5,
                () -> mvc.perform(post("/api/v1/exams/{examId}/exam-attempts", examId).with(learner)
                                .contentType(MediaType.APPLICATION_JSON).content(startBody()))
                        .andReturn().getResponse().getStatus()));

        //2. 한 번만 생성되고 나머지는 오류를 반환하는지 확인
        assertThat(statuses).containsExactlyInAnyOrder(201, 400, 400, 400, 400);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM EXAM_ATTEMPT WHERE EXAM_ID = ?", Integer.class, examId))
                .isEqualTo(1);
    }

    @Test
    void 동시에_제출해도_한_번만_채점된다() throws Exception {
        //1. 답하지 않은 문항이 있는 응시를 동시에 5번 제출
        UUID examId = insertExam();
        insertQuestion(examId, QuestionType.MULTIPLE, 100, 1);
        String attemptId = start(examId);
        RequestPostProcessor learner = user(learnerId);
        List<Integer> statuses = runTogether(Collections.nCopies(5,
                () -> mvc.perform(post("/api/v1/exam-attempts/{id}/submit", attemptId).with(learner)).andReturn()
                        .getResponse().getStatus()));

        //2. 한 번만 처리되고 빈 답안도 하나만 저장되는지 확인
        assertThat(statuses).containsExactlyInAnyOrder(200, 400, 400, 400, 400);
        assertThat(answerIds(attemptId)).hasSize(1);
    }

    @Test
    void 같은_응시의_서술형_둘을_동시에_채점해도_점수가_확정된다() throws Exception {
        //1. 서술형 둘에 답하고 제출한 응시 준비
        UUID examId = insertExam();
        UUID first = insertQuestion(examId, QuestionType.ESSAY, 50, 1);
        UUID second = insertQuestion(examId, QuestionType.ESSAY, 50, 2);
        String attemptId = start(examId);
        saveAnswer(attemptId, first, "첫째");
        saveAnswer(attemptId, second, "둘째");
        mvc.perform(post("/api/v1/exam-attempts/{id}/submit", attemptId).with(user(learnerId)))
                .andExpect(status().isOk());

        //2. 두 답안을 동시에 40점으로 채점
        RequestPostProcessor instructor = user(instructorId);
        List<Callable<Integer>> grades = new ArrayList<>();
        for (UUID answerId : answerIds(attemptId)) {
            grades.add(() -> mvc.perform(post("/api/v1/exam-answers/{id}/grade", answerId).with(instructor)
                            .contentType(MediaType.APPLICATION_JSON).content("{\"score\": 40}"))
                    .andReturn().getResponse().getStatus());
        }
        assertThat(runTogether(grades)).containsExactly(200, 200);

        //3. 나중에 저장한 요청이 두 점수로 확정했는지 확인
        assertThat(attemptStatus(UUID.fromString(attemptId))).isEqualTo("GRADED");
        assertThat(jdbc.queryForObject("SELECT SCORE FROM EXAM_ATTEMPT WHERE ID = ?", Integer.class,
                UUID.fromString(attemptId))).isEqualTo(80);
    }

    // ---------- API 호출 ----------

    private String createQuestion(String examId, String body) throws Exception {
        return read(call(post("/api/v1/exams/{examId}/exam-questions", examId), operatorId, body, 201),
                "$.examQuestionId");
    }

    private String start(UUID examId) throws Exception {
        return read(call(post("/api/v1/exams/{examId}/exam-attempts", examId), learnerId, startBody(), 201), "$.id");
    }

    private String startBody() {
        return "{\"enrollmentId\": \"" + enrollmentId + "\"}";
    }

    private void saveAnswer(String attemptId, UUID questionId, String answerText) throws Exception {
        call(put("/api/v1/exam-attempts/{id}/exam-answers/{questionId}", attemptId, questionId), learnerId,
                "{\"answerText\": \"" + answerText + "\"}", 204);
    }

    /** 운영자가 추출한 csv 파일의 줄 */
    private List<String> export(UUID examId, String target) throws Exception {
        return mvc.perform(get("/api/v1/exams/{examId}/" + target + "/export", examId).with(user(operatorId)))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, containsString(target + ".csv")))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8).lines().toList();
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

    /** 요청마다 스레드 하나에서 함께 시작하고 HTTP 상태를 모은다. */
    private static List<Integer> runTogether(List<? extends Callable<Integer>> requests) throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        try (ExecutorService executor = Executors.newFixedThreadPool(requests.size())) {
            List<Future<Integer>> futures = new ArrayList<>();
            for (Callable<Integer> request : requests) {
                futures.add(executor.submit(() -> {
                    start.await();
                    return request.call();
                }));
            }
            start.countDown();
            List<Integer> statuses = new ArrayList<>();
            for (Future<Integer> future : futures) {
                statuses.add(future.get());
            }
            return statuses;
        }
    }

    // ---------- 데이터 ----------

    private String attemptStatus(UUID attemptId) {
        return jdbc.queryForObject("SELECT STATUS FROM EXAM_ATTEMPT WHERE ID = ?", String.class, attemptId);
    }

    private List<UUID> answerIds(String attemptId) {
        return jdbc.queryForList("SELECT ID FROM EXAM_ANSWER WHERE ATTEMPT_ID = ?", UUID.class,
                UUID.fromString(attemptId));
    }

    /** 지금 응시할 수 있고 제한 시간 30분, 합격 점수 70, 최대 2회인 시험 */
    private UUID insertExam() {
        UUID examId = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO EXAM (ID, CLASS_ID, TITLE, TIME_LIMIT_MIN, PASS_SCORE, MAX_ATTEMPTS, REQUIRED, OPEN_AT, CLOSE_AT)
                VALUES (?, ?, '중간 시험', 30, 70, 2, TRUE, '2026-01-01 00:00:00+00', '2099-01-01 00:00:00+00')
                """, examId, classId);
        return examId;
    }

    /** 객관식이면 정답은 2이다. */
    private UUID insertQuestion(UUID examId, QuestionType type, int points, int sortOrder) {
        boolean multiple = type == QuestionType.MULTIPLE;
        UUID questionId = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO EXAM_QUESTION (ID, EXAM_ID, TYPE, QUESTION, CHOICES_JSON, ANSWER, POINTS, SORT_ORDER)
                VALUES (?, ?, ?, '문항', ?, ?, ?, ?)
                """, questionId, examId, type.name(), multiple ? "[\"가\",\"나\"]" : null, multiple ? "2" : null, points,
                sortOrder);
        return questionId;
    }

    /** 답안 하나를 저장하고 종료 시각이 이만큼 지난 진행 중인 응시 */
    private UUID insertExpiredAttempt(UUID examId, UUID enrollmentId, UUID questionId, String answerText,
            int minutesAgo) {
        UUID attemptId = UUID.randomUUID();
        Instant expiresAt = Instant.now().truncatedTo(ChronoUnit.SECONDS).minus(minutesAgo, ChronoUnit.MINUTES);
        jdbc.update("""
                INSERT INTO EXAM_ATTEMPT (ID, EXAM_ID, ENROLLMENT_ID, ATTEMPT_NO, STATUS, STARTED_AT, EXPIRES_AT)
                VALUES (?, ?, ?, 1, 'IN_PROGRESS', ?, ?)
                """, attemptId, examId, enrollmentId, expiresAt.minus(30, ChronoUnit.MINUTES), expiresAt);
        jdbc.update("INSERT INTO EXAM_ANSWER (ID, ATTEMPT_ID, QUESTION_ID, ANSWER_TEXT) VALUES (?, ?, ?, ?)",
                UUID.randomUUID(), attemptId, questionId, answerText);
        return attemptId;
    }

    /** 운영자와 강사가 담당하는 차수 */
    private UUID insertClass() {
        UUID courseId = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO COURSE (ID, CODE, VERSION_NO, TITLE, DEFAULT_MIN_PROGRESS_RATE, STATUS)
                VALUES (?, ?, 1, '스프링 기초', 80, 'ACTIVE')
                """, courseId, "C_" + courseId);
        UUID classId = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO CLASS (ID, COURSE_ID, COHORT_NAME, TITLE, STATUS, APPLY_START_AT, APPLY_END_AT, CAPACITY, START_DATE, END_DATE)
                VALUES (?, ?, '1기', '스프링 기초', 'OPEN', '2026-01-01 00:00:00+00', '2026-01-31 00:00:00+00', 10, '2026-02-01', '2099-03-31')
                """, classId, courseId);
        jdbc.update("INSERT INTO CLASS_STAFF (CLASS_ID, USER_ID, STAFF_ROLE) VALUES (?, ?, 'OPERATOR')", classId,
                operatorId);
        jdbc.update("INSERT INTO CLASS_STAFF (CLASS_ID, USER_ID, STAFF_ROLE) VALUES (?, ?, 'INSTRUCTOR')", classId,
                instructorId);
        return classId;
    }

    private UUID insertEnrollment(UUID userId) {
        UUID enrollmentId = UUID.randomUUID();
        jdbc.update("INSERT INTO ENROLLMENT (ID, USER_ID, CLASS_ID, STATUS) VALUES (?, ?, ?, 'ENROLLED')", enrollmentId,
                userId, classId);
        return enrollmentId;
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
