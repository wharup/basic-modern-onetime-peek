package com.example.lms.common.error;

import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Component;

import com.example.lms.common.error.ErrorResponse.FieldError;

import lombok.RequiredArgsConstructor;

/**
 * 오류 코드를 요청의 언어에 맞는 오류 응답으로 변환한다. 메시지는 resources/messages 아래에 error.{오류 코드}로 있다.
 * 메시지의 {이름} 자리에는 추가 정보(details)나 검증 사유의 값(params)에서 같은 이름의 값을 넣는다.
 */
@Component
@RequiredArgsConstructor
public class ErrorMessages {

    private static final Pattern PLACEHOLDER = Pattern.compile("\\{(\\w+)}");
    private static final Pattern SENSITIVE_FIELD = Pattern.compile("(?i).*(password|secret|token).*");
    private static final int MAX_VALUE_LENGTH = 100;

    private final MessageSource messageSource;

    public ErrorResponse toResponse(ApiException e) {
        Locale locale = LocaleContextHolder.getLocale();
        Map<String, Object> details = e.getDetails().isEmpty() ? null : e.getDetails();
        List<FieldError> errors = e.getViolations() == null ? null : e.getViolations().stream()
                .map(v -> fieldError(locale, v.field(), v.value(), v.reason(), v.params()))
                .toList();
        return new ErrorResponse(e.getCode().name(), message(locale, e.getCode(), e.getDetails()), details, errors);
    }

    public ErrorResponse toResponse(ErrorCode code) {
        return toResponse(code, LocaleContextHolder.getLocale());
    }

    /** 요청의 언어를 직접 준다. 서블릿 필터처럼 언어가 아직 정해지지 않은 곳에서 쓴다. */
    public ErrorResponse toResponse(ErrorCode code, Locale locale) {
        return new ErrorResponse(code.name(), message(locale, code, Map.of()), null, null);
    }

    /** 검증 실패 응답. */
    public ErrorResponse validationFailed(List<FieldError> errors) {
        return new ErrorResponse(CommonErrorCode.COMMON_VALIDATION_FAILED.name(),
                message(LocaleContextHolder.getLocale(), CommonErrorCode.COMMON_VALIDATION_FAILED, Map.of()), null, errors);
    }

    /** 필드 하나의 검증 오류. 사유 문장은 오류 코드의 메시지에 params를 넣어 생성한다. */
    public FieldError fieldError(String field, Object value, ErrorCode reason, Map<String, ?> params) {
        return fieldError(LocaleContextHolder.getLocale(), field, value, reason, params);
    }

    /** 사유 문장이 이미 생성되어 있는 검증 오류. 오류 코드 enum에 없는 제약에 쓴다. */
    public FieldError fieldError(String field, Object value, String code, String reason) {
        return new FieldError(field, safeValue(field, value), code, reason);
    }

    private FieldError fieldError(Locale locale, String field, Object value, ErrorCode reason, Map<String, ?> params) {
        return new FieldError(field, safeValue(field, value), reason.name(), message(locale, reason, params));
    }

    /** 메시지를 찾아 {이름} 자리에 값을 넣는다. 메시지가 없으면 키를, 값이 없는 자리는 그대로 둔다. */
    private String message(Locale locale, ErrorCode code, Map<String, ?> values) {
        String template = messageSource.getMessage(code.getMessageKey(), null, code.getMessageKey(), locale);
        Matcher matcher = PLACEHOLDER.matcher(template);
        StringBuilder result = new StringBuilder();
        while (matcher.find()) {
            Object value = values.get(matcher.group(1));
            matcher.appendReplacement(result, Matcher.quoteReplacement(value == null ? matcher.group() : String.valueOf(value)));
        }
        return matcher.appendTail(result).toString();
    }

    /** 응답에 포함할 입력값. 민감한 필드는 포함하지 않고, 긴 값은 자른다. */
    private static Object safeValue(String field, Object value) {
        if (value == null || field == null || SENSITIVE_FIELD.matcher(field).matches()) {
            return null;
        }
        if (value instanceof Number || value instanceof Boolean) {
            return value;
        }
        String text = value instanceof Collection<?> c
                ? c.stream().map(String::valueOf).collect(Collectors.joining(","))
                : value instanceof Object[] a ? java.util.Arrays.stream(a).map(String::valueOf).collect(Collectors.joining(","))
                : String.valueOf(value);
        return text.length() > MAX_VALUE_LENGTH ? text.substring(0, MAX_VALUE_LENGTH) + "..." : text;
    }
}
