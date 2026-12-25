package com.example.lms.development.service.dto;

import java.math.BigDecimal;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 과정 등록 요청의 본문. defaultMinProgressRate가 null이면 80, deprecatePrevious를 생략하면 false이다. */
@Data
@NoArgsConstructor
@Schema(description = "과정 등록 요청")
public class CourseDevProjectPublishRequest {

    @Min(0)
    @Max(100)
    @Schema(description = "차수를 개설할 때 쓰는 기본 최소 진도율(0~100). null이면 80이다", nullable = true, defaultValue = "80")
    private BigDecimal defaultMinProgressRate;

    @Schema(description = "이전 버전의 사용 중단 여부. true이면 과정 코드가 같은 `ACTIVE` 상태의 이전 버전을 모두 `DEPRECATED`로 변경한다. 기본값은 false이다", defaultValue = "false")
    private boolean deprecatePrevious;
}
