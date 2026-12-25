# 이식 지침 (PORTING-GUIDE)

lms-api-v2의 기능을 NEW(basic-modern-onetime-peek)에 옮길 때 모든 작업자가 따르는 설계이다.
읽는 순서: `RULES.md` → 이 문서 → `cookbook.md`(공지 모듈의 작성 방식) → 자기 모듈의 `dossier-*.md`.

## 1. 우선순위

1. 설계 문서(DOCS)의 명세: API의 경로, 요청, 응답, 오류, 권한, 접근 범위, 업무 규칙
2. NEW의 `CLAUDE.md`와 공지 모듈의 코드(작성 방식은 `cookbook.md`)
3. 이 문서
4. 자기 모듈 도시에의 "제안"
5. v2의 코드(업무 로직의 참고. 구조, 접근 제어, 오류 응답은 옮기지 않는다)

위에서 정해지지 않은 것은 도시에의 제안을 따르고, 제안도 없으면 공지와 가장 비슷한 모양으로 정한다.
정한 것은 `NOTES/decisions-{모듈}.md`에 한 줄씩 적는다(무엇을, 왜, 명세나 CLAUDE.md와 다르면 어디가 다른지).
도시에의 "결정이 필요한 것" 가운데 이 문서가 답하지 않은 항목은 사용자에게 묻지 않고 이 규칙으로 정한다.

## 2. 구현하지 않는 것

v2에도 없고 저장할 구조도 없는 것은 옮기지 않는다. `decisions-{모듈}.md`에 "명세에 있으나 구현하지 않음"으로 적는다.

- xlsx 추출과 가져오기(csv만 지원한다. `format=xlsx`는 400)
- 감사 로그, 캐시 무효화, 알림 발송(자리 표시 주석도 두지 않는다)
- 사용자-역할의 변경 이력 추출, 업로드 파일의 MIME 검사, 첨부 파일 내려받기 API
- 권한 선언 누락을 확인하는 ArchUnit 테스트(대신 마지막 검토에서 grep으로 확인한다)
- 명세가 정하지 않은 동시성 제어. 명세가 정한 것(7.4의 `SELECT ... FOR UPDATE`)만 구현하고,
  그 밖의 경합은 공지의 `update(entity, expectedStatus)`처럼 조회했을 때의 상태를 조건으로 저장해 0행이면 `invalidState`로 처리하거나 유일 제약 위반(400)을 그대로 둔다

## 3. 모듈과 의존

```
com.example.lms
├─ common, security          기반
├─ identity                  사용자, 역할, 권한, 로그인, 시드
├─ course                    과정과 표준 구성(차시, 과제, 시험, 문항, 설문, 설문 문항), 문항 유형
├─ development               개발 프로젝트, 개발 커리큘럼, 과정 등록
├─ classes                   차수, 담당자, 차시, 수강, 차시 진도, 수강 만료 배치
├─ learning                  과제, 제출, 시험, 문항, 응시, 답안, 시험 만료 배치
├─ survey                    설문, 문항, 응답, 집계
├─ notice                    (복제한 것. 수정하지 않는다)
└─ completion                수료 판정
```

의존은 한 방향이다: `identity ← course ← development`, `identity, course ← classes ← learning, survey, notice`, `classes, learning, survey ← completion`.
`security → identity`(인증 정보 조회) 하나만 반대 방향이다.

- 차시 진도(`LESSON_PROGRESS`)는 엔티티 정의서의 묶음대로 **classes**에 둔다(v2는 learning). 진도율 저장이 모듈 안의 일이 된다.
- 문항 유형(`QuestionType`, `SurveyQuestionType`)과 문항 규칙 검사는 **course**에 둔다(`course.repository.dto`, `course.common.QuestionValidator`(static)). development, learning, survey가 가져다 쓴다.
- 모듈의 하위 패키지는 공지와 같다(`common`, `rest`, `service`(+`dto`), `repository`(+`dto`)). 여기에 필요한 모듈만 `event`(이벤트 리스너), `job`(배치), `seed`(identity)를 추가한다.

