package com.example.lms.survey.repository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.example.lms.survey.repository.dto.SurveyEntity;
import com.example.lms.survey.repository.dto.SurveyOverviewEntity;
import com.example.lms.survey.repository.dto.SurveyQuestionEntity;

/**
 * 설문 매퍼. 설문과 설문 문항(survey_question)을 다룬다. SQL은 resources/mapper/survey/SurveyMapper.xml에 있다. 응답과 집계는
 * {@link SurveyResponseMapper}가 맡는다.
 */
@Mapper
public interface SurveyMapper {

    int insert(SurveyEntity survey);

    /**
     * 차수는 저장하지 않는다.
     *
     * @param expectedUpdatedAt 설문을 조회했을 때의 수정 일시. 지금의 값과 다르면 변경하지 않고 0을 반환한다
     */
    int update(@Param("survey") SurveyEntity survey, @Param("expectedUpdatedAt") Instant expectedUpdatedAt);

    int delete(@Param("id") UUID id);

    SurveyEntity selectById(@Param("id") UUID id);

    /** 이 수강 건의 차수에 속한 설문이면 반환한다. 설문이나 수강 건이 없거나 다른 차수의 설문이면 null이다. */
    SurveyEntity selectByIdAndEnrollmentId(@Param("id") UUID id, @Param("enrollmentId") UUID enrollmentId);

    SurveyOverviewEntity selectOverviewById(@Param("id") UUID id, @Param("currentUserId") UUID currentUserId);

    /** 차수의 모든 설문을 응답 시작 일시의 순서로 조회한다. */
    List<SurveyOverviewEntity> selectListByClassId(@Param("classId") UUID classId,
            @Param("currentUserId") UUID currentUserId);

    /** 이 사용자가 이 차수를 수강 중이거나 수료했는가(ENROLLED, COMPLETED). 차수가 없어도 false이다. */
    boolean existsLearner(@Param("classId") UUID classId, @Param("userId") UUID userId);

    /** 이 수강 건의 차수에 이 수강 건이 응답하지 않은 필수 설문이 있는가. */
    boolean existsRequiredUnsubmitted(@Param("enrollmentId") UUID enrollmentId);

    // ---------- 문항 ----------

    int insertQuestion(SurveyQuestionEntity question);

    int deleteQuestionsBySurveyId(@Param("surveyId") UUID surveyId);

    /** 정렬 순서대로 조회한다. */
    List<SurveyQuestionEntity> selectQuestionsBySurveyId(@Param("surveyId") UUID surveyId);
}
