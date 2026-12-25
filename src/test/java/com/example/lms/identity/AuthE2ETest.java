package com.example.lms.identity;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.jayway.jsonpath.JsonPath;

/**
 * 시드의 계정으로 로그인해 받은 토큰으로 API를 호출하는 흐름을 확인한다. 토큰의 사용자, 역할, 권한은 요청마다 DB에서 읽는다. 로그인과
 * 권한 조회에서 오류를 반환하는 경우는 {@code AuthServiceTest}가 확인한다.
 */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:lms-auth-e2e;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
class AuthE2ETest {

    @Autowired
    private MockMvc mvc;

    @Value("${app.seed.password}")
    private String password;

    @Test
    void 로그인한_토큰으로_내_역할과_권한을_조회한다() throws Exception {
        //1. 학습자로 로그인
        String token = login("learner1@example.com");

        //2. 학습자의 역할과 권한이 조회되는지 확인
        mvc.perform(get("/api/v1/auth/context").header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("학습자일"))
                .andExpect(jsonPath("$.roles[*].code").value(contains("LEARNER")))
                .andExpect(jsonPath("$.permissions").value(hasSize(20)))
                .andExpect(jsonPath("$.permissions").value(hasItems("notice:read", "notice_read:create")));
    }

    @Test
    void 역할이_부여하는_권한의_API만_호출할_수_있다() throws Exception {
        //1. 시스템 관리자는 사용자를 조회하고, 업무 API인 공지 목록은 조회할 수 없는지 확인
        String admin = login("admin@example.com");
        mvc.perform(get("/api/v1/users").header(HttpHeaders.AUTHORIZATION, admin)).andExpect(status().isOk());
        mvc.perform(get("/api/v1/notices").header(HttpHeaders.AUTHORIZATION, admin))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.details.permission").value("notice:read"));

        //2. 학습자는 게시된 공지를 조회하고, 사용자는 조회할 수 없는지 확인
        String learner = login("learner1@example.com");
        mvc.perform(get("/api/v1/published-notices").header(HttpHeaders.AUTHORIZATION, learner))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/users").header(HttpHeaders.AUTHORIZATION, learner))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.details.permission").value("user:read"));

        //3. 공지 관리자는 권한에 사용자 관리가 없고 공지 목록을 조회하는지 확인
        String noticeManager = login("notice@example.com");
        mvc.perform(get("/api/v1/auth/context").header(HttpHeaders.AUTHORIZATION, noticeManager))
                .andExpect(jsonPath("$.permissions").value(not(hasItem("user:read"))));
        mvc.perform(get("/api/v1/notices").header(HttpHeaders.AUTHORIZATION, noticeManager))
                .andExpect(status().isOk());
    }

    /** @return Authorization 헤더의 값 */
    private String login(String email) throws Exception {
        String response = mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content("""
                        {"email": "%s", "password": "%s"}
                        """.formatted(email, password)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(response, "$.tokenType") + " " + JsonPath.read(response, "$.accessToken");
    }
}
