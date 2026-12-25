package com.example.lms.learning.service.dto;

import org.springframework.web.multipart.MultipartFile;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 과제 재제출 요청(multipart/form-data). 필드를 전체 교체하므로 파일이 누락된 경우 기존 첨부 파일이 제출물에서 제거된다. 검사하는
 * 것은 {@link SubmissionCreateRequest}와 같다.
 */
@Data
@NoArgsConstructor
@Schema(description = "과제 재제출 요청. 필드를 전체 교체한다")
public class SubmissionUpdateRequest {

    @Size(max = 10000)
    @Schema(description = "제출 내용(0~10,000자). `file`이 없으면 필수이다. 공백뿐인 내용은 누락된 것으로 처리한다", nullable = true)
    private String content;

    @Schema(description = "첨부 파일(최대 20MB). `content`가 없으면 필수이다. 확장자는 `pdf`, `docx`, `hwp`, `hwpx`, `zip`, `png`, `jpg`, `jpeg`, `txt`만 허용한다", nullable = true)
    private MultipartFile file;
}