## 4. 기반 (오케스트레이터가 먼저 작성한다. 모듈 작업자는 사용만 한다)

### 4.1 권한 선언의 세 가지

Service의 모든 공개 메서드는 셋 가운데 하나를 붙인다.

| 애너테이션 | 뜻 | 쓰는 곳 |
|---|---|---|
| `@RequirePermission(XPermissions.Y)` | 그 권한이 있어야 한다 | 대부분 |
| `@PublicApi` | 권한을 요구하지 않는다(명세 1.4의 "공개"). 확인하는 것이 없는 표시이다 | 로그인, 내 권한 조회, 인증 정보 조회, 다른 모듈이 묻는 "지정할 수 있는 사용자인가" |
| `@RequireSystem` | 시스템 처리만 호출한다 | 수료 판정과 그 조건, 수강 만료, 시험 만료 자동 제출 |

### 4.2 시스템 처리 (명세 7장)

- `SystemContextUtil.runAsSystem(Runnable)`, `callAsSystem(Supplier<T>)`(`security`, static): 현재 스레드의 인증을 SYSTEM 주체로 변경해 실행하고 끝나면 원래대로 되돌린다. 중첩해 불러도 된다.
- 호출하는 곳은 넷뿐이다: `completion`의 이벤트 리스너(7.1), `classes.job.EnrollmentExpiryJob`(7.2), `learning.job.ExamExpiryJob`(7.3). 7.4(대기자 승급)는 `EnrollmentService`의 private 메서드라 주체를 변경하지 않는다.
- SYSTEM 주체는 `@RequireSystem`만 통과한다. `@RequirePermission`은 통과하지 못하므로 시스템 처리는 `@RequireSystem` 메서드만 부른다.
- `@RequireSystem` 메서드는 `UserContextUtil.getCurrentUser()`를 읽지 않고 접근 판단(AccessChecker)도 하지 않는다. 사용자용 공개 메서드와 로직이 같으면 private 메서드를 함께 쓴다.
- 배치(Job)는 `@Component` + `@Scheduled`이고 Service를 주입받아 `runAsSystem` 안에서 부른다. 매퍼를 직접 부르지 않는다. '오늘'은 `RequestContextUtil.getTimeZone()`(요청 밖에서는 기본 시간대)으로 정한다. 주기는 `application.yml`의 `app.job.*`에서 읽는다.

### 4.3 이벤트 (아래 모듈이 위 모듈에 일을 시킬 때)

의존 방향의 반대로 일을 시켜야 하는 곳은 둘이고 스프링 이벤트(동기, 같은 트랜잭션)로 한다. Service는 `ApplicationEventPublisher`를 주입받을 수 있다.

| 이벤트(`classes.common`) | 발행 | 수신 | 주체 |
|---|---|---|---|
| `ClassCreatedEvent(classId, courseId)` | `ClassService.create`가 차수, 담당자, 차시를 저장한 뒤 | `learning.event.ClassCreatedEventListener`, `survey.event.ClassCreatedEventListener`가 자기 모듈 Service의 `copyFromCourse(classId, courseId)`를 부른다 | 요청한 사용자 그대로. `copyFromCourse`는 `@RequirePermission(ClassPermissions.CREATE)` |
| `LearningActivityEvent(enrollmentId)` | 진도 저장, 과제 제출·재제출·채점·반려, 시험 응시 확정(자동 제출 포함), 서술형 채점, 필수 설문 응답의 저장 직후 | `completion.event.LearningActivityEventListener`가 `runAsSystem`으로 `CompletionService.judge(enrollmentId)`를 부른다 | SYSTEM |

- 발행하는 줄 위에 단계 주석으로 무엇이 일어나는지 적는다(`//5. 수료 판정 요청`, `//4. 과제, 시험, 설문 복제 요청`).
- 리스너는 Controller처럼 받아서 Service에 넘기기만 한다(`@Component`, `@EventListener`, 한 줄).
- 차수 개설 응답의 `copied` 건수는 이벤트 발행 뒤에 조회 SQL로 센다(표시용 값).
- 차수 개설의 복제를 사용자 주체로 실행하는 것은 명세 7장의 "이벤트 핸들러는 항상 SYSTEM 주체"와 문장이 다르다(복제는 시스템 처리 네 가지에 없다). `decisions-classes.md`에 적는다.

