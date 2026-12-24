package com.example.lms.identity.repository.dto;

import java.util.UUID;

import com.example.lms.common.util.UuidV7;
import lombok.Getter;
import lombok.Setter;

/** 권한 (permission) */
@Getter
@Setter
public class PermissionEntity {

    /** 식별자 */
    private UUID id = UuidV7.next();

    /** 대상 엔티티(예: notice, submission) */
    private String resource;

    /** 액션(예: create, publish, grade) */
    private String action;

    /** 설명 */
    private String description;
}
