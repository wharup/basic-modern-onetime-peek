package com.example.lms.classes.repository.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import com.example.lms.course.repository.dto.CourseType;

import lombok.Getter;
import lombok.Setter;

/** 차수와 응답에 표시하는 집계 값, 현재 사용자의 신청 상태를 함께 읽은 조회 결과. 저장에는 쓰지 않는다. */
@Getter
@Setter
public class ClassOverviewEntity {

    private UUID id;

    private UUID courseId;

    private int courseVersion;

    private String cohortName;

    private String title;

    private String description;

    private CourseType courseType;

    private ClassStatus status;

    private Instant applyStartAt;

    private Instant applyEndAt;

    private int capacity;

    private int enrolledCount;

    private BigDecimal minProgressRate;

    private LocalDate startDate;

    private LocalDate endDate;

    private UUID createdBy;

    /** 대기 중인 수강 건의 수 */
    private long waitingCount;

    /** 차시의 수 */
    private long lessonCount;

    /** 현재 사용자가 신청할 수 있는지 */
    private ApplyStatus applyStatus;

    /** 현재 사용자의 가장 최근 수강 건의 상태. 신청한 적이 없으면 null */
    private EnrollmentStatus myEnrollmentStatus;
}
