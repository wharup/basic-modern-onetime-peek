package com.example.lms.course.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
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
import com.example.lms.course.repository.dto.CourseAssignmentEntity;
import com.example.lms.course.repository.dto.CourseEntity;
import com.example.lms.course.repository.dto.CourseExamEntity;
import com.example.lms.course.repository.dto.CourseExamQuestionEntity;
import com.example.lms.course.repository.dto.CourseLessonEntity;
import com.example.lms.course.repository.dto.CourseQueryCriteria;
import com.example.lms.course.repository.dto.CourseStatus;
import com.example.lms.course.repository.dto.CourseType;
import com.example.lms.course.repository.dto.CourseSurveyEntity;
import com.example.lms.course.repository.dto.CourseSurveyQuestionEntity;
import com.example.lms.course.repository.dto.QuestionType;
import com.example.lms.course.repository.dto.SurveyQuestionType;
import com.example.lms.course.service.dto.CourseSort;

/** {@link CourseMapper}의 SQL을 메서드마다 H2에서 확인한다. 업무 규칙은 {@code CourseServiceTest}가 확인한다. */
@MybatisTest(properties = { "spring.test.database.replace=none",
        "spring.datasource.url=jdbc:h2:mem:lms-course-mapper;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1" })
class CourseMapperTest {

    @SpringBootConfiguration
    @EnableAutoConfiguration
    static class Config {
    }

    private static final Instant BASE = Instant.parse("2026-01-10T00:00:00Z");

    @Autowired
    CourseMapper courseMapper;
    @Autowired
    JdbcTemplate jdbc;

    @BeforeEach
    void setUp() {
        jdbc.execute("SET REFERENTIAL_INTEGRITY FALSE");
    }

    // ---------- insert, selectById ----------

    /** SELECT에서 컬럼을 빠뜨리면 오류 없이 값만 비므로, 모든 필드를 채워 넣고 그대로 조회되는지 확인한다. */
    @Test
    void selectById는_insert로_저장한_모든_필드를_차수의_건수와_함께_읽는다() {
        //1. 모든 필드를 채운 과정과 그 과정으로 개설한 차수 저장
        CourseEntity course = fullCourse();
        assertThat(courseMapper.insert(course)).isEqualTo(1);
        insertClass(course.getId(), "DRAFT");

        //2. 저장한 값에 차수의 건수가 더해져 조회되는지 확인
        course.setClassCount(1);
        assertThat(courseMapper.selectById(course.getId())).usingRecursiveComparison().isEqualTo(course);
    }

    @Test
    void selectById는_없는_ID면_null이다() {
        //1. 없는 ID를 조회하면 null인지 확인
        assertThat(courseMapper.selectById(UUID.randomUUID())).isNull();
    }

    @Test
    void 차수의_건수는_그_과정으로_개설한_차수를_상태와_관계없이_센다() {
        //1. 차수가 2개인 과정, 1개인 과정, 없는 과정 저장
        CourseEntity two = insert("둘", c -> c.setPublishedAt(BASE.plus(1, ChronoUnit.DAYS)));
        CourseEntity one = insert("하나", c -> c.setPublishedAt(BASE.plus(2, ChronoUnit.DAYS)));
        CourseEntity none = insert("없음", c -> c.setPublishedAt(BASE.plus(3, ChronoUnit.DAYS)));
        insertClass(two.getId(), "DRAFT");
        insertClass(two.getId(), "CLOSED");
        insertClass(one.getId(), "OPEN");

        //2. 단건 조회에서 자기 차수만 세는지 확인
        assertThat(courseMapper.selectById(two.getId()).getClassCount()).isEqualTo(2);
        assertThat(courseMapper.selectById(one.getId()).getClassCount()).isEqualTo(1);
        assertThat(courseMapper.selectById(none.getId()).getClassCount()).isZero();

        //3. 목록 조회에서도 자기 차수만 세는지 확인
        // 목록은 등록 일시의 최신순으로 조회된다
        assertThat(courseMapper.selectList(criteria(new PageQuery<>(0, 20, CourseSort.PUBLISHED_AT_DESC))))
                .extracting(CourseEntity::getClassCount).containsExactly(0L, 1L, 2L);
    }

