package com.example.lms.learning.repository;

import java.util.List;
import java.util.UUID;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.example.lms.learning.repository.dto.ExamQuestionEntity;

/** 시험 문항 매퍼. SQL은 resources/mapper/learning/ExamQuestionMapper.xml에 있다. */
@Mapper
public interface ExamQuestionMapper {

    int insert(ExamQuestionEntity question);

    int update(ExamQuestionEntity question);

    int delete(@Param("id") UUID id);

    int deleteByExamId(@Param("examId") UUID examId);

    ExamQuestionEntity selectById(@Param("id") UUID id);

    /** 정렬 순서대로이다. */
    List<ExamQuestionEntity> selectListByExamId(@Param("examId") UUID examId);

    /** 이 시험에 같은 정렬 순서의 문항이 있는가. 수정할 때는 excludeId로 자신을 제외하고, 등록할 때는 null을 넘긴다. */
    boolean existsBySortOrder(@Param("examId") UUID examId, @Param("sortOrder") int sortOrder,
            @Param("excludeId") UUID excludeId);
}
