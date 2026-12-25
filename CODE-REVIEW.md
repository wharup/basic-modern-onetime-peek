# 코드 리뷰: basic-modern-onetime-peek

2026-12-25, Fable 5.2가 작성했다. 대상은 이 시점의 프로젝트 전체이다. 복제한 공지, 공통, 보안과 이번에 추가한 기반 코드, 과정(course), 사용자와 역할(identity)이다. 개발, 차수, 학습, 설문, 수료는 아직 이식하지 않았고 이 리뷰의 대상이 아니다.

## 읽는 법

- **[기준]** 은 basic-modern에서 복제한 코드, **[이식]** 은 에이전트(Opus 5.6)가 새로 쓴 코드, **[기반]** 은 내가 직접 쓴 코드이다. [기준]에 대한 지적은 basic-modern에도 그대로 해당한다.
- 경로는 `src/main/java/com/example/lms/` 아래이고, 매퍼 XML은 `src/main/resources/mapper/` 아래이다.
- main 코드 5,500여 줄은 모두 직접 읽었다. 테스트 코드 6,500여 줄은 다 읽지 않았다. 실행으로 확인한 것과 코드를 읽고 판단한 것은 7절에 구분해 적었다.

## 1. 총평

이름, SQL의 모양, 권한 선언, 예외를 생성하는 자리, 용어처럼 눈으로 대조할 수 있는 규칙은 새 모듈에서도 지켜졌다. 새 코드에서 금지 표현 0건, 권한 선언이 없는 Service 공개 메서드 0건, Service의 `new ApiException` 0건, `resultMap`과 `Optional`과 매퍼의 default 메서드 0건이다. 기준은 "따라 쓰기 쉬운가"라는 시험은 통과했다.

통과하지 못한 것은 기준이 모듈 하나일 때 숨겨 두었던 전제들이다. 모듈이 둘 늘자마자 다음 세 가지가 드러났고, 나머지 다섯 모듈을 이식하면 더 커진다.

1. 다른 모듈의 Service를 부르면 그 Service가 현재 사용자의 권한을 다시 확인한다는 규칙이 유지되지 않는다. 권한을 확인하지 않는 통로가 벌써 세 종류 생겼다(2.1).
2. "판단은 그 모듈의 Service에 묻는다"는 단건에서만 지켜지고, 목록에서는 처음부터 SQL이 다른 모듈의 테이블을 읽어 판단한다(2.2).
3. "Service는 매퍼, 다른 모듈의 Service, AccessChecker만 주입받고 나머지는 static으로 쓴다"는 스프링 빈이 있어야 하는 보조 기능에서 깨진다(2.3).

결함은 3절에 따로 모았다. 급한 것은 둘이다. 시드가 필수 기준 데이터와 개발용 계정을 한 스위치로 묶고 있고(3절 1번), 문항의 선택지 번호가 정규화되지 않아 학습 모듈을 이식하면 채점이 틀릴 수 있다(3절 2번).

## 2. 기준이 전체 시스템에서 유지되는가

### 2.1 권한을 확인하지 않는 통로가 셋이다 [기반, 내가 정한 것]

사실은 다음과 같다.

- `@PublicApi`(`security/PublicApi.java`): 확인하는 것이 없는 표시이다. `UserService.isAssignable`(`identity/service/UserService.java:373`), `AuthService.loadCurrentUser`(`identity/service/AuthService.java:97`)에 붙어 있다.
- `@RequireSystem`과 `SystemContextUtil.runAsSystem`(`security/SystemContextUtil.java:27-45`): 수료 판정과 배치가 쓸 통로이다.
- 이벤트(`classes/common/ClassCreatedEvent.java`, `LearningActivityEvent.java`): 호출의 방향을 뒤집으려고 두었다.

이렇게 된 이유는 API 정의서 6.4의 역할별 권한으로는 통과하지 못하는 모듈 간 호출이 있기 때문이다. 담당자를 지정하는 과정 총괄 관리자에게는 `user:read`가 없고, 차수를 개설하는 사람에게는 `assignment:create`가 없고, 시험을 제출한 학습자에게는 수료를 판정할 권한이 없다.

그런데 정의서 1.4는 "별도의 내부 전용 API나 검사 면제 경로를 두지 않는다"고 한다. `@PublicApi`인 `isAssignable`은 이 문장과 어긋난다.

이것은 구현의 실수가 아니라 규칙 둘이 충돌하는 것이다. "Service의 공개 메서드는 모두 진입점이고 진입점은 현재 사용자의 권한을 확인한다"와 "다른 모듈의 데이터와 판단은 그 모듈의 Service에 묻는다"를 함께 지키려면 권한 표가 코드 안의 모든 호출 경로를 덮어야 하는데, 덮지 못한다. 기준의 코드에도 이미 흔적이 있다. `ClassService.isOperator`에는 `@RequirePermission(class:read)`가 붙어 있는데 공지 관리자에게는 `class:read`가 없다. 그래서 `NoticeAccessChecker.isInScope`(`notice/service/NoticeAccessChecker.java:49-57`)는 공지 관리자인지를 먼저 확인하고 반환하는 순서에 기대어 동작한다. 역할을 새로 생성할 수 있으므로(`RoleService.create`) `notice:read`만 가진 역할의 사용자가 차수 공지를 조회하면, 범위 밖의 404가 아니라 `class:read`가 없다는 403을 받는다. 판단을 물었는데 권한 오류가 반환되는 것이다(코드를 읽고 판단했다. 실행해 보지는 않았다).

대안은 셋이다.

| 안 | 내용 | 얻는 것 | 잃는 것 |
|---|---|---|---|
| a | 권한 표를 호출 경로에 맞춘다(과정 총괄 관리자에게 `user:read` 등) | 규칙이 그대로 남는다 | 권한이 "화면에서 할 수 있는 일"이 아니라 "코드가 안에서 부르는 것"까지 뜻하게 된다. 구현을 변경하면 권한 표를 수정해야 한다 |
| b | 모듈이 밖에 내놓는 메서드를 둘로 나눈다. 사용자의 요청을 받는 진입점(권한 확인)과 다른 모듈의 질문에 답하는 판단 메서드(권한 확인 없음, 누구에 대해 묻는지는 인자) | `isOperator`, `isAssignable`, `isCodeUsed`, `isPublished`의 성격이 이름과 자리로 드러난다. 판단 순서에 기대는 코드가 사라진다 | "모든 공개 메서드에 `@RequirePermission`"이 "진입점에는"으로 바뀐다. 정의서 1.4의 문장도 수정해야 한다 |
| c | 지금처럼 셋을 두고 ArchUnit으로 선언을 강제한다(정의서 1.4가 요구하는 검사) | 가장 적게 변경한다 | `@PublicApi`가 모듈마다 늘어난다. 표시가 붙은 메서드가 실제로 안전한지는 사람이 판단해야 한다 |

