package com.example.lms.security;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** 코드로 정의한 권한이 API 정의서 6.3과 일치하는지 확인한다. 역할에 부여하는 일은 {@code PermissionCatalogTest}가 확인한다. */
class PermissionsTest {

    @Test
    void 권한은_89개이고_중복되지_않는다() {
        //1. 권한의 수와 중복 여부, resource:action 형식인지 확인
        assertThat(Permissions.ALL).hasSize(89).doesNotHaveDuplicates()
                .allMatch(code -> code.matches("[a-z_]+:[a-z_]+"));
    }
}
