package com.example.lms.identity.service.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

/** 사용자 계정 생성 요청. 일괄 등록은 파일의 행마다 이 객체로 검증한다. */
@Data
@NoArgsConstructor
@Schema(description = "사용자 계정 생성 요청")
public class UserCreateRequest {

    @NotBlank
    @Email
    @Size(max = 255)
    @Schema(description = "이메일(255자 이하). 로그인에 쓰며 다른 사용자와 중복될 수 없다. 대소문자는 구분하지 않으며 소문자로 저장한다",
            example = "hong@example.com")
    private String email;

    @NotBlank
    @Size(max = 50)
    @Schema(description = "이름(1~50자). 공백만으로 이루어질 수 없으며 앞뒤 공백은 제거하고 저장한다", example = "홍길동")
    private String name;

    @NotBlank
    @Size(max = 72)
    @Pattern(regexp = "[\\x20-\\x7E]{8,}")
    @ToString.Exclude
    @Schema(description = "초기 비밀번호(8~72자). 영문자, 숫자, 특수 문자로 이루어진다. 해시로 저장한다", format = "password")
    private String initialPassword;
}
