# basic-modern-onetime-peek

## 개요

온라인 교육 사이트(LMS) API 서버의 예제 코드이다. basic-modern(`lms-api-basic`, 공지 기능으로 코드 구조와 규칙을 다듬은 프로젝트)을 복제하고, `lms-api-v2`에 남아 있는 기능을 같은 기준으로 이식해 보는 일회성 프로젝트이다. 기준이 전체 기능에서도 유지되는지 미리 확인하는 것이 목적이다. 공지 모듈의 main 코드는 basic-modern(커밋 `5a6436f`)에서 시작했고, 코드 리뷰의 결정을 반영하면서 달라졌다. 이식하면서 새로 정한 것은 아래 "이 프로젝트에서 추가한 것"에, 기준에 대한 평가와 항목마다의 결정은 `CODE-REVIEW.md`에 적는다.

설계 문서는 `D:\11_집필\261213_예제기능설계`에 있다(GitHub `wharup/example-lms-doc-test`, 이 코드는 `wharup/example-lms-test`). 둘은 별도 저장소이다. API는 `04. API 정의서.md`, 엔티티는 `03. 엔티티 정의서.md`를 따른다. 공지는 API 정의서 5장 ⑳~㉙와 ㊱(삭제)이고, 오류 응답은 1.3, 접근 제어 원칙은 6.2, 권한 코드는 6.3이다. API의 요청, 응답, 오류 코드를 변경하면 정의서도 함께 수정한다.

## 기술 구성

- Java 25, Spring Boot 4.2, Gradle
- MyBatis(매퍼 인터페이스와 XML), H2 인메모리(PostgreSQL 모드), 운영 DB는 PostgreSQL
- Spring Security(JWT 리소스 서버, 메서드 보안), Bean Validation, Jackson 3(`tools.jackson`), springdoc, Lombok
- 기본키는 UUIDv7, 시각은 `Instant`(DB는 `TIMESTAMP WITH TIME ZONE`). 요청은 오프셋을 포함한 ISO 8601로 받고 응답은 UTC(`Z`)로 낸다. 서버는 JVM이나 Jackson의 시간대를 정하지 않는다
- `UuidV7`은 같은 밀리초에 생성한 값도 생성한 순서대로 커지게 한다. 그래서 목록의 보조 정렬 `ID DESC`가 생성한 순서와 같다. 이 순서는 한 서버(JVM) 안에서만 보장한다.

## 명령

- 테스트: `./gradlew test --console=plain`
- 테스트가 끝나면 `./gradlew --stop`으로 데몬을 내린다.
- 전체 컨텍스트를 띄우는 테스트(`@SpringBootTest`)는 테스트마다 다른 H2 DB 이름을 준다. 같은 JVM에서 인메모리 DB를 공유하므로 이름이 같으면 스키마 생성이 충돌한다.
- 실제 서버 확인: 서버를 새로 시작한 뒤 `python scripts/smoke/smoke.py`를 실행한다. 실제 HTTP와 JWT 로그인, 기본 데이터로 전체 모듈의 흐름을 순서대로 호출한다(확인 660개. 배치 두 가지를 빼면 636개). 실행 방법과 환경 변수는 스크립트의 맨 위에 있다. 기본 데이터만 있는 상태에서 시작해야 하므로 실행할 때마다 서버를 다시 시작한다.

## 패키지 구조

```
com.example.lms
├─ common
│   ├─ error           오류 코드, 예외, 오류 응답
│   ├─ paging          페이지, 정렬
│   ├─ validation      검증 애너테이션과 그 검사
│   ├─ web             예외 처리, 요청의 언어와 시간대, API 문서
│   ├─ file            csv 추출과 가져오기
│   └─ util            JSON, UUID, LIKE 패턴
├─ security    인증, 현재 사용자, 권한 확인, 권한 선언, 권한과 역할의 상수, 시스템 계정
├─ identity    로그인, 사용자, 역할, 권한 목록, 기본 데이터(seed)
├─ course      과정의 등록, 조회, 수정, 사용 중단, 문항의 유형과 검사
├─ development 개발 프로젝트, 개발 커리큘럼, 과정 등록 API
├─ classes     차수, 담당자, 차시, 수강, 차시 진도, 수강 만료 배치(job), 이벤트 클래스
├─ learning    과제, 제출, 시험, 문항, 응시, 답안, 채점, 시험 만료 배치(job), 차수 개설 이벤트의 처리(event)
├─ survey      설문, 문항, 응답, 집계, 차수 개설 이벤트의 처리(event)
├─ completion  수료 판정(service), 과정 종류마다의 수료 기준(policy), 학습 활동 이벤트의 처리(event)
└─ notice
    ├─ common          오류 코드, 예외
    ├─ rest            Controller
    ├─ service         Service, 접근 판단, 다른 모듈이 묻는 판단
    │   └─ dto         요청, 응답 DTO, 정렬 enum
    └─ repository      매퍼
        └─ dto         엔티티, 조회 결과, 조회 조건, enum
```

`identity`, `course`, `development`, `classes`, `learning`, `survey`의 안은 `notice`와 같은 구조이다. 배치는 `{모듈}.job`, 이벤트를 받는 리스너는 `{모듈}.event`에 둔다. `completion`은 API가 없어 `service`, `policy`, `event`만 있다.

`common` 바로 아래에는 클래스를 두지 않는다. 요청 DTO에 붙이는 검증 애너테이션과 그 검사 클래스는 정렬에 관한 것(`SortOptions`)도 `validation`에 둔다. 정렬 값을 검사해 enum으로 변환하는 `SortValidator`는 애너테이션의 검사 클래스가 아니므로 `paging`에 둔다.

매퍼 XML은 `resources/mapper/{모듈}`에, 메시지는 `resources/messages`에 둔다.

## Controller와 Service

- Controller는 요청을 받아 Service에 넘기고 API 문서를 적는 일만 한다. 검증, 접근 제어, 업무 규칙은 Service에 둔다.
- Service는 API의 묶음에 맞춰 나눈다. 공지는 관리(`NoticeService`, `/notices`)와 게시된 공지(`PublishedNoticeService`, `/published-notices`)로 나뉘고 Controller도 같은 단위로 나눈다. 다만 Controller는 경로를 따른다. 읽음 처리(`POST /notices/{noticeId}/notice-reads`)는 경로가 `/notices` 아래라 `NoticeController`에 있고 `PublishedNoticeService.markRead`를 부른다.
- Service의 공개 메서드는 밖에서 들어오는 입구이다. 같은 클래스 안에서 공개 메서드끼리 부르지 않는다. 프록시를 거치지 않아 권한, 검증, 트랜잭션이 적용되지 않기 때문이다. 공통 로직은 private 메서드로 뺀다.
- Service의 private 메서드는 그것을 사용하는 public 메서드의 뒤에 둔다. 여러 public 메서드가 사용하면 그 가운데 마지막 메서드의 뒤에 둔다(`NoticeService.updateStatus`는 `publish`와 `archive`가 사용하므로 `archive`의 뒤에 있다).
- Controller 메서드의 파라미터는 경로의 ID를 빼면 요청 객체 하나로 받는다. Service는 Controller가 받은 요청 객체를 그대로 받는다. 업로드한 파일(`MultipartFile`)은 예외로 요청 객체에 담아 Service가 그대로 받는다(`UserImportRequest`).
- 다른 모듈의 Service에 변경을 요청할 때는 받는 모듈이 그 요청에 필요한 속성만 가진 요청 객체(`{Entity}{동작}Request`)를 정의하고, 부르는 모듈이 그것을 채워 넘긴다. 자기 API가 받은 요청 객체를 다른 모듈에 그대로 넘기지 않으며, 받는 쪽은 요청 객체 하나만 받는다. 과정 등록은 개발 모듈의 API가 `CourseDevProjectPublishRequest`를 받고, 과정 모듈의 `CoursePublishRequest`를 채워 `CourseService.publish(request)`를 부른다. 요청 객체가 아닌 값의 묶음에는 `Request`를 붙이지 않는다(과정으로 등록할 내용은 `CourseContent`).
- DTO와 엔티티는 record가 아니라 class로 정의한다.
- 응답 DTO 이름은 `{Entity}Response`, 목록 응답은 `PageResponse<T>`(필드 `items`)이다.
- DTO는 값만 담는다. 다른 객체로 변환하거나 다른 객체에서 생성하는 메서드(`from`, `to~`)를 두지 않는다. 그래서 DTO는 엔티티나 보조 클래스를 알지 않는다. 엔티티를 응답으로 변환하는 일은 Service의 private static 메서드 `toResponse`가 하고(`NoticeService.toResponse(notice)`, 이력은 `toHistoryResponse(history)`), 요청을 조회 조건으로 변환하는 일은 `createQueryCriteria`가 한다. 응답 DTO에는 `@AllArgsConstructor`를 붙이지 않고 setter로 채운다.
- 변환 메서드(`toResponse`)는 값만 옮긴다. 매퍼나 다른 Service, `{Entity}Checker`를 부르지 않는다. 응답에 함께 담을 값이 조회 SQL의 한 행에 담기지 않거나(사용자의 역할처럼 여러 건인 값) 다른 모듈의 Service로 읽어야 하면 2차 조회를 한다. 그 조회는 공개 메서드 본문의 단계로 적고, 조회한 결과를 `toResponse`에 인자로 넘긴다(`UserService`의 역할 조회).

