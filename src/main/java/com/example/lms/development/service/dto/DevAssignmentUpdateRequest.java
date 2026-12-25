package com.example.lms.development.service.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 개발 과제 수정 요청. 전체 교체한다. maxScore를 생략하면 100, required를 생략하면 true이다. */
@Data
@NoArgsConstructor
@Schema(description = "개발 과제 수정 요청. 전체 교체한다")
public class DevAssignmentUpdateRequest {

    @NotBlank
    @Size(max = 200)
    @Schema(description = "제목(1~200자). 공백만으로 이루어질 수 없으며 앞뒤 공백은 제거하고 저장한다")
    private String title;

    @NotBlank
    @Size(max = 10000)
    @Schema(description = "설명(1~10,000자). 공백만으로 이루어질 수 없다")
    private String description;

    @Min(1)
    @Max(1000)
    @Schema(description = "만점(1~1000). 기본값은 100이다", defaultValue = "100")
    private int maxScore = 100;

    @Schema(description = "수료 조건 포함 여부. true이면 수료하려면 제출해야 한다. 기본값은 true이다", defaultValue = "true")
    private boolean required = true;

    @NotNull
    @Min(1)
    @Schema(description = "정렬 순서(1 이상)", example = "1")
    private Integer sortOrder;
}
