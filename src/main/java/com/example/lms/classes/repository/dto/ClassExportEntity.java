package com.example.lms.classes.repository.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import lombok.Getter;
import lombok.Setter;

/** 추출할 차수의 조회 결과. 읽기 전용 객체이다. */
@Getter
@Setter
public class ClassExportEntity {

    private UUID id;

    private String title;

    private String cohortName;

    private ClassStatus status;

    private Instant applyStartAt;

    private Instant applyEndAt;

    private LocalDate startDate;

    private LocalDate endDate;

    private int capacity;

    private int enrolledCount;

    /** 대기 중인 수강 건의 수 */
    private long waitingCount;

    /** 운영자의 이름을 세미콜론으로 이은 값. 운영자가 없으면 null */
    private String operatorNames;

    /** 강사의 이름을 세미콜론으로 이은 값. 강사가 없으면 null */
    private String instructorNames;
}
