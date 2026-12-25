package com.example.lms.identity.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import com.example.lms.common.error.ApiException.FieldViolation;
import com.example.lms.common.error.ErrorMessages;
import com.example.lms.common.file.CsvUtil;
import com.example.lms.common.file.ExportFile;
import com.example.lms.common.file.ImportMode;
import com.example.lms.common.file.ImportResult;
import com.example.lms.common.file.ImportResult.RowError;
import com.example.lms.common.paging.PageQuery;
import com.example.lms.common.paging.PageResponse;
import com.example.lms.identity.common.RolePermissions;
import com.example.lms.identity.common.UserExceptions;
import com.example.lms.identity.common.UserPermissions;
import com.example.lms.identity.common.UserRolePermissions;
import com.example.lms.identity.repository.RoleMapper;
import com.example.lms.identity.repository.UserMapper;
import com.example.lms.identity.repository.dto.RoleEntity;
import com.example.lms.identity.repository.dto.UserEntity;
import com.example.lms.identity.repository.dto.UserExportEntity;
import com.example.lms.identity.repository.dto.UserQueryCriteria;
import com.example.lms.identity.repository.dto.UserRoleEntity;
import com.example.lms.identity.repository.dto.UserRoleExportEntity;
import com.example.lms.identity.service.dto.UserCreateRequest;
import com.example.lms.identity.service.dto.UserExportRequest;
import com.example.lms.identity.service.dto.UserImportRequest;
import com.example.lms.identity.service.dto.UserResponse;
import com.example.lms.identity.service.dto.UserResponse.GrantedRole;
import com.example.lms.identity.service.dto.UserRoleExportRequest;
import com.example.lms.identity.service.dto.UserRoleReplaceRequest;
import com.example.lms.identity.service.dto.UserRoleResponse;
import com.example.lms.identity.service.dto.UserSearchRequest;
import com.example.lms.identity.service.dto.UserSort;
import com.example.lms.identity.service.dto.UserUpdateRequest;
import com.example.lms.security.PublicApi;
import com.example.lms.security.RequirePermission;
import com.example.lms.security.Roles;
import com.example.lms.security.UserContextUtil;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;

/**
 * 사용자 관리. 사용자 계정을 조회, 생성, 수정하고 사용자에게 역할을 부여하고 회수한다. 추출과 일괄 등록도 맡는다. 역할 자체의 관리는
 * {@link RoleService}가, 로그인과 현재 사용자의 조회는 {@link AuthService}가 맡는다.
 */
@Service
@Validated
@RequiredArgsConstructor
@Transactional
public class UserService {

    private final UserMapper userMapper;
    private final RoleMapper roleMapper;
    private final PasswordEncoder passwordEncoder;
    private final ErrorMessages errorMessages;

    @RequirePermission(UserPermissions.READ)
    @Transactional(readOnly = true)
    public PageResponse<UserResponse> search(@Valid UserSearchRequest request) {
        //1. 조회
        UserQueryCriteria queryCriteria = createQueryCriteria(request);
        List<UserEntity> users = userMapper.selectList(queryCriteria);
        long total = userMapper.selectCount(queryCriteria);

        //2. 응답 생성 및 반환
        List<UserResponse> responses = toResponses(users);
        return PageResponse.of(responses, queryCriteria.getPage(), total);
    }

    private static UserQueryCriteria createQueryCriteria(UserSearchRequest request) {
        UserQueryCriteria queryCriteria = new UserQueryCriteria();
        queryCriteria.setRoleId(request.getRoleId());
        queryCriteria.setStatus(request.getStatus());
        queryCriteria.setKeyword(request.getKeyword());
        queryCriteria.setPage(PageQuery.of(request.getPage(), request.getSize(), UserSort.class, request.getSort()));
        return queryCriteria;
    }

    /** 활성 상태로 생성하고 학습자 역할을 함께 부여한다. */
    @RequirePermission(UserPermissions.CREATE)
    public UserResponse create(@Valid UserCreateRequest request) {
        //1. 요청 검증
        if (userMapper.selectByEmail(request.getEmail()) != null) {
            throw UserExceptions.duplicateEmail(request.getEmail());
        }

        //2. 생성
        UserEntity user = insert(request, findLearnerRoleOrThrow());

        //3. 응답 생성 및 반환
        return toResponse(user, userMapper.selectRolesByUserId(user.getId()));
    }

    /** 계정을 저장하고 학습자 역할을 부여한다. 자동으로 부여한 역할이므로 부여자는 없다. */
    private UserEntity insert(UserCreateRequest request, RoleEntity learnerRole) {
        UserEntity user = new UserEntity();
        user.setEmail(request.getEmail());
        user.setPasswordHash(passwordEncoder.encode(request.getInitialPassword()));
        user.setName(request.getName().trim());
        userMapper.insert(user);
        insertRole(user.getId(), learnerRole.getId(), null);
        return user;
    }

