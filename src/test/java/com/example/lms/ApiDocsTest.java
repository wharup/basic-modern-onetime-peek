package com.example.lms;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.TreeMap;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** 모든 모듈의 API 문서에 걸친 확인이라 전체 컨텍스트로 문서를 생성한다. */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:lms-api-docs;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
class ApiDocsTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JsonMapper jsonMapper;

    @Test
    void 모든_API에_성공_응답이_포함된다() throws Exception {
        //1. 문서의 모든 API와 응답 조회
        Map<String, JsonNode> responses = readResponses();
        assertThat(responses).as("문서의 API").isNotEmpty();

        //2. 2xx 응답이 없는 API가 있는지 확인
        assertThat(responses.keySet())
                .filteredOn(api -> responses.get(api).propertyNames().stream().noneMatch(code -> code.startsWith("2")))
                .as("성공 응답이 없는 API")
                .isEmpty();
    }

    @Test
    void 파일을_추출하는_API의_성공_응답은_csv_파일이다() throws Exception {
        //1. 문서에서 파일을 추출하는 API와 응답 조회
        Map<String, JsonNode> responses = readResponses();
        responses.keySet().removeIf(api -> !api.endsWith("/export"));
        assertThat(responses).as("파일을 추출하는 API").isNotEmpty();

        //2. 200 응답의 본문에 text/csv가 없는 API가 있는지 확인
        assertThat(responses.keySet())
                .filteredOn(api -> !responses.get(api).path("200").path("content").has("text/csv"))
                .as("성공 응답이 csv 파일이 아닌 API")
                .isEmpty();
    }

    /** API 문서를 조회해 API({@code GET /api/v1/notices})마다 응답을 반환한다. */
    private Map<String, JsonNode> readResponses() throws Exception {
        String docs = mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        Map<String, JsonNode> responses = new TreeMap<>();
        jsonMapper.readTree(docs).path("paths").properties().forEach(path -> path.getValue().properties()
                .forEach(operation -> responses.put(operation.getKey().toUpperCase() + " " + path.getKey(),
                        operation.getValue().path("responses"))));
        return responses;
    }
}
