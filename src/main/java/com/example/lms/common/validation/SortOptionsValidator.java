package com.example.lms.common.validation;

import java.util.List;

import com.example.lms.common.paging.SortOption;
import com.example.lms.common.paging.SortValidator;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

/**
 * {@link SortOptions}의 검사. 허용하는 정렬인지만 답한다. 오류 응답에 넣을 사유(요청한 정렬과 허용하는 조합)는
 * {@link com.example.lms.common.web.GlobalExceptionHandler}가 같은 검사({@link SortValidator#check})로 다시 구한다.
 */
public class SortOptionsValidator implements ConstraintValidator<SortOptions, List<String>> {

    private Class<? extends SortOption> type;

    @Override
    public void initialize(SortOptions sortOptions) {
        this.type = sortOptions.value();
    }

    @Override
    public boolean isValid(List<String> sort, ConstraintValidatorContext context) {
        return SortValidator.check(type, sort) == null;
    }
}
