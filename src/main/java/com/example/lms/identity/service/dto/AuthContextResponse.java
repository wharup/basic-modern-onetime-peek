package com.example.lms.identity.service.dto;

import java.util.List;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 현재 사용자의 정보, 역할, 권한. */
@Data
@NoArgsConstructor
@Schema(description = "현재 사용자의 정보, 역할, 권한")
public class AuthContextResponse {

    @Schema(description = "사용자 ID")
    private UUID userId;

    @Schema(description = "이름", example = "홍길동")
    private String name;

    @Schema(description = "가진 역할의 목록. 역할이 없으면 빈 목록이다")
    private List<CurrentRole> roles;

    @Schema(description = "가진 모든 역할의 권한을 합친 권한 코드(`resource:action`) 목록. 역할이 없으면 빈 목록이다", example = "[\"notice:read\"]")
    private List<String> permissions;

    @Data
    @NoArgsConstructor
    @Schema(description = "현재 사용자가 가진 역할")
    public static class CurrentRole {

        @Schema(description = "역할 ID")
        private UUID id;

        @Schema(description = "역할 코드", example = "LEARNER")
        private String code;

        @Schema(description = "역할 이름", example = "학습자")
        private String name;
    }
}
