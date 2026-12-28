package com.example.lms.development.rest;

import java.util.UUID;

import org.springdoc.core.annotations.ParameterObject;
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
import com.example.lms.common.paging.PageResponse;
import com.example.lms.course.service.dto.CoursePublishResponse;
import com.example.lms.development.service.CourseDevProjectService;
import com.example.lms.development.service.dto.CourseDevProjectApproveRequest;
import com.example.lms.development.service.dto.CourseDevProjectAssignRequest;
import com.example.lms.development.service.dto.CourseDevProjectCreateRequest;
import com.example.lms.development.service.dto.CourseDevProjectPublishRequest;
import com.example.lms.development.service.dto.CourseDevProjectRejectRequest;
import com.example.lms.development.service.dto.CourseDevProjectResponse;
import com.example.lms.development.service.dto.CourseDevProjectReviewResponse;
import com.example.lms.development.service.dto.CourseDevProjectSearchRequest;
import com.example.lms.development.service.dto.CourseDevProjectSubmitResponse;
import com.example.lms.development.service.dto.CourseDevProjectUpdateRequest;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

/**
 * 개발 프로젝트 API. 프로젝트의 관리와 검수, 승인된 프로젝트의 과정 등록을 다룬다. 공통 오류(400, 401, 403, 404)는
 * CommonErrorResponsesCustomizer가 문서에 넣는다.
 */
