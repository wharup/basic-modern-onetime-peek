package com.example.lms.classes.rest;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.example.lms.classes.service.LessonService;
import com.example.lms.classes.service.dto.LessonCreateRequest;
import com.example.lms.classes.service.dto.LessonCreateResponse;
import com.example.lms.classes.service.dto.LessonImportRequest;
import com.example.lms.classes.service.dto.LessonResponse;
import com.example.lms.classes.service.dto.LessonUpdateRequest;
import com.example.lms.common.error.ErrorResponse;
import com.example.lms.common.file.ImportResult;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

/**
 * 차시 API. 경로가 {@code /classes/{classId}/lessons}로 시작한다. 공통 오류(400, 401, 403, 404)는
 * CommonErrorResponsesCustomizer가 문서에 넣는다.
 */
@Tag(name = "차시", description = """
        차수의 차시를 조회하고 관리한다.

        - 차시는 차수를 개설할 때 과정에서 복제되며 그 뒤에는 과정과 독립이다.
        - 마감된 차수의 차시는 변경할 수 없다. 진도 기록이 있는 차시는 재생 시간을 변경하거나 삭제할 수 없다.
        """)
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class LessonController {

    private static final String JSON = "application/json";

    private final LessonService lessonService;

    @Operation(summary = "차시 목록",
            description = "차수의 모든 차시를 정렬 순서대로 조회한다. 콘텐츠 경로(`contentUrl`)는 그 차수의 수강생(수강 중, 수료)과 담당자, 과정 총괄 관리자에게만 응답한다.")
    @GetMapping("/classes/{classId}/lessons")
    public List<LessonResponse> search(@Parameter(description = "차수 ID") @PathVariable UUID classId) {
        return lessonService.search(classId);
    }

    @Operation(summary = "차시 등록",
            description = "차수에 차시를 등록한다.")
    @ApiResponse(responseCode = "400", description = "`COMMON_VALIDATION_FAILED`(필드 `sortOrder`, 사유 `COMMON_DUPLICATE_VALUE`): 차수에 이미 있는 정렬 순서임. `COMMON_INVALID_STATE`: 마감된 차수임",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @PostMapping("/classes/{classId}/lessons")
    @ResponseStatus(HttpStatus.CREATED)
    public LessonCreateResponse create(@Parameter(description = "차수 ID") @PathVariable UUID classId,
            @RequestBody LessonCreateRequest request) {
        return lessonService.create(classId, request);
    }

    @Operation(summary = "차시 수정",
            description = "차시를 전체 교체한다.")
    @ApiResponse(responseCode = "200", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "`COMMON_VALIDATION_FAILED`(필드 `sortOrder`, 사유 `COMMON_DUPLICATE_VALUE`): 차수에 이미 있는 정렬 순서임. `COMMON_INVALID_STATE`: 마감된 차수임, 진도 기록이 있는 차시의 재생 시간을 변경함",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @PutMapping("/classes/{classId}/lessons/{lessonId}")
    public LessonResponse update(@Parameter(description = "차수 ID") @PathVariable UUID classId,
            @Parameter(description = "차시 ID") @PathVariable UUID lessonId, @RequestBody LessonUpdateRequest request) {
        return lessonService.update(classId, lessonId, request);
    }

    @Operation(summary = "차시 삭제",
            description = "차시를 삭제한다.")
    @ApiResponse(responseCode = "400", description = "`COMMON_INVALID_STATE`: 마감된 차수임, 진도 기록이 있는 차시임",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @DeleteMapping("/classes/{classId}/lessons/{lessonId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@Parameter(description = "차수 ID") @PathVariable UUID classId,
            @Parameter(description = "차시 ID") @PathVariable UUID lessonId) {
        lessonService.delete(classId, lessonId);
    }

    @Operation(summary = "차시 일괄 가져오기",
            description = "csv 파일의 행마다 차시를 등록한다. 준비 상태의 차수에만 가져올 수 있다. `validate`는 행별 오류를 응답하고 저장하지 않는다. `commit`은 모든 행이 유효할 때만 저장한다.")
    @ApiResponse(responseCode = "200", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "`COMMON_VALIDATION_FAILED`: 파일의 형식이나 크기가 올바르지 않음, `commit`인데 오류 행이 있음(필드는 `rows[행 번호].열 이름`). `COMMON_INVALID_STATE`: 준비 상태가 아닌 차수임",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @PostMapping(value = "/classes/{classId}/lessons/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ImportResult importFile(@Parameter(description = "차수 ID") @PathVariable UUID classId,
            LessonImportRequest request) {
        return lessonService.importFile(classId, request);
    }
}
