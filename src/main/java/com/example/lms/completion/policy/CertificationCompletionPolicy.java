package com.example.lms.completion.policy;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

import lombok.RequiredArgsConstructor;

/**
 * 자격 과정의 수료 기준. 진도율이 차수의 최소 진도율 이상이고, 필수 시험마다 과락 점수 이상이며, 과제와 시험을 합산한 총점이 기준
 * 이상이어야 한다. 시험마다의 합격 점수와 설문은 확인하지 않는다.
 */
@RequiredArgsConstructor
public class CertificationCompletionPolicy implements CompletionPolicy {

    /** 총점에서 과제 점수가 차지하는 비율 */
    private static final BigDecimal ASSIGNMENT_WEIGHT = new BigDecimal("0.3");

    /** 총점에서 시험 점수가 차지하는 비율 */
    private static final BigDecimal EXAM_WEIGHT = new BigDecimal("0.7");

    /** 수료에 필요한 총점 */
    private static final BigDecimal PASS_TOTAL_SCORE = new BigDecimal("60");

    /** 과락 점수. 필수 시험 가운데 하나라도 이 점수에 이르지 못하면 총점과 상관없이 수료하지 못한다 */
    private static final int EXAM_CUTOFF_SCORE = 40;

    /** 차수의 수료 최소 진도율 */
    private final BigDecimal minProgressRate;

    @Override
    public CompletionResult judge(LearningRecord record) {
        List<CompletionCondition> unmetConditions = new ArrayList<>();
        if (!record.hasProgressAtLeast(minProgressRate)) {
            unmetConditions.add(CompletionCondition.PROGRESS);
        }
        if (!record.hasEveryExamScoreAtLeast(EXAM_CUTOFF_SCORE)) {
            unmetConditions.add(CompletionCondition.EXAM_CUTOFF);
        }
        if (!isTotalScoreSatisfied(record)) {
            unmetConditions.add(CompletionCondition.TOTAL_SCORE);
        }
        return new CompletionResult(unmetConditions);
    }

    /**
     * 총점이 기준 이상인가. 채점되지 않은 필수 과제가 있으면 총점을 계산할 수 없으므로 충족하지 않은 것이다. 필수 과제와 필수 시험이 모두
     * 없으면 합산할 점수가 없으므로 충족한 것이다.
     */
    private static boolean isTotalScoreSatisfied(LearningRecord record) {
        if (!record.hasAllAssignmentsGraded()) {
            return false;
        }
        if (!record.hasAssignments() && !record.hasExams()) {
            return true;
        }
        return totalScore(record).compareTo(PASS_TOTAL_SCORE) >= 0;
    }

    /** 과제 점수와 시험 점수를 비율대로 합산한 총점. 한쪽이 없으면 다른 쪽의 점수가 총점이다. 소수 둘째 자리 아래는 버린다. */
    private static BigDecimal totalScore(LearningRecord record) {
        if (!record.hasAssignments()) {
            return record.averageExamScore();
        }
        if (!record.hasExams()) {
            return record.averageAssignmentScore();
        }
        BigDecimal assignmentPart = record.averageAssignmentScore().multiply(ASSIGNMENT_WEIGHT);
        BigDecimal examPart = record.averageExamScore().multiply(EXAM_WEIGHT);
        return assignmentPart.add(examPart).setScale(LearningRecord.SCORE_SCALE, RoundingMode.DOWN);
    }
}
