package com.example.lms.security;

import java.util.List;
import java.util.function.Supplier;
import java.util.stream.Stream;

import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * 시스템 계정으로 실행한다. 사용자의 요청이 아니라 시스템이 수행하는 처리(배치, 이벤트 처리)가 Service를 부를 때 쓴다.
 *
 * <p>실행하는 동안 현재 사용자는 시스템 계정({@link SystemAccount})이다. 계정의 역할과 권한을 사용자의 요청과 같이 DB에서 읽어 인증
 * 정보에 담으므로, 시스템이 부른 Service에도 {@link RequirePermission}과 데이터 접근 판단이 그대로 적용된다. 시스템만 할 수 있는
 * 처리({@link RequireSystem})를 위해 {@link SystemAccount#AUTHORITY}를 더한다. 끝나면 이전의 인증 정보로 되돌린다. 사용자의 요청
 * 안에서 실행해도 되고, 이미 시스템 계정으로 실행하는 중에 다시 실행해도 된다.
 */
@Component
@RequiredArgsConstructor
public class SystemRunner {

    private final CurrentUserLoader currentUserLoader;

    public void run(Runnable task) {
        call(() -> {
            task.run();
            return null;
        });
    }

    /** 시스템 계정으로 실행하고 결과를 반환한다. */
    public <T> T call(Supplier<T> task) {
        //1. 시스템 계정 조회
        CurrentUser systemAccount = currentUserLoader.loadCurrentUser(SystemAccount.ID);
        if (systemAccount == null) {
            throw new IllegalStateException("시스템 계정이 없거나 비활성이다. id=" + SystemAccount.ID);
        }

        //2. 인증 정보를 시스템 계정으로 변경해 실행하고 되돌림
        SecurityContext previous = SecurityContextHolder.getContext();
        SecurityContext system = SecurityContextHolder.createEmptyContext();
        system.setAuthentication(new SystemAuthentication(systemAccount));
        SecurityContextHolder.setContext(system);
        try {
            return task.get();
        } finally {
            SecurityContextHolder.setContext(previous);
        }
    }

    /** 시스템 계정의 권한에 {@link SystemAccount#AUTHORITY}를 더한 인증 정보 */
    static class SystemAuthentication extends AbstractAuthenticationToken {

        private final CurrentUser systemAccount;

        SystemAuthentication(CurrentUser systemAccount) {
            super(authoritiesOf(systemAccount));
            this.systemAccount = systemAccount;
            setAuthenticated(true);
        }

        private static List<SimpleGrantedAuthority> authoritiesOf(CurrentUser systemAccount) {
            return Stream.concat(Stream.of(SystemAccount.AUTHORITY), systemAccount.permissions().stream())
                    .map(SimpleGrantedAuthority::new)
                    .toList();
        }

        @Override
        public Object getCredentials() {
            return "";
        }

        @Override
        public Object getPrincipal() {
            return systemAccount;
        }
    }
}
