package com.example.lms.development.service.dto;

import java.util.UUID;

import com.example.lms.course.repository.dto.CourseType;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 개발과정 응답. */
@Data
@NoArgsConstructor
@Schema(description = "개발과정")
public class DevCourseResponse {

    @Schema(description = "개발과정 ID")
    private UUID id;

    @Schema(description = "과정 코드", example = "SPRING_BASIC")
    private String code;

    @Schema(description = "과정명", example = "스프링 기초")
    private String title;

    @Schema(description = "교육 목표", nullable = true)
    private String objective;

    @Schema(description = "설명", nullable = true)
    private String description;

    @Schema(description = "과정 종류. `GENERAL`(일반 과정), `MANDATORY`(법정 의무 교육), `CERTIFICATION`(자격 과정)")
    private CourseType courseType;
}
