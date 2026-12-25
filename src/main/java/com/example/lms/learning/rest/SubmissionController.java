package com.example.lms.learning.rest;

import java.util.UUID;

import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.example.lms.common.error.ErrorResponse;
import com.example.lms.common.file.FileResponseUtil;
import com.example.lms.common.paging.PageResponse;
import com.example.lms.learning.service.SubmissionService;
import com.example.lms.learning.service.dto.SubmissionCreateRequest;
import com.example.lms.learning.service.dto.SubmissionCreateResponse;
import com.example.lms.learning.service.dto.SubmissionExportRequest;
import com.example.lms.learning.service.dto.SubmissionGradeRequest;
import com.example.lms.learning.service.dto.SubmissionGradeResponse;
import com.example.lms.learning.service.dto.SubmissionHistoryResponse;
import com.example.lms.learning.service.dto.SubmissionHistorySearchRequest;
import com.example.lms.learning.service.dto.SubmissionResponse;
import com.example.lms.learning.service.dto.SubmissionSearchRequest;
import com.example.lms.learning.service.dto.SubmissionUpdateRequest;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

/**
 * 과제 제출 API. 경로가 {@code /assignments/{assignmentId}/submissions}로 시작한다. 공통 오류(400, 401, 403, 404)는
 * CommonErrorResponsesCustomizer가 문서에 넣는다.
 */
