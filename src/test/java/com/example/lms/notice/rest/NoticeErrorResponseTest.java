package com.example.lms.notice.rest;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Map;

import com.example.lms.common.error.ApiException;
import com.example.lms.common.error.CommonErrorCode;
import com.example.lms.common.error.ErrorMessages;
import com.example.lms.common.web.GlobalExceptionHandler;
import com.example.lms.common.web.MessageConfig;
import com.example.lms.notice.common.NoticeErrorCode;
import com.example.lms.notice.service.NoticeService;
import com.example.lms.notice.service.PublishedNoticeService;

/** 오류 응답의 상태, 6자리 코드, 언어별 메시지를 확인한다. */
@SpringBootTest(properties = "spring.sql.init.mode=never")
@AutoConfigureMockMvc(addFilters = false)
class NoticeErrorResponseTest {

    @SpringBootConfiguration
    @EnableAutoConfiguration
    @Import({NoticeController.class, PublishedNoticeController.class, GlobalExceptionHandler.class, ErrorMessages.class, MessageConfig.class})
    static class Config {
    }

    private static final String NOTICE = "/api/v1/notices/019b0000-0000-7000-8000-000000000001";

    @Autowired
    MockMvc mvc;

    @MockitoBean
    NoticeService noticeService;

    @MockitoBean
    PublishedNoticeService publishedNoticeService;

    @Test
    void 상태를_별도로_지정한_오류는_그_상태로_반환한다() throws Exception {
        //1. Service가 던진 오류마다 정해진 상태와 코드로 반환하는지 확인
        doThrow(ApiException.notFound()).when(noticeService).get(any());
        mvc.perform(get(NOTICE)).andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("COMMON_NOT_FOUND"));

