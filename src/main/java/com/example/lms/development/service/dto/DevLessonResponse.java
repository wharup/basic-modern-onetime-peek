package com.example.lms.development.service.dto;

import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 개발 차시 응답. */
@Data
@NoArgsConstructor
@Schema(description = "개발 차시")
public class DevLessonResponse {

    @Schema(description = "개발 차시 ID")
    private UUID id;

    @Schema(description = "차시명")
    private String title;

    @Schema(description = "정렬 순서")
    private int sortOrder;

    @Schema(description = "재생 시간(초)")
    private int durationSec;

    @Schema(description = "콘텐츠 경로", nullable = true)
    private String contentUrl;
}
