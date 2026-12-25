package com.example.lms.identity.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.boot.test.autoconfigure.MybatisTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.jdbc.core.JdbcTemplate;

import com.example.lms.common.paging.PageQuery;
import com.example.lms.common.util.UuidV7;
import com.example.lms.identity.repository.dto.PermissionEntity;
import com.example.lms.identity.repository.dto.RoleEntity;
import com.example.lms.identity.repository.dto.RolePermissionEntity;
import com.example.lms.identity.repository.dto.UserEntity;
import com.example.lms.identity.repository.dto.UserExportEntity;
import com.example.lms.identity.repository.dto.UserQueryCriteria;
import com.example.lms.identity.repository.dto.UserRoleEntity;
import com.example.lms.identity.repository.dto.UserRoleExportEntity;
import com.example.lms.identity.repository.dto.UserRolePermissionEntity;
import com.example.lms.identity.repository.dto.UserStatus;
import com.example.lms.identity.service.dto.UserSort;

/** {@link UserMapper}의 SQL을 메서드마다 H2에서 확인한다. 업무 규칙은 {@code UserServiceTest}가 확인한다. */
@MybatisTest(properties = { "spring.test.database.replace=none",
        "spring.datasource.url=jdbc:h2:mem:lms-user-mapper;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1" })
class UserMapperTest {

    @SpringBootConfiguration
    @EnableAutoConfiguration
    static class Config {
    }

    private static final Instant BASE = Instant.parse("2026-01-10T00:00:00Z");

    @Autowired
    UserMapper userMapper;
    @Autowired
    RoleMapper roleMapper;
    @Autowired
    JdbcTemplate jdbc;

    @BeforeEach
    void setUp() {
        jdbc.execute("SET REFERENTIAL_INTEGRITY FALSE");
    }

    // ---------- insert, selectById, selectByEmail ----------

    /** SELECT에서 컬럼을 빠뜨리면 오류 없이 값만 비므로, 모든 필드를 채워 넣고 그대로 조회되는지 확인한다. */
    @Test
    void selectByEmail은_모든_필드를_읽고_selectById와_selectList는_비밀번호_해시를_빼고_읽는다() {
        //1. 모든 필드를 기본값과 다르게 채운 사용자 저장
        UserEntity user = new UserEntity();
        user.setId(UuidV7.next());
        user.setEmail("hong@example.com");
        user.setPasswordHash("hash");
        user.setName("홍길동");
        user.setStatus(UserStatus.INACTIVE);
        user.setCreatedAt(BASE.plus(1, ChronoUnit.DAYS));
        user.setUpdatedAt(BASE.plus(2, ChronoUnit.DAYS));
        assertThat(userMapper.insert(user)).isEqualTo(1);

        //2. 이메일로 조회하면 비밀번호 해시까지 저장한 값과 같은지 확인
        assertThat(userMapper.selectByEmail("hong@example.com")).usingRecursiveComparison().isEqualTo(user);

        //3. ID로 조회하거나 목록을 조회하면 비밀번호 해시만 비어 있고 나머지는 저장한 값과 같은지 확인
        user.setPasswordHash(null);
        assertThat(userMapper.selectById(user.getId())).usingRecursiveComparison().isEqualTo(user);
        assertThat(userMapper.selectList(criteria(new PageQuery<>(0, 20, UserSort.CREATED_AT_DESC))))
                .singleElement().usingRecursiveComparison().isEqualTo(user);
    }

    @Test
    void selectById와_selectByEmail은_없는_사용자면_null이다() {
        //1. 없는 ID와 이메일을 조회하면 null인지 확인
        assertThat(userMapper.selectById(UUID.randomUUID())).isNull();
        assertThat(userMapper.selectByEmail("none@example.com")).isNull();
    }

