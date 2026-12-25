package com.example.lms.learning.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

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
import com.example.lms.course.repository.dto.QuestionType;
import com.example.lms.learning.repository.dto.AttemptStatus;
import com.example.lms.learning.repository.dto.EssayAnswerEntity;
import com.example.lms.learning.repository.dto.ExamAnswerEntity;
import com.example.lms.learning.repository.dto.ExamAnswerExportEntity;
import com.example.lms.learning.repository.dto.ExamAnswerQueryCriteria;
import com.example.lms.learning.service.dto.ExamAnswerSort;

/** {@link ExamAnswerMapper}의 SQL을 H2에서 확인한다. 업무 규칙은 {@code ExamAttemptServiceTest}가 확인한다. */
@MybatisTest(properties = { "spring.test.database.replace=none",
        "spring.datasource.url=jdbc:h2:mem:lms-exam-answer-mapper;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1" })
class ExamAnswerMapperTest {

    @SpringBootConfiguration
    @EnableAutoConfiguration
    static class Config {
    }

    @Autowired
    ExamAnswerMapper answerMapper;
    @Autowired
    JdbcTemplate jdbc;

    private static final Instant BASE = Instant.parse("2026-03-01T00:00:00Z");

    private final UUID examId = UUID.randomUUID();
    private UUID multiple;
    private UUID essay;
    private UUID kim;
    private UUID lee;

    /** 객관식과 서술형이 있는 시험을 김학습이 먼저, 이학습이 나중에 응시해 제출했다. */
    @BeforeEach
    void setUp() {
        jdbc.execute("SET REFERENTIAL_INTEGRITY FALSE");
        essay = insertQuestion(examId, QuestionType.ESSAY, "서술하라", 60, 2);
        multiple = insertQuestion(examId, QuestionType.MULTIPLE, "고르라", 40, 1);
        lee = insertAttempt(examId, "이학습", 1, AttemptStatus.SUBMITTED, BASE.plusSeconds(20));
        kim = insertAttempt(examId, "김학습", 2, AttemptStatus.GRADED, BASE.plusSeconds(10));
    }

    // ---------- insert, update, selectById ----------

    /** SELECT에서 컬럼을 빠뜨리면 오류 없이 값만 비므로, 모든 필드를 채워 넣고 그대로 조회되는지 확인한다. */
    @Test
    void 답안의_조회는_insert로_저장한_모든_필드를_그대로_읽는다() {
        //1. 모든 필드를 채운 답안 저장
        ExamAnswerEntity answer = fullAnswer();
        assertThat(answerMapper.insert(answer)).isEqualTo(1);

        //2. 저장한 값과 같은지 확인
        assertThat(answerMapper.selectById(answer.getId())).usingRecursiveComparison().isEqualTo(answer);
        assertThat(answerMapper.selectByAttemptIdAndQuestionId(kim, essay)).usingRecursiveComparison()
                .isEqualTo(answer);
        assertThat(answerMapper.selectListByAttemptId(kim)).usingRecursiveFieldByFieldElementComparator()
                .containsExactly(answer);

        //3. 없는 ID는 null인지 확인
        assertThat(answerMapper.selectById(UUID.randomUUID())).isNull();
    }

    @Test
    void 응시와_문항으로_조회하면_둘이_모두_일치하는_답안만_읽는다() {
        //1. 두 응시의 답안 저장
        ExamAnswerEntity kims = insert(kim, multiple, a -> { });
        ExamAnswerEntity lees = insert(lee, multiple, a -> { });
        insert(lee, essay, a -> { });

        //2. 응시와 문항이 모두 일치하는 답안인지 확인
        assertThat(answerMapper.selectByAttemptIdAndQuestionId(kim, multiple).getId()).isEqualTo(kims.getId());
        assertThat(answerMapper.selectByAttemptIdAndQuestionId(lee, multiple).getId()).isEqualTo(lees.getId());
        assertThat(answerMapper.selectByAttemptIdAndQuestionId(kim, essay)).isNull();

        //3. 응시로 조회하면 그 응시의 답안만인지 확인
        assertThat(answerMapper.selectListByAttemptId(kim)).hasSize(1);
        assertThat(answerMapper.selectListByAttemptId(lee)).hasSize(2);
    }

