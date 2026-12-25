package com.example.lms.common.util;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** 검색어로 LIKE 패턴을 생성하는지 확인한다. */
class LikeUtilTest {

    @Test
    void 검색어의_앞뒤_공백을_제거하고_소문자로_변환해_앞뒤에_퍼센트를_붙인다() {
        //1. 공백과 대문자가 든 검색어의 패턴 확인
        assertThat(LikeUtil.contains("  Java 기초 ")).isEqualTo("%java 기초%");
    }

    @Test
    void 검색어의_퍼센트와_밑줄과_역슬래시는_이스케이프한다() {
        //1. LIKE가 특별하게 다루는 문자마다 앞에 역슬래시가 붙는지 확인
        assertThat(LikeUtil.contains("50%")).isEqualTo("%50\\%%");
        assertThat(LikeUtil.contains("file_name")).isEqualTo("%file\\_name%");
        assertThat(LikeUtil.contains("a\\b")).isEqualTo("%a\\\\b%");
    }
}
