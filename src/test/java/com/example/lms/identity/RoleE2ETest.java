package com.example.lms.identity;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import com.example.lms.security.JwtService;
import com.jayway.jsonpath.JsonPath;

/**
 * 역할 관리의 기본 흐름을 API 호출부터 DB까지 이어서 확인한다. 시드의 시스템 관리자가 역할을 관리하고, 권한의 변경이 그 역할을 가진
 * 사용자의 다음 요청에 반영되는지 확인한다. 오류를 반환하는 경우는 {@code RoleServiceTest}가 확인한다.
 */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:lms-role-e2e;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
class RoleE2ETest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private JwtService jwtService;

    private String admin;

    @BeforeEach
    void 시드의_시스템_관리자의_토큰을_발급한다() {
        admin = "Bearer " + jwtService.issue(
                jdbc.queryForObject("SELECT ID FROM USERS WHERE EMAIL = 'admin@example.com'", UUID.class));
    }

    @Test
    void 역할을_생성하고_수정하고_삭제한다() throws Exception {
        //1. 권한 목록에서 부여할 권한 선택
        String noticeRead = permissionId("notice:read");
        String roleRead = permissionId("role:read");
        String userRead = permissionId("user:read");

        //2. 권한 둘을 부여하는 역할을 생성
        String response = mvc.perform(post("/api/v1/roles").header(HttpHeaders.AUTHORIZATION, admin)
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"code": "CONTENT_VIEWER", "name": "콘텐츠 담당자", "permissionIds": ["%s", "%s"]}
                                """.formatted(noticeRead, roleRead)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.system").value(false))
                .andExpect(jsonPath("$.permissions[*].code").value(containsInAnyOrder("notice:read", "role:read")))
                .andReturn().getResponse().getContentAsString();
        String roleId = JsonPath.read(response, "$.id");

        //3. 이름과 권한을 수정하고 상세에서 확인
        mvc.perform(put("/api/v1/roles/{roleId}", roleId).header(HttpHeaders.AUTHORIZATION, admin)
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"name": "바꾼 이름", "description": "설명", "permissionIds": ["%s", "%s"]}
                                """.formatted(roleRead, userRead)))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/roles/{roleId}", roleId).header(HttpHeaders.AUTHORIZATION, admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("CONTENT_VIEWER"))
                .andExpect(jsonPath("$.name").value("바꾼 이름"))
                .andExpect(jsonPath("$.description").value("설명"))
                .andExpect(jsonPath("$.permissions[*].code").value(contains("role:read", "user:read")));

        //4. 목록에 사용자 수, 권한 수와 함께 조회되는지 확인
        mvc.perform(get("/api/v1/roles").param("keyword", "바꾼").header(HttpHeaders.AUTHORIZATION, admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].id").value(contains(roleId)))
                .andExpect(jsonPath("$.items[0].userCount").value(0))
                .andExpect(jsonPath("$.items[0].permissionCount").value(2));

        //5. 삭제하면 조회되지 않는지 확인
        mvc.perform(delete("/api/v1/roles/{roleId}", roleId).header(HttpHeaders.AUTHORIZATION, admin))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/roles/{roleId}", roleId).header(HttpHeaders.AUTHORIZATION, admin))
                .andExpect(status().isNotFound());
    }

    @Test
    void 역할의_권한을_수정하면_그_역할을_가진_사용자의_다음_요청부터_반영된다() throws Exception {
        //1. 설문 관리자의 토큰 준비. 역할 목록은 조회할 수 없다
        String surveyManager = "Bearer " + jwtService.issue(
                jdbc.queryForObject("SELECT ID FROM USERS WHERE EMAIL = 'survey@example.com'", UUID.class));
        mvc.perform(get("/api/v1/roles").header(HttpHeaders.AUTHORIZATION, surveyManager))
                .andExpect(status().isForbidden());

        //2. 설문 관리자 역할의 권한을 역할 조회로 교체
        UUID roleId = jdbc.queryForObject("SELECT ID FROM ROLE WHERE CODE = 'SURVEY_MANAGER'", UUID.class);
        mvc.perform(put("/api/v1/roles/{roleId}", roleId).header(HttpHeaders.AUTHORIZATION, admin)
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"name": "설문 관리자", "permissionIds": ["%s"]}
                                """.formatted(permissionId("role:read"))))
                .andExpect(status().isOk());

        //3. 같은 토큰으로 역할 목록을 조회할 수 있고 교체한 권한만 있는지 확인
        mvc.perform(get("/api/v1/roles").header(HttpHeaders.AUTHORIZATION, surveyManager)).andExpect(status().isOk());
        mvc.perform(get("/api/v1/auth/context").header(HttpHeaders.AUTHORIZATION, surveyManager))
                .andExpect(jsonPath("$.permissions").value(contains("role:read")));
    }

    /** 권한 목록 API에서 그 코드의 권한 ID를 찾는다. */
    private String permissionId(String code) throws Exception {
        String response = mvc.perform(get("/api/v1/permissions").header(HttpHeaders.AUTHORIZATION, admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").value(hasSize(89)))
                .andReturn().getResponse().getContentAsString();
        List<String> ids = JsonPath.read(response, "$[?(@.code=='" + code + "')].id");
        return ids.get(0);
    }
}
