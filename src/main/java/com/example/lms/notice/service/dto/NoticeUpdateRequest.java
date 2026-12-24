package com.example.lms.notice.service.dto;

import java.time.Instant;

import com.example.lms.common.validation.Ordered;
import com.example.lms.notice.repository.dto.NoticeType;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 공지 수정 요청. 공지 작성 요청에서 대상 차수를 뺀 필드로 전체를 교체한다. 공지의 대상은 작성한 뒤 변경할 수 없다.
 *
 * @param resetReadStatus 엔티티 필드가 아닌 동작 옵션. true이면 게시된 공지의 읽음 기록을 모두 삭제한다. 생략하면 false
 */
@Data
@NoArgsConstructor
@Ordered(first = "startAt", second = "endAt", strict = true)
@Schema(description = "공지 수정 요청. 공지 작성 요청에서 대상 차수(`classId`)를 뺀 필드로 전체를 교체한다. 공지의 대상은 작성한 뒤 변경할 수 없다")
public class NoticeUpdateRequest {

    @NotBlank
    @Size(max = 200)
    @Schema(description = "제목(1~200자). 공백만으로 이루어질 수 없으며 앞뒤 공백은 제거하고 저장한다", example = "3월 정기 점검 안내")
    private String title;

    @NotBlank
    @Size(max = 10000)
    @Schema(description = "본문(1~10,000자)", example = "3월 15일 02시부터 04시까지 서비스를 점검한다.")
    private String content;

    @NotNull
    @Schema(description = "공지 유형. `GENERAL`(일반), `URGENT`(긴급), `MAINTENANCE`(점검)", example = "MAINTENANCE")
    private NoticeType type;

    @Schema(description = "상단 고정 여부. 기본값은 false이다", defaultValue = "false")
    private boolean pinned;

    @Schema(description = "로그인 팝업 여부. true이면 공지를 읽지 않은 사용자에게 로그인 시 팝업으로 표시한다. 기본값은 false이다", defaultValue = "false")
    private boolean popup;

    @NotNull
    @Schema(description = "게시 시작 일시. 게시된 공지는 이 일시부터 사용자에게 보인다. UTC와의 차이(오프셋)를 포함한 ISO 8601 형식이어야 하며 `+09:00`, `Z` 등 어떤 오프셋이든 같은 시점으로 저장한다", example = "2026-03-10T09:00:00+09:00")
    private Instant startAt;

    @Schema(description = "게시 종료 일시. `startAt` 이후여야 한다. null이면 종료 없이 게시된다. 형식은 `startAt`과 같다", nullable = true, example = "2026-03-16T00:00:00+09:00")
    private Instant endAt;

    @Schema(description = "읽음 기록 초기화 여부. 공지의 속성이 아니라 이 요청에만 적용되는 옵션이다. true이면 게시된 공지의 읽음 기록을 모두 삭제하여 사용자에게 읽지 않은 공지로 표시한다. 작성 중인 공지에는 적용되지 않는다. 기본값은 false이다", defaultValue = "false")
    private boolean resetReadStatus;
}
