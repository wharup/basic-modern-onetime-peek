package com.example.lms.classes.service;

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
import com.example.lms.classes.repository.ClassMapper;
import com.example.lms.classes.repository.dto.ClassStaffRole;

import jakarta.validation.ConstraintViolationException;

/**
 * 다른 모듈이 차수의 담당자에 대해 묻는 판단을 확인한다. 매퍼는 목으로 대체하고 검증은 실제로 동작한다({@link ServiceTestConfig}). 매퍼의
 * SQL은 {@code ClassMapperTest}가 확인한다.
 */
@SpringJUnitConfig({ServiceTestConfig.class, ClassChecker.class})
class ClassCheckerTest {

    private static final UUID KIM = UUID.fromString("019b0000-0000-7000-8000-000000000002");
    private static final UUID LEE = UUID.fromString("019b0000-0000-7000-8000-000000000003");

    @Autowired
    private ClassChecker classChecker;

    @MockitoBean
    private ClassMapper classMapper;

    @Test
    void 차수나_사용자의_ID가_null이면_입력_오류를_반환한다() {
        //1. ID에 null을 넘기면 그 파라미터의 입력 오류를 반환하는지 확인
        assertInvalid(() -> classChecker.isOperator(null, KIM), "isOperator.classId");
        assertInvalid(() -> classChecker.isOperator(UUID.randomUUID(), null), "isOperator.userId");
        assertInvalid(() -> classChecker.isInstructor(null, KIM), "isInstructor.classId");
        assertInvalid(() -> classChecker.isInstructor(UUID.randomUUID(), null), "isInstructor.userId");
        assertInvalid(() -> classChecker.isStaff(null, KIM), "isStaff.classId");
        assertInvalid(() -> classChecker.isStaff(UUID.randomUUID(), null), "isStaff.userId");
    }

    @Nested
    @DisplayName("담당자 판단")
    class Staff {

        @Test
        void 담당자인지는_그_사용자가_지정된_자리만으로_판단한다() {
            //1. KIM이 운영자로 지정된 차수와 강사로 지정된 차수 준비
            UUID operating = UUID.randomUUID();
            UUID teaching = UUID.randomUUID();
            when(classMapper.existsStaff(operating, KIM, ClassStaffRole.OPERATOR)).thenReturn(true);
            when(classMapper.existsStaff(teaching, KIM, ClassStaffRole.INSTRUCTOR)).thenReturn(true);

            //2. 운영자와 강사를 자리별로 판단하는지 확인
            assertThat(classChecker.isOperator(operating, KIM)).isTrue();
            assertThat(classChecker.isInstructor(operating, KIM)).isFalse();
            assertThat(classChecker.isOperator(teaching, KIM)).isFalse();
            assertThat(classChecker.isInstructor(teaching, KIM)).isTrue();

            //3. 담당자는 어느 자리든 지정되어 있으면 참인지 확인
            assertThat(classChecker.isStaff(operating, KIM)).isTrue();
            assertThat(classChecker.isStaff(teaching, KIM)).isTrue();

            //4. 지정되지 않은 사용자와 없는 차수는 거짓인지 확인
            assertThat(classChecker.isOperator(operating, LEE)).isFalse();
            assertThat(classChecker.isInstructor(teaching, LEE)).isFalse();
            assertThat(classChecker.isStaff(operating, LEE)).isFalse();
            assertThat(classChecker.isStaff(UUID.randomUUID(), KIM)).isFalse();
        }
    }

    private static void assertInvalid(ThrowingCallable call, String... paths) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ConstraintViolationException.class,
                e -> assertThat(e.getConstraintViolations()).extracting(v -> v.getPropertyPath().toString())
                        .containsExactlyInAnyOrder(paths));
    }
}