@Tag(name = "과제 제출", description = """
        과제를 제출하고 채점한다.

        - 제출물은 과제와 수강 건마다 한 건이다. 제출한 뒤의 변경은 재제출로 하며 마감 일시까지만 할 수 있다.
        - 채점 전의 재제출은 제출물을 덮어쓴다. 채점되었거나 반려된 뒤의 재제출은 이전 제출물을 이력에 남기고 회차를 1 증가시킨다.
        - 학습자는 본인의 제출물만, 운영자와 강사는 담당하는 차수의 제출물을 조회한다. 과정 총괄 관리자는 모든 제출물을 조회한다. 채점은 그 차수의 강사만 한다.
        """)
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class SubmissionController {

    private static final String JSON = "application/json";

    private final SubmissionService submissionService;

    @Operation(summary = "과제 제출 목록",
            description = "과제의 제출물을 제출자의 이름과 함께 조회한다. 그 차수의 운영자와 강사, 과정 총괄 관리자가 조회할 수 있다. 제출 내용과 파일, 피드백은 제출물 조회에만 포함된다.")
    @GetMapping("/assignments/{assignmentId}/submissions")
    public PageResponse<SubmissionResponse> search(@Parameter(description = "과제 ID") @PathVariable UUID assignmentId,
            @ParameterObject SubmissionSearchRequest request) {
        return submissionService.search(assignmentId, request);
    }

    @Operation(summary = "제출물, 성적 추출",
            description = "검색 조건에 해당하는 과제의 제출물과 점수를 csv 파일로 추출한다.")
    @ApiResponse(responseCode = "200", description = "첨부 파일. UTF-8(BOM 포함) 형식이고 첫 줄은 열 이름임",
            content = @Content(mediaType = "text/csv", schema = @Schema(type = "string", format = "binary")))
    @ApiResponse(responseCode = "400", description = "`COMMON_VALIDATION_FAILED`(필드 `format`): 지원하지 않는 형식이거나 추출할 제출물이 50,000건을 초과함",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @GetMapping("/assignments/{assignmentId}/submissions/export")
    public ResponseEntity<byte[]> export(@Parameter(description = "과제 ID") @PathVariable UUID assignmentId,
            @ParameterObject SubmissionExportRequest request) {
        return FileResponseUtil.attachment(submissionService.export(assignmentId, request));
    }

    @Operation(summary = "제출물 조회",
            description = "제출물 하나를 채점 결과와 함께 조회한다.")
    @GetMapping("/assignments/{assignmentId}/submissions/{submissionId}")
    public SubmissionResponse get(@Parameter(description = "과제 ID") @PathVariable UUID assignmentId,
            @Parameter(description = "제출물 ID") @PathVariable UUID submissionId) {
        return submissionService.get(assignmentId, submissionId);
    }

    @Operation(summary = "과제 제출",
            description = "현재 사용자가 수강 중인 차수의 과제를 내용이나 파일로 제출한다.")
    @ApiResponse(responseCode = "400", description = "`COMMON_VALIDATION_FAILED`: 내용과 파일이 모두 누락됨, 파일의 확장자나 크기가 올바르지 않음. `ENROLLMENT_NOT_ENROLLED`: 수강 중이 아님. `ASSIGNMENT_DUE_DATE_PASSED`: 마감 일시가 지남. `ASSIGNMENT_ALREADY_SUBMITTED`: 이미 제출한 과제임",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @PostMapping(value = "/assignments/{assignmentId}/submissions", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public SubmissionCreateResponse submit(@Parameter(description = "과제 ID") @PathVariable UUID assignmentId,
            SubmissionCreateRequest request) {
        return submissionService.submit(assignmentId, request);
    }

    @Operation(summary = "재제출",
            description = "본인의 제출물을 전체 교체한다. 파일이 누락된 경우 기존 첨부 파일이 제출물에서 제거된다. 채점되었거나 반려된 제출물은 다시 제출 상태가 된다.")
    @ApiResponse(responseCode = "200", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "`COMMON_VALIDATION_FAILED`: 내용과 파일이 모두 누락됨, 파일의 확장자나 크기가 올바르지 않음. `ENROLLMENT_NOT_ENROLLED`: 수강 중이 아님. `ASSIGNMENT_DUE_DATE_PASSED`: 마감 일시가 지남. `COMMON_INVALID_STATE`: 조회한 뒤 다른 요청이 제출물의 상태를 변경함",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @PutMapping(value = "/assignments/{assignmentId}/submissions/{submissionId}",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public SubmissionResponse resubmit(@Parameter(description = "과제 ID") @PathVariable UUID assignmentId,
            @Parameter(description = "제출물 ID") @PathVariable UUID submissionId, SubmissionUpdateRequest request) {
        return submissionService.resubmit(assignmentId, submissionId, request);
    }

    @Operation(summary = "제출 이력",
            description = "재제출하기 전의 제출물과 채점 결과를 최근 회차부터 조회한다.")
    @GetMapping("/assignments/{assignmentId}/submissions/{submissionId}/submission-histories")
    public PageResponse<SubmissionHistoryResponse> searchHistories(
            @Parameter(description = "과제 ID") @PathVariable UUID assignmentId,
            @Parameter(description = "제출물 ID") @PathVariable UUID submissionId,
            @ParameterObject SubmissionHistorySearchRequest request) {
        return submissionService.searchHistories(assignmentId, submissionId, request);
    }

    @Operation(summary = "과제 채점, 반려",
            description = "제출물에 점수와 피드백을 저장하고 채점 완료나 반려 상태로 변경한다. 같은 요청을 반복하면 값을 덮어쓴다. 반려된 제출물은 수료 조건에서 제출한 것으로 계산하지 않는다.")
    @ApiResponse(responseCode = "200", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "`COMMON_VALIDATION_FAILED`: 점수가 과제의 만점을 초과함(필드 `score`, 사유 `COMMON_MAX`), 상태가 채점 완료나 반려가 아님(필드 `status`, 사유 `COMMON_NOT_ALLOWED_VALUE`). `COMMON_INVALID_STATE`: 조회한 뒤 다른 요청이 제출물을 재제출함",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @PostMapping("/assignments/{assignmentId}/submissions/{submissionId}/grade")
    public SubmissionGradeResponse grade(@Parameter(description = "과제 ID") @PathVariable UUID assignmentId,
            @Parameter(description = "제출물 ID") @PathVariable UUID submissionId,
            @RequestBody SubmissionGradeRequest request) {
        return submissionService.grade(assignmentId, submissionId, request);
    }
}