b를 권한다. 통용되는 이름으로는 모듈의 공개 API를 명령·조회의 진입점과 질의 전용 인터페이스로 나누는 것이고, Spring Modulith의 named interface나 DDD의 공개 호스트 서비스(open host service)가 같은 생각이다. 전통적인 계층형에서도 `ClassQueryService`처럼 조회 전용 Service를 따로 두는 방식으로 흔히 쓴다. 나머지 다섯 모듈은 모듈 간 호출이 훨씬 많다(수강 여부, 담당 여부, 수료 조건 넷). 지금 정하지 않으면 `@PublicApi`와 `@RequireSystem`이 수십 개가 된다.

### 2.2 접근 판단이 두 가지 방식이다 [기준]

`NoticeService.get`(`notice/service/NoticeService.java:81-90`)은 공지를 조회한 뒤 `accessChecker.canRead`에 묻고, 그 안에서 `classService.isOperator`를 부른다. CLAUDE.md가 설명하는 방식이다.

목록은 다르다. `mapper/notice/NoticeMapper.xml:80-82`는 `CLASS_STAFF`를 직접 읽어 운영자의 범위를 한정한다. 게시된 공지는 단건까지 SQL이 판단한다. `mapper/notice/PublishedNoticeMapper.xml:7-16`이 `ENROLLMENT`의 상태 값(`'ENROLLED', 'COMPLETED'`)과 `CLASS_STAFF`의 역할 값(`'OPERATOR', 'INSTRUCTOR'`)을 문자열로 알고 있다.

그 결과 "운영자가 담당한다"는 규칙이 `mapper/classes/ClassMapper.xml:6`과 `mapper/notice/NoticeMapper.xml:81` 두 곳에 있다. 차수 모듈이 담당자의 저장 방식을 변경하면 공지의 SQL 세 곳을 함께 수정해야 하는데, 컴파일러도 차수 모듈의 테스트도 알려 주지 않는다. CLAUDE.md의 "담당자가 어떻게 저장되어 있는지는 그 모듈만 안다"는 지금도 사실이 아니다. 수강, 과제, 시험, 설문의 목록이 모두 같은 조건을 복제하게 된다.

같은 문제가 반대 방향으로도 있다. 과정의 SQL이 차수 테이블을 읽는다(`mapper/course/CourseMapper.xml:66, 100, 136`의 `CLASS_COUNT`). 모듈의 의존은 차수 → 과정인데 SQL은 과정 → 차수이다. "표시용 값은 조인으로 읽는다"가 허용한 일이지만, 자바의 import에는 보이지 않는 순환이다.

대안은 셋이다.

- a. 규칙을 사실에 맞게 수정한다. "단건의 판단은 Service에 묻고, 목록의 범위는 SQL이 그 모듈의 테이블을 읽는다. 읽어도 되는 테이블과 조건은 문서에 적는다." 공유 데이터베이스를 인정하는 방식이다. 정직하지만 중복은 남는다.
- b. 범위를 ID 목록으로 받아 온다. `classService.findOperatingClassIds(userId)`의 결과를 `IN`에 넣는다. 규칙은 지켜지지만 쿼리가 둘이 되고 담당 차수가 많으면 목록이 길어진다.
- c. 조건을 가진 모듈이 SQL 조각으로 제공한다. MyBatis의 `<include refid="...ClassMapper.operatingClassIds"/>`는 다른 네임스페이스의 `<sql>`을 참조할 수 있다. 조건이 한 곳에 있고 조인의 성능도 유지된다.

c를 권한다. 어느 쪽이든 CLAUDE.md의 문장은 수정해야 한다.

### 2.3 주입 규칙이 유지되지 않는다 [기준의 규칙, 이식에서 드러남]

- `UserService`(`identity/service/UserService.java:71-74`)가 `PasswordEncoder`와 `ErrorMessages`를 주입받는다. 둘 다 스프링 빈이어야 하는 보조 기능이다.
- 같은 규칙 때문에 `UserImportValidator`(`identity/service/UserImportValidator.java:22`)는 스프링의 검증기를 받지 못해 `Validation.buildDefaultValidatorFactory()`로 두 번째 검증기를 생성한다. 제약 이름을 사유 코드로 변환하는 코드(40-45행)도 `common/web/GlobalExceptionHandler.java:138-145`와 따로 한 벌 더 있다. 한쪽만 수정하면 API 요청과 일괄 등록의 사유 코드가 달라진다.
- `hasPermissionManager()`가 `UserService.java:167-170`과 `RoleService.java:187-190`에 글자까지 같게 두 벌 있다. 그러려고 `RoleService`는 `UserMapper`를, `UserService`는 `RoleMapper`를 주입받는다. 여러 Service가 함께 쓰는 업무 규칙을 둘 자리가 기준에 없다. AccessChecker는 접근 판단만 맡는다.

`UserContextUtil.loadCurrentUser`에서 이미 한 번 나왔던 문제이다("static 메서드는 매퍼를 주입받을 수 없으므로").

대안: static의 범위를 "상태가 없고 스프링 빈이 필요 없는 것"으로 좁히고, 빈이 필요한 보조 기능은 빈으로 인정한다. 여러 Service가 함께 쓰는 규칙은 `{Entity}AccessChecker`와 같은 자리에 `{이름}Policy`나 `{이름}Checker`로 둔다(통용되는 이름은 도메인 서비스 또는 정책 객체이다). 검증 위반을 `FieldViolation`으로 변환하는 일은 공통으로 옮겨 한 벌만 둔다.

### 2.4 순환과 두 벌의 정의 [기반, 이식]