    private void insertRole(UUID userId, UUID roleId, UUID grantedBy) {
        UserRoleEntity userRole = new UserRoleEntity();
        userRole.setUserId(userId);
        userRole.setRoleId(roleId);
        userRole.setGrantedBy(grantedBy);
        userMapper.insertRole(userRole);
    }

    /** 학습자 역할은 삭제할 수 없는 기본 역할이다. 없으면 기본 데이터가 없는 DB이므로 서버 오류이다. */
    private RoleEntity findLearnerRoleOrThrow() {
        RoleEntity role = roleMapper.selectByCode(Roles.LEARNER);
        if (role == null) {
            throw new IllegalStateException("기본 역할이 없다: " + Roles.LEARNER);
        }
        return role;
    }

    /** 이름과 상태만 수정한다. 이메일, 비밀번호, 역할은 변경하지 않는다. */
    @RequirePermission(UserPermissions.UPDATE)
    public UserResponse update(@NotNull UUID userId, @Valid UserUpdateRequest request) {
        //1. 조회
        UserEntity user = findUserOrThrow(userId);

        //2. 수정
        //2.1 사용자 수정
        update(request, user);
        //2.2 권한 관리자가 남는지 확인. 남지 않으면 예외로 수정을 되돌린다
        if (!user.isActive() && !hasPermissionManager()) {
            throw UserExceptions.lastAdminRequired();
        }

        //3. 응답 생성 및 반환
        return toResponse(user, userMapper.selectRolesByUserId(userId));
    }

    private void update(UserUpdateRequest request, UserEntity user) {
        user.setName(request.getName().trim());
        user.setStatus(request.getStatus());
        user.setUpdatedAt(Instant.now());
        userMapper.update(user);
    }

    /** 역할을 수정하는 권한과 사용자의 역할을 수정하는 권한을 가진 활성 사용자가 각각 한 명 이상 있는가. */
    private boolean hasPermissionManager() {
        return userMapper.existsActiveByPermission(RolePermissions.UPDATE)
                && userMapper.existsActiveByPermission(UserRolePermissions.UPDATE);
    }

    /** 사용자 목록과 같은 조건으로 추출한다. 비밀번호 해시는 포함하지 않는다. */
    @RequirePermission(UserPermissions.EXPORT)
    @Transactional(readOnly = true)
    public ExportFile export(@Valid UserExportRequest request) {
        //1. 조회
        List<UserExportEntity> users = userMapper.selectExportList(createQueryCriteria(request));

        //2. 파일 생성 및 반환
        List<List<Object>> rows = users.stream().map(UserService::toExportRow).toList();
        return CsvUtil.toExportFile(request.getFormat(), "users",
                List.of("userId", "email", "name", "status", "roles", "createdAt"), rows);
    }

    /** 상한을 넘는지 확인할 수 있게 상한보다 한 건 많게 조회한다. */
    private static UserQueryCriteria createQueryCriteria(UserExportRequest request) {
        UserQueryCriteria queryCriteria = new UserQueryCriteria();
        queryCriteria.setRoleId(request.getRoleId());
        queryCriteria.setStatus(request.getStatus());
        queryCriteria.setKeyword(request.getKeyword());
        queryCriteria.setPage(PageQuery.of(0, ExportFile.MAX_ROWS + 1, UserSort.class, null));
        return queryCriteria;
    }

    private static List<Object> toExportRow(UserExportEntity user) {
        return Arrays.asList(user.getId(), user.getEmail(), user.getName(), user.getStatus(), user.getRoleCodes(),
                user.getCreatedAt());
    }

    /**
     * 파일의 행마다 계정을 생성하고 학습자 역할을 부여한다. 검증(validate)은 행별 오류를 응답하고 저장하지 않는다. 저장(commit)은 오류
     * 행이 하나라도 있으면 한 건도 저장하지 않고 오류를 반환한다.
     */
    @RequirePermission(UserPermissions.IMPORT)
    public ImportResult importFile(@Valid UserImportRequest request) {
        //1. 파일 읽기
        ImportMode mode = CsvUtil.toImportMode(request.getMode());
        List<UserCreateRequest> users = CsvUtil.read(request.getFile()).stream()
                .map(UserService::toCreateRequest)
                .toList();

        //2. 행 검증
        Map<Integer, List<FieldViolation>> violationsByRow = validateRows(users);
        if (mode == ImportMode.VALIDATE) {
            return toImportResult(mode, users.size(), violationsByRow);
        }
        if (!violationsByRow.isEmpty()) {
            throw UserExceptions.importFailed(violationsByRow);
        }

        //3. 생성
        RoleEntity learnerRole = findLearnerRoleOrThrow();
        users.forEach(user -> insert(user, learnerRole));

        //4. 응답 생성 및 반환
        ImportResult result = toImportResult(mode, users.size(), violationsByRow);
        result.setCreatedCount(users.size());
        return result;
    }

