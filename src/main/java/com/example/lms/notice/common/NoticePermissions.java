package com.example.lms.notice.common;

/** 공지 영역의 권한 코드. {@code @RequirePermission}에는 문자열 대신 이 상수를 쓴다. */
public final class NoticePermissions {

    public static final String READ = "notice:read";

    public static final String CREATE = "notice:create";

    public static final String UPDATE = "notice:update";

    public static final String DELETE = "notice:delete";

    public static final String PUBLISH = "notice:publish";

    public static final String ARCHIVE = "notice:archive";

    /** 읽음 처리. 리소스가 공지가 아니라 읽음 기록(notice_read)이다. */
    public static final String MARK_READ = "notice_read:create";

    private NoticePermissions() {
    }
}
