package com.example.lms.notice.service.dto;

import java.time.Instant;
import java.util.UUID;

import com.example.lms.notice.repository.dto.NoticeType;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 게시된 공지 응답. 현재 게시 중인 공지만 다룬다. classId와 classTitle이 null이면 전체 공지이다. */
@Data
@NoArgsConstructor
@Schema(description = "게시된 공지. 현재 게시 중인 공지를 나타낸다")
public class PublishedNoticeResponse {

    @Schema(description = "공지 ID")
    private UUID id;

    @Schema(description = "제목", example = "3월 정기 점검 안내")
    private String title;

    @Schema(description = "본문")
    private String content;

    @Schema(description = "공지 유형. `GENERAL`(일반), `URGENT`(긴급), `MAINTENANCE`(점검)")
    private NoticeType type;

    @Schema(description = "상단 고정 여부. true인 공지는 기본 정렬에서 목록의 앞에 위치한다")
    private boolean pinned;

    @Schema(description = "로그인 팝업 여부. true이고 `read`가 false인 공지는 로그인 시 팝업으로 표시한다")
    private boolean popup;

    @Schema(description = "대상 차수의 ID. 전체 공지이면 null이다", nullable = true)
    private UUID classId;

    @Schema(description = "대상 차수의 이름. 전체 공지이면 null이다", nullable = true, example = "자바 프로그래밍 기초 1차")
    private String classTitle;

    @Schema(description = "게시 시작 일시. 응답의 일시는 모두 UTC(`Z`)이다", example = "2026-03-10T00:00:00Z")
    private Instant startAt;

    @Schema(description = "게시 종료 일시. 종료 없이 게시되는 공지이면 null이다", nullable = true)
    private Instant endAt;

    @Schema(description = "호출자의 읽음 여부")
    private boolean read;
}
