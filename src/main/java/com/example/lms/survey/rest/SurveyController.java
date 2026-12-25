package com.example.lms.survey.rest;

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
import com.example.lms.survey.service.SurveyService;
import com.example.lms.survey.service.dto.SurveyCreateRequest;
import com.example.lms.survey.service.dto.SurveyCreateResponse;
import com.example.lms.survey.service.dto.SurveyQuestionResponse;
import com.example.lms.survey.service.dto.SurveyResponse;
import com.example.lms.survey.service.dto.SurveyUpdateRequest;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

/**
 * 설문 API. 설문과 문항의 조회와 관리. 응답의 제출과 집계는 {@link SurveyResponseController}가 맡는다. 공통 오류(400, 401, 403,
 * 404)는 CommonErrorResponsesCustomizer가 문서에 넣는다.
 */
@Tag(name = "설문", description = """
        차수의 설문과 문항을 조회하고 관리한다.

        - 설문은 차수를 개설할 때 과정에서 복제되며 그 뒤에는 과정과 독립이다. 운영자는 운영하는 차수에 설문을 추가로 등록할 수 있다.
        - 응답이 한 건이라도 있으면 문항을 변경하거나 설문을 삭제할 수 없다.
        """)
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class SurveyController {

    private static final String JSON = "application/json";

    private final SurveyService surveyService;

    @Operation(summary = "설문 목록",
            description = "차수의 모든 설문을 응답 시작 일시의 순서로 조회한다. 학습자는 수강 중이거나 수료한 차수, 운영자는 운영하는 차수, 설문 관리자는 모든 차수의 설문을 조회한다.")
    @GetMapping("/classes/{classId}/surveys")
    public List<SurveyResponse> search(@Parameter(description = "차수 ID") @PathVariable UUID classId) {
        return surveyService.search(classId);
    }

    @Operation(summary = "설문 문항",
            description = "설문의 모든 문항을 정렬 순서대로 조회한다. 응답 기간이 아니어도 조회할 수 있다.")
    @GetMapping("/surveys/{surveyId}/survey-questions")
    public List<SurveyQuestionResponse> searchQuestions(
            @Parameter(description = "설문 ID") @PathVariable UUID surveyId) {
        return surveyService.searchQuestions(surveyId);
    }

    @Operation(summary = "설문 등록",
            description = "차수에 설문을 문항과 함께 등록한다.")
    @ApiResponse(responseCode = "400", description = "`COMMON_VALIDATION_FAILED`: 문항의 정렬 순서가 중복됨(필드 `questions[n].sortOrder`, 사유 `COMMON_DUPLICATE_VALUE`), 선택형 문항의 선택지가 올바르지 않음(필드 `questions[n].choices`)",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @PostMapping("/classes/{classId}/surveys")
    @ResponseStatus(HttpStatus.CREATED)
    public SurveyCreateResponse create(@Parameter(description = "차수 ID") @PathVariable UUID classId,
            @RequestBody SurveyCreateRequest request) {
        return surveyService.create(classId, request);
    }

    @Operation(summary = "설문 수정",
            description = "설문을 문항과 함께 전체 교체한다. 응답이 있는 설문은 제목, 필수 여부, 응답 기간만 변경할 수 있고 문항은 저장된 것과 같아야 한다. 응답이 없는 설문은 문항을 다시 등록하므로 문항의 ID가 변경된다.")
    @ApiResponse(responseCode = "200", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "`COMMON_INVALID_STATE`: 응답이 있는 설문의 문항을 변경함, 설문을 조회한 뒤 다른 요청이 설문을 변경함. `COMMON_VALIDATION_FAILED`: 설문 등록과 같음",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @PutMapping("/surveys/{surveyId}")
    public SurveyResponse update(@Parameter(description = "설문 ID") @PathVariable UUID surveyId,
            @RequestBody SurveyUpdateRequest request) {
        return surveyService.update(surveyId, request);
    }

    @Operation(summary = "설문 삭제",
            description = "응답이 없는 설문을 문항과 함께 삭제한다.")
    @ApiResponse(responseCode = "400", description = "`COMMON_INVALID_STATE`: 응답이 있는 설문임",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @DeleteMapping("/surveys/{surveyId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@Parameter(description = "설문 ID") @PathVariable UUID surveyId) {
        surveyService.delete(surveyId);
    }
}
