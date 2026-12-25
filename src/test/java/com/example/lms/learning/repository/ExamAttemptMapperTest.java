package com.example.lms.learning.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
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
import com.example.lms.learning.repository.dto.AttemptStatus;
import com.example.lms.learning.repository.dto.ExamAttemptEntity;
import com.example.lms.learning.repository.dto.ExamAttemptOverviewEntity;
import com.example.lms.learning.repository.dto.ExamAttemptQueryCriteria;
import com.example.lms.learning.service.dto.ExamAttemptSort;

/** {@link ExamAttemptMapper}의 SQL을 H2에서 확인한다. 업무 규칙은 {@code ExamAttemptServiceTest}가 확인한다. */
@MybatisTest(properties = { "spring.test.database.replace=none",
        "spring.datasource.url=jdbc:h2:mem:lms-exam-attempt-mapper;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1" })
class ExamAttemptMapperTest {

    @SpringBootConfiguration
    @EnableAutoConfiguration
    static class Config {
    }

    @Autowired
    ExamAttemptMapper attemptMapper;
    @Autowired
    JdbcTemplate jdbc;

    private static final Instant BASE = Instant.parse("2026-03-01T00:00:00Z");

    private final UUID examId = UUID.randomUUID();
    private final UUID otherExamId = UUID.randomUUID();
    private final UUID kimUserId = UUID.randomUUID();
    private UUID kim;
    private UUID lee;

    @BeforeEach
    void setUp() {
        jdbc.execute("SET REFERENTIAL_INTEGRITY FALSE");
        kim = insertEnrollment(kimUserId, "Kim 학습");
        lee = insertEnrollment(UUID.randomUUID(), "이학습");
    }

    // ---------- insert, selectById ----------

    /** SELECT에서 컬럼을 빠뜨리면 오류 없이 값만 비므로, 모든 필드를 채워 넣고 그대로 조회되는지 확인한다. */
    @Test
    void 응시의_조회는_insert로_저장한_모든_필드를_그대로_읽는다() {
        //1. 모든 필드를 채운 응시 저장
        ExamAttemptEntity attempt = fullAttempt();
        assertThat(attemptMapper.insert(attempt)).isEqualTo(1);

        //2. 저장한 값과 같은지 확인
        assertThat(attemptMapper.selectById(attempt.getId())).usingRecursiveComparison().isEqualTo(attempt);
        assertThat(attemptMapper.selectByIdForUpdate(attempt.getId())).usingRecursiveComparison().isEqualTo(attempt);
        assertThat(attemptMapper.selectListByEnrollmentId(kim)).usingRecursiveFieldByFieldElementComparator()
                .containsExactly(attempt);
        assertThat(attemptMapper.selectListByExamIdAndEnrollmentId(examId, kim))
                .usingRecursiveFieldByFieldElementComparator().containsExactly(attempt);

        //3. 없는 ID는 null인지 확인
        assertThat(attemptMapper.selectById(UUID.randomUUID())).isNull();
        assertThat(attemptMapper.selectByIdForUpdate(UUID.randomUUID())).isNull();
        assertThat(attemptMapper.selectOverviewById(UUID.randomUUID())).isNull();
    }

    @Test
    void selectOverviewById와_selectList는_모든_필드를_응시자와_함께_읽는다() {
        //1. 모든 필드를 채운 응시 저장
        ExamAttemptEntity attempt = fullAttempt();
        attemptMapper.insert(attempt);

        //2. 단건과 목록이 응시의 값과 응시자의 ID, 이름을 읽는지 확인
        for (ExamAttemptOverviewEntity overview : List.of(attemptMapper.selectOverviewById(attempt.getId()),
                attemptMapper.selectList(criteria(ExamAttemptSort.SUBMITTED_AT_DESC)).get(0))) {
            assertThat(overview).usingRecursiveComparison().ignoringFields("userId", "userName").isEqualTo(attempt);
            assertThat(overview.getUserId()).isEqualTo(kimUserId);
            assertThat(overview.getUserName()).isEqualTo("Kim 학습");
        }
    }

    // ---------- update ----------

