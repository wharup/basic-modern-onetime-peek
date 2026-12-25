package com.example.lms.survey.repository.dto;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;

import org.junit.jupiter.api.Test;

/** 설문의 응답 기간 판단을 경계의 시각에서 확인한다. */
class SurveyEntityTest {

    private static final Instant OPEN_AT = Instant.parse("2026-03-10T00:00:00Z");
    private static final Instant CLOSE_AT = Instant.parse("2026-03-31T09:00:00Z");

    @Test
    void 응답_기간은_시작_일시를_포함하고_종료_일시를_포함하지_않는다() {
        //1. 응답 기간이 있는 설문 준비
        SurveyEntity survey = new SurveyEntity();
        survey.setOpenAt(OPEN_AT);
        survey.setCloseAt(CLOSE_AT);

        //2. 시작 일시부터 종료 일시 직전까지 응답할 수 있는지 확인
        assertThat(survey.isRespondableAt(OPEN_AT)).isTrue();
        assertThat(survey.isRespondableAt(CLOSE_AT.minusNanos(1))).isTrue();

        //3. 시작 일시 직전과 종료 일시에는 응답할 수 없는지 확인
        assertThat(survey.isRespondableAt(OPEN_AT.minusNanos(1))).isFalse();
        assertThat(survey.isRespondableAt(CLOSE_AT)).isFalse();
    }
}
