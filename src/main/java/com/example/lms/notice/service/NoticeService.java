package com.example.lms.notice.service;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import com.example.lms.common.paging.PageQuery;
import com.example.lms.common.paging.PageResponse;
import com.example.lms.common.util.JsonUtil;
import com.example.lms.common.util.UuidV7;
import com.example.lms.common.web.RequestContextUtil;
import com.example.lms.notice.common.NoticeExceptions;
import com.example.lms.notice.common.NoticePermissions;
import com.example.lms.notice.repository.NoticeMapper;
import com.example.lms.notice.repository.dto.NoticeEntity;
import com.example.lms.notice.repository.dto.NoticeHistoryAction;
import com.example.lms.notice.repository.dto.NoticeHistoryEntity;
import com.example.lms.notice.repository.dto.NoticeQueryCriteria;
import com.example.lms.notice.repository.dto.NoticeStatus;
import com.example.lms.notice.service.dto.NoticeCreateRequest;
import com.example.lms.notice.service.dto.NoticeHistoryResponse;
import com.example.lms.notice.service.dto.NoticeHistorySearchRequest;
import com.example.lms.notice.service.dto.NoticeResponse;
import com.example.lms.notice.service.dto.NoticeSearchRequest;
import com.example.lms.notice.service.dto.NoticeSort;
import com.example.lms.notice.service.dto.NoticeUpdateRequest;
import com.example.lms.security.RequirePermission;
import com.example.lms.security.UserContextUtil;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;

/**
 * 공지 관리. 모든 상태의 공지를 조회하고 작성, 수정, 삭제, 게시, 보관한다. 전체 범위는 공지 관리자, 담당
 * 범위는 담당 차수의 운영자이며 운영자는 전체 공지를 다룰 수 없다. 현재 게시 중인 공지의 조회와 읽음 처리는
 * {@link PublishedNoticeService}가 맡는다.
 */
@Service
@Validated
@RequiredArgsConstructor
@Transactional
public class NoticeService {

    private final NoticeMapper mapper;
    private final NoticeAccessChecker accessChecker;

    @RequirePermission(NoticePermissions.READ)
    @Transactional(readOnly = true)
    public PageResponse<NoticeResponse> search(@Valid NoticeSearchRequest request) {
        //1. 조회 및 접근 제어
        NoticeQueryCriteria queryCriteria = createQueryCriteria(request);
        List<NoticeEntity> notices = mapper.selectList(queryCriteria);
        long total = mapper.selectCount(queryCriteria);

        //2. 응답 생성 및 반환
        List<NoticeResponse> responses = toResponses(notices);
        return PageResponse.of(responses, queryCriteria.getPage(), total);
    }

    private NoticeQueryCriteria createQueryCriteria(NoticeSearchRequest request) {
        NoticeQueryCriteria queryCriteria = new NoticeQueryCriteria();
        queryCriteria.setKeyword(request.getKeyword());
        queryCriteria.setClassId(request.getClassId());
        queryCriteria.setStatus(request.getStatus());
        queryCriteria.setType(request.getType());
        queryCriteria.setPeriod(request.getFrom(), request.getTo(), RequestContextUtil.getTimeZone());
        queryCriteria.setPage(PageQuery.of(request.getPage(), request.getSize(), NoticeSort.class, request.getSort()));

        if (!accessChecker.isNoticeManager()) {
            queryCriteria.setOperatorId(UserContextUtil.getCurrentUserId());
        }
        return queryCriteria;
    }

    @RequirePermission(NoticePermissions.READ)
    @Transactional(readOnly = true)
    public NoticeResponse get(@NotNull UUID noticeId) {
        //1. 조회 및 접근 제어
        NoticeEntity notice = findNoticeOrThrow(noticeId);
        if (!accessChecker.canRead(notice)) {
            throw NoticeExceptions.notFound(noticeId);
        }
        
        //2. 응답 생성 및 반환
        return toResponse(notice);
    }

    /** 항상 작성 중(DRAFT) 상태로 저장한다. 누가 언제 작성했는지는 공지에 있으므로 이력은 남기지 않는다. */
    @RequirePermission(NoticePermissions.CREATE)
    public NoticeResponse create(@Valid NoticeCreateRequest request) {
        //1. 접근 제어
        UUID classId = request.getClassId();
        if (!accessChecker.canCreate(classId)) {
            throw NoticeExceptions.createForbidden(classId);
        }

        //2. 생성
        NoticeEntity notice = insert(request);

        //3. 응답 생성 및 반환
        return toResponse(notice);
    }

