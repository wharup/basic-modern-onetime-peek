package com.example.lms.classes.repository.dto;

import lombok.Getter;
import lombok.Setter;

/** 차수에 있는 커리큘럼의 종류별 건수. 차수를 개설하며 과정에서 복제한 건수를 응답할 때 읽는다. */
@Getter
@Setter
public class ClassCopiedCountsEntity {

    private int lessons;

    private int assignments;

    private int exams;

    private int examQuestions;

    private int surveys;

    private int surveyQuestions;
}
