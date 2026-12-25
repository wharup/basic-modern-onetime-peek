package com.example.lms.learning.service.dto;

import java.time.Instant;
import java.util.UUID;

import com.example.lms.learning.repository.dto.SubmissionStatus;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 과제 제출물 응답. 제출 목록에서는 assignmentId, content, fileUrl, fileName, feedback이 null이다. */
@Data
@NoArgsConstructor
@Schema(description = "과제 제출물")
public class SubmissionResponse {

    @Schema(description = "제출물 ID")
    private UUID submissionId;

    @Schema(description = "과제 ID. 제출 목록에서는 null이다", nullable = true)
    private UUID assignmentId;

    @Schema(description = "제출한 수강 건의 ID")
    private UUID enrollmentId;

    @Schema(description = "제출자의 이름", example = "홍길동")
    private String userName;

    @Schema(description = "제출 내용. 파일만 제출했으면 null이다. 제출 목록에서는 null이다", nullable = true)
    private String content;

    @Schema(description = "첨부 파일의 저장 경로. 파일이 없으면 null이다. 제출 목록에서는 null이다", nullable = true)
    private String fileUrl;

    @Schema(description = "첨부 파일의 원본 이름. 파일이 없으면 null이다. 제출 목록에서는 null이다", nullable = true)
    private String fileName;

    @Schema(description = "제출물의 상태. `SUBMITTED`(제출), `GRADED`(채점 완료), `REJECTED`(반려)")
    private SubmissionStatus status;

    @Schema(description = "점수. 채점 전이면 null이다", nullable = true)
    private Integer score;

    @Schema(description = "피드백. 채점 전이거나 피드백 없이 채점했으면 null이다. 제출 목록에서는 null이다", nullable = true)
    private String feedback;

    @Schema(description = "회차(1 이상). 채점되었거나 반려된 뒤 재제출할 때마다 1 증가한다", example = "1")
    private int versionNo;

    @Schema(description = "제출 일시. 재제출하면 갱신된다. 응답의 일시는 모두 UTC(`Z`)이다")
    private Instant submittedAt;

    @Schema(description = "채점 일시. 채점 전이면 null이다", nullable = true)
    private Instant gradedAt;
}
