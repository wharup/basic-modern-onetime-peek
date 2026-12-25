package com.example.lms.learning.service.dto;

import java.time.Instant;

import com.example.lms.common.validation.Ordered;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 시험 수정 요청. 필드를 전체 교체하며 required를 생략하면 true이다. */
@Data
@NoArgsConstructor
@Ordered(first = "openAt", second = "closeAt", strict = true)
@Schema(description = "시험 수정 요청. 필드를 전체 교체한다")
public class ExamUpdateRequest {

    @NotBlank
    @Size(max = 200)
    @Schema(description = "제목(1~200자). 공백만으로 이루어질 수 없으며 앞뒤 공백은 제거하고 저장한다", example = "중간 평가")
    private String title;

    @NotNull
    @Min(1)
    @Max(300)
    @Schema(description = "제한 시간(분, 1~300)", example = "60")
    private Integer timeLimitMin;

    @NotNull
    @Min(0)
    @Max(100)
    @Schema(description = "합격 점수(0~100). 총 배점에 대한 백분율이다", example = "60")
    private Integer passScore;

    @NotNull
    @Min(1)
    @Max(10)
    @Schema(description = "최대 응시 횟수(1~10)", example = "3")
    private Integer maxAttempts;

    @Schema(description = "수료 조건 포함 여부. true이면 수료하려면 합격해야 한다. 기본값은 true이다", defaultValue = "true")
    private boolean required = true;

    @NotNull
    @Schema(description = "응시 시작 일시. UTC와의 차이(오프셋)를 포함한 ISO 8601 형식이어야 하며 `+09:00`, `Z` 등 어떤 오프셋이든 같은 시점으로 저장한다", example = "2026-04-01T09:00:00+09:00")
    private Instant openAt;

    @NotNull
    @Schema(description = "응시 종료 일시. `openAt` 이후여야 하며 이 일시부터 응시할 수 없다. 형식은 `openAt`과 같다", example = "2026-04-07T18:00:00+09:00")
    private Instant closeAt;
}
