package com.example.lms.common.paging;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.example.lms.common.file.ExportFile;

import lombok.Getter;

/** 추출의 조회 범위를 생성하는지 확인한다. */
class PageQueryTest {

    @Getter
    enum SampleSort implements SortOption {
        TITLE(false, "title,asc"),
        LATEST(true, "createdAt,desc");

        private final boolean defaultSort;
        private final List<String> orders;

        SampleSort(boolean defaultSort, String... orders) {
            this.defaultSort = defaultSort;
            this.orders = List.of(orders);
        }
    }

    @Test
    void 추출은_처음부터_상한보다_한_건_많이_기본_정렬로_조회한다() {
        //1. 목록의 SQL을 재사용하는 추출의 조회 범위 생성
        PageQuery<SampleSort> page = PageQuery.forExport(SampleSort.class);

        //2. 상한을 넘는지 확인할 수 있게 한 건 많은지, 정렬이 기본 정렬인지 확인
        assertThat(page.getOffset()).isZero();
        assertThat(page.getSize()).isEqualTo(ExportFile.MAX_ROWS + 1);
        assertThat(page.getSort()).isEqualTo(SampleSort.LATEST);
    }

    @Test
    void 정렬이_SQL에_정해진_추출은_정렬_없이_같은_범위를_조회한다() {
        //1. 추출 전용 SQL의 조회 범위 생성
        PageQuery<Void> page = PageQuery.forExport();

        //2. 범위는 같고 정렬은 없는지 확인
        assertThat(page.getOffset()).isZero();
        assertThat(page.getSize()).isEqualTo(ExportFile.MAX_ROWS + 1);
        assertThat(page.getSort()).isNull();
    }
}
