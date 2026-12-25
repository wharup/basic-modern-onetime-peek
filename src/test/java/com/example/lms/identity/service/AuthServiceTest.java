package com.example.lms.identity.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.Mockito.when;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import com.example.lms.ServiceTestConfig;
import com.example.lms.common.error.ApiException;
import com.example.lms.common.error.CommonErrorCode;
import com.example.lms.common.util.UuidV7;
import com.example.lms.identity.repository.UserMapper;
import com.example.lms.identity.repository.dto.UserEntity;
import com.example.lms.identity.repository.dto.UserRolePermissionEntity;
import com.example.lms.identity.repository.dto.UserStatus;
import com.example.lms.identity.service.dto.AuthContextResponse;
import com.example.lms.identity.service.dto.AuthContextResponse.CurrentRole;
import com.example.lms.identity.service.dto.LoginRequest;
import com.example.lms.identity.service.dto.LoginResponse;
import com.example.lms.security.AuthContextLoader;
import com.example.lms.security.CurrentUser;
import com.example.lms.security.CurrentUser.RoleInfo;
import com.example.lms.security.JwtService;
import com.example.lms.security.Roles;
import com.example.lms.security.SystemAccount;

import jakarta.validation.ConstraintViolationException;

/**
 * 로그인, 내 권한 조회, 토큰으로 온 요청의 인증 정보 조회를 확인한다. 매퍼는 목으로 대체하고 비밀번호의 해시와 토큰의 발급은 실제
 * 구현을 사용한다. 토큰으로 요청했을 때의 동작은 {@code AuthE2ETest}가 확인한다.
 */
@SpringJUnitConfig({ServiceTestConfig.class, AuthService.class, AuthServiceTest.Config.class})
class AuthServiceTest {

    @TestConfiguration
    static class Config {

        @Bean
        PasswordEncoder passwordEncoder() {
            return new BCryptPasswordEncoder(4);
        }

        @Bean
        JwtService jwtService() {
            return new JwtService("signing-key-only-for-auth-service-test", 10);
        }
    }

    private static final String EMAIL = "hong@example.com";
    private static final String PASSWORD = "initial-pw-1";

    @Autowired
    private AuthService authService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtService jwtService;

    @MockitoBean
    private UserMapper userMapper;

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Nested
    @DisplayName("로그인")
    class Login {

        @Test
        void 이메일과_비밀번호가_일치하면_토큰을_발급한다() {
            //1. 활성 사용자 준비
            UserEntity user = user(UserStatus.ACTIVE);

            //2. 인증되지 않은 상태로 로그인
            LoginResponse response = authService.login(loginRequest(EMAIL, PASSWORD));

            //3. 그 사용자의 토큰, 토큰의 종류, 만료까지의 초가 담겼는지 확인
            assertThat(jwtService.decoder().decode(response.getAccessToken()).getSubject())
                    .isEqualTo(user.getId().toString());
            assertThat(response.getTokenType()).isEqualTo("Bearer");
            assertThat(response.getExpiresInSec()).isEqualTo(600);
        }

        @Test
        void 이메일의_대소문자가_달라도_로그인한다() {
            //1. 소문자 이메일로 저장된 활성 사용자 준비
            UserEntity user = user(UserStatus.ACTIVE);

            //2. 대문자로 적은 이메일로 로그인하면 그 사용자의 토큰을 발급하는지 확인
            LoginResponse response = authService.login(loginRequest(EMAIL.toUpperCase(Locale.ROOT), PASSWORD));
            assertThat(jwtService.decoder().decode(response.getAccessToken()).getSubject())
                    .isEqualTo(user.getId().toString());
        }

        /** 응답으로 계정의 존재 여부가 드러나지 않게 이유와 관계없이 같은 오류이다. */
        @Test
        void 없는_이메일이거나_비밀번호가_일치하지_않거나_비활성_사용자이면_같은_401이다() {
            //1. 없는 이메일이면 401인지 확인
            assertUnauthenticated(() -> authService.login(loginRequest("none@example.com", PASSWORD)));

            //2. 비밀번호가 일치하지 않으면 401인지 확인
            // 72바이트를 초과하는 비밀번호로 로그인해도 서버 오류가 아니라 401이다
            user(UserStatus.ACTIVE);
            assertUnauthenticated(() -> authService.login(loginRequest(EMAIL, "wrong-password")));
            assertUnauthenticated(() -> authService.login(loginRequest(EMAIL, "가".repeat(100))));

            //3. 비활성 사용자이면 비밀번호가 일치해도 401인지 확인
            user(UserStatus.INACTIVE);
            assertUnauthenticated(() -> authService.login(loginRequest(EMAIL, PASSWORD)));
        }

