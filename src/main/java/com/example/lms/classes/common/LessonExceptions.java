package com.example.lms.classes.common;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.example.lms.common.error.ApiException;
import com.example.lms.common.error.ApiException.FieldViolation;
import com.example.lms.common.error.CommonErrorCode;

/**
 * 차시와 차시 진도 영역의 Service가 던지는 예외를 생성한다. 전용 오류 코드가 없어 공통 오류 코드만 쓴다. 차수의 상태 때문에 차시를
 * 변경할 수 없는 경우는 {@link ClassExceptions#invalidState}이다. 던지는 일은 Service의 본문이 한다.
 */
public final class LessonExceptions {

    private LessonExceptions() {
    }

    /** 차시가 없을 때와 다른 차수의 차시일 때 동일하게 사용한다. */
    public static ApiException notFound(UUID lessonId) {
        return ApiException.notFound("lessonId", lessonId);
    }

    /** 진도 기록이 있는 차시는 재생 시간을 변경하거나 삭제할 수 없다. */
    public static ApiException invalidState(UUID lessonId) {
        return new ApiException(CommonErrorCode.COMMON_INVALID_STATE).detail("lessonId", lessonId);
    }

    /** 같은 차수에 이미 있는 정렬 순서이다. */
    public static ApiException duplicateSortOrder(int sortOrder) {
        return ApiException.validation("sortOrder", sortOrder, CommonErrorCode.COMMON_DUPLICATE_VALUE);
    }

    /** 재생 위치가 차시의 재생 시간을 초과했다. */
    public static ApiException positionExceeded(int positionSec, int durationSec) {
        return ApiException.validation("positionSec", positionSec, CommonErrorCode.COMMON_MAX,
                Map.of("value", durationSec));
    }

    /**
     * 가져오기의 저장(commit)인데 오류 행이 있다. 위반의 필드는 {@code rows[행 번호].열 이름}이다.
     *
     * @param violationsByRow 행 번호(1부터) → 그 행의 위반
     */
    public static ApiException importFailed(Map<Integer, List<FieldViolation>> violationsByRow) {
        List<FieldViolation> violations = new ArrayList<>();
        violationsByRow.forEach((row, rowViolations) -> rowViolations.forEach(v -> violations.add(
                new FieldViolation("rows[" + row + "]." + v.field(), v.value(), v.reason(), v.params()))));
        return ApiException.validation(violations);
    }
}
