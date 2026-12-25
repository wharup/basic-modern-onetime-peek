package com.example.lms.course.common;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import com.example.lms.common.error.ApiException.FieldViolation;
import com.example.lms.common.error.CommonErrorCode;
import com.example.lms.course.repository.dto.QuestionType;
import com.example.lms.course.repository.dto.SurveyQuestionType;

/**
 * 시험 문항과 설문 문항의 유형별 규칙을 검사한다. 과정, 개발 커리큘럼, 차수의 문항은 규칙이 같으므로 여러 모듈이 함께 쓴다.
 *
 * <p>위반 목록만 반환하고 예외는 던지지 않는다. 위반이 없으면 빈 목록이다. 첫 위반만 응답할지, 가져오기처럼 모아서 응답할지와
 * 필드 이름 앞에 붙일 위치({@code questions[0].})는 부르는 쪽이 정한다.
 */
public final class QuestionValidator {

    private static final int MIN_CHOICES = 2;
    private static final int MAX_CHOICES = 10;

    /** 선택지 하나와 단답형 정답, 답안의 최대 길이 */
    private static final int MAX_TEXT_LENGTH = 500;

    /** 선택지 번호의 표기. 부호, 앞의 0, 공백이 없어야 정답과 답안을 문자열로 비교해도 채점이 틀리지 않는다 */
    private static final Pattern CHOICE_NO = Pattern.compile("[1-9][0-9]*");

    private QuestionValidator() {
    }

    /**
     * 시험 문항의 선택지와 정답을 검사한다. MULTIPLE은 선택지 2~10개(각 1~500자)와 정답인 선택지의 번호(1부터), SHORT는
     * 1~500자의 정답이 필요하다. ESSAY는 검사하지 않는다. 위반의 필드는 choices, choices[n], answer이다.
     */
    public static List<FieldViolation> checkQuestion(QuestionType type, List<String> choices, String answer) {
        List<FieldViolation> violations = new ArrayList<>();
        if (type == QuestionType.MULTIPLE) {
            violations.addAll(checkChoices(choices));
            // 선택지가 올바르지 않으면 번호의 상한을 정할 수 없으므로 1 이상인지만 검사한다
            int choiceCount = violations.isEmpty() ? choices.size() : Integer.MAX_VALUE;
            violations.addAll(checkChoiceNo("answer", answer, choiceCount));
        } else if (type == QuestionType.SHORT) {
            violations.addAll(checkText("answer", answer));
        }
        return violations;
    }

    /** 설문 문항의 선택지를 검사한다. CHOICE는 선택지 2~10개(각 1~500자)가 필요하다. 위반의 필드는 choices, choices[n]이다. */
    public static List<FieldViolation> checkSurveyQuestion(SurveyQuestionType type, List<String> choices) {
        return type == SurveyQuestionType.CHOICE ? checkChoices(choices) : List.of();
    }

    /**
     * 응시자가 저장하는 답안의 형식을 검사한다. MULTIPLE은 선택지의 번호, SHORT는 1~500자여야 한다. ESSAY는 검사하지 않는다.
     * 위반의 필드는 answerText이다.
     */
    public static List<FieldViolation> checkAnswer(QuestionType type, List<String> choices, String answerText) {
        if (type == QuestionType.MULTIPLE) {
            return checkChoiceNo("answerText", answerText, choices == null ? 0 : choices.size());
        }
        if (type == QuestionType.SHORT) {
            return checkText("answerText", answerText);
        }
        return List.of();
    }

    private static List<FieldViolation> checkChoices(List<String> choices) {
        if (choices == null || choices.isEmpty()) {
            return List.of(violation("choices", null, CommonErrorCode.COMMON_REQUIRED));
        }
        if (choices.size() < MIN_CHOICES) {
            return List.of(violation("choices", choices, CommonErrorCode.COMMON_NOT_ALLOWED_VALUE));
        }
        if (choices.size() > MAX_CHOICES) {
            return List.of(violation("choices", choices, CommonErrorCode.COMMON_LIMIT_EXCEEDED));
        }
        List<FieldViolation> violations = new ArrayList<>();
        for (int i = 0; i < choices.size(); i++) {
            violations.addAll(checkText("choices[" + i + "]", choices.get(i)));
        }
        return violations;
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

    private static List<FieldViolation> checkChoiceNo(String field, String value, int choiceCount) {
        if (value == null) {
            return List.of(violation(field, null, CommonErrorCode.COMMON_REQUIRED));
        }
        if (!isChoiceNo(value, choiceCount)) {
            return List.of(violation(field, value, CommonErrorCode.COMMON_NOT_ALLOWED_VALUE));
        }
        return List.of();
    }

    private static boolean isChoiceNo(String value, int choiceCount) {
        if (!CHOICE_NO.matcher(value).matches()) {
            return false;
        }
        try {
            return Integer.parseInt(value) <= choiceCount;
        } catch (NumberFormatException e) {
            // int의 범위를 벗어난 큰 수이다
            return false;
        }
    }

    private static FieldViolation violation(String field, Object value, CommonErrorCode reason) {
        return new FieldViolation(field, value, reason, Map.of());
    }
}
