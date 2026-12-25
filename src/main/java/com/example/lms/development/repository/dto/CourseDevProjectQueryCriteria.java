package com.example.lms.development.repository.dto;

import java.util.List;
import java.util.UUID;

import com.example.lms.common.paging.PageQuery;
import com.example.lms.common.paging.SortOption;

import lombok.Getter;
import lombok.Setter;

/** 개발 프로젝트 목록의 조회 조건. 접근 범위, 필터, 페이지와 정렬을 함께 담는다. 값이 null인 필터는 적용하지 않는다. */
@Getter
@Setter
public class CourseDevProjectQueryCriteria {

    /** 과정 개발자로 지정된 프로젝트만 조회할 사용자. null이면 접근 범위를 한정하지 않는다(전체 범위) */
    private UUID developerId;

    /** 과정 개발자나 검수자로 지정된 프로젝트만 조회할 사용자. 접근 범위 안에서 한 번 더 한정한다 */
    private UUID assigneeId;

    /** 여러 개면 그 가운데 하나에 해당하는 프로젝트를 조회한다. 비어 있으면 적용하지 않는다 */
    private List<DevProjectStatus> statuses;

    /** 프로젝트명, 과정명, 과정 코드에서 찾는다 */
    private String keyword;

    /** 페이지와 정렬. 목록 조회에 쓰고 건수 조회에는 쓰지 않는다. */
    private PageQuery<? extends SortOption> page;
}
