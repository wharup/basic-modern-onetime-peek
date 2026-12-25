package com.example.lms.classes.repository;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.example.lms.classes.repository.dto.EnrollmentEntity;
import com.example.lms.classes.repository.dto.EnrollmentOverviewEntity;
import com.example.lms.classes.repository.dto.EnrollmentQueryCriteria;
import com.example.lms.classes.repository.dto.EnrollmentStatus;

/** 수강 등록 매퍼. SQL은 resources/mapper/classes/EnrollmentMapper.xml에 있다. */
@Mapper
public interface EnrollmentMapper {

    int insert(EnrollmentEntity enrollment);

    /** 상태와 그에 딸린 값을 저장한다. 진도율은 저장하지 않는다. 조회한 뒤 상태가 변경되었으면 0을 반환한다. */
    int update(@Param("enrollment") EnrollmentEntity enrollment,
            @Param("expectedStatus") EnrollmentStatus expectedStatus);

    int updateProgressRate(@Param("id") UUID id, @Param("progressRate") BigDecimal progressRate,
            @Param("updatedAt") Instant updatedAt);

    /** 이 순번보다 뒤에 있는 대기자의 순번을 1씩 당긴다. */
    int updateWaitingNos(@Param("classId") UUID classId, @Param("waitingNo") int waitingNo,
            @Param("updatedAt") Instant updatedAt);

    /** 학습 종료일이 today보다 이전인 차수의 수강 중인 건을 만료로 변경하고 변경한 건수를 반환한다. */
    int updateExpired(@Param("today") LocalDate today, @Param("updatedAt") Instant updatedAt);

    EnrollmentEntity selectById(@Param("id") UUID id);

    EnrollmentEntity selectFirstWaiting(@Param("classId") UUID classId);

    /** 대기자가 없으면 0이다. */
    int selectMaxWaitingNo(@Param("classId") UUID classId);

    EnrollmentOverviewEntity selectOverviewById(@Param("id") UUID id);

    List<EnrollmentOverviewEntity> selectList(EnrollmentQueryCriteria criteria);

    long selectCount(EnrollmentQueryCriteria criteria);

    /** 이 사용자가 이 차수에 그 상태들 가운데 하나인 수강 건을 가지고 있는가. */
    boolean existsByStatuses(@Param("classId") UUID classId, @Param("userId") UUID userId,
            @Param("statuses") List<EnrollmentStatus> statuses);

    /** 이 차수에 처리하지 않은 신청이나 대기가 남아 있는가. */
    boolean existsPending(@Param("classId") UUID classId);
}
