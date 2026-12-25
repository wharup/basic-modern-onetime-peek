package com.example.lms.classes.service.dto;

import java.util.List;
import java.util.UUID;

import com.example.lms.classes.repository.dto.ClassStatus;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 차수 오픈, 마감의 응답. */
@Data
@NoArgsConstructor
@Schema(description = "차수 상태 변경 결과")
public class ClassStatusResponse {

    @Schema(description = "차수 ID")
    private UUID classId;

    @Schema(description = "변경된 차수 상태. `OPEN`(모집 중), `CLOSED`(마감)")
    private ClassStatus status;

    @Schema(description = "경고 목록. `INSTRUCTOR_NOT_ASSIGNED`(강사가 없음), `PENDING_ENROLLMENTS_EXIST`(처리하지 않은 신청이나 대기가 있음). 없으면 빈 목록이다")
    private List<ClassWarning> warnings;
}
