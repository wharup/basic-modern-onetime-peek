package com.example.lms.learning.repository.dto;

import java.time.Instant;
import java.util.UUID;

import com.example.lms.common.util.UuidV7;
import com.example.lms.course.repository.dto.QuestionType;

import lombok.Getter;
import lombok.Setter;

/** 시험 문항 (exam_question) */
@Getter
@Setter
public class ExamQuestionEntity {

    /** 식별자 */
    private UUID id = UuidV7.next();

    /** 시험 */
    private UUID examId;

    /** MULTIPLE, SHORT, ESSAY */
    private QuestionType type;

    /** 문항 */
    private String question;

    /** 선택지의 JSON 배열. MULTIPLE이 아니면 null */
    private String choicesJson;

    /** 정답. MULTIPLE은 선택지 번호, ESSAY는 null */
    private String answer;

    /** 배점(1~100) */
    private int points;

    /** 정렬 순서 */
    private int sortOrder;

    /** 생성 일시 */
    private Instant createdAt = Instant.now();
}
