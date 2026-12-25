package com.example.lms.common.util;

import java.util.Locale;

/**
 * LIKE 검색의 패턴을 생성한다. 매퍼 XML의 {@code <bind>}에서 부르고 SQL에는 {@code ESCAPE '\'}를 함께 적는다.
 */
public final class LikeUtil {

    private static final char ESCAPE = '\\';

    private LikeUtil() {
    }

    /**
     * 검색어를 포함하는 값을 찾는 패턴({@code %검색어%})을 반환한다. 앞뒤 공백을 제거하고 소문자로 변환한다. 검색어에 든
     * {@code %}, {@code _}, {@code \}는 임의의 문자가 아니라 그 문자로 찾도록 이스케이프한다.
     */
    public static String contains(String keyword) {
        StringBuilder pattern = new StringBuilder("%");
        for (char c : keyword.trim().toLowerCase(Locale.ROOT).toCharArray()) {
            if (c == '%' || c == '_' || c == ESCAPE) {
                pattern.append(ESCAPE);
            }
            pattern.append(c);
        }
        return pattern.append('%').toString();
    }
}
