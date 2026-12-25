package com.example.lms.development.service.dto;

import java.time.Instant;
import java.util.UUID;

import com.example.lms.development.repository.dto.DevProjectStatus;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 개발 프로젝트 응답. counts와 totalDurationSec은 상세 조회에만 있고 그 밖에는 null이다. */
@Data
@NoArgsConstructor
@Schema(description = "개발 프로젝트. `counts`와 `totalDurationSec`은 프로젝트 상세에만 포함된다")
public class CourseDevProjectResponse {

    @Schema(description = "프로젝트 ID")
    private UUID id;

    @Schema(description = "프로젝트명", example = "스프링 기초 과정 개발")
    private String title;

    @Schema(description = "프로젝트 상태. `DRAFT`(생성), `DEVELOPING`(개발 중), `REVIEWING`(검수 중), `APPROVED`(승인), `REJECTED`(반려)")
    private DevProjectStatus status;

    @Schema(description = "개발과정")
    private DevCourseResponse course;

    @Schema(description = "과정 개발자. 지정되지 않았으면 null이다", nullable = true)
    private CourseDevProjectAssigneeResponse courseDeveloper;

    @Schema(description = "검수자. 지정되지 않았으면 null이다", nullable = true)
    private CourseDevProjectAssigneeResponse reviewer;

    @Schema(description = "개정할 과정의 ID. 신규 개발이면 null이다", nullable = true)
    private UUID targetCourseId;

    @Schema(description = "최근 반려 사유. 다시 검수를 요청하면 null이 된다", nullable = true)
    private String rejectReason;

    @Schema(description = "최근 검수 요청 일시. 응답의 일시는 모두 UTC(`Z`)이다", nullable = true, example = "2026-03-10T00:00:00Z")
    private Instant submittedAt;

    @Schema(description = "최근 승인, 반려 일시", nullable = true, example = "2026-03-11T00:00:00Z")
    private Instant reviewedAt;

    @Schema(description = "수정 일시", example = "2026-03-11T00:00:00Z")
    private Instant updatedAt;

    @Schema(description = "개발 커리큘럼의 종류별 건수. 프로젝트 상세가 아니면 null이다", nullable = true)
    private DevCurriculumCountsResponse counts;

    @Schema(description = "차시의 총 재생 시간(초). 프로젝트 상세가 아니면 null이다", nullable = true)
    private Long totalDurationSec;

    @Schema(description = "이 프로젝트로 등록한 과정의 ID. 등록하지 않았으면 null이다", nullable = true)
    private UUID publishedCourseId;
}
