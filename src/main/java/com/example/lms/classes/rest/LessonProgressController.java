package com.example.lms.classes.rest;

import java.util.List;
import java.util.UUID;

import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.example.lms.classes.service.LessonProgressService;
import com.example.lms.classes.service.dto.LessonProgressExportRequest;
import com.example.lms.classes.service.dto.LessonProgressResponse;
import com.example.lms.classes.service.dto.LessonProgressUpdateRequest;
import com.example.lms.classes.service.dto.LessonProgressUpdateResponse;
import com.example.lms.common.error.ErrorResponse;
import com.example.lms.common.file.FileResponseUtil;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

/**
 * 차시 진도 API. 학습자의 진도 조회와 저장, 담당자의 진도 추출. 공통 오류(400, 401, 403, 404)는
 * CommonErrorResponsesCustomizer가 문서에 넣는다.
 */
@Tag(name = "차시 진도", description = """
        차시를 재생하며 진도를 저장하고 조회한다.

        - 화면은 재생 중에 주기적으로 재생 위치를 저장한다. 직전 저장에서 5초 이상 30초 이하이고 배속으로 재생할 수 있는 거리만큼 이동한 구간만 시청 시간에 더한다.
        - 재생 시간의 90% 이상을 시청하면 차시가 완료되고 수강 건의 진도율이 갱신된다. 완료된 차시는 되돌리지 않는다.
        """)
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class LessonProgressController {

    private static final String JSON = "application/json";

    private final LessonProgressService lessonProgressService;

    @Operation(summary = "차시별 진도",
            description = "본인의 수강 건의 차시별 진도를 정렬 순서대로 조회한다. 진도 기록이 없는 차시도 포함한다.")
    @GetMapping("/enrollments/{enrollmentId}/lesson-progresses")
    public List<LessonProgressResponse> search(@Parameter(description = "수강 건 ID") @PathVariable UUID enrollmentId) {
        return lessonProgressService.search(enrollmentId);
    }

    @Operation(summary = "진도 저장",
            description = "재생 위치를 저장하고 실제로 시청한 구간을 시청 시간에 더한다. 직전 저장에서 5초가 지나지 않았으면 저장하지 않고 저장되어 있는 값을 응답한다.")
    @ApiResponse(responseCode = "200", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "`ENROLLMENT_NOT_ENROLLED`: 수강 중이 아님. `COMMON_VALIDATION_FAILED`(필드 `positionSec`): 재생 위치가 차시의 재생 시간을 초과함",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @PutMapping("/enrollments/{enrollmentId}/lesson-progresses/{lessonId}")
    public LessonProgressUpdateResponse update(@Parameter(description = "수강 건 ID") @PathVariable UUID enrollmentId,
            @Parameter(description = "차시 ID") @PathVariable UUID lessonId,
            @RequestBody LessonProgressUpdateRequest request) {
        return lessonProgressService.update(enrollmentId, lessonId, request);
    }

    @Operation(summary = "진도 추출",
            description = "차수에서 승인된 적이 있는 수강 건과 차시마다 한 행으로 진도를 csv 파일로 추출한다.")
    @ApiResponse(responseCode = "200", description = "첨부 파일. UTF-8(BOM 포함) 형식이고 첫 줄은 열 이름임",
            content = @Content(mediaType = "text/csv", schema = @Schema(type = "string", format = "binary")))
    @ApiResponse(responseCode = "400", description = "`COMMON_VALIDATION_FAILED`(필드 `format`): 지원하지 않는 형식이거나 추출할 행이 50,000건을 초과함",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @GetMapping("/classes/{classId}/lesson-progresses/export")
    public ResponseEntity<byte[]> exportByClass(@Parameter(description = "차수 ID") @PathVariable UUID classId,
            @ParameterObject LessonProgressExportRequest request) {
        return FileResponseUtil.attachment(lessonProgressService.exportByClass(classId, request));
    }
}
