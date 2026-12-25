package com.example.lms.identity.common;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

import com.example.lms.identity.common.PermissionCatalog.RoleDefinition;
import com.example.lms.security.Roles;

/** 코드로 정의한 권한과 기본 역할이 API 정의서 6.3, 6.4와 일치하는지 확인한다. DB에 저장하는 일은 {@code DataSeederTest}가 확인한다. */
class PermissionCatalogTest {

    @Test
    void 권한은_89개이고_중복되지_않는다() {
        //1. 권한의 수와 중복 여부, resource:action 형식인지 확인
        assertThat(PermissionCatalog.PERMISSIONS).hasSize(89).doesNotHaveDuplicates()
                .allMatch(code -> code.matches("[a-z_]+:[a-z_]+"));
    }

    @Test
    void 기본_역할은_아홉이고_역할마다_정해진_수의_권한을_부여한다() {
        //1. 역할마다 중복되지 않는 권한의 수 확인
        Map<String, Integer> counts = PermissionCatalog.ROLES.stream()
                .collect(Collectors.toMap(RoleDefinition::getCode, role -> Set.copyOf(role.getPermissions()).size()));
        assertThat(counts).containsExactlyInAnyOrderEntriesOf(Map.of(Roles.LEARNER, 20, Roles.SYSTEM_ADMIN, 13,
                Roles.COURSE_DEVELOPER, 10, Roles.COURSE_DEV_MANAGER, 13, Roles.COURSE_MANAGER, 18,
                Roles.COURSE_OPERATOR, 44, Roles.COURSE_INSTRUCTOR, 17, Roles.NOTICE_MANAGER, 6,
                Roles.SURVEY_MANAGER, 6));
    }

    @Test
    void 역할이_부여하는_권한은_모두_정의된_권한이고_모든_권한은_어느_역할엔가_있다() {
        //1. 모든 역할의 권한을 합치면 권한 전체와 같은지 확인
        Set<String> granted = PermissionCatalog.ROLES.stream()
                .flatMap(role -> role.getPermissions().stream())
                .collect(Collectors.toSet());
        assertThat(granted).isEqualTo(new HashSet<>(PermissionCatalog.PERMISSIONS));
    }

    @Test
    void 사용자와_역할을_관리하는_권한은_시스템_관리자만_가진다() {
        //1. 시스템 관리자가 사용자와 역할을 관리하는 권한만 가지는지 확인
        List<String> systemPermissions = PermissionCatalog.PERMISSIONS.stream()
                .filter(code -> List.of("user", "role", "user_role").contains(code.split(":")[0]))
                .toList();
        assertThat(PermissionCatalog.SYSTEM_ADMIN_PERMISSIONS).containsExactlyInAnyOrderElementsOf(systemPermissions);

        //2. 다른 역할에는 그 권한이 없는지 확인
        assertThat(PermissionCatalog.ROLES).filteredOn(role -> !role.getCode().equals(Roles.SYSTEM_ADMIN))
                .allSatisfy(role -> assertThat(role.getPermissions()).doesNotContainAnyElementsOf(systemPermissions));
    }
}
