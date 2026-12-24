package com.example.lms.security;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.servlet.LocaleResolver;

import com.example.lms.common.error.CommonErrorCode;
import com.example.lms.common.error.ErrorMessages;
import com.example.lms.common.error.ErrorResponse;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import tools.jackson.databind.json.JsonMapper;

/** JWT Bearer 무상태 인증. /api/v1/** 는 모두 인증이 필요하다. */
@Configuration
public class SecurityConfig {

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, JwtService jwtService, AuthContextLoader loader,
            ErrorMessages messages, LocaleResolver localeResolver, JsonMapper jsonMapper) throws Exception {
        ErrorWriter unauthenticated = (request, response) -> write(response, HttpStatus.UNAUTHORIZED, jsonMapper,
                messages.toResponse(CommonErrorCode.COMMON_UNAUTHENTICATED, localeResolver.resolveLocale(request)));
        ErrorWriter forbidden = (request, response) -> write(response, HttpStatus.FORBIDDEN, jsonMapper,
                messages.toResponse(CommonErrorCode.COMMON_FORBIDDEN, localeResolver.resolveLocale(request)));
        AuthenticationEntryPoint entryPoint = (request, response, e) -> unauthenticated.write(request, response);
        http.csrf(csrf -> csrf.disable())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                // H2 콘솔(개발용)이 프레임을 쓴다.
                .headers(h -> h.frameOptions(f -> f.sameOrigin()))
                .authorizeHttpRequests(a -> a
                        // 로그인은 설계 범위 밖이며 개발 편의를 위해 둔 API이다.
                        .requestMatchers("/api/v1/auth/login").permitAll()
                        .requestMatchers("/api/v1/**").authenticated()
                        .anyRequest().permitAll())
                .oauth2ResourceServer(o -> o
                        .jwt(j -> j.decoder(jwtService.decoder()).jwtAuthenticationConverter(loader::authenticate))
                        .authenticationEntryPoint(entryPoint)
                        .accessDeniedHandler((request, response, e) -> forbidden.write(request, response)))
                .exceptionHandling(e -> e.authenticationEntryPoint(entryPoint));
        return http.build();
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    /** 필터 단계의 오류 응답. 컨트롤러에 닿기 전이라 요청의 언어를 직접 구해 쓴다. */
    private interface ErrorWriter {
        void write(HttpServletRequest request, HttpServletResponse response) throws IOException;
    }

    private static void write(HttpServletResponse response, HttpStatus status, JsonMapper jsonMapper,
            ErrorResponse body) throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write(jsonMapper.writeValueAsString(body));
    }
}
