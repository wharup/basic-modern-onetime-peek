package com.example.lms.notice.common;

import com.example.lms.common.error.ErrorCode;

/** 공지 오류 코드. */
public enum NoticeErrorCode implements ErrorCode {

    /** 작성 중(DRAFT)이 아닌 공지를 게시하거나 삭제하려 함. details: noticeId, status */
    NOTICE_NOT_DRAFT,

    /** 이미 보관된 공지를 다시 보관하려 함. details: noticeId */
    NOTICE_ALREADY_ARCHIVED,

    /** 작성할 수 없는 대상에 공지를 작성하려 함(전체 범위가 아닌 사용자의 전체 공지, 운영하지 않는 차수). details: classId(전체 공지면 없음) */
    NOTICE_CREATE_FORBIDDEN
}
