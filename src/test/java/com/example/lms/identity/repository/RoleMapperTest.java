package com.example.lms.identity.repository;

import static org.assertj.core.api.Assertions.assertThat;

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
import com.example.lms.identity.repository.dto.RoleQueryCriteria;
import com.example.lms.identity.service.dto.RoleSort;

/** {@link RoleMapper}의 SQL을 메서드마다 H2에서 확인한다. 업무 규칙은 {@code RoleServiceTest}가 확인한다. */
@MybatisTest(properties = { "spring.test.database.replace=none",
        "spring.datasource.url=jdbc:h2:mem:lms-role-mapper;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1" })
class RoleMapperTest {

    @SpringBootConfiguration
    @EnableAutoConfiguration
    static class Config {
    }

    private static final Instant BASE = Instant.parse("2026-01-10T00:00:00Z");

    @Autowired
    RoleMapper roleMapper;
    @Autowired
    JdbcTemplate jdbc;

    @BeforeEach
    void setUp() {
        jdbc.execute("SET REFERENTIAL_INTEGRITY FALSE");
    }

    // ---------- insert, selectById, selectByCode ----------

    /** SELECT에서 컬럼을 빠뜨리면 오류 없이 값만 비므로, 모든 필드를 채워 넣고 그대로 조회되는지 확인한다. */
    @Test
    void 역할은_저장한_모든_필드를_사용자_수와_권한_수와_함께_읽는다() {
        //1. 모든 필드를 기본값과 다르게 채운 역할 저장
        RoleEntity role = new RoleEntity();
        role.setId(UuidV7.next());
        role.setCode("NOTICE_MANAGER");
        role.setName("공지 관리자");
        role.setDescription("공지를 관리한다");
        role.setSystem(true);
        role.setCreatedAt(BASE.plus(1, ChronoUnit.DAYS));
        role.setUpdatedAt(BASE.plus(2, ChronoUnit.DAYS));
        assertThat(roleMapper.insert(role)).isEqualTo(1);

        //2. 사용자 둘과 권한 셋 부여. 다른 역할의 부여는 세지 않아야 한다
        RoleEntity other = insert("LEARNER", r -> { });
        for (RoleEntity granted : List.of(role, role, other)) {
            insertUserRole(granted);
        }
        for (String action : List.of("read", "create", "update")) {
            grantPermission(role, permission("notice", action));
        }
        role.setUserCount(2);
        role.setPermissionCount(3);

        //3. 저장한 값과 건수가 단건과 목록에서 모두 조회되는지 확인
        assertThat(roleMapper.selectById(role.getId())).usingRecursiveComparison().isEqualTo(role);
        assertThat(roleMapper.selectByCode("NOTICE_MANAGER")).usingRecursiveComparison().isEqualTo(role);
        RoleQueryCriteria criteria = criteria(new PageQuery<>(0, 20, RoleSort.CREATED_AT_DESC));
        criteria.setKeyword("공지");
        assertThat(roleMapper.selectList(criteria)).singleElement().usingRecursiveComparison().isEqualTo(role);
    }

    @Test
    void selectById와_selectByCode는_없는_역할이면_null이다() {
        //1. 없는 ID와 코드를 조회하면 null인지 확인
        assertThat(roleMapper.selectById(UUID.randomUUID())).isNull();
        assertThat(roleMapper.selectByCode("NONE")).isNull();
    }

    // ---------- update, delete ----------

    @Test
    void update는_그_역할의_이름과_설명과_수정_일시만_변경한다() {
        //1. 역할 둘 저장
        RoleEntity role = insert("CONTENT_VIEWER", r -> r.setDescription("설명"));
        RoleEntity other = insert("LEARNER", r -> { });

        //2. 모든 값을 변경해 수정. 설명은 null로 변경한다
        role.setName("바꾼 이름");
        role.setDescription(null);
        role.setUpdatedAt(BASE.plus(1, ChronoUnit.DAYS));
        role.setCode("CHANGED");
        role.setSystem(true);
        assertThat(roleMapper.update(role)).isEqualTo(1);

        //3. 이름, 설명, 수정 일시는 변경되고 코드와 시스템 역할 여부는 그대로인지 확인
        RoleEntity updated = roleMapper.selectById(role.getId());
        assertThat(updated.getName()).isEqualTo("바꾼 이름");
        assertThat(updated.getDescription()).isNull();
        assertThat(updated.getUpdatedAt()).isEqualTo(BASE.plus(1, ChronoUnit.DAYS));
        assertThat(updated.getCode()).isEqualTo("CONTENT_VIEWER");
        assertThat(updated.isSystem()).isFalse();

        //4. 다른 역할은 그대로인지 확인
        assertThat(roleMapper.selectById(other.getId())).usingRecursiveComparison().isEqualTo(other);
    }

    @Test
    void delete는_그_역할만_삭제한다() {
        //1. 역할 둘을 저장하고 하나를 삭제
        RoleEntity role = insert("CONTENT_VIEWER", r -> { });
        RoleEntity other = insert("LEARNER", r -> { });
        assertThat(roleMapper.delete(role.getId())).isEqualTo(1);

        //2. 삭제한 역할만 없는지 확인
        assertThat(roleMapper.selectById(role.getId())).isNull();
        assertThat(roleMapper.selectById(other.getId())).isNotNull();
    }