## 요청의 맥락

요청에 딸려 오는 정보는 두 클래스가 나누어 제공한다. 둘 다 빈이 아니라 static 메서드로 쓴다. 요청마다의 값은 스프링이 스레드에 묶어 둔 곳(`SecurityContextHolder`, `LocaleContextHolder`)에서 읽는다.

- `RequestContextUtil`(`common.web`): 화면이 보낸 상태. 시간대(`getTimeZone()`)이다.
- `UserContextUtil`(`security`): API를 요청한 사용자. `getCurrentUser()`, `getCurrentUserId()`이다. 스프링 시큐리티의 인증 정보는 여기서만 읽는다.

그 사용자가 할 수 있는지는 요청의 맥락이 아니라 판단이며, 아래 "접근 제어"의 `PermissionChecker`와 `{Entity}AccessChecker`가 한다. 현재 사용자가 누구인지는 그 둘에 묻지 않는다.

## 보조 클래스

Service가 주입받는 것은 자기 모듈의 매퍼와 `{Entity}AccessChecker`, 다른 모듈의 Service와 `{Entity}Checker`, 그리고 스프링 빈이어야 하는 보조 기능이다. static 메서드로 쓰는 보조 클래스는 상태가 없고 스프링 빈이 필요 없는 것뿐이다.

- 요청의 맥락: `RequestContextUtil`, `UserContextUtil`
- 권한 확인: `PermissionChecker`(`security`). `@RequirePermission`이 거부되었을 때 쓰인다.
- 스프링 빈(검증기, 메시지, 암호화)이 필요한 보조 기능은 빈으로 두고 주입받는다. static으로 두려고 같은 것을 직접 생성하지 않는다. 가져오는 행을 검증하는 `{Entity}ImportValidator`(`UserImportValidator`, `LessonImportValidator`, `DevCurriculumImportValidator`)는 스프링의 검증기를 주입받는 빈이고, `UserService`는 `PasswordEncoder`와 `ErrorMessages`를 주입받는다.
- 여러 Service가 함께 쓰는 업무 규칙은 Service마다 복사하지 않고 `{이름}Checker` 빈(`service` 패키지)에 둔다. 권한 관리자가 한 명 이상 남는지는 `PermissionManagerChecker.exists()`가 판단하고 `UserService`와 `RoleService`가 저장한 뒤에 묻는다. 남지 않았을 때 예외로 변경을 되돌리는 일은 묻는 쪽이 한다.
- 제약 위반을 오류 항목(`FieldViolation`)으로 변환하는 일은 `common.validation`의 `ConstraintViolationUtil` 한 곳이 한다. API 요청의 검증(`GlobalExceptionHandler`)과 가져오는 행의 검증이 함께 쓰므로 같은 제약의 사유 코드는 어디서나 같다.
- 다른 모듈의 데이터를 읽거나 변경을 요청할 때는 그 모듈의 Service를 부른다. 그 Service의 권한 확인이 그대로 적용된다(`courseService.get`, `courseService.publish`).
- 판단만 필요하면 대상을 통째로 읽어 안을 들여다보지 않고 그 모듈의 `{Entity}Checker`에 묻는다. 어떤 사용자가 그 차수의 운영자인지는 `ClassChecker.isOperator(classId, userId)`로 묻는다. `{Entity}Checker`는 다른 모듈의 질문에 답하는 빈이며 그 대상을 가진 모듈의 `service` 패키지에 둔다. 권한을 확인하지 않고(권한 선언을 붙이지 않는다) 현재 사용자를 읽지 않는다. 누구에 대해 묻는지는 묻는 쪽이 넘긴다. 자기 모듈의 매퍼만 주입받고 boolean만 반환하며, ID의 null은 `@Validated`와 `@NotNull`로 검증한다. 판단을 물었는데 권한 오류가 반환되는 일이 없게 하려는 것이다.
- `{Entity}AccessChecker`는 "현재 사용자가 이 대상을 다룰 수 있는가"를 자기 모듈의 Service에 답하고, `{Entity}Checker`는 "이 사용자(대상)가 ~인가"를 다른 모듈에 답한다.
- 다만 이름처럼 화면에 표시하기만 하는 값은 조회 SQL에서 그 테이블을 조인해 함께 읽는다. 변경 이력의 수정자 이름은 `selectHistoriesByNoticeId`가 `users`를 조인해 읽고 `NoticeHistoryEntity.editorName`에 담는다. ID를 모아 다시 읽지 않는다.
- 목록의 범위(현재 사용자가 조회할 수 있는 행)도 SQL이 그 모듈의 테이블을 직접 읽어 한정한다. 단건의 판단은 `{Entity}Checker`에 묻고, 목록의 범위는 SQL이 읽는다. 다른 모듈의 테이블에서 읽어도 되는 것과 그 조건은 아래 "다른 모듈의 테이블을 읽는 SQL"에 적어 둔다. 거기에 없는 테이블이나 조건을 읽게 되면 먼저 표에 적는다.
- 인증에 쓰는 사용자 정보의 조회는 `security`의 인터페이스 `CurrentUserLoader`로 하고 `identity`의 `AuthService`가 구현한다. `security`의 `AuthContextLoader`가 토큰을 확인한 뒤 부른다. 스프링 시큐리티의 `UserDetailsService`와 같은 방식이며, 그래서 `security`는 다른 모듈을 참조하지 않는다. 인터페이스 메서드의 검증 애너테이션은 인터페이스에만 붙인다.
- JSON: `JsonUtil`. 코드 안에서 값을 JSON 문자열로 저장하거나 읽을 때 쓴다(이력의 스냅샷). API의 요청과 응답을 변환하는 `JsonMapper` 빈과는 별개이다.
- 이름만으로 무엇인지 모호한 static 클래스에는 `Util`을 붙인다. `Checker`, `Validator`처럼 하는 일이 이름에 있으면 붙이지 않는다.
- 이 클래스들은 테스트에서 목으로 대체할 수 없으므로, 현재 사용자는 `SecurityContextHolder`에 넣고 끝난 뒤에 제거한다(`NoticeServiceTest`).

## 접근 제어

권한 확인과 데이터 접근 확인은 서로 독립이며 따로 표현한다.

