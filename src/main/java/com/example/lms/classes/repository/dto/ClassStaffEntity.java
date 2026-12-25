package com.example.lms.classes.repository.dto;

import java.time.Instant;
import java.util.UUID;

import lombok.Getter;
import lombok.Setter;

/** 차수 담당자 (class_staff) */
@Getter
@Setter
public class ClassStaffEntity {

    /** 차수 */
    private UUID classId;

    /** 담당자로 지정한 사용자 */
    private UUID userId;

    /** OPERATOR, INSTRUCTOR */
    private ClassStaffRole staffRole;

    /** 지정 일시 */
    private Instant assignedAt = Instant.now();

    /** 지정한 사용자 */
    private UUID assignedBy;

    /** 담당자의 이름. 테이블의 컬럼이 아니며 조회할 때 USERS를 조인해 읽는다 */
    private String userName;

    /** 담당자의 이메일. 테이블의 컬럼이 아니며 조회할 때 USERS를 조인해 읽는다 */
    private String userEmail;
}
