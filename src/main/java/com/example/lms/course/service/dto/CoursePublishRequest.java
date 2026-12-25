package com.example.lms.course.service.dto;

import java.math.BigDecimal;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 과정 등록 요청. API의 본문이 아니라 다른 모듈이 {@code CourseService.publish}에 넘긴다. development 모듈이 승인된 프로젝트의
 * 개발과정과 개발 커리큘럼으로 채운다.
 */
@Data
@NoArgsConstructor
public class CoursePublishRequest {

    /** 등록하는 개발 프로젝트 */
    @NotNull
    private UUID courseDevProjectId;

    /** 개정 대상 과정. null이면 신규 과정이다 */
    private UUID targetCourseId;

    /** 차수를 개설할 때 쓰는 기본 최소 진도율(0~100). null이면 80이다 */
    @Min(0)
    @Max(100)
    private BigDecimal defaultMinProgressRate;

    /** 과정 코드가 같은 사용 중인 이전 버전을 모두 사용 중단할지 여부 */
    private boolean deprecatePrevious;

    /** 과정으로 등록할 내용 */
    @NotNull
    @Valid
    private CourseContent content;
}
