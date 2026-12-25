package com.example.lms.development.service.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 개발 시험 수정 요청. 전체 교체한다. 문항은 변경하지 않는다. required를 생략하면 true이다. */
@Data
@NoArgsConstructor
@Schema(description = "개발 시험 수정 요청. 전체 교체한다. 문항은 변경하지 않는다")
public class DevExamUpdateRequest {

    @NotBlank
    @Size(max = 200)
    @Schema(description = "제목(1~200자). 공백만으로 이루어질 수 없으며 앞뒤 공백은 제거하고 저장한다")
    private String title;

    @NotNull
    @Min(1)
    @Max(300)
    @Schema(description = "제한 시간(분, 1~300)", example = "60")
    private Integer timeLimitMin;

    @NotNull
    @Min(0)
    @Max(100)
    @Schema(description = "합격 점수(0~100)", example = "60")
    private Integer passScore;

    @NotNull
    @Min(1)
    @Max(10)
    @Schema(description = "최대 응시 횟수(1~10)", example = "3")
    private Integer maxAttempts;

    @Schema(description = "수료 조건 포함 여부. true이면 수료하려면 합격해야 한다. 기본값은 true이다", defaultValue = "true")
    private boolean required = true;

    @NotNull
    @Min(1)
    @Schema(description = "정렬 순서(1 이상)", example = "1")
    private Integer sortOrder;
}