    @Test
    void selectByEmail은_전체가_같은_이메일만_찾는다() {
        //1. 사용자 저장. 이메일은 Service가 소문자로 변환해 저장하고 조회한다
        UserEntity user = insert("홍길동", u -> u.setEmail("hong@example.com"));

        //2. 같은 이메일로 찾고, 대소문자가 다르거나 일부만 같으면 찾지 않는지 확인
        assertThat(userMapper.selectByEmail("hong@example.com").getId()).isEqualTo(user.getId());
        assertThat(userMapper.selectByEmail("HONG@example.com")).isNull();
        assertThat(userMapper.selectByEmail("hong@example")).isNull();
    }

    // ---------- update ----------

    @Test
    void update는_그_사용자의_이름과_상태와_수정_일시만_변경한다() {
        //1. 사용자 둘 저장
        UserEntity user = insert("홍길동", u -> { });
        UserEntity other = insert("김철수", u -> { });
        String email = user.getEmail();

        //2. 모든 값을 변경해 수정
        user.setName("바꾼 이름");
        user.setStatus(UserStatus.INACTIVE);
        user.setUpdatedAt(BASE.plus(1, ChronoUnit.DAYS));
        user.setEmail("changed@example.com");
        user.setPasswordHash("changed");
        assertThat(userMapper.update(user)).isEqualTo(1);

        //3. 이름, 상태, 수정 일시는 변경되고 이메일과 비밀번호 해시는 그대로인지 확인
        UserEntity updated = userMapper.selectByEmail(email);
        assertThat(updated.getId()).isEqualTo(user.getId());
        assertThat(updated.getName()).isEqualTo("바꾼 이름");
        assertThat(updated.getStatus()).isEqualTo(UserStatus.INACTIVE);
        assertThat(updated.getUpdatedAt()).isEqualTo(BASE.plus(1, ChronoUnit.DAYS));
        assertThat(updated.getPasswordHash()).isEqualTo("hash");

        //4. 다른 사용자는 그대로인지 확인
        assertThat(userMapper.selectByEmail(other.getEmail())).usingRecursiveComparison().isEqualTo(other);
    }

    // ---------- selectList, selectCount ----------

    @Test
    void selectList는_조건이_없으면_모든_사용자를_조회한다() {
        //1. 상태와 역할이 다른 사용자 저장
        insert("활성", u -> { });
        insert("비활성", u -> u.setStatus(UserStatus.INACTIVE));
        grant(insert("역할 있음", u -> { }), role("LEARNER"));

        //2. 모두 조회되는지 확인
        assertThat(names(criteria -> { })).containsExactlyInAnyOrder("활성", "비활성", "역할 있음");
    }

    @Test
    void selectList는_그_역할을_가진_사용자만_한_번씩_조회한다() {
        //1. 역할이 둘인 사용자, 다른 역할만 가진 사용자, 역할이 없는 사용자 저장
        RoleEntity learner = role("LEARNER");
        RoleEntity operator = role("COURSE_OPERATOR");
        UserEntity both = insert("둘 다", u -> { });
        grant(both, learner);
        grant(both, operator);
        grant(insert("학습자만", u -> { }), learner);
        insert("역할 없음", u -> { });

        //2. 그 역할을 가진 사용자만 조회되는지 확인
        assertThat(names(criteria -> criteria.setRoleId(operator.getId()))).containsExactly("둘 다");
        assertThat(names(criteria -> criteria.setRoleId(learner.getId()))).containsExactlyInAnyOrder("둘 다", "학습자만");
    }

    @Test
    void selectList는_상태가_같은_사용자만_조회한다() {
        //1. 상태마다 사용자 저장
        for (UserStatus status : UserStatus.values()) {
            insert(status.name(), u -> u.setStatus(status));
        }

        //2. 선택한 상태의 사용자만 조회되는지 확인
        assertThat(names(criteria -> criteria.setStatus(UserStatus.INACTIVE))).containsExactly("INACTIVE");
    }

