package com.example.lms.identity.repository.dto;

import java.time.Instant;
import java.util.UUID;

import lombok.Getter;
import lombok.Setter;

/** 추출할 사용자의 조회 결과. 비밀번호 해시는 읽지 않는 읽기 전용 객체이다. */
@Getter
@Setter
public class UserExportEntity {

    private UUID id;

    private String email;

    private String name;

    private UserStatus status;

    /** 가진 역할의 코드를 세미콜론으로 이은 값. 역할이 없으면 null */
    private String roleCodes;

    private Instant createdAt;
}
