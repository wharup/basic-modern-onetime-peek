package com.example.lms.common.error;

import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonInclude;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 오류 응답 `{code, message, details, errors[]}`. details와 errors는 값이 있을 때만 포함한다. */
@JsonInclude(JsonInclude.Include.NON_NULL)
@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "오류 응답")
public class ErrorResponse {

    @Schema(description = "오류 코드. 영역 접두어로 시작하는 영문 이름이다", example = "NOTICE_NOT_DRAFT")
    private String code;

    @Schema(description = "오류 메시지. 요청의 `Accept-Language`에 맞는 언어로 응답한다",
            example = "작성 중인 공지만 게시하거나 삭제할 수 있습니다. (현재 상태: PUBLISHED)")
    private String message;

    @Schema(description = "오류의 추가 정보. 포함되는 항목은 오류 코드에 따라 다르며, 추가 정보가 없는 오류에는 포함되지 않는다",
            example = "{\"noticeId\": \"019b0000-0000-7000-8000-000000000001\", \"status\": \"PUBLISHED\"}",
            nullable = true)
    private Map<String, Object> details;

    @Schema(description = "필드별 검증 오류 목록. 오류 코드가 `COMMON_VALIDATION_FAILED`일 때만 포함된다", nullable = true)
    private List<FieldError> errors;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "필드별 검증 오류")
    public static class FieldError {

        @Schema(description = "검증에 실패한 필드의 이름", example = "size")
        private String field;

        @Schema(description = "요청으로 들어온 값. 값이 없거나 민감한 필드이면 포함되지 않으며, 100자를 초과하는 값은 잘라서 응답한다",
                example = "101", nullable = true)
        private Object value;

        @Schema(description = "실패 사유의 오류 코드", example = "COMMON_MAX")
        private String code;

        @Schema(description = "실패 사유. 요청의 `Accept-Language`에 맞는 언어로 응답한다", example = "100 이하여야 합니다.")
        private String reason;
    }
}
