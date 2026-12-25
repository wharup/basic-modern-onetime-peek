package com.example.lms.classes.repository.dto;

import java.util.List;
import java.util.UUID;

import com.example.lms.common.paging.PageQuery;
import com.example.lms.common.paging.SortOption;

import lombok.Getter;
import lombok.Setter;

/** 수강 목록의 조회 조건. 내 수강 목록은 userId로, 차수의 수강 목록은 classId로 한정한다. 값이 null인 필터는 적용하지 않는다. */
@Getter
@Setter
public class EnrollmentQueryCriteria {

    /** 이 사용자의 수강 건으로 한정한다 */
    private UUID userId;

    /** 이 차수의 수강 건으로 한정한다 */
    private UUID classId;

    /** 수강 상태. 하나라도 일치하면 조회한다. 빈 목록이면 적용하지 않는다 */
    private List<EnrollmentStatus> statuses;

    /** 과정명 검색어 */
    private String titleKeyword;

    /** 수강생의 이름, 이메일 검색어 */
    private String userKeyword;

    private Boolean completed;

    /** 페이지와 정렬. 목록 조회에 쓰고 건수 조회에는 쓰지 않는다. */
    private PageQuery<? extends SortOption> page;
}
