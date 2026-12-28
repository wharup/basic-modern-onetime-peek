package com.example.lms.completion.policy;

/**
 * 필수 시험 하나의 성적.
 *
 * @param passed 합격한 응시가 한 건이라도 있는가
 * @param bestScore 채점이 확정된 응시의 최고 점수(0~100). 확정된 응시가 없으면 0이다
 */
public record ExamScore(boolean passed, int bestScore) {
}
