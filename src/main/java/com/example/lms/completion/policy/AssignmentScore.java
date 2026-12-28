package com.example.lms.completion.policy;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * 필수 과제 하나의 성적.
 *
 * @param submitted 제출했는가. 반려된 제출은 제출하지 않은 것과 같다
 * @param graded 채점이 끝났는가
 * @param score 채점된 점수. 채점되지 않았으면 0이다
 * @param maxScore 만점(1 이상)
 */
public record AssignmentScore(boolean submitted, boolean graded, int score, int maxScore) {

    /** 100점 만점으로 환산한 점수. 소수 둘째 자리 아래는 버린다. */
    public BigDecimal percentScore() {
        return BigDecimal.valueOf(score * 100L).divide(BigDecimal.valueOf(maxScore), LearningRecord.SCORE_SCALE,
                RoundingMode.DOWN);
    }
}
