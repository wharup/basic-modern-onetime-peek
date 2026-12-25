package com.example.lms.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import com.example.lms.security.CurrentUser.RoleInfo;

/** 시스템 계정으로 실행하는 동안의 인증 정보를 확인한다. 계정의 조회는 DB 없이 대신한다. */
class SystemRunnerTest {

    private final CurrentUser systemAccount = new CurrentUser(SystemAccount.ID, SystemAccount.NAME,
            List.of(new RoleInfo(UUID.randomUUID(), Roles.NOTICE_MANAGER, "공지 관리자")),
            Map.of(Roles.NOTICE_MANAGER, Set.of(Permissions.NOTICE_READ, Permissions.NOTICE_CREATE)));

    private final SystemRunner systemRunner = new SystemRunner(
            userId -> SystemAccount.isSystemAccount(userId) ? systemAccount : null);

    @AfterEach
    void 인증_정보를_제거한다() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void 실행하는_동안_현재_사용자는_시스템_계정이고_끝나면_원래_사용자로_돌아온다() {
        //1. 사용자로 로그인
        CurrentUser user = login();

        //2. 시스템 계정으로 실행하는 동안의 현재 사용자 조회
        CurrentUser during = systemRunner.call(UserContextUtil::getCurrentUser);

        //3. 실행 중에는 시스템 계정이고, 끝난 뒤에는 원래 사용자이다
        assertThat(during).isSameAs(systemAccount);
        assertThat(UserContextUtil.getCurrentUser()).isSameAs(user);
    }

    @Test
    void 실행하는_동안의_권한은_시스템_계정의_권한과_시스템만_가지는_권한이다() {
        //1. 시스템 계정으로 실행하는 동안의 권한 조회
        List<String> authorities = systemRunner.call(SystemRunnerTest::currentAuthorities);

        //2. 계정의 역할이 가진 권한과 시스템만 가지는 권한인지 확인
        assertThat(authorities).containsExactlyInAnyOrder(SystemAccount.AUTHORITY, Permissions.NOTICE_READ,
                Permissions.NOTICE_CREATE);
    }

    @Test
    void 실행_중에_예외가_발생해도_원래_사용자로_돌아온다() {
        //1. 사용자로 로그인
        CurrentUser user = login();

        //2. 시스템 계정으로 실행하다가 예외 발생
        assertThatThrownBy(() -> systemRunner.run(() -> {
            throw new IllegalStateException("실패");
        })).isInstanceOf(IllegalStateException.class);

        //3. 원래 사용자이다
        assertThat(UserContextUtil.getCurrentUser()).isSameAs(user);
    }

    @Test
    void 시스템_계정으로_실행하는_중에_다시_실행해도_바깥의_실행은_시스템_계정으로_남는다() {
        //1. 시스템 계정으로 실행하는 중에 한 번 더 실행한 뒤의 현재 사용자 조회
        CurrentUser outer = systemRunner.call(() -> {
            systemRunner.run(() -> {
            });
            return UserContextUtil.getCurrentUser();
        });

        //2. 안쪽 실행이 끝나도 바깥은 시스템 계정이다
        assertThat(outer).isSameAs(systemAccount);
    }

    @Test
    void 시스템_계정을_조회할_수_없으면_실행하지_않는다() {
        //1. 시스템 계정이 없거나 비활성이어서 조회되지 않는 상태 준비
        SystemRunner withoutAccount = new SystemRunner(userId -> null);
        AtomicBoolean executed = new AtomicBoolean();

        //2. 실행하면 예외가 발생하고 넘긴 처리는 실행하지 않았는지 확인
        assertThatThrownBy(() -> withoutAccount.run(() -> executed.set(true)))
                .isInstanceOf(IllegalStateException.class);
        assertThat(executed).isFalse();
    }

    private static CurrentUser login() {
        CurrentUser user = new CurrentUser(UUID.randomUUID(), "홍길동", List.of(), Map.of());
        SecurityContextHolder.getContext().setAuthentication(AuthContextLoader.authenticationOf(user));
        return user;
    }

    private static List<String> currentAuthorities() {
        return SecurityContextHolder.getContext().getAuthentication().getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .toList();
    }
}
