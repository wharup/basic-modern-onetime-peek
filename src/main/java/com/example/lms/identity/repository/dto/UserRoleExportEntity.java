package com.example.lms.identity.repository.dto;

import java.time.Instant;
import java.util.UUID;

import lombok.Getter;
import lombok.Setter;

/** 추출할 사용자 역할 부여 현황의 조회 결과. 사용자와 역할의 이름을 더한 읽기 전용 객체이다. */
@Getter
@Setter
public class UserRoleExportEntity {

    private UUID userId;

    private String userEmail;

    private String userName;

    private UUID roleId;

    private String roleCode;

    private String roleName;

    private Instant grantedAt;

    /** 부여자. 사용자를 생성할 때 자동으로 부여한 역할이면 null */
    private UUID grantedBy;
}
