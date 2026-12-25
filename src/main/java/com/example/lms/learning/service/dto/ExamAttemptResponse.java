package com.example.lms.learning.service.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.example.lms.learning.repository.dto.AttemptStatus;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 시험 응시 응답. questions는 응시 시작과 응시 정보에서만, savedAnswers는 응시 정보에서만 담고 그 밖에는 null이다. */
@Data
@NoArgsConstructor
@Schema(description = "시험 응시")
public class ExamAttemptResponse {

    @Schema(description = "응시 ID")
    private UUID id;

    @Schema(description = "시험 ID")
    private UUID examId;

    @Schema(description = "수강 건 ID")
    private UUID enrollmentId;

    @Schema(description = "응시자의 ID")
    private UUID userId;

    @Schema(description = "응시자의 이름", example = "홍길동")
    private String userName;

    @Schema(description = "응시 회차. 1부터 시작한다", example = "1")
    private int attemptNo;

    @Schema(description = "응시 상태. `IN_PROGRESS`(진행 중), `SUBMITTED`(제출됨, 채점 대기), `GRADED`(채점 완료)")
    private AttemptStatus status;

    @Schema(description = "점수(0~100). 확정 전에는 null이다", nullable = true, example = "85")
    private Integer score;

    @Schema(description = "합격 여부. 확정 전에는 null이다", nullable = true)
    private Boolean passed;

    @Schema(description = "시작 일시. 응답의 일시는 모두 UTC(`Z`)이다", example = "2026-04-01T00:00:00Z")
    private Instant startedAt;

    @Schema(description = "종료 일시. 시작 일시에 제한 시간을 더한 시각과 응시 종료 일시 가운데 빠른 쪽이다", example = "2026-04-01T01:00:00Z")
    private Instant expiresAt;

    @Schema(description = "제출 일시. 제출 전에는 null이다", nullable = true, example = "2026-04-01T00:50:00Z")
    private Instant submittedAt;

    @Schema(description = "정답을 제외한 문항. 정렬 순서대로이다. 응시 현황에서는 null이다", nullable = true)
    private List<ExamAttemptQuestionResponse> questions;

    @Schema(description = "저장한 답안. 답하지 않은 문항은 포함하지 않는다. 응시 정보에서만 응답하고 그 밖에는 null이다", nullable = true)
    private List<ExamSavedAnswerResponse> savedAnswers;
}
