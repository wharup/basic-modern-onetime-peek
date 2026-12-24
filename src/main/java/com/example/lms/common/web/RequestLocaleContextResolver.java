package com.example.lms.common.web;

import java.time.DateTimeException;
import java.time.ZoneId;
import java.util.Locale;
import java.util.TimeZone;

import org.springframework.context.i18n.LocaleContext;
import org.springframework.context.i18n.TimeZoneAwareLocaleContext;
import org.springframework.web.servlet.LocaleContextResolver;
import org.springframework.web.servlet.i18n.AcceptHeaderLocaleResolver;

import com.example.lms.common.error.ApiException;
import com.example.lms.common.error.CommonErrorCode;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * 요청의 언어와 시간대를 정한다. 언어는 Accept-Language 헤더, 시간대는 X-Time-Zone 헤더(IANA 시간대 ID)로
 * 받는다. 스프링이 요청마다 이 결과를 {@code LocaleContextHolder}에 넣어 둔다. 시간대는
 * {@link RequestContextUtil}로 읽는다.
 *
 * <p>
 * 시간대 헤더가 없으면 서버의 기본 시간대가 쓰인다({@link RequestContextUtil}). 헤더의 값이 시간대 ID가 아니면 시간대를 읽는
 * 시점에 400 오류를 반환한다. 요청을 받는 시점에 예외를 던지면 오류 응답의 형식을 맞출 수 없기 때문이다.
 */
public class RequestLocaleContextResolver extends AcceptHeaderLocaleResolver implements LocaleContextResolver {

    public static final String TIME_ZONE_HEADER = "X-Time-Zone";

    @Override
    public LocaleContext resolveLocaleContext(HttpServletRequest request) {
        Locale locale = resolveLocale(request);
        String timeZone = request.getHeader(TIME_ZONE_HEADER);
        return new TimeZoneAwareLocaleContext() {

            @Override
            public Locale getLocale() {
                return locale;
            }

            @Override
            public TimeZone getTimeZone() {
                return timeZone == null || timeZone.isBlank() ? null : parse(timeZone.trim());
            }
        };
    }

    @Override
    public void setLocaleContext(HttpServletRequest request, HttpServletResponse response, LocaleContext localeContext) {
        throw new UnsupportedOperationException("언어와 시간대는 요청 헤더로만 정한다");
    }

    private static TimeZone parse(String timeZone) {
        try {
            return TimeZone.getTimeZone(ZoneId.of(timeZone));
        } catch (DateTimeException e) {
            throw ApiException.validation(TIME_ZONE_HEADER, timeZone, CommonErrorCode.COMMON_TYPE_MISMATCH);
        }
    }
}
