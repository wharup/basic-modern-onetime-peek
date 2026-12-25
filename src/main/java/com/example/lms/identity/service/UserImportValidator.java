package com.example.lms.identity.service;

import java.util.Comparator;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

import com.example.lms.common.error.ApiException.FieldViolation;
import com.example.lms.common.error.CommonErrorCode;
import com.example.lms.common.validation.ConstraintViolationUtil;
import com.example.lms.identity.service.dto.UserCreateRequest;

import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;

/**
 * 일괄 등록하는 행의 검증. 한 명을 생성할 때와 같은 규칙({@link UserCreateRequest}의 검증 애너테이션)으로 검사하고 위반을 예외로
 * 던지지 않고 모아서 반환한다. 이메일이 중복되었는지는 DB와 다른 행을 알아야 하므로 {@link UserService}가 확인한다.
 */
@Component
@RequiredArgsConstructor
public class UserImportValidator {

    private final Validator validator;

    /** 위반이 없으면 빈 목록이다. 사유 코드는 API 요청의 검증과 같다. */
    public List<FieldViolation> validate(UserCreateRequest request) {
        return validator.validate(request).stream()
                .map(v -> ConstraintViolationUtil.toFieldViolation(v.getPropertyPath().toString(),
                        v.getInvalidValue(), v))
                .sorted(Comparator.comparing(FieldViolation::field).thenComparing(v -> v.reason().name()))
                .toList();
    }

    /** 이미 사용 중이거나 파일 안에서 중복된 이메일의 위반을 생성한다. */
    public FieldViolation duplicateEmail(String email) {
        return new FieldViolation("email", email, CommonErrorCode.COMMON_DUPLICATE_VALUE, Map.of());
    }
}
