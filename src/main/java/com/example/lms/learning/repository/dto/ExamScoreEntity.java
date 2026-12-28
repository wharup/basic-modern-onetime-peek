package com.example.lms.learning.repository.dto;

import java.util.UUID;

import lombok.Getter;
import lombok.Setter;

/** 필수 시험 하나와 한 수강 건의 응시 결과를 함께 읽은 조회 결과. 수료 판정에 쓰며 저장에는 쓰지 않는다. */
@Getter
@Setter
public class ExamScoreEntity {

    private UUID examId;

    /** 합격한 응시가 한 건이라도 있는가 */
    private boolean passed;

    /** 채점이 확정된 응시의 최고 점수(0~100). 확정된 응시가 없으면 0이다 */
    private int bestScore;
}
