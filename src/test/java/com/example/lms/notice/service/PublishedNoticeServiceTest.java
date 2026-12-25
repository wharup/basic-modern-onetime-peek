package com.example.lms.notice.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.notNull;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import com.example.lms.ServiceTestConfig;
import com.example.lms.common.error.ApiException;
import com.example.lms.common.error.CommonErrorCode;
import com.example.lms.common.paging.PageResponse;
import com.example.lms.notice.repository.PublishedNoticeMapper;
import com.example.lms.notice.repository.dto.PublishedNoticeEntity;
import com.example.lms.notice.repository.dto.PublishedNoticeQueryCriteria;
import com.example.lms.notice.service.dto.PublishedNoticeResponse;
import com.example.lms.notice.service.dto.PublishedNoticeSearchRequest;
import com.example.lms.notice.service.dto.PublishedNoticeSort;
import com.example.lms.security.AuthContextLoader;
import com.example.lms.security.CurrentUser;
import com.example.lms.security.Permissions;
import com.example.lms.security.Roles;

import jakarta.validation.ConstraintViolationException;

/**
 * 게시된 공지를 조회하고 읽는 기능을 유스케이스별로 묶어 확인한다. 매퍼는 목으로 대체하고, Service가 매퍼에 무엇을 넘기고 응답에 무엇을
 * 담는지를 확인한다. 넘긴 조건대로 SQL이 현재 게시 중인 공지를 거르고 정렬하는지는 {@code PublishedNoticeMapperTest}가 확인한다.
 * 권한 확인과 검증도 실제로 동작한다({@link ServiceTestConfig}).
 */
@SpringJUnitConfig({ServiceTestConfig.class, PublishedNoticeService.class})
class PublishedNoticeServiceTest {

    private static final UUID CURRENT_USER_ID = UUID.fromString("019b0000-0000-7000-8000-000000000001");
    private static final Instant START_AT = Instant.parse("2026-03-01T00:00:00Z");
    private static final Instant END_AT = Instant.parse("2026-04-01T00:00:00Z");

    @Autowired
    private PublishedNoticeService publishedNoticeService;

    @MockitoBean
    private PublishedNoticeMapper publishedNoticeMapper;

