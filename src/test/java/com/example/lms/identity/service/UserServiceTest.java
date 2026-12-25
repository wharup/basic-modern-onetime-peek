package com.example.lms.identity.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.assertj.core.groups.Tuple;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import com.example.lms.ServiceTestConfig;
import com.example.lms.common.error.ApiException;
import com.example.lms.common.error.ApiException.FieldViolation;
import com.example.lms.common.error.CommonErrorCode;
import com.example.lms.common.error.ErrorMessages;
import com.example.lms.common.file.CsvUtil;
import com.example.lms.common.file.ExportFile;
import com.example.lms.common.file.ImportMode;
import com.example.lms.common.file.ImportResult;
import com.example.lms.common.file.ImportResult.RowError;
import com.example.lms.common.paging.PageQuery;
import com.example.lms.common.paging.PageResponse;
import com.example.lms.common.util.UuidV7;
import com.example.lms.identity.repository.RoleMapper;
import com.example.lms.identity.repository.UserMapper;
import com.example.lms.identity.repository.dto.RoleEntity;
import com.example.lms.identity.repository.dto.UserEntity;
import com.example.lms.identity.repository.dto.UserExportEntity;
import com.example.lms.identity.repository.dto.UserQueryCriteria;
import com.example.lms.identity.repository.dto.UserRoleEntity;
import com.example.lms.identity.repository.dto.UserRoleExportEntity;
import com.example.lms.identity.repository.dto.UserStatus;
import com.example.lms.identity.service.dto.UserCreateRequest;
import com.example.lms.identity.service.dto.UserExportRequest;
import com.example.lms.identity.service.dto.UserImportRequest;
import com.example.lms.identity.service.dto.UserResponse;
import com.example.lms.identity.service.dto.UserResponse.GrantedRole;
import com.example.lms.identity.service.dto.UserRoleExportRequest;
import com.example.lms.identity.service.dto.UserRoleReplaceRequest;
import com.example.lms.identity.service.dto.UserRoleResponse;
import com.example.lms.identity.service.dto.UserSearchRequest;
import com.example.lms.identity.service.dto.UserSort;
import com.example.lms.identity.service.dto.UserUpdateRequest;
import com.example.lms.security.AuthContextLoader;
import com.example.lms.security.CurrentUser;
import com.example.lms.security.Permissions;
import com.example.lms.security.Roles;
import com.example.lms.security.SystemAccount;

import jakarta.validation.ConstraintViolationException;

/**
 * 사용자 관리의 기능을 유스케이스별로 묶어 확인한다. 매퍼는 목으로 대체하고, Service가 매퍼에 무엇을 넘기고 응답에 무엇을 담는지를
 * 확인한다. 넘긴 조건대로 SQL이 거르고 정렬하는지는 {@code UserMapperTest}가 확인한다. 권한 확인과 검증도 실제로
 * 동작한다({@link ServiceTestConfig}).
 */
@SpringJUnitConfig({ServiceTestConfig.class, UserService.class, UserImportValidator.class, PermissionManagerChecker.class,
        ErrorMessages.class, UserServiceTest.Config.class})
class UserServiceTest {

    /** 비밀번호 해시는 실제 구현을 사용하고 빠르게 계산하도록 강도만 낮춘다. 행별 오류의 문장은 실제 메시지 파일에서 읽는다. */
    @TestConfiguration
    static class Config {

        @Bean
        PasswordEncoder passwordEncoder() {
            return new BCryptPasswordEncoder(4);
        }

        @Bean
        MessageSource messageSource() {
            ResourceBundleMessageSource messageSource = new ResourceBundleMessageSource();
            messageSource.setBasename("messages/common");
            messageSource.setDefaultEncoding(StandardCharsets.UTF_8.name());
            messageSource.setFallbackToSystemLocale(false);
            return messageSource;
        }
    }

    private static final UUID CURRENT_USER_ID = UUID.fromString("019b0000-0000-7000-8000-000000000001");
    private static final Instant CREATED_AT = Instant.parse("2026-03-01T00:00:00Z");
    private static final String PASSWORD = "initial-pw-1";

    private static final Set<String> PERMISSIONS = Set.of(Permissions.USER_READ, Permissions.USER_CREATE,
            Permissions.USER_UPDATE, Permissions.USER_EXPORT, Permissions.USER_IMPORT, Permissions.USER_ROLE_READ,
            Permissions.USER_ROLE_UPDATE, Permissions.USER_ROLE_DELETE, Permissions.USER_ROLE_EXPORT);

    @Autowired
    private UserService userService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @MockitoBean
    private UserMapper userMapper;

    @MockitoBean
    private RoleMapper roleMapper;

    private final RoleEntity learnerRole = role(Roles.LEARNER);

