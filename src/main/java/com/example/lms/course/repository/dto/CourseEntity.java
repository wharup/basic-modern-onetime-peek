package com.example.lms.course.repository.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import lombok.Getter;
import lombok.Setter;

/** 과정 (course) */
@Getter
@Setter
public class CourseEntity {

    /** 식별자 */
    private UUID id;

    /** 이 과정을 등록한 개발 프로젝트 */
    private UUID sourceProjectId;

    /** 과정 코드. 버전이 달라도 동일하다 */
    private String code;

    /** 버전 번호. 개정할 때마다 1씩 증가한다 */
    private int versionNo;

    /** 과정명 */
    private String title;

    /** 교육 목표 */
    private String objective;

    /** 설명 */
    private String description;

    /** GENERAL, MANDATORY, CERTIFICATION. 등록한 뒤 변경하지 않는다 */
    private CourseType courseType;

    /** 차수를 개설할 때 쓰는 기본 최소 진도율(0~100) */
    private BigDecimal defaultMinProgressRate;

    /** ACTIVE, DEPRECATED */
    private CourseStatus status;

    /** 등록 일시 */
    private Instant publishedAt;

    /** 등록자 */
    private UUID createdBy;

    /** 생성 일시 */
    private Instant createdAt;

    /** 수정 일시 */
    private Instant updatedAt;

    /** 이 과정으로 개설한 차수의 건수. 테이블의 컬럼이 아니며 조회할 때 차수(class)를 세어 채운다. 저장에는 쓰지 않는다 */
    private long classCount;

    // 상태를 묻는 메서드이다.

    public boolean isDeprecated() {
        return getStatus() == CourseStatus.DEPRECATED;
    }
}
