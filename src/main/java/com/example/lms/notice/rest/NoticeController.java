package com.example.lms.notice.rest;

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
import com.example.lms.common.web.OpenApiConfig;
import com.example.lms.notice.service.NoticeService;
import com.example.lms.notice.service.PublishedNoticeService;
import com.example.lms.notice.service.dto.NoticeCreateRequest;
import com.example.lms.notice.service.dto.NoticeHistoryResponse;
import com.example.lms.notice.service.dto.NoticeHistorySearchRequest;
import com.example.lms.notice.service.dto.NoticeResponse;
import com.example.lms.notice.service.dto.NoticeSearchRequest;
import com.example.lms.notice.service.dto.NoticeUpdateRequest;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

/**
 * 공지 관리 API와 읽음 처리. 경로가 {@code /notices}로 시작하는 API이다. 읽음 처리는
 * 게시된 공지의 일이라 {@link PublishedNoticeService}를 부른다.
 * 오류 응답은 다른 설명을 되풀이하지 않는 것만 적는다(예: 상태 때문에 오류를 반환하는 경우).
 * 공통 오류(400, 401, 403, 404)는 CommonErrorResponsesCustomizer가 문서에 넣는다.
 */
@Tag(name = OpenApiConfig.TAG_NOTICE)
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class NoticeController {

    private static final String JSON = "application/json";

    private final NoticeService noticeService;
    private final PublishedNoticeService publishedNoticeService;

    @Operation(summary = "공지 목록",
            description = "검색 조건에 해당하는 공지 목록을 상태와 관계없이 조회한다.")
    @GetMapping("/notices")
    public PageResponse<NoticeResponse> search(@ParameterObject NoticeSearchRequest request) {
        return noticeService.search(request);
    }

    @Operation(summary = "공지 상세",
            description = "공지 한 건을 상태와 관계없이 조회한다.")
    @GetMapping("/notices/{noticeId}")
    public NoticeResponse get(@Parameter(description = "공지 ID") @PathVariable UUID noticeId) {
        return noticeService.get(noticeId);
    }

    @Operation(summary = "공지 작성",
            description = "공지를 작성한다. 공지는 작성 중(`DRAFT`) 상태로 생성되며, 사용자에게 보이게 하려면 게시해야 한다.")
    @PostMapping("/notices")
    @ResponseStatus(HttpStatus.CREATED)
    public NoticeResponse create(@RequestBody NoticeCreateRequest request) {
        return noticeService.create(request);
    }

    @Operation(summary = "공지 수정",
            description = "공지의 내용을 전체 교체한다. 요청에 포함하지 않은 선택 필드는 기본값 또는 null로 저장된다. 공지의 대상(전체 또는 차수)과 상태는 변경되지 않는다.")
    @ApiResponse(responseCode = "200", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "`COMMON_INVALID_STATE`: 보관된 공지는 수정할 수 없음",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @PutMapping("/notices/{noticeId}")
    public NoticeResponse update(@Parameter(description = "공지 ID") @PathVariable UUID noticeId,
            @RequestBody NoticeUpdateRequest request) {
        return noticeService.update(noticeId, request);
    }

    @Operation(summary = "공지 삭제",
            description = "작성 중인 공지를 변경 이력과 함께 삭제한다. 삭제한 공지는 되돌릴 수 없다. 게시했거나 보관한 공지는 삭제할 수 없다.")
    @ApiResponse(responseCode = "400", description = "`NOTICE_NOT_DRAFT`: 작성 중(`DRAFT`) 상태가 아닌 공지는 삭제할 수 없음. `details`는 `noticeId`, `status`(현재 상태)임",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @DeleteMapping("/notices/{noticeId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@Parameter(description = "공지 ID") @PathVariable UUID noticeId) {
        noticeService.delete(noticeId);
    }

    @Operation(summary = "공지 게시",
            description = "작성 중인 공지를 게시한다. 게시된 공지는 게시 시작 일시부터 사용자에게 보인다.")
    @ApiResponse(responseCode = "400", description = "`NOTICE_NOT_DRAFT`: 작성 중(`DRAFT`) 상태가 아닌 공지는 게시할 수 없음. `details`는 `noticeId`, `status`(현재 상태)임",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @PostMapping("/notices/{noticeId}/publish")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void publish(@Parameter(description = "공지 ID") @PathVariable UUID noticeId) {
        noticeService.publish(noticeId);
    }

    @Operation(summary = "공지 보관",
            description = "공지를 보관한다. 보관된 공지는 게시된 공지의 목록과 상세에서 보이지 않으며, 공지와 읽음 기록은 삭제되지 않는다.")
    @ApiResponse(responseCode = "400", description = "`NOTICE_ALREADY_ARCHIVED`: 이미 보관된 공지임. `details`는 `noticeId`임",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @PostMapping("/notices/{noticeId}/archive")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void archive(@Parameter(description = "공지 ID") @PathVariable UUID noticeId) {
        noticeService.archive(noticeId);
    }

    @Operation(summary = "공지 변경 이력",
            description = "공지의 변경 이력을 최신순으로 조회한다.")
    @GetMapping("/notices/{noticeId}/notice-histories")
    public PageResponse<NoticeHistoryResponse> searchHistories(@Parameter(description = "공지 ID") @PathVariable UUID noticeId,
            @ParameterObject NoticeHistorySearchRequest request) {
        return noticeService.searchHistories(noticeId, request);
    }

    @Operation(summary = "읽음 처리",
            description = "호출자가 공지를 읽었음을 기록한다. 이미 읽은 공지에 대해 다시 호출해도 결과는 같다.")
    @PostMapping("/notices/{noticeId}/notice-reads")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void markRead(@Parameter(description = "공지 ID") @PathVariable UUID noticeId) {
        publishedNoticeService.markRead(noticeId);
    }
}
