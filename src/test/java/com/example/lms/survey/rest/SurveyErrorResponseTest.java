package com.example.lms.survey.rest;

import static org.hamcrest.Matchers.contains;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.example.lms.common.error.ApiException;
import com.example.lms.common.error.ApiException.FieldViolation;
import com.example.lms.common.error.CommonErrorCode;
import com.example.lms.common.error.ErrorMessages;
import com.example.lms.common.web.GlobalExceptionHandler;
import com.example.lms.common.web.MessageConfig;
import com.example.lms.survey.common.SurveyResponseExceptions;
import com.example.lms.survey.service.SurveyResponseService;

/** 설문의 고유 오류가 정해진 코드와 메시지로 응답되는지 확인한다. 오류 응답의 공통 형식은 공통 테스트가 확인한다. */
@SpringBootTest(properties = "spring.sql.init.mode=never")
@AutoConfigureMockMvc(addFilters = false)
class SurveyErrorResponseTest {

    @SpringBootConfiguration
    @EnableAutoConfiguration
    @Import({SurveyResponseController.class, GlobalExceptionHandler.class, ErrorMessages.class, MessageConfig.class})
    static class Config {
    }

    private static final UUID SURVEY_ID = UUID.fromString("019b0000-0000-7000-8000-000000000001");

    @Autowired
    MockMvc mvc;

    @MockitoBean
    SurveyResponseService surveyResponseService;

    @Test
    void 응답할_수_없는_이유를_요청의_언어로_응답한다() throws Exception {
        //1. 응답 기간이 아니면 400과 설문 ID, 메시지로 응답하는지 확인
        assertRejected(SurveyResponseExceptions.notOpen(SURVEY_ID), "SURVEY_NOT_OPEN", "설문 응답 기간이 아닙니다.",
                "The survey is not open for responses.");

        //2. 이미 응답했으면 400과 설문 ID, 메시지로 응답하는지 확인
        assertRejected(SurveyResponseExceptions.alreadySubmitted(SURVEY_ID), "SURVEY_ALREADY_SUBMITTED",
                "이미 응답한 설문입니다.", "You have already responded to this survey.");
    }

    @Test
    void 답변의_오류를_필드마다_응답한다() throws Exception {
        //1. 답변 2개가 올바르지 않은 오류 준비
        doThrow(SurveyResponseExceptions.invalidAnswers(List.of(
                new FieldViolation("answers[0].ratingValue", 6, CommonErrorCode.COMMON_MAX, Map.of("value", 5)),
                new FieldViolation("answers[1].textValue", "교재", CommonErrorCode.COMMON_NOT_ALLOWED_VALUE, Map.of()))))
                .when(surveyResponseService).create(any(), any());

        //2. 필드, 값, 사유가 모두 응답에 포함되는지 확인
        mvc.perform(post("/api/v1/surveys/{surveyId}/survey-responses", SURVEY_ID)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON_VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[*].field")
                        .value(contains("answers[0].ratingValue", "answers[1].textValue")))
                .andExpect(jsonPath("$.errors[*].value").value(contains(6, "교재")))
                .andExpect(jsonPath("$.errors[*].code").value(contains("COMMON_MAX", "COMMON_NOT_ALLOWED_VALUE")));
    }

    private void assertRejected(ApiException e, String code, String korean, String english) throws Exception {
        doThrow(e).when(surveyResponseService).create(any(), any());
        for (Map.Entry<String, String> message : Map.of("ko", korean, "en", english).entrySet()) {
            mvc.perform(post("/api/v1/surveys/{surveyId}/survey-responses", SURVEY_ID)
                            .header(HttpHeaders.ACCEPT_LANGUAGE, message.getKey())
                            .contentType(MediaType.APPLICATION_JSON).content("{}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value(code))
                    .andExpect(jsonPath("$.details.surveyId").value(SURVEY_ID.toString()))
                    .andExpect(jsonPath("$.message").value(message.getValue()));
        }
    }
}
