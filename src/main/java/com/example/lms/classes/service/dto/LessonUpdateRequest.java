package com.example.lms.classes.service.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 차시 수정 요청. 필드를 전체 교체한다. */
@Data
@NoArgsConstructor
@Schema(description = "차시 수정 요청. 필드를 전체 교체한다")
public class LessonUpdateRequest {

    @NotBlank
    @Size(max = 200)
    @Schema(description = "차시명(1~200자). 공백만으로 이루어질 수 없으며 앞뒤 공백은 제거하고 저장한다", example = "스프링 소개")
    private String title;

    @NotNull
    @Min(1)
    @Schema(description = "정렬 순서(1 이상). 차수 안에서 중복될 수 없다", example = "1")
    private Integer sortOrder;

    @NotNull
    @Min(1)
    @Schema(description = "재생 시간(초, 1 이상). 진도 기록이 있는 차시는 변경할 수 없다", example = "600")
    private Integer durationSec;

    @Size(max = 500)
    @Schema(description = "콘텐츠 경로(0~500자)", nullable = true)
    private String contentUrl;
}
