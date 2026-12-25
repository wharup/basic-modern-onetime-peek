package com.example.lms.learning.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.boot.test.autoconfigure.MybatisTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.jdbc.core.JdbcTemplate;

import com.example.lms.common.util.UuidV7;
import com.example.lms.course.repository.dto.QuestionType;
import com.example.lms.learning.repository.dto.ExamQuestionEntity;

/** {@link ExamQuestionMapper}의 SQL을 H2에서 확인한다. 업무 규칙은 {@code ExamServiceTest}가 확인한다. */
@MybatisTest(properties = { "spring.test.database.replace=none",
        "spring.datasource.url=jdbc:h2:mem:lms-exam-question-mapper;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1" })
class ExamQuestionMapperTest {

    @SpringBootConfiguration
    @EnableAutoConfiguration
    static class Config {
    }

    @Autowired
    ExamQuestionMapper questionMapper;
    @Autowired
    JdbcTemplate jdbc;

    private static final Instant BASE = Instant.parse("2026-03-01T00:00:00Z");

    private final UUID examId = UUID.randomUUID();
    private final UUID otherExamId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        jdbc.execute("SET REFERENTIAL_INTEGRITY FALSE");
    }

    /** SELECT에서 컬럼을 빠뜨리면 오류 없이 값만 비므로, 모든 필드를 채워 넣고 그대로 조회되는지 확인한다. */
    @Test
    void selectById와_selectListByExamId는_insert로_저장한_모든_필드를_그대로_읽는다() {
        //1. 모든 필드를 채운 문항 저장
        ExamQuestionEntity question = fullQuestion(examId, 1);
        assertThat(questionMapper.insert(question)).isEqualTo(1);

        //2. 저장한 값과 같은지 확인
        assertThat(questionMapper.selectById(question.getId())).usingRecursiveComparison().isEqualTo(question);
        assertThat(questionMapper.selectListByExamId(examId)).usingRecursiveFieldByFieldElementComparator()
                .containsExactly(question);

        //3. 없는 ID는 null인지 확인
        assertThat(questionMapper.selectById(UUID.randomUUID())).isNull();
    }

    @Test
    void selectListByExamId는_그_시험의_문항만_정렬_순서대로_읽는다() {
        //1. 정렬 순서와 다른 순서로 저장하고 다른 시험의 문항도 저장
        ExamQuestionEntity third = insert(examId, 3);
        ExamQuestionEntity first = insert(examId, 1);
        ExamQuestionEntity second = insert(examId, 2);
        insert(otherExamId, 1);

        //2. 그 시험의 문항만 정렬 순서대로인지 확인
        assertThat(questionMapper.selectListByExamId(examId)).extracting(ExamQuestionEntity::getId)
                .containsExactly(first.getId(), second.getId(), third.getId());
    }

    @Test
    void update는_소속_시험과_생성_일시를_뺀_모든_값을_변경한다() {
        //1. 문항 둘 저장
        ExamQuestionEntity before = insert(examId, 1);
        ExamQuestionEntity other = insert(examId, 2);

        //2. 모든 필드를 변경하여 저장. 선택지와 정답은 null로 변경한다
        ExamQuestionEntity after = fullQuestion(otherExamId, 3);
        after.setId(before.getId());
        after.setType(QuestionType.ESSAY);
        after.setQuestion("변경한 문항");
        after.setChoicesJson(null);
        after.setAnswer(null);
        after.setPoints(99);
        after.setCreatedAt(BASE.plusSeconds(100));
        assertThat(questionMapper.update(after)).isEqualTo(1);

        //3. 변경하지 않는 컬럼을 뺀 모든 값이 저장되었는지 확인
        ExamQuestionEntity saved = questionMapper.selectById(before.getId());
        assertThat(saved).usingRecursiveComparison().ignoringFields("examId", "createdAt").isEqualTo(after);
        assertThat(saved).usingRecursiveComparison().comparingOnlyFields("examId", "createdAt").isEqualTo(before);

        //4. 다른 문항은 그대로인지 확인
        assertThat(questionMapper.selectById(other.getId())).usingRecursiveComparison().isEqualTo(other);
    }

    @Test
    void delete는_그_문항만_deleteByExamId는_그_시험의_문항만_삭제한다() {
        //1. 한 시험의 문항 셋과 다른 시험의 문항 저장
        ExamQuestionEntity question = insert(examId, 1);
        insert(examId, 2);
        insert(examId, 3);
        insert(otherExamId, 1);

        //2. 문항 하나를 삭제하면 나머지가 남는지 확인
        assertThat(questionMapper.delete(question.getId())).isEqualTo(1);
        assertThat(questionMapper.selectById(question.getId())).isNull();
        assertThat(questionMapper.selectListByExamId(examId)).hasSize(2);

        //3. 시험의 문항을 모두 삭제해도 다른 시험의 문항은 남는지 확인
        assertThat(questionMapper.deleteByExamId(examId)).isEqualTo(2);
        assertThat(questionMapper.selectListByExamId(examId)).isEmpty();
        assertThat(questionMapper.selectListByExamId(otherExamId)).hasSize(1);
    }

    @Test
    void existsBySortOrder는_그_시험에서_자신을_제외하고_찾는다() {
        //1. 정렬 순서 1을 사용하는 문항 준비
        ExamQuestionEntity question = insert(examId, 1);
        insert(otherExamId, 2);

        //2. 등록할 때는 같은 시험의 같은 순서만 있는 것으로 판단하는지 확인
        assertThat(questionMapper.existsBySortOrder(examId, 1, null)).isTrue();
        assertThat(questionMapper.existsBySortOrder(examId, 2, null)).isFalse();

        //3. 수정할 때는 자신의 순서를 제외하는지 확인
        assertThat(questionMapper.existsBySortOrder(examId, 1, question.getId())).isFalse();
        assertThat(questionMapper.existsBySortOrder(examId, 1, UUID.randomUUID())).isTrue();
    }

    private ExamQuestionEntity insert(UUID examId, int sortOrder) {
        ExamQuestionEntity question = fullQuestion(examId, sortOrder);
        questionMapper.insert(question);
        return question;
    }

    /** 모든 필드를 채운 문항. 저장하지 않은 상태로 반환한다. */
    private static ExamQuestionEntity fullQuestion(UUID examId, int sortOrder) {
        ExamQuestionEntity question = new ExamQuestionEntity();
        question.setId(UuidV7.next());
        question.setExamId(examId);
        question.setType(QuestionType.MULTIPLE);
        question.setQuestion("문항");
        question.setChoicesJson("[\"가\",\"나\"]");
        question.setAnswer("2");
        question.setPoints(10);
        question.setSortOrder(sortOrder);
        question.setCreatedAt(BASE);
        return question;
    }
}
