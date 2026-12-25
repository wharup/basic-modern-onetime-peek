package com.example.lms.learning.repository.dto;

import java.util.UUID;

import com.example.lms.common.paging.PageQuery;
import com.example.lms.common.paging.SortOption;

import lombok.Getter;
import lombok.Setter;

/** 시험 응시 현황의 조회 조건. 시험 하나의 응시로 한정하며 값이 null인 필터는 적용하지 않는다. */
@Getter
@Setter
public class ExamAttemptQueryCriteria {

    /** 이 시험의 응시로 한정한다 */
    private UUID examId;

    private AttemptStatus status;

    /** 응시자의 이름 검색어 */
    private String keyword;

    /** 페이지와 정렬. 목록 조회에 쓰고 건수 조회에는 쓰지 않는다. */
    private PageQuery<? extends SortOption> page;
}