- `security`와 `identity`가 서로 참조한다. `security/AuthContextLoader.java`가 `identity.service.AuthService`를 부르고, `AuthService`는 `security`의 `CurrentUser`, `JwtService`, `UserContextUtil`을 쓴다. 인터페이스를 `security`에 두고 `identity`가 구현하는 안을 "의존 역전은 전통적인 방식이 아니다"라는 이유로 내가 버린 결과이다. 다시 판단하면 이 한 곳은 인터페이스가 맞다. 하위 계층이 인터페이스를 정의하고 상위가 구현하는 것(SPI)은 스프링 시큐리티의 `UserDetailsService`가 쓰는 바로 그 방식이라 독자에게도 낯설지 않다.
- `PermissionCatalog`(`identity/common/PermissionCatalog.java:18-37`)가 모든 모듈의 권한 코드를 문자열로 다시 적는다. 모듈의 `{X}Permissions` 상수와 두 벌이고 컴파일러가 어긋남을 잡지 못한다. "권한 문자열은 모듈의 상수 클래스에 두고 직접 적지 않는다"의 예외가 되었다. 대안은 권한 상수를 모듈이 아니라 한 곳(`security`)에 모으는 것이다. 권한은 정의서 6.3이 한 표로 정의하므로 코드도 한 곳에 있는 편이 정의서와 대조하기 쉽다.

### 2.5 resultMap을 쓰지 않는 대가 [기준]

1:N을 조회할 때 수작업 조립이 생긴다.

- `CourseService.get`(`course/service/CourseService.java:126-141`)은 쿼리 여섯 번의 결과를 자바에서 묶는다(411-455행).
- `UserService.toResponses`(`identity/service/UserService.java:388-398`)는 이름이 변환인데 DB를 조회한다. "변환은 private static `toResponse`", "ID를 모아 다시 읽지 않는다" 두 규칙과 함께 어긋난다.
- 같은 "사용자의 역할"을 목록은 2차 조회와 자바 조립으로, 추출은 `STRING_AGG`(`mapper/identity/UserMapper.xml:111`)로 읽는다.
- SELECT의 컬럼 목록이 문장마다 반복된다. 과정은 세 번이다(`mapper/course/CourseMapper.xml:53-66, 87-100, 123-136`). 역할의 매퍼는 `<sql id="select">`로 공유했고(`mapper/identity/RoleMapper.xml:40-51`) 사용자의 매퍼는 세 번 반복했다. 한 모듈 안에서 모양이 둘이다.

대안: 1:N에 한해 `resultMap`의 `<collection>`을 허용하거나, 지금처럼 2차 조회를 하되 "조회는 본문의 단계로 적고 `toResponse`는 값만 옮긴다"를 규칙으로 적는다. 컬럼 목록은 `<sql>`로 공유할지 반복할지 하나로 정한다.

### 2.6 엔티티의 필드 초기값 [기준]

엔티티가 `id = UuidV7.next()`, `createdAt = Instant.now()`를 필드 초기값으로 갖는다(`notice/repository/dto/NoticeEntity.java:17, 50, 53`, `course/repository/dto/CourseEntity.java:18, 45, 51, 54`). MyBatis가 조회한 행마다 쓰지 않을 UUID와 시각을 생성하고, SELECT에서 컬럼이 빠지면 null이 아니라 그럴듯한 값(방금 시각, 새 ID)이 들어간다. CLAUDE.md는 "컬럼이 빠지면 오류 없이 값만 빈다"고 하지만 이 필드들은 비지도 않는다. 저장할 때의 기본값과 조회 결과가 한 클래스에 있어서 생기는 일이다.

대안: 초기값은 Service의 private `insert`가 채우고 엔티티는 값만 담는다. "수정 일시를 넣는 일은 Service의 private 메서드가 한다"와 같은 방향이다.

### 2.7 조회로 확인하고 저장하는 중복 검사 [기준, 이식]

이메일, 역할 코드, 과정의 버전 번호, 이미 등록한 프로젝트를 모두 "조회로 확인한 뒤 저장"한다. 동시 요청이면 DB의 제약에 걸리고, `common/web/GlobalExceptionHandler.java:190-194`가 모든 무결성 위반을 400(`COMMON_VALIDATION_FAILED`, 필드 `body`, 사유 `COMMON_CONSTRAINT_VIOLATION`)으로 변환한다.

- 같은 상황이 본문의 확인을 통과했는지에 따라 다른 오류 코드가 된다.
- 서버의 버그(NOT NULL 컬럼을 채우지 않음)도 클라이언트의 오류가 되고 경고 로그만 남는다.
- 이메일은 Service가 대소문자를 구분하지 않고 확인하는데(`mapper/identity/UserMapper.xml:56`) DB의 유일 제약은 구분한다(`db/schema.sql`의 `UNIQUE (EMAIL)`). 동시 요청으로 대소문자만 다른 두 계정이 저장되면 그 뒤 `selectByEmail`이 두 행을 반환해 로그인이 500이 된다(코드를 읽고 판단했다).
- 마지막 권한 관리자의 보호는 "저장하고, 확인하고, 예외로 되돌린다"이다(`UserService.java:148-153, 306-310, 340-346`, `RoleService.java:149-155`). CLAUDE.md의 순서(검증 뒤에 저장)와 다르고, 잠금이 없어 두 요청이 각각 통과할 수 있다.

책의 예제라면 "동시 요청은 DB의 제약에 맡긴다"고 적어 두는 것도 방법이다. 다만 그렇게 적으려면 제약이 규칙과 같아야 한다(`UNIQUE (LOWER(EMAIL))`).

### 2.8 Service가 받는 객체 [기준의 귀결]

- `UserImportRequest`가 `MultipartFile`을 갖고 Service가 그대로 받는다. `CsvUtil.read(MultipartFile)`, `FileResponseUtil`의 `ResponseEntity`까지 웹의 타입이 `service`와 `common.file`에 들어왔다. "Service는 Controller가 받은 요청 객체를 그대로 받는다"를 지킨 결과이다. 요청 DTO에 springdoc 애너테이션이 붙는 것과 같은 종류의 타협이므로, 받아들인다면 CLAUDE.md에 적어 둘 일이다.
- `CourseService.publish(CourseSourceRequest source, CoursePublishRequest request)`(`course/service/CourseService.java:204`)는 요청 객체가 둘이고, `CourseSourceRequest`는 API의 요청이 아닌데 이름이 `Request`이다. 중첩 목록에는 `@Valid`가 없어 최상위 필드만 검증된다(`course/service/dto/CourseSourceRequest.java:45-55`). "다른 모듈이 불러도 검증되게"라는 규칙의 취지를 반만 따른다. 모듈 사이에 주고받는 객체의 이름과 검증 범위에 대한 규칙이 기준에 없다.