    // ---------- selectList, selectCount ----------

    /** SELECT에서 컬럼을 빠뜨리면 오류 없이 값만 비므로, 모든 필드를 채워 넣고 그대로 조회되는지 확인한다. */
    @Test
    void selectList와_selectListByCodeAndStatus는_저장한_모든_필드를_그대로_읽는다() {
        //1. 모든 필드를 채운 과정과 그 과정으로 개설한 차수 저장
        CourseEntity course = fullCourse();
        courseMapper.insert(course);
        insertClass(course.getId(), "DRAFT");

        //2. 두 목록의 항목이 저장한 값과 같은지 확인
        course.setClassCount(1);
        assertThat(courseMapper.selectList(criteria(new PageQuery<>(0, 20, CourseSort.PUBLISHED_AT_DESC))))
                .singleElement().usingRecursiveComparison().isEqualTo(course);
        assertThat(courseMapper.selectListByCodeAndStatus(course.getCode(), course.getStatus()))
                .singleElement().usingRecursiveComparison().isEqualTo(course);
    }

    @Test
    void selectList는_조건이_없으면_모든_상태와_모든_버전의_과정을_조회한다() {
        //1. 상태와 버전이 다른 과정 저장
        insert("버전 1", c -> {
            c.setCode("SPRING");
            c.setStatus(CourseStatus.DEPRECATED);
        });
        insert("버전 2", c -> {
            c.setCode("SPRING");
            c.setVersionNo(2);
        });
        insert("다른 과정", c -> { });

        //2. 모두 조회되는지 확인
        assertThat(titles(criteria -> { })).containsExactlyInAnyOrder("버전 1", "버전 2", "다른 과정");
    }

    @Test
    void selectList는_상태가_같은_과정만_조회한다() {
        //1. 상태마다 과정 저장
        for (CourseStatus status : CourseStatus.values()) {
            insert(status.name(), c -> c.setStatus(status));
        }

        //2. 선택한 상태의 과정만 조회되는지 확인
        assertThat(titles(criteria -> criteria.setStatus(CourseStatus.DEPRECATED))).containsExactly("DEPRECATED");
    }

    @Test
    void selectList는_과정_코드가_정확히_일치하는_과정의_모든_버전을_조회한다() {
        //1. 같은 코드의 두 버전과, 코드의 일부가 같은 과정 저장
        insert("버전 1", c -> c.setCode("SPRING"));
        insert("버전 2", c -> {
            c.setCode("SPRING");
            c.setVersionNo(2);
        });
        insert("다른 과정", c -> c.setCode("SPRING_BASIC"));

        //2. 앞뒤 공백을 제거한 코드와 일치하는 과정만 조회되는지 확인
        assertThat(titles(criteria -> criteria.setCode(" SPRING "))).containsExactlyInAnyOrder("버전 1", "버전 2");
    }

    @Test
    void selectList는_앞뒤_공백과_대소문자를_무시하고_과정명이나_과정_코드의_일부로_찾는다() {
        //1. 과정명이나 과정 코드에만 검색어가 있는 과정과 없는 과정 저장
        insert("Spring 입문", c -> c.setCode("BASIC"));
        insert("웹 개발", c -> c.setCode("WEB_SPRING"));
        insert("자바", c -> c.setCode("JAVA"));

        //2. 공백과 대소문자가 다른 검색어로 찾는지 확인
        assertThat(titles(criteria -> criteria.setKeyword("  sPRING "))).containsExactlyInAnyOrder("Spring 입문", "웹 개발");

        //3. 일치하는 과정이 없으면 빈 목록인지 확인
        assertThat(titles(criteria -> criteria.setKeyword("없는과정"))).isEmpty();
    }

