package com.example.lms.learning.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import java.util.UUID;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import com.example.lms.ServiceTestConfig;
import com.example.lms.learning.repository.ExamMapper;

import jakarta.validation.ConstraintViolationException;

/**
 * 다른 모듈이 시험에 대해 묻는 판단을 확인한다. 매퍼는 목으로 대체하고 검증은 실제로 동작한다({@link ServiceTestConfig}). 매퍼의
 * SQL은 {@code ExamMapperTest}가 확인한다.
 */
@SpringJUnitConfig({ServiceTestConfig.class, ExamChecker.class})
class ExamCheckerTest {

    @Autowired
    private ExamChecker examChecker;

    @MockitoBean
    private ExamMapper examMapper;

    @Nested
    @DisplayName("수료 판정의 시험 조건")
    class IsRequiredAllPassed {

        @Test
        void 합격하지_않은_필수_시험이_없으면_충족하고_있으면_충족하지_않는다() {
            //1. 합격하지 않은 필수 시험이 있는 수강 건 준비
            UUID enrollmentId = UUID.randomUUID();
            when(examMapper.existsRequiredNotPassed(enrollmentId)).thenReturn(true);

            //2. 그 수강 건은 충족하지 않고 다른 수강 건은 충족하는지 확인
            assertThat(examChecker.isRequiredAllPassed(enrollmentId)).isFalse();
            assertThat(examChecker.isRequiredAllPassed(UUID.randomUUID())).isTrue();
        }

        @Test
        void 수강_건_ID가_null이면_입력_오류를_반환한다() {
            //1. null을 넘기면 입력 오류를 반환하는지 확인
            assertInvalid(() -> examChecker.isRequiredAllPassed(null), "isRequiredAllPassed.enrollmentId");
        }
    }

    private static void assertInvalid(ThrowingCallable call, String... paths) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ConstraintViolationException.class,
                e -> assertThat(e.getConstraintViolations()).extracting(v -> v.getPropertyPath().toString())
                        .containsExactlyInAnyOrder(paths));
    }
}
