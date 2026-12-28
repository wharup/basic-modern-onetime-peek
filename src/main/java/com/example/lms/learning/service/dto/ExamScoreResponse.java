package com.example.lms.learning.service.dto;

import java.util.UUID;

import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 필수 시험 하나에 대한 한 수강 건의 성적. API의 응답이 아니라 수료를 판정하는 모듈(completion)이
 * {@code ExamService.searchRequiredScores}로 읽는다.
 */
@Data
@NoArgsConstructor
public class ExamScoreResponse {

    /** 시험 ID */
    private UUID examId;

    /** 합격한 응시가 한 건이라도 있는가 */
    private boolean passed;

    /** 채점이 확정된 응시의 최고 점수(0~100). 확정된 응시가 없으면 0이다 */
    private int bestScore;
}
