package com.example.lms.development.repository;

import static org.assertj.core.api.Assertions.assertThat;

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
import com.example.lms.course.repository.dto.QuestionType;
import com.example.lms.course.repository.dto.SurveyQuestionType;
import com.example.lms.development.repository.dto.DevAssignmentEntity;
import com.example.lms.development.repository.dto.DevCurriculumCountsEntity;
import com.example.lms.development.repository.dto.DevExamEntity;
import com.example.lms.development.repository.dto.DevExamQuestionEntity;
import com.example.lms.development.repository.dto.DevLessonEntity;
import com.example.lms.development.repository.dto.DevSurveyEntity;
import com.example.lms.development.repository.dto.DevSurveyQuestionEntity;

/** {@link DevCurriculumMapper}의 SQL을 메서드마다 H2에서 확인한다. 업무 규칙은 {@code DevCurriculumServiceTest}가 확인한다. */
@MybatisTest(properties = { "spring.test.database.replace=none",
        "spring.datasource.url=jdbc:h2:mem:lms-dev-curriculum-mapper;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1" })
class DevCurriculumMapperTest {

    @SpringBootConfiguration
    @EnableAutoConfiguration
    static class Config {
    }

    private static final Instant CREATED_AT = Instant.parse("2026-01-10T00:00:00Z");
    private static final Instant UPDATED_AT = Instant.parse("2026-01-11T00:00:00Z");

    private final UUID devCourseId = UUID.randomUUID();
    private final UUID otherDevCourseId = UUID.randomUUID();

    @Autowired
    DevCurriculumMapper curriculumMapper;
    @Autowired
    JdbcTemplate jdbc;

    @BeforeEach
    void setUp() {
        jdbc.execute("SET REFERENTIAL_INTEGRITY FALSE");
    }

    // ---------- insert, select ----------

    /** SELECT에서 컬럼을 빠뜨리면 오류 없이 값만 비므로, 모든 필드를 채워 넣고 그대로 조회되는지 확인한다. */
    @Test
    void 항목의_조회는_저장한_모든_필드를_그대로_읽는다() {
        //1. 차시 확인
        DevLessonEntity lesson = lesson(devCourseId, "차시", 3);
        assertThat(curriculumMapper.insertLesson(lesson)).isEqualTo(1);
        assertThat(curriculumMapper.selectLessonById(lesson.getId())).usingRecursiveComparison().isEqualTo(lesson);
        assertThat(curriculumMapper.selectLessonsByDevCourseId(devCourseId))
                .singleElement().usingRecursiveComparison().isEqualTo(lesson);

        //2. 과제 확인
        DevAssignmentEntity assignment = assignment(devCourseId, "과제", 3);
        assertThat(curriculumMapper.insertAssignment(assignment)).isEqualTo(1);
        assertThat(curriculumMapper.selectAssignmentById(assignment.getId())).usingRecursiveComparison()
                .isEqualTo(assignment);
        assertThat(curriculumMapper.selectAssignmentsByDevCourseId(devCourseId))
                .singleElement().usingRecursiveComparison().isEqualTo(assignment);

        //3. 시험과 문항 확인
        DevExamEntity exam = exam(devCourseId, "시험", 3);
        assertThat(curriculumMapper.insertExam(exam)).isEqualTo(1);
        assertThat(curriculumMapper.selectExamById(exam.getId())).usingRecursiveComparison().isEqualTo(exam);
        assertThat(curriculumMapper.selectExamsByDevCourseId(devCourseId))
                .singleElement().usingRecursiveComparison().isEqualTo(exam);
        DevExamQuestionEntity examQuestion = examQuestion(exam.getId(), "시험 문항", 3);
        assertThat(curriculumMapper.insertExamQuestion(examQuestion)).isEqualTo(1);
        assertThat(curriculumMapper.selectExamQuestionById(examQuestion.getId())).usingRecursiveComparison()
                .isEqualTo(examQuestion);
        assertThat(curriculumMapper.selectExamQuestionsByDevCourseId(devCourseId))
                .singleElement().usingRecursiveComparison().isEqualTo(examQuestion);

        //4. 설문과 문항 확인
        DevSurveyEntity survey = survey(devCourseId, "설문", 3);
        assertThat(curriculumMapper.insertSurvey(survey)).isEqualTo(1);
        assertThat(curriculumMapper.selectSurveyById(survey.getId())).usingRecursiveComparison().isEqualTo(survey);
        assertThat(curriculumMapper.selectSurveysByDevCourseId(devCourseId))
                .singleElement().usingRecursiveComparison().isEqualTo(survey);
        DevSurveyQuestionEntity surveyQuestion = surveyQuestion(survey.getId(), "설문 문항", 3);
        assertThat(curriculumMapper.insertSurveyQuestion(surveyQuestion)).isEqualTo(1);
        assertThat(curriculumMapper.selectSurveyQuestionsByDevCourseId(devCourseId))
                .singleElement().usingRecursiveComparison().isEqualTo(surveyQuestion);
    }

