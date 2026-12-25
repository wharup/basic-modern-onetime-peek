package com.example.lms.identity.service.dto;

import java.util.List;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 역할 응답. permissions는 상세, 생성, 수정의 응답에만 있고 목록에서는 null이다. */
@Data
@NoArgsConstructor
@Schema(description = "역할")
public class RoleResponse {

    @Schema(description = "역할 ID")
    private UUID id;

    @Schema(description = "역할 코드", example = "NOTICE_MANAGER")
    private String code;

    @Schema(description = "이름", example = "공지 관리자")
    private String name;

    @Schema(description = "설명", nullable = true)
    private String description;

    @Schema(description = "시스템 기본 역할 여부. true이면 삭제할 수 없다")
    private boolean system;

    @Schema(description = "이 역할을 가진 사용자의 수. 비활성 사용자를 포함한다", example = "3")
    private long userCount;

    @Schema(description = "이 역할이 부여하는 권한의 수", example = "6")
    private long permissionCount;

    @Schema(description = "이 역할이 부여하는 권한의 목록. 역할 목록의 응답에서는 null이다", nullable = true)
    private List<GrantedPermission> permissions;

    @Data
    @NoArgsConstructor
    @Schema(description = "역할이 부여하는 권한")
    public static class GrantedPermission {

        @Schema(description = "권한 ID")
        private UUID id;

        @Schema(description = "권한 코드(`resource:action`)", example = "notice:read")
        private String code;
    }
}
