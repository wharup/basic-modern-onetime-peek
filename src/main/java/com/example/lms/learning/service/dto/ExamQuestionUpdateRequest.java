package com.example.lms.learning.service.dto;

import java.util.List;

import com.example.lms.course.repository.dto.QuestionType;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 시험 문항 수정 요청. 필드를 전체 교체한다. 유형에 따라 필요한 choices와 answer는 Service의 본문에서 검사한다. */
@Data
@NoArgsConstructor
@Schema(description = "시험 문항 수정 요청. 필드를 전체 교체한다")
public class ExamQuestionUpdateRequest {

    @NotNull
    @Schema(description = "문항 유형. `MULTIPLE`(객관식), `SHORT`(단답형), `ESSAY`(서술형)")
    private QuestionType type;

    @NotBlank
    @Size(max = 2000)
    @Schema(description = "문항(1~2,000자). 공백만으로 이루어질 수 없다")
    private String question;

    @Schema(description = "선택지(2~10개, 각 1~500자). `MULTIPLE`이면 필수이고 다른 유형이면 저장하지 않는다", nullable = true)
    private List<String> choices;

    @Size(max = 500)
    @Schema(description = "정답. `MULTIPLE`은 1부터 시작하는 선택지 번호, `SHORT`는 1~500자이며 두 유형에서는 필수이다. `ESSAY`이면 저장하지 않는다. `SHORT`의 앞뒤 공백은 제거하고 저장한다", nullable = true)
    private String answer;

    @NotNull
    @Min(1)
    @Max(100)
    @Schema(description = "배점(1~100)", example = "10")
    private Integer points;

    @NotNull
    @Min(1)
    @Schema(description = "정렬 순서(1 이상). 같은 시험의 다른 문항과 중복될 수 없다", example = "1")
    private Integer sortOrder;
}
