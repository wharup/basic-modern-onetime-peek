# identity 모듈에서 정한 것

- 로그인(`POST /auth/login`)은 명세의 범위 밖이지만 v2대로 옮겼다. 이메일이 없을 때, 비밀번호가 일치하지 않을 때, 비활성일 때 모두 같은 401 `COMMON_UNAUTHENTICATED`이다. v2의 로그인 전용 문장은 두지 않아 메시지가 "인증이 필요합니다."이다.
- Service는 `AuthService`, `UserService`, `RoleService` 셋, 매퍼는 `UserMapper`(USERS, USER_ROLE), `RoleMapper`(ROLE, PERMISSION, ROLE_PERMISSION) 둘이다. 데이터 범위의 구분이 없는 영역이라 AccessChecker는 없다.
- Controller는 경로를 따라 다섯이다. `GET /permissions`는 `RoleService.searchPermissions`, `GET /user-roles/export`는 `UserService.exportRoles`를 부른다.
- 권한 관리자가 남는지의 확인(`hasPermissionManager`)은 `UserService`와 `RoleService`에 같은 private 메서드로 둔다. 저장한 뒤 `role:update`와 `user_role:update`를 가진 활성 사용자가 각각 있는지 확인하고, 없으면 `COMMON_LAST_ADMIN_REQUIRED`로 되돌린다.
- 권한 관리자의 확인은 상태를 비활성으로 수정, 역할 수정, 역할 교체, 역할 회수에서 한다. 동시에 처리되는 두 요청이 함께 통과하는 경합은 막지 않는다(명세에 동시성 규칙이 없다).
- 비밀번호 정책은 명세에 내용이 없어 v2의 8~72자를 따르되, 공백을 포함한 출력 가능한 ASCII 문자로 한정했다(v2에 없는 제한). BCrypt가 72바이트를 초과하는 값에 예외를 던져 한글 비밀번호가 500이 될 수 있기 때문이다.
- 비밀번호가 8자 미만이면 사유는 `COMMON_PATTERN`이다. `COMMON_SIZE`의 문장이 "{max}자 이하여야 합니다."라 최소 길이의 위반에 맞지 않는다. 72자 초과는 `COMMON_SIZE`이다.
- 이메일은 입력한 그대로 저장하고 중복 확인과 로그인은 대소문자를 구분하지 않고 비교한다(v2와 같다). DB의 유일 제약은 대소문자를 구분한다.
- 이메일 중복과 목록 안의 중복은 `COMMON_DUPLICATE_VALUE`, 존재하지 않는 역할과 권한은 `COMMON_INVALID_REFERENCE`이다. 목록에 null이 있을 때도 `COMMON_INVALID_REFERENCE`이다.
- 부여되지 않은 역할의 회수(⑬)는 404이고 `details.roleId`를 담는다. 없는 역할일 때도 같다. 사용자가 없으면 `details.userId`이다.
- 사용자와 역할 목록의 기본 정렬은 생성 일시의 최신순이고 동률이면 ID의 역순이다. 역할의 `keyword`는 이름 또는 코드, 사용자의 `keyword`는 이름 또는 이메일이다. 권한 목록은 resource, action 순이다.
- 역할 상세, 생성, 수정의 응답에만 `permissions`를 담고 목록에서는 null이다. `userCount`는 비활성 사용자를 포함한다.
- 시스템 관리자 역할은 시스템 관리 권한 13개를 뺄 수 없다(`COMMON_SYSTEM_ROLE_PROTECTED`). 권한을 더하거나 이름을 수정하는 것은 허용한다. 다른 시스템 역할은 삭제만 막는다.
- 역할의 삭제는 시스템 역할인지를 먼저, 사용 중인지를 다음에 확인한다.
- 사용자 역할과 역할 권한의 교체는 달라진 것만 추가하고 삭제한다. 유지되는 부여의 일시와 부여자는 변경하지 않는다.
- 일괄 등록의 행은 `UserImportValidator`(static, 빈 아님)가 `UserCreateRequest`의 애너테이션으로 검사한다. 생성과 규칙을 한 곳에 두기 위해서이다. 위반을 모아야 하므로 `UserService`와 이 클래스는 `ApiException.FieldViolation`을, 이 클래스는 `CommonErrorCode`를 쓴다(Service 쪽에서 오류 코드를 모르게 하는 규칙의 예외).
- 행의 오류 문장을 요청의 언어로 생성하기 위해 `UserService`가 `ErrorMessages` 빈을 주입받는다(주입 규칙의 예외).
- 일괄 등록의 행 번호는 열 이름 행을 뺀 1부터이다. 파일 안에서 이메일이 중복되면 뒤에 나온 행이 오류이다. commit에 오류 행이 있으면 400이고 필드는 `rows[n].열 이름`이다.
- 열 이름이 잘못된 파일은 따로 검사하지 않는다. 공통 `CsvUtil`대로 그 열의 값이 누락된 것으로 처리되어 validate는 200과 행별 오류, commit은 400이다(도시에 테스트 목록의 "400"과 다르다).
- 추출은 csv만 지원한다. 사용자 추출의 열은 userId, email, name, status, roles(세미콜론으로 이음), createdAt이다. 부여 현황 추출은 지금 부여된 역할만 담는다.
- `UserService.isAssignable`은 사용자가 없을 때도 false를 반환한다.
- 학습자 역할이 DB에 없으면 계정 생성은 `IllegalStateException`(500)이다. 기본 데이터가 없는 DB이기 때문이다.
- 시드는 역할이 하나라도 있으면 실행하지 않는다(v2와 같다). 이후 추가된 권한은 기존 DB에 들어가지 않는다. 권한의 `description`은 v2와 같이 null이다.
- 시드의 개발용 계정은 v2의 열 개를 역할 하나씩만 가진 채로 저장한다.
- 명세에 있으나 구현하지 않음: xlsx, 감사 로그, 권한 캐시 무효화(요청마다 DB에서 읽는다), 사용자 역할의 변경 이력 추출.

테스트를 작성하면서 정한 것

- 저장한 뒤에 오류가 나면 롤백되는지는 테스트로 남기지 않는다(CLAUDE.md의 테스트 규칙). Service 테스트는 저장한 뒤에 권한 관리자를 확인하는 순서만 확인한다. 롤백은 커밋하지 않은 임시 테스트로 한 번 확인했다.
- E2E는 시드를 켠 채 실행한다. 로그인 자체는 `AuthE2ETest`가 시드의 비밀번호 설정으로 확인하고, 사용자와 역할의 E2E는 시스템 관리자의 토큰을 `JwtService`로 직접 발급한다.
- 시드의 저장은 `DataSeederTest`(H2), 권한과 역할의 정의는 `PermissionCatalogTest`(순수 단위)가 확인한다. CLAUDE.md의 테스트 묶음에 없는 자리이다.
- 역할 삭제의 고유 오류와 비밀번호 값의 제외는 `IdentityErrorResponseTest`, 문서는 `IdentityApiDocsTest`가 확인한다.