        doThrow(ApiException.forbidden()).when(noticeService).get(any());
        mvc.perform(get(NOTICE)).andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("COMMON_FORBIDDEN"));

        doThrow(ApiException.forbidden(NoticeErrorCode.NOTICE_CREATE_FORBIDDEN)).when(noticeService).get(any());
        mvc.perform(get(NOTICE)).andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("NOTICE_CREATE_FORBIDDEN"));

        doThrow(ApiException.unauthenticated()).when(noticeService).get(any());
        mvc.perform(get(NOTICE)).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("COMMON_UNAUTHENTICATED"));

        //2. 스프링 시큐리티의 예외를 401과 403으로 변환하는지 확인
        // 메서드 보안이 던지는 스프링 시큐리티의 예외
        doThrow(new AuthenticationCredentialsNotFoundException("none")).when(noticeService).get(any());
        mvc.perform(get(NOTICE)).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("COMMON_UNAUTHENTICATED"));
        doThrow(new AccessDeniedException("denied")).when(noticeService).get(any());
        mvc.perform(get(NOTICE)).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("COMMON_FORBIDDEN"));

        //3. 예상하지 못한 예외는 500인지 확인
        doThrow(new IllegalStateException("boom")).when(noticeService).get(any());
        mvc.perform(get(NOTICE)).andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("COMMON_INTERNAL_ERROR"));
    }

    @Test
    void 메시지는_요청의_언어를_따르고_기본은_한국어이다() throws Exception {
        //1. 언어 헤더에 따라 메시지가 변경되고, 없거나 지원하지 않는 언어이면 한국어인지 확인
        doThrow(ApiException.notFound()).when(noticeService).get(any());
        mvc.perform(get(NOTICE))
                .andExpect(jsonPath("$.message").value("대상을 찾을 수 없습니다."));
        mvc.perform(get(NOTICE).header("Accept-Language", "en-US,en;q=0.9"))
                .andExpect(jsonPath("$.message").value("The resource was not found."));
        mvc.perform(get(NOTICE).header("Accept-Language", "ja"))
                .andExpect(jsonPath("$.message").value("대상을 찾을 수 없습니다."));

        //2. 공지의 오류 코드도 영어 메시지로 반환하는지 확인
        doThrow(new ApiException(NoticeErrorCode.NOTICE_ALREADY_ARCHIVED)).when(noticeService).archive(any());
        mvc.perform(post(NOTICE + "/archive").header("Accept-Language", "en"))
                .andExpect(jsonPath("$.code").value("NOTICE_ALREADY_ARCHIVED"))
                .andExpect(jsonPath("$.message").value("The notice is already archived."));
    }

    @Test
    void 추가_정보는_details에_포함되고_메시지에도_반영된다() throws Exception {
        //1. details의 값이 응답과 언어별 메시지에 들어가는지 확인
        doThrow(new ApiException(NoticeErrorCode.NOTICE_NOT_DRAFT)
                .detail("noticeId", "019b0000-0000-7000-8000-000000000001").detail("status", "PUBLISHED"))
                .when(noticeService).publish(any());
        mvc.perform(post(NOTICE + "/publish"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("NOTICE_NOT_DRAFT"))
                .andExpect(jsonPath("$.message").value("작성 중인 공지만 게시하거나 삭제할 수 있습니다. (현재 상태: PUBLISHED)"))
                .andExpect(jsonPath("$.details.noticeId").value("019b0000-0000-7000-8000-000000000001"))
                .andExpect(jsonPath("$.details.status").value("PUBLISHED"))
                // errors는 검증 실패일 때만 포함된다
                .andExpect(jsonPath("$.errors").doesNotExist());
        mvc.perform(post(NOTICE + "/publish").header("Accept-Language", "en"))
                .andExpect(jsonPath("$.message").value("Only a draft notice can be published or deleted. (current status: PUBLISHED)"));

        //2. 권한 오류에 필요한 권한이 포함되는지 확인
        doThrow(ApiException.forbidden("notice:read")).when(noticeService).get(any());
        mvc.perform(get(NOTICE))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("COMMON_FORBIDDEN"))
                .andExpect(jsonPath("$.details.permission").value("notice:read"));

        //3. 추가 정보가 없으면 details가 없는지 확인
        doThrow(ApiException.notFound()).when(noticeService).get(any());
        mvc.perform(get(NOTICE)).andExpect(jsonPath("$.details").doesNotExist());

        //4. 찾지 못한 대상의 ID가 포함되는지 확인
        // 찾으려던 대상의 ID
        doThrow(ApiException.notFound("noticeId", "019b0000-0000-7000-8000-000000000001")).when(noticeService)
                .get(any());
        mvc.perform(get(NOTICE)).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("COMMON_NOT_FOUND"))
                .andExpect(jsonPath("$.details.noticeId").value("019b0000-0000-7000-8000-000000000001"));
    }

    @Test
    void 서비스의_검증_실패는_필드와_값과_사유_코드를_응답에_포함한다() throws Exception {
        //1. Service가 검증 오류를 던지게 설정
        doAnswer(i -> {
            throw ApiException.validation("keyword", "x".repeat(120), CommonErrorCode.COMMON_SIZE,
                    Map.of("max", 50));
        }).when(noticeService).search(any());

        //2. 필드, 값, 사유 코드가 포함되고 긴 값은 잘리는지 확인
        mvc.perform(get("/api/v1/notices"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON_VALIDATION_FAILED"))
                .andExpect(jsonPath("$.message").value("요청값이 올바르지 않습니다."))
                .andExpect(jsonPath("$.details").doesNotExist())
                .andExpect(jsonPath("$.errors[0].field").value("keyword"))
                .andExpect(jsonPath("$.errors[0].value").value("x".repeat(100) + "..."))
                .andExpect(jsonPath("$.errors[0].code").value("COMMON_SIZE"))
                .andExpect(jsonPath("$.errors[0].reason").value("50자 이하여야 합니다."));

        //3. 사유도 요청의 언어를 따르는지 확인
        mvc.perform(get("/api/v1/notices").header("Accept-Language", "en"))
                .andExpect(jsonPath("$.message").value("The request is invalid."))
                .andExpect(jsonPath("$.errors[0].reason").value("Must be 50 characters or fewer."));

        //4. 비밀번호의 값은 응답에 포함되지 않는지 확인
        doAnswer(i -> {
            throw ApiException.validation("password", "secret-value", CommonErrorCode.COMMON_REQUIRED);
        }).when(noticeService).search(any());
        mvc.perform(get("/api/v1/notices")).andExpect(jsonPath("$.errors[0].value").doesNotExist());
    }

    @Test
    void Controller에서_발생한_형식_오류도_값과_사유_코드를_응답에_포함한다() throws Exception {
        //1. 쿼리의 타입이 올바르지 않은 경우 확인
        mvc.perform(get("/api/v1/notices?size=abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON_VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[0].field").value("size"))
                .andExpect(jsonPath("$.errors[0].value").value("abc"))
                .andExpect(jsonPath("$.errors[0].code").value("COMMON_TYPE_MISMATCH"))
                .andExpect(jsonPath("$.errors[0].reason").value("형식이 올바르지 않습니다."));

        //2. 경로의 ID가 UUID가 아닌 경우 확인
        mvc.perform(get("/api/v1/notices/not-a-uuid").header("Accept-Language", "en"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("noticeId"))
                .andExpect(jsonPath("$.errors[0].value").value("not-a-uuid"))
                .andExpect(jsonPath("$.errors[0].reason").value("The format is invalid."));

        //3. 읽을 수 없는 본문인 경우 확인
        mvc.perform(post("/api/v1/notices").contentType(MediaType.APPLICATION_JSON).content("{"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("body"))
                .andExpect(jsonPath("$.errors[0].code").value("COMMON_BODY_UNREADABLE"));
    }
}
