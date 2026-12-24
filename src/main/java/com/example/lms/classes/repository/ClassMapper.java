package com.example.lms.classes.repository;

import java.util.UUID;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.example.lms.classes.repository.dto.ClassStaffRole;

/** 차수 매퍼. 지금은 차수 담당자(class_staff)의 지정 여부만 읽는다. SQL은 resources/mapper/classes/ClassMapper.xml에 있다. */
@Mapper
public interface ClassMapper {

    /** 이 사용자가 이 차수의 그 자리(운영자, 강사)에 지정되어 있는가. 차수가 없어도 false이다. */
    boolean existsStaff(@Param("classId") UUID classId, @Param("userId") UUID userId,
            @Param("staffRole") ClassStaffRole staffRole);
}
