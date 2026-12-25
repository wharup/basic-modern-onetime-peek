package com.example.lms.development.service.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 검수 승인 요청. 의견은 저장할 컬럼이 없어 길이만 검증하고 저장하지 않는다. */
@Data
@NoArgsConstructor
@Schema(description = "검수 승인 요청")
public class CourseDevProjectApproveRequest {

    @Size(max = 500)
    @Schema(description = "의견(0~500자). 저장하지 않는다", nullable = true)
    private String comment;
}