### 4.4 수료 판정 (`completion` 모듈)

`CompletionService.judge(enrollmentId)`(`@RequireSystem`)가 네 조건을 각 모듈의 Service에 묻고 모두 참이면 수료로 변경시킨다. 조건 메서드는 모두 `@RequireSystem`, boolean 반환이다.

| 조건 | 묻는 메서드 |
|---|---|
| 수강 중이고 진도율이 기준 이상 | `EnrollmentService.isProgressSatisfied(enrollmentId)`(ENROLLED가 아니면 false) |
| 필수 과제를 모두 제출 | `AssignmentService.isRequiredAllSubmitted(enrollmentId)` |
| 필수 시험을 모두 합격 | `ExamService.isRequiredAllPassed(enrollmentId)` |
| 필수 설문에 모두 응답 | `SurveyService.isRequiredAllSubmitted(enrollmentId)` |
| 수료로 변경 | `EnrollmentService.complete(enrollmentId)`(ENROLLED일 때만 변경. 0행이면 넘어간다) |

수강 응답의 학습 현황(제출 수, 합격 수, 응답 수)은 표시용 값이므로 수강의 조회 SQL이 서브쿼리로 읽는다.

### 4.5 공통에 추가한 것

- `ApiException.validation(List<FieldViolation>)`: 여러 필드의 위반을 한 번에 담는다(완결성 검사, 가져오기의 commit).
- 사유 코드: `COMMON_EMAIL`, `COMMON_PATTERN`, `COMMON_NOT_EMPTY`, `COMMON_POSITIVE`, `COMMON_DECIMAL_MIN`, `COMMON_DECIMAL_MAX`(같은 이름의 제약 애너테이션을 쓸 수 있다),
  `COMMON_DUPLICATE_VALUE`(이미 있는 값, 목록 안의 중복), `COMMON_INVALID_REFERENCE`(없거나 지정할 수 없는 대상의 ID), `COMMON_NOT_ALLOWED_VALUE`(허용하지 않는 값), `COMMON_LIMIT_EXCEEDED`(상한 초과).
  본문에서 반환하는 검증 오류는 이 넷으로 표현하고 `{Entity}Exceptions`가 생성한다. 더 필요하면 `CommonErrorCode`와 두 메시지 파일에 추가한다.
- `JsonUtil.toList(json, 요소 타입)`: JSON 배열 문자열을 목록으로 읽는다(선택지).
- `common.file`: `CsvUtil`(static), `ExportFile`(파일 이름, 내용), `FileResponseUtil`, `ImportMode`(VALIDATE, COMMIT), `ImportResult`(mode, totalRows, validRows, errorRows, errors[]{row, field, reason}, createdCount). 사용법은 `CsvUtil`의 주석에 있다.
- `GlobalExceptionHandler`: 멀티파트 누락과 크기 초과를 400으로 반환한다.
- `application.yml`의 `spring.messages.basename`에 `messages/enrollment`, `messages/assignment`, `messages/exam`, `messages/survey`를 미리 넣었다. 파일은 모듈 작업자가 채운다.
- API 문서의 태그는 Controller의 `@Tag(name, description)`에 적는다. `OpenApiConfig`는 수정하지 않는다.

### 4.6 인증 정보, 로그인, 시드 (identity 작업자가 작성한다)

