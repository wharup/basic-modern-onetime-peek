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
import com.example.lms.learning.service.ExamService;
import com.example.lms.learning.service.dto.ExamCreateRequest;
import com.example.lms.learning.service.dto.ExamCreateResponse;
import com.example.lms.learning.service.dto.ExamQuestionCreateRequest;
import com.example.lms.learning.service.dto.ExamQuestionCreateResponse;
import com.example.lms.learning.service.dto.ExamQuestionResponse;
import com.example.lms.learning.service.dto.ExamQuestionUpdateRequest;
import com.example.lms.learning.service.dto.ExamResponse;
import com.example.lms.learning.service.dto.ExamUpdateRequest;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

/**
 * 시험 API. 차수의 시험과 문항의 조회, 등록, 수정, 삭제. 응시와 채점은 {@link ExamAttemptController}에 있다. 공통 오류(400, 401,
 * 403, 404)는 CommonErrorResponsesCustomizer가 문서에 넣는다.
 */
@Tag(name = "시험", description = """
        차수의 시험과 문항을 등록하고 관리한다.

        - 시험은 차수를 개설할 때 과정에서 복제되고 운영자가 추가하거나 수정한다.
        - 응시 기록이 있으면 시험과 문항을 삭제할 수 없고, 시험은 제목의 수정과 응시 종료 일시의 연장만 할 수 있다.
        - 정답을 포함한 문항은 담당자와 과정 총괄 관리자만 조회한다. 응시자는 응시 정보로 정답을 제외한 문항을 조회한다.
        """)
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class ExamController {

    private static final String JSON = "application/json";

    private final ExamService examService;

    @Operation(summary = "시험 목록",
            description = "차수의 시험을 응시 시작 일시가 빠른 순서로 조회한다. 담당자에게는 미채점 답안의 수를, 학습자에게는 자기 응시 현황(`myAttempt`)을 함께 응답한다.")
    @GetMapping("/classes/{classId}/exams")
    public List<ExamResponse> search(@Parameter(description = "차수 ID") @PathVariable UUID classId) {
        return examService.search(classId);
    }

    @Operation(summary = "시험 등록",
            description = "차수에 시험을 등록한다. 등록한 뒤 문항을 추가한다.")
    @PostMapping("/classes/{classId}/exams")
    @ResponseStatus(HttpStatus.CREATED)
    public ExamCreateResponse create(@Parameter(description = "차수 ID") @PathVariable UUID classId,
            @RequestBody ExamCreateRequest request) {
        return examService.create(classId, request);
    }

    @Operation(summary = "시험 수정",
            description = "시험을 수정한다. 응시 기록이 있으면 제목의 수정과 응시 종료 일시의 연장만 할 수 있다.")
    @ApiResponse(responseCode = "200", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "`COMMON_INVALID_STATE`: 응시 기록이 있는 시험의 응시 조건, 합격 점수를 변경하거나 응시 종료 일시를 앞당김",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @PutMapping("/exams/{examId}")
    public ExamResponse update(@Parameter(description = "시험 ID") @PathVariable UUID examId,
            @RequestBody ExamUpdateRequest request) {
        return examService.update(examId, request);
    }

    @Operation(summary = "시험 삭제",
            description = "시험을 문항과 함께 삭제한다.")
    @ApiResponse(responseCode = "400", description = "`COMMON_INVALID_STATE`: 응시 기록이 있는 시험",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @DeleteMapping("/exams/{examId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@Parameter(description = "시험 ID") @PathVariable UUID examId) {
        examService.delete(examId);
    }

    @Operation(summary = "시험 문항 목록",
            description = "시험의 문항을 정렬 순서대로 조회한다. 정답을 포함하므로 담당자와 과정 총괄 관리자만 조회한다.")
    @GetMapping("/exams/{examId}/exam-questions")
    public List<ExamQuestionResponse> searchQuestions(@Parameter(description = "시험 ID") @PathVariable UUID examId) {
        return examService.searchQuestions(examId);
    }

    @Operation(summary = "시험 문항 등록",
            description = "시험에 문항을 등록한다.")
    @ApiResponse(responseCode = "400", description = "`COMMON_INVALID_STATE`: 응시 기록이 있는 시험. `COMMON_VALIDATION_FAILED`(필드 `choices`, `answer`): 유형별 선택지, 정답이 규칙에 어긋남. `COMMON_VALIDATION_FAILED`(필드 `sortOrder`): 같은 시험의 다른 문항이 이미 사용 중인 정렬 순서임",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @PostMapping("/exams/{examId}/exam-questions")
    @ResponseStatus(HttpStatus.CREATED)
    public ExamQuestionCreateResponse createQuestion(@Parameter(description = "시험 ID") @PathVariable UUID examId,
            @RequestBody ExamQuestionCreateRequest request) {
        return examService.createQuestion(examId, request);
    }

    @Operation(summary = "시험 문항 수정",
            description = "시험의 문항을 수정한다.")
    @ApiResponse(responseCode = "200", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "`COMMON_INVALID_STATE`: 응시 기록이 있는 시험. `COMMON_VALIDATION_FAILED`(필드 `choices`, `answer`): 유형별 선택지, 정답이 규칙에 어긋남. `COMMON_VALIDATION_FAILED`(필드 `sortOrder`): 같은 시험의 다른 문항이 이미 사용 중인 정렬 순서임",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @PutMapping("/exams/{examId}/exam-questions/{examQuestionId}")
    public ExamQuestionResponse updateQuestion(@Parameter(description = "시험 ID") @PathVariable UUID examId,
            @Parameter(description = "문항 ID") @PathVariable UUID examQuestionId,
            @RequestBody ExamQuestionUpdateRequest request) {
        return examService.updateQuestion(examId, examQuestionId, request);
    }

    @Operation(summary = "시험 문항 삭제",
            description = "시험의 문항을 삭제한다.")
    @ApiResponse(responseCode = "400", description = "`COMMON_INVALID_STATE`: 응시 기록이 있는 시험",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @DeleteMapping("/exams/{examId}/exam-questions/{examQuestionId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteQuestion(@Parameter(description = "시험 ID") @PathVariable UUID examId,
            @Parameter(description = "문항 ID") @PathVariable UUID examQuestionId) {
        examService.deleteQuestion(examId, examQuestionId);
    }
}
