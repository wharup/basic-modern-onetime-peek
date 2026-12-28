package com.example.lms.learning.repository;

import java.util.List;
import java.util.UUID;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.example.lms.learning.repository.dto.ExamEntity;
import com.example.lms.learning.repository.dto.ExamOverviewEntity;
import com.example.lms.learning.repository.dto.ExamScoreEntity;

/** 시험 매퍼. SQL은 resources/mapper/learning/ExamMapper.xml에 있다. 문항은 {@link ExamQuestionMapper}가 맡는다. */
@Mapper
public interface ExamMapper {

    int insert(ExamEntity exam);

    int update(ExamEntity exam);

    int delete(@Param("id") UUID id);

    ExamEntity selectById(@Param("id") UUID id);

    /** 이 수강 건의 차수에 속한 시험. 시험이 없거나 다른 차수의 시험이면 null이다. */
    ExamEntity selectByIdAndEnrollmentId(@Param("id") UUID id, @Param("enrollmentId") UUID enrollmentId);

    ExamOverviewEntity selectOverviewById(@Param("id") UUID id);

    /** 응시 시작 일시가 빠른 순서이다. */
    List<ExamOverviewEntity> selectListByClassId(@Param("classId") UUID classId);

    /** 이 사용자가 이 차수를 수강 중이거나 수료한 수강 건 가운데 가장 최근에 신청한 것의 ID. 없으면 null이다. */
    UUID selectLearningEnrollmentId(@Param("classId") UUID classId, @Param("userId") UUID userId);

    /** 이 수강 건의 차수에 있는 필수 시험마다 그 수강 건의 합격 여부와 최고 점수를 조회한다. 필수 시험이 없으면 빈 목록이다. */
    List<ExamScoreEntity> selectRequiredScoresByEnrollmentId(@Param("enrollmentId") UUID enrollmentId);
}