    @Test
    void 항목의_단건_조회는_없는_ID면_null이다() {
        //1. 종류마다 없는 ID를 조회하면 null인지 확인
        UUID unknownId = UUID.randomUUID();
        assertThat(curriculumMapper.selectLessonById(unknownId)).isNull();
        assertThat(curriculumMapper.selectAssignmentById(unknownId)).isNull();
        assertThat(curriculumMapper.selectExamById(unknownId)).isNull();
        assertThat(curriculumMapper.selectExamQuestionById(unknownId)).isNull();
        assertThat(curriculumMapper.selectSurveyById(unknownId)).isNull();
    }

    @Test
    void 항목의_목록_조회는_그_개발과정의_항목만_정렬_순서대로_읽는다() {
        //1. 정렬 순서를 섞은 개발과정의 항목과 다른 개발과정의 항목 저장
        for (int sortOrder : new int[] { 2, 3, 1 }) {
            curriculumMapper.insertLesson(lesson(devCourseId, "차시 " + sortOrder, sortOrder));
            curriculumMapper.insertAssignment(assignment(devCourseId, "과제 " + sortOrder, sortOrder));
            curriculumMapper.insertExam(exam(devCourseId, "시험 " + sortOrder, sortOrder));
            curriculumMapper.insertSurvey(survey(devCourseId, "설문 " + sortOrder, sortOrder));
        }
        insertAll(otherDevCourseId);

        //2. 종류마다 그 개발과정의 항목만 정렬 순서대로 조회되는지 확인
        assertThat(curriculumMapper.selectLessonsByDevCourseId(devCourseId)).extracting(DevLessonEntity::getTitle)
                .containsExactly("차시 1", "차시 2", "차시 3");
        assertThat(curriculumMapper.selectAssignmentsByDevCourseId(devCourseId))
                .extracting(DevAssignmentEntity::getTitle).containsExactly("과제 1", "과제 2", "과제 3");
        assertThat(curriculumMapper.selectExamsByDevCourseId(devCourseId)).extracting(DevExamEntity::getTitle)
                .containsExactly("시험 1", "시험 2", "시험 3");
        assertThat(curriculumMapper.selectSurveysByDevCourseId(devCourseId)).extracting(DevSurveyEntity::getTitle)
                .containsExactly("설문 1", "설문 2", "설문 3");
    }

    @Test
    void 과제와_시험과_설문은_순서가_같으면_ID_순으로_조회된다() {
        //1. 순서가 같고 ID의 순서를 정한 항목을 종류마다 ID의 역순으로 저장
        UUID firstId = UUID.fromString("019b0000-0000-7000-8000-000000000001");
        UUID secondId = UUID.fromString("019b0000-0000-7000-8000-000000000002");
        for (UUID id : List.of(secondId, firstId)) {
            DevAssignmentEntity assignment = assignment(devCourseId, "과제", 1);
            assignment.setId(id);
            curriculumMapper.insertAssignment(assignment);
            DevExamEntity exam = exam(devCourseId, "시험", 1);
            exam.setId(id);
            curriculumMapper.insertExam(exam);
            DevSurveyEntity survey = survey(devCourseId, "설문", 1);
            survey.setId(id);
            curriculumMapper.insertSurvey(survey);
        }

        //2. ID 순인지 확인
        assertThat(curriculumMapper.selectAssignmentsByDevCourseId(devCourseId))
                .extracting(DevAssignmentEntity::getId).containsExactly(firstId, secondId);
        assertThat(curriculumMapper.selectExamsByDevCourseId(devCourseId)).extracting(DevExamEntity::getId)
                .containsExactly(firstId, secondId);
        assertThat(curriculumMapper.selectSurveysByDevCourseId(devCourseId)).extracting(DevSurveyEntity::getId)
                .containsExactly(firstId, secondId);
    }