- 권한: Service의 공개 메서드는 모두 진입점이고 권한 선언을 붙인다. 사용자의 요청은 `@RequirePermission(Permissions.NOTICE_READ)`이다(선언의 종류는 아래 "이 프로젝트에서 추가한 것"). 사용자가 가진 모든 역할의 권한을 합쳐서 판단하며 역할은 따지지 않는다. 권한 문자열은 `security.Permissions`의 상수로 적고 직접 적지 않는다. 권한 코드는 API 정의서 6.3의 한 목록이고 기본 역할의 정의(`PermissionCatalog`)와 여러 모듈이 함께 쓰므로, 역할 코드(`Roles`)와 같이 한 곳에 둔다. 모듈마다 상수 클래스를 두지 않는다. 상수 이름은 권한 코드를 대문자로 적고 `:`을 `_`로 변경한 것이다(`notice:read`는 `NOTICE_READ`, `notice_read:create`는 `NOTICE_READ_CREATE`). 권한을 추가하면 상수와 `Permissions.ALL`에 함께 넣는다.
- 데이터 접근: 접근 판단은 `{Entity}AccessChecker`가 한다. 공지는 `NoticeAccessChecker`(`notice.service`)이다. 다른 모듈의 `{Entity}Checker`에 물어야 하므로 빈이고, 그 대상을 가진 모듈에 둔다. 다른 기능이 생기면 그 모듈에 같은 역할의 클래스를 둔다.
- 판단 메서드는 boolean만 반환하고 응답은 Service의 본문이 던진다. 메서드 본문에서 대상을 읽은 뒤 확인한다(`if (!noticeAccessChecker.canRead(notice)) throw NoticeExceptions.notFound(noticeId)`). 조회용 `canRead(notice)`와 변경용 `canWrite(notice)`로 나눈다. 읽을 수 있는 범위와 수정할 수 있는 범위가 다른 대상이 많기 때문이다. 공지는 두 범위가 같다. 어느 쪽이든 범위 밖이면 같은 404를 쓴다. 판단 메서드는 대상을 그대로 받아, 무엇으로 판단하는지(공지의 차수 ID)를 호출하는 쪽이 몰라도 되게 한다.
- 작성은 아직 대상이 없으므로 작성할 곳에 작성할 수 있는지를 `canCreate(classId)`로 묻는다. 작성할 수 없으면 전체 공지든 차수든 같은 403이다(`NOTICE_CREATE_FORBIDDEN`, `NoticeExceptions.createForbidden(classId)`). 왜 작성할 수 없는지를 본문이 다시 따져 응답을 선택하지 않는다. 없는 차수도 운영하는 차수가 아니므로 같은 403이라 차수의 존재 여부는 드러나지 않는다. 판단은 다른 모듈에 묻더라도 응답은 묻는 쪽이 본문에서 던진다. 목록은 조회 조건을 현재 사용자의 범위로 한정한다.
- 역할을 직접 확인하는 것은 전체 범위 판단뿐이다(`noticeAccessChecker.isNoticeManager()`). 담당 범위는 담당자로 지정되어 있는지만 확인하며, 그 대상을 가진 모듈의 `{Entity}Checker`에 묻는다(`classChecker.isOperator(classId, currentUserId)`). 담당자가 어떻게 저장되어 있는지는 그 모듈과, 목록의 범위를 한정하는 SQL(아래 표)만 안다. 차수의 운영자와 강사는 각각 여러 명일 수 있고(`class_staff`), 그 가운데 한 명이면 담당이다.
- 권한이 없으면 403(`COMMON_FORBIDDEN`, `details.permission`)이다.
- 권한은 있지만 범위 밖이면 대상이 없을 때와 동일한 404 오류를 반환한다. 응답으로 대상의 존재 여부가 드러나지 않게, 두 경우 모두 같은 메서드(`NoticeExceptions.notFound(noticeId)`)로 예외를 생성한다. 모듈의 Service가 던지는 예외는 한 곳에서만 쓰더라도 모두 `{모듈}.common`의 `{Entity}Exceptions`(static)가 생성하고(`notFound`, `invalidState`, `createForbidden`, `notDraft(notice)`, `alreadyArchived`), 던지는 일은 Service의 본문이 한다. Service에서 `new ApiException`을 직접 쓰지 않는다. 오류 코드와 `details`의 이름은 `{Entity}Exceptions`만 안다.
- `@RequirePermission`은 스프링 메서드 보안(`@PreAuthorize` 메타 애너테이션)으로 처리한다.

### 다른 모듈의 테이블을 읽는 SQL

매퍼 XML이 다른 모듈의 테이블을 읽어도 되는 경우는 표시용 값과 목록의 범위 둘이다. 읽는 조건은 다음과 같고, 그 테이블을 가진 모듈이 저장 방식이나 상태 값을 변경하면 이 표의 SQL을 함께 수정한다.

| 테이블(가진 모듈) | 읽는 모듈 | 조건 | 쓰임 |
|---|---|---|---|
| `CLASS_STAFF`(차수) | 공지 | 운영자로 담당한다: `USER_ID = 사용자 AND STAFF_ROLE = 'OPERATOR'`(공지 관리 목록). 담당자이다: `USER_ID = 사용자 AND STAFF_ROLE IN ('OPERATOR', 'INSTRUCTOR')`(게시된 공지). 차수 모듈의 SQL은 담당자를 자리 조건 없이 `USER_ID`만으로 찾는다. 자리가 둘뿐이라 지금은 결과가 같고, 자리가 늘면 공지의 SQL을 함께 수정한다 | 공지 관리 목록과 게시된 공지의 범위 |
| `ENROLLMENT`(차수) | 공지, 학습, 설문 | 수강 중이거나 수료했다: `USER_ID = 사용자 AND STATUS IN ('ENROLLED', 'COMPLETED')`. 수료한 뒤에도 조회할 수 있게 수료를 포함한다. 한 차수에 수강 건이 여럿이면 최근에 신청한 건이다(`APPLIED_AT DESC, ID DESC`) | 게시된 공지의 범위, 학습자가 조회하는 과제·시험·설문의 범위, 학습자 자신의 수강 건 찾기 |
| `ENROLLMENT`(차수) | 학습, 설문 | 수강 건이 그 대상의 차수에 속한다: `E.ID = 수강 ID AND E.CLASS_ID = 대상의 CLASS_ID` | 과제·시험·설문과 수강 건의 차수가 같은지, 수료 판정에 쓰는 필수 과제와 필수 시험의 성적 조회, 필수 설문의 응답 판단 |
| `ENROLLMENT`, `USERS` | 학습 | `E.ID = ENROLLMENT_ID`, `U.ID = E.USER_ID` | 제출물, 응시, 답안 목록의 학습자 이름(표시용) |
| `USERS`(사용자) | 공지, 차수, 개발, 학습 | `U.ID = 사용자 ID 컬럼` | 이름과 이메일(표시용) |
| `CLASS`(차수) | 공지, 과정 | `C.ID = N.CLASS_ID`, `COUNT(*) ... WHERE COURSE_ID = 과정 ID` | 공지의 차수 이름, 과정의 차수 수(표시용) |
| `COURSE`(과정) | 개발 | 그 프로젝트로 등록한 과정: `SOURCE_PROJECT_ID = 프로젝트 ID`(가장 먼저 등록한 것) | 프로젝트 목록과 상세의 등록된 과정 ID(표시용) |
| `ASSIGNMENT`, `SUBMISSION`, `EXAM`, `EXAM_QUESTION`, `EXAM_ATTEMPT`(학습), `SURVEY`, `SURVEY_QUESTION`, `SURVEY_RESPONSE`(설문) | 차수 | 차수의 항목 수: `COUNT(*) ... WHERE CLASS_ID = 차수 ID`. 수강 건의 수료 조건 현황: 필수(`REQUIRED`) 항목의 수와, 제출한 과제(`STATUS IN ('SUBMITTED', 'GRADED')`), 합격한 시험(`PASSED`), 응답한 설문의 수 | 차수 상세의 항목 수, 수강 목록의 수료 조건 현황(표시용) |

제출이나 응시처럼 수강 중(`ENROLLED`)에만 되는 변경은 SQL이 아니라 `EnrollmentChecker.isEnrolled`, `isOwnEnrolled`에 묻는다. 조회는 수료한 뒤에도 되고 학습은 수강 중에만 되므로 두 조건은 일부러 다르다.

과정이 차수의 테이블을, 차수가 학습과 설문의 테이블을 읽는 것은 모듈의 의존 방향(과정 ← 차수 ← 학습, 설문)과 반대이다. 자바의 import에는 드러나지 않으므로 이 표로 관리한다. 수료의 판정은 `completion`의 수료 기준이 하고, 차수의 SQL은 일반 과정의 조건(제출, 합격, 응답)으로 현황의 수만 센다.

## 검증

