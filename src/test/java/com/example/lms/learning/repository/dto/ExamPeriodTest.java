package com.example.lms.learning.repository.dto;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;

import org.junit.jupiter.api.Test;

/** 응시 기간과 종료 시각의 경계에 있는 시각을 어떻게 판단하는지 확인한다. */
class ExamPeriodTest {

    private static final Instant OPEN_AT = Instant.parse("2026-03-01T00:00:00Z");
    private static final Instant CLOSE_AT = Instant.parse("2026-03-31T00:00:00Z");

    @Test
    void 응시_기간은_시작_일시를_포함하고_종료_일시를_포함하지_않는다() {
        //1. 응시를 시작할 때 판단하는 시험 확인
        ExamEntity exam = new ExamEntity();
        exam.setOpenAt(OPEN_AT);
        exam.setCloseAt(CLOSE_AT);
        assertThat(exam.isOpenAt(OPEN_AT.minusNanos(1))).isFalse();
        assertThat(exam.isOpenAt(OPEN_AT)).isTrue();
        assertThat(exam.isOpenAt(CLOSE_AT.minusNanos(1))).isTrue();
        assertThat(exam.isOpenAt(CLOSE_AT)).isFalse();

        //2. 목록에 응시할 수 있는지를 표시하는 조회 결과도 동일하게 판단하는지 확인
        ExamOverviewEntity overview = new ExamOverviewEntity();
        overview.setOpenAt(OPEN_AT);
        overview.setCloseAt(CLOSE_AT);
        assertThat(overview.isOpenAt(OPEN_AT.minusNanos(1))).isFalse();
        assertThat(overview.isOpenAt(OPEN_AT)).isTrue();
        assertThat(overview.isOpenAt(CLOSE_AT.minusNanos(1))).isTrue();
        assertThat(overview.isOpenAt(CLOSE_AT)).isFalse();
    }

    @Test
    void 종료_시각과_같은_시각까지는_만료가_아니다() {
        //1. 종료 시각과 같은 시각과 바로 뒤의 시각 확인
        ExamAttemptEntity attempt = new ExamAttemptEntity();
        attempt.setExpiresAt(CLOSE_AT);
        assertThat(attempt.isExpiredAt(CLOSE_AT)).isFalse();
        assertThat(attempt.isExpiredAt(CLOSE_AT.plusNanos(1))).isTrue();
    }
}
