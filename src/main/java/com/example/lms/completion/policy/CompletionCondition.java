package com.example.lms.completion.policy;

/** 수료 조건. 과정 종류마다 이 가운데 일부를 확인한다. */
public enum CompletionCondition {
    /** 진도율이 기준 이상이다 */
    PROGRESS,
    /** 필수 과제를 모두 제출했다 */
    ASSIGNMENT,
    /** 필수 시험에 모두 합격했다 */
    EXAM,
    /** 필수 설문에 모두 응답했다 */
    SURVEY,
    /** 필수 시험마다 과락 점수 이상이다 */
    EXAM_CUTOFF,
    /** 과제와 시험을 합산한 총점이 기준 이상이다 */
    TOTAL_SCORE
}
