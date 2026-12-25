package com.example.lms.learning.rest;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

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
import com.example.lms.common.error.ErrorMessages;
import com.example.lms.common.web.GlobalExceptionHandler;
import com.example.lms.common.web.MessageConfig;
import com.example.lms.learning.common.AssignmentExceptions;
import com.example.lms.learning.common.SubmissionExceptions;
import com.example.lms.learning.service.SubmissionService;

/** 과제와 제출의 고유 오류가 정해진 코드와 메시지로 응답되는지 확인한다. 오류 응답의 공통 형식은 공통 테스트가 확인한다. */
@SpringBootTest(properties = "spring.sql.init.mode=never")
@AutoConfigureMockMvc(addFilters = false)
class AssignmentErrorResponseTest {

    @SpringBootConfiguration
    @EnableAutoConfiguration
    @Import({SubmissionController.class, GlobalExceptionHandler.class, ErrorMessages.class, MessageConfig.class})
    static class Config {
    }

    private static final UUID ID = UUID.fromString("019b0000-0000-7000-8000-000000000001");

    private static final String SUBMISSIONS = "/api/v1/assignments/{assignmentId}/submissions";

    @Autowired
    MockMvc mvc;

    @MockitoBean
    SubmissionService submissionService;

    @Test
    void 제출할_수_없는_이유를_코드와_메시지와_과제_ID로_응답한다() throws Exception {
        //1. 이유마다 한국어와 영어의 메시지로 응답하는지 확인
        assertSubmitRejected(AssignmentExceptions.dueDatePassed(ID), "ASSIGNMENT_DUE_DATE_PASSED",
                "과제의 마감 일시가 지났습니다.", "The assignment is past its due date.");
        assertSubmitRejected(AssignmentExceptions.alreadySubmitted(ID), "ASSIGNMENT_ALREADY_SUBMITTED",
                "이미 제출한 과제입니다. 재제출로 변경할 수 있습니다.",
                "You have already submitted this assignment. Use resubmission to change it.");
    }

    @Test
    void 점수가_만점을_초과하면_만점을_사유에_포함하여_응답한다() throws Exception {
        //1. 만점이 50점인 과제에 60점을 부여한 오류의 응답 확인
        doThrow(SubmissionExceptions.scoreExceeded(60, 50)).when(submissionService).grade(any(), any(), any());
        mvc.perform(post(SUBMISSIONS + "/{submissionId}/grade", ID, ID).contentType("application/json").content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON_VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[0].field").value("score"))
                .andExpect(jsonPath("$.errors[0].value").value(60))
                .andExpect(jsonPath("$.errors[0].code").value("COMMON_MAX"))
                .andExpect(jsonPath("$.errors[0].reason").value("50 이하여야 합니다."));
    }

    private void assertSubmitRejected(ApiException e, String code, String korean, String english) throws Exception {
        doThrow(e).when(submissionService).submit(any(), any());
        mvc.perform(multipart(SUBMISSIONS, ID))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(code))
                .andExpect(jsonPath("$.message").value(korean))
                .andExpect(jsonPath("$.details.assignmentId").value(ID.toString()));
        mvc.perform(multipart(SUBMISSIONS, ID).header("Accept-Language", "en"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(english));
    }
}
