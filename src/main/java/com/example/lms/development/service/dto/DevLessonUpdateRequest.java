package com.example.lms.development.service.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 개발 차시 수정 요청. 전체 교체한다. */
@Data
@NoArgsConstructor
@Schema(description = "개발 차시 수정 요청. 전체 교체한다")
public class DevLessonUpdateRequest {

    @NotBlank
    @Size(max = 200)
    @Schema(description = "차시명(1~200자). 공백만으로 이루어질 수 없으며 앞뒤 공백은 제거하고 저장한다", example = "스프링 부트 시작하기")
    private String title;

    @NotNull
    @Min(1)
    @Schema(description = "정렬 순서(1 이상). 같은 프로젝트의 다른 차시와 중복될 수 없다", example = "1")
    private Integer sortOrder;

    @NotNull
    @Min(1)
    @Schema(description = "재생 시간(초, 1 이상)", example = "600")
    private Integer durationSec;

    @Size(max = 500)
    @Schema(description = "콘텐츠 경로(0~500자)", nullable = true)
    private String contentUrl;
}