    @Test
    void 문항의_목록_조회는_그_개발과정의_모든_시험과_설문의_문항을_정렬_순서대로_읽는다() {
        //1. 시험과 설문이 두 개씩인 개발과정과 다른 개발과정의 항목 저장
        DevExamEntity examA = exam(devCourseId, "시험 A", 1);
        DevExamEntity examB = exam(devCourseId, "시험 B", 2);
        List.of(examA, examB).forEach(curriculumMapper::insertExam);
        DevSurveyEntity surveyA = survey(devCourseId, "설문 A", 1);
        DevSurveyEntity surveyB = survey(devCourseId, "설문 B", 2);
        List.of(surveyA, surveyB).forEach(curriculumMapper::insertSurvey);
        insertAll(otherDevCourseId);

        //2. 정렬 순서를 섞어 문항 저장
        curriculumMapper.insertExamQuestion(examQuestion(examA.getId(), "A-2", 2));
        curriculumMapper.insertExamQuestion(examQuestion(examB.getId(), "B-1", 1));
        curriculumMapper.insertExamQuestion(examQuestion(examA.getId(), "A-1", 1));
        curriculumMapper.insertSurveyQuestion(surveyQuestion(surveyA.getId(), "A-2", 2));
        curriculumMapper.insertSurveyQuestion(surveyQuestion(surveyB.getId(), "B-1", 1));
        curriculumMapper.insertSurveyQuestion(surveyQuestion(surveyA.getId(), "A-1", 1));

        //3. 다른 개발과정의 문항 없이 시험과 설문마다 정렬 순서대로 조회되는지 확인
        assertThat(curriculumMapper.selectExamQuestionsByDevCourseId(devCourseId))
                .extracting(DevExamQuestionEntity::getQuestion)
                .containsExactlyInAnyOrder("A-1", "A-2", "B-1").containsSubsequence("A-1", "A-2");
        assertThat(curriculumMapper.selectSurveyQuestionsByDevCourseId(devCourseId))
                .extracting(DevSurveyQuestionEntity::getQuestion)
                .containsExactlyInAnyOrder("A-1", "A-2", "B-1").containsSubsequence("A-1", "A-2");
    }

    // ---------- update ----------

