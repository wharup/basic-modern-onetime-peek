package com.example.lms.common.web;

import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.example.lms.common.error.ErrorMessages;
import com.example.lms.common.paging.SortOption;
import com.example.lms.common.validation.Ordered;
import com.example.lms.common.validation.SortOptions;
import com.example.lms.security.AuthContextLoader;
import com.example.lms.security.CurrentUser;
import com.example.lms.security.MethodSecurityConfig;
import com.example.lms.security.PermissionDeniedHandler;
import com.example.lms.security.RequirePermission;
import com.example.lms.security.Roles;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.Setter;

/**
 * Service의 검증과 권한 확인에서 오류가 발생한 요청과 처리할 API가 없는 요청의 응답 형식을 확인한다. 모든 API에 공통이므로 특정 기능에 기대지 않고
 * 테스트용 API를 사용한다. 기능마다 어떤 경우에 오류를 반환하는지는 그 기능의 Service 테스트가 확인한다.
 */
@SpringBootTest(properties = "spring.sql.init.mode=never")
@AutoConfigureMockMvc(addFilters = false)
class ValidationErrorResponseTest {

    private static final String PERMISSION = "sample:read";

    @SpringBootConfiguration
    @EnableAutoConfiguration
    @Import({SampleController.class, SampleService.class, GlobalExceptionHandler.class, ErrorMessages.class,
            MessageConfig.class, MethodSecurityConfig.class, PermissionDeniedHandler.class})
    static class Config {
    }

    @RestController
    @RequiredArgsConstructor
    static class SampleController {

        private final SampleService sampleService;

        @GetMapping("/samples")
        void search(SampleSearchRequest request) {
            sampleService.search(request);
        }

        @PostMapping("/samples")
        void create(@RequestBody SampleCreateRequest request) {
            sampleService.create(request);
        }
    }

    @Service
    @Validated
    static class SampleService {

        @RequirePermission(PERMISSION)
        public void search(@Valid SampleSearchRequest request) {
        }

        @RequirePermission(PERMISSION)
        public void create(@Valid SampleCreateRequest request) {
        }
    }

    @Getter
    @Setter
    static class SampleCreateRequest {

        @NotBlank
        private String title;

        @Size(max = 100)
        private String content;

        @NotNull
        private LocalDate startDate;
    }

    @Getter
    @Setter
    @Ordered(first = "from", second = "to")
    static class SampleSearchRequest {

        private LocalDate from;
        private LocalDate to;

        @Min(0)
        private int page = 0;

        @Max(100)
        private int size = 20;

        @SortOptions(SampleSort.class)
        private List<String> sort;
    }

    @Getter
    @RequiredArgsConstructor
    enum SampleSort implements SortOption {

        LATEST(true, List.of("createdAt,desc"));

        private final boolean defaultSort;
        private final List<String> orders;
    }

    @Autowired
    private MockMvc mvc;

