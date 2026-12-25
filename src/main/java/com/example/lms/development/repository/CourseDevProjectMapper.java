package com.example.lms.development.repository;

import java.util.List;
import java.util.UUID;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.example.lms.development.repository.dto.CourseDevProjectEntity;
import com.example.lms.development.repository.dto.CourseDevProjectQueryCriteria;
import com.example.lms.development.repository.dto.DevCourseEntity;
import com.example.lms.development.repository.dto.DevProjectStatus;

/** 과정 개발 프로젝트의 매퍼. 프로젝트와 함께 생성하고 수정하는 개발과정(dev_course)의 저장도 맡는다. */
@Mapper
public interface CourseDevProjectMapper {

    int insert(CourseDevProjectEntity project);

    /** 조회했을 때의 상태(expectedStatus)와 지금의 상태가 다르면 한 행도 변경하지 않고 0을 반환한다. */
    int update(@Param("project") CourseDevProjectEntity project,
            @Param("expectedStatus") DevProjectStatus expectedStatus);

    /** 조회했을 때의 상태(expectedStatus)와 지금의 상태가 다르면 삭제하지 않고 0을 반환한다. */
    int delete(@Param("id") UUID id, @Param("expectedStatus") DevProjectStatus expectedStatus);

    CourseDevProjectEntity selectById(@Param("id") UUID id);

    List<CourseDevProjectEntity> selectList(CourseDevProjectQueryCriteria criteria);

    long selectCount(CourseDevProjectQueryCriteria criteria);

    // ---------- 개발과정 ----------
    int insertDevCourse(DevCourseEntity devCourse);

    int updateDevCourse(DevCourseEntity devCourse);

    int deleteDevCourseByProjectId(@Param("projectId") UUID projectId);

    boolean existsDevCourseByCode(@Param("code") String code);
}
