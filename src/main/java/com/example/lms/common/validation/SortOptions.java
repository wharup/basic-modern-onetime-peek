package com.example.lms.common.validation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import com.example.lms.common.paging.SortOption;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

/**
 * 요청 객체의 sort 필드에 붙여 그 목록 API가 허용하는 정렬 enum을 적는다. 요청 객체를 검증할 때({@code @Valid}) 허용하지
 * 않는 정렬이면 검증 오류가 되고 사유 코드는 COMMON_SORT_NOT_ALLOWED이다. API 문서의 sort 파라미터에도 허용 값이 표시된다.
 */
@Target(ElementType.FIELD)
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = SortOptionsValidator.class)
public @interface SortOptions {

    Class<? extends SortOption> value();

    String message() default "sort is not allowed";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
