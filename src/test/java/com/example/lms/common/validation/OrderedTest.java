package com.example.lms.common.validation;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import lombok.Getter;
import lombok.Setter;

/** {@link Ordered}의 동작을 확인한다. */
class OrderedTest {

    private static final Validator VALIDATOR = Validation.buildDefaultValidatorFactory().getValidator();

    @Getter
    @Setter
    @Ordered(first = "from", second = "to")
    @Ordered(first = "startAt", second = "endAt", strict = true)
    static class Sample {
        private LocalDate from;
        private LocalDate to;
        private Instant startAt;
        private Instant endAt;
    }

    @Test
    void 앞의_값이_더_크면_뒤_필드의_위반이다() {
        //1. 시작이 끝보다 늦은 기간 준비
        Sample sample = new Sample();
        sample.setFrom(LocalDate.parse("2026-03-02"));
        sample.setTo(LocalDate.parse("2026-03-01"));

        //2. 끝 필드의 위반 하나만 발생하는지 확인
        assertThat(VALIDATOR.validate(sample)).singleElement().satisfies(v -> {
            assertThat(v.getPropertyPath().toString()).isEqualTo("to");
            assertThat(v.getConstraintDescriptor().getAnnotation()).isInstanceOf(Ordered.class);
        });
    }

    @Test
    void 같은_값은_strict일_때만_위반이다() {
        //1. strict가 아니면 같은 값을 허용하는지 확인
        Sample sample = new Sample();
        sample.setFrom(LocalDate.parse("2026-03-01"));
        sample.setTo(LocalDate.parse("2026-03-01"));
        assertThat(VALIDATOR.validate(sample)).isEmpty();

        //2. strict이면 같은 값이 위반인지 확인
        // 오프셋이 달라도 같은 시각이면 같은 값이다.
        sample.setStartAt(Instant.parse("2026-03-10T09:00:00+09:00"));
        sample.setEndAt(Instant.parse("2026-03-10T00:00:00Z"));
        assertThat(VALIDATOR.validate(sample)).extracting(v -> v.getPropertyPath().toString()).containsExactly("endAt");

        //3. strict여도 끝이 더 늦으면 통과하는지 확인
        sample.setEndAt(Instant.parse("2026-03-10T00:00:01Z"));
        assertThat(VALIDATOR.validate(sample)).isEmpty();
    }

    @Test
    void 값이_하나라도_없으면_검사하지_않는다() {
        //1. 시작만 있는 기간과 끝만 있는 기간 준비
        Sample sample = new Sample();
        sample.setFrom(LocalDate.parse("2026-03-02"));
        sample.setEndAt(Instant.parse("2026-03-10T00:00:00Z"));

        //2. 위반이 없는지 확인
        assertThat(VALIDATOR.validate(sample)).isEmpty();
    }
}