    @Test
    void update는_상태와_그에_딸린_값을_변경하고_회차와_시작과_종료_일시는_변경하지_않는다() {
        //1. 진행 중인 응시 둘 저장
        ExamAttemptEntity before = insert(kim, 1, a -> { });
        ExamAttemptEntity other = insert(lee, 1, a -> { });

        //2. 모든 필드를 변경하여 저장
        ExamAttemptEntity after = fullAttempt();
        after.setId(before.getId());
        after.setExamId(otherExamId);
        after.setEnrollmentId(lee);
        assertThat(attemptMapper.update(after, AttemptStatus.IN_PROGRESS)).isEqualTo(1);

        //3. 변경하지 않는 컬럼을 뺀 모든 값이 저장되었는지 확인
        String[] notUpdated = { "examId", "enrollmentId", "attemptNo", "startedAt", "expiresAt" };
        ExamAttemptEntity saved = attemptMapper.selectById(before.getId());
        assertThat(saved).usingRecursiveComparison().ignoringFields(notUpdated).isEqualTo(after);
        assertThat(saved).usingRecursiveComparison().comparingOnlyFields(notUpdated).isEqualTo(before);

        //4. 다른 응시는 그대로인지 확인
        assertThat(attemptMapper.selectById(other.getId())).usingRecursiveComparison().isEqualTo(other);
    }

    @Test
    void update는_조회했을_때의_상태와_다르면_한_행도_변경하지_않는다() {
        //1. 진행 중으로 조회한 뒤 제출된 응시 준비
        ExamAttemptEntity attempt = insert(kim, 1, a -> a.setStatus(AttemptStatus.SUBMITTED));

        //2. 진행 중을 기준으로 저장하면 0행이고 상태가 그대로인지 확인
        attempt.setStatus(AttemptStatus.GRADED);
        assertThat(attemptMapper.update(attempt, AttemptStatus.IN_PROGRESS)).isZero();
        assertThat(attemptMapper.selectById(attempt.getId()).getStatus()).isEqualTo(AttemptStatus.SUBMITTED);
    }

    // ---------- selectListByEnrollmentId, selectListByExamIdAndEnrollmentId ----------

    @Test
    void 수강_건의_응시는_시험마다_회차_순서로_읽는다() {
        //1. 두 시험의 응시를 회차와 다른 순서로 저장하고 다른 수강 건의 응시도 저장
        ExamAttemptEntity second = insert(kim, 2, a -> { });
        ExamAttemptEntity first = insert(kim, 1, a -> { });
        ExamAttemptEntity otherExam = insert(kim, 1, a -> a.setExamId(otherExamId));
        insert(lee, 1, a -> { });

        //2. 시험 하나의 응시는 그 시험의 것만 회차 순서인지 확인
        assertThat(attemptMapper.selectListByExamIdAndEnrollmentId(examId, kim)).extracting(ExamAttemptEntity::getId)
                .containsExactly(first.getId(), second.getId());

        //3. 모든 시험의 응시는 그 수강 건의 것만 조회되고 시험 안에서 회차 순서인지 확인
        assertThat(attemptMapper.selectListByEnrollmentId(kim)).extracting(ExamAttemptEntity::getId)
                .containsExactlyInAnyOrder(first.getId(), second.getId(), otherExam.getId())
                .containsSubsequence(first.getId(), second.getId());
    }

    // ---------- selectList, selectCount ----------

    @Test
    void selectList는_그_시험의_응시만_조회한다() {
        //1. 다른 시험의 응시 저장
        ExamAttemptEntity attempt = insert(kim, 1, a -> { });
        insert(kim, 1, a -> a.setExamId(otherExamId));

        //2. 그 시험의 응시만 조회되는지 확인
        assertThat(ids(criteria -> { })).containsExactly(attempt.getId());
    }

    @Test
    void selectList는_상태가_같은_응시만_조회한다() {
        //1. 상태마다 응시를 저장하고 상태별로 조회되는지 확인
        int attemptNo = 1;
        for (AttemptStatus status : AttemptStatus.values()) {
            ExamAttemptEntity attempt = insert(kim, attemptNo++, a -> a.setStatus(status));
            assertThat(ids(criteria -> criteria.setStatus(status))).as(status.name())
                    .containsExactly(attempt.getId());
        }
    }

    @Test
    void selectList는_앞뒤_공백과_대소문자를_무시하고_응시자의_이름으로_찾는다() {
        //1. 두 사람의 응시 저장
        ExamAttemptEntity kims = insert(kim, 1, a -> { });
        ExamAttemptEntity lees = insert(lee, 1, a -> { });

        //2. 이름의 일부로 조회되고, 일치하지 않으면 비어 있는지 확인
        assertThat(ids(criteria -> criteria.setKeyword(" kIM "))).containsExactly(kims.getId());
        assertThat(ids(criteria -> criteria.setKeyword("학습"))).containsExactlyInAnyOrder(kims.getId(), lees.getId());
        assertThat(ids(criteria -> criteria.setKeyword("박"))).isEmpty();

        //3. 공백뿐인 검색어는 적용하지 않는지 확인
        assertThat(ids(criteria -> criteria.setKeyword(" "))).hasSize(2);
    }

