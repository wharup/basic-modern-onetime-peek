package com.example.lms.identity.repository;

import java.util.List;
import java.util.UUID;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.example.lms.identity.repository.dto.PermissionEntity;
import com.example.lms.identity.repository.dto.RoleEntity;
import com.example.lms.identity.repository.dto.RolePermissionEntity;
import com.example.lms.identity.repository.dto.RoleQueryCriteria;

/**
 * 역할 매퍼. 역할, 권한, 역할에 부여한 권한을 다룬다. SQL은 resources/mapper/identity/RoleMapper.xml에 있다.
 * 사용자에게 부여된 역할은 {@link UserMapper}가 맡는다.
 */
@Mapper
public interface RoleMapper {

    int insert(RoleEntity role);

    int update(RoleEntity role);

    int delete(@Param("id") UUID id);

    RoleEntity selectById(@Param("id") UUID id);

    RoleEntity selectByCode(@Param("code") String code);

    List<RoleEntity> selectList(RoleQueryCriteria criteria);

    long selectCount(RoleQueryCriteria criteria);

    /** 주어진 ID 가운데 존재하는 역할의 수. */
    long selectCountByIds(@Param("ids") List<UUID> ids);

    // ---------- 권한 ----------
    int insertPermission(PermissionEntity permission);

    List<PermissionEntity> selectPermissionList();

    List<PermissionEntity> selectPermissionsByRoleId(@Param("roleId") UUID roleId);

    // ---------- 역할 권한 ----------
    int insertRolePermission(RolePermissionEntity rolePermission);

    int deleteRolePermission(@Param("roleId") UUID roleId, @Param("permissionId") UUID permissionId);

    int deleteRolePermissionsByRoleId(@Param("roleId") UUID roleId);
}