    @Test
    void selectList는_앞뒤_공백과_대소문자를_무시하고_이름이나_이메일의_일부로_찾는다() {
        //1. 이름에만, 이메일에만 검색어가 있는 사용자와 없는 사용자 저장
        insert("Kim 철수", u -> u.setEmail("a@example.com"));
        insert("홍길동", u -> u.setEmail("KIM.hong@example.com"));
        insert("이영희", u -> u.setEmail("b@example.com"));

        //2. 이름이나 이메일에 검색어가 있는 사용자가 조회되는지 확인
        assertThat(names(criteria -> criteria.setKeyword("  kIM "))).containsExactlyInAnyOrder("Kim 철수", "홍길동");

        //3. 일치하는 사용자가 없으면 빈 목록인지 확인
        assertThat(names(criteria -> criteria.setKeyword("없는이름"))).isEmpty();
    }

    @Test
    void selectList는_검색어의_퍼센트와_밑줄을_그_문자로_찾는다() {
        //1. 퍼센트나 밑줄이 있는 이름과 이메일, 그 자리에 다른 문자가 있는 이름과 이메일 저장
        insert("할인 50% 담당", u -> u.setEmail("a_b@example.com"));
        insert("할인 500 담당", u -> u.setEmail("a-b@example.com"));

        //2. 퍼센트와 밑줄을 임의의 문자가 아니라 그 문자로 찾는지 확인
        assertThat(names(criteria -> criteria.setKeyword("50%"))).containsExactly("할인 50% 담당");
        assertThat(names(criteria -> criteria.setKeyword("a_b"))).containsExactly("할인 50% 담당");
    }

    @Test
    void selectList는_빈_검색어를_적용하지_않는다() {
        //1. 사용자 저장
        insert("홍길동", u -> { });

        //2. 공백뿐인 검색어로도 조회되는지 확인
        assertThat(names(criteria -> criteria.setKeyword("   "))).containsExactly("홍길동");
    }

    @Test
    void selectList는_여러_조건에_모두_일치하는_사용자만_조회한다() {
        //1. 하나의 조건씩 일치하지 않는 사용자와 모두 일치하는 사용자 저장
        RoleEntity operator = role("COURSE_OPERATOR");
        grant(insert("김운영", u -> { }), operator);
        grant(insert("김비활성", u -> u.setStatus(UserStatus.INACTIVE)), operator);
        grant(insert("이운영", u -> { }), operator);
        insert("김역할없음", u -> { });

        //2. 역할, 상태, 검색어에 모두 일치하는 사용자만 조회되는지 확인
        // 검색어의 조건(이름 또는 이메일)이 다른 조건과 AND로 묶이는지도 함께 확인한다
        assertThat(names(criteria -> {
            criteria.setRoleId(operator.getId());
            criteria.setStatus(UserStatus.ACTIVE);
            criteria.setKeyword("김");
        })).containsExactly("김운영");
    }

    @Test
    void selectList는_정렬_값대로_조회한다() {
        //1. 이름순과 생성순이 다른 사용자 저장
        insert("나", u -> u.setCreatedAt(BASE.plus(1, ChronoUnit.DAYS)));
        insert("다", u -> u.setCreatedAt(BASE.plus(2, ChronoUnit.DAYS)));
        insert("가", u -> u.setCreatedAt(BASE.plus(3, ChronoUnit.DAYS)));

        //2. 정렬 값마다 순서 확인
        assertThat(sortedNames(UserSort.CREATED_AT_DESC)).containsExactly("가", "다", "나");
        assertThat(sortedNames(UserSort.CREATED_AT_ASC)).containsExactly("나", "다", "가");
        assertThat(sortedNames(UserSort.NAME_ASC)).containsExactly("가", "나", "다");
        assertThat(sortedNames(UserSort.NAME_DESC)).containsExactly("다", "나", "가");
    }

