package com.example.lms.learning.repository.dto;

import java.util.UUID;

import com.example.lms.common.paging.PageQuery;
import com.example.lms.common.paging.SortOption;

import lombok.Getter;
import lombok.Setter;

/** 서술형 답안 목록의 조회 조건. 시험 하나의 제출된 답안으로 한정하며 값이 null인 필터는 적용하지 않는다. */
@Getter
@Setter
public class ExamAnswerQueryCriteria {

    /** 이 시험의 답안으로 한정한다 */
    private UUID examId;

    /** false이면 채점 대기, true이면 채점 완료 */
    private Boolean graded;

    /** 페이지와 정렬. 목록 조회에 쓰고 건수 조회에는 쓰지 않는다. */
    private PageQuery<? extends SortOption> page;
}
