package com.example.lms.classes.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.boot.test.autoconfigure.MybatisTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.jdbc.core.JdbcTemplate;

import com.example.lms.classes.repository.dto.ClassStaffRole;

/** 차수 담당자(class_staff)를 읽는 SQL을 H2에서 확인한다. */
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

    private final UUID kim = UUID.randomUUID();
    private final UUID lee = UUID.randomUUID();
    private final UUID park = UUID.randomUUID();
    private final UUID classA = UUID.randomUUID();
    private final UUID classB = UUID.randomUUID();
    private final UUID classC = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        jdbc.execute("SET REFERENTIAL_INTEGRITY FALSE");
        // 차수 A: 운영자 kim, lee / 강사 park. 차수 B: 운영자 lee / 강사 kim. 차수 C: 담당자 없음
        insertClass(classA);
        insertClass(classB);
        insertClass(classC);
        insertStaff(classA, kim, ClassStaffRole.OPERATOR);
        insertStaff(classA, lee, ClassStaffRole.OPERATOR);
        insertStaff(classA, park, ClassStaffRole.INSTRUCTOR);
        insertStaff(classB, lee, ClassStaffRole.OPERATOR);
        insertStaff(classB, kim, ClassStaffRole.INSTRUCTOR);
    }

    @Test
    void 담당자인지는_차수와_사용자와_자리가_모두_맞아야_한다() {
        //1. 지정된 차수, 사용자, 자리가 모두 맞으면 담당자인지 확인
        assertThat(classMapper.existsStaff(classA, kim, ClassStaffRole.OPERATOR)).isTrue();
        assertThat(classMapper.existsStaff(classA, lee, ClassStaffRole.OPERATOR)).isTrue();
        assertThat(classMapper.existsStaff(classA, park, ClassStaffRole.INSTRUCTOR)).isTrue();

        //2. 하나라도 일치하지 않으면 담당자가 아닌지 확인
        // 같은 차수라도 자리가 다르면 아니다
        assertThat(classMapper.existsStaff(classA, park, ClassStaffRole.OPERATOR)).isFalse();
        assertThat(classMapper.existsStaff(classB, kim, ClassStaffRole.OPERATOR)).isFalse();
        // 담당자가 없는 차수, 없는 차수
        assertThat(classMapper.existsStaff(classC, kim, ClassStaffRole.OPERATOR)).isFalse();
        assertThat(classMapper.existsStaff(UUID.randomUUID(), kim, ClassStaffRole.OPERATOR)).isFalse();
    }

    private void insertClass(UUID classId) {
        jdbc.update("""
                INSERT INTO CLASS (ID, COURSE_ID, COHORT_NAME, TITLE, APPLY_START_AT, APPLY_END_AT, CAPACITY, START_DATE, END_DATE)
                VALUES (?, ?, '1차', '과정', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 10, CURRENT_DATE, CURRENT_DATE)
                """, classId, UUID.randomUUID());
    }

    private void insertStaff(UUID classId, UUID userId, ClassStaffRole staffRole) {
        jdbc.update("INSERT INTO CLASS_STAFF (CLASS_ID, USER_ID, STAFF_ROLE) VALUES (?, ?, ?)", classId, userId,
                staffRole.name());
    }
}
