package com.example.lms.identity.rest;

import java.util.List;
import java.util.UUID;

import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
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
import com.example.lms.common.file.FileResponseUtil;
import com.example.lms.common.file.ImportResult;
import com.example.lms.common.paging.PageResponse;
import com.example.lms.identity.service.UserService;
import com.example.lms.identity.service.dto.UserCreateRequest;
import com.example.lms.identity.service.dto.UserExportRequest;
import com.example.lms.identity.service.dto.UserImportRequest;
import com.example.lms.identity.service.dto.UserResponse;
import com.example.lms.identity.service.dto.UserRoleReplaceRequest;
import com.example.lms.identity.service.dto.UserRoleResponse;
import com.example.lms.identity.service.dto.UserSearchRequest;
import com.example.lms.identity.service.dto.UserUpdateRequest;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

/**
 * 사용자 관리 API와 사용자의 역할 부여, 회수. 경로가 {@code /users}로 시작하는 API이다.
 * 공통 오류(400, 401, 403, 404)는 CommonErrorResponsesCustomizer가 문서에 넣는다.
 */
@Tag(name = "사용자 관리", description = """
        사용자 계정을 조회, 생성, 수정하고 역할을 부여하고 회수한다.

        - 한 사용자가 여러 역할을 가질 수 있으며 권한은 가진 모든 역할의 권한을 합친 것이다.
        - 계정을 생성하면 학습자 역할(`LEARNER`)을 함께 부여한다.
        - 역할과 상태의 변경은 발급된 토큰에도 다음 요청부터 반영된다.
        - 권한 관리 권한(`role:update`, `user_role:update`)을 가진 활성 사용자는 각각 한 명 이상 남아 있어야 한다.
        """)
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class UserController {

    private static final String JSON = "application/json";

    private final UserService userService;

    @Operation(summary = "사용자 검색",
            description = "검색 조건에 해당하는 사용자 목록을 가진 역할과 함께 조회한다.")
    @GetMapping("/users")
    public PageResponse<UserResponse> search(@ParameterObject UserSearchRequest request) {
        return userService.search(request);
    }

    @Operation(summary = "사용자 계정 생성",
            description = "사용자 계정을 활성 상태로 생성하고 학습자 역할(`LEARNER`)을 함께 부여한다.")
    @ApiResponse(responseCode = "400", description = "`COMMON_VALIDATION_FAILED`(필드 `email`, 사유 `COMMON_DUPLICATE_VALUE`): 이미 사용 중인 이메일임",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @PostMapping("/users")
    @ResponseStatus(HttpStatus.CREATED)
    public UserResponse create(@RequestBody UserCreateRequest request) {
        return userService.create(request);
    }

    @Operation(summary = "사용자 정보, 상태 수정",
            description = "사용자의 이름과 상태를 수정한다. 이메일, 비밀번호, 역할은 변경되지 않는다.")
    @ApiResponse(responseCode = "200", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "`COMMON_LAST_ADMIN_REQUIRED`: 비활성으로 변경하면 권한 관리 권한(`role:update`, `user_role:update`)을 가진 활성 사용자가 남지 않음. `COMMON_SYSTEM_ACCOUNT_PROTECTED`: 시스템 계정은 수정할 수 없음",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @PutMapping("/users/{userId}")
    public UserResponse update(@Parameter(description = "사용자 ID") @PathVariable UUID userId,
            @RequestBody UserUpdateRequest request) {
        return userService.update(userId, request);
    }

    @Operation(summary = "사용자 목록 추출",
            description = "검색 조건에 해당하는 사용자 전체를 csv 파일로 추출한다. 비밀번호 해시는 포함하지 않는다.")
    @ApiResponse(responseCode = "200", description = "첨부 파일. UTF-8(BOM 포함) 형식이고 첫 줄은 열 이름임",
            content = @Content(mediaType = "text/csv", schema = @Schema(type = "string", format = "binary")))
    @ApiResponse(responseCode = "400", description = "`COMMON_VALIDATION_FAILED`(필드 `format`): 지원하지 않는 형식이거나 추출할 사용자가 50,000건을 초과함",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @GetMapping("/users/export")
    public ResponseEntity<byte[]> export(@ParameterObject UserExportRequest request) {
        return FileResponseUtil.attachment(userService.export(request));
    }

    @Operation(summary = "사용자 일괄 등록",
            description = "csv 파일의 행마다 계정을 생성하고 학습자 역할(`LEARNER`)을 부여한다. `validate`는 행별 오류를 응답하고 저장하지 않는다. `commit`은 모든 행이 유효할 때만 저장한다.")
    @ApiResponse(responseCode = "200", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "`COMMON_VALIDATION_FAILED`: 파일의 형식이나 크기가 올바르지 않음, `commit`인데 오류 행이 있음(필드는 `rows[행 번호].열 이름`)",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @PostMapping(value = "/users/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ImportResult importFile(UserImportRequest request) {
        return userService.importFile(request);
    }

    @Operation(summary = "사용자 역할 조회",
            description = "사용자에게 부여된 역할을 부여 일시, 부여자와 함께 조회한다.")
    @GetMapping("/users/{userId}/user-roles")
    public List<UserRoleResponse> searchRoles(@Parameter(description = "사용자 ID") @PathVariable UUID userId) {
        return userService.searchRoles(userId);
    }

    @Operation(summary = "사용자 역할 전체 교체",
            description = "사용자의 역할을 요청의 목록으로 전체 교체한다. 이미 가진 역할은 부여 일시와 부여자가 유지된다. 빈 목록이면 모든 역할을 회수한다.")
    @ApiResponse(responseCode = "200", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "`COMMON_VALIDATION_FAILED`(필드 `roleIds`): 존재하지 않거나 중복된 역할임. `COMMON_LAST_ADMIN_REQUIRED`: 교체하면 권한 관리 권한(`role:update`, `user_role:update`)을 가진 활성 사용자가 남지 않음. `COMMON_SYSTEM_ACCOUNT_PROTECTED`: 시스템 계정의 역할은 변경할 수 없음",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @PutMapping("/users/{userId}/user-roles")
    public List<UserRoleResponse> replaceRoles(@Parameter(description = "사용자 ID") @PathVariable UUID userId,
            @RequestBody UserRoleReplaceRequest request) {
        return userService.replaceRoles(userId, request);
    }

    @Operation(summary = "사용자 역할 회수",
            description = "사용자에게서 역할 하나를 회수한다. 부여되지 않은 역할이면 404 `COMMON_NOT_FOUND` 오류를 반환한다.")
    @ApiResponse(responseCode = "400", description = "`COMMON_LAST_ADMIN_REQUIRED`: 회수하면 권한 관리 권한(`role:update`, `user_role:update`)을 가진 활성 사용자가 남지 않음. `COMMON_SYSTEM_ACCOUNT_PROTECTED`: 시스템 계정의 역할은 변경할 수 없음",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @DeleteMapping("/users/{userId}/user-roles/{roleId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revokeRole(@Parameter(description = "사용자 ID") @PathVariable UUID userId,
            @Parameter(description = "역할 ID") @PathVariable UUID roleId) {
        userService.revokeRole(userId, roleId);
    }
}
