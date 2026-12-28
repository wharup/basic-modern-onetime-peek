package com.example.lms.classes.service.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import com.example.lms.classes.repository.dto.ApplyStatus;
import com.example.lms.classes.repository.dto.ClassStatus;
import com.example.lms.classes.repository.dto.EnrollmentStatus;
import com.example.lms.course.repository.dto.CourseType;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 차수 응답. copied는 차수를 개설할 때만 있고 그 밖에는 null이다. */
@Data
@NoArgsConstructor
@Schema(description = "차수. 현재 사용자의 신청 상태를 포함한다")
public class ClassResponse {

    @Schema(description = "차수 ID")
    private UUID id;

    @Schema(description = "개설 근거 과정의 ID")
    private UUID courseId;

    @Schema(description = "개설 시점의 과정 버전", example = "1")
    private int courseVersion;

    @Schema(description = "과정명", example = "스프링 기초")
    private String title;

    @Schema(description = "차수명", example = "1기")
    private String cohortName;

    @Schema(description = "설명", nullable = true)
    private String description;

    @Schema(description = "과정 종류. 개설할 때 과정의 값을 복사한다. `GENERAL`(일반 과정), `MANDATORY`(법정 의무 교육), `CERTIFICATION`(자격 과정)")
    private CourseType courseType;

    @Schema(description = "차수 상태. `DRAFT`(준비), `OPEN`(모집 중), `CLOSED`(마감)")
    private ClassStatus status;

    @Schema(description = "신청 시작 일시. 응답의 일시는 모두 UTC(`Z`)이다", example = "2026-03-01T00:00:00Z")
    private Instant applyStartAt;

    @Schema(description = "신청 종료 일시", example = "2026-03-10T09:00:00Z")
    private Instant applyEndAt;

    @Schema(description = "학습 시작일", example = "2026-03-16")
    private LocalDate startDate;

    @Schema(description = "학습 종료일. 당일을 포함한다", example = "2026-04-30")
    private LocalDate endDate;

    @Schema(description = "정원", example = "30")
    private int capacity;

    @Schema(description = "정원 점유 인원", example = "12")
    private int enrolledCount;

    @Schema(description = "대기 인원", example = "0")
    private long waitingCount;

    @Schema(description = "수료 최소 진도율(0~100)", example = "80.00")
    private BigDecimal minProgressRate;

    @Schema(description = "차시의 수", example = "10")
    private long lessonCount;

    @Schema(description = "운영자 목록. 없으면 빈 목록이다")
    private List<StaffSummary> operators;

    @Schema(description = "강사 목록. 없으면 빈 목록이다")
    private List<StaffSummary> instructors;

    @Schema(description = "개설자의 ID", nullable = true)
    private UUID createdBy;

    @Schema(description = "현재 사용자의 신청 상태. `OPEN`(신청할 수 있음), `FULL`(정원이 차서 대기가 됨), `CLOSED`(신청할 수 없음), `APPLIED`(이미 신청함)")
    private ApplyStatus applyStatus;

    @Schema(description = "현재 사용자의 가장 최근 수강 건의 상태. 신청한 적이 없으면 null이다", nullable = true)
    private EnrollmentStatus myEnrollmentStatus;

    @Schema(description = "과정에서 복제한 커리큘럼의 건수. 차수 개설의 응답이 아니면 null이다", nullable = true)
    private ClassCopiedResponse copied;

    @Data
    @NoArgsConstructor
    @Schema(description = "차수 담당자")
    public static class StaffSummary {

        @Schema(description = "사용자 ID")
        private UUID userId;

        @Schema(description = "이름", example = "홍길동")
        private String name;
    }
}