    @Test
    void selectList는_검색어의_퍼센트와_밑줄을_그_문자로_찾는다() {
        //1. 과정명이나 과정 코드에 퍼센트나 밑줄이 든 과정과, 그 자리에 다른 문자가 든 과정 저장
        insert("완성률 50% 과정", c -> c.setCode("RATE"));
        insert("완성률 500 과정", c -> c.setCode("COUNT"));
        insert("밑줄", c -> c.setCode("JAVA_BASIC"));
        insert("붙임표", c -> c.setCode("JAVA-BASIC"));

        //2. 퍼센트와 밑줄을 임의의 문자가 아니라 그 문자로 찾는지 확인
        assertThat(titles(criteria -> criteria.setKeyword("50%"))).containsExactly("완성률 50% 과정");
        assertThat(titles(criteria -> criteria.setKeyword("java_basic"))).containsExactly("밑줄");
    }

    @Test
    void selectList는_빈_검색어와_빈_과정_코드를_적용하지_않는다() {
        //1. 과정 저장
        insert("자바", c -> { });

        //2. 공백뿐인 값으로도 조회되는지 확인
        assertThat(titles(criteria -> criteria.setKeyword("   "))).containsExactly("자바");
        assertThat(titles(criteria -> criteria.setCode("   "))).containsExactly("자바");
    }

    @Test
    void selectList는_여러_조건에_모두_일치하는_과정만_조회한다() {
        //1. 상태, 코드, 과정명의 조합이 다른 과정 저장
        insert("스프링 모두 일치", c -> c.setCode("SPRING"));
        insert("스프링 상태가 다름", c -> {
            c.setCode("SPRING");
            c.setVersionNo(2);
            c.setStatus(CourseStatus.DEPRECATED);
        });
        insert("스프링 코드가 다름", c -> { });
        insert("과정명이 다름", c -> {
            c.setCode("SPRING");
            c.setVersionNo(3);
        });

        //2. 세 조건에 모두 일치하는 과정만 조회되는지 확인
        assertThat(titles(criteria -> {
            criteria.setStatus(CourseStatus.ACTIVE);
            criteria.setCode("SPRING");
            criteria.setKeyword("스프링");
        })).containsExactly("스프링 모두 일치");
    }

    @Test
    void selectList는_정렬_값대로_조회한다() {
        //1. 등록 일시, 과정명, 버전의 순서가 서로 다른 과정 저장
        insert("가", c -> {
            c.setPublishedAt(BASE.plus(2, ChronoUnit.DAYS));
            c.setVersionNo(3);
        });
        insert("나", c -> {
            c.setPublishedAt(BASE.plus(3, ChronoUnit.DAYS));
            c.setVersionNo(1);
        });
        insert("다", c -> {
            c.setPublishedAt(BASE.plus(1, ChronoUnit.DAYS));
            c.setVersionNo(2);
        });

        //2. 정렬 값마다 순서 확인
        assertThat(titles(CourseSort.PUBLISHED_AT_DESC)).containsExactly("나", "가", "다");
        assertThat(titles(CourseSort.PUBLISHED_AT_ASC)).containsExactly("다", "가", "나");
        assertThat(titles(CourseSort.TITLE_DESC)).containsExactly("다", "나", "가");
        assertThat(titles(CourseSort.TITLE_ASC)).containsExactly("가", "나", "다");
        assertThat(titles(CourseSort.VERSION_NO_DESC)).containsExactly("가", "다", "나");
        assertThat(titles(CourseSort.VERSION_NO_ASC)).containsExactly("나", "다", "가");
    }

    /** enum에 정렬을 추가하고 XML에 컬럼을 빠뜨리면 SQL 오류로 드러난다. */
    @Test
    void selectList는_모든_정렬_값을_XML에서_처리한다() {
        //1. 정렬 값마다 조회해 SQL 오류가 없는지 확인
        for (CourseSort sort : CourseSort.values()) {
            courseMapper.selectList(criteria(new PageQuery<>(0, 20, sort)));
        }
    }

