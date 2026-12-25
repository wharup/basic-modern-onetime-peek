package com.example.lms.classes.common;

import java.util.UUID;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 수료 조건에 영향을 주는 학습 활동이 저장되었다. 진도 저장, 과제 제출과 채점과 반려, 시험 응시 확정, 서술형 채점, 필수 설문 응답이 해당한다.
 *
 * <p>completion 모듈이 받아 그 수강 건의 수료를 판정한다. 활동을 저장한 트랜잭션 안에서 SYSTEM 주체로 처리된다.
 */
@Getter
@RequiredArgsConstructor
public class LearningActivityEvent {

    private final UUID enrollmentId;
}
