package com.example.lms.development.repository.dto;

import java.time.Instant;
import java.util.UUID;

import com.example.lms.course.repository.dto.CourseType;

import lombok.Getter;
import lombok.Setter;

/** 개발과정 (dev_course). 프로젝트와 함께 생성하며 프로젝트마다 하나이다 */
@Getter
@Setter
public class DevCourseEntity {

    /** 식별자 */
    private UUID id;

    /** 프로젝트 */
    private UUID projectId;

    /** 과정 코드. 생성한 뒤 변경하지 않는다 */
    private String code;

    /** 과정명 */
    private String title;

    /** 교육 목표 */
    private String objective;

    /** 설명 */
    private String description;

    /** GENERAL, MANDATORY, CERTIFICATION. 생성한 뒤 변경하지 않는다 */
    private CourseType courseType;

    /** 생성 일시 */
    private Instant createdAt;

    /** 수정 일시 */
    private Instant updatedAt;
}
