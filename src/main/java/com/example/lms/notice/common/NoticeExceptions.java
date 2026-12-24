package com.example.lms.notice.common;

import java.util.UUID;

import com.example.lms.common.error.ApiException;
import com.example.lms.common.error.CommonErrorCode;
import com.example.lms.notice.repository.dto.NoticeEntity;

/**
 * 공지 영역의 Service가 던지는 예외를 생성한다. 한 곳에서만 사용하는 예외도 여기서 생성해, Service는 오류 코드와 추가 정보의 이름을
 * 몰라도 되게 한다. 던지는 일은 Service의 본문이 한다.
 */
public final class NoticeExceptions {

    private NoticeExceptions() {
    }

    /** 공지가 없을 때와 범위 밖일 때 동일하게 사용한다. 응답으로 공지의 존재 여부가 드러나지 않게 한다. */
    public static ApiException notFound(UUID noticeId) {
        return ApiException.notFound("noticeId", noticeId);
    }

    /** 지금의 상태에서는 할 수 없는 변경이다. 보관된 공지를 수정할 때와, 공지를 조회한 뒤 다른 요청이 상태를 변경했거나 공지를 삭제했을 때 사용한다. */
    public static ApiException invalidState(UUID noticeId) {
        return new ApiException(CommonErrorCode.COMMON_INVALID_STATE).detail("noticeId", noticeId);
    }

    /** 작성 중(DRAFT)이 아닌 공지는 게시하거나 삭제할 수 없다. 지금의 상태를 응답에 포함한다. */
    public static ApiException notDraft(NoticeEntity notice) {
        return new ApiException(NoticeErrorCode.NOTICE_NOT_DRAFT)
                .detail("noticeId", notice.getId())
                .detail("status", notice.getStatus());
    }

    /** 이미 보관된 공지는 다시 보관할 수 없다. */
    public static ApiException alreadyArchived(UUID noticeId) {
        return new ApiException(NoticeErrorCode.NOTICE_ALREADY_ARCHIVED).detail("noticeId", noticeId);
    }

    /**
     * 이 대상(전체는 null, 차수는 차수 ID)에는 공지를 작성할 수 없다. 전체 공지인데 전체 범위가 아닐 때와 운영하는 차수가 아닐 때
     * 동일하게 사용한다. 없는 차수도 운영하는 차수가 아니므로 같은 응답이며, 응답으로 차수의 존재 여부가 드러나지 않는다.
     */
    public static ApiException createForbidden(UUID classId) {
        return ApiException.forbidden(NoticeErrorCode.NOTICE_CREATE_FORBIDDEN).detail("classId", classId);
    }

}
