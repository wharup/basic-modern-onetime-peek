package com.example.lms.classes.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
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

import com.example.lms.classes.repository.dto.ApplyStatus;
import com.example.lms.classes.repository.dto.ClassCopiedCountsEntity;
import com.example.lms.classes.repository.dto.ClassEntity;
import com.example.lms.classes.repository.dto.ClassExportEntity;
import com.example.lms.classes.repository.dto.ClassOverviewEntity;
import com.example.lms.classes.repository.dto.ClassQueryCriteria;
import com.example.lms.classes.repository.dto.ClassStaffEntity;
import com.example.lms.classes.repository.dto.ClassStaffRole;
import com.example.lms.classes.repository.dto.ClassStatus;
import com.example.lms.classes.repository.dto.EnrollmentStatus;
import com.example.lms.classes.service.dto.ClassSort;
import com.example.lms.common.paging.PageQuery;
import com.example.lms.common.util.UuidV7;
import com.example.lms.course.repository.dto.CourseType;

/** 차수와 차수 담당자(class_staff)를 저장하고 조회하는 SQL을 H2에서 확인한다. */
@MybatisTest(properties = { "spring.test.database.replace=none",
        "spring.datasource.url=jdbc:h2:mem:lms-class-mapper;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1" })
class ClassMapperTest {

    @SpringBootConfiguration
    @EnableAutoConfiguration
    static class Config {
    }

    @Autowired
    ClassMapper classMapper;
    @Autowired
    JdbcTemplate jdbc;

    private static final Instant BASE = Instant.parse("2026-01-01T00:00:00Z");

