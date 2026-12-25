package com.example.lms.security;

import java.util.List;
import java.util.function.Supplier;

import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * 시스템 처리의 실행. 사용자의 요청이 아니라 시스템이 수행하는 처리(배치, 이벤트 처리)를 SYSTEM 주체로 실행한다.
 *
 * <p>실행하는 동안 현재 스레드의 인증을 SYSTEM 주체로 변경하고 끝나면 원래대로 되돌린다. SYSTEM 주체는
 * {@link RequireSystem}만 통과하고 {@link RequirePermission}은 통과하지 못한다. 현재 사용자가 아니므로
 * {@link UserContextUtil#getCurrentUser()}는 401이다. 빈이 아니며 static 메서드로 쓴다.
 */
public final class SystemContextUtil {

    /** SYSTEM 주체가 가진 단 하나의 권한. 권한 코드(resource:action)와 겹치지 않는다. */
    public static final String AUTHORITY = "SYSTEM";

    private SystemContextUtil() {
    }

    public static void runAsSystem(Runnable task) {
        callAsSystem(() -> {
            task.run();
            return null;
        });
    }

    /** SYSTEM 주체로 실행하고 결과를 반환한다. 이미 SYSTEM 주체로 실행 중일 때 다시 불러도 된다. */
    public static <T> T callAsSystem(Supplier<T> task) {
        SecurityContext previous = SecurityContextHolder.getContext();
        SecurityContext system = SecurityContextHolder.createEmptyContext();
        system.setAuthentication(new SystemAuthentication());
        SecurityContextHolder.setContext(system);
        try {
            return task.get();
        } finally {
            SecurityContextHolder.setContext(previous);
        }
    }

    static class SystemAuthentication extends AbstractAuthenticationToken {

        SystemAuthentication() {
            super(List.of(new SimpleGrantedAuthority(AUTHORITY)));
            setAuthenticated(true);
        }

        @Override
        public Object getCredentials() {
            return "";
        }

        @Override
        public Object getPrincipal() {
            return AUTHORITY;
        }
    }
}
