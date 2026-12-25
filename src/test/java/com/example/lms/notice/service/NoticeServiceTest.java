package com.example.lms.notice.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;
import java.util.UUID;
import java.util.function.Consumer;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import com.example.lms.ServiceTestConfig;
import com.example.lms.classes.service.ClassChecker;
import com.example.lms.common.error.ApiException;
import com.example.lms.common.error.CommonErrorCode;
import com.example.lms.common.error.ErrorCode;
import com.example.lms.common.paging.PageQuery;
import com.example.lms.common.paging.PageResponse;
import com.example.lms.common.util.JsonUtil;
import com.example.lms.notice.common.NoticeErrorCode;
import com.example.lms.notice.repository.NoticeMapper;
import com.example.lms.notice.repository.dto.NoticeEntity;
import com.example.lms.notice.repository.dto.NoticeHistoryAction;
import com.example.lms.notice.repository.dto.NoticeHistoryEntity;
import com.example.lms.notice.repository.dto.NoticeQueryCriteria;
import com.example.lms.notice.repository.dto.NoticeStatus;
import com.example.lms.notice.repository.dto.NoticeType;
import com.example.lms.notice.service.dto.NoticeCreateRequest;
import com.example.lms.notice.service.dto.NoticeHistoryResponse;
import com.example.lms.notice.service.dto.NoticeHistorySearchRequest;
import com.example.lms.notice.service.dto.NoticeResponse;
import com.example.lms.notice.service.dto.NoticeSearchRequest;
import com.example.lms.notice.service.dto.NoticeSort;
import com.example.lms.notice.service.dto.NoticeUpdateRequest;
import com.example.lms.security.AuthContextLoader;
import com.example.lms.security.CurrentUser;
import com.example.lms.security.Permissions;
import com.example.lms.security.Roles;

import jakarta.validation.ConstraintViolationException;

/**
 * 공지 관리의 기능을 유스케이스별로 묶어 확인한다. 매퍼와 {@link ClassChecker}는 목으로 대체하고, Service가 매퍼에 무엇을 넘기고 응답에
 * 무엇을 담는지를 확인한다. 넘긴 조건대로 SQL이 거르고 정렬하는지는 {@code NoticeMapperTest}가 확인한다. 권한 확인과 검증도
 * 실제로 동작하며({@link ServiceTestConfig}), 접근 판단은 {@link NoticeAccessChecker}를 그대로 사용한다.
 */
@SpringJUnitConfig({ServiceTestConfig.class, NoticeService.class, NoticeAccessChecker.class})
class NoticeServiceTest {

    private static final UUID CURRENT_USER_ID = UUID.fromString("019b0000-0000-7000-8000-000000000001");
    private static final Instant START_AT = Instant.parse("2026-03-01T00:00:00Z");
    private static final Instant END_AT = Instant.parse("2026-04-01T00:00:00Z");

    private static final Set<String> PERMISSIONS = Set.of(Permissions.NOTICE_READ, Permissions.NOTICE_CREATE,
            Permissions.NOTICE_UPDATE, Permissions.NOTICE_DELETE, Permissions.NOTICE_PUBLISH,
            Permissions.NOTICE_ARCHIVE);

    @Autowired
    private NoticeService noticeService;

    @MockitoBean
    private NoticeMapper noticeMapper;

    @MockitoBean
    private ClassChecker classChecker;

