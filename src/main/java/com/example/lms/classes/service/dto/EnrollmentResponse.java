package com.example.lms.classes.service.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import com.example.lms.classes.repository.dto.EnrollmentStatus;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 수강 응답. 과제, 시험, 설문의 현황은 필수 항목만 센 값이다. */
@Data
@NoArgsConstructor
@Schema(description = "수강 건. 과제, 시험, 설문의 현황은 필수 항목만 센 값이다")
public class EnrollmentResponse {

    @Schema(description = "수강 건 ID")
    private UUID id;

    @Schema(description = "수강생의 ID")
    private UUID userId;

    @Schema(description = "수강생의 이름", example = "홍길동")
    private String userName;

    @Schema(description = "수강생의 이메일", example = "hong@example.com")
    private String email;

    @Schema(description = "차수 ID")
    private UUID classId;

    @Schema(description = "차수의 과정명", example = "스프링 기초")
    private String classTitle;

    @Schema(description = "수강 상태. `APPLIED`(신청), `WAITING`(대기), `ENROLLED`(수강 중), `COMPLETED`(수료), `EXPIRED`(기간 만료), `CANCELED`(취소)")
    private EnrollmentStatus status;

    @Schema(description = "대기 순번(1 이상). 대기가 아니면 null이다", nullable = true)
    private Integer waitingNo;

    @Schema(description = "신청 일시. 응답의 일시는 모두 UTC(`Z`)이다", example = "2026-03-02T01:00:00Z")
    private Instant appliedAt;

    @Schema(description = "승인 일시. 승인된 적이 없으면 null이다", nullable = true)
    private Instant approvedAt;

    @Schema(description = "차수의 학습 시작일", example = "2026-03-16")
    private LocalDate startDate;

    @Schema(description = "차수의 학습 종료일", example = "2026-04-30")
    private LocalDate endDate;

    @Schema(description = "진도율(0.00~100.00)", example = "50.00")
    private BigDecimal progressRate;

    @Schema(description = "완료한 차시의 수")
    private int completedLessons;

    @Schema(description = "차시의 수")
    private int totalLessons;

    @Schema(description = "제출한 필수 과제의 수. 반려된 제출은 제외한다")
    private int assignmentDone;

    @Schema(description = "필수 과제의 수")
    private int assignmentTotal;

    @Schema(description = "합격한 필수 시험의 수")
    private int examPassed;

    @Schema(description = "필수 시험의 수")
    private int examTotal;

    @Schema(description = "응답한 필수 설문의 수")
    private int surveyDone;

    @Schema(description = "필수 설문의 수")
    private int surveyTotal;

    @Schema(description = "수료 여부")
    private boolean completed;

    @Schema(description = "본인이 취소할 수 있는지. 신청이나 대기 상태이면 true이다")
    private boolean canCancel;
}