        @Test
        void 시스템_계정으로는_로그인할_수_없다() {
            //1. 비밀번호가 일치하는 활성 계정이어도 시스템 계정이면 로그인에 실패했을 때와 같은 401인지 확인
            user(UserStatus.ACTIVE).setId(SystemAccount.ID);
            assertUnauthenticated(() -> authService.login(loginRequest(EMAIL, PASSWORD)));
        }

        @Test
        void 이메일이나_비밀번호가_누락된_경우_오류를_반환한다() {
            //1. 둘 다 누락된 경우 필드마다 입력 오류를 반환하는지 확인
            assertInvalid(() -> authService.login(new LoginRequest()), "login.request.email",
                    "login.request.password");
        }

        private static LoginRequest loginRequest(String email, String password) {
            LoginRequest request = new LoginRequest();
            request.setEmail(email);
            request.setPassword(password);
            return request;
        }
    }

    @Nested
    @DisplayName("내 권한 조회")
    class GetContext {

        @Test
        void 현재_사용자의_정보와_역할과_합친_권한이_조회된다() {
            //1. 두 역할이 같은 권한을 하나씩 가진 사용자로 로그인
            RoleInfo learner = new RoleInfo(UUID.randomUUID(), Roles.LEARNER, "학습자");
            RoleInfo manager = new RoleInfo(UUID.randomUUID(), Roles.NOTICE_MANAGER, "공지 관리자");
            Map<String, Set<String>> permissionsByRole = new LinkedHashMap<>();
            permissionsByRole.put(Roles.LEARNER, Set.of("notice:read", "class:read"));
            permissionsByRole.put(Roles.NOTICE_MANAGER, Set.of("notice:read", "notice:create"));
            CurrentUser currentUser = login(List.of(learner, manager), permissionsByRole);

            //2. 조회
            AuthContextResponse response = authService.getContext();

            //3. 사용자와 역할이 담겼는지 확인
            assertThat(response.getUserId()).isEqualTo(currentUser.getId());
            assertThat(response.getName()).isEqualTo("홍길동");
            assertThat(response.getRoles()).extracting(CurrentRole::getId, CurrentRole::getCode, CurrentRole::getName)
                    .containsExactly(tuple(learner.getId(), Roles.LEARNER, "학습자"),
                            tuple(manager.getId(), Roles.NOTICE_MANAGER, "공지 관리자"));

            //4. 두 역할의 권한이 중복 없이 합쳐졌는지 확인
            assertThat(response.getPermissions()).containsExactlyInAnyOrder("class:read", "notice:create",
                    "notice:read");
        }

        @Test
        void 역할이_없는_사용자는_역할과_권한이_빈_목록이다() {
            //1. 역할이 없는 사용자로 로그인
            login(List.of(), Map.of());

            //2. 역할과 권한이 빈 목록인지 확인
            AuthContextResponse response = authService.getContext();
            assertThat(response.getRoles()).isEmpty();
            assertThat(response.getPermissions()).isEmpty();
        }

        @Test
        void 권한이_없는_역할도_역할_목록에_조회된다() {
            //1. 권한이 없는 역할만 가진 사용자로 로그인
            login(List.of(new RoleInfo(UUID.randomUUID(), "CONTENT_VIEWER", "콘텐츠 담당자")),
                    Map.of("CONTENT_VIEWER", Set.of()));

            //2. 역할은 있고 권한은 빈 목록인지 확인
            AuthContextResponse response = authService.getContext();
            assertThat(response.getRoles()).extracting(CurrentRole::getCode).containsExactly("CONTENT_VIEWER");
            assertThat(response.getPermissions()).isEmpty();
        }

        @Test
        void 인증되지_않은_요청은_401이다() {
            //1. 인증되지 않은 상태로 조회하면 401인지 확인
            assertUnauthenticated(() -> authService.getContext());
        }

        private static CurrentUser login(List<RoleInfo> roles, Map<String, Set<String>> permissionsByRole) {
            CurrentUser user = new CurrentUser(UUID.randomUUID(), "홍길동", roles, permissionsByRole);
            SecurityContextHolder.getContext().setAuthentication(AuthContextLoader.authenticationOf(user));
            return user;
        }
    }