    @Test
    void selectList는_페이지만큼_건너뛰고_selectCount는_전체를_센다() {
        //1. 과정 3건 저장
        insert("둘째", c -> c.setPublishedAt(BASE.plus(2, ChronoUnit.DAYS)));
        insert("셋째", c -> c.setPublishedAt(BASE.plus(3, ChronoUnit.DAYS)));
        insert("첫째", c -> c.setPublishedAt(BASE.plus(1, ChronoUnit.DAYS)));

        //2. 2건씩 나눈 두 번째 페이지에 남은 1건만 조회되는지 확인
        CourseQueryCriteria secondPage = criteria(new PageQuery<>(1, 2, CourseSort.PUBLISHED_AT_DESC));
        assertThat(courseMapper.selectList(secondPage)).extracting(CourseEntity::getTitle).containsExactly("첫째");

        //3. 건수는 페이지와 무관하게 전체인지 확인
        assertThat(courseMapper.selectCount(secondPage)).isEqualTo(3);
    }

    /** 조건에 일치하는 과정의 과정명. 건수(selectCount)도 같은 조건으로 세는지 함께 확인한다. */
    private List<String> titles(Consumer<CourseQueryCriteria> conditions) {
        CourseQueryCriteria criteria = criteria(new PageQuery<>(0, 20, CourseSort.PUBLISHED_AT_DESC));
        conditions.accept(criteria);
        List<String> titles = courseMapper.selectList(criteria).stream().map(CourseEntity::getTitle).toList();
        assertThat(courseMapper.selectCount(criteria)).isEqualTo(titles.size());
        return titles;
    }

    private List<String> titles(CourseSort sort) {
        return courseMapper.selectList(criteria(new PageQuery<>(0, 20, sort))).stream().map(CourseEntity::getTitle)
                .toList();
    }

    private static CourseQueryCriteria criteria(PageQuery<CourseSort> page) {
        CourseQueryCriteria criteria = new CourseQueryCriteria();
        criteria.setPage(page);
        return criteria;
    }

    // ---------- selectListByCodeAndStatus, selectMaxVersionNoByCode, exists ----------

    @Test
    void selectListByCodeAndStatus는_코드와_상태가_모두_같은_과정만_버전_순으로_조회한다() {
        //1. 같은 코드의 세 버전과 다른 코드의 과정 저장
        insert("버전 3", c -> {
            c.setCode("SPRING");
            c.setVersionNo(3);
        });
        insert("버전 1", c -> {
            c.setCode("SPRING");
            c.setStatus(CourseStatus.DEPRECATED);
        });
        insert("버전 2", c -> {
            c.setCode("SPRING");
            c.setVersionNo(2);
        });
        insert("다른 과정", c -> { });

        //2. 그 코드의 ACTIVE 과정만 버전 순으로 조회되는지 확인
        assertThat(courseMapper.selectListByCodeAndStatus("SPRING", CourseStatus.ACTIVE))
                .extracting(CourseEntity::getTitle).containsExactly("버전 2", "버전 3");
    }

    @Test
    void selectMaxVersionNoByCode는_그_코드의_가장_큰_버전이고_과정이_없으면_0이다() {
        //1. 같은 코드의 두 버전과 버전이 더 큰 다른 코드의 과정 저장
        insert("버전 2", c -> {
            c.setCode("SPRING");
            c.setVersionNo(2);
            c.setStatus(CourseStatus.DEPRECATED);
        });
        insert("버전 1", c -> c.setCode("SPRING"));
        insert("다른 과정", c -> c.setVersionNo(9));

        //2. 상태와 관계없이 그 코드의 가장 큰 버전인지 확인
        assertThat(courseMapper.selectMaxVersionNoByCode("SPRING")).isEqualTo(2);

        //3. 과정이 없는 코드는 0인지 확인
        assertThat(courseMapper.selectMaxVersionNoByCode("NONE")).isZero();
    }

