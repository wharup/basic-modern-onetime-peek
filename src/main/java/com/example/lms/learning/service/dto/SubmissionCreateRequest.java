package com.example.lms.learning.service.dto;

import java.util.UUID;

import org.springframework.web.multipart.MultipartFile;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 과제 제출 요청(multipart/form-data). 내용과 파일 가운데 하나 이상이 있어야 한다. 이것과 파일의 확장자, 크기는 Service의 본문이
 * 검사한다.
 */
@Data
@NoArgsConstructor
@Schema(description = "과제 제출 요청")
public class SubmissionCreateRequest {

    @NotNull
    @Schema(description = "수강 건 ID. 현재 사용자의 수강 건이고 수강 중이어야 한다")
    private UUID enrollmentId;

    @Size(max = 10000)
    @Schema(description = "제출 내용(0~10,000자). `file`이 없으면 필수이다. 공백뿐인 내용은 누락된 것으로 처리한다", nullable = true)
    private String content;

    @Schema(description = "첨부 파일(최대 20MB). `content`가 없으면 필수이다. 확장자는 `pdf`, `docx`, `hwp`, `hwpx`, `zip`, `png`, `jpg`, `jpeg`, `txt`만 허용한다", nullable = true)
    private MultipartFile file;
}
