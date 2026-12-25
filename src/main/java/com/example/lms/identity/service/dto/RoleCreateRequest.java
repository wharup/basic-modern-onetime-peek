package com.example.lms.identity.service.dto;

import java.util.List;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 역할 생성 요청. permissionIds가 null이면 권한이 없는 역할을 생성한다. */
@Data
@NoArgsConstructor
@Schema(description = "역할 생성 요청")
public class RoleCreateRequest {

    @NotNull
    @Pattern(regexp = "^[A-Z][A-Z0-9_]{1,49}$")
    @Schema(description = "역할 코드(2~50자). 영문 대문자로 시작하고 영문 대문자, 숫자, 밑줄로 이루어진다. 다른 역할과 중복될 수 없으며 생성한 뒤에는 변경할 수 없다", example = "CONTENT_VIEWER")
    private String code;

    @NotBlank
    @Size(max = 100)
    @Schema(description = "이름(1~100자). 공백만으로 이루어질 수 없으며 앞뒤 공백은 제거하고 저장한다", example = "콘텐츠 담당자")
    private String name;

    @Size(max = 255)
    @Schema(description = "설명(255자 이하)", example = "과정과 공지를 조회한다", nullable = true)
    private String description;

    @Schema(description = "부여할 권한의 ID 목록. 존재하는 권한이어야 하고 중복될 수 없다. null이면 권한을 부여하지 않는다", nullable = true)
    private List<UUID> permissionIds;
}
