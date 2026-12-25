package com.example.lms.survey.rest;

import java.util.UUID;

import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.example.lms.common.error.ErrorResponse;
import com.example.lms.common.file.FileResponseUtil;
import com.example.lms.survey.service.SurveyResponseService;
import com.example.lms.survey.service.dto.SurveyResponseCreateRequest;
import com.example.lms.survey.service.dto.SurveyResponseCreateResponse;
import com.example.lms.survey.service.dto.SurveySummaryExportRequest;
import com.example.lms.survey.service.dto.SurveySummaryResponse;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

/**
 * 설문 응답 API. 학습자의 응답 제출과 담당자의 집계 조회, 추출. 공통 오류(400, 401, 403, 404)는 CommonErrorResponsesCustomizer가
 * 문서에 넣는다.
 */
@Tag(name = "설문 응답", description = """
        설문에 응답하고 응답 집계를 조회한다.

        - 응답은 수강 건마다 한 번 제출할 수 있고 제출한 뒤에는 수정할 수 없다.
        - 집계는 익명이다. 누가 무엇을 답했는지 알 수 있는 값은 어떤 API로도 응답하지 않는다.
        """)
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class SurveyResponseController {

    private static final String JSON = "application/json";

    private final SurveyResponseService surveyResponseService;

    @Operation(summary = "응답 제출",
            description = "본인의 수강 건으로 설문의 모든 문항에 답한다. 필수 설문이면 제출한 뒤 수료 조건을 다시 확인한다.")
    @ApiResponse(responseCode = "400", description = "`ENROLLMENT_NOT_ENROLLED`: 수강 중이 아님. `SURVEY_NOT_OPEN`: 응답 기간이 아님. `SURVEY_ALREADY_SUBMITTED`: 이미 응답함. `COMMON_VALIDATION_FAILED`: 답하지 않은 문항이 있음, 설문에 없는 문항에 답함, 답변의 값이 문항의 유형에 맞지 않음",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @PostMapping("/surveys/{surveyId}/survey-responses")
    @ResponseStatus(HttpStatus.CREATED)
    public SurveyResponseCreateResponse create(@Parameter(description = "설문 ID") @PathVariable UUID surveyId,
            @RequestBody SurveyResponseCreateRequest request) {
        return surveyResponseService.create(surveyId, request);
    }

    @Operation(summary = "응답 집계",
            description = "설문의 응답을 문항별로 집계해 조회한다. 응답자를 알 수 있는 값은 포함하지 않는다.")
    @GetMapping("/surveys/{surveyId}/survey-responses/summary")
    public SurveySummaryResponse getSummary(@Parameter(description = "설문 ID") @PathVariable UUID surveyId) {
        return surveyResponseService.getSummary(surveyId);
    }

    @Operation(summary = "설문 집계 추출",
            description = "응답 집계와 같은 내용을 csv 파일로 추출한다. 문항마다 평균, 값별 건수, 서술 답변이 한 행씩이다.")
    @ApiResponse(responseCode = "200", description = "첨부 파일. UTF-8(BOM 포함) 형식이고 첫 줄은 열 이름임",
            content = @Content(mediaType = "text/csv", schema = @Schema(type = "string", format = "binary")))
    @ApiResponse(responseCode = "400", description = "`COMMON_VALIDATION_FAILED`(필드 `format`): 지원하지 않는 형식임",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @GetMapping("/surveys/{surveyId}/survey-responses/summary/export")
    public ResponseEntity<byte[]> exportSummary(@Parameter(description = "설문 ID") @PathVariable UUID surveyId,
            @ParameterObject SurveySummaryExportRequest request) {
        return FileResponseUtil.attachment(surveyResponseService.exportSummary(surveyId, request));
    }
}
