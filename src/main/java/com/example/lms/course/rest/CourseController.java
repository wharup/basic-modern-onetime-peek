package com.example.lms.course.rest;

import java.util.UUID;

import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.example.lms.common.error.ErrorResponse;
import com.example.lms.common.file.FileResponseUtil;
import com.example.lms.common.paging.PageResponse;
import com.example.lms.course.service.CourseService;
import com.example.lms.course.service.dto.CourseExportRequest;
import com.example.lms.course.service.dto.CourseResponse;
import com.example.lms.course.service.dto.CourseSearchRequest;
import com.example.lms.course.service.dto.CourseUpdateRequest;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

/**
 * 과정 API. 경로가 {@code /courses}로 시작하는 API이다. 과정 등록은 경로가 {@code /course-dev-projects} 아래라 development 모듈의
 * Controller에 있다. 공통 오류(400, 401, 403, 404)는 CommonErrorResponsesCustomizer가 문서에 넣는다.
 */
@Tag(name = "과정", description = """
        등록된 과정을 표준 구성(차시, 과제, 시험, 설문)과 함께 조회하고 메타 정보를 수정하거나 사용 중단한다.

        - 과정의 상태는 `ACTIVE`(사용 중) → `DEPRECATED`(사용 중단)로 전이하며, `DEPRECATED`는 종료 상태이다. \
        사용 중단된 과정은 수정하거나 개정할 수 없고, 새 차수를 개설할 수 없다.
        - 표준 구성은 등록한 뒤 변경할 수 없다. 변경하려면 개발 프로젝트로 개정하여 새 버전을 등록한다.
        - 접근 범위의 구분이 없으며 권한이 있으면 모든 과정에 접근할 수 있다.
        """)
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class CourseController {

    private static final String JSON = "application/json";

    private final CourseService courseService;

    @Operation(summary = "과정 목록",
            description = "검색 조건에 해당하는 과정 목록을 조회한다. 표준 구성은 포함하지 않는다.")
    @GetMapping("/courses")
    public PageResponse<CourseResponse> search(@ParameterObject CourseSearchRequest request) {
        return courseService.search(request);
    }

    @Operation(summary = "과정 목록 추출",
            description = "검색 조건에 해당하는 과정 전체를 csv 파일(`courses.csv`)로 추출한다. 페이지를 나누지 않고 등록 일시의 최신순으로 추출한다. 열은 `id`, `code`, `versionNo`, `title`, `status`, `defaultMinProgressRate`, `sourceProjectId`, `publishedAt`, `classCount`이다.")
    @ApiResponse(responseCode = "200", description = "첨부 파일. UTF-8(BOM 포함) 형식이고 첫 줄은 열 이름임",
            content = @Content(mediaType = "text/csv", schema = @Schema(type = "string", format = "binary")))
    @ApiResponse(responseCode = "400", description = "`csv`가 아닌 `format`은 지원하지 않음. 결과가 50,000건을 초과하면 추출할 수 없으므로 조건을 더 지정해야 함",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @GetMapping("/courses/export")
    public ResponseEntity<byte[]> export(@ParameterObject CourseExportRequest request) {
        return FileResponseUtil.attachment(courseService.export(request));
    }

    @Operation(summary = "과정 상세",
            description = "과정 한 건을 표준 구성(차시, 과제, 시험, 설문)과 함께 조회한다. 시험 문항에는 정답이 포함된다.")
    @GetMapping("/courses/{courseId}")
    public CourseResponse get(@Parameter(description = "과정 ID") @PathVariable UUID courseId) {
        return courseService.get(courseId);
    }

    @Operation(summary = "과정 메타 정보 수정",
            description = "과정명, 교육 목표, 설명, 기본 최소 진도율을 전체 교체한다. 요청에 포함하지 않은 선택 필드는 null로 저장된다. 과정 코드, 버전, 과정 종류, 표준 구성은 변경되지 않으며 이미 개설한 차수에도 영향이 없다.")
    @ApiResponse(responseCode = "200", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "`COMMON_INVALID_STATE`: 사용 중단된 과정은 수정할 수 없음. `details`는 `courseId`임",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @PutMapping("/courses/{courseId}")
    public CourseResponse update(@Parameter(description = "과정 ID") @PathVariable UUID courseId,
            @RequestBody CourseUpdateRequest request) {
        return courseService.update(courseId, request);
    }

    @Operation(summary = "과정 사용 중단",
            description = "과정을 사용 중단한다. 사용 중단된 과정으로는 새 차수를 개설할 수 없으며 이미 개설한 차수는 영향을 받지 않는다. 사용 중단은 되돌릴 수 없다.")
    @ApiResponse(responseCode = "200", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "`COMMON_INVALID_STATE`: 이미 사용 중단된 과정임. `details`는 `courseId`임",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @PostMapping("/courses/{courseId}/deprecate")
    public CourseResponse deprecate(@Parameter(description = "과정 ID") @PathVariable UUID courseId) {
        return courseService.deprecate(courseId);
    }
}
