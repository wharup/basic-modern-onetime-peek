package com.example.lms;

import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.validation.autoconfigure.ValidationAutoConfiguration;
import org.springframework.context.annotation.Import;

import com.example.lms.security.MethodSecurityConfig;
import com.example.lms.security.PermissionDeniedHandler;

/**
 * Service 테스트의 설정. 권한 확인({@code @RequirePermission})과 요청의 검증({@code @Valid})은 스프링의 프록시가 하므로, 둘이
 * 실제로 동작하게 띄운다. DB와 웹은 띄우지 않는다. 매퍼와 다른 모듈의 Service, Checker는 테스트가 목으로 넣는다.
 */
@TestConfiguration
@Import({MethodSecurityConfig.class, PermissionDeniedHandler.class})
@ImportAutoConfiguration(ValidationAutoConfiguration.class)
public class ServiceTestConfig {
}
