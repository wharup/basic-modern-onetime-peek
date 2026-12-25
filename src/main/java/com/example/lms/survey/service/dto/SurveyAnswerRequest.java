package com.example.lms.survey.service.dto;

import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 설문 응답 제출 요청의 답변. 값이 문항의 유형에 맞는지는 Service의 본문에서 검사한다. */
@Data
@NoArgsConstructor
@Schema(description = "문항의 답변")
public class SurveyAnswerRequest {

    @NotNull
    @Schema(description = "답할 문항의 ID. 이 설문의 문항이어야 한다")
    private UUID surveyQuestionId;

    @Schema(description = "평점(1~5). `RATING`이면 필수이고 다른 유형이면 저장하지 않는다", nullable = true, example = "5")
    private Integer ratingValue;

    @Schema(description = "선택한 값이나 서술 답변. `CHOICE`이면 선택지 가운데 하나, `TEXT`이면 1~2,000자가 필수이고 `RATING`이면 저장하지 않는다", nullable = true)
    private String textValue;
}
