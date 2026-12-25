package com.example.lms.learning.service.dto;

import com.example.lms.learning.repository.dto.SubmissionStatus;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 과제 채점, 반려 요청. status를 생략하면 채점 완료(GRADED)이다. */
@Data
@NoArgsConstructor
@Schema(description = "과제 채점, 반려 요청")
public class SubmissionGradeRequest {

    @NotNull
    @Min(0)
    @Schema(description = "점수(0~과제의 만점). 반려에도 필요하다", example = "90")
    private Integer score;

    @Size(max = 2000)
    @Schema(description = "피드백(0~2,000자). 생략하면 피드백 없이 저장한다", nullable = true)
    private String feedback;

    @Schema(description = "채점 결과의 상태. `GRADED`(채점 완료), `REJECTED`(반려)만 지정할 수 있다. 기본값은 `GRADED`이다", defaultValue = "GRADED", allowableValues = {
            "GRADED", "REJECTED" })
    private SubmissionStatus status;
}
