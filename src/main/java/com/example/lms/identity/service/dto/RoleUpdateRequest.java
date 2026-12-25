package com.example.lms.identity.service.dto;

import java.util.List;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 역할 수정 요청. 부여한 권한을 전체 교체한다. 코드는 변경할 수 없다. */
@Data
@NoArgsConstructor
@Schema(description = "역할 수정 요청")
public class RoleUpdateRequest {

    @NotBlank
    @Size(max = 100)
    @Schema(description = "이름(1~100자). 공백만으로 이루어질 수 없으며 앞뒤 공백은 제거하고 저장한다", example = "콘텐츠 담당자")
    private String name;

    @Size(max = 255)
    @Schema(description = "설명(255자 이하)", example = "과정과 공지를 조회한다", nullable = true)
    private String description;

    @NotNull
    @Schema(description = "부여할 권한의 ID 목록. 존재하는 권한이어야 하고 중복될 수 없다. 이 목록으로 전체 교체하며 빈 목록이면 모든 권한을 회수한다")
    private List<UUID> permissionIds;
}