    @Test
    void selectList는_검색어의_퍼센트와_밑줄을_그_문자로_찾는다() {
        //1. 퍼센트나 밑줄이 든 이름과, 그 자리에 다른 문자가 든 이름의 응시 저장
        ExamAttemptEntity percent = insert(insertEnrollment(UUID.randomUUID(), "수강생50%"), 1, a -> { });
        insert(insertEnrollment(UUID.randomUUID(), "수강생500"), 1, a -> { });
        ExamAttemptEntity underscore = insert(insertEnrollment(UUID.randomUUID(), "user_name"), 1, a -> { });
        insert(insertEnrollment(UUID.randomUUID(), "user-name"), 1, a -> { });

        //2. 퍼센트와 밑줄을 임의의 문자가 아니라 그 문자로 찾는지 확인
        assertThat(ids(criteria -> criteria.setKeyword("50%"))).containsExactly(percent.getId());
        assertThat(ids(criteria -> criteria.setKeyword("r_n"))).containsExactly(underscore.getId());
    }

    @Test
    void selectList는_제출_일시와_점수의_순서대로_조회한다() {
        //1. 제출 일시와 점수의 순서가 다른 응시 둘과 제출하지 않은 응시 저장
        ExamAttemptEntity early = insert(kim, 1, a -> submitted(a, 1, 90));
        ExamAttemptEntity late = insert(kim, 2, a -> submitted(a, 2, 50));
        ExamAttemptEntity running = insert(kim, 3, a -> { });

        //2. 정렬 값대로인지 확인. 값이 없는 응시는 내림차순에서 먼저, 오름차순에서 나중이다
        assertThat(sorted(ExamAttemptSort.SUBMITTED_AT_DESC))
                .containsExactly(running.getId(), late.getId(), early.getId());
        assertThat(sorted(ExamAttemptSort.SUBMITTED_AT_ASC))
                .containsExactly(early.getId(), late.getId(), running.getId());
        assertThat(sorted(ExamAttemptSort.SCORE_DESC)).containsExactly(running.getId(), early.getId(), late.getId());
        assertThat(sorted(ExamAttemptSort.SCORE_ASC)).containsExactly(late.getId(), early.getId(), running.getId());
    }

    @Test
    void selectList는_모든_정렬_값을_XML에서_처리한다() {
        //1. 정렬 enum의 모든 값으로 조회하면 SQL 오류가 없는지 확인
        insert(kim, 1, a -> { });
        for (ExamAttemptSort sort : ExamAttemptSort.values()) {
            assertThat(sorted(sort)).as(sort.name()).hasSize(1);
        }
    }

    @Test
    void selectList는_페이지만큼_건너뛰고_selectCount는_전체를_센다() {
        //1. 제출 일시가 다른 응시 셋 저장
        insert(kim, 1, a -> submitted(a, 1, 50));
        insert(kim, 2, a -> submitted(a, 2, 50));
        ExamAttemptEntity last = insert(kim, 3, a -> submitted(a, 3, 50));

        //2. 두 건씩 둘째 페이지에 마지막 한 건이 있고 전체 건수는 3인지 확인
        ExamAttemptQueryCriteria criteria = criteria(ExamAttemptSort.SUBMITTED_AT_ASC);
        criteria.setPage(new PageQuery<>(1, 2, ExamAttemptSort.SUBMITTED_AT_ASC));
        assertThat(attemptMapper.selectList(criteria)).extracting(ExamAttemptOverviewEntity::getId)
                .containsExactly(last.getId());
        assertThat(attemptMapper.selectCount(criteria)).isEqualTo(3);
    }

    // ---------- selectExpiredIds, existsByExamId ----------

    @Test
    void selectExpiredIds는_종료_시각이_지난_진행_중인_응시만_종료_시각이_빠른_순서로_조회한다() {
        //1. 종료 시각이 지난 응시 둘, 지금과 같은 응시, 이미 제출한 응시 저장
        ExamAttemptEntity late = insert(kim, 1, a -> a.setExpiresAt(BASE.minusSeconds(1)));
        ExamAttemptEntity early = insert(kim, 2, a -> a.setExpiresAt(BASE.minusSeconds(2)));
        insert(kim, 3, a -> a.setExpiresAt(BASE));
        insert(kim, 4, a -> submitted(a, 1, 50));

        //2. 지난 것만 종료 시각이 빠른 순서인지 확인
        assertThat(attemptMapper.selectExpiredIds(BASE)).containsExactly(early.getId(), late.getId());
    }

