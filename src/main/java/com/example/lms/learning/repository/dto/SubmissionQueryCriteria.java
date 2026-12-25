package com.example.lms.learning.repository.dto;

import java.util.UUID;

import com.example.lms.common.paging.PageQuery;
import com.example.lms.common.paging.SortOption;

import lombok.Getter;
import lombok.Setter;

/** 제출 목록의 조회 조건. 값이 null인 필터는 적용하지 않는다. */
@Getter
@Setter
public class SubmissionQueryCriteria {

    /** 이 과제의 제출물로 한정한다 */
    private UUID assignmentId;

    private SubmissionStatus status;

    /** 제출자의 이름 검색어 */
    private String keyword;

    /** 페이지와 정렬. 목록 조회에 쓰고 건수 조회에는 쓰지 않는다. */
    private PageQuery<? extends SortOption> page;
}
