package com.example.lms.completion.policy;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import lombok.RequiredArgsConstructor;

/**
 * 일반 과정의 수료 기준. 진도율이 차수의 최소 진도율 이상이고 필수 과제를 모두 제출했으며 필수 시험에 모두 합격하고 필수 설문에 모두
 * 응답해야 한다.
 */
@RequiredArgsConstructor
public class GeneralCompletionPolicy implements CompletionPolicy {

    /** 차수의 수료 최소 진도율 */
    private final BigDecimal minProgressRate;

    @Override
    public CompletionResult judge(LearningRecord record) {
        List<CompletionCondition> unmetConditions = new ArrayList<>();
        if (!record.hasProgressAtLeast(minProgressRate)) {
            unmetConditions.add(CompletionCondition.PROGRESS);
        }
        if (!record.hasSubmittedAllAssignments()) {
            unmetConditions.add(CompletionCondition.ASSIGNMENT);
        }
        if (!record.hasPassedAllExams()) {
            unmetConditions.add(CompletionCondition.EXAM);
        }
        if (!record.surveySubmitted()) {
            unmetConditions.add(CompletionCondition.SURVEY);
        }
        return new CompletionResult(unmetConditions);
    }
}
