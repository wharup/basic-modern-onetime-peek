package com.example.lms.classes.common;

import java.util.UUID;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 차수가 개설되었다. 과정의 과제, 시험, 설문을 그 차수로 복제하는 모듈(learning, survey)이 받는다.
 *
 * <p>차수를 개설한 요청의 트랜잭션 안에서, 요청한 사용자 그대로 처리된다.
 */
@Getter
@RequiredArgsConstructor
public class ClassCreatedEvent {

    private final UUID classId;

    /** 복제 원본인 과정 */
    private final UUID courseId;
}