    /** SET에서 컬럼을 빠뜨리면 오류 없이 값만 그대로이므로, 모든 필드를 변경하고 확인한다. */
    @Test
    void 항목의_수정은_소속과_생성_일시를_제외한_값을_변경한다() {
        //1. 두 개발과정에 항목을 저장하고 첫 개발과정의 항목과 ID가 같은 다른 값 준비
        Items items = insertAll(devCourseId);
        Items others = insertAll(otherDevCourseId);
        Instant changedAt = UPDATED_AT.plusSeconds(60);
        String[] unchanged = { "devCourseId", "createdAt" };

        //2. 차시 확인
        DevLessonEntity lesson = new DevLessonEntity();
        lesson.setId(items.lesson().getId());
        lesson.setTitle("바꾼 차시");
        lesson.setSortOrder(9);
        lesson.setDurationSec(1_200);
        lesson.setContentUrl("https://cdn.example.com/changed.mp4");
        lesson.setUpdatedAt(changedAt);
        assertThat(curriculumMapper.updateLesson(lesson)).isEqualTo(1);
        DevLessonEntity savedLesson = curriculumMapper.selectLessonById(lesson.getId());
        assertThat(savedLesson).usingRecursiveComparison().ignoringFields(unchanged).isEqualTo(lesson);
        assertThat(savedLesson).usingRecursiveComparison().comparingOnlyFields(unchanged).isEqualTo(items.lesson());

        //3. 과제 확인
        DevAssignmentEntity assignment = new DevAssignmentEntity();
        assignment.setId(items.assignment().getId());
        assignment.setTitle("바꾼 과제");
        assignment.setDescription("바꾼 설명");
        assignment.setMaxScore(30);
        assignment.setRequired(false);
        assignment.setSortOrder(9);
        assignment.setUpdatedAt(changedAt);
        assertThat(curriculumMapper.updateAssignment(assignment)).isEqualTo(1);
        DevAssignmentEntity savedAssignment = curriculumMapper.selectAssignmentById(assignment.getId());
        assertThat(savedAssignment).usingRecursiveComparison().ignoringFields(unchanged).isEqualTo(assignment);
        assertThat(savedAssignment).usingRecursiveComparison().comparingOnlyFields(unchanged)
                .isEqualTo(items.assignment());

        //4. 시험 확인
        DevExamEntity exam = new DevExamEntity();
        exam.setId(items.exam().getId());
        exam.setTitle("바꾼 시험");
        exam.setTimeLimitMin(90);
        exam.setPassScore(80);
        exam.setMaxAttempts(5);
        exam.setRequired(false);
        exam.setSortOrder(9);
        exam.setUpdatedAt(changedAt);
        assertThat(curriculumMapper.updateExam(exam)).isEqualTo(1);
        DevExamEntity savedExam = curriculumMapper.selectExamById(exam.getId());
        assertThat(savedExam).usingRecursiveComparison().ignoringFields(unchanged).isEqualTo(exam);
        assertThat(savedExam).usingRecursiveComparison().comparingOnlyFields(unchanged).isEqualTo(items.exam());

        //5. 시험 문항 확인
        DevExamQuestionEntity question = new DevExamQuestionEntity();
        question.setId(items.examQuestion().getId());
        question.setType(QuestionType.SHORT);
        question.setQuestion("바꾼 문항");
        question.setChoicesJson(null);
        question.setAnswer("자바");
        question.setPoints(20);
        question.setSortOrder(9);
        assertThat(curriculumMapper.updateExamQuestion(question)).isEqualTo(1);
        DevExamQuestionEntity savedQuestion = curriculumMapper.selectExamQuestionById(question.getId());
        assertThat(savedQuestion).usingRecursiveComparison().ignoringFields("devExamId", "createdAt")
                .isEqualTo(question);
        assertThat(savedQuestion).usingRecursiveComparison().comparingOnlyFields("devExamId", "createdAt")
                .isEqualTo(items.examQuestion());

        //6. 설문 확인
        DevSurveyEntity survey = new DevSurveyEntity();
        survey.setId(items.survey().getId());
        survey.setTitle("바꾼 설문");
        survey.setRequired(false);
        survey.setSortOrder(9);
        survey.setUpdatedAt(changedAt);
        assertThat(curriculumMapper.updateSurvey(survey)).isEqualTo(1);
        DevSurveyEntity savedSurvey = curriculumMapper.selectSurveyById(survey.getId());
        assertThat(savedSurvey).usingRecursiveComparison().ignoringFields(unchanged).isEqualTo(survey);
        assertThat(savedSurvey).usingRecursiveComparison().comparingOnlyFields(unchanged).isEqualTo(items.survey());

        //7. 다른 개발과정의 항목은 그대로인지 확인
        assertUnchanged(others);
    }

    // ---------- exists ----------

    @Test
    void existsLessonBySortOrder는_같은_개발과정의_다른_차시만_확인한다() {
        //1. 개발과정에 순서가 1인 차시, 다른 개발과정에 순서가 2인 차시 저장
        DevLessonEntity lesson = lesson(devCourseId, "차시", 1);
        curriculumMapper.insertLesson(lesson);
        curriculumMapper.insertLesson(lesson(otherDevCourseId, "다른 차시", 2));

        //2. 같은 개발과정의 순서만 있다고 반환하는지 확인
        assertThat(curriculumMapper.existsLessonBySortOrder(devCourseId, 1, null)).isTrue();
        assertThat(curriculumMapper.existsLessonBySortOrder(devCourseId, 2, null)).isFalse();

        //3. 자신은 제외하고 다른 차시는 제외하지 않는지 확인
        assertThat(curriculumMapper.existsLessonBySortOrder(devCourseId, 1, lesson.getId())).isFalse();
        assertThat(curriculumMapper.existsLessonBySortOrder(devCourseId, 1, UUID.randomUUID())).isTrue();
    }

    @Test
    void existsExamQuestionBySortOrder는_같은_시험의_다른_문항만_확인한다() {
        //1. 시험에 순서가 1인 문항, 다른 시험에 순서가 2인 문항 저장
        UUID examId = UUID.randomUUID();
        DevExamQuestionEntity question = examQuestion(examId, "문항", 1);
        curriculumMapper.insertExamQuestion(question);
        curriculumMapper.insertExamQuestion(examQuestion(UUID.randomUUID(), "다른 문항", 2));

        //2. 같은 시험의 순서만 있다고 반환하는지 확인
        assertThat(curriculumMapper.existsExamQuestionBySortOrder(examId, 1, null)).isTrue();
        assertThat(curriculumMapper.existsExamQuestionBySortOrder(examId, 2, null)).isFalse();

        //3. 자신은 제외하고 다른 문항은 제외하지 않는지 확인
        assertThat(curriculumMapper.existsExamQuestionBySortOrder(examId, 1, question.getId())).isFalse();
        assertThat(curriculumMapper.existsExamQuestionBySortOrder(examId, 1, UUID.randomUUID())).isTrue();
    }

