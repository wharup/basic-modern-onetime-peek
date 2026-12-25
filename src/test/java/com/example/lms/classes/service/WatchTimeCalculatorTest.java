package com.example.lms.classes.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;

import org.junit.jupiter.api.Test;

/** 진도 저장의 간격과 재생 위치로 시청한 구간을 인정하고, 시청 시간과 진도율을 계산하는지 확인한다. */
class WatchTimeCalculatorTest {

    private static final Instant LAST = Instant.parse("2026-01-01T00:00:00Z");

    @Test
    void 직전_저장에서_5초가_지나지_않으면_저장_간격이_짧다() {
        //1. 4.999초는 짧고 5초부터는 짧지 않은지 확인
        assertThat(WatchTimeCalculator.isTooSoon(LAST, LAST.plusMillis(4_999))).isTrue();
        assertThat(WatchTimeCalculator.isTooSoon(LAST, LAST.plusMillis(5_000))).isFalse();
    }

    @Test
    void 간격이_5초에서_30초까지일_때만_시청으로_인정한다() {
        //1. 간격마다 4초 앞으로 이동한 경우를 확인
        assertThat(isWatched(4_999, 0, 4, "1.0")).isFalse();
        assertThat(isWatched(5_000, 0, 4, "1.0")).isTrue();
        assertThat(isWatched(30_000, 0, 4, "1.0")).isTrue();
        assertThat(isWatched(30_001, 0, 4, "1.0")).isFalse();
    }

    @Test
    void 앞으로_이동한_거리가_경과_시간에_2초를_더한_값_이하이면_시청으로_인정한다() {
        //1. 10초가 지났을 때 12초까지 인정하고 13초는 건너뛴 것으로 판단하는지 확인
        assertThat(isWatched(10_000, 100, 112, "1.0")).isTrue();
        assertThat(isWatched(10_000, 100, 113, "1.0")).isFalse();
    }

    @Test
    void 되감거나_위치가_그대로이면_시청으로_인정하지_않는다() {
        //1. 뒤로 이동하거나 이동하지 않은 경우를 확인
        assertThat(isWatched(10_000, 100, 90, "1.0")).isFalse();
        assertThat(isWatched(10_000, 100, 100, "1.0")).isFalse();
    }

    @Test
    void 배속을_곱한_거리까지_인정하고_2배속을_초과하면_2배속으로_계산한다() {
        //1. 1.5배속은 10초에 17초까지 인정하는지 확인
        assertThat(isWatched(10_000, 0, 17, "1.5")).isTrue();
        assertThat(isWatched(10_000, 0, 18, "1.5")).isFalse();

        //2. 4배속으로 요청해도 22초까지만 인정하는지 확인
        assertThat(isWatched(10_000, 0, 22, "4.0")).isTrue();
        assertThat(isWatched(10_000, 0, 23, "4.0")).isFalse();
    }

    @Test
    void 같은_구간을_반복해_시청해도_한_번만_센다() {
        //1. 겹치는 두 구간을 표시하면 겹친 초를 한 번만 세는지 확인
        byte[] first = WatchTimeCalculator.mark(new byte[0], 0, 10);
        byte[] second = WatchTimeCalculator.mark(first, 5, 15);
        assertThat(WatchTimeCalculator.countWatchedSec(new byte[0])).isZero();
        assertThat(WatchTimeCalculator.countWatchedSec(first)).isEqualTo(10);
        assertThat(WatchTimeCalculator.countWatchedSec(second)).isEqualTo(15);

        //2. 떨어진 구간은 더해지는지 확인
        assertThat(WatchTimeCalculator.countWatchedSec(WatchTimeCalculator.mark(second, 100, 110))).isEqualTo(25);
    }

    @Test
    void 시청_맵은_4096바이트를_초과하지_않는다() {
        //1. 상한을 넘는 구간을 표시하면 상한까지만 표시하는지 확인
        byte[] map = WatchTimeCalculator.mark(new byte[0], 32_760, 40_000);
        assertThat(map).hasSize(4_096);
        assertThat(WatchTimeCalculator.countWatchedSec(map)).isEqualTo(8);

        //2. 상한을 넘은 뒤의 구간은 표시하지 않는지 확인
        assertThat(WatchTimeCalculator.mark(map, 40_000, 40_010)).isEqualTo(map);
    }

    @Test
    void 재생_시간의_90퍼센트_이상을_시청하면_완료이다() {
        //1. 나누어떨어지는 재생 시간의 경계를 확인
        assertThat(WatchTimeCalculator.isCompleted(539, 600)).isFalse();
        assertThat(WatchTimeCalculator.isCompleted(540, 600)).isTrue();

        //2. 나누어떨어지지 않는 15초는 13.5초 이상인 14초부터 완료인지 확인
        assertThat(WatchTimeCalculator.isCompleted(13, 15)).isFalse();
        assertThat(WatchTimeCalculator.isCompleted(14, 15)).isTrue();
    }

    @Test
    void 진도율은_완료한_차시의_비율을_소수_둘째_자리까지_반올림한다() {
        //1. 반올림과 0%, 100%를 확인
        assertThat(WatchTimeCalculator.toProgressRate(0, 3)).isEqualTo(new BigDecimal("0.00"));
        assertThat(WatchTimeCalculator.toProgressRate(1, 3)).isEqualTo(new BigDecimal("33.33"));
        assertThat(WatchTimeCalculator.toProgressRate(2, 3)).isEqualTo(new BigDecimal("66.67"));
        assertThat(WatchTimeCalculator.toProgressRate(3, 3)).isEqualTo(new BigDecimal("100.00"));
    }

    private static boolean isWatched(long elapsedMillis, int fromSec, int toSec, String playbackRate) {
        return WatchTimeCalculator.isWatched(LAST, LAST.plusMillis(elapsedMillis), fromSec, toSec,
                new BigDecimal(playbackRate));
    }
}
