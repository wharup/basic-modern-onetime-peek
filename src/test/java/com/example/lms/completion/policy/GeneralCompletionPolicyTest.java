package com.example.lms.completion.policy;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.Test;

/** 일반 과정의 수료 기준. 학습 기록만으로 판정하므로 스프링도 목도 쓰지 않는다. */
class GeneralCompletionPolicyTest {

    private static final AssignmentScore SUBMITTED = new AssignmentScore(true, false, 0, 100);
    private static final AssignmentScore NOT_SUBMITTED = new AssignmentScore(false, false, 0, 100);
    private static final ExamScore PASSED = new ExamScore(true, 70);
    private static final ExamScore NOT_PASSED = new ExamScore(false, 69);

    /** 최소 진도율이 80%인 차수의 수료 기준 */
    private final CompletionPolicy policy = new GeneralCompletionPolicy(new BigDecimal("80.00"));

    @Test
    void 진도율과_필수_과제의_제출과_필수_시험의_합격과_필수_설문의_응답을_모두_충족하면_수료이다() {
        //1. 네 조건을 모두 충족한 학습 기록으로 판정
        CompletionResult result = policy.judge(record("80.00", List.of(SUBMITTED), List.of(PASSED), true));

        //2. 충족하지 못한 조건이 없는지 확인
        assertThat(result.isSatisfied()).isTrue();
        assertThat(result.unmetConditions()).isEmpty();
    }

    @Test
    void 진도율이_차수의_최소_진도율에_이르지_못하면_수료가_아니다() {
        //1. 진도율만 최소 진도율보다 낮은 학습 기록으로 판정
        CompletionResult result = policy.judge(record("79.99", List.of(SUBMITTED), List.of(PASSED), true));

        //2. 진도율만 충족하지 못했는지 확인
        assertThat(result.isSatisfied()).isFalse();
        assertThat(result.unmetConditions()).containsExactly(CompletionCondition.PROGRESS);
    }

    @Test
    void 제출하지_않은_필수_과제가_하나라도_있으면_수료가_아니다() {
        //1. 필수 과제 2개 가운데 하나만 제출한 학습 기록으로 판정
        CompletionResult result = policy
                .judge(record("100.00", List.of(SUBMITTED, NOT_SUBMITTED), List.of(PASSED), true));

        //2. 과제만 충족하지 못했는지 확인
        assertThat(result.unmetConditions()).containsExactly(CompletionCondition.ASSIGNMENT);
    }

    @Test
    void 합격하지_않은_필수_시험이_하나라도_있으면_수료가_아니다() {
        //1. 필수 시험 2개 가운데 하나만 합격한 학습 기록으로 판정
        CompletionResult result = policy
                .judge(record("100.00", List.of(SUBMITTED), List.of(PASSED, NOT_PASSED), true));

        //2. 시험만 충족하지 못했는지 확인
        assertThat(result.unmetConditions()).containsExactly(CompletionCondition.EXAM);
    }

    @Test
    void 필수_설문에_모두_응답하지_않았으면_수료가_아니다() {
        //1. 설문만 응답하지 않은 학습 기록으로 판정
        CompletionResult result = policy.judge(record("100.00", List.of(SUBMITTED), List.of(PASSED), false));

        //2. 설문만 충족하지 못했는지 확인
        assertThat(result.unmetConditions()).containsExactly(CompletionCondition.SURVEY);
    }

    @Test
    void 충족하지_못한_조건을_모두_반환한다() {
        //1. 네 조건을 모두 충족하지 못한 학습 기록으로 판정
        CompletionResult result = policy.judge(record("0.00", List.of(NOT_SUBMITTED), List.of(NOT_PASSED), false));

        //2. 네 조건이 확인한 순서대로 담겼는지 확인
        assertThat(result.unmetConditions()).containsExactly(CompletionCondition.PROGRESS,
                CompletionCondition.ASSIGNMENT, CompletionCondition.EXAM, CompletionCondition.SURVEY);
    }

    @Test
    void 필수_과제와_필수_시험이_없는_차수는_진도율과_설문만으로_수료이다() {
        //1. 필수 과제와 필수 시험이 없는 학습 기록으로 판정하면 수료인지 확인
        assertThat(policy.judge(record("80.00", List.of(), List.of(), true)).isSatisfied()).isTrue();
    }

    @Test
    void 과제의_채점_여부와_점수는_확인하지_않는다() {
        //1. 제출만 하고 채점되지 않은 과제와 0점으로 채점된 과제가 있는 학습 기록으로 판정
        AssignmentScore gradedZero = new AssignmentScore(true, true, 0, 100);
        CompletionResult result = policy
                .judge(record("80.00", List.of(SUBMITTED, gradedZero), List.of(PASSED), true));

        //2. 제출했으므로 수료인지 확인
        assertThat(result.isSatisfied()).isTrue();
    }

    private static LearningRecord record(String progressRate, List<AssignmentScore> assignments, List<ExamScore> exams,
            boolean surveySubmitted) {
        return new LearningRecord(new BigDecimal(progressRate), assignments, exams, surveySubmitted);
    }
}
