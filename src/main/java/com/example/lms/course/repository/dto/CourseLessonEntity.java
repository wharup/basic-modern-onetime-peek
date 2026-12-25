package com.example.lms.course.repository.dto;

import java.util.UUID;

import com.example.lms.common.util.UuidV7;

import lombok.Getter;
import lombok.Setter;

/** 과정 차시 (course_lesson). 과정을 등록할 때 저장하고 이후 변경하지 않는다 */
@Getter
@Setter
public class CourseLessonEntity {

    /** 식별자 */
    private UUID id = UuidV7.next();

    /** 과정 */
    private UUID courseId;

    /** 차시명 */
    private String title;

    /** 정렬 순서 */
    private int sortOrder;

    /** 재생 시간(초) */
    private int durationSec;

    /** 콘텐츠 경로 */
    private String contentUrl;
}
