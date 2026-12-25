package com.example.lms.classes.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.boot.test.autoconfigure.MybatisTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.jdbc.core.JdbcTemplate;

import com.example.lms.classes.repository.dto.EnrollmentStatus;
import com.example.lms.classes.repository.dto.LessonProgressEntity;
import com.example.lms.classes.repository.dto.LessonProgressExportEntity;
import com.example.lms.common.paging.PageQuery;
import com.example.lms.common.util.UuidV7;

/** 차시 진도를 저장하고 조회하는 SQL을 H2에서 확인한다. */
@MybatisTest(properties = { "spring.test.database.replace=none",
        "spring.datasource.url=jdbc:h2:mem:lms-lesson-progress-mapper;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1" })
class LessonProgressMapperTest {

    @SpringBootConfiguration
    @EnableAutoConfiguration
    static class Config {
    }

    @Autowired
    LessonProgressMapper lessonProgressMapper;
    @Autowired
    JdbcTemplate jdbc;

    private static final Instant BASE = Instant.parse("2026-01-01T00:00:00Z");

    private final UUID enrollmentId = UUID.randomUUID();
    private final UUID lessonId = UUID.randomUUID();
    private final UUID classId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        jdbc.execute("SET REFERENTIAL_INTEGRITY FALSE");
    }

    // ---------- insert, selectForUpdate, selectListByEnrollmentId ----------

    /** SELECT에서 컬럼을 빠뜨리면 오류 없이 값만 비므로, 모든 필드를 채워 넣고 그대로 조회되는지 확인한다. */
    @Test
    void selectForUpdate와_selectListByEnrollmentId는_insert로_저장한_모든_필드를_그대로_읽는다() {
        //1. 모든 필드를 채운 진도 저장
        LessonProgressEntity progress = progress(enrollmentId, lessonId);
        assertThat(lessonProgressMapper.insert(progress)).isEqualTo(1);

        //2. 저장한 값과 같은지 확인
        assertThat(lessonProgressMapper.selectForUpdate(enrollmentId, lessonId)).usingRecursiveComparison()
                .isEqualTo(progress);
        assertThat(lessonProgressMapper.selectListByEnrollmentId(enrollmentId)).singleElement()
                .usingRecursiveComparison().isEqualTo(progress);
    }

    @Test
    void insert는_같은_수강_건과_차시의_진도가_이미_있으면_저장하지_않는다() {
        //1. 진도를 저장한 뒤 같은 수강 건과 차시의 진도를 다시 저장
        LessonProgressEntity first = progress(enrollmentId, lessonId);
        lessonProgressMapper.insert(first);
        LessonProgressEntity second = progress(enrollmentId, lessonId);
        second.setLastPositionSec(999);

        //2. 오류 없이 0행이고 먼저 저장한 값이 남는지 확인
        assertThat(lessonProgressMapper.insert(second)).isZero();
        assertThat(lessonProgressMapper.selectForUpdate(enrollmentId, lessonId)).usingRecursiveComparison()
                .isEqualTo(first);

        //3. 수강 건이나 차시가 다르면 저장되는지 확인
        assertThat(lessonProgressMapper.insert(progress(enrollmentId, UUID.randomUUID()))).isEqualTo(1);
        assertThat(lessonProgressMapper.insert(progress(UUID.randomUUID(), lessonId))).isEqualTo(1);
    }

    @Test
    void 진도는_수강_건과_차시가_모두_일치하는_것만_조회한다() {
        //1. 수강 건이나 차시가 다른 진도 저장
        LessonProgressEntity progress = progress(enrollmentId, lessonId);
        LessonProgressEntity otherLesson = progress(enrollmentId, UUID.randomUUID());
        lessonProgressMapper.insert(progress);
        lessonProgressMapper.insert(otherLesson);
        lessonProgressMapper.insert(progress(UUID.randomUUID(), lessonId));

        //2. 단건과 목록이 그 수강 건의 것만 조회하는지 확인
        assertThat(lessonProgressMapper.selectForUpdate(enrollmentId, lessonId).getId()).isEqualTo(progress.getId());
        assertThat(lessonProgressMapper.selectForUpdate(enrollmentId, UUID.randomUUID())).isNull();
        assertThat(lessonProgressMapper.selectListByEnrollmentId(enrollmentId))
                .extracting(LessonProgressEntity::getId)
                .containsExactlyInAnyOrder(progress.getId(), otherLesson.getId());
    }

    // ---------- update ----------

    @Test
    void update는_그_진도의_시청_값만_변경하고_수강_건과_차시는_변경하지_않는다() {
        //1. 진도 둘 저장
        LessonProgressEntity before = progress(enrollmentId, lessonId);
        LessonProgressEntity other = progress(enrollmentId, UUID.randomUUID());
        lessonProgressMapper.insert(before);
        lessonProgressMapper.insert(other);

        //2. 모든 필드를 변경하여 저장
        LessonProgressEntity after = progress(UUID.randomUUID(), UUID.randomUUID());
        after.setId(before.getId());
        after.setLastPositionSec(300);
        after.setWatchedSec(200);
        after.setWatchedMap(new byte[] { 9, 8, 7 });
        after.setLastHeartbeatAt(BASE.plusMillis(1_234));
        after.setCompleted(false);
        after.setCompletedAt(null);
        after.setUpdatedAt(BASE.plusSeconds(100));
        assertThat(lessonProgressMapper.update(after)).isEqualTo(1);

        //3. 수강 건과 차시를 뺀 값이 저장되었는지 확인
        assertThat(lessonProgressMapper.selectForUpdate(enrollmentId, lessonId)).usingRecursiveComparison()
                .ignoringFields("enrollmentId", "lessonId").isEqualTo(after);

        //4. 다른 진도는 그대로인지 확인
        assertThat(lessonProgressMapper.selectForUpdate(enrollmentId, other.getLessonId()))
                .usingRecursiveComparison().isEqualTo(other);
    }

    // ---------- selectCompletedCount, existsByLessonId ----------

    @Test
    void selectCompletedCount는_그_수강_건의_완료한_차시만_센다() {
        //1. 완료한 차시 둘과 시청 중인 차시, 다른 수강 건의 완료한 차시 저장
        lessonProgressMapper.insert(progress(enrollmentId, UUID.randomUUID()));
        lessonProgressMapper.insert(progress(enrollmentId, UUID.randomUUID()));
        LessonProgressEntity watching = progress(enrollmentId, UUID.randomUUID());
        watching.setCompleted(false);
        lessonProgressMapper.insert(watching);
        lessonProgressMapper.insert(progress(UUID.randomUUID(), UUID.randomUUID()));

        //2. 두 건인지 확인
        assertThat(lessonProgressMapper.selectCompletedCount(enrollmentId)).isEqualTo(2);
    }

    @Test
    void existsByLessonId는_그_차시의_진도가_있을_때만_참이다() {
        //1. 진도를 저장하고 그 차시만 참인지 확인
        lessonProgressMapper.insert(progress(enrollmentId, lessonId));
        assertThat(lessonProgressMapper.existsByLessonId(lessonId)).isTrue();
        assertThat(lessonProgressMapper.existsByLessonId(UUID.randomUUID())).isFalse();
    }

    // ---------- selectExportList ----------

    @Test
    void selectExportList는_승인된_적이_있는_수강_건과_차시마다_한_행을_조회한다() {
        //1. 차시 둘인 차수에 신청 일시가 다른 수강 중인 건과 취소된 건, 승인된 적이 없는 건 저장
        insertLesson(classId, 2, "2강");
        UUID first = insertLesson(classId, 1, "1강");
        UUID enrolled = insertEnrollment("김학습", EnrollmentStatus.ENROLLED, 1, true);
        UUID canceled = insertEnrollment("이학습", EnrollmentStatus.CANCELED, 2, true);
        insertEnrollment("박학습", EnrollmentStatus.APPLIED, 3, false);

        //2. 수강 중인 건의 1강의 진도와 다른 차수의 차시 저장
        LessonProgressEntity progress = progress(enrolled, first);
        lessonProgressMapper.insert(progress);
        insertLesson(UUID.randomUUID(), 1, "다른 차수");

        //3. 신청 일시, 차시의 정렬 순서로 조회되고 승인된 적이 없는 건은 없는지 확인
        List<LessonProgressExportEntity> rows = lessonProgressMapper.selectExportList(classId,
                PageQuery.of(0, 100));
        assertThat(rows).extracting(LessonProgressExportEntity::getEnrollmentId,
                LessonProgressExportEntity::getLessonTitle)
                .containsExactly(tuple(enrolled, "1강"), tuple(enrolled, "2강"), tuple(canceled, "1강"),
                        tuple(canceled, "2강"));

        //4. 진도가 있는 행의 모든 필드를 확인
        LessonProgressExportEntity row = rows.getFirst();
        assertThat(row.getUserName()).isEqualTo("김학습");
        assertThat(row.getEmail()).isEqualTo("김학습@example.com");
        assertThat(row.getStatus()).isEqualTo(EnrollmentStatus.ENROLLED);
        assertThat(row.getProgressRate()).isEqualTo(new BigDecimal("50.00"));
        assertThat(row.getLessonOrder()).isEqualTo(1);
        assertThat(row.getDurationSec()).isEqualTo(600);
        assertThat(row.getWatchedSec()).isEqualTo(progress.getWatchedSec());
        assertThat(row.isCompleted()).isTrue();
        assertThat(row.getCompletedAt()).isEqualTo(progress.getCompletedAt());

        //5. 진도가 없는 차시는 시청하지 않은 것인지 확인
        assertThat(rows.get(1).getWatchedSec()).isZero();
        assertThat(rows.get(1).isCompleted()).isFalse();
        assertThat(rows.get(1).getCompletedAt()).isNull();

        //6. 조회 범위가 적용되는지 확인
        assertThat(lessonProgressMapper.selectExportList(classId, PageQuery.of(0, 3))).hasSize(3);
        assertThat(lessonProgressMapper.selectExportList(classId, PageQuery.of(1, 3))).hasSize(1);
    }

    /** 모든 필드를 채운 완료한 차시의 진도 */
    private static LessonProgressEntity progress(UUID enrollmentId, UUID lessonId) {
        LessonProgressEntity progress = new LessonProgressEntity();
        progress.setId(UuidV7.next());
        progress.setEnrollmentId(enrollmentId);
        progress.setLessonId(lessonId);
        progress.setLastPositionSec(590);
        progress.setWatchedSec(560);
        progress.setWatchedMap(new byte[] { 1, 2, 3, -1 });
        progress.setLastHeartbeatAt(BASE.plusMillis(123));
        progress.setCompleted(true);
        progress.setCompletedAt(BASE.plusSeconds(1));
        progress.setCreatedAt(BASE);
        progress.setUpdatedAt(BASE.plusSeconds(2));
        return progress;
    }

    /** ID의 순서는 정렬 순서와 반대이다. ID로 정렬하면 정렬 순서와 다르게 조회된다. */
    private UUID insertLesson(UUID lessonClassId, int sortOrder, String title) {
        UUID id = new UUID(Long.MAX_VALUE - sortOrder, UUID.randomUUID().getLeastSignificantBits());
        jdbc.update("INSERT INTO LESSON (ID, CLASS_ID, TITLE, SORT_ORDER, DURATION_SEC) VALUES (?, ?, ?, ?, 600)", id,
                lessonClassId, title, sortOrder);
        return id;
    }

    private UUID insertEnrollment(String name, EnrollmentStatus status, int appliedSec, boolean approved) {
        UUID userId = UUID.randomUUID();
        jdbc.update("INSERT INTO USERS (ID, EMAIL, PASSWORD_HASH, NAME) VALUES (?, ?, 'hash', ?)", userId,
                name + "@example.com", name);
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO ENROLLMENT (ID, USER_ID, CLASS_ID, STATUS, PROGRESS_RATE, APPLIED_AT, APPROVED_AT)
                VALUES (?, ?, ?, ?, 50.00, ?, ?)
                """, id, userId, classId, status.name(), BASE.plusSeconds(appliedSec).atOffset(ZoneOffset.UTC),
                approved ? BASE.atOffset(ZoneOffset.UTC) : null);
        return id;
    }
}
