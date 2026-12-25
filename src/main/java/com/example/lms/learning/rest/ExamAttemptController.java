package com.example.lms.learning.rest;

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

import com.example.lms.common.error.ErrorResponse;
import com.example.lms.common.file.FileResponseUtil;
import com.example.lms.common.paging.PageResponse;
import com.example.lms.learning.service.ExamAttemptService;
import com.example.lms.learning.service.dto.ExamAnswerExportRequest;
import com.example.lms.learning.service.dto.ExamAnswerGradeRequest;
import com.example.lms.learning.service.dto.ExamAnswerGradeResponse;
import com.example.lms.learning.service.dto.ExamAnswerResponse;
import com.example.lms.learning.service.dto.ExamAnswerSaveRequest;
import com.example.lms.learning.service.dto.ExamAnswerSearchRequest;
import com.example.lms.learning.service.dto.ExamAttemptExportRequest;
import com.example.lms.learning.service.dto.ExamAttemptResponse;
import com.example.lms.learning.service.dto.ExamAttemptResultResponse;
import com.example.lms.learning.service.dto.ExamAttemptSearchRequest;
import com.example.lms.learning.service.dto.ExamAttemptStartRequest;
import com.example.lms.learning.service.dto.ExamAttemptSubmitResponse;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

/**
 * 시험 응시 API. 학습자의 응시와 제출, 담당자의 응시 현황과 답안 조회, 추출, 강사의 채점. 공통 오류(400, 401, 403, 404)는
 * CommonErrorResponsesCustomizer가 문서에 넣는다.
 */
