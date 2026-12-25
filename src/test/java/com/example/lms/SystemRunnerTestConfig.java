package com.example.lms;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

import com.example.lms.identity.common.PermissionCatalog;
import com.example.lms.identity.common.PermissionCatalog.RoleDefinition;
import com.example.lms.security.CurrentUser;
import com.example.lms.security.CurrentUser.RoleInfo;
import com.example.lms.security.CurrentUserLoader;
import com.example.lms.security.SystemAccount;
import com.example.lms.security.SystemRunner;

/**
 * 시스템 계정으로 실행하는 테스트의 설정. {@link ServiceTestConfig}와 함께 쓴다. DB를 띄우지 않으므로 시스템 계정의 조회를 대신하며,
 * 시스템 계정은 가져야 할 역할과 기본 역할 정의에 있는 그 역할의 권한을 가진다.
 */
@TestConfiguration
@Import(SystemRunner.class)
public class SystemRunnerTestConfig {

    @Bean
    CurrentUserLoader systemAccountLoader() {
        return userId -> SystemAccount.isSystemAccount(userId) ? systemAccount() : null;
    }

    /** 가져야 할 역할을 모두 가진 시스템 계정 */
    public static CurrentUser systemAccount() {
        Map<String, Set<String>> permissionsByRole = new LinkedHashMap<>();
        for (RoleDefinition role : PermissionCatalog.ROLES) {
            if (SystemAccount.ROLES.contains(role.getCode())) {
                permissionsByRole.put(role.getCode(), Set.copyOf(role.getPermissions()));
            }
        }
        List<RoleInfo> roles = permissionsByRole.keySet().stream()
                .map(code -> new RoleInfo(UUID.randomUUID(), code, code))
                .toList();
        return new CurrentUser(SystemAccount.ID, SystemAccount.NAME, roles, permissionsByRole);
    }
}
