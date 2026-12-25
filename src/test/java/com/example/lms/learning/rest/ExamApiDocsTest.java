package com.example.lms.learning.rest;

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
import com.example.lms.learning.service.ExamAttemptService;
import com.example.lms.learning.service.ExamService;

/** 시험의 API 문서에 허용 정렬과 태그의 설명이 포함되는지 확인한다. 공통 항목은 공통 테스트가 확인한다. */
@SpringBootTest(properties = "spring.sql.init.mode=never")
@AutoConfigureMockMvc(addFilters = false)
class ExamApiDocsTest {

    @SpringBootConfiguration
    @EnableAutoConfiguration
    @Import({ExamController.class, ExamAttemptController.class, SortOptionsOperationCustomizer.class,
            OpenApiConfig.class})
    static class Config {
    }

    @Autowired
    MockMvc mvc;

    @MockitoBean
    ExamService examService;

    @MockitoBean
    ExamAttemptService examAttemptService;

    @Test
    void 시험의_API_문서에_허용_정렬과_태그가_포함된다() throws Exception {
        //1. 확인할 항목의 위치 준비
        String sortEnum = ".get.parameters[?(@.name=='sort')].schema.items.enum[*]";

        //2. 문서를 읽어 허용 정렬과 태그의 설명이 포함되는지 확인
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/v1/exams/{examId}/exam-attempts']" + sortEnum).value(
                        Matchers.contains("submittedAt,desc", "submittedAt,asc", "score,desc", "score,asc")))
                .andExpect(jsonPath("$.paths['/api/v1/exams/{examId}/exam-answers']" + sortEnum).value(
                        Matchers.contains("answeredAt,asc", "answeredAt,desc")))
                .andExpect(jsonPath("$.tags[?(@.name=='시험')].description").value(Matchers.contains(
                        Matchers.startsWith("차수의 시험과 문항을"))))
                .andExpect(jsonPath("$.tags[?(@.name=='시험 응시')].description").value(Matchers.contains(
                        Matchers.startsWith("시험에 응시해"))));
    }
}
