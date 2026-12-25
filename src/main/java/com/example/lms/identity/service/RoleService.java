package com.example.lms.identity.service;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import com.example.lms.common.paging.PageQuery;
import com.example.lms.common.paging.PageResponse;
import com.example.lms.identity.common.PermissionCatalog;
import com.example.lms.identity.common.RoleExceptions;
import com.example.lms.identity.common.RolePermissions;
import com.example.lms.identity.common.UserExceptions;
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
import com.example.lms.security.RequirePermission;
import com.example.lms.security.Roles;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;

/**
 * 역할 관리. 역할을 조회, 생성, 수정, 삭제하고 역할이 부여하는 권한을 설정한다. 권한은 코드로 정의되어 있어 조회만 한다. 사용자에게
 * 역할을 부여하고 회수하는 일은 {@link UserService}가 맡는다.
 */
@Service
@Validated
@RequiredArgsConstructor
@Transactional
public class RoleService {

    private final RoleMapper roleMapper;
    private final UserMapper userMapper;

    @RequirePermission(RolePermissions.READ)
    @Transactional(readOnly = true)
    public PageResponse<RoleResponse> search(@Valid RoleSearchRequest request) {
        //1. 조회
        RoleQueryCriteria queryCriteria = createQueryCriteria(request);
        List<RoleEntity> roles = roleMapper.selectList(queryCriteria);
        long total = roleMapper.selectCount(queryCriteria);

        //2. 응답 생성 및 반환
        List<RoleResponse> responses = roles.stream().map(RoleService::toResponse).toList();
        return PageResponse.of(responses, queryCriteria.getPage(), total);
    }

    private static RoleQueryCriteria createQueryCriteria(RoleSearchRequest request) {
        RoleQueryCriteria queryCriteria = new RoleQueryCriteria();
        queryCriteria.setKeyword(request.getKeyword());
        queryCriteria.setPage(PageQuery.of(request.getPage(), request.getSize(), RoleSort.class, request.getSort()));
        return queryCriteria;
    }

    @RequirePermission(RolePermissions.READ)
    @Transactional(readOnly = true)
    public RoleResponse get(@NotNull UUID roleId) {
        //1. 조회
        RoleEntity role = findRoleOrThrow(roleId);
        List<PermissionEntity> permissions = roleMapper.selectPermissionsByRoleId(roleId);

        //2. 응답 생성 및 반환
        return toResponse(role, permissions);
    }

    /** 생성한 역할은 시스템 역할이 아니다. 권한 없이 생성할 수 있다. */
    @RequirePermission(RolePermissions.CREATE)
    public RoleResponse create(@Valid RoleCreateRequest request) {
        //1. 요청 검증
        if (roleMapper.selectByCode(request.getCode()) != null) {
            throw RoleExceptions.duplicateCode();
        }
        List<UUID> permissionIds = request.getPermissionIds() == null ? List.of() : request.getPermissionIds();
        if (hasDuplicate(permissionIds)) {
            throw RoleExceptions.duplicatePermissions(permissionIds);
        }
        List<PermissionEntity> permissions = findPermissions(permissionIds);
        if (permissions.size() != permissionIds.size()) {
            throw RoleExceptions.invalidPermissions(permissionIds);
        }

        //2. 생성
        //2.1 역할 저장
        RoleEntity role = insert(request);
        //2.2 권한 부여
        permissions.forEach(permission -> insertRolePermission(role.getId(), permission.getId()));

        //3. 응답 생성 및 반환
        role.setPermissionCount(permissions.size());
        return toResponse(role, permissions);
    }

    private RoleEntity insert(RoleCreateRequest request) {
        RoleEntity role = new RoleEntity();
        role.setCode(request.getCode());
        role.setName(request.getName().trim());
        role.setDescription(request.getDescription());
        roleMapper.insert(role);
        return role;
    }

    private void insertRolePermission(UUID roleId, UUID permissionId) {
        RolePermissionEntity rolePermission = new RolePermissionEntity();
        rolePermission.setRoleId(roleId);
        rolePermission.setPermissionId(permissionId);
        roleMapper.insertRolePermission(rolePermission);
    }

    /** 전체 교체이다. 코드와 시스템 역할 여부는 변경하지 않는다. 이미 부여한 권한은 부여한 일시를 유지한다. */
    @RequirePermission(RolePermissions.UPDATE)
    public RoleResponse update(@NotNull UUID roleId, @Valid RoleUpdateRequest request) {
        //1. 조회
        RoleEntity role = findRoleOrThrow(roleId);

        //2. 요청 검증
        List<UUID> permissionIds = request.getPermissionIds();
        if (hasDuplicate(permissionIds)) {
            throw RoleExceptions.duplicatePermissions(permissionIds);
        }
        List<PermissionEntity> permissions = findPermissions(permissionIds);
        if (permissions.size() != permissionIds.size()) {
            throw RoleExceptions.invalidPermissions(permissionIds);
        }
        if (role.getCode().equals(Roles.SYSTEM_ADMIN) && !containsSystemAdminPermissions(permissions)) {
            throw RoleExceptions.systemRoleProtected();
        }

        //3. 수정
        //3.1 역할 수정
        update(request, role);
        //3.2 권한 교체
        replacePermissions(roleId, permissions);
        //3.3 권한 관리자가 남는지 확인. 남지 않으면 예외로 수정을 되돌린다
        if (!hasPermissionManager()) {
            throw UserExceptions.lastAdminRequired();
        }

        //4. 응답 생성 및 반환
        role.setPermissionCount(permissions.size());
        return toResponse(role, permissions);
    }

