package com.example.lms.development.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.OffsetDateTime;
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
import com.example.lms.course.repository.dto.CourseType;
import com.example.lms.development.repository.dto.CourseDevProjectEntity;
import com.example.lms.development.repository.dto.CourseDevProjectQueryCriteria;
import com.example.lms.development.repository.dto.DevCourseEntity;
import com.example.lms.development.repository.dto.DevProjectStatus;
import com.example.lms.development.service.dto.CourseDevProjectSort;

/** {@link CourseDevProjectMapper}의 SQL을 메서드마다 H2에서 확인한다. 업무 규칙은 {@code CourseDevProjectServiceTest}가 확인한다. */
@MybatisTest(properties = { "spring.test.database.replace=none",
        "spring.datasource.url=jdbc:h2:mem:lms-dev-project-mapper;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1" })
class CourseDevProjectMapperTest {

    @SpringBootConfiguration
    @EnableAutoConfiguration
    static class Config {
    }

    private static final Instant BASE = Instant.parse("2026-01-10T00:00:00Z");

    @Autowired
    CourseDevProjectMapper projectMapper;
    @Autowired
    JdbcTemplate jdbc;

    @BeforeEach
    void setUp() {
        jdbc.execute("SET REFERENTIAL_INTEGRITY FALSE");
    }

    // ---------- insert, insertDevCourse, selectById ----------

    /** SELECT에서 컬럼을 빠뜨리면 오류 없이 값만 비므로, 모든 필드를 채워 넣고 그대로 조회되는지 확인한다. */
    @Test
    void selectById와_selectList는_저장한_모든_필드를_개발과정과_담당자의_이름과_함께_읽는다() {
        //1. 모든 필드를 채운 프로젝트와 개발과정, 그 프로젝트로 등록한 과정 저장
        CourseDevProjectEntity project = fullProject();
        assertThat(projectMapper.insert(project)).isEqualTo(1);
        DevCourseEntity devCourse = devCourse(project.getId(), "SPRING", "스프링 기초");
        assertThat(projectMapper.insertDevCourse(devCourse)).isEqualTo(1);
        UUID courseId = insertCourse(project.getId());

        //2. 조인으로 읽는 값을 기대하는 값에 추가
        project.setDevCourseId(devCourse.getId());
        project.setCourseCode("SPRING");
        project.setCourseTitle("스프링 기초");
        project.setCourseObjective("교육 목표");
        project.setCourseDescription("설명");
        project.setCourseType(CourseType.CERTIFICATION);
        project.setCourseDeveloperName("김개발");
        project.setReviewerName("이검수");
        project.setPublishedCourseId(courseId);

        //3. 단건과 목록의 항목이 모두 같은 값인지 확인
        assertThat(projectMapper.selectById(project.getId())).usingRecursiveComparison().isEqualTo(project);
        assertThat(projectMapper.selectList(criteria(CourseDevProjectSort.CREATED_AT_DESC)))
                .singleElement().usingRecursiveComparison().isEqualTo(project);
    }

    @Test
    void 담당자가_없거나_과정을_등록하지_않은_프로젝트도_조회된다() {
        //1. 담당자를 지정하지 않은 프로젝트와, 과정을 등록한 다른 프로젝트 저장
        CourseDevProjectEntity project = insert("프로젝트", p -> { });
        insertCourse(insert("다른 프로젝트", p -> { }).getId());

        //2. 담당자의 이름과 등록한 과정의 ID가 null인지 확인
        CourseDevProjectEntity saved = projectMapper.selectById(project.getId());
        assertThat(saved.getCourseDeveloperName()).isNull();
        assertThat(saved.getReviewerName()).isNull();
        assertThat(saved.getPublishedCourseId()).isNull();
    }

    @Test
    void selectById는_없는_ID면_null이다() {
        //1. 없는 ID를 조회하면 null인지 확인
        assertThat(projectMapper.selectById(UUID.randomUUID())).isNull();
    }

    // ---------- selectList, selectCount ----------