    /** enum에 정렬을 추가하고 XML에 컬럼을 빠뜨리면 SQL 오류로 드러난다. */
    @Test
    void selectList와_selectExportList는_모든_정렬_값을_XML에서_처리한다() {
        //1. 정렬 값마다 조회해 SQL 오류가 없는지 확인
        for (UserSort sort : UserSort.values()) {
            userMapper.selectList(criteria(new PageQuery<>(0, 20, sort)));
            userMapper.selectExportList(criteria(new PageQuery<>(0, 20, sort)));
        }
    }

    @Test
    void selectList는_페이지만큼_건너뛰고_selectCount는_전체를_센다() {
        //1. 사용자 3명 저장
        insert("첫째", u -> u.setCreatedAt(BASE.plus(1, ChronoUnit.DAYS)));
        insert("둘째", u -> u.setCreatedAt(BASE.plus(2, ChronoUnit.DAYS)));
        insert("셋째", u -> u.setCreatedAt(BASE.plus(3, ChronoUnit.DAYS)));

        //2. 2건씩 나눈 두 번째 페이지에 남은 1건만 조회되는지 확인
        UserQueryCriteria secondPage = criteria(new PageQuery<>(1, 2, UserSort.CREATED_AT_DESC));
        assertThat(userMapper.selectList(secondPage)).extracting(UserEntity::getName).containsExactly("첫째");

        //3. 건수는 페이지와 무관하게 전체인지 확인
        assertThat(userMapper.selectCount(secondPage)).isEqualTo(3);
    }

    // ---------- selectExportList ----------

    @Test
    void selectExportList는_모든_필드를_가진_역할의_코드와_함께_읽는다() {
        //1. 역할이 둘인 사용자와 역할이 없는 사용자 저장
        UserEntity hong = insert("홍길동", u -> {
            u.setStatus(UserStatus.INACTIVE);
            u.setCreatedAt(BASE.plus(1, ChronoUnit.DAYS));
        });
        grant(hong, role("LEARNER"));
        grant(hong, role("COURSE_OPERATOR"));
        UserEntity kim = insert("김철수", u -> { });

        //2. 역할의 코드를 코드순으로 이어 읽고, 역할이 없으면 null인지 확인
        List<UserExportEntity> users = userMapper
                .selectExportList(criteria(new PageQuery<>(0, 20, UserSort.CREATED_AT_DESC)));
        assertThat(users)
                .extracting(UserExportEntity::getId, UserExportEntity::getEmail, UserExportEntity::getName,
                        UserExportEntity::getStatus, UserExportEntity::getRoleCodes, UserExportEntity::getCreatedAt)
                .containsExactly(
                        tuple(hong.getId(), hong.getEmail(), "홍길동", UserStatus.INACTIVE, "COURSE_OPERATOR;LEARNER",
                                BASE.plus(1, ChronoUnit.DAYS)),
                        tuple(kim.getId(), kim.getEmail(), "김철수", UserStatus.ACTIVE, null, BASE));
    }

    // ---------- existsActiveByPermission, existsActiveByRole ----------

    @Test
    void existsActiveByPermission은_그_권한을_가진_활성_사용자가_있을_때만_true이다() {
        //1. 권한을 부여하는 역할과 아무도 가지지 않은 상태 준비
        RoleEntity admin = role("SYSTEM_ADMIN");
        PermissionEntity roleUpdate = permission("role", "update");
        PermissionEntity roleRead = permission("role", "read");
        grantPermission(admin, roleUpdate);
        assertThat(userMapper.existsActiveByPermission("role:update")).isFalse();

        //2. 비활성 사용자만 그 역할을 가지면 false인지 확인
        grant(insert("비활성", u -> u.setStatus(UserStatus.INACTIVE)), admin);
        assertThat(userMapper.existsActiveByPermission("role:update")).isFalse();

        //3. 활성 사용자가 그 역할을 가지면 true이고, 역할에 없는 권한은 false인지 확인
        UserEntity active = insert("활성", u -> { });
        grant(active, admin);
        assertThat(userMapper.existsActiveByPermission("role:update")).isTrue();
        assertThat(userMapper.existsActiveByPermission(roleRead.getCode())).isFalse();

        //4. 역할을 회수하면 false인지 확인
        userMapper.deleteRole(active.getId(), admin.getId());
        assertThat(userMapper.existsActiveByPermission("role:update")).isFalse();
    }