    private NoticeEntity insert(NoticeCreateRequest request) {
        Instant now = Instant.now();
        NoticeEntity notice = new NoticeEntity();
        notice.setId(UuidV7.next());
        notice.setAuthorId(UserContextUtil.getCurrentUserId());
        notice.setClassId(request.getClassId());
        notice.setTitle(request.getTitle().trim());
        notice.setContent(request.getContent());
        notice.setType(request.getType());
        notice.setPinned(request.isPinned());
        notice.setPopup(request.isPopup());
        notice.setStartAt(request.getStartAt());
        notice.setEndAt(request.getEndAt());
        notice.setStatus(NoticeStatus.DRAFT);
        notice.setCreatedAt(now);
        notice.setUpdatedAt(now);
        mapper.insert(notice);
        return notice;
    }

    /** 전체 교체이다. 작성자, 대상(전체 또는 차수), 상태는 변경하지 않는다. */
    @RequirePermission(NoticePermissions.UPDATE)
    public NoticeResponse update(@NotNull UUID noticeId, @Valid NoticeUpdateRequest request) {
        //1. 조회 및 접근 제어
        NoticeEntity notice = findNoticeOrThrow(noticeId);
        if (!accessChecker.canWrite(notice)) {
            throw NoticeExceptions.notFound(noticeId);
        }
        
        //2. 요청 검증
        if (notice.isArchived()) {
            throw NoticeExceptions.invalidState(noticeId);
        }
        
        //3. 수정
        //3.1 이력 저장용 현재 데이터 보관
        String before = toSnapshot(notice);
        //3.2 수정
        if (update(request, notice) == 0) {
            throw NoticeExceptions.invalidState(noticeId);
        }
        //3.3 읽음 기록 삭제
        boolean resetReadStatus = request.isResetReadStatus() && notice.isPublished();
        if (resetReadStatus) {
            mapper.deleteReadsByNoticeId(noticeId);
        }
        //3.4 이력 저장
        insertHistory(noticeId, NoticeHistoryAction.UPDATE, before, resetReadStatus);

        //4. 응답 생성 및 반환
        return toResponse(notice);
    }

    private int update(NoticeUpdateRequest request, NoticeEntity notice) {
        notice.setTitle(request.getTitle().trim());
        notice.setContent(request.getContent());
        notice.setType(request.getType());
        notice.setPinned(request.isPinned());
        notice.setPopup(request.isPopup());
        notice.setStartAt(request.getStartAt());
        notice.setEndAt(request.getEndAt());
        notice.setUpdatedAt(Instant.now());
        return mapper.update(notice, notice.getStatus());
    }

    /** 작성 중(DRAFT)인 공지만 삭제한다. 게시한 적이 없어 읽음 기록은 없고, 변경 이력은 함께 삭제한다. */
    @RequirePermission(NoticePermissions.DELETE)
    public void delete(@NotNull UUID noticeId) {
        //1. 조회 및 접근 제어
        NoticeEntity notice = findNoticeOrThrow(noticeId);
        if (!accessChecker.canWrite(notice)) {
            throw NoticeExceptions.notFound(noticeId);
        }

        //2. 요청 검증
        if (!notice.isDraft()) {
            throw NoticeExceptions.notDraft(notice);
        }

        //3. 삭제
        //3.1 이력 삭제
        mapper.deleteHistoriesByNoticeId(noticeId);
        //3.2 공지 삭제
        if (mapper.delete(noticeId, notice.getStatus()) == 0) {
            throw NoticeExceptions.invalidState(noticeId);
        }
    }

    private int updateStatus(NoticeEntity notice, NoticeStatus to) {
        NoticeStatus from = notice.getStatus();
        notice.setStatus(to);
        notice.setUpdatedAt(Instant.now());
        return mapper.update(notice, from);
    }

    @RequirePermission(NoticePermissions.PUBLISH)
    public void publish(@NotNull UUID noticeId) {
        //1. 조회 및 접근 제어
        NoticeEntity notice = findNoticeOrThrow(noticeId);
        if (!accessChecker.canWrite(notice)) {
            throw NoticeExceptions.notFound(noticeId);
        }

        //2. 요청 검증
        if (!notice.isDraft()) {
            throw NoticeExceptions.notDraft(notice);
        }

        //3. 수정
        //3.1 이력 저장용 현재 데이터 보관
        String before = toSnapshot(notice);
        //3.2 수정
        if (updateStatus(notice, NoticeStatus.PUBLISHED) == 0) {
            throw NoticeExceptions.invalidState(noticeId);
        }
        //3.3 이력 저장
        insertHistory(noticeId, NoticeHistoryAction.PUBLISH, before, false);
    }

