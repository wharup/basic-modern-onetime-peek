package com.example.lms.survey.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.boot.test.autoconfigure.MybatisTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.jdbc.core.JdbcTemplate;

import com.example.lms.common.util.UuidV7;
import com.example.lms.course.repository.dto.SurveyQuestionType;
import com.example.lms.survey.repository.dto.SurveyAnswerCountEntity;
import com.example.lms.survey.repository.dto.SurveyAnswerEntity;
import com.example.lms.survey.repository.dto.SurveyQuestionEntity;
import com.example.lms.survey.repository.dto.SurveyResponseEntity;
import com.example.lms.survey.repository.dto.SurveyTextAnswerEntity;

/** {@link SurveyResponseMapper}의 SQL을 메서드마다 H2에서 확인한다. 업무 규칙은 {@code SurveyResponseServiceTest}가 확인한다. */
@MybatisTest(properties = { "spring.test.database.replace=none",
        "spring.datasource.url=jdbc:h2:mem:lms-survey-response-mapper;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1" })
class SurveyResponseMapperTest {

    @SpringBootConfiguration
    @EnableAutoConfiguration
    static class Config {
    }

    private static final Instant BASE = Instant.parse("2026-01-10T00:00:00Z");

    @Autowired
    SurveyResponseMapper surveyResponseMapper;
    @Autowired
    SurveyMapper surveyMapper;
    @Autowired
    JdbcTemplate jdbc;

