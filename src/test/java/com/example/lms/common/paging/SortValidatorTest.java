package com.example.lms.common.paging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.example.lms.common.error.ApiException;
import com.example.lms.common.error.CommonErrorCode;

import lombok.Getter;

/** 스프링 컨텍스트 없이 정렬 검증을 확인한다. */
class SortValidatorTest {

    @Getter
    enum SampleSort implements SortOption {
        PINNED_LATEST(true, "pinned,desc", "publishedAt,desc"),
        OLDEST(false, "publishedAt,asc"),
        TITLE(false, "title,asc"),
        POPULAR(false, "viewCount,desc", "title,asc");

        private final boolean defaultSort;
        private final List<String> orders;

        SampleSort(boolean defaultSort, String... orders) {
            this.defaultSort = defaultSort;
            this.orders = List.of(orders);
        }
    }

    @Test
    void 허용된_조합은_통과한다() {
        //1. 허용된 조합마다 해당하는 enum을 반환하는지 확인
        assertThat(validate("publishedAt,asc")).isEqualTo(SampleSort.OLDEST);
        assertThat(validate("viewCount,desc", "title,asc")).isEqualTo(SampleSort.POPULAR);
        assertThat(validate("pinned,desc", "publishedAt,desc")).isEqualTo(SampleSort.PINNED_LATEST);
    }

    @Test
    void 방향을_생략하면_오름차순이다() {
        //1. 방향이 없는 정렬이 오름차순의 enum으로 변환되는지 확인
        assertThat(validate("publishedAt")).isEqualTo(SampleSort.OLDEST);
        assertThat(validate("viewCount,desc", "title")).isEqualTo(SampleSort.POPULAR);
    }

    @Test
    void 정렬이_없으면_enum에_표시한_기본_조합을_사용한다() {
        //1. 정렬 없이 검증하면 기본 조합을 반환하는지 확인
        assertThat(validate()).isEqualTo(SampleSort.PINNED_LATEST);
    }

    @Test
    void 조합의_일부만_지정하면_오류를_반환한다() {
        //1. 두 필드 조합에서 앞의 필드만 지정하면 오류를 반환하는지 확인
        assertRejected("viewCount,desc");
        assertRejected("pinned,desc");
    }

    @Test
    void 조합의_순서가_다르면_오류를_반환한다() {
        //1. 두 필드의 순서를 변경하면 오류를 반환하는지 확인
        assertRejected("title,asc", "viewCount,desc");
    }

    @Test
    void 조합에_필드를_더_붙이면_오류를_반환한다() {
        //1. 허용된 조합 뒤에 필드를 더 붙이면 오류를 반환하는지 확인
        assertRejected("publishedAt,asc", "title,asc");
        assertRejected("title,asc", "title,asc");
    }

    @Test
    void 허용하지_않는_방향이면_오류를_반환한다() {
        //1. 허용된 필드에 다른 방향을 지정하면 오류를 반환하고, 요청한 정렬과 허용 정렬을 포함하는지 확인
        assertRejected("publishedAt,desc")
                .startsWith("sort=publishedAt,desc (허용: ")
                .contains("sort=pinned,desc&sort=publishedAt,desc | sort=publishedAt,asc | sort=title,asc"
                        + " | sort=viewCount,desc&sort=title,asc");
    }

    @Test
    void 허용하지_않는_필드이면_오류를_반환한다() {
        //1. 없는 필드를 지정하면 오류를 반환하고, 요청한 정렬을 포함하는지 확인
        assertRejected("writer,asc").contains("sort=writer,asc");
    }

    @Test
    void 방향_오타는_필드로_해석되어_오류를_반환한다() {
        //1. 방향을 잘못 적으면 필드 이름으로 해석해 오류를 반환하는지 확인
        assertRejected("title,foo").contains("sort=title,asc&sort=foo,asc");
    }

    @Test
    void SQL_조각을_넣으면_오류를_반환한다() {
        //1. 필드 자리에 SQL을 넣으면 오류를 반환하는지 확인
        assertRejected("title; DROP TABLE notice--,asc");
    }

    @Test
    void 스프링이_쉼표에서_나눈_값도_같게_해석한다() {
        //1. 쉼표에서 나뉜 값을 하나의 정렬로 해석하는지 확인
        // ?sort=viewCount,desc 하나만 오면 스프링은 [viewCount, desc]로 전달한다
        assertThat(SortValidator.toSortOption(SampleSort.class, List.of("publishedAt", "asc"))).isEqualTo(SampleSort.OLDEST);
        assertThat(SortValidator.toSortOption(SampleSort.class, List.of("title"))).isEqualTo(SampleSort.TITLE);
        assertThat(SortValidator.toSortOption(SampleSort.class, List.of("viewCount", "DESC", "title")))
                .isEqualTo(SampleSort.POPULAR);

        //2. null과 빈 값은 기본 조합인지 확인
        assertThat(SortValidator.toSortOption(SampleSort.class, null)).isEqualTo(SampleSort.PINNED_LATEST);
        assertThat(SortValidator.toSortOption(SampleSort.class, List.of(""))).isEqualTo(SampleSort.PINNED_LATEST);
    }

    private static SampleSort validate(String... sortParams) {
        return SortValidator.toSortOption(SampleSort.class, List.of(sortParams));
    }

    /** 오류이면 사유의 메시지 키가 정렬 오류인지 확인하고, 메시지에 들어갈 값(요청한 정렬, 허용 정렬)을 이어 붙여 반환한다. */
    private static org.assertj.core.api.AbstractStringAssert<?> assertRejected(String... sortParams) {
        ApiException[] thrown = new ApiException[1];
        assertThatThrownBy(() -> SortValidator.toSortOption(SampleSort.class, List.of(sortParams)))
                .isInstanceOfSatisfying(ApiException.class, e -> thrown[0] = e);
        assertThat(thrown[0].getCode()).isEqualTo(CommonErrorCode.COMMON_VALIDATION_FAILED);
        assertThat(thrown[0].getStatus().value()).isEqualTo(400);
        assertThat(thrown[0].getViolations()).hasSize(1);
        ApiException.FieldViolation violation = thrown[0].getViolations().get(0);
        assertThat(violation.field()).isEqualTo("sort");
        assertThat(violation.reason()).isEqualTo(CommonErrorCode.COMMON_SORT_NOT_ALLOWED);
        return assertThat(violation.params().get("requested") + " (허용: " + violation.params().get("allowed") + ")");
    }
}
