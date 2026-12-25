package com.example.lms.learning.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.example.lms.course.repository.dto.QuestionType;
import com.example.lms.learning.repository.dto.ExamEntity;
import com.example.lms.learning.repository.dto.ExamQuestionEntity;

/** 자동 채점의 비교 규칙과 점수, 종료 시각, 제출 시각의 계산을 확인한다. */
class ExamScoreCalculatorTest {

    private static final Instant STARTED_AT = Instant.parse("2026-03-01T00:00:00Z");

    @Test
    void 종료_시각은_시작_시각에_제한_시간을_더한_시각과_응시_종료_일시_가운데_빠른_쪽이다() {
        //1. 제한 시간이 30분인 시험 준비
        ExamEntity exam = new ExamEntity();
        exam.setTimeLimitMin(30);

        //2. 응시 종료 일시가 늦으면 30분 뒤인지 확인
        exam.setCloseAt(STARTED_AT.plusSeconds(1801));
        assertThat(ExamScoreCalculator.toExpiresAt(exam, STARTED_AT)).isEqualTo("2026-03-01T00:30:00Z");

        //3. 응시 종료 일시가 빠르면 응시 종료 일시인지 확인
        exam.setCloseAt(STARTED_AT.plusSeconds(1799));
        assertThat(ExamScoreCalculator.toExpiresAt(exam, STARTED_AT)).isEqualTo("2026-03-01T00:29:59Z");
    }

    @Test
    void 제출_시각은_종료_시각을_초과하지_않는다() {
        //1. 종료 시각 전에 제출하면 제출한 시각이고 지난 뒤이면 종료 시각인지 확인
        Instant expiresAt = STARTED_AT.plusSeconds(600);
        assertThat(ExamScoreCalculator.toSubmittedAt(expiresAt.minusSeconds(1), expiresAt))
                .isEqualTo(expiresAt.minusSeconds(1));
        assertThat(ExamScoreCalculator.toSubmittedAt(expiresAt.plusSeconds(1), expiresAt)).isEqualTo(expiresAt);
    }

    @Test
    void 객관식은_선택지_번호를_숫자로_비교한다() {
        //1. 표기가 달라도 같은 번호이면 정답이고 다른 번호이면 오답인지 확인
        assertThat(isCorrect(QuestionType.MULTIPLE, "2", "2")).isTrue();
        assertThat(isCorrect(QuestionType.MULTIPLE, "2", "02")).isTrue();
        assertThat(isCorrect(QuestionType.MULTIPLE, "2", "1")).isFalse();
    }

    @Test
    void 객관식_답안의_앞뒤_공백은_무시하고_비교한다() {
        //1. 앞뒤에 공백이 있어도 같은 번호이면 정답이고 다른 번호이면 오답인지 확인
        assertThat(isCorrect(QuestionType.MULTIPLE, "2", " 2 ")).isTrue();
        assertThat(isCorrect(QuestionType.MULTIPLE, "2", " 1 ")).isFalse();
    }

    @Test
    void 숫자가_아닌_객관식_답안은_오답이다() {
        //1. 글자, 빈 문자열, 공백, 소수, int의 범위를 초과하는 수가 예외 없이 오답인지 확인
        for (String answerText : List.of("가", "2번", "", " ", "2.0", "99999999999")) {
            assertThat(isCorrect(QuestionType.MULTIPLE, "2", answerText)).as(answerText).isFalse();
        }
    }

    @Test
    void 단답형은_앞뒤_공백과_대소문자를_무시하고_비교한다() {
        //1. 앞뒤 공백과 대소문자만 다르면 정답인지 확인
        assertThat(isCorrect(QuestionType.SHORT, "Seoul", " SEOUL ")).isTrue();

        //2. 가운데의 공백이 다르거나 일부만 같으면 오답인지 확인
        assertThat(isCorrect(QuestionType.SHORT, "서울시", "서울 시")).isFalse();
        assertThat(isCorrect(QuestionType.SHORT, "서울시", "서울")).isFalse();
    }

    @Test
    void 답하지_않은_문항은_오답이다() {
        //1. 답안이 null이면 유형과 관계없이 오답인지 확인
        assertThat(isCorrect(QuestionType.MULTIPLE, "2", null)).isFalse();
        assertThat(isCorrect(QuestionType.SHORT, "서울", null)).isFalse();
    }

    @Test
    void 점수는_총_배점의_백분율이고_소수점_아래를_버린다() {
        //1. 나누어떨어지지 않는 점수는 버리고 만점은 100인지 확인
        assertThat(ExamScoreCalculator.toScore(2, 3)).isEqualTo(66);
        assertThat(ExamScoreCalculator.toScore(199, 200)).isEqualTo(99);
        assertThat(ExamScoreCalculator.toScore(3, 3)).isEqualTo(100);

        //2. 문항이 없는 시험은 0인지 확인
        assertThat(ExamScoreCalculator.toScore(0, 0)).isZero();
    }

    private static boolean isCorrect(QuestionType type, String answer, String answerText) {
        ExamQuestionEntity question = new ExamQuestionEntity();
        question.setType(type);
        question.setAnswer(answer);
        return ExamScoreCalculator.isCorrect(question, answerText);
    }
}