- `AuthContextLoader`(security)가 `identity.service.AuthService.loadCurrentUser(userId)`(`@PublicApi`)를 불러 `CurrentUser`를 받는다. `UserContextUtil.loadCurrentUser`는 삭제한다. 권한이 하나도 없는 역할도 `permissionsByRole`의 키로 들어가야 한다.
- 로그인(`POST /api/v1/auth/login`)은 v2대로 옮긴다(`AuthService.login`, `@PublicApi`). 명세의 범위 밖이므로 `decisions-identity.md`에 적는다.
- 시드: `identity.seed`. 권한 89개와 기본 역할 9개는 **명세 6.3, 6.4**대로 넣는다(v2의 카탈로그는 공지 권한이 틀렸다. `dossier-identity.md` 부록 C). `app.seed.enabled`로 켜고 끈다. 시드는 identity의 매퍼를 직접 쓴다(시작 시점에는 현재 사용자가 없다).
- Service가 주입받을 수 있는 것에 `PasswordEncoder`, `JwtService`(AuthService, UserService)와 설정이나 외부 자원을 쓰는 자기 모듈의 보조 빈(파일 저장)을 추가한다.

## 5. 모듈 사이의 계약

판단은 그 모듈의 Service에 묻고, 응답(예외)은 묻는 쪽의 본문이 던진다. 표시용 값(이름, 건수)은 조회 SQL의 조인이나 서브쿼리로 읽는다.
아래 메서드는 제공하는 모듈의 작업자가 이 이름으로 작성한다. 파라미터에는 `@NotNull`을 붙인다.

| 제공 | 메서드 | 권한 선언 | 쓰는 곳 |
|---|---|---|---|
| identity `UserService` | `boolean isAssignable(userId, roleCode)`: 활성 사용자이고 그 역할을 가졌는가 | `@PublicApi` | classes(담당자 지정), development(개발자, 검수자 지정) |
| course `CourseService` | `get(courseId)`: 과정과 표준 구성(복제 원본, 개정 대상 확인) | `course:read` | development, classes, learning, survey |
| course `CourseService` | `publish(...)`: 승인된 프로젝트를 과정으로 등록 | `course:publish` | development(흐름은 development의 Service가 맡는다) |
| course `CourseService` | `boolean isCodeUsed(code)` 등 development가 묻는 판단 | `course:read` | development |
| classes `ClassService` | `boolean isOperator(classId, userId)`(있음), `isInstructor`, `isStaff`(운영자 또는 강사) | `class:read` | learning, survey, notice |
| classes `EnrollmentService` | `boolean isEnrolled(classId, userId)`: 그 차수를 수강 중(ENROLLED)인가 | `@PublicApi` | learning, survey |
| classes `EnrollmentService` | `boolean isOwnEnrolled(enrollmentId, userId, classId)`: 그 사용자의 수강 건이고 ENROLLED이고 그 차수의 것인가 | `@PublicApi` | learning, survey |
| classes `EnrollmentService` | `boolean isOwner(enrollmentId, userId)`: 그 사용자의 수강 건인가(상태 무관) | `@PublicApi` | learning, survey |
| classes `EnrollmentService` | `isProgressSatisfied`, `complete`, 수강 만료 | `@RequireSystem` | completion, Job |
| learning, survey | `copyFromCourse(classId, courseId)` | `class:create` | 자기 모듈의 리스너 |
| learning, survey | 4.4의 조건 메서드 | `@RequireSystem` | completion |

- 수강 판단을 `@PublicApi`로 두는 이유: 묻는 사용자(학습자, 강사)에게 `enrollment:read`가 있는지에 기대지 않으려는 것이다. 판단만 반환하고 REST로 드러나지 않는다.
- 수강 건의 값(차수 ID 등)이 필요하면 판단 메서드에 값을 더하지 않고, 자기 모듈의 조회 SQL에서 `ENROLLMENT`를 조인해 읽는다(공지의 게시된 공지 조회가 `ENROLLMENT`, `CLASS_STAFF`를 읽는 것과 같다).
- 목록의 범위(담당 차수, 본인의 수강 건)는 조회 SQL의 조건으로 한정한다. 다른 모듈의 테이블(`CLASS_STAFF`, `ENROLLMENT`)을 서브쿼리로 읽어도 된다.
- `ENROLLMENT_NOT_ENROLLED`는 `classes.common.EnrollmentErrorCode`에 있고 `EnrollmentExceptions.notEnrolled(enrollmentId)`가 생성한다. learning, survey는 이 static 메서드를 그대로 쓴다.
- 전체 범위 역할(공지 관리자, 설문 관리자)이 없는 차수를 지정하면 공지와 같이 외래키 오류(400)가 된다. 차수의 존재를 묻는 수단은 두지 않는다.
- AccessChecker의 판단 순서는 전체 범위 역할 → 값의 null → 다른 모듈의 Service이다(공지 관리자에게 `class:read`가 없는 것과 같은 문제를 피한다).
- 전체 범위 역할을 가진 사용자는 지정되지 않은 차수도 다룬다(API 6.4의 주석). 다만 "강사로 지정된 차수만"처럼 명세가 자리를 못박은 곳은 그 문장을 따른다.

