package com.example.lms.development.service.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 개발 프로젝트 기본 정보 수정 요청. 전체 교체한다. 과정 코드와 개정 대상은 변경할 수 없다. */
@Data
@NoArgsConstructor
@Schema(description = "개발 프로젝트 기본 정보 수정 요청. 전체 교체한다. 과정 코드와 개정 대상은 변경할 수 없다")
public class CourseDevProjectUpdateRequest {

    @NotBlank
    @Size(max = 200)
    @Schema(description = "프로젝트명(1~200자). 공백만으로 이루어질 수 없으며 앞뒤 공백은 제거하고 저장한다", example = "스프링 기초 과정 개발")
    private String title;

    @NotNull
    @Valid
    @Schema(description = "개발과정")
    private DevCourseUpdateRequest course;
}