    @Test
    void existsByCode와_existsBySourceProjectId는_사용_중단된_과정도_확인한다() {
        //1. 사용 중단된 과정 저장
        UUID sourceProjectId = UUID.randomUUID();
        insert("과정", c -> {
            c.setCode("SPRING");
            c.setSourceProjectId(sourceProjectId);
            c.setStatus(CourseStatus.DEPRECATED);
        });

        //2. 그 코드와 프로젝트의 과정만 있다고 반환하는지 확인
        assertThat(courseMapper.existsByCode("SPRING")).isTrue();
        assertThat(courseMapper.existsByCode("JAVA")).isFalse();
        assertThat(courseMapper.existsBySourceProjectId(sourceProjectId)).isTrue();
        assertThat(courseMapper.existsBySourceProjectId(UUID.randomUUID())).isFalse();
    }

    // ---------- update ----------

    /** SET에서 컬럼을 빠뜨리면 오류 없이 값만 그대로이므로, 모든 필드를 변경하고 확인한다. */
    @Test
    void update는_메타_정보와_상태와_수정_일시만_변경한다() {
        //1. 과정을 저장하고 같은 ID로 모든 필드가 다른 과정 준비
        CourseEntity course = insert("처음 과정명", c -> c.setSourceProjectId(UUID.randomUUID()));
        CourseEntity changed = fullCourse();
        changed.setId(course.getId());

        //2. 수정
        assertThat(courseMapper.update(changed, CourseStatus.ACTIVE)).isEqualTo(1);

        //3. 메타 정보, 상태, 수정 일시가 변경되었는지 확인
        CourseEntity saved = courseMapper.selectById(course.getId());
        String[] unchangedFields = { "sourceProjectId", "code", "versionNo", "courseType", "publishedAt", "createdBy",
                "createdAt" };
        assertThat(saved).usingRecursiveComparison().ignoringFields(unchangedFields).isEqualTo(changed);

        //4. 과정 코드, 버전, 과정 종류, 프로젝트, 등록 일시, 등록자, 생성 일시는 그대로인지 확인
        assertThat(saved).usingRecursiveComparison().comparingOnlyFields(unchangedFields).isEqualTo(course);
    }

    @Test
    void update는_지금의_상태가_expectedStatus와_다르면_변경하지_않는다() {
        //1. 사용 중단된 과정 저장
        CourseEntity course = insert("과정", c -> c.setStatus(CourseStatus.DEPRECATED));

        //2. 사용 중으로 알고 수정하면 0행인지 확인
        course.setTitle("바꾼 과정명");
        assertThat(courseMapper.update(course, CourseStatus.ACTIVE)).isZero();

        //3. 저장된 값이 그대로인지 확인
        assertThat(courseMapper.selectById(course.getId()).getTitle()).isEqualTo("과정");
    }

    @Test
    void update는_다른_과정을_변경하지_않는다() {
        //1. 과정 2건 저장
        CourseEntity course = insert("과정", c -> { });
        CourseEntity other = insert("다른 과정", c -> { });

        //2. 한 건만 수정
        course.setTitle("바꾼 과정명");
        courseMapper.update(course, CourseStatus.ACTIVE);

        //3. 다른 과정은 그대로인지 확인
        assertThat(courseMapper.selectById(other.getId()).getTitle()).isEqualTo("다른 과정");
    }

    // ---------- 표준 구성 ----------