    @Test
    void selectList는_조건이_없으면_모든_프로젝트를_조회한다() {
        //1. 상태마다 프로젝트를 저장하고 모두 조회되는지 확인
        for (DevProjectStatus status : DevProjectStatus.values()) {
            insert(status.name(), p -> p.setStatus(status));
        }
        assertThat(titles(criteria -> { })).containsExactlyInAnyOrder("DRAFT", "DEVELOPING", "REVIEWING", "APPROVED",
                "REJECTED");
    }

    @Test
    void selectList의_developerId는_그_사용자가_과정_개발자인_프로젝트만_조회한다() {
        //1. 한 사용자가 과정 개발자인 프로젝트, 검수자인 프로젝트, 담당자가 없는 프로젝트 저장
        UUID userId = UUID.randomUUID();
        insert("과정 개발자", p -> p.setCourseDeveloperId(userId));
        insert("검수자", p -> p.setReviewerId(userId));
        insert("미지정", p -> { });

        //2. 과정 개발자인 프로젝트만 조회되는지 확인
        assertThat(titles(criteria -> criteria.setDeveloperId(userId))).containsExactly("과정 개발자");
    }

    @Test
    void selectList의_assigneeId는_그_사용자가_과정_개발자이거나_검수자인_프로젝트를_조회한다() {
        //1. 한 사용자가 과정 개발자인 프로젝트, 검수자인 프로젝트, 다른 사용자의 프로젝트 저장
        UUID userId = UUID.randomUUID();
        insert("과정 개발자", p -> p.setCourseDeveloperId(userId));
        insert("검수자", p -> p.setReviewerId(userId));
        insert("다른 사용자", p -> {
            p.setCourseDeveloperId(UUID.randomUUID());
            p.setReviewerId(UUID.randomUUID());
        });

        //2. 두 프로젝트가 조회되는지 확인
        assertThat(titles(criteria -> criteria.setAssigneeId(userId)))
                .containsExactlyInAnyOrder("과정 개발자", "검수자");
    }

    @Test
    void selectList는_선택한_상태_가운데_하나인_프로젝트를_조회한다() {
        //1. 상태마다 프로젝트 저장
        for (DevProjectStatus status : DevProjectStatus.values()) {
            insert(status.name(), p -> p.setStatus(status));
        }

        //2. 상태를 하나와 두 개 선택했을 때 그 상태의 프로젝트만 조회되는지 확인
        assertThat(titles(criteria -> criteria.setStatuses(List.of(DevProjectStatus.REVIEWING))))
                .containsExactly("REVIEWING");
        assertThat(titles(
                criteria -> criteria.setStatuses(List.of(DevProjectStatus.DRAFT, DevProjectStatus.REJECTED))))
                .containsExactlyInAnyOrder("DRAFT", "REJECTED");

        //3. 빈 목록이면 조건을 적용하지 않는지 확인
        assertThat(titles(criteria -> criteria.setStatuses(List.of()))).hasSize(5);
    }

    @Test
    void selectList는_앞뒤_공백과_대소문자를_무시하고_프로젝트명과_과정명과_과정_코드의_일부로_찾는다() {
        //1. 프로젝트명, 과정명, 과정 코드 가운데 하나에만 검색어가 있는 프로젝트와 없는 프로젝트 저장
        insert("Spring 개발", "BASIC", "기초", p -> { });
        insert("과정명", "WEB", "웹 Spring", p -> { });
        insert("과정 코드", "MY_SPRING", "프레임워크", p -> { });
        insert("없음", "JAVA", "자바", p -> { });

        //2. 공백과 대소문자가 다른 검색어로 찾는지 확인
        assertThat(titles(criteria -> criteria.setKeyword("  sPRING ")))
                .containsExactlyInAnyOrder("Spring 개발", "과정명", "과정 코드");

        //3. 일치하는 프로젝트가 없으면 빈 목록이고, 공백뿐이면 조건을 적용하지 않는지 확인
        assertThat(titles(criteria -> criteria.setKeyword("없는과정"))).isEmpty();
        assertThat(titles(criteria -> criteria.setKeyword("   "))).hasSize(4);
    }

