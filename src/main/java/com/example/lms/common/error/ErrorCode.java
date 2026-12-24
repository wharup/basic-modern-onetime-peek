package com.example.lms.common.error;

/**
 * 오류 코드. 업무 영역마다 enum으로 구현한다. 시스템과 업무 공통 코드는 {@link CommonErrorCode}에,
 * 업무 영역의 코드는 그 영역의 common 패키지에 둔다(예: notice.common.NoticeErrorCode).
 *
 * <p>enum 상수의 이름이 곧 응답의 code이다. 영역끼리 겹치지 않도록 이름은 영역 접두어로 시작한다.
 * 접두어는 enum 이름에서 ErrorCode를 뗀 것이다(CommonErrorCode는 COMMON_, NoticeErrorCode는 NOTICE_).
 *
 * <p>HTTP 상태는 오류 코드가 아니라 {@link ApiException}이 갖는다(기본 400).
 * 메시지는 코드에 두지 않고 messages 아래의 다국어 파일에 error.{이름}으로 둔다.
 */
public interface ErrorCode {

    /** enum 상수의 이름. 응답의 code로 사용한다. 예: NOTICE_NOT_DRAFT */
    String name();

    /** 다국어 메시지 키. 예: error.NOTICE_NOT_DRAFT */
    default String getMessageKey() {
        return "error." + name();
    }
}
