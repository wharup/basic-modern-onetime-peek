package com.example.lms.course.repository.dto;

import com.example.lms.common.paging.PageQuery;
import com.example.lms.common.paging.SortOption;

import lombok.Getter;
import lombok.Setter;

/** 과정 목록의 조회 조건. 필터와 페이지, 정렬을 함께 담는다. 값이 null인 필터는 적용하지 않는다. */
@Getter
@Setter
public class CourseQueryCriteria {

    private CourseStatus status;

    /** 과정 코드. 정확히 일치하는 과정의 모든 버전이 조회된다 */
    private String code;

    private String keyword;

    /** 페이지와 정렬. 목록 조회에 쓰고 건수 조회에는 쓰지 않는다. */
    private PageQuery<? extends SortOption> page;
}