    @BeforeEach
    void 공지를_보고_읽을_권한이_있다() {
        login(Permissions.NOTICE_READ, Permissions.NOTICE_READ_CREATE);
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void 공지_ID가_null이면_입력_오류를_반환한다() {
        //1. 공지 ID를 받는 기능에 null을 넘기면 입력 오류를 반환하는지 확인
        assertInvalid(() -> publishedNoticeService.get(null), "get.noticeId");
        assertInvalid(() -> publishedNoticeService.markRead(null), "markRead.noticeId");
    }

    @Nested
    @DisplayName("공지 목록 조회")
    class Search {

        // ---------- 게시된 공지를 조회한다 ----------

        @Test
        void 현재_게시_중인_공지만_조회된다() {
            //1. 매퍼가 반환할 공지와 건수 준비
            PublishedNoticeEntity notice = visibleNotice();
            when(publishedNoticeMapper.selectList(any())).thenReturn(List.of(notice));
            when(publishedNoticeMapper.selectCount(any())).thenReturn(1L);

            //2. 목록 조회
            Instant before = Instant.now();
            PageResponse<PublishedNoticeResponse> response = publishedNoticeService.search(new PublishedNoticeSearchRequest());

            //3. 현재 사용자와 지금 시각을 조건으로 넘겼는지 확인
            PublishedNoticeQueryCriteria criteria = criteria();
            assertThat(criteria.getUserId()).isEqualTo(CURRENT_USER_ID);
            assertThat(criteria.getNow()).isBetween(before, Instant.now());

            //4. 공지와 건수가 응답에 담겼는지 확인
            assertThat(response.getItems()).extracting(PublishedNoticeResponse::getId).containsExactly(notice.getId());
            assertThat(response.getTotalElements()).isEqualTo(1);
        }

        @Test
        void 고정_공지를_먼저_그다음_최신순으로_조회된다() {
            //1. 정렬을 선택하지 않고 조회
            publishedNoticeService.search(new PublishedNoticeSearchRequest());

            //2. 상단 고정이 먼저인 정렬을 넘겼는지 확인
            assertThat(criteria().getPage().getSort()).isEqualTo(PublishedNoticeSort.PINNED_LATEST);
        }

        @Test
        void 공지별로_읽음_여부가_함께_조회된다() {
            //1. 읽은 공지와 읽지 않은 공지 준비
            PublishedNoticeEntity read = visibleNotice();
            read.setRead(true);
            PublishedNoticeEntity unread = visibleNotice();
            when(publishedNoticeMapper.selectList(any())).thenReturn(List.of(read, unread));

            //2. 목록 조회
            List<PublishedNoticeResponse> items = publishedNoticeService.search(new PublishedNoticeSearchRequest()).getItems();

            //3. 공지별로 읽음 여부가 응답에 담겼는지 확인
            assertThat(items).extracting(PublishedNoticeResponse::isRead).containsExactly(true, false);
        }

        // 학습자, 운영자, 강사가 조회할 수 있는 범위는 SQL이 정하므로 PublishedNoticeMapperTest가 확인한다

        @Test
        void 조회할_수_있는_공지가_없으면_빈_목록이다() {
            //1. 매퍼가 아무 공지도 반환하지 않을 때 조회
            when(publishedNoticeMapper.selectList(any())).thenReturn(List.of());
            PageResponse<PublishedNoticeResponse> response = publishedNoticeService.search(new PublishedNoticeSearchRequest());

            //2. 오류 없이 빈 목록과 0건인지 확인
            assertThat(response.getItems()).isEmpty();
            assertThat(response.getTotalElements()).isZero();
        }

        // ---------- 검색하여 조회한다 ----------

        @Test
        void 특정_차수의_공지만_조회한다() {
            //1. 차수를 선택해 조회
            PublishedNoticeSearchRequest request = new PublishedNoticeSearchRequest();
            request.setClassId(UUID.randomUUID());
            publishedNoticeService.search(request);

            //2. 선택한 차수를 조건으로 넘겼는지 확인
            assertThat(criteria().getClassId()).isEqualTo(request.getClassId());
        }

        @Test
        void 제목으로_공지를_검색한다() {
            //1. 검색어를 입력해 조회
            PublishedNoticeSearchRequest request = new PublishedNoticeSearchRequest();
            request.setKeyword("점검");
            publishedNoticeService.search(request);

            //2. 검색어를 조건으로 넘겼는지 확인
            assertThat(criteria().getKeyword()).isEqualTo("점검");
        }

        // ---------- 정렬과 페이지를 선택하여 조회한다 ----------

        @Test
        void 선택한_정렬로_조회한다() {
            //1. 오래된순을 선택해 조회
            PublishedNoticeSearchRequest request = new PublishedNoticeSearchRequest();
            request.setSort(List.of("startAt,asc"));
            publishedNoticeService.search(request);

            //2. 선택한 정렬을 넘겼는지 확인
            assertThat(criteria().getPage().getSort()).isEqualTo(PublishedNoticeSort.OLDEST);
        }

        @Test
        void 페이지_단위로_선택하여_조회한다() {
            //1. 페이지를 선택하지 않으면 첫 페이지에 20건인지 확인
            PublishedNoticeSearchRequest request = new PublishedNoticeSearchRequest();
            publishedNoticeService.search(request);
            assertThat(criteria().getPage().getPage()).isZero();
            assertThat(criteria().getPage().getSize()).isEqualTo(20);

            //2. 전체 25건을 10건씩 나눈 두 번째 페이지를 선택해 조회
            when(publishedNoticeMapper.selectCount(any())).thenReturn(25L);
            request.setPage(1);
            request.setSize(10);
            PageResponse<PublishedNoticeResponse> response = publishedNoticeService.search(request);

            //3. 선택한 페이지를 넘겼는지 확인
            assertThat(criteria().getPage().getPage()).isEqualTo(1);
            assertThat(criteria().getPage().getSize()).isEqualTo(10);

            //4. 전체 페이지 수가 응답에 담겼는지 확인
            assertThat(response.getTotalPages()).isEqualTo(3);
        }

        // ---------- 허용 범위를 벗어난 요청에는 오류를 반환한다 ----------

        @Test
        void 페이지가_허용_범위_밖이면_오류를_반환한다() {
            //1. 페이지 번호가 음수이면 입력 오류를 반환하는지 확인
            PublishedNoticeSearchRequest negativePage = new PublishedNoticeSearchRequest();
            negativePage.setPage(-1);
            assertInvalid(() -> publishedNoticeService.search(negativePage), "search.request.page");

            //2. 건수가 1~100을 벗어나면 입력 오류를 반환하는지 확인
            for (int size : new int[] { 0, 101 }) {
                PublishedNoticeSearchRequest request = new PublishedNoticeSearchRequest();
                request.setSize(size);
                assertInvalid(() -> publishedNoticeService.search(request), "search.request.size");
            }
        }

        @Test
        void 검색어가_50자를_초과하면_오류를_반환한다() {
            //1. 51자이면 입력 오류를 반환하는지 확인
            PublishedNoticeSearchRequest request = new PublishedNoticeSearchRequest();
            request.setKeyword("가".repeat(51));
            assertInvalid(() -> publishedNoticeService.search(request), "search.request.keyword");
        }

        @Test
        void 허용하지_않는_정렬이면_오류를_반환한다() {
            //1. 상단 고정만 선택하면 입력 오류를 반환하는지 확인
            PublishedNoticeSearchRequest request = new PublishedNoticeSearchRequest();
            request.setSort(List.of("pinned,desc"));
            assertInvalid(() -> publishedNoticeService.search(request), "search.request.sort");
        }

        @Test
        void 조회_권한이_없으면_403이다() {
            //1. 조회 권한이 없는 사용자로 로그인
            login(Permissions.NOTICE_READ_CREATE);

            //2. 목록을 조회하면 403인지 확인
            assertForbidden(() -> publishedNoticeService.search(new PublishedNoticeSearchRequest()), Permissions.NOTICE_READ);
        }

        /** 매퍼에 마지막으로 넘어간 조회 조건. 건수도 같은 조건으로 세는지 함께 확인한다. */
        private PublishedNoticeQueryCriteria criteria() {
            ArgumentCaptor<PublishedNoticeQueryCriteria> criteria = ArgumentCaptor.forClass(PublishedNoticeQueryCriteria.class);
            verify(publishedNoticeMapper, atLeastOnce()).selectList(criteria.capture());
            verify(publishedNoticeMapper).selectCount(criteria.getValue());
            return criteria.getValue();
        }
    }

    // 매퍼는 없는 공지와 조회할 수 있는 조건(상태, 기간, 대상 차수)에 맞지 않는 공지를 동일하게 null로 반환한다

    @Nested
    @DisplayName("공지 상세 조회")
    class Get {

        @Test
        void 제목과_본문과_게시_기간이_읽음_여부와_함께_조회된다() {
            //1. 차수에 게시된, 이미 읽은 공지 준비
            PublishedNoticeEntity notice = visibleNotice();
            notice.setClassId(UUID.randomUUID());
            notice.setClassTitle("자바 입문");
            notice.setRead(true);

            //2. 조회
            PublishedNoticeResponse response = publishedNoticeService.get(notice.getId());

            //3. 공지의 내용이 응답에 담겼는지 확인
            assertThat(response.getId()).isEqualTo(notice.getId());
            assertThat(response.getTitle()).isEqualTo("제목");
            assertThat(response.getContent()).isEqualTo("본문");
            assertThat(response.getStartAt()).isEqualTo(START_AT);
            assertThat(response.getEndAt()).isEqualTo(END_AT);

            //4. 대상 차수와 읽음 여부가 응답에 담겼는지 확인
            assertThat(response.getClassId()).isEqualTo(notice.getClassId());
            assertThat(response.getClassTitle()).isEqualTo("자바 입문");
            assertThat(response.isRead()).isTrue();
        }

        @Test
        void 없거나_조회할_수_없는_공지는_404이다() {
            //1. 매퍼가 null을 반환하는 공지 준비
            UUID noticeId = UUID.randomUUID();

            //2. 조회하면 404인지 확인
            assertNotFound(() -> publishedNoticeService.get(noticeId), noticeId);
        }

        @Test
        void 조회_권한이_없으면_403이다() {
            //1. 조회 권한이 없는 사용자로 로그인
            login(Permissions.NOTICE_READ_CREATE);

            //2. 조회하면 403인지 확인
            assertForbidden(() -> publishedNoticeService.get(UUID.randomUUID()), Permissions.NOTICE_READ);
        }
    }

    @Nested
    @DisplayName("공지 읽음 처리")
    class MarkRead {

        @Test
        void 공지를_읽으면_현재_사용자의_읽음_기록을_남긴다() {
            //1. 읽지 않은 공지 준비
            UUID noticeId = visibleNotice().getId();
            when(publishedNoticeMapper.insertRead(any(), eq(noticeId), eq(CURRENT_USER_ID), any())).thenReturn(1);

            //2. 읽음 처리
            Instant before = Instant.now();
            publishedNoticeService.markRead(noticeId);

            //3. 현재 사용자가 지금 읽은 것으로 저장했는지 확인
            ArgumentCaptor<Instant> readAt = ArgumentCaptor.forClass(Instant.class);
            verify(publishedNoticeMapper).insertRead(notNull(), eq(noticeId), eq(CURRENT_USER_ID), readAt.capture());
            assertThat(readAt.getValue()).isBetween(before, Instant.now());
        }

        @Test
        void 이미_읽은_공지를_다시_읽어도_오류가_없다() {
            //1. 이미 읽은 공지 준비
            UUID noticeId = visibleNotice().getId();
            // 이미 읽음 기록이 있으면 한 행도 넣지 않는다
            when(publishedNoticeMapper.insertRead(any(), eq(noticeId), eq(CURRENT_USER_ID), any())).thenReturn(0);

            //2. 다시 읽음 처리해도 예외가 나지 않는지 확인
            assertThatCode(() -> publishedNoticeService.markRead(noticeId)).doesNotThrowAnyException();
        }

        @Test
        void 없거나_조회할_수_없는_공지는_읽음_기록을_남기지_않고_404이다() {
            //1. 매퍼가 null을 반환하는 공지 준비
            UUID noticeId = UUID.randomUUID();

            //2. 읽음 처리하면 404인지 확인
            assertNotFound(() -> publishedNoticeService.markRead(noticeId), noticeId);

            //3. 읽음을 남기지 않았는지 확인
            verify(publishedNoticeMapper, never()).insertRead(any(), any(), any(), any());
        }

        @Test
        void 읽음_권한이_없으면_403이다() {
            //1. 조회 권한만 있는 사용자로 로그인
            login(Permissions.NOTICE_READ);

            //2. 읽음 처리하면 403인지 확인
            assertForbidden(() -> publishedNoticeService.markRead(UUID.randomUUID()), Permissions.NOTICE_READ_CREATE);
        }
    }

    /** 읽지 않은 팝업 공지를 선택해 띄우는 일은 화면이 한다. 여기서는 화면이 구분할 수 있는 값이 응답에 있는지를 확인한다. */
    @Nested
    @DisplayName("팝업 공지 확인")
    class Popup {

        @Test
        void 목록에서_아직_읽지_않은_팝업_공지를_구분할_수_있다() {
            //1. 읽지 않은 팝업 공지, 확인한 팝업 공지, 팝업이 아닌 공지 준비
            PublishedNoticeEntity unread = popupNotice(true, false);
            PublishedNoticeEntity confirmed = popupNotice(true, true);
            PublishedNoticeEntity notPopup = popupNotice(false, false);
            when(publishedNoticeMapper.selectList(any())).thenReturn(List.of(unread, confirmed, notPopup));

            //2. 목록 조회
            List<PublishedNoticeResponse> items = publishedNoticeService.search(new PublishedNoticeSearchRequest()).getItems();

            //3. 팝업이면서 읽지 않은 공지로 하나만 남는지 확인
            assertThat(items).hasSize(3).filteredOn(item -> item.isPopup() && !item.isRead())
                    .extracting(PublishedNoticeResponse::getId).containsExactly(unread.getId());
        }

        private PublishedNoticeEntity popupNotice(boolean popup, boolean read) {
            PublishedNoticeEntity notice = visibleNotice();
            notice.setPopup(popup);
            notice.setRead(read);
            return notice;
        }
    }

    /** 매퍼가 현재 사용자가 조회할 수 있다고 반환할 공지 */
    private PublishedNoticeEntity visibleNotice() {
        PublishedNoticeEntity notice = new PublishedNoticeEntity();
        notice.setId(UUID.randomUUID());
        notice.setTitle("제목");
        notice.setContent("본문");
        notice.setStartAt(START_AT);
        notice.setEndAt(END_AT);
        when(publishedNoticeMapper.selectVisible(eq(notice.getId()), eq(CURRENT_USER_ID), any())).thenReturn(notice);
        return notice;
    }

    private static void assertNotFound(ThrowingCallable call, UUID noticeId) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ApiException.class, e -> {
            assertThat(e.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
            assertThat(e.getDetails()).containsEntry("noticeId", noticeId);
        });
    }

    private static void assertInvalid(ThrowingCallable call, String path) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ConstraintViolationException.class,
                e -> assertThat(e.getConstraintViolations()).extracting(v -> v.getPropertyPath().toString())
                        .containsExactly(path));
    }

    private static void assertForbidden(ThrowingCallable call, String permission) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ApiException.class, e -> {
            assertThat(e.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
            assertThat(e.getCode()).isEqualTo(CommonErrorCode.COMMON_FORBIDDEN);
            assertThat(e.getDetails()).containsEntry("permission", permission);
        });
    }

    private static void login(String... permissions) {
        CurrentUser user = new CurrentUser(CURRENT_USER_ID, "tester", List.of(), Map.of(Roles.LEARNER, Set.of(permissions)));
        SecurityContextHolder.getContext().setAuthentication(AuthContextLoader.authenticationOf(user));
    }
}
