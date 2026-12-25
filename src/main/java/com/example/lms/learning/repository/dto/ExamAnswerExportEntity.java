package com.example.lms.learning.repository.dto;

import java.util.UUID;

import com.example.lms.course.repository.dto.QuestionType;

import lombok.Getter;
import lombok.Setter;

/** 추출할 시험 답안의 조회 결과. 응시와 문항마다 한 행이다. 읽기 전용 객체이며 정답은 읽지 않는다. */
@Getter
@Setter
public class ExamAnswerExportEntity {

    private UUID attemptId;

    private String userName;

    private int attemptNo;

    /** 문항의 정렬 순서 */
    private int questionOrder;

    private QuestionType type;

    private String question;

    /** 답하지 않은 문항이면 null */
    private String answerText;

    /** 서술형이면 null */
    private Boolean correct;

    /** 채점 전에는 null */
    private Integer score;

    /** 문항의 배점 */
    private int points;
}
