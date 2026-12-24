package com.example.lms.notice.rest;

import java.util.UUID;

import org.springdoc.core.annotations.ParameterObject;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.example.lms.common.paging.PageResponse;
import com.example.lms.common.web.OpenApiConfig;
import com.example.lms.notice.service.PublishedNoticeService;
import com.example.lms.notice.service.dto.PublishedNoticeResponse;
import com.example.lms.notice.service.dto.PublishedNoticeSearchRequest;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

/**
 * 게시된 공지 API. 호출자가 조회할 수 있는 현재 게시 중인 공지의 조회이다. 읽음 처리는 경로가
 * {@code /notices} 아래라 {@link NoticeController}에 있다.
 * 공통 오류(400, 401, 403, 404)는 CommonErrorResponsesCustomizer가 문서에 넣는다.
 */
@Tag(name = OpenApiConfig.TAG_PUBLISHED_NOTICE)
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class PublishedNoticeController {

    private final PublishedNoticeService publishedNoticeService;

    @Operation(summary = "게시된 공지 목록",
            description = "호출자가 조회할 수 있는 현재 게시 중인 공지 목록을 조회한다.")
    @GetMapping("/published-notices")
    public PageResponse<PublishedNoticeResponse> search(@ParameterObject PublishedNoticeSearchRequest request) {
        return publishedNoticeService.search(request);
    }

    @Operation(summary = "게시된 공지 상세",
            description = "호출자가 조회할 수 있는 현재 게시 중인 공지 한 건을 조회한다. 조회만으로는 읽음으로 기록되지 않는다.")
    @GetMapping("/published-notices/{noticeId}")
    public PublishedNoticeResponse get(@Parameter(description = "공지 ID") @PathVariable UUID noticeId) {
        return publishedNoticeService.get(noticeId);
    }
}
