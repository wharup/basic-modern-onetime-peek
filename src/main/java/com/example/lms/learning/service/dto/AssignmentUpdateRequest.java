package com.example.lms.learning.service.dto;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 과제 수정 요청. 필드를 전체 교체한다. required를 생략하면 true이다. */
@Data
@NoArgsConstructor
@Schema(description = "과제 수정 요청. 필드를 전체 교체한다")
public class AssignmentUpdateRequest {

    @NotBlank
    @Size(max = 200)
    @Schema(description = "제목(1~200자). 공백만으로 이루어질 수 없으며 앞뒤 공백은 제거하고 저장한다", example = "1주차 과제")
    private String title;

    @NotBlank
    @Size(max = 10000)
    @Schema(description = "설명(1~10,000자)", example = "스프링의 의존성 주입을 설명한다.")
    private String description;

    @NotNull
    @Schema(description = "마감 일시. 제출물이 있는 과제는 연장만 할 수 있다. UTC와의 차이(오프셋)를 포함한 ISO 8601 형식이어야 하며 `+09:00`, `Z` 등 어떤 오프셋이든 같은 시점으로 저장한다", example = "2026-03-31T23:59:59+09:00")
    private Instant dueAt;

    @NotNull
    @Min(1)
    @Max(1000)
    @Schema(description = "만점(1~1000). 제출물이 있는 과제는 변경할 수 없다", example = "100")
    private Integer maxScore;

    @Schema(description = "수료 조건 포함 여부. true이면 수료하려면 제출해야 한다. 기본값은 true이다", defaultValue = "true")
    private boolean required = true;
}
