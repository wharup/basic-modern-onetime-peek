package com.example.lms.course.service.dto;

import java.time.Instant;
import java.util.UUID;

import com.example.lms.course.repository.dto.CourseStatus;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 과정 등록 응답. 등록한 과정의 기본 정보와 복제한 표준 구성의 건수를 담는다. */
@Data
@NoArgsConstructor
@Schema(description = "등록한 과정과 복제한 표준 구성의 건수")
public class CoursePublishResponse {

    @Schema(description = "과정 ID")
    private UUID id;

    @Schema(description = "과정 코드. 버전이 달라도 동일하다", example = "SPRING_BASIC")
    private String code;

    @Schema(description = "버전 번호", example = "1")
    private int versionNo;

    @Schema(description = "과정명", example = "스프링 기초")
    private String title;

    @Schema(description = "과정 상태. `ACTIVE`(사용 중), `DEPRECATED`(사용 중단)")
    private CourseStatus status;

    @Schema(description = "등록 일시. 응답의 일시는 모두 UTC(`Z`)이다", example = "2026-03-10T00:00:00Z")
    private Instant publishedAt;

    @Schema(description = "복제한 표준 구성의 종류별 건수")
    private CourseCountsResponse counts;
}
