package com.example.lms.classes.service.dto;

import java.math.BigDecimal;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 학습 진도 저장의 응답. */
@Data
@NoArgsConstructor
@Schema(description = "학습 진도 저장 결과")
public class LessonProgressUpdateResponse {

    @Schema(description = "저장된 마지막 재생 위치(초)", example = "120")
    private int lastPositionSec;

    @Schema(description = "실제 시청 시간(초)", example = "120")
    private int watchedSec;

    @Schema(description = "차시의 완료 여부")
    private boolean completed;

    @Schema(description = "수강 진도율(0.00~100.00)", example = "50.00")
    private BigDecimal progressRate;
}
