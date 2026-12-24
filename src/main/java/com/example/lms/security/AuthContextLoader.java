package com.example.lms.security;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;


/** 토큰의 사용자 ID로 사용자, 역할, 권한을 DB에서 읽어 인증 객체를 생성한다. */
@Component
public class AuthContextLoader {

    public CurrentUser load(UUID userId) {
        CurrentUser user = UserContextUtil.loadCurrentUser(userId);
        if (user == null) {
            throw new InvalidBearerTokenException("사용할 수 없는 계정입니다.");
        }
        return user;
    }

    public AbstractAuthenticationToken authenticate(Jwt jwt) {
        UUID userId;
        try {
            userId = UUID.fromString(jwt.getSubject());
        } catch (RuntimeException e) {
            throw new InvalidBearerTokenException("토큰의 사용자 정보가 올바르지 않습니다.");
        }
        return authenticationOf(load(userId));
    }

    /** 사용자의 권한을 스프링 시큐리티의 권한(authority)으로 담은 인증 객체를 생성한다. */
    public static AbstractAuthenticationToken authenticationOf(CurrentUser user) {
        return new CurrentUserAuthentication(user);
    }

    static class CurrentUserAuthentication extends AbstractAuthenticationToken {

        private final CurrentUser user;

        CurrentUserAuthentication(CurrentUser user) {
            super(user.permissions().stream().map(SimpleGrantedAuthority::new).toList());
            this.user = user;
            setAuthenticated(true);
        }

        @Override
        public Object getCredentials() {
            return "";
        }

        @Override
        public Object getPrincipal() {
            return user;
        }
    }
}
