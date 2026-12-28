package com.example.lms.learning.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.time.Instant;
import java.util.UUID;
import java.util.function.Consumer;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.boot.test.autoconfigure.MybatisTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.jdbc.core.JdbcTemplate;

import com.example.lms.classes.repository.dto.EnrollmentStatus;
import com.example.lms.common.util.UuidV7;
import com.example.lms.course.repository.dto.QuestionType;
import com.example.lms.learning.repository.dto.AttemptStatus;
import com.example.lms.learning.repository.dto.ExamEntity;
import com.example.lms.learning.repository.dto.ExamOverviewEntity;
import com.example.lms.learning.repository.dto.ExamScoreEntity;

/** {@link ExamMapper}의 SQL을 H2에서 확인한다. 업무 규칙은 {@code ExamServiceTest}가 확인한다. */
@MybatisTest(properties = { "spring.test.database.replace=none",
        "spring.datasource.url=jdbc:h2:mem:lms-exam-mapper;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1" })
class ExamMapperTest {

    @SpringBootConfiguration
    @EnableAutoConfiguration
    static class Config {
    }

    @Autowired
    ExamMapper examMapper;
    @Autowired
    JdbcTemplate jdbc;

    private static final Instant BASE = Instant.parse("2026-03-01T00:00:00Z");