- 요청 객체의 검증은 Service에서 한다. 클래스에 `@Validated`, 요청 객체 파라미터에 `@Valid`를 붙인다. Controller에는 `@Valid`를 붙이지 않는다. 다른 모듈이 Service를 직접 불러도 검증되게 하려는 것이다.
- Service의 공개 메서드가 받는 ID 파라미터(`UUID noticeId`, `UUID classId`)에는 `@NotNull`을 붙인다. 다른 모듈이 null을 넘기면 "찾지 못함"(404)이 아니라 검증 오류(400, 필드는 파라미터 이름, 사유 코드 `COMMON_NOT_NULL`)가 된다. 기능마다 Service 테스트가 null을 넘겨 확인한다(`NoticeServiceTest.공지_ID가_null이면_입력_오류이다`).
- 실행 순서는 권한 확인, 요청 객체 검증, 데이터 접근 확인, 업무 규칙 검증이다.
- 형식 오류(타입 불일치, 읽을 수 없는 본문)는 Controller 단계에서 난다. 어디서 나든 오류 응답의 형식은 같다.
- 요청 객체의 두 필드 사이의 순서(기간의 시작과 끝)는 요청 DTO 클래스에 `@Ordered(first, second)`를 붙여 검사한다. 같은 값도 막으려면 `strict = true`를 준다. 위반은 `second` 필드의 오류이고 사유 코드는 `COMMON_ORDERED`이다. 클래스에 붙이는 검증 애너테이션은 이것 하나만 쓴다.
- 저장된 상태에 따른 규칙은 본문에서 검사하고 `{Entity}Exceptions`가 생성한 예외를 던진다(`if (!notice.isDraft()) throw NoticeExceptions.notDraft(notice)`).

## 변경 이력

- 공지의 이력(`notice_history`)에는 변경 전의 공지를 남긴다. 변경 후를 쌓는 방식은 검토했으나 쓰지 않는다. 작성은 이력을 남기지 않는다. 누가 언제 작성했는지는 공지(`author_id`, `created_at`)에 있기 때문이다.
- 순서는 저장한 뒤에 이력을 넣는다. 그래서 값을 변경하기 전에 `String before = toSnapshot(notice)`로 잡아 두고, 저장한 뒤 `insertHistory(noticeId, action, before, readReset)`에 이력의 종류(`NoticeHistoryAction.UPDATE`, `PUBLISH`, `ARCHIVE`)와 함께 넘긴다. 종류마다 감싸는 메서드는 두지 않는다.
- 수정, 게시, 보관의 공개 메서드는 같은 모양이다. 스냅샷을 잡고, 저장하고, 변경된 행이 0이면 `NoticeExceptions.invalidState`를 던지고, 이력을 넣는다. 이 흐름을 private 메서드로 감추지 않는다.
- 스냅샷은 엔티티를 그대로 JSON으로 변환한 것이다(`JsonUtil.toJson(notice)`). 필드를 하나씩 나열하지 않으므로 엔티티의 필드 이름이 곧 저장되는 키이고 이력 응답의 `beforeData`의 키이다. `NoticeServiceTest`가 수정 이력에 변경 전이 남는지와 키를 확인하고, 게시와 보관이 이력을 남기는지도 확인한다.

## 오류

- 응답은 `{code, message, details, errors[]}`이다. `errors[]`는 검증 실패일 때만 있고 항목은 `{field, value, code, reason}`이다.
- 오류 코드는 영역 접두어(`COMMON_`, `NOTICE_`)로 시작하는 enum 이름이며 모듈마다 enum을 둔다. HTTP 상태는 기본 400이고 필요한 코드만 따로 정한다. 409는 쓰지 않는다.
- 메시지는 `messages/{영역}[_en].properties`에 코드 이름으로 둔다. 기본은 한국어이고 `Accept-Language`를 따른다. `{이름}` 자리는 `details`의 값으로 채운다.
- 대상을 찾지 못하면 찾으려던 ID를 `details`에 담는다(`ApiException.notFound("noticeId", noticeId)`).
- 예외를 응답으로 변환하는 일은 `GlobalExceptionHandler` 한 곳에서 한다.
- 허용하지 않는 HTTP 메서드는 405(`COMMON_METHOD_NOT_ALLOWED`)이고 `Allow` 헤더에 허용하는 메서드를 담는다. 없는 경로는 404(`COMMON_NOT_FOUND`)이다. 모든 예외를 500으로 변환하는 처리(`Exception.class`)가 있으므로 따로 처리하지 않으면 405가 아니라 500이 된다. API 정의서 1.3의 표에는 405가 없다.

## 조회와 매퍼

