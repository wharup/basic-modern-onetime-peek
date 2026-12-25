package com.example.lms.identity.service.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 로그인 응답. */
@Data
@NoArgsConstructor
@Schema(description = "로그인 결과")
public class LoginResponse {

    @Schema(description = "JWT 액세스 토큰. 이후 요청의 `Authorization` 헤더에 `Bearer {토큰}` 형식으로 넣는다")
    private String accessToken;

    @Schema(description = "토큰의 종류. 항상 `Bearer`이다", example = "Bearer")
    private String tokenType;

    @Schema(description = "만료까지 남은 시간(초)", example = "28800")
    private long expiresInSec;
}
