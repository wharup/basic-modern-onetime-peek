package com.example.lms.common.paging;

import java.util.List;
import java.util.stream.Collectors;

/**
 * 목록 API가 허용하는 정렬 한 벌(필드와 방향을 순서대로 나열한 조합). API마다 enum으로 구현한다.
 * 요청의 정렬이 어느 한 벌과 순서까지 같아야 통과한다. 조합을 SQL의 ORDER BY로 변환하는 일은 매퍼 XML이 맡는다.
 */
public interface SortOption {

    /** 이 조합을 이루는 정렬. "startAt,desc"처럼 필드와 방향(asc, desc)을 적는다. 요청의 sort와 순서까지 같아야 한다. */
    List<String> getOrders();

    /** 요청에 정렬이 없을 때 쓰는 기본 정렬인지 여부. enum마다 하나만 둔다. */
    boolean isDefaultSort();

    /** 요청에 쓰는 모양. 예: sort=pinned,desc&sort=startAt,desc */
    default String toQueryString() {
        return getOrders().stream().map(v -> "sort=" + v).collect(Collectors.joining("&"));
    }
}