    // ---------- delete ----------

    @Test
    void 항목의_단건_삭제는_그_항목만_삭제한다() {
        //1. 같은 개발과정에 항목을 두 벌 저장
        Items items = insertAll(devCourseId, 1);
        Items others = insertAll(devCourseId, 2);

        //2. 한 벌을 하나씩 삭제
        assertThat(curriculumMapper.deleteLesson(items.lesson().getId())).isEqualTo(1);
        assertThat(curriculumMapper.deleteAssignment(items.assignment().getId())).isEqualTo(1);
        assertThat(curriculumMapper.deleteExamQuestion(items.examQuestion().getId())).isEqualTo(1);
        assertThat(curriculumMapper.deleteExam(items.exam().getId())).isEqualTo(1);
        assertThat(curriculumMapper.deleteSurvey(items.survey().getId())).isEqualTo(1);

        //3. 삭제한 항목은 없고 다른 항목은 그대로인지 확인
        assertThat(curriculumMapper.selectLessonById(items.lesson().getId())).isNull();
        assertThat(curriculumMapper.selectAssignmentById(items.assignment().getId())).isNull();
        assertThat(curriculumMapper.selectExamQuestionById(items.examQuestion().getId())).isNull();
        assertThat(curriculumMapper.selectExamById(items.exam().getId())).isNull();
        assertThat(curriculumMapper.selectSurveyById(items.survey().getId())).isNull();
        assertUnchanged(others);
    }

    @Test
    void 시험과_설문의_문항_삭제는_그_시험과_설문의_문항만_삭제한다() {
        //1. 같은 개발과정에 문항이 있는 시험과 설문을 두 벌 저장하고 한 벌에 문항을 더 저장
        Items items = insertAll(devCourseId, 1);
        Items others = insertAll(devCourseId, 2);
        curriculumMapper.insertExamQuestion(examQuestion(items.exam().getId(), "문항 2", 2));
        curriculumMapper.insertSurveyQuestion(surveyQuestion(items.survey().getId(), "문항 2", 2));

        //2. 한 시험과 한 설문의 문항이 모두 삭제되는지 확인
        assertThat(curriculumMapper.deleteExamQuestionsByDevExamId(items.exam().getId())).isEqualTo(2);
        assertThat(curriculumMapper.deleteSurveyQuestionsByDevSurveyId(items.survey().getId())).isEqualTo(2);

        //3. 다른 시험과 설문의 문항만 남는지 확인
        assertThat(curriculumMapper.selectExamQuestionsByDevCourseId(devCourseId))
                .extracting(DevExamQuestionEntity::getDevExamId).containsExactly(others.exam().getId());
        assertThat(curriculumMapper.selectSurveyQuestionsByDevCourseId(devCourseId))
                .extracting(DevSurveyQuestionEntity::getDevSurveyId).containsExactly(others.survey().getId());
    }

    @Test
    void 개발과정의_항목_삭제는_그_개발과정의_항목과_문항을_모두_삭제한다() {
        //1. 개발과정에 항목 두 벌, 다른 개발과정에 한 벌 저장
        insertAll(devCourseId, 1);
        insertAll(devCourseId, 2);
        Items others = insertAll(otherDevCourseId);

        //2. 문항을 시험과 설문보다 먼저 삭제
        assertThat(curriculumMapper.deleteExamQuestionsByDevCourseId(devCourseId)).isEqualTo(2);
        assertThat(curriculumMapper.deleteSurveyQuestionsByDevCourseId(devCourseId)).isEqualTo(2);
        assertThat(curriculumMapper.deleteExamsByDevCourseId(devCourseId)).isEqualTo(2);
        assertThat(curriculumMapper.deleteSurveysByDevCourseId(devCourseId)).isEqualTo(2);
        assertThat(curriculumMapper.deleteAssignmentsByDevCourseId(devCourseId)).isEqualTo(2);
        assertThat(curriculumMapper.deleteLessonsByDevCourseId(devCourseId)).isEqualTo(2);

        //3. 그 개발과정의 항목은 없고 다른 개발과정의 항목은 그대로인지 확인
        assertThat(curriculumMapper.selectCounts(devCourseId)).usingRecursiveComparison()
                .isEqualTo(new DevCurriculumCountsEntity());
        assertUnchanged(others);
        assertThat(curriculumMapper.selectSurveyQuestionsByDevCourseId(otherDevCourseId)).hasSize(1);
    }

