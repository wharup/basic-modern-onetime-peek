package com.example.lms.classes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.nullValue;
import static org.hamcrest.Matchers.startsWith;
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
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import com.example.lms.security.AuthContextLoader;
import com.example.lms.security.Roles;
import com.jayway.jsonpath.JsonPath;

/**
 * 차수의 개설부터 마감까지의 기본 흐름을 API 호출부터 DB까지 이어서 확인한다. 사용자는 시드의 역할과 권한을 그대로 가진다. 오류를
 * 반환하는 경우는 {@code ClassServiceTest}와 {@code LessonServiceTest}가 확인한다.
 */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:lms-class-e2e;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
class ClassE2ETest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private AuthContextLoader authContextLoader;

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
    void 차수를_개설하고_담당자를_지정하고_모집을_시작하고_마감한다() throws Exception {
        //1. 총괄 관리자가 차시가 둘인 과정으로 차수를 개설. 과정 종류가 복사되고 표준 차시가 복제된다
        String title = "스프링 " + UUID.randomUUID();
        String response = mvc.perform(post("/api/v1/classes").with(user(managerId))
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"courseId": "%s", "cohortName": "1기", "title": "%s", "description": "설명",
                                 "applyStartAt": "2026-01-01T00:00:00+09:00", "applyEndAt": "2099-01-31T00:00:00+09:00",
                                 "capacity": 30, "startDate": "2099-02-01", "endDate": "2099-03-31"}
                                """.formatted(insertCourse(), title)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.courseType").value("CERTIFICATION"))
                .andExpect(jsonPath("$.minProgressRate").value(70.0))
                .andExpect(jsonPath("$.applyStartAt").value("2025-12-31T15:00:00Z"))
                .andExpect(jsonPath("$.copied.lessons").value(2))
                .andReturn().getResponse().getContentAsString();
        String classId = JsonPath.read(response, "$.id");

        //2. 운영자와 강사를 지정
        mvc.perform(put("/api/v1/classes/{classId}/assignees", classId).with(user(managerId))
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"operatorIds": ["%s"], "instructorIds": ["%s"]}
                                """.formatted(operatorId, instructorId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.operators[*].name").value(contains("이운영")))
                .andExpect(jsonPath("$.instructors[*].name").value(contains("박강사")));

        //3. 준비 상태의 차수는 담당자에게만 조회되고 학습자에게는 조회되지 않는지 확인
        mvc.perform(get("/api/v1/classes/{classId}", classId).with(user(instructorId))).andExpect(status().isOk());
        mvc.perform(get("/api/v1/classes/{classId}", classId).with(user(learnerId)))
                .andExpect(status().isNotFound());

        //4. 운영자가 정보를 수정하고 모집을 시작
        mvc.perform(put("/api/v1/classes/{classId}", classId).with(user(operatorId))
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"cohortName": "2기", "title": "%s", "applyStartAt": "2026-01-01T00:00:00Z",
                                 "applyEndAt": "2099-01-31T00:00:00Z", "capacity": 20, "minProgressRate": 80,
                                 "startDate": "2099-02-01", "endDate": "2099-03-31"}
                                """.formatted(title)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cohortName").value("2기"))
                .andExpect(jsonPath("$.description").value(nullValue()));
        mvc.perform(post("/api/v1/classes/{classId}/open", classId).with(user(operatorId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.warnings").value(empty()));

        //5. 학습자의 목록에 신청할 수 있는 차수로 조회되는지 확인
        mvc.perform(get("/api/v1/classes").param("keyword", title).param("applyStatus", "OPEN")
                        .with(user(learnerId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].id").value(contains(classId)))
                .andExpect(jsonPath("$.items[0].capacity").value(20))
                .andExpect(jsonPath("$.items[0].lessonCount").value(2))
                .andExpect(jsonPath("$.items[0].operators[*].name").value(contains("이운영")))
                .andExpect(jsonPath("$.totalElements").value(1));

        //6. 운영자가 마감하면 신청할 수 없는 차수로 조회되는지 확인
        mvc.perform(post("/api/v1/classes/{classId}/close", classId).with(user(operatorId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CLOSED"));
        mvc.perform(get("/api/v1/classes/{classId}", classId).with(user(learnerId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CLOSED"))
                .andExpect(jsonPath("$.applyStatus").value("CLOSED"));
    }

    @Test
    void 차시를_등록하고_수정하고_삭제하고_파일에서_가져온다() throws Exception {
        //1. 운영자가 담당하는 준비 상태의 차수에 차시를 등록
        UUID classId = insertClass("스프링 기초", operatorId);
        String response = mvc.perform(post("/api/v1/classes/{classId}/lessons", classId).with(user(operatorId))
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"title": "1강", "sortOrder": 1, "durationSec": 600, "contentUrl": "/1.mp4"}
                                """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String lessonId = JsonPath.read(response, "$.lessonId");

        //2. 차시를 수정
        mvc.perform(put("/api/v1/classes/{classId}/lessons/{lessonId}", classId, lessonId).with(user(operatorId))
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"title": "소개", "sortOrder": 9, "durationSec": 300}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("소개"));

        //3. 파일을 검증한 뒤 저장
        importLessons(classId, "validate")
                .andExpect(jsonPath("$.totalRows").value(2))
                .andExpect(jsonPath("$.validRows").value(2));
        importLessons(classId, "commit").andExpect(jsonPath("$.createdCount").value(2));

        //4. 모든 차시가 정렬 순서대로 조회되는지 확인
        mvc.perform(get("/api/v1/classes/{classId}/lessons", classId).with(user(operatorId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].title").value(contains("가", "나", "소개")))
                .andExpect(jsonPath("$[0].contentUrl").value("/a.mp4"));

        //5. 차시를 삭제하면 조회되지 않는지 확인
        mvc.perform(delete("/api/v1/classes/{classId}/lessons/{lessonId}", classId, lessonId)
                        .with(user(operatorId)))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/classes/{classId}/lessons", classId).with(user(operatorId)))
                .andExpect(jsonPath("$[*].title").value(contains("가", "나")));
    }

    @Test
    void 운영자가_담당하는_차수를_조회하고_추출한다() throws Exception {
        //1. 운영자가 담당하는 차수와 담당하지 않는 차수 저장
        String title = "추출 " + UUID.randomUUID();
        UUID classId = insertClass(title, operatorId);
        insertClass(title, instructorId);

        //2. 담당 차수의 목록에 담당하는 차수만 조회되는지 확인
        mvc.perform(get("/api/v1/classes").param("mine", "true").param("keyword", title).with(user(operatorId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].id").value(contains(classId.toString())));

        //3. 담당하는 차수만 첨부 파일로 추출되는지 확인
        String csv = mvc.perform(get("/api/v1/classes/export").param("keyword", title).with(user(operatorId)))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, startsWith("attachment")))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, containsString("classes.csv")))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(csv.lines()).hasSize(2);
        assertThat(csv.lines().toList().get(1)).startsWith(classId + "," + title + ",1기,DRAFT,").endsWith(",이운영,");
    }

    private ResultActions importLessons(UUID classId, String mode) throws Exception {
        String content = "title,sortOrder,durationSec,contentUrl\n나,2,300,\n가,1,600,/a.mp4\n";
        return mvc.perform(multipart("/api/v1/classes/{classId}/lessons/import", classId)
                        .file(new MockMultipartFile("file", "lessons.csv", "text/csv",
                                content.getBytes(StandardCharsets.UTF_8)))
                        .param("mode", mode).with(user(operatorId)))
                .andExpect(status().isOk());
    }

    /** 기본 최소 진도율이 70%이고 차시가 둘인 사용 중인 자격 과정 */
    private UUID insertCourse() {
        UUID courseId = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO COURSE (ID, CODE, VERSION_NO, TITLE, COURSE_TYPE, DEFAULT_MIN_PROGRESS_RATE, STATUS)
                VALUES (?, ?, 1, '스프링 기초', 'CERTIFICATION', 70, 'ACTIVE')
                """, courseId, "C_" + courseId);
        for (int i = 1; i <= 2; i++) {
            jdbc.update("""
                    INSERT INTO COURSE_LESSON (ID, COURSE_ID, TITLE, SORT_ORDER, DURATION_SEC)
                    VALUES (?, ?, '차시', ?, 600)
                    """, UUID.randomUUID(), courseId, i);
        }
        return courseId;
    }

    private UUID insertClass(String title, UUID operatorId) {
        UUID classId = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO CLASS (ID, COURSE_ID, COHORT_NAME, TITLE, APPLY_START_AT, APPLY_END_AT, CAPACITY, START_DATE, END_DATE)
                VALUES (?, ?, '1기', ?, '2026-01-01 00:00:00+00', '2099-01-31 00:00:00+00', 30, '2099-02-01', '2099-03-31')
                """, classId, insertCourse(), title);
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