    @BeforeEach
    void 시스템_관리자이고_권한_관리자가_남아_있다() {
        login(PERMISSIONS);
        when(roleMapper.selectByCode(Roles.LEARNER)).thenReturn(learnerRole);
        when(userMapper.existsActiveByPermission(any())).thenReturn(true);
        when(userMapper.deleteRole(any(), any())).thenReturn(1);
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void 사용자나_역할의_ID가_null이면_입력_오류를_반환한다() {
        //1. ID를 받는 기능에 null을 넘기면 입력 오류를 반환하는지 확인
        assertInvalid(() -> userService.update(null, updateRequest(UserStatus.ACTIVE)), "update.userId");
        assertInvalid(() -> userService.searchRoles(null), "searchRoles.userId");
        assertInvalid(() -> userService.replaceRoles(null, replaceRequest(List.of())), "replaceRoles.userId");
        assertInvalid(() -> userService.revokeRole(null, UUID.randomUUID()), "revokeRole.userId");
        assertInvalid(() -> userService.revokeRole(UUID.randomUUID(), null), "revokeRole.roleId");
    }

    @Nested
    @DisplayName("사용자 검색")
    class Search {

        @Test
        void 사용자가_가진_역할과_함께_조회된다() {
            //1. 매퍼가 반환할 역할이 둘인 사용자, 역할이 없는 비활성 사용자, 전체 건수 준비
            UserEntity hong = user(UserStatus.ACTIVE);
            UserEntity kim = user(UserStatus.INACTIVE);
            UserRoleEntity learner = userRole(hong.getId(), learnerRole, null);
            UserRoleEntity operator = userRole(hong.getId(), role(Roles.COURSE_OPERATOR), CURRENT_USER_ID);
            when(userMapper.selectList(any())).thenReturn(List.of(kim, hong));
            when(userMapper.selectCount(any())).thenReturn(21L);
            when(userMapper.selectRolesByUserIds(List.of(kim.getId(), hong.getId())))
                    .thenReturn(List.of(operator, learner));

            //2. 목록 조회
            PageResponse<UserResponse> response = userService.search(new UserSearchRequest());

            //3. 사용자가 매퍼가 준 순서대로 담겼는지 확인
            assertThat(response.getItems())
                    .extracting(UserResponse::getUserId, UserResponse::getName, UserResponse::getEmail,
                            UserResponse::getStatus, UserResponse::getCreatedAt)
                    .containsExactly(tuple(kim.getId(), kim.getName(), kim.getEmail(), UserStatus.INACTIVE, CREATED_AT),
                            tuple(hong.getId(), hong.getName(), hong.getEmail(), UserStatus.ACTIVE, CREATED_AT));

            //4. 사용자마다 자기 역할만 담겼는지 확인
            assertThat(response.getItems().get(0).getRoles()).isEmpty();
            assertThat(response.getItems().get(1).getRoles())
                    .extracting(GrantedRole::getId, GrantedRole::getCode)
                    .containsExactly(tuple(operator.getRoleId(), Roles.COURSE_OPERATOR),
                            tuple(learner.getRoleId(), Roles.LEARNER));

            //5. 전체 건수와 페이지 수가 담겼는지 확인
            assertThat(response.getTotalElements()).isEqualTo(21);
            assertThat(response.getTotalPages()).isEqualTo(2);
        }

        @Test
        void 일치하는_사용자가_없으면_빈_목록이다() {
            //1. 일치하는 사용자가 없는 상태에서 조회
            PageResponse<UserResponse> response = userService.search(new UserSearchRequest());

            //2. 오류 없이 빈 목록과 0건인지 확인
            assertThat(response.getItems()).isEmpty();
            assertThat(response.getTotalElements()).isZero();

            //3. 역할은 조회하지 않는지 확인. 빈 목록으로 조회하면 SQL 오류이다
            verify(userMapper, never()).selectRolesByUserIds(any());
        }

        @Test
        void 조건을_선택하지_않으면_최근_생성순의_첫_페이지에_20건이_조회된다() {
            //1. 조건 없이 조회
            UserQueryCriteria criteria = search(new UserSearchRequest());

            //2. 거르는 조건이 없고 기본 페이지와 기본 정렬인지 확인
            assertThat(criteria.getRoleId()).isNull();
            assertThat(criteria.getStatus()).isNull();
            assertThat(criteria.getKeyword()).isNull();
            assertThat(criteria.getPage()).isEqualTo(new PageQuery<>(0, 20, UserSort.CREATED_AT_DESC));
        }

        @Test
        void 역할과_상태와_검색어로_조회한다() {
            //1. 역할, 상태, 검색어를 선택한 요청 준비
            UserSearchRequest request = new UserSearchRequest();
            request.setRoleId(UUID.randomUUID());
            request.setStatus(UserStatus.INACTIVE);
            request.setKeyword("홍길동");

            //2. 조회
            UserQueryCriteria criteria = search(request);

            //3. 선택한 값을 모두 조건으로 넘겼는지 확인
            assertThat(criteria.getRoleId()).isEqualTo(request.getRoleId());
            assertThat(criteria.getStatus()).isEqualTo(UserStatus.INACTIVE);
            assertThat(criteria.getKeyword()).isEqualTo("홍길동");
        }

        @Test
        void 선택한_정렬로_페이지_단위로_조회한다() {
            //1. 이름순으로 10건씩 나눈 두 번째 페이지 요청 준비
            UserSearchRequest request = new UserSearchRequest();
            request.setPage(1);
            request.setSize(10);
            request.setSort(List.of("name,asc"));

            //2. 페이지와 정렬을 조건으로 넘겼는지 확인
            assertThat(search(request).getPage()).isEqualTo(new PageQuery<>(1, 10, UserSort.NAME_ASC));
        }

        @Test
        void 검색어가_50자를_초과하면_오류를_반환한다() {
            //1. 51자이면 입력 오류를 반환하는지 확인
            UserSearchRequest tooLong = new UserSearchRequest();
            tooLong.setKeyword("가".repeat(51));
            assertInvalid(() -> userService.search(tooLong), "search.request.keyword");

            //2. 50자는 조회되는지 확인
            UserSearchRequest max = new UserSearchRequest();
            max.setKeyword("가".repeat(50));
            assertThat(search(max).getKeyword()).hasSize(50);
        }

        @Test
        void 페이지가_허용_범위_밖이면_오류를_반환한다() {
            //1. 페이지 번호가 음수이거나 건수가 1~100을 벗어나면 입력 오류를 반환하는지 확인
            UserSearchRequest negativePage = new UserSearchRequest();
            negativePage.setPage(-1);
            assertInvalid(() -> userService.search(negativePage), "search.request.page");
            for (int size : new int[] { 0, 101 }) {
                UserSearchRequest request = new UserSearchRequest();
                request.setSize(size);
                assertInvalid(() -> userService.search(request), "search.request.size");
            }

            //2. 100건은 조회되는지 확인
            UserSearchRequest max = new UserSearchRequest();
            max.setSize(100);
            assertThat(search(max).getPage().getSize()).isEqualTo(100);
        }

        @Test
        void 허용하지_않는_정렬이면_오류를_반환한다() {
            //1. 이메일순을 선택하면 입력 오류를 반환하는지 확인
            UserSearchRequest request = new UserSearchRequest();
            request.setSort(List.of("email,asc"));
            assertInvalid(() -> userService.search(request), "search.request.sort");
        }

        @Test
        void 조회_권한이_없으면_403이다() {
            //1. 조회 권한이 없는 사용자로 로그인
            loginWithout(Permissions.USER_READ);

            //2. 목록을 조회하면 403인지 확인
            assertForbidden(() -> userService.search(new UserSearchRequest()), Permissions.USER_READ);
        }

        /** 목록을 조회하고 매퍼에 넘어간 조회 조건을 반환한다. 건수도 같은 조건으로 세는지 함께 확인한다. */
        private UserQueryCriteria search(UserSearchRequest request) {
            userService.search(request);

            ArgumentCaptor<UserQueryCriteria> captor = ArgumentCaptor.forClass(UserQueryCriteria.class);
            verify(userMapper).selectList(captor.capture());
            verify(userMapper).selectCount(captor.getValue());
            return captor.getValue();
        }
    }

    @Nested
    @DisplayName("사용자 계정 생성")
    class Create {

        @Test
        void 계정을_활성_상태로_생성하고_학습자_역할을_부여한다() {
            //1. 저장한 뒤 매퍼가 반환할 역할 준비
            when(userMapper.selectRolesByUserId(any())).thenReturn(List.of(userRole(null, learnerRole, null)));

            //2. 앞뒤에 공백이 있는 이름으로 생성
            UserCreateRequest request = createRequest();
            request.setName("  홍길동 ");
            UserResponse response = userService.create(request);

            //3. ID, 활성 상태, 같은 등록 일시와 수정 일시로 저장했고 이름의 앞뒤 공백은 제거했는지 확인
            UserEntity saved = savedUsers(1).get(0);
            assertThat(saved.getId()).isNotNull();
            assertThat(saved.getEmail()).isEqualTo("hong@example.com");
            assertThat(saved.getName()).isEqualTo("홍길동");
            assertThat(saved.getStatus()).isEqualTo(UserStatus.ACTIVE);
            assertThat(saved.getCreatedAt()).isNotNull().isEqualTo(saved.getUpdatedAt());

            //4. 학습자 역할만 부여했고 자동으로 부여했으므로 부여자는 없는지 확인
            List<UserRoleEntity> savedRoles = savedRoles(1);
            assertThat(savedRoles)
                    .extracting(UserRoleEntity::getUserId, UserRoleEntity::getRoleId, UserRoleEntity::getGrantedBy)
                    .containsExactly(tuple(saved.getId(), learnerRole.getId(), null));
            assertThat(savedRoles).extracting(UserRoleEntity::getGrantedAt).doesNotContainNull();

            //5. 저장한 값과 역할이 응답에 담겼는지 확인
            assertThat(response.getUserId()).isEqualTo(saved.getId());
            assertThat(response.getName()).isEqualTo("홍길동");
            assertThat(response.getEmail()).isEqualTo("hong@example.com");
            assertThat(response.getStatus()).isEqualTo(UserStatus.ACTIVE);
            assertThat(response.getCreatedAt()).isEqualTo(saved.getCreatedAt());
            assertThat(response.getRoles()).extracting(GrantedRole::getCode).containsExactly(Roles.LEARNER);
        }

        @Test
        void 비밀번호는_해시로_저장한다() {
            //1. 생성
            userService.create(createRequest());

            //2. 원문이 아니라 원문과 일치하는 해시를 저장했는지 확인
            String passwordHash = savedUsers(1).get(0).getPasswordHash();
            assertThat(passwordHash).isNotEqualTo(PASSWORD);
            assertThat(passwordEncoder.matches(PASSWORD, passwordHash)).isTrue();
        }

        @Test
        void 이메일은_소문자로_저장한다() {
            //1. 대문자가 섞인 이메일로 생성
            UserCreateRequest request = createRequest();
            request.setEmail("Hong@Example.COM");
            UserResponse response = userService.create(request);

            //2. 소문자로 저장했고 응답의 이메일도 소문자인지 확인
            assertThat(savedUsers(1).get(0).getEmail()).isEqualTo("hong@example.com");
            assertThat(response.getEmail()).isEqualTo("hong@example.com");
        }

        @Test
        void 대소문자만_다른_이메일도_이미_사용_중인_이메일이다() {
            //1. 소문자로 저장된 같은 이메일의 사용자가 있는 상태 준비
            when(userMapper.selectByEmail("hong@example.com")).thenReturn(user(UserStatus.ACTIVE));

            //2. 대문자로 적은 이메일로 생성하면 이메일의 중복 오류를 반환하는지 확인
            UserCreateRequest request = createRequest();
            request.setEmail("HONG@Example.com");
            assertViolations(() -> userService.create(request), tuple("email", CommonErrorCode.COMMON_DUPLICATE_VALUE));

            //3. 저장하지 않았는지 확인
            verify(userMapper, never()).insert(any());
        }

        @Test
        void 이미_사용_중인_이메일이면_생성할_수_없다() {
            //1. 같은 이메일의 사용자가 있는 상태 준비
            when(userMapper.selectByEmail("hong@example.com")).thenReturn(user(UserStatus.ACTIVE));

            //2. 생성하면 이메일의 중복 오류를 반환하는지 확인
            assertViolations(() -> userService.create(createRequest()),
                    tuple("email", CommonErrorCode.COMMON_DUPLICATE_VALUE));

            //3. 저장하지 않았는지 확인
            verify(userMapper, never()).insert(any());
        }

        @Test
        void 필수_항목이_누락된_경우_생성할_수_없다() {
            //1. 모든 항목이 누락된 경우 필수 항목마다 입력 오류를 반환하는지 확인
            assertInvalid(() -> userService.create(new UserCreateRequest()), "create.request.email",
                    "create.request.name", "create.request.initialPassword");

            //2. 이름이 공백뿐이면 입력 오류를 반환하는지 확인
            UserCreateRequest blankName = createRequest();
            blankName.setName("   ");
            assertInvalid(() -> userService.create(blankName), "create.request.name");

            //3. 저장하지 않았는지 확인
            verify(userMapper, never()).insert(any());
        }

        @Test
        void 이메일의_형식이나_길이가_올바르지_않으면_생성할_수_없다() {
            //1. 이메일 형식이 아니면 입력 오류를 반환하는지 확인
            UserCreateRequest notEmail = createRequest();
            notEmail.setEmail("hong.example.com");
            assertInvalid(() -> userService.create(notEmail), "create.request.email");

            //2. 256자이면 입력 오류를 반환하고 255자는 생성되는지 확인
            // 형식은 올바르고 길이만 다른 이메일이다
            String domain = ("a".repeat(62) + ".").repeat(4);
            UserCreateRequest tooLong = createRequest();
            tooLong.setEmail("a@" + domain + "aa");
            assertThat(tooLong.getEmail()).hasSize(256);
            assertInvalid(() -> userService.create(tooLong), "create.request.email");

            UserCreateRequest max = createRequest();
            max.setEmail("a@" + domain + "a");
            userService.create(max);
            assertThat(savedUsers(1).get(0).getEmail()).hasSize(255);
        }

        @Test
        void 이름이_50자를_초과하면_생성할_수_없다() {
            //1. 51자이면 입력 오류를 반환하는지 확인
            UserCreateRequest tooLong = createRequest();
            tooLong.setName("가".repeat(51));
            assertInvalid(() -> userService.create(tooLong), "create.request.name");

            //2. 50자는 생성되는지 확인
            UserCreateRequest max = createRequest();
            max.setName("가".repeat(50));
            userService.create(max);
            assertThat(savedUsers(1).get(0).getName()).hasSize(50);
        }

        @Test
        void 초기_비밀번호가_정책에_맞지_않으면_생성할_수_없다() {
            //1. 7자, 73자, 한글이 있는 비밀번호이면 입력 오류를 반환하는지 확인
            for (String password : List.of("a".repeat(7), "a".repeat(73), "비밀번호-12345")) {
                UserCreateRequest request = createRequest();
                request.setInitialPassword(password);
                assertInvalid(() -> userService.create(request), "create.request.initialPassword");
            }

            //2. 8자와 72자는 생성되는지 확인
            for (String password : List.of("a".repeat(8), "a".repeat(72))) {
                UserCreateRequest request = createRequest();
                request.setInitialPassword(password);
                userService.create(request);
            }
            assertThat(savedUsers(2)).hasSize(2);
        }

        @Test
        void 생성_권한이_없으면_입력_오류가_있어도_403이다() {
            //1. 생성 권한이 없는 사용자로 로그인
            loginWithout(Permissions.USER_CREATE);

            //2. 빈 요청으로 생성해도 입력 오류가 아니라 403인지 확인
            assertForbidden(() -> userService.create(new UserCreateRequest()), Permissions.USER_CREATE);
        }
    }

    @Nested
    @DisplayName("사용자 정보, 상태 수정")
    class Update {

        @Test
        void 이름과_상태를_수정한다() {
            //1. 활성 사용자와 가진 역할 준비
            UserEntity user = existingUser(UserStatus.ACTIVE);
            when(userMapper.selectRolesByUserId(user.getId()))
                    .thenReturn(List.of(userRole(user.getId(), learnerRole, null)));
            String email = user.getEmail();
            String passwordHash = user.getPasswordHash();

            //2. 앞뒤에 공백이 있는 이름과 비활성 상태로 수정
            UserUpdateRequest request = updateRequest(UserStatus.INACTIVE);
            request.setName(" 김철수  ");
            UserResponse response = userService.update(user.getId(), request);

            //3. 이름, 상태, 수정 일시를 변경해 저장했는지 확인
            verify(userMapper).update(user);
            assertThat(user.getName()).isEqualTo("김철수");
            assertThat(user.getStatus()).isEqualTo(UserStatus.INACTIVE);
            assertThat(user.getUpdatedAt()).isAfter(CREATED_AT);

            //4. 이메일, 비밀번호, 역할은 변경하지 않았는지 확인
            assertThat(user.getEmail()).isEqualTo(email);
            assertThat(user.getPasswordHash()).isEqualTo(passwordHash);
            verify(userMapper, never()).insertRole(any());
            verify(userMapper, never()).deleteRole(any(), any());

            //5. 수정한 값과 역할이 응답에 담겼는지 확인
            assertThat(response.getName()).isEqualTo("김철수");
            assertThat(response.getStatus()).isEqualTo(UserStatus.INACTIVE);
            assertThat(response.getRoles()).extracting(GrantedRole::getCode).containsExactly(Roles.LEARNER);
        }

        @Test
        void 비활성_사용자를_다시_활성으로_변경한다() {
            //1. 비활성 사용자 준비
            UserEntity user = existingUser(UserStatus.INACTIVE);

            //2. 활성으로 수정하고 저장했는지 확인
            userService.update(user.getId(), updateRequest(UserStatus.ACTIVE));
            assertThat(user.getStatus()).isEqualTo(UserStatus.ACTIVE);
            verify(userMapper).update(user);
        }

        @Test
        void 비활성으로_변경하면_권한_관리자가_남지_않는_사용자는_비활성으로_변경할_수_없다() {
            //1. 역할을 수정하는 권한과 사용자의 역할을 수정하는 권한 가운데 하나라도 가진 활성 사용자가 없으면 오류를 반환하는지 확인
            for (String permission : List.of(Permissions.ROLE_UPDATE, Permissions.USER_ROLE_UPDATE)) {
                UserEntity user = existingUser(UserStatus.ACTIVE);
                noActiveUserHas(permission);

                assertRejected(() -> userService.update(user.getId(), updateRequest(UserStatus.INACTIVE)),
                        CommonErrorCode.COMMON_LAST_ADMIN_REQUIRED);

                //2. 수정한 결과로 판단하도록 저장한 뒤에 확인했는지 확인
                InOrder order = inOrder(userMapper);
                order.verify(userMapper).update(user);
                order.verify(userMapper).existsActiveByPermission(permission);
            }
        }

        @Test
        void 없는_사용자는_404이다() {
            //1. 없는 사용자를 수정하면 404인지 확인
            UUID userId = UUID.randomUUID();
            assertNotFound(() -> userService.update(userId, updateRequest(UserStatus.ACTIVE)), "userId", userId);
        }

        @Test
        void 필수_항목이_누락되었거나_이름이_50자를_초과하면_수정할_수_없다() {
            //1. 이름과 상태가 누락된 경우 입력 오류를 반환하는지 확인
            UserEntity user = existingUser(UserStatus.ACTIVE);
            assertInvalid(() -> userService.update(user.getId(), new UserUpdateRequest()), "update.request.name",
                    "update.request.status");

            //2. 이름이 공백뿐이거나 51자이면 입력 오류를 반환하는지 확인
            for (String name : List.of("  ", "가".repeat(51))) {
                UserUpdateRequest request = updateRequest(UserStatus.ACTIVE);
                request.setName(name);
                assertInvalid(() -> userService.update(user.getId(), request), "update.request.name");
            }

            //3. 저장하지 않았는지 확인
            verify(userMapper, never()).update(any());
        }

        @Test
        void 시스템_계정은_수정할_수_없다() {
            //1. 시스템 계정을 수정하면 오류를 반환하는지 확인
            UserEntity systemAccount = existingSystemAccount();
            assertRejected(() -> userService.update(systemAccount.getId(), updateRequest(UserStatus.INACTIVE)),
                    CommonErrorCode.COMMON_SYSTEM_ACCOUNT_PROTECTED);

            //2. 저장하지 않았는지 확인
            verify(userMapper, never()).update(any());
        }

        @Test
        void 수정_권한이_없으면_403이다() {
            //1. 수정 권한이 없는 사용자로 로그인
            UserEntity user = existingUser(UserStatus.ACTIVE);
            loginWithout(Permissions.USER_UPDATE);

            //2. 수정하면 403인지 확인
            assertForbidden(() -> userService.update(user.getId(), updateRequest(UserStatus.ACTIVE)),
                    Permissions.USER_UPDATE);
        }
    }

    @Nested
    @DisplayName("사용자 목록 추출")
    class Export {

        @Test
        void 사용자를_역할과_함께_csv_파일로_추출한다() {
            //1. 매퍼가 반환할 역할이 둘인 사용자와 역할이 없는 사용자 준비
            UserExportEntity hong = exportUser("hong@example.com", "홍길동", "COURSE_OPERATOR;LEARNER");
            UserExportEntity kim = exportUser("kim@example.com", "김철수", null);
            when(userMapper.selectExportList(any())).thenReturn(List.of(hong, kim));

            //2. 형식을 선택하지 않고 추출
            ExportFile file = userService.export(new UserExportRequest());

            //3. 열 이름과 사용자마다 한 줄이 있는 csv인지 확인. 비밀번호 해시의 열은 없다
            assertThat(file.getFileName()).isEqualTo("users.csv");
            assertThat(lines(file)).containsExactly("userId,email,name,status,roles,createdAt",
                    hong.getId() + ",hong@example.com,홍길동,ACTIVE,COURSE_OPERATOR;LEARNER,2026-03-01T00:00:00Z",
                    kim.getId() + ",kim@example.com,김철수,ACTIVE,,2026-03-01T00:00:00Z");
        }

        @Test
        void 목록과_같은_조건으로_페이지_없이_추출한다() {
            //1. 역할, 상태, 검색어를 선택한 요청 준비
            UserExportRequest request = new UserExportRequest();
            request.setFormat("csv");
            request.setRoleId(UUID.randomUUID());
            request.setStatus(UserStatus.ACTIVE);
            request.setKeyword("홍길동");

            //2. 추출
            userService.export(request);

            //3. 선택한 값을 모두 조건으로 넘겼는지 확인
            ArgumentCaptor<UserQueryCriteria> captor = ArgumentCaptor.forClass(UserQueryCriteria.class);
            verify(userMapper).selectExportList(captor.capture());
            UserQueryCriteria criteria = captor.getValue();
            assertThat(criteria.getRoleId()).isEqualTo(request.getRoleId());
            assertThat(criteria.getStatus()).isEqualTo(UserStatus.ACTIVE);
            assertThat(criteria.getKeyword()).isEqualTo("홍길동");

            //4. 상한을 초과하는지 확인할 수 있게 상한보다 한 건 많게 조회했는지 확인
            assertThat(criteria.getPage()).isEqualTo(PageQuery.forExport(UserSort.class));
        }

        @Test
        void 일치하는_사용자가_없으면_열_이름만_있는_파일이다() {
            //1. 일치하는 사용자가 없는 상태에서 추출하면 열 이름만 있는지 확인
            assertThat(lines(userService.export(new UserExportRequest())))
                    .containsExactly("userId,email,name,status,roles,createdAt");
        }

        @Test
        void 추출할_사용자가_상한을_초과하면_오류를_반환한다() {
            //1. 상한보다 한 건 많은 사용자 준비
            UserExportEntity user = exportUser("hong@example.com", "홍길동", null);
            when(userMapper.selectExportList(any())).thenReturn(Collections.nCopies(ExportFile.MAX_ROWS + 1, user));

            //2. 추출하면 상한 초과의 오류를 반환하는지 확인
            assertViolations(() -> userService.export(new UserExportRequest()),
                    tuple("format", CommonErrorCode.COMMON_LIMIT_EXCEEDED));
        }

        @Test
        void 지원하지_않는_형식이거나_검색어가_50자를_초과하면_오류를_반환한다() {
            //1. xlsx를 선택하면 오류를 반환하는지 확인
            UserExportRequest xlsx = new UserExportRequest();
            xlsx.setFormat("xlsx");
            assertViolations(() -> userService.export(xlsx),
                    tuple("format", CommonErrorCode.COMMON_NOT_ALLOWED_VALUE));

            //2. 검색어가 51자이면 입력 오류를 반환하는지 확인
            UserExportRequest tooLong = new UserExportRequest();
            tooLong.setKeyword("가".repeat(51));
            assertInvalid(() -> userService.export(tooLong), "export.request.keyword");
        }

        @Test
        void 추출_권한이_없으면_403이다() {
            //1. 추출 권한이 없는 사용자로 로그인
            loginWithout(Permissions.USER_EXPORT);

            //2. 추출하면 403인지 확인
            assertForbidden(() -> userService.export(new UserExportRequest()), Permissions.USER_EXPORT);
        }

        private static UserExportEntity exportUser(String email, String name, String roleCodes) {
            UserExportEntity user = new UserExportEntity();
            user.setId(UUID.randomUUID());
            user.setEmail(email);
            user.setName(name);
            user.setStatus(UserStatus.ACTIVE);
            user.setRoleCodes(roleCodes);
            user.setCreatedAt(CREATED_AT);
            return user;
        }
    }

    @Nested
    @DisplayName("사용자 일괄 등록")
    class ImportFile {

        private static final String HEADER = "email,name,initialPassword";

        @AfterEach
        void clearLocale() {
            LocaleContextHolder.resetLocaleContext();
        }

        @Test
        void 검증만_하면_행_수를_반환하고_저장하지_않는다() {
            //1. 유효한 두 행의 파일을 검증
            ImportResult result = userService.importFile(importRequest("validate",
                    "hong@example.com,홍길동," + PASSWORD, "kim@example.com,김철수," + PASSWORD));

            //2. 행 수가 담기고 생성 건수는 없는지 확인
            assertThat(result.getMode()).isEqualTo(ImportMode.VALIDATE);
            assertThat(result.getTotalRows()).isEqualTo(2);
            assertThat(result.getValidRows()).isEqualTo(2);
            assertThat(result.getErrorRows()).isZero();
            assertThat(result.getErrors()).isEmpty();
            assertThat(result.getCreatedCount()).isNull();

            //3. 저장하지 않았는지 확인
            verify(userMapper, never()).insert(any());
        }

        @Test
        void 모드를_선택하지_않으면_검증만_한다() {
            //1. 모드가 누락된 요청으로 등록
            ImportResult result = userService.importFile(importRequest(null, "hong@example.com,홍길동," + PASSWORD));

            //2. 검증만 하고 저장하지 않았는지 확인
            assertThat(result.getMode()).isEqualTo(ImportMode.VALIDATE);
            verify(userMapper, never()).insert(any());
        }

        @Test
        void 저장하면_행마다_계정을_생성하고_학습자_역할을_부여한다() {
            //1. 유효한 두 행의 파일을 저장
            ImportResult result = userService.importFile(importRequest("commit",
                    "hong@example.com,홍길동," + PASSWORD, "kim@example.com,김철수," + PASSWORD));

            //2. 행마다 활성 상태의 계정을 저장했는지 확인
            List<UserEntity> users = savedUsers(2);
            assertThat(users).extracting(UserEntity::getEmail, UserEntity::getName, UserEntity::getStatus)
                    .containsExactly(tuple("hong@example.com", "홍길동", UserStatus.ACTIVE),
                            tuple("kim@example.com", "김철수", UserStatus.ACTIVE));
            assertThat(users).allMatch(user -> passwordEncoder.matches(PASSWORD, user.getPasswordHash()));
            assertThat(users).extracting(UserEntity::getId).doesNotContainNull().doesNotHaveDuplicates();
            assertThat(users).allSatisfy(
                    user -> assertThat(user.getCreatedAt()).isNotNull().isEqualTo(user.getUpdatedAt()));

            //3. 계정마다 학습자 역할을 부여자 없이 부여했는지 확인
            assertThat(savedRoles(2))
                    .extracting(UserRoleEntity::getUserId, UserRoleEntity::getRoleId, UserRoleEntity::getGrantedBy)
                    .containsExactly(tuple(users.get(0).getId(), learnerRole.getId(), null),
                            tuple(users.get(1).getId(), learnerRole.getId(), null));

            //4. 생성한 건수가 담겼는지 확인
            assertThat(result.getMode()).isEqualTo(ImportMode.COMMIT);
            assertThat(result.getTotalRows()).isEqualTo(2);
            assertThat(result.getCreatedCount()).isEqualTo(2);
        }

        @Test
        void 오류_행을_행_번호와_필드와_사유와_함께_반환한다() {
            //1. 유효한 행 사이에 오류 행이 있는 파일을 검증
            ImportResult result = userService.importFile(importRequest("validate",
                    "hong@example.com,홍길동," + PASSWORD,
                    "kim.example.com," + "가".repeat(51) + "," + PASSWORD,
                    "lee@example.com,이영희," + PASSWORD,
                    "park@example.com,,short"));

            //2. 오류가 있는 행만 오류 행으로 세는지 확인
            assertThat(result.getTotalRows()).isEqualTo(4);
            assertThat(result.getValidRows()).isEqualTo(2);
            assertThat(result.getErrorRows()).isEqualTo(2);

            //3. 행 번호는 열 이름 다음 행이 1이고 위반마다 필드와 사유가 담겼는지 확인
            assertThat(result.getErrors()).extracting(RowError::getRow, RowError::getField, RowError::getReason)
                    .containsExactly(tuple(2, "email", "이메일 형식이 올바르지 않습니다."),
                            tuple(2, "name", "50자 이하여야 합니다."),
                            tuple(4, "initialPassword", "허용되는 형식이 아닙니다."),
                            tuple(4, "name", "비어 있을 수 없습니다."));
        }

        @Test
        void 행별_오류의_사유는_요청의_언어를_따른다() {
            //1. 요청의 언어를 영어로 지정
            LocaleContextHolder.setLocale(Locale.ENGLISH);

            //2. 이름이 누락된 행을 검증하면 사유가 영어인지 확인
            ImportResult result = userService.importFile(importRequest("validate", "hong@example.com,," + PASSWORD));
            assertThat(result.getErrors()).singleElement().extracting(RowError::getReason).asString()
                    .isNotBlank().matches("\\p{ASCII}+").doesNotContain("error.");
        }

        @Test
        void 이미_사용_중이거나_파일_안에서_중복된_이메일의_행은_오류_행이다() {
            //1. 첫 행의 이메일을 이미 사용하는 사용자 준비
            when(userMapper.selectByEmail("used@example.com")).thenReturn(user(UserStatus.ACTIVE));

            //2. 사용 중인 이메일을 대문자로 적었고, 파일 안에서 대소문자만 다른 이메일이 중복된 파일을 검증
            ImportResult result = userService.importFile(importRequest("validate",
                    "USED@example.com,홍길동," + PASSWORD,
                    "kim@example.com,김철수," + PASSWORD,
                    "KIM@example.com,김철호," + PASSWORD));

            //3. 이미 사용 중인 행과 중복된 뒤의 행이 오류 행인지 확인
            assertThat(result.getErrors()).extracting(RowError::getRow, RowError::getField)
                    .containsExactly(tuple(1, "email"), tuple(3, "email"));
        }

        @Test
        void 일괄_등록한_이메일도_소문자로_저장한다() {
            //1. 대문자가 섞인 이메일의 행을 저장
            userService.importFile(importRequest("commit", "Hong@Example.COM,홍길동," + PASSWORD));

            //2. 소문자로 저장했는지 확인
            assertThat(savedUsers(1).get(0).getEmail()).isEqualTo("hong@example.com");
        }

        @Test
        void 저장할_때_오류_행이_하나라도_있으면_한_건도_저장하지_않고_오류를_반환한다() {
            //1. 유효한 행과 오류 행이 있는 파일을 저장하면 행 번호가 있는 필드의 오류를 반환하는지 확인
            when(userMapper.selectByEmail("used@example.com")).thenReturn(user(UserStatus.ACTIVE));
            assertViolations(
                    () -> userService.importFile(importRequest("commit", "hong@example.com,홍길동," + PASSWORD,
                            "used@example.com,김철수,short")),
                    tuple("rows[2].initialPassword", CommonErrorCode.COMMON_PATTERN),
                    tuple("rows[2].email", CommonErrorCode.COMMON_DUPLICATE_VALUE));

            //2. 유효한 행도 저장하지 않았는지 확인
            verify(userMapper, never()).insert(any());
            verify(userMapper, never()).insertRole(any());
        }

        /** 열 이름이 다르면 그 열의 값이 누락된 것으로 처리한다. */
        @Test
        void 열_이름이_올바르지_않으면_모든_행이_오류_행이고_저장할_수_없다() {
            //1. 비밀번호의 열 이름이 다른 파일 준비
            String content = "email,name,password\nhong@example.com,홍길동," + PASSWORD;

            //2. 검증하면 그 열의 오류를 행별로 반환하는지 확인
            assertThat(userService.importFile(fileRequest("validate", "users.csv", content)).getErrors())
                    .extracting(RowError::getRow, RowError::getField).containsExactly(tuple(1, "initialPassword"));

            //3. 저장하면 오류를 반환하는지 확인
            assertViolations(() -> userService.importFile(fileRequest("commit", "users.csv", content)),
                    tuple("rows[1].initialPassword", CommonErrorCode.COMMON_NOT_BLANK));
            verify(userMapper, never()).insert(any());
        }

        @Test
        void 파일이_누락되었거나_csv가_아니면_오류를_반환한다() {
            //1. 파일이 누락된 경우 오류를 반환하는지 확인
            assertViolations(() -> userService.importFile(new UserImportRequest()),
                    tuple("file", CommonErrorCode.COMMON_REQUIRED));

            //2. 확장자가 csv가 아니면 오류를 반환하는지 확인
            assertViolations(() -> userService.importFile(fileRequest("validate", "users.xlsx", HEADER)),
                    tuple("file", CommonErrorCode.COMMON_NOT_ALLOWED_VALUE));
        }

        @Test
        void 파일의_크기나_행_수가_상한을_초과하면_오류를_반환한다() {
            //1. 10MB를 초과하면 오류를 반환하는지 확인
            String tooLarge = " ".repeat((int) CsvUtil.MAX_IMPORT_BYTES + 1);
            assertViolations(() -> userService.importFile(fileRequest("validate", "users.csv", tooLarge)),
                    tuple("file", CommonErrorCode.COMMON_LIMIT_EXCEEDED));

            //2. 1,001행이면 오류를 반환하고 1,000행은 검증하는지 확인
            assertViolations(() -> userService.importFile(importRequest("validate", rows(1_001))),
                    tuple("file", CommonErrorCode.COMMON_LIMIT_EXCEEDED));
            assertThat(userService.importFile(importRequest("validate", rows(1_000))).getValidRows())
                    .isEqualTo(1_000);
        }

        @Test
        void 허용하지_않는_모드이면_오류를_반환한다() {
            //1. validate와 commit이 아닌 모드이면 오류를 반환하는지 확인
            assertViolations(
                    () -> userService.importFile(importRequest("save", "hong@example.com,홍길동," + PASSWORD)),
                    tuple("mode", CommonErrorCode.COMMON_NOT_ALLOWED_VALUE));
        }

        @Test
        void 가져오기_권한이_없으면_403이다() {
            //1. 가져오기 권한이 없는 사용자로 로그인
            loginWithout(Permissions.USER_IMPORT);

            //2. 등록하면 403인지 확인
            assertForbidden(() -> userService.importFile(new UserImportRequest()), Permissions.USER_IMPORT);
        }

        private static String[] rows(int count) {
            return IntStream.rangeClosed(1, count)
                    .mapToObj(i -> "user" + i + "@example.com,사용자" + i + "," + PASSWORD)
                    .toArray(String[]::new);
        }

        /** 열 이름 다음에 주어진 행이 있는 csv 파일의 요청 */
        private static UserImportRequest importRequest(String mode, String... rows) {
            return fileRequest(mode, "users.csv", HEADER + "\n" + String.join("\n", rows));
        }

        private static UserImportRequest fileRequest(String mode, String fileName, String content) {
            UserImportRequest request = new UserImportRequest();
            request.setFile(new MockMultipartFile("file", fileName, "text/csv",
                    content.getBytes(StandardCharsets.UTF_8)));
            request.setMode(mode);
            return request;
        }
    }

    @Nested
    @DisplayName("사용자 역할 조회")
    class SearchRoles {

        @Test
        void 역할이_부여_일시와_부여자와_함께_조회된다() {
            //1. 직접 부여한 역할과 자동으로 부여한 학습자 역할을 가진 사용자 준비
            UUID userId = existingUser(UserStatus.ACTIVE).getId();
            UserRoleEntity operator = userRole(userId, role(Roles.COURSE_OPERATOR), CURRENT_USER_ID);
            UserRoleEntity learner = userRole(userId, learnerRole, null);
            when(userMapper.selectRolesByUserId(userId)).thenReturn(List.of(operator, learner));

            //2. 조회
            List<UserRoleResponse> responses = userService.searchRoles(userId);

            //3. 역할마다 코드, 이름, 부여 일시, 부여자가 담겼는지 확인. 자동으로 부여한 역할은 부여자가 없다
            assertThat(responses)
                    .extracting(UserRoleResponse::getUserId, UserRoleResponse::getRoleId, UserRoleResponse::getRoleCode,
                            UserRoleResponse::getRoleName, UserRoleResponse::getGrantedAt,
                            UserRoleResponse::getGrantedBy)
                    .containsExactly(
                            tuple(userId, operator.getRoleId(), Roles.COURSE_OPERATOR, operator.getRoleName(),
                                    CREATED_AT, CURRENT_USER_ID),
                            tuple(userId, learnerRole.getId(), Roles.LEARNER, learnerRole.getName(), CREATED_AT,
                                    null));
        }

        @Test
        void 역할이_없는_사용자는_빈_목록이다() {
            //1. 역할이 없는 사용자의 역할을 조회하면 빈 목록인지 확인
            assertThat(userService.searchRoles(existingUser(UserStatus.ACTIVE).getId())).isEmpty();
        }

        @Test
        void 없는_사용자는_404이다() {
            //1. 없는 사용자의 역할을 조회하면 404인지 확인
            UUID userId = UUID.randomUUID();
            assertNotFound(() -> userService.searchRoles(userId), "userId", userId);
        }

        @Test
        void 조회_권한이_없으면_403이다() {
            //1. 사용자 역할의 조회 권한이 없는 사용자로 로그인
            UUID userId = existingUser(UserStatus.ACTIVE).getId();
            loginWithout(Permissions.USER_ROLE_READ);

            //2. 조회하면 403인지 확인
            assertForbidden(() -> userService.searchRoles(userId), Permissions.USER_ROLE_READ);
        }
    }

    @Nested
    @DisplayName("사용자 역할 전체 교체")
    class ReplaceRoles {

        @Test
        void 빠진_역할은_회수하고_새_역할은_현재_사용자가_부여한다() {
            //1. 학습자와 강사 역할을 가진 사용자, 부여할 운영자와 공지 관리자 역할 준비
            UUID userId = existingUser(UserStatus.ACTIVE).getId();
            RoleEntity instructor = role(Roles.COURSE_INSTRUCTOR);
            RoleEntity operator = role(Roles.COURSE_OPERATOR);
            RoleEntity noticeManager = role(Roles.NOTICE_MANAGER);
            UserRoleEntity granted = userRole(userId, operator, CURRENT_USER_ID);
            // 첫 조회는 교체하기 전, 다음 조회는 교체한 뒤의 역할이다
            when(userMapper.selectRolesByUserId(userId))
                    .thenReturn(List.of(userRole(userId, learnerRole, null), userRole(userId, instructor, null)))
                    .thenReturn(List.of(granted));
            when(roleMapper.selectCountByIds(any())).thenReturn(3L);

            //2. 학습자 역할은 두고 강사 역할은 빼고 두 역할을 더해 교체
            List<UserRoleResponse> responses = userService.replaceRoles(userId, replaceRequest(
                    List.of(learnerRole.getId(), operator.getId(), noticeManager.getId())));

            //3. 빠진 역할만 회수했는지 확인
            verify(userMapper).deleteRole(userId, instructor.getId());
            verify(userMapper, times(1)).deleteRole(any(), any());

            //4. 새 역할만 현재 사용자가 부여했는지 확인. 이미 가진 역할은 다시 저장하지 않아 부여 일시와 부여자가 유지된다
            List<UserRoleEntity> savedRoles = savedRoles(2);
            assertThat(savedRoles)
                    .extracting(UserRoleEntity::getUserId, UserRoleEntity::getRoleId, UserRoleEntity::getGrantedBy)
                    .containsExactly(tuple(userId, operator.getId(), CURRENT_USER_ID),
                            tuple(userId, noticeManager.getId(), CURRENT_USER_ID));
            assertThat(savedRoles).extracting(UserRoleEntity::getGrantedAt).doesNotContainNull();

            //5. 교체한 뒤의 역할이 응답에 담겼는지 확인
            assertThat(responses).extracting(UserRoleResponse::getRoleCode).containsExactly(Roles.COURSE_OPERATOR);
        }

        @Test
        void 빈_목록이면_학습자를_포함한_모든_역할을_회수한다() {
            //1. 학습자와 운영자 역할을 가진 사용자 준비
            UUID userId = existingUser(UserStatus.ACTIVE).getId();
            RoleEntity operator = role(Roles.COURSE_OPERATOR);
            when(userMapper.selectRolesByUserId(userId))
                    .thenReturn(List.of(userRole(userId, learnerRole, null), userRole(userId, operator, null)))
                    .thenReturn(List.of());

            //2. 빈 목록으로 교체
            assertThat(userService.replaceRoles(userId, replaceRequest(List.of()))).isEmpty();

            //3. 두 역할을 모두 회수했고 부여한 역할은 없는지 확인
            verify(userMapper).deleteRole(userId, learnerRole.getId());
            verify(userMapper).deleteRole(userId, operator.getId());
            verify(userMapper, never()).insertRole(any());
        }

        @Test
        void 존재하지_않거나_중복된_역할이면_교체할_수_없다() {
            //1. 존재하지 않는 역할이 있으면 오류를 반환하는지 확인
            UUID userId = existingUser(UserStatus.ACTIVE).getId();
            UUID roleId = learnerRole.getId();
            when(roleMapper.selectCountByIds(any())).thenReturn(1L);
            assertViolations(
                    () -> userService.replaceRoles(userId, replaceRequest(List.of(roleId, UUID.randomUUID()))),
                    tuple("roleIds", CommonErrorCode.COMMON_INVALID_REFERENCE));

            //2. 목록에 null이 있으면 오류를 반환하는지 확인
            assertViolations(
                    () -> userService.replaceRoles(userId, replaceRequest(Collections.singletonList(null))),
                    tuple("roleIds", CommonErrorCode.COMMON_INVALID_REFERENCE));

            //3. 같은 역할이 중복되면 오류를 반환하는지 확인
            assertViolations(() -> userService.replaceRoles(userId, replaceRequest(List.of(roleId, roleId))),
                    tuple("roleIds", CommonErrorCode.COMMON_DUPLICATE_VALUE));

            //4. 역할을 변경하지 않았는지 확인
            verify(userMapper, never()).insertRole(any());
            verify(userMapper, never()).deleteRole(any(), any());
        }

        @Test
        void 역할_목록이_누락되었거나_50개를_초과하면_교체할_수_없다() {
            //1. 목록이 누락된 경우 입력 오류를 반환하는지 확인
            UUID userId = existingUser(UserStatus.ACTIVE).getId();
            assertInvalid(() -> userService.replaceRoles(userId, new UserRoleReplaceRequest()),
                    "replaceRoles.request.roleIds");

            //2. 51개이면 입력 오류를 반환하고 50개는 교체되는지 확인
            assertInvalid(() -> userService.replaceRoles(userId, replaceRequest(randomIds(51))),
                    "replaceRoles.request.roleIds");
            when(roleMapper.selectCountByIds(any())).thenReturn(50L);
            userService.replaceRoles(userId, replaceRequest(randomIds(50)));
            assertThat(savedRoles(50)).hasSize(50);
        }

        @Test
        void 권한_관리자가_남지_않으면_교체할_수_없다() {
            //1. 역할을 수정하는 권한과 사용자의 역할을 수정하는 권한 가운데 하나라도 가진 활성 사용자가 없으면 오류를 반환하는지 확인
            RoleEntity admin = role(Roles.SYSTEM_ADMIN);
            for (String permission : List.of(Permissions.ROLE_UPDATE, Permissions.USER_ROLE_UPDATE)) {
                UUID userId = existingUser(UserStatus.ACTIVE).getId();
                when(userMapper.selectRolesByUserId(userId)).thenReturn(List.of(userRole(userId, admin, null)));
                noActiveUserHas(permission);

                assertRejected(() -> userService.replaceRoles(userId, replaceRequest(List.of())),
                        CommonErrorCode.COMMON_LAST_ADMIN_REQUIRED);

                //2. 교체한 결과로 판단하도록 저장한 뒤에 확인했는지 확인
                InOrder order = inOrder(userMapper);
                order.verify(userMapper).deleteRole(userId, admin.getId());
                order.verify(userMapper).existsActiveByPermission(permission);
            }
        }

        @Test
        void 시스템_계정의_역할은_교체할_수_없다() {
            //1. 시스템 계정의 역할을 교체하면 오류를 반환하는지 확인
            UUID systemAccountId = existingSystemAccount().getId();
            assertRejected(() -> userService.replaceRoles(systemAccountId, replaceRequest(List.of())),
                    CommonErrorCode.COMMON_SYSTEM_ACCOUNT_PROTECTED);

            //2. 역할을 회수하거나 부여하지 않았는지 확인
            verify(userMapper, never()).deleteRole(any(), any());
            verify(userMapper, never()).insertRole(any());
        }

        @Test
        void 없는_사용자는_404이다() {
            //1. 없는 사용자의 역할을 교체하면 404인지 확인
            UUID userId = UUID.randomUUID();
            assertNotFound(() -> userService.replaceRoles(userId, replaceRequest(List.of())), "userId", userId);
        }

        @Test
        void 수정_권한이_없으면_403이다() {
            //1. 사용자 역할의 수정 권한이 없는 사용자로 로그인
            UUID userId = existingUser(UserStatus.ACTIVE).getId();
            loginWithout(Permissions.USER_ROLE_UPDATE);

            //2. 교체하면 403인지 확인
            assertForbidden(() -> userService.replaceRoles(userId, replaceRequest(List.of())),
                    Permissions.USER_ROLE_UPDATE);
        }

        private static List<UUID> randomIds(int count) {
            return Stream.generate(UUID::randomUUID).limit(count).toList();
        }
    }

    @Nested
    @DisplayName("사용자 역할 회수")
    class RevokeRole {

        @Test
        void 선택한_역할만_회수한다() {
            //1. 학습자 역할을 회수
            UUID userId = existingUser(UserStatus.ACTIVE).getId();
            userService.revokeRole(userId, learnerRole.getId());

            //2. 그 사용자의 그 역할만 회수했는지 확인
            verify(userMapper).deleteRole(userId, learnerRole.getId());
            verify(userMapper, times(1)).deleteRole(any(), any());
        }

        @Test
        void 권한_관리자가_남지_않으면_회수할_수_없다() {
            //1. 역할을 수정하는 권한과 사용자의 역할을 수정하는 권한 가운데 하나라도 가진 활성 사용자가 없으면 오류를 반환하는지 확인
            UUID roleId = UUID.randomUUID();
            for (String permission : List.of(Permissions.ROLE_UPDATE, Permissions.USER_ROLE_UPDATE)) {
                UUID userId = existingUser(UserStatus.ACTIVE).getId();
                noActiveUserHas(permission);

                assertRejected(() -> userService.revokeRole(userId, roleId),
                        CommonErrorCode.COMMON_LAST_ADMIN_REQUIRED);

                //2. 회수한 결과로 판단하도록 회수한 뒤에 확인했는지 확인
                InOrder order = inOrder(userMapper);
                order.verify(userMapper).deleteRole(userId, roleId);
                order.verify(userMapper).existsActiveByPermission(permission);
            }
        }

        @Test
        void 시스템_계정의_역할은_회수할_수_없다() {
            //1. 시스템 계정의 역할을 회수하면 오류를 반환하는지 확인
            UUID systemAccountId = existingSystemAccount().getId();
            assertRejected(() -> userService.revokeRole(systemAccountId, UUID.randomUUID()),
                    CommonErrorCode.COMMON_SYSTEM_ACCOUNT_PROTECTED);

            //2. 역할을 회수하지 않았는지 확인
            verify(userMapper, never()).deleteRole(any(), any());
        }

        @Test
        void 부여되지_않은_역할은_404이다() {
            //1. 회수하면 0행이 되게 설정
            UUID userId = existingUser(UserStatus.ACTIVE).getId();
            UUID roleId = UUID.randomUUID();
            when(userMapper.deleteRole(userId, roleId)).thenReturn(0);

            //2. 회수하면 그 역할의 404인지 확인
            assertNotFound(() -> userService.revokeRole(userId, roleId), "roleId", roleId);
        }

        @Test
        void 없는_사용자는_404이다() {
            //1. 없는 사용자의 역할을 회수하면 404인지 확인
            UUID userId = UUID.randomUUID();
            assertNotFound(() -> userService.revokeRole(userId, UUID.randomUUID()), "userId", userId);
        }

        @Test
        void 삭제_권한이_없으면_403이다() {
            //1. 사용자 역할의 삭제 권한이 없는 사용자로 로그인
            UUID userId = existingUser(UserStatus.ACTIVE).getId();
            loginWithout(Permissions.USER_ROLE_DELETE);

            //2. 회수하면 403인지 확인
            assertForbidden(() -> userService.revokeRole(userId, UUID.randomUUID()), Permissions.USER_ROLE_DELETE);
        }
    }

    @Nested
    @DisplayName("사용자 역할 부여 현황 추출")
    class ExportRoles {

        private static final String HEADER = "userId,email,name,roleId,roleCode,roleName,grantedAt,grantedBy";

        @Test
        void 사용자마다_부여된_역할을_csv_파일로_추출한다() {
            //1. 매퍼가 반환할 직접 부여한 역할과 자동으로 부여한 역할 준비
            UserRoleExportEntity operator = exportRole(Roles.COURSE_OPERATOR, "과정 운영자", CURRENT_USER_ID);
            UserRoleExportEntity learner = exportRole(Roles.LEARNER, "학습자", null);
            when(userMapper.selectRoleExportList(any())).thenReturn(List.of(operator, learner));

            //2. 형식을 선택하지 않고 추출
            ExportFile file = userService.exportRoles(new UserRoleExportRequest());

            //3. 열 이름과 부여마다 한 줄이 있는 csv인지 확인. 자동으로 부여한 역할은 부여자가 비어 있다
            assertThat(file.getFileName()).isEqualTo("user-roles.csv");
            assertThat(lines(file)).containsExactly(HEADER,
                    operator.getUserId() + ",hong@example.com,홍길동," + operator.getRoleId()
                            + ",COURSE_OPERATOR,과정 운영자,2026-03-01T00:00:00Z," + CURRENT_USER_ID,
                    learner.getUserId() + ",hong@example.com,홍길동," + learner.getRoleId()
                            + ",LEARNER,학습자,2026-03-01T00:00:00Z,");

            //4. 상한을 초과하는지 확인할 수 있게 상한보다 한 건 많게 조회했는지 확인
            verify(userMapper).selectRoleExportList(PageQuery.forExport());
        }

        @Test
        void 상한을_초과하거나_지원하지_않는_형식이면_오류를_반환한다() {
            //1. xlsx를 선택하면 오류를 반환하는지 확인
            UserRoleExportRequest xlsx = new UserRoleExportRequest();
            xlsx.setFormat("xlsx");
            assertViolations(() -> userService.exportRoles(xlsx),
                    tuple("format", CommonErrorCode.COMMON_NOT_ALLOWED_VALUE));

            //2. 상한보다 한 건 많으면 오류를 반환하는지 확인
            when(userMapper.selectRoleExportList(any())).thenReturn(
                    Collections.nCopies(ExportFile.MAX_ROWS + 1, exportRole(Roles.LEARNER, "학습자", null)));
            assertViolations(() -> userService.exportRoles(new UserRoleExportRequest()),
                    tuple("format", CommonErrorCode.COMMON_LIMIT_EXCEEDED));
        }

        @Test
        void 추출_권한이_없으면_403이다() {
            //1. 사용자 역할의 추출 권한이 없는 사용자로 로그인
            loginWithout(Permissions.USER_ROLE_EXPORT);

            //2. 추출하면 403인지 확인
            assertForbidden(() -> userService.exportRoles(new UserRoleExportRequest()), Permissions.USER_ROLE_EXPORT);
        }

        private static UserRoleExportEntity exportRole(String roleCode, String roleName, UUID grantedBy) {
            UserRoleExportEntity userRole = new UserRoleExportEntity();
            userRole.setUserId(UUID.randomUUID());
            userRole.setUserEmail("hong@example.com");
            userRole.setUserName("홍길동");
            userRole.setRoleId(UUID.randomUUID());
            userRole.setRoleCode(roleCode);
            userRole.setRoleName(roleName);
            userRole.setGrantedAt(CREATED_AT);
            userRole.setGrantedBy(grantedBy);
            return userRole;
        }
    }

    private static void assertNotFound(ThrowingCallable call, String idName, UUID id) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ApiException.class, e -> {
            assertThat(e.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
            assertThat(e.getDetails()).containsExactly(Map.entry(idName, id));
        });
    }

