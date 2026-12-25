package com.example.lms.classes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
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
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import com.example.lms.security.AuthContextLoader;
import com.example.lms.security.Roles;
import com.jayway.jsonpath.JsonPath;

/**
 * 수강 신청부터 취소와 승급까지의 기본 흐름을 API 호출부터 DB까지 이어서 확인한다. 요청이 겹칠 때 정원과 대기 순번이 맞는지는 실제
 * 트랜잭션과 잠금이 필요하므로 여기서 확인한다. 그 밖의 오류를 반환하는 경우는 {@code EnrollmentServiceTest}가 확인한다.
 */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:lms-enrollment-e2e;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
class EnrollmentE2ETest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private AuthContextLoader authContextLoader;

    private UUID operatorId;

    @BeforeEach
    void 운영자를_준비한다() {
        operatorId = insertUser("이운영", Roles.COURSE_OPERATOR);
    }

    @Test
    void 신청하고_승인받고_취소되면_대기자가_차례로_승급한다() throws Exception {
        //1. 정원이 한 명인 차수에 세 명이 신청. 뒤의 두 명은 대기이다
        UUID classId = insertClass(1);
        UUID kim = insertUser("김학습", Roles.LEARNER);
        UUID lee = insertUser("이학습", Roles.LEARNER);
        UUID park = insertUser("박학습", Roles.LEARNER);
        String kimEnrollment = apply(classId, kim, "APPLIED", null);
        String leeEnrollment = apply(classId, lee, "WAITING", 1);
        String parkEnrollment = apply(classId, park, "WAITING", 2);

        //2. 운영자의 신청자 목록에 대기 순번과 함께 조회되는지 확인
        mvc.perform(get("/api/v1/classes/{classId}/enrollments", classId).param("status", "WAITING")
                        .param("sort", "waitingNo,asc").with(user(operatorId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].userName").value(contains("이학습", "박학습")))
                .andExpect(jsonPath("$.items[*].waitingNo").value(contains(1, 2)));

        //3. 본인이 신청을 취소하면 대기 1번이 신청으로 승급하고 2번이 1번이 되는지 확인
        mvc.perform(delete("/api/v1/enrollments/{id}", kimEnrollment).with(user(kim)))
                .andExpect(status().isNoContent());
        assertStatus(leeEnrollment, lee, "APPLIED", null);
        assertStatus(parkEnrollment, park, "WAITING", 1);
        assertThat(enrolledCount(classId)).isEqualTo(1);

        //4. 운영자가 승인하면 수강 중이 되는지 확인
        mvc.perform(post("/api/v1/enrollments/{id}/approve", leeEnrollment).with(user(operatorId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ENROLLED"));
        mvc.perform(get("/api/v1/enrollments").param("status", "ENROLLED").with(user(lee)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].id").value(contains(leeEnrollment)))
                .andExpect(jsonPath("$.items[0].classTitle").value("스프링 기초"))
                .andExpect(jsonPath("$.items[0].canCancel").value(false));

        //5. 운영자가 수강을 강제로 취소하면 다음 대기자가 승급하는지 확인
        mvc.perform(post("/api/v1/enrollments/{id}/force-cancel", leeEnrollment).with(user(operatorId))
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"reason": "운영 정책 위반"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELED"));
        assertStatus(parkEnrollment, park, "APPLIED", null);

        //6. 대기자가 없을 때 반려하면 점유 인원이 줄고 다시 신청할 수 있는지 확인
        mvc.perform(post("/api/v1/enrollments/{id}/reject", parkEnrollment).with(user(operatorId))
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"reason": "선수 과정 미이수"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELED"));
        assertThat(enrolledCount(classId)).isZero();
        assertThat(apply(classId, park, "APPLIED", null)).isNotEqualTo(parkEnrollment);

        //7. 차수의 수강 건이 모두 첨부 파일로 추출되는지 확인
        String csv = mvc.perform(get("/api/v1/classes/{classId}/enrollments/export", classId).with(user(operatorId)))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, containsString("enrollments.csv")))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(csv.lines()).hasSize(5);
    }

    @Test
    void 동시에_신청해도_정원을_초과하지_않고_대기_순번이_겹치지_않는다() throws Exception {
        //1. 정원이 3명인 차수와 학습자 10명 준비
        UUID classId = insertClass(3);
        List<Callable<Integer>> applies = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            RequestPostProcessor learner = user(insertUser("학습자" + i, Roles.LEARNER));
            applies.add(() -> mvc.perform(post("/api/v1/classes/{classId}/enrollments", classId).with(learner))
                    .andReturn().getResponse().getStatus());
        }

        //2. 동시에 신청하면 모두 저장되는지 확인
        assertThat(runTogether(applies)).hasSize(10).containsOnly(201);

        //3. 3명은 신청, 나머지는 1번부터 7번까지의 대기인지 확인
        assertThat(enrolledCount(classId)).isEqualTo(3);
        assertThat(count(classId, "APPLIED")).isEqualTo(3);
        assertThat(waitingNos(classId)).containsExactly(1, 2, 3, 4, 5, 6, 7);
    }

    @Test
    void 같은_사용자가_동시에_신청해도_한_건만_저장된다() throws Exception {
        //1. 같은 학습자가 같은 차수에 동시에 5번 신청
        UUID classId = insertClass(10);
        RequestPostProcessor learner = user(insertUser("김학습", Roles.LEARNER));
        List<Integer> statuses = runTogether(Collections.nCopies(5,
                () -> mvc.perform(post("/api/v1/classes/{classId}/enrollments", classId).with(learner)).andReturn()
                        .getResponse().getStatus()));

        //2. 한 번만 저장되고 나머지는 오류인지 확인
        assertThat(statuses).containsExactlyInAnyOrder(201, 400, 400, 400, 400);
        assertThat(count(classId, "APPLIED")).isEqualTo(1);
        assertThat(enrolledCount(classId)).isEqualTo(1);
    }

    @Test
    void 동시에_취소해도_빈자리만큼만_승급한다() throws Exception {
        //1. 정원이 2명인 차수에 신청 두 명과 대기 세 명 준비
        UUID classId = insertClass(2);
        List<UUID> learners = new ArrayList<>();
        List<String> enrollments = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            learners.add(insertUser("학습자" + i, Roles.LEARNER));
            enrollments.add(apply(classId, learners.get(i), i < 2 ? "APPLIED" : "WAITING", i < 2 ? null : i - 1));
        }

        //2. 신청한 두 명이 각각 두 번씩 동시에 취소
        List<Callable<Integer>> cancels = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            String enrollmentId = enrollments.get(i % 2);
            RequestPostProcessor learner = user(learners.get(i % 2));
            cancels.add(() -> mvc.perform(delete("/api/v1/enrollments/{id}", enrollmentId).with(learner)).andReturn()
                    .getResponse().getStatus());
        }

        //3. 수강 건마다 한 번만 취소되고 대기 1번과 2번이 승급하는지 확인
        assertThat(runTogether(cancels)).containsExactlyInAnyOrder(204, 204, 400, 400);
        assertStatus(enrollments.get(2), learners.get(2), "APPLIED", null);
        assertStatus(enrollments.get(3), learners.get(3), "APPLIED", null);
        assertStatus(enrollments.get(4), learners.get(4), "WAITING", 1);
        assertThat(enrolledCount(classId)).isEqualTo(2);
    }

    /** 신청하고 상태와 대기 순번을 확인한 뒤 수강 건의 ID를 반환한다. */
    private String apply(UUID classId, UUID userId, String status, Integer waitingNo) throws Exception {
        String response = mvc.perform(post("/api/v1/classes/{classId}/enrollments", classId).with(user(userId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value(status))
                .andExpect(jsonPath("$.waitingNo").value(waitingNo))
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(response, "$.enrollmentId");
    }

    private void assertStatus(String enrollmentId, UUID userId, String status, Integer waitingNo) throws Exception {
        String response = mvc.perform(get("/api/v1/enrollments/{id}", enrollmentId).with(user(userId)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<String>read(response, "$.status")).isEqualTo(status);
        assertThat(JsonPath.<Integer>read(response, "$.waitingNo")).isEqualTo(waitingNo);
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

    private int enrolledCount(UUID classId) {
        return jdbc.queryForObject("SELECT ENROLLED_COUNT FROM CLASS WHERE ID = ?", Integer.class, classId);
    }

    private int count(UUID classId, String status) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM ENROLLMENT WHERE CLASS_ID = ? AND STATUS = ?",
                Integer.class, classId, status);
    }

    private List<Integer> waitingNos(UUID classId) {
        return jdbc.queryForList(
                "SELECT WAITING_NO FROM ENROLLMENT WHERE CLASS_ID = ? AND STATUS = 'WAITING' ORDER BY WAITING_NO",
                Integer.class, classId);
    }

    /** 운영자가 담당하고 지금 신청할 수 있는 모집 중인 차수 */
    private UUID insertClass(int capacity) {
        UUID courseId = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO COURSE (ID, CODE, VERSION_NO, TITLE, DEFAULT_MIN_PROGRESS_RATE, STATUS)
                VALUES (?, ?, 1, '스프링 기초', 80, 'ACTIVE')
                """, courseId, "C_" + courseId);
        UUID classId = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO CLASS (ID, COURSE_ID, COHORT_NAME, TITLE, STATUS, APPLY_START_AT, APPLY_END_AT, CAPACITY, START_DATE, END_DATE)
                VALUES (?, ?, '1기', '스프링 기초', 'OPEN', '2026-01-01 00:00:00+00', '2099-01-31 00:00:00+00', ?, '2099-02-01', '2099-03-31')
                """, classId, courseId, capacity);
        jdbc.update("INSERT INTO CLASS_STAFF (CLASS_ID, USER_ID, STAFF_ROLE) VALUES (?, ?, 'OPERATOR')", classId,
                operatorId);
        return classId;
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