    @Test
    void selectList는_검색어의_퍼센트와_밑줄을_그_문자로_찾는다() {
        //1. 프로젝트명, 과정명, 과정 코드에 퍼센트나 밑줄이 든 프로젝트와, 그 자리에 다른 문자가 든 프로젝트 저장
        insert("완성률 50% 개발", "RATE", "과정", p -> { });
        insert("완성률 500 개발", "COUNT", "과정", p -> { });
        insert("과정명의 밑줄", "TITLE_A", "file_name 규칙", p -> { });
        insert("과정명의 붙임표", "TITLE_B", "file-name 규칙", p -> { });
        insert("과정 코드의 밑줄", "JAVA_BASIC", "과정", p -> { });
        insert("과정 코드의 붙임표", "JAVA-BASIC", "과정", p -> { });

        //2. 퍼센트와 밑줄을 임의의 문자가 아니라 그 문자로 찾는지 확인
        assertThat(titles(criteria -> criteria.setKeyword("50%"))).containsExactly("완성률 50% 개발");
        assertThat(titles(criteria -> criteria.setKeyword("file_name"))).containsExactly("과정명의 밑줄");
        assertThat(titles(criteria -> criteria.setKeyword("java_basic"))).containsExactly("과정 코드의 밑줄");
    }

    @Test
    void selectList는_여러_조건에_모두_일치하는_프로젝트만_조회한다() {
        //1. 과정 개발자, 검수자, 상태, 프로젝트명의 조합이 다른 프로젝트 저장
        UUID userId = UUID.randomUUID();
        Consumer<CourseDevProjectEntity> matching = p -> {
            p.setCourseDeveloperId(userId);
            p.setStatus(DevProjectStatus.REVIEWING);
        };
        insert("스프링 모두 일치", matching);
        insert("스프링 상태가 다름", p -> p.setCourseDeveloperId(userId));
        insert("스프링 검수자로만 지정", p -> {
            p.setReviewerId(userId);
            p.setStatus(DevProjectStatus.REVIEWING);
        });
        insert("프로젝트명이 다름", matching);

        //2. 모든 조건에 일치하는 프로젝트만 조회되는지 확인
        // 검색어의 세 조건은 OR이므로 다른 조건과 함께 적용되는지도 확인한다
        assertThat(titles(criteria -> {
            criteria.setDeveloperId(userId);
            criteria.setAssigneeId(userId);
            criteria.setStatuses(List.of(DevProjectStatus.REVIEWING));
            criteria.setKeyword("스프링");
        })).containsExactly("스프링 모두 일치");
    }

    @Test
    void selectList는_정렬_값대로_조회한다() {
        //1. 생성 일시, 수정 일시, 프로젝트명의 순서가 서로 다른 프로젝트 저장
        insert("가", p -> {
            p.setCreatedAt(day(2));
            p.setUpdatedAt(day(6));
        });
        insert("나", p -> {
            p.setCreatedAt(day(3));
            p.setUpdatedAt(day(4));
        });
        insert("다", p -> {
            p.setCreatedAt(day(1));
            p.setUpdatedAt(day(5));
        });

        //2. 정렬 값마다 순서 확인
        assertThat(titles(CourseDevProjectSort.CREATED_AT_DESC)).containsExactly("나", "가", "다");
        assertThat(titles(CourseDevProjectSort.CREATED_AT_ASC)).containsExactly("다", "가", "나");
        assertThat(titles(CourseDevProjectSort.UPDATED_AT_DESC)).containsExactly("가", "다", "나");
        assertThat(titles(CourseDevProjectSort.UPDATED_AT_ASC)).containsExactly("나", "다", "가");
        assertThat(titles(CourseDevProjectSort.TITLE_DESC)).containsExactly("다", "나", "가");
        assertThat(titles(CourseDevProjectSort.TITLE_ASC)).containsExactly("가", "나", "다");
    }