@Tag(name = "시험 응시", description = """
        시험에 응시해 답안을 저장하고 제출하며, 담당자가 응시 현황을 조회하고 강사가 서술형을 채점한다.

        - 종료 시각은 시작 시각에 제한 시간을 더한 시각과 시험의 응시 종료 일시 가운데 빠른 쪽이다. 종료 시각이 지나면 그때까지 저장된 답안으로 자동 제출된다.
        - 제출하면 객관식과 단답형이 자동 채점된다. 채점할 서술형 답안이 없으면 바로 `GRADED`가 되고, 있으면 `SUBMITTED`가 되어 강사가 모두 채점할 때 점수와 합격 여부가 확정된다.
        - 점수는 획득한 점수를 총 배점에 대한 백분율로 변환한 값이고 소수점 아래는 버린다.
        """)
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class ExamAttemptController {

    private static final String JSON = "application/json";

    private final ExamAttemptService examAttemptService;

    @Operation(summary = "응시 시작",
            description = "본인의 수강 건으로 응시를 시작하고 정답을 제외한 문항을 응답한다. 종료 시각이 지났는데 제출되지 않은 응시는 자동 제출한 뒤 새로 시작한다.")
    @ApiResponse(responseCode = "400", description = "`ENROLLMENT_NOT_ENROLLED`: 수강 중이 아님. `EXAM_NOT_OPEN`: 응시 기간이 아님. `COMMON_INVALID_STATE`: 진행 중인 응시가 있음. 그 응시의 ID는 `details.examAttemptId`임. `EXAM_ATTEMPT_LIMIT_EXCEEDED`: 응시 횟수를 모두 사용함",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @PostMapping("/exams/{examId}/exam-attempts")
    @ResponseStatus(HttpStatus.CREATED)
    public ExamAttemptResponse start(@Parameter(description = "시험 ID") @PathVariable UUID examId,
            @RequestBody ExamAttemptStartRequest request) {
        return examAttemptService.start(examId, request);
    }

    @Operation(summary = "응시 정보",
            description = "본인의 응시를 정답을 제외한 문항, 저장한 답안과 함께 조회한다.")
    @GetMapping("/exam-attempts/{examAttemptId}")
    public ExamAttemptResponse get(@Parameter(description = "응시 ID") @PathVariable UUID examAttemptId) {
        return examAttemptService.get(examAttemptId);
    }

    @Operation(summary = "답안 임시 저장",
            description = "진행 중인 응시의 문항 하나에 답안을 저장한다. 이미 저장한 답안은 교체한다.")
    @ApiResponse(responseCode = "400", description = "`COMMON_INVALID_STATE`: 이미 제출된 응시임. `EXAM_ATTEMPT_EXPIRED`: 종료 시각이 지남. `COMMON_VALIDATION_FAILED`(필드 `answerText`): 답안이 문항의 유형에 맞지 않음",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @PutMapping("/exam-attempts/{examAttemptId}/exam-answers/{examQuestionId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void saveAnswer(@Parameter(description = "응시 ID") @PathVariable UUID examAttemptId,
            @Parameter(description = "문항 ID") @PathVariable UUID examQuestionId,
            @RequestBody ExamAnswerSaveRequest request) {
        examAttemptService.saveAnswer(examAttemptId, examQuestionId, request);
    }

    @Operation(summary = "제출",
            description = "응시를 제출하고 객관식과 단답형을 자동 채점한다. 종료 시각이 지났어도 그때까지 저장된 답안으로 제출한다.")
    @ApiResponse(responseCode = "200", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "`COMMON_INVALID_STATE`: 이미 제출된 응시임",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @PostMapping("/exam-attempts/{examAttemptId}/submit")
    public ExamAttemptSubmitResponse submit(@Parameter(description = "응시 ID") @PathVariable UUID examAttemptId) {
        return examAttemptService.submit(examAttemptId);
    }

    @Operation(summary = "결과 조회",
            description = "제출한 응시의 점수와 문항별 채점 결과를 조회한다. 정답은 응답하지 않는다. 채점이 끝나지 않았으면 점수와 합격 여부는 null이다.")
    @ApiResponse(responseCode = "200", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "`COMMON_INVALID_STATE`: 아직 제출하지 않은 응시임",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @GetMapping("/exam-attempts/{examAttemptId}/result")
    public ExamAttemptResultResponse getResult(@Parameter(description = "응시 ID") @PathVariable UUID examAttemptId) {
        return examAttemptService.getResult(examAttemptId);
    }

    @Operation(summary = "시험 응시 현황",
            description = "시험의 응시를 검색한다. 정렬을 지정하지 않으면 제출 일시의 최신순이며 진행 중인 응시가 먼저 조회된다.")
    @GetMapping("/exams/{examId}/exam-attempts")
    public PageResponse<ExamAttemptResponse> search(@Parameter(description = "시험 ID") @PathVariable UUID examId,
            @ParameterObject ExamAttemptSearchRequest request) {
        return examAttemptService.search(examId, request);
    }

    @Operation(summary = "응시, 점수 추출",
            description = "시험 응시 현황과 같은 조건의 응시를 csv 파일로 추출한다.")
    @ApiResponse(responseCode = "200", description = "첨부 파일. UTF-8(BOM 포함) 형식이고 첫 줄은 열 이름임",
            content = @Content(mediaType = "text/csv", schema = @Schema(type = "string", format = "binary")))
    @ApiResponse(responseCode = "400", description = "`COMMON_VALIDATION_FAILED`(필드 `format`): 지원하지 않는 형식이거나 추출할 행이 50,000건을 초과함",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @GetMapping("/exams/{examId}/exam-attempts/export")
    public ResponseEntity<byte[]> export(@Parameter(description = "시험 ID") @PathVariable UUID examId,
            @ParameterObject ExamAttemptExportRequest request) {
        return FileResponseUtil.attachment(examAttemptService.export(examId, request));
    }

    @Operation(summary = "서술형 답안 목록",
            description = "제출된 응시의 서술형 답안을 조회한다. 정렬을 지정하지 않으면 먼저 저장한 답안부터이다.")
    @GetMapping("/exams/{examId}/exam-answers")
    public PageResponse<ExamAnswerResponse> searchAnswers(@Parameter(description = "시험 ID") @PathVariable UUID examId,
            @ParameterObject ExamAnswerSearchRequest request) {
        return examAttemptService.searchAnswers(examId, request);
    }

    @Operation(summary = "문항별 답안 추출",
            description = "제출된 응시의 답안을 응시와 문항마다 한 행으로 csv 파일로 추출한다. 모든 유형의 문항을 포함하고 정답은 포함하지 않는다.")
    @ApiResponse(responseCode = "200", description = "첨부 파일. UTF-8(BOM 포함) 형식이고 첫 줄은 열 이름임",
            content = @Content(mediaType = "text/csv", schema = @Schema(type = "string", format = "binary")))
    @ApiResponse(responseCode = "400", description = "`COMMON_VALIDATION_FAILED`(필드 `format`): 지원하지 않는 형식이거나 추출할 행이 50,000건을 초과함",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @GetMapping("/exams/{examId}/exam-answers/export")
    public ResponseEntity<byte[]> exportAnswers(@Parameter(description = "시험 ID") @PathVariable UUID examId,
            @ParameterObject ExamAnswerExportRequest request) {
        return FileResponseUtil.attachment(examAttemptService.exportAnswers(examId, request));
    }

    @Operation(summary = "서술형 채점",
            description = "서술형 답안에 점수와 피드백을 저장한다. 그 차수의 강사만 채점한다. 응시의 모든 서술형이 채점되면 점수와 합격 여부가 확정된다. 이미 채점한 답안도 다시 채점할 수 있다.")
    @ApiResponse(responseCode = "200", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "`COMMON_INVALID_STATE`: 서술형 문항의 답안이 아니거나 응시가 아직 제출되지 않음. `COMMON_VALIDATION_FAILED`(필드 `score`): 점수가 문항의 배점을 초과함",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @PostMapping("/exam-answers/{examAnswerId}/grade")
    public ExamAnswerGradeResponse gradeAnswer(@Parameter(description = "답안 ID") @PathVariable UUID examAnswerId,
            @RequestBody ExamAnswerGradeRequest request) {
        return examAttemptService.gradeAnswer(examAnswerId, request);
    }
}