    @Test
    void existsActiveByRole은_그_역할을_가진_활성_사용자만_true이다() {
        //1. 운영자 역할을 가진 활성 사용자와 비활성 사용자 저장
        RoleEntity operator = role("COURSE_OPERATOR");
        role("COURSE_INSTRUCTOR");
        UserEntity active = insert("활성", u -> { });
        UserEntity inactive = insert("비활성", u -> u.setStatus(UserStatus.INACTIVE));
        grant(active, operator);
        grant(inactive, operator);

        //2. 활성 사용자의 그 역할만 true인지 확인
        assertThat(userMapper.existsActiveByRole(active.getId(), "COURSE_OPERATOR")).isTrue();
        assertThat(userMapper.existsActiveByRole(active.getId(), "COURSE_INSTRUCTOR")).isFalse();
        assertThat(userMapper.existsActiveByRole(inactive.getId(), "COURSE_OPERATOR")).isFalse();
        assertThat(userMapper.existsActiveByRole(UUID.randomUUID(), "COURSE_OPERATOR")).isFalse();

        //3. 역할을 회수하면 false인지 확인
        userMapper.deleteRole(active.getId(), operator.getId());
        assertThat(userMapper.existsActiveByRole(active.getId(), "COURSE_OPERATOR")).isFalse();
    }

    // ---------- insertRole, deleteRole, selectRolesByUserId, selectRolesByUserIds ----------

    @Test
    void 사용자의_역할은_모든_필드를_역할의_코드와_이름과_함께_읽는다() {
        //1. 부여자가 있는 역할과 없는 역할을 가진 사용자 저장
        UserEntity user = insert("홍길동", u -> { });
        UserRoleEntity learner = grant(user, role("LEARNER"));
        UserRoleEntity operator = userRole(user, role("COURSE_OPERATOR"));
        operator.setGrantedAt(BASE.plus(1, ChronoUnit.DAYS));
        operator.setGrantedBy(UUID.randomUUID());
        assertThat(userMapper.insertRole(operator)).isEqualTo(1);

        //2. 역할의 코드순으로, 저장한 값과 역할의 코드와 이름이 조회되는지 확인
        assertThat(userMapper.selectRolesByUserId(user.getId())).usingRecursiveFieldByFieldElementComparator()
                .containsExactly(operator, learner);
        assertThat(userMapper.selectRolesByUserIds(List.of(user.getId())))
                .usingRecursiveFieldByFieldElementComparator().containsExactly(operator, learner);
    }

    @Test
    void selectRolesByUserIds는_주어진_사용자들의_역할만_조회한다() {
        //1. 사용자 셋에게 역할 부여
        RoleEntity learner = role("LEARNER");
        UserEntity hong = insert("홍길동", u -> { });
        UserEntity kim = insert("김철수", u -> { });
        UserEntity lee = insert("이영희", u -> { });
        for (UserEntity user : List.of(hong, kim, lee)) {
            grant(user, learner);
        }

        //2. 주어진 두 사용자의 역할만 조회되는지 확인
        assertThat(userMapper.selectRolesByUserIds(List.of(hong.getId(), kim.getId())))
                .extracting(UserRoleEntity::getUserId).containsExactlyInAnyOrder(hong.getId(), kim.getId());
    }

