package com.example.lms.notice.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.boot.test.autoconfigure.MybatisTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.jdbc.core.JdbcTemplate;

import com.example.lms.common.paging.PageQuery;
import com.example.lms.common.util.UuidV7;
import com.example.lms.notice.repository.dto.NoticeEntity;
import com.example.lms.notice.repository.dto.NoticeHistoryAction;
import com.example.lms.notice.repository.dto.NoticeHistoryEntity;
import com.example.lms.notice.repository.dto.NoticeQueryCriteria;
import com.example.lms.notice.repository.dto.NoticeStatus;
import com.example.lms.notice.repository.dto.NoticeType;
import com.example.lms.notice.service.dto.NoticeSort;

/** {@link NoticeMapper}의 SQL을 메서드마다 H2에서 확인한다. 업무 규칙은 {@code NoticeServiceTest}가 확인한다. */
@MybatisTest(properties = { "spring.test.database.replace=none",
        "spring.datasource.url=jdbc:h2:mem:lms-notice-mapper;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1" })
class NoticeMapperTest {

    @SpringBootConfiguration
    @EnableAutoConfiguration
    static class Config {
    }

    private static final Instant BASE = Instant.parse("2026-01-10T00:00:00Z");

    @Autowired
    NoticeMapper noticeMapper;
    @Autowired
    JdbcTemplate jdbc;