    /** SELECT에서 컬럼을 빠뜨리면 오류 없이 값만 비므로, 모든 필드를 채워 넣고 그대로 조회되는지 확인한다. */
    @Test
    void 표준_구성의_조회는_저장한_모든_필드를_그대로_읽는다() {
        UUID courseId = UUID.randomUUID();

        //1. 차시 확인
        CourseLessonEntity lesson = lesson(courseId, "차시", 3);
        assertThat(courseMapper.insertLesson(lesson)).isEqualTo(1);
        assertThat(courseMapper.selectLessonsByCourseId(courseId))
                .singleElement().usingRecursiveComparison().isEqualTo(lesson);

        //2. 과제 확인
        CourseAssignmentEntity assignment = assignment(courseId, "과제", 3);
        assertThat(courseMapper.insertAssignment(assignment)).isEqualTo(1);
        assertThat(courseMapper.selectAssignmentsByCourseId(courseId))
                .singleElement().usingRecursiveComparison().isEqualTo(assignment);

        //3. 시험과 문항 확인
        CourseExamEntity exam = exam(courseId, "시험", 3);
        assertThat(courseMapper.insertExam(exam)).isEqualTo(1);
        assertThat(courseMapper.selectExamsByCourseId(courseId))
                .singleElement().usingRecursiveComparison().isEqualTo(exam);
        CourseExamQuestionEntity examQuestion = examQuestion(exam.getId(), "시험 문항", 3);
        assertThat(courseMapper.insertExamQuestion(examQuestion)).isEqualTo(1);
        assertThat(courseMapper.selectExamQuestionsByCourseId(courseId))
                .singleElement().usingRecursiveComparison().isEqualTo(examQuestion);

        //4. 설문과 문항 확인
        CourseSurveyEntity survey = survey(courseId, "설문", 3);
        assertThat(courseMapper.insertSurvey(survey)).isEqualTo(1);
        assertThat(courseMapper.selectSurveysByCourseId(courseId))
                .singleElement().usingRecursiveComparison().isEqualTo(survey);
        CourseSurveyQuestionEntity surveyQuestion = surveyQuestion(survey.getId(), "설문 문항", 3);
        assertThat(courseMapper.insertSurveyQuestion(surveyQuestion)).isEqualTo(1);
        assertThat(courseMapper.selectSurveyQuestionsByCourseId(courseId))
                .singleElement().usingRecursiveComparison().isEqualTo(surveyQuestion);
    }

    @Test
    void 표준_구성의_조회는_그_과정의_항목만_정렬_순서대로_읽는다() {
        //1. 정렬 순서를 섞은 과정의 항목과 다른 과정의 항목 저장
        UUID courseId = UUID.randomUUID();
        UUID otherCourseId = UUID.randomUUID();
        for (int sortOrder : new int[] { 2, 3, 1 }) {
            courseMapper.insertLesson(lesson(courseId, "차시 " + sortOrder, sortOrder));
            courseMapper.insertAssignment(assignment(courseId, "과제 " + sortOrder, sortOrder));
            courseMapper.insertExam(exam(courseId, "시험 " + sortOrder, sortOrder));
            courseMapper.insertSurvey(survey(courseId, "설문 " + sortOrder, sortOrder));
        }
        courseMapper.insertLesson(lesson(otherCourseId, "다른 차시", 1));
        courseMapper.insertAssignment(assignment(otherCourseId, "다른 과제", 1));
        courseMapper.insertExam(exam(otherCourseId, "다른 시험", 1));
        courseMapper.insertSurvey(survey(otherCourseId, "다른 설문", 1));

        //2. 종류마다 그 과정의 항목만 정렬 순서대로 조회되는지 확인
        assertThat(courseMapper.selectLessonsByCourseId(courseId)).extracting(CourseLessonEntity::getTitle)
                .containsExactly("차시 1", "차시 2", "차시 3");
        assertThat(courseMapper.selectAssignmentsByCourseId(courseId)).extracting(CourseAssignmentEntity::getTitle)
                .containsExactly("과제 1", "과제 2", "과제 3");
        assertThat(courseMapper.selectExamsByCourseId(courseId)).extracting(CourseExamEntity::getTitle)
                .containsExactly("시험 1", "시험 2", "시험 3");
        assertThat(courseMapper.selectSurveysByCourseId(courseId)).extracting(CourseSurveyEntity::getTitle)
                .containsExactly("설문 1", "설문 2", "설문 3");
    }