    private static UserCreateRequest toCreateRequest(Map<String, String> row) {
        UserCreateRequest request = new UserCreateRequest();
        request.setEmail(row.get("email"));
        request.setName(row.get("name"));
        request.setInitialPassword(row.get("initialPassword"));
        return request;
    }

    /** 행 번호(열 이름 행 다음이 1) → 그 행의 위반. 오류가 없는 행은 담지 않는다. 파일 안에서 이메일이 중복되면 뒤에 나온 행이 오류이다. */
    private Map<Integer, List<FieldViolation>> validateRows(List<UserCreateRequest> users) {
        Map<Integer, List<FieldViolation>> violationsByRow = new LinkedHashMap<>();
        Set<String> emails = new HashSet<>();
        for (int i = 0; i < users.size(); i++) {
            String email = users.get(i).getEmail();
            List<FieldViolation> violations = new ArrayList<>(UserImportValidator.validate(users.get(i)));
            if (email != null && (!emails.add(email.toLowerCase(Locale.ROOT))
                    || userMapper.selectByEmail(email) != null)) {
                violations.add(UserImportValidator.duplicateEmail(email));
            }
            if (!violations.isEmpty()) {
                violationsByRow.put(i + 1, violations);
            }
        }
        return violationsByRow;
    }

    private ImportResult toImportResult(ImportMode mode, int totalRows,
            Map<Integer, List<FieldViolation>> violationsByRow) {
        ImportResult result = new ImportResult();
        result.setMode(mode);
        result.setTotalRows(totalRows);
        result.setValidRows(totalRows - violationsByRow.size());
        result.setErrorRows(violationsByRow.size());
        violationsByRow.forEach((row, violations) -> violations.forEach(
                violation -> result.getErrors().add(toRowError(row, violation))));
        return result;
    }

    private RowError toRowError(int row, FieldViolation violation) {
        RowError error = new RowError();
        error.setRow(row);
        error.setField(violation.field());
        error.setReason(errorMessages.fieldError(violation.field(), violation.value(), violation.reason(),
                violation.params()).getReason());
        return error;
    }

    @RequirePermission(UserRolePermissions.READ)
    @Transactional(readOnly = true)
    public List<UserRoleResponse> searchRoles(@NotNull UUID userId) {
        //1. 조회
        findUserOrThrow(userId);
        List<UserRoleEntity> userRoles = userMapper.selectRolesByUserId(userId);

        //2. 응답 생성 및 반환
        return userRoles.stream().map(UserService::toRoleResponse).toList();
    }

    /** 전체 교체이다. 빈 목록이면 모든 역할을 회수한다. 이미 가진 역할은 부여 일시와 부여자를 유지한다. */
    @RequirePermission(UserRolePermissions.UPDATE)
    public List<UserRoleResponse> replaceRoles(@NotNull UUID userId, @Valid UserRoleReplaceRequest request) {
        //1. 조회
        findUserOrThrow(userId);

        //2. 요청 검증
        List<UUID> roleIds = request.getRoleIds();
        if (new HashSet<>(roleIds).size() != roleIds.size()) {
            throw UserExceptions.duplicateRoles(roleIds);
        }
        if (!existsAllRoles(roleIds)) {
            throw UserExceptions.invalidRoles(roleIds);
        }

        //3. 수정
        //3.1 역할 교체
        replaceRoles(userId, roleIds);
        //3.2 권한 관리자가 남는지 확인. 남지 않으면 예외로 수정을 되돌린다
        if (!hasPermissionManager()) {
            throw UserExceptions.lastAdminRequired();
        }

        //4. 응답 생성 및 반환
        return userMapper.selectRolesByUserId(userId).stream().map(UserService::toRoleResponse).toList();
    }

    private boolean existsAllRoles(List<UUID> roleIds) {
        if (roleIds.isEmpty()) {
            return true;
        }
        return roleIds.stream().noneMatch(id -> id == null) && roleMapper.selectCountByIds(roleIds) == roleIds.size();
    }

    /** 빠진 역할만 회수하고 새 역할만 부여한다. */
    private void replaceRoles(UUID userId, List<UUID> roleIds) {
        Set<UUID> before = userMapper.selectRolesByUserId(userId).stream()
                .map(UserRoleEntity::getRoleId)
                .collect(Collectors.toSet());
        before.stream().filter(id -> !roleIds.contains(id)).forEach(id -> userMapper.deleteRole(userId, id));
        UUID currentUserId = UserContextUtil.getCurrentUserId();
        roleIds.stream().filter(id -> !before.contains(id)).forEach(id -> insertRole(userId, id, currentUserId));
    }

