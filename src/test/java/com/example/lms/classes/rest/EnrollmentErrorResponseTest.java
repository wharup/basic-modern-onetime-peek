package com.example.lms.classes.rest;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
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

import com.example.lms.classes.common.EnrollmentExceptions;
import com.example.lms.classes.service.EnrollmentService;
import com.example.lms.classes.service.LessonProgressService;
import com.example.lms.common.error.ErrorMessages;
import com.example.lms.common.web.GlobalExceptionHandler;
import com.example.lms.common.web.MessageConfig;

/** 수강의 고유 오류가 정해진 코드와 메시지로 응답되는지 확인한다. 오류 응답의 공통 형식은 공통 테스트가 확인한다. */
@SpringBootTest(properties = "spring.sql.init.mode=never")
@AutoConfigureMockMvc(addFilters = false)
class EnrollmentErrorResponseTest {

    @SpringBootConfiguration
    @EnableAutoConfiguration
    @Import({ EnrollmentController.class, LessonProgressController.class, GlobalExceptionHandler.class,
            ErrorMessages.class, MessageConfig.class })
    static class Config {
    }

    private static final UUID ID = UUID.fromString("019b0000-0000-7000-8000-000000000001");

    @Autowired
    MockMvc mvc;

    @MockitoBean
    EnrollmentService enrollmentService;

    @MockitoBean
    LessonProgressService lessonProgressService;

    @Test
    void 신청할_수_없는_이유를_코드와_메시지와_차수_ID로_응답한다() throws Exception {
        //1. 신청 기간이 아닐 때의 응답을 확인
        doThrow(EnrollmentExceptions.applyPeriodClosed(ID)).when(enrollmentService).apply(any());
        mvc.perform(post("/api/v1/classes/{classId}/enrollments", ID))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ENROLLMENT_APPLY_PERIOD_CLOSED"))
                .andExpect(jsonPath("$.message").value("수강 신청 기간이 아닙니다."))
                .andExpect(jsonPath("$.details.classId").value(ID.toString()));

        //2. 이미 신청했을 때의 응답을 확인
        doThrow(EnrollmentExceptions.alreadyApplied(ID)).when(enrollmentService).apply(any());
        mvc.perform(post("/api/v1/classes/{classId}/enrollments", ID))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ENROLLMENT_ALREADY_APPLIED"))
                .andExpect(jsonPath("$.message").value("이미 신청한 차수입니다."))
                .andExpect(jsonPath("$.details.classId").value(ID.toString()));
    }

    @Test
    void 수강_중이_아닌_수강_건의_오류를_코드와_메시지와_수강_건_ID로_응답한다() throws Exception {
        //1. 진도를 저장할 때의 응답을 확인
        doThrow(EnrollmentExceptions.notEnrolled(ID)).when(lessonProgressService).update(any(), any(), any());
        mvc.perform(put("/api/v1/enrollments/{id}/lesson-progresses/{lessonId}", ID, ID)
                        .contentType("application/json").content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ENROLLMENT_NOT_ENROLLED"))
                .andExpect(jsonPath("$.message").value("수강 중인 상태가 아닙니다."))
                .andExpect(jsonPath("$.details.enrollmentId").value(ID.toString()));
    }
}
