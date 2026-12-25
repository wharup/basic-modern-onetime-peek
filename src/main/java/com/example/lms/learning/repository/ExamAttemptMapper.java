package com.example.lms.learning.repository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.example.lms.learning.repository.dto.AttemptStatus;
import com.example.lms.learning.repository.dto.ExamAttemptEntity;
import com.example.lms.learning.repository.dto.ExamAttemptOverviewEntity;
import com.example.lms.learning.repository.dto.ExamAttemptQueryCriteria;

/** 시험 응시 매퍼. SQL은 resources/mapper/learning/ExamAttemptMapper.xml에 있다. 답안은 {@link ExamAnswerMapper}가 맡는다. */
@Mapper
public interface ExamAttemptMapper {

    int insert(ExamAttemptEntity attempt);

    /** 상태와 그에 딸린 값을 저장한다. 조회한 뒤 상태가 변경되었으면 0을 반환한다. */
    int update(@Param("attempt") ExamAttemptEntity attempt, @Param("expectedStatus") AttemptStatus expectedStatus);

    ExamAttemptEntity selectById(@Param("id") UUID id);

    /** 응시 행을 트랜잭션이 끝날 때까지 잠그고 조회한다. */
    ExamAttemptEntity selectByIdForUpdate(@Param("id") UUID id);

    /** 이 수강 건의 모든 시험의 응시. 시험마다 회차 순서이다. */
    List<ExamAttemptEntity> selectListByEnrollmentId(@Param("enrollmentId") UUID enrollmentId);

    /** 이 수강 건이 이 시험에 응시한 기록. 회차 순서이다. */
    List<ExamAttemptEntity> selectListByExamIdAndEnrollmentId(@Param("examId") UUID examId,
            @Param("enrollmentId") UUID enrollmentId);

    ExamAttemptOverviewEntity selectOverviewById(@Param("id") UUID id);

    List<ExamAttemptOverviewEntity> selectList(ExamAttemptQueryCriteria criteria);

    long selectCount(ExamAttemptQueryCriteria criteria);

    /** 종료 시각이 지났는데 제출하지 않은 응시의 ID. 종료 시각이 빠른 순서이다. */
    List<UUID> selectExpiredIds(@Param("now") Instant now);

    /** 이 시험에 응시 기록이 있는가. 진행 중인 응시도 포함한다. */
    boolean existsByExamId(@Param("examId") UUID examId);
}
