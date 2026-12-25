package com.example.lms.survey.repository.dto;

import java.time.Instant;
import java.util.UUID;

import com.example.lms.common.util.UuidV7;

import lombok.Getter;
import lombok.Setter;

/** 설문 응답 (survey_response). 수강 건마다 한 번 저장하고 수정하지 않는다. 누가 응답했는지 알 수 있으므로 집계에는 쓰지 않는다 */
@Getter
@Setter
public class SurveyResponseEntity {

    /** 식별자 */
    private UUID id = UuidV7.next();

    /** 설문 */
    private UUID surveyId;

    /** 수강 등록 */
    private UUID enrollmentId;

    /** 제출 일시 */
    private Instant submittedAt = Instant.now();
}
