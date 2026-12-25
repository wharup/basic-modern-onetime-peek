package com.example.lms.classes.repository.dto;

import java.time.Instant;
import java.util.UUID;

import com.example.lms.common.paging.PageQuery;
import com.example.lms.common.paging.SortOption;

import lombok.Getter;
import lombok.Setter;

/** 차수 목록의 조회 조건. 값이 null인 필터는 적용하지 않는다. */
@Getter
@Setter
public class ClassQueryCriteria {

    /** 준비 상태가 아닌 차수와 이 사용자가 담당하는 차수로 한정한다. null이면 한정하지 않는다(전체 범위) */
    private UUID visibleUserId;

    /** 이 사용자가 담당자(운영자, 강사)로 지정된 차수로 한정한다. null이면 한정하지 않는다 */
    private UUID staffUserId;

    /** 현재 사용자. 신청 상태(applyStatus, myEnrollmentStatus)를 정할 때 쓴다 */
    private UUID currentUserId;

    /** 현재 시각. 신청 기간 안인지 판단할 때 쓴다 */
    private Instant now;

    /** 과정명 검색어 */
    private String keyword;

    private ClassStatus status;

    private UUID courseId;

    private ApplyStatus applyStatus;

    /** 페이지와 정렬. 목록 조회에 쓰고 건수 조회에는 쓰지 않는다. */
    private PageQuery<? extends SortOption> page;
}
