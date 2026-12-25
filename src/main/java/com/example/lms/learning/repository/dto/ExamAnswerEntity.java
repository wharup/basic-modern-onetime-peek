package com.example.lms.learning.repository.dto;

import java.time.Instant;
import java.util.UUID;

import com.example.lms.common.util.UuidV7;

import lombok.Getter;
import lombok.Setter;

/** 시험 답안 (exam_answer) */
@Getter
@Setter
public class ExamAnswerEntity {

    /** 식별자 */
    private UUID id = UuidV7.next();

    /** 시험 응시 */
    private UUID attemptId;

    /** 시험 문항 */
    private UUID questionId;

    /** 답안. 답하지 않은 문항이면 null */
    private String answerText;

    /** 정답 여부. 채점 전과 서술형은 null */
    private Boolean correct;

    /** 문항 점수. 채점 전에는 null */
    private Integer score;

    /** 서술형 피드백 */
    private String feedback;

    /** 서술형 채점자 */
    private UUID gradedBy;

    /** 답안 저장 일시 */
    private Instant answeredAt = Instant.now();

    /** 수정 일시 */
    private Instant updatedAt = Instant.now();
}
