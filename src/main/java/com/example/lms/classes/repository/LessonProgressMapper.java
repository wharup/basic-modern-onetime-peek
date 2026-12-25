package com.example.lms.classes.repository;

import java.util.List;
import java.util.UUID;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.example.lms.classes.repository.dto.LessonProgressEntity;
import com.example.lms.classes.repository.dto.LessonProgressExportEntity;
import com.example.lms.common.paging.PageQuery;

/** 차시 진도 매퍼. SQL은 resources/mapper/classes/LessonProgressMapper.xml에 있다. */
@Mapper
public interface LessonProgressMapper {

    /** 같은 수강 건과 차시의 진도가 이미 있으면 저장하지 않고 0을 반환한다. */
    int insert(LessonProgressEntity progress);

    int update(LessonProgressEntity progress);

    /** 진도 행을 잠그고 조회한다. 같은 차시의 진도 저장이 한 번에 하나씩 실행되게 한다. */
    LessonProgressEntity selectForUpdate(@Param("enrollmentId") UUID enrollmentId, @Param("lessonId") UUID lessonId);

    List<LessonProgressEntity> selectListByEnrollmentId(@Param("enrollmentId") UUID enrollmentId);

    long selectCompletedCount(@Param("enrollmentId") UUID enrollmentId);

    List<LessonProgressExportEntity> selectExportList(@Param("classId") UUID classId,
            @Param("page") PageQuery<Void> page);

    boolean existsByLessonId(@Param("lessonId") UUID lessonId);
}