@Tag(name = "개발 프로젝트", description = """
        새 과정을 개발하거나 기존 과정을 개정하는 프로젝트를 관리한다.

        - 프로젝트의 상태는 `DRAFT`(생성) → `DEVELOPING`(개발 중) → `REVIEWING`(검수 중) → `APPROVED`(승인) 또는 `REJECTED`(반려)로 \
        전이한다. 반려된 프로젝트를 수정하면 `DEVELOPING`으로 돌아간다.
        - `REVIEWING`과 `APPROVED`에서는 프로젝트와 개발 커리큘럼을 변경할 수 없다. 승인된 내용을 변경하려면 등록한 과정을 개정하는 \
        새 프로젝트를 생성한다.
        - 과정 개발 관리자는 모든 프로젝트를, 과정 개발자는 자신이 과정 개발자로 지정된 프로젝트를 다룬다.
        """)
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class CourseDevProjectController {

    private static final String JSON = "application/json";

    private final CourseDevProjectService courseDevProjectService;

    @Operation(summary = "개발 프로젝트 목록",
            description = "접근 범위 안에서 검색 조건에 해당하는 프로젝트 목록을 조회한다. `counts`와 `totalDurationSec`은 포함하지 않는다.")
    @GetMapping("/course-dev-projects")
    public PageResponse<CourseDevProjectResponse> search(@ParameterObject CourseDevProjectSearchRequest request) {
        return courseDevProjectService.search(request);
    }

    @Operation(summary = "개발 프로젝트 생성",
            description = "프로젝트와 개발과정을 함께 생성한다. 상태는 `DRAFT`이다. `targetCourseId`가 있으면 그 과정의 개정이며 과정의 차시, 과제, 시험, 설문을 복사한 상태로 시작한다. 과정 개발자(`COURSE_DEVELOPER`)가 생성하면 본인이 과정 개발자로 지정된다.")
    @ApiResponse(responseCode = "400", description = "`COMMON_VALIDATION_FAILED`: 개정인데 과정 코드가 개정할 과정의 코드와 다름(필드는 `course.code`)\n\n`COMMON_DUPLICATE_CODE`: 신규 개발의 과정 코드를 다른 과정이나 개발과정이 이미 사용 중임\n\n`COMMON_INVALID_STATE`: 개정할 과정이 사용 중단됨(`DEPRECATED`). `details.courseId`는 과정 ID임",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(responseCode = "404", description = "`COMMON_NOT_FOUND`: `targetCourseId`에 해당하는 과정이 없음. `details.courseId`는 과정 ID임",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @PostMapping("/course-dev-projects")
    @ResponseStatus(HttpStatus.CREATED)
    public CourseDevProjectResponse create(@RequestBody CourseDevProjectCreateRequest request) {
        return courseDevProjectService.create(request);
    }

    @Operation(summary = "프로젝트 상세",
            description = "프로젝트를 개발 커리큘럼의 종류별 건수, 총 재생 시간, 등록한 과정의 ID와 함께 조회한다.")
    @GetMapping("/course-dev-projects/{courseDevProjectId}")
    public CourseDevProjectResponse get(@Parameter(description = "프로젝트 ID") @PathVariable UUID courseDevProjectId) {
        return courseDevProjectService.get(courseDevProjectId);
    }

    @Operation(summary = "프로젝트 기본 정보 수정",
            description = "프로젝트명과 개발과정의 메타 정보를 전체 교체한다. 과정 코드, 과정 종류, 개정 대상은 변경할 수 없다. 반려된 프로젝트를 수정하면 상태가 `DEVELOPING`으로 전이한다.")
    @ApiResponse(responseCode = "200", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "`COMMON_INVALID_STATE`: 검수 중(`REVIEWING`)이거나 승인된(`APPROVED`) 프로젝트임. `details.courseDevProjectId`는 프로젝트 ID임",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @PutMapping("/course-dev-projects/{courseDevProjectId}")
    public CourseDevProjectResponse update(
            @Parameter(description = "프로젝트 ID") @PathVariable UUID courseDevProjectId,
            @RequestBody CourseDevProjectUpdateRequest request) {
        return courseDevProjectService.update(courseDevProjectId, request);
    }

    @Operation(summary = "과정 개발자, 검수자 지정",
            description = "과정 개발자와 검수자를 함께 교체한다. null이면 그 담당자를 비운다. 이미 지정되어 있는 담당자는 역할을 다시 확인하지 않는다.")
    @ApiResponse(responseCode = "200", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "`COMMON_VALIDATION_FAILED`: 지정할 수 없는 사용자임(없거나 비활성이거나 필요한 역할이 없음)\n\n`COMMON_INVALID_STATE`: 승인된(`APPROVED`) 프로젝트임. `details.courseDevProjectId`는 프로젝트 ID임",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @PutMapping("/course-dev-projects/{courseDevProjectId}/assignees")
    public CourseDevProjectResponse assign(
            @Parameter(description = "프로젝트 ID") @PathVariable UUID courseDevProjectId,
            @RequestBody CourseDevProjectAssignRequest request) {
        return courseDevProjectService.assign(courseDevProjectId, request);
    }

    @Operation(summary = "프로젝트 삭제",
            description = "프로젝트를 개발과정, 개발 커리큘럼과 함께 삭제한다. 삭제한 프로젝트는 복구할 수 없다.")
    @ApiResponse(responseCode = "400", description = "`COMMON_INVALID_STATE`: 검수 중(`REVIEWING`)이거나 승인된(`APPROVED`) 프로젝트임. `details.courseDevProjectId`는 프로젝트 ID임",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @DeleteMapping("/course-dev-projects/{courseDevProjectId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@Parameter(description = "프로젝트 ID") @PathVariable UUID courseDevProjectId) {
        courseDevProjectService.delete(courseDevProjectId);
    }

    @Operation(summary = "검수 요청",
            description = "개발 커리큘럼이 완성되었는지 확인하고 상태를 `REVIEWING`으로 변경한다. 차시가 한 건 이상 있고 모든 시험과 설문에 문항이 한 건 이상 있어야 한다. 이전 반려 사유는 삭제된다.")
    @ApiResponse(responseCode = "200", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "`COMMON_VALIDATION_FAILED`: 개발 커리큘럼이 완성되지 않음. `errors`는 부족한 항목 전체이며 필드는 `lessons`, `exams[0].questions`처럼 개발 커리큘럼 조회 응답의 위치임\n\n`COMMON_INVALID_STATE`: 검수 중(`REVIEWING`)이거나 승인된(`APPROVED`) 프로젝트임. `details.courseDevProjectId`는 프로젝트 ID임",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @PostMapping("/course-dev-projects/{courseDevProjectId}/submit")
    public CourseDevProjectSubmitResponse submit(
            @Parameter(description = "프로젝트 ID") @PathVariable UUID courseDevProjectId) {
        return courseDevProjectService.submit(courseDevProjectId);
    }

    @Operation(summary = "검수 승인",
            description = "검수 중인 프로젝트를 승인한다. 승인된 프로젝트는 변경할 수 없다. 과정 개발자가 자신이 담당하는 프로젝트를 승인하면 403 오류를 반환하며 `details.courseDevProjectId`는 프로젝트 ID이다.")
    @ApiResponse(responseCode = "200", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "`COMMON_INVALID_STATE`: 검수 중(`REVIEWING`)인 프로젝트가 아님. `details.courseDevProjectId`는 프로젝트 ID임",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @PostMapping("/course-dev-projects/{courseDevProjectId}/approve")
    public CourseDevProjectReviewResponse approve(
            @Parameter(description = "프로젝트 ID") @PathVariable UUID courseDevProjectId,
            @RequestBody CourseDevProjectApproveRequest request) {
        return courseDevProjectService.approve(courseDevProjectId, request);
    }

    @Operation(summary = "검수 반려",
            description = "검수 중인 프로젝트를 사유와 함께 반려한다. 반려된 프로젝트는 다시 수정하고 검수를 요청할 수 있다.")
    @ApiResponse(responseCode = "200", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "`COMMON_INVALID_STATE`: 검수 중(`REVIEWING`)인 프로젝트가 아님. `details.courseDevProjectId`는 프로젝트 ID임",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @PostMapping("/course-dev-projects/{courseDevProjectId}/reject")
    public CourseDevProjectReviewResponse reject(
            @Parameter(description = "프로젝트 ID") @PathVariable UUID courseDevProjectId,
            @RequestBody CourseDevProjectRejectRequest request) {
        return courseDevProjectService.reject(courseDevProjectId, request);
    }

    @Operation(summary = "과정 등록",
            description = "승인된 프로젝트의 개발과정과 개발 커리큘럼을 과정과 표준 구성으로 등록한다. 신규 개발이면 버전은 1이고, 개정이면 같은 과정 코드의 다음 버전이다. 프로젝트 하나로 과정을 한 번만 등록할 수 있다.")
    @ApiResponse(responseCode = "400", description = "`COMMON_INVALID_STATE`: 승인된(`APPROVED`) 프로젝트가 아니거나 이미 과정을 등록함(`details.courseDevProjectId`), 개정할 과정이 사용 중단됨(`details.courseId`)",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @PostMapping("/course-dev-projects/{courseDevProjectId}/publish-course")
    @ResponseStatus(HttpStatus.CREATED)
    public CoursePublishResponse publishCourse(
            @Parameter(description = "프로젝트 ID") @PathVariable UUID courseDevProjectId,
            @RequestBody CourseDevProjectPublishRequest request) {
        return courseDevProjectService.publishCourse(courseDevProjectId, request);
    }
}