    @Test
    void selectList는_정렬_값이_같으면_ID의_역순으로_조회한다() {
        //1. 생성 일시가 같고 ID의 순서를 정한 프로젝트 저장
        insert("둘째", p -> p.setId(UUID.fromString("019b0000-0000-7000-8000-000000000002")));
        insert("셋째", p -> p.setId(UUID.fromString("019b0000-0000-7000-8000-000000000003")));
        insert("첫째", p -> p.setId(UUID.fromString("019b0000-0000-7000-8000-000000000001")));

        //2. ID의 역순인지 확인
        assertThat(titles(CourseDevProjectSort.CREATED_AT_DESC)).containsExactly("셋째", "둘째", "첫째");
        assertThat(titles(CourseDevProjectSort.CREATED_AT_ASC)).containsExactly("셋째", "둘째", "첫째");
    }

    @Test
    void selectList는_페이지만큼_건너뛰고_selectCount는_전체를_센다() {
        //1. 프로젝트 3건 저장
        insert("둘째", p -> p.setCreatedAt(day(2)));
        insert("셋째", p -> p.setCreatedAt(day(3)));
        insert("첫째", p -> p.setCreatedAt(day(1)));

        //2. 2건씩 나눈 두 번째 페이지에 남은 1건만 조회되는지 확인
        CourseDevProjectQueryCriteria secondPage = criteria(CourseDevProjectSort.CREATED_AT_DESC);
        secondPage.setPage(new PageQuery<>(1, 2, CourseDevProjectSort.CREATED_AT_DESC));
        assertThat(projectMapper.selectList(secondPage)).extracting(CourseDevProjectEntity::getTitle)
                .containsExactly("첫째");

        //3. 건수는 페이지와 무관하게 전체인지 확인
        assertThat(projectMapper.selectCount(secondPage)).isEqualTo(3);
    }

    // ---------- update ----------

    /** SET에서 컬럼을 빠뜨리면 오류 없이 값만 그대로이므로, 모든 필드를 변경하고 확인한다. */
    @Test
    void update는_개정_대상과_생성_정보를_제외한_값을_변경한다() {
        //1. 프로젝트 2건을 저장하고 한 건과 같은 ID로 모든 필드가 다른 프로젝트 준비
        CourseDevProjectEntity project = insert("처음", p -> {
            p.setTargetCourseId(UUID.randomUUID());
            p.setCreatedBy(UUID.randomUUID());
        });
        CourseDevProjectEntity other = insert("다른 프로젝트", p -> { });
        CourseDevProjectEntity changed = fullProject();
        changed.setId(project.getId());

        //2. 수정
        assertThat(projectMapper.update(changed, DevProjectStatus.DRAFT)).isEqualTo(1);

        //3. 프로젝트명, 담당자, 상태, 반려 사유, 검수 일시, 수정 일시가 변경되었는지 확인
        CourseDevProjectEntity saved = projectMapper.selectById(project.getId());
        assertThat(saved).usingRecursiveComparison().comparingOnlyFields("title", "courseDeveloperId", "reviewerId",
                "status", "rejectReason", "submittedAt", "reviewedAt", "updatedAt").isEqualTo(changed);

        //4. 개정 대상, 생성자, 생성 일시와 다른 프로젝트는 그대로인지 확인
        assertThat(saved).usingRecursiveComparison().comparingOnlyFields("targetCourseId", "createdBy", "createdAt")
                .isEqualTo(project);
        assertThat(projectMapper.selectById(other.getId()).getTitle()).isEqualTo("다른 프로젝트");
    }

    @Test
    void update와_delete는_지금의_상태가_expectedStatus와_다르면_변경하지_않는다() {
        //1. 검수 중인 프로젝트 저장
        CourseDevProjectEntity project = insert("처음", p -> p.setStatus(DevProjectStatus.REVIEWING));

        //2. 개발 중으로 알고 수정하거나 삭제하면 0행인지 확인
        project.setTitle("바꾼 프로젝트명");
        assertThat(projectMapper.update(project, DevProjectStatus.DEVELOPING)).isZero();
        assertThat(projectMapper.delete(project.getId(), DevProjectStatus.DEVELOPING)).isZero();

        //3. 저장된 값이 그대로인지 확인
        assertThat(projectMapper.selectById(project.getId()).getTitle()).isEqualTo("처음");
    }

