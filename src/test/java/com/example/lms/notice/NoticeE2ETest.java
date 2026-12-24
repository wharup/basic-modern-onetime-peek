package com.example.lms.notice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import com.example.lms.classes.common.ClassPermissions;
import com.example.lms.notice.common.NoticePermissions;
import com.example.lms.security.AuthContextLoader;
import com.example.lms.security.CurrentUser;
import com.example.lms.security.Roles;
import com.jayway.jsonpath.JsonPath;

/**
 * 공지 관리의 기본 흐름을 API 호출부터 DB까지 이어서 확인한다. 오류를 반환하는 경우는 {@code NoticeServiceTest}가 확인한다. 보안
 * 필터는 켜 두고, 토큰으로 사용자를 읽는 부분만 요청에 사용자를 직접 넣어 대신한다.
 */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:lms-notice-e2e;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
class NoticeE2ETest {

    private static final Set<String> PERMISSIONS = Set.of(NoticePermissions.READ, NoticePermissions.CREATE,
            NoticePermissions.UPDATE, NoticePermissions.DELETE, NoticePermissions.PUBLISH, NoticePermissions.ARCHIVE,
            ClassPermissions.READ);

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void 공지를_작성하고_수정하고_게시하고_보관한다() throws Exception {
        //1. 공지 관리자로 로그인
        UUID managerId = insertUser("김관리");
        RequestPostProcessor manager = login(managerId, Roles.NOTICE_MANAGER);

        //2. 작성하고 DRAFT인지 확인
        // 작성 요청에 고정과 팝업 여부가 누락된 경우 false이다
        String noticeId = create(manager, null, "처음 제목");
        mvc.perform(get("/api/v1/notices/{noticeId}", noticeId).with(manager))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("처음 제목"))
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.pinned").value(false))
                .andExpect(jsonPath("$.popup").value(false))
                .andExpect(jsonPath("$.authorId").value(managerId.toString()));

        //3. 수정
        update(manager, noticeId, "바꾼 제목");

        //4. 게시하고 변경된 제목과 PUBLISHED인지 확인
        mvc.perform(post("/api/v1/notices/{noticeId}/publish", noticeId).with(manager))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/notices/{noticeId}", noticeId).with(manager))
                .andExpect(jsonPath("$.title").value("바꾼 제목"))
                .andExpect(jsonPath("$.status").value("PUBLISHED"));

        //5. 보관하고 ARCHIVED인지 확인
        mvc.perform(post("/api/v1/notices/{noticeId}/archive", noticeId).with(manager))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/notices/{noticeId}", noticeId).with(manager))
                .andExpect(jsonPath("$.status").value("ARCHIVED"));