### 2.9 권한 코드가 기능을 구분하지 못한다 [기준, 정의서 6.3]

`notice:read` 하나가 공지 관리의 조회(`/notices`)와 게시된 공지의 조회(`/published-notices`)를 함께 연다. 실제 서버에서 학습자로 `/notices`를 호출하면 403이 아니라 200에 0건이다(확인했다). 조회 조건을 운영자로 한정해서 데이터가 새지는 않는다. 그러나 권한 표만 보고 "학습자는 공지 관리 목록을 호출할 수 없다"고 말할 수 없고, 범위를 한정하는 한 줄(`NoticeService.java:73-75`)이 유일한 방어이다.

## 3. 결함과 위험

| 번호 | 정도 | 구분 | 내용 | 위치 |
|---|---|---|---|---|
| 1 | 높음 | 이식 | 시드가 필수 기준 데이터(권한 89개, 기본 역할 9개)와 개발용 계정 10개를 한 스위치(`app.seed.enabled`)로 묶는다. 기본값이 true라 postgres 프로파일에서도 공통 비밀번호의 관리자 계정이 생성되고, 끄면 역할이 없어 계정 생성이 500이 된다 | `identity/seed/DataSeeder.java:35, 57-78`, `application.yml` |
| 2 | 중간 | 이식 | `QuestionValidator`가 선택지 번호 `"01"`, `"+1"`, `" 1 "`을 통과시키고 정규화하지 않는다. 정답과 답안을 문자열로 비교하면 채점이 틀린다. 학습 모듈을 이식하기 전에 수정해야 한다 | `course/common/QuestionValidator.java:106-113` |
| 3 | 중간 | 기준 | `UuidV7.next()`는 같은 밀리초 안에서 순서가 보장되지 않는다. 모든 목록의 보조 정렬 `ID DESC`는 결정적이지만 생성한 순서는 아니다. 이를 생성 순서로 가정한 테스트 하나가 병합 뒤에 실제로 실패해 수정했다. **리뷰 뒤에 수정함**: `UuidV7`이 같은 밀리초에 생성한 값도 생성한 순서대로 커지게 변경했다(basic-modern에도 반영). `NoticeE2ETest`의 이력 순서 확인이 가끔 실패하던 원인이었다 | `common/util/UuidV7.java:14-26`(수정 전) |
| 4 | 중간 | 이식 | 마지막 권한 관리자 보호와 이메일 유일성이 동시 요청에서 깨질 수 있다(2.7) | 2.7 참고 |
| 5 | 중간 | 기반 | 정의서 1.3의 표에 없는 사유 코드 10개를 추가했다(`COMMON_EMAIL`, `PATTERN`, `NOT_EMPTY`, `POSITIVE`, `DECIMAL_MIN`, `DECIMAL_MAX`, `DUPLICATE_VALUE`, `INVALID_REFERENCE`, `NOT_ALLOWED_VALUE`, `LIMIT_EXCEEDED`). 정의서는 수정하지 않았으므로 코드와 정의서가 어긋나 있다. 뒤의 둘은 뜻이 넓어 클라이언트가 이유를 알 수 없다(선택지가 2개 미만이면 `NOT_ALLOWED_VALUE`) | `common/error/CommonErrorCode.java`, `QuestionValidator.java:69-74` |
| 6 | 낮음 | 기준 | `COMMON_SIZE`의 문장이 "{max}자 이하여야 합니다"인데 목록의 개수 제한(`roleIds` 50개)에도 쓰인다(에이전트가 보고했고 메시지 파일로 확인했다) | `messages/common.properties:20` |
| 7 | 낮음 | 이식 | 로그인이 없는 계정이면 비밀번호 대조를 건너뛴다. 응답 시간으로 계정이 있는지 알 수 있다. `AuthExceptions`의 주석은 "존재 여부가 드러나지 않게"라고 한다 | `identity/service/AuthService.java:55-59` |
| 8 | 낮음 | 이식 | 역할이 하나라도 있으면 시드를 건너뛴다. 코드에 권한을 추가해도 기존 DB에는 반영되지 않아 그 권한은 아무도 갖지 못한다 | `DataSeeder.java:57-59` |
| 9 | 낮음 | 기반 | SYSTEM 주체로 `@RequirePermission` 메서드를 부르면 403이 아니라 401이 된다. 프로그래밍 오류가 "인증되지 않음"으로 보인다 | `security/PermissionDeniedHandler.java:27` |
| 10 | 낮음 | 기반 | 추출 건수가 상한을 넘었을 때의 오류 필드가 `format`이다. `CsvUtil` 하나가 형식 검사, 상한 검사, 파일 생성, 모드 변환, 파일 읽기를 모두 한다 | `common/file/CsvUtil.java` |
| 11 | 낮음 | 기준 | 허용하지 않는 HTTP 메서드(405)도 404를 반환한다. 의도한 것인지 확인이 필요하다 | `GlobalExceptionHandler.java:196-199` |
| 12 | 낮음 | 기준 | 검색어의 `%`, `_`를 이스케이프하지 않는다 | `NoticeMapper.xml:85`, `PublishedNoticeMapper.xml:22`, `CourseMapper.xml:80`, `UserMapper.xml:67`, `RoleMapper.xml:67` |
| 13 | 낮음 | 이식 | 추출이 목록 SQL을 50,001건으로 재사용해 엔티티를 모두 메모리에 올린다. 사용자 목록은 쓰지 않는 `PASSWORD_HASH`까지 조회한다 | `CourseService.java:107-114`, `UserMapper.xml:89` |
| 14 | 낮음 | 이식 | `RoleService.delete`는 삭제된 행 수를 확인하지 않는다(공지는 0행이면 `invalidState`). `AuthService.getContext`는 DB를 조회하지 않는데 트랜잭션을 연다 | `RoleService.java:193-211`, `AuthService.java:70-74` |

