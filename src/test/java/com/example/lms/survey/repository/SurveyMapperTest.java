package com.example.lms.survey.repository;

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

import com.example.lms.common.util.UuidV7;
import com.example.lms.course.repository.dto.SurveyQuestionType;
import com.example.lms.survey.repository.dto.SurveyEntity;
import com.example.lms.survey.repository.dto.SurveyOverviewEntity;
import com.example.lms.survey.repository.dto.SurveyQuestionEntity;
import com.example.lms.survey.repository.dto.SurveyResponseEntity;

/** {@link SurveyMapper}의 SQL을 메서드마다 H2에서 확인한다. 업무 규칙은 {@code SurveyServiceTest}가 확인한다. */
@MybatisTest(properties = { "spring.test.database.replace=none",
        "spring.datasource.url=jdbc:h2:mem:lms-survey-mapper;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1" })
class SurveyMapperTest {

    @SpringBootConfiguration
    @EnableAutoConfiguration
    static class Config {
    }

    private static final Instant BASE = Instant.parse("2026-01-10T00:00:00Z");

    @Autowired
    SurveyMapper surveyMapper;
    @Autowired
    SurveyResponseMapper surveyResponseMapper;
    @Autowired
    JdbcTemplate jdbc;

    private final UUID currentUserId = UUID.randomUUID();
    private final UUID classId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        jdbc.execute("SET REFERENTIAL_INTEGRITY FALSE");
    }

    // ---------- insert, selectById, selectByIdAndEnrollmentId ----------

    /** SELECT에서 컬럼을 빠뜨리면 오류 없이 값만 비므로, 모든 필드를 채워 넣고 그대로 조회되는지 확인한다. */
    @Test
    void selectById와_selectByIdAndEnrollmentId는_insert로_저장한_모든_필드를_그대로_읽는다() {
        //1. 모든 필드를 채운 설문과 그 차수의 수강 건 저장
        SurveyEntity survey = fullSurvey();
        assertThat(surveyMapper.insert(survey)).isEqualTo(1);
        UUID enrollmentId = insertEnrollment(classId, currentUserId, "ENROLLED", BASE);

        //2. 두 조회가 저장한 값과 같은지 확인
        assertThat(surveyMapper.selectById(survey.getId())).usingRecursiveComparison().isEqualTo(survey);
        assertThat(surveyMapper.selectByIdAndEnrollmentId(survey.getId(), enrollmentId)).usingRecursiveComparison()
                .isEqualTo(survey);
    }

    @Test
    void selectById는_없는_ID면_null이다() {
        //1. 없는 ID를 조회하면 null인지 확인
        assertThat(surveyMapper.selectById(UUID.randomUUID())).isNull();
    }

    @Test
    void selectByIdAndEnrollmentId는_수강_건의_차수에_속한_설문이_아니면_null이다() {
        //1. 설문과 다른 차수의 수강 건 저장
        SurveyEntity survey = insert("설문", s -> { });
        UUID otherEnrollmentId = insertEnrollment(UUID.randomUUID(), currentUserId, "ENROLLED", BASE);

        //2. 다른 차수의 수강 건이나 없는 수강 건으로 조회하면 null인지 확인
        assertThat(surveyMapper.selectByIdAndEnrollmentId(survey.getId(), otherEnrollmentId)).isNull();
        assertThat(surveyMapper.selectByIdAndEnrollmentId(survey.getId(), UUID.randomUUID())).isNull();

        //3. 없는 설문이면 null인지 확인
        UUID enrollmentId = insertEnrollment(classId, currentUserId, "ENROLLED", BASE);
        assertThat(surveyMapper.selectByIdAndEnrollmentId(UUID.randomUUID(), enrollmentId)).isNull();
    }

    // ---------- selectListByClassId, selectOverviewById ----------

    /** SELECT에서 컬럼을 빠뜨리면 오류 없이 값만 비므로, 모든 필드를 채워 넣고 그대로 조회되는지 확인한다. */
    @Test
    void selectListByClassId와_selectOverviewById는_모든_필드를_응답_수와_제출_여부와_함께_읽는다() {
        //1. 모든 필드를 채운 설문과 현재 사용자의 응답 저장
        SurveyEntity survey = fullSurvey();
        surveyMapper.insert(survey);
        insertResponse(survey, insertEnrollment(classId, currentUserId, "ENROLLED", BASE));

        //2. 저장한 값에 응답 수와 제출 여부가 더해져 조회되는지 확인
        SurveyOverviewEntity expected = new SurveyOverviewEntity();
        expected.setId(survey.getId());
        expected.setClassId(classId);
        expected.setTitle(survey.getTitle());
        expected.setRequired(true);
        expected.setOpenAt(survey.getOpenAt());
        expected.setCloseAt(survey.getCloseAt());
        expected.setResponseCount(1);
        expected.setSubmitted(true);
        assertThat(surveyMapper.selectOverviewById(survey.getId(), currentUserId)).usingRecursiveComparison()
                .isEqualTo(expected);
        assertThat(surveyMapper.selectListByClassId(classId, currentUserId)).usingRecursiveFieldByFieldElementComparator()
                .containsExactly(expected);
    }

    @Test
    void selectListByClassId는_그_차수의_설문만_응답_시작_일시의_순서로_조회한다() {
        //1. 응답 시작 일시가 다른 설문을 뒤섞어 저장하고 다른 차수의 설문도 저장
        insert("셋째", s -> s.setOpenAt(BASE.plus(3, ChronoUnit.DAYS)));
        insert("첫째", s -> s.setOpenAt(BASE.plus(1, ChronoUnit.DAYS)));
        insert("둘째", s -> s.setOpenAt(BASE.plus(2, ChronoUnit.DAYS)));
        insert("다른 차수", s -> s.setClassId(UUID.randomUUID()));

        //2. 그 차수의 설문만 응답 시작 일시가 빠른 순서로 조회되는지 확인
        assertThat(surveyMapper.selectListByClassId(classId, currentUserId)).extracting(SurveyOverviewEntity::getTitle)
                .containsExactly("첫째", "둘째", "셋째");
    }

    @Test
    void 응답_수는_그_설문의_모든_응답을_센다() {
        //1. 다른 사용자 2명이 응답한 설문과 응답이 없는 설문 저장
        SurveyEntity responded = insert("응답 있음", s -> s.setOpenAt(BASE));
        SurveyEntity empty = insert("응답 없음", s -> s.setOpenAt(BASE.plus(1, ChronoUnit.DAYS)));
        insertResponse(responded, insertEnrollment(classId, UUID.randomUUID(), "ENROLLED", BASE));
        insertResponse(responded, insertEnrollment(classId, UUID.randomUUID(), "COMPLETED", BASE));

        //2. 설문마다 자기 응답만 세는지 확인
        assertThat(surveyMapper.selectListByClassId(classId, currentUserId))
                .extracting(SurveyOverviewEntity::getResponseCount).containsExactly(2L, 0L);
        assertThat(surveyMapper.selectOverviewById(empty.getId(), currentUserId).getResponseCount()).isZero();
    }

    @Test
    void 제출_여부는_현재_사용자가_응답한_설문만_true이다() {
        //1. 현재 사용자가 응답한 설문과 다른 수강생만 응답한 설문 저장
        SurveyEntity submitted = insert("본인 응답", s -> s.setOpenAt(BASE));
        SurveyEntity others = insert("다른 수강생 응답", s -> s.setOpenAt(BASE.plus(1, ChronoUnit.DAYS)));
        insertResponse(submitted, insertEnrollment(classId, currentUserId, "COMPLETED", BASE));
        insertResponse(others, insertEnrollment(classId, UUID.randomUUID(), "ENROLLED", BASE));

        //2. 본인이 응답한 설문만 제출한 상태인지 확인
        assertThat(surveyMapper.selectListByClassId(classId, currentUserId))
                .extracting(SurveyOverviewEntity::isSubmitted).containsExactly(true, false);

        //3. 수강하지 않는 사용자에게는 모두 제출하지 않은 상태인지 확인
        assertThat(surveyMapper.selectListByClassId(classId, UUID.randomUUID()))
                .extracting(SurveyOverviewEntity::isSubmitted).containsExactly(false, false);
    }

    @Test
    void 제출_여부는_가장_최근에_수강한_건을_기준으로_한다() {
        //1. 예전 수강 건으로만 응답하고 같은 차수를 다시 수강하는 상황 저장
        SurveyEntity survey = insert("설문", s -> { });
        insertResponse(survey, insertEnrollment(classId, currentUserId, "COMPLETED", BASE));
        UUID latest = insertEnrollment(classId, currentUserId, "ENROLLED", BASE.plus(1, ChronoUnit.DAYS));

        //2. 새 수강 건으로 응답하지 않았으면 제출하지 않은 상태인지 확인
        assertThat(surveyMapper.selectOverviewById(survey.getId(), currentUserId).isSubmitted()).isFalse();

        //3. 새 수강 건으로 응답하면 제출한 상태인지 확인
        insertResponse(survey, latest);
        assertThat(surveyMapper.selectOverviewById(survey.getId(), currentUserId).isSubmitted()).isTrue();
    }

    @Test
    void 제출_여부는_취소된_수강_건을_기준으로_삼지_않는다() {
        //1. 수강 중인 건으로 응답하고 그보다 나중에 취소된 신청이 있는 상황 저장
        SurveyEntity survey = insert("설문", s -> { });
        insertResponse(survey, insertEnrollment(classId, currentUserId, "ENROLLED", BASE));
        insertEnrollment(classId, currentUserId, "CANCELED", BASE.plus(1, ChronoUnit.DAYS));

        //2. 제출한 상태인지 확인
        assertThat(surveyMapper.selectOverviewById(survey.getId(), currentUserId).isSubmitted()).isTrue();
    }

    // ---------- update ----------

    @Test
    void update는_제목과_필수_여부와_응답_기간과_수정_일시를_저장하고_차수는_저장하지_않는다() {
        //1. 저장한 설문의 모든 값을 변경하여 저장
        SurveyEntity survey = insert("변경 전", s -> { });
        SurveyEntity changed = surveyMapper.selectById(survey.getId());
        changed.setClassId(UUID.randomUUID());
        changed.setTitle("변경 후");
        changed.setRequired(true);
        changed.setOpenAt(BASE.plus(5, ChronoUnit.DAYS));
        changed.setCloseAt(BASE.plus(6, ChronoUnit.DAYS));
        changed.setUpdatedAt(BASE.plus(7, ChronoUnit.DAYS));
        assertThat(surveyMapper.update(changed, BASE)).isEqualTo(1);

        //2. 차수만 그대로이고 나머지는 변경되었는지 확인
        changed.setClassId(classId);
        assertThat(surveyMapper.selectById(survey.getId())).usingRecursiveComparison().isEqualTo(changed);
    }

    @Test
    void update는_다른_설문을_변경하지_않는다() {
        //1. 설문 2개 가운데 하나 수정
        SurveyEntity survey = insert("수정할 설문", s -> { });
        SurveyEntity other = insert("다른 설문", s -> { });
        survey.setTitle("수정한 설문");
        surveyMapper.update(survey, BASE);

        //2. 다른 설문은 그대로인지 확인
        assertThat(surveyMapper.selectById(other.getId())).usingRecursiveComparison().isEqualTo(other);
    }

    @Test
    void update는_지금의_수정_일시가_expectedUpdatedAt과_다르면_변경하지_않는다() {
        //1. 조회한 뒤 다른 요청이 수정한 것처럼 예전 수정 일시로 저장
        SurveyEntity survey = insert("설문", s -> s.setUpdatedAt(BASE.plus(1, ChronoUnit.DAYS)));
        survey.setTitle("변경 후");
        assertThat(surveyMapper.update(survey, BASE)).isZero();

        //2. 제목이 그대로인지 확인
        assertThat(surveyMapper.selectById(survey.getId()).getTitle()).isEqualTo("설문");
    }

    // ---------- delete ----------

    @Test
    void delete는_그_설문만_삭제한다() {
        //1. 설문 2개 가운데 하나 삭제
        SurveyEntity survey = insert("삭제할 설문", s -> { });
        SurveyEntity other = insert("다른 설문", s -> { });
        assertThat(surveyMapper.delete(survey.getId())).isEqualTo(1);

        //2. 그 설문만 삭제되었는지 확인
        assertThat(surveyMapper.selectById(survey.getId())).isNull();
        assertThat(surveyMapper.selectById(other.getId())).isNotNull();

        //3. 이미 삭제한 설문이면 0을 반환하는지 확인
        assertThat(surveyMapper.delete(survey.getId())).isZero();
    }

    // ---------- existsLearner ----------

    @Test
    void existsLearner는_수강_중이거나_수료한_차수만_true이다() {
        //1. 수강 상태마다 차수를 하나씩 저장하고 확인
        for (String status : List.of("ENROLLED", "COMPLETED")) {
            assertThat(surveyMapper.existsLearner(enrolledClass(status), currentUserId)).as(status).isTrue();
        }
        for (String status : List.of("APPLIED", "WAITING", "CANCELED", "EXPIRED")) {
            assertThat(surveyMapper.existsLearner(enrolledClass(status), currentUserId)).as(status).isFalse();
        }

        //2. 다른 사용자가 수강하는 차수와 없는 차수는 false인지 확인
        insertEnrollment(classId, UUID.randomUUID(), "ENROLLED", BASE);
        assertThat(surveyMapper.existsLearner(classId, currentUserId)).isFalse();
        assertThat(surveyMapper.existsLearner(UUID.randomUUID(), currentUserId)).isFalse();
    }

    // ---------- existsRequiredUnsubmitted ----------

    @Test
    void existsRequiredUnsubmitted는_응답하지_않은_필수_설문이_남아_있으면_true이다() {
        //1. 필수 설문 2개와 필수가 아닌 설문, 수강 건 저장
        SurveyEntity first = insert("필수 1", s -> s.setRequired(true));
        SurveyEntity second = insert("필수 2", s -> s.setRequired(true));
        insert("선택", s -> { });
        UUID enrollmentId = insertEnrollment(classId, currentUserId, "ENROLLED", BASE);

        //2. 하나만 응답하면 남아 있는지 확인
        insertResponse(first, enrollmentId);
        assertThat(surveyMapper.existsRequiredUnsubmitted(enrollmentId)).isTrue();

        //3. 필수 설문에 모두 응답하면 필수가 아닌 설문이 남아도 false인지 확인
        insertResponse(second, enrollmentId);
        assertThat(surveyMapper.existsRequiredUnsubmitted(enrollmentId)).isFalse();
    }

    @Test
    void existsRequiredUnsubmitted는_다른_수강_건의_응답과_다른_차수의_설문을_구분한다() {
        //1. 같은 차수의 다른 수강생만 필수 설문에 응답한 상황 저장
        SurveyEntity survey = insert("필수", s -> s.setRequired(true));
        UUID enrollmentId = insertEnrollment(classId, currentUserId, "ENROLLED", BASE);
        UUID otherEnrollmentId = insertEnrollment(classId, UUID.randomUUID(), "ENROLLED", BASE);
        insertResponse(survey, otherEnrollmentId);

        //2. 응답하지 않은 수강 건만 남아 있는지 확인
        assertThat(surveyMapper.existsRequiredUnsubmitted(enrollmentId)).isTrue();
        assertThat(surveyMapper.existsRequiredUnsubmitted(otherEnrollmentId)).isFalse();

        //3. 다른 차수의 필수 설문은 세지 않는지 확인
        insert("다른 차수의 필수", s -> {
            s.setClassId(UUID.randomUUID());
            s.setRequired(true);
        });
        assertThat(surveyMapper.existsRequiredUnsubmitted(otherEnrollmentId)).isFalse();
    }

    @Test
    void existsRequiredUnsubmitted는_필수_설문이_없는_차수이면_false이다() {
        //1. 필수가 아닌 설문만 있는 차수의 수강 건 저장
        insert("선택", s -> { });
        UUID enrollmentId = insertEnrollment(classId, currentUserId, "ENROLLED", BASE);

        //2. 응답하지 않은 필수 설문이 없는지 확인
        assertThat(surveyMapper.existsRequiredUnsubmitted(enrollmentId)).isFalse();
    }

    // ---------- 문항 ----------

    /** SELECT에서 컬럼을 빠뜨리면 오류 없이 값만 비므로, 모든 필드를 채워 넣고 그대로 조회되는지 확인한다. */
    @Test
    void selectQuestionsBySurveyId는_insertQuestion으로_저장한_모든_필드를_그대로_읽는다() {
        //1. 모든 필드를 채운 문항 저장
        SurveyQuestionEntity question = new SurveyQuestionEntity();
        question.setId(UuidV7.next());
        question.setSurveyId(UUID.randomUUID());
        question.setType(SurveyQuestionType.CHOICE);
        question.setQuestion("좋았던 점");
        question.setChoicesJson("[\"실습\",\"강의\"]");
        question.setSortOrder(7);
        question.setCreatedAt(BASE);
        assertThat(surveyMapper.insertQuestion(question)).isEqualTo(1);

        //2. 저장한 값과 같은지 확인
        assertThat(surveyMapper.selectQuestionsBySurveyId(question.getSurveyId()))
                .usingRecursiveFieldByFieldElementComparator().containsExactly(question);
    }

    @Test
    void selectQuestionsBySurveyId는_그_설문의_문항만_정렬_순서대로_조회한다() {
        //1. 문항을 정렬 순서와 다르게 저장하고 다른 설문의 문항도 저장
        UUID surveyId = UUID.randomUUID();
        insertQuestion(surveyId, "셋째", 10);
        insertQuestion(surveyId, "첫째", 1);
        insertQuestion(surveyId, "둘째", 2);
        insertQuestion(UUID.randomUUID(), "다른 설문", 1);

        //2. 그 설문의 문항만 정렬 순서대로 조회되는지 확인
        assertThat(questionsOf(surveyId)).containsExactly("첫째", "둘째", "셋째");
    }

    @Test
    void deleteQuestionsBySurveyId는_그_설문의_문항만_모두_삭제한다() {
        //1. 두 설문의 문항 저장
        UUID surveyId = UUID.randomUUID();
        UUID otherSurveyId = UUID.randomUUID();
        insertQuestion(surveyId, "하나", 1);
        insertQuestion(surveyId, "둘", 2);
        insertQuestion(otherSurveyId, "다른 설문", 1);

        //2. 한 설문의 문항을 삭제하면 다른 설문의 문항은 그대로인지 확인
        assertThat(surveyMapper.deleteQuestionsBySurveyId(surveyId)).isEqualTo(2);
        assertThat(questionsOf(surveyId)).isEmpty();
        assertThat(questionsOf(otherSurveyId)).containsExactly("다른 설문");
    }

    // ---------- 준비 ----------

    /** 모든 필드를 기본값과 다르게 채운 설문 */
    private SurveyEntity fullSurvey() {
        SurveyEntity survey = new SurveyEntity();
        survey.setId(UuidV7.next());
        survey.setClassId(classId);
        survey.setTitle("만족도 조사");
        survey.setRequired(true);
        survey.setOpenAt(BASE.plus(1, ChronoUnit.DAYS));
        survey.setCloseAt(BASE.plus(2, ChronoUnit.DAYS));
        survey.setCreatedAt(BASE.plus(3, ChronoUnit.DAYS));
        survey.setUpdatedAt(BASE.plus(4, ChronoUnit.DAYS));
        return survey;
    }

    /** 필수가 아닌 설문에서 필요한 값만 변경하여 저장한다. */
    private SurveyEntity insert(String title, Consumer<SurveyEntity> values) {
        SurveyEntity survey = new SurveyEntity();
        survey.setId(UuidV7.next());
        survey.setClassId(classId);
        survey.setTitle(title);
        survey.setOpenAt(BASE);
        survey.setCloseAt(BASE.plus(30, ChronoUnit.DAYS));
        survey.setCreatedAt(BASE);
        survey.setUpdatedAt(BASE);
        values.accept(survey);
        surveyMapper.insert(survey);
        return survey;
    }

    private void insertQuestion(UUID surveyId, String text, int sortOrder) {
        SurveyQuestionEntity question = new SurveyQuestionEntity();
        question.setId(UuidV7.next());
        question.setSurveyId(surveyId);
        question.setType(SurveyQuestionType.TEXT);
        question.setQuestion(text);
        question.setSortOrder(sortOrder);
        question.setCreatedAt(BASE);
        surveyMapper.insertQuestion(question);
    }

    private List<String> questionsOf(UUID surveyId) {
        return surveyMapper.selectQuestionsBySurveyId(surveyId).stream().map(SurveyQuestionEntity::getQuestion)
                .toList();
    }

    /** 현재 사용자의 수강 건이 그 상태인 새 차수 */
    private UUID enrolledClass(String status) {
        UUID enrolledClassId = UUID.randomUUID();
        insertEnrollment(enrolledClassId, currentUserId, status, BASE);
        return enrolledClassId;
    }

    private UUID insertEnrollment(UUID enrolledClassId, UUID userId, String status, Instant appliedAt) {
        UUID enrollmentId = UUID.randomUUID();
        jdbc.update("INSERT INTO ENROLLMENT (ID, USER_ID, CLASS_ID, STATUS, APPLIED_AT) VALUES (?, ?, ?, ?, ?)",
                enrollmentId, userId, enrolledClassId, status, Timestamp.from(appliedAt));
        return enrollmentId;
    }

    /** 같은 조회를 반복할 때 MyBatis의 1차 캐시가 남지 않도록 응답도 매퍼로 저장한다. */
    private void insertResponse(SurveyEntity survey, UUID enrollmentId) {
        SurveyResponseEntity response = new SurveyResponseEntity();
        response.setId(UuidV7.next());
        response.setSurveyId(survey.getId());
        response.setEnrollmentId(enrollmentId);
        response.setSubmittedAt(BASE);
        surveyResponseMapper.insert(response);
    }
}
