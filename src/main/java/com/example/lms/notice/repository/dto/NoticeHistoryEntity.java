package com.example.lms.notice.repository.dto;

import java.time.Instant;
import java.util.UUID;

import com.example.lms.common.util.UuidV7;
import lombok.Getter;
import lombok.Setter;

/** 공지 이력 (notice_history) */
@Getter
@Setter
public class NoticeHistoryEntity {

    /** 식별자 */
    private UUID id = UuidV7.next();

    /** 공지 */
    private UUID noticeId;

    /** 변경자 */
    private UUID editorId;

    /** UPDATE, PUBLISH, ARCHIVE */
    private NoticeHistoryAction action;

    /** 변경 전 스냅샷 */
    private String beforeData;

    /** 수정 시 읽음 기록을 삭제했는지 여부 */
    private boolean readReset = false;

    /** 기록 일시 */
    private Instant createdAt = Instant.now();

    /** 변경자의 이름. 테이블의 컬럼이 아니며 조회할 때 사용자(users)를 조인해 채운다. 저장에는 쓰지 않는다 */
    private String editorName;
}