    // ---------- 개발과정 ----------

    @Test
    void updateDevCourse는_과정_코드와_과정_종류를_제외한_값을_변경한다() {
        //1. 프로젝트 2건 저장
        CourseDevProjectEntity project = insert("프로젝트", "SPRING", "처음 과정명", p -> { });
        CourseDevProjectEntity other = insert("다른 프로젝트", "JAVA", "다른 과정명", p -> { });

        //2. 한 건의 개발과정을 코드와 종류까지 다른 값으로 수정
        DevCourseEntity changed = devCourse(project.getId(), "CHANGED", "바꾼 과정명");
        changed.setId(project.getDevCourseId());
        changed.setObjective("바꾼 교육 목표");
        changed.setDescription("바꾼 설명");
        changed.setCourseType(CourseType.MANDATORY);
        changed.setUpdatedAt(day(5));
        assertThat(projectMapper.updateDevCourse(changed)).isEqualTo(1);

        //3. 과정명, 교육 목표, 설명, 수정 일시가 변경되고 과정 코드와 과정 종류는 그대로인지 확인
        CourseDevProjectEntity saved = projectMapper.selectById(project.getId());
        assertThat(saved.getCourseTitle()).isEqualTo("바꾼 과정명");
        assertThat(saved.getCourseObjective()).isEqualTo("바꾼 교육 목표");
        assertThat(saved.getCourseDescription()).isEqualTo("바꾼 설명");
        assertThat(saved.getCourseCode()).isEqualTo("SPRING");
        assertThat(saved.getCourseType()).isEqualTo(CourseType.CERTIFICATION);
        assertThat(jdbc.queryForObject("SELECT UPDATED_AT FROM DEV_COURSE WHERE ID = ?", OffsetDateTime.class,
                project.getDevCourseId()).toInstant()).isEqualTo(day(5));

        //4. 다른 개발과정은 그대로인지 확인
        assertThat(projectMapper.selectById(other.getId()).getCourseTitle()).isEqualTo("다른 과정명");
    }

    @Test
    void existsDevCourseByCode는_같은_코드의_개발과정이_있는지_확인한다() {
        //1. 개발과정을 저장하고 정확히 일치하는 코드만 있다고 반환하는지 확인
        insert("프로젝트", "SPRING_BASIC", "스프링", p -> { });
        assertThat(projectMapper.existsDevCourseByCode("SPRING_BASIC")).isTrue();
        assertThat(projectMapper.existsDevCourseByCode("SPRING")).isFalse();
    }

    @Test
    void deleteDevCourseByProjectId와_delete는_그_프로젝트만_삭제한다() {
        //1. 프로젝트 2건 저장
        CourseDevProjectEntity project = insert("프로젝트", "SPRING", "스프링", p -> { });
        CourseDevProjectEntity other = insert("다른 프로젝트", "JAVA", "자바", p -> { });

        //2. 한 건의 개발과정과 프로젝트를 삭제
        assertThat(projectMapper.deleteDevCourseByProjectId(project.getId())).isEqualTo(1);
        assertThat(projectMapper.delete(project.getId(), DevProjectStatus.DRAFT)).isEqualTo(1);

        //3. 삭제한 것만 없는지 확인
        assertThat(projectMapper.existsDevCourseByCode("SPRING")).isFalse();
        assertThat(projectMapper.selectById(project.getId())).isNull();
        assertThat(projectMapper.selectById(other.getId())).isNotNull();
    }

    /** 조건에 일치하는 프로젝트의 프로젝트명. 건수(selectCount)도 같은 조건으로 세는지 함께 확인한다. */
    private List<String> titles(Consumer<CourseDevProjectQueryCriteria> conditions) {
        CourseDevProjectQueryCriteria criteria = criteria(CourseDevProjectSort.CREATED_AT_DESC);
        conditions.accept(criteria);
        List<String> titles = projectMapper.selectList(criteria).stream().map(CourseDevProjectEntity::getTitle)
                .toList();
        assertThat(projectMapper.selectCount(criteria)).isEqualTo(titles.size());
        return titles;
    }

