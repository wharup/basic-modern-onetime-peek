package com.example.lms.identity.repository.dto;

import java.time.Instant;
import java.util.UUID;

import com.example.lms.common.util.UuidV7;
import lombok.Getter;
import lombok.Setter;

/** 사용자 (users) */
@Getter
@Setter
public class UserEntity {

    /** 식별자 */
    private UUID id = UuidV7.next();

    /** 로그인 이메일 */
    private String email;

    /** 비밀번호 해시(API 응답에 포함하지 않음) */
    private String passwordHash;

    /** 이름 */
    private String name;

    /** ACTIVE, INACTIVE */
    private UserStatus status = UserStatus.ACTIVE;

    /** 생성 일시 */
    private Instant createdAt = Instant.now();

    /** 수정 일시 */
    private Instant updatedAt = Instant.now();

    // 상태를 묻는 메서드이다.

    public boolean isActive() {
        return getStatus() == UserStatus.ACTIVE;
    }
}
