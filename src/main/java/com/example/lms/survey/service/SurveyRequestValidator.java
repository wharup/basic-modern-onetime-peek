package com.example.lms.survey.service;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.example.lms.common.error.ApiException.FieldViolation;
import com.example.lms.common.error.CommonErrorCode;
import com.example.lms.common.util.JsonUtil;
import com.example.lms.course.common.QuestionValidator;
import com.example.lms.course.repository.dto.SurveyQuestionType;
import com.example.lms.survey.repository.dto.SurveyQuestionEntity;
import com.example.lms.survey.service.dto.SurveyAnswerRequest;
import com.example.lms.survey.service.dto.SurveyQuestionRequest;

/**
 * 애너테이션으로 검사할 수 없는 문항과 답변의 규칙을 검사한다. 위반 목록만 반환하고 예외는 던지지 않으며 위반이 없으면 빈 목록이다.
 * 빈이 아니며 static 메서드로 쓴다.
 */
public final class SurveyRequestValidator {

    private static final int MIN_RATING = 1;
    private static final int MAX_RATING = 5;

    /** 서술 답변의 최대 길이 */
    private static final int MAX_TEXT_LENGTH = 2_000;

    private SurveyRequestValidator() {
    }

    /** 문항마다 선택지가 유형에 맞는지, 순서가 설문 안에서 중복되지 않는지 검사한다. 위반의 필드는 {@code questions[n]}으로 시작한다. */
    public static List<FieldViolation> checkQuestions(List<SurveyQuestionRequest> questions) {
        List<FieldViolation> violations = new ArrayList<>();
        Set<Integer> sortOrders = new HashSet<>();
        for (int i = 0; i < questions.size(); i++) {
            String field = "questions[" + i + "]";
            SurveyQuestionRequest question = questions.get(i);
            if (question == null) {
                violations.add(violation(field, null, CommonErrorCode.COMMON_REQUIRED));
                continue;
            }
            QuestionValidator.checkSurveyQuestion(question.getType(), question.getChoices()).forEach(v -> violations
                    .add(new FieldViolation(field + "." + v.field(), v.value(), v.reason(), v.params())));
            if (!sortOrders.add(question.getSortOrder())) {
                violations.add(violation(field + ".sortOrder", question.getSortOrder(),
                        CommonErrorCode.COMMON_DUPLICATE_VALUE));
            }
        }
        return violations;
    }

    /**
     * 설문의 모든 문항에 하나씩 유형에 맞는 값으로 답했는지 검사한다. 답변의 순서는 문항의 순서와 달라도 된다. 위반의 필드는
     * {@code answers[n]}으로 시작하고, 답하지 않은 문항이 있으면 {@code answers}이다.
     *
     * @param questions 설문에 저장된 문항
     */
    public static List<FieldViolation> checkAnswers(List<SurveyQuestionEntity> questions,
            List<SurveyAnswerRequest> answers) {
        Map<UUID, SurveyQuestionEntity> questionsById = questions.stream()
                .collect(Collectors.toMap(SurveyQuestionEntity::getId, Function.identity()));
        List<FieldViolation> violations = new ArrayList<>();
        Set<UUID> answeredIds = new HashSet<>();
        for (int i = 0; i < answers.size(); i++) {
            String field = "answers[" + i + "]";
            SurveyAnswerRequest answer = answers.get(i);
            if (answer == null) {
                violations.add(violation(field, null, CommonErrorCode.COMMON_REQUIRED));
                continue;
            }
            SurveyQuestionEntity question = questionsById.get(answer.getSurveyQuestionId());
            if (question == null) {
                violations.add(violation(field + ".surveyQuestionId", answer.getSurveyQuestionId(),
                        CommonErrorCode.COMMON_INVALID_REFERENCE));
            } else if (!answeredIds.add(question.getId())) {
                violations.add(violation(field + ".surveyQuestionId", answer.getSurveyQuestionId(),
                        CommonErrorCode.COMMON_DUPLICATE_VALUE));
            } else {
                violations.addAll(checkAnswer(field, question, answer));
            }
        }
        if (answeredIds.size() < questions.size()) {
            violations.add(violation("answers", null, CommonErrorCode.COMMON_REQUIRED));
        }
        return violations;
    }

    private static List<FieldViolation> checkAnswer(String field, SurveyQuestionEntity question,
            SurveyAnswerRequest answer) {
        if (question.getType() == SurveyQuestionType.RATING) {
            return checkRating(field + ".ratingValue", answer.getRatingValue());
        }
        if (question.getType() == SurveyQuestionType.CHOICE) {
            return checkChoice(field + ".textValue", answer.getTextValue(),
                    JsonUtil.toList(question.getChoicesJson(), String.class));
        }
        return checkText(field + ".textValue", answer.getTextValue());
    }

    private static List<FieldViolation> checkRating(String field, Integer rating) {
        if (rating == null) {
            return List.of(violation(field, null, CommonErrorCode.COMMON_REQUIRED));
        }
        if (rating < MIN_RATING) {
            return List.of(new FieldViolation(field, rating, CommonErrorCode.COMMON_MIN, Map.of("value", MIN_RATING)));
        }
        if (rating > MAX_RATING) {
            return List.of(new FieldViolation(field, rating, CommonErrorCode.COMMON_MAX, Map.of("value", MAX_RATING)));
        }
        return List.of();
    }

    private static List<FieldViolation> checkChoice(String field, String value, List<String> choices) {
        if (value == null) {
            return List.of(violation(field, null, CommonErrorCode.COMMON_REQUIRED));
        }
        if (!choices.contains(value)) {
            return List.of(violation(field, value, CommonErrorCode.COMMON_NOT_ALLOWED_VALUE));
        }
        return List.of();
    }

    private static List<FieldViolation> checkText(String field, String text) {
        if (text == null) {
            return List.of(violation(field, null, CommonErrorCode.COMMON_REQUIRED));
        }
        if (text.isBlank()) {
            return List.of(violation(field, text, CommonErrorCode.COMMON_NOT_BLANK));
        }
        if (text.length() > MAX_TEXT_LENGTH) {
            return List.of(new FieldViolation(field, text, CommonErrorCode.COMMON_SIZE,
                    Map.of("max", MAX_TEXT_LENGTH)));
        }
        return List.of();
    }

    private static FieldViolation violation(String field, Object value, CommonErrorCode reason) {
        return new FieldViolation(field, value, reason, Map.of());
    }
}
