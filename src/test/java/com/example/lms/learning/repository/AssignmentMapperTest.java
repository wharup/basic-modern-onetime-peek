package com.example.lms.learning.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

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

import com.example.lms.common.util.UuidV7;
import com.example.lms.learning.repository.dto.AssignmentEntity;
import com.example.lms.learning.repository.dto.AssignmentOverviewEntity;
import com.example.lms.learning.repository.dto.AssignmentScoreEntity;
import com.example.lms.learning.repository.dto.SubmissionStatus;

/** {@link AssignmentMapper}의 SQL을 메서드마다 H2에서 확인한다. 업무 규칙은 {@code AssignmentServiceTest}가 확인한다. */
@MybatisTest(properties = { "spring.test.database.replace=none",
        "spring.datasource.url=jdbc:h2:mem:lms-assignment-mapper;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1" })
class AssignmentMapperTest {

    @SpringBootConfiguration
    @EnableAutoConfiguration
    static class Config {
    }

    private static final Instant BASE = Instant.parse("2026-01-10T00:00:00Z");

    @Autowired
    AssignmentMapper assignmentMapper;
    @Autowired
    JdbcTemplate jdbc;

    private final UUID classId = UUID.randomUUID();
    private final UUID learnerId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        jdbc.execute("SET REFERENTIAL_INTEGRITY FALSE");
    }

    // ---------- insert, selectById, selectByIdAndEnrollmentId ----------

    /** SELECT에서 컬럼을 빠뜨리면 오류 없이 값만 비므로, 모든 필드를 채워 넣고 그대로 조회되는지 확인한다. */
    @Test
    void selectById와_selectByIdAndEnrollmentId는_insert로_저장한_모든_필드를_그대로_읽는다() {
        //1. 모든 필드를 채운 과제와 그 차수의 수강 건 저장
        AssignmentEntity assignment = fullAssignment();
        assertThat(assignmentMapper.insert(assignment)).isEqualTo(1);
        UUID enrollmentId = insertEnrollment(classId, learnerId, "ENROLLED", BASE);

        //2. 두 조회의 값이 저장한 값과 같은지 확인
        assertThat(assignmentMapper.selectById(assignment.getId())).usingRecursiveComparison().isEqualTo(assignment);
        assertThat(assignmentMapper.selectByIdAndEnrollmentId(assignment.getId(), enrollmentId))
                .usingRecursiveComparison().isEqualTo(assignment);
    }

    @Test
    void selectById는_없는_ID면_null이다() {
        //1. 없는 ID를 조회하면 null인지 확인
        assertThat(assignmentMapper.selectById(UUID.randomUUID())).isNull();
    }

    @Test
    void selectByIdAndEnrollmentId는_수강_건의_차수에_속하지_않는_과제면_null이다() {
        //1. 다른 차수의 수강 건과 없는 수강 건으로 조회하면 null인지 확인
        AssignmentEntity assignment = insert("과제", a -> { });
        UUID otherEnrollmentId = insertEnrollment(UUID.randomUUID(), learnerId, "ENROLLED", BASE);
        assertThat(assignmentMapper.selectByIdAndEnrollmentId(assignment.getId(), otherEnrollmentId)).isNull();
        assertThat(assignmentMapper.selectByIdAndEnrollmentId(assignment.getId(), UUID.randomUUID())).isNull();
    }

    // ---------- selectListByClassId ----------

    /** SELECT에서 컬럼을 빠뜨리면 오류 없이 값만 비므로, 모든 필드를 채워 넣고 그대로 조회되는지 확인한다. */
    @Test
    void selectListByClassId는_저장한_모든_필드를_제출_건수와_그_수강_건의_제출물과_함께_읽는다() {
        //1. 모든 필드를 채운 과제와 두 수강 건의 제출물 저장
        AssignmentEntity assignment = fullAssignment();
        assignmentMapper.insert(assignment);
        UUID enrollmentId = UUID.randomUUID();
        UUID submissionId = insertSubmission(assignment.getId(), enrollmentId, "GRADED", 90);
        insertSubmission(assignment.getId(), UUID.randomUUID(), "SUBMITTED", null);

        //2. 과제의 값과 제출 건수, 그 수강 건의 제출물이 조회되는지 확인
        AssignmentOverviewEntity expected = new AssignmentOverviewEntity();
        expected.setId(assignment.getId());
        expected.setClassId(classId);
        expected.setTitle(assignment.getTitle());
        expected.setDescription(assignment.getDescription());
        expected.setDueAt(assignment.getDueAt());
        expected.setMaxScore(assignment.getMaxScore());
        expected.setRequired(assignment.isRequired());
        expected.setSubmissionCount(2);
        expected.setMySubmissionId(submissionId);
        expected.setMySubmissionStatus(SubmissionStatus.GRADED);
        expected.setMySubmissionScore(90);
        assertThat(assignmentMapper.selectListByClassId(classId, enrollmentId))
                .singleElement().usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void selectListByClassId는_그_차수의_과제만_마감_일시가_빠른_순서로_조회한다() {
        //1. 마감 일시의 순서를 섞은 과제와 다른 차수의 과제 저장
        insert("2일", a -> a.setDueAt(BASE.plus(2, ChronoUnit.DAYS)));
        insert("3일", a -> a.setDueAt(BASE.plus(3, ChronoUnit.DAYS)));
        insert("1일", a -> a.setDueAt(BASE.plus(1, ChronoUnit.DAYS)));
        insert("다른 차수", a -> a.setClassId(UUID.randomUUID()));

        //2. 그 차수의 과제가 마감 일시 순서로 조회되는지 확인
        assertThat(assignmentMapper.selectListByClassId(classId, null))
                .extracting(AssignmentOverviewEntity::getTitle).containsExactly("1일", "2일", "3일");
    }

    @Test
    void selectListByClassId는_과제마다_제출물을_세고_그_수강_건이_제출하지_않았으면_제출물이_null이다() {
        //1. 다른 수강 건이 제출한 과제와 제출물이 없는 과제 저장
        AssignmentEntity submitted = insert("제출", a -> a.setDueAt(BASE.plus(1, ChronoUnit.DAYS)));
        insert("미제출", a -> a.setDueAt(BASE.plus(2, ChronoUnit.DAYS)));
        insertSubmission(submitted.getId(), UUID.randomUUID(), "SUBMITTED", null);
        insertSubmission(submitted.getId(), UUID.randomUUID(), "REJECTED", 10);

        //2. 수강 건이 있을 때와 null일 때 모두 확인
        for (UUID enrollmentId : new UUID[] { UUID.randomUUID(), null }) {
            List<AssignmentOverviewEntity> assignments = assignmentMapper.selectListByClassId(classId, enrollmentId);
            assertThat(assignments).extracting(AssignmentOverviewEntity::getSubmissionCount).containsExactly(2L, 0L);
            assertThat(assignments).extracting(AssignmentOverviewEntity::getMySubmissionId).containsOnlyNulls();
        }
    }

    // ---------- selectLearningEnrollmentId ----------

    @Test
    void selectLearningEnrollmentId는_수강_중이거나_수료한_수강_건만_조회한다() {
        //1. 상태마다 다른 차수의 수강 건을 저장하고 조회되는지 확인
        for (String status : List.of("APPLIED", "WAITING", "ENROLLED", "COMPLETED", "CANCELED", "EXPIRED")) {
            UUID eachClassId = UUID.randomUUID();
            UUID enrollmentId = insertEnrollment(eachClassId, learnerId, status, BASE);
            UUID expected = List.of("ENROLLED", "COMPLETED").contains(status) ? enrollmentId : null;
            assertThat(assignmentMapper.selectLearningEnrollmentId(eachClassId, learnerId)).as(status)
                    .isEqualTo(expected);
        }
    }

    @Test
    void selectLearningEnrollmentId는_그_사용자가_그_차수에_가장_최근에_신청한_것을_조회한다() {
        //1. 신청 일시가 다른 수강 건, 취소한 수강 건, 다른 사용자와 다른 차수의 수강 건 저장
        insertEnrollment(classId, learnerId, "COMPLETED", BASE);
        UUID recent = insertEnrollment(classId, learnerId, "ENROLLED", BASE.plus(1, ChronoUnit.DAYS));
        insertEnrollment(classId, learnerId, "CANCELED", BASE.plus(2, ChronoUnit.DAYS));
        insertEnrollment(classId, UUID.randomUUID(), "ENROLLED", BASE.plus(3, ChronoUnit.DAYS));
        insertEnrollment(UUID.randomUUID(), learnerId, "ENROLLED", BASE.plus(3, ChronoUnit.DAYS));

        //2. 최근에 신청한 수강 중인 건이 조회되는지 확인
        assertThat(assignmentMapper.selectLearningEnrollmentId(classId, learnerId)).isEqualTo(recent);
    }

    // ---------- selectRequiredScoresByEnrollmentId ----------

    @Test
    void selectRequiredScoresByEnrollmentId는_수강_건의_차수에_있는_필수_과제만_조회한다() {
        //1. 필수 과제 2개와 필수가 아닌 과제, 다른 차수의 필수 과제 저장
        UUID enrollmentId = insertEnrollment(classId, learnerId, "ENROLLED", BASE);
        AssignmentEntity first = insert("필수 1", a -> a.setMaxScore(50));
        AssignmentEntity second = insert("필수 2", a -> { });
        insert("선택 과제", a -> a.setRequired(false));
        insert("다른 차수", a -> a.setClassId(UUID.randomUUID()));

        //2. 필수 과제 2개가 제출하지 않은 상태로 조회되는지 확인
        assertThat(assignmentMapper.selectRequiredScoresByEnrollmentId(enrollmentId))
                .extracting(AssignmentScoreEntity::getAssignmentId, AssignmentScoreEntity::getMaxScore,
                        AssignmentScoreEntity::isSubmitted, AssignmentScoreEntity::isGraded,
                        AssignmentScoreEntity::getScore)
                .containsExactly(tuple(first.getId(), 50, false, false, 0),
                        tuple(second.getId(), 100, false, false, 0));

        //3. 필수 과제가 없는 차수의 수강 건과 없는 수강 건은 빈 목록인지 확인
        UUID noRequired = insertEnrollment(UUID.randomUUID(), learnerId, "ENROLLED", BASE);
        assertThat(assignmentMapper.selectRequiredScoresByEnrollmentId(noRequired)).isEmpty();
        assertThat(assignmentMapper.selectRequiredScoresByEnrollmentId(UUID.randomUUID())).isEmpty();
    }

    @Test
    void selectRequiredScoresByEnrollmentId는_제출과_채점_완료만_제출한_것으로_보고_점수는_채점_완료일_때만_읽는다() {
        //1. 제출, 채점 완료, 반려 상태의 제출물이 하나씩 있는 필수 과제 저장
        UUID enrollmentId = insertEnrollment(classId, learnerId, "ENROLLED", BASE);
        AssignmentEntity submitted = insert("제출", a -> { });
        AssignmentEntity graded = insert("채점 완료", a -> a.setMaxScore(50));
        AssignmentEntity rejected = insert("반려", a -> { });
        insertSubmission(submitted.getId(), enrollmentId, SubmissionStatus.SUBMITTED.name(), null);
        insertSubmission(graded.getId(), enrollmentId, SubmissionStatus.GRADED.name(), 45);
        insertSubmission(rejected.getId(), enrollmentId, SubmissionStatus.REJECTED.name(), 30);

        //2. 반려는 제출하지 않은 것과 같고 점수는 채점 완료인 과제만 조회되는지 확인
        assertThat(assignmentMapper.selectRequiredScoresByEnrollmentId(enrollmentId))
                .extracting(AssignmentScoreEntity::getAssignmentId, AssignmentScoreEntity::getMaxScore,
                        AssignmentScoreEntity::isSubmitted, AssignmentScoreEntity::isGraded,
                        AssignmentScoreEntity::getScore)
                .containsExactly(tuple(submitted.getId(), 100, true, false, 0),
                        tuple(graded.getId(), 50, true, true, 45), tuple(rejected.getId(), 100, false, false, 0));
    }

    @Test
    void selectRequiredScoresByEnrollmentId는_다른_수강_건의_제출을_포함하지_않는다() {
        //1. 같은 차수의 다른 수강 건만 채점 완료인 필수 과제 저장
        UUID enrollmentId = insertEnrollment(classId, learnerId, "ENROLLED", BASE);
        UUID other = insertEnrollment(classId, UUID.randomUUID(), "ENROLLED", BASE);
        AssignmentEntity assignment = insert("필수", a -> { });
        insertSubmission(assignment.getId(), other, SubmissionStatus.GRADED.name(), 90);

        //2. 이 수강 건은 제출하지 않은 상태이고 다른 수강 건만 채점 완료인지 확인
        assertThat(assignmentMapper.selectRequiredScoresByEnrollmentId(enrollmentId))
                .extracting(AssignmentScoreEntity::isSubmitted, AssignmentScoreEntity::getScore)
                .containsExactly(tuple(false, 0));
        assertThat(assignmentMapper.selectRequiredScoresByEnrollmentId(other))
                .extracting(AssignmentScoreEntity::isSubmitted, AssignmentScoreEntity::getScore)
                .containsExactly(tuple(true, 90));
    }

    // ---------- update ----------

    @Test
    void update는_차수와_생성_일시를_제외한_모든_값을_저장한다() {
        //1. 저장한 과제의 모든 값을 변경하여 저장
        AssignmentEntity saved = insert("수정 전", a -> a.setRequired(false));
        AssignmentEntity changed = fullAssignment();
        changed.setId(saved.getId());
        changed.setClassId(UUID.randomUUID());
        assertThat(assignmentMapper.update(changed)).isEqualTo(1);

        //2. 차수와 생성 일시만 그대로인지 확인
        changed.setClassId(classId);
        changed.setCreatedAt(BASE);
        assertThat(assignmentMapper.selectById(saved.getId())).usingRecursiveComparison().isEqualTo(changed);
    }

    @Test
    void update는_다른_과제를_변경하지_않고_없는_과제면_0이다() {
        //1. 과제 하나만 변경되는지 확인
        AssignmentEntity target = insert("대상", a -> { });
        AssignmentEntity other = insert("다른 과제", a -> { });
        target.setTitle("변경");
        assignmentMapper.update(target);
        assertThat(assignmentMapper.selectById(other.getId()).getTitle()).isEqualTo("다른 과제");

        //2. 없는 과제는 0을 반환하는지 확인
        assertThat(assignmentMapper.update(fullAssignment())).isZero();
    }

    // ---------- delete ----------

    @Test
    void delete는_그_과제만_삭제하고_없는_과제면_0이다() {
        //1. 과제 하나를 삭제
        AssignmentEntity target = insert("대상", a -> { });
        AssignmentEntity other = insert("다른 과제", a -> { });
        assertThat(assignmentMapper.delete(target.getId())).isEqualTo(1);

        //2. 그 과제만 삭제되었는지 확인
        assertThat(assignmentMapper.selectById(target.getId())).isNull();
        assertThat(assignmentMapper.selectById(other.getId())).isNotNull();

        //3. 이미 삭제한 과제는 0을 반환하는지 확인
        assertThat(assignmentMapper.delete(target.getId())).isZero();
    }

    /** 모든 필드를 기본값과 다르게 채운 과제. 저장하지는 않는다. */
    private AssignmentEntity fullAssignment() {
        AssignmentEntity assignment = new AssignmentEntity();
        assignment.setId(UuidV7.next());
        assignment.setClassId(classId);
        assignment.setTitle("모든 필드");
        assignment.setDescription("모든 필드의 설명");
        assignment.setDueAt(BASE.plus(1, ChronoUnit.DAYS));
        assignment.setMaxScore(50);
        assignment.setRequired(true);
        assignment.setCreatedAt(BASE.plus(2, ChronoUnit.DAYS));
        assignment.setUpdatedAt(BASE.plus(3, ChronoUnit.DAYS));
        return assignment;
    }

    /** 필수 과제에서 필요한 값만 변경하여 저장한다. */
    private AssignmentEntity insert(String title, Consumer<AssignmentEntity> values) {
        AssignmentEntity assignment = new AssignmentEntity();
        assignment.setId(UuidV7.next());
        assignment.setClassId(classId);
        assignment.setTitle(title);
        assignment.setDescription("설명");
        assignment.setDueAt(BASE);
        assignment.setMaxScore(100);
        assignment.setRequired(true);
        assignment.setCreatedAt(BASE);
        assignment.setUpdatedAt(BASE);
        values.accept(assignment);
        assignmentMapper.insert(assignment);
        return assignment;
    }

    private UUID insertEnrollment(UUID classId, UUID userId, String status, Instant appliedAt) {
        UUID enrollmentId = UUID.randomUUID();
        jdbc.update("INSERT INTO ENROLLMENT (ID, CLASS_ID, USER_ID, STATUS, APPLIED_AT) VALUES (?, ?, ?, ?, ?)",
                enrollmentId, classId, userId, status, Timestamp.from(appliedAt));
        return enrollmentId;
    }

    private UUID insertSubmission(UUID assignmentId, UUID enrollmentId, String status, Integer score) {
        UUID submissionId = UUID.randomUUID();
        jdbc.update("INSERT INTO SUBMISSION (ID, ASSIGNMENT_ID, ENROLLMENT_ID, STATUS, SCORE) VALUES (?, ?, ?, ?, ?)",
                submissionId, assignmentId, enrollmentId, status, score);
        return submissionId;
    }
}
