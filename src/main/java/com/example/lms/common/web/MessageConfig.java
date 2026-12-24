package com.example.lms.common.web;

import java.time.ZoneId;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.web.servlet.LocaleResolver;

/**
 * 요청의 언어와 시간대 설정. 언어는 Accept-Language로 정하고, 없거나 지원하지 않는 언어면 한국어이다. 시간대는
 * X-Time-Zone으로 정하고, 없을 때의 기본값은 application.yml의 app.default-time-zone이다.
 */
@Configuration
public class MessageConfig {

    /** 기본 시간대를 스프링의 전역 기본값으로 넣는다. {@link RequestContextUtil}가 요청의 시간대가 없을 때 이 값을 받는다. */
    MessageConfig(@Value("${app.default-time-zone}") ZoneId defaultTimeZone) {
        LocaleContextHolder.setDefaultTimeZone(TimeZone.getTimeZone(defaultTimeZone));
    }

    @Bean
    LocaleResolver localeResolver() {
        RequestLocaleContextResolver resolver = new RequestLocaleContextResolver();
        resolver.setSupportedLocales(List.of(Locale.KOREAN, Locale.ENGLISH));
        resolver.setDefaultLocale(Locale.KOREAN);
        return resolver;
    }
}