    @Test
    void existsByExamId는_진행_중인_응시만_있어도_응시_기록이_있는_것이다() {
        //1. 진행 중인 응시가 있는 시험과 응시가 없는 시험 확인
        insert(kim, 1, a -> { });
        assertThat(attemptMapper.existsByExamId(examId)).isTrue();
        assertThat(attemptMapper.existsByExamId(otherExamId)).isFalse();
    }

    /** 조건에 일치하는 응시의 ID. 건수(selectCount)도 같은 조건으로 세는지 함께 확인한다. */
    private List<UUID> ids(Consumer<ExamAttemptQueryCriteria> conditions) {
        ExamAttemptQueryCriteria criteria = criteria(ExamAttemptSort.SUBMITTED_AT_DESC);
        conditions.accept(criteria);
        List<UUID> ids = attemptMapper.selectList(criteria).stream().map(ExamAttemptOverviewEntity::getId).toList();
        assertThat(attemptMapper.selectCount(criteria)).isEqualTo(ids.size());
        return ids;
    }

    private List<UUID> sorted(ExamAttemptSort sort) {
        return attemptMapper.selectList(criteria(sort)).stream().map(ExamAttemptOverviewEntity::getId).toList();
    }

    private ExamAttemptQueryCriteria criteria(ExamAttemptSort sort) {
        ExamAttemptQueryCriteria criteria = new ExamAttemptQueryCriteria();
        criteria.setExamId(examId);
        criteria.setPage(new PageQuery<>(0, 20, sort));
        return criteria;
    }

    private static void submitted(ExamAttemptEntity attempt, int second, int score) {
        attempt.setStatus(AttemptStatus.GRADED);
        attempt.setSubmittedAt(BASE.plusSeconds(second));
        attempt.setScore(score);
        attempt.setExpiresAt(BASE.minusSeconds(3));
    }

    /** 모든 필드를 기본값과 다르게 채운 응시. 저장하지 않은 상태로 반환한다. */
    private ExamAttemptEntity fullAttempt() {
        ExamAttemptEntity attempt = new ExamAttemptEntity();
        attempt.setId(UuidV7.next());
        attempt.setExamId(examId);
        attempt.setEnrollmentId(kim);
        attempt.setAttemptNo(7);
        attempt.setScore(85);
        attempt.setPassed(true);
        attempt.setStatus(AttemptStatus.GRADED);
        attempt.setStartedAt(BASE.plusSeconds(10));
        attempt.setExpiresAt(BASE.plusSeconds(20));
        attempt.setSubmittedAt(BASE.plusSeconds(30));
        attempt.setUpdatedAt(BASE.plusSeconds(40));
        return attempt;
    }

    /** 진행 중인 응시에서 필요한 값만 변경하여 저장한다. */
    private ExamAttemptEntity insert(UUID enrollmentId, int attemptNo, Consumer<ExamAttemptEntity> values) {
        ExamAttemptEntity attempt = new ExamAttemptEntity();
        attempt.setId(UuidV7.next());
        attempt.setExamId(examId);
        attempt.setEnrollmentId(enrollmentId);
        attempt.setAttemptNo(attemptNo);
        attempt.setStatus(AttemptStatus.IN_PROGRESS);
        attempt.setStartedAt(BASE.minusSeconds(60));
        attempt.setExpiresAt(BASE.plusSeconds(60));
        attempt.setUpdatedAt(BASE);
        values.accept(attempt);
        attemptMapper.insert(attempt);
        return attempt;
    }

    private UUID insertEnrollment(UUID userId, String name) {
        jdbc.update("INSERT INTO USERS (ID, EMAIL, PASSWORD_HASH, NAME) VALUES (?, ?, '-', ?)", userId,
                userId + "@example.com", name);
        UUID enrollmentId = UUID.randomUUID();
        jdbc.update("INSERT INTO ENROLLMENT (ID, USER_ID, CLASS_ID, STATUS) VALUES (?, ?, ?, 'ENROLLED')", enrollmentId,
                userId, UUID.randomUUID());
        return enrollmentId;
    }
}
