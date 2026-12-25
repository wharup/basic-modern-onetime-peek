package com.example.lms.learning.repository;

import java.util.List;
import java.util.UUID;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.example.lms.common.paging.PageQuery;
import com.example.lms.learning.repository.dto.EssayAnswerEntity;
import com.example.lms.learning.repository.dto.ExamAnswerEntity;
import com.example.lms.learning.repository.dto.ExamAnswerExportEntity;
import com.example.lms.learning.repository.dto.ExamAnswerQueryCriteria;

/** 시험 답안 매퍼. SQL은 resources/mapper/learning/ExamAnswerMapper.xml에 있다. */
@Mapper
public interface ExamAnswerMapper {

    int insert(ExamAnswerEntity answer);

    int update(ExamAnswerEntity answer);

    ExamAnswerEntity selectById(@Param("id") UUID id);

    ExamAnswerEntity selectByAttemptIdAndQuestionId(@Param("attemptId") UUID attemptId,
            @Param("questionId") UUID questionId);

    List<ExamAnswerEntity> selectListByAttemptId(@Param("attemptId") UUID attemptId);

    /** 제출된 응시의 서술형 답안. 진행 중인 응시의 답안은 제외한다. */
    List<EssayAnswerEntity> selectEssayList(ExamAnswerQueryCriteria criteria);

    long selectEssayCount(ExamAnswerQueryCriteria criteria);

    /**
     * 제출된 응시의 모든 유형의 답안. 응시를 시작한 순서이고 응시 안에서는 문항의 정렬 순서이다.
     *
     * @param graded false이면 채점 대기, true이면 채점 완료, null이면 전체
     */
    List<ExamAnswerExportEntity> selectExportList(@Param("examId") UUID examId, @Param("graded") Boolean graded,
            @Param("page") PageQuery<Void> page);
}
