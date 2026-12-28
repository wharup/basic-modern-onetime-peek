package com.example.lms.completion.policy;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.Test;

/** 학습 기록이 계산하는 점수. 수료 기준이 이 값을 쓴다. */
class LearningRecordTest {

    @Test
    void 과제_점수는_100점_만점으로_환산해_평균하고_소수_둘째_자리_아래를_버린다() {
        //1. 만점이 3점인 과제의 1점은 33.33점, 2점은 66.66점으로 환산하는지 확인
        AssignmentScore one = new AssignmentScore(true, true, 1, 3);
        AssignmentScore two = new AssignmentScore(true, true, 2, 3);
        assertThat(one.percentScore()).isEqualByComparingTo("33.33");
        assertThat(two.percentScore()).isEqualByComparingTo("66.66");

        //2. 평균 49.995점에서 소수 둘째 자리 아래를 버리는지 확인
        LearningRecord record = new LearningRecord(BigDecimal.ZERO, List.of(one, two), List.of(), true);
        assertThat(record.averageAssignmentScore()).isEqualByComparingTo("49.99");
    }

    @Test
    void 시험_점수는_시험마다의_최고_점수를_평균하고_소수_둘째_자리_아래를_버린다() {
        //1. 최고 점수가 70점, 85점, 90점인 시험의 평균 81.666...점에서 소수 둘째 자리 아래를 버리는지 확인
        LearningRecord record = new LearningRecord(BigDecimal.ZERO, List.of(),
                List.of(new ExamScore(true, 70), new ExamScore(true, 85), new ExamScore(true, 90)), true);
        assertThat(record.averageExamScore()).isEqualByComparingTo("81.66");
    }

    @Test
    void 필수_과제나_필수_시험이_없으면_모두_제출하고_합격한_것이며_평균은_0이다() {
        //1. 필수 과제와 필수 시험이 없는 학습 기록 준비
        LearningRecord record = new LearningRecord(BigDecimal.ZERO, List.of(), List.of(), true);

        //2. 과제와 시험에 대한 질문에 모두 충족으로 답하는지 확인
        assertThat(record.hasAssignments()).isFalse();
        assertThat(record.hasExams()).isFalse();
        assertThat(record.hasSubmittedAllAssignments()).isTrue();
        assertThat(record.hasAllAssignmentsGraded()).isTrue();
        assertThat(record.hasPassedAllExams()).isTrue();
        assertThat(record.hasEveryExamScoreAtLeast(100)).isTrue();

        //3. 평균은 0인지 확인
        assertThat(record.averageAssignmentScore()).isEqualByComparingTo("0");
        assertThat(record.averageExamScore()).isEqualByComparingTo("0");
    }
}