    private final UUID surveyId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        jdbc.execute("SET REFERENTIAL_INTEGRITY FALSE");
    }

    // ---------- insert, insertAnswer ----------

    /** 응답과 답변을 한 건씩 조회하는 메서드가 없으므로 저장된 행을 직접 읽어 모든 필드를 확인한다. */
    @Test
    void insert와_insertAnswer는_모든_필드를_저장한다() {
        //1. 모든 필드를 채운 응답과 답변 저장
        SurveyResponseEntity response = new SurveyResponseEntity();
        response.setId(UuidV7.next());
        response.setSurveyId(surveyId);
        response.setEnrollmentId(UUID.randomUUID());
        response.setSubmittedAt(BASE);
        assertThat(surveyResponseMapper.insert(response)).isEqualTo(1);
        SurveyAnswerEntity answer = new SurveyAnswerEntity();
        answer.setId(UuidV7.next());
        answer.setResponseId(response.getId());
        answer.setQuestionId(UUID.randomUUID());
        answer.setRatingValue(4);
        answer.setTextValue("의견");
        assertThat(surveyResponseMapper.insertAnswer(answer)).isEqualTo(1);

        //2. 저장된 응답의 값이 같은지 확인
        jdbc.queryForObject("SELECT * FROM SURVEY_RESPONSE", (rs, rowNo) -> {
            assertThat(rs.getObject("ID", UUID.class)).isEqualTo(response.getId());
            assertThat(rs.getObject("SURVEY_ID", UUID.class)).isEqualTo(surveyId);
            assertThat(rs.getObject("ENROLLMENT_ID", UUID.class)).isEqualTo(response.getEnrollmentId());
            assertThat(rs.getObject("SUBMITTED_AT", Instant.class)).isEqualTo(BASE);
            return rowNo;
        });

        //3. 저장된 답변의 값이 같은지 확인
        jdbc.queryForObject("SELECT * FROM SURVEY_ANSWER", (rs, rowNo) -> {
            assertThat(rs.getObject("ID", UUID.class)).isEqualTo(answer.getId());
            assertThat(rs.getObject("RESPONSE_ID", UUID.class)).isEqualTo(response.getId());
            assertThat(rs.getObject("QUESTION_ID", UUID.class)).isEqualTo(answer.getQuestionId());
            assertThat(rs.getInt("RATING_VALUE")).isEqualTo(4);
            assertThat(rs.getString("TEXT_VALUE")).isEqualTo("의견");
            return rowNo;
        });
    }

    @Test
    void insert는_같은_수강_건의_응답이_이미_있으면_저장하지_않고_0을_반환한다() {
        //1. 같은 수강 건으로 두 번 저장
        UUID enrollmentId = UUID.randomUUID();
        insertResponse(surveyId, enrollmentId);
        SurveyResponseEntity again = new SurveyResponseEntity();
        again.setId(UuidV7.next());
        again.setSurveyId(surveyId);
        again.setEnrollmentId(enrollmentId);
        again.setSubmittedAt(BASE);
        assertThat(surveyResponseMapper.insert(again)).isZero();

        //2. 먼저 저장한 응답만 있는지 확인
        assertThat(surveyResponseMapper.selectCountBySurveyId(surveyId)).isEqualTo(1);
    }

    // ---------- existsBySurveyId, existsBySurveyIdAndEnrollmentId, selectCountBySurveyId ----------

    @Test
    void 응답의_존재_여부와_건수는_그_설문의_응답만_확인한다() {
        //1. 설문에 응답 2건, 다른 설문에 응답 1건 저장
        UUID enrollmentId = UUID.randomUUID();
        UUID otherSurveyId = UUID.randomUUID();
        UUID otherEnrollmentId = UUID.randomUUID();
        insertResponse(surveyId, enrollmentId);
        insertResponse(surveyId, UUID.randomUUID());
        insertResponse(otherSurveyId, otherEnrollmentId);

        //2. 설문의 응답이 있는지와 건수를 확인
        assertThat(surveyResponseMapper.existsBySurveyId(surveyId)).isTrue();
        assertThat(surveyResponseMapper.selectCountBySurveyId(surveyId)).isEqualTo(2);
        assertThat(surveyResponseMapper.existsBySurveyId(UUID.randomUUID())).isFalse();
        assertThat(surveyResponseMapper.selectCountBySurveyId(UUID.randomUUID())).isZero();

        //3. 수강 건마다 응답 여부를 따로 확인하는지 확인
        assertThat(surveyResponseMapper.existsBySurveyIdAndEnrollmentId(surveyId, enrollmentId)).isTrue();
        assertThat(surveyResponseMapper.existsBySurveyIdAndEnrollmentId(surveyId, otherEnrollmentId)).isFalse();
    }

    // ---------- selectAnswerCounts ----------

    @Test
    void selectAnswerCounts는_평점과_선택_문항의_값별_건수를_센다() {
        //1. 응답 3건이 평점, 선택, 서술 문항에 답한 상황 저장
        UUID rating = insertQuestion(surveyId, SurveyQuestionType.RATING, 1);
        UUID choice = insertQuestion(surveyId, SurveyQuestionType.CHOICE, 2);
        UUID text = insertQuestion(surveyId, SurveyQuestionType.TEXT, 3);
        for (int i = 0; i < 3; i++) {
            UUID responseId = insertResponse(surveyId, UUID.randomUUID());
            insertAnswer(responseId, rating, i == 0 ? 5 : 4, null);
            insertAnswer(responseId, choice, null, i == 0 ? "강의" : "실습");
            insertAnswer(responseId, text, null, "의견");
        }

        //2. 서술 문항을 제외하고 문항의 값마다 건수를 세는지 확인
        assertThat(surveyResponseMapper.selectAnswerCounts(surveyId))
                .extracting(SurveyAnswerCountEntity::getQuestionId, SurveyAnswerCountEntity::getRatingValue,
                        SurveyAnswerCountEntity::getTextValue, SurveyAnswerCountEntity::getAnswerCount)
                .containsExactlyInAnyOrder(tuple(rating, 4, null, 2L), tuple(rating, 5, null, 1L),
                        tuple(choice, null, "실습", 2L), tuple(choice, null, "강의", 1L));
    }

    @Test
    void 집계는_다른_설문의_답변을_포함하지_않는다() {
        //1. 다른 설문의 평점 답변과 서술 답변 저장
        UUID otherSurveyId = UUID.randomUUID();
        UUID responseId = insertResponse(otherSurveyId, UUID.randomUUID());
        insertAnswer(responseId, insertQuestion(otherSurveyId, SurveyQuestionType.RATING, 1), 5, null);
        insertAnswer(responseId, insertQuestion(otherSurveyId, SurveyQuestionType.TEXT, 2), null, "의견");

        //2. 이 설문의 집계는 비어 있는지 확인
        assertThat(surveyResponseMapper.selectAnswerCounts(surveyId)).isEmpty();
        assertThat(surveyResponseMapper.selectTextAnswers(surveyId, 100)).isEmpty();
    }

    // ---------- selectTextAnswers ----------

    @Test
    void selectTextAnswers는_서술_문항의_답변을_제출한_순서가_아니라_내용의_순서로_조회한다() {
        //1. 평점 답변과 함께 서술 답변을 내용의 순서와 다르게 저장
        UUID rating = insertQuestion(surveyId, SurveyQuestionType.RATING, 1);
        UUID text = insertQuestion(surveyId, SurveyQuestionType.TEXT, 2);
        for (String value : List.of("다", "가", "나")) {
            UUID responseId = insertResponse(surveyId, UUID.randomUUID());
            insertAnswer(responseId, rating, 5, null);
            insertAnswer(responseId, text, null, value);
        }

        //2. 서술 답변만 내용의 순서로 조회되는지 확인
        assertThat(surveyResponseMapper.selectTextAnswers(surveyId, 100))
                .extracting(SurveyTextAnswerEntity::getQuestionId, SurveyTextAnswerEntity::getTextValue)
                .containsExactly(tuple(text, "가"), tuple(text, "나"), tuple(text, "다"));
    }

    @Test
    void selectTextAnswers는_문항마다_먼저_제출된_limit건만_조회한다() {
        //1. 서술 문항 2개에 답변을 3건씩 저장
        UUID first = insertQuestion(surveyId, SurveyQuestionType.TEXT, 1);
        UUID second = insertQuestion(surveyId, SurveyQuestionType.TEXT, 2);
        // 먼저 제출된 순서는 답변의 ID로 정하므로 ID의 순서를 직접 정한다
        List<String> values = List.of("다", "나", "가");
        for (int i = 0; i < values.size(); i++) {
            UUID responseId = insertResponse(surveyId, UUID.randomUUID());
            insertAnswer(new UUID(0x019b000000007000L, i), responseId, first, null, values.get(i));
            insertAnswer(new UUID(0x019b000000007001L, i), responseId, second, null, values.get(i));
        }

        //2. 상한이 2건이면 문항마다 먼저 제출된 2건이 조회되는지 확인
        List<SurveyTextAnswerEntity> answers = surveyResponseMapper.selectTextAnswers(surveyId, 2);
        for (UUID questionId : List.of(first, second)) {
            assertThat(answers).filteredOn(answer -> answer.getQuestionId().equals(questionId))
                    .extracting(SurveyTextAnswerEntity::getTextValue).containsExactly("나", "다");
        }
    }

    // ---------- 준비 ----------

    private UUID insertQuestion(UUID ownerId, SurveyQuestionType type, int sortOrder) {
        SurveyQuestionEntity question = new SurveyQuestionEntity();
        question.setId(UuidV7.next());
        question.setSurveyId(ownerId);
        question.setType(type);
        question.setQuestion("문항");
        question.setSortOrder(sortOrder);
        question.setCreatedAt(BASE);
        surveyMapper.insertQuestion(question);
        return question.getId();
    }

    private UUID insertResponse(UUID respondedSurveyId, UUID enrollmentId) {
        SurveyResponseEntity response = new SurveyResponseEntity();
        response.setId(UuidV7.next());
        response.setSurveyId(respondedSurveyId);
        response.setEnrollmentId(enrollmentId);
        response.setSubmittedAt(BASE);
        surveyResponseMapper.insert(response);
        return response.getId();
    }

    private void insertAnswer(UUID responseId, UUID questionId, Integer ratingValue, String textValue) {
        insertAnswer(UUID.randomUUID(), responseId, questionId, ratingValue, textValue);
    }

    private void insertAnswer(UUID id, UUID responseId, UUID questionId, Integer ratingValue, String textValue) {
        SurveyAnswerEntity answer = new SurveyAnswerEntity();
        answer.setId(id);
        answer.setResponseId(responseId);
        answer.setQuestionId(questionId);
        answer.setRatingValue(ratingValue);
        answer.setTextValue(textValue);
        surveyResponseMapper.insertAnswer(answer);
    }
}
