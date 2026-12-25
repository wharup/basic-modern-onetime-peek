package com.example.lms.development.rest;

import java.util.UUID;

import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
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
import com.example.lms.common.file.FileResponseUtil;
import com.example.lms.common.file.ImportResult;
import com.example.lms.development.service.DevCurriculumService;
import com.example.lms.development.service.dto.DevAssignmentCreateRequest;
import com.example.lms.development.service.dto.DevAssignmentIdResponse;
import com.example.lms.development.service.dto.DevAssignmentResponse;
import com.example.lms.development.service.dto.DevAssignmentUpdateRequest;
import com.example.lms.development.service.dto.DevCurriculumExportRequest;
import com.example.lms.development.service.dto.DevCurriculumImportRequest;
import com.example.lms.development.service.dto.DevCurriculumResponse;
import com.example.lms.development.service.dto.DevExamCreateRequest;
import com.example.lms.development.service.dto.DevExamIdResponse;
import com.example.lms.development.service.dto.DevExamQuestionCreateRequest;
import com.example.lms.development.service.dto.DevExamQuestionIdResponse;
import com.example.lms.development.service.dto.DevExamQuestionResponse;
import com.example.lms.development.service.dto.DevExamQuestionUpdateRequest;
import com.example.lms.development.service.dto.DevExamResponse;
import com.example.lms.development.service.dto.DevExamUpdateRequest;
import com.example.lms.development.service.dto.DevLessonCreateRequest;
import com.example.lms.development.service.dto.DevLessonIdResponse;
import com.example.lms.development.service.dto.DevLessonResponse;
import com.example.lms.development.service.dto.DevLessonUpdateRequest;
import com.example.lms.development.service.dto.DevSurveyCreateRequest;
import com.example.lms.development.service.dto.DevSurveyIdResponse;
import com.example.lms.development.service.dto.DevSurveyResponse;
import com.example.lms.development.service.dto.DevSurveyUpdateRequest;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

/**
 * 개발 커리큘럼 API. 프로젝트의 차시, 과제, 시험과 문항, 설문과 문항을 다룬다. 공통 오류(400, 401, 403, 404)는
 * CommonErrorResponsesCustomizer가 문서에 넣는다.
 */