    @Test
    void update는_응시와_문항을_뺀_모든_값을_변경한다() {
        //1. 답안 둘 저장
        ExamAnswerEntity before = insert(lee, multiple, a -> { });
        ExamAnswerEntity other = insert(lee, essay, a -> { });

        //2. 모든 필드를 변경하여 저장
        ExamAnswerEntity after = fullAnswer();
        after.setId(before.getId());
        assertThat(answerMapper.update(after)).isEqualTo(1);

        //3. 변경하지 않는 컬럼을 뺀 모든 값이 저장되었는지 확인
        ExamAnswerEntity saved = answerMapper.selectById(before.getId());
        assertThat(saved).usingRecursiveComparison().ignoringFields("attemptId", "questionId").isEqualTo(after);
        assertThat(saved).usingRecursiveComparison().comparingOnlyFields("attemptId", "questionId").isEqualTo(before);

        //4. 다른 답안은 그대로인지 확인
        assertThat(answerMapper.selectById(other.getId())).usingRecursiveComparison().isEqualTo(other);
    }

    // ---------- selectEssayList, selectEssayCount ----------

    @Test
    void selectEssayList는_모든_필드를_응시자의_이름과_문항과_함께_읽는다() {
        //1. 채점한 서술형 답안 저장
        ExamAnswerEntity answer = insert(kim, essay, a -> a.setScore(55));

        //2. 모든 필드가 조회되는지 확인
        assertThat(answerMapper.selectEssayList(criteria(ExamAnswerSort.ANSWERED_AT_ASC)))
                .extracting(EssayAnswerEntity::getId, EssayAnswerEntity::getAttemptId, EssayAnswerEntity::getUserName,
                        EssayAnswerEntity::getQuestionId, EssayAnswerEntity::getQuestion,
                        EssayAnswerEntity::getAnswerText, EssayAnswerEntity::getPoints, EssayAnswerEntity::getScore,
                        EssayAnswerEntity::getAnsweredAt)
                .containsExactly(tuple(answer.getId(), kim, "김학습", essay, "서술하라", "답", 60, 55, BASE));
    }

    @Test
    void selectEssayList는_그_시험의_제출된_응시의_서술형_답안만_조회한다() {
        //1. 객관식 답안, 진행 중인 응시의 답안, 다른 시험의 답안 저장
        ExamAnswerEntity kims = insert(kim, essay, a -> { });
        ExamAnswerEntity lees = insert(lee, essay, a -> { });
        insert(kim, multiple, a -> { });
        insert(insertAttempt(examId, "박학습", 1, AttemptStatus.IN_PROGRESS, BASE), essay, a -> { });
        UUID otherExamId = UUID.randomUUID();
        insert(insertAttempt(otherExamId, "최학습", 1, AttemptStatus.SUBMITTED, BASE),
                insertQuestion(otherExamId, QuestionType.ESSAY, "다른 시험", 10, 1), a -> { });

        //2. 채점 대기와 채점 완료인 응시의 서술형 답안만 조회되는지 확인
        assertThat(essayIds(null)).containsExactlyInAnyOrder(kims.getId(), lees.getId());
    }

    @Test
    void selectEssayList는_채점_여부별로_조회한다() {
        //1. 0점으로 채점한 답안과 채점하지 않은 답안 저장
        ExamAnswerEntity graded = insert(kim, essay, a -> a.setScore(0));
        ExamAnswerEntity ungraded = insert(lee, essay, a -> { });

        //2. 채점 완료, 채점 대기, 선택하지 않음의 결과 확인
        assertThat(essayIds(true)).containsExactly(graded.getId());
        assertThat(essayIds(false)).containsExactly(ungraded.getId());
        assertThat(essayIds(null)).hasSize(2);
    }