    private final UUID currentUserId = UUID.randomUUID();
    private final UUID kim = UUID.randomUUID();
    private final UUID lee = UUID.randomUUID();
    private final UUID park = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        jdbc.execute("SET REFERENTIAL_INTEGRITY FALSE");
    }

    // ---------- insert, selectById ----------

    /** SELECT에서 컬럼을 빠뜨리면 오류 없이 값만 비므로, 모든 필드를 채워 넣고 그대로 조회되는지 확인한다. */
    @Test
    void selectById와_selectByIdForUpdate는_insert로_저장한_모든_필드를_그대로_읽는다() {
        //1. 모든 필드를 채운 차수 저장
        ClassEntity courseClass = fullClass();
        assertThat(classMapper.insert(courseClass)).isEqualTo(1);

        //2. 저장한 값과 같은지 확인
        assertThat(classMapper.selectById(courseClass.getId())).usingRecursiveComparison().isEqualTo(courseClass);
        assertThat(classMapper.selectByIdForUpdate(courseClass.getId())).usingRecursiveComparison()
                .isEqualTo(courseClass);
    }

    @Test
    void selectById는_없는_ID면_null이다() {
        //1. 없는 ID를 조회하면 null인지 확인
        assertThat(classMapper.selectById(UUID.randomUUID())).isNull();
        assertThat(classMapper.selectByIdForUpdate(UUID.randomUUID())).isNull();
        assertThat(classMapper.selectOverviewById(UUID.randomUUID(), currentUserId, BASE)).isNull();
    }

    /** 잠금을 기다리는 동안 다른 요청이 변경한 값을 이어지는 조회가 읽어야 한다. */
    @Test
    void selectByIdForUpdate_뒤의_조회는_먼저_읽어_둔_결과를_사용하지_않는다() {
        //1. 차수를 조회한 뒤 매퍼를 거치지 않고 제목을 변경
        UUID classId = insert("이전", c -> { }).getId();
        classMapper.selectById(classId);
        jdbc.update("UPDATE CLASS SET TITLE = '이후' WHERE ID = ?", classId);

        //2. 잠근 뒤에 다시 조회하면 변경된 값인지 확인
        classMapper.selectByIdForUpdate(classId);
        assertThat(classMapper.selectById(classId).getTitle()).isEqualTo("이후");
    }

    // ---------- update, updateEnrolledCount ----------

    @Test
    void update는_내용과_상태를_변경하고_과정과_점유_인원과_개설자는_변경하지_않는다() {
        //1. 모든 필드를 채운 차수와 다른 차수 저장
        ClassEntity before = fullClass();
        classMapper.insert(before);
        ClassEntity other = insert("다른 차수", c -> { });

        //2. 모든 필드를 변경하여 저장
        ClassEntity after = new ClassEntity();
        after.setId(before.getId());
        after.setCohortName("2기");
        after.setTitle("변경한 과정명");
        after.setDescription("변경한 설명");
        after.setStatus(ClassStatus.CLOSED);
        after.setApplyStartAt(BASE.plusSeconds(1));
        after.setApplyEndAt(BASE.plusSeconds(2));
        after.setCapacity(99);
        after.setMinProgressRate(new BigDecimal("55.55"));
        after.setStartDate(LocalDate.of(2027, 1, 1));
        after.setEndDate(LocalDate.of(2027, 2, 1));
        after.setUpdatedAt(BASE.plusSeconds(3));
        after.setCourseId(UUID.randomUUID());
        after.setCourseVersion(100);
        after.setCourseType(CourseType.MANDATORY);
        after.setEnrolledCount(50);
        after.setCreatedBy(UUID.randomUUID());
        after.setCreatedAt(BASE.plusSeconds(4));
        assertThat(classMapper.update(after, before.getStatus())).isEqualTo(1);

        //3. 변경하지 않는 컬럼을 뺀 모든 값이 저장되었는지 확인
        String[] notUpdated = { "courseId", "courseVersion", "courseType", "enrolledCount", "createdBy", "createdAt" };
        ClassEntity saved = classMapper.selectById(before.getId());
        assertThat(saved).usingRecursiveComparison().ignoringFields(notUpdated).isEqualTo(after);
        assertThat(saved).usingRecursiveComparison().comparingOnlyFields(notUpdated).isEqualTo(before);

        //4. 다른 차수는 그대로인지 확인
        assertThat(classMapper.selectById(other.getId()).getTitle()).isEqualTo("다른 차수");
    }

    @Test
    void update는_조회했을_때의_상태와_다르면_한_행도_변경하지_않는다() {
        //1. 준비 상태로 조회한 뒤 모집 중으로 변경된 차수 준비
        ClassEntity courseClass = insert("차수", c -> c.setStatus(ClassStatus.OPEN));

        //2. 준비 상태를 기준으로 저장하면 0행인지 확인
        courseClass.setTitle("변경");
        assertThat(classMapper.update(courseClass, ClassStatus.DRAFT)).isZero();
        assertThat(classMapper.selectById(courseClass.getId()).getTitle()).isEqualTo("차수");
    }

    @Test
    void update는_점유_인원보다_적은_정원이면_한_행도_변경하지_않는다() {
        //1. 조회한 뒤 점유 인원이 10명으로 늘어난 차수 준비
        ClassEntity courseClass = insert("차수", c -> c.setEnrolledCount(10));

        //2. 정원을 9명으로 저장하면 0행이고 10명이면 저장되는지 확인
        courseClass.setCapacity(9);
        assertThat(classMapper.update(courseClass, ClassStatus.DRAFT)).isZero();
        courseClass.setCapacity(10);
        assertThat(classMapper.update(courseClass, ClassStatus.DRAFT)).isEqualTo(1);
    }

    @Test
    void updateEnrolledCount는_그_차수의_점유_인원만_변경한다() {
        //1. 차수 둘 가운데 하나의 점유 인원을 변경
        UUID classId = insert("차수", c -> { }).getId();
        UUID other = insert("다른 차수", c -> { }).getId();
        assertThat(classMapper.updateEnrolledCount(classId, 7)).isEqualTo(1);

        //2. 그 차수만 변경되었는지 확인
        assertThat(classMapper.selectById(classId).getEnrolledCount()).isEqualTo(7);
        assertThat(classMapper.selectById(other).getEnrolledCount()).isZero();
    }

    // ---------- selectOverviewById ----------

    @Test
    void selectOverviewById와_selectList는_모든_필드를_대기_인원과_차시_수와_신청_상태와_함께_읽는다() {
        //1. 모든 필드를 채운 차수에 대기 둘과 수강 중 하나, 차시 셋 저장
        ClassEntity courseClass = fullClass();
        classMapper.insert(courseClass);
        insertEnrollment(courseClass.getId(), currentUserId, EnrollmentStatus.WAITING, BASE);
        insertEnrollment(courseClass.getId(), kim, EnrollmentStatus.WAITING, BASE);
        insertEnrollment(courseClass.getId(), lee, EnrollmentStatus.ENROLLED, BASE);
        for (int i = 1; i <= 3; i++) {
            insertLesson(courseClass.getId(), i);
        }

        //2. 저장한 값과 센 값이 조회되는지 확인
        ClassOverviewEntity overview = classMapper.selectOverviewById(courseClass.getId(), currentUserId, BASE);
        assertThat(overview).usingRecursiveComparison()
                .ignoringFields("waitingCount", "lessonCount", "applyStatus", "myEnrollmentStatus")
                .isEqualTo(courseClass);
        assertThat(overview.getWaitingCount()).isEqualTo(2);
        assertThat(overview.getLessonCount()).isEqualTo(3);
        assertThat(overview.getApplyStatus()).isEqualTo(ApplyStatus.APPLIED);
        assertThat(overview.getMyEnrollmentStatus()).isEqualTo(EnrollmentStatus.WAITING);

        //3. 목록의 항목도 같은지 확인
        assertThat(classMapper.selectList(criteria(c -> { }))).singleElement().usingRecursiveComparison()
                .isEqualTo(overview);
    }

    @Test
    void 신청_상태는_활성_신청과_모집_상태와_신청_기간과_정원으로_정한다() {
        //1. 신청 기간 안이고 정원에 여유가 있는 모집 중인 차수와, 조건이 하나씩 다른 차수 저장
        UUID open = insertOpen("신청 가능", c -> { });
        UUID full = insertOpen("정원 마감", c -> c.setEnrolledCount(c.getCapacity()));
        UUID draft = insertOpen("준비 상태", c -> c.setStatus(ClassStatus.DRAFT));
        UUID closed = insertOpen("마감", c -> c.setStatus(ClassStatus.CLOSED));
        UUID notStarted = insertOpen("시작 전", c -> c.setApplyStartAt(BASE.plusMillis(1)));
        UUID ended = insertOpen("종료", c -> c.setApplyEndAt(BASE));

        //2. 신청 시작 시각부터 신청 종료 직전까지만 신청할 수 있는지 확인
        assertThat(applyStatus(open)).isEqualTo(ApplyStatus.OPEN);
        assertThat(applyStatus(full)).isEqualTo(ApplyStatus.FULL);
        for (UUID classId : List.of(draft, closed, notStarted, ended)) {
            assertThat(applyStatus(classId)).isEqualTo(ApplyStatus.CLOSED);
        }

        //3. 활성 신청이 있으면 마감된 차수도 신청한 것인지 확인
        for (EnrollmentStatus status : List.of(EnrollmentStatus.APPLIED, EnrollmentStatus.WAITING,
                EnrollmentStatus.ENROLLED)) {
            UUID applied = insertOpen("신청함", c -> c.setStatus(ClassStatus.CLOSED));
            insertEnrollment(applied, currentUserId, status, BASE);
            assertThat(applyStatus(applied)).isEqualTo(ApplyStatus.APPLIED);
        }

        //4. 종료된 신청이나 다른 사용자의 신청은 영향을 주지 않는지 확인
        insertEnrollment(open, currentUserId, EnrollmentStatus.CANCELED, BASE);
        insertEnrollment(open, kim, EnrollmentStatus.APPLIED, BASE);
        assertThat(applyStatus(open)).isEqualTo(ApplyStatus.OPEN);
    }

    @Test
    void 현재_사용자의_신청_상태는_가장_최근_수강_건의_상태이다() {
        //1. 취소한 뒤 다시 신청하여 승인된 차수와 신청 기록이 없는 차수 저장
        UUID reapplied = insertOpen("재신청", c -> { });
        insertEnrollment(reapplied, currentUserId, EnrollmentStatus.ENROLLED, BASE.plusSeconds(10));
        insertEnrollment(reapplied, currentUserId, EnrollmentStatus.CANCELED, BASE);
        insertEnrollment(reapplied, kim, EnrollmentStatus.WAITING, BASE.plusSeconds(20));
        UUID none = insertOpen("기록 없음", c -> { });

        //2. 최근 수강 건의 상태이고 기록이 없으면 null인지 확인
        assertThat(classMapper.selectOverviewById(reapplied, currentUserId, BASE).getMyEnrollmentStatus())
                .isEqualTo(EnrollmentStatus.ENROLLED);
        assertThat(classMapper.selectOverviewById(none, currentUserId, BASE).getMyEnrollmentStatus()).isNull();
    }

    // ---------- selectList, selectCount ----------

    @Test
    void selectList는_조건이_없으면_모든_상태의_차수를_조회한다() {
        //1. 상태마다 차수 저장
        for (ClassStatus status : ClassStatus.values()) {
            insert(status.name(), c -> c.setStatus(status));
        }

        //2. 모두 조회되는지 확인
        assertThat(titles(c -> { })).containsExactlyInAnyOrder("DRAFT", "OPEN", "CLOSED");
    }

    @Test
    void visibleUserId가_있으면_준비_상태의_차수는_담당하는_것만_조회한다() {
        //1. 상태마다 차수를 저장하고, 준비 상태의 차수 둘에 kim과 lee를 지정
        insert("모집 중", c -> c.setStatus(ClassStatus.OPEN));
        insert("마감", c -> c.setStatus(ClassStatus.CLOSED));
        insert("담당자 없는 준비", c -> { });
        insertStaff(insert("kim의 준비", c -> { }).getId(), kim, ClassStaffRole.INSTRUCTOR);
        insertStaff(insert("lee의 준비", c -> { }).getId(), lee, ClassStaffRole.OPERATOR);

        //2. 모집 중과 마감, 자기가 담당하는 준비 상태만 조회되는지 확인
        assertThat(titles(c -> c.setVisibleUserId(kim))).containsExactlyInAnyOrder("모집 중", "마감", "kim의 준비");
        assertThat(titles(c -> c.setVisibleUserId(park))).containsExactlyInAnyOrder("모집 중", "마감");

        //3. 담당하는 차수가 없는 사용자가 준비 상태를 선택하면 빈 목록인지 확인
        assertThat(titles(c -> {
            c.setVisibleUserId(park);
            c.setStatus(ClassStatus.DRAFT);
        })).isEmpty();
    }

    @Test
    void staffUserId가_있으면_어느_자리든_담당하는_차수만_한_번씩_조회한다() {
        //1. kim이 운영자이면서 강사인 차수, 강사인 차수, 담당하지 않는 차수 저장
        UUID both = insert("둘 다", c -> { }).getId();
        insertStaff(both, kim, ClassStaffRole.OPERATOR);
        insertStaff(both, kim, ClassStaffRole.INSTRUCTOR);
        insertStaff(insert("강사", c -> c.setStatus(ClassStatus.CLOSED)).getId(), kim, ClassStaffRole.INSTRUCTOR);
        insertStaff(insert("lee의 차수", c -> c.setStatus(ClassStatus.OPEN)).getId(), lee, ClassStaffRole.OPERATOR);

        //2. 담당하는 차수만 중복 없이 조회되는지 확인
        assertThat(titles(c -> c.setStaffUserId(kim))).containsExactlyInAnyOrder("둘 다", "강사");
        assertThat(titles(c -> c.setStaffUserId(park))).isEmpty();
    }

    @Test
    void selectList는_앞뒤_공백과_대소문자를_무시하고_과정명의_일부로_찾는다() {
        //1. 과정명에 검색어가 있는 차수와 차수명에만 있는 차수 저장
        insert("Spring 입문", c -> { });
        insert("자바", c -> c.setCohortName("Spring 1기"));

        //2. 공백과 대소문자가 다른 검색어로 과정명에서만 찾는지 확인
        assertThat(titles(c -> c.setKeyword("  sPRING "))).containsExactly("Spring 입문");

        //3. 공백뿐인 검색어는 적용하지 않는지 확인
        assertThat(titles(c -> c.setKeyword("  "))).hasSize(2);
    }

    @Test
    void selectList는_검색어의_퍼센트와_밑줄을_그_문자로_찾는다() {
        //1. 퍼센트나 밑줄이 든 과정명과, 그 자리에 다른 문자가 든 과정명 저장
        insert("매출 50% 향상", c -> { });
        insert("매출 500 향상", c -> { });
        insert("file_name 규칙", c -> { });
        insert("file-name 규칙", c -> { });

        //2. 퍼센트와 밑줄을 임의의 문자가 아니라 그 문자로 찾는지 확인
        assertThat(titles(c -> c.setKeyword("50%"))).containsExactly("매출 50% 향상");
        assertThat(titles(c -> c.setKeyword("file_name"))).containsExactly("file_name 규칙");
    }

    @Test
    void selectList는_상태와_과정이_모두_일치하는_차수만_조회한다() {
        //1. 상태와 과정의 조합이 다른 차수 저장
        UUID courseId = UUID.randomUUID();
        insert("모두 일치", c -> {
            c.setCourseId(courseId);
            c.setStatus(ClassStatus.OPEN);
        });
        insert("상태가 다름", c -> c.setCourseId(courseId));
        insert("과정이 다름", c -> c.setStatus(ClassStatus.OPEN));

        //2. 조건 하나와 둘을 적용한 결과를 확인
        assertThat(titles(c -> c.setStatus(ClassStatus.OPEN))).containsExactlyInAnyOrder("모두 일치", "과정이 다름");
        assertThat(titles(c -> c.setCourseId(courseId))).containsExactlyInAnyOrder("모두 일치", "상태가 다름");
        assertThat(titles(c -> {
            c.setCourseId(courseId);
            c.setStatus(ClassStatus.OPEN);
        })).containsExactly("모두 일치");
    }

    @Test
    void selectList는_신청_상태가_같은_차수만_조회한다() {
        //1. 신청 상태가 다른 차수 저장
        insertOpen("OPEN", c -> { });
        insertOpen("FULL", c -> c.setEnrolledCount(c.getCapacity()));
        insertOpen("CLOSED", c -> c.setStatus(ClassStatus.CLOSED));
        insertEnrollment(insertOpen("APPLIED", c -> { }), currentUserId, EnrollmentStatus.APPLIED, BASE);

        //2. 신청 상태마다 그 차수만 조회되는지 확인
        for (ApplyStatus applyStatus : ApplyStatus.values()) {
            assertThat(titles(c -> c.setApplyStatus(applyStatus))).containsExactly(applyStatus.name());
        }
    }

    @Test
    void 모든_정렬_값을_XML에서_처리한다() {
        //1. 개설 일시, 신청 종료, 학습 시작일, 과정명의 순서가 서로 다른 차수 저장
        insert("다", c -> sortValues(c, 1, 2, 3));
        insert("가", c -> sortValues(c, 2, 3, 1));
        insert("나", c -> sortValues(c, 3, 1, 2));

        //2. 정렬마다 순서를 확인
        for (ClassSort sort : ClassSort.values()) {
            List<String> expected = switch (sort) {
                case CREATED_AT_ASC -> List.of("다", "가", "나");
                case CREATED_AT_DESC -> List.of("나", "가", "다");
                case APPLY_END_AT_ASC -> List.of("나", "다", "가");
                case APPLY_END_AT_DESC -> List.of("가", "다", "나");
                case START_DATE_ASC -> List.of("가", "나", "다");
                case START_DATE_DESC -> List.of("다", "나", "가");
                case TITLE_ASC -> List.of("가", "나", "다");
                case TITLE_DESC -> List.of("다", "나", "가");
            };
            assertThat(titles(c -> c.setPage(new PageQuery<>(0, 20, sort)))).as(sort.name())
                    .containsExactlyElementsOf(expected);
        }
    }

    @Test
    void 페이지로_나눠_조회하고_건수는_전체를_센다() {
        //1. 개설 일시가 다른 차수 셋 저장
        for (int i = 1; i <= 3; i++) {
            int day = i;
            insert(day + "번째", c -> c.setCreatedAt(BASE.plus(day, ChronoUnit.DAYS)));
        }

        //2. 두 건씩 나눈 두 페이지와 전체 건수를 확인
        ClassQueryCriteria first = criteria(c -> c.setPage(new PageQuery<>(0, 2, ClassSort.CREATED_AT_DESC)));
        ClassQueryCriteria second = criteria(c -> c.setPage(new PageQuery<>(1, 2, ClassSort.CREATED_AT_DESC)));
        assertThat(classMapper.selectList(first)).extracting(ClassOverviewEntity::getTitle)
                .containsExactly("3번째", "2번째");
        assertThat(classMapper.selectList(second)).extracting(ClassOverviewEntity::getTitle)
                .containsExactly("1번째");
        assertThat(classMapper.selectCount(second)).isEqualTo(3);
    }

    // ---------- selectExportList ----------

    @Test
    void selectExportList는_모든_필드를_대기_인원과_이어_붙인_담당자의_이름과_함께_읽는다() {
        //1. 운영자가 둘, 강사가 하나인 차수와 담당자가 없는 차수 저장
        insertUser(kim, "김운영", "kim@example.com");
        insertUser(lee, "이운영", "lee@example.com");
        ClassEntity courseClass = fullClass();
        classMapper.insert(courseClass);
        insertStaff(courseClass.getId(), lee, ClassStaffRole.OPERATOR);
        insertStaff(courseClass.getId(), kim, ClassStaffRole.OPERATOR);
        insertStaff(courseClass.getId(), kim, ClassStaffRole.INSTRUCTOR);
        insertEnrollment(courseClass.getId(), park, EnrollmentStatus.WAITING, BASE);
        insert("담당자 없음", c -> c.setCreatedAt(BASE.minusSeconds(60)));

        //2. 최근에 개설한 순서로 조회
        List<ClassExportEntity> classes = classMapper.selectExportList(criteria(c -> { }));

        //3. 저장한 값과 센 값, 이름 순서로 이어 붙인 담당자가 조회되는지 확인
        assertThat(classes).hasSize(2);
        assertThat(classes.getFirst()).usingRecursiveComparison()
                .ignoringFields("waitingCount", "operatorNames", "instructorNames").isEqualTo(courseClass);
        assertThat(classes.getFirst().getWaitingCount()).isEqualTo(1);
        assertThat(classes.getFirst().getOperatorNames()).isEqualTo("김운영;이운영");
        assertThat(classes.getFirst().getInstructorNames()).isEqualTo("김운영");

        //4. 담당자가 없으면 null인지 확인
        assertThat(classes.getLast().getOperatorNames()).isNull();
        assertThat(classes.getLast().getInstructorNames()).isNull();
    }

    @Test
    void selectExportList는_목록과_같은_조건으로_조회한다() {
        //1. 모집 중인 차수와 준비 상태의 차수 저장
        insert("모집 중", c -> c.setStatus(ClassStatus.OPEN));
        insert("준비 상태", c -> { });

        //2. 상태 조건과 조회할 건수가 적용되는지 확인
        assertThat(classMapper.selectExportList(criteria(c -> c.setStatus(ClassStatus.OPEN))))
                .extracting(ClassExportEntity::getTitle).containsExactly("모집 중");
        assertThat(classMapper
                .selectExportList(criteria(c -> c.setPage(new PageQuery<>(0, 1, ClassSort.CREATED_AT_DESC)))))
                .hasSize(1);
    }

    // ---------- selectCopiedCounts ----------

    @Test
    void selectCopiedCounts는_그_차수의_차시와_과제와_시험과_설문을_센다() {
        //1. 구성 요소의 수가 모두 다른 차수와, 하나씩 있는 다른 차수 저장
        UUID classId = insert("차수", c -> { }).getId();
        insertContents(classId, 1, 2, 3, 4, 2, 5);
        insertContents(insert("다른 차수", c -> { }).getId(), 1, 1, 1, 1, 1, 1);

        //2. 그 차수의 건수만 조회되는지 확인
        ClassCopiedCountsEntity counts = classMapper.selectCopiedCounts(classId);
        assertThat(counts.getLessons()).isEqualTo(1);
        assertThat(counts.getAssignments()).isEqualTo(2);
        assertThat(counts.getExams()).isEqualTo(3);
        assertThat(counts.getExamQuestions()).isEqualTo(4);
        assertThat(counts.getSurveys()).isEqualTo(2);
        assertThat(counts.getSurveyQuestions()).isEqualTo(5);
    }

    // ---------- 담당자 ----------

    @Test
    void selectStaffsByClassIds는_insertStaff로_저장한_모든_필드를_이름과_이메일과_함께_읽는다() {
        //1. 차수 둘과 요청하지 않을 차수에 담당자 저장
        insertUser(kim, "김운영", "kim@example.com");
        insertUser(lee, "이강사", "lee@example.com");
        UUID classA = UUID.randomUUID();
        UUID classB = UUID.randomUUID();
        ClassStaffEntity operator = staff(classA, kim, ClassStaffRole.OPERATOR);
        operator.setAssignedBy(park);
        assertThat(classMapper.insertStaff(operator)).isEqualTo(1);
        classMapper.insertStaff(staff(classA, lee, ClassStaffRole.INSTRUCTOR));
        classMapper.insertStaff(staff(classB, lee, ClassStaffRole.OPERATOR));
        classMapper.insertStaff(staff(UUID.randomUUID(), kim, ClassStaffRole.OPERATOR));

        //2. 저장한 값에 이름과 이메일이 더해져 조회되는지 확인
        operator.setUserName("김운영");
        operator.setUserEmail("kim@example.com");
        assertThat(classMapper.selectStaffsByClassIds(List.of(classA))).hasSize(2).first()
                .usingRecursiveComparison().isEqualTo(operator);

        //3. 여러 차수를 요청하면 그 차수의 담당자만 조회되는지 확인
        assertThat(classMapper.selectStaffsByClassIds(List.of(classA, classB)))
                .extracting(ClassStaffEntity::getClassId).containsExactlyInAnyOrder(classA, classA, classB);
    }

    @Test
    void deleteStaff는_차수와_사용자와_자리가_모두_맞는_담당자만_삭제한다() {
        //1. 운영자이면서 강사인 kim과 운영자 lee 저장
        UUID classId = UUID.randomUUID();
        insertStaff(classId, kim, ClassStaffRole.OPERATOR);
        insertStaff(classId, kim, ClassStaffRole.INSTRUCTOR);
        insertStaff(classId, lee, ClassStaffRole.OPERATOR);

        //2. kim의 운영자 자리만 삭제되는지 확인
        assertThat(classMapper.deleteStaff(classId, kim, ClassStaffRole.OPERATOR)).isEqualTo(1);
        assertThat(classMapper.existsStaff(classId, kim, ClassStaffRole.OPERATOR)).isFalse();
        assertThat(classMapper.existsStaff(classId, kim, ClassStaffRole.INSTRUCTOR)).isTrue();
        assertThat(classMapper.existsStaff(classId, lee, ClassStaffRole.OPERATOR)).isTrue();
    }

    @Test
    void 담당자인지는_차수와_사용자와_자리가_모두_맞아야_한다() {
        //1. 차수 A는 운영자가 kim과 lee이고 강사가 park, 차수 B는 운영자가 lee이고 강사가 kim, 차수 C는 담당자가 없는 상태 준비
        UUID classA = insert("A", c -> { }).getId();
        UUID classB = insert("B", c -> { }).getId();
        UUID classC = insert("C", c -> { }).getId();
        insertStaff(classA, kim, ClassStaffRole.OPERATOR);
        insertStaff(classA, lee, ClassStaffRole.OPERATOR);
        insertStaff(classA, park, ClassStaffRole.INSTRUCTOR);
        insertStaff(classB, lee, ClassStaffRole.OPERATOR);
        insertStaff(classB, kim, ClassStaffRole.INSTRUCTOR);

        //2. 지정된 차수, 사용자, 자리가 모두 맞으면 담당자인지 확인
        assertThat(classMapper.existsStaff(classA, kim, ClassStaffRole.OPERATOR)).isTrue();
        assertThat(classMapper.existsStaff(classA, lee, ClassStaffRole.OPERATOR)).isTrue();
        assertThat(classMapper.existsStaff(classA, park, ClassStaffRole.INSTRUCTOR)).isTrue();

        //3. 하나라도 일치하지 않으면 담당자가 아닌지 확인
        // 같은 차수라도 자리가 다르면 아니다
        assertThat(classMapper.existsStaff(classA, park, ClassStaffRole.OPERATOR)).isFalse();
        assertThat(classMapper.existsStaff(classB, kim, ClassStaffRole.OPERATOR)).isFalse();
        // 담당자가 없는 차수, 없는 차수
        assertThat(classMapper.existsStaff(classC, kim, ClassStaffRole.OPERATOR)).isFalse();
        assertThat(classMapper.existsStaff(UUID.randomUUID(), kim, ClassStaffRole.OPERATOR)).isFalse();
    }

    private ApplyStatus applyStatus(UUID classId) {
        return classMapper.selectOverviewById(classId, currentUserId, BASE).getApplyStatus();
    }

    /** 조건으로 조회한 차수의 과정명. 건수도 같은 조건으로 세는지 함께 확인한다. */
    private List<String> titles(Consumer<ClassQueryCriteria> condition) {
        ClassQueryCriteria criteria = criteria(condition);
        List<String> titles = classMapper.selectList(criteria).stream().map(ClassOverviewEntity::getTitle).toList();
        assertThat(classMapper.selectCount(criteria)).isEqualTo(titles.size());
        return titles;
    }

    private ClassQueryCriteria criteria(Consumer<ClassQueryCriteria> condition) {
        ClassQueryCriteria criteria = new ClassQueryCriteria();
        criteria.setCurrentUserId(currentUserId);
        criteria.setNow(BASE);
        criteria.setPage(new PageQuery<>(0, 20, ClassSort.CREATED_AT_DESC));
        condition.accept(criteria);
        return criteria;
    }

    private static ClassEntity fullClass() {
        ClassEntity courseClass = new ClassEntity();
        courseClass.setId(UuidV7.next());
        courseClass.setCourseId(UUID.randomUUID());
        courseClass.setCourseVersion(3);
        courseClass.setCohortName("1기");
        courseClass.setTitle("스프링 기초");
        courseClass.setDescription("설명");
        courseClass.setCourseType(CourseType.CERTIFICATION);
        courseClass.setStatus(ClassStatus.OPEN);
        courseClass.setApplyStartAt(BASE.minus(1, ChronoUnit.DAYS));
        courseClass.setApplyEndAt(BASE.plus(1, ChronoUnit.DAYS));
        courseClass.setCapacity(30);
        courseClass.setEnrolledCount(12);
        courseClass.setMinProgressRate(new BigDecimal("72.50"));
        courseClass.setStartDate(LocalDate.of(2026, 2, 1));
        courseClass.setEndDate(LocalDate.of(2026, 3, 31));
        courseClass.setCreatedBy(UUID.randomUUID());
        courseClass.setCreatedAt(BASE);
        courseClass.setUpdatedAt(BASE.plusSeconds(1));
        return courseClass;
    }

    /** 점유 인원이 없는 준비 상태의 차수를 저장한다. */
    private ClassEntity insert(String title, Consumer<ClassEntity> change) {
        ClassEntity courseClass = fullClass();
        courseClass.setTitle(title);
        courseClass.setStatus(ClassStatus.DRAFT);
        courseClass.setEnrolledCount(0);
        change.accept(courseClass);
        classMapper.insert(courseClass);
        return courseClass;
    }

    /** 신청 시작이 BASE인 모집 중인 차수를 저장한다. */
    private UUID insertOpen(String title, Consumer<ClassEntity> change) {
        return insert(title, c -> {
            c.setStatus(ClassStatus.OPEN);
            c.setApplyStartAt(BASE);
            change.accept(c);
        }).getId();
    }

    private static void sortValues(ClassEntity courseClass, int createdDay, int applyEndDay, int startDay) {
        courseClass.setCreatedAt(BASE.plus(createdDay, ChronoUnit.DAYS));
        courseClass.setApplyEndAt(BASE.plus(applyEndDay, ChronoUnit.DAYS));
        courseClass.setStartDate(LocalDate.of(2026, 2, startDay));
    }

    private static ClassStaffEntity staff(UUID classId, UUID userId, ClassStaffRole staffRole) {
        ClassStaffEntity staff = new ClassStaffEntity();
        staff.setClassId(classId);
        staff.setUserId(userId);
        staff.setStaffRole(staffRole);
        staff.setAssignedAt(BASE);
        return staff;
    }

    private void insertStaff(UUID classId, UUID userId, ClassStaffRole staffRole) {
        classMapper.insertStaff(staff(classId, userId, staffRole));
    }

    private void insertUser(UUID userId, String name, String email) {
        jdbc.update("INSERT INTO USERS (ID, EMAIL, PASSWORD_HASH, NAME) VALUES (?, ?, 'hash', ?)", userId, email,
                name);
    }

    private void insertEnrollment(UUID classId, UUID userId, EnrollmentStatus status, Instant appliedAt) {
        jdbc.update("INSERT INTO ENROLLMENT (ID, USER_ID, CLASS_ID, STATUS, APPLIED_AT) VALUES (?, ?, ?, ?, ?)",
                UUID.randomUUID(), userId, classId, status.name(), appliedAt.atOffset(ZoneOffset.UTC));
    }

    private void insertLesson(UUID classId, int sortOrder) {
        jdbc.update("INSERT INTO LESSON (ID, CLASS_ID, TITLE, SORT_ORDER, DURATION_SEC) VALUES (?, ?, '차시', ?, 60)",
                UUID.randomUUID(), classId, sortOrder);
    }

    /** 문제와 문항은 마지막 시험과 설문에 넣는다. */
    private void insertContents(UUID classId, int lessons, int assignments, int exams, int examQuestions, int surveys,
            int surveyQuestions) {
        for (int i = 1; i <= lessons; i++) {
            insertLesson(classId, i);
        }
        for (int i = 1; i <= assignments; i++) {
            jdbc.update("""
                    INSERT INTO ASSIGNMENT (ID, CLASS_ID, TITLE, DESCRIPTION, DUE_AT)
                    VALUES (?, ?, '과제', '설명', CURRENT_TIMESTAMP)
                    """, UUID.randomUUID(), classId);
        }
        UUID examId = null;
        for (int i = 1; i <= exams; i++) {
            examId = UUID.randomUUID();
            jdbc.update("""
                    INSERT INTO EXAM (ID, CLASS_ID, TITLE, TIME_LIMIT_MIN, PASS_SCORE, OPEN_AT, CLOSE_AT)
                    VALUES (?, ?, '시험', 60, 60, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                    """, examId, classId);
        }
        for (int i = 1; i <= examQuestions; i++) {
            jdbc.update("""
                    INSERT INTO EXAM_QUESTION (ID, EXAM_ID, TYPE, QUESTION, POINTS, SORT_ORDER)
                    VALUES (?, ?, 'SHORT', '문제', 10, ?)
                    """, UUID.randomUUID(), examId, i);
        }
        UUID surveyId = null;
        for (int i = 1; i <= surveys; i++) {
            surveyId = UUID.randomUUID();
            jdbc.update("""
                    INSERT INTO SURVEY (ID, CLASS_ID, TITLE, OPEN_AT, CLOSE_AT)
                    VALUES (?, ?, '설문', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                    """, surveyId, classId);
        }
        for (int i = 1; i <= surveyQuestions; i++) {
            jdbc.update("""
                    INSERT INTO SURVEY_QUESTION (ID, SURVEY_ID, TYPE, QUESTION, SORT_ORDER)
                    VALUES (?, ?, 'TEXT', '문항', ?)
                    """, UUID.randomUUID(), surveyId, i);
        }
    }
}