    // ---------- selectList, selectCount, selectCountByIds ----------

    @Test
    void selectList는_앞뒤_공백과_대소문자를_무시하고_이름이나_코드의_일부로_찾는다() {
        //1. 이름에만, 코드에만 검색어가 있는 역할과 없는 역할 저장
        insert("CONTENT_VIEWER", r -> r.setName("Notice 담당자"));
        insert("NOTICE_MANAGER", r -> r.setName("공지 관리자"));
        insert("LEARNER", r -> r.setName("학습자"));

        //2. 이름이나 코드에 검색어가 있는 역할이 조회되는지 확인
        assertThat(codes(criteria -> criteria.setKeyword("  nOTICE "))).containsExactlyInAnyOrder("CONTENT_VIEWER",
                "NOTICE_MANAGER");

        //3. 일치하는 역할이 없으면 빈 목록인지 확인
        assertThat(codes(criteria -> criteria.setKeyword("없는역할"))).isEmpty();
    }

    @Test
    void selectList는_검색어의_퍼센트와_밑줄을_그_문자로_찾는다() {
        //1. 퍼센트나 밑줄이 있는 이름과 코드, 그 자리에 다른 문자가 있는 이름과 코드 저장
        insert("CONTENT_VIEWER", r -> r.setName("할인 50% 담당"));
        insert("CONTENTXVIEWER", r -> r.setName("할인 500 담당"));

        //2. 퍼센트와 밑줄을 임의의 문자가 아니라 그 문자로 찾는지 확인
        assertThat(codes(criteria -> criteria.setKeyword("50%"))).containsExactly("CONTENT_VIEWER");
        assertThat(codes(criteria -> criteria.setKeyword("content_viewer"))).containsExactly("CONTENT_VIEWER");
    }

    @Test
    void selectList는_검색어가_없거나_비어_있으면_모든_역할을_조회한다() {
        //1. 역할 둘 저장
        insert("NOTICE_MANAGER", r -> r.setSystem(true));
        insert("CONTENT_VIEWER", r -> { });

        //2. 검색어가 없거나 공백뿐이면 모두 조회되는지 확인
        assertThat(codes(criteria -> { })).containsExactlyInAnyOrder("NOTICE_MANAGER", "CONTENT_VIEWER");
        assertThat(codes(criteria -> criteria.setKeyword("   "))).hasSize(2);
    }

    @Test
    void selectList는_정렬_값대로_조회한다() {
        //1. 이름순과 생성순이 다른 역할 저장
        insert("SECOND", r -> {
            r.setName("나");
            r.setCreatedAt(BASE.plus(1, ChronoUnit.DAYS));
        });
        insert("THIRD", r -> {
            r.setName("다");
            r.setCreatedAt(BASE.plus(2, ChronoUnit.DAYS));
        });
        insert("FIRST", r -> {
            r.setName("가");
            r.setCreatedAt(BASE.plus(3, ChronoUnit.DAYS));
        });

        //2. 정렬 값마다 순서 확인
        assertThat(sortedNames(RoleSort.CREATED_AT_DESC)).containsExactly("가", "다", "나");
        assertThat(sortedNames(RoleSort.CREATED_AT_ASC)).containsExactly("나", "다", "가");
        assertThat(sortedNames(RoleSort.NAME_ASC)).containsExactly("가", "나", "다");
        assertThat(sortedNames(RoleSort.NAME_DESC)).containsExactly("다", "나", "가");
    }

    /** enum에 정렬을 추가하고 XML에 컬럼을 빠뜨리면 SQL 오류로 드러난다. */
    @Test
    void selectList는_모든_정렬_값을_XML에서_처리한다() {
        //1. 정렬 값마다 조회해 SQL 오류가 없는지 확인
        for (RoleSort sort : RoleSort.values()) {
            roleMapper.selectList(criteria(new PageQuery<>(0, 20, sort)));
        }
    }

    @Test
    void selectList는_페이지만큼_건너뛰고_selectCount는_전체를_센다() {
        //1. 역할 3개 저장
        insert("FIRST", r -> r.setCreatedAt(BASE.plus(1, ChronoUnit.DAYS)));
        insert("SECOND", r -> r.setCreatedAt(BASE.plus(2, ChronoUnit.DAYS)));
        insert("THIRD", r -> r.setCreatedAt(BASE.plus(3, ChronoUnit.DAYS)));

        //2. 2건씩 나눈 두 번째 페이지에 남은 1건만 조회되는지 확인
        RoleQueryCriteria secondPage = criteria(new PageQuery<>(1, 2, RoleSort.CREATED_AT_DESC));
        assertThat(roleMapper.selectList(secondPage)).extracting(RoleEntity::getCode).containsExactly("FIRST");

        //3. 건수는 페이지와 무관하게 전체인지 확인
        assertThat(roleMapper.selectCount(secondPage)).isEqualTo(3);
    }

