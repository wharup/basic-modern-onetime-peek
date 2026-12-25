package com.example.lms.classes.repository.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import lombok.Getter;
import lombok.Setter;

/** 수강 건과 응답에 표시하는 수강생, 차수, 학습 현황을 함께 읽은 조회 결과. 저장에는 쓰지 않는다. */
@Getter
@Setter
public class EnrollmentOverviewEntity {

    private UUID id;

    private UUID userId;

    private String userName;

    private String email;

    private UUID classId;

    private String classTitle;

    private EnrollmentStatus status;

    private Integer waitingNo;

    private Instant appliedAt;

    private Instant approvedAt;

    private LocalDate startDate;

    private LocalDate endDate;

    private BigDecimal progressRate;

    /** 완료한 차시의 수 */
    private int completedLessons;

    private int totalLessons;

    /** 제출한 필수 과제의 수. 반려된 제출은 제외한다 */
    private int assignmentDone;

    private int assignmentTotal;

    /** 합격한 필수 시험의 수 */
    private int examPassed;

    private int examTotal;

    /** 응답한 필수 설문의 수 */
    private int surveyDone;

    private int surveyTotal;

    private boolean completed;
}