    @Test
    void deleteRole은_그_사용자의_그_역할만_회수하고_부여되지_않은_역할이면_0을_반환한다() {
        //1. 두 사용자에게 두 역할 부여
        RoleEntity learner = role("LEARNER");
        RoleEntity operator = role("COURSE_OPERATOR");
        UserEntity hong = insert("홍길동", u -> { });
        UserEntity kim = insert("김철수", u -> { });
        for (UserEntity user : List.of(hong, kim)) {
            grant(user, learner);
            grant(user, operator);
        }

        //2. 한 사용자의 역할 하나를 회수하고, 다시 회수하면 0인지 확인
        assertThat(userMapper.deleteRole(hong.getId(), operator.getId())).isEqualTo(1);
        assertThat(userMapper.deleteRole(hong.getId(), operator.getId())).isZero();

        //3. 그 사용자의 다른 역할과 다른 사용자의 역할은 그대로인지 확인
        assertThat(userMapper.selectRolesByUserId(hong.getId())).extracting(UserRoleEntity::getRoleCode)
                .containsExactly("LEARNER");
        assertThat(userMapper.selectRolesByUserId(kim.getId())).extracting(UserRoleEntity::getRoleCode)
                .containsExactly("COURSE_OPERATOR", "LEARNER");
    }

    // ---------- selectRolePermissionsByUserId ----------

    @Test
    void selectRolePermissionsByUserId는_역할마다_권한을_읽고_권한이_없는_역할도_조회한다() {
        //1. 권한이 둘인 역할과 권한이 없는 역할을 가진 사용자, 다른 역할만 가진 사용자 저장
        RoleEntity manager = role("NOTICE_MANAGER");
        grantPermission(manager, permission("notice", "read"));
        grantPermission(manager, permission("notice", "create"));
        RoleEntity viewer = role("CONTENT_VIEWER");
        RoleEntity other = role("LEARNER");
        grantPermission(other, permission("class", "read"));
        UserEntity user = insert("홍길동", u -> { });
        grant(user, manager);
        grant(user, viewer);
        grant(insert("김철수", u -> { }), other);

        //2. 그 사용자의 역할과 권한만 조회되고 권한이 없는 역할은 권한이 null인지 확인
        assertThat(userMapper.selectRolePermissionsByUserId(user.getId()))
                .extracting(UserRolePermissionEntity::getRoleId, UserRolePermissionEntity::getRoleCode,
                        UserRolePermissionEntity::getRoleName, UserRolePermissionEntity::getPermission)
                .containsExactlyInAnyOrder(
                        tuple(viewer.getId(), "CONTENT_VIEWER", viewer.getName(), null),
                        tuple(manager.getId(), "NOTICE_MANAGER", manager.getName(), "notice:create"),
                        tuple(manager.getId(), "NOTICE_MANAGER", manager.getName(), "notice:read"));
    }

    // ---------- selectRoleExportList ----------

    @Test
    void selectRoleExportList는_모든_필드를_이메일과_역할의_코드순으로_상한까지_읽는다() {
        //1. 두 사용자에게 역할 부여
        RoleEntity learner = role("LEARNER");
        RoleEntity operator = role("COURSE_OPERATOR");
        UserEntity b = insert("홍길동", u -> u.setEmail("b@example.com"));
        UserEntity a = insert("김철수", u -> u.setEmail("a@example.com"));
        grant(b, learner);
        grant(a, learner);
        UserRoleEntity granted = userRole(a, operator);
        granted.setGrantedBy(b.getId());
        granted.setGrantedAt(BASE.plus(1, ChronoUnit.DAYS));
        userMapper.insertRole(granted);

        //2. 사용자의 이메일, 역할의 코드 순서로 모든 필드가 조회되는지 확인
        assertThat(userMapper.selectRoleExportList(PageQuery.forExport()))
                .extracting(UserRoleExportEntity::getUserId, UserRoleExportEntity::getUserEmail,
                        UserRoleExportEntity::getUserName, UserRoleExportEntity::getRoleId,
                        UserRoleExportEntity::getRoleCode, UserRoleExportEntity::getRoleName,
                        UserRoleExportEntity::getGrantedAt, UserRoleExportEntity::getGrantedBy)
                .containsExactly(
                        tuple(a.getId(), "a@example.com", "김철수", operator.getId(), "COURSE_OPERATOR",
                                operator.getName(), BASE.plus(1, ChronoUnit.DAYS), b.getId()),
                        tuple(a.getId(), "a@example.com", "김철수", learner.getId(), "LEARNER", learner.getName(), BASE,
                                null),
                        tuple(b.getId(), "b@example.com", "홍길동", learner.getId(), "LEARNER", learner.getName(), BASE,
                                null));

        //3. 상한까지만 조회되는지 확인
        assertThat(userMapper.selectRoleExportList(PageQuery.of(0, 2))).hasSize(2);
    }

