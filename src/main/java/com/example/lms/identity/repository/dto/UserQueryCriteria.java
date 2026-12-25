package com.example.lms.identity.repository.dto;

import java.util.UUID;

import com.example.lms.common.paging.PageQuery;
import com.example.lms.common.paging.SortOption;

import lombok.Getter;
import lombok.Setter;

/** 사용자 목록과 추출의 조회 조건. 값이 null인 필터는 적용하지 않는다. */
@Getter
@Setter
public class UserQueryCriteria {

    /** 이 역할을 가진 사용자만 조회한다 */
    private UUID roleId;

    private UserStatus status;

    /** 이름 또는 이메일의 검색어 */
    private String keyword;

    /** 페이지와 정렬. 목록 조회에 쓰고 건수 조회에는 쓰지 않는다. */
    private PageQuery<? extends SortOption> page;
}
