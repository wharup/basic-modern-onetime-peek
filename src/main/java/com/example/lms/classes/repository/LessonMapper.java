package com.example.lms.classes.repository;

import java.util.List;
import java.util.UUID;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.example.lms.classes.repository.dto.LessonEntity;

/** 차시 매퍼. SQL은 resources/mapper/classes/LessonMapper.xml에 있다. */
@Mapper
public interface LessonMapper {

    int insert(LessonEntity lesson);

    int update(LessonEntity lesson);

    int delete(@Param("id") UUID id);

    LessonEntity selectById(@Param("id") UUID id);

    List<LessonEntity> selectListByClassId(@Param("classId") UUID classId);

    long selectCountByClassId(@Param("classId") UUID classId);

    boolean existsBySortOrder(@Param("classId") UUID classId, @Param("sortOrder") int sortOrder);
}
