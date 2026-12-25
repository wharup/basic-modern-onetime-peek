package com.example.lms.classes.service.dto;

import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 차시 등록의 응답. */
@Data
@NoArgsConstructor
@Schema(description = "차시 등록 결과")
public class LessonCreateResponse {

    @Schema(description = "등록한 차시의 ID")
    private UUID lessonId;
}
