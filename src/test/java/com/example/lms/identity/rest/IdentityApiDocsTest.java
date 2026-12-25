package com.example.lms.identity.rest;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.example.lms.common.paging.SortOptionsOperationCustomizer;
import com.example.lms.common.web.OpenApiConfig;
import com.example.lms.identity.service.AuthService;
import com.example.lms.identity.service.RoleService;
import com.example.lms.identity.service.UserService;

/** 사용자와 역할의 API 문서에 허용 정렬, 태그의 설명, 파일을 주고받는 형식이 포함되는지 확인한다. 공통 항목은 공통 테스트가 확인한다. */
@SpringBootTest(properties = "spring.sql.init.mode=never")
@AutoConfigureMockMvc(addFilters = false)
class IdentityApiDocsTest {

    @SpringBootConfiguration
    @EnableAutoConfiguration
    @Import({AuthController.class, UserController.class, UserRoleController.class, RoleController.class,
            PermissionController.class, SortOptionsOperationCustomizer.class, OpenApiConfig.class})
    static class Config {
    }

    @Autowired
    MockMvc mvc;

    @MockitoBean
    AuthService authService;

    @MockitoBean
    UserService userService;

    @MockitoBean
    RoleService roleService;

    @Test
    void 사용자와_역할의_API_문서에_허용_정렬과_태그와_파일_형식이_포함된다() throws Exception {
        //1. 확인할 항목의 위치 준비
        String sortEnum = ".get.parameters[?(@.name=='sort')].schema.items.enum[*]";
        String importBody = "$.paths['/api/v1/users/import'].post.requestBody.content['multipart/form-data']";

        //2. 문서를 읽어 허용 정렬, 태그의 설명, 등록 파일의 형식이 포함되는지 확인
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/v1/users']" + sortEnum).value(Matchers.contains(
                        "createdAt,desc", "createdAt,asc", "name,asc", "name,desc")))
                .andExpect(jsonPath("$.paths['/api/v1/roles']" + sortEnum).value(Matchers.contains(
                        "createdAt,desc", "createdAt,asc", "name,asc", "name,desc")))
                .andExpect(jsonPath("$.tags[?(@.name=='인증')].description").value(Matchers.contains(
                        Matchers.startsWith("로그인하고"))))
                .andExpect(jsonPath("$.tags[?(@.name=='사용자 관리')].description").value(Matchers.contains(
                        Matchers.startsWith("사용자 계정을"))))
                .andExpect(jsonPath("$.tags[?(@.name=='역할 관리')].description").value(Matchers.contains(
                        Matchers.startsWith("역할을"))))
                .andExpect(jsonPath(importBody).exists());
    }
}
