package com.example.lms.security;

import java.util.UUID;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import com.example.lms.common.error.ApiException;

/**
 * API를 요청한 사용자와 사용자 정보의 조회. 인증 정보(스프링 시큐리티)에서 현재 사용자를 꺼내고, 다른 모듈이 사용자 정보를
 * 다룰 때 쓰는 조회(인증 정보 적재)를 함께 둔다. 누구인지만 제공하며, 그 사용자가 무엇을 할 수 있는지는
 * {@link PermissionChecker}와 각 모듈의 {@code {Entity}AccessChecker}가 판단한다. 화면이 전달한 시간대 같은 요청의 상태는
 * {@link com.example.lms.common.web.RequestContextUtil}가 제공한다. 빈이 아니며 static 메서드로 쓴다.
 */
public final class UserContextUtil {

    private UserContextUtil() {
    }

    /** 현재 요청의 사용자. 인증되지 않았으면 401이다. 요청 밖(배치 등)에서 부르면 사용자가 없으므로 401이다. */
    public static CurrentUser getCurrentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof CurrentUser user) {
            return user;
        }
        throw ApiException.unauthenticated();
    }

    public static UUID getCurrentUserId() {
        return getCurrentUser().getId();
    }

    // ---------- 사용자 정보 조회 ----------

    /** 인증에 쓰는 현재 사용자 정보(역할, 역할별 권한 포함). 없거나 비활성 사용자면 null */
    public static CurrentUser loadCurrentUser(UUID userId) {
        return null;
    }
}
