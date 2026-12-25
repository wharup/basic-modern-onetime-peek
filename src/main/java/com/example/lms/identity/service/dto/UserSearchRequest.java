package com.example.lms.identity.service.dto;

import java.util.List;
import java.util.UUID;

import com.example.lms.common.validation.SortOptions;
import com.example.lms.identity.repository.dto.UserStatus;

import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/** 사용자 목록의 검색 조건(쿼리 파라미터). */
@Getter
@Setter
public class UserSearchRequest {

    @Parameter(description = "역할 ID. 이 역할을 가진 사용자만 조회한다")
    private UUID roleId;

    @Parameter(description = "사용자 상태. `ACTIVE`(활성), `INACTIVE`(비활성)")
    private UserStatus status;

    @Parameter(description = "이름 또는 이메일 검색어(1~50자). 이름이나 이메일에 검색어가 포함된 사용자를 조회하며 대소문자는 구분하지 않는다", example = "홍길동")
    @Size(max = 50)
    private String keyword;

    @Parameter(description = "페이지 번호. 0부터 시작한다", schema = @Schema(type = "integer", defaultValue = "0"))
    @Min(0)
    private int page = 0;

    @Parameter(description = "한 페이지의 항목 수", schema = @Schema(type = "integer", defaultValue = "20"))
    @Min(1)
    @Max(100)
    private int size = 20;

    @SortOptions(UserSort.class)
    private List<String> sort;
}
