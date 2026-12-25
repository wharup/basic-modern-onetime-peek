package com.example.lms.classes.repository;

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

import com.example.lms.classes.repository.dto.LessonEntity;
import com.example.lms.common.util.UuidV7;

/** 차시를 저장하고 조회하는 SQL을 H2에서 확인한다. */
@MybatisTest(properties = { "spring.test.database.replace=none",
        "spring.datasource.url=jdbc:h2:mem:lms-lesson-mapper;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1" })
class LessonMapperTest {

    @SpringBootConfiguration
    @EnableAutoConfiguration
    static class Config {
    }

    @Autowired
    LessonMapper lessonMapper;
    @Autowired
    JdbcTemplate jdbc;

    private static final Instant BASE = Instant.parse("2026-01-01T00:00:00Z");

    private final UUID classId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        jdbc.execute("SET REFERENTIAL_INTEGRITY FALSE");
    }

    // ---------- insert, selectById, selectListByClassId ----------

    /** SELECT에서 컬럼을 빠뜨리면 오류 없이 값만 비므로, 모든 필드를 채워 넣고 그대로 조회되는지 확인한다. */
    @Test
    void selectById와_selectListByClassId는_insert로_저장한_모든_필드를_그대로_읽는다() {
        //1. 모든 필드를 채운 차시 저장
        LessonEntity lesson = lesson(classId, 1);
        assertThat(lessonMapper.insert(lesson)).isEqualTo(1);

        //2. 저장한 값과 같은지 확인
        assertThat(lessonMapper.selectById(lesson.getId())).usingRecursiveComparison().isEqualTo(lesson);
        assertThat(lessonMapper.selectListByClassId(classId)).singleElement().usingRecursiveComparison()
                .isEqualTo(lesson);

        //3. 없는 ID는 null인지 확인
        assertThat(lessonMapper.selectById(UUID.randomUUID())).isNull();
    }

    @Test
    void selectListByClassId와_selectCountByClassId는_그_차수의_차시만_정렬_순서대로_조회한다() {
        //1. 순서를 섞은 차시 셋과 다른 차수의 차시 저장
        for (int sortOrder : new int[] { 3, 1, 2 }) {
            lessonMapper.insert(lesson(classId, sortOrder));
        }
        lessonMapper.insert(lesson(UUID.randomUUID(), 1));

        //2. 정렬 순서대로 세 건인지 확인
        assertThat(lessonMapper.selectListByClassId(classId)).extracting(LessonEntity::getSortOrder)
                .containsExactly(1, 2, 3);
        assertThat(lessonMapper.selectCountByClassId(classId)).isEqualTo(3);

        //3. 차시가 없는 차수는 빈 목록과 0건인지 확인
        assertThat(lessonMapper.selectListByClassId(UUID.randomUUID())).isEmpty();
        assertThat(lessonMapper.selectCountByClassId(UUID.randomUUID())).isZero();
    }

    // ---------- update, delete ----------

    @Test
    void update는_그_차시의_내용만_변경하고_차수는_변경하지_않는다() {
        //1. 차시 둘 저장
        LessonEntity before = lesson(classId, 1);
        LessonEntity other = lesson(classId, 2);
        lessonMapper.insert(before);
        lessonMapper.insert(other);

        //2. 모든 필드를 변경하여 저장
        LessonEntity after = lesson(UUID.randomUUID(), 5);
        after.setId(before.getId());
        after.setTitle("변경한 차시");
        after.setDurationSec(900);
        after.setContentUrl(null);
        after.setCreatedAt(BASE.plusSeconds(100));
        after.setUpdatedAt(BASE.plusSeconds(200));
        assertThat(lessonMapper.update(after)).isEqualTo(1);

        //3. 차수와 생성 일시를 뺀 값이 저장되었는지 확인
        LessonEntity saved = lessonMapper.selectById(before.getId());
        assertThat(saved).usingRecursiveComparison().ignoringFields("classId", "createdAt").isEqualTo(after);
        assertThat(saved.getClassId()).isEqualTo(classId);
        assertThat(saved.getCreatedAt()).isEqualTo(BASE);

        //4. 다른 차시는 그대로이고 없는 차시는 0행인지 확인
        assertThat(lessonMapper.selectById(other.getId())).usingRecursiveComparison().isEqualTo(other);
        assertThat(lessonMapper.update(lesson(classId, 9))).isZero();
    }

    @Test
    void delete는_그_차시만_삭제한다() {
        //1. 차시 둘 가운데 하나를 삭제
        LessonEntity lesson = lesson(classId, 1);
        lessonMapper.insert(lesson);
        lessonMapper.insert(lesson(classId, 2));
        assertThat(lessonMapper.delete(lesson.getId())).isEqualTo(1);

        //2. 나머지는 남고 이미 삭제된 차시는 0행인지 확인
        assertThat(lessonMapper.selectListByClassId(classId)).extracting(LessonEntity::getSortOrder)
                .containsExactly(2);
        assertThat(lessonMapper.delete(lesson.getId())).isZero();
    }

    // ---------- existsBySortOrder ----------

    @Test
    void 정렬_순서의_중복은_같은_차수_안에서만_판단한다() {
        //1. 정렬 순서가 1인 차시 저장
        lessonMapper.insert(lesson(classId, 1));

        //2. 같은 차수의 같은 순서만 중복인지 확인
        assertThat(lessonMapper.existsBySortOrder(classId, 1)).isTrue();
        assertThat(lessonMapper.existsBySortOrder(classId, 2)).isFalse();
        assertThat(lessonMapper.existsBySortOrder(UUID.randomUUID(), 1)).isFalse();
    }

    private static LessonEntity lesson(UUID classId, int sortOrder) {
        LessonEntity lesson = new LessonEntity();
        lesson.setId(UuidV7.next());
        lesson.setClassId(classId);
        lesson.setTitle(sortOrder + "강");
        lesson.setSortOrder(sortOrder);
        lesson.setDurationSec(600);
        lesson.setContentUrl("/" + sortOrder + ".mp4");
        lesson.setCreatedAt(BASE);
        lesson.setUpdatedAt(BASE.plusSeconds(1));
        return lesson;
    }
}
