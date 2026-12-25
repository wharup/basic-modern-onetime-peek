package com.example.lms.learning.rest;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.example.lms.common.error.ErrorResponse;
import com.example.lms.learning.service.AssignmentService;
import com.example.lms.learning.service.dto.AssignmentCreateRequest;
import com.example.lms.learning.service.dto.AssignmentCreateResponse;
import com.example.lms.learning.service.dto.AssignmentResponse;
import com.example.lms.learning.service.dto.AssignmentUpdateRequest;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

/**
 * 과제 API. 목록과 등록은 경로가 {@code /classes/{classId}/assignments}, 수정과 삭제는 {@code /assignments/{assignmentId}}이다.
 * 공통 오류(400, 401, 403, 404)는 CommonErrorResponsesCustomizer가 문서에 넣는다.
 */
@Tag(name = "과제", description = """
        차수의 과제를 조회하고 관리한다.

        - 과제는 차수를 개설할 때 과정에서 복제되며 그 뒤에는 과정과 독립이다. 복제된 과제의 마감 일시는 학습 종료일의 23시 59분 59초이다.
        - 등록, 수정, 삭제는 그 차수의 운영자가 한다. 제출물이 있는 과제는 만점을 변경하거나 마감 일시를 앞당기거나 삭제할 수 없다.
        """)
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class AssignmentController {

    private static final String JSON = "application/json";

    private final AssignmentService assignmentService;

    @Operation(summary = "과제 목록",
            description = "차수의 모든 과제를 마감 일시가 빠른 순서로 조회한다. 그 차수를 수강 중이거나 수료한 학습자와 담당자, 과정 총괄 관리자가 조회할 수 있다. 현재 사용자가 제출한 과제에는 제출물의 상태와 점수(`mySubmission`)가 포함된다.")
    @GetMapping("/classes/{classId}/assignments")
    public List<AssignmentResponse> search(@Parameter(description = "차수 ID") @PathVariable UUID classId) {
        return assignmentService.search(classId);
    }

    @Operation(summary = "과제 등록",
            description = "차수에 과제를 등록한다.")
    @ApiResponse(responseCode = "400", description = "`COMMON_VALIDATION_FAILED`(필드 `dueAt`, 사유 `COMMON_NOT_ALLOWED_VALUE`): 마감 일시가 현재 이후가 아님",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @PostMapping("/classes/{classId}/assignments")
    @ResponseStatus(HttpStatus.CREATED)
    public AssignmentCreateResponse create(@Parameter(description = "차수 ID") @PathVariable UUID classId,
            @RequestBody AssignmentCreateRequest request) {
        return assignmentService.create(classId, request);
    }

    @Operation(summary = "과제 수정",
            description = "과제를 전체 교체한다. 제출물이 있는 과제는 마감 일시를 연장만 할 수 있고 만점은 변경할 수 없다.")
    @ApiResponse(responseCode = "200", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "`COMMON_INVALID_STATE`: 제출물이 있는 과제의 만점을 변경하거나 마감 일시를 앞당김",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @PutMapping("/assignments/{assignmentId}")
    public AssignmentResponse update(@Parameter(description = "과제 ID") @PathVariable UUID assignmentId,
            @RequestBody AssignmentUpdateRequest request) {
        return assignmentService.update(assignmentId, request);
    }

    @Operation(summary = "과제 삭제",
            description = "제출물이 없는 과제를 삭제한다.")
    @ApiResponse(responseCode = "400", description = "`COMMON_INVALID_STATE`: 제출물이 있는 과제임",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @DeleteMapping("/assignments/{assignmentId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@Parameter(description = "과제 ID") @PathVariable UUID assignmentId) {
        assignmentService.delete(assignmentId);
    }
}
