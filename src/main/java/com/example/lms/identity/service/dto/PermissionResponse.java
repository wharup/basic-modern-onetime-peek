package com.example.lms.identity.service.dto;

import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 권한 응답. */
@Data
@NoArgsConstructor
@Schema(description = "권한")
public class PermissionResponse {

    @Schema(description = "권한 ID")
    private UUID id;

    @Schema(description = "권한 코드(`resource:action`)", example = "notice:publish")
    private String code;

    @Schema(description = "권한의 대상", example = "notice")
    private String resource;

    @Schema(description = "대상에 할 수 있는 동작", example = "publish")
    private String action;

    @Schema(description = "설명", nullable = true)
    private String description;
}