    private static void assertRejected(ThrowingCallable call, CommonErrorCode code) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ApiException.class, e -> {
            assertThat(e.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
            assertThat(e.getCode()).isEqualTo(code);
        });
    }

    /** 요청 객체의 검증에서 난 입력 오류 */
    private static void assertInvalid(ThrowingCallable call, String... paths) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ConstraintViolationException.class,
                e -> assertThat(e.getConstraintViolations()).extracting(v -> v.getPropertyPath().toString())
                        .containsExactlyInAnyOrder(paths));
    }

    /** Service의 본문에서 난 입력 오류. 위반은 필드와 사유 코드이다. */
    private static void assertViolations(ThrowingCallable call, Tuple... violations) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ApiException.class, e -> {
            assertThat(e.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
            assertThat(e.getCode()).isEqualTo(CommonErrorCode.COMMON_VALIDATION_FAILED);
            assertThat(e.getViolations()).extracting(FieldViolation::field, FieldViolation::reason)
                    .containsExactly(violations);
        });
    }

    private static void assertForbidden(ThrowingCallable call, String permission) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ApiException.class, e -> {
            assertThat(e.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
            assertThat(e.getCode()).isEqualTo(CommonErrorCode.COMMON_FORBIDDEN);
            assertThat(e.getDetails()).containsEntry("permission", permission);
        });
    }

    /** 그 권한을 가진 활성 사용자만 없는 상태를 준비한다. */
    private void noActiveUserHas(String permission) {
        when(userMapper.existsActiveByPermission(any())).thenReturn(true);
        when(userMapper.existsActiveByPermission(permission)).thenReturn(false);
    }

    /** 매퍼에 저장한 사용자 */
    private List<UserEntity> savedUsers(int count) {
        ArgumentCaptor<UserEntity> users = ArgumentCaptor.forClass(UserEntity.class);
        verify(userMapper, times(count)).insert(users.capture());
        return users.getAllValues();
    }

    /** 매퍼에 저장한 사용자 역할 */
    private List<UserRoleEntity> savedRoles(int count) {
        ArgumentCaptor<UserRoleEntity> userRoles = ArgumentCaptor.forClass(UserRoleEntity.class);
        verify(userMapper, times(count)).insertRole(userRoles.capture());
        return userRoles.getAllValues();
    }

    /** BOM을 뺀 파일의 줄 */
    private static List<String> lines(ExportFile file) {
        return new String(file.getContent(), StandardCharsets.UTF_8).substring(1).lines().toList();
    }

    private static UserCreateRequest createRequest() {
        UserCreateRequest request = new UserCreateRequest();
        request.setEmail("hong@example.com");
        request.setName("홍길동");
        request.setInitialPassword(PASSWORD);
        return request;
    }

    private static UserUpdateRequest updateRequest(UserStatus status) {
        UserUpdateRequest request = new UserUpdateRequest();
        request.setName("김철수");
        request.setStatus(status);
        return request;
    }

    private static UserRoleReplaceRequest replaceRequest(List<UUID> roleIds) {
        UserRoleReplaceRequest request = new UserRoleReplaceRequest();
        request.setRoleIds(roleIds);
        return request;
    }

    /** 매퍼가 반환할 사용자 */
    private UserEntity existingUser(UserStatus status) {
        UserEntity user = user(status);
        when(userMapper.selectById(user.getId())).thenReturn(user);
        return user;
    }

    private UserEntity existingSystemAccount() {
        UserEntity systemAccount = user(UserStatus.ACTIVE);
        systemAccount.setId(SystemAccount.ID);
        systemAccount.setEmail(SystemAccount.EMAIL);
        when(userMapper.selectById(SystemAccount.ID)).thenReturn(systemAccount);
        return systemAccount;
    }

    private static UserEntity user(UserStatus status) {
        UserEntity user = new UserEntity();
        user.setId(UuidV7.next());
        user.setEmail(user.getId() + "@example.com");
        user.setPasswordHash("hash");
        user.setName("홍길동");
        user.setStatus(status);
        user.setCreatedAt(CREATED_AT);
        user.setUpdatedAt(CREATED_AT);
        return user;
    }

    private static RoleEntity role(String code) {
        RoleEntity role = new RoleEntity();
        role.setId(UuidV7.next());
        role.setCode(code);
        role.setName(code + "의 이름");
        return role;
    }

    /** 매퍼가 역할의 코드와 이름을 함께 읽어 반환할 사용자 역할 */
    private static UserRoleEntity userRole(UUID userId, RoleEntity role, UUID grantedBy) {
        UserRoleEntity userRole = new UserRoleEntity();
        userRole.setUserId(userId);
        userRole.setRoleId(role.getId());
        userRole.setGrantedAt(CREATED_AT);
        userRole.setGrantedBy(grantedBy);
        userRole.setRoleCode(role.getCode());
        userRole.setRoleName(role.getName());
        return userRole;
    }

    /** 그 권한만 없는 시스템 관리자로 로그인한다. */
    private static void loginWithout(String permission) {
        Set<String> permissions = new HashSet<>(PERMISSIONS);
        permissions.remove(permission);
        login(permissions);
    }

    private static void login(Set<String> permissions) {
        CurrentUser user = new CurrentUser(CURRENT_USER_ID, "tester", List.of(),
                Map.of(Roles.SYSTEM_ADMIN, permissions));
        SecurityContextHolder.getContext().setAuthentication(AuthContextLoader.authenticationOf(user));
    }
}
