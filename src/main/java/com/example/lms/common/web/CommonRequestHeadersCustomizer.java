package com.example.lms.common.web;

import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.parameters.HeaderParameter;

/** 모든 API에 공통인 요청 헤더(언어, 시간대)를 API 문서에 넣는다. 헤더를 읽는 일은 {@link RequestLocaleContextResolver}가 한다. */
@Component
public class CommonRequestHeadersCustomizer implements OpenApiCustomizer {

    private final String defaultTimeZone;

    CommonRequestHeadersCustomizer(@Value("${app.default-time-zone}") String defaultTimeZone) {
        this.defaultTimeZone = defaultTimeZone;
    }

    @Override
    public void customise(OpenAPI openApi) {
        if (openApi.getPaths() == null) {
            return;
        }
        openApi.getPaths().values().forEach(item -> item.readOperations().forEach(operation -> {
            operation.addParametersItem(new HeaderParameter().name("Accept-Language").required(false)
                    .description("응답 메시지의 언어. 한국어(`ko`)와 영어(`en`)를 지원한다. 생략하거나 지원하지 않는 언어이면 한국어로 응답한다")
                    .schema(new StringSchema()).example("ko"));
            operation.addParametersItem(new HeaderParameter().name(RequestLocaleContextResolver.TIME_ZONE_HEADER).required(false)
                    .description("화면의 현재 시간대(IANA 시간대 ID). 날짜로 받는 값을 이 시간대의 날짜로 해석한다. "
                            + "생략하면 서버의 기본 시간대(`" + defaultTimeZone + "`)를 쓴다")
                    .schema(new StringSchema()).example(defaultTimeZone));
        }));
    }
}
