package com.example.lms.completion.policy;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.Test;

/** 법정 의무 교육의 수료 기준. 학습 기록만으로 판정하므로 스프링도 목도 쓰지 않는다. */
class MandatoryCompletionPolicyTest {

    private static final AssignmentScore NOT_SUBMITTED = new AssignmentScore(false, false, 0, 100);
    private static final ExamScore NOT_PASSED = new ExamScore(false, 0);

    private final CompletionPolicy policy = new MandatoryCompletionPolicy();

    @Test
    void 진도율이_100퍼센트이고_필수_설문에_응답했으면_수료이다() {
        //1. 모든 차시를 학습하고 설문에 응답한 학습 기록으로 판정
        CompletionResult result = policy.judge(record("100.00", List.of(), List.of(), true));

        //2. 충족하지 못한 조건이 없는지 확인
        assertThat(result.isSatisfied()).isTrue();
        assertThat(result.unmetConditions()).isEmpty();
    }

    @Test
    void 과제를_제출하지_않고_시험에_합격하지_않아도_수료이다() {
        //1. 제출하지 않은 필수 과제와 합격하지 않은 필수 시험이 있는 학습 기록으로 판정
        CompletionResult result = policy.judge(record("100.00", List.of(NOT_SUBMITTED), List.of(NOT_PASSED), true));

        //2. 과제와 시험은 확인하지 않으므로 수료인지 확인
        assertThat(result.isSatisfied()).isTrue();
    }

    @Test
    void 진도율이_100퍼센트에_이르지_못하면_수료가_아니다() {
        //1. 진도율이 99.99%인 학습 기록으로 판정
        CompletionResult result = policy.judge(record("99.99", List.of(), List.of(), true));

        //2. 진도율만 충족하지 못했는지 확인
        assertThat(result.isSatisfied()).isFalse();
        assertThat(result.unmetConditions()).containsExactly(CompletionCondition.PROGRESS);
    }

    @Test
    void 필수_설문에_모두_응답하지_않았으면_수료가_아니다() {
        //1. 설문에 응답하지 않은 학습 기록으로 판정
        CompletionResult result = policy.judge(record("100.00", List.of(), List.of(), false));

        //2. 설문만 충족하지 못했는지 확인
        assertThat(result.unmetConditions()).containsExactly(CompletionCondition.SURVEY);
    }

    private static LearningRecord record(String progressRate, List<AssignmentScore> assignments, List<ExamScore> exams,
            boolean surveySubmitted) {
        return new LearningRecord(new BigDecimal(progressRate), assignments, exams, surveySubmitted);
    }
}
