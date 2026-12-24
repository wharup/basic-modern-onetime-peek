package com.example.lms.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import com.example.lms.common.error.ApiException;
import com.example.lms.common.error.CommonErrorCode;

/** 권한을 모든 역할의 권한을 합쳐서 판단하는지 확인한다. 데이터 접근 범위는 기능마다 Service 테스트가 확인한다. */
class PermissionCheckerTest {

    private static final UUID CURRENT_USER_ID = UUID.fromString("019b0000-0000-7000-8000-000000000001");

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void 권한은_모든_역할의_권한을_합쳐서_판단한다() {
        //1. 역할마다 권한이 다른 사용자로 로그인
        login(Map.of(Roles.LEARNER, Set.of("notice:read"), Roles.COURSE_OPERATOR, Set.of("notice:create")));

        //2. 어느 역할의 권한이든 있고, 없는 권한은 없는지 확인
        assertThat(PermissionChecker.hasPermission("notice:read")).isTrue();
        assertThat(PermissionChecker.hasPermission("notice:create")).isTrue();
        assertThat(PermissionChecker.hasPermission("notice:archive")).isFalse();
    }

    @Test
    void 권한이_없으면_403이고_필요한_권한을_포함한다() {
        //1. 조회 권한만 있는 사용자로 로그인
        login(Map.of(Roles.LEARNER, Set.of("notice:read")));

        //2. 있는 권한은 통과하는지 확인
        PermissionChecker.requirePermission("notice:read");

        //3. 없는 권한은 403이고 필요한 권한이 details에 있는지 확인
        assertThatThrownBy(() -> PermissionChecker.requirePermission("notice:create"))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(e.getCode()).isEqualTo(CommonErrorCode.COMMON_FORBIDDEN);
                    assertThat(e.getDetails()).containsEntry("permission", "notice:create");
                });
    }

    @Test
    void 인증되지_않았으면_401이다() {
        //1. 인증되지 않은 상태로 권한을 물으면 401인지 확인
        assertThatThrownBy(() -> PermissionChecker.hasPermission("notice:read"))
                .isInstanceOfSatisfying(ApiException.class,
                        e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED));
    }

    private static void login(Map<String, Set<String>> permissionsByRole) {
        CurrentUser user = new CurrentUser(CURRENT_USER_ID, "tester", List.of(), new LinkedHashMap<>(permissionsByRole));
        SecurityContextHolder.getContext()
                .setAuthentication(new UsernamePasswordAuthenticationToken(user, null, List.of()));
    }
}
