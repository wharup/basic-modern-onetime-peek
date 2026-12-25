package com.example.lms.classes.repository.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import lombok.Getter;
import lombok.Setter;

/** 추출할 차시 진도의 조회 결과. 수강 건과 차시마다 한 행이다. 읽기 전용 객체이다. */
@Getter
@Setter
public class LessonProgressExportEntity {

    private UUID enrollmentId;

    private String userName;

    private String email;

    private EnrollmentStatus status;

    /** 수강 건의 진도율 */
    private BigDecimal progressRate;

    private int lessonOrder;

    private String lessonTitle;

    private int durationSec;

    /** 시청 시간(초). 진도 기록이 없으면 0 */
    private int watchedSec;

    /** 차시의 완료 여부. 진도 기록이 없으면 false */
    private boolean completed;

    /** 차시의 완료 일시 */
    private Instant completedAt;
}
