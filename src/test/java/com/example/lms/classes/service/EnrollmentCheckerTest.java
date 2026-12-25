package com.example.lms.classes.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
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
import com.example.lms.classes.repository.EnrollmentMapper;
import com.example.lms.classes.repository.dto.ClassEntity;
import com.example.lms.classes.repository.dto.EnrollmentEntity;
import com.example.lms.classes.repository.dto.EnrollmentStatus;
import com.example.lms.common.util.UuidV7;

import jakarta.validation.ConstraintViolationException;

/**
 * 다른 모듈이 수강에 대해 묻는 판단을 확인한다. 매퍼는 목으로 대체하고 검증은 실제로 동작한다({@link ServiceTestConfig}). 매퍼의
 * SQL은 {@code EnrollmentMapperTest}가 확인한다.
 */
@SpringJUnitConfig({ServiceTestConfig.class, EnrollmentChecker.class})
class EnrollmentCheckerTest {

    private static final UUID KIM = UUID.fromString("019b0000-0000-7000-8000-000000000002");
    private static final UUID LEE = UUID.fromString("019b0000-0000-7000-8000-000000000003");

    @Autowired
    private EnrollmentChecker enrollmentChecker;

    @MockitoBean
    private EnrollmentMapper enrollmentMapper;

    @MockitoBean
    private ClassMapper classMapper;

    @Test
    void ID가_null이면_입력_오류를_반환한다() {
        //1. ID에 null을 넘기면 그 파라미터의 입력 오류를 반환하는지 확인
        UUID id = UUID.randomUUID();
        assertInvalid(() -> enrollmentChecker.isEnrolled(null, null), "isEnrolled.classId", "isEnrolled.userId");
        assertInvalid(() -> enrollmentChecker.isOwnEnrolled(null, null, null), "isOwnEnrolled.enrollmentId",
                "isOwnEnrolled.userId", "isOwnEnrolled.classId");
        assertInvalid(() -> enrollmentChecker.isOwner(id, null), "isOwner.userId");
        assertInvalid(() -> enrollmentChecker.isOwner(null, id), "isOwner.enrollmentId");
        assertInvalid(() -> enrollmentChecker.isProgressSatisfied(null), "isProgressSatisfied.enrollmentId");
    }

    @Nested
    @DisplayName("수강 판단")
    class Judgment {

        @Test
        void 수강_중인지는_그_차수에_수강_중인_건이_있는지로_판단한다() {
            //1. KIM이 수강 중인 차수 준비
            UUID classId = UUID.randomUUID();
            when(enrollmentMapper.existsByStatuses(classId, KIM, List.of(EnrollmentStatus.ENROLLED)))
                    .thenReturn(true);

            //2. 그 사용자와 그 차수만 참인지 확인
            assertThat(enrollmentChecker.isEnrolled(classId, KIM)).isTrue();
            assertThat(enrollmentChecker.isEnrolled(classId, LEE)).isFalse();
            assertThat(enrollmentChecker.isEnrolled(UUID.randomUUID(), KIM)).isFalse();
        }

        @Test
        void 자기_수강_건인지는_사용자와_차수와_수강_중인_상태가_모두_맞아야_한다() {
            //1. KIM의 수강 중인 건 준비
            EnrollmentEntity enrolled = enrollment(KIM, EnrollmentStatus.ENROLLED);
            UUID classId = enrolled.getClassId();

            //2. 모두 맞으면 참이고 하나라도 다르면 거짓인지 확인
            assertThat(enrollmentChecker.isOwnEnrolled(enrolled.getId(), KIM, classId)).isTrue();
            assertThat(enrollmentChecker.isOwnEnrolled(enrolled.getId(), LEE, classId)).isFalse();
            assertThat(enrollmentChecker.isOwnEnrolled(enrolled.getId(), KIM, UUID.randomUUID())).isFalse();
            assertThat(enrollmentChecker.isOwnEnrolled(UUID.randomUUID(), KIM, classId)).isFalse();

            //3. 수강 중이 아닌 상태는 모두 거짓인지 확인
            for (EnrollmentStatus status : EnrollmentStatus.values()) {
                if (status != EnrollmentStatus.ENROLLED) {
                    EnrollmentEntity other = enrollment(KIM, status);
                    assertThat(enrollmentChecker.isOwnEnrolled(other.getId(), KIM, other.getClassId())).isFalse();
                }
            }
        }

        @Test
        void 수강_건의_본인인지는_상태와_상관없이_판단한다() {
            //1. KIM의 취소된 수강 건은 KIM만 참인지 확인
            UUID canceled = enrollment(KIM, EnrollmentStatus.CANCELED).getId();
            assertThat(enrollmentChecker.isOwner(canceled, KIM)).isTrue();
            assertThat(enrollmentChecker.isOwner(canceled, LEE)).isFalse();

            //2. 없는 수강 건은 거짓인지 확인
            assertThat(enrollmentChecker.isOwner(UUID.randomUUID(), KIM)).isFalse();
        }
    }

    @Nested
    @DisplayName("수료 판정의 진도 조건")
    class IsProgressSatisfied {

        @Test
        void 진도율이_수료_최소_진도율_이상이면_진도를_충족한다() {
            //1. 최소 진도율이 80%인 차수의 수강 건 준비
            EnrollmentEntity enrolled = enrollment(KIM, EnrollmentStatus.ENROLLED);

            //2. 80%부터 충족하는지 확인
            enrolled.setProgressRate(new BigDecimal("79.99"));
            assertThat(enrollmentChecker.isProgressSatisfied(enrolled.getId())).isFalse();
            enrolled.setProgressRate(new BigDecimal("80.00"));
            assertThat(enrollmentChecker.isProgressSatisfied(enrolled.getId())).isTrue();
            enrolled.setProgressRate(new BigDecimal("100.00"));
            assertThat(enrollmentChecker.isProgressSatisfied(enrolled.getId())).isTrue();
        }

        @Test
        void 수강_중이_아니거나_없는_수강_건은_진도를_충족하지_않는다() {
            //1. 진도율이 100%여도 수강 중이 아니면 거짓인지 확인
            EnrollmentEntity expired = enrollment(KIM, EnrollmentStatus.EXPIRED);
            expired.setProgressRate(new BigDecimal("100.00"));
            assertThat(enrollmentChecker.isProgressSatisfied(expired.getId())).isFalse();

            //2. 없는 수강 건도 거짓인지 확인
            assertThat(enrollmentChecker.isProgressSatisfied(UUID.randomUUID())).isFalse();
        }
    }

    private static void assertInvalid(ThrowingCallable call, String... paths) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ConstraintViolationException.class,
                e -> assertThat(e.getConstraintViolations()).extracting(v -> v.getPropertyPath().toString())
                        .containsExactlyInAnyOrder(paths));
    }

    /** 수료 최소 진도율이 80%인 새 차수의 수강 건을 준비한다. */
    private EnrollmentEntity enrollment(UUID userId, EnrollmentStatus status) {
        ClassEntity courseClass = new ClassEntity();
        courseClass.setId(UuidV7.next());
        courseClass.setMinProgressRate(new BigDecimal("80.00"));
        when(classMapper.selectById(courseClass.getId())).thenReturn(courseClass);
        EnrollmentEntity enrollment = new EnrollmentEntity();
        enrollment.setId(UuidV7.next());
        enrollment.setUserId(userId);
        enrollment.setClassId(courseClass.getId());
        enrollment.setStatus(status);
        enrollment.setProgressRate(new BigDecimal("0.00"));
        when(enrollmentMapper.selectById(enrollment.getId())).thenReturn(enrollment);
        return enrollment;
    }
}
