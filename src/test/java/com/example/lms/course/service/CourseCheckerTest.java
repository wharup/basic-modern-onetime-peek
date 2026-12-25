package com.example.lms.course.service;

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
import com.example.lms.course.repository.CourseMapper;

import jakarta.validation.ConstraintViolationException;

/**
 * 다른 모듈이 과정에 대해 묻는 판단을 확인한다. 매퍼는 목으로 대체하고 검증은 실제로 동작한다({@link ServiceTestConfig}). 매퍼의
 * SQL은 {@code CourseMapperTest}가 확인한다.
 */
@SpringJUnitConfig({ServiceTestConfig.class, CourseChecker.class})
class CourseCheckerTest {

    @Autowired
    private CourseChecker courseChecker;

    @MockitoBean
    private CourseMapper courseMapper;

    @Nested
    @DisplayName("과정 코드와 프로젝트의 등록 여부 확인")
    class Usage {

        @Test
        void 과정_코드를_쓰는_과정이_있는지_확인한다() {
            //1. 사용 중인 과정 코드 준비
            when(courseMapper.existsByCode("SPRING_BASIC")).thenReturn(true);

            //2. 그 코드만 사용 중인지 확인
            assertThat(courseChecker.isCodeUsed("SPRING_BASIC")).isTrue();
            assertThat(courseChecker.isCodeUsed("JAVA_BASIC")).isFalse();
        }

        @Test
        void 프로젝트로_등록한_과정이_있는지_확인한다() {
            //1. 과정을 등록한 프로젝트 준비
            UUID courseDevProjectId = UUID.randomUUID();
            when(courseMapper.existsBySourceProjectId(courseDevProjectId)).thenReturn(true);

            //2. 그 프로젝트만 등록되었는지 확인
            assertThat(courseChecker.isPublished(courseDevProjectId)).isTrue();
            assertThat(courseChecker.isPublished(UUID.randomUUID())).isFalse();
        }

        @Test
        void 과정_코드나_프로젝트_ID가_누락된_경우_오류를_반환한다() {
            //1. null이나 공백을 넘기면 입력 오류를 반환하는지 확인
            assertInvalid(() -> courseChecker.isCodeUsed(null), "isCodeUsed.code");
            assertInvalid(() -> courseChecker.isCodeUsed(" "), "isCodeUsed.code");
            assertInvalid(() -> courseChecker.isPublished(null), "isPublished.courseDevProjectId");
        }
    }

    private static void assertInvalid(ThrowingCallable call, String... paths) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ConstraintViolationException.class,
                e -> assertThat(e.getConstraintViolations()).extracting(v -> v.getPropertyPath().toString())
                        .containsExactlyInAnyOrder(paths));
    }
}