    private List<String> titles(CourseDevProjectSort sort) {
        return projectMapper.selectList(criteria(sort)).stream().map(CourseDevProjectEntity::getTitle).toList();
    }

    private static CourseDevProjectQueryCriteria criteria(CourseDevProjectSort sort) {
        CourseDevProjectQueryCriteria criteria = new CourseDevProjectQueryCriteria();
        criteria.setPage(new PageQuery<>(0, 20, sort));
        return criteria;
    }

    private static Instant day(int days) {
        return BASE.plus(days, ChronoUnit.DAYS);
    }

    /** 테이블의 모든 필드를 insert가 채우는 기본값과 다르게 채운 프로젝트. 담당자의 계정만 저장하고 프로젝트는 저장하지 않는다. */
    private CourseDevProjectEntity fullProject() {
        CourseDevProjectEntity project = new CourseDevProjectEntity();
        project.setId(UuidV7.next());
        project.setTitle("모든 필드");
        project.setTargetCourseId(UUID.randomUUID());
        project.setCourseDeveloperId(insertUser("김개발"));
        project.setReviewerId(insertUser("이검수"));
        project.setStatus(DevProjectStatus.REJECTED);
        project.setRejectReason("문항을 보완해야 한다");
        project.setSubmittedAt(day(1));
        project.setReviewedAt(day(2));
        project.setCreatedBy(UUID.randomUUID());
        project.setCreatedAt(day(3));
        project.setUpdatedAt(day(4));
        return project;
    }

    private static DevCourseEntity devCourse(UUID projectId, String code, String title) {
        DevCourseEntity devCourse = new DevCourseEntity();
        devCourse.setId(UuidV7.next());
        devCourse.setProjectId(projectId);
        devCourse.setCode(code);
        devCourse.setTitle(title);
        devCourse.setObjective("교육 목표");
        devCourse.setDescription("설명");
        devCourse.setCourseType(CourseType.CERTIFICATION);
        devCourse.setCreatedAt(BASE);
        devCourse.setUpdatedAt(BASE);
        return devCourse;
    }

    private CourseDevProjectEntity insert(String title, Consumer<CourseDevProjectEntity> values) {
        return insert(title, UUID.randomUUID().toString(), "과정", values);
    }

    /** DRAFT 상태의 프로젝트에서 필요한 값만 변경하여 개발과정과 함께 저장한다. */
    private CourseDevProjectEntity insert(String title, String courseCode, String courseTitle,
            Consumer<CourseDevProjectEntity> values) {
        CourseDevProjectEntity project = new CourseDevProjectEntity();
        project.setId(UuidV7.next());
        project.setTitle(title);
        project.setStatus(DevProjectStatus.DRAFT);
        project.setCreatedAt(BASE);
        project.setUpdatedAt(BASE);
        values.accept(project);
        projectMapper.insert(project);
        DevCourseEntity devCourse = devCourse(project.getId(), courseCode, courseTitle);
        projectMapper.insertDevCourse(devCourse);
        project.setDevCourseId(devCourse.getId());
        return project;
    }

    private UUID insertUser(String name) {
        UUID userId = UUID.randomUUID();
        jdbc.update("INSERT INTO USERS (ID, EMAIL, PASSWORD_HASH, NAME) VALUES (?, ?, '-', ?)", userId,
                userId + "@example.com", name);
        return userId;
    }

    /** 프로젝트로 등록한 과정을 저장한다. */
    private UUID insertCourse(UUID projectId) {
        UUID courseId = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO COURSE (ID, SOURCE_PROJECT_ID, CODE, VERSION_NO, TITLE, PUBLISHED_AT)
                VALUES (?, ?, ?, 1, '과정', CURRENT_TIMESTAMP)
                """, courseId, projectId, courseId.toString());
        return courseId;
    }
}
