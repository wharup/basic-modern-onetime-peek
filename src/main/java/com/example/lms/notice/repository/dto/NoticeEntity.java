package com.example.lms.notice.repository.dto;

import java.time.Instant;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Getter;
import lombok.Setter;

/** 공지 (notice) */
@Getter
@Setter
public class NoticeEntity {

    /** 식별자 */
    private UUID id;

    /** 작성자 */
    private UUID authorId;

    /** 대상 차수. NULL이면 전체 공지 */
    private UUID classId;

    /** 제목 */
    private String title;

    /** 본문 */
    private String content;

    /** GENERAL, URGENT, MAINTENANCE */
    private NoticeType type;

    /** 상단 고정 */
    private boolean pinned;

    /** 로그인 팝업 */
    private boolean popup;

    /** 게시 시작 */
    private Instant startAt;

    /** 게시 종료(NULL이면 무기한) */
    private Instant endAt;

    /** DRAFT, PUBLISHED, ARCHIVED */
    private NoticeStatus status;

    /** 생성 일시 */
    private Instant createdAt;

    /** 수정 일시 */
    private Instant updatedAt;

    // 상태를 묻는 메서드이다. 값이 아니므로 이력의 스냅샷(JSON)에는 넣지 않는다.

    @JsonIgnore
    public boolean isDraft() {
        return getStatus() == NoticeStatus.DRAFT;
    }

    @JsonIgnore
    public boolean isPublished() {
        return getStatus() == NoticeStatus.PUBLISHED;
    }

    @JsonIgnore
    public boolean isArchived() {
        return getStatus() == NoticeStatus.ARCHIVED;
    }
}
