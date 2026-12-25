package com.example.lms.classes.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.boot.test.autoconfigure.MybatisTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.jdbc.core.JdbcTemplate;

import com.example.lms.classes.repository.dto.CanceledBy;
import com.example.lms.classes.repository.dto.EnrollmentEntity;
import com.example.lms.classes.repository.dto.EnrollmentOverviewEntity;
import com.example.lms.classes.repository.dto.EnrollmentQueryCriteria;
import com.example.lms.classes.repository.dto.EnrollmentStatus;
import com.example.lms.classes.service.dto.ClassEnrollmentSort;
import com.example.lms.classes.service.dto.EnrollmentSort;
import com.example.lms.common.paging.PageQuery;
import com.example.lms.common.paging.SortOption;
import com.example.lms.common.util.UuidV7;

/** 수강 건을 저장하고 조회하는 SQL을 H2에서 확인한다. */
@MybatisTest(properties = { "spring.test.database.replace=none",
        "spring.datasource.url=jdbc:h2:mem:lms-enrollment-mapper;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1" })
class EnrollmentMapperTest {

    @SpringBootConfiguration
    @EnableAutoConfiguration
    static class Config {
    }

    @Autowired
    EnrollmentMapper enrollmentMapper;
    @Autowired
    JdbcTemplate jdbc;

    private static final Instant BASE = Instant.parse("2026-01-01T00:00:00Z");

