package com.example.lms.identity.rest;

import java.util.UUID;

import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.example.lms.common.error.ErrorResponse;
import com.example.lms.common.paging.PageResponse;
import com.example.lms.identity.service.RoleService;
import com.example.lms.identity.service.dto.RoleCreateRequest;
import com.example.lms.identity.service.dto.RoleResponse;
import com.example.lms.identity.service.dto.RoleSearchRequest;
import com.example.lms.identity.service.dto.RoleUpdateRequest;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

/**
 * 역할 관리 API. 경로가 {@code /roles}로 시작하는 API이다.
 * 공통 오류(400, 401, 403, 404)는 CommonErrorResponsesCustomizer가 문서에 넣는다.
 */
@Tag(name = "역할 관리", description = """
        역할을 조회, 생성, 수정, 삭제하고 역할이 부여하는 권한을 설정한다.

        - 권한은 `resource:action` 형식이며 코드로 정의되어 있어 추가하거나 삭제할 수 없다.
        - 시스템 기본 역할(`system`이 true)은 삭제할 수 없다. 시스템 관리자 역할(`SYSTEM_ADMIN`)에서는 시스템 관리 권한을 뺄 수 없다.
        - 권한의 변경은 그 역할을 가진 사용자의 다음 요청부터 반영된다.
        """)
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class RoleController {

    private static final String JSON = "application/json";

    private final RoleService roleService;

    @Operation(summary = "역할 목록",
            description = "검색 조건에 해당하는 역할 목록을 사용자 수, 권한 수와 함께 조회한다. 부여하는 권한의 목록은 역할 상세에서 조회한다.")
    @GetMapping("/roles")
    public PageResponse<RoleResponse> search(@ParameterObject RoleSearchRequest request) {
        return roleService.search(request);
    }

    @Operation(summary = "역할 상세",
            description = "역할 한 건을 부여하는 권한의 목록과 함께 조회한다.")
    @GetMapping("/roles/{roleId}")
    public RoleResponse get(@Parameter(description = "역할 ID") @PathVariable UUID roleId) {
        return roleService.get(roleId);
    }

    @Operation(summary = "역할 생성",
            description = "역할을 생성하고 선택한 권한을 부여한다. 권한 없이 생성할 수 있다.")
    @ApiResponse(responseCode = "400", description = "`COMMON_DUPLICATE_CODE`: 이미 사용 중인 역할 코드임. `COMMON_VALIDATION_FAILED`(필드 `permissionIds`): 존재하지 않거나 중복된 권한임",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @PostMapping("/roles")
    @ResponseStatus(HttpStatus.CREATED)
    public RoleResponse create(@RequestBody RoleCreateRequest request) {
        return roleService.create(request);
    }

    @Operation(summary = "역할 수정",
            description = "역할의 이름과 설명을 수정하고 부여하는 권한을 요청의 목록으로 전체 교체한다. 요청에 포함하지 않은 설명은 null로 저장된다. 코드는 변경되지 않는다.")
    @ApiResponse(responseCode = "200", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "`COMMON_VALIDATION_FAILED`(필드 `permissionIds`): 존재하지 않거나 중복된 권한임. `COMMON_SYSTEM_ROLE_PROTECTED`: 시스템 관리자 역할에서 시스템 관리 권한을 뺄 수 없음. `COMMON_LAST_ADMIN_REQUIRED`: 수정하면 권한 관리 권한(`role:update`, `user_role:update`)을 가진 활성 사용자가 남지 않음",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @PutMapping("/roles/{roleId}")
    public RoleResponse update(@Parameter(description = "역할 ID") @PathVariable UUID roleId,
            @RequestBody RoleUpdateRequest request) {
        return roleService.update(roleId, request);
    }

    @Operation(summary = "역할 삭제",
            description = "역할을 부여한 권한과 함께 삭제한다. 사용자에게 부여된 역할은 먼저 회수해야 한다.")
    @ApiResponse(responseCode = "400", description = "`COMMON_SYSTEM_ROLE_PROTECTED`: 시스템 기본 역할은 삭제할 수 없음. `COMMON_ROLE_IN_USE`: 사용자에게 부여된 역할은 삭제할 수 없음",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @DeleteMapping("/roles/{roleId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@Parameter(description = "역할 ID") @PathVariable UUID roleId) {
        roleService.delete(roleId);
    }
}
