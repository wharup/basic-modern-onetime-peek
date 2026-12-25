package com.example.lms.classes.service.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 수강 강제 취소 요청. */
@Data
@NoArgsConstructor
@Schema(description = "강제 취소 요청")
public class EnrollmentForceCancelRequest {

    @NotBlank
    @Size(max = 500)
    @Schema(description = "강제 취소 사유(1~500자). 공백만으로 이루어질 수 없다")
    private String reason;
}