## 4. 같은 일을 두 가지로 하는 곳

- `toResponse`가 `NoticeService`에서만 static이 아니다(`NoticeService.java:255`). CLAUDE.md는 private static이라고 한다. [기준]
- 매퍼가 하나인데 `ClassService`만 필드 이름이 `classMapper`이다. [기준]
- `NoticeService.searchHistories`가 private 메서드들 뒤(289행)에 있다. 공개 메서드와 private 메서드의 자리에 대한 규칙이 없다. [기준]
- 시계가 둘이다. 대부분 애플리케이션의 시계(`Instant.now()`)인데 읽음 기록만 DB의 시계이다(`PublishedNoticeMapper.xml:89`의 `CURRENT_TIMESTAMP`). [기준]
- 추출의 페이지를 과정은 `new PageQuery<>(0, MAX_ROWS + 1, CourseSort.PUBLISHED_AT_DESC)`, 사용자는 `PageQuery.of(0, MAX_ROWS + 1, UserSort.class, null)`, 역할 부여 현황은 매퍼에 숫자를 직접 넘긴다. 기반에 공통 도우미를 두지 않아서 생긴 차이이다. [기반]
- 중복 오류의 모양이 둘이다. 역할 코드는 최상위 `COMMON_DUPLICATE_CODE`, 이메일은 검증 오류의 사유이다. 코드가 아니라 정의서 1.3과 6.6이 그렇게 정했다. [정의서]

## 5. 지켜진 것

- 상태를 변경하는 저장은 모두 `expectedStatus`로 0행을 확인하고 `invalidState`를 던진다(과정의 수정, 사용 중단).
- 없을 때와 범위 밖일 때의 404가 같은 메서드로 생성된다.
- Controller는 전달만 하고 메서드 이름이 Service와 같다.
- 에이전트는 main 코드를 일부러 틀리게 변경해 테스트가 실패하는지 확인했다고 보고했다(과정 여덟 곳, 사용자와 역할 네 곳). 내가 다시 해 보지는 않았다.

## 6. 내가 정한 것에 대한 평가

- 권한 선언 셋(2.1)과 `security` ↔ `identity` 순환(2.4)은 "기준을 수정하지 않고 이식한다"를 우선해서 생긴 타협이다. 기준의 규칙이 충돌한다는 사실을 타협으로 덮은 셈이라, 드러내고 방향을 정하는 편이 맞다.
- 사유 코드 10개(3절 5번)는 정의서를 수정하지 않기로 한 상태에서 추가했다. 정의서에 반영하거나 코드를 줄여야 한다.
- 사용량의 제약으로 설계를 검토하는 단계를 건너뛰고 이식을 시작했다. 위의 문제 가운데 2.1, 2.4, 추출 도우미는 그 단계에서 걸러졌어야 한다.

## 7. 확인한 것과 확인하지 못한 것

확인한 것

- `./gradlew cleanTest build`: 성공, 테스트 436개 통과(H2). 순서에 기대던 테스트를 수정한 뒤 전체 실행 두 번 모두 통과했다.
- 실제 서버를 띄워 시드 계정으로 호출했다. 로그인, 내 권한 조회, 사용자 10명, 역할 9개, 권한 89개, 권한이 없는 호출의 403과 `details.permission`, 토큰이 없는 호출의 401, 공지 작성 → 게시 → 학습자의 조회 → 읽음 처리, API 문서의 경로 24개.
- basic-modern(`lms-api-basic`)과 `lms-api-v2`는 수정하지 않았다(`git status`가 비어 있다). 리뷰한 시점의 사실이다. 그 뒤 사용자의 승인으로 basic-modern의 `NoticeController.update`(문서의 성공 응답)와 `UuidV7`(같은 밀리초의 순서)을 수정했고 `lms-api-v2`는 그대로이다.

확인하지 못한 것

- 테스트 코드 6,500여 줄은 다 읽지 않았다. 이름과 단계 주석의 관례는 grep으로 확인했고, 내용은 실패한 테스트 하나와 그 주변만 읽었다. 테스트의 품질에 대한 판단은 이 리뷰에 없다.
- PostgreSQL에서는 실행하지 않았다. `STRING_AGG`, `ON CONFLICT`, JSONB 저장은 H2의 PostgreSQL 모드에서만 확인되었다.
- 동시 요청에 대한 지적(2.7, 3절 4번)과 2.1의 403은 코드를 읽고 판단한 것이며 재현하지 않았다.
- 영어 메시지의 문장은 읽지 않았다.

## 8. 나머지 모듈을 이식하기 전에 정하면 좋은 것

1. 2.1의 방향. 나머지 모듈은 지금의 설계(권한 선언 셋, 이벤트 둘)로 이식한다. 방향을 변경하면 그 모듈들의 판단 메서드와 호출하는 쪽을 함께 수정해야 한다.
2. 2.2의 목록 범위 SQL. 수강, 과제, 시험, 설문의 목록이 모두 같은 조건을 쓴다.
3. 3절 1번(시드)과 2번(선택지 번호)은 방향과 관계없이 수정할 수 있다.

## 9. 결정과 반영

리뷰의 항목마다 사용자가 내린 결정과 반영한 내용이다(2026-12-25). 결정은 이 프로젝트에만 반영했고 basic-modern과 설계 문서는 수정하지 않았다. 1~8절은 리뷰한 시점의 기록이라 그대로 두었다. 거기 적힌 파일과 줄 번호는 반영하기 전의 것이다.

### 9.1 기준(2절)

