package com.example.lms.course.repository.dto;

import java.util.UUID;

import com.example.lms.common.util.UuidV7;

import lombok.Getter;
import lombok.Setter;

/** 과정 시험 (course_exam). 과정을 등록할 때 저장하고 이후 변경하지 않는다 */
@Getter
@Setter
public class CourseExamEntity {

    /** 식별자 */
    private UUID id = UuidV7.next();

    /** 과정 */
    private UUID courseId;

    /** 제목 */
    private String title;

    /** 제한 시간(분) */
    private int timeLimitMin;

    /** 합격 점수(0~100) */
    private int passScore;

    /** 최대 응시 횟수 */
    private int maxAttempts = 1;

    /** 수료 조건 포함 여부 */
    private boolean required = true;

    /** 정렬 순서 */
    private int sortOrder = 1;
}
