package com.example.lms.identity.repository.dto;

import java.time.Instant;
import java.util.UUID;

import com.example.lms.common.util.UuidV7;
import lombok.Getter;
import lombok.Setter;

/** 역할 (role) */
@Getter
@Setter
public class RoleEntity {

    /** 식별자 */
    private UUID id = UuidV7.next();

    /** 역할 코드(`^[A-Z][A-Z0-9_]{1,49}$`), 생성 후 변경 불가 */
    private String code;

    /** 역할 이름 */
    private String name;

    /** 설명 */
    private String description;

    /** 시스템 기본 역할 여부(삭제, 코드 변경 불가) */
    private boolean system = false;

    /** 생성 일시 */
    private Instant createdAt = Instant.now();

    /** 수정 일시 */
    private Instant updatedAt = Instant.now();

    /** 이 역할을 가진 사용자의 수(비활성 사용자 포함). 테이블의 컬럼이 아니며 조회할 때 서브쿼리로 읽는다 */
    private long userCount;

    /** 이 역할이 부여하는 권한의 수. 테이블의 컬럼이 아니며 조회할 때 서브쿼리로 읽는다 */
    private long permissionCount;
}
