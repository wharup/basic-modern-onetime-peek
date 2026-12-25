package com.example.lms.identity.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.assertj.core.groups.Tuple;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import com.example.lms.ServiceTestConfig;
import com.example.lms.common.error.ApiException;
import com.example.lms.common.error.ApiException.FieldViolation;
import com.example.lms.common.error.CommonErrorCode;
import com.example.lms.common.paging.PageQuery;
import com.example.lms.common.paging.PageResponse;
import com.example.lms.common.util.UuidV7;
import com.example.lms.identity.common.PermissionCatalog;
import com.example.lms.identity.common.RolePermissions;
import com.example.lms.identity.common.UserRolePermissions;
import com.example.lms.identity.repository.RoleMapper;
import com.example.lms.identity.repository.UserMapper;
import com.example.lms.identity.repository.dto.PermissionEntity;
import com.example.lms.identity.repository.dto.RoleEntity;
import com.example.lms.identity.repository.dto.RolePermissionEntity;
import com.example.lms.identity.repository.dto.RoleQueryCriteria;
import com.example.lms.identity.service.dto.PermissionResponse;
import com.example.lms.identity.service.dto.RoleCreateRequest;
import com.example.lms.identity.service.dto.RoleResponse;
import com.example.lms.identity.service.dto.RoleResponse.GrantedPermission;
import com.example.lms.identity.service.dto.RoleSearchRequest;
import com.example.lms.identity.service.dto.RoleSort;
import com.example.lms.identity.service.dto.RoleUpdateRequest;
import com.example.lms.security.AuthContextLoader;
import com.example.lms.security.CurrentUser;
import com.example.lms.security.Roles;

import jakarta.validation.ConstraintViolationException;

/**
 * 역할 관리의 기능을 유스케이스별로 묶어 확인한다. 매퍼는 목으로 대체하고, Service가 매퍼에 무엇을 넘기고 응답에 무엇을 담는지를
 * 확인한다. 넘긴 조건대로 SQL이 거르고 정렬하는지는 {@code RoleMapperTest}가 확인한다. 권한 확인과 검증도 실제로
 * 동작한다({@link ServiceTestConfig}).
 */
@SpringJUnitConfig({ServiceTestConfig.class, RoleService.class, PermissionManagerChecker.class})
class RoleServiceTest {

    private static final UUID CURRENT_USER_ID = UUID.fromString("019b0000-0000-7000-8000-000000000001");
    private static final Instant CREATED_AT = Instant.parse("2026-03-01T00:00:00Z");

    private static final Set<String> PERMISSIONS = Set.of(RolePermissions.READ, RolePermissions.CREATE,
            RolePermissions.UPDATE, RolePermissions.DELETE);

    @Autowired
    private RoleService roleService;

    @MockitoBean
    private RoleMapper roleMapper;

    @MockitoBean
    private UserMapper userMapper;

    /** 저장되어 있는 권한 전체 */
    private final List<PermissionEntity> allPermissions = PermissionCatalog.PERMISSIONS.stream()
            .map(RoleServiceTest::permission)
            .toList();

