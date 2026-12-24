package com.example.lms.notice.repository.dto;

import java.time.Instant;
import java.util.UUID;

import lombok.Getter;
import lombok.Setter;

/**
 * 사용자가 조회할 수 있는 현재 게시 중인 공지의 조회 결과. 공지에 대상 차수의 이름과 호출자의 읽음 여부를 더한 읽기 전용 객체이며
 * 엔티티가 아니다.
 */
@Getter
@Setter
public class PublishedNoticeEntity {

    private UUID id;

    private String title;

    private String content;

    private NoticeType type;

    private boolean pinned;

    private boolean popup;

    /** 대상 차수. 전체 공지면 null */
    private UUID classId;

    /** 대상 차수의 이름. 전체 공지면 null */
    private String classTitle;

    private Instant startAt;

    private Instant endAt;

    /** 호출자가 읽었는지 여부 */
    private boolean read;
}
