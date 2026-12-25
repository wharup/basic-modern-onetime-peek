package com.example.lms.notice.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Timestamp;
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
import com.example.lms.notice.repository.dto.NoticeStatus;
import com.example.lms.notice.repository.dto.NoticeType;
import com.example.lms.notice.repository.dto.PublishedNoticeEntity;
import com.example.lms.notice.repository.dto.PublishedNoticeQueryCriteria;
import com.example.lms.notice.service.dto.PublishedNoticeSort;

/**
 * {@link PublishedNoticeMapper}의 SQL을 메서드마다 H2에서 확인한다. 공지는 {@link NoticeMapper}로 넣는다. 업무 규칙은
 * {@code PublishedNoticeServiceTest}가 확인한다.
 */
@MybatisTest(properties = { "spring.test.database.replace=none",
        "spring.datasource.url=jdbc:h2:mem:lms-published-mapper;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1" })
class PublishedNoticeMapperTest {

    @SpringBootConfiguration
    @EnableAutoConfiguration
    static class Config {
    }

    /** 조회 시각 */
    private static final Instant NOW = Instant.parse("2026-02-10T00:00:00Z");

    @Autowired
    PublishedNoticeMapper publishedNoticeMapper;
    @Autowired
    NoticeMapper noticeMapper;
    @Autowired
    JdbcTemplate jdbc;

