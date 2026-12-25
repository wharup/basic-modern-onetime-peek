package com.example.lms.common.util;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

/** 생성한 값이 UUIDv7이고, 같은 밀리초에 생성한 값도 생성한 순서대로 커지는지 확인한다. */
class UuidV7Test {

    @Test
    void 생성한_값은_UUIDv7이다() {
        //1. 순번이 커진 값도 포함되도록 연달아 생성
        List<UUID> ids = Stream.generate(UuidV7::next).limit(10_000).toList();

        //2. 모든 값의 버전이 7이고 변형(variant)이 2인지 확인
        assertThat(ids).allSatisfy(id -> {
            assertThat(id.version()).isEqualTo(7);
            assertThat(id.variant()).isEqualTo(2);
        });
    }

    @Test
    void 같은_밀리초에_생성한_값도_생성한_순서대로_커진다() {
        //1. 한 밀리초에 여러 개가 생성되도록 연달아 생성
        List<UUID> ids = Stream.generate(UuidV7::next).limit(10_000).toList();

        //2. 생성한 순서가 값의 순서와 같고 겹치는 값이 없는지 확인
        assertThat(ids).isSorted().doesNotHaveDuplicates();
    }

    @Test
    void 순번을_다_써도_생성한_순서대로_커진다() {
        //1. 시계가 멈춘 것처럼 같은 시각으로 순번의 개수(4,096)보다 많이 생성
        long now = System.currentTimeMillis();
        List<UUID> ids = Stream.generate(() -> UuidV7.next(now)).limit(10_000).toList();

        //2. 생성한 순서가 값의 순서와 같고 겹치는 값이 없는지 확인
        assertThat(ids).isSorted().doesNotHaveDuplicates();
    }

    @Test
    void 시계가_뒤로_가도_생성한_순서대로_커진다() {
        //1. 현재 시각으로 생성한 뒤 1초 전의 시각으로 생성
        long now = System.currentTimeMillis();
        UUID before = UuidV7.next(now);
        UUID after = UuidV7.next(now - 1_000);

        //2. 나중에 생성한 값이 더 큰지 확인
        assertThat(after).isGreaterThan(before);
    }

    @Test
    void 여러_스레드가_동시에_생성해도_순번이_겹치지_않는다() throws Exception {
        //1. 스레드 8개가 동시에 10,000개씩 생성
        List<Long> prefixes = new ArrayList<>();
        try (ExecutorService executor = Executors.newFixedThreadPool(8)) {
            List<Future<List<UUID>>> results = new ArrayList<>();
            for (int i = 0; i < 8; i++) {
                results.add(executor.submit(() -> Stream.generate(UuidV7::next).limit(10_000).toList()));
            }
            for (Future<List<UUID>> result : results) {
                result.get().forEach(id -> prefixes.add(id.getMostSignificantBits()));
            }
        }

        //2. 시각과 순번이 들어 있는 앞 64비트가 모두 다른지 확인
        assertThat(prefixes).doesNotHaveDuplicates();
    }
}
