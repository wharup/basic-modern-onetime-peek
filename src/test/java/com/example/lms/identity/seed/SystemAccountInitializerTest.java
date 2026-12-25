package com.example.lms.identity.seed;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.mybatis.spring.annotation.MapperScan;
import org.mybatis.spring.boot.test.autoconfigure.MybatisTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.context.annotation.Import;

import com.example.lms.common.util.UuidV7;
import com.example.lms.identity.repository.RoleMapper;
import com.example.lms.identity.repository.UserMapper;
import com.example.lms.identity.repository.dto.RoleEntity;
import com.example.lms.identity.repository.dto.UserEntity;
import com.example.lms.identity.repository.dto.UserQueryCriteria;
import com.example.lms.identity.repository.dto.UserRoleEntity;
import com.example.lms.identity.repository.dto.UserStatus;
import com.example.lms.security.Roles;
import com.example.lms.security.SystemAccount;

/**
 * 시스템 계정의 저장을 H2에서 확인한다. 시드를 끈 채 시작하므로 시작할 때는 역할이 없다. 역할은 테스트가 저장하고, 테스트가 끝나면
 * 되돌린다.
 */
@MybatisTest(properties = { "spring.test.database.replace=none", "app.seed.enabled=false",
        "spring.datasource.url=jdbc:h2:mem:lms-system-account-init;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1" })
class SystemAccountInitializerTest {

    @SpringBootConfiguration
    @EnableAutoConfiguration
    @MapperScan(basePackageClasses = UserMapper.class)
    @Import(SystemAccountInitializer.class)
    static class Config {
    }

    @Autowired
    SystemAccountInitializer initializer;
    @Autowired
    UserMapper userMapper;
    @Autowired
    RoleMapper roleMapper;

    @Test
    void 역할이_없어도_시작할_때_시스템_계정을_저장한다() {
        //1. 시작한 직후에 활성인 시스템 계정이 있는지 확인
        UserEntity account = userMapper.selectById(SystemAccount.ID);
        assertThat(account.getEmail()).isEqualTo(SystemAccount.EMAIL);
        assertThat(account.getName()).isEqualTo(SystemAccount.NAME);
        assertThat(account.getStatus()).isEqualTo(UserStatus.ACTIVE);

        //2. 역할이 없으므로 부여한 역할도 없는지 확인
        assertThat(userMapper.selectRolesByUserId(SystemAccount.ID)).isEmpty();
    }

    @Test
    void 역할이_저장된_뒤에_실행하면_전체_범위_역할만_부여한다() {
        //1. 전체 범위 역할 넷과 그 밖의 역할 저장
        SystemAccount.ROLES.forEach(this::insertRole);
        insertRole(Roles.SYSTEM_ADMIN);
        insertRole(Roles.COURSE_OPERATOR);

        //2. 실행
        initializer.run(null);

        //3. 전체 범위 역할 넷만 부여자 없이 부여했는지 확인
        List<UserRoleEntity> granted = userMapper.selectRolesByUserId(SystemAccount.ID);
        assertThat(granted).extracting(UserRoleEntity::getRoleCode)
                .containsExactlyInAnyOrderElementsOf(SystemAccount.ROLES);
        assertThat(granted).extracting(UserRoleEntity::getGrantedBy).containsOnlyNulls();
    }

    @Test
    void 다시_실행해도_계정과_역할을_중복해_저장하지_않는다() {
        //1. 역할을 저장하고 두 번 실행
        SystemAccount.ROLES.forEach(this::insertRole);
        initializer.run(null);
        initializer.run(null);

        //2. 계정은 하나이고 역할은 넷인지 확인
        assertThat(userMapper.selectCount(new UserQueryCriteria())).isEqualTo(1);
        assertThat(userMapper.selectRolesByUserId(SystemAccount.ID)).hasSize(SystemAccount.ROLES.size());
    }

    private void insertRole(String code) {
        Instant now = Instant.now();
        RoleEntity role = new RoleEntity();
        role.setId(UuidV7.next());
        role.setCode(code);
        role.setName(code);
        role.setSystem(true);
        role.setCreatedAt(now);
        role.setUpdatedAt(now);
        roleMapper.insert(role);
    }
}
