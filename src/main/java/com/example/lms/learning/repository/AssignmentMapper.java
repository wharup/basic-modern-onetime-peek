package com.example.lms.learning.repository;

import java.util.List;
import java.util.UUID;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.example.lms.learning.repository.dto.AssignmentEntity;
import com.example.lms.learning.repository.dto.AssignmentOverviewEntity;
import com.example.lms.learning.repository.dto.AssignmentScoreEntity;

/** 과제 매퍼. SQL은 resources/mapper/learning/AssignmentMapper.xml에 있다. */
@Mapper
public interface AssignmentMapper {

    int insert(AssignmentEntity assignment);

    int update(AssignmentEntity assignment);

    int delete(@Param("id") UUID id);

    AssignmentEntity selectById(@Param("id") UUID id);

    /** 이 수강 건의 차수에 속한 과제만 조회한다. 다른 차수의 과제이면 null이다. */
    AssignmentEntity selectByIdAndEnrollmentId(@Param("id") UUID id, @Param("enrollmentId") UUID enrollmentId);

    /** @param enrollmentId 제출물을 함께 조회할 수강 건. null이면 제출물을 조회하지 않는다 */
    List<AssignmentOverviewEntity> selectListByClassId(@Param("classId") UUID classId,
            @Param("enrollmentId") UUID enrollmentId);

    /** 이 사용자가 이 차수를 수강 중이거나 수료한 수강 건 가운데 가장 최근에 신청한 것의 ID. 없으면 null이다. */
    UUID selectLearningEnrollmentId(@Param("classId") UUID classId, @Param("userId") UUID userId);

    /** 이 수강 건의 차수에 있는 필수 과제마다 그 수강 건의 제출 상태와 점수를 조회한다. 필수 과제가 없으면 빈 목록이다. */
    List<AssignmentScoreEntity> selectRequiredScoresByEnrollmentId(@Param("enrollmentId") UUID enrollmentId);
}
