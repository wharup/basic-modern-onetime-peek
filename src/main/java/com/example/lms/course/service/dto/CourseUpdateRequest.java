package com.example.lms.course.service.dto;

import java.math.BigDecimal;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 과정 메타 정보 수정 요청. 네 필드를 전체 교체한다. 과정 코드, 버전, 과정 종류, 표준 구성은 변경할 수 없다. */
@Data
@NoArgsConstructor
@Schema(description = "과정 메타 정보 수정 요청. 네 필드를 전체 교체한다. 과정 코드, 버전, 과정 종류, 표준 구성은 변경할 수 없다")
public class CourseUpdateRequest {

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
    @Min(0)
    @Max(100)
    @Schema(description = "기본 최소 진도율(0~100). 이후에 개설하는 차수의 기본값으로 쓴다", example = "80")
    private BigDecimal defaultMinProgressRate;
}
