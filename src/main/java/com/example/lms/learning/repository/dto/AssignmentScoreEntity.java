package com.example.lms.learning.repository.dto;

import java.util.UUID;

import lombok.Getter;
import lombok.Setter;

/** 필수 과제 하나와 한 수강 건의 제출 상태, 점수를 함께 읽은 조회 결과. 수료 판정에 쓰며 저장에는 쓰지 않는다. */
@Getter
@Setter
public class AssignmentScoreEntity {

    private UUID assignmentId;

    private int maxScore;

    /** 제출했는가. 반려된 제출은 제출하지 않은 것과 같다 */
    private boolean submitted;

    /** 채점이 끝났는가 */
    private boolean graded;

    /** 채점된 점수. 채점되지 않았으면 0이다 */
    private int score;
}
