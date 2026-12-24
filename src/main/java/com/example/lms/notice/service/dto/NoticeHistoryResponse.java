package com.example.lms.notice.service.dto;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import com.example.lms.notice.repository.dto.NoticeHistoryAction;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 공지 변경 이력 응답. beforeData는 변경 전 스냅샷이다. */
@Data
@NoArgsConstructor
@Schema(description = "공지 변경 이력")
public class NoticeHistoryResponse {

    @Schema(description = "이력 ID")
    private UUID id;

    @Schema(description = "공지 ID")
    private UUID noticeId;

    @Schema(description = "변경 유형. `UPDATE`(수정), `PUBLISH`(게시), `ARCHIVE`(보관)")
    private NoticeHistoryAction action;

    @Schema(description = "변경한 사용자의 ID")
    private UUID editorId;

    @Schema(description = "변경한 사용자의 이름")
    private String editorName;

    @Schema(description = "변경 전 공지의 내용. 공지의 모든 필드(`id`, `authorId`, `classId`, `title`, `content`, `type`, `pinned`, `popup`, `startAt`, `endAt`, `status`, `createdAt`, `updatedAt`)를 포함하며 일시는 UTC의 ISO 8601 문자열이다")
    private Map<String, Object> beforeData;

    @Schema(description = "해당 변경에서 읽음 기록을 초기화했는지 여부")
    private boolean readReset;

    @Schema(description = "변경 일시")
    private Instant createdAt;
}
