package com.example.lms.identity.service.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

/** 로그인 요청. */
@Data
@NoArgsConstructor
@Schema(description = "로그인 요청")
public class LoginRequest {

    @NotBlank
    @Schema(description = "이메일. 대소문자는 구분하지 않는다", example = "admin@example.com")
    private String email;

    @NotBlank
    @ToString.Exclude
    @Schema(description = "비밀번호", format = "password")
    private String password;
}
