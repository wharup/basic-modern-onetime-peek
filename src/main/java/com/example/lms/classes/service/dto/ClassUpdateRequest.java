package com.example.lms.classes.service.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

import com.example.lms.common.validation.Ordered;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 차수 수정 요청. 필드를 전체 교체한다. 과정과 과정 버전은 변경할 수 없고, 담당자는 담당자 지정 API가 변경한다. */
@Data
@NoArgsConstructor
@Ordered(first = "applyStartAt", second = "applyEndAt", strict = true)
@Ordered(first = "startDate", second = "endDate")
@Schema(description = "차수 수정 요청. 필드를 전체 교체한다. 모집 중인 차수는 `title`, `description`, `applyEndAt`, `capacity`, `endDate`만 변경할 수 있다")
public class ClassUpdateRequest {

    @NotBlank
    @Size(max = 100)
    @Schema(description = "차수명(1~100자). 공백만으로 이루어질 수 없으며 앞뒤 공백은 제거하고 저장한다", example = "1기")
    private String cohortName;

    @NotBlank
    @Size(max = 200)
    @Schema(description = "과정명(1~200자). 공백만으로 이루어질 수 없으며 앞뒤 공백은 제거하고 저장한다", example = "스프링 기초")
    private String title;

    @Size(max = 10000)
    @Schema(description = "설명(0~10,000자)", nullable = true)
    private String description;

    @NotNull
    @Schema(description = "신청 시작 일시. UTC와의 차이(오프셋)를 포함한 ISO 8601 형식이어야 하며 `+09:00`, `Z` 등 어떤 오프셋이든 같은 시점으로 저장한다", example = "2026-03-01T09:00:00+09:00")
    private Instant applyStartAt;

    @NotNull
    @Schema(description = "신청 종료 일시. `applyStartAt` 이후이고 `endDate`의 마지막 시각(요청의 시간대) 이전이어야 한다. 모집 중인 차수는 연장만 할 수 있다. 형식은 `applyStartAt`과 같다", example = "2026-03-10T18:00:00+09:00")
    private Instant applyEndAt;

    @NotNull
    @Min(1)
    @Schema(description = "정원(1 이상). 점유 인원보다 적을 수 없다", example = "30")
    private Integer capacity;

    @NotNull
    @Min(0)
    @Max(100)
    @Schema(description = "수료 최소 진도율(0~100)", example = "80")
    private BigDecimal minProgressRate;

    @NotNull
    @Schema(description = "학습 시작일", example = "2026-03-16")
    private LocalDate startDate;

    @NotNull
    @Schema(description = "학습 종료일. 당일을 포함하며 `startDate` 이전일 수 없다. 모집 중인 차수는 연장만 할 수 있다", example = "2026-04-30")
    private LocalDate endDate;
}