## 6. 공통 규칙 (도시에들이 "공통"으로 물은 것의 답)

- **PUT의 누락 필드**: CLAUDE.md대로 기본값이나 null로 저장한다(API 정의서의 400은 따르지 않는다).
- **404의 details**: 찾지 못했거나 범위 밖인 그 대상의 ID를 경로 변수의 이름으로 담는다(`classId`, `enrollmentId`). 부모 아래의 목록과 등록은 부모가 없거나 범위 밖이면 부모의 ID로 404이다.
- **작성의 범위 밖**: 명세가 API마다 적은 대로 한다(공지는 403, 설문과 시험 등록은 404).
- **확인 순서**: 권한 → 요청 검증 → 대상 조회와 접근 판단(404) → 저장된 상태의 규칙(400). 소속(404)을 잠금이나 상태(400)보다 먼저 확인한다.
- **본문의 검증 오류**: 첫 위반 하나만 던진다. 여러 위반을 모으는 것은 완결성 검사와 가져오기뿐이다. 목록 원소의 필드 이름은 `items[0].title` 모양이다.
- **Service의 분할과 이름**: 도시에의 제안을 따른다. 메서드는 업무의 말이다(`search`, `get`, `create`, `update`, `delete`와 명세의 동작 `apply`, `approve`, `open`, `submit`, `grade`). 추출은 `export`, 가져오기는 `importFile`.
- **Controller**: Service와 같은 단위(리소스)로 나누고 그 리소스의 모듈에 둔다. `/classes/{classId}/exams`는 learning의 `ExamController`에 있다. 메서드 이름은 Service와 같다.
- **응답 DTO**: 목록과 상세는 `{Entity}Response` 하나를 쓰고 목록에서 쓰지 않는 필드는 null로 둔다. 명세의 응답 필드가 그것과 다른 API는 `{Entity}{동작}Response`를 따로 둔다. 명세가 배열이면 `List<...>`를 그대로 반환한다.
- **권한 상수와 예외 생성**: 엔티티마다 `{Entity}Permissions`, `{Entity}Exceptions`. 권한 값은 명세 6.3의 문자열 그대로이다.
- **오류 코드와 메시지**: 영역 접두어마다 enum과 메시지 파일 하나(`EnrollmentErrorCode`와 `messages/enrollment*.properties`). 접두어가 없는 모듈(identity, course, development)은 `CommonErrorCode`만 쓴다.
- **매퍼**: 엔티티(테이블 묶음)마다. 있는지를 boolean으로 반환하면 `exists~`(선례 `existsStaff`), 건수는 `selectCount~`. 행을 잠그는 조회는 `select~ForUpdate`.
- **정렬**: 명세가 적은 필드만, 필드마다 `asc`와 `desc`. 기본은 명세, 없으면 `createdAt,desc`. 2차 기준은 `ID DESC`.
- **문자열**: 이름과 제목은 공지처럼 앞뒤 공백을 제거해 저장한다.
- **시간대**: 날짜를 일시로 변환할 때는 `RequestContextUtil.getTimeZone()`을 쓴다. 상수(`Asia/Seoul`)나 JVM의 시간대에 기대지 않는다.
- **코드의 모양**: `toResponse`는 private static, private 메서드는 그것을 쓰는 공개 메서드의 아래, 매퍼가 하나면 필드 이름은 `mapper`, 접근 판단은 `accessChecker`.
- **파일 추출**: 요청은 목록의 검색 조건과 `String format`을 받는다(페이지 없음). Service의 `export(request)`가 행을 조회해 `CsvUtil.toExportFile(format, 파일 이름, 열 이름, 행)`으로 `ExportFile`을 반환하고, Controller는 `return FileResponseUtil.attachment(service.export(request));`(반환 타입 `ResponseEntity<byte[]>`)이다. csv가 아닌 형식과 상한(50,000건) 초과는 `CsvUtil`이 400으로 반환한다. 상한을 확인하려면 조회는 상한보다 한 건 많게 읽는다.
- **가져오기**: 요청 DTO는 `MultipartFile file`과 `String mode`를 받는다(Controller는 `@ModelAttribute` 없이 요청 객체 하나). Service의 `importFile(request)`가 `CsvUtil.toImportMode(mode)`, `CsvUtil.read(file)`로 읽고 행마다 검증해 `ImportResult`를 반환한다. VALIDATE는 오류 행이 있어도 200이다. COMMIT은 오류 행이 하나라도 있으면 저장하지 않고 400이다(`ApiException.validation(위반 목록)`, 필드 `rows[n].{열 이름}`, n은 1부터). `ImportResult.errors[].reason`의 문장은 `ErrorMessages`(common.error의 빈)로 생성한다. 가져오기를 하는 Service만 `ErrorMessages`를 주입받을 수 있다.

