package com.example.lms.security;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authorization.method.HandleAuthorizationDenied;

/**
 * 시스템만 실행할 수 있는 Service 메서드에 붙인다. 수료 판정과 수료 처리, 수강 기간 만료, 시험 만료 자동 제출이 해당한다.
 *
 * <p>{@link SystemRunner}로 실행한 호출만 통과하고, 사용자의 요청은 어떤 권한을 가졌어도 403이다. 사용자가 하는 일과 흐름이 달라서
 * 따로 둔 메서드이다. 대상이 누구의 것인지 확인하지 않고, 그 사이 상태가 달라졌으면 오류 없이 넘어간다. 그 처리가 묻는 판단에
 * 답하는 {@code {Entity}Checker}는 선언하지 않는다.
 *
 * <p>시스템이 사용자의 기능을 그대로 쓸 때는 이 선언이 필요 없다. 그 메서드의 {@link RequirePermission}을 시스템 계정
 * ({@link SystemAccount})의 권한으로 통과한다.
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@PreAuthorize("hasAuthority('" + SystemAccount.AUTHORITY + "')")
@HandleAuthorizationDenied(handlerClass = PermissionDeniedHandler.class)
public @interface RequireSystem {
}
