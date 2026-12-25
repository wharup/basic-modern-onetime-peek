package com.example.lms.identity.seed;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.example.lms.identity.repository.RoleMapper;
import com.example.lms.identity.repository.UserMapper;
import com.example.lms.identity.repository.dto.RoleEntity;
import com.example.lms.identity.repository.dto.UserEntity;
import com.example.lms.identity.repository.dto.UserRoleEntity;
import com.example.lms.identity.repository.dto.UserStatus;
import com.example.lms.security.SystemAccount;

import lombok.RequiredArgsConstructor;

/**
 * 시스템 계정의 저장. 서버가 시작할 때 시스템 계정({@link SystemAccount})이 없으면 저장하고, 계정이 가져야 할 역할 가운데 아직
 * 부여하지 않은 것을 부여한다. 배치와 이벤트 처리가 이 계정으로 실행되므로 예시 데이터를 저장하는 {@link DataSeeder}와 달리 항상
 * 실행한다. 역할이 아직 없으면 계정만 저장하고 역할은 다음에 시작할 때 부여한다. 시작 시점에는 현재 사용자가 없으므로 Service가
 * 아니라 매퍼를 직접 쓴다.
 */
@Component
@Order(SystemAccountInitializer.ORDER)
@RequiredArgsConstructor
public class SystemAccountInitializer implements ApplicationRunner {

    static final int ORDER = DataSeeder.ORDER + 1;

    /** 어떤 비밀번호의 해시도 아닌 값. 시스템 계정으로는 로그인할 수 없다. */
    private static final String NO_PASSWORD_HASH = "!";

    private final UserMapper userMapper;
    private final RoleMapper roleMapper;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        Instant now = Instant.now();

        //1. 계정이 없으면 저장
        if (userMapper.selectById(SystemAccount.ID) == null) {
            insertAccount(now);
        }

        //2. 부여하지 않은 역할 부여
        Set<UUID> grantedRoleIds = userMapper.selectRolesByUserId(SystemAccount.ID).stream()
                .map(UserRoleEntity::getRoleId)
                .collect(Collectors.toSet());
        for (String roleCode : SystemAccount.ROLES) {
            RoleEntity role = roleMapper.selectByCode(roleCode);
            if (role != null && !grantedRoleIds.contains(role.getId())) {
                insertRole(role.getId(), now);
            }
        }
    }

    private void insertAccount(Instant now) {
        UserEntity user = new UserEntity();
        user.setId(SystemAccount.ID);
        user.setEmail(SystemAccount.EMAIL);
        user.setPasswordHash(NO_PASSWORD_HASH);
        user.setName(SystemAccount.NAME);
        user.setStatus(UserStatus.ACTIVE);
        user.setCreatedAt(now);
        user.setUpdatedAt(now);
        userMapper.insert(user);
    }

    /** 시스템이 부여한 역할이므로 부여자는 없다. */
    private void insertRole(UUID roleId, Instant now) {
        UserRoleEntity userRole = new UserRoleEntity();
        userRole.setUserId(SystemAccount.ID);
        userRole.setRoleId(roleId);
        userRole.setGrantedAt(now);
        userMapper.insertRole(userRole);
    }
}
