package com.example.lms.identity.common;

import java.util.Locale;

/**
 * 이메일의 표기. 이메일은 대소문자를 구분하지 않으므로 소문자로 저장하고, 찾을 때도 소문자로 변환해 찾는다. 그래서 DB의
 * 유일 제약({@code UNIQUE (EMAIL)})이 대소문자만 다른 이메일도 막는다. 빈이 아니며 static 메서드로 쓴다.
 */
public final class EmailUtil {

    private EmailUtil() {
    }

    /** 저장하고 조회할 때 쓰는 표기(소문자)로 변환한다. */
    public static String normalize(String email) {
        return email.toLowerCase(Locale.ROOT);
    }
}
