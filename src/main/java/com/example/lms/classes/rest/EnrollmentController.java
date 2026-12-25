package com.example.lms.classes.rest;

import java.util.UUID;

import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.example.lms.classes.service.EnrollmentService;
import com.example.lms.classes.service.dto.ClassEnrollmentExportRequest;
import com.example.lms.classes.service.dto.ClassEnrollmentSearchRequest;
import com.example.lms.classes.service.dto.EnrollmentApplyResponse;
import com.example.lms.classes.service.dto.EnrollmentForceCancelRequest;
import com.example.lms.classes.service.dto.EnrollmentRejectRequest;
import com.example.lms.classes.service.dto.EnrollmentResponse;
import com.example.lms.classes.service.dto.EnrollmentSearchRequest;
import com.example.lms.classes.service.dto.EnrollmentStatusResponse;
import com.example.lms.common.error.ErrorResponse;
import com.example.lms.common.file.FileResponseUtil;
import com.example.lms.common.paging.PageResponse;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

/**
 * 수강 API. 학습자의 신청과 내 수강, 운영자의 승인, 반려, 강제 취소. 공통 오류(400, 401, 403, 404)는
 * CommonErrorResponsesCustomizer가 문서에 넣는다.
 */
@Tag(name = "수강", description = """
        차수에 수강을 신청하고 신청을 처리한다.

        - 정원에 여유가 있으면 신청(`APPLIED`), 정원이 찼으면 대기(`WAITING`)로 저장된다.
        - 정원을 차지하던 신청이나 수강이 취소되면 대기 1순위가 신청 상태로 승급하고 남은 대기 순번이 1씩 당겨진다.
        - 학습자는 본인의 수강 건만, 운영자는 담당하는 차수의 수강 건만 다룬다. 과정 총괄 관리자는 모든 차수의 수강 건을 다룬다.
        """)
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class EnrollmentController {

    private static final String JSON = "application/json";

    private final EnrollmentService enrollmentService;

    @Operation(summary = "수강 신청",
            description = "현재 사용자가 차수에 수강을 신청한다. 취소, 만료, 수료한 뒤에는 다시 신청할 수 있다.")
    @ApiResponse(responseCode = "400", description = "`ENROLLMENT_APPLY_PERIOD_CLOSED`: 모집 중이 아니거나 신청 기간이 아님. `ENROLLMENT_ALREADY_APPLIED`: 이미 신청, 대기, 수강 중임",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @PostMapping("/classes/{classId}/enrollments")
    @ResponseStatus(HttpStatus.CREATED)
    public EnrollmentApplyResponse apply(@Parameter(description = "차수 ID") @PathVariable UUID classId) {
        return enrollmentService.apply(classId);
    }

    @Operation(summary = "내 수강 목록",
            description = "현재 사용자의 수강 건을 학습 현황과 함께 조회한다.")
    @GetMapping("/enrollments")
    public PageResponse<EnrollmentResponse> search(@ParameterObject EnrollmentSearchRequest request) {
        return enrollmentService.search(request);
    }

    @Operation(summary = "수강 상세",
            description = "현재 사용자의 수강 건 하나를 조회한다. 본인의 수강 건이 아니면 없는 수강 건과 같은 404 `COMMON_NOT_FOUND` 오류를 반환한다.")
    @GetMapping("/enrollments/{enrollmentId}")
    public EnrollmentResponse get(@Parameter(description = "수강 건 ID") @PathVariable UUID enrollmentId) {
        return enrollmentService.get(enrollmentId);
    }

    @Operation(summary = "차수 수강 목록",
            description = "차수의 수강 건을 수강생, 학습 현황과 함께 조회한다. 그 차수의 운영자와 강사, 과정 총괄 관리자가 조회할 수 있다.")
    @GetMapping("/classes/{classId}/enrollments")
    public PageResponse<EnrollmentResponse> searchByClass(@Parameter(description = "차수 ID") @PathVariable UUID classId,
            @ParameterObject ClassEnrollmentSearchRequest request) {
        return enrollmentService.searchByClass(classId, request);
    }

    @Operation(summary = "신청, 수강 현황 추출",
            description = "검색 조건에 해당하는 차수의 수강 건을 csv 파일로 추출한다.")
    @ApiResponse(responseCode = "200", description = "첨부 파일. UTF-8(BOM 포함) 형식이고 첫 줄은 열 이름임",
            content = @Content(mediaType = "text/csv", schema = @Schema(type = "string", format = "binary")))
    @ApiResponse(responseCode = "400", description = "`COMMON_VALIDATION_FAILED`(필드 `format`): 지원하지 않는 형식이거나 추출할 수강 건이 50,000건을 초과함",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @GetMapping("/classes/{classId}/enrollments/export")
    public ResponseEntity<byte[]> exportByClass(@Parameter(description = "차수 ID") @PathVariable UUID classId,
            @ParameterObject ClassEnrollmentExportRequest request) {
        return FileResponseUtil.attachment(enrollmentService.exportByClass(classId, request));
    }

    @Operation(summary = "신청, 대기 취소",
            description = "본인의 신청이나 대기를 취소한다. 정원을 차지하던 신청이었으면 대기 1순위가 승급한다.")
    @ApiResponse(responseCode = "400", description = "`COMMON_INVALID_STATE`: 신청이나 대기 상태가 아님",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @DeleteMapping("/enrollments/{enrollmentId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void cancel(@Parameter(description = "수강 건 ID") @PathVariable UUID enrollmentId) {
        enrollmentService.cancel(enrollmentId);
    }

    @Operation(summary = "승인",
            description = "신청을 승인해 수강 중으로 변경한다. 대기자는 신청 상태로 승급된 뒤에 승인할 수 있다.")
    @ApiResponse(responseCode = "200", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "`COMMON_INVALID_STATE`: 신청 상태가 아님",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @PostMapping("/enrollments/{enrollmentId}/approve")
    public EnrollmentStatusResponse approve(@Parameter(description = "수강 건 ID") @PathVariable UUID enrollmentId) {
        return enrollmentService.approve(enrollmentId);
    }

    @Operation(summary = "반려",
            description = "신청이나 대기를 사유와 함께 반려한다. 정원을 차지하던 신청이었으면 대기 1순위가 승급한다.")
    @ApiResponse(responseCode = "200", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "`COMMON_INVALID_STATE`: 신청이나 대기 상태가 아님",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @PostMapping("/enrollments/{enrollmentId}/reject")
    public EnrollmentStatusResponse reject(@Parameter(description = "수강 건 ID") @PathVariable UUID enrollmentId,
            @RequestBody EnrollmentRejectRequest request) {
        return enrollmentService.reject(enrollmentId, request);
    }

    @Operation(summary = "강제 취소",
            description = "신청, 대기, 수강 중인 건을 사유와 함께 취소한다. 학습 기록은 남는다. 정원을 차지하던 건이었으면 대기 1순위가 승급한다.")
    @ApiResponse(responseCode = "200", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "`COMMON_INVALID_STATE`: 신청, 대기, 수강 중이 아님",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @PostMapping("/enrollments/{enrollmentId}/force-cancel")
    public EnrollmentStatusResponse forceCancel(@Parameter(description = "수강 건 ID") @PathVariable UUID enrollmentId,
            @RequestBody EnrollmentForceCancelRequest request) {
        return enrollmentService.forceCancel(enrollmentId, request);
    }
}
