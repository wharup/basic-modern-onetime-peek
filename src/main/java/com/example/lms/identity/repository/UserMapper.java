package com.example.lms.identity.repository;

import java.util.List;
import java.util.UUID;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.example.lms.common.paging.PageQuery;
import com.example.lms.identity.repository.dto.UserEntity;
import com.example.lms.identity.repository.dto.UserExportEntity;
import com.example.lms.identity.repository.dto.UserQueryCriteria;
import com.example.lms.identity.repository.dto.UserRoleEntity;
import com.example.lms.identity.repository.dto.UserRoleExportEntity;
import com.example.lms.identity.repository.dto.UserRolePermissionEntity;

/**
 * 사용자 매퍼. 사용자와 사용자에게 부여된 역할을 다룬다. SQL은 resources/mapper/identity/UserMapper.xml에 있다.
 * 역할과 권한은 {@link RoleMapper}가 맡는다.
 */
@Mapper
public interface UserMapper {

    int insert(UserEntity user);

    int update(UserEntity user);

    UserEntity selectById(@Param("id") UUID id);

    /**
     * 이메일 전체가 같은 사용자를 찾는다. 이메일은 소문자로 저장하므로 소문자로 변환한 값을 넘긴다. 비밀번호를 대조할 수 있게
     * 비밀번호 해시도 읽는다.
     */
    UserEntity selectByEmail(@Param("email") String email);

    List<UserEntity> selectList(UserQueryCriteria criteria);

    long selectCount(UserQueryCriteria criteria);

    /** 목록과 같은 조건으로 추출할 값을 조회한다. */
    List<UserExportEntity> selectExportList(UserQueryCriteria criteria);

    /** 그 권한(resource:action)을 가진 활성 사용자가 있는가. */
    boolean existsActiveByPermission(@Param("permission") String permission);

    /** 활성 사용자이고 그 역할을 가졌는가. 사용자가 없을 때도 false이다. */
    boolean existsActiveByRole(@Param("id") UUID id, @Param("roleCode") String roleCode);

    // ---------- 사용자 역할 ----------
    int insertRole(UserRoleEntity userRole);

    /** @return 회수한 역할의 수. 부여되지 않은 역할이면 0 */
    int deleteRole(@Param("userId") UUID userId, @Param("roleId") UUID roleId);

    List<UserRoleEntity> selectRolesByUserId(@Param("userId") UUID userId);

    List<UserRoleEntity> selectRolesByUserIds(@Param("userIds") List<UUID> userIds);

    /** 인증 정보를 구성할 사용자의 역할과 권한. 권한이 하나도 없는 역할도 조회한다. */
    List<UserRolePermissionEntity> selectRolePermissionsByUserId(@Param("userId") UUID userId);

    List<UserRoleExportEntity> selectRoleExportList(@Param("page") PageQuery<Void> page);
}
