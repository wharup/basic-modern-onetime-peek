package com.example.lms.security;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authorization.method.HandleAuthorizationDenied;

/**
 * 시스템 처리만 호출하는 Service 메서드에 붙인다. 수료 판정, 수강 기간 만료, 시험 만료 자동 제출이 해당한다.
 *
 * <p>{@link SystemContextUtil#runAsSystem}으로 실행한 호출만 통과하고, 사용자의 요청은 어떤 권한을 가졌어도 403이다.
 * 이 메서드는 현재 사용자를 읽지 않고 데이터 접근 판단도 하지 않는다.
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@PreAuthorize("hasAuthority('" + SystemContextUtil.AUTHORITY + "')")
@HandleAuthorizationDenied(handlerClass = PermissionDeniedHandler.class)
public @interface RequireSystem {
}
