package com.example.lms.course.repository.dto;

import java.util.UUID;

import com.example.lms.common.util.UuidV7;

import lombok.Getter;
import lombok.Setter;

/** 과정 시험 문항 (course_exam_question). 과정을 등록할 때 저장하고 이후 변경하지 않는다 */
@Getter
@Setter
public class CourseExamQuestionEntity {

    /** 식별자 */
    private UUID id = UuidV7.next();

    /** 과정 시험 */
    private UUID courseExamId;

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
}
