package com.example.lms.learning.service.dto;

import java.util.UUID;

import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 필수 과제 하나에 대한 한 수강 건의 성적. API의 응답이 아니라 수료를 판정하는 모듈(completion)이
 * {@code AssignmentService.searchRequiredScores}로 읽는다.
 */
@Data
@NoArgsConstructor
public class AssignmentScoreResponse {

    /** 과제 ID */
    private UUID assignmentId;

    /** 만점(1~1,000) */
    private int maxScore;

    /** 제출했는가. 반려된 제출은 제출하지 않은 것과 같다 */
    private boolean submitted;

    /** 채점이 끝났는가 */
    private boolean graded;

    /** 채점된 점수. 채점되지 않았으면 0이다 */
    private int score;
}
