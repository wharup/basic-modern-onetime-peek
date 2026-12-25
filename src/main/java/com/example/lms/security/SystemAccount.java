package com.example.lms.security;

import java.util.List;
import java.util.UUID;

/**
 * 시스템 계정. 사용자의 요청이 아니라 시스템이 수행하는 처리(배치, 이벤트 처리)는 이 계정으로 실행한다({@link SystemRunner}).
 *
 * <p>{@code USERS}에 있는 계정이며 ID는 고정값이다. 서버가 시작할 때 없으면 저장한다. 전체 범위 역할({@code MANAGER}로 끝나는 역할)
 * 넷을 가진다. 그래서 시스템이 Service를 부르면 사용자의 요청과 같은 방식으로 권한을 확인하고, 모든 대상이 범위 안이며, 작성자와
 * 수정자로는 이 계정이 남는다. 사용자와 역할을 관리하는 권한은 없다. 이 계정으로는 로그인할 수 없고 계정 관리 기능으로 수정할 수 없다.
 */
public final class SystemAccount {

    public static final UUID ID = UUID.fromString("00000000-0000-7000-8000-000000000001");

    public static final String EMAIL = "system@example.com";

    public static final String NAME = "시스템";

    /** 시스템 계정이 가진 역할. 전체 범위 역할이다. */
    public static final List<String> ROLES = List.of(Roles.COURSE_DEV_MANAGER, Roles.COURSE_MANAGER,
            Roles.NOTICE_MANAGER, Roles.SURVEY_MANAGER);

    /**
     * 시스템 계정으로 실행하는 동안에만 더해지는 권한. {@link RequireSystem}이 확인한다. 권한 코드(resource:action)와 겹치지 않고
     * 역할로 부여할 수 없다.
     */
    public static final String AUTHORITY = "SYSTEM";

    private SystemAccount() {
    }

    public static boolean isSystemAccount(UUID userId) {
        return ID.equals(userId);
    }
}
