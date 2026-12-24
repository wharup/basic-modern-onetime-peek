package com.example.lms.common.paging;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import com.example.lms.common.error.ApiException;
import com.example.lms.common.error.ApiException.FieldViolation;
import com.example.lms.common.error.CommonErrorCode;

/**
 * 요청의 sort가 API가 허용하는 조합인지 검사하고 정렬 enum으로 변환한다. 검사는 요청 객체의 {@link com.example.lms.common.validation.SortOptions}가
 * {@link #check}로 하고, enum으로 변환하는 일은 {@link PageQuery#of}가 {@link #toSortOption}로 한다.
 */
public final class SortValidator {

    private SortValidator() {
    }

    /**
     * 요청의 sort를 정렬 enum으로 변환한다. 허용하는 조합인지는 요청 객체의 검증({@link #check})이 먼저 확인하므로 여기서는 변환하는
     * 일이 목적이다. 검증을 거치지 않은 값이 허용하지 않는 조합이면 같은 400을 던진다.
     *
     * @param sort 요청의 sort 값. "startAt,desc"처럼 필드와 방향을 적고, 방향을 생략하면 asc이다.
     *             비어 있으면 enum에 기본으로 표시한 조합을 쓴다
     */
    public static <E extends Enum<E> & SortOption> E toSortOption(Class<E> type, List<String> sort) {
        E[] options = type.getEnumConstants();
        List<String> requested = normalize(sort);
        if (requested.isEmpty()) {
            return Arrays.stream(options).filter(SortOption::isDefaultSort).findFirst()
                    .orElseThrow(() -> new IllegalStateException(type.getSimpleName() + "에 기본 정렬이 없습니다."));
        }
        for (E option : options) {
            if (option.getOrders().equals(requested)) {
                return option;
            }
        }
        FieldViolation violation = notAllowed(options, requested);
        throw ApiException.validation(violation.field(), violation.value(), violation.reason(), violation.params());
    }

    /**
     * 요청의 sort가 허용하는 조합인지만 확인한다. 허용하지 않으면 그 위반(사유 COMMON_SORT_NOT_ALLOWED)을 반환하고, 허용하거나
     * 비어 있으면 null이다.
     */
    public static FieldViolation check(Class<? extends SortOption> type, List<String> sort) {
        SortOption[] options = type.getEnumConstants();
        List<String> requested = normalize(sort);
        if (requested.isEmpty()) {
            return null;
        }
        for (SortOption option : options) {
            if (option.getOrders().equals(requested)) {
                return null;
            }
        }
        return notAllowed(options, requested);
    }

    private static FieldViolation notAllowed(SortOption[] options, List<String> requested) {
        String allowed = Arrays.stream(options).map(SortOption::toQueryString).collect(Collectors.joining(" | "));
        String requestedSort = requested.stream().map(v -> "sort=" + v).collect(Collectors.joining("&"));
        return new FieldViolation("sort", String.join("&", requested), CommonErrorCode.COMMON_SORT_NOT_ALLOWED,
                Map.of("requested", requestedSort, "allowed", allowed));
    }

    /**
     * 요청 값을 "필드,방향" 목록으로 맞춘다. 스프링은 sort=a,desc 하나만 오면 쉼표에서 나누어 [a, desc]로 주고
     * 여러 개가 오면 [a,desc, b,asc]로 주므로, 쉼표로 모두 나눈 뒤 asc, desc를 앞의 필드에 붙인다.
     */
    private static List<String> normalize(List<String> sort) {
        List<String> orders = new ArrayList<>();
        if (sort == null) {
            return orders;
        }
        String field = null;
        for (String token : String.join(",", sort).split(",")) {
            String value = token.trim();
            if (value.isEmpty()) {
                continue;
            }
            boolean direction = value.equalsIgnoreCase("asc") || value.equalsIgnoreCase("desc");
            if (direction && field != null) {
                orders.add(field + "," + value.toLowerCase());
                field = null;
                continue;
            }
            if (field != null) {
                orders.add(field + ",asc");
            }
            field = value;
        }
        if (field != null) {
            orders.add(field + ",asc");
        }
        return orders;
    }
}
