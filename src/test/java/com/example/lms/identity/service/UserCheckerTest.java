package com.example.lms.identity.service;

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
import com.example.lms.identity.repository.UserMapper;
import com.example.lms.security.Roles;

import jakarta.validation.ConstraintViolationException;

/**
 * 다른 모듈이 사용자에 대해 묻는 판단을 확인한다. 매퍼는 목으로 대체하고 검증은 실제로 동작한다({@link ServiceTestConfig}). 매퍼의
 * SQL은 {@code UserMapperTest}가 확인한다.
 */
@SpringJUnitConfig({ServiceTestConfig.class, UserChecker.class})
class UserCheckerTest {

    @Autowired
    private UserChecker userChecker;

    @MockitoBean
    private UserMapper userMapper;

    @Nested
    @DisplayName("담당자로 지정할 수 있는 사용자 확인")
    class IsAssignable {

        @Test
        void 그_역할을_가진_활성_사용자인지_반환한다() {
            //1. 운영자 역할을 가진 활성 사용자 준비
            UUID userId = UUID.randomUUID();
            when(userMapper.existsActiveByRole(userId, Roles.COURSE_OPERATOR)).thenReturn(true);

            //2. 그 사용자의 그 역할만 true인지 확인
            assertThat(userChecker.isAssignable(userId, Roles.COURSE_OPERATOR)).isTrue();
            assertThat(userChecker.isAssignable(userId, Roles.COURSE_INSTRUCTOR)).isFalse();
            assertThat(userChecker.isAssignable(UUID.randomUUID(), Roles.COURSE_OPERATOR)).isFalse();
        }

        @Test
        void 사용자_ID나_역할_코드가_null이면_입력_오류를_반환한다() {
            //1. null을 넘기면 그 파라미터의 입력 오류를 반환하는지 확인
            assertInvalid(() -> userChecker.isAssignable(null, Roles.COURSE_OPERATOR), "isAssignable.userId");
            assertInvalid(() -> userChecker.isAssignable(UUID.randomUUID(), null), "isAssignable.roleCode");
        }
    }

    private static void assertInvalid(ThrowingCallable call, String... paths) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ConstraintViolationException.class,
                e -> assertThat(e.getConstraintViolations()).extracting(v -> v.getPropertyPath().toString())
                        .containsExactlyInAnyOrder(paths));
    }
}
