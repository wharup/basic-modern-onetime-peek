package com.example.lms.common.validation;

import java.util.List;

import com.example.lms.common.error.ApiException.FieldViolation;
import com.example.lms.common.error.CommonErrorCode;
import com.example.lms.common.paging.SortValidator;

import jakarta.validation.ConstraintViolation;

/**
 * 애너테이션 검증의 위반을 사유 코드가 있는 {@link FieldViolation}으로 변환한다. API 요청의 검증과 일괄 등록하는 행의 검증이 함께
 * 쓰므로 같은 제약의 사유 코드는 어디서나 같다.
 */
public final class ConstraintViolationUtil {

    private ConstraintViolationUtil() {
    }

    /**
     * 사유 코드는 제약의 이름에서 정하고, 사유 문장의 {value}, {max} 같은 자리에 들어갈 값은 애너테이션에 적은 값이다.
     * {@link SortOptions}는 사유에 요청한 정렬과 허용하는 조합이 필요하므로 따로 구한다.
     *
     * @param field 응답에 적을 필드의 이름
     * @param value 응답에 적을 값
     * @throws IllegalArgumentException 제약에 해당하는 사유 코드가 {@link CommonErrorCode}에 없다
     */
    public static FieldViolation toFieldViolation(String field, Object value, ConstraintViolation<?> violation) {
        if (violation.getConstraintDescriptor().getAnnotation() instanceof SortOptions sortOptions
                && violation.getInvalidValue() instanceof List<?> sort) {
            FieldViolation notAllowed = SortValidator.check(sortOptions.value(),
                    sort.stream().map(String::valueOf).toList());
            if (notAllowed != null) {
                return new FieldViolation(field, notAllowed.value(), notAllowed.reason(), notAllowed.params());
            }
        }
        return new FieldViolation(field, value, CommonErrorCode.valueOf(toReasonCode(constraintOf(violation))),
                violation.getConstraintDescriptor().getAttributes());
    }

    /** 제약의 이름으로 정한 사유 코드. NotBlank는 COMMON_NOT_BLANK이다. */
    public static String toReasonCode(String constraint) {
        return "COMMON_" + constraint.replaceAll("(?<=[a-z])(?=[A-Z])", "_").toUpperCase();
    }

    /** 위반한 제약의 이름. 예: NotBlank */
    public static String constraintOf(ConstraintViolation<?> violation) {
        return violation.getConstraintDescriptor().getAnnotation().annotationType().getSimpleName();
    }
}
