package com.example.lms.common.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.example.lms.common.error.ErrorMessages;

import lombok.Getter;
import lombok.Setter;

/** 모든 API에 공통인 일시의 형식과 시간대 헤더를 확인한다. 특정 기능에 기대지 않도록 테스트용 API를 사용한다. */
@SpringBootTest(properties = {"spring.sql.init.mode=never", "app.default-time-zone=Asia/Seoul"})
@AutoConfigureMockMvc(addFilters = false)
class TimeFormatTest {

    @SpringBootConfiguration
    @EnableAutoConfiguration
    @Import({SampleController.class, GlobalExceptionHandler.class, ErrorMessages.class, MessageConfig.class})
    static class Config {
    }

    @RestController
    static class SampleController {

        /** 받은 일시를 그대로 반환하고, 어떤 시점으로 읽었는지 함께 반환한다. */
        @PostMapping("/samples")
        SampleResponse create(@RequestBody SampleRequest request) {
            SampleResponse response = new SampleResponse();
            response.setStartAt(request.getStartAt());
            response.setEpochSecond(request.getStartAt().getEpochSecond());
            return response;
        }

        @GetMapping("/samples/time-zone")
        String timeZone() {
            return RequestContextUtil.getTimeZone().getId();
        }
    }

    @Getter
    @Setter
    static class SampleRequest {
        private Instant startAt;
    }

    @Getter
    @Setter
    static class SampleResponse {
        private Instant startAt;
        private long epochSecond;
    }

    @Autowired
    private MockMvc mvc;

    @Test
    void 요청의_일시는_오프셋이_달라도_같은_시점으로_처리한다() throws Exception {
        //1. 오프셋만 다른 같은 시점의 일시를 모두 같은 시점으로 읽는지 확인
        long expected = Instant.parse("2026-03-10T00:00:00Z").getEpochSecond();
        for (String startAt : new String[] { "2026-03-10T09:00:00+09:00", "2026-03-09T19:00:00-05:00",
                "2026-03-10T00:00:00.000Z" }) {
            mvc.perform(post("/samples").contentType(MediaType.APPLICATION_JSON).content(body(startAt)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.epochSecond").value(expected));
        }
    }

    @Test
    void 응답의_일시는_UTC로_반환한다() throws Exception {
        //1. 요청의 일시가 다른 오프셋인 경우에도 응답은 UTC(Z)인지 확인
        mvc.perform(post("/samples").contentType(MediaType.APPLICATION_JSON).content(body("2026-03-01T08:30:15.123+09:00")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.startAt").value("2026-02-28T23:30:15.123Z"));
    }

    @Test
    void 오프셋이_없는_일시이면_오류를_반환한다() throws Exception {
        //1. 일시의 오프셋이 누락된 경우 읽을 수 없는 본문으로 400인지 확인
        mvc.perform(post("/samples").contentType(MediaType.APPLICATION_JSON).content(body("2026-03-10T09:00:00")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON_VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[0].code").value("COMMON_BODY_UNREADABLE"));
    }

    @Test
    void 시간대는_X_Time_Zone_헤더로_받고_없으면_기본_시간대이다() throws Exception {
        //1. 헤더의 시간대와, 헤더가 없을 때의 기본 시간대 확인
        mvc.perform(get("/samples/time-zone").header("X-Time-Zone", "America/New_York"))
                .andExpect(status().isOk())
                .andExpect(content().string("America/New_York"));
        mvc.perform(get("/samples/time-zone"))
                .andExpect(status().isOk())
                .andExpect(content().string("Asia/Seoul"));
    }

    @Test
    void 시간대_ID가_아니면_헤더_이름으로_오류를_반환한다() throws Exception {
        //1. 헤더의 값이 시간대 ID가 아닌 경우 400이고 헤더 이름과 값이 응답에 포함되는지 확인
        mvc.perform(get("/samples/time-zone").header("X-Time-Zone", "Seoul"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON_VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[0].field").value("X-Time-Zone"))
                .andExpect(jsonPath("$.errors[0].value").value("Seoul"))
                .andExpect(jsonPath("$.errors[0].code").value("COMMON_TYPE_MISMATCH"));
    }

    private static String body(String startAt) {
        return "{\"startAt\":\"" + startAt + "\"}";
    }
}
