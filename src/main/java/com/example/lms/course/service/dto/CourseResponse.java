package com.example.lms.course.service.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.example.lms.course.repository.dto.CourseStatus;
import com.example.lms.course.repository.dto.CourseType;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 과정 응답. 표준 구성(lessons, assignments, exams, surveys)은 상세 조회에만 있고 그 밖에는 null이다. */
@Data
@NoArgsConstructor
@Schema(description = "과정. 표준 구성(`lessons`, `assignments`, `exams`, `surveys`)은 과정 상세에만 포함된다")
public class CourseResponse {

    @Schema(description = "과정 ID")
    private UUID id;

    @Schema(description = "과정 코드. 버전이 달라도 동일하다", example = "SPRING_BASIC")
    private String code;

    @Schema(description = "버전 번호", example = "1")
    private int versionNo;

    @Schema(description = "과정명", example = "스프링 기초")
    private String title;

    @Schema(description = "교육 목표", nullable = true)
    private String objective;

    @Schema(description = "설명", nullable = true)
    private String description;

    @Schema(description = "과정 종류. `GENERAL`(일반 과정), `MANDATORY`(법정 의무 교육), `CERTIFICATION`(자격 과정)")
    private CourseType courseType;

    @Schema(description = "과정 상태. `ACTIVE`(사용 중), `DEPRECATED`(사용 중단)")
    private CourseStatus status;

    @Schema(description = "차수를 개설할 때 쓰는 기본 최소 진도율(0~100)", example = "80.00")
    private BigDecimal defaultMinProgressRate;

    @Schema(description = "이 과정을 등록한 개발 프로젝트의 ID", nullable = true)
    private UUID sourceProjectId;

    @Schema(description = "등록 일시. 응답의 일시는 모두 UTC(`Z`)이다", example = "2026-03-10T00:00:00Z")
    private Instant publishedAt;

    @Schema(description = "이 과정으로 개설한 차수의 건수. 차수의 상태와 관계없이 센다")
    private long classCount;

    @Schema(description = "표준 차시. 정렬 순서대로이며 과정 상세가 아니면 null이다", nullable = true)
    private List<CourseLessonResponse> lessons;

    @Schema(description = "표준 과제. 정렬 순서대로이며 과정 상세가 아니면 null이다", nullable = true)
    private List<CourseAssignmentResponse> assignments;

    @Schema(description = "표준 시험. 정렬 순서대로이며 과정 상세가 아니면 null이다", nullable = true)
    private List<CourseExamResponse> exams;

    @Schema(description = "표준 설문. 정렬 순서대로이며 과정 상세가 아니면 null이다", nullable = true)
    private List<CourseSurveyResponse> surveys;
}
