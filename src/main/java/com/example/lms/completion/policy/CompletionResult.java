package com.example.lms.completion.policy;

import java.util.List;

/**
 * 수료 판정의 결과. 충족하지 못한 조건을 담으며, 하나도 없으면 수료 기준을 충족한 것이다.
 *
 * @param unmetConditions 충족하지 못한 조건. 수료 기준이 확인한 순서이다
 */
public record CompletionResult(List<CompletionCondition> unmetConditions) {

    public CompletionResult {
        unmetConditions = List.copyOf(unmetConditions);
    }

    /** 수료 기준을 모두 충족했는가. */
    public boolean isSatisfied() {
        return unmetConditions.isEmpty();
    }
}