        //6. 변경 이력 확인
        // 이력은 최근 것부터이고 변경 전의 공지를 담는다. 작성은 이력을 남기지 않는다
        mvc.perform(get("/api/v1/notices/{noticeId}/notice-histories", noticeId).with(manager))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].action").value(contains("ARCHIVE", "PUBLISH", "UPDATE")))
                .andExpect(jsonPath("$.items[*].beforeData.status").value(contains("PUBLISHED", "DRAFT", "DRAFT")))
                .andExpect(jsonPath("$.items[*].beforeData.title").value(contains("바꾼 제목", "바꾼 제목", "처음 제목")))
                .andExpect(jsonPath("$.items[*].editorName").value(contains("김관리", "김관리", "김관리")));
    }

    @Test
    void 게시된_공지를_읽음_기록을_삭제하며_수정한다() throws Exception {
        //1. 다른 사용자가 읽은 게시된 공지 준비
        RequestPostProcessor manager = login(insertUser("김관리"), Roles.NOTICE_MANAGER);
        String noticeId = create(manager, null, "처음 제목");
        mvc.perform(post("/api/v1/notices/{noticeId}/publish", noticeId).with(manager))
                .andExpect(status().isNoContent());
        jdbc.update("INSERT INTO NOTICE_READ (ID, NOTICE_ID, USER_ID) VALUES (?, ?, ?)", UUID.randomUUID(),
                UUID.fromString(noticeId), insertUser("박학습"));

        //2. 읽음 기록을 삭제하며 수정하고, 게시 상태는 그대로인지 확인
        mvc.perform(put("/api/v1/notices/{noticeId}", noticeId).with(manager).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title": "바꾼 제목", "content": "본문", "type": "GENERAL",
                                 "startAt": "2026-03-01T09:00:00+09:00", "resetReadStatus": true}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("바꾼 제목"))
                .andExpect(jsonPath("$.status").value("PUBLISHED"));

        //3. 읽음 기록이 모두 없는지 확인
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM NOTICE_READ WHERE NOTICE_ID = ?", Long.class,
                UUID.fromString(noticeId))).isZero();

        //4. 읽음 기록을 삭제했다는 사실이 이력에 남았는지 확인
        mvc.perform(get("/api/v1/notices/{noticeId}/notice-histories", noticeId).with(manager))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].action").value("UPDATE"))
                .andExpect(jsonPath("$.items[0].readReset").value(true));
    }

    @Test
    void 수정한_적이_있는_작성_중인_공지를_이력과_함께_삭제한다() throws Exception {
        //1. 이력이 있는 작성 중인 공지 준비 (작성 후 수정)
        RequestPostProcessor manager = login(insertUser("김관리"), Roles.NOTICE_MANAGER);
        String noticeId = create(manager, null, "지울 공지");
        update(manager, noticeId, "지울 공지");

        //2. 삭제
        mvc.perform(delete("/api/v1/notices/{noticeId}", noticeId).with(manager)).andExpect(status().isNoContent());

        //3. 공지와 이력이 모두 없는지 확인
        mvc.perform(get("/api/v1/notices/{noticeId}", noticeId).with(manager)).andExpect(status().isNotFound());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM NOTICE_HISTORY WHERE NOTICE_ID = ?", Long.class,
                UUID.fromString(noticeId))).isZero();
    }

    @Test
    void 운영자는_운영하는_차수에_공지를_작성하고_그_차수의_공지만_목록에서_조회한다() throws Exception {
        //1. 운영자로 지정된 차수와 전체 공지 준비
        UUID operatorId = insertUser("이운영");
        UUID classId = insertClass();
        jdbc.update("INSERT INTO CLASS_STAFF (CLASS_ID, USER_ID, STAFF_ROLE) VALUES (?, ?, 'OPERATOR')", classId,
                operatorId);
        create(login(insertUser("김관리"), Roles.NOTICE_MANAGER), null, "전체 공지");

        //2. 운영자로 로그인해 그 차수에 공지 작성
        RequestPostProcessor operator = login(operatorId, Roles.COURSE_OPERATOR);

        String noticeId = create(operator, classId, "차수 공지");

        //3. 목록에 그 차수의 공지만 조회되고 상세도 조회할 수 있는지 확인
        mvc.perform(get("/api/v1/notices").with(operator))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].id").value(contains(noticeId)))
                .andExpect(jsonPath("$.items[0].classId").value(classId.toString()));
        mvc.perform(get("/api/v1/notices/{noticeId}", noticeId).with(operator)).andExpect(status().isOk());
    }

    private String create(RequestPostProcessor user, UUID classId, String title) throws Exception {
        String body = """
                {"classId": %s, "title": "%s", "content": "본문", "type": "GENERAL", "startAt": "2026-03-01T09:00:00+09:00"}
                """.formatted(classId == null ? null : "\"" + classId + "\"", title);
        String response = mvc.perform(post("/api/v1/notices").with(user).contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(response, "$.id");
    }

    private void update(RequestPostProcessor user, String noticeId, String title) throws Exception {
        String body = """
                {"title": "%s", "content": "바꾼 본문", "type": "URGENT", "startAt": "2026-03-01T09:00:00+09:00"}
                """.formatted(title);
        mvc.perform(put("/api/v1/notices/{noticeId}", noticeId).with(user).contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value(title));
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

    private static RequestPostProcessor login(UUID userId, String role) {
        CurrentUser user = new CurrentUser(userId, "tester", List.of(), Map.of(role, PERMISSIONS));
        return authentication(AuthContextLoader.authenticationOf(user));
    }
}