    @BeforeEach
    void 권한이_있는_사용자로_로그인한다() {
        login(Set.of(PERMISSION));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void 본문의_검증_실패는_올바르지_않은_필드마다_값과_사유_코드와_사유를_응답에_포함한다() throws Exception {
        //1. 세 필드가 모두 올바르지 않은 본문으로 요청해 필드마다 값과 사유가 응답에 포함되는지 확인
        mvc.perform(post("/samples").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"\",\"content\":\"" + "a".repeat(101) + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON_VALIDATION_FAILED"))
                .andExpect(jsonPath("$.message").value("요청값이 올바르지 않습니다."))
                .andExpect(jsonPath("$.errors.length()").value(3))
                .andExpect(jsonPath("$.errors[?(@.field=='title')].code").value("COMMON_NOT_BLANK"))
                .andExpect(jsonPath("$.errors[?(@.field=='title')].reason").value("비어 있을 수 없습니다."))
                .andExpect(jsonPath("$.errors[?(@.field=='content')].code").value("COMMON_SIZE"))
                .andExpect(jsonPath("$.errors[?(@.field=='content')].reason").value("100자 이하여야 합니다."))
                // 긴 값은 잘라서 응답에 포함한다
                .andExpect(jsonPath("$.errors[?(@.field=='content')].value").value("a".repeat(100) + "..."))
                .andExpect(jsonPath("$.errors[?(@.field=='startDate')].code").value("COMMON_NOT_NULL"));
    }

    @Test
    void 쿼리의_검증_실패도_같은_형식이고_사유는_요청의_언어를_따른다() throws Exception {
        //1. 건수가 최댓값을 초과하면 필드와 값과 사유가 응답에 포함되는지 확인
        mvc.perform(get("/samples?size=101"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON_VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[0].field").value("size"))
                .andExpect(jsonPath("$.errors[0].value").value(101))
                .andExpect(jsonPath("$.errors[0].code").value("COMMON_MAX"))
                .andExpect(jsonPath("$.errors[0].reason").value("100 이하여야 합니다."));

        //2. 영어로 요청하면 사유도 영어인지 확인
        mvc.perform(get("/samples?page=-1").header("Accept-Language", "en"))
                .andExpect(jsonPath("$.errors[0].field").value("page"))
                .andExpect(jsonPath("$.errors[0].code").value("COMMON_MIN"))
                .andExpect(jsonPath("$.errors[0].reason").value("Must be 0 or greater."));
    }

    @Test
    void 시작과_끝의_선후가_맞지_않으면_끝_필드의_오류를_반환한다() throws Exception {
        //1. 끝이 시작보다 빠르면 끝 필드의 이름과 값이 응답에 포함되는지 확인
        mvc.perform(get("/samples?from=2026-03-31&to=2026-03-01"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.length()").value(1))
                .andExpect(jsonPath("$.errors[0].field").value("to"))
                .andExpect(jsonPath("$.errors[0].value").value("2026-03-01"))
                .andExpect(jsonPath("$.errors[0].code").value("COMMON_ORDERED"))
                .andExpect(jsonPath("$.errors[0].reason").value("from, to의 순서가 올바르지 않습니다."));
    }

    @Test
    void 허용하지_않는_정렬은_다른_검증_실패와_함께_반환한다() throws Exception {
        //1. 정렬과 건수가 모두 올바르지 않으면 두 오류가 함께 응답에 포함되는지 확인
        mvc.perform(get("/samples?sort=title,asc&size=101"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.length()").value(2))
                .andExpect(jsonPath("$.errors[?(@.field=='sort')].code").value("COMMON_SORT_NOT_ALLOWED"))
                .andExpect(jsonPath("$.errors[?(@.field=='sort')].value").value("title,asc"))
                .andExpect(jsonPath("$.errors[?(@.field=='size')].code").value("COMMON_MAX"));
    }

    @Test
    void 인증되지_않은_요청은_401이다() throws Exception {
        //1. 인증되지 않은 상태로 변경
        SecurityContextHolder.clearContext();

        //2. 401인지 확인
        mvc.perform(get("/samples"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("COMMON_UNAUTHENTICATED"));
    }

    @Test
    void 권한이_없으면_403이고_필요한_권한을_응답에_포함한다() throws Exception {
        //1. 권한이 없는 사용자로 로그인
        login(Set.of());

        //2. 403이고 필요한 권한이 details에 있는지 확인
        mvc.perform(get("/samples"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("COMMON_FORBIDDEN"))
                .andExpect(jsonPath("$.details.permission").value(PERMISSION));
    }

    @Test
    void 허용하지_않는_HTTP_메서드이면_405를_반환한다() throws Exception {
        //1. 조회와 생성만 있는 경로에 DELETE로 요청해 405이고 요청한 메서드와 허용하는 메서드가 응답에 포함되는지 확인
        mvc.perform(delete("/samples"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(header().string("Allow", allOf(containsString("GET"), containsString("POST"))))
                .andExpect(jsonPath("$.code").value("COMMON_METHOD_NOT_ALLOWED"))
                .andExpect(jsonPath("$.message").value("허용하지 않는 HTTP 메서드입니다."))
                .andExpect(jsonPath("$.details.method").value("DELETE"));
    }

    @Test
    void 없는_경로이면_404를_반환한다() throws Exception {
        //1. 없는 경로로 요청하면 404인지 확인
        mvc.perform(get("/none"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("COMMON_NOT_FOUND"));
    }

    private static void login(Set<String> permissions) {
        CurrentUser user = new CurrentUser(UUID.randomUUID(), "tester", List.of(), Map.of(Roles.LEARNER, permissions));
        SecurityContextHolder.getContext().setAuthentication(AuthContextLoader.authenticationOf(user));
    }
}
