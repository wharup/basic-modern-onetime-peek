package com.example.lms.common.web;

import java.time.ZoneId;

import org.springframework.context.i18n.LocaleContextHolder;

/**
 * 요청에 딸려 온 화면의 상태. 지금은 시간대(X-Time-Zone 헤더)를 제공한다. 헤더를 읽는 일은
 * {@link RequestLocaleContextResolver}가 하고, 여기서는 그 결과를 꺼낸다. API를 요청한 사용자는
 * {@code UserContextUtil}가 제공한다. 빈이 아니며 static 메서드로 쓴다.
 */
public final class RequestContextUtil {

    private RequestContextUtil() {
    }

    /**
     * 화면의 현재 시간대. 날짜(yyyy-MM-dd)로 받은 값을 어느 시간대의 날짜로 변환할지 정할 때 사용한다. 요청에 시간대가 누락되었거나 요청
     * 밖(배치 등)에서 부르면 서버의 기본 시간대이다. 헤더의 값이 시간대 ID가 아니면 400이다.
     *
     * <p>기본 시간대는 {@link MessageConfig}가 시작할 때 {@link LocaleContextHolder}의 기본값으로 넣어 둔다. 그 설정이
     * 실행되지 않은 곳(스프링을 띄우지 않는 테스트 등)에서는 JVM의 시간대가 쓰인다.
     */
    public static ZoneId getTimeZone() {
        return LocaleContextHolder.getTimeZone().toZoneId();
    }
}