    @Nested
    @DisplayName("인증 정보 조회")
    class LoadCurrentUser {

        @Test
        void 사용자를_역할과_역할별_권한과_함께_조회한다() {
            //1. 권한이 둘인 역할과 권한이 없는 역할을 가진 사용자 준비
            UserEntity user = user(UserStatus.ACTIVE);
            UUID managerId = UUID.randomUUID();
            UUID viewerId = UUID.randomUUID();
            when(userMapper.selectRolePermissionsByUserId(user.getId())).thenReturn(List.of(
                    rolePermission(viewerId, "CONTENT_VIEWER", null),
                    rolePermission(managerId, Roles.NOTICE_MANAGER, "notice:read"),
                    rolePermission(managerId, Roles.NOTICE_MANAGER, "notice:create")));

            //2. 인증되지 않은 상태로 조회
            CurrentUser currentUser = authService.loadCurrentUser(user.getId());

            //3. 사용자와 역할이 중복 없이 담겼는지 확인
            assertThat(currentUser.getId()).isEqualTo(user.getId());
            assertThat(currentUser.getName()).isEqualTo("홍길동");
            assertThat(currentUser.getRoles()).extracting(RoleInfo::getId, RoleInfo::getCode)
                    .containsExactly(tuple(viewerId, "CONTENT_VIEWER"), tuple(managerId, Roles.NOTICE_MANAGER));

            //4. 역할마다 자기 권한이 담겼는지 확인. 권한이 없는 역할도 가진 역할이다
            assertThat(currentUser.getPermissionsByRole()).containsOnly(
                    Map.entry("CONTENT_VIEWER", Set.of()),
                    Map.entry(Roles.NOTICE_MANAGER, Set.of("notice:read", "notice:create")));
            assertThat(currentUser.hasRole("CONTENT_VIEWER")).isTrue();
        }

        @Test
        void 역할이_없는_사용자도_조회한다() {
            //1. 역할이 없는 활성 사용자를 조회하면 역할과 권한이 비어 있는지 확인
            CurrentUser currentUser = authService.loadCurrentUser(user(UserStatus.ACTIVE).getId());
            assertThat(currentUser.getRoles()).isEmpty();
            assertThat(currentUser.permissions()).isEmpty();
        }

        @Test
        void 없는_사용자이거나_비활성_사용자이면_null이다() {
            //1. 없는 사용자와 비활성 사용자를 조회하면 null인지 확인
            assertThat(authService.loadCurrentUser(UUID.randomUUID())).isNull();
            assertThat(authService.loadCurrentUser(user(UserStatus.INACTIVE).getId())).isNull();
        }

        @Test
        void 사용자_ID가_null이면_입력_오류를_반환한다() {
            //1. null을 넘기면 입력 오류를 반환하는지 확인
            assertInvalid(() -> authService.loadCurrentUser(null), "loadCurrentUser.userId");
        }

        private static UserRolePermissionEntity rolePermission(UUID roleId, String roleCode, String permission) {
            UserRolePermissionEntity rolePermission = new UserRolePermissionEntity();
            rolePermission.setRoleId(roleId);
            rolePermission.setRoleCode(roleCode);
            rolePermission.setRoleName(roleCode + "의 이름");
            rolePermission.setPermission(permission);
            return rolePermission;
        }
    }

    private static void assertUnauthenticated(ThrowingCallable call) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ApiException.class, e -> {
            assertThat(e.getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED);
            assertThat(e.getCode()).isEqualTo(CommonErrorCode.COMMON_UNAUTHENTICATED);
            assertThat(e.getDetails()).isEmpty();
        });
    }

    private static void assertInvalid(ThrowingCallable call, String... paths) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ConstraintViolationException.class,
                e -> assertThat(e.getConstraintViolations()).extracting(v -> v.getPropertyPath().toString())
                        .containsExactlyInAnyOrder(paths));
    }

    /** 매퍼가 이메일과 ID로 반환할 사용자 */
    private UserEntity user(UserStatus status) {
        UserEntity user = new UserEntity();
        user.setId(UuidV7.next());
        user.setEmail(EMAIL);
        user.setPasswordHash(passwordEncoder.encode(PASSWORD));
        user.setName("홍길동");
        user.setStatus(status);
        when(userMapper.selectByEmail(EMAIL)).thenReturn(user);
        when(userMapper.selectById(user.getId())).thenReturn(user);
        return user;
    }
}