- 공지의 매퍼는 `NoticeMapper`(관리)와 `PublishedNoticeMapper`(게시된 공지의 조회와 읽음 기록)이다.
- 단건 조회 매퍼는 엔티티를 그대로 반환한다(`Optional`을 쓰지 않는다). Service에서 `if (notice == null)`로 확인하고 예외를 던진다. Service의 private 메서드 가운데 없을 때 예외를 던지는 것에는 `OrThrow`를 붙인다(`NoticeService.findNoticeOrThrow`).
- 매퍼의 메서드 이름은 SQL의 동사로 시작한다(`select~`, `insert~`, `update~`, `delete~`). 목록은 `selectList`, 건수는 `selectCount`, 단건은 `selectById`처럼 쓰고, `select~`는 없으면 null이나 빈 목록을 반환한다. Controller와 Service는 업무의 말을 쓰고(`search`, `get`, `create`, `update`, `publish`) 둘의 메서드 이름은 같게 한다.
- 단건 조회는 ID와 필요한 값만 파라미터로 받는다. 검색 조건 객체를 넘기지 않는다.
- 목록 조회는 검색 조건을 조건 객체(`NoticeQueryCriteria`, `PublishedNoticeQueryCriteria`)로 묶는다. 페이지와 정렬(`PageQuery`)도 조건 객체의 `page`에 담아 매퍼에는 조건 객체 하나만 넘긴다. 건수 조회는 같은 객체를 받고 `page`는 보지 않는다. 조건 객체가 없는 목록(변경 이력)은 `PageQuery`를 따로 받는다.
- 정렬은 API마다 허용하는 조합을 enum(`SortOption` 구현)으로 정하고 매퍼 XML의 `<choose>`로 처리한다. 허용하는지는 요청 DTO의 `sort` 필드에 붙인 `@SortOptions(enum)`이 다른 검증과 같은 시점(`@Valid`)에 검사하고, 위반의 사유 코드는 `COMMON_SORT_NOT_ALLOWED`이다. `PageQuery.of`는 검증을 통과한 값을 enum으로 변환한다.
- 조회 전용 결과 객체(`PublishedNoticeEntity`)는 테이블 엔티티를 상속하지 않고 필요한 필드만 둔다. 이름에는 동일하게 `Entity`를 붙이며 저장에는 쓰지 않는다.
- SQL은 매퍼 XML, 스키마, 테스트 어디서나 키워드와 테이블, 컬럼, 별칭을 모두 대문자로 쓴다. SELECT와 INSERT의 컬럼, VALUES는 한 줄에 하나씩 적고, 간단한 서브쿼리는 한 줄로 쓴다.
- 매퍼의 메서드는 XML의 SQL 하나와 일대일이다. 매퍼에 default 메서드로 코드를 두지 않는다. 수정 일시를 넣거나 조회했을 때의 상태를 잡아 두는 일은 Service의 private 메서드가 한다(`NoticeService.update(request, notice)`, `updateStatus(notice, to)`).
- 공지의 저장은 `NoticeMapper.update(notice, expectedStatus)` 하나이다. 내용, 상태, 수정 일시를 함께 저장하고, 공지를 조회했을 때의 상태(`expectedStatus`)와 지금의 상태가 다르면 한 행도 변경하지 않는다. 작성자와 대상(차수)은 저장하지 않는다.
- 쓰지 않는 엔티티와 매퍼 메서드는 남겨 두지 않는다.
- 엔티티는 값만 담고 필드 초기값을 두지 않는다. ID(`UuidV7.next()`), 등록 일시와 수정 일시, 초기 상태, 기본값은 엔티티를 생성해 저장하는 Service의 private 메서드(`insert`)가 넣는다. 초기값이 있으면 MyBatis가 조회한 행마다 쓰지 않을 ID와 시각을 생성하고, SELECT에서 컬럼이 빠졌을 때 값이 비지 않고 그럴듯한 값(새 ID, 방금 시각, 기본 상태)이 들어간다. 등록 일시와 수정 일시에는 한 번 잡은 `now`를 함께 넣고, 수정에 쓰려고 엔티티를 새로 생성할 때는 수정 일시도 직접 넣는다.
- 시각은 애플리케이션의 시계(`Instant.now()`)로 넣는다. SQL에 `CURRENT_TIMESTAMP`를 쓰지 않는다. 읽음 기록의 시각도 `PublishedNoticeService.markRead`가 넘긴다.
- 검색어로 찾는 LIKE의 패턴은 매퍼 XML의 `<bind>`에서 `LikeUtil.contains(keyword)`로 생성하고 SQL에는 `ESCAPE '\'`를 함께 적는다. 검색어의 `%`, `_`, `\`는 임의의 문자가 아니라 그 문자로 찾는다.
- 추출의 조회 범위는 `PageQuery.forExport(정렬 enum)`(목록의 SQL을 재사용하는 추출)이나 `PageQuery.forExport()`(정렬이 SQL에 정해진 추출 전용 SQL)로 생성한다. 상한(`ExportFile.MAX_ROWS`)을 넘는지 확인할 수 있게 한 건 많이 조회한다.

## 이름

- 불리언에는 JSON과 DTO의 필드, DB 컬럼 모두 `is`를 붙이지 않는다(`pinned`, `popup`, `read`). 컬럼과 필드의 이름이 표기(`start_at`, `startAt`)만 다르면 MyBatis가 맞추므로 매퍼 XML에 `resultMap`을 두지 않고 `resultType`을 쓴다.
- 현재 사용자를 가리킬 때 `me` 대신 `currentUser`, `currentUserId`를 쓴다.
- 접미어로 층을 구분한다. Service가 주고받는 것은 `Request`, `Response`이고, 매퍼에 넘기는 조회 조건은 `{Entity}QueryCriteria`, 매퍼와 주고받는 데이터는 `{이름}Entity`이다(`NoticeEntity`). enum에는 붙이지 않는다.
- 클래스가 이미 말해 주는 것은 메서드와 필드의 이름에서 뺀다. Service의 주 대상은 이름에 넣지 않고(`search`, `get`, `toResponse`), 그 밖의 대상만 적는다(`searchHistories`, `toHistoryResponse`). 주입받는 매퍼가 하나면 `mapper`라고 쓰고, 둘 이상이면 구분되게 쓴다.
- 클래스 이름에 `Row`, `Dto`, `Vo` 같은 접미어를 붙이지 않는다.
- 요청 DTO는 `{Entity}{동작}Request`, 검색 요청은 `{Entity}SearchRequest`이다.
- 주석, 테스트 이름, 문서의 문장에는 개발자에게 익숙한 용어를 쓴다(조회, 수정, 변경, 삭제, 작성, 반환, 응답). 요청을 받아들이지 않는 경우는 "거부한다"나 "오류로 응답한다"가 아니라 "오류를 반환한다"로 쓴다. 공지의 `DRAFT` 상태는 "작성 중인 공지"라고 쓰고 "초안"과 "노출"은 쓰지 않는다.
- 용어는 설계 문서를 따른다. 차수는 `Class`(`ClassService`, `ClassMapper`), 차시는 `Lesson`이다. 변수 이름은 자바의 예약어를 피해 `courseClass`로 쓴다.

## 요청 DTO의 기본값

- 생략할 수 있는 불리언은 기본형 `boolean`으로 두어 생략하면 false가 되게 한다.
- PUT은 전체 교체이다. API 요청 시 누락된 선택 필드는 기본값이나 null로 저장한다.
- 요청 DTO에는 `@AllArgsConstructor`를 붙이지 않는다. Jackson이 그 생성자를 골라 쓰면 기본값이 무시된다.

## 요청의 언어와 시간대

- 화면의 현재 언어와 시간대는 모든 요청의 헤더로 받는다. 언어는 `Accept-Language`, 시간대는 `X-Time-Zone`(IANA 시간대 ID)이다. 요청 DTO에는 넣지 않는다.
- 시간대는 `RequestContextUtil.getTimeZone()`으로 읽는다. Service에서 `LocaleContextHolder`를 직접 쓰거나 시간대를 상수로 적지 않는다. 헤더를 읽는 일은 `RequestLocaleContextResolver`가 한다.
- 헤더가 없을 때의 기본값은 언어는 한국어(`MessageConfig`), 시간대는 `application.yml`의 `app.default-time-zone`이다. `MessageConfig`가 시작할 때 이 값을 `LocaleContextHolder`의 기본 시간대로 넣는다. 요청 밖(배치 등)에서 불러도 기본 시간대이다.
- 기본 시간대는 전역 값이다. `MessageConfig`가 실행되지 않은 곳(전체 컨텍스트를 띄우지 않는 테스트)에서는 JVM의 시간대가 사용되므로 테스트에서 직접 설정하고, 다른 테스트가 사용하므로 삭제하지 않는다.
- 날짜(`yyyy-MM-dd`)로 받는 조회 기간은 요청 시간대 기준의 하루(0시~24시)로 변환한다. 일시는 시점(`Instant`)이라 시간대와 무관하다.
- `X-Time-Zone`의 값이 시간대 ID가 아니면 시간대를 읽는 시점에 400(`COMMON_TYPE_MISMATCH`, 필드 `X-Time-Zone`)이다.
- 두 헤더는 `CommonRequestHeadersCustomizer`가 모든 API의 문서에 넣는다.

## API 문서

- springdoc 애너테이션으로 적는다. 설명은 "~한다"로 쓴다.
- 태그는 Controller 클래스의 `@Tag`로 준다.
- 공통 오류(400, 401, 403, 404)는 `CommonErrorResponsesCustomizer`가 넣는다. Controller에는 그 API에서만 나는 오류만 적는다.
- 그 API의 오류를 `@ApiResponse`로 적는 메서드에는 성공 응답도 함께 적는다(`@ApiResponse(responseCode = "200", useReturnTypeSchema = true)`). 오류만 적으면 springdoc이 성공 응답을 넣지 않아 문서에 2xx가 없다. `@ResponseStatus`가 붙은 메서드(201, 204)는 적지 않아도 성공 응답이 들어간다.
- 파일을 추출하는 API는 반환 타입(`ResponseEntity<byte[]>`)으로는 JSON 응답으로 문서화되므로 성공 응답을 csv 첨부 파일로 직접 적는다(`CourseController.export`). 추출 API 11개의 두 줄은 서로 같다.

## 테스트

테스트는 기능을 확인한다. 애너테이션이 붙어 있는지 같은 규칙 준수와 스프링, Jackson의 기본 동작(URL 파라미터의 바인딩, 요청 DTO의 기본값, 트랜잭션의 롤백)은 테스트하지 않는다. 규칙 준수는 나중에 별도의 수단으로 검증한다.

테스트는 다음 묶음으로 나눈다.

- E2E(`{Entity}E2ETest`, 모듈의 최상위 패키지): 인수 테스트이다. API를 호출해 DB까지 이어지는 주 정상 시나리오만 확인한다. 보안 필터는 켜고 DB는 H2를 쓴다. 공지와 과정의 E2E는 토큰 대신 `authentication(...)`으로 사용자를 요청에 넣는다. 사용자와 역할의 E2E는 기본 데이터를 켜고 실제 토큰으로 호출한다(로그인 API는 `AuthE2ETest`).
- 매퍼(`{매퍼}Test`, `@MybatisTest`): 매퍼 자체의 기능, 곧 SQL이 거르고 정렬하고 변경하는 것을 확인한다. 변경되지 않는 값의 확인은 줄이되, SELECT에서 컬럼이 빠지면 오류 없이 값만 비므로 모든 필드를 확인하는 테스트를 매퍼마다 하나 둔다. 그 테스트의 엔티티는 자바의 기본값(`false`, `0`, null)과 다른 값으로 채운다. 엔티티에 초기값이 없으므로 기본값과 같으면 컬럼이 빠져도 발견하지 못한다.
- Service(`{Service}Test`): 단위 테스트의 중심이다. 유스케이스의 정상 흐름, 대안 흐름, 예외 흐름을 모두 확인하며 E2E가 확인하는 정상 흐름과 겹쳐도 된다. `@SpringJUnitConfig({ServiceTestConfig.class, ...})`로 권한 확인과 검증의 프록시만 띄우고 DB와 웹은 띄우지 않는다. 매퍼와 다른 모듈의 Service, `{Entity}Checker`는 `@MockitoBean`으로 대체하고, 접근 판단(`NoticeAccessChecker`)은 실제 클래스를 사용한다. 그래서 권한이 없을 때의 403, 입력 오류의 400, 범위 밖의 404, 업무 규칙을 한 클래스에서 확인한다. 유스케이스마다 `@Nested`와 `@DisplayName`으로 묶는다. 차수는 `ClassServiceTest`가 같은 방식으로 확인한다. 엔티티의 초기값은 Service가 넣으므로, 생성 유스케이스의 테스트는 저장되는 엔티티의 ID, 등록 일시와 수정 일시, 초기 상태와 기본값을 확인한다.
- 판단(`{Entity}CheckerTest`): Service 테스트와 같은 방식으로 띄우되 로그인하지 않고 부른다. 판단의 결과와 null ID의 입력 오류를 확인한다.
- 시스템 계정으로 실행하는 테스트: Service 테스트와 배치, 리스너의 테스트는 `SystemRunnerTestConfig`를 함께 띄워 `systemRunner.run`, `call`로 부른다. 이 설정이 DB 없이 시스템 계정(전체 범위 역할 넷과 그 권한)의 조회를 대신한다. 실제 계정과 역할, 권한 확인과 작성자의 기록은 전체 컨텍스트를 띄운 `SystemAccountTest`가, 시작할 때의 저장은 `SystemAccountInitializerTest`가 확인한다.
- 순수 단위: 스프링도 목도 필요 없는 로직(`SortValidatorTest`, `OrderedTest`, `PermissionCheckerTest`, `PermissionsTest`, `SystemRunnerTest`, `ErrorCodeTest`, `UuidV7Test`, `LikeUtilTest`, `PageQueryTest`)이다. 수료 기준(`completion.policy`의 `GeneralCompletionPolicyTest`, `MandatoryCompletionPolicyTest`, `CertificationCompletionPolicyTest`, `CompletionPoliciesTest`, `LearningRecordTest`)도 학습 기록을 직접 생성해 판정의 결과와 경계값을 확인한다.
- 공통 동작: 모든 API에 걸친 것이다. 일시의 형식과 시간대 헤더(`TimeFormatTest`), 검증 실패와 권한 없음의 오류 응답(`ValidationErrorResponseTest`)은 특정 기능에 의존하지 않도록 테스트용 API를 두고 `common.web`에서 확인한다. 공지의 오류 응답과 API 문서는 Service를 `@MockitoBean`으로 대체하고 MockMvc로 확인한다(`NoticeErrorResponseTest`, `NoticeApiDocsTest`). 모든 모듈의 API 문서에 걸친 확인은 최상위 패키지의 `ApiDocsTest`가 전체 컨텍스트를 띄워서 한다(모든 API에 성공 응답이 있는지, 추출 API의 성공 응답이 csv 파일인지).
- 테스트 클래스는 자기 기능만 확인한다. `PublishedNotice~Test`는 공지 관리(`Notice`)의 기능을 검증하지 않는다.
- 테스트 메서드의 이름은 한글 문장으로 쓰고(`보관된_공지는_수정할_수_없다`), 본문은 단계 주석(`//1.`, `//2.`)으로 나눈다.
- 유스케이스, API, 기능과 테스트의 대응은 `build/test-list/`에 표로 정리한다(git에는 넣지 않는다). 전체 범위의 표는 `test-summary-exp-full.html`이고 `python scripts/test-list/test_table.py . build/test-list/test-summary-exp-full.html scripts/test-list/testlist-*.txt`로 생성한다. `notice-test-summary-exp.html`은 공지, 사용자와 역할, 과정까지 이식한 시점의 표이다(`testlist-00`, `10`, `20`만 입력으로 준다). 테스트를 추가하면 그 모듈의 `testlist-*.txt`에 줄을 추가하고 `--check`로 검사한다. `./gradlew clean`은 `build/test-list`를 삭제하므로 그 뒤에는 다시 생성한다.

