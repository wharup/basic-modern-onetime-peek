package com.example.lms.identity.repository.dto;

import com.example.lms.common.paging.PageQuery;
import com.example.lms.common.paging.SortOption;

import lombok.Getter;
import lombok.Setter;

/** 역할 목록의 조회 조건. 값이 null인 필터는 적용하지 않는다. */
@Getter
@Setter
public class RoleQueryCriteria {

    /** 이름 또는 코드의 검색어 */
    private String keyword;

    /** 페이지와 정렬. 목록 조회에 쓰고 건수 조회에는 쓰지 않는다. */
    private PageQuery<? extends SortOption> page;
}