    @RequirePermission(UserRolePermissions.DELETE)
    public void revokeRole(@NotNull UUID userId, @NotNull UUID roleId) {
        //1. 조회
        findUserOrThrow(userId);

        //2. 회수
        //2.1 역할 회수
        if (userMapper.deleteRole(userId, roleId) == 0) {
            throw UserExceptions.roleNotGranted(roleId);
        }
        //2.2 권한 관리자가 남는지 확인. 남지 않으면 예외로 회수를 되돌린다
        if (!hasPermissionManager()) {
            throw UserExceptions.lastAdminRequired();
        }
    }

    /** 지금 부여되어 있는 역할만 추출한다. 회수한 역할은 기록이 남지 않는다. */
    @RequirePermission(UserRolePermissions.EXPORT)
    @Transactional(readOnly = true)
    public ExportFile exportRoles(@Valid UserRoleExportRequest request) {
        //1. 조회. 상한을 넘는지 확인할 수 있게 상한보다 한 건 많게 조회한다
        List<UserRoleExportEntity> userRoles = userMapper.selectRoleExportList(ExportFile.MAX_ROWS + 1);

        //2. 파일 생성 및 반환
        List<List<Object>> rows = userRoles.stream().map(UserService::toRoleExportRow).toList();
        return CsvUtil.toExportFile(request.getFormat(), "user-roles",
                List.of("userId", "email", "name", "roleId", "roleCode", "roleName", "grantedAt", "grantedBy"), rows);
    }

    private static List<Object> toRoleExportRow(UserRoleExportEntity userRole) {
        return Arrays.asList(userRole.getUserId(), userRole.getUserEmail(), userRole.getUserName(),
                userRole.getRoleId(), userRole.getRoleCode(), userRole.getRoleName(), userRole.getGrantedAt(),
                userRole.getGrantedBy());
    }

    /**
     * 이 역할이 필요한 담당자로 지정할 수 있는 사용자인가. 활성 사용자이고 그 역할을 가졌으면 true이다. 다른 모듈이 담당자를 지정할 때
     * 묻는다. 묻는 사용자에게 사용자 조회 권한이 있는지에 기대지 않도록 권한을 요구하지 않는다. 판단만 답하며, 아닐 때 어떻게 응답할지는
     * 묻는 쪽이 정한다. 사용자가 없을 때도 false이다.
     */
    @PublicApi
    @Transactional(readOnly = true)
    public boolean isAssignable(@NotNull UUID userId, @NotNull String roleCode) {
        return userMapper.existsActiveByRole(userId, roleCode);
    }

    private UserEntity findUserOrThrow(UUID userId) {
        UserEntity user = userMapper.selectById(userId);
        if (user == null) {
            throw UserExceptions.notFound(userId);
        }
        return user;
    }

    /** 사용자마다 가진 역할을 함께 담는다. 역할은 사용자 수와 관계없이 한 번에 조회한다. */
    private List<UserResponse> toResponses(List<UserEntity> users) {
        if (users.isEmpty()) {
            return List.of();
        }
        List<UUID> userIds = users.stream().map(UserEntity::getId).toList();
        Map<UUID, List<UserRoleEntity>> rolesByUserId = userMapper.selectRolesByUserIds(userIds).stream()
                .collect(Collectors.groupingBy(UserRoleEntity::getUserId));
        return users.stream()
                .map(user -> toResponse(user, rolesByUserId.getOrDefault(user.getId(), List.of())))
                .toList();
    }

    private static UserResponse toResponse(UserEntity user, List<UserRoleEntity> userRoles) {
        UserResponse response = new UserResponse();
        response.setUserId(user.getId());
        response.setName(user.getName());
        response.setEmail(user.getEmail());
        response.setRoles(userRoles.stream().map(UserService::toGrantedRole).toList());
        response.setStatus(user.getStatus());
        response.setCreatedAt(user.getCreatedAt());
        return response;
    }

    private static GrantedRole toGrantedRole(UserRoleEntity userRole) {
        GrantedRole grantedRole = new GrantedRole();
        grantedRole.setId(userRole.getRoleId());
        grantedRole.setCode(userRole.getRoleCode());
        return grantedRole;
    }

    private static UserRoleResponse toRoleResponse(UserRoleEntity userRole) {
        UserRoleResponse response = new UserRoleResponse();
        response.setUserId(userRole.getUserId());
        response.setRoleId(userRole.getRoleId());
        response.setRoleCode(userRole.getRoleCode());
        response.setRoleName(userRole.getRoleName());
        response.setGrantedAt(userRole.getGrantedAt());
        response.setGrantedBy(userRole.getGrantedBy());
        return response;
    }
}