    @Test
    void selectEssayList는_저장_일시의_순서와_페이지대로_조회한다() {
        //1. 저장 일시가 다른 답안 둘 저장
        ExamAnswerEntity late = insert(kim, essay, a -> a.setAnsweredAt(BASE.plusSeconds(2)));
        ExamAnswerEntity early = insert(lee, essay, a -> a.setAnsweredAt(BASE.plusSeconds(1)));

        //2. 정렬 값대로인지 확인
        assertThat(answerMapper.selectEssayList(criteria(ExamAnswerSort.ANSWERED_AT_ASC)))
                .extracting(EssayAnswerEntity::getId).containsExactly(early.getId(), late.getId());
        assertThat(answerMapper.selectEssayList(criteria(ExamAnswerSort.ANSWERED_AT_DESC)))
                .extracting(EssayAnswerEntity::getId).containsExactly(late.getId(), early.getId());

        //3. 한 건씩 둘째 페이지에 나중 답안이 있고 전체 건수는 2인지 확인
        ExamAnswerQueryCriteria criteria = criteria(ExamAnswerSort.ANSWERED_AT_ASC);
        criteria.setPage(new PageQuery<>(1, 1, ExamAnswerSort.ANSWERED_AT_ASC));
        assertThat(answerMapper.selectEssayList(criteria)).extracting(EssayAnswerEntity::getId)
                .containsExactly(late.getId());
        assertThat(answerMapper.selectEssayCount(criteria)).isEqualTo(2);
    }

    // ---------- selectExportList ----------

    @Test
    void selectExportList는_제출된_응시의_모든_유형의_답안을_시작한_순서와_문항의_순서대로_읽는다() {
        //1. 두 응시의 답안을 다른 순서로 저장하고 진행 중인 응시의 답안도 저장
        insert(lee, essay, a -> a.setAnswerText(null));
        insert(kim, essay, a -> a.setScore(55));
        insert(kim, multiple, a -> {
            a.setAnswerText("1");
            a.setCorrect(true);
            a.setScore(40);
        });
        insert(insertAttempt(examId, "박학습", 1, AttemptStatus.IN_PROGRESS, BASE), essay, a -> { });

        //2. 먼저 시작한 응시부터 문항의 순서대로 모든 필드가 조회되는지 확인
        assertThat(answerMapper.selectExportList(examId, null, PageQuery.of(0, 10)))
                .extracting(ExamAnswerExportEntity::getAttemptId, ExamAnswerExportEntity::getUserName,
                        ExamAnswerExportEntity::getAttemptNo, ExamAnswerExportEntity::getQuestionOrder,
                        ExamAnswerExportEntity::getType, ExamAnswerExportEntity::getQuestion,
                        ExamAnswerExportEntity::getAnswerText, ExamAnswerExportEntity::getCorrect,
                        ExamAnswerExportEntity::getScore, ExamAnswerExportEntity::getPoints)
                .containsExactly(tuple(kim, "김학습", 2, 1, QuestionType.MULTIPLE, "고르라", "1", true, 40, 40),
                        tuple(kim, "김학습", 2, 2, QuestionType.ESSAY, "서술하라", "답", null, 55, 60),
                        tuple(lee, "이학습", 1, 2, QuestionType.ESSAY, "서술하라", null, null, null, 60));

        //3. 채점 여부와 조회 범위가 적용되는지 확인
        assertThat(answerMapper.selectExportList(examId, true, PageQuery.of(0, 10))).hasSize(2);
        assertThat(answerMapper.selectExportList(examId, false, PageQuery.of(0, 10)))
                .extracting(ExamAnswerExportEntity::getAttemptId)
                .containsExactly(lee);
        assertThat(answerMapper.selectExportList(examId, null, PageQuery.of(0, 1))).hasSize(1);
        assertThat(answerMapper.selectExportList(examId, null, PageQuery.of(1, 1)))
                .extracting(ExamAnswerExportEntity::getAttemptId, ExamAnswerExportEntity::getQuestionOrder)
                .containsExactly(tuple(kim, 2));
    }

