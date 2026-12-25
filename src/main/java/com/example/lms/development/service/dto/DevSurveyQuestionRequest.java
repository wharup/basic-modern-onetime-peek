package com.example.lms.development.service.dto;

import java.util.List;

import com.example.lms.course.repository.dto.SurveyQuestionType;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 개발 설문 등록, 수정 요청의 문항. 유형에 따라 필요한 choices와 순서의 중복은 Service의 본문에서 검사한다. */
@Data
@NoArgsConstructor
@Schema(description = "개발 설문의 문항")
public class DevSurveyQuestionRequest {

    @NotNull
    @Schema(description = "문항 유형. `RATING`(평점), `CHOICE`(선택형), `TEXT`(서술형)")
    private SurveyQuestionType type;

    @NotBlank
    @Size(max = 500)
    @Schema(description = "문항(1~500자). 공백만으로 이루어질 수 없다")
    private String question;

    @Schema(description = "선택지(2~10개, 각 1~500자). `CHOICE`이면 필수이고 다른 유형이면 저장하지 않는다", nullable = true)
    private List<String> choices;

    @NotNull
    @Min(1)
    @Schema(description = "정렬 순서(1 이상). 같은 설문의 다른 문항과 중복될 수 없다", example = "1")
    private Integer sortOrder;
}
