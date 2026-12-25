package com.example.lms.identity.service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import com.example.lms.identity.common.AuthExceptions;
import com.example.lms.identity.common.EmailUtil;
import com.example.lms.identity.repository.UserMapper;
import com.example.lms.identity.repository.dto.UserEntity;
import com.example.lms.identity.repository.dto.UserRolePermissionEntity;
import com.example.lms.identity.service.dto.AuthContextResponse;
import com.example.lms.identity.service.dto.AuthContextResponse.CurrentRole;
import com.example.lms.identity.service.dto.LoginRequest;
import com.example.lms.identity.service.dto.LoginResponse;
import com.example.lms.security.CurrentUser;
import com.example.lms.security.CurrentUser.RoleInfo;
import com.example.lms.security.CurrentUserLoader;
import com.example.lms.security.JwtService;
import com.example.lms.security.PublicApi;
import com.example.lms.security.SystemAccount;
import com.example.lms.security.UserContextUtil;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/**
 * 인증. 로그인, 현재 사용자의 역할과 권한 조회, 토큰으로 온 요청의 인증 정보 조회를 맡는다. 모두 권한을 요구하지 않는다. 사용자
 * 계정의 관리는 {@link UserService}가 맡는다.
 */
@Service
@Validated
@RequiredArgsConstructor
public class AuthService implements CurrentUserLoader {

    private static final String TOKEN_TYPE = "Bearer";

    private final UserMapper mapper;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    /** 개발 편의를 위한 API이다. 로그인은 설계 범위 밖이다. 토큰에는 사용자 ID만 담는다. 시스템 계정으로는 로그인할 수 없다. */
    @PublicApi
    @Transactional(readOnly = true)
    public LoginResponse login(@Valid LoginRequest request) {
        //1. 조회 및 비밀번호 확인
        UserEntity user = mapper.selectByEmail(EmailUtil.normalize(request.getEmail()));
        if (user == null || !user.isActive() || SystemAccount.isSystemAccount(user.getId())
                || !passwordEncoder.matches(request.getPassword(), user.getPasswordHash())) {
            throw AuthExceptions.loginFailed();
        }

        //2. 응답 생성 및 반환
        LoginResponse response = new LoginResponse();
        response.setAccessToken(jwtService.issue(user.getId()));
        response.setTokenType(TOKEN_TYPE);
        response.setExpiresInSec(jwtService.ttlSeconds());
        return response;
    }

    /** 요청의 인증 정보에 있는 값으로 응답한다. 인증 정보는 요청마다 DB에서 읽으므로 다시 조회하지 않는다. */
    @PublicApi
    public AuthContextResponse getContext() {
        return toResponse(UserContextUtil.getCurrentUser());
    }

    private static AuthContextResponse toResponse(CurrentUser currentUser) {
        AuthContextResponse response = new AuthContextResponse();
        response.setUserId(currentUser.getId());
        response.setName(currentUser.getName());
        response.setRoles(currentUser.getRoles().stream().map(AuthService::toCurrentRole).toList());
        response.setPermissions(List.copyOf(currentUser.permissions()));
        return response;
    }

    private static CurrentRole toCurrentRole(RoleInfo role) {
        CurrentRole currentRole = new CurrentRole();
        currentRole.setId(role.getId());
        currentRole.setCode(role.getCode());
        currentRole.setName(role.getName());
        return currentRole;
    }

    /**
     * 토큰의 사용자 ID로 인증 정보(사용자, 역할, 역할별 권한)를 조회한다. 인증하기 전에 불리므로 권한을 요구하지 않는다. 요청마다
     * 조회하므로 역할과 권한의 변경은 발급된 토큰에도 다음 요청부터 반영된다. 사용자가 없거나 비활성이면 null이다.
     */
    @Override
    @PublicApi
    @Transactional(readOnly = true)
    public CurrentUser loadCurrentUser(UUID userId) {
        //1. 조회
        UserEntity user = mapper.selectById(userId);
        if (user == null || !user.isActive()) {
            return null;
        }
        List<UserRolePermissionEntity> rolePermissions = mapper.selectRolePermissionsByUserId(userId);

        //2. 인증 정보 생성 및 반환
        return toCurrentUser(user, rolePermissions);
    }

    /** 권한이 하나도 없는 역할도 가진 역할에 포함한다. 역할을 가졌는지는 역할별 권한의 키로 판단하기 때문이다. */
    private static CurrentUser toCurrentUser(UserEntity user, List<UserRolePermissionEntity> rolePermissions) {
        List<RoleInfo> roles = new ArrayList<>();
        Map<String, Set<String>> permissionsByRole = new LinkedHashMap<>();
        for (UserRolePermissionEntity rolePermission : rolePermissions) {
            String roleCode = rolePermission.getRoleCode();
            if (!permissionsByRole.containsKey(roleCode)) {
                permissionsByRole.put(roleCode, new TreeSet<>());
                roles.add(new RoleInfo(rolePermission.getRoleId(), roleCode, rolePermission.getRoleName()));
            }
            if (rolePermission.getPermission() != null) {
                permissionsByRole.get(roleCode).add(rolePermission.getPermission());
            }
        }
        return new CurrentUser(user.getId(), user.getName(), roles, permissionsByRole);
    }
}
