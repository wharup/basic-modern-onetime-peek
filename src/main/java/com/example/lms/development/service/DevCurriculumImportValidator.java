package com.example.lms.development.service;

import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.example.lms.common.error.ApiException.FieldViolation;
import com.example.lms.common.error.CommonErrorCode;
import com.example.lms.course.common.QuestionValidator;
import com.example.lms.course.repository.dto.QuestionType;
import com.example.lms.development.service.dto.DevExamQuestionCreateRequest;
import com.example.lms.development.service.dto.DevLessonCreateRequest;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;

/**
 * 가져오는 차시와 시험 문항의 행 검증. 한 건을 등록할 때와 같은 규칙(등록 요청의 검증 애너테이션과 {@link QuestionValidator})으로 검사하고
 * 위반을 예외로 던지지 않고 모아서 반환한다. 위반은 열마다 하나이다. 순서가 중복되었는지는 DB와 다른 행을 알아야 하므로
 * {@link DevCurriculumService}가 확인한다. 빈이 아니며 static 메서드로 쓴다.
 */
public final class DevCurriculumImportValidator {

    private static final Validator VALIDATOR = Validation.buildDefaultValidatorFactory().getValidator();

    private DevCurriculumImportValidator() {
    }

    /**
     * 차시의 행을 검증한다. 위반이 없으면 빈 목록이다.
     *
     * @param row     파일의 행(열 이름 → 값)
     * @param request 행을 변환한 등록 요청. 변환할 수 없는 값은 null이다
     */
    public static List<FieldViolation> validateLesson(Map<String, String> row, DevLessonCreateRequest request) {
        Map<String, FieldViolation> violations = new LinkedHashMap<>();
        checkInteger(violations, row, "sortOrder");
        checkInteger(violations, row, "durationSec");
        checkConstraints(violations, request);
        return List.copyOf(violations.values());
    }

    /** 시험 문항의 행을 검증한다. 파라미터는 {@link #validateLesson}과 같다. */
    public static List<FieldViolation> validateExamQuestion(Map<String, String> row,
            DevExamQuestionCreateRequest request) {
        Map<String, FieldViolation> violations = new LinkedHashMap<>();
        if (row.get("type") != null && request.getType() == null) {
            add(violations, typeMismatch(row, "type"));
        }
        checkInteger(violations, row, "points");
        checkInteger(violations, row, "sortOrder");
        checkConstraints(violations, request);
        QuestionValidator.checkQuestion(request.getType(), request.getChoices(), request.getAnswer())
                .forEach(violation -> add(violations, violation));
        return List.copyOf(violations.values());
    }

    /** 이미 사용 중이거나 파일 안에서 중복된 순서의 위반을 생성한다. */
    public static FieldViolation duplicateSortOrder(int sortOrder) {
        return new FieldViolation("sortOrder", sortOrder, CommonErrorCode.COMMON_DUPLICATE_VALUE, Map.of());
    }

    /** 정수로 변환한다. 값이 없거나 정수가 아니면 null이다. */
    public static Integer toInteger(String value) {
        try {
            return value == null ? null : Integer.valueOf(value);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** 문항 유형으로 변환한다. 대소문자는 구분하지 않으며 값이 없거나 유형의 이름이 아니면 null이다. */
    public static QuestionType toQuestionType(String value) {
        return Arrays.stream(QuestionType.values())
                .filter(type -> type.name().equalsIgnoreCase(value))
                .findFirst()
                .orElse(null);
    }

    private static void checkInteger(Map<String, FieldViolation> violations, Map<String, String> row, String column) {
        if (row.get(column) != null && toInteger(row.get(column)) == null) {
            add(violations, typeMismatch(row, column));
        }
    }

    private static FieldViolation typeMismatch(Map<String, String> row, String column) {
        return new FieldViolation(column, row.get(column), CommonErrorCode.COMMON_TYPE_MISMATCH, Map.of());
    }

    private static void checkConstraints(Map<String, FieldViolation> violations, Object request) {
        VALIDATOR.validate(request).stream()
                .map(DevCurriculumImportValidator::toFieldViolation)
                .sorted(Comparator.comparing(FieldViolation::field).thenComparing(v -> v.reason().name()))
                .forEach(violation -> add(violations, violation));
    }

    /** 사유 코드는 API 요청의 검증과 같이 제약의 이름에서 정한다(@NotBlank는 COMMON_NOT_BLANK). */
    private static FieldViolation toFieldViolation(ConstraintViolation<?> violation) {
        String constraint = violation.getConstraintDescriptor().getAnnotation().annotationType().getSimpleName();
        String code = "COMMON_" + constraint.replaceAll("(?<=[a-z])(?=[A-Z])", "_").toUpperCase();
        return new FieldViolation(violation.getPropertyPath().toString(), violation.getInvalidValue(),
                CommonErrorCode.valueOf(code), violation.getConstraintDescriptor().getAttributes());
    }

    /** 이미 위반이 있는 열이면 추가하지 않는다. 선택지 하나의 위반({@code choices[n]})은 choices 열의 위반이다. */
    private static void add(Map<String, FieldViolation> violations, FieldViolation violation) {
        String column = violation.field().replaceAll("\\[.*", "");
        violations.putIfAbsent(column,
                new FieldViolation(column, violation.value(), violation.reason(), violation.params()));
    }
}