    @BeforeEach
    void 공지_관리자이고_저장은_성공한다() {
        login(Roles.NOTICE_MANAGER);
        when(noticeMapper.update(any(), any())).thenReturn(1);
        when(noticeMapper.delete(any(), any())).thenReturn(1);
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void 공지_ID가_null이면_입력_오류를_반환한다() {
        //1. 공지 ID를 받는 기능에 null을 넘기면 입력 오류를 반환하는지 확인
        assertInvalid(() -> noticeService.get(null), "get.noticeId");
        assertInvalid(() -> noticeService.update(null, updateRequest()), "update.noticeId");
        assertInvalid(() -> noticeService.publish(null), "publish.noticeId");
        assertInvalid(() -> noticeService.archive(null), "archive.noticeId");
        assertInvalid(() -> noticeService.delete(null), "delete.noticeId");
        assertInvalid(() -> noticeService.searchHistories(null, new NoticeHistorySearchRequest()),
                "searchHistories.noticeId");
    }

    @Nested
    @DisplayName("공지 관리 목록 조회")
    class Search {

        /**
         * 서버의 기본 시간대는 스프링의 전역 값이다. 이 값을 넣는 MessageConfig를 띄우지 않으므로 여기서 직접 넣는다. 같은 JVM의 다른 테스트가 이
         * 값을 사용하므로 끝난 뒤에 삭제하지 않는다.
         */
        @BeforeEach
        void setDefaultTimeZone() {
            LocaleContextHolder.setDefaultTimeZone(TimeZone.getTimeZone("Asia/Seoul"));
        }

        @AfterEach
        void clearTimeZone() {
            LocaleContextHolder.resetLocaleContext();
        }

        @Test
        void 공지가_상태와_함께_조회된다() {
            //1. 매퍼가 반환할 상태가 다른 공지와 전체 건수 준비
            NoticeEntity draft = noticeMapper.selectById(notice(NoticeStatus.DRAFT));
            NoticeEntity published = noticeMapper.selectById(notice(NoticeStatus.PUBLISHED));
            when(noticeMapper.selectList(any())).thenReturn(List.of(draft, published));
            when(noticeMapper.selectCount(any())).thenReturn(21L);

            //2. 목록 조회
            PageResponse<NoticeResponse> response = noticeService.search(new NoticeSearchRequest());

            //3. 공지가 매퍼가 준 순서대로 상태와 함께 담겼는지 확인
            assertThat(response.getItems()).extracting(NoticeResponse::getId, NoticeResponse::getStatus)
                    .containsExactly(tuple(draft.getId(), NoticeStatus.DRAFT),
                            tuple(published.getId(), NoticeStatus.PUBLISHED));

            //4. 전체 건수와 페이지 수가 담겼는지 확인
            assertThat(response.getTotalElements()).isEqualTo(21);
            assertThat(response.getTotalPages()).isEqualTo(2);
        }

        @Test
        void 공지_관리자에게는_모든_공지가_조회된다() {
            //1. 공지 관리자로 조회
            NoticeQueryCriteria criteria = search(new NoticeSearchRequest());

            //2. 운영자로 한정하지 않았는지 확인
            assertThat(criteria.getOperatorId()).isNull();
        }

        @Test
        void 운영자에게는_운영하는_차수의_공지만_조회된다() {
            //1. 운영자로 로그인
            login(Roles.COURSE_OPERATOR);

            //2. 조회
            NoticeQueryCriteria criteria = search(new NoticeSearchRequest());

            //3. 현재 사용자가 운영하는 차수로 한정했는지 확인
            assertThat(criteria.getOperatorId()).isEqualTo(CURRENT_USER_ID);
        }

        @Test
        void 특정_상태의_공지만_조회한다() {
            //1. 상태를 선택한 요청 준비
            NoticeSearchRequest request = new NoticeSearchRequest();
            request.setStatus(NoticeStatus.ARCHIVED);

            //2. 선택한 상태를 조건으로 넘겼는지 확인
            assertThat(search(request).getStatus()).isEqualTo(NoticeStatus.ARCHIVED);
        }

        @Test
        void 차수와_유형과_제목으로_조회한다() {
            //1. 차수, 유형, 검색어를 선택한 요청 준비
            NoticeSearchRequest request = new NoticeSearchRequest();
            request.setClassId(UUID.randomUUID());
            request.setType(NoticeType.URGENT);
            request.setKeyword("점검");

            //2. 조회
            NoticeQueryCriteria criteria = search(request);

            //3. 선택한 값을 모두 조건으로 넘겼는지 확인
            assertThat(criteria.getClassId()).isEqualTo(request.getClassId());
            assertThat(criteria.getType()).isEqualTo(NoticeType.URGENT);
            assertThat(criteria.getKeyword()).isEqualTo("점검");
        }

        @Test
        void 최근_등록순으로_페이지_단위로_조회한다() {
            //1. 10건씩 나눈 두 번째 페이지 요청 준비
            NoticeSearchRequest request = new NoticeSearchRequest();
            request.setPage(1);
            request.setSize(10);

            //2. 페이지와 기본 정렬을 조건으로 넘겼는지 확인
            assertThat(search(request).getPage()).isEqualTo(new PageQuery<>(1, 10, NoticeSort.CREATED_AT_DESC));
        }

        @Test
        void 요청에_시간대가_없으면_서버의_기본_시간대의_하루이다() {
            //1. 요청의 시간대 없이 하루 조회
            NoticeQueryCriteria criteria = searchOn(LocalDate.of(2026, 3, 10));

            //2. 서울의 하루로 변환되었는지 확인
            assertThat(criteria.getFromAt()).isEqualTo(Instant.parse("2026-03-09T15:00:00Z"));
            assertThat(criteria.getToAt()).isEqualTo(Instant.parse("2026-03-10T15:00:00Z"));
        }

        @Test
        void 요청에_시간대가_있으면_그_시간대의_하루이다() {
            //1. 요청의 시간대를 뉴욕으로 지정
            LocaleContextHolder.setTimeZone(TimeZone.getTimeZone("America/New_York"));

            //2. 하루 조회
            NoticeQueryCriteria criteria = searchOn(LocalDate.of(2026, 3, 10));

            //3. 뉴욕의 하루로 변환되었는지 확인
            // 3월 10일의 뉴욕은 서머타임이라 UTC보다 4시간 늦다.
            assertThat(criteria.getFromAt()).isEqualTo(Instant.parse("2026-03-10T04:00:00Z"));
            assertThat(criteria.getToAt()).isEqualTo(Instant.parse("2026-03-11T04:00:00Z"));
        }

        @Test
        void 서머타임이_시작하는_날은_하루가_23시간이다() {
            //1. 요청의 시간대를 뉴욕으로 지정
            LocaleContextHolder.setTimeZone(TimeZone.getTimeZone("America/New_York"));

            //2. 서머타임이 시작하는 날 조회
            NoticeQueryCriteria criteria = searchOn(LocalDate.of(2026, 3, 8));

            //3. 시작과 끝의 차이가 23시간인지 확인
            assertThat(criteria.getFromAt()).isEqualTo(Instant.parse("2026-03-08T05:00:00Z"));
            assertThat(criteria.getToAt()).isEqualTo(Instant.parse("2026-03-09T04:00:00Z"));
        }

        @Test
        void 페이지가_허용_범위_밖이면_오류를_반환한다() {
            //1. 페이지 번호가 음수이거나 건수가 1~100을 벗어나면 입력 오류를 반환하는지 확인
            NoticeSearchRequest negativePage = new NoticeSearchRequest();
            negativePage.setPage(-1);
            assertInvalid(() -> noticeService.search(negativePage), "search.request.page");
            for (int size : new int[] { 0, 101 }) {
                NoticeSearchRequest request = new NoticeSearchRequest();
                request.setSize(size);
                assertInvalid(() -> noticeService.search(request), "search.request.size");
            }

            //2. 100건은 조회되는지 확인
            NoticeSearchRequest max = new NoticeSearchRequest();
            max.setSize(100);
            assertThat(search(max).getPage().getSize()).isEqualTo(100);
        }

        @Test
        void 검색어가_50자를_초과하면_오류를_반환한다() {
            //1. 51자이면 입력 오류를 반환하는지 확인
            NoticeSearchRequest tooLong = new NoticeSearchRequest();
            tooLong.setKeyword("가".repeat(51));
            assertInvalid(() -> noticeService.search(tooLong), "search.request.keyword");

            //2. 50자는 조회되는지 확인
            NoticeSearchRequest max = new NoticeSearchRequest();
            max.setKeyword("가".repeat(50));
            assertThat(search(max).getKeyword()).hasSize(50);
        }

        @Test
        void 허용하지_않는_정렬이면_오류를_반환한다() {
            //1. 제목순을 선택하면 입력 오류를 반환하는지 확인
            NoticeSearchRequest request = new NoticeSearchRequest();
            request.setSort(List.of("title,asc"));
            assertInvalid(() -> noticeService.search(request), "search.request.sort");
        }

        @Test
        void 조회_기간의_끝이_시작보다_빠르면_오류를_반환한다() {
            //1. 끝이 시작의 전날이면 끝 날짜의 입력 오류를 반환하는지 확인
            NoticeSearchRequest request = new NoticeSearchRequest();
            request.setFrom(LocalDate.of(2026, 3, 10));
            request.setTo(LocalDate.of(2026, 3, 9));
            assertInvalid(() -> noticeService.search(request), "search.request.to");
        }

        @Test
        void 조회_권한이_없으면_403이다() {
            //1. 조회 권한이 없는 사용자로 로그인
            loginWithout(Permissions.NOTICE_READ);

            //2. 목록을 조회하면 403인지 확인
            assertForbidden(() -> noticeService.search(new NoticeSearchRequest()), Permissions.NOTICE_READ);
        }

        /** 하루를 조회하고 매퍼에 넘어간 조회 조건을 반환한다. */
        private NoticeQueryCriteria searchOn(LocalDate date) {
            NoticeSearchRequest request = new NoticeSearchRequest();
            request.setFrom(date);
            request.setTo(date);
            return search(request);
        }

        /** 목록을 조회하고 매퍼에 넘어간 조회 조건을 반환한다. 건수도 같은 조건으로 세는지 함께 확인한다. */
        private NoticeQueryCriteria search(NoticeSearchRequest request) {
            noticeService.search(request);

            ArgumentCaptor<NoticeQueryCriteria> captor = ArgumentCaptor.forClass(NoticeQueryCriteria.class);
            verify(noticeMapper).selectList(captor.capture());
            verify(noticeMapper).selectCount(captor.getValue());
            return captor.getValue();
        }
    }

    @Nested
    @DisplayName("공지 관리 상세 조회")
    class Get {

        @Test
        void 운영자는_운영하는_차수의_공지를_조회한다() {
            //1. 운영하는 차수의 공지를 준비하고 운영자로 로그인
            UUID classId = operatingClass();
            UUID noticeId = classNotice(classId);
            login(Roles.COURSE_OPERATOR);

            //2. 조회
            NoticeResponse response = noticeService.get(noticeId);

            //3. 공지의 내용이 응답에 담겼는지 확인
            assertThat(response.getId()).isEqualTo(noticeId);
            assertThat(response.getClassId()).isEqualTo(classId);
            assertThat(response.getTitle()).isEqualTo("제목");
            assertThat(response.getContent()).isEqualTo("본문");
            assertThat(response.getStatus()).isEqualTo(NoticeStatus.DRAFT);
            assertThat(response.getAuthorId()).isEqualTo(CURRENT_USER_ID);
            assertThat(response.getStartAt()).isEqualTo(START_AT);
        }

        @Test
        void 공지_관리자는_전체_공지와_모든_차수의_공지를_조회한다() {
            //1. 전체 공지와, 공지 관리자가 운영하지 않는 차수의 공지가 조회되는지 확인
            for (UUID noticeId : List.of(classNotice(null), classNotice(UUID.randomUUID()))) {
                assertThat(noticeService.get(noticeId).getId()).isEqualTo(noticeId);
            }
        }

        @Test
        void 운영자에게_범위_밖의_공지와_전체_공지는_없는_공지와_같은_404이다() {
            //1. 운영자로 로그인
            login(Roles.COURSE_OPERATOR);

            //2. 다른 차수의 공지, 전체 공지, 없는 공지의 조회가 모두 404인지 확인
            for (UUID noticeId : List.of(classNotice(UUID.randomUUID()), classNotice(null), UUID.randomUUID())) {
                assertNotFound(() -> noticeService.get(noticeId), noticeId);
            }
        }

        @Test
        void 조회_권한이_없으면_403이다() {
            //1. 조회 권한이 없는 사용자로 로그인
            loginWithout(Permissions.NOTICE_READ);

            //2. 조회하면 403인지 확인
            assertForbidden(() -> noticeService.get(UUID.randomUUID()), Permissions.NOTICE_READ);
        }
    }

    @Nested
    @DisplayName("공지 작성")
    class Create {

        @Test
        void 공지_관리자가_작성한_전체_공지는_작성_중인_상태로_저장된다() {
            //1. 전체 공지 작성
            NoticeResponse response = noticeService.create(createRequest(null));

            //2. 저장한 공지 꺼내기
            NoticeEntity saved = savedNotice();

            //3. 현재 사용자가 작성한 DRAFT 공지로 저장했는지 확인
            assertThat(saved.getStatus()).isEqualTo(NoticeStatus.DRAFT);
            assertThat(saved.getAuthorId()).isEqualTo(CURRENT_USER_ID);
            assertThat(saved.getClassId()).isNull();
            assertThat(response.getId()).isEqualTo(saved.getId());
            assertThat(response.getStatus()).isEqualTo(NoticeStatus.DRAFT);

            //4. ID와 일시를 채웠고 등록 일시와 수정 일시가 같은지 확인
            assertThat(saved.getId()).isNotNull();
            assertThat(saved.getCreatedAt()).isNotNull();
            assertThat(saved.getUpdatedAt()).isEqualTo(saved.getCreatedAt());
        }

        @Test
        void 공지_관리자는_운영하지_않는_차수에도_공지를_작성한다() {
            //1. 공지 관리자가 운영하지 않는 차수에 작성
            UUID classId = UUID.randomUUID();
            noticeService.create(createRequest(classId));

            //2. 그 차수의 공지로 저장했는지 확인
            assertThat(savedNotice().getClassId()).isEqualTo(classId);
        }

        @Test
        void 운영자는_운영하는_차수에_공지를_작성한다() {
            //1. 운영하는 차수를 준비하고 운영자로 로그인
            UUID classId = operatingClass();
            login(Roles.COURSE_OPERATOR);

            //2. 그 차수에 공지 작성
            noticeService.create(createRequest(classId));

            //3. 그 차수의 공지로 저장했는지 확인
            assertThat(savedNotice().getClassId()).isEqualTo(classId);
        }

        @Test
        void 제목과_본문과_유형과_게시_기간과_고정과_팝업_여부를_저장한다() {
            //1. 모든 항목을 입력한 요청 준비
            NoticeCreateRequest request = createRequest(null);
            request.setTitle("  제목 ");
            request.setType(NoticeType.URGENT);
            request.setPinned(true);
            request.setPopup(true);
            request.setEndAt(END_AT);

            //2. 작성
            noticeService.create(request);

            //3. 입력한 값을 저장했는지 확인
            NoticeEntity saved = savedNotice();
            // 제목의 앞뒤 공백은 제거한다
            assertThat(saved.getTitle()).isEqualTo("제목");
            assertThat(saved.getContent()).isEqualTo("본문");
            assertThat(saved.getType()).isEqualTo(NoticeType.URGENT);
            assertThat(saved.getStartAt()).isEqualTo(START_AT);
            assertThat(saved.getEndAt()).isEqualTo(END_AT);
            assertThat(saved.isPinned()).isTrue();
            assertThat(saved.isPopup()).isTrue();
        }

        @Test
        void 작성은_변경_이력을_남기지_않는다() {
            //1. 작성
            noticeService.create(createRequest(null));

            //2. 이력을 남기지 않았는지 확인
            verify(noticeMapper, never()).insertHistory(any());
        }

        @Test
        void 필수_항목이_누락된_경우_작성할_수_없다() {
            //1. 아무것도 입력하지 않으면 필수 항목이 모두 입력 오류를 반환하는지 확인
            NoticeCreateRequest empty = new NoticeCreateRequest();
            assertInvalid(() -> noticeService.create(empty), "create.request.title", "create.request.content",
                    "create.request.type", "create.request.startAt");

            //2. 제목과 본문이 공백뿐이어도 입력 오류를 반환하는지 확인
            NoticeCreateRequest blank = createRequest(null);
            blank.setTitle(" ");
            blank.setContent(" ");
            assertInvalid(() -> noticeService.create(blank), "create.request.title", "create.request.content");

            //3. 저장하지 않았는지 확인
            verify(noticeMapper, never()).insert(any());
        }

        @Test
        void 제목이나_본문이_길이_제한을_초과하면_작성할_수_없다() {
            //1. 제목이 200자, 본문이 10000자를 초과하면 입력 오류를 반환하는지 확인
            NoticeCreateRequest tooLong = createRequest(null);
            tooLong.setTitle("가".repeat(201));
            tooLong.setContent("가".repeat(10001));
            assertInvalid(() -> noticeService.create(tooLong), "create.request.title", "create.request.content");

            //2. 저장하지 않았는지 확인
            verify(noticeMapper, never()).insert(any());
        }

        @Test
        void 게시_종료가_게시_시작과_같거나_빠르면_작성할_수_없다() {
            //1. 게시 종료가 시작과 같은 요청 준비
            NoticeCreateRequest request = createRequest(null);
            request.setEndAt(START_AT);

            //2. 게시 종료의 입력 오류를 반환하는지 확인
            assertInvalid(() -> noticeService.create(request), "create.request.endAt");

            //3. 저장하지 않았는지 확인
            verify(noticeMapper, never()).insert(any());
        }

        @Test
        void 전체_공지든_운영하는_차수가_아니든_작성할_수_없으면_같은_403이다() {
            //1. 운영자로 로그인
            login(Roles.COURSE_OPERATOR);
            UUID notOperating = UUID.randomUUID();

            //2. 전체 공지와 운영하지 않는 차수의 작성이 모두 403인지 확인
            // 전체 공지는 대상 차수가 없으므로 details에 classId가 없다
            assertCreateForbidden(null, Map.of());
            // 없는 차수도 운영하는 차수가 아니므로 같은 응답이다
            assertCreateForbidden(notOperating, Map.of("classId", notOperating));

            //3. 저장하지 않았는지 확인
            verify(noticeMapper, never()).insert(any());
        }

        @Test
        void 작성_권한이_없으면_입력_오류가_있어도_403이다() {
            //1. 작성 권한이 없는 사용자로 로그인
            loginWithout(Permissions.NOTICE_CREATE);

            //2. 입력이 비어 있어도 입력 오류가 아니라 403인지 확인
            // 권한이 없는 사용자에게는 무엇을 입력해야 하는지 응답하지 않는다
            assertForbidden(() -> noticeService.create(new NoticeCreateRequest()), Permissions.NOTICE_CREATE);
        }

        private void assertCreateForbidden(UUID classId, Map<String, Object> details) {
            assertThatThrownBy(() -> noticeService.create(createRequest(classId))).isInstanceOfSatisfying(ApiException.class, e -> {
                assertThat(e.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                assertThat(e.getCode()).isEqualTo(NoticeErrorCode.NOTICE_CREATE_FORBIDDEN);
                assertThat(e.getDetails()).isEqualTo(details);
            });
        }

        private NoticeCreateRequest createRequest(UUID classId) {
            NoticeCreateRequest request = new NoticeCreateRequest();
            request.setClassId(classId);
            request.setTitle("제목");
            request.setContent("본문");
            request.setType(NoticeType.GENERAL);
            request.setStartAt(START_AT);
            return request;
        }

        private NoticeEntity savedNotice() {
            ArgumentCaptor<NoticeEntity> notice = ArgumentCaptor.forClass(NoticeEntity.class);
            verify(noticeMapper).insert(notice.capture());
            return notice.getValue();
        }
    }

    @Nested
    @DisplayName("공지 수정")
    class Update {

        @Test
        void 제목과_본문과_유형과_게시_기간과_고정과_팝업_여부를_수정한다() {
            //1. 작성 중인 공지와 모든 항목을 변경하는 요청 준비
            NoticeEntity notice = noticeMapper.selectById(notice(NoticeStatus.DRAFT));
            NoticeUpdateRequest request = updateRequest();
            request.setType(NoticeType.URGENT);
            request.setPinned(true);
            request.setPopup(true);
            request.setStartAt(START_AT.plusSeconds(3600));
            request.setEndAt(END_AT);

            //2. 수정
            NoticeResponse response = noticeService.update(notice.getId(), request);

            //3. 변경된 내용을 저장했는지 확인
            verify(noticeMapper).update(notice, NoticeStatus.DRAFT);
            assertThat(notice.getTitle()).isEqualTo("바꾼 제목");
            assertThat(notice.getContent()).isEqualTo("바꾼 본문");
            assertThat(notice.getType()).isEqualTo(NoticeType.URGENT);
            assertThat(notice.getStartAt()).isEqualTo(START_AT.plusSeconds(3600));
            assertThat(notice.getEndAt()).isEqualTo(END_AT);
            assertThat(notice.isPinned()).isTrue();
            assertThat(notice.isPopup()).isTrue();
            assertThat(response.getTitle()).isEqualTo("바꾼 제목");
        }

        @Test
        void 운영자는_운영하는_차수의_공지를_수정한다() {
            //1. 운영하는 차수의 공지를 준비하고 운영자로 로그인
            NoticeEntity notice = noticeMapper.selectById(classNotice(operatingClass()));
            login(Roles.COURSE_OPERATOR);

            //2. 수정하고 저장했는지 확인
            noticeService.update(notice.getId(), updateRequest());
            verify(noticeMapper).update(notice, NoticeStatus.DRAFT);
        }

        @Test
        void 게시된_공지도_게시_상태와_대상을_그대로_둔_채_수정한다() {
            //1. 차수에 게시된 공지 준비
            UUID classId = UUID.randomUUID();
            NoticeEntity notice = noticeMapper.selectById(notice(classId, NoticeStatus.PUBLISHED));

            //2. 수정
            noticeService.update(notice.getId(), updateRequest());

            //3. 내용만 변경되고 상태와 대상은 그대로인지 확인
            verify(noticeMapper).update(notice, NoticeStatus.PUBLISHED);
            assertThat(notice.getTitle()).isEqualTo("바꾼 제목");
            assertThat(notice.getStatus()).isEqualTo(NoticeStatus.PUBLISHED);
            assertThat(notice.getClassId()).isEqualTo(classId);
        }

        @Test
        void 게시된_공지는_요청하면_읽음_기록을_삭제하고_그_사실을_이력에_남긴다() {
            //1. 게시된 공지와 읽음 상태를 초기화하는 요청 준비
            UUID published = notice(NoticeStatus.PUBLISHED);
            NoticeUpdateRequest reset = updateRequest();
            reset.setResetReadStatus(true);

            //2. 수정
            noticeService.update(published, reset);

            //3. 읽음 기록을 삭제했는지 확인
            verify(noticeMapper).deleteReadsByNoticeId(published);

            //4. 이력에 읽음 기록을 삭제했다고 남겼는지 확인
            assertThat(savedHistory().isReadReset()).isTrue();
        }

        @Test
        void 범위_밖의_공지는_조회와_같은_404이다() {
            //1. 운영자가 범위 밖의 공지를 수정하면 404인지 확인
            assertOutOfScopeNotFound(noticeId -> noticeService.update(noticeId, updateRequest()));
        }

        @Test
        void 수정_권한이_없으면_403이다() {
            //1. 수정 권한이 없는 사용자로 로그인
            loginWithout(Permissions.NOTICE_UPDATE);

            //2. 수정하면 403인지 확인
            assertForbidden(() -> noticeService.update(UUID.randomUUID(), updateRequest()), Permissions.NOTICE_UPDATE);
        }

        @Test
        void 보관된_공지는_수정할_수_없다() {
            //1. 보관된 공지 준비
            UUID archived = notice(NoticeStatus.ARCHIVED);

            //2. 수정하면 400인지 확인
            assertRejected(() -> noticeService.update(archived, updateRequest()), CommonErrorCode.COMMON_INVALID_STATE,
                    archived);
        }

        @Test
        void 조회한_뒤_상태가_변경되어_저장되지_않으면_읽음_기록도_이력도_그대로_두고_400이다() {
            //1. 게시된 공지를 준비하고, 저장하면 0행이 되게 설정
            UUID published = notice(NoticeStatus.PUBLISHED);
            when(noticeMapper.update(any(), any())).thenReturn(0);

            //2. 읽음 상태를 초기화하며 수정하면 400인지 확인
            NoticeUpdateRequest reset = updateRequest();
            reset.setResetReadStatus(true);

            assertRejected(() -> noticeService.update(published, reset), CommonErrorCode.COMMON_INVALID_STATE, published);

            //3. 읽음 기록을 삭제하지 않고 이력도 남기지 않았는지 확인
            verify(noticeMapper, never()).deleteReadsByNoticeId(any());
            verify(noticeMapper, never()).insertHistory(any());
        }

        @Test
        void 읽음_기록은_삭제를_요청하지_않으면_그대로_둔다() {
            //1. 게시된 공지를 읽음 기록에 관한 요청 없이 수정
            noticeService.update(notice(NoticeStatus.PUBLISHED), updateRequest());

            //2. 읽음 기록을 삭제하지 않고 이력에도 삭제하지 않았다고 남겼는지 확인
            verify(noticeMapper, never()).deleteReadsByNoticeId(any());
            assertThat(savedHistory().isReadReset()).isFalse();
        }

        @Test
        void 작성_중인_공지는_요청해도_읽음_기록을_삭제하지_않는다() {
            //1. 읽음 상태를 초기화하는 요청 준비
            NoticeUpdateRequest reset = updateRequest();
            reset.setResetReadStatus(true);

            //2. 작성 중인 공지 수정
            noticeService.update(notice(NoticeStatus.DRAFT), reset);

            //3. 읽음 기록을 삭제하지 않고 이력에도 삭제하지 않았다고 남겼는지 확인
            verify(noticeMapper, never()).deleteReadsByNoticeId(any());
            assertThat(savedHistory().isReadReset()).isFalse();
        }

        @Test
        void 필수_항목이_누락된_경우_수정할_수_없다() {
            //1. 작성 중인 공지 준비
            UUID noticeId = notice(NoticeStatus.DRAFT);

            //2. 아무것도 입력하지 않으면 필수 항목이 모두 입력 오류를 반환하는지 확인
            NoticeUpdateRequest empty = new NoticeUpdateRequest();
            assertInvalid(() -> noticeService.update(noticeId, empty), "update.request.title", "update.request.content",
                    "update.request.type", "update.request.startAt");

            //3. 제목과 본문이 공백뿐이어도 입력 오류를 반환하는지 확인
            NoticeUpdateRequest blank = updateRequest();
            blank.setTitle(" ");
            blank.setContent(" ");
            assertInvalid(() -> noticeService.update(noticeId, blank), "update.request.title", "update.request.content");

            //4. 저장하지 않았는지 확인
            verify(noticeMapper, never()).update(any(), any());
        }

        @Test
        void 제목이나_본문이_길이_제한을_초과하면_수정할_수_없다() {
            //1. 작성 중인 공지 준비
            UUID noticeId = notice(NoticeStatus.DRAFT);

            //2. 제목이 200자, 본문이 10000자를 초과하면 입력 오류를 반환하는지 확인
            NoticeUpdateRequest tooLong = updateRequest();
            tooLong.setTitle("가".repeat(201));
            tooLong.setContent("가".repeat(10001));
            assertInvalid(() -> noticeService.update(noticeId, tooLong), "update.request.title", "update.request.content");

            //3. 저장하지 않았는지 확인
            verify(noticeMapper, never()).update(any(), any());
        }

        @Test
        void 게시_종료가_게시_시작과_같거나_빠르면_수정할_수_없다() {
            //1. 게시 종료가 시작과 같은 요청 준비
            UUID noticeId = notice(NoticeStatus.DRAFT);
            NoticeUpdateRequest request = updateRequest();
            request.setEndAt(START_AT);

            //2. 게시 종료의 입력 오류를 반환하는지 확인
            assertInvalid(() -> noticeService.update(noticeId, request), "update.request.endAt");

            //3. 저장하지 않았는지 확인
            verify(noticeMapper, never()).update(any(), any());
        }

        /** 스냅샷은 값을 변경하기 전에 잡아야 하는데, 순서가 뒤바뀌어도 컴파일은 된다. */
        @Test
        void 이력에는_변경_전의_공지가_모든_필드로_남는다() {
            //1. 작성 중인 공지와 값을 변경하는 요청 준비
            UUID noticeId = notice(NoticeStatus.DRAFT);
            NoticeUpdateRequest request = updateRequest();
            request.setType(NoticeType.URGENT);
            request.setPinned(true);
            request.setStartAt(START_AT.plusSeconds(3600));

            //2. 수정
            noticeService.update(noticeId, request);

            //3. 저장한 이력 꺼내기
            NoticeHistoryEntity history = savedHistory();
            assertThat(history.getId()).isNotNull();
            assertThat(history.getCreatedAt()).isNotNull();
            assertThat(history.getAction()).isEqualTo(NoticeHistoryAction.UPDATE);

            //4. 이력에 변경 전의 값이 모든 필드로 있는지 확인
            Map<String, Object> before = JsonUtil.toMap(history.getBeforeData());
            assertThat(before).containsEntry("title", "제목").containsEntry("content", "본문")
                    .containsEntry("type", "GENERAL").containsEntry("pinned", false).containsEntry("popup", false)
                    .containsEntry("status", "DRAFT").containsEntry("classId", null).containsEntry("endAt", null)
                    // 일시는 UTC의 ISO 8601 문자열이다
                    .containsEntry("startAt", "2026-03-01T00:00:00Z")
                    .containsEntry("id", noticeId.toString());
            // 엔티티에 필드를 더하면 스냅샷에도 포함된다
            assertThat(before).containsOnlyKeys("id", "authorId", "classId", "title", "content", "type", "pinned",
                    "popup", "startAt", "endAt", "status", "createdAt", "updatedAt");
        }
    }

    @Nested
    @DisplayName("공지 게시")
    class Publish {

        @Test
        void 작성_중인_공지를_게시하고_이력을_남긴다() {
            //1. 작성 중인 공지 준비
            NoticeEntity draft = noticeMapper.selectById(notice(NoticeStatus.DRAFT));

            //2. 게시
            noticeService.publish(draft.getId());

            //3. 게시 상태로 저장했는지 확인
            assertThat(draft.getStatus()).isEqualTo(NoticeStatus.PUBLISHED);
            verify(noticeMapper).update(draft, NoticeStatus.DRAFT);

            //4. 게시 전의 상태를 이력에 남겼는지 확인
            assertHistory(draft.getId(), NoticeHistoryAction.PUBLISH, "DRAFT");
        }

        @Test
        void 범위_밖의_공지는_조회와_같은_404이다() {
            //1. 운영자가 범위 밖의 공지를 게시하면 404인지 확인
            assertOutOfScopeNotFound(noticeService::publish);
        }

        @Test
        void 게시_권한이_없으면_403이다() {
            //1. 게시 권한이 없는 사용자로 로그인
            loginWithout(Permissions.NOTICE_PUBLISH);

            //2. 게시하면 403인지 확인
            assertForbidden(() -> noticeService.publish(UUID.randomUUID()), Permissions.NOTICE_PUBLISH);
        }

        @Test
        void 이미_게시된_공지는_다시_게시할_수_없다() {
            //1. 게시된 공지 준비
            UUID published = notice(NoticeStatus.PUBLISHED);

            //2. 게시하면 400인지 확인
            assertRejected(() -> noticeService.publish(published), NoticeErrorCode.NOTICE_NOT_DRAFT, published);
        }

        @Test
        void 보관된_공지는_다시_게시할_수_없다() {
            //1. 보관된 공지 준비
            UUID archived = notice(NoticeStatus.ARCHIVED);

            //2. 게시하면 400인지 확인
            assertRejected(() -> noticeService.publish(archived), NoticeErrorCode.NOTICE_NOT_DRAFT, archived);
        }

        @Test
        void 조회한_뒤_상태가_변경되어_저장되지_않으면_이력을_남기지_않고_400이다() {
            //1. 작성 중인 공지를 준비하고, 저장하면 0행이 되게 설정
            UUID draft = notice(NoticeStatus.DRAFT);
            when(noticeMapper.update(any(), any())).thenReturn(0);

            //2. 게시하면 400인지 확인
            assertRejected(() -> noticeService.publish(draft), CommonErrorCode.COMMON_INVALID_STATE, draft);

            //3. 이력을 남기지 않았는지 확인
            verify(noticeMapper, never()).insertHistory(any());
        }
    }

    @Nested
    @DisplayName("공지 보관")
    class Archive {

        @Test
        void 게시된_공지를_보관하고_이력을_남긴다() {
            //1. 게시된 공지 준비
            NoticeEntity published = noticeMapper.selectById(notice(NoticeStatus.PUBLISHED));

            //2. 보관
            noticeService.archive(published.getId());

            //3. 보관 상태로 저장했는지 확인
            assertThat(published.getStatus()).isEqualTo(NoticeStatus.ARCHIVED);
            verify(noticeMapper).update(published, NoticeStatus.PUBLISHED);

            //4. 보관 전의 상태를 이력에 남겼는지 확인
            assertHistory(published.getId(), NoticeHistoryAction.ARCHIVE, "PUBLISHED");
        }

        @Test
        void 보관해도_공지와_읽음_기록은_삭제하지_않는다() {
            //1. 게시된 공지 보관
            noticeService.archive(notice(NoticeStatus.PUBLISHED));

            //2. 공지도 읽음 기록도 삭제하지 않았는지 확인
            verify(noticeMapper, never()).delete(any(), any());
            verify(noticeMapper, never()).deleteReadsByNoticeId(any());
        }

        @Test
        void 범위_밖의_공지는_조회와_같은_404이다() {
            //1. 운영자가 범위 밖의 공지를 보관하면 404인지 확인
            assertOutOfScopeNotFound(noticeService::archive);
        }

        @Test
        void 보관_권한이_없으면_403이다() {
            //1. 보관 권한이 없는 사용자로 로그인
            loginWithout(Permissions.NOTICE_ARCHIVE);

            //2. 보관하면 403인지 확인
            assertForbidden(() -> noticeService.archive(UUID.randomUUID()), Permissions.NOTICE_ARCHIVE);
        }

        @Test
        void 작성_중인_공지도_게시하지_않고_보관할_수_있다() {
            //1. 작성 중인 공지 준비
            NoticeEntity draft = noticeMapper.selectById(notice(NoticeStatus.DRAFT));

            //2. 보관
            noticeService.archive(draft.getId());

            //3. 보관 상태로 저장했는지 확인
            assertThat(draft.getStatus()).isEqualTo(NoticeStatus.ARCHIVED);
            verify(noticeMapper).update(draft, NoticeStatus.DRAFT);
        }

        @Test
        void 이미_보관된_공지는_다시_보관할_수_없다() {
            //1. 보관된 공지 준비
            UUID archived = notice(NoticeStatus.ARCHIVED);

            //2. 다시 보관하면 400인지 확인
            assertRejected(() -> noticeService.archive(archived), NoticeErrorCode.NOTICE_ALREADY_ARCHIVED, archived);
        }

        @Test
        void 조회한_뒤_상태가_변경되어_저장되지_않으면_이력을_남기지_않고_400이다() {
            //1. 작성 중인 공지를 준비하고, 저장하면 0행이 되게 설정
            UUID draft = notice(NoticeStatus.DRAFT);
            when(noticeMapper.update(any(), any())).thenReturn(0);

            //2. 보관하면 400인지 확인
            assertRejected(() -> noticeService.archive(draft), CommonErrorCode.COMMON_INVALID_STATE, draft);

            //3. 이력을 남기지 않았는지 확인
            verify(noticeMapper, never()).insertHistory(any());
        }
    }

    @Nested
    @DisplayName("공지 변경 이력 조회")
    class SearchHistories {

        @Test
        void 언제_누가_어떻게_변경했는지_조회된다() {
            //1. 이력이 있는 공지 준비
            UUID noticeId = notice(NoticeStatus.PUBLISHED);
            NoticeHistoryEntity history = new NoticeHistoryEntity();
            history.setId(UUID.randomUUID());
            history.setNoticeId(noticeId);
            history.setAction(NoticeHistoryAction.UPDATE);
            history.setEditorId(CURRENT_USER_ID);
            history.setEditorName("김관리");
            history.setBeforeData("{\"title\":\"처음 제목\"}");
            history.setReadReset(true);
            history.setCreatedAt(START_AT);
            when(noticeMapper.selectHistoriesByNoticeId(eq(noticeId), any())).thenReturn(List.of(history));
            when(noticeMapper.selectHistoryCountByNoticeId(noticeId)).thenReturn(1L);

            //2. 이력 조회
            PageResponse<NoticeHistoryResponse> response = noticeService.searchHistories(noticeId,
                    new NoticeHistorySearchRequest());

            //3. 변경 일시, 변경자, 변경의 종류와 변경 전의 내용이 응답에 담겼는지 확인
            assertThat(response.getTotalElements()).isEqualTo(1);
            assertThat(response.getItems()).singleElement().satisfies(item -> {
                assertThat(item.getCreatedAt()).isEqualTo(START_AT);
                assertThat(item.getEditorId()).isEqualTo(CURRENT_USER_ID);
                assertThat(item.getEditorName()).isEqualTo("김관리");
                assertThat(item.getAction()).isEqualTo(NoticeHistoryAction.UPDATE);
                assertThat(item.getBeforeData()).containsEntry("title", "처음 제목");
                assertThat(item.isReadReset()).isTrue();
            });
        }

        @Test
        void 페이지_단위로_조회한다() {
            //1. 10건씩 나눈 두 번째 페이지 요청 준비
            UUID noticeId = notice(NoticeStatus.PUBLISHED);
            NoticeHistorySearchRequest request = new NoticeHistorySearchRequest();
            request.setPage(1);
            request.setSize(10);

            //2. 이력 조회
            noticeService.searchHistories(noticeId, request);

            //3. 요청한 페이지를 매퍼에 넘겼는지 확인
            verify(noticeMapper).selectHistoriesByNoticeId(noticeId, PageQuery.of(1, 10));
        }

        @Test
        void 페이지가_허용_범위_밖이면_오류를_반환한다() {
            //1. 페이지 번호가 음수이면 입력 오류를 반환하는지 확인
            NoticeHistorySearchRequest negativePage = new NoticeHistorySearchRequest();
            negativePage.setPage(-1);
            assertInvalid(() -> noticeService.searchHistories(UUID.randomUUID(), negativePage),
                    "searchHistories.request.page");

            //2. 건수가 100을 초과하면 입력 오류를 반환하는지 확인
            NoticeHistorySearchRequest tooMany = new NoticeHistorySearchRequest();
            tooMany.setSize(101);
            assertInvalid(() -> noticeService.searchHistories(UUID.randomUUID(), tooMany), "searchHistories.request.size");
        }

        @Test
        void 범위_밖의_공지는_조회와_같은_404이다() {
            //1. 운영자가 범위 밖의 공지의 이력을 조회하면 404인지 확인
            assertOutOfScopeNotFound(noticeId -> noticeService.searchHistories(noticeId, new NoticeHistorySearchRequest()));
        }

        @Test
        void 조회_권한이_없으면_403이다() {
            //1. 조회 권한이 없는 사용자로 로그인
            loginWithout(Permissions.NOTICE_READ);

            //2. 이력을 조회하면 403인지 확인
            assertForbidden(() -> noticeService.searchHistories(UUID.randomUUID(), new NoticeHistorySearchRequest()), Permissions.NOTICE_READ);
        }
    }

    @Nested
    @DisplayName("공지 삭제")
    class Delete {

        @Test
        void 작성_중인_공지를_이력과_함께_삭제한다() {
            //1. 작성 중인 공지 준비
            UUID draft = notice(NoticeStatus.DRAFT);

            //2. 삭제
            noticeService.delete(draft);

            //3. 이력을 먼저 삭제하고 공지를 삭제했는지 확인
            // 이력이 공지를 외래키로 참조하므로 순서가 뒤바뀌면 삭제할 수 없다
            InOrder order = inOrder(noticeMapper);
            order.verify(noticeMapper).deleteHistoriesByNoticeId(draft);
            order.verify(noticeMapper).delete(draft, NoticeStatus.DRAFT);
        }

        @Test
        void 범위_밖의_공지는_조회와_같은_404이다() {
            //1. 운영자가 범위 밖의 공지를 삭제하면 404인지 확인
            assertOutOfScopeNotFound(noticeService::delete);
        }

        @Test
        void 삭제_권한이_없으면_403이다() {
            //1. 삭제 권한이 없는 사용자로 로그인
            loginWithout(Permissions.NOTICE_DELETE);

            //2. 삭제하면 403인지 확인
            assertForbidden(() -> noticeService.delete(UUID.randomUUID()), Permissions.NOTICE_DELETE);
        }

        @Test
        void 작성_중이_아닌_공지는_삭제할_수_없다() {
            //1. 게시된 공지와 보관된 공지를 삭제하면 400인지 확인
            for (UUID noticeId : List.of(notice(NoticeStatus.PUBLISHED), notice(NoticeStatus.ARCHIVED))) {
                assertRejected(() -> noticeService.delete(noticeId), NoticeErrorCode.NOTICE_NOT_DRAFT, noticeId);
            }

            //2. 공지도 이력도 삭제하지 않았는지 확인
            verify(noticeMapper, never()).delete(any(), any());
            verify(noticeMapper, never()).deleteHistoriesByNoticeId(any());
        }

        @Test
        void 조회한_뒤_상태가_변경되어_삭제하지_못하면_400이다() {
            //1. 작성 중인 공지를 준비하고, 삭제하면 0행이 되게 설정
            UUID draft = notice(NoticeStatus.DRAFT);
            when(noticeMapper.delete(any(), any())).thenReturn(0);

            //2. 삭제하면 400인지 확인
            assertRejected(() -> noticeService.delete(draft), CommonErrorCode.COMMON_INVALID_STATE, draft);
        }
    }

    /** 운영자가 다른 차수의 공지와 전체 공지를 다루려 하면 없는 공지와 같은 404이다. */
    private void assertOutOfScopeNotFound(Consumer<UUID> call) {
        login(Roles.COURSE_OPERATOR);
        for (UUID noticeId : List.of(classNotice(UUID.randomUUID()), classNotice(null))) {
            assertNotFound(() -> call.accept(noticeId), noticeId);
        }
    }

    private static void assertNotFound(ThrowingCallable call, UUID noticeId) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ApiException.class, e -> {
            assertThat(e.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
            assertThat(e.getDetails()).containsEntry("noticeId", noticeId);
        });
    }

    private static void assertRejected(ThrowingCallable call, ErrorCode code, UUID noticeId) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ApiException.class, e -> {
            assertThat(e.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
            assertThat(e.getCode()).isEqualTo(code);
            assertThat(e.getDetails()).containsEntry("noticeId", noticeId);
        });
    }

