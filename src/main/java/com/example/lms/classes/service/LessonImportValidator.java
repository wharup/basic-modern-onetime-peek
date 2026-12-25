package com.example.lms.classes.service;

import java.util.Comparator;
import java.util.List;
import java.util.Map;

import com.example.lms.classes.service.dto.LessonCreateRequest;
import com.example.lms.common.error.ApiException.FieldViolation;
import com.example.lms.common.error.CommonErrorCode;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;

/**
 * 가져오는 행의 변환과 검증. 차시 하나를 등록할 때와 같은 규칙({@link LessonCreateRequest}의 검증 애너테이션)으로 검사하고 위반을
 * 예외로 던지지 않고 모아서 반환한다. 정렬 순서가 중복되었는지는 DB와 다른 행을 알아야 하므로 {@link LessonService}가 확인한다. 빈이
 * 아니며 static 메서드로 쓴다.
 */
public final class LessonImportValidator {

    private static final Validator VALIDATOR = Validation.buildDefaultValidatorFactory().getValidator();

    private LessonImportValidator() {
    }

    /** 정수가 아닌 정렬 순서와 재생 시간은 null이 된다. 위반은 {@link #validate}가 행의 값으로 구분한다. */
    public static LessonCreateRequest toCreateRequest(Map<String, String> row) {
        LessonCreateRequest request = new LessonCreateRequest();
        request.setTitle(row.get("title"));
        request.setSortOrder(toInteger(row.get("sortOrder")));
        request.setDurationSec(toInteger(row.get("durationSec")));
        request.setContentUrl(row.get("contentUrl"));
        return request;
    }

    private static Integer toInteger(String value) {
        try {
            return value == null ? null : Integer.valueOf(value);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /**
     * 위반이 없으면 빈 목록이다. 사유 코드는 API 요청의 검증과 같이 제약의 이름에서 정한다(@NotBlank는 COMMON_NOT_BLANK). 값이
     * 있는데 정수로 변환하지 못했으면 COMMON_TYPE_MISMATCH이다.
     *
     * @param row     파일의 행
     * @param request 그 행을 {@link #toCreateRequest}로 변환한 값
     */
    public static List<FieldViolation> validate(Map<String, String> row, LessonCreateRequest request) {
        return VALIDATOR.validate(request).stream()
                .map(violation -> toFieldViolation(row, violation))
                .sorted(Comparator.comparing(FieldViolation::field).thenComparing(v -> v.reason().name()))
                .toList();
    }

    /** 이미 있거나 파일 안에서 중복된 정렬 순서의 위반을 생성한다. */
    public static FieldViolation duplicateSortOrder(int sortOrder) {
        return new FieldViolation("sortOrder", sortOrder, CommonErrorCode.COMMON_DUPLICATE_VALUE, Map.of());
    }

    private static FieldViolation toFieldViolation(Map<String, String> row,
            ConstraintViolation<LessonCreateRequest> violation) {
        String field = violation.getPropertyPath().toString();
        if (violation.getInvalidValue() == null && row.get(field) != null) {
            return new FieldViolation(field, row.get(field), CommonErrorCode.COMMON_TYPE_MISMATCH, Map.of());
        }
        String constraint = violation.getConstraintDescriptor().getAnnotation().annotationType().getSimpleName();
        String code = "COMMON_" + constraint.replaceAll("(?<=[a-z])(?=[A-Z])", "_").toUpperCase();
        return new FieldViolation(field, violation.getInvalidValue(), CommonErrorCode.valueOf(code),
                violation.getConstraintDescriptor().getAttributes());
    }
}
