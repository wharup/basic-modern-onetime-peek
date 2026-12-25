package com.example.lms.learning.service.dto;

import java.time.Instant;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 과제 응답. 내 제출(mySubmission)은 과제 목록에만 있고 수정의 응답에서는 null이다. */
@Data
@NoArgsConstructor
@Schema(description = "과제")
public class AssignmentResponse {

    @Schema(description = "과제 ID")
    private UUID id;

    @Schema(description = "차수 ID")
    private UUID classId;

    @Schema(description = "제목", example = "1주차 과제")
    private String title;

    @Schema(description = "설명")
    private String description;

    @Schema(description = "마감 일시. 응답의 일시는 모두 UTC(`Z`)이다", example = "2026-03-31T14:59:59Z")
    private Instant dueAt;

    @Schema(description = "만점(1~1000)", example = "100")
    private int maxScore;

    @Schema(description = "수료 조건 포함 여부. true이면 수료하려면 제출해야 한다")
    private boolean required;

    @Schema(description = "제출 건수. 담당자와 과정 총괄 관리자에게는 모든 수강생의 제출 건수를, 학습자에게는 본인의 제출 건수(0 또는 1)를 응답한다")
    private long submissionCount;

    @Schema(description = "현재 사용자의 제출. 수강 중이거나 수료한 가장 최근 수강 건의 제출물이며, 제출하지 않았거나 그런 수강 건이 없으면 null이다. 과제 목록에만 포함된다", nullable = true)
    private MySubmissionResponse mySubmission;
}
