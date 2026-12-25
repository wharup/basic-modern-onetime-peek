package com.example.lms.course.repository.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import com.example.lms.common.util.UuidV7;

import lombok.Getter;
import lombok.Setter;

/** 과정 (course) */
@Getter
@Setter
public class CourseEntity {

    /** 식별자 */
    private UUID id = UuidV7.next();

    /** 이 과정을 등록한 개발 프로젝트 */
    private UUID sourceProjectId;

    /** 과정 코드. 버전이 달라도 동일하다 */
    private String code;

    /** 버전 번호. 개정할 때마다 1씩 증가한다 */
    private int versionNo = 1;

    /** 과정명 */
    private String title;

    /** 교육 목표 */
    private String objective;

    /** 설명 */
    private String description;

    /** 차수를 개설할 때 쓰는 기본 최소 진도율(0~100) */
    private BigDecimal defaultMinProgressRate = new BigDecimal("80.00");

    /** ACTIVE, DEPRECATED */
    private CourseStatus status = CourseStatus.ACTIVE;

    /** 등록 일시 */
    private Instant publishedAt = Instant.now();

    /** 등록자 */
    private UUID createdBy;

    /** 생성 일시 */
    private Instant createdAt = Instant.now();

    /** 수정 일시 */
    private Instant updatedAt = Instant.now();

    /** 이 과정으로 개설한 차수의 건수. 테이블의 컬럼이 아니며 조회할 때 차수(class)를 세어 채운다. 저장에는 쓰지 않는다 */
    private long classCount;

    // 상태를 묻는 메서드이다.

    public boolean isDeprecated() {
        return getStatus() == CourseStatus.DEPRECATED;
    }
}
