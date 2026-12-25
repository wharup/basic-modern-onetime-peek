package com.example.lms.common.util;

import java.security.SecureRandom;
import java.util.UUID;

/**
 * UUIDv7(시간 순 정렬 가능) 생성기. 같은 밀리초에 생성한 값도 생성한 순서대로 커진다.
 *
 * <p>앞에서부터 생성한 시각(밀리초) 48비트, 버전 4비트, 순번 12비트, 변형 2비트, 무작위 값 62비트이다. 순서는 한 서버(JVM)
 * 안에서만 보장한다.
 */
public final class UuidV7 {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final int MAX_SEQUENCE = 0x0FFF;

    private static long lastMillis;
    private static int lastSequence;

    private UuidV7() {
    }

    public static UUID next() {
        return next(System.currentTimeMillis());
    }

    /**
     * 테스트가 시각을 정할 수 있게 {@link #next()}에서 나눈 메서드이다. 직전 값의 시각과 순번을 모든 호출이 함께 쓰므로
     * 현재보다 뒤의 시각은 넘기지 않는다.
     */
    static synchronized UUID next(long millis) {
        int sequence;
        if (millis > lastMillis) {
            // 새 밀리초이면 순번을 무작위 값에서 시작한다. 맨 위 비트는 비워 순번이 커질 자리를 남긴다
            sequence = RANDOM.nextInt(0x0800);
        } else if (lastSequence < MAX_SEQUENCE) {
            // 같은 밀리초이거나 시계가 뒤로 갔으면 직전 값의 시각에서 순번만 올린다
            millis = lastMillis;
            sequence = lastSequence + 1;
        } else {
            // 순번을 다 쓰면 다음 밀리초로 넘어간다
            millis = lastMillis + 1;
            sequence = 0;
        }
        lastMillis = millis;
        lastSequence = sequence;

        long msb = (millis << 16) | 0x7000L | sequence;
        long lsb = (RANDOM.nextLong() & 0x3FFFFFFFFFFFFFFFL) | 0x8000000000000000L;
        return new UUID(msb, lsb);
    }
}
