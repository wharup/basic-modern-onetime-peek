package com.example.lms.identity.repository.dto;

import java.time.Instant;
import java.util.UUID;

import lombok.Getter;
import lombok.Setter;

/** 역할 권한 (role_permission) */
@Getter
@Setter
public class RolePermissionEntity {

    /** 역할 */
    private UUID roleId;

    /** 권한 */
    private UUID permissionId;

    /** 매핑 일시 */
    private Instant createdAt = Instant.now();
}
