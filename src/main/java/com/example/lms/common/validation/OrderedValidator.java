package com.example.lms.common.validation;

import org.springframework.beans.BeanWrapper;
import org.springframework.beans.PropertyAccessorFactory;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

/** {@link Ordered}의 검사. 위반은 클래스가 아니라 뒤에 와야 하는 필드에 붙인다. */
public class OrderedValidator implements ConstraintValidator<Ordered, Object> {

    private String first;
    private String second;
    private boolean strict;

    @Override
    public void initialize(Ordered ordered) {
        this.first = ordered.first();
        this.second = ordered.second();
        this.strict = ordered.strict();
    }

    @Override
    public boolean isValid(Object request, ConstraintValidatorContext context) {
        if (request == null) {
            return true;
        }
        BeanWrapper properties = PropertyAccessorFactory.forBeanPropertyAccess(request);
        Object firstValue = properties.getPropertyValue(first);
        Object secondValue = properties.getPropertyValue(second);
        if (firstValue == null || secondValue == null) {
            return true;
        }
        int order = compare(firstValue, secondValue);
        if (strict ? order < 0 : order <= 0) {
            return true;
        }
        context.disableDefaultConstraintViolation();
        context.buildConstraintViolationWithTemplate(context.getDefaultConstraintMessageTemplate())
                .addPropertyNode(second)
                .addConstraintViolation();
        return false;
    }

    @SuppressWarnings({ "unchecked", "rawtypes" })
    private static int compare(Object firstValue, Object secondValue) {
        return ((Comparable) firstValue).compareTo(secondValue);
    }
}
