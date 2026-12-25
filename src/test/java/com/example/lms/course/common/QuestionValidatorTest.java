package com.example.lms.course.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.example.lms.common.error.ApiException.FieldViolation;
import com.example.lms.common.error.CommonErrorCode;
import com.example.lms.course.repository.dto.QuestionType;
import com.example.lms.course.repository.dto.SurveyQuestionType;

/** 시험 문항과 설문 문항의 유형별 규칙을 스프링 컨텍스트 없이 확인한다. */
class QuestionValidatorTest {

    private static final List<String> TWO_CHOICES = List.of("가", "나");

    // ---------- 시험 문항 ----------

    @Test
    void 객관식은_선택지와_정답인_선택지의_번호가_필요하다() {
        //1. 첫 번호와 마지막 번호는 정답으로 쓸 수 있는지 확인
        assertThat(QuestionValidator.checkQuestion(QuestionType.MULTIPLE, TWO_CHOICES, "1")).isEmpty();
        assertThat(QuestionValidator.checkQuestion(QuestionType.MULTIPLE, TWO_CHOICES, "2")).isEmpty();

        //2. 선택지의 번호가 아니면 정답의 위반인지 확인
        for (String answer : List.of("0", "3", "-1", "가", "", "1.5")) {
            assertViolation(QuestionValidator.checkQuestion(QuestionType.MULTIPLE, TWO_CHOICES, answer), "answer",
                    CommonErrorCode.COMMON_NOT_ALLOWED_VALUE);
        }

        //3. 선택지와 정답이 모두 누락된 경우 둘 다 위반인지 확인
        assertThat(QuestionValidator.checkQuestion(QuestionType.MULTIPLE, null, null))
                .extracting(FieldViolation::field, FieldViolation::reason)
                .containsExactly(tuple("choices", CommonErrorCode.COMMON_REQUIRED),
                        tuple("answer", CommonErrorCode.COMMON_REQUIRED));
    }

    @Test
    void 선택지의_번호는_부호와_앞의_0과_공백이_없는_정수_표기이다() {
        //1. 첫 번호와 두 자리인 마지막 번호는 위반이 없는지 확인
        List<String> choices = Collections.nCopies(10, "가");
        for (String choiceNo : List.of("1", "10")) {
            assertThat(QuestionValidator.checkQuestion(QuestionType.MULTIPLE, choices, choiceNo)).isEmpty();
            assertThat(QuestionValidator.checkAnswer(QuestionType.MULTIPLE, choices, choiceNo)).isEmpty();
        }

        //2. 다른 표기이거나 선택지 수보다 크면 정답과 답안의 위반인지 확인
        // 마지막 값은 int의 범위를 벗어난다
        for (String choiceNo : List.of("01", "+1", " 1 ", "1 ", "0", "11", "１", "99999999999")) {
            assertViolation(QuestionValidator.checkQuestion(QuestionType.MULTIPLE, choices, choiceNo), "answer",
                    CommonErrorCode.COMMON_NOT_ALLOWED_VALUE);
            assertViolation(QuestionValidator.checkAnswer(QuestionType.MULTIPLE, choices, choiceNo), "answerText",
                    CommonErrorCode.COMMON_NOT_ALLOWED_VALUE);
        }
    }

    @Test
    void 객관식의_선택지는_2개에서_10개이다() {
        //1. 2개와 10개는 위반이 없는지 확인
        assertThat(QuestionValidator.checkQuestion(QuestionType.MULTIPLE, TWO_CHOICES, "1")).isEmpty();
        assertThat(QuestionValidator.checkQuestion(QuestionType.MULTIPLE, Collections.nCopies(10, "가"), "10")).isEmpty();

        //2. 없거나 1개이거나 11개이면 선택지의 위반인지 확인
        assertViolation(QuestionValidator.checkQuestion(QuestionType.MULTIPLE, List.of(), "1"), "choices",
                CommonErrorCode.COMMON_REQUIRED);
        assertViolation(QuestionValidator.checkQuestion(QuestionType.MULTIPLE, List.of("가"), "1"), "choices",
                CommonErrorCode.COMMON_NOT_ALLOWED_VALUE);
        assertViolation(QuestionValidator.checkQuestion(QuestionType.MULTIPLE, Collections.nCopies(11, "가"), "1"),
                "choices", CommonErrorCode.COMMON_LIMIT_EXCEEDED);
    }

    @Test
    void 선택지는_각각_1자에서_500자이다() {
        //1. 올바르지 않은 선택지마다 그 위치가 필드에 포함되는지 확인
        List<String> choices = Arrays.asList("가".repeat(500), null, " ", "가".repeat(501));
        List<FieldViolation> violations = QuestionValidator.checkQuestion(QuestionType.MULTIPLE, choices, "1");
        assertThat(violations).extracting(FieldViolation::field, FieldViolation::reason)
                .containsExactly(tuple("choices[1]", CommonErrorCode.COMMON_REQUIRED),
                        tuple("choices[2]", CommonErrorCode.COMMON_NOT_BLANK),
                        tuple("choices[3]", CommonErrorCode.COMMON_SIZE));

        //2. 길이의 위반에는 사유 문장에 쓸 최대 길이가 있는지 확인
        assertThat(violations.get(2).params()).isEqualTo(Map.of("max", 500));
    }

