package com.example.lms.identity.service;

import org.springframework.stereotype.Component;

import com.example.lms.identity.common.RolePermissions;
import com.example.lms.identity.common.UserRolePermissions;
import com.example.lms.identity.repository.UserMapper;

import lombok.RequiredArgsConstructor;

/**
 * 권한 관리자가 남아 있는지 판단한다. 사용자, 사용자의 역할, 역할의 권한을 변경하는 {@link UserService}와 {@link RoleService}가
 * 저장한 뒤에 묻는다. 판단만 답하며, 남지 않았을 때 예외로 변경을 되돌리는 일은 묻는 쪽이 한다.
 */
@Component
@RequiredArgsConstructor
public class PermissionManagerChecker {

    private final UserMapper mapper;

    /** 역할을 수정하는 권한과 사용자의 역할을 수정하는 권한을 가진 활성 사용자가 각각 한 명 이상 있는가. */
    public boolean exists() {
        return mapper.existsActiveByPermission(RolePermissions.UPDATE)
                && mapper.existsActiveByPermission(UserRolePermissions.UPDATE);
    }
}
