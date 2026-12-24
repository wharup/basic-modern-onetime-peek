package com.example.lms.security;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.stream.Collectors;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 인증된 현재 사용자. 역할과 권한은 매 요청 DB에서 읽는다.
 *
 * @param permissionsByRole 역할 코드 → 그 역할이 부여하는 권한 코드(resource:action) 집합
 */
@Getter
@RequiredArgsConstructor
public class CurrentUser {

    private final UUID id;

    private final String name;

    private final List<RoleInfo> roles;

    private final Map<String, Set<String>> permissionsByRole;

    @Getter
    @RequiredArgsConstructor
    public static class RoleInfo {

        private final UUID id;

        private final String code;

        private final String name;
    }

    /** 보유한 모든 역할의 권한 합집합. */
    public Set<String> permissions() {
        return permissionsByRole.values().stream().flatMap(Set::stream).collect(Collectors.toCollection(TreeSet::new));
    }

    public boolean has(String permission) {
        return permissionsByRole.values().stream().anyMatch(s -> s.contains(permission));
    }

    public boolean hasRole(String roleCode) {
        return permissionsByRole.containsKey(roleCode);
    }
}
