package com.example.lms.course.repository.dto;

import java.util.UUID;

import com.example.lms.common.util.UuidV7;

import lombok.Getter;
import lombok.Setter;

/** 과정 과제 (course_assignment). 과정을 등록할 때 저장하고 이후 변경하지 않는다 */
@Getter
@Setter
public class CourseAssignmentEntity {

    /** 식별자 */
    private UUID id = UuidV7.next();

    /** 과정 */
    private UUID courseId;

    /** 제목 */
    private String title;

    /** 설명 */
    private String description;

    /** 만점(1~1000) */
    private int maxScore = 100;

    /** 수료 조건 포함 여부 */
    private boolean required = true;

    /** 정렬 순서 */
    private int sortOrder = 1;
}
