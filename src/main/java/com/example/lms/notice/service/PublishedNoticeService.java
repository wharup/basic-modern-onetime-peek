package com.example.lms.notice.service;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import com.example.lms.common.paging.PageQuery;
import com.example.lms.common.paging.PageResponse;
import com.example.lms.common.util.UuidV7;
import com.example.lms.notice.common.NoticeExceptions;
import com.example.lms.notice.common.NoticePermissions;
import com.example.lms.notice.repository.PublishedNoticeMapper;
import com.example.lms.notice.repository.dto.PublishedNoticeQueryCriteria;
import com.example.lms.notice.repository.dto.PublishedNoticeEntity;
import com.example.lms.notice.service.dto.PublishedNoticeResponse;
import com.example.lms.notice.service.dto.PublishedNoticeSearchRequest;
import com.example.lms.notice.service.dto.PublishedNoticeSort;
import com.example.lms.security.RequirePermission;
import com.example.lms.security.UserContextUtil;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;

/**
 * 게시된 공지. 호출자가 조회할 수 있는 현재 게시 중인 공지를 조회하고 읽음을 기록한다. 조회할 수 있는지(상태, 기간, 대상
 * 차수)는 조회 조건으로 판단하며, 조회할 수 없는 공지는 없는 것으로 다룬다. 공지의 작성과 관리는 {@link NoticeService}가
 * 맡는다.
 */
@Service
@Validated
@RequiredArgsConstructor
@Transactional
public class PublishedNoticeService {

    private final PublishedNoticeMapper mapper;

    @RequirePermission(NoticePermissions.READ)
    @Transactional(readOnly = true)
    public PublishedNoticeResponse get(@NotNull UUID noticeId) {
        //1. 조회 및 접근 제어
        UUID currentUserId = UserContextUtil.getCurrentUserId();
        PublishedNoticeEntity notice = mapper.selectVisible(noticeId, currentUserId, Instant.now());
        if (notice == null) {
            throw NoticeExceptions.notFound(noticeId);
        }

        //2. 응답 생성 및 반환
        return toResponse(notice);
    }

    @RequirePermission(NoticePermissions.READ)
    @Transactional(readOnly = true)
    public PageResponse<PublishedNoticeResponse> search(@Valid PublishedNoticeSearchRequest request) {
        //1. 조회 및 접근 제어
        PublishedNoticeQueryCriteria queryCriteria = createQueryCriteria(request);
        List<PublishedNoticeEntity> notices = mapper.selectList(queryCriteria);
        long total = mapper.selectCount(queryCriteria);

        //2. 응답 생성 및 반환
        List<PublishedNoticeResponse> responses = toResponses(notices);
        return PageResponse.of(responses, queryCriteria.getPage(), total);
    }

    private List<PublishedNoticeResponse> toResponses(List<PublishedNoticeEntity> notices) {
        List<PublishedNoticeResponse> responses = notices.stream().map(PublishedNoticeService::toResponse).toList();
        return responses;
    }

    @RequirePermission(NoticePermissions.MARK_READ)
    public void markRead(@NotNull UUID noticeId) {
        //1. 조회 및 접근 제어
        UUID currentUserId = UserContextUtil.getCurrentUserId();
        Instant now = Instant.now();
        if (mapper.selectVisible(noticeId, currentUserId, now) == null) {
            //공지가 없거나 사용자가 조회불가능한 경우 예외 발생
            throw NoticeExceptions.notFound(noticeId);
        }

        //2. 읽음 기록
        mapper.insertRead(UuidV7.next(), noticeId, currentUserId, now);
    }

    // ---------- 내부 ----------

    private PublishedNoticeQueryCriteria createQueryCriteria(PublishedNoticeSearchRequest request) {
        PublishedNoticeQueryCriteria queryCriteria = new PublishedNoticeQueryCriteria();
        queryCriteria.setUserId(UserContextUtil.getCurrentUserId());
        queryCriteria.setNow(Instant.now());
        queryCriteria.setClassId(request.getClassId());
        queryCriteria.setKeyword(request.getKeyword());
        queryCriteria.setPage(PageQuery.of(request.getPage(), request.getSize(), PublishedNoticeSort.class, request.getSort()));
        return queryCriteria;
    }

    private static PublishedNoticeResponse toResponse(PublishedNoticeEntity notice) {
        PublishedNoticeResponse response = new PublishedNoticeResponse();
        response.setId(notice.getId());
        response.setTitle(notice.getTitle());
        response.setContent(notice.getContent());
        response.setType(notice.getType());
        response.setPinned(notice.isPinned());
        response.setPopup(notice.isPopup());
        response.setClassId(notice.getClassId());
        response.setClassTitle(notice.getClassTitle());
        response.setStartAt(notice.getStartAt());
        response.setEndAt(notice.getEndAt());
        response.setRead(notice.isRead());
        return response;
    }
}
