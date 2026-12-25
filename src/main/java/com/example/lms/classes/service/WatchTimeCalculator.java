package com.example.lms.classes.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.util.BitSet;

/**
 * 시청 시간의 계산. 진도 저장 사이의 경과 시간과 재생 위치의 변화로 실제 시청한 구간인지 판단하고, 시청한 초를 시청 맵에 표시한다.
 * 저장된 값을 읽고 쓰는 일은 {@link LessonProgressService}가 한다. 빈이 아니며 static 메서드로 쓴다.
 */
public final class WatchTimeCalculator {

    /** 진도를 저장하는 최소 간격(초) */
    private static final double MIN_INTERVAL_SEC = 5;

    /** 시청으로 인정하는 최대 간격(초) */
    private static final double MAX_INTERVAL_SEC = 30;

    private static final double MAX_PLAYBACK_RATE = 2.0;

    /** 저장 시각과 재생 위치의 오차로 허용하는 여유(초) */
    private static final double TOLERANCE_SEC = 2;

    /** 시청 맵의 최대 비트 수. 4,096바이트이고 약 9시간이다 */
    private static final int MAX_MAP_BITS = 4096 * 8;

    private WatchTimeCalculator() {
    }

    /** 직전 저장에서 최소 간격이 지나지 않았는가. true이면 진도를 저장하지 않는다. */
    public static boolean isTooSoon(Instant lastHeartbeatAt, Instant now) {
        return elapsedSec(lastHeartbeatAt, now) < MIN_INTERVAL_SEC;
    }

    /**
     * 직전 위치에서 현재 위치까지를 실제로 시청했다고 인정하는가. 간격이 5초 이상 30초 이하이고, 앞으로 이동한 거리가 그 시간에 배속으로
     * 재생할 수 있는 거리(여유 2초) 이하이면 true이다. 배속은 2.0을 초과하면 2.0으로 계산한다.
     */
    public static boolean isWatched(Instant lastHeartbeatAt, Instant now, int fromSec, int toSec,
            BigDecimal playbackRate) {
        double elapsed = elapsedSec(lastHeartbeatAt, now);
        double rate = Math.min(playbackRate.doubleValue(), MAX_PLAYBACK_RATE);
        int advance = toSec - fromSec;
        return elapsed >= MIN_INTERVAL_SEC && elapsed <= MAX_INTERVAL_SEC
                && advance > 0 && advance <= elapsed * rate + TOLERANCE_SEC;
    }

    private static double elapsedSec(Instant from, Instant to) {
        return Duration.between(from, to).toMillis() / 1000.0;
    }

    /** 시청 맵에 [fromSec, toSec) 구간을 표시한 새 맵을 반환한다. 이미 표시된 초는 그대로이므로 반복해 시청해도 한 번만 센다. */
    public static byte[] mark(byte[] watchedMap, int fromSec, int toSec) {
        BitSet map = BitSet.valueOf(watchedMap);
        map.set(Math.min(fromSec, MAX_MAP_BITS), Math.min(toSec, MAX_MAP_BITS));
        return map.toByteArray();
    }

    /** 시청 맵에 표시된 초의 수. */
    public static int countWatchedSec(byte[] watchedMap) {
        return BitSet.valueOf(watchedMap).cardinality();
    }

    /** 재생 시간의 90% 이상을 시청했는가. */
    public static boolean isCompleted(int watchedSec, int durationSec) {
        return watchedSec * 10L >= durationSec * 9L;
    }

    /** 완료한 차시의 비율(0.00~100.00). 소수 둘째 자리까지 반올림한다. */
    public static BigDecimal toProgressRate(long completedLessons, long totalLessons) {
        return BigDecimal.valueOf(completedLessons * 100)
                .divide(BigDecimal.valueOf(totalLessons), 2, RoundingMode.HALF_UP);
    }
}
