package com.example.lms.classes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import com.example.lms.security.AuthContextLoader;
import com.example.lms.security.Roles;

/**
 * 학습 진도의 저장과 조회, 추출을 API 호출부터 DB까지 이어서 확인한다. 저장 간격을 기다리지 않도록 직전 저장 일시를 DB에서 앞당긴다.
 * 오류를 반환하는 경우는 {@code LessonProgressServiceTest}가 확인한다.
 */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:lms-lesson-progress-e2e;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
class LessonProgressE2ETest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private AuthContextLoader authContextLoader;

    @Test
    void 차시를_시청하며_진도를_저장하면_차시가_완료되고_진도율이_갱신된다() throws Exception {
        //1. 재생 시간이 10초와 600초인 차시가 있는 차수를 수강 중인 학습자 준비
        UUID learner = insertUser("김학습", Roles.LEARNER);
        UUID instructor = insertUser("박강사", Roles.COURSE_INSTRUCTOR);
        UUID classId = insertClass(instructor);
        UUID first = insertLesson(classId, 1, 10);
        insertLesson(classId, 2, 600);
        UUID enrollmentId = insertEnrollment(classId, learner);

        //2. 처음 위치를 저장하면 시청 시간은 0인지 확인
        save(enrollmentId, first, learner, 0)
                .andExpect(jsonPath("$.watchedSec").value(0))
                .andExpect(jsonPath("$.completed").value(false));

        //3. 10초 뒤에 끝까지 재생한 위치를 저장하면 완료되고 진도율이 50%인지 확인
        jdbc.update("""
                UPDATE LESSON_PROGRESS SET LAST_HEARTBEAT_AT = DATEADD(SECOND, -10, LAST_HEARTBEAT_AT)
                WHERE ENROLLMENT_ID = ?
                """, enrollmentId);
        save(enrollmentId, first, learner, 10)
                .andExpect(jsonPath("$.lastPositionSec").value(10))
                .andExpect(jsonPath("$.watchedSec").value(10))
                .andExpect(jsonPath("$.completed").value(true))
                .andExpect(jsonPath("$.progressRate").value(50.0));

        //4. 차시별 진도와 수강 상세에 저장한 값이 조회되는지 확인
        mvc.perform(get("/api/v1/enrollments/{id}/lesson-progresses", enrollmentId).with(user(learner)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].sortOrder").value(contains(1, 2)))
                .andExpect(jsonPath("$[*].watchedSec").value(contains(10, 0)))
                .andExpect(jsonPath("$[*].completed").value(contains(true, false)));
        mvc.perform(get("/api/v1/enrollments/{id}", enrollmentId).with(user(learner)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.progressRate").value(50.0))
                .andExpect(jsonPath("$.completedLessons").value(1))
                .andExpect(jsonPath("$.totalLessons").value(2));

        //5. 강사가 담당하는 차수의 진도를 첨부 파일로 추출하는지 확인
        String csv = mvc.perform(get("/api/v1/classes/{classId}/lesson-progresses/export", classId)
                        .with(user(instructor)))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, containsString("lesson-progresses.csv")))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(csv.lines()).hasSize(3);
        assertThat(csv.lines().toList().get(1)).startsWith(enrollmentId + ",김학습,")
                .contains(",ENROLLED,50.00,1,차시,10,10,true,");
    }

    private ResultActions save(UUID enrollmentId, UUID lessonId, UUID userId, int positionSec) throws Exception {
        return mvc.perform(put("/api/v1/enrollments/{id}/lesson-progresses/{lessonId}", enrollmentId, lessonId)
                        .with(user(userId)).contentType(MediaType.APPLICATION_JSON).content("""
                                {"positionSec": %d}
                                """.formatted(positionSec)))
                .andExpect(status().isOk());
    }

    /** 강사가 담당하는 모집 중인 차수 */
    private UUID insertClass(UUID instructorId) {
        UUID courseId = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO COURSE (ID, CODE, VERSION_NO, TITLE, DEFAULT_MIN_PROGRESS_RATE, STATUS)
                VALUES (?, ?, 1, '스프링 기초', 80, 'ACTIVE')
                """, courseId, "C_" + courseId);
        UUID classId = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO CLASS (ID, COURSE_ID, COHORT_NAME, TITLE, STATUS, APPLY_START_AT, APPLY_END_AT, CAPACITY, START_DATE, END_DATE)
                VALUES (?, ?, '1기', '스프링 기초', 'OPEN', '2026-01-01 00:00:00+00', '2099-01-31 00:00:00+00', 10, '2026-02-01', '2099-03-31')
                """, classId, courseId);
        jdbc.update("INSERT INTO CLASS_STAFF (CLASS_ID, USER_ID, STAFF_ROLE) VALUES (?, ?, 'INSTRUCTOR')", classId,
                instructorId);
        return classId;
    }

    private UUID insertLesson(UUID classId, int sortOrder, int durationSec) {
        UUID lessonId = UUID.randomUUID();
        jdbc.update("INSERT INTO LESSON (ID, CLASS_ID, TITLE, SORT_ORDER, DURATION_SEC) VALUES (?, ?, '차시', ?, ?)",
                lessonId, classId, sortOrder, durationSec);
        return lessonId;
    }

    private UUID insertEnrollment(UUID classId, UUID userId) {
        UUID enrollmentId = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO ENROLLMENT (ID, USER_ID, CLASS_ID, STATUS, APPROVED_AT)
                VALUES (?, ?, ?, 'ENROLLED', CURRENT_TIMESTAMP)
                """, enrollmentId, userId, classId);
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