    @Test
    void selectCountByIds는_주어진_ID_가운데_존재하는_역할만_센다() {
        //1. 역할 셋 저장
        RoleEntity a = insert("A1", r -> { });
        RoleEntity b = insert("B1", r -> { });
        insert("C1", r -> { });

        //2. 존재하는 두 ID와 없는 ID로 세면 2인지 확인
        assertThat(roleMapper.selectCountByIds(List.of(a.getId(), UUID.randomUUID(), b.getId()))).isEqualTo(2);
    }

    // ---------- 권한 ----------

    @Test
    void 권한은_모든_필드를_리소스와_액션의_순서로_읽는다() {
        //1. 설명이 있는 권한과 없는 권한을 순서를 섞어 저장하고 역할에 부여
        PermissionEntity userRead = permission("user", "read");
        PermissionEntity noticeRead = permission("notice", "read");
        PermissionEntity noticeCreate = new PermissionEntity();
        noticeCreate.setId(UuidV7.next());
        noticeCreate.setResource("notice");
        noticeCreate.setAction("create");
        noticeCreate.setDescription("공지를 작성한다");
        assertThat(roleMapper.insertPermission(noticeCreate)).isEqualTo(1);
        RoleEntity role = insert("CONTENT_VIEWER", r -> { });
        List.of(userRead, noticeRead, noticeCreate).forEach(permission -> grantPermission(role, permission));

        //2. 전체 목록과 역할의 권한 목록이 저장한 값 그대로 리소스, 액션 순서인지 확인
        assertThat(roleMapper.selectPermissionList()).usingRecursiveFieldByFieldElementComparator()
                .containsExactly(noticeCreate, noticeRead, userRead);
        assertThat(roleMapper.selectPermissionsByRoleId(role.getId())).usingRecursiveFieldByFieldElementComparator()
                .containsExactly(noticeCreate, noticeRead, userRead);
    }

    // ---------- 역할 권한 ----------

    @Test
    void 역할_권한은_그_역할의_것만_조회하고_삭제한다() {
        //1. 두 역할에 같은 권한 둘 부여
        PermissionEntity create = permission("notice", "create");
        PermissionEntity read = permission("notice", "read");
        RoleEntity role = insert("CONTENT_VIEWER", r -> { });
        RoleEntity other = insert("NOTICE_MANAGER", r -> { });
        for (RoleEntity r : List.of(role, other)) {
            grantPermission(r, create);
            grantPermission(r, read);
        }

        //2. 권한 하나를 삭제하면 그 역할의 그 권한만 없는지 확인
        assertThat(roleMapper.deleteRolePermission(role.getId(), create.getId())).isEqualTo(1);
        assertThat(permissionCodes(role)).containsExactly("notice:read");
        assertThat(permissionCodes(other)).containsExactly("notice:create", "notice:read");

        //3. 역할의 권한을 모두 삭제해도 다른 역할의 권한은 그대로인지 확인
        assertThat(roleMapper.deleteRolePermissionsByRoleId(other.getId())).isEqualTo(2);
        assertThat(permissionCodes(other)).isEmpty();
        assertThat(permissionCodes(role)).containsExactly("notice:read");
    }

    /** 조건에 일치하는 역할의 코드. 건수(selectCount)도 같은 조건으로 세는지 함께 확인한다. */
    private List<String> codes(Consumer<RoleQueryCriteria> conditions) {
        RoleQueryCriteria criteria = criteria(new PageQuery<>(0, 20, RoleSort.CREATED_AT_DESC));
        conditions.accept(criteria);
        List<String> codes = roleMapper.selectList(criteria).stream().map(RoleEntity::getCode).toList();
        assertThat(roleMapper.selectCount(criteria)).isEqualTo(codes.size());
        return codes;
    }

    private List<String> sortedNames(RoleSort sort) {
        return roleMapper.selectList(criteria(new PageQuery<>(0, 20, sort))).stream().map(RoleEntity::getName).toList();
    }

    private List<String> permissionCodes(RoleEntity role) {
        return roleMapper.selectPermissionsByRoleId(role.getId()).stream().map(PermissionEntity::getCode).toList();
    }

    private static RoleQueryCriteria criteria(PageQuery<RoleSort> page) {
        RoleQueryCriteria criteria = new RoleQueryCriteria();
        criteria.setPage(page);
        return criteria;
    }

    /** 시스템 역할이 아닌 역할에서 필요한 값만 변경하여 저장한다. */
    private RoleEntity insert(String code, Consumer<RoleEntity> values) {
        RoleEntity role = new RoleEntity();
        role.setId(UuidV7.next());
        role.setCode(code);
        role.setName(code + "의 이름");
        role.setCreatedAt(BASE);
        role.setUpdatedAt(BASE);
        values.accept(role);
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

    /** 사용자의 상태와 관계없이 세는지 확인할 수 있게 사용자는 저장하지 않고 부여만 저장한다. */
    private void insertUserRole(RoleEntity role) {
        jdbc.update("INSERT INTO USER_ROLE (USER_ID, ROLE_ID) VALUES (?, ?)", UUID.randomUUID(), role.getId());
    }
}
