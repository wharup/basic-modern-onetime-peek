package com.example.lms.identity.rest;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.example.lms.identity.service.RoleService;
import com.example.lms.identity.service.dto.PermissionResponse;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

/**
 * 권한 목록의 조회. 경로가 {@code /permissions}로 시작하는 API이다. 권한은 코드로 정의되어 있어 변경하는 API가 없다.
 * 공통 오류(400, 401, 403, 404)는 CommonErrorResponsesCustomizer가 문서에 넣는다.
 */
@Tag(name = "역할 관리")
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class PermissionController {

    private final RoleService roleService;

    @Operation(summary = "권한 목록",
            description = "역할에 부여할 수 있는 모든 권한을 리소스와 액션의 순서로 조회한다.")
    @GetMapping("/permissions")
    public List<PermissionResponse> searchPermissions() {
        return roleService.searchPermissions();
    }
}
