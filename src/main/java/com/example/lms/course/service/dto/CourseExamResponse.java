package com.example.lms.course.service.dto;

import java.util.List;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 표준 시험 응답. 문항을 함께 담는다. */
@Data
@NoArgsConstructor
@Schema(description = "표준 시험")
public class CourseExamResponse {

    @Schema(description = "과정 시험 ID")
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

    @Schema(description = "시험 문항. 정렬 순서대로이다")
    private List<CourseExamQuestionResponse> questions;
}
