package com.example.lms.identity.repository.dto;

import java.time.Instant;
import java.util.UUID;

import lombok.Getter;
import lombok.Setter;

/** 사용자 역할 (user_role) */
@Getter
@Setter
public class UserRoleEntity {

    /** 사용자 */
    private UUID userId;

    /** 역할 */
    private UUID roleId;

    /** 부여 일시 */
    private Instant grantedAt = Instant.now();

    /** 부여자(사용자 생성 시 자동 부여한 기본 `LEARNER`는 `NULL`) */
    private UUID grantedBy;

    /** 역할 코드. 테이블의 컬럼이 아니며 조회할 때 ROLE을 조인해 읽는다 */
    private String roleCode;

    /** 역할 이름. 테이블의 컬럼이 아니며 조회할 때 ROLE을 조인해 읽는다 */
    private String roleName;
}
