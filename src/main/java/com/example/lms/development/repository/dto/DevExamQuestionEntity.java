package com.example.lms.development.repository.dto;

import java.time.Instant;
import java.util.UUID;

import com.example.lms.common.util.UuidV7;
import com.example.lms.course.repository.dto.QuestionType;

import lombok.Getter;
import lombok.Setter;

/** 개발 시험 문항 (dev_exam_question) */
@Getter
@Setter
public class DevExamQuestionEntity {

    /** 식별자 */
    private UUID id = UuidV7.next();

    /** 개발 시험 */
    private UUID devExamId;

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

    /** 정렬 순서. 시험 안에서 중복될 수 없다 */
    private int sortOrder;

    /** 생성 일시 */
    private Instant createdAt = Instant.now();
}
