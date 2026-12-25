package com.example.lms.identity.service.dto;

import java.util.UUID;

import com.example.lms.identity.repository.dto.UserStatus;

import io.swagger.v3.oas.annotations.Parameter;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/** 사용자 목록 추출의 조건(쿼리 파라미터). 사용자 목록의 검색 조건과 같고 페이지와 정렬은 없다. */
@Getter
@Setter
public class UserExportRequest {

    @Parameter(description = "파일 형식. `csv`만 지원하며 기본값은 `csv`이다", example = "csv")
    private String format;

    @Parameter(description = "역할 ID. 이 역할을 가진 사용자만 조회한다")
    private UUID roleId;

    @Parameter(description = "사용자 상태. `ACTIVE`(활성), `INACTIVE`(비활성)")
    private UserStatus status;

    @Parameter(description = "이름 또는 이메일 검색어(1~50자). 이름이나 이메일에 검색어가 포함된 사용자를 조회하며 대소문자는 구분하지 않는다", example = "홍길동")
    @Size(max = 50)
    private String keyword;
}
