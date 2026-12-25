package com.example.lms.classes.repository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.example.lms.classes.repository.dto.ClassCopiedCountsEntity;
import com.example.lms.classes.repository.dto.ClassEntity;
import com.example.lms.classes.repository.dto.ClassExportEntity;
import com.example.lms.classes.repository.dto.ClassOverviewEntity;
import com.example.lms.classes.repository.dto.ClassQueryCriteria;
import com.example.lms.classes.repository.dto.ClassStaffEntity;
import com.example.lms.classes.repository.dto.ClassStaffRole;
import com.example.lms.classes.repository.dto.ClassStatus;

/**
 * 차수 매퍼. 차수와 차수 담당자(class_staff)를 다룬다. SQL은 resources/mapper/classes/ClassMapper.xml에 있다. 차시는
 * {@link LessonMapper}가, 수강은 {@link EnrollmentMapper}가 맡는다.
 */
@Mapper
public interface ClassMapper {

    int insert(ClassEntity courseClass);

    /** 정원 점유 인원은 저장하지 않는다. 조회한 뒤 상태가 변경되었거나 점유 인원이 정원보다 많아졌으면 0을 반환한다. */
    int update(@Param("courseClass") ClassEntity courseClass, @Param("expectedStatus") ClassStatus expectedStatus);

    /** 차수 행을 잠근 트랜잭션에서만 부른다. */
    int updateEnrolledCount(@Param("id") UUID id, @Param("enrolledCount") int enrolledCount);

    ClassEntity selectById(@Param("id") UUID id);

    /** 차수 행을 잠그고 조회한다. 정원 점유 인원과 대기 순번을 변경하는 요청이 한 차수에서 한 번에 하나씩 실행되게 한다. */
    ClassEntity selectByIdForUpdate(@Param("id") UUID id);

    ClassOverviewEntity selectOverviewById(@Param("id") UUID id, @Param("currentUserId") UUID currentUserId,
            @Param("now") Instant now);

    List<ClassOverviewEntity> selectList(ClassQueryCriteria criteria);

    long selectCount(ClassQueryCriteria criteria);

    List<ClassExportEntity> selectExportList(ClassQueryCriteria criteria);

    ClassCopiedCountsEntity selectCopiedCounts(@Param("id") UUID id);

    // ---------- 담당자 ----------

    int insertStaff(ClassStaffEntity staff);

    int deleteStaff(@Param("classId") UUID classId, @Param("userId") UUID userId,
            @Param("staffRole") ClassStaffRole staffRole);

    List<ClassStaffEntity> selectStaffsByClassIds(@Param("classIds") List<UUID> classIds);

    /** 이 사용자가 이 차수의 그 자리(운영자, 강사)에 지정되어 있는가. 차수가 없어도 false이다. */
    boolean existsStaff(@Param("classId") UUID classId, @Param("userId") UUID userId,
            @Param("staffRole") ClassStaffRole staffRole);
}
