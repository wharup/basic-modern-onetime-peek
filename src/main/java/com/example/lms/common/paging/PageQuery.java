package com.example.lms.common.paging;

import java.util.List;

import com.example.lms.common.file.ExportFile;

import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.ToString;

/**
 * 목록 조회의 페이지와 정렬. 요청 객체의 page, size, sort로 생성하고 매퍼는 이 객체만 받는다.
 * 정렬은 API가 허용하는 조합(S) 가운데 하나이다. 정렬을 받지 않는 API는 PageQuery&lt;Void&gt;를 쓰고 정렬은 null이다.
 */
@Getter
@RequiredArgsConstructor
@EqualsAndHashCode
@ToString
public class PageQuery<S> {

    /** 페이지 번호. 0부터 시작한다 */
    private final int page;

    /** 페이지 크기 */
    private final int size;

    /** 검증을 거친 정렬 조합. 정렬을 받지 않는 API는 null */
    private final S sort;

    /** 건너뛸 건수. SQL의 OFFSET에 쓴다. */
    public long getOffset() {
        return (long) page * size;
    }

    /** 요청의 sort를 정렬 enum으로 변환해 묶는다. sort가 없으면 기본 조합을 사용한다. 허용하는 조합인지는 요청 객체의 검증이 먼저 확인한다. */
    public static <S extends Enum<S> & SortOption> PageQuery<S> of(int page, int size, Class<S> sortType,
            List<String> sort) {
        return new PageQuery<>(page, size, SortValidator.toSortOption(sortType, sort));
    }

    /** 정렬을 받지 않는 API에 쓴다. 정렬 순서는 쿼리에 고정되어 있다. */
    public static PageQuery<Void> of(int page, int size) {
        return new PageQuery<>(page, size, null);
    }

    /**
     * 추출의 조회 범위. 목록의 SQL을 재사용하는 추출이 쓴다. 상한({@link ExportFile#MAX_ROWS})을 넘는지 확인할 수 있게
     * 처음부터 상한보다 한 건 많이, 기본 정렬로 조회한다.
     */
    public static <S extends Enum<S> & SortOption> PageQuery<S> forExport(Class<S> sortType) {
        return of(0, ExportFile.MAX_ROWS + 1, sortType, null);
    }

    /** 추출의 조회 범위. 정렬이 SQL에 정해져 있는 추출 전용 SQL이 쓴다. */
    public static PageQuery<Void> forExport() {
        return of(0, ExportFile.MAX_ROWS + 1);
    }
}
