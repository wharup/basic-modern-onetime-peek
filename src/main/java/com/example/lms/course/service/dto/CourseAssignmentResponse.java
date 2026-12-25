package com.example.lms.course.service.dto;

import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 표준 과제 응답. */
@Data
@NoArgsConstructor
@Schema(description = "표준 과제")
public class CourseAssignmentResponse {

    @Schema(description = "과정 과제 ID")
    private UUID id;

    @Schema(description = "제목")
    private String title;

    @Schema(description = "설명")
    private String description;

    @Schema(description = "만점(1~1000)")
    private int maxScore;

    @Schema(description = "수료 조건 포함 여부. true이면 수료하려면 제출해야 한다")
    private boolean required;

    @Schema(description = "정렬 순서")
    private int sortOrder;
}
