package com.example.lms.security;

import java.util.UUID;

import jakarta.validation.constraints.NotNull;

/**
 * 인증에 쓰는 사용자 정보의 조회. 스프링 시큐리티의 {@code UserDetailsService}처럼 하위 계층인 security가 인터페이스를 정의하고
 * 사용자를 가진 모듈이 구현한다.
 */
public interface CurrentUserLoader {

    /** 사용자 ID로 사용자, 역할, 권한을 조회한다. 사용자가 없거나 쓸 수 없으면 null이다. */
    CurrentUser loadCurrentUser(@NotNull UUID userId);
}
