package com.example.lms.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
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

import com.example.lms.security.JwtService;
import com.jayway.jsonpath.JsonPath;

/**
 * 사용자 관리의 기본 흐름을 API 호출부터 DB까지 이어서 확인한다. 시드의 시스템 관리자가 사용자를 관리하고, 그 결과가 관리된 사용자의
 * 다음 요청에 반영되는지 확인한다. 오류를 반환하는 경우는 {@code UserServiceTest}가 확인한다.
 */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:lms-user-e2e;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
class UserE2ETest {

    private static final String PASSWORD = "initial-pw-1";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private JwtService jwtService;

    private UUID adminId;
    private String admin;

    @BeforeEach
    void 시드의_시스템_관리자의_토큰을_발급한다() {
        adminId = jdbc.queryForObject("SELECT ID FROM USERS WHERE EMAIL = 'admin@example.com'", UUID.class);
        admin = "Bearer " + jwtService.issue(adminId);
    }

    @Test
    void 계정을_생성하고_수정하고_비활성으로_변경하면_토큰을_쓸_수_없다() throws Exception {
        //1. 계정을 생성하고 활성 상태의 학습자인지 확인
        String email = randomEmail();
        String response = mvc.perform(post("/api/v1/users").header(HttpHeaders.AUTHORIZATION, admin)
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"email": "%s", "name": "홍길동", "initialPassword": "%s"}
                                """.formatted(email, PASSWORD)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.roles[*].code").value(contains("LEARNER")))
                // 비밀번호와 그 해시는 응답에 없다
                .andExpect(content().string(not(containsString("assword"))))
                .andReturn().getResponse().getContentAsString();
        String userId = JsonPath.read(response, "$.userId");

        //2. 생성한 계정으로 로그인해 내 정보를 조회
        String user = login(email, PASSWORD);
        mvc.perform(get("/api/v1/auth/context").header(HttpHeaders.AUTHORIZATION, user))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(userId))
                .andExpect(jsonPath("$.name").value("홍길동"));

        //3. 이름을 수정하고 목록에서 조회되는지 확인
        update(userId, "김철수", "ACTIVE");
        mvc.perform(get("/api/v1/users").param("keyword", email).header(HttpHeaders.AUTHORIZATION, admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].userId").value(userId))
                .andExpect(jsonPath("$.items[0].name").value("김철수"))
                .andExpect(jsonPath("$.items[0].roles[*].code").value(contains("LEARNER")));

        //4. 비활성으로 변경하면 이미 발급된 토큰을 쓸 수 없고, 다시 활성으로 변경하면 쓸 수 있는지 확인
        update(userId, "김철수", "INACTIVE");
        mvc.perform(get("/api/v1/auth/context").header(HttpHeaders.AUTHORIZATION, user))
                .andExpect(status().isUnauthorized());
        update(userId, "김철수", "ACTIVE");
        mvc.perform(get("/api/v1/auth/context").header(HttpHeaders.AUTHORIZATION, user)).andExpect(status().isOk());
    }

    @Test
    void 역할을_부여하고_회수하면_같은_토큰의_다음_요청부터_반영된다() throws Exception {
        //1. 학습자 준비. 사용자 목록은 조회할 수 없다
        String email = randomEmail();
        String userId = create(email);
        String user = login(email, PASSWORD);
        mvc.perform(get("/api/v1/users").header(HttpHeaders.AUTHORIZATION, user)).andExpect(status().isForbidden());

        //2. 학습자 역할은 두고 시스템 관리자 역할을 더해 교체
        // 새 역할의 부여자는 현재 사용자이고, 자동으로 부여한 학습자 역할의 부여자는 null인 채로 유지된다
        mvc.perform(put("/api/v1/users/{userId}/user-roles", userId).header(HttpHeaders.AUTHORIZATION, admin)
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"roleIds": ["%s", "%s"]}
                                """.formatted(roleId("LEARNER"), roleId("SYSTEM_ADMIN"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].roleCode").value(contains("LEARNER", "SYSTEM_ADMIN")))
                .andExpect(jsonPath("$[*].grantedBy").value(contains(nullValue(), equalTo(adminId.toString()))));

        //3. 같은 토큰으로 두 역할의 API를 모두 호출할 수 있는지 확인
        mvc.perform(get("/api/v1/users").header(HttpHeaders.AUTHORIZATION, user)).andExpect(status().isOk());
        mvc.perform(get("/api/v1/published-notices").header(HttpHeaders.AUTHORIZATION, user))
                .andExpect(status().isOk());

        //4. 시스템 관리자 역할만 회수하면 그 역할의 권한만 없어지는지 확인
        mvc.perform(delete("/api/v1/users/{userId}/user-roles/{roleId}", userId, roleId("SYSTEM_ADMIN"))
                        .header(HttpHeaders.AUTHORIZATION, admin))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/users/{userId}/user-roles", userId).header(HttpHeaders.AUTHORIZATION, admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].roleCode").value(contains("LEARNER")));
        mvc.perform(get("/api/v1/users").header(HttpHeaders.AUTHORIZATION, user)).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/published-notices").header(HttpHeaders.AUTHORIZATION, user))
                .andExpect(status().isOk());
    }

    @Test
    void 파일로_계정을_등록하고_사용자와_역할_부여_현황을_추출한다() throws Exception {
        //1. 두 명의 등록 파일을 검증. 저장하지 않는다
        String hong = randomEmail();
        String kim = randomEmail();
        MockMultipartFile file = new MockMultipartFile("file", "users.csv", "text/csv", """
                email,name,initialPassword
                %s,홍길동,%s
                %s,김철수,%s
                """.formatted(hong, PASSWORD, kim, PASSWORD).getBytes(StandardCharsets.UTF_8));
        mvc.perform(multipart("/api/v1/users/import").file(file).header(HttpHeaders.AUTHORIZATION, admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mode").value("validate"))
                .andExpect(jsonPath("$.validRows").value(2));
        assertThat(export("/api/v1/users/export", hong)).doesNotContain(hong);

        //2. 같은 파일을 저장하고 등록한 계정으로 로그인
        mvc.perform(multipart("/api/v1/users/import").file(file).param("mode", "commit")
                        .header(HttpHeaders.AUTHORIZATION, admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mode").value("commit"))
                .andExpect(jsonPath("$.createdCount").value(2));
        login(hong, PASSWORD);

        //3. 검색어에 일치하는 사용자만 추출되는지 확인
        assertThat(export("/api/v1/users/export", hong)).contains(hong + ",홍길동,ACTIVE,LEARNER,")
                .doesNotContain(kim);

        //4. 부여 현황에 두 계정의 학습자 역할이 있는지 확인
        assertThat(export("/api/v1/user-roles/export", null)).contains(hong + ",홍길동,").contains(kim + ",김철수,")
                .contains(",LEARNER,학습자,");
    }

    @Test
    void 역할과_상태로_사용자를_조회한다() throws Exception {
        //1. 운영자 역할을 가진 활성 사용자만 조회되는지 확인
        mvc.perform(get("/api/v1/users").param("roleId", roleId("COURSE_OPERATOR").toString())
                        .param("status", "ACTIVE").param("sort", "name,asc").header(HttpHeaders.AUTHORIZATION, admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].email").value(hasItem("operator@example.com")))
                .andExpect(jsonPath("$.items[*].email").value(not(hasItem("instructor@example.com"))));
    }

    private String create(String email) throws Exception {
        String response = mvc.perform(post("/api/v1/users").header(HttpHeaders.AUTHORIZATION, admin)
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"email": "%s", "name": "홍길동", "initialPassword": "%s"}
                                """.formatted(email, PASSWORD)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(response, "$.userId");
    }

    private void update(String userId, String name, String userStatus) throws Exception {
        mvc.perform(put("/api/v1/users/{userId}", userId).header(HttpHeaders.AUTHORIZATION, admin)
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"name": "%s", "status": "%s"}
                                """.formatted(name, userStatus)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value(name))
                .andExpect(jsonPath("$.status").value(userStatus));
    }

    /** csv 파일을 내려받아 내용을 반환한다. 검색어가 null이면 조건 없이 추출한다. */
    private String export(String path, String keyword) throws Exception {
        var request = get(path).header(HttpHeaders.AUTHORIZATION, admin);
        if (keyword != null) {
            request.param("keyword", keyword);
        }
        byte[] body = mvc.perform(request)
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, containsString("attachment")))
                .andReturn().getResponse().getContentAsByteArray();
        return new String(body, StandardCharsets.UTF_8);
    }

    /** @return Authorization 헤더의 값 */
    private String login(String email, String password) throws Exception {
        String response = mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content("""
                        {"email": "%s", "password": "%s"}
                        """.formatted(email, password)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return "Bearer " + JsonPath.read(response, "$.accessToken");
    }

    private UUID roleId(String code) {
        return jdbc.queryForObject("SELECT ID FROM ROLE WHERE CODE = ?", UUID.class, code);
    }

    private static String randomEmail() {
        return UUID.randomUUID() + "@example.com";
    }
}
