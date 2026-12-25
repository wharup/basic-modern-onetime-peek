package com.example.lms.survey.repository;

import java.util.List;
import java.util.UUID;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.example.lms.survey.repository.dto.SurveyAnswerCountEntity;
import com.example.lms.survey.repository.dto.SurveyAnswerEntity;
import com.example.lms.survey.repository.dto.SurveyResponseEntity;
import com.example.lms.survey.repository.dto.SurveyTextAnswerEntity;

/**
 * 설문 응답 매퍼. 응답과 답변(survey_answer)의 저장과 익명 집계를 다룬다. SQL은
 * resources/mapper/survey/SurveyResponseMapper.xml에 있다.
 *
 * <p>누가 무엇을 답했는지 드러나지 않도록 응답과 답변을 한 건씩 조회하는 메서드를 두지 않는다.
 */
@Mapper
public interface SurveyResponseMapper {

    /** 같은 수강 건의 응답이 이미 있으면 저장하지 않고 0을 반환한다. */
    int insert(SurveyResponseEntity response);

    int insertAnswer(SurveyAnswerEntity answer);

    boolean existsBySurveyId(@Param("surveyId") UUID surveyId);

    boolean existsBySurveyIdAndEnrollmentId(@Param("surveyId") UUID surveyId,
            @Param("enrollmentId") UUID enrollmentId);

    long selectCountBySurveyId(@Param("surveyId") UUID surveyId);

    /** 평점 문항과 선택 문항의 값별 건수. 답변이 없는 값은 조회되지 않는다. */
    List<SurveyAnswerCountEntity> selectAnswerCounts(@Param("surveyId") UUID surveyId);

    /**
     * 서술 문항의 답변. 문항마다 먼저 제출된 limit건을 답변 내용의 순서로 조회한다. 제출한 순서로 조회하면 문항마다 같은 위치의 답변이
     * 같은 응답자의 것임이 드러난다.
     */
    List<SurveyTextAnswerEntity> selectTextAnswers(@Param("surveyId") UUID surveyId, @Param("limit") int limit);
}
