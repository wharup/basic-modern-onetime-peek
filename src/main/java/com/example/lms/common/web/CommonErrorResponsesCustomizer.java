package com.example.lms.common.web;

import java.util.Map;
import java.util.TreeMap;

import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.stereotype.Component;

import com.example.lms.common.error.CommonErrorCode;
import com.example.lms.common.error.ErrorCode;
import com.example.lms.common.error.ErrorResponse;

import io.swagger.v3.core.converter.ModelConverters;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;

/**
 * 모든 API에 공통인 오류 응답을 API 문서에 넣는다. 컨트롤러에는 그 API에서만 나는 오류만 적는다.
 * 컨트롤러가 같은 상태 코드를 적었으면 그 설명을 그대로 둔다. 400만은 공통 설명 뒤에 컨트롤러의 설명을 덧붙인다.
 * 요청값 검증 실패는 어느 API에서나 날 수 있기 때문이다.
 */
@Component
public class CommonErrorResponsesCustomizer implements OpenApiCustomizer {

    private static final String BAD_REQUEST = code(CommonErrorCode.COMMON_VALIDATION_FAILED) + "요청값의 형식이 올바르지 않거나 허용 범위를 벗어남";
    private static final String UNAUTHENTICATED = code(CommonErrorCode.COMMON_UNAUTHENTICATED) + "인증 토큰이 없거나 만료됨";
    private static final String FORBIDDEN = code(CommonErrorCode.COMMON_FORBIDDEN) + "필요한 권한이 없음. `details.permission`은 필요한 권한임";
    private static final String NOT_FOUND = code(CommonErrorCode.COMMON_NOT_FOUND) + "대상이 존재하지 않거나 접근 범위(담당, 본인)에 속하지 않음. `details`는 찾으려던 대상의 ID임";

    @Override
    public void customise(OpenAPI openApi) {
        if (openApi.getPaths() == null) {
            return;
        }
        ModelConverters.getInstance().readAll(ErrorResponse.class)
                .forEach((name, schema) -> openApi.getComponents().addSchemas(name, schema));
        openApi.getPaths().forEach((path, item) -> item.readOperations().forEach(operation -> {
            ApiResponse badRequest = operation.getResponses().get("400");
            if (badRequest != null && !badRequest.getDescription().contains(CommonErrorCode.COMMON_VALIDATION_FAILED.name())) {
                badRequest.setDescription(BAD_REQUEST + ".\n\n" + badRequest.getDescription());
            }
            add(operation, "400", BAD_REQUEST);
            add(operation, "401", UNAUTHENTICATED);
            add(operation, "403", FORBIDDEN);
            // 경로에 ID가 있는 API만 대상을 찾지 못할 수 있다.
            if (path.contains("{")) {
                add(operation, "404", NOT_FOUND);
            }
            sort(operation);
        }));
    }

    private static void add(Operation operation, String code, String description) {
        if (operation.getResponses().containsKey(code)) {
            return;
        }
        Schema<?> schema = new Schema<>().$ref("#/components/schemas/ErrorResponse");
        operation.getResponses().addApiResponse(code, new ApiResponse().description(description)
                .content(new Content().addMediaType("application/json", new MediaType().schema(schema))));
    }

    private static String code(ErrorCode code) {
        return "`" + code.name() + "`: ";
    }

    /** 상태 코드 순으로 다시 놓는다. */
    private static void sort(Operation operation) {
        Map<String, ApiResponse> sorted = new TreeMap<>(operation.getResponses());
        ApiResponses responses = new ApiResponses();
        responses.putAll(sorted);
        responses.setExtensions(operation.getResponses().getExtensions());
        operation.setResponses(responses);
    }
}
