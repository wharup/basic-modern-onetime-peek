package com.example.lms.classes.service.dto;

import java.util.UUID;

import com.example.lms.classes.repository.dto.EnrollmentStatus;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 수강 신청 승인, 반려, 강제 취소의 응답. */
@Data
@NoArgsConstructor
@Schema(description = "수강 상태 변경 결과")
public class EnrollmentStatusResponse {

    @Schema(description = "수강 건 ID")
    private UUID enrollmentId;

    @Schema(description = "변경된 수강 상태. 승인은 `ENROLLED`(수강 중), 반려와 강제 취소는 `CANCELED`(취소)이다")
    private EnrollmentStatus status;
}
