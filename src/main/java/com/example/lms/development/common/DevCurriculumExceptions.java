package com.example.lms.development.common;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.example.lms.common.error.ApiException;
import com.example.lms.common.error.ApiException.FieldViolation;
import com.example.lms.common.error.CommonErrorCode;

/**
 * 개발 커리큘럼의 Service가 던지는 예외를 생성한다. 전용 오류 코드가 없어 공통 오류 코드만 쓴다. 던지는 일은 Service의 본문이 한다.
 * 프로젝트를 찾을 수 없거나 잠겨 있을 때의 예외는 {@link CourseDevProjectExceptions}가 생성한다.
 */
public final class DevCurriculumExceptions {

    private DevCurriculumExceptions() {
    }

    /** 이 프로젝트에 개발 차시가 없다. */
    public static ApiException lessonNotFound(UUID devLessonId) {
        return ApiException.notFound("devLessonId", devLessonId);
    }

    /** 이 프로젝트에 개발 과제가 없다. */
    public static ApiException assignmentNotFound(UUID devAssignmentId) {
        return ApiException.notFound("devAssignmentId", devAssignmentId);
    }

    /** 이 프로젝트에 개발 시험이 없다. */
    public static ApiException examNotFound(UUID devExamId) {
        return ApiException.notFound("devExamId", devExamId);
    }

    /** 이 시험에 개발 시험 문항이 없다. */
    public static ApiException examQuestionNotFound(UUID devExamQuestionId) {
        return ApiException.notFound("devExamQuestionId", devExamQuestionId);
    }

    /** 이 프로젝트에 개발 설문이 없다. */
    public static ApiException surveyNotFound(UUID devSurveyId) {
        return ApiException.notFound("devSurveyId", devSurveyId);
    }

    /** 같은 개발과정의 다른 차시나 같은 시험의 다른 문항이 이미 사용 중인 순서이다. */
    public static ApiException duplicateSortOrder(int sortOrder) {
        return ApiException.validation("sortOrder", sortOrder, CommonErrorCode.COMMON_DUPLICATE_VALUE);
    }

    /** 문항의 선택지나 정답이 유형에 맞지 않거나, 설문의 문항 안에서 순서가 중복되었다. */
    public static ApiException invalidQuestion(List<FieldViolation> violations) {
        return ApiException.validation(violations);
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