    // ---------- selectCounts ----------

    @Test
    void selectCounts는_그_개발과정의_종류별_건수와_총_재생_시간을_센다() {
        //1. 종류마다 건수가 다른 개발과정과 다른 개발과정의 항목 저장
        DevLessonEntity lesson = lesson(devCourseId, "1강", 1);
        lesson.setDurationSec(1_000);
        curriculumMapper.insertLesson(lesson);
        curriculumMapper.insertLesson(lesson(devCourseId, "2강", 2));
        for (int i = 1; i <= 3; i++) {
            curriculumMapper.insertAssignment(assignment(devCourseId, "과제", i));
        }
        DevExamEntity exam = exam(devCourseId, "시험", 1);
        curriculumMapper.insertExam(exam);
        for (int i = 1; i <= 4; i++) {
            curriculumMapper.insertExamQuestion(examQuestion(exam.getId(), "문항", i));
        }
        DevSurveyEntity survey = survey(devCourseId, "설문", 1);
        curriculumMapper.insertSurvey(survey);
        for (int i = 1; i <= 5; i++) {
            curriculumMapper.insertSurveyQuestion(surveyQuestion(survey.getId(), "문항", i));
        }
        for (int i = 2; i <= 6; i++) {
            curriculumMapper.insertSurvey(survey(devCourseId, "문항이 없는 설문", i));
        }
        insertAll(otherDevCourseId);

        //2. 그 개발과정의 항목만 세는지 확인
        DevCurriculumCountsEntity counts = curriculumMapper.selectCounts(devCourseId);
        assertThat(counts.getLessons()).isEqualTo(2);
        assertThat(counts.getAssignments()).isEqualTo(3);
        assertThat(counts.getExams()).isEqualTo(1);
        assertThat(counts.getExamQuestions()).isEqualTo(4);
        assertThat(counts.getSurveys()).isEqualTo(6);
        assertThat(counts.getSurveyQuestions()).isEqualTo(5);
        assertThat(counts.getTotalDurationSec()).isEqualTo(1_600);
    }

    @Test
    void selectCounts는_항목이_없으면_모두_0이다() {
        //1. 항목이 없는 개발과정의 건수와 재생 시간이 0인지 확인
        assertThat(curriculumMapper.selectCounts(devCourseId)).usingRecursiveComparison()
                .isEqualTo(new DevCurriculumCountsEntity());
    }

    /** 개발과정 하나에 종류마다 하나씩 저장한 항목 */
    private record Items(DevLessonEntity lesson, DevAssignmentEntity assignment, DevExamEntity exam,
            DevExamQuestionEntity examQuestion, DevSurveyEntity survey) {
    }

    private Items insertAll(UUID devCourseId) {
        return insertAll(devCourseId, 1);
    }

    private Items insertAll(UUID devCourseId, int sortOrder) {
        DevLessonEntity lesson = lesson(devCourseId, "차시", sortOrder);
        curriculumMapper.insertLesson(lesson);
        DevAssignmentEntity assignment = assignment(devCourseId, "과제", sortOrder);
        curriculumMapper.insertAssignment(assignment);
        DevExamEntity exam = exam(devCourseId, "시험", sortOrder);
        curriculumMapper.insertExam(exam);
        DevExamQuestionEntity examQuestion = examQuestion(exam.getId(), "시험 문항", 1);
        curriculumMapper.insertExamQuestion(examQuestion);
        DevSurveyEntity survey = survey(devCourseId, "설문", sortOrder);
        curriculumMapper.insertSurvey(survey);
        curriculumMapper.insertSurveyQuestion(surveyQuestion(survey.getId(), "설문 문항", 1));
        return new Items(lesson, assignment, exam, examQuestion, survey);
    }

