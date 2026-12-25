package com.example.lms.learning.repository;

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
import com.example.lms.learning.repository.dto.SubmissionEntity;
import com.example.lms.learning.repository.dto.SubmissionHistoryEntity;
import com.example.lms.learning.repository.dto.SubmissionOverviewEntity;
import com.example.lms.learning.repository.dto.SubmissionQueryCriteria;
import com.example.lms.learning.repository.dto.SubmissionStatus;
import com.example.lms.learning.service.dto.SubmissionSort;

/** {@link SubmissionMapper}의 SQL을 메서드마다 H2에서 확인한다. 업무 규칙은 {@code SubmissionServiceTest}가 확인한다. */
@MybatisTest(properties = { "spring.test.database.replace=none",
        "spring.datasource.url=jdbc:h2:mem:lms-submission-mapper;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1" })
class SubmissionMapperTest {

    @SpringBootConfiguration
    @EnableAutoConfiguration
    static class Config {
    }

    private static final Instant BASE = Instant.parse("2026-01-10T00:00:00Z");

    @Autowired
    SubmissionMapper submissionMapper;
    @Autowired
    JdbcTemplate jdbc;

    private final UUID classId = UUID.randomUUID();
    private UUID assignmentId;

    @BeforeEach
    void setUp() {
        jdbc.execute("SET REFERENTIAL_INTEGRITY FALSE");
        assignmentId = insertAssignment();
    }

    // ---------- insert, selectById ----------

    /** SELECT에서 컬럼을 빠뜨리면 오류 없이 값만 비므로, 모든 필드를 채워 넣고 그대로 조회되는지 확인한다. */
    @Test
    void selectById는_insert로_저장한_모든_필드를_차수와_제출자의_이름과_함께_읽는다() {
        //1. 모든 필드를 채운 제출물 저장
        SubmissionEntity submission = fullSubmission(insertEnrollment("김학습"));
        assertThat(submissionMapper.insert(submission)).isEqualTo(1);

        //2. 저장한 값에 과제의 차수와 제출자의 이름이 더해져 조회되는지 확인
        submission.setClassId(classId);
        submission.setUserName("김학습");
        assertThat(submissionMapper.selectById(submission.getId())).usingRecursiveComparison().isEqualTo(submission);
    }

    @Test
    void selectById는_없는_ID면_null이다() {
        //1. 없는 ID를 조회하면 null인지 확인
        assertThat(submissionMapper.selectById(UUID.randomUUID())).isNull();
    }

    @Test
    void insert는_같은_수강_건이_같은_과제를_이미_제출했으면_저장하지_않는다() {
        //1. 같은 과제와 수강 건으로 다시 저장하면 0을 반환하고 기존 값이 그대로인지 확인
        SubmissionEntity first = insert("김학습", s -> s.setContent("처음"));
        SubmissionEntity second = submission(first.getEnrollmentId());
        second.setContent("다시");
        assertThat(submissionMapper.insert(second)).isZero();
        assertThat(submissionMapper.selectById(first.getId()).getContent()).isEqualTo("처음");
        assertThat(submissionMapper.selectById(second.getId())).isNull();

        //2. 다른 과제와 다른 수강 건은 저장되는지 확인
        SubmissionEntity otherAssignment = submission(first.getEnrollmentId());
        otherAssignment.setAssignmentId(insertAssignment());
        assertThat(submissionMapper.insert(otherAssignment)).isEqualTo(1);
        assertThat(submissionMapper.insert(submission(insertEnrollment("이학습")))).isEqualTo(1);
    }

    // ---------- selectList, selectCount ----------

