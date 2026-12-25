package com.example.lms.survey.service.dto;

import java.util.List;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 설문 응답 제출 요청. */
@Data
@NoArgsConstructor
@Schema(description = "설문 응답 제출 요청")
public class SurveyResponseCreateRequest {

    @NotNull
    @Schema(description = "본인의 수강 건 ID. 이 설문의 차수를 수강 중(`ENROLLED`)이어야 한다")
    private UUID enrollmentId;

    @NotEmpty
    @Schema(description = "답변. 설문의 모든 문항에 하나씩 답해야 한다")
    private List<@Valid SurveyAnswerRequest> answers;
}
