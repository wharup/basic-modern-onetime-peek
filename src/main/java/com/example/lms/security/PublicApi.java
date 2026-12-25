package com.example.lms.security;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 권한을 요구하지 않는 Service 메서드에 붙인다. 로그인, 내 권한 조회, 다른 모듈이 묻는 판단처럼 어떤 권한에도 묶이지 않는 메서드이다.
 *
 * <p>Service의 공개 메서드는 {@link RequirePermission}, {@link RequireSystem}, 이 애너테이션 가운데 하나를 선언한다.
 * 이 애너테이션은 확인하는 것이 없는 표시이다. 인증이 필요한지는 경로의 설정({@link SecurityConfig})이 정한다.
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface PublicApi {
}
