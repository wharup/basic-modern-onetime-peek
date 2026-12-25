package com.example.lms.learning.repository;

import java.util.List;
import java.util.UUID;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.example.lms.common.paging.PageQuery;
import com.example.lms.learning.repository.dto.SubmissionEntity;
import com.example.lms.learning.repository.dto.SubmissionHistoryEntity;
import com.example.lms.learning.repository.dto.SubmissionOverviewEntity;
import com.example.lms.learning.repository.dto.SubmissionQueryCriteria;
import com.example.lms.learning.repository.dto.SubmissionStatus;

/** 과제 제출과 제출 이력 매퍼. SQL은 resources/mapper/learning/SubmissionMapper.xml에 있다. */
@Mapper
public interface SubmissionMapper {

    /** 같은 과제를 같은 수강 건으로 이미 제출했으면 저장하지 않고 0을 반환한다. */
    int insert(SubmissionEntity submission);

    /** 재제출한 값을 저장한다. 조회한 뒤 상태가 변경되었으면 0을 반환한다. */
    int update(@Param("submission") SubmissionEntity submission,
            @Param("expectedStatus") SubmissionStatus expectedStatus);

    /** 채점한 값만 저장한다. 조회한 뒤 회차가 변경되었으면 0을 반환한다. */
    int updateGrade(SubmissionEntity submission);

    SubmissionEntity selectById(@Param("id") UUID id);

    List<SubmissionOverviewEntity> selectList(SubmissionQueryCriteria criteria);

    long selectCount(SubmissionQueryCriteria criteria);

    /** 상태와 관계없이 이 과제의 제출물을 모두 센다. */
    long selectCountByAssignmentId(@Param("assignmentId") UUID assignmentId);

    int insertHistory(SubmissionHistoryEntity history);

    List<SubmissionHistoryEntity> selectHistoriesBySubmissionId(@Param("submissionId") UUID submissionId,
            @Param("page") PageQuery<Void> page);

    long selectHistoryCountBySubmissionId(@Param("submissionId") UUID submissionId);
}
