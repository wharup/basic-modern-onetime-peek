package com.example.lms.common.web;

import org.springframework.context.annotation.Configuration;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * API 문서(OpenAPI) 공통 설정. 문서는 /swagger-ui.html, 명세는 /v3/api-docs에서 확인한다.
 */
@Configuration
@OpenAPIDefinition(
        info = @Info(title = "LMS API", version = "v1", description = """
                온라인 교육 사이트(LMS) API이다.

                - 모든 API의 경로는 `/api/v1`로 시작하며 JWT Bearer 인증이 필요하다. 토큰이 없거나 만료된 요청에는 401 `COMMON_UNAUTHENTICATED` 오류를 반환한다.
                - 권한은 역할 기반으로 부여한다. 필요한 권한이 없는 요청에는 403 `COMMON_FORBIDDEN` 오류를 반환한다.
                - 접근 범위(담당, 본인)에 속하지 않는 대상에 대한 요청에는 대상의 존재 여부가 드러나지 않도록 404 `COMMON_NOT_FOUND` 오류를 반환한다.
                - 대상의 상태나 중복으로 인해 처리할 수 없는 요청에는 409가 아닌 400 오류를 반환한다.
                - 오류 응답의 형식은 `{code, message, details, errors[]}`이다. `code`는 영역 접두어로 시작하는 영문 이름이다(`COMMON_` 공통, `NOTICE_` 공지). \
                `details`는 오류의 추가 정보이며 포함되는 항목은 오류 코드에 따라 다르다. \
                `errors`는 400 `COMMON_VALIDATION_FAILED`일 때만 포함되며 필드별로 들어온 값(`value`), 사유 코드(`code`), 사유(`reason`)를 담는다.
                - `message`와 `errors[].reason`은 요청의 `Accept-Language`에 맞는 언어로 응답한다. 한국어(`ko`, 기본)와 영어(`en`)를 지원한다.
                - 요청의 `X-Time-Zone` 헤더로 화면의 현재 시간대(IANA 시간대 ID)를 전달한다. 날짜(`yyyy-MM-dd`)로 받는 조회 기간은 그 시간대의 날짜로 변환한다.
                - 일시는 ISO 8601 형식으로, ID는 UUID 문자열로 표현한다. 요청의 일시는 오프셋을 포함해야 하고 응답의 일시는 항상 UTC(`Z`)이다. 형식이 올바르지 않은 요청에는 400 `COMMON_VALIDATION_FAILED` 오류를 반환한다.
                - 목록 응답의 형식은 `{items, page, size, totalElements, totalPages}`이며 `page`는 0부터 시작한다.
                - 목록의 `sort`는 `필드,방향` 형식으로 지정하며 방향(`asc`, `desc`)의 기본값은 `asc`이다. \
                API별로 허용되는 조합이 정해져 있으며, 그중 하나와 순서까지 일치해야 한다.
                """),
        tags = {
                @Tag(name = OpenApiConfig.TAG_PUBLISHED_NOTICE, description = """
                        사용자가 자신이 조회할 수 있는 현재 게시 중인 공지를 조회하고 읽음을 기록한다.

                        - 공지는 ① 게시 상태(`PUBLISHED`)이고 ② 게시 시작 일시가 지났으며 ③ 게시 종료 일시가 없거나 지나지 않은 경우에 보인다.
                        - 전체 공지는 모든 사용자에게, 차수 공지는 해당 차수를 수강 중(`ENROLLED`)이거나 수료(`COMPLETED`)한 학습자와 \
                        해당 차수를 담당하는 과정 운영자, 강사에게만 보인다.
                        """),
                @Tag(name = OpenApiConfig.TAG_NOTICE, description = """
                        공지를 작성, 게시, 보관한다. 상태와 관계없이 모든 공지를 대상으로 한다.

                        - 공지의 상태는 `DRAFT`(작성 중) → `PUBLISHED`(게시) → `ARCHIVED`(보관) 순으로 전이하며, `DRAFT`에서 `ARCHIVED`로 바로 전이할 수 있다. \
                        `ARCHIVED`는 종료 상태로, 보관된 공지는 다시 게시하거나 수정할 수 없다.
                        - 접근 범위는 전체와 담당으로 구분한다. 공지 관리자는 전체 공지와 모든 차수의 공지에, \
                        과정 운영자는 담당 차수의 공지에만 접근할 수 있다.
                        - 과정 운영자는 전체 공지(`classId`가 null)에 접근할 수 없다. 이미 있는 전체 공지의 조회와 변경 요청에는 404, 작성할 수 없는 대상(전체 공지, 운영하지 않는 차수)의 작성 요청에는 403 `NOTICE_CREATE_FORBIDDEN`으로 응답한다.
                        - 공지의 수정과 상태 변경은 변경 이력에 기록된다.
                        """)
        },
        security = @SecurityRequirement(name = OpenApiConfig.BEARER))
@SecurityScheme(name = OpenApiConfig.BEARER, type = SecuritySchemeType.HTTP, scheme = "bearer", bearerFormat = "JWT",
        description = "로그인 응답의 `accessToken` 값을 입력한다.")
public class OpenApiConfig {

    /** 보안 스킴 이름 */
    public static final String BEARER = "bearerAuth";

    public static final String TAG_PUBLISHED_NOTICE = "게시된 공지";

    public static final String TAG_NOTICE = "공지 관리";
}
