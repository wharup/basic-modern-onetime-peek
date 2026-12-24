package com.example.lms.notice.service.dto;

import java.time.Instant;
import java.util.UUID;

import com.example.lms.notice.repository.dto.NoticeStatus;
import com.example.lms.notice.repository.dto.NoticeType;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 담당, 전체 범위용 공지 응답. 모든 상태의 공지를 다룬다. classId가 null이면 전체 공지이다. */
@Data
@NoArgsConstructor
@Schema(description = "공지(관리용). 모든 상태의 공지를 나타낸다")
public class NoticeResponse {

    @Schema(description = "공지 ID")
    private UUID id;

    @Schema(description = "제목", example = "3월 정기 점검 안내")
    private String title;

    @Schema(description = "본문")
    private String content;

    @Schema(description = "공지 유형. `GENERAL`(일반), `URGENT`(긴급), `MAINTENANCE`(점검)")
    private NoticeType type;

    @Schema(description = "상단 고정 여부")
    private boolean pinned;

    @Schema(description = "로그인 팝업 여부")
    private boolean popup;

    @Schema(description = "대상 차수의 ID. 전체 공지이면 null이다", nullable = true)
    private UUID classId;

    @Schema(description = "공지 상태. `DRAFT`(작성 중), `PUBLISHED`(게시), `ARCHIVED`(보관)")
    private NoticeStatus status;

    @Schema(description = "작성자의 ID")
    private UUID authorId;

    @Schema(description = "게시 시작 일시. 응답의 일시는 모두 UTC(`Z`)이다", example = "2026-03-10T00:00:00Z")
    private Instant startAt;

    @Schema(description = "게시 종료 일시. 종료 없이 게시되는 공지이면 null이다", nullable = true)
    private Instant endAt;

    @Schema(description = "작성 일시")
    private Instant createdAt;

    @Schema(description = "최종 수정 일시. 상태 변경 시에도 갱신된다")
    private Instant updatedAt;
}