    private final UUID currentUserId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        jdbc.execute("SET REFERENTIAL_INTEGRITY FALSE");
    }

    // ---------- insert, selectById ----------

    /** SELECT에서 컬럼을 빠뜨리면 오류 없이 값만 비므로, 모든 필드를 채워 넣고 그대로 조회되는지 확인한다. */
    @Test
    void selectById는_insert로_저장한_모든_필드를_그대로_읽는다() {
        //1. 모든 필드를 채운 공지 저장
        NoticeEntity notice = fullNotice();
        assertThat(noticeMapper.insert(notice)).isEqualTo(1);

        //2. 저장한 값과 같은지 확인
        assertThat(noticeMapper.selectById(notice.getId())).usingRecursiveComparison().isEqualTo(notice);
    }

    @Test
    void selectById는_없는_ID면_null이다() {
        //1. 없는 ID를 조회하면 null인지 확인
        assertThat(noticeMapper.selectById(UUID.randomUUID())).isNull();
    }

    // ---------- selectList, selectCount ----------

    /** SELECT에서 컬럼을 빠뜨리면 오류 없이 값만 비므로, 모든 필드를 채워 넣고 그대로 조회되는지 확인한다. */
    @Test
    void selectList는_저장한_모든_필드를_그대로_읽는다() {
        //1. 모든 필드를 채운 공지 저장
        NoticeEntity notice = fullNotice();
        noticeMapper.insert(notice);

        //2. 목록의 항목이 저장한 값과 같은지 확인
        List<NoticeEntity> selectList = noticeMapper.selectList(criteria(new PageQuery<>(0, 20, NoticeSort.CREATED_AT_DESC)));
        assertThat(selectList)
                .singleElement().usingRecursiveComparison().isEqualTo(notice);
    }

    @Test
    void selectList는_조건이_없으면_모든_공지를_조회한다() {
        //1. 상태와 대상이 다른 공지 저장
        insert("전체", n -> n.setStatus(NoticeStatus.DRAFT));
        insert("차수", n -> n.setClassId(UUID.randomUUID()));
        insert("보관", n -> n.setStatus(NoticeStatus.ARCHIVED));

        //2. 모두 조회되는지 확인
        assertThat(titles(criteria -> { })).containsExactlyInAnyOrder("전체", "차수", "보관");
    }

    @Test
    void selectList는_상태가_같은_공지만_조회한다() {
        //1. 상태마다 공지 저장
        for (NoticeStatus status : NoticeStatus.values()) {
            insert(status.name(), n -> n.setStatus(status));
        }

        //2. 선택한 상태의 공지만 조회되는지 확인
        assertThat(titles(criteria -> criteria.setStatus(NoticeStatus.PUBLISHED))).containsExactly("PUBLISHED");
    }

    @Test
    void selectList는_유형이_같은_공지만_조회한다() {
        //1. 유형마다 공지 저장
        for (NoticeType type : NoticeType.values()) {
            insert(type.name(), n -> n.setType(type));
        }

        //2. 선택한 유형의 공지만 조회되는지 확인
        assertThat(titles(criteria -> criteria.setType(NoticeType.URGENT))).containsExactly("URGENT");
    }

    @Test
    void selectList는_대상_차수가_같은_공지만_조회한다() {
        //1. 두 차수의 공지와 전체 공지 저장
        UUID classId = UUID.randomUUID();
        insert("그 차수", n -> n.setClassId(classId));
        insert("다른 차수", n -> n.setClassId(UUID.randomUUID()));
        insert("전체", n -> n.setClassId(null));

        //2. 선택한 차수의 공지만 조회되는지 확인
        assertThat(titles(criteria -> criteria.setClassId(classId))).containsExactly("그 차수");
    }

    @Test
    void selectList는_앞뒤_공백과_대소문자를_무시하고_제목의_일부로_찾는다() {
        //1. 제목이 다른 공지 저장
        insert("Server 점검", n -> { });
        insert("행사", n -> { });

        //2. 공백과 대소문자가 다른 검색어로 찾는지 확인
        assertThat(titles(criteria -> criteria.setKeyword("  sERVER "))).containsExactly("Server 점검");

        //3. 일치하는 제목이 없으면 빈 목록인지 확인
        assertThat(titles(criteria -> criteria.setKeyword("없는제목"))).isEmpty();
    }

    @Test
    void selectList는_빈_검색어를_적용하지_않는다() {
        //1. 공지 저장
        insert("점검", n -> { });

        //2. 공백뿐인 검색어로도 조회되는지 확인
        assertThat(titles(criteria -> criteria.setKeyword("   "))).containsExactly("점검");
    }

    @Test
    void selectList는_검색어의_퍼센트와_밑줄을_그_문자로_찾는다() {
        //1. 퍼센트나 밑줄이 든 제목과, 그 자리에 다른 문자가 든 제목 저장
        insert("할인 50% 안내", n -> { });
        insert("할인 500 안내", n -> { });
        insert("file_name 규칙", n -> { });
        insert("file-name 규칙", n -> { });

        //2. 퍼센트와 밑줄을 임의의 문자가 아니라 그 문자로 찾는지 확인
        assertThat(titles(criteria -> criteria.setKeyword("50%"))).containsExactly("할인 50% 안내");
        assertThat(titles(criteria -> criteria.setKeyword("file_name"))).containsExactly("file_name 규칙");
    }

    @Test
    void selectList는_게시_시작이_기간의_시작부터_끝_직전까지인_공지만_조회한다() {
        //1. 하루 간격의 기간과 그 경계에서 시작하는 공지 저장
        Instant fromAt = BASE;
        Instant toAt = BASE.plus(1, ChronoUnit.DAYS);
        insert("시작 직전", n -> n.setStartAt(fromAt.minusSeconds(1)));
        insert("시작", n -> n.setStartAt(fromAt));
        insert("끝 직전", n -> n.setStartAt(toAt.minusSeconds(1)));
        insert("끝", n -> n.setStartAt(toAt));

        //2. 시작은 포함하고 끝은 포함하지 않는지 확인
        assertThat(titles(criteria -> {
            criteria.setFromAt(fromAt);
            criteria.setToAt(toAt);
        })).containsExactlyInAnyOrder("시작", "끝 직전");

        //3. 한쪽만 지정하면 그쪽만 적용하는지 확인
        assertThat(titles(criteria -> criteria.setFromAt(fromAt))).containsExactlyInAnyOrder("시작", "끝 직전", "끝");
        assertThat(titles(criteria -> criteria.setToAt(toAt))).containsExactlyInAnyOrder("시작 직전", "시작", "끝 직전");
    }

    @Test
    void selectList는_운영자를_지정하면_운영자로_지정된_차수의_공지만_조회한다() {
        //1. 차수별 담당자와 공지 저장
        UUID kim = UUID.randomUUID();
        UUID lee = UUID.randomUUID();
        UUID park = UUID.randomUUID();
        UUID classA = UUID.randomUUID();
        UUID classB = UUID.randomUUID();
        // 차수 A: 운영자 kim, lee / 강사 park. 차수 B: 운영자 lee / 강사 kim
        insertStaff(classA, kim, "OPERATOR");
        insertStaff(classA, lee, "OPERATOR");
        insertStaff(classA, park, "INSTRUCTOR");
        insertStaff(classB, lee, "OPERATOR");
        insertStaff(classB, kim, "INSTRUCTOR");
        insert("A의 공지", n -> n.setClassId(classA));
        insert("B의 공지", n -> n.setClassId(classB));
        insert("담당자 없는 차수", n -> n.setClassId(UUID.randomUUID()));
        insert("전체", n -> n.setClassId(null));

        //2. 사용자마다 목록에 조회되는 공지 확인
        // 여러 운영자 가운데 한 명이어도 그 차수의 공지가 조회된다
        assertThat(titles(criteria -> criteria.setOperatorId(kim))).containsExactly("A의 공지");
        assertThat(titles(criteria -> criteria.setOperatorId(lee))).containsExactlyInAnyOrder("A의 공지", "B의 공지");
        // 강사로만 지정된 차수의 공지는 조회되지 않는다
        assertThat(titles(criteria -> criteria.setOperatorId(park))).isEmpty();
    }

    @Test
    void selectList는_여러_조건에_모두_일치하는_공지만_조회한다() {
        //1. 상태와 유형의 조합이 다른 공지 저장
        insert("둘 다", n -> {
            n.setStatus(NoticeStatus.PUBLISHED);
            n.setType(NoticeType.URGENT);
        });
        insert("상태만", n -> n.setStatus(NoticeStatus.PUBLISHED));
        insert("유형만", n -> n.setType(NoticeType.URGENT));

        //2. 두 조건에 모두 일치하는 공지만 조회되는지 확인
        assertThat(titles(criteria -> {
            criteria.setStatus(NoticeStatus.PUBLISHED);
            criteria.setType(NoticeType.URGENT);
        })).containsExactly("둘 다");
    }

    @Test
    void selectList는_CREATED_AT_DESC이면_최근에_등록한_공지부터_조회한다() {
        //1. 등록 순서를 섞어 저장
        insertCreatedInOrder("둘째", "셋째", "첫째");

        //2. 등록 일시의 역순인지 확인
        assertThat(titles(criteria -> { })).containsExactly("셋째", "둘째", "첫째");
    }

    /** enum에 정렬을 추가하고 XML에 컬럼을 빠뜨리면 SQL 오류로 드러난다. */
    @Test
    void selectList는_모든_정렬_값을_XML에서_처리한다() {
        //1. 정렬 값마다 조회해 SQL 오류가 없는지 확인
        for (NoticeSort sort : NoticeSort.values()) {
            noticeMapper.selectList(criteria(new PageQuery<>(0, 20, sort)));
        }
    }

    @Test
    void selectList는_페이지만큼_건너뛰고_selectCount는_전체를_센다() {
        //1. 공지 3건 저장
        insertCreatedInOrder("둘째", "셋째", "첫째");

        //2. 2건씩 나눈 두 번째 페이지에 남은 1건만 조회되는지 확인
        NoticeQueryCriteria secondPage = criteria(new PageQuery<>(1, 2, NoticeSort.CREATED_AT_DESC));
        assertThat(noticeMapper.selectList(secondPage)).extracting(NoticeEntity::getTitle).containsExactly("첫째");

        //3. 건수는 페이지와 무관하게 전체인지 확인
        assertThat(noticeMapper.selectCount(secondPage)).isEqualTo(3);
    }

    private void insertCreatedInOrder(String second, String third, String first) {
        insert(second, n -> n.setCreatedAt(BASE.plus(2, ChronoUnit.DAYS)));
        insert(third, n -> n.setCreatedAt(BASE.plus(3, ChronoUnit.DAYS)));
        insert(first, n -> n.setCreatedAt(BASE.plus(1, ChronoUnit.DAYS)));
    }

    /** 조건에 일치하는 공지의 제목. 건수(selectCount)도 같은 조건으로 세는지 함께 확인한다. */
    private List<String> titles(Consumer<NoticeQueryCriteria> conditions) {
        NoticeQueryCriteria criteria = criteria(new PageQuery<>(0, 20, NoticeSort.CREATED_AT_DESC));
        conditions.accept(criteria);
        List<String> titles = noticeMapper.selectList(criteria).stream().map(NoticeEntity::getTitle).toList();
        assertThat(noticeMapper.selectCount(criteria)).isEqualTo(titles.size());
        return titles;
    }

    private static NoticeQueryCriteria criteria(PageQuery<NoticeSort> page) {
        NoticeQueryCriteria criteria = new NoticeQueryCriteria();
        criteria.setPage(page);
        return criteria;
    }

    // ---------- update ----------

    /** SET에서 컬럼을 빠뜨리면 오류 없이 값만 그대로이므로, 모든 필드를 변경하고 확인한다. */
    @Test
    void update는_작성자와_대상과_등록_일시를_제외한_모든_필드를_변경한다() {
        //1. 공지를 저장하고 같은 ID로 모든 필드가 다른 공지 준비
        NoticeEntity notice = insert("처음 제목", n -> n.setClassId(UUID.randomUUID()));
        NoticeEntity changed = fullNotice();
        changed.setId(notice.getId());

        //2. 수정
        assertThat(noticeMapper.update(changed, NoticeStatus.DRAFT)).isEqualTo(1);

        //3. 작성자, 대상, 등록 일시는 그대로이고 나머지는 모두 변경되었는지 확인
        NoticeEntity saved = noticeMapper.selectById(notice.getId());
        assertThat(saved).usingRecursiveComparison().ignoringFields("authorId", "classId", "createdAt")
                .isEqualTo(changed);
        assertThat(saved.getAuthorId()).isEqualTo(notice.getAuthorId());
        assertThat(saved.getClassId()).isEqualTo(notice.getClassId());
        assertThat(saved.getCreatedAt()).isEqualTo(notice.getCreatedAt());
    }

    @Test
    void update는_지금의_상태가_expectedStatus와_다르면_변경하지_않는다() {
        //1. 게시된 공지 저장
        NoticeEntity notice = insert("제목", n -> n.setStatus(NoticeStatus.PUBLISHED));

        //2. 작성 중으로 알고 수정하면 0행인지 확인
        notice.setTitle("바꾼 제목");
        assertThat(noticeMapper.update(notice, NoticeStatus.DRAFT)).isZero();

        //3. 저장된 값이 그대로인지 확인
        assertThat(noticeMapper.selectById(notice.getId()).getTitle()).isEqualTo("제목");
    }

    @Test
    void update는_다른_공지를_변경하지_않는다() {
        //1. 공지 2건 저장
        NoticeEntity notice = insert("제목", n -> { });
        NoticeEntity other = insert("다른 공지", n -> { });

        //2. 한 건만 수정
        notice.setTitle("바꾼 제목");
        noticeMapper.update(notice, NoticeStatus.DRAFT);

        //3. 다른 공지는 그대로인지 확인
        assertThat(noticeMapper.selectById(other.getId()).getTitle()).isEqualTo("다른 공지");
    }

    // ---------- delete ----------

    @Test
    void delete는_그_공지만_삭제한다() {
        //1. 공지 2건 저장
        UUID noticeId = insert("제목", n -> { }).getId();
        UUID other = insert("다른 공지", n -> { }).getId();

        //2. 한 건 삭제
        assertThat(noticeMapper.delete(noticeId, NoticeStatus.DRAFT)).isEqualTo(1);

        //3. 그 공지만 없어졌는지 확인
        assertThat(noticeMapper.selectById(noticeId)).isNull();
        assertThat(noticeMapper.selectById(other)).isNotNull();
    }

    @Test
    void delete는_지금의_상태가_expectedStatus와_다르면_삭제하지_않는다() {
        //1. 게시된 공지 저장
        UUID noticeId = insert("제목", n -> n.setStatus(NoticeStatus.PUBLISHED)).getId();

        //2. 작성 중으로 알고 삭제하면 0행이고 공지가 남는지 확인
        assertThat(noticeMapper.delete(noticeId, NoticeStatus.DRAFT)).isZero();
        assertThat(noticeMapper.selectById(noticeId)).isNotNull();
    }

    // ---------- 읽음 기록 ----------

    @Test
    void deleteReadsByNoticeId는_그_공지의_읽음_기록을_모두_삭제한다() {
        //1. 한 공지에 두 사용자, 다른 공지에 한 사용자의 읽음 기록 저장
        UUID noticeId = UUID.randomUUID();
        UUID other = UUID.randomUUID();
        insertRead(noticeId);
        insertRead(noticeId);
        insertRead(other);

        //2. 한 공지의 읽음 기록 삭제
        assertThat(noticeMapper.deleteReadsByNoticeId(noticeId)).isEqualTo(2);

        //3. 다른 공지의 읽음 기록은 남는지 확인
        assertThat(jdbc.queryForList("SELECT NOTICE_ID FROM NOTICE_READ", UUID.class)).containsExactly(other);
    }

    private void insertRead(UUID noticeId) {
        jdbc.update("INSERT INTO NOTICE_READ (ID, NOTICE_ID, USER_ID, READ_AT) VALUES (?, ?, ?, CURRENT_TIMESTAMP)",
                UUID.randomUUID(), noticeId, UUID.randomUUID());
    }

    // ---------- 변경 이력 ----------

    /** SELECT에서 컬럼을 빠뜨리면 오류 없이 값만 비므로, 모든 필드를 채워 넣고 그대로 조회되는지 확인한다. */
    @Test
    void selectHistoriesByNoticeId는_저장한_모든_필드를_변경자의_이름과_함께_읽는다() {
        //1. 이름이 있는 변경자 준비
        UUID editorId = insertUser("김운영");

        //2. 모든 필드를 채운 이력 저장
        NoticeHistoryEntity history = new NoticeHistoryEntity();
        history.setId(UuidV7.next());
        history.setNoticeId(UUID.randomUUID());
        history.setEditorId(editorId);
        history.setAction(NoticeHistoryAction.UPDATE);
        history.setBeforeData("{}");
        history.setReadReset(true);
        history.setCreatedAt(BASE);
        assertThat(noticeMapper.insertHistory(history)).isEqualTo(1);

        //3. 저장한 값에 변경자의 이름이 더해져 조회되는지 확인
        history.setEditorName("김운영");
        assertThat(histories(history.getNoticeId())).singleElement().usingRecursiveComparison().isEqualTo(history);
    }

    @Test
    void selectHistoriesByNoticeId는_그_공지의_이력만_최근_것부터_페이지_단위로_조회한다() {
        //1. 한 공지에 이력 3건, 다른 공지에 1건 저장
        UUID noticeId = UUID.randomUUID();
        insertHistory(noticeId, BASE.plusSeconds(2));
        insertHistory(noticeId, BASE.plusSeconds(3));
        insertHistory(noticeId, BASE.plusSeconds(1));
        insertHistory(UUID.randomUUID(), BASE.plusSeconds(4));

        //2. 2건씩 나눈 첫 페이지와 두 번째 페이지 확인
        assertThat(noticeMapper.selectHistoriesByNoticeId(noticeId, PageQuery.of(0, 2)))
                .extracting(NoticeHistoryEntity::getCreatedAt)
                .containsExactly(BASE.plusSeconds(3), BASE.plusSeconds(2));
        assertThat(noticeMapper.selectHistoriesByNoticeId(noticeId, PageQuery.of(1, 2)))
                .extracting(NoticeHistoryEntity::getCreatedAt).containsExactly(BASE.plusSeconds(1));

        //3. 건수는 그 공지의 이력 전체인지 확인
        assertThat(noticeMapper.selectHistoryCountByNoticeId(noticeId)).isEqualTo(3);
    }

    @Test
    void deleteHistoriesByNoticeId는_그_공지의_이력만_삭제한다() {
        //1. 두 공지의 이력 저장
        UUID noticeId = UUID.randomUUID();
        UUID other = UUID.randomUUID();
        insertHistory(noticeId, BASE);
        insertHistory(other, BASE);

        //2. 한 공지의 이력 삭제
        assertThat(noticeMapper.deleteHistoriesByNoticeId(noticeId)).isEqualTo(1);

        //3. 그 공지의 이력만 없어졌는지 확인
        assertThat(noticeMapper.selectHistoryCountByNoticeId(noticeId)).isZero();
        assertThat(noticeMapper.selectHistoryCountByNoticeId(other)).isEqualTo(1);
    }

    private List<NoticeHistoryEntity> histories(UUID noticeId) {
        return noticeMapper.selectHistoriesByNoticeId(noticeId, PageQuery.of(0, 20));
    }

    private UUID insertUser(String name) {
        UUID userId = UUID.randomUUID();
        jdbc.update("INSERT INTO USERS (ID, EMAIL, PASSWORD_HASH, NAME) VALUES (?, ?, ?, ?)", userId,
                userId + "@example.com", "-", name);
        return userId;
    }

    /** 이력은 변경자를 조인해 읽으므로 변경자도 함께 저장한다. */
    private void insertHistory(UUID noticeId, Instant createdAt) {
        NoticeHistoryEntity history = new NoticeHistoryEntity();
        history.setId(UuidV7.next());
        history.setNoticeId(noticeId);
        history.setEditorId(insertUser("변경자"));
        history.setAction(NoticeHistoryAction.PUBLISH);
        history.setCreatedAt(createdAt);
        noticeMapper.insertHistory(history);
    }

    /** 모든 필드를 기본값과 다르게 채운 공지. 저장하지는 않는다. */
    private static NoticeEntity fullNotice() {
        NoticeEntity notice = new NoticeEntity();
        notice.setId(UuidV7.next());
        notice.setAuthorId(UUID.randomUUID());
        notice.setClassId(UUID.randomUUID());
        notice.setTitle("모든 필드");
        notice.setContent("모든 필드의 본문");
        notice.setType(NoticeType.URGENT);
        notice.setPinned(true);
        notice.setPopup(true);
        notice.setStartAt(BASE.plus(10, ChronoUnit.DAYS));
        notice.setEndAt(BASE.plus(60, ChronoUnit.DAYS));
        notice.setStatus(NoticeStatus.PUBLISHED);
        notice.setCreatedAt(BASE.plus(1, ChronoUnit.DAYS));
        notice.setUpdatedAt(BASE.plus(2, ChronoUnit.DAYS));
        return notice;
    }

    /** 작성 중인 전체 공지에서 필요한 값만 변경하여 저장한다. */
    private NoticeEntity insert(String title, Consumer<NoticeEntity> values) {
        NoticeEntity notice = new NoticeEntity();
        notice.setId(UuidV7.next());
        notice.setAuthorId(currentUserId);
        notice.setTitle(title);
        notice.setContent("본문");
        notice.setType(NoticeType.GENERAL);
        notice.setStatus(NoticeStatus.DRAFT);
        notice.setStartAt(BASE);
        notice.setCreatedAt(BASE);
        notice.setUpdatedAt(BASE);
        values.accept(notice);
        noticeMapper.insert(notice);
        return notice;
    }

    private void insertStaff(UUID classId, UUID userId, String staffRole) {
        jdbc.update("INSERT INTO CLASS_STAFF (CLASS_ID, USER_ID, STAFF_ROLE) VALUES (?, ?, ?)", classId, userId, staffRole);
    }
}
