package com.example.lms.development.service.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 개발 프로젝트 수정 요청의 개발과정. 과정 코드와 과정 종류는 변경할 수 없다. */
@Data
@NoArgsConstructor
@Schema(description = "개발과정 수정 요청. 과정 코드와 과정 종류는 변경할 수 없다")
public class DevCourseUpdateRequest {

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
}
