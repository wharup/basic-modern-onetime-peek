package com.example.lms.completion.policy;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * 법정 의무 교육의 수료 기준. 모든 차시를 끝까지 학습하고(진도율 100%) 필수 설문에 모두 응답해야 한다. 차수의 최소 진도율은 쓰지 않으며
 * 과제와 시험은 확인하지 않는다.
 */
public class MandatoryCompletionPolicy implements CompletionPolicy {

    /** 수료에 필요한 진도율. 차수마다 다르게 정하지 않는다 */
    private static final BigDecimal REQUIRED_PROGRESS_RATE = new BigDecimal("100");

    @Override
    public CompletionResult judge(LearningRecord record) {
        List<CompletionCondition> unmetConditions = new ArrayList<>();
        if (!record.hasProgressAtLeast(REQUIRED_PROGRESS_RATE)) {
            unmetConditions.add(CompletionCondition.PROGRESS);
        }
        if (!record.surveySubmitted()) {
            unmetConditions.add(CompletionCondition.SURVEY);
        }
        return new CompletionResult(unmetConditions);
    }
}
