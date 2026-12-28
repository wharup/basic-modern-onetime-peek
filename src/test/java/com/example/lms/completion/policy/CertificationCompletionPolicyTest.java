package com.example.lms.completion.policy;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * 자격 과정의 수료 기준. 학습 기록만으로 판정하므로 스프링도 목도 쓰지 않는다. 총점은 과제 30%와 시험 70%를 합산하고 60점 이상이어야
 * 하며, 과락 점수는 40점이다.
 */
class CertificationCompletionPolicyTest {

    /** 최소 진도율이 80%인 차수의 수료 기준 */
    private final CompletionPolicy policy = new CertificationCompletionPolicy(new BigDecimal("80.00"));

    @Test
    void 진도율과_과락과_총점을_모두_충족하면_수료이다() {
        //1. 과제 80점, 시험 60점인 학습 기록으로 판정. 총점은 80 * 0.3 + 60 * 0.7 = 66점이다
        CompletionResult result = policy.judge(record("80.00", List.of(graded(40, 50)), List.of(exam(60))));

        //2. 충족하지 못한 조건이 없는지 확인
        assertThat(result.isSatisfied()).isTrue();
        assertThat(result.unmetConditions()).isEmpty();
    }

    @Test
    void 시험의_합격_여부와_설문의_응답은_확인하지_않는다() {
        //1. 시험마다의 합격 점수에 이르지 못했고 설문에 응답하지 않은 학습 기록으로 판정
        LearningRecord record = new LearningRecord(new BigDecimal("80.00"), List.of(graded(100, 100)),
                List.of(new ExamScore(false, 50)), false);

        //2. 과락이 아니고 총점이 100 * 0.3 + 50 * 0.7 = 65점이므로 수료인지 확인
        assertThat(policy.judge(record).isSatisfied()).isTrue();
    }

    @Test
    void 진도율이_차수의_최소_진도율에_이르지_못하면_수료가_아니다() {
        //1. 진도율만 최소 진도율보다 낮은 학습 기록으로 판정
        CompletionResult result = policy.judge(record("79.99", List.of(graded(100, 100)), List.of(exam(100))));

        //2. 진도율만 충족하지 못했는지 확인
        assertThat(result.unmetConditions()).containsExactly(CompletionCondition.PROGRESS);
    }

    @Test
    void 총점은_과제_30퍼센트와_시험_70퍼센트를_합산해_60점_이상이어야_한다() {
        //1. 과제가 100점일 때 시험 43점은 총점 60.1점이므로 수료인지 확인
        assertThat(policy.judge(record("100.00", List.of(graded(100, 100)), List.of(exam(43)))).isSatisfied())
                .isTrue();

        //2. 시험 42점은 총점 59.4점이므로 총점만 충족하지 못하는지 확인
        assertThat(policy.judge(record("100.00", List.of(graded(100, 100)), List.of(exam(42)))).unmetConditions())
                .containsExactly(CompletionCondition.TOTAL_SCORE);
    }

    @Test
    void 필수_시험_가운데_하나라도_과락_점수에_이르지_못하면_총점과_상관없이_수료가_아니다() {
        //1. 시험이 100점과 39점인 학습 기록으로 판정. 총점은 100 * 0.3 + 69.5 * 0.7 = 78.65점이다
        CompletionResult result = policy
                .judge(record("100.00", List.of(graded(100, 100)), List.of(exam(100), exam(39))));

        //2. 과락만 충족하지 못했는지 확인
        assertThat(result.unmetConditions()).containsExactly(CompletionCondition.EXAM_CUTOFF);

        //3. 39점이 40점이면 수료인지 확인
        assertThat(policy.judge(record("100.00", List.of(graded(100, 100)), List.of(exam(100), exam(40))))
                .isSatisfied()).isTrue();
    }

    @Test
    void 채점이_확정된_응시가_없는_시험은_0점이므로_과락이다() {
        //1. 응시하지 않았거나 채점을 기다리는 시험이 있는 학습 기록으로 판정
        CompletionResult result = policy.judge(record("100.00", List.of(graded(100, 100)), List.of(exam(0))));

        //2. 과락과 총점(100 * 0.3 + 0 * 0.7 = 30점)을 충족하지 못했는지 확인
        assertThat(result.unmetConditions()).containsExactly(CompletionCondition.EXAM_CUTOFF,
                CompletionCondition.TOTAL_SCORE);
    }

    @Test
    void 채점되지_않은_필수_과제가_있으면_총점을_충족하지_않는다() {
        //1. 제출만 하고 채점되지 않은 과제가 있는 학습 기록으로 판정
        AssignmentScore submitted = new AssignmentScore(true, false, 0, 100);
        CompletionResult result = policy
                .judge(record("100.00", List.of(graded(100, 100), submitted), List.of(exam(100))));

        //2. 다른 점수가 만점이어도 총점을 충족하지 못했는지 확인
        assertThat(result.unmetConditions()).containsExactly(CompletionCondition.TOTAL_SCORE);
    }

    @Test
    void 필수_과제가_없으면_시험_점수가_총점이다() {
        //1. 시험 60점은 수료이고 59점은 총점을 충족하지 못하는지 확인
        assertThat(policy.judge(record("100.00", List.of(), List.of(exam(60)))).isSatisfied()).isTrue();
        assertThat(policy.judge(record("100.00", List.of(), List.of(exam(59)))).unmetConditions())
                .containsExactly(CompletionCondition.TOTAL_SCORE);
    }

    @Test
    void 필수_시험이_없으면_과제_점수가_총점이다() {
        //1. 과제 60점은 수료이고 59점은 총점을 충족하지 못하는지 확인
        assertThat(policy.judge(record("100.00", List.of(graded(60, 100)), List.of())).isSatisfied()).isTrue();
        assertThat(policy.judge(record("100.00", List.of(graded(59, 100)), List.of())).unmetConditions())
                .containsExactly(CompletionCondition.TOTAL_SCORE);
    }

    @Test
    void 필수_과제와_필수_시험이_모두_없으면_진도율만으로_수료이다() {
        //1. 합산할 점수가 없는 학습 기록은 진도율을 충족하면 수료인지 확인
        assertThat(policy.judge(record("80.00", List.of(), List.of())).isSatisfied()).isTrue();
        assertThat(policy.judge(record("79.99", List.of(), List.of())).unmetConditions())
                .containsExactly(CompletionCondition.PROGRESS);
    }

    /** 채점이 끝난 과제 */
    private static AssignmentScore graded(int score, int maxScore) {
        return new AssignmentScore(true, true, score, maxScore);
    }

    /** 최고 점수가 이 점수인 시험. 시험마다의 합격 점수는 70점으로 본다 */
    private static ExamScore exam(int bestScore) {
        return new ExamScore(bestScore >= 70, bestScore);
    }

    /** 설문에 응답한 학습 기록 */
    private static LearningRecord record(String progressRate, List<AssignmentScore> assignments,
            List<ExamScore> exams) {
        return new LearningRecord(new BigDecimal(progressRate), assignments, exams, true);
    }
}
