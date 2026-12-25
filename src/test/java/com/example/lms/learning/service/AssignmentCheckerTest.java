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
import com.example.lms.learning.repository.AssignmentMapper;

import jakarta.validation.ConstraintViolationException;

/**
 * 다른 모듈이 과제에 대해 묻는 판단을 확인한다. 매퍼는 목으로 대체하고 검증은 실제로 동작한다({@link ServiceTestConfig}). 매퍼의
 * SQL은 {@code AssignmentMapperTest}가 확인한다.
 */
@SpringJUnitConfig({ServiceTestConfig.class, AssignmentChecker.class})
class AssignmentCheckerTest {

    @Autowired
    private AssignmentChecker assignmentChecker;

    @MockitoBean
    private AssignmentMapper assignmentMapper;

    @Nested
    @DisplayName("수료 판정의 과제 조건")
    class IsRequiredAllSubmitted {

        @Test
        void 제출하지_않은_필수_과제가_없어야_충족한다() {
            //1. 제출하지 않은 필수 과제가 있는 수강 건 준비
            UUID enrollmentId = UUID.randomUUID();
            when(assignmentMapper.existsRequiredNotSubmitted(enrollmentId)).thenReturn(true);

            //2. 그 수강 건은 충족하지 않고 다른 수강 건은 충족하는지 확인
            assertThat(assignmentChecker.isRequiredAllSubmitted(enrollmentId)).isFalse();
            assertThat(assignmentChecker.isRequiredAllSubmitted(UUID.randomUUID())).isTrue();
        }

        @Test
        void 수강_건_ID가_null이면_입력_오류를_반환한다() {
            //1. null을 넘기면 입력 오류를 반환하는지 확인
            assertInvalid(() -> assignmentChecker.isRequiredAllSubmitted(null), "isRequiredAllSubmitted.enrollmentId");
        }
    }

    private static void assertInvalid(ThrowingCallable call, String... paths) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ConstraintViolationException.class,
                e -> assertThat(e.getConstraintViolations()).extracting(v -> v.getPropertyPath().toString())
                        .containsExactlyInAnyOrder(paths));
    }
}
