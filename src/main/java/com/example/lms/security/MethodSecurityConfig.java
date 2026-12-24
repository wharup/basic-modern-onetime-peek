package com.example.lms.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.annotation.AnnotationTemplateExpressionDefaults;

/** 메서드 보안. {@link RequirePermission}이 감싼 {@code @PreAuthorize}를 스프링 시큐리티가 처리한다. */
@Configuration
@EnableMethodSecurity
public class MethodSecurityConfig {

    /** 메타 애너테이션의 {@code {value}} 자리를 애너테이션 속성값으로 채운다. */
    @Bean
    static AnnotationTemplateExpressionDefaults templateExpressionDefaults() {
        return new AnnotationTemplateExpressionDefaults();
    }
}
