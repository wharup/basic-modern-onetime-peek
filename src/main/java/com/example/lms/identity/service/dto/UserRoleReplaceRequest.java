package com.example.lms.identity.service.dto;

import java.util.List;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 사용자 역할 전체 교체 요청. 빈 목록이면 모든 역할을 회수한다. */
@Data
@NoArgsConstructor
@Schema(description = "사용자 역할 전체 교체 요청")
public class UserRoleReplaceRequest {

    @NotNull
    @Size(max = 50)
    @Schema(description = "부여할 역할의 ID 목록(0~50개). 존재하는 역할이어야 하고 중복될 수 없다. 빈 목록이면 모든 역할을 회수한다")
    private List<UUID> roleIds;
}
