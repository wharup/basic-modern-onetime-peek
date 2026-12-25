package com.example.lms.identity.seed;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.mybatis.spring.annotation.MapperScan;
import org.mybatis.spring.boot.test.autoconfigure.MybatisTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.example.lms.common.paging.PageQuery;
import com.example.lms.common.util.UuidV7;
import com.example.lms.identity.common.PermissionCatalog;
import com.example.lms.identity.common.PermissionCatalog.RoleDefinition;
import com.example.lms.identity.repository.RoleMapper;
import com.example.lms.identity.repository.UserMapper;
import com.example.lms.identity.repository.dto.PermissionEntity;
import com.example.lms.identity.repository.dto.RoleEntity;
import com.example.lms.identity.repository.dto.RoleQueryCriteria;
import com.example.lms.identity.repository.dto.UserEntity;
import com.example.lms.identity.repository.dto.UserQueryCriteria;
import com.example.lms.identity.repository.dto.UserRoleEntity;
import com.example.lms.identity.service.dto.UserSort;
import com.example.lms.security.Permissions;
import com.example.lms.security.Roles;

/**
 * 기본 데이터의 저장을 H2에서 확인한다. 시드를 끈 채 시작해 빈 DB에서 직접 실행한다. 권한과 역할의 정의가 명세와 일치하는지는
 * {@code PermissionCatalogTest}가 확인한다.
 */
@MybatisTest(properties = { "spring.test.database.replace=none", "app.seed.enabled=false",
        "spring.datasource.url=jdbc:h2:mem:lms-seeder;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1" })
class DataSeederTest {

    @SpringBootConfiguration
    @EnableAutoConfiguration
    @MapperScan(basePackageClasses = UserMapper.class)
    @Import(DataSeeder.class)
    static class Config {

        @Bean
        PasswordEncoder passwordEncoder() {
            return new BCryptPasswordEncoder(4);
        }
    }

    private static final String PASSWORD = "seed-password-for-test";

    @Autowired
    UserMapper userMapper;
    @Autowired
    RoleMapper roleMapper;
    @Autowired
    PasswordEncoder passwordEncoder;

    @Test
    void 시드를_끄면_시작할_때_아무것도_저장하지_않는다() {
        //1. 시드를 끈 채 시작한 DB에 역할, 권한, 사용자가 없는지 확인
        assertThat(roleMapper.selectCount(new RoleQueryCriteria())).isZero();
        assertThat(roleMapper.selectPermissionList()).isEmpty();
        assertThat(userMapper.selectCount(new UserQueryCriteria())).isZero();
    }

    @Test
    void 빈_DB에_권한과_기본_역할을_저장한다() {
        //1. 시드 실행
        seed();

        //2. 정의한 권한이 모두 저장되었는지 확인
        assertThat(roleMapper.selectPermissionList()).extracting(PermissionEntity::getCode)
                .containsExactlyInAnyOrderElementsOf(Permissions.ALL);

        //3. 정의한 역할이 시스템 역할로, 정의한 권한과 함께 저장되었는지 확인
        assertThat(roleMapper.selectCount(new RoleQueryCriteria())).isEqualTo(PermissionCatalog.ROLES.size());
        for (RoleDefinition definition : PermissionCatalog.ROLES) {
            RoleEntity role = roleMapper.selectByCode(definition.getCode());
            assertThat(role.isSystem()).isTrue();
            assertThat(role.getName()).isEqualTo(definition.getName());
            assertThat(roleMapper.selectPermissionsByRoleId(role.getId())).extracting(PermissionEntity::getCode)
                    .containsExactlyInAnyOrderElementsOf(definition.getPermissions());
        }
    }

    @Test
    void 개발용_계정을_역할과_함께_저장한다() {
        //1. 시드 실행
        seed();

        //2. 계정마다 역할이 하나씩 부여되었는지 확인
        List<UserEntity> users = userMapper.selectList(criteria());
        assertThat(users)
                .extracting(UserEntity::getEmail, user -> userMapper.selectRolesByUserId(user.getId()).stream()
                        .map(UserRoleEntity::getRoleCode).toList())
                .containsExactlyInAnyOrder(tuple("admin@example.com", List.of(Roles.SYSTEM_ADMIN)),
                        tuple("devmanager@example.com", List.of(Roles.COURSE_DEV_MANAGER)),
                        tuple("developer@example.com", List.of(Roles.COURSE_DEVELOPER)),
                        tuple("manager@example.com", List.of(Roles.COURSE_MANAGER)),
                        tuple("operator@example.com", List.of(Roles.COURSE_OPERATOR)),
                        tuple("instructor@example.com", List.of(Roles.COURSE_INSTRUCTOR)),
                        tuple("notice@example.com", List.of(Roles.NOTICE_MANAGER)),
                        tuple("survey@example.com", List.of(Roles.SURVEY_MANAGER)),
                        tuple("learner1@example.com", List.of(Roles.LEARNER)),
                        tuple("learner2@example.com", List.of(Roles.LEARNER)));

        //3. 활성 상태이고 설정한 비밀번호의 해시를 저장했는지 확인
        assertThat(users).allMatch(UserEntity::isActive);
        assertThat(users).extracting(user -> userMapper.selectByEmail(user.getEmail()).getPasswordHash())
                .allMatch(passwordHash -> passwordEncoder.matches(PASSWORD, passwordHash));
    }

    @Test
    void 역할이_이미_있으면_아무것도_저장하지_않는다() {
        //1. 역할 하나만 있는 DB에서 시드 실행
        RoleEntity role = new RoleEntity();
        role.setId(UuidV7.next());
        role.setCode("CONTENT_VIEWER");
        role.setName("콘텐츠 담당자");
        role.setCreatedAt(Instant.now());
        role.setUpdatedAt(Instant.now());
        roleMapper.insert(role);
        seed();

        //2. 역할, 권한, 사용자가 추가되지 않았는지 확인
        assertThat(roleMapper.selectCount(new RoleQueryCriteria())).isEqualTo(1);
        assertThat(roleMapper.selectPermissionList()).isEmpty();
        assertThat(userMapper.selectCount(new UserQueryCriteria())).isZero();
    }

    private void seed() {
        new DataSeeder(roleMapper, userMapper, passwordEncoder, PASSWORD).run(null);
    }

    private static UserQueryCriteria criteria() {
        UserQueryCriteria criteria = new UserQueryCriteria();
        criteria.setPage(new PageQuery<>(0, 100, UserSort.CREATED_AT_DESC));
        return criteria;
    }
}
