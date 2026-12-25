package com.example.lms.identity.rest;

import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.example.lms.common.error.ErrorResponse;
import com.example.lms.common.file.FileResponseUtil;
import com.example.lms.identity.service.UserService;
import com.example.lms.identity.service.dto.UserRoleExportRequest;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

/**
 * 모든 사용자의 역할 부여 현황 추출. 경로가 {@code /user-roles}로 시작하는 API이다. 사용자 한 명의 역할은
 * {@link UserController}가 맡는다.
 * 공통 오류(400, 401, 403, 404)는 CommonErrorResponsesCustomizer가 문서에 넣는다.
 */
@Tag(name = "사용자 관리")
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class UserRoleController {

    private static final String JSON = "application/json";

    private final UserService userService;

    @Operation(summary = "사용자 역할 부여 현황 추출",
            description = "모든 사용자의 역할 부여 현황을 csv 파일로 추출한다. 지금 부여되어 있는 역할만 포함하며 회수한 역할은 포함하지 않는다.")
    @ApiResponse(responseCode = "200", description = "첨부 파일. UTF-8(BOM 포함) 형식이고 첫 줄은 열 이름임",
            content = @Content(mediaType = "text/csv", schema = @Schema(type = "string", format = "binary")))
    @ApiResponse(responseCode = "400", description = "`COMMON_VALIDATION_FAILED`(필드 `format`): 지원하지 않는 형식이거나 추출할 행이 50,000건을 초과함",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @GetMapping("/user-roles/export")
    public ResponseEntity<byte[]> exportRoles(@ParameterObject UserRoleExportRequest request) {
        return FileResponseUtil.attachment(userService.exportRoles(request));
    }
}
