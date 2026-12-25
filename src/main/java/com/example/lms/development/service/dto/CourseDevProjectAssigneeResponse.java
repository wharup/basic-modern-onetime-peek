package com.example.lms.development.service.dto;

import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 개발 프로젝트의 담당자(과정 개발자, 검수자) 응답. */
@Data
@NoArgsConstructor
@Schema(description = "개발 프로젝트의 담당자")
public class CourseDevProjectAssigneeResponse {

    @Schema(description = "사용자 ID")
    private UUID userId;

    @Schema(description = "이름")
    private String name;
}
