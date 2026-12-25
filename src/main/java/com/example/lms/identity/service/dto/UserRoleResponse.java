package com.example.lms.identity.service.dto;

import java.time.Instant;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 사용자에게 부여된 역할의 응답. */
@Data
@NoArgsConstructor
@Schema(description = "사용자에게 부여된 역할")
public class UserRoleResponse {

    @Schema(description = "사용자 ID")
    private UUID userId;

    @Schema(description = "역할 ID")
    private UUID roleId;

    @Schema(description = "역할 코드", example = "LEARNER")
    private String roleCode;

    @Schema(description = "역할 이름", example = "학습자")
    private String roleName;

    @Schema(description = "부여 일시. 응답의 일시는 모두 UTC(`Z`)이다", example = "2026-03-10T00:00:00Z")
    private Instant grantedAt;

    @Schema(description = "부여자의 사용자 ID. 사용자를 생성할 때 자동으로 부여한 역할이면 null이다", nullable = true)
    private UUID grantedBy;
}
