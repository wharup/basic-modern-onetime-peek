package com.example.lms.completion.policy;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.example.lms.course.repository.dto.CourseType;

/** 과정 종류에 해당하는 수료 기준이 선택되는지 확인한다. 종류마다의 기준은 그 수료 기준의 테스트가 확인한다. */
class CompletionPoliciesTest {

    private static final BigDecimal MIN_PROGRESS_RATE = new BigDecimal("80.00");

    @Test
    void 같은_학습_기록도_과정_종류에_따라_판정이_다르다() {
        //1. 진도율 90%, 과제는 제출만 하고 채점 전, 시험은 70점으로 합격, 설문은 응답한 학습 기록 준비
        LearningRecord record = new LearningRecord(new BigDecimal("90.00"),
                List.of(new AssignmentScore(true, false, 0, 100)), List.of(new ExamScore(true, 70)), true);

        //2. 일반 과정은 네 조건을 모두 충족하므로 수료인지 확인
        assertThat(judge(CourseType.GENERAL, record).isSatisfied()).isTrue();

        //3. 법정 의무 교육은 진도율이 100%가 아니므로 수료가 아닌지 확인
        assertThat(judge(CourseType.MANDATORY, record).unmetConditions())
                .containsExactly(CompletionCondition.PROGRESS);

        //4. 자격 과정은 채점되지 않은 과제가 있어 총점을 충족하지 못하는지 확인
        assertThat(judge(CourseType.CERTIFICATION, record).unmetConditions())
                .containsExactly(CompletionCondition.TOTAL_SCORE);
    }

    @Test
    void 일반_과정과_자격_과정은_차수의_최소_진도율을_쓰고_법정_의무_교육은_쓰지_않는다() {
        //1. 진도율이 90%이고 다른 조건은 모두 충족한 학습 기록 준비
        LearningRecord record = new LearningRecord(new BigDecimal("90.00"),
                List.of(new AssignmentScore(true, true, 100, 100)), List.of(new ExamScore(true, 100)), true);
        BigDecimal higher = new BigDecimal("95.00");
        BigDecimal lower = new BigDecimal("50.00");

        //2. 최소 진도율이 95%인 차수에서는 일반 과정과 자격 과정이 진도율을 충족하지 못하는지 확인
        assertThat(CompletionPolicies.of(CourseType.GENERAL, higher).judge(record).unmetConditions())
                .containsExactly(CompletionCondition.PROGRESS);
        assertThat(CompletionPolicies.of(CourseType.CERTIFICATION, higher).judge(record).unmetConditions())
                .containsExactly(CompletionCondition.PROGRESS);

        //3. 법정 의무 교육은 최소 진도율이 50%인 차수에서도 100%가 아니면 충족하지 못하는지 확인
        assertThat(CompletionPolicies.of(CourseType.MANDATORY, lower).judge(record).unmetConditions())
                .containsExactly(CompletionCondition.PROGRESS);
    }

    private static CompletionResult judge(CourseType courseType, LearningRecord record) {
        return CompletionPolicies.of(courseType, MIN_PROGRESS_RATE).judge(record);
    }
}
