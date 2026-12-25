package com.example.lms.development.service.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 검수 반려 요청. */
@Data
@NoArgsConstructor
@Schema(description = "검수 반려 요청")
public class CourseDevProjectRejectRequest {

    @NotBlank
    @Size(max = 500)
    @Schema(description = "반려 사유(1~500자). 공백만으로 이루어질 수 없다", example = "3차시의 재생 시간을 확인해야 합니다.")
    private String reason;
}
