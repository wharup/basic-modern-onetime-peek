package com.example.lms.survey.repository.dto;

import java.time.Instant;
import java.util.UUID;

import lombok.Getter;
import lombok.Setter;

/** 설문과 응답에 표시하는 응답 수, 현재 사용자의 제출 여부를 함께 읽은 조회 결과. 저장에는 쓰지 않는다. */
@Getter
@Setter
public class SurveyOverviewEntity {

    private UUID id;

    private UUID classId;

    private String title;

    private boolean required;

    private Instant openAt;

    private Instant closeAt;

    /** 이 설문에 제출된 전체 응답의 수 */
    private long responseCount;

    /** 현재 사용자가 이 차수를 수강 중이거나 수료한 가장 최근의 수강 건으로 응답했는가 */
    private boolean submitted;
}