    /** 삭제하지 않으며 읽음 기록도 그대로 둔다. 보관은 종료 상태이다. */
    @RequirePermission(NoticePermissions.ARCHIVE)
    public void archive(@NotNull UUID noticeId) {
        //1. 조회 및 접근 제어
        NoticeEntity notice = findNoticeOrThrow(noticeId);
        if (!accessChecker.canWrite(notice)) {
            throw NoticeExceptions.notFound(noticeId);
        }

        //2. 요청 검증
        if (notice.isArchived()) {
            throw NoticeExceptions.alreadyArchived(noticeId);
        }

        //3. 수정
        //3.1 이력 저장용 현재 데이터 보관
        String before = toSnapshot(notice);
        //3.2 수정
        if (updateStatus(notice, NoticeStatus.ARCHIVED) == 0) {
            throw NoticeExceptions.invalidState(noticeId);
        }
        //3.3 이력 저장
        insertHistory(noticeId, NoticeHistoryAction.ARCHIVE, before, false);
    }

    private NoticeEntity findNoticeOrThrow(UUID noticeId) {
        NoticeEntity notice = mapper.selectById(noticeId);
        if (notice == null) {
            throw NoticeExceptions.notFound(noticeId);
        }
        return notice;
    }

    private static NoticeResponse toResponse(NoticeEntity notice) {
        NoticeResponse response = new NoticeResponse();
        response.setId(notice.getId());
        response.setTitle(notice.getTitle());
        response.setContent(notice.getContent());
        response.setType(notice.getType());
        response.setPinned(notice.isPinned());
        response.setPopup(notice.isPopup());
        response.setClassId(notice.getClassId());
        response.setStatus(notice.getStatus());
        response.setAuthorId(notice.getAuthorId());
        response.setStartAt(notice.getStartAt());
        response.setEndAt(notice.getEndAt());
        response.setCreatedAt(notice.getCreatedAt());
        response.setUpdatedAt(notice.getUpdatedAt());
        return response;
    }
    
    private static List<NoticeResponse> toResponses(List<NoticeEntity> notices) {
        List<NoticeResponse> responses = notices.stream().map(NoticeService::toResponse).toList();
        return responses;
    }

    private void insertHistory(UUID noticeId, NoticeHistoryAction action, String before, boolean readReset) {
        NoticeHistoryEntity history = new NoticeHistoryEntity();
        history.setId(UuidV7.next());
        history.setNoticeId(noticeId);
        history.setEditorId(UserContextUtil.getCurrentUserId());
        history.setAction(action);
        history.setBeforeData(before);
        history.setReadReset(readReset);
        history.setCreatedAt(Instant.now());
        mapper.insertHistory(history);
    }


    @RequirePermission(NoticePermissions.READ)
    @Transactional(readOnly = true)
    public PageResponse<NoticeHistoryResponse> searchHistories(@NotNull UUID noticeId, @Valid NoticeHistorySearchRequest request) {
        //1. 조회 및 접근 제어
        NoticeEntity notice = findNoticeOrThrow(noticeId);
        if (!accessChecker.canRead(notice)) {
            throw NoticeExceptions.notFound(noticeId);
        }
        
        //2. 검색
        PageQuery<Void> page = PageQuery.of(request.getPage(), request.getSize());
        List<NoticeHistoryEntity> histories = mapper.selectHistoriesByNoticeId(noticeId, page);
        List<NoticeHistoryResponse> responses = histories.stream().map(NoticeService::toHistoryResponse).toList();
        long count = mapper.selectHistoryCountByNoticeId(noticeId);

        //3. 응답 생성 및 반환
        return PageResponse.of(responses, page, count);
    }
    

    private static NoticeHistoryResponse toHistoryResponse(NoticeHistoryEntity history) {
        NoticeHistoryResponse response = new NoticeHistoryResponse();
        response.setId(history.getId());
        response.setNoticeId(history.getNoticeId());
        response.setAction(history.getAction());
        response.setEditorId(history.getEditorId());
        response.setEditorName(history.getEditorName());
        response.setBeforeData(history.getBeforeData() == null ? null : JsonUtil.toMap(history.getBeforeData()));
        response.setReadReset(history.isReadReset());
        response.setCreatedAt(history.getCreatedAt());
        return response;
    }

    private static String toSnapshot(NoticeEntity notice) {
        return JsonUtil.toJson(notice);
    }

}