## 작업 방식

- 대화는 존댓말로 한다. 코드 주석과 문서는 "~다"로 쓴다.
- 커밋은 요청이 있을 때만 한다. 커밋 메시지는 한국어로 쓴다.
- 사용자가 `NoticeService` 등을 직접 수정하는 중일 수 있다. `// wharup` 주석은 사용자의 메모이므로 삭제하지 않는다. 작업 중인 파일은 필요한 곳만 수정하고, 커밋 전에 내가 하지 않은 변경이 있는지 확인해 알린다.
- 구조나 이름을 변경하는 제안은 먼저 대화로 방향을 정한 뒤 반영한다.
- `application.yml`의 비밀번호와 JWT 시크릿은 출력하지 않는다.

## 이 프로젝트에서 추가한 것

basic-modern에는 없고 이식하면서 새로 정한 것이다. 기준의 규칙과 충돌하는 곳은 `CODE-REVIEW.md`에 적었다.

- 모듈의 의존은 한 방향이다. `identity ← course ← development`, `identity, course ← classes ← learning, survey, notice`, `classes, learning, survey ← completion`. `security`는 다른 모듈을 참조하지 않는다(인증에 쓰는 조회는 `CurrentUserLoader`).
- 권한 선언은 셋 가운데 하나를 Service의 모든 공개 메서드에 붙인다. `@RequirePermission`(사용자의 요청. 현재 사용자의 권한을 확인한다), `@PublicApi`(권한이 필요 없는 진입점. 로그인, 내 권한 조회, 인증에 쓰는 조회뿐이다), `@RequireSystem`(시스템만 실행할 수 있는 처리. `SystemRunner`로 실행한 호출만 통과한다. 수료 판정과 그에 쓰는 조회(진도율과 기준, 필수 과제와 필수 시험의 성적), 수료 처리, 수강 기간 만료, 시험 만료 자동 제출이 사용한다). 다른 모듈이 묻는 판단은 Service의 메서드가 아니라 `{Entity}Checker`에 두므로 선언이 없다.
- 사용자의 요청이 아니라 시스템이 수행하는 처리(배치, 이벤트 처리)는 시스템 계정으로 실행한다. 시스템 계정(`security.SystemAccount`)은 `USERS`의 한 행이고 ID는 고정값이며, 전체 범위 역할 넷(`COURSE_DEV_MANAGER`, `COURSE_MANAGER`, `NOTICE_MANAGER`, `SURVEY_MANAGER`)을 가진다. 사용자와 역할을 관리하는 권한은 없다.
- 시스템 계정으로 실행할 코드는 `SystemRunner.run`, `call`로 감싼다. 실행하는 동안 현재 사용자는 시스템 계정이고 끝나면 이전의 인증 정보로 되돌아간다. 계정의 역할과 권한은 사용자의 요청과 같이 `CurrentUserLoader`로 읽는다. 그래서 `SystemRunner`는 static이 아니라 빈이다. 시스템이 부른 Service에도 `@RequirePermission`, 데이터 접근 판단(전체 범위 역할이므로 모든 대상이 범위 안이다), 작성자의 기록이 사용자의 요청과 같은 코드로 적용된다. 시스템 계정에 없는 권한이 필요하면 사용자와 같이 403이다. 권한을 확인하지 않는 통로는 두지 않는다. 시스템이 쓸 기능이 늘면 그 계정의 역할에 권한을 추가하거나 계정에 역할을 부여한다.
- `@RequirePermission`은 "이 권한을 가졌는가"를, `@RequireSystem`은 "시스템 계정으로 실행했는가"를 확인한다. `SystemRunner`가 실행하는 동안에만 인증 정보에 `SystemAccount.AUTHORITY`(`SYSTEM`)를 더하므로 사용자의 요청은 어떤 권한을 가졌어도 `@RequireSystem`을 통과하지 못한다. 사용자의 기능과 흐름이 다른 처리(대상이 누구의 것인지 확인하지 않고, 그 사이 상태가 달라졌으면 오류 없이 넘어간다)만 `@RequireSystem` 메서드로 따로 둔다. 시스템이 사용자의 기능을 그대로 쓸 때는 그 메서드를 부른다.
- 시스템 계정은 `identity.seed.SystemAccountInitializer`가 시작할 때 저장한다. `app.seed.enabled`와 관계없이 항상 실행하며 `DataSeeder` 다음에 실행한다(`@Order`). 계정이 없으면 저장하고, 가져야 할 역할 가운데 DB에 있고 아직 부여하지 않은 것을 부여한다. 역할이 없는 DB에서는 계정만 있고 권한이 없어 `@RequireSystem` 처리만 실행된다.
- 시스템 계정으로는 로그인할 수 없다(`AuthService.login`은 로그인에 실패했을 때와 같은 401). 계정 관리 기능으로 이름, 상태, 역할을 변경할 수 없다(`UserExceptions.systemAccountProtected()`, 400 `COMMON_SYSTEM_ACCOUNT_PROTECTED`). 사용자 목록과 추출에는 다른 사용자와 같이 조회된다. 계정의 역할은 기본 역할(`system = true`)이라 권한을 변경할 수 없다.
- 모듈의 의존 방향과 반대인 호출은 이벤트로 한다. 이벤트 클래스는 `classes.common`에 둔다. `ClassCreatedEvent`는 `ClassService.create`가 발행하고, 학습과 설문의 `ClassCreatedEventListener`가 받아 과정의 과제, 시험, 설문을 차수로 복제한다(`copyFromCourse`). `LearningActivityEvent`는 진도 저장, 과제의 제출과 채점, 시험의 응시 확정과 서술형 채점, 필수 설문의 응답 저장이 발행하고, `completion`의 `LearningActivityEventListener`가 받아 시스템 계정으로 수료 판정을 부른다. 리스너는 이벤트를 발행한 요청의 트랜잭션 안에서 실행되므로 리스너가 실패하면 그 요청의 저장도 롤백된다.
- 수료 판정은 `CompletionService.judge(enrollmentId)`(`@RequireSystem`)가 한다. 수강 중인 수강 건인지 `EnrollmentChecker.isEnrolled(enrollmentId)`에 묻고, 학습 기록을 그 값을 가진 모듈에서 읽어 `LearningRecord`에 담은 뒤, 차수의 과정 종류에 해당하는 수료 기준(`CompletionPolicies.of(courseType, minProgressRate)`)으로 판정한다. 충족하면 `EnrollmentService.complete`를 부른다. 수료한 뒤에는 과제가 반려되거나 시험이 다시 채점되어도 되돌리지 않는다.
- 수료 판정이 읽는 학습 기록은 진도율과 기준(`EnrollmentService.getProgress`), 필수 과제의 성적(`AssignmentService.searchRequiredScores`), 필수 시험의 성적(`ExamService.searchRequiredScores`), 필수 설문의 응답 여부(`SurveyChecker.isRequiredAllSubmitted`)이다. 과제와 시험은 점수를 합산해야 해서 boolean만 답하는 `{Entity}Checker`가 아니라 Service의 조회로 값을 읽는다. 세 조회는 누구의 수강 건인지 확인하지 않으므로 `@RequireSystem`이다.
- 수료 기준은 `completion.policy`에 있다. `CompletionPolicy`(인터페이스)를 과정 종류마다 구현한다(`GeneralCompletionPolicy`, `MandatoryCompletionPolicy`, `CertificationCompletionPolicy`). 수료 기준은 학습 기록만으로 계산하고 매퍼나 다른 Service, `{Entity}Checker`를 부르지 않는다. 그래서 빈이 아니고 테스트도 스프링과 목 없이 한다. 판정의 결과(`CompletionResult`)는 충족하지 못한 조건의 목록을 담는다. `CompletionPolicies.of`의 switch에는 default를 두지 않아 과정 종류가 추가되면 컴파일되지 않는다.
- 수료 기준이 쓰는 값(`LearningRecord`, `AssignmentScore`, `ExamScore`, `CompletionResult`)은 record로 정의한다. 요청, 응답, 엔티티가 아니라 생성한 뒤 변경되지 않는 값이고, 자기 값으로 답하는 메서드(`hasProgressAtLeast`, `averageExamScore`)를 가진다. "DTO와 엔티티는 class로 정의한다"와 "DTO는 값만 담는다"는 요청, 응답, 엔티티의 규칙이다. Service의 응답을 이 값으로 옮기는 일은 `CompletionService.toRecord`가 한다.
- 수료 기준의 값 가운데 진도율의 기준만 차수(`CLASS.MIN_PROGRESS_RATE`)에 있다. 자격 과정의 가중치(과제 30, 시험 70), 총점 기준(60점), 과락 점수(40점)와 법정 의무 교육의 진도율(100%)은 수료 기준 클래스의 상수이다(설계 문서 `docs/결정사항.md` 2.3).
- 과정 종류(`course.repository.dto.CourseType`: `GENERAL`, `MANDATORY`, `CERTIFICATION`)는 신규 개발 프로젝트를 생성할 때 정하고 변경할 수 없다. 누락되면 일반 과정이다. 개정은 요청의 값과 상관없이 개정할 과정의 종류를 따른다. 과정을 등록할 때 개발과정에서 과정으로, 차수를 개설할 때 과정에서 차수로 복사한다(`DEV_COURSE`, `COURSE`, `CLASS`의 `COURSE_TYPE`). 판정은 차수의 값으로 한다.
- 배치는 `@Scheduled`를 붙인 컴포넌트가 `SystemRunner.run` 안에서 Service를 부른다(`classes.job.EnrollmentExpiryJob`, `learning.job.ExamExpiryJob`). 실행 시각과 간격은 `application.yml`의 `app.job`에 있다.
- 학습과 설문의 조회에서 학습자의 범위(그 차수를 수강 중이거나 수료했는지)는 SQL이 `ENROLLMENT`를 직접 읽어 한정한다. 조건은 "다른 모듈의 테이블을 읽는 SQL"에 있다.
- 파일 추출과 가져오기는 `common.file`이 맡는다. 형식은 csv만 지원한다(`CsvUtil.toExportFile`, `read`). 추출은 50,000건, 가져오기는 1,000행까지이다. Controller는 `FileResponseUtil.attachment`로 응답을 생성한다.
- 사유 코드 10개를 추가했다(`COMMON_EMAIL`, `COMMON_PATTERN`, `COMMON_NOT_EMPTY`, `COMMON_POSITIVE`, `COMMON_DECIMAL_MIN`, `COMMON_DECIMAL_MAX`, `COMMON_DUPLICATE_VALUE`, `COMMON_INVALID_REFERENCE`, `COMMON_NOT_ALLOWED_VALUE`, `COMMON_LIMIT_EXCEEDED`). API 정의서 1.3의 표에는 없다. 설계 문서는 이 프로젝트에서 수정하지 않는다.
- 기본 데이터는 `identity.seed.DataSeeder`가 시작할 때 저장한다(`app.seed.enabled`). 권한 89개, 기본 역할 9개, 개발용 계정 10개이다. 권한의 목록은 `security.Permissions`에, 기본 역할과 그 권한은 `identity.common.PermissionCatalog`에 있다. 시스템 계정은 시드와 따로 저장한다.
- 이메일은 소문자로 저장하고 소문자로 찾는다(`identity.common.EmailUtil.normalize`). 계정 생성, 일괄 등록, 로그인이 같은 변환을 쓴다. 그래서 `UNIQUE (EMAIL)`이 대소문자만 다른 이메일도 막고, SQL에 `LOWER`가 없어 그 인덱스로 찾는다.
- 문항의 유형(`QuestionType`, `SurveyQuestionType`)과 검사(`course.common.QuestionValidator`)는 과정 모듈에 둔다. 개발, 학습, 설문 모듈이 함께 사용한다.
- 과정의 등록은 `CourseService.publish(request)`이다. 요청 객체는 과정 모듈의 `CoursePublishRequest`(모듈 간 요청. 프로젝트 ID, 개정 대상, 등록 옵션, 등록할 내용인 `CourseContent`)이고 개발 모듈이 채워 넘긴다. 과정 등록 API(API 정의서 2장 ㉖)의 Controller와 API의 본문(`CourseDevProjectPublishRequest`)은 개발 모듈에 있다.
- 객관식의 정답과 답안은 선택지의 번호이며 부호, 앞의 0, 공백이 없는 정수 표기만 받는다(`QuestionValidator`). 형식은 저장할 때 검사하고(400), 채점(`ExamScoreCalculator`)은 저장된 값이 숫자가 아니어도 예외 없이 오답으로 처리한다. 잘못 저장된 답안 하나 때문에 제출이나 배치가 실패하지 않게 하려는 것이다.
- 비밀번호 해시는 로그인에 쓰는 `UserMapper.selectByEmail`만 조회한다. `selectById`와 `selectList`는 읽지 않으므로 그 조회의 `UserEntity.passwordHash`는 null이다.
- DB를 읽지 않는 공개 메서드가 있는 Service는 클래스에 `@Transactional`을 붙이지 않고 필요한 메서드에만 붙인다. `AuthService.getContext`는 토큰에서 읽은 현재 사용자로 응답하므로 트랜잭션을 열지 않는다.
- 코드 리뷰의 항목마다 사용자가 내린 결정과 반영한 내용은 `CODE-REVIEW.md` 9절에 있다.
- 이식 작업의 설계와 결정 기록은 `porting-notes/`에 있다(`PORTING-GUIDE.md`, 모듈별 `decisions-*.md`, 진행 기록 `ORCHESTRATION.md`).
- basic-modern의 파일 가운데 수정한 것은 다음과 같다. `CommonErrorCode`, `messages/common*.properties`, `ApiException`(`validation(List)`), `GlobalExceptionHandler`(파일 업로드의 오류), `JsonUtil`(`toList`), `UserContextUtil`, `AuthContextLoader`, `application.yml`, `NoticeApiDocsTest`(태그 확인).

