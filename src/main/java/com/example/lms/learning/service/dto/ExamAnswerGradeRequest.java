package com.example.lms.learning.service.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 서술형 채점 요청. 점수가 배점을 초과하는지는 저장된 문항이 필요하므로 Service의 본문에서 검사한다. */
@Data
@NoArgsConstructor
@Schema(description = "서술형 채점 요청")
public class ExamAnswerGradeRequest {

    @NotNull
    @Min(0)
    @Schema(description = "부여할 점수(0~문항의 배점)", example = "40")
    private Integer score;

    @Size(max = 2000)
    @Schema(description = "피드백(0~2,000자)", nullable = true)
    private String feedback;
}
