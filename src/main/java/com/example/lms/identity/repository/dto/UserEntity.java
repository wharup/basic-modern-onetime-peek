package com.example.lms.identity.repository.dto;

import java.time.Instant;
import java.util.UUID;

import lombok.Getter;
import lombok.Setter;

/** 사용자 (users) */
@Getter
@Setter
public class UserEntity {

    /** 식별자 */
    private UUID id;

    /** 로그인 이메일 */
    private String email;

    /** 비밀번호 해시(API 응답에 포함하지 않음). 비밀번호를 대조하는 조회(selectByEmail)에서만 채운다 */
    private String passwordHash;

    /** 이름 */
    private String name;

    /** ACTIVE, INACTIVE */
    private UserStatus status;

    /** 생성 일시 */
    private Instant createdAt;

    /** 수정 일시 */
    private Instant updatedAt;

    // 상태를 묻는 메서드이다.

    public boolean isActive() {
        return getStatus() == UserStatus.ACTIVE;
    }
}
