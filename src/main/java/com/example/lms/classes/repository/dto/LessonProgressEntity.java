package com.example.lms.classes.repository.dto;

import java.time.Instant;
import java.util.UUID;

import com.example.lms.common.util.UuidV7;

import lombok.Getter;
import lombok.Setter;

/** 차시 진도 (lesson_progress) */
@Getter
@Setter
public class LessonProgressEntity {

    /** 식별자 */
    private UUID id = UuidV7.next();

    /** 수강 등록 */
    private UUID enrollmentId;

    /** 차시 */
    private UUID lessonId;

    /** 마지막 재생 위치(초) */
    private int lastPositionSec;

    /** 실제 시청 시간(초). 시청 맵에 표시된 비트의 수이다 */
    private int watchedSec;

    /** 시청 맵. 1초가 1비트이고 시청한 초를 표시한다 */
    private byte[] watchedMap = new byte[0];

    /** 마지막 진도 저장 수신 시각(서버 시각) */
    private Instant lastHeartbeatAt;

    /** 완료 여부. 한 번 완료되면 되돌리지 않는다 */
    private boolean completed;

    /** 완료 일시 */
    private Instant completedAt;

    /** 생성 일시 */
    private Instant createdAt = Instant.now();

    /** 수정 일시 */
    private Instant updatedAt = Instant.now();
}
