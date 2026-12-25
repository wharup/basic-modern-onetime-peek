package com.example.lms.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;

import com.example.lms.common.error.ApiException;
import com.example.lms.common.error.CommonErrorCode;
import com.example.lms.identity.common.PermissionCatalog;
import com.example.lms.identity.service.UserService;
import com.example.lms.identity.service.dto.UserSearchRequest;
import com.example.lms.notice.repository.NoticeMapper;
import com.example.lms.notice.repository.dto.NoticeType;
import com.example.lms.notice.service.NoticeService;
import com.example.lms.notice.service.dto.NoticeCreateRequest;
import com.example.lms.notice.service.dto.NoticeResponse;
import com.example.lms.security.CurrentUser.RoleInfo;

/**
 * 시스템 계정으로 실행한 Service 호출에 권한 확인, 데이터 접근 판단, 작성자의 기록이 사용자의 요청과 같이 적용되는지 확인한다. 전체
 * 컨텍스트와 H2를 띄우며, 권한이 필요한 기능의 예로 공지 관리와 사용자 관리를 쓴다.
 */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:lms-system-account;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1")
class SystemAccountTest {

    @Autowired
    private SystemRunner systemRunner;

    @Autowired
    private CurrentUserLoader currentUserLoader;

    @Autowired
    private NoticeService noticeService;

    @Autowired
    private NoticeMapper noticeMapper;

    @Autowired
    private UserService userService;

    @Test
    void 서버가_시작하면_시스템_계정은_전체_범위_역할_넷을_가진다() {
        //1. 시스템 계정의 역할과 권한 조회
        CurrentUser systemAccount = currentUserLoader.loadCurrentUser(SystemAccount.ID);

        //2. 전체 범위 역할 넷을 가졌고 사용자와 역할을 관리하는 권한은 없는지 확인
        assertThat(systemAccount.getRoles()).extracting(RoleInfo::getCode)
                .containsExactlyInAnyOrderElementsOf(SystemAccount.ROLES);
        assertThat(systemAccount.permissions()).isNotEmpty()
                .doesNotContainAnyElementsOf(PermissionCatalog.SYSTEM_ADMIN_PERMISSIONS);
    }

    @Test
    void 시스템_계정으로_실행하면_권한이_필요한_기능을_쓸_수_있고_작성자는_시스템_계정이다() {
        //1. 로그인한 사용자 없이 시스템 계정으로 전체 공지 작성
        NoticeResponse created = systemRunner.call(() -> noticeService.create(createRequest()));

        //2. 저장된 공지의 작성자가 시스템 계정인지 확인
        assertThat(noticeMapper.selectById(created.getId()).getAuthorId()).isEqualTo(SystemAccount.ID);

        //3. 작성한 공지를 조회할 수 있는지 확인
        assertThat(systemRunner.call(() -> noticeService.get(created.getId())).getTitle()).isEqualTo("시스템 공지");
    }

    @Test
    void 시스템_계정에_없는_권한이_필요한_기능은_403이다() {
        //1. 시스템 계정으로 사용자 목록을 조회하면 필요한 권한을 담은 403인지 확인
        assertThatThrownBy(() -> systemRunner.run(() -> userService.search(new UserSearchRequest())))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(e.getCode()).isEqualTo(CommonErrorCode.COMMON_FORBIDDEN);
                    assertThat(e.getDetails()).containsEntry("permission", Permissions.USER_READ);
                });
    }

    private static NoticeCreateRequest createRequest() {
        NoticeCreateRequest request = new NoticeCreateRequest();
        request.setTitle("시스템 공지");
        request.setContent("본문");
        request.setType(NoticeType.GENERAL);
        request.setStartAt(Instant.parse("2026-01-01T00:00:00Z"));
        return request;
    }
}
