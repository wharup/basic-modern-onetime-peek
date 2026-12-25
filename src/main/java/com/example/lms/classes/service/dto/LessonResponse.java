package com.example.lms.classes.service.dto;

import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 차시 응답. */
@Data
@NoArgsConstructor
@Schema(description = "차시")
public class LessonResponse {

    @Schema(description = "차시 ID")
    private UUID id;

    @Schema(description = "차수 ID")
    private UUID classId;

    @Schema(description = "차시명", example = "스프링 소개")
    private String title;

    @Schema(description = "정렬 순서", example = "1")
    private int sortOrder;

    @Schema(description = "재생 시간(초)", example = "600")
    private int durationSec;

    @Schema(description = "콘텐츠 경로. 경로가 없거나, 그 차수의 수강생(수강 중, 수료)이나 담당자가 아니면 null이다", nullable = true)
    private String contentUrl;
}
