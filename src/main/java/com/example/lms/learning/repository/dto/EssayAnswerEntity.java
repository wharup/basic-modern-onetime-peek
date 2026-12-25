package com.example.lms.learning.repository.dto;

import java.time.Instant;
import java.util.UUID;

import lombok.Getter;
import lombok.Setter;

/** 채점할 서술형 답안의 조회 결과. 응시자의 이름과 문항을 함께 읽은 읽기 전용 객체이다. */
@Getter
@Setter
public class EssayAnswerEntity {

    private UUID id;

    private UUID attemptId;

    private String userName;

    private UUID questionId;

    private String question;

    /** 답하지 않은 문항이면 null */
    private String answerText;

    /** 문항의 배점 */
    private int points;

    /** 채점 전에는 null */
    private Integer score;

    private Instant answeredAt;
}
