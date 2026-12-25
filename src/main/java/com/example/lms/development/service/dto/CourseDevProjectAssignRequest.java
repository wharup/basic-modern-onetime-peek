package com.example.lms.development.service.dto;

import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 과정 개발자, 검수자 지정 요청. null이면 그 담당자를 비운다. */
@Data
@NoArgsConstructor
@Schema(description = "과정 개발자, 검수자 지정 요청")
public class CourseDevProjectAssignRequest {

    @Schema(description = "과정 개발자로 지정할 사용자의 ID. 과정 개발자 역할(`COURSE_DEVELOPER`)을 가진 활성 사용자여야 한다. null이면 과정 개발자를 비운다", nullable = true)
    private UUID courseDeveloperId;

    @Schema(description = "검수자로 지정할 사용자의 ID. 과정 개발 관리자 역할(`COURSE_DEV_MANAGER`)을 가진 활성 사용자여야 한다. null이면 검수자를 비운다", nullable = true)
    private UUID reviewerId;
}