    private static void assertInvalid(ThrowingCallable call, String... paths) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ConstraintViolationException.class,
                e -> assertThat(e.getConstraintViolations()).extracting(v -> v.getPropertyPath().toString())
                        .containsExactlyInAnyOrder(paths));
    }

    private static void assertForbidden(ThrowingCallable call, String permission) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ApiException.class, e -> {
            assertThat(e.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
            assertThat(e.getCode()).isEqualTo(CommonErrorCode.COMMON_FORBIDDEN);
            assertThat(e.getDetails()).containsEntry("permission", permission);
        });
    }

    /** 현재 사용자가 남긴 이력의 종류와 변경 전의 상태를 확인한다. ID와 기록 일시가 채워졌는지도 함께 확인한다. */
    private void assertHistory(UUID noticeId, NoticeHistoryAction action, String beforeStatus) {
        NoticeHistoryEntity history = savedHistory();
        assertThat(history.getId()).isNotNull();
        assertThat(history.getCreatedAt()).isNotNull();
        assertThat(history.getNoticeId()).isEqualTo(noticeId);
        assertThat(history.getEditorId()).isEqualTo(CURRENT_USER_ID);
        assertThat(history.getAction()).isEqualTo(action);
        assertThat(JsonUtil.toMap(history.getBeforeData())).containsEntry("status", beforeStatus);
    }

    /** 매퍼에 저장한 이력 */
    private NoticeHistoryEntity savedHistory() {
        ArgumentCaptor<NoticeHistoryEntity> history = ArgumentCaptor.forClass(NoticeHistoryEntity.class);
        verify(noticeMapper).insertHistory(history.capture());
        return history.getValue();
    }

    private static NoticeUpdateRequest updateRequest() {
        NoticeUpdateRequest request = new NoticeUpdateRequest();
        request.setTitle("바꾼 제목");
        request.setContent("바꾼 본문");
        request.setType(NoticeType.GENERAL);
        request.setStartAt(START_AT);
        return request;
    }

    /** 현재 사용자가 운영자로 지정된 차수 */
    private UUID operatingClass() {
        UUID classId = UUID.randomUUID();
        when(classChecker.isOperator(classId, CURRENT_USER_ID)).thenReturn(true);
        return classId;
    }

    /** 매퍼가 반환할 전체 공지 */
    private UUID notice(NoticeStatus status) {
        return notice(null, status);
    }

    /** 매퍼가 반환할, 그 차수(null이면 전체)의 작성 중인 공지 */
    private UUID classNotice(UUID classId) {
        return notice(classId, NoticeStatus.DRAFT);
    }

    private UUID notice(UUID classId, NoticeStatus status) {
        NoticeEntity notice = new NoticeEntity();
        notice.setId(UUID.randomUUID());
        notice.setAuthorId(CURRENT_USER_ID);
        notice.setClassId(classId);
        notice.setTitle("제목");
        notice.setContent("본문");
        notice.setType(NoticeType.GENERAL);
        notice.setStatus(status);
        notice.setStartAt(START_AT);
        notice.setCreatedAt(START_AT);
        notice.setUpdatedAt(START_AT);
        when(noticeMapper.selectById(notice.getId())).thenReturn(notice);
        return notice.getId();
    }

    /** 공지 관리의 권한을 모두 가진 사용자로 로그인한다. 역할은 다룰 수 있는 범위만 정한다. */
    private static void login(String role) {
        login(role, PERMISSIONS);
    }

    /** 그 권한만 없는 공지 관리자로 로그인한다. */
    private static void loginWithout(String permission) {
        Set<String> permissions = new HashSet<>(PERMISSIONS);
        permissions.remove(permission);
        login(Roles.NOTICE_MANAGER, permissions);
    }

    private static void login(String role, Set<String> permissions) {
        CurrentUser user = new CurrentUser(CURRENT_USER_ID, "tester", List.of(), Map.of(role, permissions));
        SecurityContextHolder.getContext().setAuthentication(AuthContextLoader.authenticationOf(user));
    }
}
