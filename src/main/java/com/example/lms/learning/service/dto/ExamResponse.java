package com.example.lms.learning.service.dto;

import java.time.Instant;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 시험 응답. myAttempt는 목록에서 현재 사용자가 그 차수의 수강생(수강 중, 수료)일 때만 있다. */
@Data
@NoArgsConstructor
@Schema(description = "시험")
public class ExamResponse {

    @Schema(description = "시험 ID")
    private UUID id;

    @Schema(description = "차수 ID")
    private UUID classId;

    @Schema(description = "제목", example = "중간 평가")
    private String title;

    @Schema(description = "제한 시간(분)", example = "60")
    private int timeLimitMin;

    @Schema(description = "합격 점수(0~100). 총 배점에 대한 백분율이다", example = "60")
    private int passScore;

    @Schema(description = "최대 응시 횟수", example = "3")
    private int maxAttempts;

    @Schema(description = "수료 조건 포함 여부. true이면 수료하려면 합격해야 한다")
    private boolean required;

    @Schema(description = "응시 시작 일시. 응답의 일시는 모두 UTC(`Z`)이다", example = "2026-04-01T00:00:00Z")
    private Instant openAt;

    @Schema(description = "응시 종료 일시", example = "2026-04-07T09:00:00Z")
    private Instant closeAt;

    @Schema(description = "제출된 서술형 답안 가운데 채점하지 않은 답안의 수. 담당자와 과정 총괄 관리자가 아니면 0이다", example = "0")
    private int ungradedAnswerCount;

    @Schema(description = "현재 사용자의 응시 현황. 그 차수의 수강생(수강 중, 수료)이 아니면 null이다. 시험 목록에서만 응답한다", nullable = true)
    private ExamMyAttemptResponse myAttempt;
}
