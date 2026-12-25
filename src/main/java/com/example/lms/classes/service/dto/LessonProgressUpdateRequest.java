package com.example.lms.classes.service.dto;

import java.math.BigDecimal;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 학습 진도 저장 요청. playbackRate를 생략하면 1.0이다. */
@Data
@NoArgsConstructor
@Schema(description = "학습 진도 저장 요청")
public class LessonProgressUpdateRequest {

    @NotNull
    @Min(0)
    @Schema(description = "현재 재생 위치(초, 0 이상). 차시의 재생 시간을 초과할 수 없다", example = "120")
    private Integer positionSec;

    @NotNull
    @DecimalMin("0.5")
    @Schema(description = "재생 배속(0.5 이상). 2.0을 초과하면 2.0으로 처리한다. 기본값은 1.0이다", defaultValue = "1.0", example = "1.0")
    private BigDecimal playbackRate = new BigDecimal("1.0");
}
