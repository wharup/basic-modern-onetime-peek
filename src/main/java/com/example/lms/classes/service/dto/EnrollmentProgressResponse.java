package com.example.lms.classes.service.dto;

import java.math.BigDecimal;
import java.util.UUID;

import com.example.lms.course.repository.dto.CourseType;

import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 수강 건의 진도율과 그 차수의 수료 기준. API의 응답이 아니라 수료를 판정하는 모듈(completion)이
 * {@code EnrollmentService.getProgress}로 읽는다.
 */
@Data
@NoArgsConstructor
public class EnrollmentProgressResponse {

    /** 수강 건 ID */
    private UUID enrollmentId;

    /** 진도율(0.00~100.00) */
    private BigDecimal progressRate;

    /** 차수의 과정 종류. 종류마다 수료 기준이 다르다 */
    private CourseType courseType;

    /** 차수의 수료 최소 진도율(0~100) */
    private BigDecimal minProgressRate;
}
