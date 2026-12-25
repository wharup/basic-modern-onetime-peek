package com.example.lms.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import com.example.lms.common.error.ApiException;

class SystemContextUtilTest {

    @AfterEach
    void 인증_정보를_제거한다() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void 실행하는_동안만_SYSTEM_주체이고_끝나면_원래_사용자로_돌아온다() {
        //1. 사용자로 로그인
        CurrentUser user = login();

        //2. SYSTEM 주체로 실행하는 동안의 권한 조회
        List<String> authorities = SystemContextUtil.callAsSystem(SystemContextUtilTest::currentAuthorities);

        //3. 실행 중에는 SYSTEM 권한 하나뿐이고, 끝난 뒤에는 원래 사용자이다
        assertThat(authorities).containsExactly(SystemContextUtil.AUTHORITY);
        assertThat(UserContextUtil.getCurrentUser()).isSameAs(user);
    }

    @Test
    void SYSTEM_주체로_실행하는_동안에는_현재_사용자가_없다() {
        //1. 사용자로 로그인
        login();

        //2. SYSTEM 주체로 실행하는 동안 현재 사용자를 읽으면 오류이다
        assertThatThrownBy(() -> SystemContextUtil.runAsSystem(UserContextUtil::getCurrentUser))
                .isInstanceOf(ApiException.class);
    }

    @Test
    void 실행_중에_예외가_발생해도_원래_사용자로_돌아온다() {
        //1. 사용자로 로그인
        CurrentUser user = login();

        //2. SYSTEM 주체로 실행하다가 예외 발생
        assertThatThrownBy(() -> SystemContextUtil.runAsSystem(() -> {
            throw new IllegalStateException("실패");
        })).isInstanceOf(IllegalStateException.class);

        //3. 원래 사용자이다
        assertThat(UserContextUtil.getCurrentUser()).isSameAs(user);
    }

    @Test
    void SYSTEM_주체로_실행하는_중에_다시_실행해도_바깥의_실행은_SYSTEM_주체로_남는다() {
        //1. SYSTEM 주체로 실행하는 중에 한 번 더 실행한 뒤의 권한 조회
        List<String> authorities = SystemContextUtil.callAsSystem(() -> {
            SystemContextUtil.runAsSystem(() -> {
            });
            return currentAuthorities();
        });

        //2. 안쪽 실행이 끝나도 바깥은 SYSTEM 주체이다
        assertThat(authorities).containsExactly(SystemContextUtil.AUTHORITY);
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