## 7. 테스트

- 묶음과 모양은 CLAUDE.md의 "테스트"와 `cookbook.md` 4절을 따른다. 테스트 클래스 이름은 프로젝트 전체에서 겹치지 않게 하고 `@Nested`는 한 단계만 쓴다(표 도구의 제약).
- **Service 테스트가 중심이다.** 도시에 9절의 기능 목록(정상, 대안, 예외)을 모두 확인한다. 권한 없음 403, 입력 오류 400, 범위 밖 404, 상태 규칙을 한 클래스에서 확인한다.
- 매퍼 테스트: 매퍼마다 모든 필드 테스트 하나, 그리고 SQL이 하는 일(범위 조건, 필터, 정렬, 조건부 저장, 집계)만 확인한다.
- E2E: 유스케이스 묶음의 주 정상 시나리오만. 여러 모듈에 걸친 것(차수 개설의 복제, 수료 판정)은 `completion`의 E2E가 확인한다.
- 전체 컨텍스트 테스트는 클래스마다 다른 H2 DB 이름을 준다. 시드는 켜 둔다.
- 테스트 목록: 자기 모듈의 기능과 테스트의 대응을 `NOTES/testlist-{번호}-{모듈}.txt`에 `test_table.py`의 입력 형식으로 적고 `python test_table.py --check <프로젝트 루트> <파일>`로 검사한다. 표 이름은 `{모듈 한글 이름}/{Service 이름}` 모양으로 쓴다.

## 8. 작업 방식

- 작업 폴더는 오케스트레이터가 알려 주는 git worktree이다. 그 폴더에서만 쓰고, 끝나면 그 브랜치에 커밋한다(메시지는 한국어). main에 병합하는 것은 오케스트레이터가 한다.
- 자기 모듈의 패키지, `resources/mapper/{모듈}`, 자기 메시지 파일, 자기 테스트만 작성한다. 다른 모듈과 기반의 파일을 수정해야 하면 가장 작게 수정하고 보고의 "범위 밖 수정"에 파일과 이유를 적는다.
- 복제한 공지(`notice`)와 그 테스트는 수정하지 않는다.
- 끝내기 전에 `./gradlew test --console=plain --no-daemon`이 모두 통과해야 한다. 통과하지 못한 채 끝내면 무엇이 왜 실패하는지 보고한다.
- 보고: 한 것(파일 수, 테스트 수), 확인한 것(실행한 명령과 결과), 확인하지 못한 것, 범위 밖 수정, 정한 것(`decisions-{모듈}.md`의 요약).