    @Test
    void 단답형은_500자_이하의_정답이_필요하다() {
        //1. 1자와 500자는 위반이 없는지 확인
        assertThat(QuestionValidator.checkQuestion(QuestionType.SHORT, null, "가")).isEmpty();
        assertThat(QuestionValidator.checkQuestion(QuestionType.SHORT, null, "가".repeat(500))).isEmpty();

        //2. 누락되었거나 공백뿐이거나 501자이면 정답의 위반인지 확인
        assertViolation(QuestionValidator.checkQuestion(QuestionType.SHORT, null, null), "answer",
                CommonErrorCode.COMMON_REQUIRED);
        assertViolation(QuestionValidator.checkQuestion(QuestionType.SHORT, null, " "), "answer",
                CommonErrorCode.COMMON_NOT_BLANK);
        assertViolation(QuestionValidator.checkQuestion(QuestionType.SHORT, null, "가".repeat(501)), "answer",
                CommonErrorCode.COMMON_SIZE);
    }

    @Test
    void 서술형은_선택지와_정답이_없어도_된다() {
        //1. 선택지와 정답이 없어도 위반이 없는지 확인
        assertThat(QuestionValidator.checkQuestion(QuestionType.ESSAY, null, null)).isEmpty();
    }

    // ---------- 설문 문항 ----------

    @Test
    void 선택형_설문_문항만_선택지가_필요하다() {
        //1. 선택형은 선택지가 2개 이상이어야 하는지 확인
        assertThat(QuestionValidator.checkSurveyQuestion(SurveyQuestionType.CHOICE, TWO_CHOICES)).isEmpty();
        assertViolation(QuestionValidator.checkSurveyQuestion(SurveyQuestionType.CHOICE, null), "choices",
                CommonErrorCode.COMMON_REQUIRED);
        assertViolation(QuestionValidator.checkSurveyQuestion(SurveyQuestionType.CHOICE, List.of("가")), "choices",
                CommonErrorCode.COMMON_NOT_ALLOWED_VALUE);

        //2. 평점과 서술형은 선택지가 없어도 되는지 확인
        assertThat(QuestionValidator.checkSurveyQuestion(SurveyQuestionType.RATING, null)).isEmpty();
        assertThat(QuestionValidator.checkSurveyQuestion(SurveyQuestionType.TEXT, null)).isEmpty();
    }

    // ---------- 응시자의 답안 ----------

    @Test
    void 객관식의_답안은_선택지의_번호이다() {
        //1. 선택지의 번호는 위반이 없는지 확인
        assertThat(QuestionValidator.checkAnswer(QuestionType.MULTIPLE, TWO_CHOICES, "2")).isEmpty();

        //2. 선택지에 없는 번호이거나 번호가 아니거나 누락되었으면 답안의 위반인지 확인
        assertViolation(QuestionValidator.checkAnswer(QuestionType.MULTIPLE, TWO_CHOICES, "3"), "answerText",
                CommonErrorCode.COMMON_NOT_ALLOWED_VALUE);
        assertViolation(QuestionValidator.checkAnswer(QuestionType.MULTIPLE, TWO_CHOICES, "나"), "answerText",
                CommonErrorCode.COMMON_NOT_ALLOWED_VALUE);
        assertViolation(QuestionValidator.checkAnswer(QuestionType.MULTIPLE, TWO_CHOICES, null), "answerText",
                CommonErrorCode.COMMON_REQUIRED);
    }

    @Test
    void 단답형의_답안은_500자_이하이고_서술형은_검사하지_않는다() {
        //1. 단답형은 500자까지 위반이 없는지 확인
        assertThat(QuestionValidator.checkAnswer(QuestionType.SHORT, null, "가".repeat(500))).isEmpty();
        assertViolation(QuestionValidator.checkAnswer(QuestionType.SHORT, null, "가".repeat(501)), "answerText",
                CommonErrorCode.COMMON_SIZE);

        //2. 서술형은 501자여도 위반이 없는지 확인
        // 서술형의 길이(5,000자)는 답안을 저장하는 요청의 검증이 확인한다
        assertThat(QuestionValidator.checkAnswer(QuestionType.ESSAY, null, "가".repeat(501))).isEmpty();
    }

    private static void assertViolation(List<FieldViolation> violations, String field, CommonErrorCode reason) {
        assertThat(violations).extracting(FieldViolation::field, FieldViolation::reason)
                .containsExactly(tuple(field, reason));
    }
}