    @Test
    void 문항의_조회는_그_과정의_모든_시험과_설문의_문항을_정렬_순서대로_읽는다() {
        //1. 시험과 설문이 두 개씩인 과정과 다른 과정의 시험, 설문 저장
        UUID courseId = UUID.randomUUID();
        UUID otherCourseId = UUID.randomUUID();
        CourseExamEntity examA = exam(courseId, "시험 A", 1);
        CourseExamEntity examB = exam(courseId, "시험 B", 2);
        CourseExamEntity otherExam = exam(otherCourseId, "다른 시험", 1);
        List.of(examA, examB, otherExam).forEach(courseMapper::insertExam);
        CourseSurveyEntity surveyA = survey(courseId, "설문 A", 1);
        CourseSurveyEntity surveyB = survey(courseId, "설문 B", 2);
        CourseSurveyEntity otherSurvey = survey(otherCourseId, "다른 설문", 1);
        List.of(surveyA, surveyB, otherSurvey).forEach(courseMapper::insertSurvey);

        //2. 정렬 순서를 섞어 문항 저장
        courseMapper.insertExamQuestion(examQuestion(examA.getId(), "A-2", 2));
        courseMapper.insertExamQuestion(examQuestion(examB.getId(), "B-1", 1));
        courseMapper.insertExamQuestion(examQuestion(examA.getId(), "A-1", 1));
        courseMapper.insertExamQuestion(examQuestion(otherExam.getId(), "다른 문항", 1));
        courseMapper.insertSurveyQuestion(surveyQuestion(surveyA.getId(), "A-2", 2));
        courseMapper.insertSurveyQuestion(surveyQuestion(surveyB.getId(), "B-1", 1));
        courseMapper.insertSurveyQuestion(surveyQuestion(surveyA.getId(), "A-1", 1));
        courseMapper.insertSurveyQuestion(surveyQuestion(otherSurvey.getId(), "다른 문항", 1));

        //3. 다른 과정의 문항 없이 시험과 설문마다 정렬 순서대로 조회되는지 확인
        assertThat(courseMapper.selectExamQuestionsByCourseId(courseId)).extracting(CourseExamQuestionEntity::getQuestion)
                .containsExactlyInAnyOrder("A-1", "A-2", "B-1").containsSubsequence("A-1", "A-2");
        assertThat(courseMapper.selectSurveyQuestionsByCourseId(courseId))
                .extracting(CourseSurveyQuestionEntity::getQuestion)
                .containsExactlyInAnyOrder("A-1", "A-2", "B-1").containsSubsequence("A-1", "A-2");
    }

    // 표준 구성의 항목은 모든 필드를 값이 없을 때(null, 0, false)와 다르게 채운다.

    private static CourseLessonEntity lesson(UUID courseId, String title, int sortOrder) {
        CourseLessonEntity lesson = new CourseLessonEntity();
        lesson.setId(UuidV7.next());
        lesson.setCourseId(courseId);
        lesson.setTitle(title);
        lesson.setSortOrder(sortOrder);
        lesson.setDurationSec(600);
        lesson.setContentUrl("https://cdn.example.com/1.mp4");
        return lesson;
    }

    private static CourseAssignmentEntity assignment(UUID courseId, String title, int sortOrder) {
        CourseAssignmentEntity assignment = new CourseAssignmentEntity();
        assignment.setId(UuidV7.next());
        assignment.setCourseId(courseId);
        assignment.setTitle(title);
        assignment.setDescription("과제 설명");
        assignment.setMaxScore(50);
        assignment.setRequired(true);
        assignment.setSortOrder(sortOrder);
        return assignment;
    }

    private static CourseExamEntity exam(UUID courseId, String title, int sortOrder) {
        CourseExamEntity exam = new CourseExamEntity();
        exam.setId(UuidV7.next());
        exam.setCourseId(courseId);
        exam.setTitle(title);
        exam.setTimeLimitMin(30);
        exam.setPassScore(60);
        exam.setMaxAttempts(2);
        exam.setRequired(true);
        exam.setSortOrder(sortOrder);
        return exam;
    }

