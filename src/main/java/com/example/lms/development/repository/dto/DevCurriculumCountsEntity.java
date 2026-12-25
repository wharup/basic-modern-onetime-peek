package com.example.lms.development.repository.dto;

import lombok.Getter;
import lombok.Setter;

/** 개발 커리큘럼의 종류별 건수와 총 재생 시간의 조회 결과. 읽기 전용 객체이며 테이블의 엔티티가 아니다. */
@Getter
@Setter
public class DevCurriculumCountsEntity {

    private int lessons;

    private int assignments;

    private int exams;

    /** 모든 시험의 문항 수 */
    private int examQuestions;

    private int surveys;

    /** 모든 설문의 문항 수 */
    private int surveyQuestions;

    /** 차시의 재생 시간의 합(초). 차시가 없으면 0 */
    private long totalDurationSec;
}