| 항목 | 결정 | 반영한 내용 |
|---|---|---|
| 2.1 권한을 확인하지 않는 통로 | b안으로 한다 | 다른 모듈이 묻는 판단을 Service에서 떼어 `{Entity}Checker` 빈 7개로 옮겼다. `ClassChecker`(`isOperator`, `isInstructor`, `isStaff`), `EnrollmentChecker`(`isEnrolled`, `isOwnEnrolled`, `isOwner`, `isProgressSatisfied`), `CourseChecker`(`isCodeUsed`), `UserChecker`(`isAssignable`), `AssignmentChecker`, `ExamChecker`, `SurveyChecker`(수료 조건)이다. 권한 선언이 없고 현재 사용자를 읽지 않으며 자기 모듈의 매퍼만 주입받는다. 선언의 수는 `@PublicApi` 7→3(로그인, 내 권한 조회, 인증에 쓰는 조회), `@RequireSystem` 9→5, `@RequirePermission` 131→126이 되었다. 쓰는 곳이 없어진 `isPublished`는 삭제했다 |
| 2.2 접근 판단이 두 가지 방식 | 규칙을 수정한다 | "단건의 판단은 `{Entity}Checker`에 묻고, 목록의 범위는 SQL이 그 모듈의 테이블을 읽는다. 읽어도 되는 테이블과 조건은 문서에 적는다"를 `CLAUDE.md`에 적고 표("다른 모듈의 테이블을 읽는 SQL")를 추가했다. SQL은 수정하지 않았다 |
| 2.3 주입 규칙 | 대안대로 한다 | static은 상태가 없고 스프링 빈이 필요 없는 것으로 한정했다. 가져오기 검증기 셋(`UserImportValidator`, `LessonImportValidator`, `DevCurriculumImportValidator`)은 스프링의 검증기를 주입받는 빈이 되었다. 예외 처리와 검증기 셋에 따로 있던, 위반을 `FieldViolation`으로 변환하는 코드는 `common.validation.ConstraintViolationUtil` 하나가 되었다. `hasPermissionManager()` 두 벌은 `PermissionManagerChecker.exists()`가 되었고 `RoleService`는 `UserMapper`를 주입받지 않는다 |
| 2.4 순환 | 인터페이스로 푼다 | `security.CurrentUserLoader`를 두고 `identity`의 `AuthService`가 구현한다. `security`에서 `identity`를 참조하는 곳은 없다. 두 벌의 정의(`PermissionCatalog`)는 9.4의 1번이다 |
| 2.5 resultMap | `CourseService.get`은 그대로 두고 `UserService.toResponses`는 구조를 변경한다 | 역할 조회를 `search`, `create`, `update` 본문의 단계로 옮기고 결과를 `private static toResponses(users, userRoles)`에 넘긴다. 같은 모양이던 `ClassService`(담당자)와 `DevCurriculumService`(커리큘럼의 여섯 조회)도 맞췄다. 규칙은 `CLAUDE.md`의 "Controller와 Service"에 적었다 |
| 2.6 엔티티 초기값 | Service의 insert가 넣는다 | 엔티티 38개에서 필드 초기값 126줄을 삭제했다. ID, 등록 일시와 수정 일시, 초기 상태, 기본값은 Service의 private 메서드가 넣고 시드(`DataSeeder`)도 직접 넣는다 |
| 2.8 (1) | `MultipartFile`은 예외로 허용한다 | 코드는 그대로이고 `CLAUDE.md`에 예외로 적었다 |
| 2.8 (2) | `Request`가 아닌 이름으로 변경하고, 모듈 간 호출에는 받는 모듈의 요청 객체를 둔다 | `CourseSourceRequest`는 `CourseContent`가 되었다. 과정 모듈의 `CoursePublishRequest`(프로젝트 ID, 개정 대상, 등록 옵션, 등록할 내용)를 개발 모듈이 채워 `CourseService.publish(request)` 하나로 부른다. API의 본문은 개발 모듈의 `CourseDevProjectPublishRequest`가 되었다. JSON은 같고 API 문서의 스키마 이름만 달라졌다 |
| 2.9 | 그대로 둔다 | 변경하지 않았다 |

### 9.2 결함과 위험(3절)

| 번호 | 결정 | 반영한 내용 |
|---|---|---|
| 1 시드 | 예시 데이터로 보면 괜찮다는 의견 | 변경하지 않았다. 9.4의 3번 |
| 2 선택지 번호 | 로직을 보완한다 | `QuestionValidator`가 `[1-9][0-9]*`이고 선택지 수 이하인 표기만 통과시킨다. `01`, `+1`, 앞뒤에 공백이 있는 번호, 전각 숫자는 입력 오류이다. 채점(`ExamScoreCalculator`)은 저장된 값이 숫자가 아니어도 예외 없이 오답으로 처리한다 |
| 3, 4, 5 | 알았다 | 변경하지 않았다 |
| 6 `COMMON_SIZE` | 수정했는지 물었다 | 수정하지 않은 상태이다. 9.4의 4번 |
| 7 없는 계정의 로그인 | 건너뛴다 | 변경하지 않았다 |
| 8 시드를 건너뛰는 조건 | 그대로 둔다 | 변경하지 않았다 |
| 9 SYSTEM 주체의 401 | 따로 이야기한다 | 변경하지 않았다. 9.4의 5번 |
| 10 추출 상한의 오류 필드 | 그대로 둔다 | 변경하지 않았다 |
| 11 405 | 프레임워크가 처리하면 삭제하고, 아니면 추가한다 | 추가했다. `GlobalExceptionHandler`에 모든 예외를 500으로 변환하는 처리(`Exception.class`)가 있어, 따로 처리하지 않으면 프레임워크의 기본 처리까지 가지 못하고 500이 된다(처리를 삭제하고 테스트로 확인했다). 전에는 404로 변환했고 이제 405(`COMMON_METHOD_NOT_ALLOWED`, `Allow` 헤더, `details.method`)이다 |
| 12 검색어의 `%`, `_` | 구현한다 | `LikeUtil.contains`로 패턴을 생성하고 LIKE 13곳에 모두 `ESCAPE '\'`를 붙였다 |
| 13 (1) 추출의 메모리 | 그대로 둔다 | 변경하지 않았다 |
| 13 (2) 비밀번호 해시 | 조회에서 제외한다 | `UserMapper.selectById`, `selectList`에서 `PASSWORD_HASH`를 뺐다. 로그인에 쓰는 `selectByEmail`만 읽는다 |
| 14 (1) `RoleService.delete` | 그대로 둔다 | 변경하지 않았다 |
| 14 (2) `getContext`의 트랜잭션 | 제외한다 | 메서드의 `@Transactional`과 `AuthService` 클래스의 선언을 삭제했다. 클래스의 선언이 남으면 읽기/쓰기 트랜잭션이 열리기 때문이다. `login`과 `loadCurrentUser`는 메서드에 선언이 있다 |