    private static CourseExamQuestionEntity examQuestion(UUID courseExamId, String question, int sortOrder) {
        CourseExamQuestionEntity examQuestion = new CourseExamQuestionEntity();
        examQuestion.setId(UuidV7.next());
        examQuestion.setCourseExamId(courseExamId);
        examQuestion.setType(QuestionType.MULTIPLE);
        examQuestion.setQuestion(question);
        examQuestion.setChoicesJson("[\"가\",\"나\"]");
        examQuestion.setAnswer("2");
        examQuestion.setPoints(10);
        examQuestion.setSortOrder(sortOrder);
        return examQuestion;
    }

    private static CourseSurveyEntity survey(UUID courseId, String title, int sortOrder) {
        CourseSurveyEntity survey = new CourseSurveyEntity();
        survey.setId(UuidV7.next());
        survey.setCourseId(courseId);
        survey.setTitle(title);
        survey.setRequired(true);
        survey.setSortOrder(sortOrder);
        return survey;
    }

    private static CourseSurveyQuestionEntity surveyQuestion(UUID courseSurveyId, String question, int sortOrder) {
        CourseSurveyQuestionEntity surveyQuestion = new CourseSurveyQuestionEntity();
        surveyQuestion.setId(UuidV7.next());
        surveyQuestion.setCourseSurveyId(courseSurveyId);
        surveyQuestion.setType(SurveyQuestionType.CHOICE);
        surveyQuestion.setQuestion(question);
        surveyQuestion.setChoicesJson("[\"예\",\"아니오\"]");
        surveyQuestion.setSortOrder(sortOrder);
        return surveyQuestion;
    }

    /** 모든 필드를 insert가 채우는 기본값과 다르게 채운 과정. 저장하지는 않는다. */
    private static CourseEntity fullCourse() {
        CourseEntity course = new CourseEntity();
        course.setId(UuidV7.next());
        course.setSourceProjectId(UUID.randomUUID());
        course.setCode("FULL");
        course.setVersionNo(4);
        course.setTitle("모든 필드");
        course.setObjective("교육 목표");
        course.setDescription("설명");
        course.setCourseType(CourseType.CERTIFICATION);
        course.setDefaultMinProgressRate(new BigDecimal("75.50"));
        course.setStatus(CourseStatus.DEPRECATED);
        course.setPublishedAt(BASE.plus(1, ChronoUnit.DAYS));
        course.setCreatedBy(UUID.randomUUID());
        course.setCreatedAt(BASE.plus(2, ChronoUnit.DAYS));
        course.setUpdatedAt(BASE.plus(3, ChronoUnit.DAYS));
        return course;
    }

    /** 과정 코드가 서로 다른 사용 중인 버전 1의 과정에서 필요한 값만 변경하여 저장한다. */
    private CourseEntity insert(String title, Consumer<CourseEntity> values) {
        CourseEntity course = new CourseEntity();
        course.setId(UuidV7.next());
        course.setCode(UUID.randomUUID().toString());
        course.setVersionNo(1);
        course.setTitle(title);
        course.setCourseType(CourseType.GENERAL);
        course.setDefaultMinProgressRate(new BigDecimal("80.00"));
        course.setStatus(CourseStatus.ACTIVE);
        course.setPublishedAt(BASE);
        course.setCreatedAt(BASE);
        course.setUpdatedAt(BASE);
        values.accept(course);
        courseMapper.insert(course);
        return course;
    }

    private void insertClass(UUID courseId, String status) {
        jdbc.update("""
                INSERT INTO CLASS (ID, COURSE_ID, COHORT_NAME, TITLE, STATUS, APPLY_START_AT, APPLY_END_AT, CAPACITY, START_DATE, END_DATE)
                VALUES (?, ?, '1기', '차수', ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 10, CURRENT_DATE, CURRENT_DATE)
                """, UUID.randomUUID(), courseId, status);
    }
}
