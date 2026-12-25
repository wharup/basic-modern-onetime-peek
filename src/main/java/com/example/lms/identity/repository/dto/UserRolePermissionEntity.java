package com.example.lms.identity.repository.dto;

import java.util.UUID;

import lombok.Getter;
import lombok.Setter;

/** 사용자의 역할과 그 역할이 부여하는 권한의 조회 결과. 인증 정보를 구성할 때 쓰는 읽기 전용 객체이며 권한마다 한 건이다. */
@Getter
@Setter
public class UserRolePermissionEntity {

    private UUID roleId;

    private String roleCode;

    private String roleName;

    /** 권한 코드(resource:action). 권한이 하나도 없는 역할이면 null */
    private String permission;
}
