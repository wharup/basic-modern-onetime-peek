package com.example.lms.development.service.dto;

import com.example.lms.course.repository.dto.CourseType;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 개발 프로젝트 생성 요청의 개발과정. */
@Data
@NoArgsConstructor
@Schema(description = "개발과정 생성 요청")
public class DevCourseCreateRequest {

    @NotNull
    @Pattern(regexp = "^[A-Z0-9_]{2,50}$")
    @Schema(description = "과정 코드(2~50자). 영문 대문자, 숫자, 밑줄로 이루어진다. 신규 개발이면 다른 과정이나 개발과정과 중복될 수 없고, 개정이면 개정할 과정의 코드와 같아야 한다. 생성한 뒤에는 변경할 수 없다", example = "SPRING_BASIC")
    private String code;

    @NotBlank
    @Size(max = 200)
    @Schema(description = "과정명(1~200자). 공백만으로 이루어질 수 없으며 앞뒤 공백은 제거하고 저장한다", example = "스프링 기초")
    private String title;

    @Size(max = 5000)
    @Schema(description = "교육 목표(0~5,000자)", nullable = true)
    private String objective;

    @Size(max = 10000)
    @Schema(description = "설명(0~10,000자)", nullable = true)
    private String description;

    @NotNull
    @Schema(description = "과정 종류. `GENERAL`(일반 과정), `MANDATORY`(법정 의무 교육), `CERTIFICATION`(자격 과정). 기본값은 `GENERAL`이다. 개정이면 이 값을 쓰지 않고 개정할 과정의 종류를 따른다. 생성한 뒤에는 변경할 수 없다")
    private CourseType courseType = CourseType.GENERAL;
}
