package com.example.lms.notice;

import static org.hamcrest.Matchers.contains;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import com.example.lms.notice.common.NoticePermissions;
import com.example.lms.security.AuthContextLoader;
import com.example.lms.security.CurrentUser;
import com.example.lms.security.Roles;
import com.jayway.jsonpath.JsonPath;

/**
 * 관리자가 게시한 공지를 학습자가 보고 읽는 기본 흐름을 API 호출부터 DB까지 이어서 확인한다. 로그인은 {@link NoticeE2ETest}와 같은
 * 방식이다.
 */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:lms-published-e2e;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
class PublishedNoticeE2ETest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    private RequestPostProcessor manager;
    private RequestPostProcessor learner;

    @BeforeEach
    void login() {
        manager = login(Roles.NOTICE_MANAGER, Set.of(NoticePermissions.CREATE, NoticePermissions.PUBLISH));
        learner = login(Roles.LEARNER, Set.of(NoticePermissions.READ, NoticePermissions.MARK_READ));
    }

    @Test
    void 게시된_공지를_목록과_상세에서_보고_읽음_처리한다() throws Exception {
        //1. 관리자가 공지를 작성해 게시
        String title = "공지 " + UUID.randomUUID();
        String noticeId = publish(title);

        //2. 학습자의 목록에 읽지 않은 공지로 조회되는지 확인
        mvc.perform(get("/api/v1/published-notices").param("keyword", title).with(learner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].id").value(contains(noticeId)))
                .andExpect(jsonPath("$.items[0].read").value(false));

        //3. 읽음 처리
        mvc.perform(post("/api/v1/notices/{noticeId}/notice-reads", noticeId).with(learner))
                .andExpect(status().isNoContent());

        //4. 상세에 읽은 공지로 조회되는지 확인
        mvc.perform(get("/api/v1/published-notices/{noticeId}", noticeId).with(learner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value(title))
                .andExpect(jsonPath("$.read").value(true));
    }

    /** 관리자가 전체 공지를 작성해 게시한다. */
    private String publish(String title) throws Exception {
        String body = """
                {"title": "%s", "content": "본문", "type": "GENERAL", "startAt": "2026-03-01T09:00:00+09:00"}
                """.formatted(title);
        String response = mvc.perform(post("/api/v1/notices").with(manager).contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String noticeId = JsonPath.read(response, "$.id");
        mvc.perform(post("/api/v1/notices/{noticeId}/publish", noticeId).with(manager))
                .andExpect(status().isNoContent());
        return noticeId;
    }

    private RequestPostProcessor login(String role, Set<String> permissions) {
        UUID userId = UUID.randomUUID();
        jdbc.update("INSERT INTO USERS (ID, EMAIL, PASSWORD_HASH, NAME) VALUES (?, ?, '-', '사용자')", userId,
                userId + "@example.com");
        CurrentUser user = new CurrentUser(userId, "tester", List.of(), Map.of(role, permissions));
        return authentication(AuthContextLoader.authenticationOf(user));
    }
}