### 9.3 같은 일을 두 가지로 하는 곳(4절)

- `toResponse`: `NoticeService`의 변환 메서드를 `private static`으로 변경했다.
- `classMapper`: 질문이었다. 9.4의 6번이다.
- 메서드의 위치: "private 메서드는 그것을 사용하는 public 메서드의 뒤에 둔다. 여럿이 사용하면 그 가운데 마지막 메서드의 뒤에 둔다"로 적고 Service 19개를 맞췄다. 위치만 옮긴 커밋을 따로 두었다.
- 시계: 읽음 기록의 `CURRENT_TIMESTAMP`를 삭제하고 `PublishedNoticeService.markRead`가 시각을 넘긴다. SQL에 DB의 시계는 남지 않았다.
- 추출의 페이지: `PageQuery.forExport(정렬 enum)`과 `forExport()`로 통일했다.
- 중복 오류의 모양: 둘 다 두기로 했다. 변경하지 않았다.

### 9.4 미뤘다가 결정한 것과 남은 것

1. 권한 상수의 두 벌(2.4). 규칙을 변경해 권한 상수를 `security.Permissions` 한 곳에 모았다. 모듈의 `{Entity}Permissions` 18개를 삭제하고 사용처 488곳을 `Permissions.X`로 변경했다. `PermissionCatalog`는 문자열을 다시 적지 않고 그 상수를 참조하므로 두 벌이 없어졌다. 상수 이름은 권한 코드를 대문자로 적고 `:`을 `_`로 변경한 것이다(옛 `NoticePermissions.MARK_READ`는 `Permissions.NOTICE_READ_CREATE`). 한 클래스에 모은 것과 이름의 규칙은 작업자가 정했다. 근거는 역할 코드(`Roles`)가 이미 `security`의 한 클래스라는 것이다.
2. 이메일의 유일성(2.7). 이메일을 소문자로 저장하고 소문자로 찾는다(`EmailUtil.normalize`). 계정 생성, 일괄 등록, 로그인이 같은 변환을 쓴다. `UNIQUE (EMAIL)`은 그대로이고 `selectByEmail`의 `LOWER`를 삭제했다. 대소문자가 섞인 이메일이 이미 저장된 DB에 적용하려면 먼저 소문자로 변경해야 한다(이 프로젝트는 H2 인메모리라 해당하지 않는다).
3. 시드(3절 1번). 예시 데이터로 보고 그대로 둔다. 권한과 기본 역할은 여전히 개발용 계정과 같은 스위치에 있다. 시스템 계정만 시드와 따로 항상 저장한다.
4. `COMMON_SIZE`의 문장(3절 6번). 그대로 둔다. "{max}자 이하여야 합니다"가 목록의 개수 제한 다섯 곳에도 쓰인다.
5. 시스템 처리의 권한(3절 9번). 시스템 계정으로 정했다. 배치와 이벤트 처리가 사용자의 기능을 재사용할 때에도 권한을 확인하게 하려는 것이다.
   - 시스템 계정은 `USERS`의 한 행이고(`security.SystemAccount`. ID는 고정값) 전체 범위 역할 넷을 실제로 부여받는다. `SystemRunner`(빈)가 그 계정을 `CurrentUserLoader`로 읽어 현재 사용자로 넣는다. 그래서 `@RequirePermission`, `{Entity}AccessChecker`의 범위 판단, 작성자 컬럼의 기록이 코드 변경 없이 사용자의 요청과 같은 경로로 처리된다. `SystemContextUtil`은 삭제했다.
   - 시스템 계정에 없는 권한이 필요한 기능을 부르면 사용자와 같이 403이다(전에는 현재 사용자가 없어 401이었다).
   - `@RequireSystem`은 남겼다. "시스템 계정으로 실행한 호출만 통과한다"는 선언이고, 수료 판정과 수료 처리, 수강 기간 만료, 시험 만료 자동 제출이 쓴다. 사용자의 기능과 흐름이 달라 따로 둔 메서드들이다.
   - 계정은 `SystemAccountInitializer`가 시작할 때 저장한다(시드와 관계없이 항상. `DataSeeder` 다음). 로그인할 수 없고, 계정 관리 기능으로 이름, 상태, 역할을 변경할 수 없다(400 `COMMON_SYSTEM_ACCOUNT_PROTECTED`).
   - 남는 점 1. 전체 범위 역할 넷의 권한은 업무 권한 76개 가운데 42개이다(조회, 개설, 담당자 지정, 추출, 공지와 설문의 관리 위주). 운영 권한(`class:update`, `class:close`, `enrollment:approve`, `enrollment:cancel`, 차시와 과제와 시험의 생성, 수정, 삭제)은 `COURSE_OPERATOR`의 것이라 시스템 계정에 없다. 과정 운영자 역할을 함께 부여할지 물었고 지금대로 두기로 했다. 지금은 시스템 계정으로 사용자의 기능을 부르는 코드가 없다. 시스템이 그 기능을 쓰게 되면 `SystemAccount.ROLES`에 역할을 추가한다(한 줄이고, 다음에 시작할 때 부여된다).
   - 남는 점 2. 시스템 계정이 DB에서 삭제되거나 비활성이 되면 배치와 이벤트 처리가 예외로 실패한다. 학습 활동의 이벤트는 요청의 트랜잭션 안에서 처리하므로 그 요청도 500으로 롤백된다. API로는 그 상태가 될 수 없고 DB를 직접 수정했을 때만 생긴다.
   - 남는 점 3. `system@example.com`을 이미 쓰는 사용자가 있는 DB에서는 시작할 때 유일성 오류로 실패한다.
   - 남는 점 4. 배치와 이벤트 처리가 실행될 때마다 시스템 계정의 역할과 권한을 조회한다(요청마다 현재 사용자를 읽는 것과 같은 조회 두 개). 학습 활동을 저장하는 요청마다 한 번씩 더해진다.