    @BeforeEach
    void 시스템_관리자이고_권한_관리자가_남아_있다() {
        login(PERMISSIONS);
        when(roleMapper.selectPermissionList()).thenReturn(allPermissions);
        when(userMapper.existsActiveByPermission(any())).thenReturn(true);
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void 역할_ID가_null이면_입력_오류를_반환한다() {
        //1. 역할 ID를 받는 기능에 null을 넘기면 입력 오류를 반환하는지 확인
        assertInvalid(() -> roleService.get(null), "get.roleId");
        assertInvalid(() -> roleService.update(null, updateRequest(List.of())), "update.roleId");
        assertInvalid(() -> roleService.delete(null), "delete.roleId");
    }

    @Nested
    @DisplayName("권한 목록 조회")
    class SearchPermissions {

        @Test
        void 모든_권한이_코드와_함께_조회된다() {
            //1. 설명이 있는 권한과 없는 권한 준비
            PermissionEntity publish = permission("notice:publish");
            publish.setDescription("공지를 게시한다");
            PermissionEntity read = permission("notice:read");
            when(roleMapper.selectPermissionList()).thenReturn(List.of(publish, read));

            //2. 매퍼가 준 순서대로 모든 항목이 담겼는지 확인
            assertThat(roleService.searchPermissions())
                    .extracting(PermissionResponse::getId, PermissionResponse::getCode, PermissionResponse::getResource,
                            PermissionResponse::getAction, PermissionResponse::getDescription)
                    .containsExactly(tuple(publish.getId(), "notice:publish", "notice", "publish", "공지를 게시한다"),
                            tuple(read.getId(), "notice:read", "notice", "read", null));
        }

        @Test
        void 조회_권한이_없으면_403이다() {
            //1. 조회 권한이 없는 사용자로 로그인
            loginWithout(RolePermissions.READ);

            //2. 권한 목록을 조회하면 403인지 확인
            assertForbidden(() -> roleService.searchPermissions(), RolePermissions.READ);
        }
    }

    @Nested
    @DisplayName("역할 목록 조회")
    class Search {

        @Test
        void 역할이_사용자_수와_권한_수와_함께_조회된다() {
            //1. 매퍼가 반환할 시스템 역할과 생성한 역할, 전체 건수 준비
            RoleEntity system = role(Roles.NOTICE_MANAGER, true);
            system.setDescription("공지를 관리한다");
            system.setUserCount(3);
            system.setPermissionCount(6);
            RoleEntity custom = role("CONTENT_VIEWER", false);
            when(roleMapper.selectList(any())).thenReturn(List.of(custom, system));
            when(roleMapper.selectCount(any())).thenReturn(21L);

            //2. 목록 조회
            PageResponse<RoleResponse> response = roleService.search(new RoleSearchRequest());

            //3. 역할이 매퍼가 준 순서대로 사용자 수, 권한 수와 함께 담겼는지 확인
            assertThat(response.getItems())
                    .extracting(RoleResponse::getId, RoleResponse::getCode, RoleResponse::getName,
                            RoleResponse::getDescription, RoleResponse::isSystem, RoleResponse::getUserCount,
                            RoleResponse::getPermissionCount)
                    .containsExactly(
                            tuple(custom.getId(), "CONTENT_VIEWER", custom.getName(), null, false, 0L, 0L),
                            tuple(system.getId(), Roles.NOTICE_MANAGER, system.getName(), "공지를 관리한다", true, 3L,
                                    6L));

            //4. 권한 목록은 담기지 않았는지 확인. 권한 목록은 상세에서 조회한다
            assertThat(response.getItems()).extracting(RoleResponse::getPermissions).containsOnlyNulls();

            //5. 전체 건수와 페이지 수가 담겼는지 확인
            assertThat(response.getTotalElements()).isEqualTo(21);
            assertThat(response.getTotalPages()).isEqualTo(2);
        }

        @Test
        void 일치하는_역할이_없으면_빈_목록이다() {
            //1. 일치하는 역할이 없는 상태에서 조회
            PageResponse<RoleResponse> response = roleService.search(new RoleSearchRequest());

            //2. 오류 없이 빈 목록과 0건인지 확인
            assertThat(response.getItems()).isEmpty();
            assertThat(response.getTotalElements()).isZero();
        }

        @Test
        void 조건을_선택하지_않으면_최근_생성순의_첫_페이지에_20건이_조회된다() {
            //1. 조건 없이 조회
            RoleQueryCriteria criteria = search(new RoleSearchRequest());

            //2. 검색어가 없고 기본 페이지와 기본 정렬인지 확인
            assertThat(criteria.getKeyword()).isNull();
            assertThat(criteria.getPage()).isEqualTo(new PageQuery<>(0, 20, RoleSort.CREATED_AT_DESC));
        }

        @Test
        void 검색어와_정렬과_페이지를_선택하여_조회한다() {
            //1. 이름순으로 10건씩 나눈 두 번째 페이지 요청 준비
            RoleSearchRequest request = new RoleSearchRequest();
            request.setKeyword("관리자");
            request.setPage(1);
            request.setSize(10);
            request.setSort(List.of("name,asc"));

            //2. 조회
            RoleQueryCriteria criteria = search(request);

            //3. 선택한 값을 모두 조건으로 넘겼는지 확인
            assertThat(criteria.getKeyword()).isEqualTo("관리자");
            assertThat(criteria.getPage()).isEqualTo(new PageQuery<>(1, 10, RoleSort.NAME_ASC));
        }

        @Test
        void 검색어가_50자를_초과하면_오류를_반환한다() {
            //1. 51자이면 입력 오류를 반환하는지 확인
            RoleSearchRequest tooLong = new RoleSearchRequest();
            tooLong.setKeyword("가".repeat(51));
            assertInvalid(() -> roleService.search(tooLong), "search.request.keyword");

            //2. 50자는 조회되는지 확인
            RoleSearchRequest max = new RoleSearchRequest();
            max.setKeyword("가".repeat(50));
            assertThat(search(max).getKeyword()).hasSize(50);
        }

        @Test
        void 페이지와_정렬이_허용_범위_밖이면_오류를_반환한다() {
            //1. 페이지 번호가 음수이거나 건수가 1~100을 벗어나면 입력 오류를 반환하는지 확인
            RoleSearchRequest negativePage = new RoleSearchRequest();
            negativePage.setPage(-1);
            assertInvalid(() -> roleService.search(negativePage), "search.request.page");
            for (int size : new int[] { 0, 101 }) {
                RoleSearchRequest request = new RoleSearchRequest();
                request.setSize(size);
                assertInvalid(() -> roleService.search(request), "search.request.size");
            }

            //2. 허용하지 않는 정렬(코드순)이면 입력 오류를 반환하는지 확인
            RoleSearchRequest codeSort = new RoleSearchRequest();
            codeSort.setSort(List.of("code,asc"));
            assertInvalid(() -> roleService.search(codeSort), "search.request.sort");
        }

        @Test
        void 조회_권한이_없으면_403이다() {
            //1. 조회 권한이 없는 사용자로 로그인
            loginWithout(RolePermissions.READ);

            //2. 목록을 조회하면 403인지 확인
            assertForbidden(() -> roleService.search(new RoleSearchRequest()), RolePermissions.READ);
        }

        /** 목록을 조회하고 매퍼에 넘어간 조회 조건을 반환한다. 건수도 같은 조건으로 세는지 함께 확인한다. */
        private RoleQueryCriteria search(RoleSearchRequest request) {
            roleService.search(request);

            ArgumentCaptor<RoleQueryCriteria> captor = ArgumentCaptor.forClass(RoleQueryCriteria.class);
            verify(roleMapper).selectList(captor.capture());
            verify(roleMapper).selectCount(captor.getValue());
            return captor.getValue();
        }
    }

    @Nested
    @DisplayName("역할 상세 조회")
    class Get {

        @Test
        void 역할이_부여하는_권한과_함께_조회된다() {
            //1. 권한이 둘인 역할 준비
            RoleEntity role = existingRole(Roles.NOTICE_MANAGER, true, "notice:create", "notice:read");
            role.setUserCount(3);
            role.setPermissionCount(2);

            //2. 조회
            RoleResponse response = roleService.get(role.getId());

            //3. 역할의 정보와 사용자 수, 권한 수가 담겼는지 확인
            assertThat(response.getId()).isEqualTo(role.getId());
            assertThat(response.getCode()).isEqualTo(Roles.NOTICE_MANAGER);
            assertThat(response.getName()).isEqualTo(role.getName());
            assertThat(response.isSystem()).isTrue();
            assertThat(response.getUserCount()).isEqualTo(3);
            assertThat(response.getPermissionCount()).isEqualTo(2);

            //4. 권한의 ID와 코드가 매퍼가 준 순서대로 담겼는지 확인
            assertThat(response.getPermissions()).extracting(GrantedPermission::getId, GrantedPermission::getCode)
                    .containsExactly(tuple(permissionId("notice:read"), "notice:read"),
                            tuple(permissionId("notice:create"), "notice:create"));
        }

        @Test
        void 권한이_없는_역할은_권한_목록이_비어_있다() {
            //1. 권한이 없는 역할을 조회하면 null이 아니라 빈 목록인지 확인
            RoleEntity role = existingRole("CONTENT_VIEWER", false);
            assertThat(roleService.get(role.getId()).getPermissions()).isNotNull().isEmpty();
        }

        @Test
        void 없는_역할은_404이다() {
            //1. 없는 역할을 조회하면 404인지 확인
            assertRoleNotFound(roleId -> roleService.get(roleId));
        }

        @Test
        void 조회_권한이_없으면_403이다() {
            //1. 조회 권한이 없는 사용자로 로그인
            UUID roleId = existingRole("CONTENT_VIEWER", false).getId();
            loginWithout(RolePermissions.READ);

            //2. 상세를 조회하면 403인지 확인
            assertForbidden(() -> roleService.get(roleId), RolePermissions.READ);
        }
    }

    @Nested
    @DisplayName("역할 생성")
    class Create {

        @Test
        void 역할을_생성하고_선택한_권한을_부여한다() {
            //1. 앞뒤에 공백이 있는 이름과 권한 둘을 선택해 생성
            RoleCreateRequest request = createRequest("CONTENT_VIEWER");
            request.setName("  콘텐츠 담당자 ");
            request.setDescription("과정과 공지를 조회한다");
            request.setPermissionIds(permissionIds("notice:read", "course:read"));
            RoleResponse response = roleService.create(request);

            //2. ID, 같은 등록 일시와 수정 일시로, 시스템 역할이 아닌 역할로 저장했고 이름의 앞뒤 공백은 제거했는지 확인
            RoleEntity saved = savedRole();
            assertThat(saved.getId()).isNotNull();
            assertThat(saved.getCreatedAt()).isNotNull().isEqualTo(saved.getUpdatedAt());
            assertThat(saved.getCode()).isEqualTo("CONTENT_VIEWER");
            assertThat(saved.getName()).isEqualTo("콘텐츠 담당자");
            assertThat(saved.getDescription()).isEqualTo("과정과 공지를 조회한다");
            assertThat(saved.isSystem()).isFalse();

            //3. 선택한 권한만 부여했는지 확인
            List<RolePermissionEntity> savedPermissions = savedRolePermissions(2);
            assertThat(savedPermissions)
                    .extracting(RolePermissionEntity::getRoleId, RolePermissionEntity::getPermissionId)
                    .containsExactlyInAnyOrder(tuple(saved.getId(), permissionId("notice:read")),
                            tuple(saved.getId(), permissionId("course:read")));
            assertThat(savedPermissions).extracting(RolePermissionEntity::getCreatedAt).doesNotContainNull();

            //4. 저장한 값과 권한 목록이 응답에 담겼는지 확인
            assertThat(response.getId()).isEqualTo(saved.getId());
            assertThat(response.getName()).isEqualTo("콘텐츠 담당자");
            assertThat(response.isSystem()).isFalse();
            assertThat(response.getUserCount()).isZero();
            assertThat(response.getPermissionCount()).isEqualTo(2);
            assertThat(response.getPermissions()).extracting(GrantedPermission::getCode)
                    .containsExactlyInAnyOrder("notice:read", "course:read");
        }

        @Test
        void 권한과_설명_없이_생성할_수_있다() {
            //1. 권한 목록이 누락되었거나 비어 있는 요청으로 생성하면 권한이 없는 역할인지 확인
            for (List<UUID> permissionIds : Arrays.<List<UUID>>asList(null, List.of())) {
                RoleCreateRequest request = createRequest("CONTENT_VIEWER");
                request.setPermissionIds(permissionIds);

                RoleResponse response = roleService.create(request);
                assertThat(response.getPermissions()).isEmpty();
                assertThat(response.getPermissionCount()).isZero();
                assertThat(response.getDescription()).isNull();
            }

            //2. 권한을 부여하지 않았는지 확인
            verify(roleMapper, never()).insertRolePermission(any());
        }

        @Test
        void 코드의_형식이_올바르지_않으면_생성할_수_없다() {
            //1. 누락된 경우, 소문자, 숫자로 시작, 하이픈, 1자, 51자이면 입력 오류를 반환하는지 확인
            for (String code : Arrays.asList(null, "content", "1CONTENT", "CONTENT-VIEWER", "A", "A".repeat(51))) {
                assertInvalid(() -> roleService.create(createRequest(code)), "create.request.code");
            }
            verify(roleMapper, never()).insert(any());

            //2. 2자와 50자는 생성되는지 확인
            roleService.create(createRequest("A1"));
            roleService.create(createRequest("A".repeat(50)));
            verify(roleMapper, times(2)).insert(any());
        }

        @Test
        void 이미_사용_중인_코드이면_생성할_수_없다() {
            //1. 같은 코드의 역할이 있는 상태 준비
            when(roleMapper.selectByCode("CONTENT_VIEWER")).thenReturn(role("CONTENT_VIEWER", false));

            //2. 생성하면 코드 중복의 오류를 반환하고 저장하지 않았는지 확인
            assertRejected(() -> roleService.create(createRequest("CONTENT_VIEWER")),
                    CommonErrorCode.COMMON_DUPLICATE_CODE);
            verify(roleMapper, never()).insert(any());
        }

        @Test
        void 존재하지_않거나_중복된_권한이면_생성할_수_없다() {
            //1. 존재하지 않는 권한이나 null이 있으면 오류를 반환하는지 확인
            UUID permissionId = permissionId("notice:read");
            for (UUID invalid : Arrays.asList(UUID.randomUUID(), null)) {
                RoleCreateRequest request = createRequest("CONTENT_VIEWER");
                request.setPermissionIds(Arrays.asList(permissionId, invalid));
                assertViolations(() -> roleService.create(request),
                        tuple("permissionIds", CommonErrorCode.COMMON_INVALID_REFERENCE));
            }

            //2. 같은 권한이 중복되면 오류를 반환하는지 확인
            RoleCreateRequest duplicate = createRequest("CONTENT_VIEWER");
            duplicate.setPermissionIds(List.of(permissionId, permissionId));
            assertViolations(() -> roleService.create(duplicate),
                    tuple("permissionIds", CommonErrorCode.COMMON_DUPLICATE_VALUE));

            //3. 저장하지 않았는지 확인
            verify(roleMapper, never()).insert(any());
        }

        @Test
        void 이름이_누락되었거나_이름과_설명이_길이_제한을_초과하면_생성할_수_없다() {
            //1. 이름이 누락되었거나 공백뿐이면 입력 오류를 반환하는지 확인
            for (String name : Arrays.asList(null, "  ")) {
                RoleCreateRequest request = createRequest("CONTENT_VIEWER");
                request.setName(name);
                assertInvalid(() -> roleService.create(request), "create.request.name");
            }

            //2. 이름이 101자, 설명이 256자이면 입력 오류를 반환하는지 확인
            RoleCreateRequest tooLong = createRequest("CONTENT_VIEWER");
            tooLong.setName("가".repeat(101));
            tooLong.setDescription("가".repeat(256));
            assertInvalid(() -> roleService.create(tooLong), "create.request.name", "create.request.description");

            //3. 100자와 255자는 생성되는지 확인
            RoleCreateRequest max = createRequest("CONTENT_VIEWER");
            max.setName("가".repeat(100));
            max.setDescription("가".repeat(255));
            roleService.create(max);
            assertThat(savedRole().getDescription()).hasSize(255);
        }

        @Test
        void 생성_권한이_없으면_입력_오류가_있어도_403이다() {
            //1. 생성 권한이 없는 사용자로 로그인
            loginWithout(RolePermissions.CREATE);

            //2. 빈 요청으로 생성해도 입력 오류가 아니라 403인지 확인
            assertForbidden(() -> roleService.create(new RoleCreateRequest()), RolePermissions.CREATE);
        }
    }

    @Nested
    @DisplayName("역할 수정, 권한 설정")
    class Update {

        @Test
        void 이름과_설명을_수정하고_권한을_교체한다() {
            //1. 권한이 둘인 역할 준비
            RoleEntity role = existingRole("CONTENT_VIEWER", false, "notice:read", "course:read");

            //2. 하나는 두고 하나는 빼고 하나를 더해 수정
            RoleUpdateRequest request = updateRequest(permissionIds("notice:read", "class:read"));
            request.setName(" 바꾼 이름  ");
            request.setDescription("바꾼 설명");
            RoleResponse response = roleService.update(role.getId(), request);

            //3. 이름, 설명, 수정 일시를 변경해 저장했고 코드와 시스템 역할 여부는 그대로인지 확인
            verify(roleMapper).update(role);
            assertThat(role.getName()).isEqualTo("바꾼 이름");
            assertThat(role.getDescription()).isEqualTo("바꾼 설명");
            assertThat(role.getUpdatedAt()).isAfter(CREATED_AT);
            assertThat(role.getCode()).isEqualTo("CONTENT_VIEWER");
            assertThat(role.isSystem()).isFalse();

            //4. 빠진 권한만 삭제하고 새 권한만 추가했는지 확인
            verify(roleMapper).deleteRolePermission(role.getId(), permissionId("course:read"));
            verify(roleMapper, times(1)).deleteRolePermission(any(), any());
            assertThat(savedRolePermissions(1))
                    .extracting(RolePermissionEntity::getRoleId, RolePermissionEntity::getPermissionId)
                    .containsExactly(tuple(role.getId(), permissionId("class:read")));

            //5. 수정한 값과 교체한 권한이 응답에 담겼는지 확인
            assertThat(response.getName()).isEqualTo("바꾼 이름");
            assertThat(response.getPermissionCount()).isEqualTo(2);
            assertThat(response.getPermissions()).extracting(GrantedPermission::getCode)
                    .containsExactlyInAnyOrder("notice:read", "class:read");
        }

        @Test
        void 빈_목록이면_모든_권한을_회수하고_설명이_누락되면_null로_저장한다() {
            //1. 권한이 둘이고 설명이 있는 역할 준비
            RoleEntity role = existingRole("CONTENT_VIEWER", false, "notice:read", "course:read");
            role.setDescription("설명");

            //2. 설명 없이 빈 목록으로 수정
            RoleResponse response = roleService.update(role.getId(), updateRequest(List.of()));

            //3. 권한을 모두 삭제했고 설명은 null인지 확인
            verify(roleMapper).deleteRolePermission(role.getId(), permissionId("notice:read"));
            verify(roleMapper).deleteRolePermission(role.getId(), permissionId("course:read"));
            verify(roleMapper, never()).insertRolePermission(any());
            assertThat(role.getDescription()).isNull();
            assertThat(response.getPermissions()).isEmpty();
        }

        @Test
        void 시스템_역할의_이름과_권한도_수정할_수_있다() {
            //1. 시스템 역할인 공지 관리자 준비
            RoleEntity role = existingRole(Roles.NOTICE_MANAGER, true, "notice:read", "notice:create");

            //2. 권한을 하나 빼고 수정
            roleService.update(role.getId(), updateRequest(permissionIds("notice:read")));

            //3. 저장했고 권한이 교체되었는지 확인. 시스템 역할 여부는 그대로이다
            verify(roleMapper).update(role);
            verify(roleMapper).deleteRolePermission(role.getId(), permissionId("notice:create"));
            assertThat(role.isSystem()).isTrue();
        }

        @Test
        void 시스템_관리자_역할에_다른_권한을_추가할_수_있다() {
            //1. 시스템 관리 권한을 가진 시스템 관리자 역할 준비
            RoleEntity role = systemAdminRole();

            //2. 시스템 관리 권한은 그대로 두고 공지 조회 권한을 더해 수정
            List<String> codes = new ArrayList<>(PermissionCatalog.SYSTEM_ADMIN_PERMISSIONS);
            codes.add("notice:read");
            roleService.update(role.getId(), updateRequest(permissionIds(codes)));

            //3. 추가한 권한만 저장했는지 확인
            assertThat(savedRolePermissions(1)).extracting(RolePermissionEntity::getPermissionId)
                    .containsExactly(permissionId("notice:read"));
            verify(roleMapper, never()).deleteRolePermission(any(), any());
        }

        @Test
        void 시스템_관리자_역할에서_시스템_관리_권한은_하나도_뺄_수_없다() {
            //1. 시스템 관리자 역할 준비
            RoleEntity role = systemAdminRole();

            //2. 13개 가운데 어느 하나를 빼도 오류를 반환하는지 확인
            assertThat(PermissionCatalog.SYSTEM_ADMIN_PERMISSIONS).hasSize(13);
            for (String removed : PermissionCatalog.SYSTEM_ADMIN_PERMISSIONS) {
                List<String> codes = PermissionCatalog.SYSTEM_ADMIN_PERMISSIONS.stream()
                        .filter(code -> !code.equals(removed))
                        .toList();
                assertRejected(() -> roleService.update(role.getId(), updateRequest(permissionIds(codes))),
                        CommonErrorCode.COMMON_SYSTEM_ROLE_PROTECTED);
            }

            //3. 저장하지 않았는지 확인
            verify(roleMapper, never()).update(any());
            verify(roleMapper, never()).deleteRolePermission(any(), any());
        }

        @Test
        void 권한_관리자가_남지_않으면_수정할_수_없다() {
            //1. 역할을 수정하는 권한과 사용자의 역할을 수정하는 권한 가운데 하나라도 가진 활성 사용자가 없으면 오류를 반환하는지 확인
            for (String permission : List.of(RolePermissions.UPDATE, UserRolePermissions.UPDATE)) {
                RoleEntity role = existingRole("ROLE_MANAGER", false, permission);
                when(userMapper.existsActiveByPermission(any())).thenReturn(true);
                when(userMapper.existsActiveByPermission(permission)).thenReturn(false);

                assertRejected(() -> roleService.update(role.getId(), updateRequest(List.of())),
                        CommonErrorCode.COMMON_LAST_ADMIN_REQUIRED);

                //2. 수정한 결과로 판단하도록 저장한 뒤에 확인했는지 확인
                InOrder order = inOrder(roleMapper, userMapper);
                order.verify(roleMapper).deleteRolePermission(role.getId(), permissionId(permission));
                order.verify(userMapper).existsActiveByPermission(permission);
            }
        }

        @Test
        void 존재하지_않거나_중복된_권한이면_수정할_수_없다() {
            //1. 존재하지 않는 권한이 있으면 오류를 반환하는지 확인
            UUID roleId = existingRole("CONTENT_VIEWER", false).getId();
            UUID permissionId = permissionId("notice:read");
            assertViolations(
                    () -> roleService.update(roleId, updateRequest(List.of(permissionId, UUID.randomUUID()))),
                    tuple("permissionIds", CommonErrorCode.COMMON_INVALID_REFERENCE));

            //2. 같은 권한이 중복되면 오류를 반환하는지 확인
            assertViolations(() -> roleService.update(roleId, updateRequest(List.of(permissionId, permissionId))),
                    tuple("permissionIds", CommonErrorCode.COMMON_DUPLICATE_VALUE));

            //3. 저장하지 않았는지 확인
            verify(roleMapper, never()).update(any());
        }

        @Test
        void 필수_항목이_누락되었거나_길이_제한을_초과하면_수정할_수_없다() {
            //1. 이름과 권한 목록이 누락된 경우 입력 오류를 반환하는지 확인
            UUID roleId = existingRole("CONTENT_VIEWER", false).getId();
            assertInvalid(() -> roleService.update(roleId, new RoleUpdateRequest()), "update.request.name",
                    "update.request.permissionIds");

            //2. 이름이 101자, 설명이 256자이면 입력 오류를 반환하는지 확인
            RoleUpdateRequest tooLong = updateRequest(List.of());
            tooLong.setName("가".repeat(101));
            tooLong.setDescription("가".repeat(256));
            assertInvalid(() -> roleService.update(roleId, tooLong), "update.request.name",
                    "update.request.description");

            //3. 저장하지 않았는지 확인
            verify(roleMapper, never()).update(any());
        }

        @Test
        void 없는_역할은_404이다() {
            //1. 없는 역할을 수정하면 404인지 확인
            assertRoleNotFound(roleId -> roleService.update(roleId, updateRequest(List.of())));
        }

        @Test
        void 수정_권한이_없으면_403이다() {
            //1. 수정 권한이 없는 사용자로 로그인
            UUID roleId = existingRole("CONTENT_VIEWER", false).getId();
            loginWithout(RolePermissions.UPDATE);

            //2. 수정하면 403인지 확인
            assertForbidden(() -> roleService.update(roleId, updateRequest(List.of())), RolePermissions.UPDATE);
        }

        private RoleEntity systemAdminRole() {
            return existingRole(Roles.SYSTEM_ADMIN, true,
                    PermissionCatalog.SYSTEM_ADMIN_PERMISSIONS.toArray(String[]::new));
        }
    }

    @Nested
    @DisplayName("역할 삭제")
    class Delete {

        @Test
        void 부여되지_않은_역할을_부여한_권한과_함께_삭제한다() {
            //1. 사용자에게 부여되지 않은 역할을 삭제
            UUID roleId = existingRole("CONTENT_VIEWER", false, "notice:read").getId();
            roleService.delete(roleId);

            //2. 외래키가 있으므로 부여한 권한을 먼저, 역할을 다음에 삭제했는지 확인
            InOrder order = inOrder(roleMapper);
            order.verify(roleMapper).deleteRolePermissionsByRoleId(roleId);
            order.verify(roleMapper).delete(roleId);
        }

        @Test
        void 시스템_역할은_삭제할_수_없다() {
            //1. 사용자에게 부여되지 않았어도 시스템 역할이면 오류를 반환하는지 확인. 학습자 역할도 같다
            for (String code : List.of(Roles.LEARNER, Roles.SYSTEM_ADMIN)) {
                UUID roleId = existingRole(code, true).getId();
                assertRejected(() -> roleService.delete(roleId), CommonErrorCode.COMMON_SYSTEM_ROLE_PROTECTED);
            }

            //2. 삭제하지 않았는지 확인
            verify(roleMapper, never()).deleteRolePermissionsByRoleId(any());
            verify(roleMapper, never()).delete(any());
        }

        @Test
        void 사용자에게_부여된_역할은_삭제할_수_없다() {
            //1. 한 명에게 부여된 역할 준비
            RoleEntity role = existingRole("CONTENT_VIEWER", false);
            role.setUserCount(1);

            //2. 삭제하면 오류를 반환하고 삭제하지 않았는지 확인
            assertRejected(() -> roleService.delete(role.getId()), CommonErrorCode.COMMON_ROLE_IN_USE);
            verify(roleMapper, never()).deleteRolePermissionsByRoleId(any());
            verify(roleMapper, never()).delete(any());
        }

        @Test
        void 없는_역할은_404이다() {
            //1. 없는 역할을 삭제하면 404인지 확인
            assertRoleNotFound(roleId -> roleService.delete(roleId));
        }

        @Test
        void 삭제_권한이_없으면_403이다() {
            //1. 삭제 권한이 없는 사용자로 로그인
            UUID roleId = existingRole("CONTENT_VIEWER", false).getId();
            loginWithout(RolePermissions.DELETE);

            //2. 삭제하면 403인지 확인
            assertForbidden(() -> roleService.delete(roleId), RolePermissions.DELETE);
        }
    }

    private static void assertRoleNotFound(Consumer<UUID> call) {
        UUID roleId = UUID.randomUUID();
        assertThatThrownBy(() -> call.accept(roleId)).isInstanceOfSatisfying(ApiException.class, e -> {
            assertThat(e.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
            assertThat(e.getDetails()).containsExactly(Map.entry("roleId", roleId));
        });
    }

    private static void assertRejected(ThrowingCallable call, CommonErrorCode code) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ApiException.class, e -> {
            assertThat(e.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
            assertThat(e.getCode()).isEqualTo(code);
        });
    }

    /** 요청 객체의 검증에서 난 입력 오류 */
    private static void assertInvalid(ThrowingCallable call, String... paths) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ConstraintViolationException.class,
                e -> assertThat(e.getConstraintViolations()).extracting(v -> v.getPropertyPath().toString())
                        .containsExactlyInAnyOrder(paths));
    }

    /** Service의 본문에서 난 입력 오류. 위반은 필드와 사유 코드이다. */
    private static void assertViolations(ThrowingCallable call, Tuple... violations) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ApiException.class, e -> {
            assertThat(e.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
            assertThat(e.getCode()).isEqualTo(CommonErrorCode.COMMON_VALIDATION_FAILED);
            assertThat(e.getViolations()).extracting(FieldViolation::field, FieldViolation::reason)
                    .containsExactly(violations);
        });
    }

    private static void assertForbidden(ThrowingCallable call, String permission) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ApiException.class, e -> {
            assertThat(e.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
            assertThat(e.getCode()).isEqualTo(CommonErrorCode.COMMON_FORBIDDEN);
            assertThat(e.getDetails()).containsEntry("permission", permission);
        });
    }

    /** 매퍼에 저장한 역할 */
    private RoleEntity savedRole() {
        ArgumentCaptor<RoleEntity> role = ArgumentCaptor.forClass(RoleEntity.class);
        verify(roleMapper).insert(role.capture());
        return role.getValue();
    }

    /** 매퍼에 저장한 역할 권한 */
    private List<RolePermissionEntity> savedRolePermissions(int count) {
        ArgumentCaptor<RolePermissionEntity> permissions = ArgumentCaptor.forClass(RolePermissionEntity.class);
        verify(roleMapper, times(count)).insertRolePermission(permissions.capture());
        return permissions.getAllValues();
    }

    private static RoleCreateRequest createRequest(String code) {
        RoleCreateRequest request = new RoleCreateRequest();
        request.setCode(code);
        request.setName("콘텐츠 담당자");
        return request;
    }

    private static RoleUpdateRequest updateRequest(List<UUID> permissionIds) {
        RoleUpdateRequest request = new RoleUpdateRequest();
        request.setName("콘텐츠 담당자");
        request.setPermissionIds(permissionIds);
        return request;
    }

    /** 매퍼가 반환할, 그 권한을 부여하는 역할 */
    private RoleEntity existingRole(String code, boolean system, String... permissionCodes) {
        RoleEntity role = role(code, system);
        List<UUID> permissionIds = permissionIds(permissionCodes);
        when(roleMapper.selectById(role.getId())).thenReturn(role);
        when(roleMapper.selectPermissionsByRoleId(role.getId()))
                .thenReturn(allPermissions.stream().filter(p -> permissionIds.contains(p.getId())).toList());
        return role;
    }

    private static RoleEntity role(String code, boolean system) {
        RoleEntity role = new RoleEntity();
        role.setId(UuidV7.next());
        role.setCode(code);
        role.setName(code + "의 이름");
        role.setSystem(system);
        role.setCreatedAt(CREATED_AT);
        role.setUpdatedAt(CREATED_AT);
        return role;
    }

    private static PermissionEntity permission(String code) {
        PermissionEntity permission = new PermissionEntity();
        permission.setId(UuidV7.next());
        permission.setResource(code.split(":")[0]);
        permission.setAction(code.split(":")[1]);
        return permission;
    }

    private List<UUID> permissionIds(String... codes) {
        return permissionIds(List.of(codes));
    }

    private List<UUID> permissionIds(Collection<String> codes) {
        return codes.stream().map(this::permissionId).toList();
    }

    private UUID permissionId(String code) {
        return allPermissions.stream().filter(p -> p.getCode().equals(code)).findFirst().orElseThrow().getId();
    }

    /** 그 권한만 없는 시스템 관리자로 로그인한다. */
    private static void loginWithout(String permission) {
        Set<String> permissions = new HashSet<>(PERMISSIONS);
        permissions.remove(permission);
        login(permissions);
    }

    private static void login(Set<String> permissions) {
        CurrentUser user = new CurrentUser(CURRENT_USER_ID, "tester", List.of(),
                Map.of(Roles.SYSTEM_ADMIN, permissions));
        SecurityContextHolder.getContext().setAuthentication(AuthContextLoader.authenticationOf(user));
    }
}
