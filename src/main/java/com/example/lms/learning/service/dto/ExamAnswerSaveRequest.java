package com.example.lms.learning.service.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 답안 임시 저장 요청. 유형별 형식은 저장된 문항이 필요하므로 Service의 본문에서 검사한다. */
@Data
@NoArgsConstructor
@Schema(description = "답안 임시 저장 요청")
public class ExamAnswerSaveRequest {

    @NotBlank
    @Size(max = 5000)
    @Schema(description = "답안. `MULTIPLE`은 1부터 시작하는 선택지 번호, `SHORT`는 1~500자, `ESSAY`는 1~5,000자이다. `SHORT`와 `ESSAY`의 앞뒤 공백은 제거하고 저장한다", example = "2")
    private String answerText;
}