    private final UUID kim = UUID.randomUUID();
    private final UUID lee = UUID.randomUUID();
    private final UUID park = UUID.randomUUID();
    private final UUID spring = UUID.randomUUID();
    private final UUID java = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        jdbc.execute("SET REFERENTIAL_INTEGRITY FALSE");
        insertUser(kim, "김학습", "kim@example.com");
        insertUser(lee, "이학습", "Lee@example.com");
        insertUser(park, "박학습", "park@example.com");
        insertClass(spring, "Spring 기초", LocalDate.of(2026, 3, 31));
        insertClass(java, "자바", LocalDate.of(2026, 4, 30));
    }

    // ---------- insert, selectById ----------

    /** SELECT에서 컬럼을 빠뜨리면 오류 없이 값만 비므로, 모든 필드를 채워 넣고 그대로 조회되는지 확인한다. */
    @Test
    void selectById와_selectFirstWaiting은_insert로_저장한_모든_필드를_그대로_읽는다() {
        //1. 모든 필드를 채운 수강 건 저장
        EnrollmentEntity enrollment = fullEnrollment();
        assertThat(enrollmentMapper.insert(enrollment)).isEqualTo(1);

        //2. 저장한 값과 같은지 확인
        assertThat(enrollmentMapper.selectById(enrollment.getId())).usingRecursiveComparison().isEqualTo(enrollment);
        assertThat(enrollmentMapper.selectFirstWaiting(spring)).usingRecursiveComparison().isEqualTo(enrollment);

        //3. 없는 ID는 null인지 확인
        assertThat(enrollmentMapper.selectById(UUID.randomUUID())).isNull();
        assertThat(enrollmentMapper.selectOverviewById(UUID.randomUUID())).isNull();
    }

    // ---------- update ----------

    @Test
    void update는_상태와_그에_딸린_값을_변경하고_신청자와_차수와_진도율은_변경하지_않는다() {
        //1. 수강 건 둘 저장
        EnrollmentEntity before = insert(kim, spring, EnrollmentStatus.APPLIED,
                e -> e.setProgressRate(new BigDecimal("30.00")));
        EnrollmentEntity other = insert(lee, spring, EnrollmentStatus.APPLIED, e -> { });

        //2. 모든 필드를 변경하여 저장
        EnrollmentEntity after = fullEnrollment();
        after.setId(before.getId());
        after.setUserId(park);
        after.setClassId(java);
        after.setAppliedAt(BASE.plusSeconds(500));
        assertThat(enrollmentMapper.update(after, EnrollmentStatus.APPLIED)).isEqualTo(1);

        //3. 변경하지 않는 컬럼을 뺀 모든 값이 저장되었는지 확인
        String[] notUpdated = { "userId", "classId", "appliedAt", "progressRate" };
        EnrollmentEntity saved = enrollmentMapper.selectById(before.getId());
        assertThat(saved).usingRecursiveComparison().ignoringFields(notUpdated).isEqualTo(after);
        assertThat(saved).usingRecursiveComparison().comparingOnlyFields(notUpdated).isEqualTo(before);

        //4. 다른 수강 건은 그대로인지 확인
        assertThat(enrollmentMapper.selectById(other.getId())).usingRecursiveComparison().isEqualTo(other);
    }

    @Test
    void update는_조회했을_때의_상태와_다르면_한_행도_변경하지_않는다() {
        //1. 신청으로 조회한 뒤 승인된 수강 건 준비
        EnrollmentEntity enrollment = insert(kim, spring, EnrollmentStatus.ENROLLED, e -> { });

        //2. 신청을 기준으로 취소하면 0행이고 상태가 그대로인지 확인
        enrollment.setStatus(EnrollmentStatus.CANCELED);
        assertThat(enrollmentMapper.update(enrollment, EnrollmentStatus.APPLIED)).isZero();
        assertThat(status(enrollment)).isEqualTo(EnrollmentStatus.ENROLLED);
    }

    @Test
    void updateProgressRate는_그_수강_건의_진도율과_수정_일시만_변경한다() {
        //1. 수강 건 둘 가운데 하나의 진도율을 변경
        EnrollmentEntity enrollment = insert(kim, spring, EnrollmentStatus.ENROLLED, e -> { });
        EnrollmentEntity other = insert(lee, spring, EnrollmentStatus.ENROLLED, e -> { });
        assertThat(enrollmentMapper.updateProgressRate(enrollment.getId(), new BigDecimal("33.33"),
                BASE.plusSeconds(60))).isEqualTo(1);

        //2. 진도율과 수정 일시만 변경되었는지 확인
        enrollment.setProgressRate(new BigDecimal("33.33"));
        enrollment.setUpdatedAt(BASE.plusSeconds(60));
        assertThat(enrollmentMapper.selectById(enrollment.getId())).usingRecursiveComparison().isEqualTo(enrollment);
        assertThat(enrollmentMapper.selectById(other.getId())).usingRecursiveComparison().isEqualTo(other);
    }

    // ---------- 대기 ----------

    @Test
    void updateWaitingNos는_그_차수의_뒤_순번_대기자만_한_칸씩_당긴다() {
        //1. 대기 1번, 3번, 4번과 취소된 건, 다른 차수의 대기 3번 저장
        EnrollmentEntity first = insertWaiting(spring, 1);
        EnrollmentEntity third = insertWaiting(spring, 3);
        EnrollmentEntity fourth = insertWaiting(spring, 4);
        EnrollmentEntity canceled = insert(kim, spring, EnrollmentStatus.CANCELED, e -> { });
        EnrollmentEntity other = insertWaiting(java, 3);

        //2. 비어 있는 2번 뒤의 두 건만 변경하는지 확인
        assertThat(enrollmentMapper.updateWaitingNos(spring, 2, BASE.plusSeconds(60))).isEqualTo(2);
        assertThat(waitingNo(first)).isEqualTo(1);
        assertThat(waitingNo(third)).isEqualTo(2);
        assertThat(waitingNo(fourth)).isEqualTo(3);
        assertThat(waitingNo(canceled)).isNull();
        assertThat(waitingNo(other)).isEqualTo(3);

        //3. 변경한 건의 수정 일시를 저장했는지 확인
        assertThat(enrollmentMapper.selectById(third.getId()).getUpdatedAt()).isEqualTo(BASE.plusSeconds(60));
        assertThat(enrollmentMapper.selectById(first.getId()).getUpdatedAt()).isEqualTo(first.getUpdatedAt());
    }

    @Test
    void selectFirstWaiting은_그_차수에서_순번이_가장_빠른_대기자를_조회한다() {
        //1. 순서를 섞은 대기자와 다른 차수의 대기자, 신청 상태의 건 저장
        insertWaiting(spring, 2);
        EnrollmentEntity first = insertWaiting(spring, 1);
        insertWaiting(java, 3);
        insert(kim, spring, EnrollmentStatus.APPLIED, e -> { });

        //2. 1번이 조회되고 대기자가 없는 차수는 null인지 확인
        assertThat(enrollmentMapper.selectFirstWaiting(spring).getId()).isEqualTo(first.getId());
        assertThat(enrollmentMapper.selectFirstWaiting(UUID.randomUUID())).isNull();
    }

    @Test
    void selectMaxWaitingNo는_그_차수의_마지막_대기_순번이고_대기자가_없으면_0이다() {
        //1. 두 차수에 순번이 다른 대기자 저장
        insertWaiting(spring, 1);
        insertWaiting(spring, 2);
        insertWaiting(java, 7);

        //2. 차수마다 마지막 순번인지 확인
        assertThat(enrollmentMapper.selectMaxWaitingNo(spring)).isEqualTo(2);
        assertThat(enrollmentMapper.selectMaxWaitingNo(java)).isEqualTo(7);
        assertThat(enrollmentMapper.selectMaxWaitingNo(UUID.randomUUID())).isZero();
    }

    // ---------- updateExpired ----------

    @Test
    void updateExpired는_학습_종료일이_지난_차수의_수강_중인_건만_만료로_변경한다() {
        //1. 3월 31일에 종료하는 차수의 상태마다의 수강 건과, 4월 30일에 종료하는 차수의 수강 중인 건 저장
        List<EnrollmentEntity> ended = Stream.of(EnrollmentStatus.values())
                .map(status -> insert(kim, spring, status, e -> { })).toList();
        EnrollmentEntity ongoing = insert(kim, java, EnrollmentStatus.ENROLLED, e -> { });

        //2. 종료일 당일에는 변경하지 않는지 확인
        assertThat(enrollmentMapper.updateExpired(LocalDate.of(2026, 3, 31), BASE)).isZero();

        //3. 다음 날에는 수강 중인 건만 만료되고 수정 일시가 저장되는지 확인
        assertThat(enrollmentMapper.updateExpired(LocalDate.of(2026, 4, 1), BASE.plusSeconds(60))).isEqualTo(1);
        for (EnrollmentEntity enrollment : ended) {
            boolean expired = enrollment.getStatus() == EnrollmentStatus.ENROLLED;
            EnrollmentEntity saved = enrollmentMapper.selectById(enrollment.getId());
            assertThat(saved.getStatus()).isEqualTo(expired ? EnrollmentStatus.EXPIRED : enrollment.getStatus());
            assertThat(saved.getUpdatedAt()).isEqualTo(expired ? BASE.plusSeconds(60) : enrollment.getUpdatedAt());
        }
        assertThat(status(ongoing)).isEqualTo(EnrollmentStatus.ENROLLED);

        //4. 다시 실행하면 변경할 건이 없는지 확인
        assertThat(enrollmentMapper.updateExpired(LocalDate.of(2026, 4, 1), BASE)).isZero();
    }

    // ---------- selectOverviewById ----------

    @Test
    void selectOverviewById와_selectList는_모든_필드를_신청자와_차수의_값과_함께_읽는다() {
        //1. 모든 필드를 채운 수강 건 저장
        EnrollmentEntity enrollment = fullEnrollment();
        enrollmentMapper.insert(enrollment);

        //2. 수강 건의 값과 신청자, 차수의 값이 조회되는지 확인
        EnrollmentOverviewEntity overview = enrollmentMapper.selectOverviewById(enrollment.getId());
        assertThat(overview).usingRecursiveComparison()
                .comparingOnlyFields("id", "userId", "classId", "status", "waitingNo", "appliedAt", "approvedAt",
                        "progressRate", "completed")
                .isEqualTo(enrollment);
        assertThat(overview.getUserName()).isEqualTo("김학습");
        assertThat(overview.getEmail()).isEqualTo("kim@example.com");
        assertThat(overview.getClassTitle()).isEqualTo("Spring 기초");
        assertThat(overview.getStartDate()).isEqualTo(LocalDate.of(2026, 2, 1));
        assertThat(overview.getEndDate()).isEqualTo(LocalDate.of(2026, 3, 31));

        //3. 목록의 항목도 같은지 확인
        assertThat(enrollmentMapper.selectList(criteria(c -> { }))).singleElement().usingRecursiveComparison()
                .isEqualTo(overview);
    }

    @Test
    void 학습_현황은_그_수강_건의_필수_과제와_시험과_설문만_센다() {
        //1. 같은 차수를 수강하는 두 사용자 저장
        UUID enrollmentId = insert(kim, spring, EnrollmentStatus.ENROLLED, e -> { }).getId();
        UUID otherId = insert(lee, spring, EnrollmentStatus.ENROLLED, e -> { }).getId();

        //2. 차시 셋 가운데 하나는 완료, 하나는 시청 중으로 저장
        insertProgress(enrollmentId, insertLesson(1), true);
        insertProgress(enrollmentId, insertLesson(2), false);
        insertProgress(otherId, insertLesson(3), true);

        //3. 필수 과제 넷은 제출, 채점, 반려, 미제출로, 선택 과제는 제출로 저장
        insertSubmission(insertAssignment(true), enrollmentId, "SUBMITTED");
        insertSubmission(insertAssignment(true), enrollmentId, "GRADED");
        UUID rejected = insertAssignment(true);
        insertSubmission(rejected, enrollmentId, "REJECTED");
        insertSubmission(rejected, otherId, "SUBMITTED");
        insertAssignment(true);
        insertSubmission(insertAssignment(false), enrollmentId, "SUBMITTED");

        //4. 필수 시험 셋은 두 번 합격, 불합격, 채점 전으로, 선택 시험은 합격으로 저장
        UUID passed = insertExam(true);
        insertAttempt(passed, enrollmentId, 1, true);
        insertAttempt(passed, enrollmentId, 2, true);
        insertAttempt(insertExam(true), enrollmentId, 1, false);
        insertAttempt(insertExam(true), enrollmentId, 1, null);
        insertAttempt(insertExam(false), enrollmentId, 1, true);

        //5. 필수 설문 둘은 응답과 미응답으로, 선택 설문은 응답으로 저장
        insertResponse(insertSurvey(true), enrollmentId);
        insertResponse(insertSurvey(true), otherId);
        insertResponse(insertSurvey(false), enrollmentId);

        //6. 완료한 수와 전체 수를 확인
        EnrollmentOverviewEntity overview = enrollmentMapper.selectOverviewById(enrollmentId);
        assertThat(overview.getCompletedLessons()).isEqualTo(1);
        assertThat(overview.getTotalLessons()).isEqualTo(3);
        assertThat(overview.getAssignmentDone()).isEqualTo(2);
        assertThat(overview.getAssignmentTotal()).isEqualTo(4);
        assertThat(overview.getExamPassed()).isEqualTo(1);
        assertThat(overview.getExamTotal()).isEqualTo(3);
        assertThat(overview.getSurveyDone()).isEqualTo(1);
        assertThat(overview.getSurveyTotal()).isEqualTo(2);
    }

    // ---------- selectList, selectCount ----------

    @Test
    void selectList는_사용자나_차수가_일치하는_수강_건만_조회한다() {
        //1. 사용자와 차수의 조합이 다른 수강 건 저장
        UUID kimSpring = insert(kim, spring, EnrollmentStatus.APPLIED, e -> { }).getId();
        UUID kimJava = insert(kim, java, EnrollmentStatus.APPLIED, e -> { }).getId();
        UUID leeSpring = insert(lee, spring, EnrollmentStatus.APPLIED, e -> { }).getId();

        //2. 사용자와 차수로 조회한 결과를 확인
        assertThat(ids(c -> { })).hasSize(3);
        assertThat(ids(c -> c.setUserId(kim))).containsExactlyInAnyOrder(kimSpring, kimJava);
        assertThat(ids(c -> c.setClassId(spring))).containsExactlyInAnyOrder(kimSpring, leeSpring);
    }

    @Test
    void selectList는_선택한_상태_가운데_하나인_수강_건만_조회한다() {
        //1. 상태마다 수강 건 저장
        for (EnrollmentStatus status : EnrollmentStatus.values()) {
            insert(kim, spring, status, e -> { });
        }

        //2. 상태 둘을 선택하면 두 건이고 빈 목록이면 모두 조회되는지 확인
        assertThat(enrollmentMapper.selectList(criteria(
                c -> c.setStatuses(List.of(EnrollmentStatus.APPLIED, EnrollmentStatus.EXPIRED)))))
                .extracting(EnrollmentOverviewEntity::getStatus)
                .containsExactlyInAnyOrder(EnrollmentStatus.APPLIED, EnrollmentStatus.EXPIRED);
        assertThat(ids(c -> c.setStatuses(List.of()))).hasSize(EnrollmentStatus.values().length);
    }

    @Test
    void selectList는_앞뒤_공백과_대소문자를_무시하고_과정명으로_찾는다() {
        //1. 과정명이 다른 차수의 수강 건 저장
        UUID kimSpring = insert(kim, spring, EnrollmentStatus.APPLIED, e -> { }).getId();
        insert(kim, java, EnrollmentStatus.APPLIED, e -> { });

        //2. 과정명의 일부로 찾고 이름으로는 찾지 않는지 확인
        assertThat(ids(c -> c.setTitleKeyword(" sPRING "))).containsExactly(kimSpring);
        assertThat(ids(c -> c.setTitleKeyword("김학습"))).isEmpty();
        assertThat(ids(c -> c.setTitleKeyword("  "))).hasSize(2);
    }

    @Test
    void selectList는_앞뒤_공백과_대소문자를_무시하고_이름이나_이메일로_찾는다() {
        //1. 신청자가 다른 수강 건 저장
        UUID kimSpring = insert(kim, spring, EnrollmentStatus.APPLIED, e -> { }).getId();
        UUID leeSpring = insert(lee, spring, EnrollmentStatus.APPLIED, e -> { }).getId();

        //2. 이름과 이메일의 일부로 찾고 과정명으로는 찾지 않는지 확인
        assertThat(ids(c -> c.setUserKeyword("김학"))).containsExactly(kimSpring);
        assertThat(ids(c -> c.setUserKeyword(" lEE@ "))).containsExactly(leeSpring);
        assertThat(ids(c -> c.setUserKeyword("학습"))).hasSize(2);
        assertThat(ids(c -> c.setUserKeyword("spring"))).isEmpty();
        assertThat(ids(c -> c.setUserKeyword("  "))).hasSize(2);
    }

    @Test
    void selectList는_과정명_검색어의_퍼센트와_밑줄을_그_문자로_찾는다() {
        //1. 퍼센트나 밑줄이 든 과정명과, 그 자리에 다른 문자가 든 과정명의 수강 건 저장
        UUID percent = insertWithTitle("매출 50% 향상");
        insertWithTitle("매출 500 향상");
        UUID underscore = insertWithTitle("file_name 규칙");
        insertWithTitle("file-name 규칙");

        //2. 퍼센트와 밑줄을 임의의 문자가 아니라 그 문자로 찾는지 확인
        assertThat(ids(c -> c.setTitleKeyword("50%"))).containsExactly(percent);
        assertThat(ids(c -> c.setTitleKeyword("file_name"))).containsExactly(underscore);
    }

    @Test
    void selectList는_신청자_검색어의_퍼센트와_밑줄을_그_문자로_찾는다() {
        //1. 이름과 이메일에 퍼센트나 밑줄이 든 신청자와, 그 자리에 다른 문자가 든 신청자의 수강 건 저장
        UUID percentName = insertWithUser("50%학습", "u1@example.com");
        insertWithUser("500학습", "u2@example.com");
        UUID underscoreName = insertWithUser("a_b학습", "u3@example.com");
        insertWithUser("a-b학습", "u4@example.com");
        UUID percentEmail = insertWithUser("최학습", "70%off@example.com");
        insertWithUser("정학습", "700off@example.com");
        UUID underscoreEmail = insertWithUser("강학습", "c_d@example.com");
        insertWithUser("조학습", "c-d@example.com");

        //2. 이름에서 퍼센트와 밑줄을 그 문자로 찾는지 확인
        assertThat(ids(c -> c.setUserKeyword("50%"))).containsExactly(percentName);
        assertThat(ids(c -> c.setUserKeyword("a_b"))).containsExactly(underscoreName);

        //3. 이메일에서도 같은지 확인
        assertThat(ids(c -> c.setUserKeyword("70%"))).containsExactly(percentEmail);
        assertThat(ids(c -> c.setUserKeyword("c_d"))).containsExactly(underscoreEmail);
    }

    @Test
    void selectList는_수료_여부가_같은_수강_건만_조회한다() {
        //1. 수료한 건과 수강 중인 건 저장
        UUID completed = insert(kim, spring, EnrollmentStatus.COMPLETED, e -> e.setCompleted(true)).getId();
        UUID enrolled = insert(lee, spring, EnrollmentStatus.ENROLLED, e -> { }).getId();

        //2. 수료 여부마다 그 건만 조회되는지 확인
        assertThat(ids(c -> c.setCompleted(true))).containsExactly(completed);
        assertThat(ids(c -> c.setCompleted(false))).containsExactly(enrolled);
    }

    @Test
    void 모든_정렬_값을_XML에서_처리한다() {
        //1. 정렬하는 값의 순서가 서로 다른 수강 건 저장
        // 이름은 김이 빠르고 학습 종료일은 자바가 늦다
        UUID a = insert(kim, java, EnrollmentStatus.WAITING, e -> sortValues(e, 2, 3, 1, "50")).getId();
        UUID b = insert(lee, spring, EnrollmentStatus.WAITING, e -> sortValues(e, 1, 2, 3, "90")).getId();

        //2. 두 enum의 정렬마다 순서를 확인
        Stream.concat(Stream.of(EnrollmentSort.values()), Stream.of(ClassEnrollmentSort.values())).forEach(sort -> {
            List<UUID> expected = switch (((Enum<?>) sort).name()) {
                case "APPLIED_AT_ASC", "APPROVED_AT_ASC", "END_DATE_ASC", "WAITING_NO_DESC", "NAME_DESC",
                        "PROGRESS_RATE_DESC" -> List.of(b, a);
                case "APPLIED_AT_DESC", "APPROVED_AT_DESC", "END_DATE_DESC", "WAITING_NO_ASC", "NAME_ASC",
                        "PROGRESS_RATE_ASC" -> List.of(a, b);
                default -> throw new IllegalStateException(sort.toString());
            };
            assertThat(ids(c -> c.setPage(page(0, 20, sort)))).as(sort.toString())
                    .containsExactlyElementsOf(expected);
        });
    }

    @Test
    void 페이지로_나눠_조회하고_건수는_전체를_센다() {
        //1. 신청 일시가 다른 수강 건 셋 저장
        UUID first = insert(kim, spring, EnrollmentStatus.APPLIED, e -> e.setAppliedAt(BASE)).getId();
        UUID second = insert(lee, spring, EnrollmentStatus.APPLIED, e -> e.setAppliedAt(BASE.plusSeconds(1))).getId();
        UUID third = insert(park, spring, EnrollmentStatus.APPLIED, e -> e.setAppliedAt(BASE.plusSeconds(2))).getId();

        //2. 두 건씩 나눈 두 페이지와 전체 건수를 확인
        EnrollmentQueryCriteria page0 = criteria(c -> c.setPage(page(0, 2, ClassEnrollmentSort.APPLIED_AT_ASC)));
        EnrollmentQueryCriteria page1 = criteria(c -> c.setPage(page(1, 2, ClassEnrollmentSort.APPLIED_AT_ASC)));
        assertThat(enrollmentMapper.selectList(page0)).extracting(EnrollmentOverviewEntity::getId)
                .containsExactly(first, second);
        assertThat(enrollmentMapper.selectList(page1)).extracting(EnrollmentOverviewEntity::getId)
                .containsExactly(third);
        assertThat(enrollmentMapper.selectCount(page1)).isEqualTo(3);
    }

    // ---------- existsByStatuses, existsPending ----------

    @Test
    void existsByStatuses는_차수와_사용자와_상태가_모두_맞아야_참이다() {
        //1. kim의 수강 중인 건 저장
        insert(kim, spring, EnrollmentStatus.ENROLLED, e -> { });

        //2. 하나라도 다르면 거짓인지 확인
        List<EnrollmentStatus> active = List.of(EnrollmentStatus.APPLIED, EnrollmentStatus.ENROLLED);
        assertThat(enrollmentMapper.existsByStatuses(spring, kim, active)).isTrue();
        assertThat(enrollmentMapper.existsByStatuses(spring, kim, List.of(EnrollmentStatus.APPLIED))).isFalse();
        assertThat(enrollmentMapper.existsByStatuses(spring, lee, active)).isFalse();
        assertThat(enrollmentMapper.existsByStatuses(java, kim, active)).isFalse();
    }

    @Test
    void existsPending은_그_차수에_신청이나_대기가_있을_때만_참이다() {
        for (EnrollmentStatus status : EnrollmentStatus.values()) {
            //1. 그 상태의 수강 건 하나만 있는 차수 저장
            UUID classId = UUID.randomUUID();
            insert(kim, classId, status, e -> { });

            //2. 신청과 대기만 참인지 확인
            assertThat(enrollmentMapper.existsPending(classId)).as(status.name())
                    .isEqualTo(status == EnrollmentStatus.APPLIED || status == EnrollmentStatus.WAITING);
        }
        assertThat(enrollmentMapper.existsPending(spring)).isFalse();
    }

    private EnrollmentStatus status(EnrollmentEntity enrollment) {
        return enrollmentMapper.selectById(enrollment.getId()).getStatus();
    }

    private Integer waitingNo(EnrollmentEntity enrollment) {
        return enrollmentMapper.selectById(enrollment.getId()).getWaitingNo();
    }

    /** 조건으로 조회한 수강 건의 ID. 건수도 같은 조건으로 세는지 함께 확인한다. */
    private List<UUID> ids(Consumer<EnrollmentQueryCriteria> condition) {
        EnrollmentQueryCriteria criteria = criteria(condition);
        List<UUID> ids = enrollmentMapper.selectList(criteria).stream().map(EnrollmentOverviewEntity::getId).toList();
        assertThat(enrollmentMapper.selectCount(criteria)).isEqualTo(ids.size());
        return ids;
    }

    private static EnrollmentQueryCriteria criteria(Consumer<EnrollmentQueryCriteria> condition) {
        EnrollmentQueryCriteria criteria = new EnrollmentQueryCriteria();
        criteria.setPage(page(0, 20, EnrollmentSort.APPLIED_AT_DESC));
        condition.accept(criteria);
        return criteria;
    }

    private static PageQuery<SortOption> page(int page, int size, SortOption sort) {
        return new PageQuery<>(page, size, sort);
    }

    /** 실제로는 함께 채워지지 않는 값까지 모든 필드를 채운 대기 상태의 수강 건 */
    private EnrollmentEntity fullEnrollment() {
        EnrollmentEntity enrollment = new EnrollmentEntity();
        enrollment.setId(UuidV7.next());
        enrollment.setUserId(kim);
        enrollment.setClassId(spring);
        enrollment.setStatus(EnrollmentStatus.WAITING);
        enrollment.setWaitingNo(3);
        enrollment.setCanceledBy(CanceledBy.MANAGER);
        enrollment.setRejectReason("반려 사유");
        enrollment.setCancelReason("취소 사유");
        enrollment.setProgressRate(new BigDecimal("66.67"));
        enrollment.setCompleted(true);
        enrollment.setAppliedAt(BASE);
        enrollment.setApprovedAt(BASE.plusSeconds(1));
        enrollment.setApprovedBy(UUID.randomUUID());
        enrollment.setCanceledAt(BASE.plusSeconds(2));
        enrollment.setCompletedAt(BASE.plusSeconds(3));
        enrollment.setUpdatedAt(BASE.plusSeconds(4));
        return enrollment;
    }

    private EnrollmentEntity insert(UUID userId, UUID classId, EnrollmentStatus status,
            Consumer<EnrollmentEntity> change) {
        EnrollmentEntity enrollment = new EnrollmentEntity();
        enrollment.setId(UuidV7.next());
        enrollment.setUserId(userId);
        enrollment.setClassId(classId);
        enrollment.setStatus(status);
        enrollment.setProgressRate(new BigDecimal("0.00"));
        enrollment.setAppliedAt(BASE);
        enrollment.setUpdatedAt(BASE);
        change.accept(enrollment);
        enrollmentMapper.insert(enrollment);
        return enrollment;
    }

    /** 그 과정명의 새 차수에 kim의 수강 건을 저장한다. */
    private UUID insertWithTitle(String title) {
        UUID classId = UUID.randomUUID();
        insertClass(classId, title, LocalDate.of(2026, 3, 31));
        return insert(kim, classId, EnrollmentStatus.ENROLLED, e -> { }).getId();
    }

    /** 그 이름과 이메일의 새 사용자의 수강 건을 저장한다. */
    private UUID insertWithUser(String name, String email) {
        UUID userId = UUID.randomUUID();
        insertUser(userId, name, email);
        return insert(userId, spring, EnrollmentStatus.ENROLLED, e -> { }).getId();
    }

    private EnrollmentEntity insertWaiting(UUID classId, int waitingNo) {
        return insert(kim, classId, EnrollmentStatus.WAITING, e -> e.setWaitingNo(waitingNo));
    }

    private static void sortValues(EnrollmentEntity enrollment, int appliedDay, int approvedDay, int waitingNo,
            String progressRate) {
        enrollment.setAppliedAt(BASE.plus(appliedDay, ChronoUnit.DAYS));
        enrollment.setApprovedAt(BASE.plus(approvedDay, ChronoUnit.DAYS));
        enrollment.setWaitingNo(waitingNo);
        enrollment.setProgressRate(new BigDecimal(progressRate));
    }

    private void insertUser(UUID userId, String name, String email) {
        jdbc.update("INSERT INTO USERS (ID, EMAIL, PASSWORD_HASH, NAME) VALUES (?, ?, 'hash', ?)", userId, email,
                name);
    }

    private void insertClass(UUID classId, String title, LocalDate endDate) {
        jdbc.update("""
                INSERT INTO CLASS (ID, COURSE_ID, COHORT_NAME, TITLE, APPLY_START_AT, APPLY_END_AT, CAPACITY, START_DATE, END_DATE)
                VALUES (?, ?, '1기', ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 10, '2026-02-01', ?)
                """, classId, UUID.randomUUID(), title, endDate);
    }

    private UUID insertLesson(int sortOrder) {
        UUID lessonId = UUID.randomUUID();
        jdbc.update("INSERT INTO LESSON (ID, CLASS_ID, TITLE, SORT_ORDER, DURATION_SEC) VALUES (?, ?, '차시', ?, 60)",
                lessonId, spring, sortOrder);
        return lessonId;
    }

    private void insertProgress(UUID enrollmentId, UUID lessonId, boolean completed) {
        jdbc.update("""
                INSERT INTO LESSON_PROGRESS (ID, ENROLLMENT_ID, LESSON_ID, WATCHED_MAP, COMPLETED)
                VALUES (?, ?, ?, ?, ?)
                """, UUID.randomUUID(), enrollmentId, lessonId, new byte[0], completed);
    }

    private UUID insertAssignment(boolean required) {
        UUID assignmentId = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO ASSIGNMENT (ID, CLASS_ID, TITLE, DESCRIPTION, DUE_AT, REQUIRED)
                VALUES (?, ?, '과제', '설명', CURRENT_TIMESTAMP, ?)
                """, assignmentId, spring, required);
        return assignmentId;
    }

    private void insertSubmission(UUID assignmentId, UUID enrollmentId, String status) {
        jdbc.update("INSERT INTO SUBMISSION (ID, ASSIGNMENT_ID, ENROLLMENT_ID, STATUS) VALUES (?, ?, ?, ?)",
                UUID.randomUUID(), assignmentId, enrollmentId, status);
    }

    private UUID insertExam(boolean required) {
        UUID examId = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO EXAM (ID, CLASS_ID, TITLE, TIME_LIMIT_MIN, PASS_SCORE, OPEN_AT, CLOSE_AT, REQUIRED)
                VALUES (?, ?, '시험', 60, 60, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, ?)
                """, examId, spring, required);
        return examId;
    }

    private void insertAttempt(UUID examId, UUID enrollmentId, int attemptNo, Boolean passed) {
        jdbc.update("""
                INSERT INTO EXAM_ATTEMPT (ID, EXAM_ID, ENROLLMENT_ID, ATTEMPT_NO, PASSED, STARTED_AT, EXPIRES_AT)
                VALUES (?, ?, ?, ?, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, UUID.randomUUID(), examId, enrollmentId, attemptNo, passed);
    }

    private UUID insertSurvey(boolean required) {
        UUID surveyId = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO SURVEY (ID, CLASS_ID, TITLE, OPEN_AT, CLOSE_AT, REQUIRED)
                VALUES (?, ?, '설문', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, ?)
                """, surveyId, spring, required);
        return surveyId;
    }

    private void insertResponse(UUID surveyId, UUID enrollmentId) {
        jdbc.update("INSERT INTO SURVEY_RESPONSE (ID, SURVEY_ID, ENROLLMENT_ID) VALUES (?, ?, ?)", UUID.randomUUID(),
                surveyId, enrollmentId);
    }
}
