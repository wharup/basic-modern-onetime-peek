package com.example.lms.development.service.dto;

import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 개발 프로젝트 생성 요청. targetCourseId가 null이면 신규 개발이고, 값이 있으면 그 과정의 개정이다. */
@Data
@NoArgsConstructor
@Schema(description = "개발 프로젝트 생성 요청")
public class CourseDevProjectCreateRequest {

    @NotBlank
    @Size(max = 200)
    @Schema(description = "프로젝트명(1~200자). 공백만으로 이루어질 수 없으며 앞뒤 공백은 제거하고 저장한다", example = "스프링 기초 과정 개발")
    private String title;

    @NotNull
    @Valid
    @Schema(description = "개발과정. 프로젝트와 함께 생성한다")
    private DevCourseCreateRequest course;

    @Schema(description = "개정할 과정의 ID. null이면 신규 개발이다. 사용 중(`ACTIVE`)인 과정이어야 하며 생성한 뒤에는 변경할 수 없다", nullable = true)
    private UUID targetCourseId;
}