    /** 채점 여부에 일치하는 서술형 답안의 ID. 건수도 같은 조건으로 세는지 함께 확인한다. */
    private List<UUID> essayIds(Boolean graded) {
        ExamAnswerQueryCriteria criteria = criteria(ExamAnswerSort.ANSWERED_AT_ASC);
        criteria.setGraded(graded);
        List<UUID> ids = answerMapper.selectEssayList(criteria).stream().map(EssayAnswerEntity::getId).toList();
        assertThat(answerMapper.selectEssayCount(criteria)).isEqualTo(ids.size());
        return ids;
    }

    private ExamAnswerQueryCriteria criteria(ExamAnswerSort sort) {
        ExamAnswerQueryCriteria criteria = new ExamAnswerQueryCriteria();
        criteria.setExamId(examId);
        criteria.setPage(new PageQuery<>(0, 20, sort));
        return criteria;
    }

    /** 모든 필드를 채운 답안. 저장하지 않은 상태로 반환한다. */
    private ExamAnswerEntity fullAnswer() {
        ExamAnswerEntity answer = new ExamAnswerEntity();
        answer.setId(UuidV7.next());
        answer.setAttemptId(kim);
        answer.setQuestionId(essay);
        answer.setAnswerText("모든 필드");
        answer.setCorrect(true);
        answer.setScore(33);
        answer.setFeedback("피드백");
        answer.setGradedBy(UUID.randomUUID());
        answer.setAnsweredAt(BASE.plusSeconds(100));
        answer.setUpdatedAt(BASE.plusSeconds(200));
        return answer;
    }

    /** 채점하지 않은 답안에서 필요한 값만 변경하여 저장한다. */
    private ExamAnswerEntity insert(UUID attemptId, UUID questionId, Consumer<ExamAnswerEntity> values) {
        ExamAnswerEntity answer = new ExamAnswerEntity();
        answer.setId(UuidV7.next());
        answer.setAttemptId(attemptId);
        answer.setQuestionId(questionId);
        answer.setAnswerText("답");
        answer.setAnsweredAt(BASE);
        answer.setUpdatedAt(BASE);
        values.accept(answer);
        answerMapper.insert(answer);
        return answer;
    }

    private UUID insertQuestion(UUID examId, QuestionType type, String question, int points, int sortOrder) {
        UUID questionId = UUID.randomUUID();
        jdbc.update("INSERT INTO EXAM_QUESTION (ID, EXAM_ID, TYPE, QUESTION, POINTS, SORT_ORDER) VALUES (?, ?, ?, ?, ?, ?)",
                questionId, examId, type.name(), question, points, sortOrder);
        return questionId;
    }

    /** 응시자와 그 수강 건, 응시를 저장한다. */
    private UUID insertAttempt(UUID examId, String userName, int attemptNo, AttemptStatus status, Instant startedAt) {
        UUID userId = UUID.randomUUID();
        jdbc.update("INSERT INTO USERS (ID, EMAIL, PASSWORD_HASH, NAME) VALUES (?, ?, '-', ?)", userId,
                userId + "@example.com", userName);
        UUID enrollmentId = UUID.randomUUID();
        jdbc.update("INSERT INTO ENROLLMENT (ID, USER_ID, CLASS_ID, STATUS) VALUES (?, ?, ?, 'ENROLLED')", enrollmentId,
                userId, UUID.randomUUID());
        UUID attemptId = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO EXAM_ATTEMPT (ID, EXAM_ID, ENROLLMENT_ID, ATTEMPT_NO, STATUS, STARTED_AT, EXPIRES_AT)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """, attemptId, examId, enrollmentId, attemptNo, status.name(), startedAt, startedAt);
        return attemptId;
    }
}
