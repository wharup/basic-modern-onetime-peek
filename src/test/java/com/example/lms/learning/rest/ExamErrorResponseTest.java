package com.example.lms.learning.rest;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.UUID;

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
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.example.lms.common.error.ErrorMessages;
import com.example.lms.common.web.GlobalExceptionHandler;
import com.example.lms.common.web.MessageConfig;
import com.example.lms.learning.common.ExamAttemptExceptions;
import com.example.lms.learning.common.ExamExceptions;
import com.example.lms.learning.repository.dto.ExamAttemptEntity;
import com.example.lms.learning.repository.dto.ExamEntity;
import com.example.lms.learning.service.ExamAttemptService;

/** 시험의 고유 오류가 정해진 코드와 메시지, 추가 정보로 응답되는지 확인한다. 오류 응답의 공통 형식은 공통 테스트가 확인한다. */
@SpringBootTest(properties = "spring.sql.init.mode=never")
@AutoConfigureMockMvc(addFilters = false)
class ExamErrorResponseTest {

    @SpringBootConfiguration
    @EnableAutoConfiguration
    @Import({ExamAttemptController.class, GlobalExceptionHandler.class, ErrorMessages.class, MessageConfig.class})
    static class Config {
    }

    private static final String ID = "019b0000-0000-7000-8000-000000000001";
    private static final Instant OPEN_AT = Instant.parse("2026-03-01T00:00:00Z");
    private static final Instant CLOSE_AT = Instant.parse("2026-03-31T00:00:00Z");

    @Autowired
    MockMvc mvc;

    @MockitoBean
    ExamAttemptService examAttemptService;

    @Test
    void 응시를_시작할_수_없는_이유를_코드와_메시지와_추가_정보로_응답한다() throws Exception {
        //1. 응시 기간이 아니면 응시 기간을 추가 정보에 담는지 확인
        ExamEntity exam = new ExamEntity();
        exam.setId(UUID.randomUUID());
        exam.setMaxAttempts(3);
        exam.setOpenAt(OPEN_AT);
        exam.setCloseAt(CLOSE_AT);
        doThrow(ExamExceptions.notOpen(exam)).when(examAttemptService).start(any(), any());
        assertResponse(start("ko"), "EXAM_NOT_OPEN", "시험 응시 기간이 아닙니다.")
                .andExpect(jsonPath("$.details.examId").value(exam.getId().toString()))
                .andExpect(jsonPath("$.details.openAt").value("2026-03-01T00:00:00Z"))
                .andExpect(jsonPath("$.details.closeAt").value("2026-03-31T00:00:00Z"));

        //2. 응시 횟수를 모두 사용했으면 언어마다 최대 응시 횟수를 메시지에 포함하는지 확인
        doThrow(ExamExceptions.attemptLimitExceeded(exam)).when(examAttemptService).start(any(), any());
        assertResponse(start("ko"), "EXAM_ATTEMPT_LIMIT_EXCEEDED", "응시 횟수를 모두 사용했습니다. (최대 3회)");
        assertResponse(start("en"), "EXAM_ATTEMPT_LIMIT_EXCEEDED",
                "You have used all allowed attempts. (maximum: 3)");
    }

    @Test
    void 종료_시각이_지나_답안을_저장할_수_없으면_종료_시각과_함께_응답한다() throws Exception {
        //1. 종료 시각이 지난 응시에 답안을 저장하는 경우 확인
        ExamAttemptEntity attempt = new ExamAttemptEntity();
        attempt.setId(UUID.randomUUID());
        attempt.setExpiresAt(CLOSE_AT);
        doThrow(ExamAttemptExceptions.expired(attempt)).when(examAttemptService).saveAnswer(any(), any(), any());
        assertResponse(put("/api/v1/exam-attempts/{id}/exam-answers/{questionId}", ID, ID), "EXAM_ATTEMPT_EXPIRED",
                "시험 시간이 종료되어 답안을 저장할 수 없습니다.")
                .andExpect(jsonPath("$.details.examAttemptId").value(attempt.getId().toString()))
                .andExpect(jsonPath("$.details.expiresAt").value("2026-03-31T00:00:00Z"));
    }

    private static MockHttpServletRequestBuilder start(String language) {
        return post("/api/v1/exams/{examId}/exam-attempts", ID).header("Accept-Language", language);
    }

    private ResultActions assertResponse(MockHttpServletRequestBuilder request, String code, String message)
            throws Exception {
        return mvc.perform(request.contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(code))
                .andExpect(jsonPath("$.message").value(message));
    }
}
