package com.example.lms.learning.service.dto;

import java.time.Instant;

import com.example.lms.learning.repository.dto.SubmissionStatus;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 과제 제출 이력 응답. 재제출하기 전의 제출물과 채점 결과이다. */
@Data
@NoArgsConstructor
@Schema(description = "과제 제출 이력")
public class SubmissionHistoryResponse {

    @Schema(description = "보관된 회차", example = "1")
    private int versionNo;

    @Schema(description = "제출 내용", nullable = true)
    private String content;

    @Schema(description = "첨부 파일의 저장 경로", nullable = true)
    private String fileUrl;

    @Schema(description = "첨부 파일의 원본 이름", nullable = true)
    private String fileName;

    @Schema(description = "점수", nullable = true)
    private Integer score;

    @Schema(description = "피드백", nullable = true)
    private String feedback;

    @Schema(description = "보관할 때의 상태. `GRADED`(채점 완료), `REJECTED`(반려)")
    private SubmissionStatus status;

    @Schema(description = "제출 일시")
    private Instant submittedAt;

    @Schema(description = "채점 일시")
    private Instant gradedAt;

    @Schema(description = "보관 일시. 재제출한 일시이다")
    private Instant archivedAt;
}
