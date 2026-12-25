package com.example.lms.identity.seed;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.example.lms.common.util.UuidV7;
import com.example.lms.identity.common.PermissionCatalog;
import com.example.lms.identity.common.PermissionCatalog.RoleDefinition;
import com.example.lms.identity.repository.RoleMapper;
import com.example.lms.identity.repository.UserMapper;
import com.example.lms.identity.repository.dto.PermissionEntity;
import com.example.lms.identity.repository.dto.RoleEntity;
import com.example.lms.identity.repository.dto.RolePermissionEntity;
import com.example.lms.identity.repository.dto.RoleQueryCriteria;
import com.example.lms.identity.repository.dto.UserEntity;
import com.example.lms.identity.repository.dto.UserRoleEntity;
import com.example.lms.identity.repository.dto.UserStatus;
import com.example.lms.security.Permissions;
import com.example.lms.security.Roles;

/**
 * 기본 데이터의 저장. 서버가 시작할 때 권한, 기본 역할, 개발용 계정을 저장한다. 역할이 하나라도 있으면 아무것도 저장하지 않는다.
 * {@code app.seed.enabled}가 true일 때만 실행한다. 시작 시점에는 현재 사용자가 없으므로 Service가 아니라 매퍼를 직접 쓴다.
 * 시스템 계정은 {@link SystemAccountInitializer}가 이 클래스 다음에 저장한다.
 */
@Component
@Order(DataSeeder.ORDER)
@ConditionalOnProperty(name = "app.seed.enabled", havingValue = "true")
public class DataSeeder implements ApplicationRunner {

    /** 시작할 때 실행하는 순서. 기본 역할이 있어야 시스템 계정에 역할을 부여할 수 있으므로 {@link SystemAccountInitializer}보다 앞이다. */
    static final int ORDER = 1;

    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);

    private final RoleMapper roleMapper;
    private final UserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final String password;

    public DataSeeder(RoleMapper roleMapper, UserMapper userMapper, PasswordEncoder passwordEncoder,
            @Value("${app.seed.password}") String password) {
        this.roleMapper = roleMapper;
        this.userMapper = userMapper;
        this.passwordEncoder = passwordEncoder;
        this.password = password;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        //1. 이미 저장했는지 확인
        if (roleMapper.selectCount(new RoleQueryCriteria()) > 0) {
            return;
        }

        //2. 권한 저장
        Map<String, UUID> permissionIds = insertPermissions();

        //3. 기본 역할 저장
        Map<String, UUID> roleIds = insertRoles(permissionIds);

        //4. 개발용 계정 저장. 역할마다 하나씩 두고 학습자는 둘을 둔다
        String passwordHash = passwordEncoder.encode(password);
        insertUser("admin@example.com", "시스템관리자", passwordHash, roleIds.get(Roles.SYSTEM_ADMIN));
        insertUser("devmanager@example.com", "개발관리자", passwordHash, roleIds.get(Roles.COURSE_DEV_MANAGER));
        insertUser("developer@example.com", "과정개발자", passwordHash, roleIds.get(Roles.COURSE_DEVELOPER));
        insertUser("manager@example.com", "총괄관리자", passwordHash, roleIds.get(Roles.COURSE_MANAGER));
        insertUser("operator@example.com", "운영자", passwordHash, roleIds.get(Roles.COURSE_OPERATOR));
        insertUser("instructor@example.com", "강사", passwordHash, roleIds.get(Roles.COURSE_INSTRUCTOR));
        insertUser("notice@example.com", "공지관리자", passwordHash, roleIds.get(Roles.NOTICE_MANAGER));
        insertUser("survey@example.com", "설문관리자", passwordHash, roleIds.get(Roles.SURVEY_MANAGER));
        insertUser("learner1@example.com", "학습자일", passwordHash, roleIds.get(Roles.LEARNER));
        insertUser("learner2@example.com", "학습자이", passwordHash, roleIds.get(Roles.LEARNER));

        log.info("기본 데이터를 저장했다. 권한 {}건, 역할 {}건", permissionIds.size(), roleIds.size());
    }

    /** @return 권한 코드 → 권한 ID */
    private Map<String, UUID> insertPermissions() {
        Map<String, UUID> permissionIds = new HashMap<>();
        for (String code : Permissions.ALL) {
            List<String> resourceAndAction = List.of(code.split(":"));
            PermissionEntity permission = new PermissionEntity();
            permission.setId(UuidV7.next());
            permission.setResource(resourceAndAction.get(0));
            permission.setAction(resourceAndAction.get(1));
            roleMapper.insertPermission(permission);
            permissionIds.put(code, permission.getId());
        }
        return permissionIds;
    }

    /** @return 역할 코드 → 역할 ID */
    private Map<String, UUID> insertRoles(Map<String, UUID> permissionIds) {
        Instant now = Instant.now();
        Map<String, UUID> roleIds = new HashMap<>();
        for (RoleDefinition definition : PermissionCatalog.ROLES) {
            RoleEntity role = new RoleEntity();
            role.setId(UuidV7.next());
            role.setCode(definition.getCode());
            role.setName(definition.getName());
            role.setDescription(definition.getDescription());
            role.setSystem(true);
            role.setCreatedAt(now);
            role.setUpdatedAt(now);
            roleMapper.insert(role);
            for (String permissionCode : definition.getPermissions()) {
                RolePermissionEntity rolePermission = new RolePermissionEntity();
                rolePermission.setRoleId(role.getId());
                rolePermission.setPermissionId(permissionIds.get(permissionCode));
                rolePermission.setCreatedAt(now);
                roleMapper.insertRolePermission(rolePermission);
            }
            roleIds.put(definition.getCode(), role.getId());
        }
        return roleIds;
    }

    private void insertUser(String email, String name, String passwordHash, UUID roleId) {
        Instant now = Instant.now();
        UserEntity user = new UserEntity();
        user.setId(UuidV7.next());
        user.setEmail(email);
        user.setPasswordHash(passwordHash);
        user.setName(name);
        user.setStatus(UserStatus.ACTIVE);
        user.setCreatedAt(now);
        user.setUpdatedAt(now);
        userMapper.insert(user);

        UserRoleEntity userRole = new UserRoleEntity();
        userRole.setUserId(user.getId());
        userRole.setRoleId(roleId);
        userRole.setGrantedAt(now);
        userMapper.insertRole(userRole);
    }
}
