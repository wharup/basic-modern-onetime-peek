package com.example.lms.identity.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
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
import com.example.lms.common.util.UuidV7;
import com.example.lms.identity.common.EmailUtil;
import com.example.lms.identity.common.UserExceptions;
import com.example.lms.identity.repository.RoleMapper;
import com.example.lms.identity.repository.UserMapper;
import com.example.lms.identity.repository.dto.RoleEntity;
import com.example.lms.identity.repository.dto.UserEntity;
import com.example.lms.identity.repository.dto.UserExportEntity;
import com.example.lms.identity.repository.dto.UserQueryCriteria;
import com.example.lms.identity.repository.dto.UserRoleEntity;
import com.example.lms.identity.repository.dto.UserRoleExportEntity;
import com.example.lms.identity.repository.dto.UserStatus;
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
import com.example.lms.security.Permissions;
import com.example.lms.security.RequirePermission;
import com.example.lms.security.Roles;
import com.example.lms.security.SystemAccount;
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
    private final UserImportValidator userImportValidator;
    private final PermissionManagerChecker permissionManagerChecker;

    @RequirePermission(Permissions.USER_READ)
    @Transactional(readOnly = true)
    public PageResponse<UserResponse> search(@Valid UserSearchRequest request) {
        //1. 조회
        UserQueryCriteria queryCriteria = createQueryCriteria(request);
        List<UserEntity> users = userMapper.selectList(queryCriteria);
        long total = userMapper.selectCount(queryCriteria);

        //2. 역할 조회. 사용자 수와 관계없이 한 번에 조회한다
        List<UserRoleEntity> userRoles = users.isEmpty() ? List.of()
                : userMapper.selectRolesByUserIds(users.stream().map(UserEntity::getId).toList());

        //3. 응답 생성 및 반환
        List<UserResponse> responses = toResponses(users, userRoles);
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
    @RequirePermission(Permissions.USER_CREATE)
    public UserResponse create(@Valid UserCreateRequest request) {
        //1. 요청 검증
        if (userMapper.selectByEmail(EmailUtil.normalize(request.getEmail())) != null) {
            throw UserExceptions.duplicateEmail(request.getEmail());
        }

        //2. 생성
        UserEntity user = insert(request, findLearnerRoleOrThrow());

        //3. 역할 조회
        List<UserRoleEntity> userRoles = userMapper.selectRolesByUserId(user.getId());

        //4. 응답 생성 및 반환
        return toResponse(user, userRoles);
    }

    /** 이름과 상태만 수정한다. 이메일, 비밀번호, 역할은 변경하지 않는다. 시스템 계정은 수정할 수 없다. */
    @RequirePermission(Permissions.USER_UPDATE)
    public UserResponse update(@NotNull UUID userId, @Valid UserUpdateRequest request) {
        //1. 조회
        UserEntity user = findUserOrThrow(userId);

        //2. 요청 검증
        if (SystemAccount.isSystemAccount(userId)) {
            throw UserExceptions.systemAccountProtected();
        }

        //3. 수정
        //3.1 사용자 수정
        update(request, user);
        //3.2 권한 관리자가 남는지 확인. 남지 않으면 예외로 수정을 되돌린다
        if (!user.isActive() && !permissionManagerChecker.exists()) {
            throw UserExceptions.lastAdminRequired();
        }

        //4. 역할 조회
        List<UserRoleEntity> userRoles = userMapper.selectRolesByUserId(userId);

        //5. 응답 생성 및 반환
        return toResponse(user, userRoles);
    }

    private void update(UserUpdateRequest request, UserEntity user) {
        user.setName(request.getName().trim());
        user.setStatus(request.getStatus());
        user.setUpdatedAt(Instant.now());
        userMapper.update(user);
    }

    /** 사용자 목록과 같은 조건으로 추출한다. 비밀번호 해시는 포함하지 않는다. */
    @RequirePermission(Permissions.USER_EXPORT)
    @Transactional(readOnly = true)
    public ExportFile export(@Valid UserExportRequest request) {
        //1. 조회
        List<UserExportEntity> users = userMapper.selectExportList(createQueryCriteria(request));

        //2. 파일 생성 및 반환
        List<List<Object>> rows = users.stream().map(UserService::toExportRow).toList();
        return CsvUtil.toExportFile(request.getFormat(), "users",
                List.of("userId", "email", "name", "status", "roles", "createdAt"), rows);
    }

    private static UserQueryCriteria createQueryCriteria(UserExportRequest request) {
        UserQueryCriteria queryCriteria = new UserQueryCriteria();
        queryCriteria.setRoleId(request.getRoleId());
        queryCriteria.setStatus(request.getStatus());
        queryCriteria.setKeyword(request.getKeyword());
        queryCriteria.setPage(PageQuery.forExport(UserSort.class));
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
    @RequirePermission(Permissions.USER_IMPORT)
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
            String normalized = email == null ? null : EmailUtil.normalize(email);
            List<FieldViolation> violations = new ArrayList<>(userImportValidator.validate(users.get(i)));
            if (normalized != null && (!emails.add(normalized) || userMapper.selectByEmail(normalized) != null)) {
                violations.add(userImportValidator.duplicateEmail(email));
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

    /** 계정을 저장하고 학습자 역할을 부여한다. 자동으로 부여한 역할이므로 부여자는 없다. */
    private UserEntity insert(UserCreateRequest request, RoleEntity learnerRole) {
        Instant now = Instant.now();
        UserEntity user = new UserEntity();
        user.setId(UuidV7.next());
        user.setEmail(EmailUtil.normalize(request.getEmail()));
        user.setPasswordHash(passwordEncoder.encode(request.getInitialPassword()));
        user.setName(request.getName().trim());
        user.setStatus(UserStatus.ACTIVE);
        user.setCreatedAt(now);
        user.setUpdatedAt(now);
        userMapper.insert(user);
        insertRole(user.getId(), learnerRole.getId(), null);
        return user;
    }

    /** 학습자 역할은 삭제할 수 없는 기본 역할이다. 없으면 기본 데이터가 없는 DB이므로 서버 오류이다. */
    private RoleEntity findLearnerRoleOrThrow() {
        RoleEntity role = roleMapper.selectByCode(Roles.LEARNER);
        if (role == null) {
            throw new IllegalStateException("기본 역할이 없다: " + Roles.LEARNER);
        }
        return role;
    }

    @RequirePermission(Permissions.USER_ROLE_READ)
    @Transactional(readOnly = true)
    public List<UserRoleResponse> searchRoles(@NotNull UUID userId) {
        //1. 조회
        findUserOrThrow(userId);
        List<UserRoleEntity> userRoles = userMapper.selectRolesByUserId(userId);

        //2. 응답 생성 및 반환
        return userRoles.stream().map(UserService::toRoleResponse).toList();
    }

    /**
     * 전체 교체이다. 빈 목록이면 모든 역할을 회수한다. 이미 가진 역할은 부여 일시와 부여자를 유지한다. 시스템 계정의 역할은 변경할 수
     * 없다.
     */
    @RequirePermission(Permissions.USER_ROLE_UPDATE)
    public List<UserRoleResponse> replaceRoles(@NotNull UUID userId, @Valid UserRoleReplaceRequest request) {
        //1. 조회
        findUserOrThrow(userId);

        //2. 요청 검증
        if (SystemAccount.isSystemAccount(userId)) {
            throw UserExceptions.systemAccountProtected();
        }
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
        if (!permissionManagerChecker.exists()) {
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

    private void insertRole(UUID userId, UUID roleId, UUID grantedBy) {
        UserRoleEntity userRole = new UserRoleEntity();
        userRole.setUserId(userId);
        userRole.setRoleId(roleId);
        userRole.setGrantedAt(Instant.now());
        userRole.setGrantedBy(grantedBy);
        userMapper.insertRole(userRole);
    }

    @RequirePermission(Permissions.USER_ROLE_DELETE)
    public void revokeRole(@NotNull UUID userId, @NotNull UUID roleId) {
        //1. 조회
        findUserOrThrow(userId);

        //2. 요청 검증
        if (SystemAccount.isSystemAccount(userId)) {
            throw UserExceptions.systemAccountProtected();
        }

        //3. 회수
        //3.1 역할 회수
        if (userMapper.deleteRole(userId, roleId) == 0) {
            throw UserExceptions.roleNotGranted(roleId);
        }
        //3.2 권한 관리자가 남는지 확인. 남지 않으면 예외로 회수를 되돌린다
        if (!permissionManagerChecker.exists()) {
            throw UserExceptions.lastAdminRequired();
        }
    }

    /** 지금 부여되어 있는 역할만 추출한다. 회수한 역할은 기록이 남지 않는다. */
    @RequirePermission(Permissions.USER_ROLE_EXPORT)
    @Transactional(readOnly = true)
    public ExportFile exportRoles(@Valid UserRoleExportRequest request) {
        //1. 조회
        List<UserRoleExportEntity> userRoles = userMapper.selectRoleExportList(PageQuery.forExport());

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

    private UserEntity findUserOrThrow(UUID userId) {
        UserEntity user = userMapper.selectById(userId);
        if (user == null) {
            throw UserExceptions.notFound(userId);
        }
        return user;
    }

    /** 사용자마다 자기 역할을 함께 담는다. */
    private static List<UserResponse> toResponses(List<UserEntity> users, List<UserRoleEntity> userRoles) {
        Map<UUID, List<UserRoleEntity>> rolesByUserId = userRoles.stream()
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
