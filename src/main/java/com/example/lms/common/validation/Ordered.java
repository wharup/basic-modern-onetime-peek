package com.example.lms.common.validation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Repeatable;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

/**
 * 요청 객체의 두 필드가 순서대로인지 검사한다. 기간의 시작과 끝처럼 앞의 값이 뒤의 값보다 클 수 없는 곳에 쓴다.
 * 둘 중 하나라도 null이면 검사하지 않는다. 필수 여부는 각 필드의 {@code @NotNull}로 따로 정한다.
 *
 * <p>위반하면 {@link #second} 필드의 검증 오류가 되고 사유 코드는 COMMON_ORDERED이다.
 * 두 필드는 서로 비교할 수 있는 같은 타입({@link Comparable})이어야 한다.
 *
 * <pre>
 * &#64;Ordered(first = "from", second = "to")                       // from &lt;= to
 * &#64;Ordered(first = "startAt", second = "endAt", strict = true)  // startAt &lt; endAt
 * </pre>
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Repeatable(Ordered.List.class)
@Constraint(validatedBy = OrderedValidator.class)
public @interface Ordered {

    /** 앞에 와야 하는 필드의 이름 */
    String first();

    /** 뒤에 와야 하는 필드의 이름 */
    String second();

    /** true이면 두 값이 같은 것도 허용하지 않는다. */
    boolean strict() default false;

    String message() default "{first} and {second} are out of order";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};

    /** 한 클래스에 여러 번 붙일 때 쓰인다. */
    @Target(ElementType.TYPE)
    @Retention(RetentionPolicy.RUNTIME)
    @interface List {
        Ordered[] value();
    }
}