    private static boolean containsSystemAdminPermissions(List<PermissionEntity> permissions) {
        Set<String> codes = permissions.stream().map(PermissionEntity::getCode).collect(Collectors.toSet());
        return codes.containsAll(PermissionCatalog.SYSTEM_ADMIN_PERMISSIONS);
    }

    private void update(RoleUpdateRequest request, RoleEntity role) {
        role.setName(request.getName().trim());
        role.setDescription(request.getDescription());
        role.setUpdatedAt(Instant.now());
        roleMapper.update(role);
    }

    /** 빠진 권한만 삭제하고 새 권한만 추가한다. */
    private void replacePermissions(UUID roleId, List<PermissionEntity> permissions) {
        Set<UUID> before = toIds(roleMapper.selectPermissionsByRoleId(roleId));
        Set<UUID> after = toIds(permissions);
        before.stream().filter(id -> !after.contains(id)).forEach(id -> roleMapper.deleteRolePermission(roleId, id));
        after.stream().filter(id -> !before.contains(id)).forEach(id -> insertRolePermission(roleId, id));
    }

    private static Set<UUID> toIds(List<PermissionEntity> permissions) {
        return permissions.stream().map(PermissionEntity::getId).collect(Collectors.toSet());
    }

    /** 역할을 수정하는 권한과 사용자의 역할을 수정하는 권한을 가진 활성 사용자가 각각 한 명 이상 있는가. */
    private boolean hasPermissionManager() {
        return userMapper.existsActiveByPermission(RolePermissions.UPDATE)
                && userMapper.existsActiveByPermission(UserRolePermissions.UPDATE);
    }

    /** 시스템 역할과 사용자에게 부여된 역할은 삭제할 수 없다. */
    @RequirePermission(RolePermissions.DELETE)
    public void delete(@NotNull UUID roleId) {
        //1. 조회
        RoleEntity role = findRoleOrThrow(roleId);

        //2. 요청 검증
        if (role.isSystem()) {
            throw RoleExceptions.systemRoleProtected();
        }
        if (role.getUserCount() > 0) {
            throw RoleExceptions.inUse();
        }

        //3. 삭제
        //3.1 부여한 권한 삭제
        roleMapper.deleteRolePermissionsByRoleId(roleId);
        //3.2 역할 삭제
        roleMapper.delete(roleId);
    }

    @RequirePermission(RolePermissions.READ)
    @Transactional(readOnly = true)
    public List<PermissionResponse> searchPermissions() {
        //1. 조회
        List<PermissionEntity> permissions = roleMapper.selectPermissionList();

        //2. 응답 생성 및 반환
        return permissions.stream().map(RoleService::toPermissionResponse).toList();
    }

    private RoleEntity findRoleOrThrow(UUID roleId) {
        RoleEntity role = roleMapper.selectById(roleId);
        if (role == null) {
            throw RoleExceptions.notFound(roleId);
        }
        return role;
    }

    private static boolean hasDuplicate(List<UUID> ids) {
        return new HashSet<>(ids).size() != ids.size();
    }

    /** 주어진 ID의 권한. 존재하지 않는 ID가 있으면 그만큼 적게 반환한다. */
    private List<PermissionEntity> findPermissions(List<UUID> permissionIds) {
        Set<UUID> ids = new HashSet<>(permissionIds);
        return roleMapper.selectPermissionList().stream().filter(p -> ids.contains(p.getId())).toList();
    }

    private static RoleResponse toResponse(RoleEntity role) {
        RoleResponse response = new RoleResponse();
        response.setId(role.getId());
        response.setCode(role.getCode());
        response.setName(role.getName());
        response.setDescription(role.getDescription());
        response.setSystem(role.isSystem());
        response.setUserCount(role.getUserCount());
        response.setPermissionCount(role.getPermissionCount());
        return response;
    }

    private static RoleResponse toResponse(RoleEntity role, List<PermissionEntity> permissions) {
        RoleResponse response = toResponse(role);
        response.setPermissions(permissions.stream().map(RoleService::toGrantedPermission).toList());
        return response;
    }

    private static GrantedPermission toGrantedPermission(PermissionEntity permission) {
        GrantedPermission grantedPermission = new GrantedPermission();
        grantedPermission.setId(permission.getId());
        grantedPermission.setCode(permission.getCode());
        return grantedPermission;
    }

    private static PermissionResponse toPermissionResponse(PermissionEntity permission) {
        PermissionResponse response = new PermissionResponse();
        response.setId(permission.getId());
        response.setCode(permission.getCode());
        response.setResource(permission.getResource());
        response.setAction(permission.getAction());
        response.setDescription(permission.getDescription());
        return response;
    }
}
