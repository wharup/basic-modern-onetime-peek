package com.example.lms.learning;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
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

import com.example.lms.identity.common.PermissionCatalog;
import com.example.lms.identity.common.PermissionCatalog.RoleDefinition;
import com.example.lms.security.AuthContextLoader;
import com.example.lms.security.CurrentUser;
import com.example.lms.security.Roles;
import com.jayway.jsonpath.JsonPath;

/**
 * 과제 관리의 기본 흐름을 API 호출부터 DB까지 이어서 확인한다. 오류를 반환하는 경우는 {@code AssignmentServiceTest}가 확인한다.
 * 사용자는 기본 데이터의 운영자와 학습자이고 권한은 기본 역할의 권한이다.
 */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:lms-assignment-e2e;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
class AssignmentE2ETest {

    private static final String CLASS_ASSIGNMENTS = "/api/v1/classes/{classId}/assignments";
    private static final String ASSIGNMENT = "/api/v1/assignments/{assignmentId}";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void 운영자가_과제를_등록하고_수정하고_삭제하면_학습자의_과제_목록에_반영된다() throws Exception {
        //1. 운영자가 운영하는 차수와 그 차수를 수강 중인 학습자 준비
        UUID operatorId = userId("operator@example.com");
        UUID learnerId = userId("learner1@example.com");
        RequestPostProcessor operator = user(operatorId, Roles.COURSE_OPERATOR);
        RequestPostProcessor learner = user(learnerId, Roles.LEARNER);
        UUID classId = insertClass();
        jdbc.update("INSERT INTO CLASS_STAFF (CLASS_ID, USER_ID, STAFF_ROLE) VALUES (?, ?, 'OPERATOR')", classId,
                operatorId);
        jdbc.update("INSERT INTO ENROLLMENT (ID, CLASS_ID, USER_ID, STATUS) VALUES (?, ?, ?, 'ENROLLED')",
                UUID.randomUUID(), classId, learnerId);

        //2. 과제 2개를 등록하고 그중 하나의 마감 일시와 만점을 수정
        String first = create(classId, operator, "1주차 과제", "2099-03-10T23:59:59+09:00");
        String second = create(classId, operator, "2주차 과제", "2099-03-20T23:59:59+09:00");
        mvc.perform(put(ASSIGNMENT, first).with(operator).contentType(MediaType.APPLICATION_JSON).content("""
                        {"title": "보충 과제", "description": "보충 설명", "dueAt": "2099-03-31T23:59:59+09:00",
                         "maxScore": 50, "required": false}
                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("보충 과제"))
                .andExpect(jsonPath("$.dueAt").value("2099-03-31T14:59:59Z"));

        //3. 학습자에게 마감 일시가 빠른 순서로 조회되는지 확인
        mvc.perform(get(CLASS_ASSIGNMENTS, classId).with(learner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].title").value(contains("2주차 과제", "보충 과제")))
                .andExpect(jsonPath("$[*].maxScore").value(contains(100, 50)))
                .andExpect(jsonPath("$[*].required").value(contains(true, false)))
                .andExpect(jsonPath("$[0].mySubmission").isEmpty());

        //4. 하나를 삭제하면 운영자의 목록에 나머지만 조회되는지 확인
        mvc.perform(delete(ASSIGNMENT, second).with(operator)).andExpect(status().isNoContent());
        mvc.perform(get(CLASS_ASSIGNMENTS, classId).with(operator))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").value(hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(first));
    }

    /** 과제를 등록하고 응답에서 그 과제의 ID를 읽는다. */
    private String create(UUID classId, RequestPostProcessor operator, String title, String dueAt) throws Exception {
        String response = mvc.perform(post(CLASS_ASSIGNMENTS, classId).with(operator)
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"title": "%s", "description": "설명", "dueAt": "%s", "maxScore": 100}
                                """.formatted(title, dueAt)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(response, "$.assignmentId");
    }

    private UUID insertClass() {
        UUID courseId = UUID.randomUUID();
        jdbc.update("INSERT INTO COURSE (ID, CODE, TITLE) VALUES (?, ?, '스프링 기초')", courseId, "C_" + courseId);
        UUID classId = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO CLASS (ID, COURSE_ID, COHORT_NAME, TITLE, STATUS, APPLY_START_AT, APPLY_END_AT, CAPACITY, START_DATE, END_DATE)
                VALUES (?, ?, '1기', '스프링 기초', 'OPEN', '2026-01-01 00:00:00+00', '2099-01-31 00:00:00+00', 10, '2026-02-01', '2099-03-31')
                """, classId, courseId);
        return classId;
    }

    private UUID userId(String email) {
        return jdbc.queryForObject("SELECT ID FROM USERS WHERE EMAIL = ?", UUID.class, email);
    }

    /** 기본 역할의 권한을 그대로 가진 사용자 */
    private static RequestPostProcessor user(UUID userId, String role) {
        List<String> permissions = PermissionCatalog.ROLES.stream().filter(r -> r.getCode().equals(role))
                .findFirst().map(RoleDefinition::getPermissions).orElseThrow();
        return authentication(AuthContextLoader.authenticationOf(
                new CurrentUser(userId, "tester", List.of(), Map.of(role, Set.copyOf(permissions)))));
    }
}