    private void assertUnchanged(Items items) {
        assertThat(curriculumMapper.selectLessonById(items.lesson().getId())).usingRecursiveComparison()
                .isEqualTo(items.lesson());
        assertThat(curriculumMapper.selectAssignmentById(items.assignment().getId())).usingRecursiveComparison()
                .isEqualTo(items.assignment());
        assertThat(curriculumMapper.selectExamById(items.exam().getId())).usingRecursiveComparison()
                .isEqualTo(items.exam());
        assertThat(curriculumMapper.selectExamQuestionById(items.examQuestion().getId())).usingRecursiveComparison()
                .isEqualTo(items.examQuestion());
        assertThat(curriculumMapper.selectSurveyById(items.survey().getId())).usingRecursiveComparison()
                .isEqualTo(items.survey());
    }

    // 항목은 모든 필드를 값이 없을 때(null, 0, false)와 다르게 채운다.

    private static DevLessonEntity lesson(UUID devCourseId, String title, int sortOrder) {
        DevLessonEntity lesson = new DevLessonEntity();
        lesson.setId(UuidV7.next());
        lesson.setDevCourseId(devCourseId);
        lesson.setTitle(title);
        lesson.setSortOrder(sortOrder);
        lesson.setDurationSec(600);
        lesson.setContentUrl("https://cdn.example.com/1.mp4");
        lesson.setCreatedAt(CREATED_AT);
        lesson.setUpdatedAt(UPDATED_AT);
        return lesson;
    }

    private static DevAssignmentEntity assignment(UUID devCourseId, String title, int sortOrder) {
        DevAssignmentEntity assignment = new DevAssignmentEntity();
        assignment.setId(UuidV7.next());
        assignment.setDevCourseId(devCourseId);
        assignment.setTitle(title);
        assignment.setDescription("과제 설명");
        assignment.setMaxScore(50);
        assignment.setRequired(true);
        assignment.setSortOrder(sortOrder);
        assignment.setCreatedAt(CREATED_AT);
        assignment.setUpdatedAt(UPDATED_AT);
        return assignment;
    }

    private static DevExamEntity exam(UUID devCourseId, String title, int sortOrder) {
        DevExamEntity exam = new DevExamEntity();
        exam.setId(UuidV7.next());
        exam.setDevCourseId(devCourseId);
        exam.setTitle(title);
        exam.setTimeLimitMin(30);
        exam.setPassScore(60);
        exam.setMaxAttempts(2);
        exam.setRequired(true);
        exam.setSortOrder(sortOrder);
        exam.setCreatedAt(CREATED_AT);
        exam.setUpdatedAt(UPDATED_AT);
        return exam;
    }

    private static DevExamQuestionEntity examQuestion(UUID devExamId, String question, int sortOrder) {
        DevExamQuestionEntity examQuestion = new DevExamQuestionEntity();
        examQuestion.setId(UuidV7.next());
        examQuestion.setDevExamId(devExamId);
        examQuestion.setType(QuestionType.MULTIPLE);
        examQuestion.setQuestion(question);
        examQuestion.setChoicesJson("[\"가\",\"나\"]");
        examQuestion.setAnswer("2");
        examQuestion.setPoints(10);
        examQuestion.setSortOrder(sortOrder);
        examQuestion.setCreatedAt(CREATED_AT);
        return examQuestion;
    }

    private static DevSurveyEntity survey(UUID devCourseId, String title, int sortOrder) {
        DevSurveyEntity survey = new DevSurveyEntity();
        survey.setId(UuidV7.next());
        survey.setDevCourseId(devCourseId);
        survey.setTitle(title);
        survey.setRequired(true);
        survey.setSortOrder(sortOrder);
        survey.setCreatedAt(CREATED_AT);
        survey.setUpdatedAt(UPDATED_AT);
        return survey;
    }

    private static DevSurveyQuestionEntity surveyQuestion(UUID devSurveyId, String question, int sortOrder) {
        DevSurveyQuestionEntity surveyQuestion = new DevSurveyQuestionEntity();
        surveyQuestion.setId(UuidV7.next());
        surveyQuestion.setDevSurveyId(devSurveyId);
        surveyQuestion.setType(SurveyQuestionType.CHOICE);
        surveyQuestion.setQuestion(question);
        surveyQuestion.setChoicesJson("[\"예\",\"아니오\"]");
        surveyQuestion.setSortOrder(sortOrder);
        surveyQuestion.setCreatedAt(CREATED_AT);
        return surveyQuestion;
    }
}