    private final UUID classId = UUID.randomUUID();
    private final UUID otherClassId = UUID.randomUUID();
    private final UUID currentUserId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        jdbc.execute("SET REFERENTIAL_INTEGRITY FALSE");
    }

    // ---------- insert, selectById, selectByIdAndEnrollmentId ----------

    /** SELECT에서 컬럼을 빠뜨리면 오류 없이 값만 비므로, 모든 필드를 채워 넣고 그대로 조회되는지 확인한다. */
    @Test
    void 모든_단건_조회는_insert로_저장한_모든_필드를_그대로_읽는다() {
        //1. 모든 필드를 채운 시험과 그 차수의 수강 건 저장
        ExamEntity exam = fullExam();
        assertThat(examMapper.insert(exam)).isEqualTo(1);
        UUID enrollmentId = insertEnrollment(classId, currentUserId, EnrollmentStatus.ENROLLED, BASE);

        //2. 저장한 값과 같은지 확인
        assertThat(examMapper.selectById(exam.getId())).usingRecursiveComparison().isEqualTo(exam);
        assertThat(examMapper.selectByIdAndEnrollmentId(exam.getId(), enrollmentId)).usingRecursiveComparison()
                .isEqualTo(exam);

        //3. 미채점 답안의 수를 함께 읽는 조회도 같은지 확인
        assertThat(examMapper.selectOverviewById(exam.getId())).usingRecursiveComparison()
                .ignoringFields("ungradedAnswerCount").isEqualTo(exam);
    }

    @Test
    void 단건_조회는_없는_ID면_null이다() {
        //1. 없는 ID로 조회
        assertThat(examMapper.selectById(UUID.randomUUID())).isNull();
        assertThat(examMapper.selectOverviewById(UUID.randomUUID())).isNull();
    }

    @Test
    void selectByIdAndEnrollmentId는_수강_건의_차수에_속한_시험만_읽는다() {
        //1. 다른 차수의 수강 건 준비
        ExamEntity exam = insert("중간 시험", e -> { });
        UUID others = insertEnrollment(otherClassId, currentUserId, EnrollmentStatus.ENROLLED, BASE);

        //2. 다른 차수의 수강 건과 없는 수강 건이면 null인지 확인
        assertThat(examMapper.selectByIdAndEnrollmentId(exam.getId(), others)).isNull();
        assertThat(examMapper.selectByIdAndEnrollmentId(exam.getId(), UUID.randomUUID())).isNull();
    }

    // ---------- update, delete ----------

    @Test
    void update는_소속_차수와_생성_일시를_뺀_모든_값을_변경한다() {
        //1. 시험 둘 저장
        ExamEntity before = insert("중간 시험", e -> e.setRequired(false));
        ExamEntity other = insert("기말 시험", e -> { });

        //2. 모든 필드를 변경하여 저장
        ExamEntity after = fullExam();
        after.setId(before.getId());
        after.setClassId(otherClassId);
        assertThat(examMapper.update(after)).isEqualTo(1);

        //3. 변경하지 않는 컬럼을 뺀 모든 값이 저장되었는지 확인
        ExamEntity saved = examMapper.selectById(before.getId());
        assertThat(saved).usingRecursiveComparison().ignoringFields("classId", "createdAt").isEqualTo(after);
        assertThat(saved).usingRecursiveComparison().comparingOnlyFields("classId", "createdAt").isEqualTo(before);

        //4. 다른 시험은 그대로인지 확인
        assertThat(examMapper.selectById(other.getId())).usingRecursiveComparison().isEqualTo(other);
    }

    @Test
    void delete는_그_시험만_삭제한다() {
        //1. 시험 둘 가운데 하나 삭제
        ExamEntity exam = insert("중간 시험", e -> { });
        ExamEntity other = insert("기말 시험", e -> { });
        assertThat(examMapper.delete(exam.getId())).isEqualTo(1);

        //2. 삭제한 시험만 없는지 확인
        assertThat(examMapper.selectById(exam.getId())).isNull();
        assertThat(examMapper.selectById(other.getId())).isNotNull();
    }

    // ---------- selectListByClassId, selectOverviewById ----------

    @Test
    void selectListByClassId는_그_차수의_시험을_응시_시작_일시가_빠른_순서로_읽는다() {
        //1. 응시 시작 일시와 다른 순서로 저장하고 다른 차수의 시험도 저장
        insert("셋째", e -> e.setOpenAt(BASE.plusSeconds(3)));
        ExamEntity first = insert("첫째", e -> e.setOpenAt(BASE.plusSeconds(1)));
        insert("둘째", e -> e.setOpenAt(BASE.plusSeconds(2)));
        insert("다른 차수", e -> e.setClassId(otherClassId));

        //2. 그 차수의 시험만 순서대로 조회되는지 확인
        assertThat(examMapper.selectListByClassId(classId)).extracting(ExamOverviewEntity::getTitle)
                .containsExactly("첫째", "둘째", "셋째");

        //3. 목록도 모든 필드를 읽는지 확인
        assertThat(examMapper.selectListByClassId(classId).get(0)).usingRecursiveComparison()
                .ignoringFields("ungradedAnswerCount").isEqualTo(first);
    }

    @Test
    void 미채점_답안의_수는_제출된_응시의_서술형_답안_가운데_점수가_없는_것만_센다() {
        //1. 서술형 둘과 단답 하나가 있는 시험 준비
        ExamEntity exam = insert("중간 시험", e -> { });
        UUID essay1 = insertQuestion(exam.getId(), QuestionType.ESSAY, 1);
        UUID essay2 = insertQuestion(exam.getId(), QuestionType.ESSAY, 2);
        UUID word = insertQuestion(exam.getId(), QuestionType.SHORT, 3);

        //2. 제출된 응시에 채점한 서술형, 채점하지 않은 서술형과 단답의 답안 저장
        UUID submitted = insertAttempt(exam.getId(), AttemptStatus.SUBMITTED);
        insertAnswer(submitted, essay1, 10);
        insertAnswer(submitted, essay2, null);
        insertAnswer(submitted, word, null);

        //3. 진행 중인 응시의 답안과 다른 시험의 답안 저장
        insertAnswer(insertAttempt(exam.getId(), AttemptStatus.IN_PROGRESS), essay1, null);
        ExamEntity other = insert("기말 시험", e -> e.setOpenAt(BASE.plusSeconds(1)));
        insertAnswer(insertAttempt(other.getId(), AttemptStatus.SUBMITTED),
                insertQuestion(other.getId(), QuestionType.ESSAY, 1), null);

        //4. 하나만 세는지 단건과 목록에서 확인
        assertThat(examMapper.selectOverviewById(exam.getId()).getUngradedAnswerCount()).isEqualTo(1);
        assertThat(examMapper.selectListByClassId(classId)).extracting(ExamOverviewEntity::getUngradedAnswerCount)
                .containsExactly(1, 1);
    }

    // ---------- selectLearningEnrollmentId ----------

    @Test
    void selectLearningEnrollmentId는_수강_중이거나_수료한_수강_건만_읽는다() {
        //1. 상태마다 다른 차수의 수강 건을 저장하고 수강 중과 수료만 조회되는지 확인
        for (EnrollmentStatus status : EnrollmentStatus.values()) {
            UUID eachClassId = UUID.randomUUID();
            UUID enrollmentId = insertEnrollment(eachClassId, currentUserId, status, BASE);
            boolean learning = status == EnrollmentStatus.ENROLLED || status == EnrollmentStatus.COMPLETED;
            assertThat(examMapper.selectLearningEnrollmentId(eachClassId, currentUserId)).as(status.name())
                    .isEqualTo(learning ? enrollmentId : null);
        }
    }

    @Test
    void selectLearningEnrollmentId는_그_차수의_본인_수강_건_가운데_최근에_신청한_것이다() {
        //1. 같은 차수를 수료한 뒤 다시 수강하는 사용자와 다른 사용자, 다른 차수의 수강 건 저장
        UUID latest = insertEnrollment(classId, currentUserId, EnrollmentStatus.ENROLLED, BASE.plusSeconds(1));
        insertEnrollment(classId, currentUserId, EnrollmentStatus.COMPLETED, BASE);
        insertEnrollment(classId, UUID.randomUUID(), EnrollmentStatus.ENROLLED, BASE.plusSeconds(2));
        insertEnrollment(otherClassId, currentUserId, EnrollmentStatus.ENROLLED, BASE.plusSeconds(3));

        //2. 최근에 신청한 본인의 수강 건인지 확인
        assertThat(examMapper.selectLearningEnrollmentId(classId, currentUserId)).isEqualTo(latest);
    }

    // ---------- selectRequiredScoresByEnrollmentId ----------

    @Test
    void 필수_시험마다_합격_여부와_확정된_응시의_최고_점수를_조회한다() {
        //1. 불합격한 뒤 합격한 필수 시험과 응시하지 않은 필수 시험, 필수가 아닌 시험, 다른 차수의 필수 시험 준비
        UUID enrollmentId = insertEnrollment(classId, currentUserId, EnrollmentStatus.ENROLLED, BASE);
        ExamEntity passed = insert("합격", e -> { });
        ExamEntity notTaken = insert("응시하지 않음", e -> { });
        insert("선택", e -> e.setRequired(false));
        insert("다른 차수", e -> e.setClassId(otherClassId));
        insertAttempt(passed.getId(), enrollmentId, 1, AttemptStatus.GRADED, false, 55);
        insertAttempt(passed.getId(), enrollmentId, 2, AttemptStatus.GRADED, true, 85);

        //2. 이 차수의 필수 시험 2개만 조회되고 한 번이라도 합격했으면 합격이며 점수는 가장 높은 것인지 확인
        assertThat(examMapper.selectRequiredScoresByEnrollmentId(enrollmentId))
                .extracting(ExamScoreEntity::getExamId, ExamScoreEntity::isPassed, ExamScoreEntity::getBestScore)
                .containsExactly(tuple(passed.getId(), true, 85), tuple(notTaken.getId(), false, 0));
    }

    @Test
    void 필수_시험이_없는_차수와_없는_수강_건은_조회되는_성적이_없다() {
        //1. 필수가 아닌 시험과 다른 차수의 필수 시험만 있는 경우 확인
        UUID enrollmentId = insertEnrollment(classId, currentUserId, EnrollmentStatus.ENROLLED, BASE);
        insert("선택", e -> e.setRequired(false));
        insert("다른 차수", e -> e.setClassId(otherClassId));
        assertThat(examMapper.selectRequiredScoresByEnrollmentId(enrollmentId)).isEmpty();

        //2. 없는 수강 건도 빈 목록인지 확인
        assertThat(examMapper.selectRequiredScoresByEnrollmentId(UUID.randomUUID())).isEmpty();
    }

    @Test
    void 채점을_기다리는_응시와_다른_수강_건의_응시는_합격_여부와_최고_점수에_포함하지_않는다() {
        //1. 불합격한 응시와 채점을 기다리는 응시가 있는 필수 시험 준비
        UUID enrollmentId = insertEnrollment(classId, currentUserId, EnrollmentStatus.ENROLLED, BASE);
        ExamEntity exam = insert("필수", e -> { });
        insertAttempt(exam.getId(), enrollmentId, 1, AttemptStatus.GRADED, false, 30);
        insertAttempt(exam.getId(), enrollmentId, 2, AttemptStatus.SUBMITTED, null, 90);

        //2. 같은 사용자의 이전 수강 건에서 합격한 응시 준비
        UUID previous = insertEnrollment(classId, currentUserId, EnrollmentStatus.EXPIRED, BASE.minusSeconds(1));
        insertAttempt(exam.getId(), previous, 1, AttemptStatus.GRADED, true, 100);

        //3. 이 수강 건의 확정된 응시만 계산하는지 확인
        assertThat(examMapper.selectRequiredScoresByEnrollmentId(enrollmentId))
                .extracting(ExamScoreEntity::isPassed, ExamScoreEntity::getBestScore)
                .containsExactly(tuple(false, 30));
    }

    /** 모든 필드를 기본값과 다르게 채운 시험. 저장하지 않은 상태로 반환한다. */
    private ExamEntity fullExam() {
        ExamEntity exam = new ExamEntity();
        exam.setId(UuidV7.next());
        exam.setClassId(classId);
        exam.setTitle("모든 필드");
        exam.setTimeLimitMin(45);
        exam.setPassScore(65);
        exam.setMaxAttempts(3);
        exam.setRequired(true);
        exam.setOpenAt(BASE.plusSeconds(10));
        exam.setCloseAt(BASE.plusSeconds(20));
        exam.setCreatedAt(BASE.plusSeconds(30));
        exam.setUpdatedAt(BASE.plusSeconds(40));
        return exam;
    }

    /** 필수 시험에서 필요한 값만 변경하여 저장한다. */
    private ExamEntity insert(String title, Consumer<ExamEntity> values) {
        ExamEntity exam = new ExamEntity();
        exam.setId(UuidV7.next());
        exam.setClassId(classId);
        exam.setTitle(title);
        exam.setTimeLimitMin(30);
        exam.setPassScore(70);
        exam.setMaxAttempts(1);
        exam.setRequired(true);
        exam.setOpenAt(BASE);
        exam.setCloseAt(BASE.plusSeconds(3600));
        exam.setCreatedAt(BASE);
        exam.setUpdatedAt(BASE);
        values.accept(exam);
        examMapper.insert(exam);
        return exam;
    }

    private UUID insertEnrollment(UUID classId, UUID userId, EnrollmentStatus status, Instant appliedAt) {
        UUID enrollmentId = UUID.randomUUID();
        jdbc.update("INSERT INTO ENROLLMENT (ID, USER_ID, CLASS_ID, STATUS, APPLIED_AT) VALUES (?, ?, ?, ?, ?)",
                enrollmentId, userId, classId, status.name(), appliedAt);
        return enrollmentId;
    }

    private UUID insertQuestion(UUID examId, QuestionType type, int sortOrder) {
        UUID questionId = UUID.randomUUID();
        jdbc.update("INSERT INTO EXAM_QUESTION (ID, EXAM_ID, TYPE, QUESTION, POINTS, SORT_ORDER) VALUES (?, ?, ?, '문항', 10, ?)",
                questionId, examId, type.name(), sortOrder);
        return questionId;
    }

    /** 다른 수강생의 첫 회차 응시 */
    private UUID insertAttempt(UUID examId, AttemptStatus status) {
        return insertAttempt(examId, UUID.randomUUID(), 1, status, null);
    }

    private UUID insertAttempt(UUID examId, UUID enrollmentId, int attemptNo, AttemptStatus status, Boolean passed) {
        return insertAttempt(examId, enrollmentId, attemptNo, status, passed, null);
    }

    private UUID insertAttempt(UUID examId, UUID enrollmentId, int attemptNo, AttemptStatus status, Boolean passed,
            Integer score) {
        UUID attemptId = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO EXAM_ATTEMPT (ID, EXAM_ID, ENROLLMENT_ID, ATTEMPT_NO, SCORE, PASSED, STATUS, STARTED_AT, EXPIRES_AT)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, attemptId, examId, enrollmentId, attemptNo, score, passed, status.name(), BASE, BASE);
        return attemptId;
    }

    private void insertAnswer(UUID attemptId, UUID questionId, Integer score) {
        jdbc.update("INSERT INTO EXAM_ANSWER (ID, ATTEMPT_ID, QUESTION_ID, ANSWER_TEXT, SCORE) VALUES (?, ?, ?, '답', ?)",
                UUID.randomUUID(), attemptId, questionId, score);
    }
}
