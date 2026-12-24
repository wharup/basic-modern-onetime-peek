package com.example.lms.notice.rest;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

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
import com.example.lms.common.web.CommonErrorResponsesCustomizer;
import com.example.lms.common.web.CommonRequestHeadersCustomizer;
import com.example.lms.common.web.OpenApiConfig;
import com.example.lms.notice.service.NoticeService;
import com.example.lms.notice.service.PublishedNoticeService;

/** API 문서에 공통 오류 응답, 공통 헤더, 페이지 범위와 허용 정렬이 포함되는지 확인한다. */
@SpringBootTest(properties = "spring.sql.init.mode=never")
@AutoConfigureMockMvc(addFilters = false)
class NoticeApiDocsTest {

    @SpringBootConfiguration
    @EnableAutoConfiguration
    @Import({NoticeController.class, PublishedNoticeController.class, SortOptionsOperationCustomizer.class, OpenApiConfig.class,
            CommonErrorResponsesCustomizer.class, CommonRequestHeadersCustomizer.class})
    static class Config {
    }

    @Autowired
    MockMvc mvc;

    @MockitoBean
    NoticeService noticeService;

    @MockitoBean
    PublishedNoticeService publishedNoticeService;

    @Test
    void API_문서에_공통_오류_응답이_포함된다() throws Exception {
        //1. 확인할 API의 응답 위치 준비
        String get = "$.paths['/api/v1/notices/{noticeId}'].get.responses";
        String list = "$.paths['/api/v1/notices'].get.responses";
        String publish = "$.paths['/api/v1/notices/{noticeId}/publish'].post.responses";

        //2. 문서를 읽어 API마다 공통 오류가 들어갔는지 확인
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                // 컨트롤러에 오류 응답을 적지 않은 API에도 공통 오류가 포함된다
                .andExpect(jsonPath(get + ".length()").value(5))
                .andExpect(jsonPath(get + "['404'].description").value(Matchers.startsWith("`COMMON_NOT_FOUND`: 대상이 존재하지 않거나")))
                .andExpect(jsonPath(get + "['401'].content['application/json'].schema['$ref']")
                        .value("#/components/schemas/ErrorResponse"))
                // 경로에 ID가 없는 목록에는 404를 넣지 않는다
                .andExpect(jsonPath(list + "['404']").doesNotExist())
                .andExpect(jsonPath(list + "['401']").exists())
                // 컨트롤러가 적은 400은 공통 설명 뒤에 붙는다
                .andExpect(jsonPath(publish + "['400'].description").value(Matchers.allOf(
                        Matchers.startsWith("`COMMON_VALIDATION_FAILED`"), Matchers.containsString("`NOTICE_NOT_DRAFT`"))))
                .andExpect(jsonPath(publish + "['403'].description").value("`COMMON_FORBIDDEN`: 필요한 권한이 없음. `details.permission`은 필요한 권한임"))
                .andExpect(jsonPath("$.components.schemas.ErrorResponse.properties.code").exists());
    }

    @Test
    void API_문서의_모든_API에_언어와_시간대_헤더가_포함된다() throws Exception {
        //1. 조회, 작성, 게시된 공지의 상세에 두 헤더가 포함되는지 확인
        for (String operation : List.of("$.paths['/api/v1/notices'].get", "$.paths['/api/v1/notices'].post",
                "$.paths['/api/v1/published-notices/{noticeId}'].get")) {
            String timeZone = operation + ".parameters[?(@.name=='X-Time-Zone')]";
            mvc.perform(get("/v3/api-docs"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath(operation + ".parameters[?(@.name=='Accept-Language')].in").value(Matchers.contains("header")))
                    .andExpect(jsonPath(timeZone + ".in").value(Matchers.contains("header")))
                    .andExpect(jsonPath(timeZone + ".required").value(Matchers.contains(false)))
                    .andExpect(jsonPath(timeZone + ".example").value(Matchers.contains("Asia/Seoul")))
                    .andExpect(jsonPath(timeZone + ".description")
                            .value(Matchers.contains(Matchers.endsWith("생략하면 서버의 기본 시간대(`Asia/Seoul`)를 쓴다"))));
        }

        //2. 시간대가 쿼리 파라미터로는 포함되지 않는지 확인
        mvc.perform(get("/v3/api-docs"))
                .andExpect(jsonPath("$.paths['/api/v1/notices'].get.parameters[?(@.name=='timeZone')]").isEmpty());
    }

    @Test
    void API_문서에_페이지_범위와_허용_정렬이_포함된다() throws Exception {
        //1. 확인할 목록의 파라미터 위치 준비
        String notices = "$.paths['/api/v1/notices'].get.parameters";
        String histories = "$.paths['/api/v1/notices/{noticeId}/notice-histories'].get.parameters";

        //2. 문서를 읽어 페이지 범위, 허용 정렬, 태그가 포함되는지 확인
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath(notices + "[?(@.name=='sort')].schema.items.enum[*]").value(Matchers.contains(
                        "createdAt,desc")))
                .andExpect(jsonPath(notices + "[?(@.name=='size')].schema.default").value(Matchers.contains(20)))
                .andExpect(jsonPath(notices + "[?(@.name=='size')].schema.maximum").value(Matchers.contains(100)))
                .andExpect(jsonPath(notices + "[?(@.name=='page')].schema.minimum").value(Matchers.contains(0)))
                .andExpect(jsonPath("$.paths['/api/v1/published-notices'].get.parameters[?(@.name=='sort')]"
                        + ".schema.items.enum[*]").value(Matchers.contains(
                                "pinned,desc", "startAt,desc", "startAt,asc")))
                .andExpect(jsonPath("$.tags[*].name").value(Matchers.containsInAnyOrder("게시된 공지", "공지 관리")))
                .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.scheme").value("bearer"))
                .andExpect(jsonPath("$.paths['/api/v1/notices'].get.tags[0]").value("공지 관리"))
                .andExpect(jsonPath("$.paths['/api/v1/published-notices'].get.tags[0]").value("게시된 공지"))
                .andExpect(jsonPath("$.paths['/api/v1/notices'].post.responses['201']").exists())
                .andExpect(jsonPath(histories + "[?(@.name=='sort')]").isEmpty())
                .andExpect(jsonPath(histories + "[*].name").value(Matchers.hasItems("page", "size")));
    }
}
