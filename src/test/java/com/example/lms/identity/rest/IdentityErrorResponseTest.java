package com.example.lms.identity.rest;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.example.lms.common.error.ApiException;
import com.example.lms.common.error.ApiException.FieldViolation;
import com.example.lms.common.error.CommonErrorCode;
import com.example.lms.common.error.ErrorMessages;
import com.example.lms.common.web.GlobalExceptionHandler;
import com.example.lms.common.web.MessageConfig;
import com.example.lms.identity.common.RoleExceptions;
import com.example.lms.identity.common.UserExceptions;
import com.example.lms.identity.service.RoleService;
import com.example.lms.identity.service.UserService;

/** 사용자와 역할의 고유 오류가 정해진 코드와 메시지로 응답되는지 확인한다. 오류 응답의 공통 형식은 공통 테스트가 확인한다. */
@SpringBootTest(properties = "spring.sql.init.mode=never")
@AutoConfigureMockMvc(addFilters = false)
class IdentityErrorResponseTest {

    @SpringBootConfiguration
    @EnableAutoConfiguration
    @Import({UserController.class, RoleController.class, GlobalExceptionHandler.class, ErrorMessages.class, MessageConfig.class})
    static class Config {
    }

    private static final String ROLE = "/api/v1/roles/019b0000-0000-7000-8000-000000000001";

    @Autowired
    MockMvc mvc;

    @MockitoBean
    UserService userService;

    @MockitoBean
    RoleService roleService;

    @Test
    void 역할을_삭제할_수_없는_이유를_코드와_메시지로_응답한다() throws Exception {
        //1. 이유마다 400과 그 코드, 메시지로 응답하는지 확인
        assertDeleteRejected(RoleExceptions.systemRoleProtected(), "COMMON_SYSTEM_ROLE_PROTECTED",
                "시스템 역할은 변경할 수 없습니다.");
        assertDeleteRejected(RoleExceptions.inUse(), "COMMON_ROLE_IN_USE", "사용자에게 배정된 역할입니다.");
        assertDeleteRejected(UserExceptions.lastAdminRequired(), "COMMON_LAST_ADMIN_REQUIRED",
                "권한 관리자가 최소 한 명 필요합니다.");
        assertDeleteRejected(RoleExceptions.duplicateCode(), "COMMON_DUPLICATE_CODE", "이미 사용 중인 코드입니다.");
    }

    @Test
    void 비밀번호가_올바르지_않아도_입력한_값은_응답에_포함하지_않는다() throws Exception {
        //1. 등록 파일의 이메일과 비밀번호가 올바르지 않은 오류 준비
        doThrow(UserExceptions.importFailed(Map.of(2, List.of(
                new FieldViolation("email", "used@example.com", CommonErrorCode.COMMON_DUPLICATE_VALUE, Map.of()),
                new FieldViolation("initialPassword", "secret1", CommonErrorCode.COMMON_PATTERN, Map.of())))))
                .when(userService).importFile(any());

        //2. 행 번호가 있는 필드와 사유는 응답에 포함하고 비밀번호의 값은 포함하지 않는지 확인
        mvc.perform(multipart("/api/v1/users/import"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON_VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[*].field").value(contains("rows[2].email", "rows[2].initialPassword")))
                .andExpect(jsonPath("$.errors[*].code").value(contains("COMMON_DUPLICATE_VALUE", "COMMON_PATTERN")))
                .andExpect(jsonPath("$.errors[0].value").value("used@example.com"))
                .andExpect(content().string(not(containsString("secret1"))));

        //3. 계정을 생성할 때도 비밀번호의 값을 포함하지 않는지 확인
        doThrow(ApiException.validation("initialPassword", "secret1", CommonErrorCode.COMMON_PATTERN))
                .when(userService).create(any());
        mvc.perform(post("/api/v1/users").contentType("application/json").content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("initialPassword"))
                .andExpect(content().string(not(containsString("secret1"))));
    }

    private void assertDeleteRejected(ApiException e, String code, String message) throws Exception {
        doThrow(e).when(roleService).delete(any());
        mvc.perform(delete(ROLE))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(code))
                .andExpect(jsonPath("$.message").value(message));
    }
}
