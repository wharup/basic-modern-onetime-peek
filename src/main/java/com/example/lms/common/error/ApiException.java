package com.example.lms.common.error;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;

import lombok.Getter;

/**
 * 오류 응답으로 변환되는 예외. 오류 코드와 HTTP 상태를 갖는다. 상태를 지정하지 않으면 400이다.
 * 메시지는 응답을 생성할 때 오류 코드의 메시지 키로 요청의 언어에 맞게 찾는다.
 *
 * <p>{@link #detail}로 붙인 추가 정보는 응답의 details에 포함되고, 메시지의 {이름} 자리에도 반영된다.
 * 401, 500에는 추가 정보를 붙이지 않는다(내부 구조를 드러내지 않는다). 404에는 찾으려던 ID만 붙이며,
 * 대상이 없을 때와 접근 범위 밖일 때 같은 값을 담아 대상의 존재 여부가 드러나지 않게 한다.
 */
@Getter
public class ApiException extends RuntimeException {

    private final HttpStatus status;
    private final ErrorCode code;

    /** 추가 정보. 이름과 값 */
    private final transient Map<String, Object> details = new LinkedHashMap<>();

    /** 필드별 검증 실패. 검증 실패가 아니면 null */
    private final transient List<FieldViolation> violations;

    /** 400 Bad Request로 응답한다. */
    public ApiException(ErrorCode code) {
        this(HttpStatus.BAD_REQUEST, code);
    }

    public ApiException(HttpStatus status, ErrorCode code) {
        this(status, code, null);
    }

    private ApiException(HttpStatus status, ErrorCode code, List<FieldViolation> violations) {
        super(code.name());
        this.status = status;
        this.code = code;
        this.violations = violations;
    }

    /** 추가 정보를 붙인다. 값이 null이면 붙이지 않는다. */
    public ApiException detail(String name, Object value) {
        if (value != null) {
            details.put(name, value);
        }
        return this;
    }

    public Map<String, Object> getDetails() {
        return Collections.unmodifiableMap(details);
    }

    public static ApiException unauthenticated() {
        return new ApiException(HttpStatus.UNAUTHORIZED, CommonErrorCode.COMMON_UNAUTHENTICATED);
    }

    public static ApiException forbidden() {
        return new ApiException(HttpStatus.FORBIDDEN, CommonErrorCode.COMMON_FORBIDDEN);
    }

    /** 필요한 권한을 추가 정보로 포함하는 403. */
    public static ApiException forbidden(String permission) {
        return forbidden().detail("permission", permission);
    }

    /** 사유가 따로 있는 403. */
    public static ApiException forbidden(ErrorCode code) {
        return new ApiException(HttpStatus.FORBIDDEN, code);
    }

    public static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, CommonErrorCode.COMMON_NOT_FOUND);
    }

    /**
     * 찾으려던 대상의 ID를 추가 정보로 담는다. 대상이 없을 때와 접근 범위 밖일 때 같은 값을 담아야
     * 응답으로 대상의 존재 여부가 드러나지 않는다.
     *
     * @param idName 추가 정보의 이름. 예: noticeId
     */
    public static ApiException notFound(String idName, Object id) {
        return notFound().detail(idName, id);
    }

    /**
     * 필드 하나에 대한 검증 실패(400).
     *
     * @param value  요청으로 들어온 값
     * @param reason 실패 사유의 오류 코드
     */
    public static ApiException validation(String field, Object value, ErrorCode reason) {
        return validation(field, value, reason, Map.of());
    }

    /** @param params 사유 메시지의 {이름} 자리에 들어갈 값 */
    public static ApiException validation(String field, Object value, ErrorCode reason, Map<String, ?> params) {
        return new ApiException(HttpStatus.BAD_REQUEST, CommonErrorCode.COMMON_VALIDATION_FAILED,
                List.of(new FieldViolation(field, value, reason, params)));
    }

    /** 여러 필드에 대한 검증 실패(400). 완결성 검사나 가져오기처럼 위반을 모아서 반환할 때 쓴다. */
    public static ApiException validation(List<FieldViolation> violations) {
        return new ApiException(HttpStatus.BAD_REQUEST, CommonErrorCode.COMMON_VALIDATION_FAILED,
                List.copyOf(violations));
    }

    /** 검증에 실패한 필드, 들어온 값, 사유. */
    public record FieldViolation(String field, Object value, ErrorCode reason, Map<String, ?> params) {
    }
}