    /** 조건에 일치하는 사용자의 이름. 건수(selectCount)와 추출(selectExportList)도 같은 조건인지 함께 확인한다. */
    private List<String> names(Consumer<UserQueryCriteria> conditions) {
        UserQueryCriteria criteria = criteria(new PageQuery<>(0, 20, UserSort.CREATED_AT_DESC));
        conditions.accept(criteria);
        List<String> names = userMapper.selectList(criteria).stream().map(UserEntity::getName).toList();
        assertThat(userMapper.selectCount(criteria)).isEqualTo(names.size());
        assertThat(userMapper.selectExportList(criteria)).extracting(UserExportEntity::getName)
                .containsExactlyElementsOf(names);
        return names;
    }

    private List<String> sortedNames(UserSort sort) {
        return userMapper.selectList(criteria(new PageQuery<>(0, 20, sort))).stream().map(UserEntity::getName).toList();
    }

    private static UserQueryCriteria criteria(PageQuery<UserSort> page) {
        UserQueryCriteria criteria = new UserQueryCriteria();
        criteria.setPage(page);
        return criteria;
    }

    /** 활성 사용자에서 필요한 값만 변경하여 저장한다. */
    private UserEntity insert(String name, Consumer<UserEntity> values) {
        UserEntity user = new UserEntity();
        user.setId(UuidV7.next());
        user.setEmail(user.getId() + "@example.com");
        user.setPasswordHash("hash");
        user.setName(name);
        user.setStatus(UserStatus.ACTIVE);
        user.setCreatedAt(BASE);
        user.setUpdatedAt(BASE);
        values.accept(user);
        userMapper.insert(user);
        return user;
    }

    /** 역할을 저장한다. */
    private RoleEntity role(String code) {
        RoleEntity role = new RoleEntity();
        role.setId(UuidV7.next());
        role.setCode(code);
        role.setName(code + "의 이름");
        role.setCreatedAt(BASE);
        role.setUpdatedAt(BASE);
        roleMapper.insert(role);
        return role;
    }

    /** 권한을 저장한다. */
    private PermissionEntity permission(String resource, String action) {
        PermissionEntity permission = new PermissionEntity();
        permission.setId(UuidV7.next());
        permission.setResource(resource);
        permission.setAction(action);
        roleMapper.insertPermission(permission);
        return permission;
    }

    private void grantPermission(RoleEntity role, PermissionEntity permission) {
        RolePermissionEntity rolePermission = new RolePermissionEntity();
        rolePermission.setRoleId(role.getId());
        rolePermission.setPermissionId(permission.getId());
        rolePermission.setCreatedAt(BASE);
        roleMapper.insertRolePermission(rolePermission);
    }

    /** 부여자 없이 역할을 부여한다. */
    private UserRoleEntity grant(UserEntity user, RoleEntity role) {
        UserRoleEntity userRole = userRole(user, role);
        userMapper.insertRole(userRole);
        return userRole;
    }

    private static UserRoleEntity userRole(UserEntity user, RoleEntity role) {
        UserRoleEntity userRole = new UserRoleEntity();
        userRole.setUserId(user.getId());
        userRole.setRoleId(role.getId());
        userRole.setGrantedAt(BASE);
        userRole.setRoleCode(role.getCode());
        userRole.setRoleName(role.getName());
        return userRole;
    }
}
