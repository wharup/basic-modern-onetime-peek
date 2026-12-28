package com.example.lms.completion.policy;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/**
 * 수료 판정에 쓰는 한 수강 건의 학습 기록. 판정하는 시점에 조회한 값이며 변경할 수 없다. 수료 기준({@link CompletionPolicy})은 값을
 * 꺼내 계산하지 않고 이 기록에 묻는다.
 *
 * @param progressRate 진도율(0.00~100.00)
 * @param assignments 차수의 필수 과제마다의 성적. 필수 과제가 없으면 빈 목록이다
 * @param exams 차수의 필수 시험마다의 성적. 필수 시험이 없으면 빈 목록이다
 * @param surveySubmitted 차수의 필수 설문에 모두 응답했는가. 필수 설문이 없으면 true이다
 */
public record LearningRecord(BigDecimal progressRate, List<AssignmentScore> assignments, List<ExamScore> exams,
        boolean surveySubmitted) {

    /** 점수의 소수 자릿수. 환산한 점수, 평균, 총점 모두 이 자리 아래를 버린다 */
    static final int SCORE_SCALE = 2;

    public LearningRecord {
        assignments = List.copyOf(assignments);
        exams = List.copyOf(exams);
    }

    /** 진도율이 기준 이상인가. */
    public boolean hasProgressAtLeast(BigDecimal rate) {
        return progressRate.compareTo(rate) >= 0;
    }

    public boolean hasAssignments() {
        return !assignments.isEmpty();
    }

    public boolean hasExams() {
        return !exams.isEmpty();
    }

    /** 필수 과제를 모두 제출했는가. 필수 과제가 없으면 true이다. */
    public boolean hasSubmittedAllAssignments() {
        return assignments.stream().allMatch(AssignmentScore::submitted);
    }

    /** 필수 과제가 모두 채점되었는가. 필수 과제가 없으면 true이다. */
    public boolean hasAllAssignmentsGraded() {
        return assignments.stream().allMatch(AssignmentScore::graded);
    }

    /** 필수 시험에 모두 합격했는가. 필수 시험이 없으면 true이다. */
    public boolean hasPassedAllExams() {
        return exams.stream().allMatch(ExamScore::passed);
    }

    /** 필수 시험마다 최고 점수가 이 점수 이상인가. 필수 시험이 없으면 true이다. */
    public boolean hasEveryExamScoreAtLeast(int score) {
        return exams.stream().allMatch(exam -> exam.bestScore() >= score);
    }

    /** 필수 과제의 점수를 100점 만점으로 환산해 평균한 값. 필수 과제가 없으면 0이다. */
    public BigDecimal averageAssignmentScore() {
        return average(assignments.stream().map(AssignmentScore::percentScore).toList());
    }

    /** 필수 시험의 최고 점수를 평균한 값. 필수 시험이 없으면 0이다. */
    public BigDecimal averageExamScore() {
        return average(exams.stream().map(exam -> BigDecimal.valueOf(exam.bestScore())).toList());
    }

    private static BigDecimal average(List<BigDecimal> scores) {
        if (scores.isEmpty()) {
            return BigDecimal.ZERO;
        }
        BigDecimal sum = scores.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        return sum.divide(BigDecimal.valueOf(scores.size()), SCORE_SCALE, RoundingMode.DOWN);
    }
}
