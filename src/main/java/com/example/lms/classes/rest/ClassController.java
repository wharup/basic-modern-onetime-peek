package com.example.lms.classes.rest;

import java.util.UUID;

import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.example.lms.classes.service.ClassService;
import com.example.lms.classes.service.dto.ClassAssignRequest;
import com.example.lms.classes.service.dto.ClassAssigneesResponse;
import com.example.lms.classes.service.dto.ClassCreateRequest;
import com.example.lms.classes.service.dto.ClassExportRequest;
import com.example.lms.classes.service.dto.ClassResponse;
import com.example.lms.classes.service.dto.ClassSearchRequest;
import com.example.lms.classes.service.dto.ClassStatusResponse;
import com.example.lms.classes.service.dto.ClassUpdateRequest;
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
 * 차수 API. 차수의 조회, 개설, 수정, 오픈, 마감과 담당자 지정. 차시와 수강은 {@link LessonController}와
 * {@link EnrollmentController}에 있다. 공통 오류(400, 401, 403, 404)는 CommonErrorResponsesCustomizer가 문서에 넣는다.
 */
@Tag(name = "차수", description = """
        과정으로 차수를 개설하고 운영한다.

        - 과정 총괄 관리자는 모든 차수를, 운영자와 강사는 지정된 차수를 다룬다. 변경은 운영자만 할 수 있다.
        - 준비 상태(`DRAFT`)의 차수는 과정 총괄 관리자와 담당자에게만 조회된다.
        - 차수의 상태는 준비(`DRAFT`), 모집 중(`OPEN`), 마감(`CLOSED`)의 순서로만 변경된다.
        """)
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class ClassController {

    private static final String JSON = "application/json";

    private final ClassService classService;

    @Operation(summary = "차수 목록",
            description = "검색 조건에 해당하는 차수 목록을 조회한다. 과정 총괄 관리자는 모든 차수를, 그 밖의 사용자는 준비 상태가 아닌 차수와 담당하는 차수를 조회한다.")
    @GetMapping("/classes")
    public PageResponse<ClassResponse> search(@ParameterObject ClassSearchRequest request) {
        return classService.search(request);
    }

    @Operation(summary = "차수 목록 추출",
            description = "검색 조건에 해당하는 차수를 csv 파일로 추출한다. 과정 총괄 관리자가 아니면 담당하는 차수만 추출한다.")
    @ApiResponse(responseCode = "200", description = "첨부 파일. UTF-8(BOM 포함) 형식이고 첫 줄은 열 이름임",
            content = @Content(mediaType = "text/csv", schema = @Schema(type = "string", format = "binary")))
    @ApiResponse(responseCode = "400", description = "`COMMON_VALIDATION_FAILED`(필드 `format`): 지원하지 않는 형식이거나 추출할 차수가 50,000건을 초과함",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @GetMapping("/classes/export")
    public ResponseEntity<byte[]> export(@ParameterObject ClassExportRequest request) {
        return FileResponseUtil.attachment(classService.export(request));
    }

    @Operation(summary = "차수 상세",
            description = "차수 하나를 조회한다. 준비 상태의 차수를 담당하지 않으면 없는 차수와 같은 404 `COMMON_NOT_FOUND` 오류를 반환한다.")
    @GetMapping("/classes/{classId}")
    public ClassResponse get(@Parameter(description = "차수 ID") @PathVariable UUID classId) {
        return classService.get(classId);
    }

    @Operation(summary = "차수 개설",
            description = "과정의 현재 버전으로 준비 상태의 차수를 개설하고 과정의 차시, 과제, 시험, 설문을 복제한다. 과정 총괄 관리자만 개설할 수 있다. 과정이 없으면 404 `COMMON_NOT_FOUND` 오류를 반환한다.")
    @ApiResponse(responseCode = "400", description = "`COMMON_VALIDATION_FAILED`: 기간이나 정원이 올바르지 않음, 담당자가 해당 역할을 가진 활성 사용자가 아니거나 중복됨. `COMMON_INVALID_STATE`: 사용 중단된 과정임",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @PostMapping("/classes")
    @ResponseStatus(HttpStatus.CREATED)
    public ClassResponse create(@RequestBody ClassCreateRequest request) {
        return classService.create(request);
    }

    @Operation(summary = "차수 수정",
            description = "차수의 내용을 전체 교체한다. 모집 중인 차수는 과정명, 설명, 신청 종료 일시(연장만), 정원, 학습 종료일(연장만)만 변경할 수 있다.")
    @ApiResponse(responseCode = "200", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "`COMMON_VALIDATION_FAILED`: 정원이 점유 인원보다 적음, 모집 중인 차수의 기간을 단축하거나 변경할 수 없는 필드를 변경함. `COMMON_INVALID_STATE`: 마감된 차수임",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @PutMapping("/classes/{classId}")
    public ClassResponse update(@Parameter(description = "차수 ID") @PathVariable UUID classId,
            @RequestBody ClassUpdateRequest request) {
        return classService.update(classId, request);
    }

    @Operation(summary = "차수 오픈",
            description = "준비 상태의 차수를 모집 중으로 변경한다. 강사가 없으면 경고(`INSTRUCTOR_NOT_ASSIGNED`)를 함께 응답한다.")
    @ApiResponse(responseCode = "200", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "`COMMON_INVALID_STATE`: 준비 상태가 아님, 차시가 없음, 신청 기간이 끝남",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @PostMapping("/classes/{classId}/open")
    public ClassStatusResponse open(@Parameter(description = "차수 ID") @PathVariable UUID classId) {
        return classService.open(classId);
    }

    @Operation(summary = "차수 마감",
            description = "모집 중인 차수를 마감한다. 신규 신청만 막으며 수강 중인 학습은 학습 종료일까지 유지된다. 처리하지 않은 신청이나 대기가 있으면 경고(`PENDING_ENROLLMENTS_EXIST`)를 함께 응답한다.")
    @ApiResponse(responseCode = "200", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "`COMMON_INVALID_STATE`: 모집 중이 아님",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @PostMapping("/classes/{classId}/close")
    public ClassStatusResponse close(@Parameter(description = "차수 ID") @PathVariable UUID classId) {
        return classService.close(classId);
    }

    @Operation(summary = "담당자 지정",
            description = "차수의 운영자와 강사를 요청의 두 목록으로 전체 교체한다. 과정 총괄 관리자만 지정할 수 있다. 이미 지정된 담당자는 지정 일시가 유지된다.")
    @ApiResponse(responseCode = "200", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "`COMMON_VALIDATION_FAILED`(필드 `operatorIds`, `instructorIds`): 해당 역할을 가진 활성 사용자가 아니거나 중복됨",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @PutMapping("/classes/{classId}/assignees")
    public ClassAssigneesResponse assign(@Parameter(description = "차수 ID") @PathVariable UUID classId,
            @RequestBody ClassAssignRequest request) {
        return classService.assign(classId, request);
    }
}