    /** SELECT에서 컬럼을 빠뜨리면 오류 없이 값만 비므로, 모든 필드를 채워 넣고 그대로 조회되는지 확인한다. */
    @Test
    void selectList는_저장한_모든_필드를_제출자의_이름과_함께_읽는다() {
        //1. 모든 필드를 채운 제출물 저장
        SubmissionEntity submission = fullSubmission(insertEnrollment("김학습"));
        submissionMapper.insert(submission);

        //2. 목록의 항목이 저장한 값과 같은지 확인
        SubmissionOverviewEntity expected = new SubmissionOverviewEntity();
        expected.setId(submission.getId());
        expected.setEnrollmentId(submission.getEnrollmentId());
        expected.setUserName("김학습");
        expected.setStatus(submission.getStatus());
        expected.setScore(submission.getScore());
        expected.setVersionNo(submission.getVersionNo());
        expected.setSubmittedAt(submission.getSubmittedAt());
        expected.setGradedAt(submission.getGradedAt());
        expected.setFileName(submission.getFileName());
        assertThat(submissionMapper.selectList(criteria(new PageQuery<>(0, 20, SubmissionSort.SUBMITTED_AT_DESC))))
                .singleElement().usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void selectList는_그_과제의_제출물만_조회한다() {
        //1. 다른 과제의 제출물이 제외되는지 확인
        insert("김학습", s -> { });
        UUID otherAssignmentId = insertAssignment();
        insert("이학습", s -> s.setAssignmentId(otherAssignmentId));
        assertThat(names(criteria -> { })).containsExactly("김학습");
    }

    @Test
    void selectList는_상태가_같은_제출물만_조회한다() {
        //1. 상태마다 제출물 저장
        for (SubmissionStatus status : SubmissionStatus.values()) {
            insert(status.name(), s -> s.setStatus(status));
        }

        //2. 선택한 상태의 제출물만 조회되는지 확인
        for (SubmissionStatus status : SubmissionStatus.values()) {
            assertThat(names(criteria -> criteria.setStatus(status))).containsExactly(status.name());
        }
    }

    @Test
    void selectList는_앞뒤_공백과_대소문자를_무시하고_제출자의_이름의_일부로_찾는다() {
        //1. 이름이 다른 제출자의 제출물 저장
        insert("Kim Learner", s -> { });
        insert("이학습", s -> { });

        //2. 이름의 일부로 조회되는지 확인
        assertThat(names(criteria -> criteria.setKeyword("  LEARN "))).containsExactly("Kim Learner");
        assertThat(names(criteria -> criteria.setKeyword("학습"))).containsExactly("이학습");
        assertThat(names(criteria -> criteria.setKeyword("없는 이름"))).isEmpty();

        //3. 공백뿐이면 검색 조건을 적용하지 않는지 확인
        assertThat(names(criteria -> criteria.setKeyword("  "))).hasSize(2);
    }

    @Test
    void selectList는_검색어의_퍼센트와_밑줄을_그_문자로_찾는다() {
        //1. 퍼센트나 밑줄이 든 이름과, 그 자리에 다른 문자가 든 이름의 제출물 저장
        insert("수강생50%", s -> { });
        insert("수강생500", s -> { });
        insert("user_name", s -> { });
        insert("user-name", s -> { });

        //2. 퍼센트와 밑줄을 임의의 문자가 아니라 그 문자로 찾는지 확인
        assertThat(names(criteria -> criteria.setKeyword("50%"))).containsExactly("수강생50%");
        assertThat(names(criteria -> criteria.setKeyword("r_n"))).containsExactly("user_name");
    }

    @Test
    void selectList는_상태와_이름에_모두_일치하는_제출물만_조회한다() {
        //1. 상태나 이름 가운데 하나만 일치하는 제출물을 함께 저장
        insert("김일", s -> s.setStatus(SubmissionStatus.GRADED));
        insert("김이", s -> { });
        insert("이일", s -> s.setStatus(SubmissionStatus.GRADED));

        //2. 모두 일치하는 제출물만 조회되는지 확인
        assertThat(names(criteria -> {
            criteria.setStatus(SubmissionStatus.GRADED);
            criteria.setKeyword("김");
        })).containsExactly("김일");
    }

    @Test
    void selectList는_정렬_값대로_조회한다() {
        //1. 제출 일시의 순서를 섞어 저장
        insert("2일", s -> s.setSubmittedAt(BASE.plus(2, ChronoUnit.DAYS)));
        insert("3일", s -> s.setSubmittedAt(BASE.plus(3, ChronoUnit.DAYS)));
        insert("1일", s -> s.setSubmittedAt(BASE.plus(1, ChronoUnit.DAYS)));

        //2. 제출 일시의 내림차순과 오름차순 확인
        assertThat(sorted(SubmissionSort.SUBMITTED_AT_DESC)).containsExactly("3일", "2일", "1일");
        assertThat(sorted(SubmissionSort.SUBMITTED_AT_ASC)).containsExactly("1일", "2일", "3일");
    }

    @Test
    void selectList는_모든_정렬_값을_XML에서_처리한다() {
        //1. 정렬 enum의 모든 값으로 SQL 오류 없이 조회되는지 확인
        insert("김학습", s -> { });
        for (SubmissionSort sort : SubmissionSort.values()) {
            assertThat(sorted(sort)).as(sort.name()).hasSize(1);
        }
    }

    @Test
    void selectList는_페이지만큼_건너뛰고_selectCount는_전체를_센다() {
        //1. 제출 일시가 다른 제출물 5건 저장
        for (int day = 1; day <= 5; day++) {
            Instant submittedAt = BASE.plus(day, ChronoUnit.DAYS);
            insert(day + "일", s -> s.setSubmittedAt(submittedAt));
        }

        //2. 두 번째 페이지의 2건과 전체 건수 확인
        SubmissionQueryCriteria criteria = criteria(new PageQuery<>(1, 2, SubmissionSort.SUBMITTED_AT_DESC));
        assertThat(submissionMapper.selectList(criteria)).extracting(SubmissionOverviewEntity::getUserName)
                .containsExactly("3일", "2일");
        assertThat(submissionMapper.selectCount(criteria)).isEqualTo(5);
    }

    // ---------- selectCountByAssignmentId ----------

    @Test
    void selectCountByAssignmentId는_그_과제의_제출물을_상태와_관계없이_센다() {
        //1. 상태마다 한 건씩 저장하고 다른 과제의 제출물도 저장
        for (SubmissionStatus status : SubmissionStatus.values()) {
            insert(status.name(), s -> s.setStatus(status));
        }
        UUID otherAssignmentId = insertAssignment();
        insert("다른 과제", s -> s.setAssignmentId(otherAssignmentId));

        //2. 그 과제의 건수와 제출물이 없는 과제의 0건 확인
        assertThat(submissionMapper.selectCountByAssignmentId(assignmentId)).isEqualTo(3);
        assertThat(submissionMapper.selectCountByAssignmentId(UUID.randomUUID())).isZero();
    }

    // ---------- update ----------

    @Test
    void update는_과제와_수강_건을_제외한_모든_값을_저장한다() {
        //1. 저장한 제출물의 모든 값을 변경하여 저장
        SubmissionEntity saved = insert("김학습", s -> { });
        SubmissionEntity changed = fullSubmission(UUID.randomUUID());
        changed.setId(saved.getId());
        changed.setAssignmentId(UUID.randomUUID());
        assertThat(submissionMapper.update(changed, SubmissionStatus.SUBMITTED)).isEqualTo(1);

        //2. 과제와 수강 건만 그대로인지 확인
        changed.setAssignmentId(assignmentId);
        changed.setEnrollmentId(saved.getEnrollmentId());
        changed.setClassId(classId);
        changed.setUserName("김학습");
        assertThat(submissionMapper.selectById(saved.getId())).usingRecursiveComparison().isEqualTo(changed);
    }

    @Test
    void update는_지금의_상태가_expectedStatus와_다르면_변경하지_않는다() {
        //1. 채점된 제출물을 채점 전의 상태를 조건으로 저장하면 0을 반환하는지 확인
        SubmissionEntity graded = insert("김학습", s -> {
            s.setContent("그대로");
            s.setStatus(SubmissionStatus.GRADED);
        });
        graded.setContent("변경");
        assertThat(submissionMapper.update(graded, SubmissionStatus.SUBMITTED)).isZero();
        assertThat(submissionMapper.selectById(graded.getId()).getContent()).isEqualTo("그대로");
    }

    @Test
    void update와_updateGrade는_다른_제출물을_변경하지_않는다() {
        //1. 제출물 하나를 재제출한 값과 채점한 값으로 차례로 저장
        SubmissionEntity target = insert("김학습", s -> { });
        SubmissionEntity other = insert("이학습", s -> { });
        target.setContent("변경");
        submissionMapper.update(target, SubmissionStatus.SUBMITTED);
        target.setScore(90);
        submissionMapper.updateGrade(target);

        //2. 다른 제출물은 그대로인지 확인
        SubmissionEntity found = submissionMapper.selectById(other.getId());
        assertThat(found.getContent()).isEqualTo("내용");
        assertThat(found.getScore()).isNull();
    }

    // ---------- updateGrade ----------

    @Test
    void updateGrade는_채점한_값만_저장한다() {
        //1. 회차를 제외한 모든 값을 변경하여 채점 저장
        SubmissionEntity saved = insert("김학습", s -> { });
        SubmissionEntity graded = fullSubmission(UUID.randomUUID());
        graded.setId(saved.getId());
        graded.setVersionNo(saved.getVersionNo());
        assertThat(submissionMapper.updateGrade(graded)).isEqualTo(1);

        //2. 채점한 값과 수정 일시만 변경되었는지 확인
        saved.setClassId(classId);
        saved.setUserName("김학습");
        saved.setScore(graded.getScore());
        saved.setFeedback(graded.getFeedback());
        saved.setStatus(graded.getStatus());
        saved.setGradedAt(graded.getGradedAt());
        saved.setGradedBy(graded.getGradedBy());
        saved.setUpdatedAt(graded.getUpdatedAt());
        assertThat(submissionMapper.selectById(saved.getId())).usingRecursiveComparison().isEqualTo(saved);
    }

    @Test
    void updateGrade는_지금의_회차가_다르면_변경하지_않는다() {
        //1. 2회차로 변경된 제출물을 1회차로 채점하면 0을 반환하는지 확인
        SubmissionEntity submission = insert("김학습", s -> s.setVersionNo(2));
        submission.setVersionNo(1);
        submission.setScore(90);
        assertThat(submissionMapper.updateGrade(submission)).isZero();
        assertThat(submissionMapper.selectById(submission.getId()).getScore()).isNull();
    }

    // ---------- insertHistory, selectHistoriesBySubmissionId, selectHistoryCountBySubmissionId ----------

    /** SELECT에서 컬럼을 빠뜨리면 오류 없이 값만 비므로, 모든 필드를 채워 넣고 그대로 조회되는지 확인한다. */
    @Test
    void selectHistoriesBySubmissionId는_저장한_모든_필드를_그대로_읽는다() {
        //1. 모든 필드를 채운 이력 저장
        SubmissionHistoryEntity history = history(UUID.randomUUID(), 3);
        assertThat(submissionMapper.insertHistory(history)).isEqualTo(1);

        //2. 저장한 값과 같은지 확인
        assertThat(submissionMapper.selectHistoriesBySubmissionId(history.getSubmissionId(), PageQuery.of(0, 20)))
                .singleElement().usingRecursiveComparison().isEqualTo(history);
    }

    @Test
    void selectHistoriesBySubmissionId는_그_제출물의_이력을_최근_회차부터_페이지_단위로_조회한다() {
        //1. 회차의 순서를 섞은 이력과 다른 제출물의 이력 저장
        UUID submissionId = UUID.randomUUID();
        for (int versionNo : new int[] { 2, 3, 1 }) {
            submissionMapper.insertHistory(history(submissionId, versionNo));
        }
        submissionMapper.insertHistory(history(UUID.randomUUID(), 4));

        //2. 최근 회차부터 조회되는지 확인
        assertThat(submissionMapper.selectHistoriesBySubmissionId(submissionId, PageQuery.of(0, 20)))
                .extracting(SubmissionHistoryEntity::getVersionNo).containsExactly(3, 2, 1);

        //3. 페이지만큼 건너뛰고 건수는 전체를 세는지 확인
        assertThat(submissionMapper.selectHistoriesBySubmissionId(submissionId, PageQuery.of(1, 2)))
                .extracting(SubmissionHistoryEntity::getVersionNo).containsExactly(1);
        assertThat(submissionMapper.selectHistoryCountBySubmissionId(submissionId)).isEqualTo(3);
    }

    private SubmissionQueryCriteria criteria(PageQuery<SubmissionSort> page) {
        SubmissionQueryCriteria criteria = new SubmissionQueryCriteria();
        criteria.setAssignmentId(assignmentId);
        criteria.setPage(page);
        return criteria;
    }

    /** 조건에 일치하는 제출물의 제출자 이름. 건수(selectCount)도 같은 조건으로 세는지 함께 확인한다. */
    private List<String> names(Consumer<SubmissionQueryCriteria> conditions) {
        SubmissionQueryCriteria criteria = criteria(new PageQuery<>(0, 20, SubmissionSort.SUBMITTED_AT_DESC));
        conditions.accept(criteria);
        List<String> names = submissionMapper.selectList(criteria).stream()
                .map(SubmissionOverviewEntity::getUserName).toList();
        assertThat(submissionMapper.selectCount(criteria)).isEqualTo(names.size());
        return names;
    }

    private List<String> sorted(SubmissionSort sort) {
        return submissionMapper.selectList(criteria(new PageQuery<>(0, 20, sort))).stream()
                .map(SubmissionOverviewEntity::getUserName).toList();
    }

    /** 모든 필드를 기본값과 다르게 채운 제출물. 저장하지는 않는다. */
    private SubmissionEntity fullSubmission(UUID enrollmentId) {
        SubmissionEntity submission = submission(enrollmentId);
        submission.setContent("모든 필드");
        submission.setFileUrl("submissions/full.pdf");
        submission.setFileName("보고서.pdf");
        submission.setScore(90);
        submission.setFeedback("피드백");
        submission.setStatus(SubmissionStatus.GRADED);
        submission.setVersionNo(3);
        submission.setSubmittedAt(BASE.plus(1, ChronoUnit.DAYS));
        submission.setGradedAt(BASE.plus(2, ChronoUnit.DAYS));
        submission.setGradedBy(UUID.randomUUID());
        submission.setUpdatedAt(BASE.plus(3, ChronoUnit.DAYS));
        return submission;
    }

    /** 채점 전인 제출물. 저장하지는 않는다. */
    private SubmissionEntity submission(UUID enrollmentId) {
        SubmissionEntity submission = new SubmissionEntity();
        submission.setId(UuidV7.next());
        submission.setAssignmentId(assignmentId);
        submission.setEnrollmentId(enrollmentId);
        submission.setContent("내용");
        submission.setStatus(SubmissionStatus.SUBMITTED);
        submission.setVersionNo(1);
        submission.setSubmittedAt(BASE);
        submission.setUpdatedAt(BASE);
        return submission;
    }

    /** 이 이름의 학습자가 제출한 채점 전의 제출물에서 필요한 값만 변경하여 저장한다. */
    private SubmissionEntity insert(String userName, Consumer<SubmissionEntity> values) {
        SubmissionEntity submission = submission(insertEnrollment(userName));
        values.accept(submission);
        submissionMapper.insert(submission);
        return submission;
    }

    private static SubmissionHistoryEntity history(UUID submissionId, int versionNo) {
        SubmissionHistoryEntity history = new SubmissionHistoryEntity();
        history.setId(UuidV7.next());
        history.setSubmissionId(submissionId);
        history.setVersionNo(versionNo);
        history.setContent("이력 내용");
        history.setFileUrl("submissions/history.pdf");
        history.setFileName("이력.pdf");
        history.setScore(40);
        history.setFeedback("이력 피드백");
        history.setStatus(SubmissionStatus.REJECTED);
        history.setSubmittedAt(BASE.plus(1, ChronoUnit.DAYS));
        history.setGradedAt(BASE.plus(2, ChronoUnit.DAYS));
        history.setGradedBy(UUID.randomUUID());
        history.setArchivedAt(BASE.plus(3, ChronoUnit.DAYS));
        return history;
    }

    private UUID insertAssignment() {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO ASSIGNMENT (ID, CLASS_ID, TITLE, DESCRIPTION, DUE_AT)
                VALUES (?, ?, '과제', '설명', CURRENT_TIMESTAMP)
                """, id, classId);
        return id;
    }

    /** 이 이름의 사용자와 그 사용자의 수강 건을 저장한다. */
    private UUID insertEnrollment(String userName) {
        UUID userId = UUID.randomUUID();
        jdbc.update("INSERT INTO USERS (ID, EMAIL, PASSWORD_HASH, NAME) VALUES (?, ?, '-', ?)", userId,
                userId + "@example.com", userName);
        UUID enrollmentId = UUID.randomUUID();
        jdbc.update("INSERT INTO ENROLLMENT (ID, CLASS_ID, USER_ID, STATUS) VALUES (?, ?, ?, 'ENROLLED')",
                enrollmentId, classId, userId);
        return enrollmentId;
    }
}