    private final UUID currentUserId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        jdbc.execute("SET REFERENTIAL_INTEGRITY FALSE");
    }

    // ---------- 조회할 수 있는 조건(selectList, selectCount, selectVisible) ----------

    @Test
    void 게시_상태인_공지만_조회된다() {
        //1. 상태마다 공지 저장
        for (NoticeStatus status : NoticeStatus.values()) {
            insert(status.name(), n -> n.setStatus(status));
        }

        //2. 게시 상태만 조회되는지 확인
        assertThat(visibleTitles()).containsExactly("PUBLISHED");
    }

    @Test
    void 게시_시작부터_게시_종료_직전까지의_공지만_조회된다() {
        //1. 조회 시각이 게시 기간의 경계에 걸리는 공지 저장
        insert("지금 시작", n -> n.setStartAt(NOW));
        insert("곧 시작", n -> n.setStartAt(NOW.plusSeconds(1)));
        insert("곧 종료", n -> n.setEndAt(NOW.plusSeconds(1)));
        insert("지금 종료", n -> n.setEndAt(NOW));
        insert("종료 없음", n -> n.setEndAt(null));

        //2. 시작 일시는 포함하고 종료 일시는 포함하지 않는지 확인
        assertThat(visibleTitles()).containsExactlyInAnyOrder("지금 시작", "곧 종료", "종료 없음");
    }

    @Test
    void 학습자에게는_전체_공지와_수강_중이거나_수료한_차수의_공지만_조회된다() {
        //1. 수강 상태가 다른 차수마다 공지 저장
        insert("전체", n -> n.setClassId(null));
        insert("수강 중", n -> n.setClassId(enrolledClass(currentUserId, "ENROLLED")));
        insert("수료", n -> n.setClassId(enrolledClass(currentUserId, "COMPLETED")));
        insert("신청만", n -> n.setClassId(enrolledClass(currentUserId, "APPLIED")));
        insert("다른 사용자가 수강", n -> n.setClassId(enrolledClass(UUID.randomUUID(), "ENROLLED")));

        //2. 전체 공지와 수강 중이거나 수료한 차수의 공지만 조회되는지 확인
        assertThat(visibleTitles()).containsExactlyInAnyOrder("전체", "수강 중", "수료");
    }

    @Test
    void 운영자와_강사에게는_전체_공지와_담당하는_차수의_공지만_조회된다() {
        //1. 담당자가 다른 차수마다 공지 저장
        insert("전체", n -> n.setClassId(null));
        insert("운영자로 담당", n -> n.setClassId(staffedClass(currentUserId, "OPERATOR")));
        insert("강사로 담당", n -> n.setClassId(staffedClass(currentUserId, "INSTRUCTOR")));
        insert("다른 사용자가 담당", n -> n.setClassId(staffedClass(UUID.randomUUID(), "OPERATOR")));

        //2. 전체 공지와 담당하는 차수의 공지만 조회되는지 확인
        assertThat(visibleTitles()).containsExactlyInAnyOrder("전체", "운영자로 담당", "강사로 담당");
    }

    /** 저장한 공지 가운데 사용자가 조회할 수 있는 것의 제목. 단건으로도 같은 공지만 조회되는지 함께 확인한다. */
    private List<String> visibleTitles() {
        List<String> titles = titles(criteria -> { });
        List<String> selectedById = jdbc.queryForList("SELECT ID FROM NOTICE", UUID.class).stream()
                .map(id -> publishedNoticeMapper.selectVisible(id, currentUserId, NOW))
                .filter(notice -> notice != null).map(PublishedNoticeEntity::getTitle).toList();
        assertThat(selectedById).containsExactlyInAnyOrderElementsOf(titles);
        return titles;
    }

    // ---------- selectList, selectCount ----------

    @Test
    void selectList는_대상_차수가_같은_공지만_조회한다() {
        //1. 수강 중인 두 차수의 공지와 전체 공지 저장
        UUID classId = enrolledClass(currentUserId, "ENROLLED");
        insert("그 차수", n -> n.setClassId(classId));
        insert("다른 차수", n -> n.setClassId(enrolledClass(currentUserId, "ENROLLED")));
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
    void selectList는_정렬_값대로_조회한다() {
        //1. 게시 시작과 상단 고정이 다른 공지 저장
        insertStartedInOrder();

        //2. 정렬 값마다 순서 확인
        assertThat(sortedTitles(PublishedNoticeSort.PINNED_LATEST)).containsExactly("오래된 고정", "최근", "중간");
        assertThat(sortedTitles(PublishedNoticeSort.LATEST)).containsExactly("최근", "중간", "오래된 고정");
        assertThat(sortedTitles(PublishedNoticeSort.OLDEST)).containsExactly("오래된 고정", "중간", "최근");
    }

    /** enum에 정렬을 추가하고 XML에 컬럼을 빠뜨리면 SQL 오류로 드러난다. */
    @Test
    void selectList는_모든_정렬_값을_XML에서_처리한다() {
        //1. 정렬 값마다 조회해 SQL 오류가 없는지 확인
        for (PublishedNoticeSort sort : PublishedNoticeSort.values()) {
            sortedTitles(sort);
        }
    }

    @Test
    void selectList는_페이지만큼_건너뛰고_selectCount는_전체를_센다() {
        //1. 공지 3건 저장
        insertStartedInOrder();

        //2. 2건씩 나눈 두 번째 페이지에 남은 1건만 조회되는지 확인
        PublishedNoticeQueryCriteria secondPage = criteria(new PageQuery<>(1, 2, PublishedNoticeSort.LATEST));
        assertThat(publishedNoticeMapper.selectList(secondPage)).extracting(PublishedNoticeEntity::getTitle)
                .containsExactly("오래된 고정");

        //3. 건수는 페이지와 무관하게 전체인지 확인
        assertThat(publishedNoticeMapper.selectCount(secondPage)).isEqualTo(3);
    }

    private void insertStartedInOrder() {
        insert("중간", n -> n.setStartAt(NOW.minus(2, ChronoUnit.DAYS)));
        insert("최근", n -> n.setStartAt(NOW.minus(1, ChronoUnit.DAYS)));
        insert("오래된 고정", n -> {
            n.setStartAt(NOW.minus(3, ChronoUnit.DAYS));
            n.setPinned(true);
        });
    }

    private List<String> sortedTitles(PublishedNoticeSort sort) {
        return publishedNoticeMapper.selectList(criteria(new PageQuery<>(0, 20, sort))).stream()
                .map(PublishedNoticeEntity::getTitle).toList();
    }

    // ---------- 조회 결과(selectList, selectVisible) ----------

    /** SELECT에서 컬럼을 빠뜨리면 오류 없이 값만 비므로, 모든 필드를 채워 넣고 그대로 조회되는지 확인한다. */
    @Test
    void selectList와_selectVisible은_모든_필드를_차수의_이름과_읽음_여부와_함께_읽는다() {
        //1. 이름이 있는 수강 중인 차수 준비
        UUID classId = enrolledClass(currentUserId, "ENROLLED");
        jdbc.update("INSERT INTO CLASS (ID, COURSE_ID, COHORT_NAME, TITLE, APPLY_START_AT, APPLY_END_AT, CAPACITY,"
                + " START_DATE, END_DATE) VALUES (?, ?, '1기', '자바 입문', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 10,"
                + " CURRENT_DATE, CURRENT_DATE)", classId, UUID.randomUUID());

        //2. 모든 필드를 채운 공지와 읽음 기록 저장
        NoticeEntity notice = insert("모든 필드", n -> {
            n.setClassId(classId);
            n.setType(NoticeType.URGENT);
            n.setPinned(true);
            n.setPopup(true);
            n.setEndAt(NOW.plus(30, ChronoUnit.DAYS));
        });
        publishedNoticeMapper.insertRead(UUID.randomUUID(), notice.getId(), currentUserId, NOW);

        //3. 단건이 저장한 값과 같고 차수 이름과 읽음 여부가 채워지는지 확인
        PublishedNoticeEntity selected = publishedNoticeMapper.selectVisible(notice.getId(), currentUserId, NOW);
        assertThat(selected).usingRecursiveComparison().ignoringFields("classTitle", "read").isEqualTo(notice);
        assertThat(selected.getClassTitle()).isEqualTo("자바 입문");
        assertThat(selected.isRead()).isTrue();

        //4. 목록도 단건과 같은지 확인
        assertThat(publishedNoticeMapper.selectList(criteria(new PageQuery<>(0, 20, PublishedNoticeSort.LATEST))))
                .singleElement().usingRecursiveComparison().isEqualTo(selected);
    }

    @Test
    void selectList와_selectVisible의_읽음_여부는_조회하는_사용자의_기록만으로_판단한다() {
        //1. 다른 사용자만 읽은 공지 저장
        UUID noticeId = insert("제목", n -> { }).getId();
        publishedNoticeMapper.insertRead(UUID.randomUUID(), noticeId, UUID.randomUUID(), NOW);

        //2. 단건과 목록 모두 읽지 않음인지 확인
        assertThat(publishedNoticeMapper.selectVisible(noticeId, currentUserId, NOW).isRead()).isFalse();
        assertThat(publishedNoticeMapper.selectList(criteria(new PageQuery<>(0, 20, PublishedNoticeSort.LATEST))))
                .singleElement().extracting(PublishedNoticeEntity::isRead).isEqualTo(false);
    }

    // ---------- insertRead ----------

    @Test
    void insertRead는_읽은_일시와_함께_저장한다() {
        //1. 읽음 기록 저장
        UUID noticeId = UUID.randomUUID();
        assertThat(publishedNoticeMapper.insertRead(UUID.randomUUID(), noticeId, currentUserId, NOW)).isEqualTo(1);

        //2. 그 사용자의 기록에 넘긴 읽은 일시가 저장되었는지 확인
        assertThat(jdbc.queryForObject("SELECT READ_AT FROM NOTICE_READ WHERE NOTICE_ID = ? AND USER_ID = ?",
                Timestamp.class, noticeId, currentUserId)).isEqualTo(Timestamp.from(NOW));
    }

    @Test
    void insertRead는_공지와_사용자가_같은_기록이_있으면_오류_없이_넣지_않는다() {
        //1. 읽음 기록 저장
        UUID noticeId = UUID.randomUUID();
        publishedNoticeMapper.insertRead(UUID.randomUUID(), noticeId, currentUserId, NOW);

        //2. 같은 사용자의 두 번째 읽음은 0행인지 확인
        assertThat(publishedNoticeMapper.insertRead(UUID.randomUUID(), noticeId, currentUserId, NOW)).isZero();

        //3. 다른 사용자의 읽음 기록은 별도로 남는지 확인
        assertThat(publishedNoticeMapper.insertRead(UUID.randomUUID(), noticeId, UUID.randomUUID(), NOW)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM NOTICE_READ WHERE NOTICE_ID = ?", Long.class, noticeId))
                .isEqualTo(2);
    }

    /** 조건에 일치하는 공지의 제목. 건수(selectCount)도 같은 조건으로 세는지 함께 확인한다. */
    private List<String> titles(Consumer<PublishedNoticeQueryCriteria> conditions) {
        PublishedNoticeQueryCriteria criteria = criteria(new PageQuery<>(0, 20, PublishedNoticeSort.LATEST));
        conditions.accept(criteria);
        List<String> titles = publishedNoticeMapper.selectList(criteria).stream().map(PublishedNoticeEntity::getTitle)
                .toList();
        assertThat(publishedNoticeMapper.selectCount(criteria)).isEqualTo(titles.size());
        return titles;
    }

    /** 현재 사용자가 {@link #NOW}에 조회하는 조건 */
    private PublishedNoticeQueryCriteria criteria(PageQuery<PublishedNoticeSort> page) {
        PublishedNoticeQueryCriteria criteria = new PublishedNoticeQueryCriteria();
        criteria.setUserId(currentUserId);
        criteria.setNow(NOW);
        criteria.setPage(page);
        return criteria;
    }

    /** 그 사용자의 수강 상태가 정해진 차수 */
    private UUID enrolledClass(UUID userId, String status) {
        UUID classId = UUID.randomUUID();
        jdbc.update("INSERT INTO ENROLLMENT (ID, USER_ID, CLASS_ID, STATUS) VALUES (?, ?, ?, ?)", UUID.randomUUID(),
                userId, classId, status);
        return classId;
    }

    /** 그 사용자가 담당자로 지정된 차수 */
    private UUID staffedClass(UUID userId, String staffRole) {
        UUID classId = UUID.randomUUID();
        jdbc.update("INSERT INTO CLASS_STAFF (CLASS_ID, USER_ID, STAFF_ROLE) VALUES (?, ?, ?)", classId, userId,
                staffRole);
        return classId;
    }

    /** 현재 게시 중인 전체 공지에서 필요한 값만 변경하여 저장한다. */
    private NoticeEntity insert(String title, Consumer<NoticeEntity> values) {
        NoticeEntity notice = new NoticeEntity();
        notice.setId(UuidV7.next());
        notice.setAuthorId(UUID.randomUUID());
        notice.setTitle(title);
        notice.setContent("본문");
        notice.setType(NoticeType.GENERAL);
        notice.setStatus(NoticeStatus.PUBLISHED);
        notice.setStartAt(NOW.minus(10, ChronoUnit.DAYS));
        notice.setCreatedAt(NOW.minus(20, ChronoUnit.DAYS));
        notice.setUpdatedAt(NOW.minus(20, ChronoUnit.DAYS));
        values.accept(notice);
        noticeMapper.insert(notice);
        return notice;
    }
}