@Tag(name = "개발 커리큘럼", description = """
        개발 프로젝트의 차시, 과제, 시험, 설문을 설계한다.

        - 접근 범위는 프로젝트와 같다.
        - 프로젝트가 `REVIEWING`(검수 중)이거나 `APPROVED`(승인)이면 변경할 수 없다.
        - `DRAFT`(생성)이거나 `REJECTED`(반려)인 프로젝트의 항목을 등록, 수정, 삭제하면 프로젝트가 `DEVELOPING`(개발 중)으로 전이한다.
        """)
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class DevCurriculumController {

    private static final String JSON = "application/json";

    private final DevCurriculumService devCurriculumService;

    @Operation(summary = "개발 커리큘럼 전체 조회",
            description = "프로젝트의 차시, 과제, 시험, 설문을 문항과 함께 정렬 순서대로 조회한다. 시험 문항의 정답을 포함한다.")
    @GetMapping("/course-dev-projects/{courseDevProjectId}/curriculum")
    public DevCurriculumResponse get(@Parameter(description = "프로젝트 ID") @PathVariable UUID courseDevProjectId) {
        return devCurriculumService.get(courseDevProjectId);
    }

    @Operation(summary = "개발 차시 등록",
            description = "개발 차시를 등록한다. 프로젝트가 `DRAFT`이거나 `REJECTED`이면 `DEVELOPING`으로 전이한다.")
    @ApiResponse(responseCode = "400", description = "`COMMON_VALIDATION_FAILED`: 정렬 순서가 같은 프로젝트의 다른 차시와 중복됨\n\n`COMMON_INVALID_STATE`: 검수 중(`REVIEWING`)이거나 승인된(`APPROVED`) 프로젝트임. `details.courseDevProjectId`는 프로젝트 ID임",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @PostMapping("/course-dev-projects/{courseDevProjectId}/dev-lessons")
    @ResponseStatus(HttpStatus.CREATED)
    public DevLessonIdResponse createLesson(
            @Parameter(description = "프로젝트 ID") @PathVariable UUID courseDevProjectId,
            @RequestBody DevLessonCreateRequest request) {
        return devCurriculumService.createLesson(courseDevProjectId, request);
    }

    @Operation(summary = "개발 차시 수정",
            description = "개발 차시를 전체 교체한다. 프로젝트가 `DRAFT`이거나 `REJECTED`이면 `DEVELOPING`으로 전이한다.")
    @ApiResponse(responseCode = "200", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "`COMMON_VALIDATION_FAILED`: 정렬 순서가 같은 프로젝트의 다른 차시와 중복됨\n\n`COMMON_INVALID_STATE`: 검수 중(`REVIEWING`)이거나 승인된(`APPROVED`) 프로젝트임. `details.courseDevProjectId`는 프로젝트 ID임",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @PutMapping("/course-dev-projects/{courseDevProjectId}/dev-lessons/{devLessonId}")
    public DevLessonResponse updateLesson(
            @Parameter(description = "프로젝트 ID") @PathVariable UUID courseDevProjectId,
            @Parameter(description = "개발 차시 ID") @PathVariable UUID devLessonId,
            @RequestBody DevLessonUpdateRequest request) {
        return devCurriculumService.updateLesson(courseDevProjectId, devLessonId, request);
    }

    @Operation(summary = "개발 차시 삭제",
            description = "개발 차시를 삭제한다. 프로젝트가 `DRAFT`이거나 `REJECTED`이면 `DEVELOPING`으로 전이한다.")
    @ApiResponse(responseCode = "400", description = "`COMMON_INVALID_STATE`: 검수 중(`REVIEWING`)이거나 승인된(`APPROVED`) 프로젝트임. `details.courseDevProjectId`는 프로젝트 ID임",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @DeleteMapping("/course-dev-projects/{courseDevProjectId}/dev-lessons/{devLessonId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteLesson(
            @Parameter(description = "프로젝트 ID") @PathVariable UUID courseDevProjectId,
            @Parameter(description = "개발 차시 ID") @PathVariable UUID devLessonId) {
        devCurriculumService.deleteLesson(courseDevProjectId, devLessonId);
    }

    @Operation(summary = "개발 차시 일괄 가져오기",
            description = "csv 파일의 행마다 개발 차시를 등록한다. 열은 `title`, `sortOrder`, `durationSec`, `contentUrl`이다. `validate`는 행별 오류를 응답하고 저장하지 않는다. `commit`은 모든 행이 유효할 때만 저장한다.")
    @ApiResponse(responseCode = "200", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "`COMMON_VALIDATION_FAILED`: `mode`나 파일의 형식, 크기, 행 수가 올바르지 않음, `commit`인데 오류 행이 있음(필드는 `rows[행 번호].열 이름`)\n\n`COMMON_INVALID_STATE`: 검수 중(`REVIEWING`)이거나 승인된(`APPROVED`) 프로젝트임. `details.courseDevProjectId`는 프로젝트 ID임",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @PostMapping(value = "/course-dev-projects/{courseDevProjectId}/dev-lessons/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ImportResult importLessons(
            @Parameter(description = "프로젝트 ID") @PathVariable UUID courseDevProjectId,
            DevCurriculumImportRequest request) {
        return devCurriculumService.importLessons(courseDevProjectId, request);
    }

    @Operation(summary = "개발 과제 등록",
            description = "개발 과제를 등록한다. 프로젝트가 `DRAFT`이거나 `REJECTED`이면 `DEVELOPING`으로 전이한다.")
    @ApiResponse(responseCode = "400", description = "`COMMON_INVALID_STATE`: 검수 중(`REVIEWING`)이거나 승인된(`APPROVED`) 프로젝트임. `details.courseDevProjectId`는 프로젝트 ID임",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @PostMapping("/course-dev-projects/{courseDevProjectId}/dev-assignments")
    @ResponseStatus(HttpStatus.CREATED)
    public DevAssignmentIdResponse createAssignment(
            @Parameter(description = "프로젝트 ID") @PathVariable UUID courseDevProjectId,
            @RequestBody DevAssignmentCreateRequest request) {
        return devCurriculumService.createAssignment(courseDevProjectId, request);
    }

    @Operation(summary = "개발 과제 수정",
            description = "개발 과제를 전체 교체한다. 프로젝트가 `DRAFT`이거나 `REJECTED`이면 `DEVELOPING`으로 전이한다.")
    @ApiResponse(responseCode = "200", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "`COMMON_INVALID_STATE`: 검수 중(`REVIEWING`)이거나 승인된(`APPROVED`) 프로젝트임. `details.courseDevProjectId`는 프로젝트 ID임",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @PutMapping("/course-dev-projects/{courseDevProjectId}/dev-assignments/{devAssignmentId}")
    public DevAssignmentResponse updateAssignment(
            @Parameter(description = "프로젝트 ID") @PathVariable UUID courseDevProjectId,
            @Parameter(description = "개발 과제 ID") @PathVariable UUID devAssignmentId,
            @RequestBody DevAssignmentUpdateRequest request) {
        return devCurriculumService.updateAssignment(courseDevProjectId, devAssignmentId, request);
    }

    @Operation(summary = "개발 과제 삭제",
            description = "개발 과제를 삭제한다. 프로젝트가 `DRAFT`이거나 `REJECTED`이면 `DEVELOPING`으로 전이한다.")
    @ApiResponse(responseCode = "400", description = "`COMMON_INVALID_STATE`: 검수 중(`REVIEWING`)이거나 승인된(`APPROVED`) 프로젝트임. `details.courseDevProjectId`는 프로젝트 ID임",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @DeleteMapping("/course-dev-projects/{courseDevProjectId}/dev-assignments/{devAssignmentId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteAssignment(
            @Parameter(description = "프로젝트 ID") @PathVariable UUID courseDevProjectId,
            @Parameter(description = "개발 과제 ID") @PathVariable UUID devAssignmentId) {
        devCurriculumService.deleteAssignment(courseDevProjectId, devAssignmentId);
    }

    @Operation(summary = "개발 시험 등록",
            description = "개발 시험을 등록한다. 문항은 따로 등록한다. 프로젝트가 `DRAFT`이거나 `REJECTED`이면 `DEVELOPING`으로 전이한다.")
    @ApiResponse(responseCode = "400", description = "`COMMON_INVALID_STATE`: 검수 중(`REVIEWING`)이거나 승인된(`APPROVED`) 프로젝트임. `details.courseDevProjectId`는 프로젝트 ID임",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @PostMapping("/course-dev-projects/{courseDevProjectId}/dev-exams")
    @ResponseStatus(HttpStatus.CREATED)
    public DevExamIdResponse createExam(
            @Parameter(description = "프로젝트 ID") @PathVariable UUID courseDevProjectId,
            @RequestBody DevExamCreateRequest request) {
        return devCurriculumService.createExam(courseDevProjectId, request);
    }

    @Operation(summary = "개발 시험 수정",
            description = "개발 시험을 전체 교체한다. 문항은 변경하지 않는다. 프로젝트가 `DRAFT`이거나 `REJECTED`이면 `DEVELOPING`으로 전이한다.")
    @ApiResponse(responseCode = "200", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "`COMMON_INVALID_STATE`: 검수 중(`REVIEWING`)이거나 승인된(`APPROVED`) 프로젝트임. `details.courseDevProjectId`는 프로젝트 ID임",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @PutMapping("/course-dev-projects/{courseDevProjectId}/dev-exams/{devExamId}")
    public DevExamResponse updateExam(
            @Parameter(description = "프로젝트 ID") @PathVariable UUID courseDevProjectId,
            @Parameter(description = "개발 시험 ID") @PathVariable UUID devExamId,
            @RequestBody DevExamUpdateRequest request) {
        return devCurriculumService.updateExam(courseDevProjectId, devExamId, request);
    }

    @Operation(summary = "개발 시험 삭제",
            description = "개발 시험을 문항과 함께 삭제한다. 프로젝트가 `DRAFT`이거나 `REJECTED`이면 `DEVELOPING`으로 전이한다.")
    @ApiResponse(responseCode = "400", description = "`COMMON_INVALID_STATE`: 검수 중(`REVIEWING`)이거나 승인된(`APPROVED`) 프로젝트임. `details.courseDevProjectId`는 프로젝트 ID임",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @DeleteMapping("/course-dev-projects/{courseDevProjectId}/dev-exams/{devExamId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteExam(
            @Parameter(description = "프로젝트 ID") @PathVariable UUID courseDevProjectId,
            @Parameter(description = "개발 시험 ID") @PathVariable UUID devExamId) {
        devCurriculumService.deleteExam(courseDevProjectId, devExamId);
    }

    @Operation(summary = "개발 시험 문항 등록",
            description = "개발 시험 문항을 등록한다. 프로젝트가 `DRAFT`이거나 `REJECTED`이면 `DEVELOPING`으로 전이한다.")
    @ApiResponse(responseCode = "400", description = "`COMMON_VALIDATION_FAILED`: 선택지나 정답이 문항 유형에 맞지 않음, 정렬 순서가 같은 시험의 다른 문항과 중복됨\n\n`COMMON_INVALID_STATE`: 검수 중(`REVIEWING`)이거나 승인된(`APPROVED`) 프로젝트임. `details.courseDevProjectId`는 프로젝트 ID임",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @PostMapping("/course-dev-projects/{courseDevProjectId}/dev-exams/{devExamId}/dev-exam-questions")
    @ResponseStatus(HttpStatus.CREATED)
    public DevExamQuestionIdResponse createExamQuestion(
            @Parameter(description = "프로젝트 ID") @PathVariable UUID courseDevProjectId,
            @Parameter(description = "개발 시험 ID") @PathVariable UUID devExamId,
            @RequestBody DevExamQuestionCreateRequest request) {
        return devCurriculumService.createExamQuestion(courseDevProjectId, devExamId, request);
    }

    @Operation(summary = "개발 시험 문항 수정",
            description = "개발 시험 문항을 전체 교체한다. 프로젝트가 `DRAFT`이거나 `REJECTED`이면 `DEVELOPING`으로 전이한다.")
    @ApiResponse(responseCode = "200", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "`COMMON_VALIDATION_FAILED`: 선택지나 정답이 문항 유형에 맞지 않음, 정렬 순서가 같은 시험의 다른 문항과 중복됨\n\n`COMMON_INVALID_STATE`: 검수 중(`REVIEWING`)이거나 승인된(`APPROVED`) 프로젝트임. `details.courseDevProjectId`는 프로젝트 ID임",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @PutMapping("/course-dev-projects/{courseDevProjectId}/dev-exams/{devExamId}/dev-exam-questions/{devExamQuestionId}")
    public DevExamQuestionResponse updateExamQuestion(
            @Parameter(description = "프로젝트 ID") @PathVariable UUID courseDevProjectId,
            @Parameter(description = "개발 시험 ID") @PathVariable UUID devExamId,
            @Parameter(description = "개발 시험 문항 ID") @PathVariable UUID devExamQuestionId,
            @RequestBody DevExamQuestionUpdateRequest request) {
        return devCurriculumService.updateExamQuestion(courseDevProjectId, devExamId, devExamQuestionId, request);
    }

    @Operation(summary = "개발 시험 문항 삭제",
            description = "개발 시험 문항을 삭제한다. 프로젝트가 `DRAFT`이거나 `REJECTED`이면 `DEVELOPING`으로 전이한다.")
    @ApiResponse(responseCode = "400", description = "`COMMON_INVALID_STATE`: 검수 중(`REVIEWING`)이거나 승인된(`APPROVED`) 프로젝트임. `details.courseDevProjectId`는 프로젝트 ID임",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @DeleteMapping("/course-dev-projects/{courseDevProjectId}/dev-exams/{devExamId}/dev-exam-questions/{devExamQuestionId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteExamQuestion(
            @Parameter(description = "프로젝트 ID") @PathVariable UUID courseDevProjectId,
            @Parameter(description = "개발 시험 ID") @PathVariable UUID devExamId,
            @Parameter(description = "개발 시험 문항 ID") @PathVariable UUID devExamQuestionId) {
        devCurriculumService.deleteExamQuestion(courseDevProjectId, devExamId, devExamQuestionId);
    }

    @Operation(summary = "개발 시험 문항 일괄 가져오기",
            description = "csv 파일의 행마다 개발 시험 문항을 등록한다. 열은 `type`, `question`, `choices`(`|`로 구분), `answer`, `points`, `sortOrder`이다. `validate`는 행별 오류를 응답하고 저장하지 않는다. `commit`은 모든 행이 유효할 때만 저장한다.")
    @ApiResponse(responseCode = "200", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "`COMMON_VALIDATION_FAILED`: `mode`나 파일의 형식, 크기, 행 수가 올바르지 않음, `commit`인데 오류 행이 있음(필드는 `rows[행 번호].열 이름`)\n\n`COMMON_INVALID_STATE`: 검수 중(`REVIEWING`)이거나 승인된(`APPROVED`) 프로젝트임. `details.courseDevProjectId`는 프로젝트 ID임",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @PostMapping(value = "/course-dev-projects/{courseDevProjectId}/dev-exams/{devExamId}/dev-exam-questions/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ImportResult importExamQuestions(
            @Parameter(description = "프로젝트 ID") @PathVariable UUID courseDevProjectId,
            @Parameter(description = "개발 시험 ID") @PathVariable UUID devExamId,
            DevCurriculumImportRequest request) {
        return devCurriculumService.importExamQuestions(courseDevProjectId, devExamId, request);
    }

    @Operation(summary = "개발 설문 등록",
            description = "개발 설문을 등록한다. 문항을 함께 등록한다. 프로젝트가 `DRAFT`이거나 `REJECTED`이면 `DEVELOPING`으로 전이한다.")
    @ApiResponse(responseCode = "400", description = "`COMMON_VALIDATION_FAILED`: 선택지가 문항 유형에 맞지 않음, 정렬 순서가 같은 설문의 다른 문항과 중복됨\n\n`COMMON_INVALID_STATE`: 검수 중(`REVIEWING`)이거나 승인된(`APPROVED`) 프로젝트임. `details.courseDevProjectId`는 프로젝트 ID임",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @PostMapping("/course-dev-projects/{courseDevProjectId}/dev-surveys")
    @ResponseStatus(HttpStatus.CREATED)
    public DevSurveyIdResponse createSurvey(
            @Parameter(description = "프로젝트 ID") @PathVariable UUID courseDevProjectId,
            @RequestBody DevSurveyCreateRequest request) {
        return devCurriculumService.createSurvey(courseDevProjectId, request);
    }

    @Operation(summary = "개발 설문 수정",
            description = "개발 설문을 전체 교체한다. 문항도 전체를 교체하므로 문항의 ID가 변경된다. 프로젝트가 `DRAFT`이거나 `REJECTED`이면 `DEVELOPING`으로 전이한다.")
    @ApiResponse(responseCode = "200", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "`COMMON_VALIDATION_FAILED`: 선택지가 문항 유형에 맞지 않음, 정렬 순서가 같은 설문의 다른 문항과 중복됨\n\n`COMMON_INVALID_STATE`: 검수 중(`REVIEWING`)이거나 승인된(`APPROVED`) 프로젝트임. `details.courseDevProjectId`는 프로젝트 ID임",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @PutMapping("/course-dev-projects/{courseDevProjectId}/dev-surveys/{devSurveyId}")
    public DevSurveyResponse updateSurvey(
            @Parameter(description = "프로젝트 ID") @PathVariable UUID courseDevProjectId,
            @Parameter(description = "개발 설문 ID") @PathVariable UUID devSurveyId,
            @RequestBody DevSurveyUpdateRequest request) {
        return devCurriculumService.updateSurvey(courseDevProjectId, devSurveyId, request);
    }

    @Operation(summary = "개발 설문 삭제",
            description = "개발 설문을 문항과 함께 삭제한다. 프로젝트가 `DRAFT`이거나 `REJECTED`이면 `DEVELOPING`으로 전이한다.")
    @ApiResponse(responseCode = "400", description = "`COMMON_INVALID_STATE`: 검수 중(`REVIEWING`)이거나 승인된(`APPROVED`) 프로젝트임. `details.courseDevProjectId`는 프로젝트 ID임",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @DeleteMapping("/course-dev-projects/{courseDevProjectId}/dev-surveys/{devSurveyId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteSurvey(
            @Parameter(description = "프로젝트 ID") @PathVariable UUID courseDevProjectId,
            @Parameter(description = "개발 설문 ID") @PathVariable UUID devSurveyId) {
        devCurriculumService.deleteSurvey(courseDevProjectId, devSurveyId);
    }

    @Operation(summary = "개발 커리큘럼 추출",
            description = "모든 항목을 csv 파일(`dev-curriculum-{과정 코드}.csv`)로 추출한다. 항목마다 한 행이며 `itemType`은 `LESSON`, `ASSIGNMENT`, `EXAM`, `EXAM_QUESTION`, `SURVEY`, `SURVEY_QUESTION`이다. 열은 `itemType`, `parentTitle`, `sortOrder`, `title`, `type`, `required`, `durationSec`, `contentUrl`, `description`, `maxScore`, `timeLimitMin`, `passScore`, `maxAttempts`, `choices`(`|`로 구분), `answer`, `points`이다.")
    @ApiResponse(responseCode = "200", description = "첨부 파일. UTF-8(BOM 포함) 형식이고 첫 줄은 열 이름임",
            content = @Content(mediaType = "text/csv", schema = @Schema(type = "string", format = "binary")))
    @ApiResponse(responseCode = "400", description = "`csv`가 아닌 `format`은 지원하지 않음",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @GetMapping("/course-dev-projects/{courseDevProjectId}/export")
    public ResponseEntity<byte[]> export(
            @Parameter(description = "프로젝트 ID") @PathVariable UUID courseDevProjectId,
            @ParameterObject DevCurriculumExportRequest request) {
        return FileResponseUtil.attachment(devCurriculumService.export(courseDevProjectId, request));
    }
}
