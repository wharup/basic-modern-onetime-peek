package com.example.lms.development.service.dto;

import java.util.List;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 개발 시험 응답. questions는 개발 커리큘럼 전체 조회에만 있고 그 밖에는 null이다. */
@Data
@NoArgsConstructor
@Schema(description = "개발 시험")
public class DevExamResponse {

    @Schema(description = "개발 시험 ID")
    private UUID id;

    @Schema(description = "제목")
    private String title;

    @Schema(description = "제한 시간(분)")
    private int timeLimitMin;

    @Schema(description = "합격 점수(0~100)")
    private int passScore;

    @Schema(description = "최대 응시 횟수")
    private int maxAttempts;

    @Schema(description = "수료 조건 포함 여부. true이면 수료하려면 합격해야 한다")
    private boolean required;

    @Schema(description = "정렬 순서")
    private int sortOrder;

    @Schema(description = "시험 문항. 정렬 순서대로이며 개발 커리큘럼 전체 조회가 아니면 null이다", nullable = true)
    private List<DevExamQuestionResponse> questions;
}
