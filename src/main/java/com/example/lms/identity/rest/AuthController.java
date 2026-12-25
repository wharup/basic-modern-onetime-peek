package com.example.lms.identity.rest;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.example.lms.identity.service.AuthService;
import com.example.lms.identity.service.dto.AuthContextResponse;
import com.example.lms.identity.service.dto.LoginRequest;
import com.example.lms.identity.service.dto.LoginResponse;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

/**
 * 로그인과 현재 사용자의 조회. 경로가 {@code /auth}로 시작하는 API이다. 권한이 필요하지 않다.
 * 공통 오류(400, 401, 403, 404)는 CommonErrorResponsesCustomizer가 문서에 넣는다.
 */
@Tag(name = "인증", description = "로그인하고 현재 사용자의 역할과 권한을 조회한다.")
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    @Operation(summary = "로그인",
            description = "이메일과 비밀번호로 토큰을 발급한다. 개발 편의를 위한 API이며 인증 없이 호출한다. 이메일이나 비밀번호가 일치하지 않거나 비활성 사용자이면 401 `COMMON_UNAUTHENTICATED` 오류를 반환한다.")
    @SecurityRequirements
    @PostMapping("/auth/login")
    public LoginResponse login(@RequestBody LoginRequest request) {
        return authService.login(request);
    }

    @Operation(summary = "내 권한 조회",
            description = "현재 사용자의 정보, 역할, 권한을 조회한다. 권한은 가진 모든 역할의 권한을 합친 것이다. 인증된 모든 사용자가 호출할 수 있다.")
    @GetMapping("/auth/context")
    public AuthContextResponse getContext() {
        return authService.getContext();
    }
}