## 아직 구현하지 않은 것

- 개발, 차수, 학습, 설문, 수료 모듈의 코드는 리뷰하지 않았다. `CODE-REVIEW.md`의 대상은 공지, 공통, 보안, 과정, 사용자와 역할이다.
- 파일 형식은 csv만 지원한다(xlsx 없음). 감사 로그, 권한 캐시 무효화, 사용자 역할의 변경 이력 추출은 API 정의서에 있으나 구현하지 않았다.
- PostgreSQL에서는 실행해 보지 않았다. 새 SQL은 H2의 PostgreSQL 모드에서만 확인했다. 검색어의 `ESCAPE '\'`도 H2에서만 확인했다.
- 모든 공개 메서드에 권한 선언이 있는지 검사하는 수단(ArchUnit 등)이 없다. grep으로만 확인했다.
- `schema.sql`, `schema-h2.sql`은 원래 `lms-api-v2`의 `scripts/gen_persistence.py`가 엔티티 정의서에서 생성한 것인데, 차수 담당자(`class_staff`)는 이 프로젝트에서 직접 수정했다.
- 공지 관리자가 없는 차수를 대상으로 공지를 작성하면 DB의 외래키 오류(400 `COMMON_CONSTRAINT_VIOLATION`)로 끝난다. `canCreate`가 공지 관리자면 차수를 확인하지 않고 true를 반환하기 때문이다.

