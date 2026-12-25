package com.example.lms.survey.service.dto;

import java.time.Instant;
import java.util.List;

import com.example.lms.common.validation.Ordered;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 설문 수정 요청. 문항을 포함해 전체 교체한다. required를 생략하면 false이다. */
@Data
@NoArgsConstructor
@Ordered(first = "openAt", second = "closeAt", strict = true)
@Schema(description = "설문 수정 요청. 문항을 포함해 전체 교체한다")
public class SurveyUpdateRequest {

    @NotBlank
    @Size(max = 200)
    @Schema(description = "제목(1~200자). 공백만으로 이루어질 수 없으며 앞뒤 공백은 제거하고 저장한다", example = "3기 과정 만족도 조사")
    private String title;

    @Schema(description = "수료 조건 포함 여부. true이면 수료하려면 응답해야 한다. 기본값은 false이다", defaultValue = "false")
    private boolean required;

    @NotNull
    @Schema(description = "응답 시작 일시. 이 일시부터 응답할 수 있다. UTC와의 차이(오프셋)를 포함한 ISO 8601 형식이어야 하며 `+09:00`, `Z` 등 어떤 오프셋이든 같은 시점으로 저장한다", example = "2026-03-10T09:00:00+09:00")
    private Instant openAt;

    @NotNull
    @Schema(description = "응답 종료 일시. 이 일시부터 응답할 수 없다. `openAt` 이후여야 한다. 형식은 `openAt`과 같다", example = "2026-03-31T18:00:00+09:00")
    private Instant closeAt;

    @NotEmpty
    @Size(max = 50)
    @Schema(description = "문항(1~50개). 응답이 있는 설문이면 저장된 문항과 같아야 한다")
    private List<@Valid SurveyQuestionRequest> questions;
}