6. `classMapper`(4절). 매퍼가 하나면 필드 이름을 `mapper`로 쓴다는 규칙에 대한 지적이고 대상은 basic-modern의 `ClassService`이다. 이 프로젝트의 `ClassService`는 매퍼가 여럿이라 해당하지 않는다.
7. 이 결정들을 basic-modern에 반영할지는 정하지 않았다.
8. 415와 406. `Content-Type: text/plain`인 요청은 500(`COMMON_INTERNAL_ERROR`)이고 `Accept: application/xml`인 요청은 본문 없는 500이다(실제 서버에서 확인했다). 405와 같은 원인이다. 처리하려면 API 정의서에 없는 오류 코드가 필요해 수정하지 않았다.

### 9.5 달라진 동작

- 판단을 묻는 호출은 묻는 사용자의 권한과 상관없이 답한다. 전에는 `class:read`나 `course:read`가 없는 사용자의 요청에서 판단을 묻다가 403이 될 수 있었다.
- 검색어의 `%`, `_`, `\`는 그 문자로 찾는다. 전에는 `%`만 입력하면 모든 행이 조회되었다.
- 객관식의 정답과 답안에 앞뒤 공백이 있으면 입력 오류이다. 전에는 공백을 제거하고 저장했다. 단답형과 서술형은 전과 같이 제거하고 저장한다.
- 저장된 객관식 답안이 숫자가 아니면 제출이 실패하지 않고 그 문항이 오답이 된다.
- 허용하지 않는 HTTP 메서드는 404가 아니라 405이다.
- 생성할 때 등록 일시와 수정 일시가 정확히 같은 값이다. 읽음 기록의 시각은 DB가 아니라 애플리케이션의 시계이다.
- `UserMapper.selectById`와 `selectList`가 반환하는 `UserEntity`의 `passwordHash`는 null이다.
- API 문서에서 과정 등록 본문의 스키마 이름이 `CoursePublishRequest`에서 `CourseDevProjectPublishRequest`로 달라졌다. API 124개의 경로와 그 밖의 스키마는 같다.
- 이메일은 소문자로 저장되고 응답에도 소문자로 조회된다. 전에는 입력한 표기 그대로 저장했다.
- 사용자 목록과 추출에 시스템 계정이 한 명 조회된다. 시드를 꺼도 `USERS`에 시스템 계정 한 행이 있다.
- 시스템 계정을 수정하거나 그 역할을 교체, 회수하면 400(`COMMON_SYSTEM_ACCOUNT_PROTECTED`)이다. 시스템 계정의 이메일로 로그인하면 401이다.
- 시스템 처리 중의 현재 사용자는 시스템 계정이다. 전에는 현재 사용자가 없어 읽으면 401이었다.

### 9.6 설계 문서에서 수정이 필요한 곳

설계 문서는 수정하지 않았다.

- API 정의서 1.4의 "Service 간 호출" 문장. 다른 모듈이 묻는 판단은 권한을 확인하지 않는 `{Entity}Checker`가 답한다.
- API 정의서 1.3의 표. 405(`COMMON_METHOD_NOT_ALLOWED`)와 `COMMON_SYSTEM_ACCOUNT_PROTECTED`가 없다.
- API 정의서 7장. "사용자 권한을 검사하지 않고 `SYSTEM` 주체로 명시해서 실행하며, 허용 대상은 이 장에 정리한 네 가지로 한정한다"는 문장. 지금은 시스템 계정으로 실행하고 그 계정의 권한을 확인한다. 네 가지는 "시스템만 실행할 수 있는 처리"로 남고, 그 밖의 기능은 시스템 계정이 권한을 가졌으면 쓸 수 있다.
- API 정의서 6.2, 6.4. 시스템 계정과 그 계정이 가진 역할(전체 범위 역할 넷), 로그인과 변경을 막는 규칙이 없다.
- 엔티티 정의서의 사용자. 이메일을 소문자로 저장한다는 것이 없다.

### 9.7 확인한 것과 확인하지 못한 것

- 전체 빌드: 테스트 1,468개, 실패 0, 건너뜀 0(반영 전 1,433개. 9.4의 1, 2, 5번을 반영하기 전 1,453개).
- 실제 서버(H2): 기동, API 문서 조회, `scripts/smoke/smoke.py`의 확인 660개 통과, 실패 0, 건너뜀 0(12월 26일 0시 42분, 배치 포함). 시스템 계정으로 변경한 뒤 배치 둘과 수료 판정의 이벤트 처리가 실제 서버에서 실행되는 것을 이 실행으로 확인했다. 사용자 수의 확인을 10명에서 11명으로 수정했고 확인 7개를 추가했다(시스템 계정의 보호 3, 계정의 역할 1, 대소문자만 다른 이메일의 중복 1, 대소문자가 다른 이메일의 로그인 1, 시스템 계정의 로그인 1).
- API 문서: 9.4의 1, 2, 5번을 반영하기 전과 비교해 API 124개와 스키마 151개가 같고 설명 4곳만 달라졌다(이메일의 설명, 사용자 수정과 역할 교체, 회수의 400).
- 이메일(9.4의 2번)은 테스트를 먼저 수정해 6개가 실패하는 것을 본 뒤 구현했다. 시스템 계정(5번)은 구현한 뒤에 테스트를 작성했다. 대신 구현 네 곳(보호 규칙, 로그인 차단, 인증 정보에 담는 권한, 역할 부여)을 일부러 되돌려 새 테스트 9개가 실패하는 것을 확인하고 원래대로 되돌렸다.
- 검색으로 확인한 것: 엔티티의 필드 초기값 0줄, 권한 선언이 없는 Service 공개 메서드 0개, `security`에서 `identity`를 참조하는 곳 0, `ESCAPE`가 없는 LIKE 0, SQL의 DB 시계 0.
- 메서드의 위치는 스크립트로 확인했다. 이름과 파라미터 수가 같아 스크립트가 구분하지 못한 32개는 직접 확인했다.
- 초기값을 삭제한 모듈마다, 생성 유스케이스의 테스트에 확인을 먼저 넣고 초기값만 삭제했을 때 실패하는 것을 본 뒤 Service를 수정했다(작업자의 보고).
- PostgreSQL에서는 실행하지 않았다. `ESCAPE '\'`와 새 SQL은 H2의 PostgreSQL 모드에서만 확인했다.
- 개발, 차수, 학습, 설문, 수료 모듈은 여전히 리뷰하지 않았다. 이번에는 결정을 그 모듈들에 일관되게 적용했을 뿐이다.
