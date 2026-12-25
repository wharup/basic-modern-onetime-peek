package com.example.lms.classes.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import com.example.lms.ServiceTestConfig;
import com.example.lms.classes.common.ClassPermissions;
import com.example.lms.classes.repository.ClassMapper;
import com.example.lms.classes.repository.EnrollmentMapper;
import com.example.lms.classes.repository.LessonMapper;
import com.example.lms.classes.repository.dto.ClassStaffRole;
import com.example.lms.common.error.ApiException;
import com.example.lms.common.error.CommonErrorCode;
import com.example.lms.course.service.CourseService;
import com.example.lms.identity.service.UserService;
import com.example.lms.security.AuthContextLoader;
import com.example.lms.security.CurrentUser;
import com.example.lms.security.Roles;

import jakarta.validation.ConstraintViolationException;

/** 그 사용자가 차수의 운영자인지 답하는 기능을 확인한다. */
@SpringJUnitConfig({ServiceTestConfig.class, ClassService.class, ClassAccessChecker.class})
class ClassServiceTest {

    private static final UUID USER_ID = UUID.fromString("019b0000-0000-7000-8000-000000000001");
    private static final UUID OTHER = UUID.fromString("019b0000-0000-7000-8000-000000000002");

    @Autowired
    private ClassService classService;

    @MockitoBean
    private ClassMapper classMapper;

    @MockitoBean
    private LessonMapper lessonMapper;

    @MockitoBean
    private EnrollmentMapper enrollmentMapper;

    @MockitoBean
    private CourseService courseService;

    @MockitoBean
    private UserService userService;

    @BeforeEach
    void 차수를_조회할_권한이_있다() {
        login(Set.of(ClassPermissions.READ));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void 운영자인지는_그_사용자의_지정만으로_판단한다() {
        //1. 운영자로 지정된 차수와 강사로 지정된 차수 준비
        // 현재 사용자나 역할, 권한과 상관없이 받은 사용자가 그 차수의 운영자로 지정되어 있는지만 확인한다
        UUID operating = UUID.randomUUID();
        UUID teaching = UUID.randomUUID();
        when(classMapper.existsStaff(operating, USER_ID, ClassStaffRole.OPERATOR)).thenReturn(true);
        when(classMapper.existsStaff(teaching, USER_ID, ClassStaffRole.INSTRUCTOR)).thenReturn(true);

        //2. 운영자로 지정된 사용자와 차수만 true인지 확인
        assertThat(classService.isOperator(operating, USER_ID)).isTrue();
        // 다른 사용자, 강사로만 지정된 차수, 없는 차수는 운영자가 아니다
        assertThat(classService.isOperator(operating, OTHER)).isFalse();
        assertThat(classService.isOperator(teaching, USER_ID)).isFalse();
        assertThat(classService.isOperator(UUID.randomUUID(), USER_ID)).isFalse();
    }

    @Test
    void 차수와_사용자의_ID가_null이면_입력_오류를_반환한다() {
        //1. ID에 null을 넘기면 그 파라미터의 입력 오류를 반환하는지 확인
        assertInvalid(() -> classService.isOperator(null, USER_ID), "isOperator.classId");
        assertInvalid(() -> classService.isOperator(UUID.randomUUID(), null), "isOperator.userId");
    }

    @Test
    void 차수_조회_권한이_없으면_403이다() {
        //1. 권한이 없는 사용자로 로그인
        login(Set.of());

        //2. 운영자인지 물으면 403이고 필요한 권한을 포함하는지 확인
        assertThatThrownBy(() -> classService.isOperator(UUID.randomUUID(), USER_ID))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(e.getCode()).isEqualTo(CommonErrorCode.COMMON_FORBIDDEN);
                    assertThat(e.getDetails()).containsEntry("permission", ClassPermissions.READ);
                });
    }

    private static void assertInvalid(ThrowingCallable call, String path) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ConstraintViolationException.class,
                e -> assertThat(e.getConstraintViolations()).extracting(v -> v.getPropertyPath().toString())
                        .containsExactly(path));
    }

    private static void login(Set<String> permissions) {
        CurrentUser user = new CurrentUser(USER_ID, "tester", List.of(), Map.of(Roles.COURSE_OPERATOR, permissions));
        SecurityContextHolder.getContext().setAuthentication(AuthContextLoader.authenticationOf(user));
    }
}
