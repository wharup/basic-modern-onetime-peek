# 도시에: 사용자, 역할, 권한 (identity 모듈과 인증 정보)

분석만 했다. BASIC, V2, DOCS, NEW의 어떤 파일도 변경하지 않았고 gradle도 실행하지 않았다. 원문을 읽어 확인한 것만 사실로 적었다. 내 판단은 "제안", 실행하지 않아 확인하지 못한 것은 "미확인", 명세에 없어 내가 정한 것은 "임의"라고 적었다.

근거의 표기

- `API n`: `D:\11_집필\261213_예제기능설계\04. API 정의서.md`의 n번째 줄. 같은 폴더의 `UC n`은 `02. 유스케이스 정의서.md`, `ENT n`은 `03. 엔티티 정의서.md`, `SYS n`은 `01. 시스템 설계서.md`이다.
- `DDL n`: NEW `src\main\resources\db\schema-h2.sql`의 n번째 줄.
- `V2 파일:줄`: `D:\50_dev\52_repos_npb\261215_example\lms-api-v2\src\main\java\com\example\lms\` 아래의 파일. `V2X 파일:줄`은 `...\lms-api-v2\src\main\resources\mapper\` 아래의 매퍼 XML이다.
- `NEW 파일:줄`: `D:\50_dev\52_repos_npb\261215_example\basic-modern-onetime-peek\src\main\java\com\example\lms\` 아래의 파일. `NEWX 파일:줄`은 `...\src\main\resources\mapper\` 아래의 매퍼 XML, `NEWT 파일:줄`은 `...\src\test\java\com\example\lms\` 아래의 테스트이다.
- 규칙은 NEW의 `CLAUDE.md`(BASIC의 것과 내용이 같다)와 NOTES의 `RULES.md`이다. `PORTING-GUIDE.md`는 이 자료를 쓰는 시점에 없었다.

## 요약

1. 범위는 API 정의서 6.6의 API 16개(①~⑯), 유스케이스 UC-S01~UC-S09, 테이블 5개(`USERS`, `ROLE`, `PERMISSION`, `USER_ROLE`, `ROLE_PERMISSION`)이다. 권한은 `user` 5개, `role` 4개, `user_role` 4개로 13개이고 기본 역할 가운데 `SYSTEM_ADMIN`만 가진다(API 1593).
2. 16개 모두 접근 범위가 "-"이다(SYS 336~355). 데이터 접근 판단이 없으므로 `{Entity}AccessChecker`가 필요 없고 목록의 조회 조건을 현재 사용자의 범위로 한정하지도 않는다. ①은 권한 없이 인증만 필요하다.
3. NEW에는 identity의 엔티티 6개, 스키마, 오류 코드 4개와 그 메시지만 있다. 매퍼, XML, Service, Controller, 시드가 없다. `UserContextUtil.loadCurrentUser`가 null을 반환하므로 지금은 실제 토큰으로 온 요청이 모두 401이다(NEW security/UserContextUtil.java:36-39, security/AuthContextLoader.java:23-29).
4. 핵심 업무 규칙은 사용자 생성 시 `LEARNER` 자동 부여(API 1632), 6.5의 다섯 가지 보호 규칙(API 1606), 역할의 권한과 사용자의 역할의 전체 교체(⑨⑫), 일괄 등록의 validate와 commit(API 147~167)이다.
5. v2의 `PermissionCatalog`는 명세 6.3, 6.4와 네 곳이 다르다. 권한 `notice:delete`가 없고(88개, 명세는 89개), `COURSE_OPERATOR`에 2개, `COURSE_INSTRUCTOR`에 2개, `NOTICE_MANAGER`에 1개가 누락되어 있다(부록 C).
6. v2는 예전 방식이다. 접근 범위를 "권한을 부여한 역할"로 판단하고(`Access`), 오류 코드에 접두어와 `details`가 없고, 추출과 가져오기는 csv만 되고, 감사 로그와 변경 이력은 생략했고, 명세에 없는 로그인 API가 있다(5절).
7. identity는 다른 업무 모듈에 묻는 것이 없다. 다른 모듈은 identity에 (가) 인증 정보의 조회 (나) "그 역할을 가진 활성 사용자인가"의 판단 (다) 사용자 이름과 이메일의 표시를 요구한다. (다)는 NEW의 규칙대로 조회 SQL의 조인으로 대체한다(7절).
8. 규칙을 그대로 적용하기 어려운 곳은 여섯이다. `loadCurrentUser`의 구현 위치(D1), 권한이 필요 없는 공개 메서드의 표시(D2), 다른 모듈이 묻는 판단의 권한(D3), Controller와 Service의 분할과 이름(D4), 마지막 권한 관리자 확인의 위치(D5), 추출과 가져오기의 공통 기반(D13)이다.
9. 명세만으로 정해지지 않는 것은 검증 사유 코드(이메일 중복, 존재하지 않는 ID, 목록 안의 중복), 목록의 기본 정렬, 감사 로그와 변경 이력의 저장 구조, 비밀번호 정책, ⑬에서 부여되지 않은 역할의 응답이다(10절에 D1~D22로 정리했다).
10. 공용 파일의 수정이 필요하다(`application.yml`, `OpenApiConfig`와 `NoticeApiDocsTest`, `GlobalExceptionHandler`, `ApiException`, `build.gradle`, `UserContextUtil`과 `AuthContextLoader`). 범위 밖이므로 D19에 따로 적었다.
11. 유스케이스와 API의 대응은 ⑭~⑯만 명세에 있고(API 1629) 나머지는 이름과 흐름으로 대응시켰다(임의). 8절의 클래스와 메서드 이름도 제안이다.

## 1. API 목록

경로는 모두 `/api/v1` 아래이다. 접근 범위는 SYS 336~355의 표에서 16개 모두 "-"이고, 6.2의 영역별 표(API 1546~1552)에도 시스템 관리 영역은 없다. `SYSTEM_ADMIN`의 접근 범위는 "해당 없음"이다(API 1593).

| No | 메서드 경로 | 권한 | 접근 범위 | 성공 | 유스케이스 | v2 Controller → Service | 명세 줄 |
|---|---|---|---|---|---|---|---|
| ① | GET /auth/context | 없음(인증만 필요) | -(현재 사용자 자신의 정보만 반환) | 200 | UC-S01 | `AuthController.context`(V2 identity/rest/AuthController.java:30-33) → `AuthService.context`(V2 identity/service/AuthService.java:45-51) | API 1612, 1636~1641 |
| ② | GET /users | `user:read` | - | 200 | UC-S02 | `UserController.search`(V2 identity/rest/UserController.java:46-49) → `UserService.search`(V2 identity/service/UserService.java:56-66) | API 1613, 1643~1652 |
| ③ | POST /users | `user:create` | - | 201 | UC-S03 | `UserController.create`(:51-55) → `UserService.create`(:68-75) | API 1614, 1654~1665 |
| ④ | PUT /users/{userId} | `user:update` | - | 200 | UC-S03 | `UserController.update`(:57-60) → `UserService.update`(:77-87) | API 1615, 1667~1677 |
| ⑤ | GET /permissions | `role:read` | - | 200 | UC-S04 | `RoleController.permissions`(V2 identity/rest/RoleController.java:37-40) → `RoleService.permissions`(V2 identity/service/RoleService.java:50-56) | API 1616, 1679~1682 |
| ⑥ | GET /roles | `role:read` | - | 200 | UC-S04 | `RoleController.search`(:42-45) → `RoleService.search`(:58-66) | API 1617, 1684~1691 |
| ⑦ | GET /roles/{roleId} | `role:read` | - | 200 | UC-S04 | `RoleController.get`(:47-50) → `RoleService.get`(:68-72) | API 1618, 1693~1697 |
| ⑧ | POST /roles | `role:create` | - | 201 | UC-S05 | `RoleController.create`(:52-56) → `RoleService.create`(:74-87) | API 1619, 1699~1712 |
| ⑨ | PUT /roles/{roleId} | `role:update` | - | 200 | UC-S06 | `RoleController.update`(:58-61) → `RoleService.update`(:89-110) | API 1620, 1714~1727 |
| ⑩ | DELETE /roles/{roleId} | `role:delete` | - | 204 | UC-S07 | `RoleController.delete`(:63-67) → `RoleService.delete`(:112-123) | API 1621, 1729~1733 |
| ⑪ | GET /users/{userId}/user-roles | `user_role:read` | - | 200 | UC-S08 | `UserController.userRoles`(:72-75) → `UserRoleService.list`(V2 identity/service/UserRoleService.java:39-44) | API 1622, 1735~1738 |
| ⑫ | PUT /users/{userId}/user-roles | `user_role:update` | - | 200 | UC-S08 | `UserController.replaceUserRoles`(:77-81) → `UserRoleService.replace`(:46-70) | API 1623, 1740~1750 |
| ⑬ | DELETE /users/{userId}/user-roles/{roleId} | `user_role:delete` | - | 204 | UC-S08 | `UserController.revokeUserRole`(:83-87) → `UserRoleService.revoke`(:72-80) | API 1624, 1752~1755 |
| ⑭ | GET /users/export | `user:export` | - | 200 | UC-S09 | `UserController.export`(:62-65) → `UserService.export`(:89-102) | API 1625, 126~145 |
| ⑮ | POST /users/import | `user:import` | - | 200 | UC-S09 | `UserController.importUsers`(:67-70) → `UserService.importUsers`(:104-138) | API 1626, 147~167 |
| ⑯ | GET /user-roles/export | `user_role:export` | - | 200 | UC-S09 | `UserController.exportUserRoles`(:89-92) → `UserRoleService.export`(:82-92) | API 1627, 126~145 |

표에 없는 것

- `POST /api/v1/auth/login`은 명세에 없다("로그인, 회원 가입은 범위 밖", API 116, 1629). v2에는 있다(`AuthController.login` V2 identity/rest/AuthController.java:25-28 → `AuthService.login` V2 identity/service/AuthService.java:34-43). 이식 여부는 D14이다.
- 유스케이스의 대응은 ⑭~⑯이 UC-S09라는 것만 명세에 있다(API 1629). ①~⑬은 이름과 흐름으로 대응시켰다(임의). UC-S03은 ③④, UC-S04는 ⑤⑥⑦, UC-S08은 ⑪⑫⑬이다.
- 권한을 직접 추가, 수정, 삭제하는 API는 없다. 권한은 코드로 정의한다(API 1634).
- 사용자를 삭제하는 API는 없다. 상태를 `INACTIVE`로 변경할 뿐이다(④).

## 2. API별 명세 요약

공통(API 1장)

- 일시는 요청은 오프셋을 포함한 ISO 8601, 응답은 UTC이다(API 11). ID는 UUIDv7이고 형식이 올바르지 않으면 400이다(API 13).
- 목록은 `page`(기본 0), `size`(기본 20, 1~100), `sort`(`필드,asc|desc`. API마다 허용하는 필드만. 그 외는 400)이다(API 25~43). 기본 정렬은 "API별 상이"인데 ②와 ⑥에는 적혀 있지 않다(D9).
- 성공 코드는 조회 200, 생성 201, 본문 없는 성공 204이다(API 21).
- 공통 오류는 400 `COMMON_VALIDATION_FAILED`(`errors[]`), 401, 403 `COMMON_FORBIDDEN`(`details.permission`), 404 `COMMON_NOT_FOUND`(`details`에 찾으려던 대상의 ID)이다(API 94~97). 아래의 "고유 오류"는 그 API에만 적힌 것이다.
- PUT은 수정할 수 있는 모든 필드를 요청 본문에 담아야 하고 하나라도 누락되면 400, 값이 없는 선택 필드는 `null`로 담는다(API 19). CLAUDE.md와 공지의 구현은 누락된 선택 필드를 null로 저장한다(D17).

### ① 내 권한 조회 (API 1636~1641)

- 요청: 없다. 요청에 `userId`를 받지 않고 인증 정보의 사용자로만 동작한다(API 14).
- 응답: `userId`, `name`, `roles[]`(`id`, `code`, `name`), `permissions[]`(보유한 역할에서 합친 `resource:action` 목록. 역할이 없으면 빈 목록).
- 고유 오류: 없다. 인증되지 않은 요청은 401이다.
- 처리: 권한이 필요 없다("인증된 모든 사용자(권한 불필요)", API 1612). 여러 역할을 가지면 권한을 합쳐서 반환한다(UC 887).
- v2: `Auth.me()`의 역할과 `List.copyOf(me.permissions())`를 그대로 담는다(V2 identity/service/AuthService.java:45-51). DB를 다시 읽지 않는다. `permissions()`가 `TreeSet`이라 권한은 문자열 순서이다.
- NEW: `CurrentUser`에 ID, 이름, `roles`(`RoleInfo`: id, code, name), `permissions()`가 이미 있다(NEW security/CurrentUser.java:30-44). 매퍼 없이 응답을 채울 수 있다.
- 명세에 없는 것: `roles[]`와 `permissions[]`의 순서.

### ② 사용자 검색 (API 1643~1652)

- 요청(Query): `roleId`(선택, uuid. 해당 역할을 가진 사용자만), `status`(선택, `UserStatus`), `keyword`(선택, 1~50자. 이름 또는 이메일), `page`, `size`, `sort`(선택. 허용 필드는 `name`, `createdAt`).
- 응답: `PageResponse<UserResponse>`. `UserResponse`는 `userId`, `name`, `email`, `roles[]`(`id`, `code`), `status`, `createdAt`이다. 비밀번호 해시 등 민감 정보는 제외한다(UC 899).
- 고유 오류: 없다.
- 처리: 조건에 일치하는 사용자가 없으면 빈 목록이다(UC 897).
- v2: 기본 정렬은 `createdAt,desc`이고 동률이면 `u.id` 순이다(V2 identity/service/UserService.java:48, 56-66). `keyword`는 이름 또는 이메일의 `LOWER ... LIKE`이고 `roleId`는 `EXISTS (SELECT 1 FROM user_role ...)`이다(V2X identity/UserMapper.xml:51-63). 정렬은 `ORDER BY ${p.orderBy}`이다(:65-70). 역할은 조회된 사용자의 ID로 한 번 더 조회해 붙인다(`rolesOf` :140-148, V2X identity/UserRoleMapper.xml:79-84). `sort=email,asc`는 400이다(`lms-api-v2\scripts\smoke.py`의 시스템 관리 시나리오 106~200줄이 확인한다).
- 명세에 없는 것: 기본 정렬과 허용하는 방향, `keyword`의 대소문자와 부분 일치 여부, 없는 `roleId`일 때의 응답(v2는 빈 목록), `roles[]`의 순서.

### ③ 사용자 계정 생성 (API 1654~1665)

- 요청(Body): `email`(필수. 이메일 형식, 255자 이하, 중복 불가), `name`(필수, 1~50자), `initialPassword`(필수. "인증 모듈의 비밀번호 정책을 따름", 저장 시 해시).
- 응답: `UserResponse`, 201.
- 고유 오류: `400 COMMON_VALIDATION_FAILED`(이메일 중복).
- 처리: 계정 레코드만 생성한다. 로그인과 회원 가입은 범위 밖이다(API 1629). `LEARNER` 역할을 같은 트랜잭션에서 자동으로 부여한다(API 1632, UC 908). 자동 부여한 `LEARNER`의 `granted_by`는 `NULL`이다(ENT 625). 요청에 `status`가 없으므로 상태는 `ACTIVE`이다(DDL 533의 기본값).
- v2: 이메일이 이미 있으면 `ApiException.validation("email", ...)`이다(V2 identity/service/UserService.java:68-75). 있는지는 `LOWER(email) = LOWER(#{email})`로 확인한다(V2X identity/UserMapper.xml:42-44). 생성은 `UserDirectory.create`가 한다(V2 identity/service/UserDirectory.java:101-114). 비밀번호는 `@NotBlank @Size(min = 8, max = 72)`이다(V2 identity/service/dto/UserCreateRequest.java:17-28).
- NEW: 필드 이름에 `password`가 들어 있으면 오류 응답의 `value`에 값을 포함하지 않는다(NEW common/error/ErrorMessages.java:28, 84-96). `initialPassword`도 해당한다.
- 명세에 없는 것: 비밀번호 정책의 내용(D15), 이메일의 대소문자를 구분하는지(D15), 이메일 중복의 사유 코드(D8).

### ④ 사용자 정보, 상태 수정 (API 1667~1677)

- 요청(Body): `name`(필수, 1~50자), `status`(필수. `ACTIVE`, `INACTIVE`).
- 응답: `UserResponse`, 200.
- 고유 오류: `400 COMMON_LAST_ADMIN_REQUIRED`(마지막 권한 관리자의 비활성화). `userId`가 없으면 404이다.
- 처리: 이메일과 비밀번호는 요청 필드에 없으므로 수정하지 않는다. 비활성화하면 그 사용자의 권한 캐시를 무효화하고, 변경은 감사 로그에 남긴다(API 1633. D12).
- v2: 대상이 없으면 `notFound`, `status`가 `INACTIVE`일 때만 `lastAdminGuard.check()`를 부른다(V2 identity/service/UserService.java:77-87).
- 명세에 없는 것: 자기 자신의 비활성화에 대한 제한(없다. `COMMON_LAST_ADMIN_REQUIRED`만 적용된다), 비활성 사용자가 가진 역할과 담당 지정의 처리(지정은 남는다, API 1536).

### ⑤ 권한 목록 (API 1679~1682)

- 요청: 없다. 페이지가 없는 배열이다.
- 응답: `PermissionResponse[]`. `id`, `code`(`resource:action`), `resource`, `action`, `description`.
- 고유 오류: 없다.
- 처리: 권한 코드는 저장하는 컬럼이 아니라 `resource`와 `action`을 조합한 값이다(ENT 616).
- v2: `ORDER BY resource, action`이다(V2X identity/PermissionMapper.xml:37-39, V2 identity/service/RoleService.java:50-56). 시드가 `description`을 넣지 않아 응답의 `description`은 null이다(V2 identity/service/DataSeeder.java:62-69).
- 명세에 없는 것: 정렬 순서(D9), `description`의 내용(D16).

### ⑥ 역할 목록 (API 1684~1691)

- 요청(Query): `keyword`(선택, 1~50자), `page`, `size`, `sort`(선택. 허용 필드는 `name`, `createdAt`).
- 응답: `PageResponse<RoleResponse>`. `RoleResponse`는 `id`, `code`, `name`, `description`, `system`, `userCount`, `permissionCount`이다.
- 고유 오류: 없다.
- v2: `keyword`는 `name` 또는 `code`의 `LOWER ... LIKE`이다(V2X identity/RoleMapper.xml:66-68). `user_count`와 `permission_count`는 서브쿼리로 센다(:62-63). 기본 정렬은 `createdAt,desc`이다(V2 identity/service/RoleService.java:42, 58-66). 목록에서는 `permissions`를 null로 두어 응답에서 생략한다(V2 identity/service/dto/RoleResponse.java:32-33의 `@JsonInclude(NON_NULL)`). 필드 이름이 `isSystem`이다(:26).
- 명세에 없는 것: `keyword`가 찾는 필드, 기본 정렬, `userCount`에 비활성 사용자를 포함하는지(v2는 `user_role`의 행 수라 포함한다).

### ⑦ 역할 상세 (API 1693~1697)

- 응답: `RoleResponse`(⑥의 필드)와 `permissions[]`(`id`, `code`).
- 고유 오류: 없다. `roleId`가 없으면 404이다.
- v2: `RoleService.get`(V2 identity/service/RoleService.java:68-72), `detail`(:152-157). 권한은 `findByRoleId`로 읽는다(V2X identity/PermissionMapper.xml:46-51).

### ⑧ 역할 생성 (API 1699~1712)

- 요청(Body): `code`(필수. `^[A-Z][A-Z0-9_]{1,49}$`. 2~50자이다. 생성 후 변경 불가), `name`(필수, 1~100자), `description`(선택, 0~255자), `permissionIds`(선택. 존재하는 권한 ID의 목록, 중복 불가).
- 응답: `RoleResponse`(⑦과 같은 필드. `permissions[]` 포함), 201.
- 고유 오류: `400 COMMON_VALIDATION_FAILED`(존재하지 않는 권한 ID), `400 COMMON_DUPLICATE_CODE`(역할 코드 중복).
- 처리: 요청에 `system`이 없으므로 생성한 역할은 `system = false`이다(DDL 546의 기본값. 6.5의 `system = true`는 기본 역할이다).
- v2: 코드가 있으면 `DUPLICATE_CODE`(V2 identity/service/RoleService.java:76-78), `permissionIds`가 null이면 빈 목록으로 다룬다(:79). 중복된 ID와 없는 ID는 `validation("permissionIds", ...)`이다(`resolve` :136-150).
- 명세에 없는 것: 코드 형식 오류의 사유 코드(D8), 권한이 하나도 없는 역할의 허용 여부(금지하는 문장이 없으므로 허용으로 판단한다).

### ⑨ 역할 수정 (API 1714~1727)

- 요청(Body): `name`(필수, 1~100자), `description`(선택, 0~255자), `permissionIds`(필수. 존재하는 권한 ID의 목록, 중복 불가. 부여 권한을 전체 교체).
- 응답: `RoleResponse`(`permissions[]` 포함), 200.
- 고유 오류: `400 COMMON_VALIDATION_FAILED`(존재하지 않는 권한 ID), `400 COMMON_SYSTEM_ROLE_PROTECTED`(`SYSTEM_ADMIN`의 13개 시스템 관리 권한 제거), `400 COMMON_LAST_ADMIN_REQUIRED`(권한 관리 권한을 가진 마지막 활성 사용자가 사라짐). `roleId`가 없으면 404이다.
- 처리: `code`는 요청 필드에 없으므로 변경할 수 없다(6.5 ①의 "코드 변경 불가"는 요청으로 발생하지 않는다). 역할의 권한 캐시를 무효화하고 변경은 다음 요청부터 반영된다(API 1633, UC 944). 감사 기록이 남는다(UC 946. D12).
- v2: `SYSTEM_ADMIN`인데 요청한 권한이 13개를 모두 포함하지 않으면 `SYSTEM_ROLE_PROTECTED`(V2 identity/service/RoleService.java:94-97). 판단 기준은 역할 코드이다. 13개를 포함한 채 다른 권한을 추가하는 것은 허용한다. 남는 권한은 매핑 일시를 유지하고 빠진 것만 삭제, 새 것만 추가한다(:102-107). 저장한 뒤 `lastAdminGuard.check()`(:108).
- 명세에 없는 것: 시스템 역할의 이름, 설명, 권한의 수정 허용 여부(삭제와 코드 변경만 금지하므로 허용으로 판단한다), 빈 `permissionIds`의 허용 여부(최소 개수가 없으므로 허용으로 판단한다).

### ⑩ 역할 삭제 (API 1729~1733)

- 응답: 204.
- 고유 오류: `400 COMMON_SYSTEM_ROLE_PROTECTED`(시스템 역할, `system = true`), `400 COMMON_ROLE_IN_USE`(배정된 사용자가 있음. 먼저 회수해야 한다). `roleId`가 없으면 404이다.
- 처리: `LEARNER`는 삭제할 수 없다(6.5 ⑤. 시스템 역할이므로 같은 오류이다).
- v2: `system`이면 `SYSTEM_ROLE_PROTECTED`(V2 identity/service/RoleService.java:115-117), `countByRoleId > 0`이면 `ROLE_IN_USE`(:118-120), `role_permission`을 삭제한 뒤 역할을 삭제한다(:121-122. 외래키 DDL 639 때문이다). `lastAdminGuard`는 부르지 않는다. 부여된 역할은 삭제할 수 없어 권한 관리자의 수가 변하지 않기 때문이다.
- 명세에 없는 것: 두 오류가 함께 해당할 때의 순서(v2는 시스템 역할을 먼저 확인한다).

### ⑪ 사용자 역할 조회 (API 1735~1738)

- 응답: `UserRoleResponse[]`. `userId`, `roleId`, `roleCode`, `roleName`, `grantedAt`, `grantedBy`(null 가능).
- 고유 오류: 없다. `userId`가 없으면 404이다(v2 `requireUser` V2 identity/service/UserRoleService.java:94-98).
- v2: `ORDER BY r.code`이다(V2X identity/UserRoleMapper.xml:73-77).

### ⑫ 사용자 역할 전체 교체 (API 1740~1750)

- 요청(Body): `roleIds`(필수. 0~50개, 존재하는 역할 ID, 중복 불가).
- 응답: `UserRoleResponse[]`(교체한 뒤의 목록), 200.
- 고유 오류: `400 COMMON_VALIDATION_FAILED`(존재하지 않는 역할), `400 COMMON_LAST_ADMIN_REQUIRED`(권한 관리 권한을 가진 마지막 활성 사용자의 역할 회수). `userId`가 없으면 404이다.
- 처리: 빈 목록이면 모든 역할을 회수한다. `LEARNER`의 회수도 허용한다(API 1606 ⑤). 역할 사이에 배타 규칙은 없다(UC 971).
- v2: 중복이면 400(V2 identity/service/UserRoleService.java:50-53), 없는 역할이면 400(:54-56), 빠진 것만 삭제(:57-59), 새 것만 추가하고 `grantedBy`는 현재 사용자(:60-67), 저장한 뒤 `lastAdminGuard.check()`(:68). 이미 가진 역할은 부여 일시와 부여자를 유지한다(D11).
- 명세에 없는 것: 비활성 사용자의 역할 교체 허용 여부(금지하는 문장이 없다).

### ⑬ 사용자 역할 회수 (API 1752~1755)

- 응답: 204.
- 고유 오류: `400 COMMON_LAST_ADMIN_REQUIRED`.
- v2: 사용자가 없으면 404, 삭제된 행이 0이면 `details` 없는 404(V2 identity/service/UserRoleService.java:72-80), 저장한 뒤 `lastAdminGuard.check()`(:79).
- 명세에 없는 것: 부여되지 않은 역할을 회수할 때의 응답과 404의 `details`(D10).

### ⑭ 사용자 목록 추출 (API 126~145, 1625)

- 요청(Query): `format`(선택. `xlsx` 기본, `csv`)과 ②와 같은 조건(`roleId`, `status`, `keyword`). 페이지는 없다(API 134~135).
- 응답: 파일. `Content-Disposition: attachment`(API 138). 비밀번호 해시는 포함하지 않는다(API 145).
- 고유 오류: `400 COMMON_VALIDATION_FAILED`(서버 상한 초과. 예: 50,000건)(API 141).
- 처리: 대량 추출은 감사 로그에 남긴다(API 144. D12).
- v2: csv만 된다. `format`이 csv가 아니면 400이다(V2 common/CsvFiles.java:31-33). 상한은 `MAX_EXPORT_ROWS = 50_000`이고 상한 + 1건을 읽어 초과를 판단한다(:21-23, V2 identity/service/UserService.java:89-102). 열은 `userId`, `email`, `name`, `status`, `roles`(역할 코드를 `;`로 연결), `createdAt`, 파일 이름은 `users`, 순서는 `created_at, id`이다(V2X identity/UserMapper.xml:77-82).
- 명세에 없는 것: 열의 구성과 순서, 파일 이름, 행의 순서.

### ⑮ 사용자 일괄 등록 (API 147~167, 1626)

- 요청(multipart): `file`(필수. xlsx 또는 csv, 최대 10MB, 최대 1,000행), `mode`(선택. `validate` 기본, `commit`)(API 151~152). 열은 `email`, `name`, `initialPassword`이다(API 153).
- 응답: `mode`, `totalRows`, `validRows`, `errorRows`, `errors[]`(`row`, `field`, `reason`), `createdCount`(commit일 때)(API 156~159). 200.
- 고유 오류: `400 COMMON_VALIDATION_FAILED`(파일 형식, 크기 오류, commit인데 오류 행이 있음)(API 162).
- 처리: validate는 저장하지 않고 검사 결과만 반환한다. commit은 오류 행이 1건이라도 있으면 전체를 롤백한다(API 166). 이메일이 중복된 행은 오류로 보고한다(API 167). 등록한 계정에도 `LEARNER`를 부여한다(API 1632, UC 983).
- v2: csv만 된다(V2 common/CsvFiles.java:73-111. 확장자 `.csv`, 10MB, 열 이름 행, 1,000행). 행마다 `UserCreateRequest`를 `validator.validate`로 검사하고(V2 identity/service/UserService.java:115-119), 파일 안의 중복(소문자로 비교하고 뒤에 나온 행이 오류, :123-124)과 기존 이메일(:125-126)을 오류로 담는다. validate이면 결과만 반환하고(:129-131), commit인데 오류가 있으면 필드를 `rows[n].field`로 한 `ApiException.validation`을 던지고(:132-135), 오류가 없으면 `userDirectory.create`를 반복한다(:136-137). `row`는 열 이름 행을 뺀 1부터의 번호이다.
- 명세에 없는 것: `row`의 기준, 파일 안에서 이메일이 중복될 때 어느 행이 오류인지, `errors[].reason`의 문장(D13).

### ⑯ 사용자-역할 부여 현황, 변경 이력 추출 (API 126~145, 1627)

- 요청(Query): `format`. "필터는 해당 목록 API와 같다"(API 135)고 하지만 대응하는 목록 API가 없다(⑪은 사용자 한 명의 역할이다).
- 응답: 파일.
- v2: 현재 부여 현황만 추출한다. 변경 이력은 저장 구조가 없다는 주석이 있다(V2 identity/service/UserRoleService.java:82-92). 열은 `userId`, `email`, `name`, `roleId`, `roleCode`, `roleName`, `grantedAt`, `grantedBy`, 파일 이름은 `user-roles`, 순서는 `u.email, r.code`이다(V2X identity/UserRoleMapper.xml:86-89).
- 명세에 없는 것: 조건, 열의 구성, "변경 이력"의 출처(D12).

## 3. 엔티티와 테이블

스키마는 NEW의 `schema-h2.sql`이 기준이다. `schema.sql`의 `USERS`도 내용이 같다. 다섯 테이블 모두 NEW에 이미 있고 엔티티 클래스도 이미 있다(`NEW identity/repository/dto/`). 매퍼와 XML은 없다.

### USERS (DDL 528~538, ENT 577~589)

| 컬럼 | 타입 | Null | 기본값 | 설명 |
|---|---|---|---|---|
| `ID` | UUID | N | - | 식별자(UUIDv7) |
| `EMAIL` | VARCHAR(255) | N | - | 로그인 이메일 |
| `PASSWORD_HASH` | VARCHAR(100) | N | - | 비밀번호 해시. API 응답에 포함하지 않는다 |
| `NAME` | VARCHAR(50) | N | - | 이름 |
| `STATUS` | VARCHAR(20) | N | `'ACTIVE'` | `ACTIVE`, `INACTIVE` |
| `CREATED_AT` | TIMESTAMP WITH TIME ZONE | N | CURRENT_TIMESTAMP | 생성 일시 |
| `UPDATED_AT` | TIMESTAMP WITH TIME ZONE | N | CURRENT_TIMESTAMP | 수정 일시 |

- 제약: `PRIMARY KEY (ID)`, `UNIQUE (EMAIL)`(DDL 536~537). 엔티티 정의서의 `CHECK(status)`(ENT 589)는 DDL에 없다. `schema-h2.sql` 전체에 CHECK가 없다.
- 테이블 이름이 `USERS`인 것은 `USER`가 예약어이기 때문으로 판단한다. API와 클래스는 `User`이다.
- `USERS`를 참조하는 다른 테이블의 외래키가 15개 있다(DDL 582~635 사이). 사용자를 삭제하는 API가 없는 것과 맞는다.

### ROLE (DDL 541~551, ENT 591~603)

| 컬럼 | 타입 | Null | 기본값 | 설명 |
|---|---|---|---|---|
| `ID` | UUID | N | - | 식별자 |
| `CODE` | VARCHAR(50) | N | - | 역할 코드(`^[A-Z][A-Z0-9_]{1,49}$`). 생성 후 변경 불가 |
| `NAME` | VARCHAR(100) | N | - | 역할 이름 |
| `DESCRIPTION` | VARCHAR(255) | Y | - | 설명 |
| `SYSTEM` | BOOLEAN | N | FALSE | 시스템 기본 역할 여부(삭제, 코드 변경 불가) |
| `CREATED_AT` | TIMESTAMP WITH TIME ZONE | N | CURRENT_TIMESTAMP | 생성 일시 |
| `UPDATED_AT` | TIMESTAMP WITH TIME ZONE | N | CURRENT_TIMESTAMP | 수정 일시 |

- 제약: `PRIMARY KEY (ID)`, `UNIQUE (CODE)`(DDL 549~550).

### PERMISSION (DDL 554~561, ENT 605~616)

| 컬럼 | 타입 | Null | 기본값 | 설명 |
|---|---|---|---|---|
| `ID` | UUID | N | - | 식별자 |
| `RESOURCE` | VARCHAR(30) | N | - | 대상 엔티티(예: `notice`) |
| `ACTION` | VARCHAR(30) | N | - | 액션(예: `publish`) |
| `DESCRIPTION` | VARCHAR(255) | Y | - | 설명 |

- 제약: `PRIMARY KEY (ID)`, `UNIQUE (RESOURCE, ACTION)`(DDL 559~560). 생성 일시 컬럼이 없다.
- 권한 코드는 `resource:action`이고 따로 저장하는 컬럼이 없다(ENT 616).

### USER_ROLE (DDL 564~570, ENT 618~627)

| 컬럼 | 타입 | Null | 기본값 | 설명 |
|---|---|---|---|---|
| `USER_ID` | UUID | N | - | 사용자 |
| `ROLE_ID` | UUID | N | - | 역할 |
| `GRANTED_AT` | TIMESTAMP WITH TIME ZONE | N | CURRENT_TIMESTAMP | 부여 일시 |
| `GRANTED_BY` | UUID | Y | - | 부여자. 사용자 생성 시 자동으로 부여한 `LEARNER`는 NULL |

- 제약: `PRIMARY KEY (USER_ID, ROLE_ID)`(DDL 569), 외래키 `USER_ID → USERS`, `ROLE_ID → ROLE`, `GRANTED_BY → USERS`(DDL 636~638).

### ROLE_PERMISSION (DDL 573~578, ENT 629~637)

| 컬럼 | 타입 | Null | 기본값 | 설명 |
|---|---|---|---|---|
| `ROLE_ID` | UUID | N | - | 역할 |
| `PERMISSION_ID` | UUID | N | - | 권한 |
| `CREATED_AT` | TIMESTAMP WITH TIME ZONE | N | CURRENT_TIMESTAMP | 매핑 일시 |

- 제약: `PRIMARY KEY (ROLE_ID, PERMISSION_ID)`(DDL 577), 외래키 `ROLE_ID → ROLE`, `PERMISSION_ID → PERMISSION`(DDL 639~640).

### 인덱스, 상태, 이력

- 다섯 테이블에는 기본키와 유일 제약 말고 인덱스가 없다. `USER_ROLE`을 `ROLE_ID`만으로 찾는 조회(역할별 사용자 수, `roleId` 조건)에 쓸 인덱스는 엔티티 정의서에도 없다. 기능에는 영향이 없다.
- 상태 enum은 `UserStatus`(`ACTIVE`, `INACTIVE`) 하나이다(API 1785, NEW identity/repository/dto/UserStatus.java:3-4). 전이는 ④로 양방향 모두 할 수 있고, 제한은 마지막 권한 관리자의 비활성화뿐이다. 역할과 권한에는 상태가 없다.
- `INACTIVE`의 효과는 넷이다. 인증할 수 없다(v2는 인증 정보를 조회할 때 `ACTIVE`가 아니면 null을 반환해 401이 된다, V2 identity/service/UserDirectory.java:117-119). 담당자로 지정할 수 없다(API 1536). 마지막 권한 관리자의 수에서 빠진다(API 1606 ④의 "활성 사용자"). v2의 로그인도 할 수 없다(V2 identity/service/AuthService.java:34-43).
- 이력 테이블은 없다. `USER_ROLE`의 `GRANTED_AT`, `GRANTED_BY`가 남는 것의 전부이고(SYS 123 "사용자에게 부여한 역할과 부여 이력"), 회수하면 행을 삭제하므로 남지 않는다. 감사 로그를 저장하는 테이블도 엔티티 정의서에 없다(이력 테이블은 ENT 383의 `SUBMISSION_HISTORY`와 ENT 559의 `NOTICE_HISTORY`뿐이다).
- `CLASS_STAFF`(DDL 243~250)는 classes의 테이블이다. 사용자의 역할을 회수해도 담당 지정은 남는다(API 1536).

### NEW의 엔티티 클래스(이미 있다)

| 클래스 | 필드와 기본값 | 근거 |
|---|---|---|
| `UserEntity` | `id = UuidV7.next()`, `email`, `passwordHash`, `name`, `status = UserStatus.ACTIVE`, `createdAt = Instant.now()`, `updatedAt = Instant.now()` | NEW identity/repository/dto/UserEntity.java:11-34 |
| `RoleEntity` | `id = UuidV7.next()`, `code`, `name`, `description`, `boolean system = false`, `createdAt`, `updatedAt` | RoleEntity.java:11-34 |
| `PermissionEntity` | `id = UuidV7.next()`, `resource`, `action`, `description` | PermissionEntity.java:10-24 |
| `UserRoleEntity` | `userId`, `roleId`, `grantedAt = Instant.now()`, `grantedBy` | UserRoleEntity.java:10-24 |
| `RolePermissionEntity` | `roleId`, `permissionId`, `createdAt = Instant.now()` | RolePermissionEntity.java:10-21 |

모두 `@Getter @Setter`의 class이다. NEW의 다른 코드가 이 클래스들을 참조하는 곳은 없다.

### v2의 스키마, 엔티티와 다른 점

| 항목 | v2 | NEW(명세) |
|---|---|---|
| 시스템 역할 컬럼 | `role.is_system`(V2 `src\main\resources\db\schema-h2.sql` 538줄, V2X identity/RoleMapper.xml:10, 16) | `ROLE.SYSTEM`(DDL 546) |
| 엔티티 이름과 패키지 | `identity.repository.entity`의 `User`, `Role`, `Permission`, `UserRole`, `RolePermission` | `identity.repository.dto`의 `~Entity` |
| 시각의 타입 | `OffsetDateTime`(V2 identity/repository/entity/User.java:31-34) | `Instant` |
| 조회 결과 클래스 | `RolePermissionRow`, `RoleSummaryRow extends Role`, `UserRoleDetailRow`(V2 identity/repository/) | 접미어 `Row`를 쓰지 않고 테이블 엔티티를 상속하지 않는다(CLAUDE.md "조회와 매퍼", "이름") |
| 컬럼 매핑 | `resultMap` | `resultType`(컬럼과 필드의 이름이 표기만 다르다. `SYSTEM` ↔ `system`도 그렇다) |
| 차수 담당자 | `class.operator_id`, `class.instructor_id`(V2 스키마 225~226줄) | `CLASS_STAFF`(DDL 243~250) |
| SQL의 표기 | 소문자 | 키워드, 테이블, 컬럼, 별칭 모두 대문자 |

미확인: `ROLE`, `SYSTEM`, `ACTION`, `RESOURCE`를 이름으로 쓴 SELECT와 INSERT를 실행해 확인하지 않았다. `CREATE TABLE`은 기존 E2E 테스트가 쓰는 스키마이고, v2가 같은 DB에서 `role`, `permission`, `resource`, `action`을 이름으로 쓰므로 문제가 없을 것으로 판단한다. v2에 없던 이름은 컬럼 `SYSTEM`뿐이다.

## 4. 업무 규칙

### 4.1 규칙과 v2의 구현 위치

| No | 규칙 | 명세 | v2의 구현 위치 |
|---|---|---|---|
| R1 | 사용자를 생성하면 `LEARNER`를 같은 트랜잭션에서 부여한다. 부여자는 NULL이다. 일괄 등록(⑮)도 같다 | API 1532, 1632, ENT 625, UC 908, 983 | `UserDirectory.create`(V2 identity/service/UserDirectory.java:101-114) |
| R2 | 이메일은 중복될 수 없다. 중복이면 400 `COMMON_VALIDATION_FAILED`이다 | API 1657, 1665, UC 909 | `UserService.create`(V2 identity/service/UserService.java:71-73), `findByEmail`(V2X identity/UserMapper.xml:42-44, `LOWER` 비교) |
| R3 | 비밀번호는 해시로 저장하고 응답과 추출에 포함하지 않는다 | API 1659, 1652, 145, ENT 583 | `UserDirectory.create`(해시), `UserResponse`에 필드가 없다 |
| R4 | 사용자 수정은 이름과 상태만 변경한다 | API 1670~1671 | `UserService.update`(:77-87). `updateRow`는 `email`, `password_hash`도 같은 값으로 다시 저장한다(V2X identity/UserMapper.xml:24-32) |
| R5 | 역할 수정, 역할 부여, 회수, 계정 비활성화로 `role:update`를 가진 활성 사용자나 `user_role:update`를 가진 활성 사용자가 0명이 되면 400 `COMMON_LAST_ADMIN_REQUIRED`이다 | API 1606 ④, 1677, 1727, 1750, 1755, UC 909, 969 | `LastAdminGuard.check`(V2 identity/service/LastAdminGuard.java:21-32). 부르는 곳은 `UserService.update`(:83-85, `INACTIVE`일 때만), `RoleService.update`(V2 identity/service/RoleService.java:108), `UserRoleService.replace`(V2 identity/service/UserRoleService.java:68), `revoke`(:79). 수는 `countActiveByPermission`이 센다(V2X identity/UserMapper.xml:88-95) |
| R6 | `system = true`인 역할은 삭제할 수 없고 코드를 변경할 수 없다. 400 `COMMON_SYSTEM_ROLE_PROTECTED` | API 1606 ①, 1732, UC 957 | `RoleService.delete`(:115-117). 코드는 수정 요청에 필드가 없다 |
| R7 | `SYSTEM_ADMIN`에서 시스템 관리 권한 13개를 뺄 수 없다. 400 `COMMON_SYSTEM_ROLE_PROTECTED` | API 1606 ②, 1726, UC 945 | `RoleService.update`(:94-97), 13개는 `PermissionCatalog.SYSTEM_ADMIN_PERMISSIONS`(V2 identity/service/PermissionCatalog.java:22-24) |
| R8 | 사용자에게 부여된 역할은 삭제할 수 없다. 400 `COMMON_ROLE_IN_USE` | API 1606 ③, 1733, UC 957 | `RoleService.delete`(:118-120) |
| R9 | `LEARNER`는 삭제할 수 없고 사용자에게서 회수하는 것은 허용한다 | API 1606 ⑤ | 따로 구현한 곳이 없다. `LEARNER`도 `system = true`로 시드되어 R6으로 충족된다(V2 identity/service/DataSeeder.java:70-89) |
| R10 | 역할 코드는 `^[A-Z][A-Z0-9_]{1,49}$`이고 유일하며 생성 후 변경할 수 없다. 중복이면 400 `COMMON_DUPLICATE_CODE` | API 1702, 1712, ENT 596, UC 933, 935 | `RoleCreateRequest`(V2 identity/service/dto/RoleCreateRequest.java:21-32), `RoleService.create`(:76-78) |
| R11 | `permissionIds`는 존재하는 권한의 ID여야 하고 중복될 수 없다. 400 `COMMON_VALIDATION_FAILED` | API 1705, 1711, 1719, 1725 | `RoleService.resolve`(:136-150) |
| R12 | 역할 수정은 부여 권한을 전체 교체한다 | API 1719 | `RoleService.update`(:102-107). 차이만 반영한다 |
| R13 | `roleIds`는 0~50개이고 존재하는 역할의 ID여야 하며 중복될 수 없다. 전체 교체이다 | API 1743, 1749 | `UserRoleReplaceRequest`(`@NotNull @Size(max = 50) List<@NotNull UUID>`), `UserRoleService.replace`(:46-70) |
| R14 | 한 사용자가 여러 역할을 가질 수 있고 역할 사이에 배타 규칙은 없다. 계정 유형도 없다 | API 1532, UC 971 | 제약이 없다 |
| R15 | 권한 판단은 가진 모든 역할의 권한의 합집합이다 | API 1532, 1540, UC 887 | NEW `CurrentUser.permissions()`(NEW security/CurrentUser.java:42-44). v2도 같다 |
| R16 | 권한은 코드로 정의하고 화면에서 추가, 삭제할 수 없다. 역할과의 매핑만 설정한다 | API 1634 | `PermissionCatalog.PERMISSIONS`(:40-58), `DataSeeder.run`(:62-69) |
| R17 | 역할과 권한의 변경은 발급된 토큰을 유지한 채 다음 요청부터 반영된다 | API 1633, UC 944, 968 | 요청마다 DB에서 읽는다(V2 security/AuthContextLoader.java:26-29, `UserDirectory.loadCurrentUser` :117-135). 캐시가 없다 |
| R18 | 모든 변경은 감사 로그(변경자, 대상, 변경 전후)에 남긴다. 대량 추출도 남긴다 | API 1633, 144, UC 946, 970 | 구현하지 않았다. 세 Service의 클래스 주석이 권한 캐시 무효화와 감사 로그를 생략했다고 밝힌다(V2 identity/service/UserService.java:42, RoleService.java:36, UserRoleService.java:28) |
| R19 | 추출은 `format`(xlsx 기본, csv), 목록과 같은 조건, 상한(예: 50,000건) 초과 시 400이다 | API 134~145 | `CsvFiles.export`(V2 common/CsvFiles.java:29-44), `UserService.export`(:89-102) |
| R20 | 가져오기는 파일 10MB, 1,000행까지, `validate`(기본)와 `commit`, commit은 오류 행이 하나라도 있으면 전체 롤백이다 | API 151~167 | `CsvFiles.read`(:73-111), `UserService.importUsers`(:104-138) |
| R21 | 담당자는 해당 역할을 가진 활성 사용자만 지정할 수 있다. 지정한 뒤 역할을 회수하면 지정은 남지만 권한이 없어 담당 기능을 수행할 수 없고 새로 지정할 수도 없다 | API 1536, 284, 660 | `UserDirectory.requireAssignable`(:87-98). 부르는 곳은 classes와 development이다(7절) |
| R22 | `SYSTEM_ADMIN`에는 업무 기능의 권한을 넣지 않는다. `SYSTEM_ADMIN`만 가진 사용자가 업무 API를 호출하면 403이다 | API 1534, 124 ⑤ | 카탈로그에 13개만 둔다(V2 identity/service/PermissionCatalog.java:66). 오류 조건으로 구현한 곳은 없다(⑨에서 업무 권한을 추가할 수 있다) |
| R23 | 비활성 사용자나 없는 사용자의 토큰으로 온 요청은 401이다 | 직접 적은 문장은 없다 | `UserDirectory.loadCurrentUser`가 null을 반환하고(:117-119) `AuthContextLoader`가 401로 변환한다. NEW도 같은 구조이다(NEW security/AuthContextLoader.java:23-29) |

R5의 세부

- 확인하는 권한은 `role:update`와 `user_role:update` 두 개이고(V2 LastAdminGuard.java:21) 각각 따로 센다. 둘 중 하나라도 0명이면 오류를 반환한다.
- 세는 SQL은 `USERS`, `USER_ROLE`, `ROLE_PERMISSION`, `PERMISSION`을 조인해 `STATUS = 'ACTIVE'`이고 그 권한을 가진 사용자를 `COUNT(DISTINCT)`로 센다(V2X identity/UserMapper.xml:88-95).
- 변경을 저장한 뒤에 같은 트랜잭션 안에서 세고, 0명이면 예외로 롤백한다(V2 LastAdminGuard.java:14-15의 주석). 그래서 "이 변경으로 0명이 되었는가"가 아니라 "변경한 뒤에 0명인가"를 확인한다. 처음부터 0명인 DB에서는 권한 관리자를 늘리지 않는 변경이 모두 오류가 된다.
- 기본 역할 가운데 두 권한을 가진 것은 `SYSTEM_ADMIN`뿐이다(API 1593). 다만 ⑧⑨로 다른 역할에도 줄 수 있으므로 역할 코드가 아니라 권한으로 세어야 한다.
- ⑩(역할 삭제)에서는 확인하지 않는다. 부여된 역할은 삭제할 수 없으므로(R8) 수가 변하지 않는다.
- ④에서 `ACTIVE`로 변경하는 경우와 이름만 수정하는 경우에는 수가 줄지 않는다. v2는 `INACTIVE`일 때만 확인한다.

### 4.2 검증의 정리

| API | 필드 | 규칙 | v2의 애너테이션 |
|---|---|---|---|
| ② | `keyword` | 1~50자 | `PageRequest.like`가 길이를 확인한다(애너테이션이 아니다) |
| ②⑥ | `page`, `size`, `sort` | 0 이상, 1~100, 허용하는 정렬 | `SortablePageRequest`, `SORTS`(V2 UserService.java:48, RoleService.java:42) |
| ③ | `email` | 필수, 이메일 형식, 255자 이하, 중복 불가 | `@NotBlank @Email @Size(max = 255)` |
| ③ | `name` | 필수, 1~50자 | `@NotBlank @Size(max = 50)` |
| ③ | `initialPassword` | 필수, 비밀번호 정책 | `@NotBlank @Size(min = 8, max = 72)` |
| ④ | `name`, `status` | 필수, 1~50자 / 필수, enum | `@NotBlank @Size(max = 50)`, `@NotNull` |
| ⑧ | `code` | 필수, 패턴 | `@NotNull @Pattern(regexp = "^[A-Z][A-Z0-9_]{1,49}$")` |
| ⑧⑨ | `name`, `description` | 필수 1~100자 / 선택 0~255자 | `@NotBlank @Size(max = 100)`, `@Size(max = 255)` |
| ⑧ | `permissionIds` | 선택, 존재, 중복 불가 | `List<@NotNull UUID>` |
| ⑨ | `permissionIds` | 필수, 존재, 중복 불가 | `@NotNull List<@NotNull UUID>` |
| ⑫ | `roleIds` | 필수, 0~50개, 존재, 중복 불가 | `@NotNull @Size(max = 50) List<@NotNull UUID>` |
| ⑮ | `file`, `mode` | 필수(xlsx 또는 csv, 10MB, 1,000행) / `validate`, `commit` | `ImportRequest`(`file`에 `@NotNull`), `CsvFiles.isCommit`(V2 common/CsvFiles.java:62-70) |

NEW에서 주의할 것

- 애너테이션 검증의 사유 코드는 제약의 이름에서 정한다(NEW common/web/GlobalExceptionHandler.java:127-144). `@Email`은 `COMMON_EMAIL`, `@Pattern`은 `COMMON_PATTERN`이 되는데 둘 다 `CommonErrorCode`에 없어서(NEW common/error/CommonErrorCode.java:22-32) 코드는 문자열로, 사유 문장은 제약의 기본 메시지로 응답한다. 명세 1.3의 사유 코드 표(API 99~110)에도 없다(D8).
- `COMMON_SIZE`의 문장은 "{max}자 이하여야 합니다."이다(NEW `messages/common.properties` 20줄). 목록의 개수(`roleIds` 50개)나 최소 길이(비밀번호 8자)에는 맞지 않는다(D8).
- 본문에서 던지는 검증 오류는 `ApiException.validation(field, value, ErrorCode reason)`이고 사유가 오류 코드 enum이어야 한다(NEW common/error/ApiException.java:98-106). 이메일 중복, 존재하지 않는 ID, 목록 안의 중복에 쓸 사유 코드가 지금은 없다(D8).
- 미확인: `List<@NotNull UUID>`처럼 목록의 원소에 붙인 제약을 위반했을 때 응답의 `field`. `fieldOf`가 경로의 앞 두 노드만 떼므로(:87-91) `roleIds[0].<list element>` 같은 모양이 될 수 있다. 실행해 확인하지 않았다.
- 공지는 제목의 앞뒤 공백을 제거하고 저장한다(NEW notice/service/NoticeService.java:112, 157). 사용자 이름과 역할 이름에 같은 처리를 할지는 명세에 없다(D20).

### 4.3 계산

- `permissions[]`(①): 가진 역할의 권한의 합집합이다. 중복 없이 반환한다.
- `PermissionResponse.code`: `resource + ":" + action`.
- `userCount`: 그 역할이 부여된 `USER_ROLE`의 행 수. `permissionCount`: 그 역할의 `ROLE_PERMISSION`의 행 수(V2X identity/RoleMapper.xml:62-63).
- 가져오기의 `totalRows = validRows + errorRows`, `createdCount`는 commit에서 생성한 계정의 수이다(V2 common/ImportResult.java:13-48).

### 4.4 동시성

이 범위에는 락에 대한 규정이 명세에 없다(잠금을 정한 것은 API 1777의 수강 처리뿐이다). v2도 락을 쓰지 않는다. NEW에서 동시 요청이 겹칠 때의 결과는 다음과 같다(코드를 읽어 판단한 것이고 실행해 확인하지 않았다).

| 상황 | 결과 |
|---|---|
| 같은 이메일로 동시에 생성(③⑮) | 둘 다 중복 확인을 통과하고 뒤의 INSERT가 `UNIQUE (EMAIL)`을 위반한다. `DataIntegrityViolationException`은 400 `COMMON_VALIDATION_FAILED`(필드 `body`, 사유 `COMMON_CONSTRAINT_VIOLATION`)가 된다(NEW common/web/GlobalExceptionHandler.java:176-180). 필드가 `email`이 아니다 |
| 같은 코드로 동시에 역할 생성(⑧) | `UNIQUE (CODE)` 위반으로 위와 같은 400이 된다. `COMMON_DUPLICATE_CODE`가 아니다 |
| 권한 관리자 두 명이 동시에 서로의 역할을 회수(⑫⑬④⑨) | 두 트랜잭션이 상대의 저장을 조회하지 못해 둘 다 R5를 통과하고 권한 관리자가 0명이 될 수 있다 |
| 역할 삭제(⑩)와 그 역할의 부여(⑫)가 동시 | 뒤에 커밋하는 쪽이 외래키(DDL 637)를 위반해 400(필드 `body`)이 된다 |
| 같은 사용자의 역할을 동시에 교체(⑫) | 같은 역할을 함께 넣으면 기본키(DDL 569)를 위반해 400(필드 `body`)이 된다 |

- 공지의 `expectedStatus` 방식(조회한 뒤 다른 요청이 상태를 변경한 경우를 저장할 때 확인하는 것)은 상태 전이에 규칙이 있을 때 쓴다. 사용자의 상태는 양방향으로 자유롭게 변경하므로 필요하지 않다고 판단한다.
- R5를 지키려면 확인 전에 정해진 행을 `SELECT ... FOR UPDATE`로 잠가 변경을 차례로 처리하는 방법이 있다. 명세에 없으므로 D5에 적었다.

### 4.5 시스템 처리와 이력

- 이 범위에는 배치나 자동 처리가 없다. 시스템 처리는 7.1~7.4의 네 가지로 한정되어 있고(API 1761) 모두 다른 모듈의 것이다.
- 시드는 명세가 "초기 시드 역할"이라고 부르는 데이터(API 1588)를 넣는 일이다. v2는 시작할 때 `DataSeeder`가 넣는다(부록 B).
- 이력은 3절에 적은 대로 `USER_ROLE`의 부여 일시와 부여자뿐이다.

## 5. v2와 현재 명세의 차이

이식할 때는 명세와 NEW의 규칙을 따른다. v2에는 16개 API가 모두 있어 누락된 API는 없다. 응답 필드의 이름이 명세와 다른 것은 `isSystem` 하나이다.

| No | 항목 | v2 | 명세, NEW의 규칙 |
|---|---|---|---|
| 1 | 권한 카탈로그 | 권한 88개. `notice:delete`가 없다. `COURSE_OPERATOR` 42개(`notice:delete`, `notice_read:create` 없음), `COURSE_INSTRUCTOR` 15개(`notice:read`, `notice_read:create` 없음), `NOTICE_MANAGER` 5개(`notice:delete` 없음)(V2 identity/service/PermissionCatalog.java:40-97) | 권한 89개, 역할별 44개, 17개, 6개(API 1564~1584, 1597~1599). 부록 C |
| 2 | 접근 범위의 판단 | "그 권한을 부여한 역할"로 범위를 정한다(`Access`, V2 security/Access.java:25-101, `CurrentUser.grants` V2 security/CurrentUser.java:55-58) | 권한은 합집합으로 확인하고, 범위는 전체 범위 역할의 보유, 담당 지정, 본인 여부로 따로 확인한다(API 1540~1552). NEW에는 `Access`와 `grants`가 없고 `{Entity}AccessChecker`가 판단한다. identity의 16개 API는 범위가 없어 v2의 identity도 `Access`를 쓰지 않는다 |
| 3 | 403과 404 | 범위 유형의 역할이 없으면 403이다(`Access.outOfScope` :99-101, `requireStaffScope` :77-81) | 권한이 있으면 범위 밖은 404, 목록은 범위 안의 데이터만 조회한다(API 1544) |
| 4 | 권한이 없을 때의 응답 | `details` 없는 `ApiException.forbidden()`(V2 security/PermissionAdvisorConfig.java:28-30) | 403 `COMMON_FORBIDDEN`과 `details.permission`(API 95, NEW security/PermissionDeniedHandler.java:19-29) |
| 5 | 오류 코드와 응답의 형식 | 접두어가 없다(`DUPLICATE_CODE`, `ROLE_IN_USE`, `SYSTEM_ROLE_PROTECTED`, `LAST_ADMIN_REQUIRED`). `details`가 없고 `errors[]`는 `{field, reason}`뿐이다. 메시지는 한국어로 고정이다(V2 common/ErrorCode.java, ErrorResponse.java) | `COMMON_` 접두어, `{code, message, details, errors[{field, value, code, reason}]}`, 메시지는 `Accept-Language`를 따른다(API 45~112) |
| 6 | 대상이 없을 때의 404 | ID가 없는 `ApiException.notFound()`(V2 identity/service/UserService.java:79) | `details`에 찾으려던 ID를 담는다(API 97, NEW common/error/ApiException.java:88-90) |
| 7 | 시스템 역할의 이름 | 컬럼 `is_system`, 응답 `isSystem`(V2 identity/service/dto/RoleResponse.java:26) | `system`(API 1691, DDL 546) |
| 8 | 담당자 | `class.operator_id`, `instructor_id` 한 명씩. `requireAssignable(userId, roleCode, field)`가 null이면 통과한다(V2 identity/service/UserDirectory.java:87-98) | `CLASS_STAFF`에 여러 명. `operatorIds`, `instructorIds` 배열이고 같은 배열 안의 중복도 오류이다(API 652~660, 711~730) |
| 9 | 시각 | `OffsetDateTime`과 서버 시간대 | `Instant`, 응답은 UTC, 서버는 시간대를 정하지 않는다(API 11, CLAUDE.md "기술 구성") |
| 10 | 정렬 | 허용 필드의 집합과 `ORDER BY ${p.orderBy}`(V2X identity/UserMapper.xml:65-70) | 허용하는 조합의 enum(`SortOption`), XML의 `<choose>`, 요청 DTO의 `@SortOptions`, 사유 코드 `COMMON_SORT_NOT_ALLOWED`(CLAUDE.md "조회와 매퍼") |
| 11 | 검증의 위치 | Controller의 `@Valid`, 애너테이션의 `message`에 한국어 문장 | Service의 `@Validated`와 `@Valid`, ID 파라미터의 `@NotNull`. 사유 문장은 메시지 파일(CLAUDE.md "검증") |
| 12 | 추출과 가져오기의 형식 | csv만 된다. `format`의 기본도 csv이고 xlsx이면 400이다(V2 common/CsvFiles.java:31-33, 73-111) | 추출은 xlsx가 기본이고 csv를 선택할 수 있다. 가져오기는 xlsx 또는 csv이다(API 134, 151) |
| 13 | ⑯의 내용 | 현재 부여 현황만 추출한다(V2 identity/service/UserRoleService.java:82-92) | "부여 현황, 변경 이력 추출"(API 1627). 변경 이력을 저장하는 구조는 엔티티 정의서에 없다 |
| 14 | 감사 로그, 권한 캐시 | 둘 다 없다(세 Service의 클래스 주석) | 모든 변경과 대량 추출을 감사 로그에 남기고 권한 캐시를 무효화한다(API 1633, 144) |
| 15 | 로그인 | `POST /auth/login`과 `@PublicApi`가 있다(V2 identity/service/AuthService.java:34-43) | 범위 밖이다(API 116, 1629). NEW에는 `@PublicApi`가 없다 |
| 16 | 다른 모듈이 사용자 정보를 읽는 방법 | 권한 선언이 없는 컴포넌트 `UserDirectory`를 주입받고 엔티티 `User`와 `UserRef`를 직접 쓴다(V2 identity/service/UserDirectory.java:35-58) | 판단은 그 모듈의 Service에 묻고 표시용 값은 조회 SQL의 조인으로 읽는다(CLAUDE.md "보조 클래스") |
| 17 | 마지막 권한 관리자 확인 | 별도의 빈 `LastAdminGuard`를 세 Service가 주입받는다 | Service가 주입받는 것은 자기 모듈의 매퍼, 다른 모듈의 Service, 자기 모듈의 `{Entity}AccessChecker`뿐이다(CLAUDE.md "보조 클래스"). D5 |
| 18 | 인증 객체의 권한 | authorities가 빈 목록이고 AOP 어드바이저가 권한을 확인한다(V2 security/AuthContextLoader.java:51, PermissionAdvisorConfig.java:21-37) | `CurrentUser.permissions()`를 authority로 담고 `@RequirePermission`은 `@PreAuthorize("hasAuthority(...)")`이다(NEW security/AuthContextLoader.java:46-65, RequirePermission.java:20-27) |
| 19 | 현재 사용자를 읽는 방법 | `Auth.me()` | `UserContextUtil.getCurrentUser()`, `getCurrentUserId()`. `me`라는 이름을 쓰지 않는다 |
| 20 | 사용자 수정의 SQL | `updateRow`가 `email`, `password_hash`까지 저장한다(V2X identity/UserMapper.xml:24-32) | 수정하는 컬럼만 저장한다(공지의 `update`는 작성자와 대상을 저장하지 않는다) |
| 21 | 매퍼와 DTO의 방식 | `Optional`, `findBy~`, 매퍼의 default 메서드(V2 identity/repository/UserMapper.java:22, 31), `resultMap`, 소문자 SQL, `@AllArgsConstructor`, `RoleRef`, `PermissionRef`, `RoleSummary`, 권한 문자열을 직접 적음 | null 반환, `select~`, default 메서드 금지, `resultType`, 대문자 SQL, setter로 채움, 권한 상수 클래스(CLAUDE.md) |
| 22 | ⑤의 `description` | 시드가 넣지 않아 null이다(V2 identity/service/DataSeeder.java:62-69) | 필드는 있다(API 1682). 내용은 명세에 없다(D16) |
| 23 | 역할의 용도 문구 | 강사 "…과제와 서술형 채점, 성적 추출", 공지 관리자 "전체 및 차수 공지 작성, 게시, 보관"(V2 PermissionCatalog.java:89-94) | 강사 "…성적 추출, 공지 조회", 공지 관리자 "전체 및 차수 공지 작성, 삭제, 게시, 보관"(API 1598~1599) |
| 24 | PUT에서 누락된 선택 필드 | null로 저장한다(⑨의 `description`) | 명세는 400(API 19), CLAUDE.md와 공지의 구현은 null로 저장한다. D17 |

## 6. 접근 제어 정리

16개 모두 데이터 접근 판단이 없다. 그래서 다음과 같이 정리된다.

- 권한 확인만 한다. 권한은 가진 모든 역할의 권한을 합쳐 판단하고 역할은 따지지 않는다(API 1540). `SYSTEM_ADMIN`이 아니어도 그 권한을 가진 역할이 있으면 통과한다.
- `{Entity}AccessChecker`를 두지 않는 것을 제안한다. 범위 밖이라는 경우가 없으므로 404는 대상이 없을 때만 난다.
- 목록(②⑥)과 추출(⑭⑯)은 조회 조건을 현재 사용자의 범위로 한정하지 않는다. 요청의 조건만 적용한다.
- 실행 순서는 권한 확인, 요청 객체 검증, 대상 조회(없으면 404), 업무 규칙 검증이다(CLAUDE.md "검증"). 권한이 없는 사용자가 올바르지 않은 본문으로 요청하면 403이다.
- 자기 자신에 대한 변경(자신의 비활성화, 자신의 역할 회수)을 따로 제한하는 규칙은 없다. `COMMON_LAST_ADMIN_REQUIRED`만 적용된다.

| No | 권한 확인(없으면 403 `COMMON_FORBIDDEN`) | 데이터 접근 판단 | 대상이 없을 때 |
|---|---|---|---|
| ① | 없다. 인증되지 않은 요청은 401 | 현재 사용자 자신의 정보만 반환한다. 요청에 `userId`를 받지 않는다 | 해당 없음 |
| ② | `user:read` | 없다(모든 사용자) | 빈 목록 |
| ③ | `user:create` | 없다 | 해당 없음 |
| ④ | `user:update` | 없다 | 404, `details.userId` |
| ⑤ | `role:read` | 없다 | 해당 없음 |
| ⑥ | `role:read` | 없다(모든 역할) | 빈 목록 |
| ⑦ | `role:read` | 없다 | 404, `details.roleId` |
| ⑧ | `role:create` | 없다 | 해당 없음 |
| ⑨ | `role:update` | 없다 | 404, `details.roleId` |
| ⑩ | `role:delete` | 없다 | 404, `details.roleId` |
| ⑪ | `user_role:read` | 없다 | 404, `details.userId` |
| ⑫ | `user_role:update` | 없다 | 404, `details.userId`. 없는 역할 ID는 400이다 |
| ⑬ | `user_role:delete` | 없다 | 사용자가 없으면 404, `details.userId`. 부여되지 않은 역할은 D10 |
| ⑭ | `user:export` | 없다 | 해당 없음 |
| ⑮ | `user:import` | 없다 | 해당 없음 |
| ⑯ | `user_role:export` | 없다 | 해당 없음 |

- 404의 `details` 이름(`userId`, `roleId`)은 공지의 `noticeId`를 따른 제안이다(NEW notice/common/NoticeExceptions.java:19-21).
- ②~⑬의 13개 권한은 기본 역할 가운데 `SYSTEM_ADMIN`만 가진다(API 1593, 1629). `user:export`, `user:import`, `user_role:export`도 그 13개에 들어 있다.
- 권한 확인과 검증에 관한 명세의 테스트 항목은 넷이 이 범위에 해당한다(API 124). ⑤ `SYSTEM_ADMIN`만 가진 사용자의 업무 API 호출은 403이다. ⑥ 여러 역할의 권한은 합집합이고 일부 역할을 회수하면 그 권한만 사라진다. 담당자를 지정할 때 해당 역할이 없는 사용자는 오류이다. ⑨ 사용자를 새로 생성하면 `LEARNER`가 자동으로 부여된다. ⑧(권한 선언이 누락되면 아키텍처 테스트가 실패)은 CLAUDE.md의 "규칙 준수는 테스트하지 않는다"와 충돌한다(D2).

다른 모듈이 identity의 Service를 부를 때의 권한(D3)

- 명세는 다른 Service를 부를 때도 불리는 Service가 현재 사용자 기준으로 권한을 확인하고 검사를 면제하는 경로를 두지 않는다고 한다(API 119). 권한 선언은 "`@RequirePermission` 또는 공개" 중 하나이다(API 121).
- 담당자를 지정하는 사용자는 `COURSE_MANAGER`(`class:create`, `class:assign`)와 `COURSE_DEV_MANAGER`(`dev_project:assign`)이고 `user:read`나 `user_role:read`가 없다(API 1595~1596). identity의 판단 메서드에 `user:read`를 요구하면 담당자를 지정하는 요청이 모두 403이 된다.

## 7. 다른 모듈과의 관계

### (a) 이 범위가 다른 모듈에 묻거나 시키는 것

- 업무 모듈에 묻거나 시키는 것은 없다. v2의 identity가 import하는 다른 패키지는 `common`과 `security`뿐이다.
- 역할을 회수하거나 계정을 비활성화할 때 담당 지정(`CLASS_STAFF`, `course_developer_id`, `reviewer_id`)을 정리하지 않는다. 지정은 남는다(API 1536).
- `security`에서 쓰는 것: 현재 사용자(v2 `Auth.me()`, NEW `UserContextUtil`. ①의 응답과 ⑫의 `grantedBy`), `@RequirePermission`, `Roles`, `JwtService`(로그인의 토큰 발급), `PasswordEncoder` 빈(NEW security/SecurityConfig.java:55-58에 정의되어 있다).
- `common`에서 쓰는 것: `ApiException`, 페이지와 정렬, `UuidV7`, 그리고 v2의 `CsvFiles`, `ImportRequest`, `ImportResult`, `ExportRequest`(NEW에는 없다. D13).

### (b) 다른 모듈이 이 범위에 묻거나 시키는 것

V2 전체에서 identity의 클래스를 참조하는 곳을 검색한 결과이다. 참조하는 클래스는 `UserDirectory`와 엔티티 `User`뿐이다.

| 부르는 쪽 | v2의 위치 | 무엇을 | NEW에서의 방식 |
|---|---|---|---|
| security(인증) | `AuthContextLoader`(V2 security/AuthContextLoader.java:26, 29) → `UserDirectory.loadCurrentUser`(V2 identity/service/UserDirectory.java:117-135) | 토큰의 사용자 ID로 사용자, 역할, 역할별 권한을 읽는다. `ACTIVE`가 아니면 null | `UserContextUtil.loadCurrentUser`가 빈 구현이다. D1, 부록 D |
| classes(차수 개설 ③, 담당자 지정 ⑦) | `ClassService`(V2 classes/service/ClassService.java:112-113, 219-220) → `requireAssignable(…, Roles.COURSE_OPERATOR, "operatorId")`, `(…, Roles.COURSE_INSTRUCTOR, "instructorId")` | 그 역할을 가진 활성 사용자인가 | identity의 Service에 판단을 묻는다(boolean). 오류는 묻는 쪽이 던진다. D3 |
| classes(담당자와 수강생의 표시) | `ClassService`(:224-225 `ref`, :338 `byIds`), `ClassAssigneesResponse`(V2 classes/service/dto/ClassAssigneesResponse.java:5, 19, 21. 응답의 타입이 `UserDirectory.UserRef`이다), `EnrollmentService`(V2 classes/service/EnrollmentService.java:265 `byIds`), 조인은 V2X classes/EnrollmentMapper.xml:166, 171, 178 | 이름과 이메일 | 조회 SQL에서 `USERS`를 조인한다 |
| development(개발자, 검수자 지정 ⑤) | `DevProjectService`(V2 development/service/DevProjectService.java:183-184) → `requireAssignable(…, Roles.COURSE_DEVELOPER, "courseDeveloperId")`, `(…, Roles.COURSE_DEV_MANAGER, "reviewerId")` | 그 역할을 가진 활성 사용자인가 | 위와 같다. D3 |
| development(담당자의 표시) | `DevProjectService`(:95, 304 `byIds`) | 이름 | 조인 |
| learning | `ExamAttemptService`(V2 learning/service/ExamAttemptService.java:300 `name`), `SubmissionService`(V2 learning/service/SubmissionService.java:130, 138), 조인은 V2X learning/ExamAnswerMapper.xml:86, ExamAttemptMapper.xml:83, LessonProgressMapper.xml:90, SubmissionMapper.xml:89 | 이름(검색어로도 쓴다. `u.name`) | 조인 |
| notice | `NoticeService`(V2 notice/service/NoticeService.java:219 `byIds`) | 변경 이력의 수정자 이름 | 이미 조인이다(NEWX notice/NoticeMapper.xml:163) |
| survey | 참조하는 곳이 없다 | - | - |

- 판단을 묻는 곳은 classes와 development 둘뿐이다. `Roles.`을 security와 identity 밖에서 쓰는 곳도 이 둘뿐이다.
- 모든 모듈이 `security`의 `Roles`, `CurrentUser`, `UserContextUtil`, `@RequirePermission`을 쓴다. `Roles`의 상수 9개는 NEW에 이미 있다(NEW security/Roles.java:6-14).
- 데이터로는 `USERS`를 참조하는 외래키가 15개 있다. 다른 모듈의 E2E 테스트와 매퍼 테스트는 `USERS`의 행이 필요하다. 지금의 공지 테스트는 직접 INSERT한다(NEWT notice/NoticeE2ETest.java:185-188).
- 시드(권한 89개와 기본 역할 9개)는 모든 모듈의 권한 확인이 실제 토큰으로 동작하기 위한 전제이다.

### (c) 순환 의존

- v2는 `security`와 `identity`가 패키지 순환이다. `AuthContextLoader`가 `identity.service.UserDirectory`를 주입받고, identity는 `security`의 `Auth`, `CurrentUser`, `RequirePermission`, `Roles`를 쓴다.
- NEW는 `UserContextUtil.loadCurrentUser`를 static 빈 구현으로 두어 이 순환을 끊어 둔 상태이다. 구현하면서 `security`가 identity의 클래스를 직접 쓰면 순환이 다시 생긴다(D1).
- identity와 업무 모듈 사이에는 순환이 없다. identity는 업무 모듈을 모른다. 다만 권한 카탈로그가 다른 모듈의 권한 상수(`NoticePermissions` 등)를 참조하면 identity가 모든 모듈에 의존하게 되고, classes와 development는 identity에 판단을 물으므로 순환이 된다. 카탈로그는 identity 안에 문자열로 두는 것을 제안한다(D16).

## 8. 목표 구조 제안

이 절은 모두 제안이다. CLAUDE.md의 규칙과 공지 모듈의 방식을 적용했고, 그대로 적용하기 어려운 곳은 8.7에 모았다.

### 8.1 패키지와 클래스

```
com.example.lms
├─ security                  (있다) UserContextUtil, AuthContextLoader, CurrentUser, JwtService, SecurityConfig,
│                                   RequirePermission, PermissionChecker, PermissionDeniedHandler, MethodSecurityConfig, Roles
│                            (추가) 인증 정보를 읽는 인터페이스(D1), 권한이 필요 없는 공개 메서드의 표시(D2)
└─ identity
    ├─ common
    │   ├─ UserPermissions        READ, CREATE, UPDATE, EXPORT, IMPORT          ("user:read" ...)
    │   ├─ RolePermissions        READ, CREATE, UPDATE, DELETE                  ("role:read" ...)
    │   ├─ UserRolePermissions    READ, UPDATE, DELETE, EXPORT                  ("user_role:read" ...)
    │   ├─ UserExceptions         (static) notFound(userId), lastAdminRequired() ...
    │   ├─ RoleExceptions         (static) notFound(roleId), duplicateCode(code), systemRoleProtected(), inUse() ...
    │   └─ PermissionCatalog      (static) 권한 89개와 기본 역할 9개의 정의. 시드와 R7이 함께 쓴다
    ├─ rest
    │   ├─ AuthController         /auth
    │   ├─ UserController         /users/**
    │   ├─ RoleController         /roles/**
    │   ├─ PermissionController   /permissions
    │   └─ UserRoleController     /user-roles/export
    ├─ service
    │   ├─ AuthService            ①
    │   ├─ UserService            ②③④⑭⑮, ⑪⑫⑬⑯, 다른 모듈이 묻는 판단
    │   ├─ RoleService            ⑥⑦⑧⑨⑩, ⑤
    │   ├─ 시드(ApplicationRunner)와 인증 정보를 읽는 구현(D1, D16). Service가 아닌 컴포넌트이다
    │   └─ dto                    8.6
    └─ repository
        ├─ UserMapper             USERS, USER_ROLE
        ├─ RoleMapper             ROLE, ROLE_PERMISSION, PERMISSION
        └─ dto                    (있다) UserEntity, RoleEntity, PermissionEntity, UserRoleEntity, RolePermissionEntity, UserStatus
                                  (추가) UserQueryCriteria, RoleQueryCriteria, 조회 결과(8.5)

resources/mapper/identity     UserMapper.xml, RoleMapper.xml
```

- `{Entity}AccessChecker`는 두지 않는다. 데이터 접근 판단이 없다(6절).
- 오류 코드 enum과 메시지 파일은 새로 두지 않는 것을 제안한다. 이 범위의 고유 오류 코드 네 개는 `COMMON_` 접두어이고(API 78~81) `CommonErrorCode`와 두 언어의 메시지에 이미 있다(NEW common/error/CommonErrorCode.java:9, 12-14, `messages/common.properties` 4~7줄, `common_en.properties` 4~7줄). 명세의 접두어 목록에 사용자나 역할의 접두어도 없다(API 67). 새 사유 코드를 정하면 달라진다(D8).
- 권한 상수는 공지의 `NoticePermissions`, 차수의 `ClassPermissions`처럼 `{Entity}Permissions`로 세 클래스를 제안한다. 하나(`IdentityPermissions`)로 묶는 방법도 있다. 공지는 `notice_read:create`를 `NoticePermissions.MARK_READ`에 함께 두었다(NEW notice/common/NoticePermissions.java).
- 예외는 `UserExceptions`와 `RoleExceptions`(static)가 생성하고 Service의 본문이 던진다. Service에서 `new ApiException`을 직접 쓰지 않는다. 모양은 공지와 같다(NEW notice/common/NoticeExceptions.java:19-46). 대상이 없으면 `ApiException.notFound("userId", userId)`, 고유 오류는 `new ApiException(CommonErrorCode.COMMON_ROLE_IN_USE)`처럼 생성한다(생성자는 NEW common/error/ApiException.java:33-35, 400이다).

### 8.2 Service의 분할

API의 묶음은 경로로 다섯(`/auth`, `/users`, `/roles`, `/permissions`, `/user-roles`), 권한의 리소스로 셋(`user`, `role`, `user_role`)이다. 두 안이 있다.

안 A(제안). Service 셋. 사용자의 역할(⑪⑫⑬⑯)을 `UserService`가 맡는다.

- 근거는 공지의 `searchHistories`이다. `/notices/{noticeId}/notice-histories`처럼 주 대상의 아래에 있는 목록은 그 Service가 맡고 이름에 "그 밖의 대상"을 적는다(NEW notice/service/NoticeService.java:289-306, notice/rest/NoticeController.java:119).
- ⑪⑫⑬의 경로가 `/users/{userId}/user-roles`이므로 Controller는 규칙대로 `UserController`이다. Service도 `UserService`이면 Controller와 Service의 메서드 이름이 같고(`searchRoles`, `replaceRoles`, `revokeRole`) 주 대상을 이름에 넣지 않는다는 규칙도 지켜진다.
- R5(마지막 권한 관리자)의 확인이 `UserService`와 `RoleService` 두 곳에만 필요하다.
- 부담은 `UserService`의 공개 메서드가 10개가 되는 것이다(`NoticeService`는 8개이다).

안 B. Service 넷. v2처럼 `UserRoleService`를 따로 둔다(⑪⑫⑬⑯).

- 권한의 리소스와 Service가 일대일이다.
- `UserController`가 ⑪⑫⑬에서 `UserRoleService`를 부른다. 공지의 읽음 처리(`NoticeController.markRead` → `PublishedNoticeService.markRead`, NEW notice/rest/NoticeController.java:128)와 같은 모양이다.
- 이름이 충돌한다. `UserRoleService`의 주 대상은 사용자의 역할이므로 규칙대로면 `search(userId)`인데, `UserController`에는 사용자 검색 `search(request)`가 이미 있다. "Controller와 Service의 메서드 이름을 같게", "주 대상은 이름에 넣지 않는다", "Controller는 경로를 따른다" 가운데 하나를 어겨야 한다.
- R5의 확인이 세 Service에 필요하다.

어느 안이든 ①은 `AuthService`, ⑤는 `RoleService`에 두는 것을 제안한다. ⑤의 권한이 `role:read`이고 유스케이스도 UC-S04 "역할, 권한 조회"로 함께 묶여 있다. 권한을 변경하는 API가 없어 `PermissionService`를 따로 두면 메서드가 하나뿐이다.

### 8.3 Controller의 분할

Controller는 경로를 따른다(CLAUDE.md "Controller와 Service"). 다섯이 된다. v2는 셋이었다(`/permissions`가 `RoleController`에, `/user-roles/export`가 `UserController`에 있었다).

| Controller | 경로 | 메서드 → Service(안 A) |
|---|---|---|
| `AuthController` | `GET /auth/context` | `getContext` → `AuthService.getContext` |
| `UserController` | `GET /users`, `POST /users`, `PUT /users/{userId}`, `GET /users/export`, `POST /users/import`, `GET /users/{userId}/user-roles`, `PUT /users/{userId}/user-roles`, `DELETE /users/{userId}/user-roles/{roleId}` | `search`, `create`, `update`, `export`, `importFile`, `searchRoles`, `replaceRoles`, `revokeRole` → `UserService` |
| `RoleController` | `GET /roles`, `GET /roles/{roleId}`, `POST /roles`, `PUT /roles/{roleId}`, `DELETE /roles/{roleId}` | `search`, `get`, `create`, `update`, `delete` → `RoleService` |
| `PermissionController` | `GET /permissions` | `searchPermissions` → `RoleService.searchPermissions` |
| `UserRoleController` | `GET /user-roles/export` | `exportRoles` → `UserService.exportRoles` |

- 클래스에는 `@Tag`와 `@RequestMapping("/api/v1")`을 붙이고 메서드에 전체 경로를 적는다(NEW notice/rest/NoticeController.java:43-46).
- Controller의 파라미터는 경로의 ID와 요청 객체 하나이고 `@Valid`를 붙이지 않는다. Query는 요청 객체로 받는다(`search(NoticeSearchRequest request)`, :57).
- 공통 오류(400, 401, 403, 경로에 `{`가 있으면 404)는 `CommonErrorResponsesCustomizer`가 문서에 넣는다(NEW common/web/CommonErrorResponsesCustomizer.java:42-55). Controller에는 고유 오류만 적는다.
- 태그를 `OpenApiConfig`에 추가하면 `NoticeApiDocsTest`가 실패한다. 태그가 정확히 둘이라고 검증하기 때문이다(NEWT notice/rest/NoticeApiDocsTest.java:111, NEW common/web/OpenApiConfig.java:34-52, 61-63). D19.
- `import`는 자바의 예약어라 메서드 이름으로 쓸 수 없다. `importFile`은 임의로 정한 이름이다. v2는 `importUsers`였다. 가져오기가 있는 다른 모듈과 함께 정해야 한다(D13).

### 8.4 Service의 공개 메서드(안 A)

클래스에는 `@Service @Validated @RequiredArgsConstructor @Transactional`을 붙이고 조회에는 `@Transactional(readOnly = true)`를 붙인다(NEW notice/service/NoticeService.java:42-45, 51-53). 요청 객체에는 `@Valid`, ID 파라미터에는 `@NotNull`을 붙인다.

| Service | 메서드 | 권한 | API |
|---|---|---|---|
| `AuthService` | `AuthContextResponse getContext()` | 없다(D2) | ① |
| `UserService` | `PageResponse<UserResponse> search(@Valid UserSearchRequest request)` | `UserPermissions.READ` | ② |
| | `UserResponse create(@Valid UserCreateRequest request)` | `UserPermissions.CREATE` | ③ |
| | `UserResponse update(@NotNull UUID userId, @Valid UserUpdateRequest request)` | `UserPermissions.UPDATE` | ④ |
| | `export(@Valid UserExportRequest request)` | `UserPermissions.EXPORT` | ⑭ |
| | `importFile(@Valid UserImportRequest request)` | `UserPermissions.IMPORT` | ⑮ |
| | `List<UserRoleResponse> searchRoles(@NotNull UUID userId)` | `UserRolePermissions.READ` | ⑪ |
| | `List<UserRoleResponse> replaceRoles(@NotNull UUID userId, @Valid UserRoleReplaceRequest request)` | `UserRolePermissions.UPDATE` | ⑫ |
| | `void revokeRole(@NotNull UUID userId, @NotNull UUID roleId)` | `UserRolePermissions.DELETE` | ⑬ |
| | `exportRoles(@Valid UserRoleExportRequest request)` | `UserRolePermissions.EXPORT` | ⑯ |
| | `boolean isAssignable(@NotNull UUID userId, @NotNull String roleCode)` | 없다(D3) | 다른 모듈이 묻는다 |
| `RoleService` | `PageResponse<RoleResponse> search(@Valid RoleSearchRequest request)` | `RolePermissions.READ` | ⑥ |
| | `RoleResponse get(@NotNull UUID roleId)` | `RolePermissions.READ` | ⑦ |
| | `RoleResponse create(@Valid RoleCreateRequest request)` | `RolePermissions.CREATE` | ⑧ |
| | `RoleResponse update(@NotNull UUID roleId, @Valid RoleUpdateRequest request)` | `RolePermissions.UPDATE` | ⑨ |
| | `void delete(@NotNull UUID roleId)` | `RolePermissions.DELETE` | ⑩ |
| | `List<PermissionResponse> searchPermissions()` | `RolePermissions.READ` | ⑤ |

- 본문의 단계는 공지와 같게 쓴다. `//1. 조회 및 접근 제어`, `//2. 요청 검증`, `//3. 수정`, `//4. 응답 생성 및 반환`(NEW notice/service/NoticeService.java:123-154). 이 범위에는 접근 제어가 없으므로 1단계는 대상의 조회이다.
- private 메서드의 이름은 `findUserOrThrow(userId)`, `findRoleOrThrow(roleId)`, `toResponse(user, roles)`, `toRoleResponse(userRole)`, `createQueryCriteria(request)`, `checkLastAdmin()`을 제안한다.
- 같은 클래스의 공개 메서드끼리 부르지 않는다. ⑮가 ③의 생성 로직을 쓰려면 private 메서드(`insert(email, name, rawPassword)`)로 빼서 함께 쓴다.
- 추출 메서드의 반환 타입은 D13에서 정한다. v2는 `ResponseEntity<byte[]>`를 Service가 반환했다.
- `isAssignable`은 "그 역할을 가진 활성 사용자인가"만 답한다. 없는 사용자, 비활성 사용자, 그 역할이 없는 사용자는 모두 false이다. 응답은 묻는 쪽이 던진다(`ClassService.isOperator`와 같은 방식, NEW classes/service/ClassService.java:30-38).

### 8.5 매퍼

공지는 Service의 묶음마다 매퍼를 하나 두고 매퍼 하나가 여러 테이블을 다룬다(`NoticeMapper`가 `NOTICE`와 `NOTICE_HISTORY`, `PublishedNoticeMapper`가 `NOTICE_READ`). 같은 방식으로 둘을 제안한다. v2처럼 테이블마다 다섯을 두는 방법도 있다(D6). 한 Service가 자기 모듈의 매퍼를 둘 주입받으면 `userMapper`, `roleMapper`로 구분해 쓴다(CLAUDE.md "이름").

`UserMapper`(`USERS`, `USER_ROLE`)

| 메서드 | 내용 | 쓰는 곳 |
|---|---|---|
| `insert(UserEntity user)` | 계정 저장 | ③⑮, 시드 |
| `update(UserEntity user)` | `NAME`, `STATUS`, `UPDATED_AT`만 저장 | ④ |
| `selectById(UUID userId)` | 없으면 null | ④⑪⑫⑬, 인증 |
| `selectByEmail(String email)` | 없으면 null | ③⑮, 로그인 |
| `selectList(UserQueryCriteria criteria)`, `selectCount(UserQueryCriteria criteria)` | 조건, 정렬, 페이지 | ②⑭ |
| `insertRole(UserRoleEntity userRole)` | 역할 부여 | ③⑫⑮, 시드 |
| `deleteRole(UUID userId, UUID roleId)` | 역할 회수. 삭제된 행의 수를 반환 | ⑫⑬ |
| `selectRolesByUserId(UUID userId)` | `ROLE`을 조인해 역할 코드와 이름을 함께 읽는다 | ⑪⑫ |
| `selectRolesByUserIds(List<UUID> userIds)` | 목록에 붙일 역할 | ②⑭ |
| `selectRoleList(...)` | 전체 부여 현황 | ⑯ |
| `selectRolePermissionsByUserId(UUID userId)` | 사용자의 역할과 역할별 권한 | 인증(D1) |
| `selectActiveCountByPermission(String resource, String action)` | 그 권한을 가진 활성 사용자의 수 | R5 |
| `existsActiveWithRole(UUID userId, String roleCode)` | 그 역할을 가진 활성 사용자인가 | `isAssignable` |

`RoleMapper`(`ROLE`, `ROLE_PERMISSION`, `PERMISSION`)

| 메서드 | 내용 | 쓰는 곳 |
|---|---|---|
| `insert(RoleEntity role)` | 역할 저장 | ⑧, 시드 |
| `update(RoleEntity role)` | `NAME`, `DESCRIPTION`, `UPDATED_AT`만 저장. `CODE`와 `SYSTEM`은 저장하지 않는다 | ⑨ |
| `delete(UUID roleId)` | 역할 삭제 | ⑩ |
| `selectById(UUID roleId)` | 사용자 수와 권한 수를 함께 읽는다 | ⑦⑨⑩ |
| `selectByCode(String code)` | 없으면 null | ⑧의 중복, `LEARNER` 찾기 |
| `selectListByIds(List<UUID> roleIds)` | 존재 확인 | ⑫ |
| `selectList(RoleQueryCriteria criteria)`, `selectCount(RoleQueryCriteria criteria)` | 조건, 정렬, 페이지, 사용자 수와 권한 수 | ⑥ |
| `insertPermission(PermissionEntity permission)` | 권한 저장 | 시드 |
| `selectPermissionList()` | 모든 권한 | ⑤, ⑧⑨의 존재 확인 |
| `selectPermissionsByRoleId(UUID roleId)` | 역할의 권한 | ⑦⑧⑨ |
| `insertRolePermission(RolePermissionEntity rolePermission)` | 매핑 저장 | ⑧⑨, 시드 |
| `deleteRolePermission(UUID roleId, UUID permissionId)` | 매핑 하나 삭제 | ⑨ |
| `deleteRolePermissionsByRoleId(UUID roleId)` | 역할의 매핑 모두 삭제 | ⑩ |

- 이름은 SQL의 동사로 시작하고 그 밖의 대상을 적는다(`selectHistoriesByNoticeId`와 같은 방식). `exists~`는 `ClassMapper.existsStaff`의 예를 따랐다(NEWX classes/ClassMapper.xml:5-7).
- 매퍼의 메서드는 XML의 SQL 하나와 일대일이고 default 메서드를 두지 않는다. `UPDATED_AT`을 넣는 일은 Service의 private 메서드가 한다.
- 정렬은 XML의 `<choose>`로 처리하고 동률일 때의 순서로 ID를 붙인다(NEWX notice/NoticeMapper.xml:111-116). 검색어는 `<bind>`로 `'%' + keyword.trim().toLowerCase() + '%'`를 생성해 `LOWER(...) LIKE`로 찾는다(:84-87).
- 조회 조건은 `UserQueryCriteria`(`roleId`, `status`, `keyword`, `page`), `RoleQueryCriteria`(`keyword`, `page`)이다. 건수 조회는 같은 객체를 받고 `page`를 쓰지 않는다. 현재 사용자의 범위로 한정하는 필드는 없다.
- 조인으로 읽는 표시용 값(역할 코드와 이름, 사용자 수와 권한 수)을 어디에 담을지는 두 가지 예가 있다. 테이블 엔티티에 필드를 더하는 방법(`NoticeHistoryEntity.editorName`)과 조회 전용 결과를 따로 두는 방법(`PublishedNoticeEntity`. 테이블 엔티티를 상속하지 않는다)이다. `UserRoleEntity`에 `roleCode`, `roleName`을, `RoleEntity`에 `userCount`, `permissionCount`를 더하는 쪽이 클래스가 적다. 인증에 쓰는 조회 결과(역할 ID, 코드, 이름, `resource`, `action`)는 테이블 엔티티 `RolePermissionEntity`와 이름이 겹치지 않게 따로 둔다(예: `UserRolePermissionEntity`).
- 인증에 쓰는 조회는 권한이 하나도 없는 역할도 조회되어야 한다. `CurrentUser.hasRole`이 `permissionsByRole`의 키로 판단하기 때문이다(NEW security/CurrentUser.java:50-52). v2는 `role_permission`과 `permission`을 LEFT JOIN한다(V2X identity/UserRoleMapper.xml:55-63).

### 8.6 요청과 응답 DTO, 정렬

| 클래스 | 필드 |
|---|---|
| `AuthContextResponse` | `userId`, `name`, `roles[]`(`id`, `code`, `name`), `permissions[]` |
| `UserSearchRequest` | `roleId`, `status`, `keyword`(`@Size(max = 50)`), `page`(`@Min(0)`, 기본 0), `size`(`@Min(1) @Max(100)`, 기본 20), `sort`(`@SortOptions(UserSort.class)`) |
| `UserCreateRequest` | `email`(`@NotBlank @Email @Size(max = 255)`), `name`(`@NotBlank @Size(max = 50)`), `initialPassword`(`@NotBlank`와 정책, D15) |
| `UserUpdateRequest` | `name`(`@NotBlank @Size(max = 50)`), `status`(`@NotNull`) |
| `UserExportRequest` | `format`, `roleId`, `status`, `keyword` |
| `UserImportRequest` | `file`, `mode` |
| `UserResponse` | `userId`, `name`, `email`, `roles[]`(`id`, `code`), `status`, `createdAt` |
| 가져오기 결과 | `mode`, `totalRows`, `validRows`, `errorRows`, `errors[]`(`row`, `field`, `reason`), `createdCount` |
| `UserRoleReplaceRequest` | `roleIds`(`@NotNull @Size(max = 50) List<@NotNull UUID>`) |
| `UserRoleExportRequest` | `format` |
| `UserRoleResponse` | `userId`, `roleId`, `roleCode`, `roleName`, `grantedAt`, `grantedBy` |
| `RoleSearchRequest` | `keyword`, `page`, `size`, `sort`(`@SortOptions(RoleSort.class)`) |
| `RoleCreateRequest` | `code`(`@NotNull @Pattern`), `name`(`@NotBlank @Size(max = 100)`), `description`(`@Size(max = 255)`), `permissionIds`(`List<@NotNull UUID>`) |
| `RoleUpdateRequest` | `name`, `description`, `permissionIds`(`@NotNull`) |
| `RoleResponse` | `id`, `code`, `name`, `description`, `system`, `userCount`, `permissionCount`, `permissions[]`(`id`, `code`. ⑦⑧⑨에만) |
| `PermissionResponse` | `id`, `code`, `resource`, `action`, `description` |
| `UserSort`, `RoleSort` | 허용하는 조합의 enum. 필드는 `defaultSort`, `orders`(NEW notice/service/dto/NoticeSort.java) |

- 모두 class이고 `@AllArgsConstructor`를 붙이지 않는다. 응답은 Service의 private static `toResponse`가 setter로 채운다. DTO에 변환 메서드를 두지 않는다.
- 검색 요청의 모양은 `NoticeSearchRequest`를 따른다(NEW notice/service/dto/NoticeSearchRequest.java:23-61). 공지는 검색어가 공백뿐이면 조건을 적용하지 않는다.
- 불리언 필드에 `is`를 붙이지 않는다(`system`). ①의 응답 DTO는 엔티티가 아니라 화면에 필요한 묶음이므로 `{Entity}Response` 규칙에 맞는 이름이 없다. `AuthContextResponse`는 v2의 이름이다(D18).
- `roles[]`, `permissions[]`의 항목을 담을 클래스의 이름과 자리는 D18이다. 접미어 `Ref`, `Summary`는 규칙에 없다.
- 정렬의 조합은 `CREATED_AT_DESC`(기본), `CREATED_AT_ASC`, `NAME_ASC`, `NAME_DESC`를 제안한다(D9).

### 8.7 규칙을 그대로 적용하기 어려운 곳

| 규칙 | 어려운 이유 | 결정 |
|---|---|---|
| "인증에 쓰는 사용자 정보의 조회(`loadCurrentUser`)는 `UserContextUtil`에 함께 둔다" | static 메서드는 매퍼를 주입받을 수 없다. `security`가 identity의 클래스를 직접 쓰면 패키지 순환이 생긴다 | D1, 부록 D |
| "Service의 모든 공개 메서드에 `@RequirePermission`을 붙인다" | ①은 권한이 필요 없다. `isAssignable`을 묻는 사용자에게는 `user:read`가 없다. 로그인과 인증 정보의 조회는 인증 전에 불린다 | D2, D3 |
| "Controller와 Service의 메서드 이름은 같게 한다", "주 대상은 이름에 넣지 않는다", "Controller는 경로를 따른다" | 안 B에서 `UserController`의 사용자 검색과 사용자 역할 조회가 같은 이름이 된다 | D4. 안 A는 충돌이 없다 |
| "Service가 주입받는 것은 자기 모듈의 매퍼, 다른 모듈의 Service, 자기 모듈의 `{Entity}AccessChecker`뿐이다" | 비밀번호 해시에는 `PasswordEncoder` 빈, 로그인에는 `JwtService` 빈, 가져오기의 행 검증에는 `Validator` 빈과 오류 문장을 생성하는 `ErrorMessages` 빈이 필요하다. v2의 `LastAdminGuard`와 `UserDirectory`도 빈이었다 | D5, D13, D14, D15 |
| "Service에서 `new ApiException`을 직접 쓰지 않는다", "오류 코드는 `{Entity}Exceptions`만 안다" | 검증 오류를 생성하려면 사유 코드가 enum에 있어야 하는데 필요한 사유 코드가 없다. 여러 행의 오류를 한 번에 담는 공개 팩토리도 없다(NEW common/error/ApiException.java:41-46은 private이다) | D8, D13 |
| "PUT은 전체 교체이다. 누락된 선택 필드는 기본값이나 null로 저장한다" | 명세는 누락되면 400이라고 한다(API 19) | D17 |
| "응답 DTO 이름은 `{Entity}Response`", "접미어 `Row`, `Dto`, `Vo`를 붙이지 않는다" | 응답 안의 항목(`roles[]`, `permissions[]`)과 ①의 응답을 담을 클래스의 이름이 규칙에 없다 | D18 |
| "규칙 준수는 테스트하지 않는다" | 명세는 권한 선언이 누락되면 아키텍처 테스트가 실패해야 한다고 한다(API 121, 124 ⑧) | D2 |
| "API의 요청, 응답, 오류 코드를 변경하면 정의서도 함께 수정한다" | 이번 작업은 DOCS를 수정할 수 없다 | D22 |

### 8.8 테스트 클래스

CLAUDE.md "테스트"의 묶음대로 제안한다. 기능과의 대응은 9절이다.

| 묶음 | 클래스 | 내용 |
|---|---|---|
| E2E | `identity/UserE2ETest`, `identity/RoleE2ETest` | 주 정상 시나리오. 계정 생성과 `LEARNER` 부여, 역할 생성과 권한 설정, 역할 교체, ①의 조회. `@SpringBootTest`마다 H2 DB의 이름을 다르게 준다 |
| 매퍼 | `identity/repository/UserMapperTest`, `RoleMapperTest` | `@MybatisTest`. 조건, 정렬, 건수, R5의 수, 인증용 조회. 매퍼마다 모든 필드를 확인하는 테스트 하나. 설정은 NEWT notice/repository/NoticeMapperTest.java:29-36을 따른다 |
| Service | `identity/service/UserServiceTest`, `RoleServiceTest`, `AuthServiceTest` | `@SpringJUnitConfig({ServiceTestConfig.class, UserService.class})`와 `@MockitoBean` 매퍼. 403, 400, 404, 업무 규칙. 유스케이스마다 `@Nested`. 현재 사용자는 `SecurityContextHolder`에 넣고 끝난 뒤 제거한다(NEWT notice/service/NoticeServiceTest.java:73, 99-101, 1147-1158) |
| 순수 단위 | `PermissionCatalogTest` | 권한 89개, 역할 9개, 역할별 개수(부록 C), `SYSTEM_ADMIN`의 13개 |
| 공통 동작 | `identity/rest/UserErrorResponseTest`, `IdentityApiDocsTest`(이름은 임의) | Service를 `@MockitoBean`으로 대체하고 MockMvc로 고유 오류의 응답과 API 문서를 확인한다(`NoticeErrorResponseTest`, `NoticeApiDocsTest`의 방식) |

- 인증 정보의 조회(토큰 → 사용자, 역할, 권한)는 전체 컨텍스트에서만 동작한다. D1을 구현하면 E2E가 `JwtService.issue(userId)`로 발급한 토큰으로 요청해 확인할 수 있다. 지금의 E2E는 `authentication(AuthContextLoader.authenticationOf(user))`로 사용자를 직접 넣는다(NEWT notice/NoticeE2ETest.java:205).
- `ServiceTestConfig`는 `MethodSecurityConfig`와 `PermissionDeniedHandler`만 띄운다(NEWT ServiceTestConfig.java:16-17). Service가 `PasswordEncoder`를 주입받으면 테스트가 그 빈을 따로 넣어야 한다(D15).
- 새 오류 코드 enum이나 새 `CommonErrorCode`를 추가하면 `ErrorCodeTest`가 한국어와 영어 메시지를 모두 요구한다(NEWT common/error/ErrorCodeTest.java:54-86).
- NEW에는 `src/test/resources`가 없다. 전체 컨텍스트를 띄우는 테스트는 `src/main/resources/application.yml`을 그대로 쓰므로 `app.seed.enabled: true`가 적용된다(D16).

## 9. 기능 목록(테스트 대상)

유스케이스, API, 기능의 순서이다. 한 줄이 기능 하나이고 `정상`, `대안`, `예외`로 나누었다. 줄 끝의 괄호는 근거이다(R은 4절의 규칙, D는 10절의 결정). D가 붙은 줄은 결정에 따라 기대하는 결과가 달라진다. 권한이 없을 때의 403은 필요한 권한을 응답에 포함한다(`details.permission`). 형식 오류(UUID, enum의 형식)는 Controller 단계에서 나고 공통 동작 테스트가 확인하므로 넣지 않았다.

### UC-S01 내 권한 조회

① `GET /auth/context`

- 정상: 현재 사용자의 ID, 이름, 역할, 권한이 조회된다
- 대안: 여러 역할을 가진 사용자는 역할들의 권한이 중복 없이 합쳐져 조회된다(R15)
- 대안: 역할이 없는 사용자는 역할과 권한이 빈 목록으로 조회된다(API 1641)
- 대안: 권한이 하나도 없는 역할도 역할 목록에 조회된다
- 예외: 인증되지 않은 요청은 오류를 반환한다(401)

인증 정보(토큰으로 온 요청. D1을 구현한 뒤)

- 정상: 토큰의 사용자 ID로 사용자, 역할, 역할별 권한을 DB에서 읽어 현재 사용자로 삼는다
- 대안: 역할을 회수하면 같은 토큰의 다음 요청부터 그 역할의 권한이 없다(R17)
- 대안: 역할의 권한을 수정하면 같은 토큰의 다음 요청부터 반영된다(R17)
- 예외: 비활성 사용자의 토큰이면 오류를 반환한다(401)(R23)
- 예외: 없는 사용자의 토큰이면 오류를 반환한다(401)(R23)

### UC-S02 사용자 검색

② `GET /users`

- 정상: 조건을 선택하지 않으면 모든 사용자가 조회된다
- 정상: 사용자마다 가진 역할(ID, 코드)이 함께 조회된다
- 정상: 전체 건수가 함께 조회된다
- 정상: 응답에 비밀번호 해시가 없다(R3)
- 대안: 특정 역할을 가진 사용자만 조회한다
- 대안: 특정 상태의 사용자만 조회한다
- 대안: 이름이나 이메일에 검색어가 들어 있는 사용자만 조회한다(D9)
- 대안: 조건을 함께 선택하면 모두 일치하는 사용자만 조회된다
- 대안: 일치하는 사용자가 없으면 빈 목록이다(UC 897)
- 대안: 선택한 정렬(이름, 생성 일시)로 조회한다. 선택하지 않으면 기본 정렬이다(D9)
- 대안: 페이지 단위로 선택하여 조회한다. 선택하지 않으면 첫 페이지에 20건이다
- 예외: 검색어가 50자를 초과하면 오류를 반환한다(400)
- 예외: 페이지 번호가 음수이면 오류를 반환한다(400)
- 예외: 한 페이지의 건수가 1~100을 벗어나면 오류를 반환한다(400)
- 예외: 허용하지 않는 정렬(예: 이메일)이면 오류를 반환한다(400, `COMMON_SORT_NOT_ALLOWED`)
- 예외: 조회 권한(`user:read`)이 없으면 오류를 반환한다(403)

### UC-S03 사용자 계정 생성, 수정

③ `POST /users`

- 정상: 계정이 생성되고 상태는 `ACTIVE`이다
- 정상: `LEARNER` 역할이 함께 부여되고 부여자는 없다(R1)
- 정상: 비밀번호는 해시로 저장되고 응답에 없다(R3)
- 예외: 이미 있는 이메일이면 오류를 반환한다(400, 필드 `email`)(R2, D8)
- 예외: 이메일이 누락되었거나 형식이 올바르지 않거나 255자를 초과하면 오류를 반환한다(400)(D8)
- 예외: 이름이 누락되었거나 공백뿐이거나 50자를 초과하면 오류를 반환한다(400)
- 예외: 초기 비밀번호가 누락되었거나 정책에 맞지 않으면 오류를 반환한다(400). 오류 응답에 입력한 비밀번호를 포함하지 않는다(D15)
- 예외: 생성 권한(`user:create`)이 없으면 오류를 반환한다(403)

④ `PUT /users/{userId}`

- 정상: 이름과 상태가 수정되고 수정 일시가 변경된다
- 정상: 이메일, 비밀번호, 역할은 변경되지 않는다(R4)
- 대안: 비활성 사용자를 다시 활성으로 변경한다
- 대안: 다른 권한 관리자가 있으면 권한 관리자를 비활성으로 변경할 수 있다(R5)
- 예외: 비활성으로 변경하면 `role:update`를 가진 활성 사용자가 0명이 되는 경우 오류를 반환한다(400, `COMMON_LAST_ADMIN_REQUIRED`). 저장되지 않는다(R5)
- 예외: 비활성으로 변경하면 `user_role:update`를 가진 활성 사용자가 0명이 되는 경우 오류를 반환한다(400, `COMMON_LAST_ADMIN_REQUIRED`)(R5)
- 예외: 없는 사용자이면 오류를 반환한다(404, `details.userId`)
- 예외: 사용자 ID가 null이면 오류를 반환한다(400, 필드 `userId`, `COMMON_NOT_NULL`)
- 예외: 이름이 누락되었거나 50자를 초과하면 오류를 반환한다(400)
- 예외: 상태가 누락된 경우 오류를 반환한다(400)
- 예외: 수정 권한(`user:update`)이 없으면 오류를 반환한다(403)

### UC-S04 역할, 권한 조회

⑤ `GET /permissions`

- 정상: 모든 권한이 ID, 코드(`resource:action`), 리소스, 액션, 설명과 함께 조회된다
- 대안: 정해진 순서로 조회된다(D9)
- 예외: 조회 권한(`role:read`)이 없으면 오류를 반환한다(403)

⑥ `GET /roles`

- 정상: 역할 목록이 사용자 수, 권한 수와 함께 조회된다
- 정상: 전체 건수가 함께 조회된다
- 대안: 검색어가 들어 있는 역할만 조회한다(D9)
- 대안: 일치하는 역할이 없으면 빈 목록이다
- 대안: 선택한 정렬(이름, 생성 일시)로 조회한다. 선택하지 않으면 기본 정렬이다(D9)
- 대안: 페이지 단위로 선택하여 조회한다
- 예외: 검색어가 50자를 초과하면 오류를 반환한다(400)
- 예외: 페이지와 정렬이 허용 범위 밖이면 오류를 반환한다(400)
- 예외: 조회 권한(`role:read`)이 없으면 오류를 반환한다(403)

⑦ `GET /roles/{roleId}`

- 정상: 역할의 정보, 사용자 수, 권한 수와 권한 목록(ID, 코드)이 조회된다
- 대안: 권한이 없는 역할은 권한 목록이 빈 목록이다
- 예외: 없는 역할이면 오류를 반환한다(404, `details.roleId`)
- 예외: 역할 ID가 null이면 오류를 반환한다(400)
- 예외: 조회 권한(`role:read`)이 없으면 오류를 반환한다(403)

### UC-S05 역할 생성

⑧ `POST /roles`

- 정상: 역할이 생성되고 선택한 권한이 부여된다. 응답에 권한 목록이 포함된다
- 정상: 생성한 역할은 시스템 역할이 아니다(`system = false`)
- 대안: 권한 없이 생성한다(`permissionIds`가 누락되었거나 빈 목록인 경우)
- 대안: 설명 없이 생성한다
- 예외: 코드가 형식에 맞지 않으면 오류를 반환한다(400). 소문자, 숫자로 시작, 1자, 51자(R10, D8)
- 예외: 이미 있는 코드이면 오류를 반환한다(400, `COMMON_DUPLICATE_CODE`)(R10)
- 예외: 존재하지 않는 권한 ID가 있으면 오류를 반환한다(400, 필드 `permissionIds`)(R11, D8)
- 예외: 같은 권한 ID가 중복되면 오류를 반환한다(400)(R11, D8)
- 예외: 이름이 누락되었거나 100자를 초과하면 오류를 반환한다(400)
- 예외: 설명이 255자를 초과하면 오류를 반환한다(400)
- 예외: 생성 권한(`role:create`)이 없으면 오류를 반환한다(403)

### UC-S06 역할 수정, 권한 설정

⑨ `PUT /roles/{roleId}`

- 정상: 이름과 설명이 수정되고 권한이 요청의 목록으로 교체된다. 빠진 권한은 삭제되고 새 권한은 추가된다(R12)
- 정상: 코드와 시스템 역할 여부는 변경되지 않는다(R10)
- 대안: 빈 목록이면 모든 권한을 회수한다
- 대안: 시스템 역할의 이름, 설명, 권한도 수정할 수 있다(D20)
- 대안: `SYSTEM_ADMIN`에 13개를 그대로 두고 다른 권한을 추가할 수 있다(D20)
- 대안: 수정한 권한은 그 역할을 가진 사용자의 다음 요청부터 반영된다(R17)
- 예외: `SYSTEM_ADMIN`에서 시스템 관리 권한 13개 가운데 하나라도 빼면 오류를 반환한다(400, `COMMON_SYSTEM_ROLE_PROTECTED`)(R7)
- 예외: 수정으로 `role:update`나 `user_role:update`를 가진 활성 사용자가 0명이 되면 오류를 반환한다(400, `COMMON_LAST_ADMIN_REQUIRED`). 저장되지 않는다(R5)
- 예외: 존재하지 않는 권한 ID가 있으면 오류를 반환한다(400)(R11)
- 예외: 같은 권한 ID가 중복되면 오류를 반환한다(400)(R11)
- 예외: `permissionIds`가 누락된 경우 오류를 반환한다(400)
- 예외: 이름이 누락되었거나 100자를 초과하면, 설명이 255자를 초과하면 오류를 반환한다(400)
- 예외: 없는 역할이면 오류를 반환한다(404, `details.roleId`)
- 예외: 역할 ID가 null이면 오류를 반환한다(400)
- 예외: 수정 권한(`role:update`)이 없으면 오류를 반환한다(403)

### UC-S07 역할 삭제

⑩ `DELETE /roles/{roleId}`

- 정상: 부여되지 않은 역할이 삭제되고 그 역할의 권한 매핑도 삭제된다
- 예외: 시스템 역할이면 오류를 반환한다(400, `COMMON_SYSTEM_ROLE_PROTECTED`)(R6)
- 예외: `LEARNER`는 삭제할 수 없다(400, `COMMON_SYSTEM_ROLE_PROTECTED`)(R9)
- 예외: 사용자에게 부여된 역할이면 오류를 반환한다(400, `COMMON_ROLE_IN_USE`)(R8)
- 예외: 없는 역할이면 오류를 반환한다(404, `details.roleId`)
- 예외: 역할 ID가 null이면 오류를 반환한다(400)
- 예외: 삭제 권한(`role:delete`)이 없으면 오류를 반환한다(403)

### UC-S08 사용자 역할 부여, 회수

⑪ `GET /users/{userId}/user-roles`

- 정상: 사용자의 역할이 역할 코드, 이름, 부여 일시, 부여자와 함께 조회된다
- 대안: 자동으로 부여된 `LEARNER`는 부여자가 null이다(R1)
- 대안: 역할이 없는 사용자는 빈 목록이다
- 예외: 없는 사용자이면 오류를 반환한다(404, `details.userId`)
- 예외: 사용자 ID가 null이면 오류를 반환한다(400)
- 예외: 조회 권한(`user_role:read`)이 없으면 오류를 반환한다(403)

⑫ `PUT /users/{userId}/user-roles`

- 정상: 사용자의 역할이 요청의 목록으로 교체된다. 빠진 역할은 회수되고 새 역할은 부여된다(R13)
- 정상: 새로 부여한 역할의 부여자는 현재 사용자이다
- 정상: 교체한 뒤의 역할 목록이 반환된다
- 대안: 이미 가진 역할은 부여 일시와 부여자가 유지된다(D11)
- 대안: 빈 목록이면 모든 역할을 회수한다. `LEARNER`도 회수할 수 있다(R9)
- 대안: 여러 역할을 함께 부여할 수 있다(R14)
- 대안: 부여한 역할의 권한은 그 사용자의 다음 요청부터 반영된다(R17)
- 예외: 존재하지 않는 역할 ID가 있으면 오류를 반환한다(400, 필드 `roleIds`)(R13, D8)
- 예외: 같은 역할 ID가 중복되면 오류를 반환한다(400)(R13, D8)
- 예외: 50개를 초과하면 오류를 반환한다(400)(R13)
- 예외: `roleIds`가 누락된 경우 오류를 반환한다(400)
- 예외: 교체로 `role:update`나 `user_role:update`를 가진 활성 사용자가 0명이 되면 오류를 반환한다(400, `COMMON_LAST_ADMIN_REQUIRED`). 저장되지 않는다(R5)
- 예외: 없는 사용자이면 오류를 반환한다(404, `details.userId`)
- 예외: 사용자 ID가 null이면 오류를 반환한다(400)
- 예외: 수정 권한(`user_role:update`)이 없으면 오류를 반환한다(403)

⑬ `DELETE /users/{userId}/user-roles/{roleId}`

- 정상: 선택한 역할만 회수되고 다른 역할은 유지된다
- 대안: `LEARNER`를 회수할 수 있다(R9)
- 예외: 회수로 `role:update`나 `user_role:update`를 가진 활성 사용자가 0명이 되면 오류를 반환한다(400, `COMMON_LAST_ADMIN_REQUIRED`). 저장되지 않는다(R5)
- 예외: 부여되지 않은 역할이면 오류를 반환한다(D10. v2는 404)
- 예외: 없는 사용자이면 오류를 반환한다(404, `details.userId`)
- 예외: 사용자 ID나 역할 ID가 null이면 오류를 반환한다(400)
- 예외: 삭제 권한(`user_role:delete`)이 없으면 오류를 반환한다(403)

### UC-S09 사용자 추출, 일괄 등록

⑭ `GET /users/export`

- 정상: ②와 같은 조건에 일치하는 사용자 전체가 페이지 없이 파일로 반환된다
- 정상: 파일에 비밀번호 해시가 없다(R3)
- 대안: 형식을 선택하지 않으면 xlsx이고 csv를 선택할 수 있다(R19, D13)
- 대안: 특정 역할, 특정 상태, 검색어의 사용자만 추출한다
- 대안: 일치하는 사용자가 없으면 열 이름만 있는 파일이 반환된다
- 예외: 상한(50,000건)을 초과하면 오류를 반환한다(400)(R19)
- 예외: 허용하지 않는 형식이면 오류를 반환한다(400)
- 예외: 추출 권한(`user:export`)이 없으면 오류를 반환한다(403)

⑮ `POST /users/import`

- 정상: `validate`이면 파일을 검사해 전체 행 수, 유효한 행 수, 오류 행 수, 행별 오류를 반환하고 저장하지 않는다
- 정상: `mode`를 선택하지 않으면 `validate`이다
- 정상: `commit`이고 모든 행이 유효하면 계정을 생성하고 생성한 수를 반환한다
- 정상: 등록한 계정마다 `LEARNER`가 부여된다(R1)
- 대안: 오류 행은 행 번호, 필드, 사유와 함께 반환된다(D13)
- 대안: 이미 있는 이메일의 행은 오류 행이다(API 167)
- 대안: 파일 안에서 이메일이 중복된 행은 오류 행이다(D13)
- 대안: 이메일 형식, 이름의 길이, 비밀번호 정책에 맞지 않는 행은 오류 행이다
- 예외: `commit`인데 오류 행이 하나라도 있으면 오류를 반환한다(400). 한 건도 저장되지 않는다(R20)
- 예외: 파일이 누락된 경우 오류를 반환한다(400)
- 예외: xlsx나 csv가 아니면 오류를 반환한다(400)
- 예외: 파일이 10MB를 초과하면 오류를 반환한다(400)(D13)
- 예외: 1,000행을 초과하면 오류를 반환한다(400)
- 예외: 열 이름이 `email`, `name`, `initialPassword`가 아니면 오류를 반환한다(400)(D13)
- 예외: `mode`가 `validate`, `commit`이 아니면 오류를 반환한다(400)
- 예외: 가져오기 권한(`user:import`)이 없으면 오류를 반환한다(403)

⑯ `GET /user-roles/export`

- 정상: 사용자와 역할의 부여 현황(사용자, 역할, 부여 일시, 부여자)이 파일로 반환된다
- 대안: 형식을 선택하지 않으면 xlsx이고 csv를 선택할 수 있다(D13)
- 대안: 변경 이력의 추출(D12)
- 예외: 상한(50,000건)을 초과하면 오류를 반환한다(400)
- 예외: 추출 권한(`user_role:export`)이 없으면 오류를 반환한다(403)

### 유스케이스에 없는 기능

다른 모듈이 묻는 판단(`isAssignable`. D3)

- 정상: 그 역할을 가진 활성 사용자이면 true를 반환한다
- 대안: 비활성 사용자이면 false를 반환한다(R21)
- 대안: 그 역할이 없는 사용자이면 false를 반환한다(R21)
- 대안: 없는 사용자이면 false를 반환한다
- 대안: 역할을 회수한 뒤에는 false를 반환한다(R21)
- 대안: 묻는 사용자에게 `user:read`가 없어도 판단을 반환한다(D3)
- 예외: 사용자 ID나 역할 코드가 null이면 오류를 반환한다(400)

시드와 권한 카탈로그(D16)

- 정상: 역할이 하나도 없는 DB에서 시작하면 권한 89개, 기본 역할 9개(`system = true`), 역할별 권한이 저장된다
- 대안: 역할이 이미 있으면 아무것도 저장하지 않는다
- 대안: 시드를 끄면 아무것도 저장하지 않는다
- 대안: 개발용 계정이 역할과 함께 저장된다(D16)
- 정상(순수 단위): 카탈로그의 권한은 89개이고 역할별 권한은 20, 13, 10, 13, 18, 44, 17, 6, 6개이다(부록 C)
- 정상(순수 단위): 역할에 부여한 권한은 모두 권한 목록에 있다

권한 확인의 공통 동작(API 124. E2E의 시나리오로 확인할 수 있다)

- 예외: `SYSTEM_ADMIN`만 가진 사용자가 업무 API를 호출하면 오류를 반환한다(403)(R22)
- 정상: 여러 역할을 가진 사용자는 역할들의 권한을 모두 쓸 수 있고, 일부 역할을 회수하면 그 역할의 권한만 사라진다(R15)
- 정상: 새로 생성한 사용자는 `LEARNER`의 권한으로 학습자의 API를 호출할 수 있다(R1)

로그인(D14. 이식하기로 정한 경우)

- 정상: 이메일과 비밀번호가 일치하면 토큰, 토큰의 종류, 만료까지의 초를 반환한다
- 예외: 없는 이메일이면 오류를 반환한다(401)
- 예외: 비밀번호가 일치하지 않으면 오류를 반환한다(401). 없는 이메일일 때와 동일한 응답이다
- 예외: 비활성 사용자이면 오류를 반환한다(401)
- 예외: 이메일이나 비밀번호가 누락된 경우 오류를 반환한다(400)

## 10. 결정이 필요한 것

"구현을 막는다"는 정하지 않으면 그 기능을 구현할 수 없다는 뜻이다. "공통"은 다른 모듈과 함께 정해야 한다는 뜻이다. 제안은 내 판단이다.

### D1. `loadCurrentUser`의 구현 위치 (구현을 막는다)

- 지금은 null을 반환해 실제 토큰으로 온 요청이 모두 401이다. 이유와 선택지는 부록 D에 적었다.
- 제안: `security`에 인터페이스를 두고 identity가 구현한다(부록 D의 선택지 2). `security`가 identity를 모르므로 순환이 없다.
- CLAUDE.md의 "보조 클래스"와 "아직 구현하지 않은 것"의 문장을 함께 수정해야 한다.

### D2. 권한이 필요 없는 공개 메서드의 표시 (공통)

- 해당하는 것은 ①(`getContext`), 다른 모듈이 묻는 판단(D3), 로그인(D14)이다.
- CLAUDE.md는 Service의 모든 공개 메서드에 `@RequirePermission`을 붙인다고 하고, 명세는 "`@RequirePermission` 또는 공개 중 하나"를 선언한다고 한다(API 121). NEW에는 v2의 `@PublicApi`가 없다.
- 선택지: (가) 동작이 없는 표시용 애너테이션을 `security`에 둔다(v2의 방식) (나) 인증만 확인하는 메타 애너테이션을 둔다(`@PreAuthorize("isAuthenticated()")`. 로그인에는 쓸 수 없다) (다) 붙이지 않고 주석으로 밝힌다.
- 명세는 선언이 누락되면 아키텍처 테스트가 실패해야 한다고 한다(API 121, 124 ⑧). CLAUDE.md는 규칙 준수를 테스트하지 않고 나중에 별도의 수단으로 검증한다고 한다. 표시가 있어야 그 검증을 할 수 있다.
- 제안: ①과 판단 메서드에는 (나), 로그인에는 (가).

### D3. 다른 모듈이 묻는 "지정할 수 있는 사용자인가"의 권한과 모양 (구현을 막는다, 공통)

- 묻는 쪽은 classes(차수 개설, 담당자 지정)와 development(개발자, 검수자 지정)이다. 묻는 사용자에게는 `user:read`가 없다(6절).
- 권한의 선택지: (가) 권한을 요구하지 않는 공개 메서드로 둔다(D2) (나) 6.4를 변경해 `COURSE_MANAGER`와 `COURSE_DEV_MANAGER`에 `user:read`를 준다(명세 변경이고 사용자 검색까지 허용된다) (다) 묻는 모듈의 SQL이 `USERS`, `USER_ROLE`, `ROLE`을 직접 읽는다(판단은 그 모듈의 Service에 묻는다는 규칙에 어긋난다. 목록의 조회 조건을 한정하려고 `CLASS_STAFF`를 서브쿼리로 읽는 예는 있다, NEWX notice/NoticeMapper.xml:81).
- 모양의 선택지: `boolean isAssignable(userId, roleCode)`로 한 명씩 묻는다 / 여러 명을 한 번에 묻고 지정할 수 없는 ID를 반환한다.
- 응답은 묻는 쪽이 던진다(400 `COMMON_VALIDATION_FAILED`, 필드 `operatorIds` 등). "해당 역할이 없는 사용자"와 "비활성 사용자"를 구분해 응답하려면(API 284, 660. v2는 문장이 다르다) boolean 하나로는 부족하다.
- 제안: (가), 한 명씩, 구분하지 않는다.

### D4. Service와 Controller의 분할과 이름

- 8.2의 안 A(Service 셋. 제안)와 안 B(넷) 가운데 정한다.
- ⑤를 `RoleService.searchPermissions`에 둘지 `PermissionService`를 따로 둘지 정한다.
- 메서드가 하나뿐인 `PermissionController`, `UserRoleController`를 둘지 정한다. "Controller는 경로를 따른다"를 그대로 적용하면 둔다.

### D5. 마지막 권한 관리자 확인의 위치와 동시성

- 위치의 선택지: (가) Service마다 private 메서드(`checkLastAdmin()`)를 둔다. 안 A는 두 곳, 안 B는 세 곳에 같은 코드가 생긴다 (나) 수를 받아 판단만 하는 static 보조 클래스를 둔다. 매퍼는 Service가 부른다 (다) v2처럼 빈으로 둔다(주입 규칙의 예외).
- 시점: v2는 저장한 뒤에 세고 0명이면 예외로 롤백한다. 처음부터 0명인 DB에서는 권한 관리자를 늘리지 않는 변경이 모두 오류가 된다(4.1의 R5).
- 동시성: 락이 없으면 동시 요청으로 0명이 될 수 있다(4.4). 그대로 둘지, 확인 전에 정해진 행을 잠글지 정한다. 명세에는 없다.
- 제안: (가), v2의 시점, 락은 두지 않는다.

### D6. 매퍼의 분할과 조회 결과의 자리

- 매퍼 둘(8.5. 제안)과 테이블마다 다섯(v2) 가운데 정한다. 다섯이면 매퍼 테스트도 다섯이다.
- 조인으로 읽는 표시용 값을 테이블 엔티티에 더할지(`NoticeHistoryEntity.editorName`의 방식) 조회 전용 결과를 따로 둘지(`PublishedNoticeEntity`의 방식) 정한다.

### D7. 고유 오류의 `details`와 예외를 생성하는 클래스

- 명세는 네 코드의 `details`를 모두 "-"로 적었다(API 78~81). 제안은 붙이지 않는 것이다. `COMMON_DUPLICATE_CODE`에 `code`, `COMMON_ROLE_IN_USE`에 `roleId`를 담으려면 명세를 변경해야 한다.
- `COMMON_LAST_ADMIN_REQUIRED`는 사용자와 역할의 Service가 모두 던진다. `UserExceptions`와 `RoleExceptions` 가운데 어디에 둘지 정한다.

### D8. 검증의 사유 코드 (구현을 막는다, 공통)

본문에서 던지는 검증 오류는 사유가 오류 코드 enum이어야 하는데(NEW common/error/ApiException.java:98-106) 다음 경우에 쓸 코드가 `CommonErrorCode`에도 명세 1.3의 표(API 99~110)에도 없다.

| 경우 | API | 지금의 결과 |
|---|---|---|
| 이미 있는 값(이메일 중복) | ③⑮ | 쓸 사유 코드가 없다 |
| 존재하지 않는 ID(`permissionIds`, `roleIds`) | ⑧⑨⑫ | 쓸 사유 코드가 없다 |
| 목록 안의 중복 | ⑧⑨⑫ | 쓸 사유 코드가 없다 |
| 이메일 형식(`@Email`) | ③ | 코드는 문자열 `COMMON_EMAIL`, 문장은 제약의 기본 메시지 |
| 패턴(`@Pattern`) | ⑧ | 코드는 문자열 `COMMON_PATTERN`, 문장은 제약의 기본 메시지(정규식이 그대로 들어간다) |
| 목록의 개수, 최소 길이(`@Size`) | ⑫, ③의 비밀번호 | `COMMON_SIZE`의 문장이 "{max}자 이하여야 합니다."이다 |
| 해당 역할이 없는 사용자, 비활성 사용자 | classes, development | 쓸 사유 코드가 없다 |

- 선택지: (가) `CommonErrorCode`에 사유 코드를 추가하고 두 언어의 메시지와 명세 1.3의 표에 반영한다 (나) 있는 코드(`COMMON_CONSTRAINT_VIOLATION` 등)로 대신한다. 뜻이 맞지 않는다.
- 제안: (가). 이름은 정해야 한다(예: `COMMON_DUPLICATE`, `COMMON_NOT_EXISTS`, `COMMON_EMAIL`, `COMMON_PATTERN`. 임의).

### D9. 정렬과 검색

- ②⑥의 허용하는 조합과 기본 정렬. 명세는 필드(`name`, `createdAt`)만 적었다(API 1649, 1688). 다른 목록에는 기본 정렬이 적혀 있다(API 1397, 1434). 제안은 `createdAt,desc`를 기본으로 한 네 조합이고 동률이면 ID 순이다(v2의 기본과 같다).
- ⑥의 `keyword`가 찾는 필드. v2는 이름 또는 코드이다.
- ②의 `keyword`. 제안은 공지와 같게 부분 일치, 대소문자 무시, 앞뒤 공백 제거, 공백뿐이면 조건을 적용하지 않는 것이다.
- ⑤의 순서. v2는 `resource`, `action` 순이다. 6.3 표의 순서로 하려면 순서를 저장할 컬럼이 없다.
- ①의 `roles[]`, `permissions[]`와 ⑪의 순서. v2는 역할 코드 순, 권한은 문자열 순이다.
- `userCount`에 비활성 사용자를 포함하는지. v2는 포함한다.

### D10. ⑬에서 부여되지 않은 역할을 회수할 때의 응답

- 선택지: 404(v2. `details` 없음) / 204(이미 없는 상태로 판단) / 400.
- 404라면 `details`에 `userId`와 `roleId`를 함께 담을지, 역할 자체가 없는 경우도 같은 응답으로 할지 정한다.

### D11. 전체 교체에서 유지되는 항목

- ⑫에서 이미 가진 역할, ⑨에서 이미 가진 권한의 일시와 부여자. v2는 차이만 반영해 유지한다(제안). 모두 삭제하고 다시 저장하면 부여 일시와 부여자가 변경된다.

### D12. 감사 로그, 변경 이력, 권한 캐시

- 감사 로그(API 1633, 144): 저장할 테이블이 엔티티 정의서에 없다. 선택지는 생략(v2) / 로그 출력 / 테이블 추가(문서 변경)이다.
- ⑯의 "변경 이력": 회수하면 행을 삭제하므로 이력이 남지 않는다. 제안은 v2처럼 현재 부여 현황만 추출하는 것이다.
- 권한 캐시: 두지 않으면 무효화가 필요 없다(제안). 요청마다 인증 정보의 조회가 한 번 실행된다.

### D13. 추출과 가져오기의 공통 기반 (구현을 막는다, 공통)

- xlsx 라이브러리가 NEW와 V2의 `build.gradle`에 없다. 명세는 추출의 기본이 xlsx이고 가져오기도 xlsx를 받는다(API 134, 151). 라이브러리를 추가할지, csv만 지원하고 명세와의 차이를 남길지 정한다.
- NEW의 `common`에는 v2의 `CsvFiles`, `ImportRequest`, `ImportResult`, `ExportRequest`에 해당하는 것이 없다. 둘 패키지가 CLAUDE.md의 구조에 없다.
- 추출의 반환 타입. Service가 `ResponseEntity`를 반환하지 않게 하려면 파일(이름, 형식, 내용)을 담는 값과 그것을 응답으로 변환하는 곳이 필요하다.
- multipart. `MissingServletRequestPartException`과 `MaxUploadSizeExceededException`의 처리기가 NEW의 `GlobalExceptionHandler`에 없다(v2는 V2 common/GlobalExceptionHandler.java:68-73, 80-83). 처리기가 없으면 500이 된다(NEW common/web/GlobalExceptionHandler.java:187-192). `MultipartBindingAdvice`도 없다. multipart 설정은 20MB이고(NEW `application.yml` 23~24줄) 규칙은 10MB이다.
- commit에서 오류 행이 있을 때의 응답. `ApiException`의 공개 팩토리는 필드 위반 하나만 받는다. v2는 필드를 `rows[n].field`로 한 여러 위반을 담았다.
- 행의 검증. v2는 `Validator` 빈으로 행마다 요청 DTO를 검사했다. NEW에서 `Validator`와 사유 문장을 생성하는 `ErrorMessages`는 Service가 주입받을 수 있는 대상이 아니다.
- `row`의 기준(v2는 열 이름 행을 뺀 1부터), 파일 안에서 중복된 이메일의 처리(v2는 뒤에 나온 행이 오류), `errors[].reason`의 문장과 언어, 열 이름 행의 검사.
- 메서드 이름. `import`는 예약어이다.
- 추정: commit은 행마다 BCrypt 해시를 계산하므로 1,000행이면 오래 걸릴 수 있다. 측정하지 않았다.

### D14. 로그인 API

- 명세의 범위 밖이다(API 116, 1629). 그런데 NEW에는 로그인을 전제한 것이 이미 있다. `/api/v1/auth/login`의 허용(NEW security/SecurityConfig.java:43-44. 주석이 개발 편의를 위한 API라고 밝힌다), API 문서의 문장(NEW common/web/OpenApiConfig.java:54-55), `JwtService.issue`(NEW security/JwtService.java:38-44), `PasswordEncoder` 빈(NEW security/SecurityConfig.java:55-58), `app.jwt` 설정이다. Controller는 없다.
- 로그인이 없으면 화면이나 문서에서 토큰을 얻을 방법이 없다. 테스트는 `JwtService.issue`로 직접 발급할 수 있다.
- 이식한다면 정할 것: 권한 없는 공개 메서드(D2), `JwtService`와 비밀번호 확인 도구의 주입(D15), 실패의 응답(v2는 401에 전용 문장, NEW의 `COMMON_UNAUTHENTICATED`는 "인증이 필요합니다."), 요청과 응답 DTO의 이름(v2는 `LoginRequest`, `LoginResponse`).
- 이식하지 않는다면 `SecurityConfig`와 `OpenApiConfig`의 로그인에 관한 줄을 정리한다.

### D15. 비밀번호 정책, 해시 도구, 이메일의 대소문자

- 정책. 명세는 "인증 모듈의 비밀번호 정책을 따름"이라고만 한다(API 1659). v2는 8~72자이다.
- 해시 도구. `UserService`가 `PasswordEncoder` 빈을 주입받으면 주입 규칙의 예외이다. `security`에 static 보조 클래스를 두는 방법이 있다. Service 테스트의 설정에도 영향이 있다(8.8).
- 이메일. v2는 중복을 `LOWER`로 비교하고 저장은 입력한 그대로 한다. DB의 `UNIQUE (EMAIL)`은 대소문자를 구분한다. 소문자로 변환해 저장할지 정한다.

### D16. 시드와 권한 카탈로그 (공통)

- 둘지와 자리. 스키마 SQL에는 데이터가 없다. 제안은 카탈로그를 `identity.common`의 static 클래스로, 시드를 `identity.service`의 컴포넌트로 두는 것이다. 시드는 요청 밖에서 실행되어 현재 사용자가 없으므로 Service가 아니라 매퍼를 직접 쓴다.
- 내용. 명세대로 권한 89개, 역할 9개로 한다(부록 C). v2의 카탈로그를 그대로 옮기면 네 곳이 다르다.
- 카탈로그와 각 모듈의 권한 상수의 일치. 카탈로그가 상수를 참조하면 순환이 생긴다(7절). 문자열로 두고 순수 단위 테스트로 대조하는 방법이 있다.
- 개발용 계정 10개를 둘지, 기본 데이터와 개발용 계정의 스위치를 나눌지. 지금은 `app.seed.enabled`와 `app.seed.password` 둘뿐이다(NEW `application.yml` 46~49줄).
- 테스트. 전체 컨텍스트를 띄우는 테스트(`NoticeE2ETest`, `PublishedNoticeE2ETest`)의 DB에도 시드가 실행된다. 두 테스트의 사용자 이메일은 `{userId}@example.com`이라 v2의 개발용 계정과 겹치지 않는다(NEWT notice/NoticeE2ETest.java:185-188). 테스트에서 끌지 정한다.
- 운영 DB. `postgres` 프로파일은 `sql.init.mode: never`이다. 시드가 스키마가 없는 DB에서 실행되면 시작이 실패한다.
- `PERMISSION.DESCRIPTION`에 넣을 내용. v2는 넣지 않는다.

### D17. PUT에서 누락된 선택 필드

- ⑨의 `description`이 해당한다. 명세는 400이고(API 19) CLAUDE.md와 공지의 구현은 null로 저장한다(NEW notice/service/dto/NoticeUpdateRequest.java:51-52의 `endAt`).
- 제안: RULES.md의 기준 순서대로 CLAUDE.md와 공지를 따른다.

### D18. 응답 안의 항목과 응답 DTO의 이름

- `UserResponse.roles[]`(`id`, `code`), `RoleResponse.permissions[]`(`id`, `code`), ①의 `roles[]`(`id`, `code`, `name`)을 담을 클래스. 응답 클래스 안의 static 중첩 클래스로 둘지 따로 둘지, 이름을 무엇으로 할지 정한다.
- `RoleResponse.permissions`를 목록(⑥)에서 어떻게 생략할지. v2는 `@JsonInclude(NON_NULL)`이다.
- `UserResponse.roles`를 읽는 방법. 사용자 ID를 모아 같은 모듈의 매퍼로 한 번 더 조회하는 방법(v2)과 `resultMap`의 collection이 있다. CLAUDE.md는 `resultMap`을 두지 않는다고 하고, "ID를 모아 다시 읽지 않는다"는 표시용 값을 조인으로 읽으라는 문장이다. 일대다는 조인 하나로 페이지를 나눌 수 없다.
- ①의 응답 DTO의 이름.

### D19. 공용 파일의 수정 (범위 밖)

이 범위를 구현하려면 다음 파일을 수정해야 한다. 다른 에이전트의 작업과 겹칠 수 있다.

| 파일 | 수정할 내용 |
|---|---|
| NEW security/UserContextUtil.java, AuthContextLoader.java | D1. `AuthContextLoader`에는 쓰지 않는 import도 남아 있다(3~8줄, 16줄) |
| NEW security/SecurityConfig.java, common/web/OpenApiConfig.java | D14. 태그의 추가(34~52줄, 61~63줄) |
| NEWT notice/rest/NoticeApiDocsTest.java:111 | 태그가 정확히 둘이라는 검증. 태그를 추가하면 실패한다 |
| NEW common/error/CommonErrorCode.java, `messages/common.properties`, `common_en.properties` | D8 |
| NEW common/web/GlobalExceptionHandler.java, common/error/ApiException.java | D13 |
| NEW `build.gradle` | D13(xlsx) |
| NEW `application.yml` | 메시지 파일을 추가하면 `spring.messages.basename`(6줄), multipart의 크기(23~24줄), 시드의 스위치(46~49줄) |
| NEW `db/schema.sql`, `schema-h2.sql` | `USERS`의 `CHECK(status)`(ENT 589). 넣을지 정한다 |
| NEW `CLAUDE.md` | "아직 구현하지 않은 것"의 `loadCurrentUser`, "보조 클래스", "패키지 구조", "접근 제어"의 예외(D2) |

### D20. 명세에 제한이 없어 허용으로 판단한 것

금지하는 문장이 없어 허용으로 판단했다. 다르게 정하면 9절의 해당 줄이 달라진다.

- 시스템 역할의 이름, 설명, 권한의 수정(삭제와 코드 변경만 금지한다, API 1606 ①).
- `SYSTEM_ADMIN`에 업무 기능의 권한을 추가하는 것(API 1534는 넣지 않는다고만 한다).
- 권한이 하나도 없는 역할과 빈 `permissionIds`.
- 비활성 사용자의 역할 교체와 회수.
- 자기 자신의 비활성화와 역할 회수.
- ⑩에서 시스템 역할이면서 부여된 역할일 때의 오류(v2는 `COMMON_SYSTEM_ROLE_PROTECTED`).
- 사용자 이름과 역할 이름의 앞뒤 공백. 공지는 제목의 앞뒤 공백을 제거한다. 같은 처리를 할지 정한다.

### D21. 기본 역할을 찾는 방법과 없을 때

- R1의 `LEARNER`와 R7의 `SYSTEM_ADMIN`은 역할 코드로 찾는다(`Roles.LEARNER`, `Roles.SYSTEM_ADMIN`, NEW security/Roles.java:6-14).
- 시드가 실행되지 않은 DB에 `LEARNER`가 없으면 ③이 어떻게 되는지 정한다. 서버 오류로 끝낼지, 역할 없이 생성할지이다.
- R7의 13개는 권한의 ID가 아니라 `resource:action`으로 비교한다. 13개의 정의는 카탈로그에 둔다.

### D22. 설계 문서에 반영해야 하는 것

CLAUDE.md는 API의 요청, 응답, 오류 코드를 변경하면 정의서도 수정한다고 한다. 이번 작업은 DOCS를 수정할 수 없으므로 목록만 남긴다.

- 사유 코드의 추가(D8), ②⑥의 기본 정렬과 허용하는 조합(D9), ⑬의 응답(D10), PUT의 누락된 선택 필드(D17).
- 감사 로그와 변경 이력의 저장 구조, ⑯의 조건과 내용(D12), xlsx의 지원 범위(D13), 로그인의 범위(D14), 비밀번호 정책(D15).
- 엔티티 정의서의 `USERS` `CHECK(status)`와 실제 DDL의 차이.
- ①~⑬과 유스케이스의 대응.

## 부록 A. NEW의 현재 상태

### A.1 `security` (파일 10개)

| 파일 | 내용 |
|---|---|
| `UserContextUtil` | static. `getCurrentUser()`(22~28줄)는 `SecurityContextHolder`의 인증 정보에서 `CurrentUser`를 읽고 없으면 `ApiException.unauthenticated()`를 던진다. `getCurrentUserId()`(30~32줄). `loadCurrentUser(UUID userId)`(36~39줄)는 `return null;`이다. 주석은 "없거나 비활성 사용자면 null"이라고 한다 |
| `AuthContextLoader` | `@Component`이고 주입받는 것이 없다. `load`(23~29줄)는 `UserContextUtil.loadCurrentUser`가 null이면 `InvalidBearerTokenException`을 던져 401이 된다. `authenticate(Jwt)`(31~39줄), `public static authenticationOf(CurrentUser)`(42~44줄. 테스트가 사용자를 넣을 때 쓴다), `CurrentUserAuthentication`(46~65줄. 51줄에서 `user.permissions()`를 authority로 담는다). 쓰지 않는 import가 남아 있다(3~8줄, 16줄) |
| `CurrentUser` | 생성자는 `(UUID id, String name, List<RoleInfo> roles, Map<String, Set<String>> permissionsByRole)`이다. `RoleInfo(id, code, name)`(30~39줄), `permissions()`(42~44줄. 합집합의 `TreeSet`), `has`(46~48줄), `hasRole`(50~52줄. `permissionsByRole`의 키로 판단한다). v2의 `grants`는 없다 |
| `RequirePermission` | `@PreAuthorize("hasAuthority('{value}')")`와 `@HandleAuthorizationDenied(handlerClass = PermissionDeniedHandler.class)`의 메타 애너테이션(20~27줄) |
| `PermissionChecker` | static. `hasPermission`(16~18줄), `requirePermission`(21~25줄) |
| `PermissionDeniedHandler` | 권한이 없으면 403 `COMMON_FORBIDDEN`과 `details.permission`을 생성한다(19~29줄) |
| `MethodSecurityConfig` | 메서드 보안을 켠다 |
| `Roles` | 역할 코드 상수 9개(6~14줄) |
| `SecurityConfig` | `/api/v1/auth/login`은 허용(43~44줄), `/api/v1/**`는 인증 필요(45줄), JWT를 `loader::authenticate`로 변환(48줄), `PasswordEncoder` 빈(55~58줄, BCrypt). 필터 단계의 401과 403은 `ErrorMessages`로 요청의 언어에 맞춘다 |
| `JwtService` | HS256. `issue(userId)`(38~44줄)는 사용자 ID만 담는다. `ttlSeconds()`(46~48줄), `decoder()`(50~52줄) |

v2의 `security`에 있고 NEW에 없는 것은 `Access`, `Auth`, `PublicApi`, `PermissionAdvisorConfig`이다.

### A.2 `identity`

- `identity/repository/dto`에 엔티티 5개와 `UserStatus`만 있다(3절).
- 매퍼, XML, Service, Controller, `common`, 메시지 파일이 없다. NEW의 다른 코드가 identity를 참조하는 곳이 없다.
- `resources/mapper`에는 `classes`와 `notice`만 있다.

### A.3 이 범위가 쓰게 될 `common`과 설정

- 오류 코드: `COMMON_DUPLICATE_CODE`, `COMMON_ROLE_IN_USE`, `COMMON_SYSTEM_ROLE_PROTECTED`, `COMMON_LAST_ADMIN_REQUIRED`가 `CommonErrorCode`에 있다(9, 12~14줄). 메시지는 "이미 사용 중인 코드입니다.", "사용자에게 배정된 역할입니다.", "시스템 역할은 변경할 수 없습니다.", "권한 관리자가 최소 한 명 필요합니다."이고 영어도 있다.
- `ApiException`: `new ApiException(code)`(400), `notFound(idName, id)`(88~90줄), `validation(field, value, reason)`(98~100줄), `detail(name, value)`(값이 null이면 붙이지 않는다), `forbidden(...)`(64~76줄).
- `ErrorMessages`: 필드 이름이 `password`, `secret`, `token`을 포함하면 `value`를 응답에 포함하지 않고(28줄), 100자를 초과하는 값은 자른다(29줄, 84~96줄).
- `GlobalExceptionHandler`: 처리하는 예외는 `ApiException`, `AuthenticationException`, `AccessDeniedException`, `BindException`, `ConstraintViolationException`, `HandlerMethodValidationException`, `MethodArgumentTypeMismatchException`, `MissingServletRequestParameterException`, `HttpMessageNotReadableException`, `DataIntegrityViolationException`, `NoResourceFoundException`과 `HttpRequestMethodNotSupportedException`(404), 그 밖의 `Exception`(500)이다(51~192줄).
- 페이지와 정렬: `PageQuery.of(page, size, sortType, sort)`(35~38줄), `PageResponse.of(items, pageQuery, total)`(34~38줄), `SortOption`, `@SortOptions`, `SortValidator`.
- `application.yml`(비밀번호와 시크릿의 값은 읽지 않았다): `spring.messages.basename: messages/common,messages/notice`(6줄), `sql.init.mode: always`와 `schema-locations: classpath:db/schema-h2.sql`(16~17줄), multipart `max-file-size: 20MB`, `max-request-size: 25MB`(23~24줄), `app.default-time-zone`(41줄), `app.jwt.secret`, `ttl-minutes: 480`(42~45줄), `app.seed.enabled: true`와 `app.seed.password`(46~49줄), `postgres` 프로파일은 `sql.init.mode: never`(52~68줄).
- `build.gradle`(45줄)에 xlsx 라이브러리가 없다.

### A.4 테스트

- 전체 컨텍스트를 띄워 `SecurityConfig`와 `AuthContextLoader`가 뜨는 테스트는 `NoticeE2ETest`와 `PublishedNoticeE2ETest`뿐이다. 둘 다 사용자를 `authentication(AuthContextLoader.authenticationOf(user))`로 넣는다.
- `NoticeErrorResponseTest`, `NoticeApiDocsTest`, `TimeFormatTest`, `ValidationErrorResponseTest`는 `spring.sql.init.mode=never`와 `addFilters = false`로 일부만 띄워 `AuthContextLoader`가 뜨지 않는다.
- `ServiceTestConfig`는 `MethodSecurityConfig`와 `PermissionDeniedHandler`만 import한다.
- `NoticeServiceTest`의 보조 메서드가 Service 테스트의 본보기이다. `assertNotFound`(1063줄), `assertInvalid`(1078줄), `assertForbidden`(1084줄), `login(role)`(1147줄), `loginWithout(permission)`(1152줄), `login(role, permissions)`(1158줄. `new CurrentUser(CURRENT_USER_ID, "tester", List.of(), Map.of(role, permissions))`).
- `ErrorCodeTest`는 `com.example.lms` 아래의 모든 `ErrorCode` enum과 `messages/*.properties`를 읽어 두 언어의 메시지가 있는지 확인한다.

### A.5 다른 모듈이 판단을 묻는 예

`ClassService.isOperator(@NotNull UUID classId, @NotNull UUID userId)`가 유일한 예이다(NEW classes/service/ClassService.java:34-38). `@RequirePermission(ClassPermissions.READ)`와 `@Transactional(readOnly = true)`가 붙어 있고, 판단만 반환하며 현재 사용자를 읽지 않는다. 차수가 없을 때도 false이다. 매퍼는 `existsStaff`이다(NEWX classes/ClassMapper.xml:5-7).

## 부록 B. v2의 로그인, 시드, `LastAdminGuard`, `UserDirectory`

### B.1 로그인

- `AuthController`는 `@RequestMapping("/api/v1/auth")`이고 `login`(POST `/login`, 25~28줄)과 `context`(GET `/context`, 30~33줄)가 있다.
- `AuthService.login`(34~43줄)은 `@PublicApi`이다. 이메일로 사용자를 찾고, 사용자가 없거나 `ACTIVE`가 아니거나 비밀번호가 일치하지 않으면 같은 401(`UNAUTHENTICATED`와 전용 문장)을 반환한다. 일치하면 `new LoginResponse(jwtService.issue(user.getId()), "Bearer", jwtService.ttlSeconds())`를 반환한다.
- 요청은 `LoginRequest`(`email`, `password`. 둘 다 `@NotBlank`), 응답은 `LoginResponse`(`accessToken`, `tokenType`, `expiresInSec`)이다.
- 토큰에는 사용자 ID만 담는다. 역할과 권한은 요청마다 DB에서 읽으므로 변경이 다음 요청부터 반영된다(R17).
- v2의 `SecurityConfig`도 로그인 경로를 허용한다(V2 security/SecurityConfig.java:34).

### B.2 시드 (`DataSeeder`, V2 identity/service/DataSeeder.java)

- `ApplicationRunner`이고 `@Order(Ordered.HIGHEST_PRECEDENCE)`이다(37줄). 설정은 `app.seed.enabled`(기본 true)와 `app.seed.password`이다(50~54줄).
- `run`(56~104줄): 시드가 꺼져 있거나 역할이 하나라도 있으면 아무것도 하지 않는다(59~61줄). 카탈로그의 권한을 저장하고(62~69줄. `description`은 넣지 않는다), 역할을 `system = true`로 저장하고 역할별 권한을 저장한 뒤(70~89줄), 개발용 계정 10개를 저장한다(92~101줄).
- `seedUser`(106~118줄): `userDirectory.create`로 계정을 생성하고(이때 `LEARNER`가 부여된다), 학습자 계정이 아니면 `LEARNER`를 삭제하고, 지정한 역할을 부여한다. 부여자는 null이다.
- 개발용 계정: `admin@example.com`(`SYSTEM_ADMIN`), `devmanager@`(`COURSE_DEV_MANAGER`), `developer@`(`COURSE_DEVELOPER`), `manager@`(`COURSE_MANAGER`), `operator@`(`COURSE_OPERATOR`), `instructor@`(`COURSE_INSTRUCTOR`), `notice@`(`NOTICE_MANAGER`), `survey@`(`SURVEY_MANAGER`), `learner1@`, `learner2@`(`LEARNER`). 비밀번호는 설정 값이고 이 자료에 적지 않는다.
- 요청 밖에서 실행되므로 Service가 아니라 매퍼와 `UserDirectory`를 직접 쓴다. V2에서 `ApplicationRunner`는 이것 하나이다.

### B.3 `PermissionCatalog` (V2 identity/service/PermissionCatalog.java)

- `SYSTEM_ADMIN_PERMISSIONS`(22~24줄): 시스템 관리 권한 13개. 명세와 순서까지 같다. R7의 판단과 `SYSTEM_ADMIN`의 시드에 함께 쓴다.
- `RoleDef`(26~37줄): 역할의 코드, 이름, 설명, 권한 목록.
- `PERMISSIONS`(40~58줄): 리소스별 액션. 19개 리소스, 88개 권한.
- `ROLES`(60~97줄): 기본 역할 9개. 이름은 학습자, 시스템 관리자, 과정 개발자, 과정 개발 관리자, 과정 총괄 관리자, 과정 운영자, 강사, 공지 관리자, 설문 관리자이다. 명세 6.4의 표에는 코드와 용도만 있고 이름은 없다.

### B.4 `LastAdminGuard` (V2 identity/service/LastAdminGuard.java:13-33)

- package-private `@Component`이고 `UserMapper`를 주입받는다.
- `REQUIRED_PERMISSIONS = List.of("role:update", "user_role:update")`(21줄).
- `check()`(25~32줄): 권한마다 `userMapper.countActiveByPermission(resource, action) == 0`이면 `LAST_ADMIN_REQUIRED`를 던진다.
- 주석(14~15줄): 변경을 저장한 뒤 같은 트랜잭션 안에서 호출하고 예외로 롤백한다. 락은 없다.

### B.5 `UserDirectory` (V2 identity/service/UserDirectory.java)

권한 선언이 없는 `@Component`이고 다른 모듈과 identity의 Service가 함께 쓴다(35~38줄의 주석).

| 메서드 | 하는 일 | NEW에서 |
|---|---|---|
| `UserRef`(49~58줄), `byIds`(60~66줄), `ref`(69~74줄), `name`(76~79줄) | 사용자 ID로 이름과 이메일을 읽는다 | 옮기지 않는다. 조회 SQL의 조인으로 읽는다 |
| `requireAssignable(userId, roleCode, field)`(87~98줄) | null이면 통과한다. 없거나 `ACTIVE`가 아니면 `validation(field, "활성 사용자가 아닙니다.")`, 그 역할이 없으면 `validation(field, roleCode + " 역할이 없는 사용자입니다.")` | 판단만 반환하는 메서드로 변경한다(D3). 응답은 묻는 쪽이 던진다 |
| `create(email, name, rawPassword)`(101~114줄) | 해시를 계산해 계정을 저장하고 `LEARNER`를 부여한다(부여자 null). 이메일 중복은 부르는 쪽이 확인한다 | `UserService`의 private 메서드. ③⑮가 함께 쓴다 |
| `loadCurrentUser(userId)`(117~135줄) | `ACTIVE`가 아니면 null(119줄). `findRolePermissions`의 행으로 역할 목록과 역할별 권한을 구성한다(125~133줄). 권한이 없는 역할도 키로 넣는다 | D1, 부록 D |

## 부록 C. `PermissionCatalog`와 명세 6.3, 6.4의 대조

대조는 두 원문의 권한 문자열을 스크립트로 비교한 결과이다.

### C.1 권한(명세 6.3, API 1564~1584)

19개 리소스, 89개이다. v2는 `notice`에 `delete`가 없어 88개이다(V2 PermissionCatalog.java:54). 리소스의 순서는 두 곳이 같다.

| 리소스 | 액션 | 수 |
|---|---|---|
| `dev_project` | read, create, update, delete, submit, approve, reject, assign | 8 |
| `dev_curriculum` | read, create, update, delete, export, import | 6 |
| `course` | read, update, export, publish, deprecate | 5 |
| `class` | read, create, update, export, assign, open, close | 7 |
| `lesson` | read, create, update, delete, import | 5 |
| `enrollment` | read, create, delete, export, approve, reject, cancel | 7 |
| `progress` | read, update, export | 3 |
| `assignment` | read, create, update, delete | 4 |
| `submission` | read, create, update, export, grade | 5 |
| `exam` | read, create, update, delete | 4 |
| `exam_attempt` | read, create, update, export, submit | 5 |
| `exam_answer` | read, export, grade | 3 |
| `survey` | read, create, update, delete | 4 |
| `survey_response` | read, create, export | 3 |
| `notice` | read, create, update, delete, publish, archive | 6 |
| `notice_read` | create | 1 |
| `user` | read, create, update, export, import | 5 |
| `role` | read, create, update, delete | 4 |
| `user_role` | read, update, delete, export | 4 |

### C.2 기본 역할(명세 6.4, API 1590~1600)

| 역할 | 접근 범위 | 명세 | v2 | 차이 |
|---|---|---|---|---|
| `LEARNER` | 본인 | 20 | 20 | 없다 |
| `SYSTEM_ADMIN` | 해당 없음 | 13 | 13 | 없다 |
| `COURSE_DEVELOPER` | 담당 | 10 | 10 | 없다 |
| `COURSE_DEV_MANAGER` | 전체 | 13 | 13 | 없다 |
| `COURSE_MANAGER` | 전체 | 18 | 18 | 없다 |
| `COURSE_OPERATOR` | 담당 | 44 | 42 | v2에 `notice:delete`, `notice_read:create`가 없다 |
| `COURSE_INSTRUCTOR` | 담당 | 17 | 15 | v2에 `notice:read`, `notice_read:create`가 없다 |
| `NOTICE_MANAGER` | 전체 | 6 | 5 | v2에 `notice:delete`가 없다 |
| `SURVEY_MANAGER` | 전체 | 6 | 6 | 없다 |

명세의 역할별 권한(카탈로그를 작성할 때의 원문이다)

- `LEARNER`(API 1592): `class:read`, `lesson:read`, `enrollment:read`, `enrollment:create`, `enrollment:delete`, `progress:read`, `progress:update`, `assignment:read`, `submission:read`, `submission:create`, `submission:update`, `exam:read`, `exam_attempt:read`, `exam_attempt:create`, `exam_attempt:update`, `exam_attempt:submit`, `survey:read`, `survey_response:create`, `notice:read`, `notice_read:create`
- `SYSTEM_ADMIN`(API 1593): `user:read`, `user:create`, `user:update`, `user:export`, `user:import`, `role:read`, `role:create`, `role:update`, `role:delete`, `user_role:read`, `user_role:update`, `user_role:delete`, `user_role:export`
- `COURSE_DEVELOPER`(API 1594): `dev_project:read`, `dev_project:create`, `dev_project:update`, `dev_project:submit`, `dev_curriculum:read`, `dev_curriculum:create`, `dev_curriculum:update`, `dev_curriculum:delete`, `dev_curriculum:import`, `course:read`
- `COURSE_DEV_MANAGER`(API 1595): `dev_project:read`, `dev_project:create`, `dev_project:approve`, `dev_project:reject`, `dev_project:assign`, `dev_project:delete`, `dev_curriculum:read`, `dev_curriculum:export`, `course:read`, `course:update`, `course:publish`, `course:deprecate`, `course:export`
- `COURSE_MANAGER`(API 1596): `class:read`, `class:create`, `class:assign`, `class:export`, `course:read`, `lesson:read`, `enrollment:read`, `enrollment:export`, `progress:read`, `progress:export`, `assignment:read`, `submission:read`, `submission:export`, `exam:read`, `exam_attempt:read`, `exam_attempt:export`, `exam_answer:read`, `exam_answer:export`
- `COURSE_OPERATOR`(API 1597): `class:read`, `class:update`, `class:open`, `class:close`, `class:export`, `lesson:read`, `lesson:create`, `lesson:update`, `lesson:delete`, `lesson:import`, `enrollment:read`, `enrollment:approve`, `enrollment:reject`, `enrollment:cancel`, `enrollment:export`, `progress:read`, `progress:export`, `assignment:read`, `assignment:create`, `assignment:update`, `assignment:delete`, `submission:read`, `submission:export`, `exam:read`, `exam:create`, `exam:update`, `exam:delete`, `exam_attempt:read`, `exam_attempt:export`, `exam_answer:read`, `exam_answer:export`, `notice:read`, `notice:create`, `notice:update`, `notice:delete`, `notice:publish`, `notice:archive`, `notice_read:create`, `survey:read`, `survey:create`, `survey:update`, `survey:delete`, `survey_response:read`, `survey_response:export`
- `COURSE_INSTRUCTOR`(API 1598): `class:read`, `lesson:read`, `enrollment:read`, `progress:read`, `progress:export`, `assignment:read`, `submission:read`, `submission:grade`, `submission:export`, `exam:read`, `exam_attempt:read`, `exam_attempt:export`, `exam_answer:read`, `exam_answer:grade`, `exam_answer:export`, `notice:read`, `notice_read:create`
- `NOTICE_MANAGER`(API 1599): `notice:read`, `notice:create`, `notice:update`, `notice:delete`, `notice:publish`, `notice:archive`
- `SURVEY_MANAGER`(API 1600): `survey:read`, `survey:create`, `survey:update`, `survey:delete`, `survey_response:read`, `survey_response:export`

그 밖에 확인한 것

- 6.4의 권한은 모두 6.3에 정의되어 있고, 6.3의 권한 가운데 어떤 역할에도 부여되지 않은 것은 없다.
- `role:update`와 `user_role:update`를 가진 기본 역할은 `SYSTEM_ADMIN`뿐이다.
- 역할의 용도 문구가 두 곳에서 다르다(5절의 23).
- NEW의 공지 모듈은 이미 `notice:delete`와 `notice_read:create`를 쓴다(NEW notice/common/NoticePermissions.java의 `DELETE`, `MARK_READ`). v2의 카탈로그를 그대로 옮기면 그 권한을 가진 역할이 없어 공지의 삭제가 모든 사용자에게 403이 되고, 읽음 처리는 `LEARNER`에게만 허용된다.

## 부록 D. `UserContextUtil.loadCurrentUser`가 빈 구현인 이유와 선택지

지금의 상태

- `UserContextUtil.loadCurrentUser(UUID userId)`는 null을 반환한다(NEW security/UserContextUtil.java:36-39). `AuthContextLoader.load`가 null을 401로 변환하므로(NEW security/AuthContextLoader.java:23-29) 실제 토큰으로 온 요청은 모두 401이다.
- 테스트는 영향을 받지 않는다. E2E는 `authentication(...)`으로 사용자를 요청에 넣고, Service 테스트는 `SecurityContextHolder`에 넣는다.

이유(CLAUDE.md "아직 구현하지 않은 것")

- 구현하려면 DB를 읽어야 하는데 static 메서드는 매퍼를 주입받을 수 없다. CLAUDE.md는 그때 빈으로 되돌릴지 정해야 한다고 적어 두었다.
- v2는 `AuthContextLoader`가 `identity.service.UserDirectory`를 주입받아 읽었다. 그 방식은 `security`와 `identity`의 패키지 순환이다.

읽어야 하는 것(v2 `UserDirectory.loadCurrentUser`, V2 identity/service/UserDirectory.java:117-135)

- 사용자(ID, 이름, 상태). 없거나 `ACTIVE`가 아니면 null.
- 사용자의 역할(ID, 코드, 이름)과 역할별 권한(`resource:action`). 권한이 없는 역할도 키로 넣는다.
- 결과는 `new CurrentUser(id, name, roles, permissionsByRole)`이다.

선택지

| No | 방식 | 좋은 점 | 문제 |
|---|---|---|---|
| 1 | `AuthContextLoader`(이미 빈이다)가 identity의 Service를 주입받는다. `UserContextUtil.loadCurrentUser`는 삭제한다 | v2와 같아 단순하다 | `security`와 identity의 패키지 순환이 생긴다. 그 Service 메서드는 인증 전에 불리므로 `@RequirePermission`을 붙일 수 없다(D2) |
| 2 | `security`에 인터페이스(예: `CurrentUserLoader { CurrentUser load(UUID userId); }`)를 두고 identity의 컴포넌트가 구현한다. `AuthContextLoader`는 인터페이스를 주입받는다 | `security`가 identity를 모른다. 순환이 없다. 구현은 Service가 아니므로 권한 선언의 규칙과 충돌하지 않는다 | 클래스가 둘 늘어난다. 전체 컨텍스트에는 구현 빈이 반드시 있어야 한다 |
| 3 | static을 유지하고 시작할 때 조회 함수를 `UserContextUtil`에 넣는다 | 규칙의 문장을 변경하지 않아도 된다 | 변경할 수 있는 전역 상태가 생긴다. 테스트가 서로 영향을 준다 |
| 4 | `security`에 자기 매퍼를 두고 다섯 테이블을 직접 읽는다 | `security`가 identity의 클래스를 모른다 | 다른 모듈의 테이블을 직접 읽는다. 같은 조회가 identity와 두 곳에 생길 수 있다 |

제안은 2이다. 구현할 때 확인할 것

- 조회 SQL은 `ROLE_PERMISSION`과 `PERMISSION`을 LEFT JOIN해 권한이 없는 역할도 조회되게 한다(8.5).
- 요청마다 실행되므로 읽기 전용 트랜잭션 하나로 읽는다. 캐시는 두지 않는다(D12).
- `NoticeE2ETest`, `PublishedNoticeE2ETest`는 전체 컨텍스트를 띄우므로 구현 빈과 그 매퍼가 컨텍스트에 있어야 한다. 컴포넌트 스캔으로 충족된다.
- 구현한 뒤에는 identity의 E2E가 `JwtService.issue(userId)`의 토큰으로 요청해 인증 경로(R17, R23)를 확인할 수 있다.
- CLAUDE.md의 "보조 클래스"("인증에 쓰는 사용자 정보의 조회는 `UserContextUtil`에 함께 둔다")와 "아직 구현하지 않은 것"의 첫 항목을 수정한다.

## 부록 E. 확인하지 못한 것과 임의로 정한 것

확인하지 못한 것

- NEW와 V2에서 아무것도 실행하지 않았다(gradle 금지). 이 자료의 동작에 관한 문장은 코드를 읽어 판단한 것이다.
- `ROLE`, `SYSTEM`, `ACTION`, `RESOURCE`를 이름으로 쓰는 SELECT와 INSERT가 H2와 PostgreSQL에서 그대로 동작하는지(3절).
- 목록의 원소에 붙인 제약(`List<@NotNull UUID>`)을 위반했을 때 응답의 `field`(4.2).
- 4.4의 동시 요청의 결과, BCrypt의 소요 시간, 시드가 테스트의 시작 시간에 주는 영향.
- NEW의 `TimeFormatTest`, `ValidationErrorResponseTest`, `PublishedNotice~Test`의 본문과 `NoticeServiceTest`의 200~1060줄은 읽지 않았다.
- 명세의 다른 장이 사용자 이름과 이메일을 응답이나 검색에 요구하는 곳은 검색으로만 확인했다(API 628, 802, 827, 1021, 1266, 1335, 1339, 1369, 1514 부근). v2의 다른 모듈은 identity를 참조하는 줄만 읽었다.
- V2에는 테스트가 없다(`src/test`가 없다). v2의 동작은 코드와 `D:\50_dev\52_repos_npb\261215_example\lms-api-v2\scripts\smoke.py`의 시스템 관리 시나리오(106~200줄)로 확인했다.

임의로 정한 것

- ①~⑬과 유스케이스의 대응(1절).
- 8절의 클래스, 메서드, 매퍼 메서드, 테스트 클래스의 이름과 Service의 분할(안 A).
- 404의 `details` 이름(`userId`, `roleId`), D8의 사유 코드 이름, D9의 정렬 조합.
- D20의 "허용으로 판단한 것".
