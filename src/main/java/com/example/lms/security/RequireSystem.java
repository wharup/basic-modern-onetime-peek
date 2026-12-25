package com.example.lms.security;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authorization.method.HandleAuthorizationDenied;

/**
 * 시스템이 실행하는 처리(배치, 이벤트로 시작하는 변경)인 Service 메서드에 붙인다. 수료 판정과 수료 처리, 수강 기간 만료, 시험 만료
 * 자동 제출이 해당한다.
 *
 * <p>{@link SystemContextUtil#runAsSystem}으로 실행한 호출만 통과하고, 사용자의 요청은 어떤 권한을 가졌어도 403이다.
 * 이 메서드는 현재 사용자를 읽지 않고 데이터 접근 판단도 하지 않는다. 그 처리가 묻는 판단에 답하는
 * {@code {Entity}Checker}는 선언하지 않는다.
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@PreAuthorize("hasAuthority('" + SystemContextUtil.AUTHORITY + "')")
@HandleAuthorizationDenied(handlerClass = PermissionDeniedHandler.class)
public @interface RequireSystem {
}
