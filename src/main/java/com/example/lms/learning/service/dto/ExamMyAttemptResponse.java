package com.example.lms.learning.service.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 시험 목록에 함께 담는 현재 사용자의 응시 현황. */
@Data
@NoArgsConstructor
@Schema(description = "현재 사용자의 응시 현황")
public class ExamMyAttemptResponse {

    @Schema(description = "응시 횟수. 진행 중인 응시를 포함한다", example = "1")
    private int attemptCount;

    @Schema(description = "확정된 응시 가운데 가장 높은 점수(0~100). 확정된 응시가 없으면 null이다", nullable = true, example = "85")
    private Integer bestScore;

    @Schema(description = "합격 여부. 한 번이라도 합격했으면 true이고 확정된 응시가 없으면 null이다", nullable = true)
    private Boolean passed;

    @Schema(description = "지금 응시를 시작할 수 있는지 여부. 수강 중이고, 응시 기간 안이고, 응시 횟수가 남아 있고, 진행 중인 응시가 없으면 true이다")
    private boolean canAttempt;
}
