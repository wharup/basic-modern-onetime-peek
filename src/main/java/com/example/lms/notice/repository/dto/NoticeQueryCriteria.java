package com.example.lms.notice.repository.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;

import com.example.lms.common.paging.PageQuery;
import com.example.lms.common.paging.SortOption;

import lombok.Getter;
import lombok.Setter;

/** 공지 목록 조회 조건(담당, 전체 범위). 호출자의 접근 범위와 필터, 페이지와 정렬을 함께 담는다. 값이 null인 필터는 적용하지 않는다. */
@Getter
@Setter
public class NoticeQueryCriteria {

    /** 담당 범위일 때 운영자 ID. 그 운영자가 담당하는 차수의 공지만 조회된다. null이면 전체 범위 */
    private UUID operatorId;

    private UUID classId;

    private String keyword;

    private NoticeStatus status;

    private NoticeType type;

    private Instant fromAt;

    private Instant toAt;

    /** 페이지와 정렬. 목록 조회에 쓰고 건수 조회에는 쓰지 않는다. */
    private PageQuery<? extends SortOption> page;

    /** 날짜로 받은 기간을 시간대의 하루로 변환해 담는다. to는 당일을 포함하므로 다음 날의 시작 전까지이다. null인 쪽은 조건을 두지 않는다. */
    public void setPeriod(LocalDate from, LocalDate to, ZoneId timeZone) {
        this.fromAt = from == null ? null : from.atStartOfDay(timeZone).toInstant();
        this.toAt = to == null ? null : to.plusDays(1).atStartOfDay(timeZone).toInstant();
    }
}
