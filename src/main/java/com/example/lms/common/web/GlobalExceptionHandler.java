package com.example.lms.common.web;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.BeanWrapper;
import org.springframework.beans.PropertyAccessorFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.BindException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import com.example.lms.common.error.ApiException;
import com.example.lms.common.error.ApiException.FieldViolation;
import com.example.lms.common.error.CommonErrorCode;
import com.example.lms.common.error.ErrorCode;
import com.example.lms.common.error.ErrorMessages;
import com.example.lms.common.error.ErrorResponse;
import com.example.lms.common.error.ErrorResponse.FieldError;
import com.example.lms.common.paging.SortValidator;
import com.example.lms.common.validation.SortOptions;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Path;
import lombok.RequiredArgsConstructor;

/** 예외를 오류 응답 {code, message, details, errors[]}로 변환한다. 메시지는 요청의 언어에 맞춘다. */
@RestControllerAdvice
@RequiredArgsConstructor
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    private final ErrorMessages messages;

    @ExceptionHandler(ApiException.class)
    ResponseEntity<ErrorResponse> handle(ApiException e) {
        return ResponseEntity.status(e.getStatus()).body(messages.toResponse(e));
    }

    /** 메서드 보안이 인증 정보를 찾지 못한 경우. 보통은 필터 단계에서 먼저 401 오류를 반환한다. */
    @ExceptionHandler(AuthenticationException.class)
    ResponseEntity<ErrorResponse> handle(AuthenticationException e) {
        return handle(ApiException.unauthenticated());
    }

    /** 메서드 보안이 거부한 경우. {@code @RequirePermission}은 자체 처리기가 ApiException으로 변환하므로 여기로 오지 않는다. */
    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<ErrorResponse> handle(AccessDeniedException e) {
        return handle(ApiException.forbidden());
    }

    /** Controller에서 요청 객체(쿼리)로 바인딩하다 실패한 경우와 Controller의 @Valid 검증 실패. */
    @ExceptionHandler(BindException.class)
    ResponseEntity<ErrorResponse> handle(BindException e) {
        return validation(e.getBindingResult().getFieldErrors().stream().map(this::toFieldError).toList());
    }

    /**
     * Service 메서드의 요청 객체 검증 실패({@code @Validated} 클래스의 {@code @Valid} 파라미터). 위반 경로는
     * "메서드.파라미터.필드"이므로 필드 부분만 남긴다.
     */
    @ExceptionHandler(ConstraintViolationException.class)
    ResponseEntity<ErrorResponse> handle(ConstraintViolationException e) {
        return validation(e.getConstraintViolations().stream()
                .sorted(Comparator.comparing(v -> v.getPropertyPath().toString()))
                .map(v -> constraintError(fieldOf(v), valueOf(v), v, v.getMessage()))
                .toList());
    }

    /** "create.request.title"에서 "title"을 얻는다. 파라미터 자체가 위반이면 파라미터 이름이다. */
    private static String fieldOf(ConstraintViolation<?> violation) {
        List<String> nodes = new ArrayList<>();
        violation.getPropertyPath().forEach(node -> nodes.add(node.toString()));
        return String.join(".", nodes.size() > 2 ? nodes.subList(2, nodes.size()) : nodes.subList(nodes.size() - 1, nodes.size()));
    }

    /**
     * 위반한 필드의 값. 클래스에 붙인 제약({@link com.example.lms.common.validation.Ordered})은 위반한 값이 요청 객체 자신이므로, 위반을 붙인 필드의 값을
     * 객체에서 읽는다.
     */
    private static Object valueOf(ConstraintViolation<?> violation) {
        Object value = violation.getInvalidValue();
        if (value == null || value != violation.getLeafBean()) {
            return value;
        }
        String field = null;
        for (Path.Node node : violation.getPropertyPath()) {
            field = node.getName();
        }
        BeanWrapper properties = PropertyAccessorFactory.forBeanPropertyAccess(value);
        return field != null && properties.isReadableProperty(field) ? properties.getPropertyValue(field) : null;
    }

    /** 요청 값의 형식 오류(enum, UUID 등)는 내부 메시지 대신 COMMON_TYPE_MISMATCH 오류를 반환한다. */
    private FieldError toFieldError(org.springframework.validation.FieldError f) {
        if (f.isBindingFailure()) {
            return messages.fieldError(f.getField(), f.getRejectedValue(), CommonErrorCode.COMMON_TYPE_MISMATCH, Map.of());
        }
        try {
            return constraintError(f.getField(), f.getRejectedValue(), f.unwrap(ConstraintViolation.class),
                    f.getDefaultMessage());
        } catch (IllegalArgumentException notConstraintViolation) {
            return messages.fieldError(f.getField(), f.getRejectedValue(), "COMMON_" + f.getCode(), f.getDefaultMessage());
        }
    }

    /**
     * 애너테이션 검증 실패는 제약 이름에서 사유 코드를 정한다(@Max는 COMMON_MAX). 사유 문장의 {value}, {max} 같은 자리에는
     * 애너테이션에 적은 값이 들어간다. {@link SortOptions}는 사유에 요청한 정렬과 허용하는 조합이 필요하므로 따로 구한다.
     */
    private FieldError constraintError(String field, Object value, ConstraintViolation<?> violation, String defaultMessage) {
        if (violation.getConstraintDescriptor().getAnnotation() instanceof SortOptions sortOptions
                && violation.getInvalidValue() instanceof List<?> sort) {
            FieldViolation notAllowed = SortValidator.check(sortOptions.value(),
                    sort.stream().map(String::valueOf).toList());
            if (notAllowed != null) {
                return messages.fieldError(field, notAllowed.value(), notAllowed.reason(), notAllowed.params());
            }
        }
        String constraint = violation.getConstraintDescriptor().getAnnotation().annotationType().getSimpleName();
        String code = "COMMON_" + constraint.replaceAll("(?<=[a-z])(?=[A-Z])", "_").toUpperCase();
        try {
            return messages.fieldError(field, value, CommonErrorCode.valueOf(code),
                    violation.getConstraintDescriptor().getAttributes());
        } catch (IllegalArgumentException notInEnum) {
            return messages.fieldError(field, value, code, defaultMessage);
        }
    }

    @ExceptionHandler(HandlerMethodValidationException.class)
    ResponseEntity<ErrorResponse> handle(HandlerMethodValidationException e) {
        List<FieldError> errors = e.getParameterValidationResults().stream()
                .flatMap(r -> r.getResolvableErrors().stream().map(m -> {
                    String[] codes = m.getCodes();
                    String constraint = codes == null || codes.length == 0 ? "INVALID" : codes[codes.length - 1];
                    return messages.fieldError(r.getMethodParameter().getParameterName(), r.getArgument(),
                            "COMMON_" + constraint.replaceAll("(?<=[a-z])(?=[A-Z])", "_").toUpperCase(),
                            m.getDefaultMessage());
                }))
                .toList();
        return validation(errors);
    }

    /** UUID 등 경로, 쿼리 값 형식 오류. */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ResponseEntity<ErrorResponse> handle(MethodArgumentTypeMismatchException e) {
        return validation(e.getName(), e.getValue(), CommonErrorCode.COMMON_TYPE_MISMATCH);
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    ResponseEntity<ErrorResponse> handle(MissingServletRequestParameterException e) {
        return validation(e.getParameterName(), null, CommonErrorCode.COMMON_REQUIRED);
    }

    /** 멀티파트 요청에 파일이 없다. */
    @ExceptionHandler(MissingServletRequestPartException.class)
    ResponseEntity<ErrorResponse> handle(MissingServletRequestPartException e) {
        return validation(e.getRequestPartName(), null, CommonErrorCode.COMMON_REQUIRED);
    }

    /** 요청의 파일이 서버가 받는 크기의 상한을 넘었다. */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    ResponseEntity<ErrorResponse> handle(MaxUploadSizeExceededException e) {
        return validation("file", null, CommonErrorCode.COMMON_LIMIT_EXCEEDED);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ErrorResponse> handle(HttpMessageNotReadableException e) {
        return validation("body", null, CommonErrorCode.COMMON_BODY_UNREADABLE);
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<ErrorResponse> handle(DataIntegrityViolationException e) {
        log.warn("무결성 제약 위반: {}", e.getMostSpecificCause().getMessage());
        return validation("body", null, CommonErrorCode.COMMON_CONSTRAINT_VIOLATION);
    }

    @ExceptionHandler({ NoResourceFoundException.class, HttpRequestMethodNotSupportedException.class })
    ResponseEntity<ErrorResponse> handleNoResource(Exception e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(messages.toResponse(CommonErrorCode.COMMON_NOT_FOUND));
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ErrorResponse> handleUnknown(Exception e) {
        log.error("처리되지 않은 예외", e);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(messages.toResponse(CommonErrorCode.COMMON_INTERNAL_ERROR));
    }

    private ResponseEntity<ErrorResponse> validation(String field, Object value, ErrorCode reason) {
        return validation(List.of(messages.fieldError(field, value, reason, Map.of())));
    }

    private ResponseEntity<ErrorResponse> validation(List<FieldError> errors) {
        return ResponseEntity.badRequest().body(messages.validationFailed(errors));
    }
}
