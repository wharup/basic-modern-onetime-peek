package com.example.lms.completion.policy;

/**
 * 수료 기준. 과정 종류마다 구현이 하나씩 있고 {@link CompletionPolicies}가 종류에 해당하는 것을 반환한다. 판정은 넘겨받은 학습 기록만으로
 * 하는 계산이며 DB나 다른 모듈을 읽지 않는다.
 */
public interface CompletionPolicy {

    /** 학습 기록이 이 수료 기준을 충족하는지 판정한다. */
    CompletionResult judge(LearningRecord record);
}
