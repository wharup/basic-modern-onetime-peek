package com.example.lms.classes.service.dto;

import java.util.UUID;

import com.example.lms.classes.repository.dto.EnrollmentStatus;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 수강 신청의 응답. */
@Data
@NoArgsConstructor
@Schema(description = "수강 신청 결과")
public class EnrollmentApplyResponse {

    @Schema(description = "수강 건 ID")
    private UUID enrollmentId;

    @Schema(description = "수강 상태. 정원에 여유가 있으면 `APPLIED`(신청), 정원이 찼으면 `WAITING`(대기)이다")
    private EnrollmentStatus status;

    @Schema(description = "대기 순번(1 이상). 대기가 아니면 null이다", nullable = true)
    private Integer waitingNo;
}
