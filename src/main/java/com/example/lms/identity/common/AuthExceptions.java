package com.example.lms.identity.common;

import com.example.lms.common.error.ApiException;

/** 인증 영역의 Service가 던지는 예외를 생성한다. 던지는 일은 Service의 본문이 한다. */
public final class AuthExceptions {

    private AuthExceptions() {
    }

    /**
     * 로그인할 수 없다. 이메일이 없을 때, 비밀번호가 일치하지 않을 때, 비활성 사용자일 때 동일하게 사용한다. 응답으로 계정의 존재
     * 여부가 드러나지 않게 한다.
     */
    public static ApiException loginFailed() {
        return ApiException.unauthenticated();
    }
}
