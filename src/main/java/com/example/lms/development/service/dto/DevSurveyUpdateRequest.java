package com.example.lms.development.service.dto;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 개발 설문 수정 요청. 문항을 포함해 전체 교체한다. required를 생략하면 false이다. */
@Data
@NoArgsConstructor
@Schema(description = "개발 설문 수정 요청. 문항을 포함해 전체 교체한다")
public class DevSurveyUpdateRequest {

    @NotBlank
    @Size(max = 200)
    @Schema(description = "제목(1~200자). 공백만으로 이루어질 수 없으며 앞뒤 공백은 제거하고 저장한다")
    private String title;

    @Schema(description = "수료 조건 포함 여부. true이면 수료하려면 응답해야 한다. 기본값은 false이다", defaultValue = "false")
    private boolean required;

    @NotNull
    @Min(1)
    @Schema(description = "정렬 순서(1 이상)", example = "1")
    private Integer sortOrder;

    @NotEmpty
    @Size(max = 50)
    @Schema(description = "문항(1~50개)")
    private List<@Valid DevSurveyQuestionRequest> questions;
}
