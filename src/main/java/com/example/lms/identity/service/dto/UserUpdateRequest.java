package com.example.lms.identity.service.dto;

import com.example.lms.identity.repository.dto.UserStatus;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 사용자 수정 요청. 이메일과 비밀번호는 변경할 수 없다. */
@Data
@NoArgsConstructor
@Schema(description = "사용자 수정 요청")
public class UserUpdateRequest {

    @NotBlank
    @Size(max = 50)
    @Schema(description = "이름(1~50자). 공백만으로 이루어질 수 없으며 앞뒤 공백은 제거하고 저장한다", example = "홍길동")
    private String name;

    @NotNull
    @Schema(description = "사용자 상태. `ACTIVE`(활성), `INACTIVE`(비활성). 비활성 사용자는 로그인할 수 없고 발급된 토큰도 쓸 수 없다", example = "ACTIVE")
    private UserStatus status;
}
