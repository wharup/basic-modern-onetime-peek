package com.example.lms.security;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 권한을 요구하지 않는 Service 메서드에 붙인다. 로그인, 내 권한 조회, 인증에 쓰는 사용자 정보의 조회가 해당한다.
 *
 * <p>Service의 공개 메서드는 {@link RequirePermission}, {@link RequireSystem}, 이 애너테이션 가운데 하나를 선언한다.
 * 다른 모듈이 묻는 판단에 답하는 {@code {Entity}Checker}는 진입점이 아니므로 아무것도 선언하지 않는다.
 * 이 애너테이션은 확인하는 것이 없는 표시이다. 인증이 필요한지는 경로의 설정({@link SecurityConfig})이 정한다.
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface PublicApi {
}
