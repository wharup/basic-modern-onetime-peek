package com.example.lms.course.repository;

import java.util.List;
import java.util.UUID;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.example.lms.course.repository.dto.CourseAssignmentEntity;
import com.example.lms.course.repository.dto.CourseEntity;
import com.example.lms.course.repository.dto.CourseExamEntity;
import com.example.lms.course.repository.dto.CourseExamQuestionEntity;
import com.example.lms.course.repository.dto.CourseLessonEntity;
import com.example.lms.course.repository.dto.CourseQueryCriteria;
import com.example.lms.course.repository.dto.CourseStatus;
import com.example.lms.course.repository.dto.CourseSurveyEntity;
import com.example.lms.course.repository.dto.CourseSurveyQuestionEntity;

/**
 * 과정 매퍼. 과정과 그 표준 구성(차시, 과제, 시험, 시험 문항, 설문, 설문 문항)을 다룬다. 표준 구성은 등록한 뒤 변경하지 않으므로
 * 저장과 조회만 있다. SQL은 resources/mapper/course/CourseMapper.xml에 있다.
 */
@Mapper
public interface CourseMapper {

    int insert(CourseEntity course);

    int update(@Param("course") CourseEntity course, @Param("expectedStatus") CourseStatus expectedStatus);

    CourseEntity selectById(@Param("id") UUID id);

    List<CourseEntity> selectList(CourseQueryCriteria criteria);

    long selectCount(CourseQueryCriteria criteria);

    List<CourseEntity> selectListByCodeAndStatus(@Param("code") String code, @Param("status") CourseStatus status);

    /** 이 코드의 과정 가운데 가장 큰 버전 번호. 과정이 없으면 0이다. */
    int selectMaxVersionNoByCode(@Param("code") String code);

    boolean existsByCode(@Param("code") String code);

    boolean existsBySourceProjectId(@Param("sourceProjectId") UUID sourceProjectId);

    // ---------- 표준 구성 ----------
    int insertLesson(CourseLessonEntity lesson);

    int insertAssignment(CourseAssignmentEntity assignment);

    int insertExam(CourseExamEntity exam);

    int insertExamQuestion(CourseExamQuestionEntity question);

    int insertSurvey(CourseSurveyEntity survey);

    int insertSurveyQuestion(CourseSurveyQuestionEntity question);

    List<CourseLessonEntity> selectLessonsByCourseId(@Param("courseId") UUID courseId);

    List<CourseAssignmentEntity> selectAssignmentsByCourseId(@Param("courseId") UUID courseId);

    List<CourseExamEntity> selectExamsByCourseId(@Param("courseId") UUID courseId);

    /** 이 과정의 모든 시험의 문항. 시험마다 정렬 순서대로 조회된다. */
    List<CourseExamQuestionEntity> selectExamQuestionsByCourseId(@Param("courseId") UUID courseId);

    List<CourseSurveyEntity> selectSurveysByCourseId(@Param("courseId") UUID courseId);

    /** 이 과정의 모든 설문의 문항. 설문마다 정렬 순서대로 조회된다. */
    List<CourseSurveyQuestionEntity> selectSurveyQuestionsByCourseId(@Param("courseId") UUID courseId);
}
