package com.example.lms.identity.service.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.example.lms.identity.repository.dto.UserStatus;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 사용자 응답. 비밀번호 해시는 포함하지 않는다. */
@Data
@NoArgsConstructor
@Schema(description = "사용자")
public class UserResponse {

    @Schema(description = "사용자 ID")
    private UUID userId;

    @Schema(description = "이름", example = "홍길동")
    private String name;

    @Schema(description = "이메일", example = "hong@example.com")
    private String email;

    @Schema(description = "가진 역할의 목록. 역할이 없으면 빈 목록이다")
    private List<GrantedRole> roles;

    @Schema(description = "사용자 상태. `ACTIVE`(활성), `INACTIVE`(비활성)")
    private UserStatus status;

    @Schema(description = "생성 일시. 응답의 일시는 모두 UTC(`Z`)이다", example = "2026-03-10T00:00:00Z")
    private Instant createdAt;

    @Data
    @NoArgsConstructor
    @Schema(description = "사용자가 가진 역할")
    public static class GrantedRole {

        @Schema(description = "역할 ID")
        private UUID id;

        @Schema(description = "역할 코드", example = "LEARNER")
        private String code;
    }
}
