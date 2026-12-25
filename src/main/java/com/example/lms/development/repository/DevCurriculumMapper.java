package com.example.lms.development.repository;

import java.util.List;
import java.util.UUID;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.example.lms.development.repository.dto.DevAssignmentEntity;
import com.example.lms.development.repository.dto.DevCurriculumCountsEntity;
import com.example.lms.development.repository.dto.DevExamEntity;
import com.example.lms.development.repository.dto.DevExamQuestionEntity;
import com.example.lms.development.repository.dto.DevLessonEntity;
import com.example.lms.development.repository.dto.DevSurveyEntity;
import com.example.lms.development.repository.dto.DevSurveyQuestionEntity;

/** 개발 커리큘럼(차시, 과제, 시험과 문항, 설문과 문항)의 매퍼. 목록은 모두 정렬 순서대로 조회한다. */
@Mapper
public interface DevCurriculumMapper {

    // ---------- 차시 ----------
    int insertLesson(DevLessonEntity lesson);

    int updateLesson(DevLessonEntity lesson);

    int deleteLesson(@Param("id") UUID id);

    int deleteLessonsByDevCourseId(@Param("devCourseId") UUID devCourseId);

    DevLessonEntity selectLessonById(@Param("id") UUID id);

    List<DevLessonEntity> selectLessonsByDevCourseId(@Param("devCourseId") UUID devCourseId);

    /** 이 개발과정에 같은 순서의 차시가 있는가. 수정할 때는 excludeId로 자신을 제외하고, 등록할 때는 null을 넘긴다. */
    boolean existsLessonBySortOrder(@Param("devCourseId") UUID devCourseId, @Param("sortOrder") int sortOrder,
            @Param("excludeId") UUID excludeId);

    // ---------- 과제 ----------
    int insertAssignment(DevAssignmentEntity assignment);

    int updateAssignment(DevAssignmentEntity assignment);

    int deleteAssignment(@Param("id") UUID id);

    int deleteAssignmentsByDevCourseId(@Param("devCourseId") UUID devCourseId);

    DevAssignmentEntity selectAssignmentById(@Param("id") UUID id);

    List<DevAssignmentEntity> selectAssignmentsByDevCourseId(@Param("devCourseId") UUID devCourseId);

    // ---------- 시험 ----------
    int insertExam(DevExamEntity exam);

    int updateExam(DevExamEntity exam);

    int deleteExam(@Param("id") UUID id);

    int deleteExamsByDevCourseId(@Param("devCourseId") UUID devCourseId);

    DevExamEntity selectExamById(@Param("id") UUID id);

    List<DevExamEntity> selectExamsByDevCourseId(@Param("devCourseId") UUID devCourseId);

    // ---------- 시험 문항 ----------
    int insertExamQuestion(DevExamQuestionEntity question);

    int updateExamQuestion(DevExamQuestionEntity question);

    int deleteExamQuestion(@Param("id") UUID id);

    int deleteExamQuestionsByDevExamId(@Param("devExamId") UUID devExamId);

    int deleteExamQuestionsByDevCourseId(@Param("devCourseId") UUID devCourseId);

    DevExamQuestionEntity selectExamQuestionById(@Param("id") UUID id);

    /** 이 개발과정의 모든 시험의 문항. 시험마다 정렬 순서대로 조회된다. */
    List<DevExamQuestionEntity> selectExamQuestionsByDevCourseId(@Param("devCourseId") UUID devCourseId);

    /** 이 시험에 같은 순서의 시험 문항이 있는가. 수정할 때는 excludeId로 자신을 제외하고, 등록할 때는 null을 넘긴다. */
    boolean existsExamQuestionBySortOrder(@Param("devExamId") UUID devExamId, @Param("sortOrder") int sortOrder,
            @Param("excludeId") UUID excludeId);

    // ---------- 설문 ----------
    int insertSurvey(DevSurveyEntity survey);

    int updateSurvey(DevSurveyEntity survey);

    int deleteSurvey(@Param("id") UUID id);

    int deleteSurveysByDevCourseId(@Param("devCourseId") UUID devCourseId);

    DevSurveyEntity selectSurveyById(@Param("id") UUID id);

    List<DevSurveyEntity> selectSurveysByDevCourseId(@Param("devCourseId") UUID devCourseId);

    // ---------- 설문 문항 ----------
    int insertSurveyQuestion(DevSurveyQuestionEntity question);

    int deleteSurveyQuestionsByDevSurveyId(@Param("devSurveyId") UUID devSurveyId);

    int deleteSurveyQuestionsByDevCourseId(@Param("devCourseId") UUID devCourseId);

    /** 이 개발과정의 모든 설문의 문항. 설문마다 정렬 순서대로 조회된다. */
    List<DevSurveyQuestionEntity> selectSurveyQuestionsByDevCourseId(@Param("devCourseId") UUID devCourseId);

    // ---------- 건수 ----------
    DevCurriculumCountsEntity selectCounts(@Param("devCourseId") UUID devCourseId);
}