## 명세와 다르거나 막지 않은 곳

이식하면서 작업자가 정했거나 발견하고 수정하지 않은 것이다. 근거는 `porting-notes/decisions-*.md`에 있다.

- API 정의서 1.4는 Service 간 호출에도 호출받는 Service가 현재 사용자 기준으로 권한과 데이터 접근을 검사하고 검사를 면제하는 경로를 두지 않는다고 적는다. 이 프로젝트는 다른 모듈이 묻는 판단을 권한 선언이 없는 `{Entity}Checker`가 답한다(`CODE-REVIEW.md` 2.1의 결정). 데이터를 읽거나 변경하는 Service 호출은 정의서대로 검사한다.
- 허용하지 않는 HTTP 메서드의 405(`COMMON_METHOD_NOT_ALLOWED`)는 API 정의서 1.3의 표에 없다.
- 추출의 `format`을 생략하면 csv이다(API 정의서의 기본값은 xlsx). 사용자 역할의 추출(6장 ⑯)은 변경 이력이 아니라 지금 부여된 역할을 추출한다.
- 차수 목록에서 운영자와 강사에게 담당하지 않는 차수도 모집 중이거나 마감되었으면 조회된다. API 정의서 3장 ①은 담당 차수만 적는다.
- 과제는 그 차수의 강사만 채점한다. 설문의 접근 범위에는 강사가 없다.
- 서술형을 채점할 때마다 `LearningActivityEvent`를 발행한다. 채점하지 않은 서술형이 남아 있어도 발행한다(판정은 확정된 응시의 합격 여부와 점수로 한다).
- 채점 전의 재제출과 채점이 겹치면 채점이 그대로 저장된다.
- 서로 다른 두 수료 조건을 마지막으로 충족하는 요청이 동시에 처리되면 수료로 변경되지 않을 수 있다. 최소 진도율을 낮추거나 필수 항목을 삭제해 조건이 충족된 경우에는 다음 학습 활동이 있을 때까지 판정하지 않는다.
- 수강 목록과 수강 상세의 수료 조건 현황(`assignmentDone`, `examPassed`, `surveyDone`과 그 전체 수)은 과정 종류와 상관없이 일반 과정의 조건으로 센다. 법정 의무 교육과 자격 과정의 차수에서는 현황이 수료 기준과 다르다.
- 법정 의무 교육의 수료 판정도 필수 과제와 필수 시험의 성적을 조회한다. 수료 기준이 쓰지 않을 뿐이다.
- 서로 다른 두 차시가 동시에 완료되면 진도율이 한 차시만큼 적게 저장될 수 있다.
- 시험의 `openAt`, 차수의 `applyStartAt`을 마이크로초보다 정밀한 값으로 저장한 뒤 같은 값으로 다시 요청하면 변경으로 판단한다.
- API 정의서 7장의 actor 기록(감사 로그)은 저장할 구조가 없어 남기지 않는다.
- API 정의서 7장은 시스템 처리를 "사용자 권한을 검사하지 않고 `SYSTEM` 주체로" 실행한다고 적는다. 이 프로젝트는 시스템 계정의 권한을 확인한다. 7장의 네 가지 처리는 `@RequireSystem`으로 남아 있고, 그 밖의 기능을 시스템이 쓸 때는 사용자와 같이 권한을 확인한다. 시스템 계정과 `COMMON_SYSTEM_ACCOUNT_PROTECTED`는 정의서에 없다.
- 학습자가 준비 상태의 차수에 수강을 신청하면 404이다. API 정의서 3장 ⑫는 `ENROLLMENT_APPLY_PERIOD_CLOSED`로 적는다. 준비 상태의 차수가 있는지 드러나지 않게 하려는 것이다.
- 본문의 일시에 오프셋이 없으면 `errors`의 필드는 `body`, 사유 코드는 `COMMON_BODY_UNREADABLE`이다. API 정의서 1.3의 표는 날짜의 형식 오류를 `COMMON_TYPE_MISMATCH`로 적는다. basic-modern과 같은 동작이다(`TimeFormatTest`).

## 이야기만 하고 정하지 않은 것

제안했지만 반영하지 않았다. 다시 꺼낼 때 처음부터 검토하지 않도록 적어 둔다.

- 코드 리뷰의 결정과 남은 것은 `CODE-REVIEW.md` 9절에 있다. 남은 것은 이 결정들을 basic-modern에 반영할지와 415, 406의 처리이다. 목록의 개수 제한에도 쓰이는 `COMMON_SIZE`의 문장은 그대로 두기로 했다.
- `PageResponse`의 `@AllArgsConstructor`. 응답 DTO에는 붙이지 않는다는 규칙과 어긋난다.
- `NoticeQueryCriteria.setPeriod(from, to, timeZone)`. 날짜를 시각으로 변환하는 코드가 조회 조건 객체 안에 있다. "DTO는 값만 담는다"를 조회 조건에도 적용하면 Service로 옮길 후보이다.
- `NoticeErrorResponseTest`의 403 예시. `get`이 `NOTICE_CREATE_FORBIDDEN`을 던지는 것으로 꾸미는데, 이 오류는 작성에서만 난다. 형식 확인이 목적이라 통과하지만 `create`로 변경하는 것이 맞다.
- 변환 메서드(`toResponse`)를 별도 클래스로 빼는 것. 지금은 Service마다 하나둘이라 빼지 않는다. 한 응답을 여러 Service가 생성하게 되면 `NoticeConverter`(static, `notice.service`, Service와 같은 단위)로 뺀다. `Mapper`는 MyBatis의 매퍼와 겹쳐 쓰지 않는다.
- 이력 스냅샷의 JSON을 MyBatis TypeHandler로 읽고 쓰게 해 `NoticeHistoryEntity.beforeData`를 `Map`으로 변경하는 것. Service에서 `JsonUtil`이 빠지지만 H2와 PostgreSQL에서 같게 동작하는지 확인해야 한다.
