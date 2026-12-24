package com.example.lms.security;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authorization.method.HandleAuthorizationDenied;

/**
 * Service 메서드에 필요한 권한 코드(resource:action)를 선언한다. 없으면 403이다.
 *
 * <p>스프링 시큐리티의 {@code @PreAuthorize("hasAuthority('...')")}를 감싼 애너테이션이다.
 * 거부되면 {@link PermissionDeniedHandler}가 필요한 권한을 담은 오류로 변환한다.
 *
 * <p>이 기능을 쓸 수 있는지만 확인한다. 대상 데이터를 다룰 수 있는지는 메서드 안에서 확인한다.
 * 프록시로 동작하므로 같은 클래스 안에서 호출하면 확인하지 않는다.
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@PreAuthorize("hasAuthority('{value}')")
@HandleAuthorizationDenied(handlerClass = PermissionDeniedHandler.class)
public @interface RequirePermission {

    String value();
}
