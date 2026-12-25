# 도시에: 공통, 보안, 기반 구조, 모듈 사이의 호출 관계 (crosscut)

2026-12-25 작성. 분석만 했다. NEW, BASIC, V2, DOCS의 파일은 수정하지 않았고 gradle과 git의 변경 명령도 실행하지 않았다. 작성한 파일은 이 파일 하나이다.

## 표기

- `API n` = `D:\11_집필\261213_예제기능설계\04. API 정의서.md`의 n줄
- `SYS n` = `D:\11_집필\261213_예제기능설계\01. 시스템 설계서.md`의 n줄
- `V2 파일:줄` = `D:\50_dev\52_repos_npb\261215_example\lms-api-v2\src\main\java\com\example\lms\` 아래의 파일
- `V2X 파일:줄` = `D:\50_dev\52_repos_npb\261215_example\lms-api-v2\src\main\resources\mapper\` 아래의 파일
- `NEW 파일:줄` = `D:\50_dev\52_repos_npb\261215_example\basic-modern-onetime-peek\src\main\java\com\example\lms\` 아래의 파일
- `NEWX 파일:줄` = NEW의 `src\main\resources\mapper\` 아래, `NEWT 파일:줄` = NEW의 `src\test\java\com\example\lms\` 아래, `NEWR 파일:줄` = NEW의 `src\main\resources\` 아래
- `SMOKE n` = `D:\50_dev\52_repos_npb\261215_example\lms-api-v2\scripts\smoke.py`의 n줄
- "사실"은 코드나 문서에서 확인한 것이다. "제안"은 내가 판단한 것이며 정해진 것이 아니다. "미확인"은 확인하지 못한 것이다. `D1`~`D26`은 10절의 결정 항목 번호이다.
- 줄 번호는 2026-12-25에 읽은 파일 기준이다. NEW는 복제 직후의 상태(공지, 차수의 `isOperator`, 공통, 보안만 있다)이다.

## 요약

1. v2 `common`의 20개 클래스 가운데 NEW에 대응이 없는 것은 추출과 가져오기 5개(`CsvFiles`, `ExportRequest`, `ImportRequest`, `ImportResult`, `MultipartBindingAdvice`)와 문항 4개(`QuestionRules`, `ChoicesJson`, `QuestionType`, `SurveyQuestionType`)이다. `PageRequest`, `SortablePageRequest`는 NEW의 방식(요청 DTO의 `page`, `size`, `sort` 필드와 `@SortOptions`, `PageQuery.of`)으로 대체되어 옮길 것이 없다(1절).
2. NEW의 공통에 추가해야 하는 것은 여러 필드의 위반을 받는 `ApiException`의 공개 생성 메서드, 멀티파트 예외 처리 2종, `JsonUtil`의 목록 읽기, 새 사유 코드와 메시지, 파일 추출과 가져오기의 기반이다. v2는 검증 사유를 문장으로 넘긴 곳이 61곳인데 NEW는 사유 코드가 있어야 한다(1.3, 1.4).
3. 추출 11개와 가져오기 4개는 v2에서 csv만 지원하고 `xlsx`는 400이다. 명세 1.5는 `xlsx`가 기본이다. `build.gradle`은 NEW와 V2가 같고 xlsx 라이브러리가 없다. 상한(50,000건, 1,000행, 10MB), validate와 commit, 응답 형식은 명세와 같고 감사 로그는 없다(2절).
4. v2 `security`의 `Access`(역할을 기준으로 한 범위 판단. 공개 메서드 14개, 다른 클래스에서 75회 호출)는 NEW에 없다. `{Entity}AccessChecker`, 다른 모듈 Service의 판단 메서드, 목록 SQL의 범위 조건으로 나뉜다. 범위 유형의 역할이 없을 때의 403은 명세 6.2에 따라 404 또는 빈 목록이 된다. 인증만 요구하는 표시(`@PublicApi`)와 로그인은 NEW에 없다(3절).
5. 시드는 v2 `DataSeeder`가 `ROLE`이 비어 있을 때 권한 88개, 역할 9개, 계정 10개를 넣는다. 명세는 권한 89개이고 역할 3개의 부여 권한이 다르다. NEW에는 `app.seed` 설정만 남아 있고 시드 코드도 identity의 매퍼와 Service도 없다(4절).
6. 시스템 처리 네 가지는 v2에서 모두 권한 선언이 없는 컴포넌트와 private 메서드로 실행되고 `SYSTEM` 주체의 표현이 없다. NEW는 `@RequirePermission`이 `hasAuthority`이고 `UserContextUtil`이 `CurrentUser`가 아닌 주체에 401을 반환하므로, 시스템 주체를 `CurrentUser`로 표현하고 권한을 부여하는 방법을 정해야 한다(5절, D10).
7. v2의 컴파일 의존은 한 방향(development → course, identity. classes → course, identity. learning, survey, notice → classes, course, identity)이지만 실행 시점에는 classes가 learning, survey를 확장점 인터페이스 3개로 호출한다. NEW의 주입 규칙에는 확장점도 이벤트 발행도 없다(6절, D12, D13).
8. 명세 6.4의 권한으로는 통과하지 못하는 모듈 사이의 질문이 넷 있다. 담당자로 지정할 수 있는 사용자인지(`user:read`가 없다), 차수 개설 때의 과제, 시험, 설문 복제(`assignment:create` 등이 없다), 수료 판정(강사에게 `survey` 권한이 없고 수강 건을 수료로 변경하는 권한 코드가 없다), 수강 응답의 학습 현황이다(6.6).
9. 목록의 범위와 게시된 공지의 조회 조건은 NEW에서도 SQL이 다른 모듈의 테이블을 직접 읽는다(`NEWX notice/NoticeMapper.xml:81`, `PublishedNoticeMapper.xml:13-14`). "판단은 그 모듈의 Service에 묻는다"는 단건의 담당 판단에만 쓰이고 있다(6.5).
10. `smoke.py`는 493곳의 확인(`check` 호출)을 15개 구간으로 실행한다. 수강 기간 만료(명세 7.2)는 확인하지 않는다. 지금의 명세와 다른 기대는 오류 코드 이름 전부, `is` 접두어 필드, 담당자 단수 필드, `xlsx` 400, 공지의 403과 404 여섯 곳, 공지 이력 3건, 로그인이다(7절).
11. NEW의 `application.yml`에는 `app.seed.*`, `app.upload-dir`, 멀티파트 설정이 남아 있고 이를 읽는 코드는 없다. `@EnableScheduling`은 켜져 있다. NEW는 JVM의 시간대를 정하지 않으므로 배치의 "오늘"과 cron의 시간대를 `app.default-time-zone`으로 정해야 한다(8절).
12. 시스템 설계서(01)에는 계층, 모듈 의존, 이벤트, 배치, 감사 로그를 정한 절이 없다. 구현 규칙은 API 정의서의 1.4, 1.5, 6.6 공통 규칙, 7장에 있다. 01의 엔티티 묶음은 차시 진도를 "차수, 수강"에 둔다(9절).
13. 여러 모듈의 작업자가 함께 수정하게 되는 파일은 `application.yml`, `OpenApiConfig`와 `NoticeApiDocsTest`, `GlobalExceptionHandler`, `ApiException`, `CommonErrorCode`와 메시지 파일, `JsonUtil`, `build.gradle`, `UserContextUtil`, `SecurityConfig`이다(8.5).
14. 결정이 필요한 것은 26개이다(10절). 구현의 모양이 달라지므로 먼저 정해야 하는 것은 인증만 요구하는 메서드의 표시(D5), 현재 사용자의 조회(D6), 시스템 주체(D10), 차수 개설 때의 복제(D12), 수료 판정의 자리(D13), 수강 건의 판단 방법(D14), Service가 주입받을 수 있는 것(D23)이다. 추출과 가져오기의 기반(D1~D3)과 새 사유 코드(D4)는 기반 단계에서 함께 정한다.

---

## 1. v2 common의 클래스별 정리

### 1.1 클래스별 표

"쓰는 곳"은 `import com.example.lms.common.X`가 있는 파일 수를 모듈별로 센 것이다. "제안"은 정해진 것이 아니다. NEW의 `common` 바로 아래에는 클래스를 두지 않으므로 제안은 `error`, `paging`, `validation`, `web`, `util` 가운데에서 선택했고, 그 다섯에 들어가지 않는 것은 그렇다고 적었다.

| v2 클래스(줄 수) | 하는 일 | 쓰는 곳 | NEW의 대응 | 제안 |
|---|---|---|---|---|
| `ApiException`(52) | 오류 코드, 문장, 필드 오류 목록을 담는다. 생성 메서드는 `notFound()` 27, `forbidden()` 31, `forbidden(문장)` 35, `invalidState(문장)` 39, `validation(field, 문장)` 44, `validation(List<FieldError>)` 49 | classes 4, course 2, development 3, identity 6, learning 7, notice 1, security 3, survey 1 | `NEW common/error/ApiException.java`(111). 문장을 받지 않고 오류 코드와 `details`, 위반(`FieldViolation`: field, value, reason, params)을 받는다. HTTP 상태를 예외가 갖는다(23) | 그대로 쓴다. 위반 목록을 받는 공개 생성 메서드가 없다(목록을 받는 생성자는 private, 41). `validation(List<FieldViolation>)`을 추가한다(1.4의 ①) |
| `ErrorCode`(42) | 오류 코드 19개의 단일 enum. HTTP 상태와 기본 문장을 enum이 갖는다 | classes 2, development 1, identity 3, learning 2, security 2, survey 1 | `NEW common/error/ErrorCode.java`(인터페이스, 22), `CommonErrorCode.java`(21개), 모듈의 enum(`NoticeErrorCode`) | 모듈마다 enum을 둔다. 대응은 1.2 |
| `ErrorResponse`(40) | `{code, message, errors[]{field, reason}}` | classes 1, common 2, course 1, development 2, identity 1 | `NEW common/error/ErrorResponse.java`(56). `{code, message, details, errors[]{field, value, code, reason}}` | 그대로 쓴다 |
| `GlobalExceptionHandler`(108) | 예외를 응답으로 변환한다. 처리기 11개(31, 38, 46, 55, 63, 68, 75, 80, 85, 91, 97) | (스프링이 호출) | `NEW common/web/GlobalExceptionHandler.java`(201). 처리기 12개(51~187) | NEW에 없는 것은 `MissingServletRequestPartException`(V2 68), `MaxUploadSizeExceededException`(V2 80)이다. 추가한다(1.4의 ②) |
| `CsvFiles`(154) | 추출 응답 생성(29), 가져오기 모드 확인(62), csv 읽기(73), 자체 csv 파서. 상한 상수(21~23) | classes 3, course 1, development 1, identity 2, learning 3, survey 1 | 없다 | 2절과 D1, D2. 파일의 내용을 생성하고 읽는 일은 `common.util`의 static 클래스, 내려받기 응답으로 변환하는 일은 `common.web`으로 나눌 수 있다. 다섯 패키지에 꼭 일치하는 곳이 없다 |
| `ExportRequest`(13) | 추출 요청의 `format`(문자열) | development 2, identity 2, learning 4, survey 2 | 없다 | 모듈의 `service.dto`에 `{Entity}ExportRequest`를 둔다. `format`은 enum으로 받으면 올바르지 않은 값이 `COMMON_TYPE_MISMATCH`가 된다(공지의 `NoticeStatus status`와 같은 방식). enum을 둘 곳은 D2 |
| `ImportRequest`(23) | 가져오기 요청의 `file`(`@NotNull MultipartFile`), `mode`(문자열) | classes 2, development 2, identity 2 | 없다 | 모듈의 `service.dto`에 `{Entity}ImportRequest`를 둔다. Service가 `MultipartFile`(웹의 타입)을 받게 된다(2.6) |
| `ImportResult`(49) | 가져오기 응답 `{mode, totalRows, validRows, errorRows, errors[]{row, field, reason}, createdCount}`. `static of(commit, totalRows, errors, createdCount)` 44 | classes 2, development 2, identity 2 | 없다 | 응답 DTO의 이름 규칙에 맞추면 `ImportResponse`이다. `of`와 `@AllArgsConstructor`는 둘 수 없다(DTO는 값만 담는다). 세 모듈이 함께 쓰므로 공통에 둔다. 둘 곳은 D2 |
| `MultipartBindingAdvice`(26) | `MultipartFile` 필드에 문자열이 오면 형식 오류가 아니라 파일이 없는 것으로 처리한다(`@InitBinder`, 17~25) | (스프링이 호출) | 없다 | 옮기지 않으면 그 경우가 `COMMON_TYPE_MISMATCH`(필드 `file`)가 된다(`NEW common/web/GlobalExceptionHandler.java:69-72, 112-113`). 옮긴다면 `common.web`이다. 어느 쪽인지는 D3에 포함했다 |
| `OpenApiConfig`(32) | API 문서의 제목과 보안 스킴 | - | `NEW common/web/OpenApiConfig.java`(64). 태그의 이름과 설명을 모아 둔다(34~52, 61~63) | 그대로 쓴다. 태그를 추가하는 방법은 D20 |
| `PageQuery`(29) | page, size, orderBy(문자열). `getLimit` 22, `getOffset` 26 | classes 4, course 2, development 2, identity 4, learning 6, notice 3 | `NEW common/paging/PageQuery.java`(44). `PageQuery<S extends SortOption>`, `of(page, size, sortType, sort)` 35, `of(page, size)` 41 | 그대로 쓴다. 조회 조건 객체의 `page`에 담는다 |
| `PageRequest`(52) | 요청 DTO가 구현하는 인터페이스. 기본값(page 0, size 20, 최대 100: 15~27), `toQuery(orderBy)` 30, `like(keyword)` 43 | classes 2, course 1, development 1, identity 2, learning 3, notice 2 | 없다. 필요 없다 | 요청 DTO가 `page`, `size` 필드와 `@Min`, `@Max`를 직접 갖는다(`NEW notice/service/dto/NoticeSearchRequest.java`). `like`는 매퍼 XML의 `<bind>`와 요청 필드의 `@Size(max = 50)`으로 대체된다 |
| `SortablePageRequest`(38) | `sort` 문자열을 허용 목록(API 필드 → SQL 식)으로 변환한다(19~37) | classes 3, course 1, development 1, identity 2, learning 3, notice 2 | 없다. 필요 없다 | `SortOption`을 구현한 enum, `@SortOptions(enum)`, 매퍼 XML의 `<choose>`로 대체된다 |
| `PageResponse`(42) | `{items, page, size, totalElements, totalPages}`. `of` 34, 변환 함수를 받는 `of` 39 | classes 4, course 2, development 2, identity 4, learning 4, notice 2 | `NEW common/paging/PageResponse.java`(40). `of(items, PageQuery<?>, total)` 34 하나이다 | 그대로 쓴다. 변환은 Service의 `toResponses`가 한다 |
| `QuestionRules`(68) | 시험 문항의 유형별 규칙. `validateQuestion` 16(위반이면 예외), `checkQuestion` 29(위반 목록 반환), `validateAnswer` 51(응시자의 답안 형식) | development 1(`DevCurriculumService:252, 397`), learning 2(`ExamService:127, 142`, `ExamAttemptService:132`) | 없다 | 클래스에 붙이는 검증 애너테이션은 `@Ordered`뿐이므로 Service 본문에서 부르는 static 검사 클래스로 옮긴다. 둘 곳은 D7 |
| `ChoicesJson`(27) | 선택지 목록과 JSON 문자열의 변환. `toJson` 19, `toList` 24 | course 2, development 3, learning 2, survey 1(호출 19곳) | `NEW common/util/JsonUtil.java`(30)의 `toJson(Object)` 22가 쓰기를 대신한다. 읽기는 `toMap(String)` 27뿐이라 문자열 목록을 읽는 메서드가 없다 | `JsonUtil`에 문자열 목록을 읽는 메서드를 추가한다(1.4의 ③). v2는 응답 DTO의 `from`에서 변환하지만(`course/service/dto/CourseExamQuestionResponse.java:44` 등 4곳) NEW는 Service의 `toResponse`에서 한다 |
| `UuidTypeHandler`(36) | UUID 컬럼의 MyBatis 변환 | (MyBatis가 호출) | `NEW common/util/UuidTypeHandler.java`(36). 동일하다 | 그대로 쓴다 |
| `UuidV7`(27) | UUIDv7 생성(`next()` 14) | classes 3, course 7, development 8, identity 3, learning 9, notice 3, survey 4 | `NEW common/util/UuidV7.java`(27). 동일하다 | 그대로 쓴다. NEW는 엔티티의 필드 초기화에서 부른다 |
| `type/QuestionType`(5) | `MULTIPLE`, `SHORT`, `ESSAY` | common 1, course 3, development 6, learning 9 | 없다 | 다섯 패키지에 enum을 둘 곳이 없다. D7 |
| `type/SurveyQuestionType`(5) | `RATING`, `CHOICE`, `TEXT` | course 3, development 4, survey 5 | 없다 | D7 |

추출과 가져오기의 요청 DTO는 v2에서 상속으로 묶여 있다. 목록과 추출이 조건을 함께 쓰면 `{Entity}Filter`를 `{Entity}SearchRequest`(`SortablePageRequest` 구현)와 `{Entity}ExportRequest`가 상속한다(`V2 classes/service/dto/ClassExportRequest.java:9`, `ClassSearchRequest.java:12` 등 6쌍: Class, Enrollment, Course, User, ExamAttempt, Submission). NEW의 공지에는 요청 DTO의 상속이 없다. 명세는 추출이 "해당 목록 API와 같은 필터 쿼리"를 받는다고 적는다(API 135). 필드를 두 DTO에 각각 적을지 상속을 둘지는 D2에 포함했다.

### 1.2 오류 코드의 대응

v2의 `ErrorCode` 19개(V2 common/ErrorCode.java)와 명세 1.3(API 74~97)의 대응이다. HTTP 상태는 모두 같다.

| v2 | 명세와 NEW | 비고 |
|---|---|---|
| `VALIDATION_FAILED` | `COMMON_VALIDATION_FAILED` | NEW에 있다 |
| `INVALID_STATE` | `COMMON_INVALID_STATE` | NEW에 있다 |
| `DUPLICATE_CODE`, `ROLE_IN_USE`, `SYSTEM_ROLE_PROTECTED`, `LAST_ADMIN_REQUIRED` | `COMMON_` 접두어를 붙인 이름 | NEW의 `CommonErrorCode`에 이미 있다(`NEWR messages/common.properties:4-7`). 메시지도 있다 |
| `UNAUTHENTICATED`, `FORBIDDEN`, `NOT_FOUND`, `INTERNAL_ERROR` | `COMMON_` 접두어를 붙인 이름 | NEW에 있다 |
| `APPLY_PERIOD_CLOSED`, `ALREADY_APPLIED`, `NOT_ENROLLED` | `ENROLLMENT_APPLY_PERIOD_CLOSED`, `ENROLLMENT_ALREADY_APPLIED`, `ENROLLMENT_NOT_ENROLLED`(API 82~84) | NEW에 없다. 수강을 가진 모듈의 enum |
| `DUE_DATE_PASSED` | `ASSIGNMENT_DUE_DATE_PASSED`(API 85) | NEW에 없다 |
| `ALREADY_SUBMITTED` | 과제는 `ASSIGNMENT_ALREADY_SUBMITTED`(API 86), 설문은 `SURVEY_ALREADY_SUBMITTED`(API 91) | v2의 코드 하나가 둘로 나뉜다 |
| `EXAM_NOT_OPEN`, `ATTEMPT_LIMIT_EXCEEDED`, `ATTEMPT_EXPIRED` | `EXAM_NOT_OPEN`, `EXAM_ATTEMPT_LIMIT_EXCEEDED`, `EXAM_ATTEMPT_EXPIRED`(API 87~89) | NEW에 없다 |
| `SURVEY_NOT_OPEN` | `SURVEY_NOT_OPEN`(API 90) | NEW에 없다 |
| (없음) | `NOTICE_NOT_DRAFT`, `NOTICE_ALREADY_ARCHIVED`, `NOTICE_CREATE_FORBIDDEN`(API 92, 93, 96) | NEW에 있다 |

- 명세의 영역 접두어는 `COMMON_`, `ENROLLMENT_`, `ASSIGNMENT_`, `EXAM_`, `SURVEY_`, `NOTICE_` 여섯이다(API 67). `ENROLLMENT_NOT_ENROLLED`는 수강을 가진 모듈의 코드인데 진도 저장, 과제 제출, 시험 응시, 설문 응답에서 반환한다(v2는 `ClassAccess.myActiveEnrollment`가 던진다, `V2 classes/service/ClassAccess.java:125-131`. SMOKE 843~844, 855가 확인한다). 그 예외를 누가 생성하는지는 6.7의 수강 판단 행과 D14에 적었다.
- `ErrorCodeTest`는 `com.example.lms` 아래에서 `ErrorCode`를 구현한 enum과 `classpath:messages/*.properties`를 찾아 검사하므로 enum과 메시지 파일을 추가해도 테스트는 수정하지 않는다. 다만 `application.yml`의 `spring.messages.basename`(NEWR application.yml:6, 지금은 `messages/common,messages/notice`)에는 파일마다 추가해야 하고, 누락은 그 테스트가 찾지 못한다(cookbook.md 요약 9).
- API 문서의 머리말에 접두어의 설명이 `COMMON_` 공통, `NOTICE_` 공지 둘만 적혀 있다(`NEW common/web/OpenApiConfig.java:24`). 접두어가 늘면 그 문장도 수정한다.

### 1.3 v2가 문장으로 넘기던 검증 사유

v2는 `ApiException.validation(field, 문장)`을 54곳, `validation(목록)`을 7곳(`V2 classes/service/LessonService.java:145`, `common/QuestionRules.java:19`, `development/service/DevCurriculumService.java:259, 325, 436`, `DevProjectService.java:214`, `identity/service/UserService.java:133`)에서 쓴다. NEW의 `errors[]` 항목은 사유 코드(`code`)가 있어야 하고 문장은 메시지 파일에서 요청의 언어로 생성된다. 명세의 사유 코드는 11개뿐이다(API 101~110). v2의 문장을 종류별로 묶으면 다음과 같다.

| 종류 | v2의 필드와 문장(요지) | NEW에서의 대응 |
|---|---|---|
| 길이, 범위, 필수 | `keyword` 1~50자, `page` 0 이상, `size` 1~최대, `content` 10,000자 이하, `title` 1~200자 등 | 요청 DTO의 Bean Validation(`COMMON_SIZE`, `COMMON_MIN`, `COMMON_MAX`, `COMMON_NOT_BLANK`, `COMMON_NOT_NULL`). 새 코드가 필요 없다 |
| 두 필드의 순서 | `endDate`, `applyEndAt`, `closeAt`, `endAt`, `from` | 같은 요청 안의 같은 타입이면 `@Ordered`(`COMMON_ORDERED`). 타입이 다른 것(`applyEndAt`은 일시, `endDate`는 날짜: "신청 종료 일시는 학습 종료일을 넘을 수 없습니다")과 저장된 값과의 비교("연장만 할 수 있습니다")는 `@Ordered`로 표현할 수 없어 본문에서 검사한다. 사유 코드를 정해야 한다 |
| 정렬 | `sort` 정렬할 수 없는 필드, 방향 | `@SortOptions`(`COMMON_SORT_NOT_ALLOWED`) |
| 목록 안의 중복 | `sortOrder` 정렬 순서 중복(6곳), `roleIds`, `permissionIds`의 중복 | 새 사유 코드가 필요하다 |
| 없는 대상을 가리킴 | `roleIds`, `permissionIds`의 존재하지 않는 ID, `answers`의 설문에 없는 문항 | 새 사유 코드가 필요하다 |
| 이미 사용 중인 값 | `email` 이미 사용 중인 이메일(단건, 가져오기의 행) | 새 사유 코드가 필요하다. 역할 코드, 개발과정 코드의 중복은 검증 실패가 아니라 `COMMON_DUPLICATE_CODE`이다(API 78) |
| 다른 값에 따라 정해지는 범위 | `score` 0~배점, `positionSec` 차시 길이 이하, `capacity` 점유 인원 이상, `answer` 1~선택지 수 | `COMMON_MAX`, `COMMON_MIN`을 params와 함께 쓰거나 새 코드를 둔다 |
| 개수 | `choices` 2~10개, `lessons` 1건 이상, `exams[i].questions` 1건 이상, `surveys[i].questions` 1건 이상 | `@Size`를 쓰면 `COMMON_SIZE`인데 그 문장이 "{max}자 이하여야 합니다."여서(`NEWR messages/common.properties:20`) 개수와 최소 길이의 위반에는 올바르지 않은 문장이 된다 |
| 유형에 따른 필수 | `MULTIPLE`의 `choices`, `answer`, `SHORT`의 `answer`, `CHOICE` 설문 문항의 `choices`, 평점 1~5, `content`와 `file` 가운데 하나 | 본문에서 검사한다. 새 사유 코드가 필요하다 |
| 지정할 수 없는 사용자 | 활성 사용자가 아님, 그 역할이 없는 사용자(`V2 identity/service/UserDirectory.java:93, 96`) | 새 사유 코드가 필요하다(명세는 `COMMON_VALIDATION_FAILED`라고만 적는다, API 660) |
| 파일 | `file` 누락, 확장자, 크기(10MB, 20MB), 읽기 실패, 행 수, 열 이름 행 없음, `format`, `mode` | `format`, `mode`는 enum으로 받으면 `COMMON_TYPE_MISMATCH`이다. 나머지는 새 사유 코드가 필요하다 |
| 그 밖 | `course.code` 개정 대상 과정의 코드와 같아야 함, `dueAt` 현재 이후, `status` `GRADED` 또는 `REJECTED`, `status` 모집 중인 차수의 수정 가능 필드 | 모듈의 도시에가 다룬다 |

- 명세에 없는 사유 코드를 추가하면 명세 1.3의 표(API 101~110)와 달라진다. DOCS는 이 작업에서 수정할 수 없으므로 추가한 코드를 목록으로 남겨야 한다(D4).
- `CommonErrorCode`에 없는 제약 애너테이션(`@Email`, `@Pattern`, `@Positive` 등)을 쓰면 `COMMON_` + 애너테이션 이름이 사유 코드로, 애너테이션의 기본 문장이 사유로 응답된다(`NEW common/web/GlobalExceptionHandler.java:136-143`). 명세에 없는 코드가 조용히 생긴다.
- Service의 `@Valid` 위반 경로는 "메서드.파라미터" 두 마디를 뺀 나머지가 필드 이름이 된다(`NEW common/web/GlobalExceptionHandler.java:87-91`). `questions[0].choices` 같은 중첩 경로는 그대로 남는다. 목록의 원소에 붙인 제약(`List<@NotBlank String>`)의 경로가 어떤 이름이 되는지는 실행해서 확인하지 않았다(미확인. dossier-development.md 8.6의 11번도 같은 점을 적었다).

### 1.4 NEW의 공통에 추가해야 하는 것

모듈의 도시에들이 공통으로 넘긴 항목(dossier-development.md 7.5, 8.6. dossier-course.md D8, D11, D12, D20. dossier-identity.md D13)과 내가 확인한 것을 합쳤다. 여러 모듈이 같은 파일을 수정하게 되므로 기반을 맡은 쪽이 먼저 한 번에 추가하는 것이 안전하다(제안).

| 번호 | 파일 | 필요한 것 | 근거 |
|---|---|---|---|
| ① | `NEW common/error/ApiException.java` | 위반 목록을 받는 공개 생성 메서드. 응답으로 변환하는 쪽은 이미 목록을 처리한다(`NEW common/error/ErrorMessages.java:33-40`) | 검수 요청의 설계 완결성(API 76), 가져오기 commit의 오류 행(API 162), 문항 규칙의 여러 위반 |
| ② | `NEW common/web/GlobalExceptionHandler.java` | `MissingServletRequestPartException`(파일 파트 누락), `MaxUploadSizeExceededException`(스프링의 상한 초과)의 처리기. 지금은 `Exception` 처리기(187)로 가서 500이 된다 | v2는 400(V2 common/GlobalExceptionHandler.java:68-72, 80-82) |
| ③ | `NEW common/util/JsonUtil.java` | JSON 배열을 문자열 목록으로 읽는 메서드 | `CHOICES_JSON` 컬럼 6개(`NEWR db/schema-h2.sql:89, 116, 187, 211, 388, 454`. `schema.sql`은 JSONB, H2는 VARCHAR) |
| ④ | `NEW common/error/CommonErrorCode.java`, `NEWR messages/common*.properties` | 1.3의 새 사유 코드와 메시지. `error.COMMON_SIZE`의 문장 | D4 |
| ⑤ | 모듈마다 | 오류 코드 enum, `{Entity}Exceptions`, 메시지 파일 2개, `spring.messages.basename` | 1.2 |
| ⑥ | `NEW security` | 인증만 요구하는 메서드의 표시 | 3.4, D5 |
| ⑦ | `NEW security` | 시스템 주체로 실행하는 수단 | 5.4, D10 |
| ⑧ | 위치 미정, `build.gradle` | 추출과 가져오기의 기반(파일 쓰기와 읽기, 내려받기 응답, 응답 DTO, 상한) | 2절, D1~D3 |
| ⑨ | 위치 미정 | `QuestionType`, `SurveyQuestionType`, 문항 규칙 검사 | D7 |
| ⑩ | `NEW common/web/OpenApiConfig.java`, `NEWT notice/rest/NoticeApiDocsTest.java` | 태그의 이름과 설명, 머리말의 접두어 설명 | D20 |

---

## 2. 추출과 가져오기

### 2.1 엔드포인트

명세의 추출 11개와 가져오기 4개가 v2에 모두 있다. 권한은 명세와 같다.

| 명세 | 경로 | v2 Controller | v2 Service(권한 선언의 줄) | 파일 이름과 열 |
|---|---|---|---|---|
| 2장 ㉝(API 207) | GET `/course-dev-projects/{id}/export` | `development/rest/DevCurriculumController.java:60` | `DevCurriculumService`(466, `dev_curriculum:export`) | `dev-curriculum-{코드}`. 항목 유형별 16열(495) |
| 2장 ㉞(API 208) | GET `/courses/export` | `course/rest/CourseController.java:83` | `CourseService`(104, `course:export`) | `courses`. id, code, versionNo, title, status, defaultMinProgressRate, sourceProjectId, publishedAt, classCount(116) |
| 3장 ⑳(API 612) | GET `/classes/export` | `classes/rest/ClassController.java:60` | `ClassService`(228, `class:export`) | `classes`. id, title, cohortName, status, applyStartAt, applyEndAt, startDate, endDate, capacity, enrolledCount, waitingCount, operator 등(241) |
| 5장 ㉚(API 1155) | GET `/classes/{classId}/enrollments/export` | `ClassController.java:136` | `EnrollmentService`(175, `enrollment:export`) | `enrollments`. id, userName, email, status, waitingNo, appliedAt, approvedAt, progressRate, completedLessons, totalLessons, assignmentDone, assignmentTotal, examPassed, examTotal, surveyDone, surveyTotal, isCompleted(193) |
| 5장 ㉛(API 1156) | GET `/classes/{classId}/lesson-progresses/export` | `learning/rest/LessonProgressController.java:43` | `LessonProgressService`(130, `progress:export`) | `lesson-progresses`. enrollmentId, userName, email, status 등(140) |
| 5장 ㉜(API 1157) | GET `/assignments/{id}/submissions/export` | `learning/rest/SubmissionController.java:53` | `SubmissionService`(195, `submission:export`) | `submissions`. submissionId, enrollmentId, userName, status 등(206) |
| 5장 ㉝(API 1158) | GET `/exams/{examId}/exam-attempts/export` | `learning/rest/ExamAttemptController.java:54` | `ExamAttemptService`(246, `exam_attempt:export`) | `exam-attempts`. examAttemptId, enrollmentId, userName 등(258) |
| 5장 ㉞(API 1159) | GET `/exams/{examId}/exam-answers/export` | `ExamAttemptController.java:64` | `ExamAttemptService`(263, `exam_answer:export`) | `exam-answers`. examAttemptId, userName, questionOrder, type 등(274) |
| 5장 ㉟(API 1160) | GET `/surveys/{id}/survey-responses/summary/export` | `survey/rest/SurveyController.java:80` | `SurveyService`(193, `survey_response:export`) | `survey-summary`. questionOrder, type, question, value, count(212). 응답자 정보가 없다 |
| 6장 ⑭(API 1625) | GET `/users/export` | `identity/rest/UserController.java:62` | `UserService`(90, `user:export`) | `users`. userId, email, name, status, roles, createdAt(100). 비밀번호 해시가 없다 |
| 6장 ⑯(API 1627) | GET `/user-roles/export` | `UserController.java:89` | `UserRoleService`(83, `user_role:export`) | `user-roles`. userId, email, name, roleId, roleCode, roleName, grantedAt, grantedBy(90) |
| 2장 ㉛(API 205) | POST `/course-dev-projects/{id}/dev-lessons/import` | `DevCurriculumController.java:86` | `DevCurriculumService`(351, `dev_curriculum:import`) | 열: title, sortOrder, durationSec, contentUrl |
| 2장 ㉜(API 206) | POST `.../dev-exams/{devExamId}/dev-exam-questions/import` | `DevCurriculumController.java:156` | `DevCurriculumService`(380, `dev_curriculum:import`) | 열: type, question, choices(`\|`로 구분), answer, points, sortOrder |
| 3장 ㉑(API 613) | POST `/classes/{classId}/lessons/import` | `ClassController.java:108` | `LessonService.importLessons`(97, `lesson:import`) | 열: title, sortOrder, durationSec, contentUrl. 준비 상태(`DRAFT`)의 차수에만(100~102) |
| 6장 ⑮(API 1626) | POST `/users/import` | `UserController.java:67`(`consumes = MULTIPART_FORM_DATA_VALUE`) | `UserService.importUsers`(105, `user:import`) | 열: email, name, initialPassword(API 153) |

### 2.2 v2의 추출

- 형식은 csv 하나이다. `format`이 누락되었거나 `csv`이면 csv를 반환하고 그 밖의 값(`xlsx` 포함)이면 400(필드 `format`) 오류를 반환한다(`V2 common/CsvFiles.java:31-33`). 클래스 주석도 csv만 지원하고 xlsx는 400이라고 적는다(17). SMOKE 154가 `format=xlsx`의 400을 확인한다.
- 응답은 `ResponseEntity<byte[]>`이다. UTF-8 BOM으로 시작하고(37) 줄바꿈은 CRLF(58), 쉼표와 따옴표와 줄바꿈이 있는 값은 따옴표로 감싼다(53~55). 헤더는 `Content-Disposition: attachment; filename="{이름}.csv"`(41), `Content-Type: text/csv;charset=UTF-8`(42)이다. 파일 이름에 날짜는 없다.
- Service가 `ResponseEntity<byte[]>`를 반환하고 Controller는 그대로 반환한다(`V2 classes/service/EnrollmentService.java:177`, `identity/rest/UserController.java:63`).
- 상한은 50,000건이다(`CsvFiles.MAX_EXPORT_ROWS`, 21). 초과하면 400(필드 `format`) 오류를 반환한다(34~36). 상한을 확인하는 방식은 세 가지가 섞여 있다.
  - 조회를 상한 + 1건으로 제한하고 `CsvFiles.export`가 판단한다: `ClassService:234`, `CourseService:108`, `UserService:94`, `UserRoleService:86`.
  - Service가 직접 검사한다: `EnrollmentService:181-184`.
  - 조회에 제한이 없고 전부 읽은 뒤 `CsvFiles.export`의 건수 검사에만 의존한다: `SubmissionService`(195~206), `ExamAttemptService`(246~274), `LessonProgressService`(130~140), `DevCurriculumService`(466~495), `SurveyService`(193~212).
- 필터는 목록과 같은 조건 객체를 쓰고 페이지는 적용하지 않는다(API 135와 같다).
- 사용자-역할 추출은 지금의 부여 현황만 반환한다. 변경 이력은 저장 구조가 없다고 주석에 적혀 있다(`V2 identity/service/UserRoleService.java:82`). 명세의 설명은 "부여 현황, 변경 이력 추출"이다(API 1627).
- 감사 로그는 남기지 않는다. 생략한다는 주석이 `V2 course/service/CourseService.java:115`, `development/service/DevCurriculumService.java:494`에 있다.

### 2.3 v2의 가져오기

- 요청은 `multipart/form-data`의 `file`과 `mode`이다. Controller가 요청 객체(`ImportRequest`)로 받고 `@Valid`를 붙인다(`ClassController.java:108`, `DevCurriculumController.java:86, 156`). `UserController.java:67`에는 `@Valid`가 없다.
- `mode`는 누락되었거나 `validate`이면 검증만, `commit`이면 저장, 그 밖의 값이면 400(필드 `mode`)이다(`CsvFiles.isCommit`, 62~70).
- 파일 읽기(`CsvFiles.read`, 73~111)는 다음 순서로 확인하고 모두 400(필드 `file`)이다. 파일 누락 또는 빈 파일(74~76), 이름이 `.csv`로 끝나지 않음(77~80), 10MB 초과(81~83), 읽기 실패(84~89), BOM 제거(90~92), 열 이름 행 없음(94~96), 1,000행 초과(98~100). 첫 줄이 열 이름이고 값은 앞뒤 공백을 제거하며 빈 값은 null이 된다(101~109).
- 행마다 검증해 오류를 모은다. 오류 항목은 `{row, field, reason}`이고 `row`는 열 이름 행을 뺀 1부터의 번호이다(`V2 classes/service/LessonService.java:111`). 검증은 손으로 적은 검사(`LessonService:116-129`)와 행을 요청 DTO로 변환해 `jakarta.validation.Validator`로 검사하는 방식(`DevCurriculumService:99, 448`, `UserService:54, 118`)이 섞여 있다. 두 Service가 `Validator`를 주입받는다.
- `validate`이면 저장하지 않고 `ImportResult.of(false, 행 수, 오류, null)`을 반환한다(`LessonService:140-142`). `commit`인데 오류 행이 하나라도 있으면 저장하지 않고 400 오류를 반환하며 필드는 `rows[n].{field}`이다(143~147). 오류가 없으면 모두 저장하고 `createdCount`를 반환한다(148~149). Service가 `@Transactional`이라 한 트랜잭션이다(API 166과 같다).
- 사용자 일괄 등록은 파일 안의 이메일 중복과 기존 이메일 중복을 행의 오류로 반환하고(`UserService:105-138`, API 167과 같다) 등록한 사용자에게 `LEARNER`를 부여한다(SMOKE 818~822).
- 상태에 따른 400(`INVALID_STATE`): 준비 상태가 아닌 차수의 차시 가져오기(`LessonService:100-102`, SMOKE 816~817). 명세는 잠금 상태의 개발 프로젝트도 같은 오류로 적는다(API 163). 개발 프로젝트 쪽의 확인은 development 도시에가 다룬다.
- SMOKE가 확인하는 가져오기: validate(시스템 관리, 과정 개발, 차수 개설 구간), commit의 오류 행 400(807~808), commit 성공과 `createdCount`(809~811, 818~820, 826~831), `mode` 오류 400(813~814), csv가 아닌 파일 400(815).

### 2.4 명세 1.5와 v2의 차이

| 항목 | 명세 | v2 |
|---|---|---|
| 추출 형식 | `xlsx`(기본), `csv`(API 134). 1.1도 `xlsx`, `csv`를 적는다(API 23) | csv만. `format`이 누락된 경우 csv. `xlsx`는 400 |
| 가져오기 파일 | xlsx 또는 csv(API 151) | csv만 |
| 상한 초과 | 400 `COMMON_VALIDATION_FAILED`, "예: 50,000건"(API 141) | 400. 필드를 `format`으로 응답한다. 명세는 필드를 정하지 않았다 |
| 감사 로그 | 대량 추출은 감사 로그를 남긴다(API 144) | 없다. 스키마에 감사 로그 테이블도 없다(`NEWR db/schema-h2.sql`의 39개 테이블) |
| 사용자-역할 추출 | 부여 현황, 변경 이력(API 1627) | 부여 현황만 |
| 가져오기 응답 | `mode`, `totalRows`, `validRows`, `errorRows`, `errors[]`(row, field, reason), `createdCount`(API 156~159) | 같다 |
| commit의 오류 행 | 400 `COMMON_VALIDATION_FAILED`(API 162). `errors[]`의 모양은 정하지 않았다 | 400. `errors[]`의 필드가 `rows[n].{field}` |
| 사유 | `errors[].reason`(문장). 사유 코드는 정하지 않았다 | 한국어 문장 고정 |

### 2.5 과제의 파일 업로드(추출, 가져오기와 함께 쓰는 설정)

- 과제 제출은 `multipart/form-data`로 내용과 파일을 받는다(SMOKE 557~601 구간). 파일 저장은 `V2 learning/service/FileStorage.java`(`@Component`)가 한다. 허용 확장자는 pdf, docx, hwp, hwpx, zip, png, jpg, jpeg, txt(22~23), 상한은 20MB(24), 저장 경로는 `{app.upload-dir}/submissions/{UUIDv7}.{확장자}`(53)이고 원래 파일 이름은 255자까지 따로 저장한다(61). `SubmissionService:259`가 호출한다.
- 명세는 확장자, 크기(과제 20MB), MIME을 검사하고 저장 경로는 서버가 생성한다고 적는다(API 123). v2는 MIME을 검사하지 않는다.
- 저장한 파일을 내려받는 API는 명세에도 v2에도 없다(미확인: 명세 4장의 제출물 응답에 파일 경로가 어떻게 포함되는지는 learning 도시에가 다룬다).
- 스프링의 멀티파트 상한은 파일 20MB, 요청 25MB이다(`NEWR application.yml:21-24`. V2도 같다). 가져오기의 10MB는 코드가 검사한다. 20MB를 초과한 요청은 스프링이 `MaxUploadSizeExceededException`을 던진다.

### 2.6 NEW로 옮길 때 규칙과 부딪히는 곳 (사실과 선택지)

| 번호 | 곳 | 규칙 또는 사실 | 선택지 |
|---|---|---|---|
| 1 | Service의 반환 | "Controller는 요청을 받아 Service에 넘기고 API 문서를 적는 일만 한다"(CLAUDE.md). 공지의 Controller는 `ResponseEntity`를 쓰지 않는다(cookbook.md 1.1). v2는 Service가 `ResponseEntity<byte[]>`를 반환한다 | (가) Service는 파일의 이름, 형식, 내용을 담은 객체를 반환하고 Controller가 static 메서드 한 번으로 응답으로 변환한다 (나) 그 객체를 응답 본문으로 쓰는 `HttpMessageConverter`를 `common.web`에 두어 Controller가 객체를 그대로 반환한다. Controller의 본문이 Service 호출 한 줄로 유지된다 |
| 2 | Service의 요청 | "Service는 Controller가 받은 요청 객체를 그대로 받는다". 가져오기와 과제 제출의 요청 객체에는 `MultipartFile`이 있다 | Service가 `MultipartFile`을 받는다. Service 테스트는 `spring-test`의 `MockMultipartFile`로 넣을 수 있다(웹을 띄우지 않아도 된다). 다른 선택지는 Controller가 바이트와 이름으로 변환해 넘기는 것인데 "그대로 받는다"와 어긋난다 |
| 3 | 요청 객체의 검증 | "Controller에는 `@Valid`를 붙이지 않는다". 요청 객체의 `file`에 `@NotNull`을 붙이면 Service의 `@Valid`가 `COMMON_NOT_NULL`(필드 `file`)을 반환한다 | 규칙대로 한다. 파일의 크기, 확장자, 행 수는 애너테이션이 아니라 본문(공통 static 메서드)에서 검사한다 |
| 4 | 위반 값의 응답 | `errors[].value`는 들어온 값을 문자열로 변환해 100자까지 담는다(`NEW common/error/ErrorMessages.java:84-96`). 값이 `MultipartFile`이면 객체의 `toString`이 담긴다 | 파일의 위반은 값을 null이나 파일 이름으로 넘긴다 |
| 5 | 행의 검증 | v2는 `Validator`를 주입받는다. NEW의 Service가 주입받는 것은 매퍼, 다른 모듈의 Service, 자기 모듈의 `AccessChecker`뿐이다 | (가) 행의 검사를 본문에 직접 적는다(`LessonService`의 방식) (나) 공통 static 메서드가 Bean Validation을 실행한다 |
| 6 | 사유의 문장 | validate의 응답(200)에 `errors[].reason` 문장이 있다(API 158). 문장을 요청의 언어로 생성하는 `ErrorMessages`는 빈이고(`NEW common/error/ErrorMessages.java:23`) Service는 주입받을 수 없다 | (가) 메시지를 읽는 static 수단을 공통에 둔다 (나) 응답의 행 오류에 사유 코드를 두고 문장은 응답으로 변환하는 자리(`common.web`)에서 채운다 (다) 가져오기의 Service에 한해 `ErrorMessages` 주입을 허용한다. D3 |
| 7 | commit의 오류 행 | 400의 `errors[]` 항목은 `{field, value, code, reason}`이다. 행 번호를 담을 자리가 없다 | v2처럼 필드를 `rows[n].{field}`로 적는다(제안). 명세는 정하지 않았다 |
| 8 | 상한 | 방식이 셋 섞여 있다(2.2) | 건수를 먼저 조회(`selectCount`)해 초과하면 오류를 반환하고, 통과하면 전부 읽는다(제안. 공지의 목록이 이미 같은 조건 객체로 `selectCount`를 부른다). 상한 값을 설정으로 둘지 상수로 둘지는 D2 |
| 9 | 응답 DTO | `ImportResult.of`와 `@AllArgsConstructor` | DTO는 값만 담고 setter로 채운다. 세 모듈(차수, 개발, identity)이 같은 계산(유효 행 수 = 전체 - 오류가 있는 행의 수)을 하므로 그 계산을 둘 곳을 정한다. D2 |
| 10 | API 문서 | 파일 응답과 멀티파트 요청의 문서 표현이 공지에 없다 | `@ApiResponse`의 `content`를 파일 형식으로 적고, 요청 객체는 `consumes = multipart/form-data`와 함께 문서에 포함되는지 확인해야 한다(미확인: springdoc 3.3.0이 `MultipartFile` 필드를 가진 요청 객체를 어떻게 표현하는지 실행해서 확인하지 않았다) |

---

## 3. v2 security와 NEW security의 차이

### 3.1 클래스별 대응

| v2(줄 수) | NEW(줄 수) | 차이 |
|---|---|---|
| `Access`(102, `@Component`) | 없다 | 3.2. `{Entity}AccessChecker`(모듈), `UserContextUtil`, 다른 모듈 Service의 판단 메서드로 나뉜다 |
| `Auth`(22, static `me()` 15) | `UserContextUtil`(40): `getCurrentUser()` 22, `getCurrentUserId()` 30 | NEW는 principal이 `CurrentUser`가 아니면 `ApiException.unauthenticated()`를 던진다(27) |
| `AuthContextLoader`(66) | `AuthContextLoader`(66): `load` 23, `authenticate(Jwt)` 31, `static authenticationOf(CurrentUser)` 42 | v2는 `UserDirectory.loadCurrentUser`를 주입받아 부른다(V2 security/AuthContextLoader.java:29). NEW는 `UserContextUtil.loadCurrentUser`를 부르는데 그 메서드가 `return null`이다(`NEW security/UserContextUtil.java:37-38`). `load`는 null이면 `InvalidBearerTokenException`을 던지므로(26) 지금의 NEW는 어떤 토큰으로도 인증되지 않는다 |
| `CurrentUser`(59): `has`, `hasRole`, `grants(roleCode, permission)` 55, `permissions()` | `CurrentUser`(53): `permissions()` 42, `has` 46, `hasRole` 50 | `grants`가 없다. 권한이 어느 역할에서 왔는지 따지지 않기 때문이다(API 1540) |
| `JwtService`(53): `issue`, `ttlSeconds`, `decoder` | `JwtService`(53): `issue` 38, `ttlSeconds` 46, `decoder` 50 | 같다. NEW에서 `issue`를 부르는 곳이 없다(로그인이 없다). `decoder`만 `SecurityConfig`가 쓴다 |
| `PermissionAdvisorConfig`(38): 직접 작성한 Advisor(23~37). `Auth.me().has(권한)`이 아니면 `ApiException.forbidden()`(28~29) | `MethodSecurityConfig`(18, `@EnableMethodSecurity`), `PermissionDeniedHandler`(30), `PermissionChecker`(26, static `hasPermission` 16, `requirePermission` 21) | NEW는 스프링 메서드 보안이 처리한다. 권한이 없으면 `PermissionDeniedHandler`가 403에 필요한 권한을 `details.permission`으로 담는다(28). v2의 403에는 추가 정보가 없다 |
| `PublicApi`(12, 표시만) | 없다 | 3.4 |
| `RequirePermission`(17, 표시만) | `RequirePermission`(27): `@Target(METHOD)` 20, `@PreAuthorize("hasAuthority('{value}')")` 22, `@HandleAuthorizationDenied` 23 | NEW는 `hasAuthority`이다. `CurrentUserAuthentication`의 authorities가 `user.permissions()`이다(`NEW security/AuthContextLoader.java:46` 이후) |
| `Roles`(18, 상수 9개) | `Roles`(18, 6~14) | 같다 |
| `SecurityConfig`(56): `/api/v1/auth/login` permitAll 34, `/api/v1/**` authenticated 35, 그 밖 permitAll 36, BCrypt 46~47 | `SecurityConfig`(72): 44, 45, 46줄이 같은 규칙이다. BCrypt 56~57 | NEW에 로그인 Controller가 없는데 `/api/v1/auth/login`의 permitAll이 남아 있다 |

v2 `security`를 import하는 모듈: `Access`(classes 3, course 1, development 2, learning 3, notice 1, survey 1), `Auth`(identity 2), `CurrentUser`(identity 2), `JwtService`(identity 1), `PublicApi`(identity 1), `RequirePermission`(classes 3, course 2, development 2, identity 3, learning 5, notice 1, survey 1), `Roles`(classes 1, development 1, identity 4). `security`는 `identity`의 `UserDirectory`를 import하므로 두 모듈은 서로 참조한다.

### 3.2 Access의 메서드별 대체

호출 수는 다른 클래스에서 `access.메서드(`로 부른 횟수이다.

| v2 `Access`의 메서드(줄) | 호출 수 | 하는 일 | NEW에서의 대체 |
|---|---|---|---|
| `me()` 16, `myId()` 20 | 0, 24 | 현재 사용자 | `UserContextUtil.getCurrentUser()`, `getCurrentUserId()` |
| `all(permission)` 36 | 9 | 권한의 리소스로 전체 범위 역할을 정하고(25~33: `survey`, `survey_response`는 `SURVEY_MANAGER`, `notice`, `notice_read`는 `NOTICE_MANAGER`, `dev_project`, `dev_curriculum`은 `COURSE_DEV_MANAGER`, 그 밖은 `COURSE_MANAGER`) 그 역할이 그 권한을 부여하는지 확인한다 | 모듈의 `{Entity}AccessChecker`가 전체 범위 역할을 직접 확인한다(`NEW notice/service/NoticeAccessChecker.java:29`, `hasRole(Roles.NOTICE_MANAGER)`). 권한은 인자로 받지 않는다 |
| `asOperator` 40, `asInstructor` 44, `asDeveloper` 48 | 4, 1, 4 | 그 역할이 그 권한을 부여하는가 | 없어진다. 담당 범위는 지정되어 있는지만 확인한다(API 1540, 1542) |
| `asLearner(permission)` 53 | 11 | `LEARNER` 역할이 그 권한을 부여하는가 | 없어진다. 본인 범위는 수강 건의 소유로 판단한다(API 1540의 ③, 1556의 ①) |
| `hasStaffScope` 58 | 4 | 전체, 운영자, 강사 가운데 어느 역할로든 그 권한을 갖는가 | 없어진다 |
| `isStaff(operatorId, instructorId, permission)` 63 | 1 | 전체 범위이거나, 운영자 역할로 권한이 있고 `operator_id`가 본인이거나, 강사 역할로 권한이 있고 `instructor_id`가 본인인가 | `AccessChecker`의 전체 범위 확인과 `ClassService.isOperator(classId, userId)`(`NEW classes/service/ClassService.java:34-38`), 추가할 `isInstructor`. 자리별로 판단한다(API 1542) |
| `requireStaff` 70 | 1 | `isStaff`가 아니면 `outOfScope` | Service 본문의 `if (!accessChecker.canWrite(x)) throw {Entity}Exceptions.notFound(id)` |
| `requireStaffScope(permission)` 77 | 6 | 범위 유형의 역할이 하나도 없으면 403 | 없어진다. 권한만 있으면 통과하고 목록은 빈 목록, 단건은 404이다(API 1544) |
| `canAccessProject` 84, `requireProjectAccess` 88 | 0, 2 | 전체 범위이거나 `course_developer_id`가 본인인가 | 개발 모듈의 `AccessChecker` |
| `outOfScope(hasScopeType)` 99 | 8 | true이면 404, false이면 403 | 항상 `{Entity}Exceptions.notFound(id)`. 대상이 없을 때와 같은 예외이다 |

`ClassAccess`(V2 classes/service/ClassAccess.java, `@Component`, 권한 선언 없음)가 `Access`를 감싸 차수와 수강의 범위를 판단하고 엔티티를 반환한다. 메서드와 다른 모듈의 호출은 6.2에 적었다.

### 3.3 동작의 차이 (명세 6.2와 v2)

| 번호 | 항목 | v2 | 명세 |
|---|---|---|---|
| 1 | 권한의 출처 | 범위마다 "그 역할이 그 권한을 부여하는가"를 확인한다(`grants`) | 모든 역할의 권한을 합친 집합으로 판단하고 어느 역할에서 왔는지 따지지 않는다(API 1540) |
| 2 | 범위 유형의 역할이 없을 때 | 403(`requireStaffScope`, `outOfScope(false)`, `myEnrollment`의 `asLearner`가 아니면 403: V2 classes/service/ClassAccess.java:117-119) | 권한이 있으면 단건은 404, 목록은 빈 목록(API 1544) |
| 3 | 담당자 | 차수에 운영자 한 명(`operator_id`), 강사 한 명(`instructor_id`) | `CLASS_STAFF`에 자리별로 여러 명(API 1540, SYS 191) |
| 4 | 역할의 확인 | 모든 범위에서 역할을 확인한다 | 전체 범위에서만 역할을 직접 확인한다(API 1540) |
| 5 | 공지 작성의 범위 밖 | 운영자의 전체 공지는 403(`FORBIDDEN`), 다른 차수와 없는 차수는 404(V2 notice/service/NoticeService.java:258-271) | 모두 403 `NOTICE_CREATE_FORBIDDEN`(API 1556) |
| 6 | 게시된 공지의 조회 | `LEARNER` 역할이 권한을 부여해야 한다(`requireLearner`, V2 notice/service/NoticeService.java:74, 90, 97, 231). 운영자는 403(SMOKE 746) | 운영자와 강사도 담당 차수의 공지와 전체 공지를 조회한다(API 1550) |

두 역할을 함께 가진 사용자, 역할 없이 권한만 가진 사용자의 결과가 v2와 달라진다. v2의 403 가운데 권한이 없어서 나는 것(SMOKE 397의 과정 총괄 관리자의 차수 수정 등)은 명세와 같다.

### 3.4 NEW에 없는 것과 그 대체

| v2에 있는 것 | 쓰는 곳 | basic-modern 방식에서의 대체 |
|---|---|---|
| `@PublicApi`(권한 선언이 필요 없다는 표시) | `AuthService.login`(V2 identity/service/AuthService.java:35), `context()`(46) | NEW에는 표시가 없고 CLAUDE.md는 "Service의 모든 공개 메서드에 `@RequirePermission`"이라고 적는다. 명세에는 인증만 요구하는 API가 하나 있다(`GET /auth/context`, API 1612 "인증된 모든 사용자(권한 불필요)"). 명세 1.4도 "`@RequirePermission` 또는 공개 중 하나"라고 적는다(API 121). 인증만 요구하는 표시를 정해야 한다(D5). 다른 모듈이 identity에 묻는 판단 메서드에도 같은 표시가 필요할 수 있다(6.4의 ①) |
| 로그인(`POST /auth/login`, `AuthService.login`, `JwtService.issue`) | SMOKE 87~99(시드 계정 10개의 로그인), 783(올바르지 않은 비밀번호의 401) | 명세는 로그인과 가입을 범위 밖에 둔다(API 116, 1629). NEW에는 코드가 없고 `SecurityConfig:44`의 permitAll과 `OpenApiConfig:55`의 설명("로그인 응답의 `accessToken` 값을 입력한다")만 남아 있다. 로그인이 없으면 서버를 띄워도 토큰을 발급받을 수 없다. 둘지는 D8 |
| `CurrentUser.grants(roleCode, permission)` | `Access`만 쓴다 | 없어진다 |
| `UserDirectory.loadCurrentUser(userId)`(V2 identity/service/UserDirectory.java:118) | `AuthContextLoader:29` | `UserContextUtil.loadCurrentUser`가 빈 구현이다. 구현하면 DB를 읽어야 하는데 static 메서드는 매퍼를 주입받을 수 없다(CLAUDE.md "아직 구현하지 않은 것"). 인증 전에 실행되므로 그 조회에는 `@RequirePermission`을 붙일 수 없다(현재 사용자가 아직 없다). D6 |
| `Access.requireStaffScope` 등의 403 | 3.2 | 없어진다 |
| `PasswordEncoder` 주입(V2 identity/service/UserDirectory.java, `AuthService`) | 사용자 생성, 일괄 등록, 시드, 로그인 | 빈은 NEW에도 있다(`NEW security/SecurityConfig.java:56-57`). Service가 주입받는 것의 목록에 없으므로 identity의 Service가 초기 비밀번호를 해시하는 방법을 정해야 한다(D6에 포함) |

### 3.5 테스트에서의 인증

- Service 테스트는 `AuthContextLoader.authenticationOf(user)`를 `SecurityContextHolder`에 넣고 끝난 뒤 제거한다(`NEWT classes/service/ClassServiceTest.java:103`, `notice/service/NoticeServiceTest.java:1160`, `PublishedNoticeServiceTest.java:421`).
- E2E는 MockMvc의 `authentication(...)`으로 요청에 넣는다(`NEWT notice/NoticeE2ETest.java:205`, `PublishedNoticeE2ETest.java:97`). `loadCurrentUser`가 빈 구현이라 토큰을 쓰지 않는다.
- Service 테스트의 설정은 `ServiceTestConfig`(19줄: `MethodSecurityConfig`, `PermissionDeniedHandler`, `ValidationAutoConfiguration`)이다. 시스템 주체로 실행하는 수단을 static으로 두면 이 설정을 수정하지 않고도 Service 테스트에서 시스템 처리를 확인할 수 있다.

---

## 4. 시드 데이터

### 4.1 v2의 DataSeeder

- `V2 identity/service/DataSeeder.java`(119줄). `ApplicationRunner`(39)이고 `@Order(HIGHEST_PRECEDENCE)`(37), `@Transactional`(57)이다.
- 실행 조건: `app.seed.enabled`가 false이거나 `ROLE`에 행이 하나라도 있으면 아무것도 하지 않는다(`if (!enabled || roleMapper.count() > 0) return`, 59). `app.seed.enabled`의 기본값은 true이다(`@Value("${app.seed.enabled:true}")`, 50). 비밀번호는 `app.seed.password`에서 읽는다(53). 값은 적지 않는다.
- 순서: 권한(63) → 역할과 역할별 권한(71. 정의되지 않은 권한 코드가 있으면 `IllegalStateException`, 82) → 계정(92~101).
- 계정은 `userDirectory.create(email, name, rawPassword)`로 생성한다(108). 이 메서드가 `LEARNER`를 자동으로 부여하므로(V2 identity/service/UserDirectory.java:102) 학습자가 아닌 계정은 `LEARNER`를 회수한다(109).

| 이메일 | 이름 | 역할 |
|---|---|---|
| admin@example.com | 시스템관리자 | `SYSTEM_ADMIN` |
| devmanager@example.com | 개발관리자 | `COURSE_DEV_MANAGER` |
| developer@example.com | 과정개발자 | `COURSE_DEVELOPER` |
| manager@example.com | 총괄관리자 | `COURSE_MANAGER` |
| operator@example.com | 운영자 | `COURSE_OPERATOR` |
| instructor@example.com | 강사 | `COURSE_INSTRUCTOR` |
| notice@example.com | 공지관리자 | `NOTICE_MANAGER` |
| survey@example.com | 설문관리자 | `SURVEY_MANAGER` |
| learner1@example.com | 학습자일 | `LEARNER` |
| learner2@example.com | 학습자이 | `LEARNER` |

### 4.2 PermissionCatalog와 명세의 차이

`V2 identity/service/PermissionCatalog.java`(106줄): `SYSTEM_ADMIN_PERMISSIONS` 13개(22~24), `PERMISSIONS` 19개 리소스(40~58), `ROLES` 9개(60~97).

| 항목 | v2 | 명세 |
|---|---|---|
| 권한의 수 | 88개. `notice`가 `read, create, update, publish, archive`(54) | 89개. `notice`에 `delete`가 있다(API 1580) |
| `COURSE_OPERATOR` | `notice:delete`, `notice_read:create`가 없다(80~88) | 둘 다 있다(API 1597). 44개 |
| `COURSE_INSTRUCTOR` | `notice:read`, `notice_read:create`가 없다(89~92) | 둘 다 있다(API 1598). 17개 |
| `NOTICE_MANAGER` | `notice:delete`가 없다(93~94) | 있다(API 1599). 6개 |
| `LEARNER`, `SYSTEM_ADMIN`, `COURSE_DEVELOPER`, `COURSE_DEV_MANAGER`, `COURSE_MANAGER`, `SURVEY_MANAGER` | 명세와 같다 | 20, 13, 10, 13, 18, 6개(API 1592~1596, 1600) |

- 명세의 역할별 개수는 내가 API 1592~1600의 표에서 센 것이다. v2와 명세의 대조는 두 목록을 스크립트로 비교해 확인했다.
- `SYSTEM_ADMIN_PERMISSIONS` 13개는 시스템 역할 보호(API 1606의 ②)에도 쓰인다(V2 identity/service/RoleService.java:95).
- 권한은 화면에서 추가, 삭제할 수 없고 코드로 정의한다(API 1634). NEW의 권한 상수는 모듈마다 `{Entity}Permissions`에 있다(`NEW notice/common/NoticePermissions.java`, `classes/common/ClassPermissions.java`). 시드의 권한 목록과 이 상수들이 같은 문자열을 두 번 적게 된다. 시드가 상수를 모아 쓸지 목록을 따로 적을지는 D9에 포함했다.

### 4.3 NEW의 현재

- `NEWR application.yml:46-49`에 `app.seed.enabled`, `app.seed.password`가 남아 있다. 이를 읽는 코드는 없다(`ApplicationRunner`, `app.seed`를 main에서 검색한 결과가 없다).
- `identity`에는 엔티티 5개와 enum 1개만 있다(`NEW identity/repository/dto/`: `PermissionEntity`, `RoleEntity`, `RolePermissionEntity`, `UserEntity`, `UserRoleEntity`, `UserStatus`). 매퍼, Service, Controller가 없다.
- 테이블은 있다(`NEWR db/schema-h2.sql`: `USERS` 528, `ROLE` 541, `PERMISSION` 554, `USER_ROLE` 564, `ROLE_PERMISSION` 573. `ROLE.SYSTEM`은 546).
- 테스트는 시드에 의존하지 않는다. E2E가 `JdbcTemplate`으로 `USERS`, `COURSE`, `CLASS`, `CLASS_STAFF`를 직접 넣는다(`NEWT notice/NoticeE2ETest.java:187, 195, 197, 147`).

### 4.4 시드를 옮길 때 정해야 하는 것 (사실)

- `app.seed.enabled`의 기본값이 true이면 전체 컨텍스트를 띄우는 테스트(`@SpringBootTest`)마다 시드가 실행된다. 지금의 E2E는 자기 데이터만 있다고 가정하고 건수를 확인하므로 테스트에서는 꺼야 한다(테스트용 설정 파일 또는 테스트의 `properties`).
- v2의 시드는 `UserDirectory.create`를 부른다. NEW에서 identity의 Service 공개 메서드는 `@RequirePermission(user:create)`가 붙는다. 시작 시점에는 현재 사용자가 없으므로 시드가 Service를 부르면 인증 오류가 난다. 시드가 자기 모듈의 매퍼로 직접 넣거나 시스템 주체로 실행해야 한다. 시드 클래스는 Service가 아니어서 주입 규칙에 자리가 없다.
- `postgres` 프로파일에서도 `app.seed.enabled`를 끄지 않는다(`NEWR application.yml:52-68`에 seed 설정이 없다). `ROLE`이 비어 있는 DB에 연결하면 공통 초기 비밀번호의 계정 10개가 생성된다. v2도 같다.
- SMOKE는 시드 직후의 상태를 전제로 한다(V2 README.md 23~29줄 "서버를 새로 띄운 뒤(시드 데이터가 들어간 직후 상태)").

---

## 5. 시스템 처리

### 5.1 명세의 요구

- 접근 제어의 위치: 권한 검사는 Service에서 한다. "REST 외의 진입(배치, 이벤트 처리)과 Service 간 호출에도 같은 규칙을 적용"하고 권한은 업무 기능(유스케이스) 단위로 붙는다(API 117).
- Service 간 호출: 호출받는 Service가 현재 사용자 기준으로 두 단계를 동일하게 검사한다. "별도의 내부 전용 API나 검사 면제 경로를 두지 않는다"(API 119).
- 시스템 처리: "사용자 권한을 검사하지 않고 `SYSTEM` 주체로 명시해서 실행하며, 허용 대상은 이 장에 정리한 네 가지로 한정한다. 이벤트 핸들러와 배치는 항상 이 방식으로 실행한다. 사용자 행위에서 이어지는 처리는 시작한 사용자의 ID를 `actor`로 감사 로그와 이력에 남기되 권한 판단에는 쓰지 않는다"(API 1761).
- 선언 누락 방지: 진입점 Service의 public 메서드에 권한 선언(`@RequirePermission` 또는 공개)이 없으면 아키텍처 테스트(ArchUnit)가 실패해야 한다(API 121).
- 테스트 항목: ⑦ 학습자가 시험을 제출하면 수료 재검사가 권한 부족(403) 없이 동작하는지, ⑧ Service 메서드에 권한 선언이 없으면 테스트가 실패하는지(API 124).
- 네 가지: 7.1 수료 판정(API 1765), 7.2 수강 기간 만료(API 1769), 7.3 시험 만료 자동 제출과 자동 채점(API 1773), 7.4 대기자 승급과 동시성 제어(API 1777).

### 5.2 v2의 실행

| 처리 | 시작점 | 실행하는 코드 | 트랜잭션 | 권한 확인 |
|---|---|---|---|---|
| 7.1 수료 판정 | 사용자 요청의 뒤 | `CompletionService.recheck(enrollmentId)`(V2 classes/service/CompletionService.java:48-67). `ENROLLED`가 아니면 끝낸다(51). 진도율이 차수의 최소 진도율 이상이고(55) `LESSON`을 뺀 조건이 모두 충족이면(56~60) `COMPLETED`, `completed = true`, `completedAt`으로 저장한다(61~66) | `@Transactional`(48). 호출한 요청의 트랜잭션에 참여한다 | 없다. `@Service`이지만 `@RequirePermission`이 없다. 주석이 "사용자 권한을 검사하지 않는다"고 적는다(23) |
| 7.2 수강 만료 | 배치 | `EnrollmentExpiryJob.expireEnrollments`(V2 classes/service/EnrollmentExpiryJob.java:25-32). `enrollmentMapper.expireEnded(LocalDate.now())`(28). SQL은 UPDATE 한 문장이다(V2X classes/EnrollmentMapper.xml:131-135: `status = 'ENROLLED'`이고 차수의 `end_date < #{today}`이면 `EXPIRED`) | `@Transactional`(26) | 없다. Job이 매퍼를 직접 주입받는다(22) |
| 7.3 시험 만료 | 배치와 사용자 요청 | 배치: `ExamExpiryJob.submitExpiredAttempts`(V2 learning/service/ExamExpiryJob.java:24-38)가 `examGrader.findExpired()`(26)로 대상을 읽고 응시마다 `examGrader.submit(attempt)`(30)를 부른다. 한 건이 실패하면 로그만 남기고 다음 주기에 다시 시도한다(32~35). 사용자 요청: 응시 시작이 만료된 이전 응시를 발견하면 바로 제출한다(V2 learning/service/ExamAttemptService.java:90). 제출 요청은 만료 뒤에도 저장된 답안으로 제출한다(155, API 1067) | Job의 메서드에는 트랜잭션이 없고 `submit`이 응시마다 `@Transactional`이다(V2 learning/service/ExamGrader.java:42) | 없다. `ExamGrader`는 `@Component`이고 권한 선언이 없다 |
| 7.4 대기자 승급 | 사용자 요청 안 | `EnrollmentService`의 private `cancel`(V2 classes/service/EnrollmentService.java:216-258). 차수 행을 잠그고(218, `findByIdForUpdate`. V2X classes/CourseClassMapper.xml:83-85의 `FOR UPDATE`) 수강 건을 다시 읽어(220) 상태를 확인한 뒤(222) 취소하고(226~230) 대기 순번을 당기고(234~237) 첫 대기자를 `APPLIED`로 변경한다(241~252). 호출은 `cancelMine` 121, `reject` 158, `forceCancel` 167이다 | 호출한 공개 메서드의 트랜잭션 | 호출한 공개 메서드의 권한(`enrollment:delete`, `enrollment:reject`, `enrollment:cancel`)뿐이다 |

수료 판정을 부르는 곳(사실):

| 명세의 시점(API 1765) | v2의 호출 | 조건 |
|---|---|---|
| 진도 저장 | `V2 learning/service/LessonProgressService.java:124` | 차시가 새로 완료된 경우에만(117). 진도율을 다시 계산해 수강 건에 저장한 뒤(119~123) 부른다 |
| 과제 제출 | `SubmissionService.java:83`(제출), `129`(재제출) | - |
| 채점, 반려 | `SubmissionService.java:189` | - |
| 시험 제출 | `ExamGrader.java:107`(`confirmIfGraded`) | 서술형 답안이 없어 바로 확정될 때(82~84) |
| 서술형 채점 | `ExamAttemptService.java:240` → `ExamGrader.confirmIfGraded` → 107 | 모든 답안이 채점되었을 때(95) |
| 설문 응답 | `V2 survey/service/SurveyService.java:133` | 필수 설문일 때만(132) |
| 시험 만료 자동 제출 | `ExamGrader.submit` → `confirmIfGraded` → 107 | 7.3의 "확정 뒤에는 7.1의 수료 판정을 수행한다"(API 1773) |

- 시험 점수는 `earned * 100 / total`의 정수 나눗셈이다(V2 learning/service/ExamGrader.java:102). 명세의 `FLOOR(획득점수 * 100 / 총배점)`과 같다.
- 자동 채점은 객관식과 단답을 앞뒤 공백을 제거하고 대소문자를 구분하지 않고 비교한다(66~67). 답하지 않은 서술형은 0점으로 둔다(59~61). 만료 뒤의 제출은 제출 일시를 만료 일시로 기록한다(79). 자동 채점은 `graded_by`를 채우지 않는다.
- 수료 조건은 `classes.service.CompletionCondition`의 구현 넷이 답한다(6.3).
- 시간대: `LocalDate.now()`(EnrollmentExpiryJob:28)와 cron(시간대 지정 없음, 25)은 JVM의 기본 시간대를 쓴다. v2는 시작할 때 JVM의 기본 시간대를 `Asia/Seoul`로 정한다(V2 LmsApplication.java:15). 스케줄링은 `@EnableScheduling`으로 켠다(V2 LmsApplication.java:10).

### 5.3 v2와 명세의 차이

| 번호 | 명세 | v2 |
|---|---|---|
| 1 | `SYSTEM` 주체로 명시해서 실행한다(API 1761) | 주체의 표현이 없다. 권한 선언이 없는 컴포넌트를 그대로 부른다 |
| 2 | 내부 전용 API나 검사 면제 경로를 두지 않는다(API 119) | 권한 선언이 없는 공개 컴포넌트가 여럿이다: `CompletionService`, `ExamGrader`, `ClassAccess`, `LearningAccess`, `UserDirectory`, `CourseLookup`, `CourseCurriculumReader`, 확장점의 구현 7개 |
| 3 | 시작한 사용자의 ID를 `actor`로 감사 로그와 이력에 남긴다(API 1761) | 남기지 않는다. 감사 로그 테이블이 없고, 네 처리가 쓰는 테이블(`ENROLLMENT`, `EXAM_ATTEMPT`, `EXAM_ANSWER`)에는 실행 주체를 담는 컬럼이 없다(`NEWR db/schema-h2.sql:269-287`. `CANCELED_BY`는 사용자 ID가 아니라 구분 값이다, 275) |
| 4 | 선언 누락을 아키텍처 테스트로 확인한다(API 121, 124의 ⑧) | 테스트가 없다(V2에는 `src/test`가 없다). ArchUnit 의존성도 없다 |
| 5 | 배치가 "매일" 실행한다(API 1769) | 0시 10분(cron). 시험 만료는 60초 간격(명세는 주기를 정하지 않았다) |

### 5.4 NEW에서 시스템 처리를 실행할 때의 제약 (사실)

1. `@RequirePermission`은 `hasAuthority('{value}')`이다(`NEW security/RequirePermission.java:22`). 시스템 주체도 그 권한 문자열을 authority로 가져야 통과한다.
2. `UserContextUtil.getCurrentUser()`는 principal이 `CurrentUser`가 아니면 401을 던진다(`NEW security/UserContextUtil.java:22-27`). 시스템 주체도 `CurrentUser`로 표현해야 Service의 본문과 `AccessChecker`가 그대로 동작한다.
3. `CurrentUser`의 ID는 UUID이다. 시스템 주체의 ID를 사용자 ID 컬럼에 저장하면 외래키 위반이 된다(`CREATED_BY`, `ASSIGNED_BY`, `APPROVED_BY`, `GRADED_BY`, `AUTHOR_ID`, `EDITOR_ID`, `GRANTED_BY`가 모두 `USERS`를 참조한다, `NEWR db/schema-h2.sql:584-638`). 네 처리는 이 컬럼들을 쓰지 않는다(5.3의 3).
4. 배치의 스레드에는 `SecurityContext`가 비어 있다. 사용자 요청에서 이어지는 처리(수료 판정, 응시 시작 때의 자동 제출)는 사용자의 `SecurityContext`가 있는 스레드와 트랜잭션에서 실행된다. 그 자리에서 시스템 주체로 실행하려면 주체를 교체했다가 복원해야 한다.
5. CLAUDE.md는 "Service의 모든 공개 메서드에 `@RequirePermission`"이라고 적는다. 시스템만 부르는 공개 메서드(만료 처리, 수료 판정)에 무엇을 선언할지 정해져 있지 않다.
6. Service가 주입받는 것의 목록(자기 모듈의 매퍼, 다른 모듈의 Service, 자기 모듈의 `AccessChecker`)에 Job이 없고, `@Scheduled`를 가진 클래스를 어디에 두고 무엇을 주입받게 할지 규칙이 없다.
7. 같은 클래스의 공개 메서드끼리 부르지 않는다(CLAUDE.md). 사용자의 제출(`exam_attempt:submit`)과 만료 자동 제출은 같은 제출 로직을 써야 하므로 그 로직은 한 Service의 private 메서드가 되고, 두 공개 메서드(사용자용, 시스템용)가 그것을 부르는 모양이 된다. v2의 `ExamGrader`(별도 컴포넌트)는 주입 규칙상 둘 수 없다.
8. Service 클래스에 `@Transactional`이 붙으므로 Job이 Service의 공개 메서드를 부를 때마다 트랜잭션이 하나이다. 시험 만료는 응시마다 트랜잭션을 나누어야 한 건의 실패가 나머지에 영향을 주지 않는다(v2의 방식). Job이 대상 ID 목록을 받고 건마다 Service를 부르는 모양이 된다.
9. NEW는 JVM의 시간대를 정하지 않는다(CLAUDE.md "서버는 JVM이나 Jackson의 시간대를 정하지 않는다", `NEW LmsApplication.java`에 설정이 없다). 수강 만료의 "오늘"은 `LocalDate.now()`가 아니라 기본 시간대의 날짜로 구해야 한다. `RequestContextUtil.getTimeZone()`은 요청 밖에서 기본 시간대(`app.default-time-zone`)를 반환한다(`NEW common/web/RequestContextUtil.java:18-25`). cron에도 시간대를 지정해야 한다.
10. `@EnableScheduling`은 NEW에도 있다(`NEW LmsApplication.java:8`). Job 빈을 추가하면 전체 컨텍스트를 띄우는 테스트에서도 스케줄이 실행된다. v2의 주기(60초 뒤 첫 실행)라면 지금의 테스트 시간(전체 22초, ORCHESTRATION.md 18줄)에는 실행되지 않지만 테스트에서 끄는 수단을 두는 것이 안전하다.
11. 대기자 승급은 같은 Service의 private 메서드이고 다른 모듈을 부르지 않는다. 지금의 규칙으로 그대로 옮길 수 있다. `FOR UPDATE` 조회는 매퍼의 메서드 하나로 둔다(매퍼의 메서드는 SQL 하나와 일대일). 시스템 주체로의 교체가 필요한지는 D10에 포함했다(명세는 네 가지 모두를 시스템 처리로 적지만 승급은 사용자의 권한으로 실행해도 권한이 부족하지 않다).

### 5.5 선택지 (제안이며 D10, D11에서 정한다)

- 시스템 주체의 표현: `security`에 static 클래스를 두어 `SecurityContextHolder`의 인증을 시스템 주체(`CurrentUser`)로 교체하고 실행한 뒤 원래 인증으로 복원한다. 오케스트레이션 메모의 이름은 `SystemContextUtil.runAsSystem`이다(ORCHESTRATION.md 48줄). `UserContextUtil`과 같은 패키지이고 "요청의 맥락은 static으로 쓴다"는 방식과 일치한다.
- 시스템 주체의 권한: (가) 시스템 전용 권한 코드 하나(예: `system:run`. 어느 역할에도 부여하지 않고 `PERMISSION` 테이블에도 넣지 않는다)만 갖고, 시스템만 부르는 공개 메서드가 그 권한을 선언한다. 사용자가 그 메서드를 부르면 403이고, 시스템 처리가 일반 메서드를 부르면 403이다. 시스템 처리의 경로가 일반 메서드(`ClassService.isOperator` 등)를 부르지 않게 작성해야 한다. (나) 시드의 권한 전체를 갖는다. 일반 메서드를 모두 부를 수 있지만 "허용 대상은 네 가지로 한정"을 코드가 보장하지 않는다. (다) 둘을 합친다. 제안은 (가)이다. 명세의 "사용자 권한을 검사하지 않고 `SYSTEM` 주체로 명시해서 실행"과 "모든 공개 메서드에 권한 선언"을 함께 만족하고, 시스템 처리의 입구가 권한 상수 하나로 검색된다.
- Job의 자리: 배치는 REST와 같은 진입이다(API 117). Controller가 `rest`에 있듯 모듈에 `batch`(또는 `job`) 패키지를 두고, Job은 Service만 주입받아 시스템 주체로 Service의 공개 메서드를 부른다(제안). 매퍼를 직접 주입받는 v2의 `EnrollmentExpiryJob`은 Service를 거치지 않으므로 권한 선언과 검증이 적용되지 않는다.

---

## 6. 모듈 사이의 호출 관계

### 6.1 v2의 컴파일 의존 (import 기준)

`import com.example.lms.{다른 모듈}`을 전부 모은 것이다. `common`은 뺐다.

| 모듈 | 참조하는 업무 모듈 | 참조하는 타입 |
|---|---|---|
| identity | 없다 | `security`의 `Auth`, `CurrentUser`, `JwtService`, `PublicApi`, `RequirePermission`, `Roles` |
| course | 없다 | `security`의 `Access`, `RequirePermission` |
| development | course | `service.CourseLookup`, `CourseCurriculumReader`, `CourseRegistrationService`, `CourseDraft`, `service.dto.CoursePublishRequest`, `CourseResponse`, 엔티티 `Course`, `CourseStatus`, `CourseLesson`, `CourseAssignment`, `CourseExam`, `CourseExamQuestion`, `CourseSurvey`, `CourseSurveyQuestion` |
| development | identity | `service.UserDirectory`, 엔티티 `User` |
| classes | course | `service.CourseCurriculumReader`, 엔티티 `Course`, `CourseStatus`, `CourseLesson` |
| classes | identity | `service.UserDirectory`(`UserRef` 포함), 엔티티 `User` |
| learning | classes | `service.ClassAccess`(`ClassView` 포함), `CompletionService`, 확장점 `CurriculumCopier`, `CompletionCondition`, `LessonProgressProbe`, 엔티티 `CourseClass`, `Enrollment`, `EnrollmentStatus`, `Lesson` |
| learning | course | `service.CourseCurriculumReader`, 엔티티 `CourseAssignment`, `CourseExam`, `CourseExamQuestion` |
| learning | identity | `service.UserDirectory` |
| survey | classes | `service.ClassAccess`(`ClassView` 포함), `CompletionService`, 확장점 `CurriculumCopier`, `CompletionCondition`, 엔티티 `CourseClass`, `Enrollment` |
| survey | course | `service.CourseCurriculumReader`, 엔티티 `CourseSurvey`, `CourseSurveyQuestion` |
| notice | classes | `service.ClassAccess`, 엔티티 `CourseClass` |
| notice | identity | `service.UserDirectory`, 엔티티 `User` |
| security | identity | `service.UserDirectory` |

- development, learning, survey, notice를 참조하는 다른 모듈은 없다.
- 컴파일 수준의 순환은 `security`와 `identity` 사이 하나이다.
- v2의 규칙은 "다른 모듈의 것은 `service` 패키지의 클래스와 `repository.entity`의 타입만 쓴다. 다른 모듈의 매퍼는 직접 쓰지 않는다"이다(V2 README.md 64줄). 다른 모듈의 엔티티를 그대로 받는다. `development/rest/CourseDevProjectController`가 course의 요청, 응답 DTO(`CoursePublishRequest`, `CourseResponse`)를 쓰는 것이 유일하게 다른 모듈의 DTO를 쓰는 곳이다.

### 6.2 자바 호출 전체

"유형"은 판단(예, 아니오 또는 통과, 오류), 값(판단이나 처리에 쓰는 값을 읽는다), 표시(응답에 담기만 하는 값), 지시(생성 또는 변경을 시킨다), 확장점(호출받는 쪽이 정의한 인터페이스를 호출하는 쪽이 구현한다)이다. 줄 번호는 호출하는 쪽의 줄이다.

**development → course**

| 호출하는 쪽 | 호출받는 쪽 | 목적 | 유형 |
|---|---|---|---|
| `development/service/DevProjectService.list` 97 | `CourseLookup.publishedCourseIds(프로젝트 ID들)`(V2 course/service/CourseLookup.java:41) | 프로젝트 목록의 `publishedCourseId`(API 256) | 표시 |
| `DevProjectService.toResponse` 305 | `CourseLookup.publishedCourseId(프로젝트 ID)`(36) | 프로젝트 상세의 `publishedCourseId` | 표시 |
| `DevProjectService.create` 114 | `CourseLookup.course(대상 과정 ID)`(26) | 개정 대상 과정이 있는지, 코드가 요청의 코드와 같은지, 사용 중단되지 않았는지 | 판단, 값 |
| `DevProjectService.create` 124 | `CourseLookup.existsByCode(코드)`(31) | 새 과정의 코드가 이미 쓰이는지(`DUPLICATE_CODE`) | 판단 |
| `DevProjectService.delete` 195 | `CourseLookup.publishedCourseId`(36) | 과정으로 등록된 프로젝트는 삭제할 수 없다 | 판단 |
| `DevProjectService.publishCourse` 250(`course:publish`) | `CourseRegistrationService.register(CourseDraft, CoursePublishRequest)`(V2 course/service/CourseRegistrationService.java:51-52, `course:publish`) | 승인된 프로젝트의 개발과정을 과정과 표준 구성으로 생성한다. 입력 타입 `CourseDraft`는 course가 정의하고 development가 채운다 | 지시 |
| `development/service/DevCurriculumSupport.copyFromCourse` 122, 131, 141, 151, 163, 170 | `CourseCurriculumReader.lessons`, `assignments`, `exams`, `examQuestions`, `surveys`, `surveyQuestions`(V2 course/service/CourseCurriculumReader.java:46-66) | 개정 프로젝트를 시작할 때 과정의 표준 구성을 개발 커리큘럼으로 복제한다 | 값 |

**development → identity**

| 호출하는 쪽 | 호출받는 쪽 | 목적 | 유형 |
|---|---|---|---|
| `DevProjectService.list` 95, `toResponse` 304 | `UserDirectory.byIds`(V2 identity/service/UserDirectory.java:60) | 과정 개발자, 검수자의 이름 | 표시 |
| `DevProjectService.assign` 183, 184 | `UserDirectory.requireAssignable(userId, 역할 코드, 필드)`(87) | 활성 사용자이고 `COURSE_DEVELOPER`, `COURSE_DEV_MANAGER` 역할이 있는지. 아니면 400(필드별 문장) | 판단 |

**classes → course**

| 호출하는 쪽 | 호출받는 쪽 | 목적 | 유형 |
|---|---|---|---|
| `classes/service/ClassService.create` 104 | `CourseCurriculumReader.course(courseId)`(42) | 과정이 있는지, `ACTIVE`인지(108), 버전(117)과 기본 최소 진도율(124~125) | 판단, 값 |
| `ClassService.copyLessons` 305 | `CourseCurriculumReader.lessons(courseId)`(46) | 차시의 복제 원본 | 값 |

**classes → identity**

| 호출하는 쪽 | 호출받는 쪽 | 목적 | 유형 |
|---|---|---|---|
| `ClassService.create` 112, 113, `assign` 219, 220 | `UserDirectory.requireAssignable` | 운영자, 강사로 지정할 수 있는 사용자인지 | 판단 |
| `ClassService.assign` 224, 225 | `UserDirectory.ref`(69) | 담당자 지정 응답의 이름 | 표시 |
| `ClassService.toResponses` 338, `EnrollmentService.toResponses` 265 | `UserDirectory.byIds` | 운영자, 강사, 수강생의 이름과 이메일 | 표시 |

**classes → learning, survey (확장점. 컴파일 의존은 반대 방향이다)**

| 호출하는 쪽 | 호출받는 쪽(구현) | 목적 | 유형 |
|---|---|---|---|
| `ClassService.create` 137~139 | `CurriculumCopier.copyFromCourse(CourseClass)` → `learning/service/LearningCurriculumCopier`(46~95), `survey/service/SurveyCurriculumCopier`(37~64) | 차수 개설의 같은 트랜잭션에서 과제, 시험, 시험 문항, 설문, 설문 문항을 복제하고 건수를 반환한다. 건수는 응답의 `copied`가 된다(API 657) | 지시, 확장점 |
| `CompletionService.stats` 41~42(`EnrollmentService.toResponse` 274가 부른다) | `CompletionCondition.progress(Enrollment)` → `learning`의 `LessonCompletionCondition`, `AssignmentCompletionCondition`, `ExamCompletionCondition`, `survey`의 `SurveyCompletionCondition` | 수강 응답의 `completedLessons/totalLessons`, `assignmentDone/Total`, `examPassed/Total`, `surveyDone/Total`(API 805) | 표시, 확장점 |
| `CompletionService.recheck` 56~58 | 같은 인터페이스의 `progress(...).satisfied()` | 수료 조건의 충족 | 판단, 확장점 |
| `classes/service/LessonService.hasProgress` 161(`update` 74, `delete` 90이 부른다) | `LessonProgressProbe.hasProgress(lessonId)` → `learning/service/LearningLessonProgressProbe` | 진도 기록이 있는 차시는 수정, 삭제할 수 없다 | 판단, 확장점 |

**learning → classes**

| 호출하는 쪽 | 호출받는 쪽 | 목적 | 유형 |
|---|---|---|---|
| `learning/service/AssignmentService.list` 40, `ExamService.list` 58 | `ClassAccess.enrolled(classId, permission)`(V2 classes/service/ClassAccess.java:77) | 담당 또는 전체 범위이거나 그 차수를 학습 중(`ENROLLED`, `COMPLETED`)인 학습자인지. `ClassView`(차수, 담당 여부, 본인의 수강 건)를 반환한다 | 판단, 값 |
| `AssignmentService.create` 47, `ExamService.create` 65, `LessonProgressService.export` 133 | `ClassAccess.staff(classId, permission)`(64) | 담당 또는 전체 범위인지. 차수 엔티티를 반환한다 | 판단, 값 |
| `LearningAccess.staffAssignment` 34, `staffExam` 42(`AssignmentService` 61, 79. `ExamService` 82, 107, 119, 125, 139, 154. `SubmissionService` 159, 170, 198. `ExamAttemptService` 197, 209, 224, 249, 266이 부른다) | `ClassAccess.staff` | 과제, 시험의 소속 차수를 담당하는지 | 판단 |
| `SubmissionService.submit` 69, `resubmit` 100, `ExamAttemptService.start` 76 | `ClassAccess.myActiveEnrollment(enrollmentId, permission)`(125) | 본인의 수강 건이고 `ENROLLED`인지. 아니면 404 또는 `NOT_ENROLLED`. 수강 건 엔티티를 반환한다 | 판단, 값 |
| `ExamAttemptService.get` 113, `myAttempt` 286 | `ClassAccess.myEnrollment(enrollmentId, permission)`(116) | 본인의 수강 건인지 | 판단, 값 |
| `SubmissionService.get` 137, `readable` 224, `ExamAttemptService.result` 171 | `ClassAccess.getEnrollment(enrollmentId)`(106, 범위 검사 없음) | 제출물, 응시의 수강 건(소유자, 소속 차수)을 읽는다 | 값 |
| `SubmissionService.readable` 228, `ExamAttemptService.result` 173 | `ClassAccess.isStaff(ClassAccess.get(classId), permission)`(59, 101) | 그 수강 건의 차수를 담당하는지 | 판단 |
| `LessonProgressService.list` 57, 60 | `ClassAccess.myEnrollment`, `lessons(classId)`(134) | 본인의 수강 건인지, 그 차수의 차시 목록 | 판단, 값 |
| `LessonProgressService.save` 71, 72, 120 | `ClassAccess.myActiveEnrollment`, `lesson(lessonId)`(143), `lessonCount(classId)`(138) | 수강 중인지, 차시의 길이와 소속 차수, 진도율의 분모 | 판단, 값 |
| `LessonProgressService.save` 123 | `ClassAccess.saveEnrollment(enrollment)`(148) | learning이 계산한 진도율을 classes의 엔티티에 넣어 저장한다 | 지시 |
| `LessonProgressService.save` 124, `SubmissionService.submit` 83, `resubmit` 129, `grade` 189, `ExamGrader.confirmIfGraded` 107 | `CompletionService.recheck(enrollmentId)` | 수료 판정 | 지시 |
| `learning/service/LessonCompletionCondition.progress` 28 | `ClassAccess.lessonCount` | 차시 수 | 값 |

**learning → course, identity**

| 호출하는 쪽 | 호출받는 쪽 | 목적 | 유형 |
|---|---|---|---|
| `LearningCurriculumCopier.copyFromCourse` 52, 66, 78 | `CourseCurriculumReader.assignments`, `exams`, `examQuestions` | 복제 원본 | 값 |
| `ExamAttemptService.toResponse` 300, `SubmissionService.resubmit` 130, `get` 138 | `UserDirectory.name(userId)`(76) | 응답의 `userName` | 표시 |

**survey → classes, course**

| 호출하는 쪽 | 호출받는 쪽 | 목적 | 유형 |
|---|---|---|---|
| `survey/service/SurveyService.list` 75, `questions` 86 | `ClassAccess.enrolled` | 담당, 전체 범위이거나 학습 중인 학습자인지 | 판단, 값 |
| `SurveyService.respond` 93 | `ClassAccess.myActiveEnrollment` | 본인의 수강 건이고 `ENROLLED`인지 | 판단, 값 |
| `SurveyService.respond` 133 | `CompletionService.recheck` | 수료 판정(필수 설문일 때) | 지시 |
| `SurveyService.create` 140, `staffSurvey` 222 | `ClassAccess.staff` | 담당 또는 전체 범위인지 | 판단, 값 |
| `SurveyCurriculumCopier.copyFromCourse` 43, 52 | `CourseCurriculumReader.surveys`, `surveyQuestions` | 복제 원본 | 값 |

**notice → classes, identity. security → identity**

| 호출하는 쪽 | 호출받는 쪽 | 목적 | 유형 |
|---|---|---|---|
| `notice/service/NoticeService.requireScope` 269 | `ClassAccess.get(classId)` | 차수를 통째로 읽어 `operator_id`가 본인인지 비교한다(270) | 값(판단은 호출하는 쪽이 한다) |
| `NoticeService.histories` 219 | `UserDirectory.byIds` | 이력의 수정자 이름 | 표시 |
| `security/AuthContextLoader.load` 29 | `UserDirectory.loadCurrentUser(userId)`(118) | 요청마다 사용자의 역할과 권한을 DB에서 읽는다(API 1633 "권한은 매 요청 DB(또는 캐시)에서 읽으므로") | 값 |

`identity`와 `course`는 자바 코드로 다른 업무 모듈을 호출하지 않는다.

### 6.3 SQL이 다른 모듈의 테이블을 읽는 곳 (v2)

| 매퍼 XML:줄 | 읽는 테이블 | 목적 | 유형 |
|---|---|---|---|
| V2X classes/EnrollmentMapper.xml:171, 178 | `users` | 수강 목록의 이름, 이메일과 이름 검색 | 표시, 조회 조건 |
| V2X course/CourseMapper.xml:75, 87 | `class` | 과정의 `classCount`(API 550). 의존 방향의 반대쪽 테이블이다 | 표시 |
| V2X learning/SubmissionMapper.xml:88, 89 | `enrollment`, `users` | 제출물 목록의 수강 건, 이름 | 표시 |
| V2X learning/ExamAttemptMapper.xml:82, 83 | `enrollment`, `users` | 응시 목록의 이름 | 표시 |
| V2X learning/ExamAnswerMapper.xml:85, 86 | `enrollment`, `users` | 답안 목록의 이름 | 표시 |
| V2X learning/LessonProgressMapper.xml:89, 90, 91 | `enrollment`, `users`, `lesson` | 진도 추출의 행 | 표시 |
| V2X notice/NoticeMapper.xml:76 | `class` | 게시된 공지의 `classTitle` | 표시 |
| V2X notice/NoticeMapper.xml:85 | `enrollment` | 게시된 공지의 조회 조건(본인 수강 차수) | 범위 |
| V2X notice/NoticeMapper.xml:115 | `class` | 공지 목록의 범위(운영자가 담당하는 차수) | 범위 |

설문과 개발, identity의 매퍼는 다른 모듈의 테이블을 읽지 않는다.

### 6.4 순환과 v2가 푼 방법

| 순환 | 사실 | v2가 푼 방법 |
|---|---|---|
| 과정 개발 프로젝트 ↔ 과정(데이터) | `COURSE_DEV_PROJECT.TARGET_COURSE_ID` → `COURSE`, `COURSE.SOURCE_PROJECT_ID` → `COURSE_DEV_PROJECT`(`NEWR db/schema-h2.sql`의 외래키, SYS 198) | 코드는 development → course 한 방향이다. course는 프로젝트 ID를 값으로만 저장한다. 과정 등록(2장 ㉖)은 development가 시작하고 course가 정의한 입력 타입(`CourseDraft`)에 내용을 담아 넘긴다 |
| 차수 ↔ 과제, 시험, 설문(실행) | 차수 개설이 하위 모듈의 데이터를 생성해야 하고(API 664~665), 수료 판정과 수강 응답이 하위 모듈의 값을 읽어야 한다(API 805, 1765) | classes가 인터페이스 셋(`CurriculumCopier`, `CompletionCondition`, `LessonProgressProbe`, V2 classes/service/)을 정의하고 `List<...>`로 주입받는다. learning, survey가 구현한다. 컴파일 의존은 learning, survey → classes 한 방향이지만 실행 시점의 호출은 양방향이다(V2 README.md 94~95줄) |
| 차시 진도 → 수강 건(쓰기) | 진도율(`ENROLLMENT.PROGRESS_RATE`)은 수강 건의 컬럼인데 진도 기록은 learning에 있다 | learning이 classes의 엔티티를 읽어 값을 넣고 `ClassAccess.saveEnrollment`로 저장한다(V2 learning/service/LessonProgressService.java:119-123). 다른 모듈의 엔티티를 수정하는 유일한 곳이다 |
| `security` ↔ `identity` | 6.1 | 풀지 않았다. 서로 import한다 |

v2의 확장점과 `ClassAccess`, `UserDirectory`, `CourseLookup`, `CourseCurriculumReader`는 모두 권한 선언이 없는 컴포넌트이다. NEW의 규칙으로는 둘 수 없다. Service가 주입받는 것은 자기 모듈의 매퍼, 다른 모듈의 Service, 자기 모듈의 `AccessChecker`뿐이고(CLAUDE.md "보조 클래스"), 명세도 내부 전용 경로를 두지 않는다고 적는다(API 119).

### 6.5 NEW의 선례: 판단은 Service에, 목록의 범위는 SQL에

- 단건의 담당 판단은 다른 모듈의 Service에 묻는다. `NoticeAccessChecker.isInScope`가 `classService.isOperator(classId, UserContextUtil.getCurrentUserId())`를 부른다(`NEW notice/service/NoticeAccessChecker.java:49` 이후). `ClassService.isOperator`는 `@RequirePermission(ClassPermissions.READ)`이고 ID 둘에 `@NotNull`이 붙는다(`NEW classes/service/ClassService.java:34-36`).
- 목록의 범위는 SQL이 다른 모듈의 테이블을 직접 읽는다. `NEWX notice/NoticeMapper.xml:81`이 `CLASS_STAFF`를 서브쿼리로 읽는다(`N.CLASS_ID IN (SELECT S.CLASS_ID FROM CLASS_STAFF S WHERE S.USER_ID = #{operatorId} AND S.STAFF_ROLE = 'OPERATOR')`).
- 게시된 공지는 단건도 SQL이 판단한다. `NEWX notice/PublishedNoticeMapper.xml:13-14`의 조건(`ENROLLMENT`의 `ENROLLED`, `COMPLETED`와 `CLASS_STAFF`의 `OPERATOR`, `INSTRUCTOR`)을 목록, 건수, 단건 `selectVisible`이 함께 쓰고, Service는 결과가 null이면 `NoticeExceptions.notFound`를 던진다(`NEW notice/service/PublishedNoticeService.java:44` 이후).
- 표시용 값은 조인한다. `NEWX notice/NoticeMapper.xml:163`(`JOIN USERS U ON U.ID = H.EDITOR_ID`), `PublishedNoticeMapper.xml:40, 73`(`LEFT JOIN CLASS C`).

즉 지금의 NEW에는 "판단을 그 모듈의 Service에 묻는다"와 "조회 조건으로 SQL이 다른 모듈의 테이블을 읽는다"가 함께 있다. 어느 쪽을 쓰는지의 경계는 CLAUDE.md에 "조인으로 읽는 것은 표시용 값뿐이고, 판단에 쓰는 값은 그 모듈의 Service에 묻는다"라고만 적혀 있고, 게시된 공지의 단건 판단은 그 문장과 다르게 SQL에 있다. 학습, 설문의 "본인의 수강 건인가", "그 차수를 학습 중인가"를 어느 쪽으로 할지 정해야 한다(D14).

### 6.6 명세의 권한으로 본 모듈 사이의 질문 (목표 구조)

다른 모듈의 Service를 부르면 그 메서드의 `@RequirePermission`이 현재 사용자에게 적용된다(API 119, CLAUDE.md "그 Service의 권한 확인이 그대로 적용된다"). 명세 6.4의 역할별 권한(API 1592~1600)으로 통과 여부를 확인했다.

통과하는 것:

| 질문 | 묻는 사용자(유스케이스의 권한) | 호출받는 메서드의 자연스러운 권한 | 결과 |
|---|---|---|---|
| development → course: 개정 대상 과정 확인, 표준 구성 읽기, 코드의 사용 여부, 등록 여부 | `COURSE_DEVELOPER`(`dev_project:create`), `COURSE_DEV_MANAGER`(`dev_project:delete`) | `course:read` | 두 역할 모두 `course:read`가 있다(API 1594, 1595) |
| development → course: 과정 등록 | `COURSE_DEV_MANAGER`(`course:publish`) | `course:publish` | 유스케이스의 권한과 같다 |
| classes → course: 과정 확인, 차시의 복제 원본 | `COURSE_MANAGER`(`class:create`) | `course:read` | 있다(API 1596) |
| learning, survey, notice → classes: 운영자, 강사인지 | `COURSE_OPERATOR`, `COURSE_INSTRUCTOR` | `class:read` | 있다(API 1597, 1598) |
| learning, survey → classes: 본인의 수강 건인지, 수강 중인지 | `LEARNER` | `enrollment:read` | 있다(API 1592). 운영자, 강사, 과정 총괄 관리자도 있다 |

통과하지 못하는 것:

| 번호 | 질문 | 사실 | 선택지 |
|---|---|---|---|
| ① | classes, development → identity: 담당자로 지정할 수 있는 사용자인지(활성, 역할 보유) | 자연스러운 권한 `user:read`는 `SYSTEM_ADMIN`만 갖는다(API 1593). 차수 개설과 담당자 지정을 하는 `COURSE_MANAGER`(API 1596), 프로젝트 담당자를 지정하는 `COURSE_DEV_MANAGER`(API 1595)에게 없다 | (가) 그 판단 메서드를 인증만 요구하는 메서드로 선언한다(D5) (나) 판단을 호출하는 쪽의 SQL(`USERS`, `USER_ROLE`, `ROLE` 조인)로 한다. 판단에 쓰는 값이라 "Service에 묻는다"와 어긋난다 |
| ② | classes → learning, survey: 차수 개설 때의 과제, 시험, 설문 복제 | `COURSE_MANAGER`에게 `assignment:create`, `exam:create`, `survey:create`가 없다(API 1596). 과제 등록의 일반 메서드를 부르면 403이다. 또 의존 방향이 반대이다(classes는 learning을 참조할 수 없다) | D12 |
| ③ | 수료 판정: 학습 활동 뒤에 조건 넷을 확인하고 수강 건을 수료로 변경 | 채점하는 강사에게 `survey:read`, `survey_response:read`가 없다(API 1598). 수강 건을 수료로 변경하는 권한 코드 자체가 없다(`enrollment`의 액션은 read, create, delete, export, approve, reject, cancel, API 1571). 명세는 시스템 처리로 정한다(API 124의 ⑦, 1761) | 시스템 주체로 실행한다(D10). 어느 모듈에 두고 누가 부르는지는 D13 |
| ④ | classes → learning, survey: 수강 응답의 학습 현황(`assignmentDone/Total`, `examPassed/Total`, `surveyDone/Total`) | 수강 목록을 조회하는 강사와 과정 총괄 관리자에게 `survey:read`가 없다(API 1596, 1598). 의존 방향도 반대이다 | 표시용 값이므로 수강의 조회 SQL이 `ASSIGNMENT`, `SUBMISSION`, `EXAM`, `EXAM_ATTEMPT`, `SURVEY`, `SURVEY_RESPONSE`를 서브쿼리로 읽는다(제안. CLAUDE.md "표시하기만 하는 값은 조회 SQL에서 그 테이블을 조인해 함께 읽는다"). classes의 매퍼가 상위 모듈의 테이블을 읽게 된다. v2의 `CourseMapper.xml:75`가 같은 모양의 선례이다. v2는 수강 건마다 조건 SQL을 실행했다(dossier-classes.md 5절 35번) |
| ⑤ | notice, survey → classes: 전체 범위 역할이 차수를 지정할 때 | `NOTICE_MANAGER`, `SURVEY_MANAGER`에게 `class:read`가 없다(API 1599, 1600). `AccessChecker`가 전체 범위를 먼저 확인하고 묻지 않으므로 403은 나지 않지만, 없는 차수 ID이면 외래키 오류(400 `COMMON_CONSTRAINT_VIOLATION`)가 된다(CLAUDE.md "아직 구현하지 않은 것"의 마지막 항목) | D19 |

- 역할 없이 권한만 가진 사용자(예: `notice:create`만 부여한 새 역할)는 `class:read`가 없어 운영자 판단에서 403(`details.permission = class:read`)을 받는다. 명세는 "역할에 맞는 권한을 부여하는 것은 권한 관리자의 책임"이라고 적는다(API 1542).
- 다른 모듈의 Service를 목으로 대체하는 Service 테스트에서는 그 권한 확인이 일어나지 않는다. 이 표의 통과 여부는 E2E나 여러 Service를 함께 띄우는 테스트에서만 확인된다.

### 6.7 목표 구조에서의 호출 (제안)

오케스트레이션 메모의 잠정 모듈(identity, course, development, classes, learning, survey, notice, completion. ORCHESTRATION.md 44~50줄)을 기준으로 v2의 호출이 어떻게 되는지 정리했다. 메서드 이름은 모듈의 도시에가 제안한 것(`UserService.isAssignable`, `ClassService.isInstructor`, 수강의 `isOwner`, `isEnrolled`)을 따랐고 정해진 것이 아니다.

| 호출 | v2 | 목표 구조 | 남는 문제 |
|---|---|---|---|
| security → identity: 현재 사용자 조회 | `UserDirectory.loadCurrentUser` | 미정 | D6 |
| development → course | `CourseLookup`, `CourseCurriculumReader`, `CourseRegistrationService` | `CourseService`의 판단 메서드와 등록 메서드. `publishedCourseId`는 개발의 조회 SQL이 `COURSE`를 서브쿼리로 읽는다(표시) | 표준 구성을 값으로 읽는 메서드의 반환 타입. 다른 모듈의 Service는 응답 DTO를 반환하므로 복제 원본을 응답 DTO로 받게 된다(정답 포함 여부를 확인해야 한다) |
| development, classes → identity | `UserDirectory.requireAssignable`, `byIds`, `ref`, `name` | 판단은 `UserService.isAssignable(userId, roleCode)`, 이름은 조인 | 6.6의 ①. 위반의 사유 코드(1.3) |
| classes → course | `CourseCurriculumReader.course`, `lessons` | `CourseService`의 조회 | 위와 같다 |
| learning → classes(차시 진도) | `LessonProgressService`의 호출 8곳, `LessonProgressProbe`, `LessonCompletionCondition` | 차시 진도를 classes에 두면 모듈 안의 일이 된다(SYS 91~95의 묶음, ORCHESTRATION.md 45줄). `saveEnrollment`와 확장점 하나가 없어진다 | - |
| learning, survey → classes: 담당 판단 | `ClassAccess.staff`, `isStaff` | `ClassService.isOperator`, `isInstructor` | 차수의 상태(준비 상태인지)처럼 판단에 쓰는 다른 값이 필요한 곳은 판단 메서드를 추가한다 |
| learning, survey → classes: 수강 판단 | `ClassAccess.enrolled`, `myEnrollment`, `myActiveEnrollment`, `getEnrollment` | 수강의 Service에 묻는다 | D14. 판단(소유, 수강 중)은 boolean이지만 소속 차수와 학습 중인 수강 건의 ID는 값이다 |
| notice → classes | `ClassAccess.get` 뒤 비교 | `ClassService.isOperator`(이미 있다) | 없다 |
| classes → learning, survey: 복제 | `CurriculumCopier` | 미정 | D12 |
| classes → learning, survey: 학습 현황 | `CompletionCondition`(`stats`) | 조회 SQL의 서브쿼리(제안) | 6.6의 ④ |
| 학습 활동 → 수료 판정 | `CompletionService.recheck`(classes) | 미정 | D13 |
| course → classes: `classCount` | SQL 서브쿼리 | 그대로(표시) | 의존 방향의 반대쪽 테이블을 읽는다 |

---

## 7. smoke.py의 시나리오

### 7.1 개요

- `V2 scripts/smoke.py`(925줄). 서버를 새로 띄워 시드가 들어간 직후의 상태에서 실행한다(V2 README.md 23~29줄). `check(이름, 응답, 기대 상태, 조건)`(61~76)이 상태 코드와 본문의 조건을 확인하고 끝에 합계를 출력한다(922~924). `check` 호출은 493곳이다(README는 "약 500개 호출"이라고 적는다).
- 준비: 기본 주소는 환경 변수 `LMS_BASE_URL`(기본 `http://localhost:8080/api/v1`)이다. 시드 계정 10개로 `POST /auth/login`을 호출해 토큰을 받는다(87~99). 시드 계정의 비밀번호는 `application.yml`의 `app.seed.password`에서 읽고(5, 19~21) 스크립트가 생성하는 계정의 초기 비밀번호는 실행할 때마다 새로 생성한다(22~23). 멀티파트 요청과 csv 파일을 생성하는 도우미가 있다(28, 93).
- 자동 테스트가 아니라 실행 중인 서버에 대한 순차 시나리오이다. 앞 구간이 생성한 데이터(프로젝트, 과정, 차수, 수강 건)를 뒤 구간이 쓴다. V2에는 `src/test`가 없다.
- 시간에 의존하는 곳이 셋이다. 진도의 두 번 저장 사이 5.3초 대기(534~556 구간), 6초 뒤 마감되는 시험의 만료 대기(874~892), `LMS_SMOKE_SLOW=1`일 때 배치(60초 주기)의 자동 제출을 최대 150초 기다리는 확인(895~904).

### 7.2 구간별 흐름

| 구간(줄) | 확인 수 | 모듈 | 흐름과 API |
|---|---|---|---|
| 시스템 관리(105~203) | 43 | identity | `GET /auth/context`. `GET /users`(목록, 페이지, 정렬 오류 400, size 101의 400). 시스템 관리자의 업무 API 403(`/classes`, `/courses`, `/published-notices`). `GET /roles`(9개, `isSystem`, 사용자 수, 권한 수), `GET /roles/{id}`(`SYSTEM_ADMIN`의 권한 13개), `GET /permissions`. 사용자 생성(`LEARNER` 자동 부여), 이메일 중복 400, 수정, 필드 누락 400. 마지막 권한 관리자 보호 셋(회수, 교체, 비활성 → 400 `LAST_ADMIN_REQUIRED`, 147~151). `GET /users/export?format=csv`, `format=xlsx`의 400(154), `GET /user-roles/export`, `POST /users/import`(validate). 역할 생성, 코드 중복(168), 없는 권한 400, 수정, `SYSTEM_ADMIN` 권한 보호(176), 시스템 역할 삭제 보호(177), 사용 중인 역할 삭제(180), 회수, 삭제, 404. 추가 계정(다른 운영자, 강사, 과정 개발자)과 여러 역할의 합집합, 일부 회수(185~202) |
| 과정 개발(204~366) | 98 | development, course | 프로젝트 생성, 코드 중복(212), 코드 형식, 학습자 403. 개발 관리자가 생성한 프로젝트는 과정 개발자에게 404. 담당자 지정(역할 불일치 400). 미완성 프로젝트의 검수 요청 400. 삭제(과정 개발자 403). 다른 과정 개발자의 수정, 조회, 커리큘럼, 차시 등록 404. 개발 차시, 과제, 시험, 문항, 설문의 등록, 수정, 삭제. 차시와 문항 가져오기(validate, 개발 관리자 403). 커리큘럼 조회. 목록(페이지, 정렬, 본인 것만). 검수 요청 → 잠금(`INVALID_STATE`) → 과정 개발자의 승인 403 → 반려(사유 누락 400) → 수정으로 다시 개발 중 → 재요청 → 승인 전의 등록 400 → 승인 → 재승인 400 → 과정 개발자의 등록 403 → 과정 등록 201(버전 1, 건수) → 재등록 400 → 등록된 프로젝트 삭제 400. `GET /courses/{id}`, `GET /courses`(학습자 403), 과정 수정(과정 총괄 관리자 403). `GET /course-dev-projects/{id}/export`(과정 개발자 403), `GET /courses/export`. 개정 프로젝트(코드 불일치 400, 대상 없음 404, 커리큘럼 복제) → 버전 2 등록(348~365) |
| 차수 개설(367~434) | 44 | classes | `POST /classes`(운영자와 학습자 403, 강사 역할 불일치 400, 기간 오류 400, 201과 `copied`). 담당자 없는 두 번째 차수. 과정의 `classCount`. 학습자에게 준비 상태의 차수는 404이고 목록에 없다. 다른 운영자 404. 본인 담당만 조회, 목록 정렬. 차수 수정(과정 총괄 관리자 403, 다른 운영자 404). `PUT /classes/{id}/assignees`(역할 불일치 400, 운영자 403). 차시 등록, 순서 중복, 과정 총괄 관리자 403, 수정, 목록, 삭제(408~). 차시 가져오기(validate). 오픈(과정 총괄 관리자 403, 오픈 전 신청 404, 재오픈 400). 학습자의 목록(`applyStatus`), 학습자에게 `contentUrl`이 없음, 오픈 뒤의 수정 제한 |
| 수강 신청(435~492) | 43 | classes | 신청(과정 총괄 관리자 403), 운영자의 `GET /enrollments` 403(437), 중복 400(439), 정원 1이라 두 번째 신청은 대기 1번. 차수의 수강 목록(학습자 403, 다른 운영자 404, 정렬, 상태 조건). 대기자 승인 400. 본인 취소 204 → 대기자 승급 확인. 다른 사람의 수강 건 404. 반려(다른 운영자 404, 학습자 403, 사유 누락 400), 재신청, 승인(강사 403, 과정 총괄 관리자 403). 내 수강 목록. 두 번째 차수에서 다른 운영자의 승인, 강제 취소 404(480~), 강제 취소 → 대기자 승급 |
| 운영(493~533) | 27 | learning, survey | 과제 등록(강사 403, 다른 운영자 404), 수정, 목록, 삭제. 시험 등록, 기간 오류, 수정. 문항 등록, 순서 중복, 선택지 오류, 수정, 조회(다른 강사 404), 삭제. 시험 삭제. 설문 등록(운영자, 설문 관리자, 다른 운영자 404(524), 강사 403), 순서 중복, 수정, 문항 조회, 삭제 |
| 진도(534~556) | 12 | classes(v2는 learning) | 차시 목록(`contentUrl` 있음), 진도 목록, 강사 403, 다른 학습자 404, 길이 초과 400, 첫 저장 → 대기 → 두 번째 저장(배속 2.0)으로 완료, 진도율 100(554), 진도가 있는 차시의 삭제 400 |
| 과제(557~602) | 30 | learning | 과제 목록(수강하지 않으면 404, 다른 강사 404), 빈 제출 400, 다른 사람의 수강 건 404, 제출(멀티파트, 파일), 다시 제출하면 400(569), 조회, 채점 전의 재제출(버전 1 유지), 채점(운영자 403, 다른 강사 404, 점수 초과 400), 반려 → 수료 조건에서 빠지는지 확인 → 재제출(버전 2) → 이력 → 채점 → 목록(학습자 403, 다른 운영자 404) → 추출. 제출물이 있는 과제의 삭제, 배점 변경 400 |
| 시험(603~671) | 44 | learning | 시험 목록(`myAttempt`), 학습자의 문항(정답 포함) 조회 403, 응시 시작(다른 사람의 수강 건 404, 운영자 403, 진행 중 재시작 400), 답안 저장(덮어쓰기, 올바르지 않은 값 400, 다른 사람 404), 응시 조회, 제출 → 재제출과 제출 뒤 저장 400, 서술형 답안 목록(학습자 403, 다른 강사 404), 서술형 채점(운영자 403, 다른 강사 404, 배점 초과 400) → 점수 90 확정, 결과(본인, 강사. 다른 사람 404), 응시 현황, 추출 둘, 응시가 있는 시험의 수정, 삭제, 문항 추가 400 |
| 설문(672~720) | 31 | survey, 수료 판정 | 수료 전의 상태 확인(673~674), 설문 목록과 문항(수강하지 않으면 404, 다른 운영자 404), 응답(누락, 평점, 선택지 오류 400, 다른 사람 404) → 201 → 수료 확인(694~695) → 재응답 400(696), 집계(과정 총괄 관리자 403, 강사 403, 다른 운영자 404, 설문 관리자 200, 운영자 200), 추출, 응답이 있는 설문의 문항 변경, 삭제 400, 수료 목록(709~710), 수강, 진도, 차수의 추출 |
| 공지(721~779) | 45 | notice | 7.4의 표 |
| 기타(780~805) | 21 | 공통, classes, course | 토큰 없음과 올바르지 않은 토큰 401, 올바르지 않은 비밀번호의 로그인 401, 올바르지 않은 UUID 400, 없는 차수 404, 읽을 수 없는 JSON 400. 마감(과정 총괄 관리자 403), 재마감 400, 마감 뒤 신청 400(790), 마감한 차수의 수정과 차시 추가 400. 과정 사용 중단(과정 총괄 관리자 403), 재중단 400, 중단한 과정의 수정 400, 중단한 과정으로 차수 개설 400, 개정 400. 버전 2로 차수 개설 |
| 가져오기 commit(806~835) | 14 | classes, identity, development | 2.3의 마지막 항목 |
| 자동 채점, 응시 제한, 기간(836~873) | 23 | learning, survey, classes | 재신청과 이력 유지, 취소된 수강 건으로 진도 저장 400(843~844), 다른 차수의 차시 404, 자동 채점 시험(객관식 오답, 단답 `" 서울 "` 정답 → 70점 합격), 응시 횟수 초과 400(864), 시작 전 시험 400(853), 다른 차수의 수강 건으로 응시 400(855), 기간이 지난 설문 400(871) |
| 시험 만료(874~905) | 7 | learning(7.3) | 6초 뒤 마감되는 시험. 만료 뒤 답안 저장 400(893), 만료 뒤 제출 200(저장된 답안으로 100점 확정, 894~895). 느린 모드에서 배치의 자동 제출 확인(896~904) |
| 대기열 승급(906~925) | 11 | classes(7.4) | 대기자 셋, 첫 대기자 취소 → 순번 당김, 수강생 강제 취소 → 첫 대기자 승급과 둘째의 순번 1, 건수 확인, 강제 취소 뒤에도 학습 기록 유지 |

SMOKE가 확인하지 않는 것(사실): 수강 기간 만료(7.2. `EXPIRED`를 확인하는 곳이 없다), 공지 삭제(5장 ㊱, v2에 없다), 감사 로그, 캐시.

### 7.3 E2E 시나리오의 후보 (제안)

E2E는 "API를 호출해 DB까지 이어지는 주 정상 시나리오만 확인한다"(CLAUDE.md "테스트"). SMOKE의 흐름에서 모듈마다 주 정상 흐름을 뽑으면 다음과 같다. 범위 밖의 404, 권한 없음의 403, 입력 오류는 Service 테스트의 몫이다.

| 모듈 | 주 정상 흐름 | SMOKE의 근거 |
|---|---|---|
| identity | 사용자 생성(`LEARNER` 자동 부여) → 역할 생성 → 사용자의 역할 교체 → 내 권한 조회에서 합집합 확인 → 역할 회수 | 105~203 |
| development | 프로젝트 생성 → 개발 차시, 과제, 시험, 문항, 설문 등록 → 검수 요청 → 승인 → 과정 등록 | 204~347 |
| course | 과정 목록, 상세 → 수정 → 개정 프로젝트로 버전 2 등록 → 이전 버전 사용 중단 | 348~365, 780~805 |
| classes | 차수 개설(복제 건수) → 담당자 지정 → 차시 등록 → 오픈 → 수강 신청 → 승인 → 진도 저장으로 진도율 100 | 367~492, 534~556 |
| classes(7.4) | 정원 1의 차수에 둘이 신청 → 둘째는 대기 → 첫째 취소 → 둘째 승급 | 435~492, 906~920 |
| learning | 과제 제출 → 채점. 응시 시작 → 답안 저장 → 제출 → 서술형 채점 → 결과 | 557~671 |
| survey | 설문 등록 → 응답 → 집계 | 493~533, 672~720 |
| 수료 판정(7.1) | 진도, 과제, 시험을 충족한 수강 건이 필수 설문에 응답하면 `COMPLETED`가 된다 | 673~674, 694~695 |
| 시험 만료(7.3) | 만료된 응시의 제출이 저장된 답안으로 채점된다 | 874~895 |

- E2E는 외래키를 켠다(cookbook.md 요약 10). 상위 모듈의 E2E는 하위 모듈의 행(`USERS`, `COURSE`, `CLASS`, `CLASS_STAFF`, `ENROLLMENT`)이 있어야 한다. 공지의 E2E는 그 행들을 JDBC로 직접 넣는다(`NEWT notice/NoticeE2ETest.java:147, 187, 195, 197`). 다른 모듈의 API를 호출해 준비하는 방식은 쓰지 않는다. 같은 준비 코드가 여러 E2E에 반복되므로 공통 도우미를 둘지 정해야 한다(D21).
- 수료 판정과 차수 개설의 복제는 여러 모듈의 Service가 함께 떠야 확인된다. Service 테스트는 다른 모듈의 Service를 목으로 대체하므로(CLAUDE.md "테스트") 이 둘과 6.6의 권한 통과 여부는 E2E에서만 확인된다. 명세의 테스트 항목 ⑦(API 124)도 여기에 해당한다.
- 시간에 의존하는 SMOKE의 흐름(진도의 실제 경과 시간, 시험의 만료)은 그대로 옮기면 테스트가 느려진다. NEW의 Service는 `Instant.now()`를 직접 부르고 `Clock`을 주입받지 않는다(`NEW notice/service/NoticeService.java:164, 194`, `PublishedNoticeService.java:47, 78, 92`). 만료된 데이터를 JDBC로 직접 넣어 준비하는 방식이 지금의 구조와 일치한다(제안).

### 7.4 SMOKE의 기대가 지금의 명세와 다른 곳

| 번호 | SMOKE | v2의 기대 | 명세 |
|---|---|---|---|
| 1 | 전 구간(147~893) | 오류 코드 `VALIDATION_FAILED`, `INVALID_STATE`, `FORBIDDEN`, `LAST_ADMIN_REQUIRED`, `DUPLICATE_CODE`, `SYSTEM_ROLE_PROTECTED`, `ROLE_IN_USE`, `ALREADY_APPLIED`, `ALREADY_SUBMITTED`, `APPLY_PERIOD_CLOSED`, `NOT_ENROLLED`, `EXAM_NOT_OPEN`, `ATTEMPT_LIMIT_EXCEEDED`, `ATTEMPT_EXPIRED`, `SURVEY_NOT_OPEN` | 영역 접두어가 붙은 이름(1.2의 표, API 74~97) |
| 2 | 전 구간 | 응답과 요청의 불리언이 `isSystem`, `isPinned`, `isPopup`, `isRead`, `isRequired`, `isCompleted`, `isPassed` 등 | `is`가 없는 이름(`system` API 1691, 1696. `pinned`, `popup`, `read` API 1400, 1437) |
| 3 | 차수 개설 구간 | 요청 `operatorId`, `instructorId`(단수), 응답 `operator`, `instructor` | `operatorIds`, `instructorIds` 배열(API 652~653), 응답 `operators[]`, `instructors[]` |
| 4 | 154 | `format=xlsx`는 400 | `xlsx`가 기본 형식(API 134) |
| 5 | 723 | 운영자의 전체 공지 작성 403(코드는 확인하지 않는다. v2는 `FORBIDDEN`) | 403 `NOTICE_CREATE_FORBIDDEN`(API 1556) |
| 6 | 730, 731 | 운영자가 다른 차수에 작성하면 404, 공지 관리자가 없는 차수에 작성하면 404 | 운영하지 않는 차수와 없는 차수는 403 `NOTICE_CREATE_FORBIDDEN`(API 1556). 공지 관리자가 없는 차수에 작성하는 경우는 NEW에서 외래키 오류 400이 된다(D19) |
| 7 | 735, 756 | 운영자가 전체 공지를 게시, 수정하면 403 `FORBIDDEN` | 404(API 1556 "관리 API로 이미 있는 전체 공지를 조회하거나 변경하려 하면 … 404") |
| 8 | 746 | 운영자의 `GET /published-notices`는 403 | 운영자와 강사도 조회한다(API 1550, 1597, 1598) |
| 9 | 737, 776 | 재게시와 보관된 공지의 게시는 `INVALID_STATE` | `NOTICE_NOT_DRAFT`(API 92) |
| 10 | 774 | 재보관은 `INVALID_STATE` | `NOTICE_ALREADY_ARCHIVED`(API 93) |
| 11 | 768~771 | 이력이 3건이고 종류가 `UPDATE`, `STATUS`, `CREATE` | 종류는 `UPDATE`, `PUBLISH`, `ARCHIVE`이고(API 1514) 작성은 이력을 남기지 않는다(CLAUDE.md "변경 이력"). 같은 시나리오에서 2건이 된다 |
| 12 | 762, 763 | 공지 관리 목록의 `sort=startAt,asc`, `sort=updatedAt,desc`가 200 | 공지 관리 목록은 `createdAt,desc`만 허용한다(API 1434, `NEW notice/service/dto/NoticeSort.java:12`). 게시된 공지 목록의 `startAt` 정렬(SMOKE 743, 744)은 NEW도 허용한다(`NEW notice/service/dto/PublishedNoticeSort.java:13-15`) |
| 13 | 757 | 수정 요청에 `classId`를 포함한다(v2는 대상의 변경을 허용한다, V2 notice/service/NoticeService.java:169-171) | 공지의 대상은 변경할 수 없다(API 1474 "`classId` 변경 불가", CLAUDE.md "작성자와 대상(차수)은 저장하지 않는다") |
| 14 | 87~99, 783 | `POST /auth/login`과 올바르지 않은 비밀번호의 401 | 로그인은 범위 밖(API 116, 1629) |
| 15 | 524 | 다른 운영자의 설문 등록은 404 | 명세의 설문 등록 범위 밖 응답은 survey 도시에가 다룬다(dossier-survey.md 요약: 공지와 달리 404) |
| 16 | 696 | 수료 뒤의 재응답은 `ALREADY_SUBMITTED` 또는 `NOT_ENROLLED` 가운데 하나를 허용한다 | 검사 순서에 따라 `SURVEY_ALREADY_SUBMITTED` 또는 `ENROLLMENT_NOT_ENROLLED`이다. 어느 쪽인지는 survey 도시에의 결정에 따른다 |

- 권한이 없어서 나는 403(예: 397줄 부근의 과정 총괄 관리자의 차수 수정)은 명세와 같다. 범위 유형의 역할이 없어서 나는 v2의 403은 3.3의 2번에 따라 달라지지만, 시드 역할만 쓰는 SMOKE의 시나리오에서는 권한 부족과 겹쳐 결과가 같은 곳이 대부분이다. 공지의 5~8번은 겹치지 않아 결과가 달라지는 곳이다.
- 이 표의 5~13번은 공지 모듈에 이미 반영되어 있다(NEW의 공지 테스트가 명세대로 확인한다).

---

## 8. 빌드와 설정

### 8.1 build.gradle

- NEW와 V2의 `build.gradle`은 내용이 같다(`diff` 결과 차이 없음). `settings.gradle`은 프로젝트 이름만 다르다.
- 의존성: `spring-boot-h2console`, `spring-boot-starter-jdbc`, `mybatis-spring-boot-starter` 4.1.0, `springdoc-openapi-starter-webmvc-ui` 3.3.0, `spring-boot-starter-security`, `spring-boot-starter-security-oauth2-resource-server`, `spring-boot-starter-validation`, `spring-boot-starter-webmvc`, `lombok`, `h2`, `postgresql`. 테스트는 `mybatis-spring-boot-starter-test` 4.1.0, `spring-boot-starter-security-oauth2-resource-server-test`, `security-test`, `validation-test`, `webmvc-test`, `junit-platform-launcher`.
- 없는 것: xlsx 라이브러리(Apache POI 등), ArchUnit, 캐시 스타터, 메시징. 명세가 요구하는 xlsx(API 134), 아키텍처 테스트(API 121), 캐시 무효화(API 539, 684, 1469, 1633)를 구현하려면 의존성을 추가해야 한다.

### 8.2 application.yml의 차이 (값은 적지 않는다)

| 키 | V2 | NEW | 비고 |
|---|---|---|---|
| `spring.messages.basename`, `fallback-to-system-locale` | 없다 | 있다(6~7) | 메시지 파일을 모듈마다 추가한다 |
| `spring.jackson.time-zone` | 있다(17~18) | 없다 | NEW는 Jackson의 시간대를 정하지 않고 응답을 UTC로 반환한다 |
| `mybatis.type-handlers-package` | `com.example.lms.common`(26) | `com.example.lms.common.util`(28) | - |
| `app.default-time-zone` | 없다 | 있다(41) | 요청에 `X-Time-Zone`이 누락된 경우와 요청 밖의 기본 시간대 |
| `spring.datasource`, `spring.sql.init`, `spring.h2.console` | 같다 | 같다 | H2 인메모리(PostgreSQL 모드), 시작할 때 `db/schema-h2.sql` 실행 |
| `spring.servlet.multipart.max-file-size`, `max-request-size` | 있다(19~22) | 있다(21~24) | NEW에는 멀티파트를 쓰는 코드가 없다(main에서 `Multipart`를 검색한 결과가 없다) |
| `springdoc.*` | 같다 | 같다 | - |
| `app.jwt.secret`, `ttl-minutes` | 있다 | 있다(42~45) | NEW는 `decoder`만 쓴다 |
| `app.seed.enabled`, `password` | 있다 | 있다(46~49) | NEW에는 읽는 코드가 없다(4.3) |
| `app.upload-dir` | 있다 | 있다(50) | NEW에는 읽는 코드가 없다(2.5) |
| `postgres` 프로파일 | 있다 | 있다(52~68) | `stringtype=unspecified`, `sql.init.mode: never`. 테이블은 `db/schema.sql`, `db/schema-postgresql.sql`을 직접 실행해 생성한다(64) |

### 8.3 스케줄링, 시간대

- `@EnableScheduling`은 양쪽에 있다(V2 LmsApplication.java:10, NEW LmsApplication.java:8). NEW에는 `@Scheduled`가 붙은 메서드가 없다.
- V2는 JVM의 기본 시간대를 `Asia/Seoul`로 정한다(V2 LmsApplication.java:15). NEW에는 그 줄이 없다.
- v2에서 JVM 또는 고정 시간대에 의존하는 코드: `EnrollmentExpiryJob:28`(`LocalDate.now()`), `LearningCurriculumCopier:36, 48-49`와 `SurveyCurriculumCopier:30, 38-40`(복제한 과제, 시험, 설문의 기본 일정을 `Asia/Seoul` 상수로 계산한다), `NoticeService`의 조회 기간. NEW에서는 시간대를 `RequestContextUtil.getTimeZone()`으로 읽고 상수로 적지 않는다(CLAUDE.md "요청의 언어와 시간대").
- 차수 개설의 기본 일정(과제 마감은 `endDate` 23:59:59, 시험과 설문은 `startDate` 00:00:00부터 `endDate` 23:59:59까지, API 666)은 날짜를 일시로 변환한다. 명세는 어느 시간대의 날짜인지 적지 않았다. 요청의 시간대(`X-Time-Zone`)로 할지 서버의 기본 시간대로 할지 정해야 한다(D15). 차수의 `startDate`, `endDate`는 시간대가 없는 날짜이고 수강 만료의 `end_date < CURRENT_DATE`(API 1769)도 같은 문제를 갖는다.
- v2의 매퍼 인터페이스와 엔티티에는 `OffsetDateTime.now()`가 여러 곳에 있다(매퍼의 default 메서드). NEW는 매퍼에 default 메서드를 두지 않고 Service가 `Instant.now()`를 넣는다.

### 8.4 스키마

- `NEWR db/schema.sql`(PostgreSQL), `schema-h2.sql`, `schema-postgresql.sql`. 테이블은 39개이고 v2의 38개에 `CLASS_STAFF`가 더해진 것이다(ORCHESTRATION.md 20줄). 이식할 모듈의 테이블이 이미 모두 있다.
- `schema-postgresql.sql`은 H2가 지원하지 않는 부분 유일 인덱스 하나이다(`UX_ENROLLMENT_ACTIVE`: 같은 사용자와 차수에 `APPLIED`, `WAITING`, `ENROLLED`는 한 건, 3줄). H2에서는 이 제약이 없으므로 중복 신청의 방지는 코드(차수 행 잠금 뒤의 확인)에만 의존한다. 테스트(H2)에서는 DB 제약으로 확인할 수 없다.
- H2와 PostgreSQL에서 타입이 다른 컬럼: `CHOICES_JSON` 6곳(`schema.sql`은 JSONB, `schema-h2.sql`은 VARCHAR. 89, 116, 187, 211, 388, 454줄), `NOTICE_HISTORY.BEFORE_DATA`(JSONB와 VARCHAR, 519줄). `postgres` 프로파일의 `stringtype=unspecified`가 문자열을 JSONB 컬럼에 넣을 수 있게 한다. 진도의 `WATCHED_MAP`은 양쪽 모두 BYTEA이다(299줄).
- 감사 로그 테이블은 없다. 사용자-역할의 변경 이력 테이블도 없다.

### 8.5 여러 모듈의 작업자가 함께 수정하게 되는 파일

| 파일 | 이유 |
|---|---|
| `NEWR application.yml` | `spring.messages.basename`에 메시지 파일 추가(모듈마다). 시드, 업로드, 상한의 설정 |
| `NEW common/web/OpenApiConfig.java` | 태그의 이름과 설명(모듈마다), 머리말의 접두어 설명(24) |
| `NEWT notice/rest/NoticeApiDocsTest.java:111` | 문서의 태그가 정확히 "게시된 공지", "공지 관리" 둘인지 확인한다(`containsInAnyOrder`). 태그를 추가하면 실패한다 |
| `NEW common/web/GlobalExceptionHandler.java` | 멀티파트 예외 |
| `NEW common/error/ApiException.java`, `CommonErrorCode.java`, `NEWR messages/common*.properties` | 위반 목록, 새 사유 코드 |
| `NEW common/util/JsonUtil.java` | 목록 읽기 |
| `build.gradle` | xlsx, ArchUnit |
| `NEW security/UserContextUtil.java`, `AuthContextLoader.java`, `SecurityConfig.java` | 현재 사용자 조회, 로그인 경로 |
| `NEW classes/service/ClassService.java`, `NEWX classes/ClassMapper.xml` | 지금은 `isOperator`와 `existsStaff`만 있다. classes를 맡은 쪽이 확장하는데 learning, survey, notice가 판단 메서드를 요구한다 |

기반(공통, 보안, identity의 판단 메서드, `ClassService`의 판단 메서드)을 먼저 한 번에 추가하고 그 뒤에 모듈을 나누어 작업하면 충돌이 줄어든다(제안. ORCHESTRATION.md 37줄의 순서와 같다).

---

## 9. 시스템 설계서(01)의 구현 관련 규칙

### 9.1 01에 있는 것

`01. 시스템 설계서.md`(355줄)는 개요(1장, 3~29), 기능(2장, 31~53), 모델(3장, 55~203), API 목록(4장, 205~355)이다. 구현에 영향을 주는 내용은 다음뿐이다.

| 항목 | 내용 | 근거 |
|---|---|---|
| 엔티티의 묶음 | 과정 개발 8, 과정 7, 차수와 수강 5(`Class`, `ClassStaff`, `Lesson`, `Enrollment`, `LessonProgress`), 과제와 시험 7, 설문 4, 공지 3, 사용자와 권한 5 | SYS 57~126(차수와 수강은 91~95) |
| 과정과 프로젝트 | 과정은 승인된 프로젝트의 개발과정을 복제해 생성된다. 개정하면 같은 코드로 버전만 올린다. 둘은 서로를 참조하는 순환 관계이다 | SYS 189, 198 |
| 차수와 과정 | 차수는 개설 근거가 된 과정과 버전을 기록한다. 차수의 차시, 과제, 시험, 설문은 개설 시점에 복제한 독립 데이터이고 과정과 연결하지 않는다 | SYS 190, 199 |
| 차수 담당자 | 한 명에 한 건씩 기록하고 운영자와 강사를 각각 여러 명 둘 수 있다 | SYS 191 |
| 수강 등록 | 같은 사용자와 차수에 활성 상태(신청, 대기, 수강 중)는 한 건이다. 재신청으로 여러 건이 있을 수 있다 | SYS 192, 197 |
| API 목록 | 영역별 API와 실행 권한, 접근 범위 | SYS 205~355 |

- 차시 진도(`LessonProgress`)는 "차수, 수강" 묶음에 있다. v2는 learning에 두었다. 묶음대로 classes에 두면 진도율 저장(다른 모듈의 엔티티 수정)과 확장점 `LessonProgressProbe`가 없어진다(6.4, 6.7).
- 공지 이력의 설명이 "공지의 생성, 수정, 상태 변경 이력"이다(SYS 119). API 정의서와 CLAUDE.md는 작성은 이력을 남기지 않는다고 정한다(API 1514의 action은 `UPDATE`, `PUBLISH`, `ARCHIVE`). 두 문서가 어긋난다(D26).

### 9.2 01에 없는 것

계층, 모듈 의존, 이벤트, 배치, 감사 로그를 정한 절이 01에 없다. 설계 문서의 작성 규칙이 "설계서 1~3장에는 구현 세부(코드명, 권한 코드, API 경로)를 쓰지 않는다", "설계서는 개요만 쓰고, 공통 규칙과 세부 규칙은 상세 문서(엔티티 정의서, API 정의서)에 둔다"이기 때문이다(DOCS CLAUDE.md 31, 33줄). 이벤트 설계는 논의만 했고 문서에 반영하지 않았다(DOCS CLAUDE.md 70줄. DOCS docs/결정사항.md 64줄은 이벤트 정의서를 별도 문서로 작성할지를 미정으로 적는다).

### 9.3 구현 규칙이 실제로 있는 곳 (04 API 정의서)

| 주제 | 규칙 | 근거 | v2 | NEW |
|---|---|---|---|---|
| 계층 | 권한 검사는 Service에서 한다. Controller는 토큰 인증과 입력 검증만 맡는다 | API 117 | Service에 `@RequirePermission`. Controller에 `@Valid` | 검증도 Service에서 한다(CLAUDE.md "검증"). 명세의 "Controller는 … 입력 검증"과 문장이 다르다 |
| 다른 진입 | 배치, 이벤트 처리, Service 간 호출에도 같은 규칙 | API 117, 119 | 권한 선언이 없는 컴포넌트를 쓴다 | 다른 모듈의 Service를 부르면 그 권한 확인이 적용된다 |
| 접근 제어 | 두 단계가 독립이다. 단건은 읽은 뒤 확인, 목록은 범위로 한정 | API 118, 1540~1556 | 역할 기준 | `AccessChecker`, 조회 조건 |
| 선언 누락 | ArchUnit | API 121 | 없다 | 없다. CLAUDE.md는 "규칙 준수는 나중에 별도의 수단으로 검증한다"고 적는다 |
| 업로드 | 확장자, 크기, MIME 검사. 경로는 서버가 생성 | API 123 | MIME 검사 없음 | 없다 |
| 추출, 가져오기 | 1.5 | API 126~167 | csv만 | 없다 |
| 시스템 처리 | 7장 | API 1759~1777 | 5.2 | 없다 |
| 이벤트 | "이벤트 핸들러와 배치는 항상 이 방식(`SYSTEM` 주체)으로 실행한다" 한 문장뿐이다. 이벤트의 종류, 발행 시점, 전달 방식은 어디에도 없다 | API 1761 | 이벤트가 없다 | 없다. CLAUDE.md는 "이벤트 발송은 자리만 표시해 두었다"고 적지만 NEW의 main에는 그 표시가 없다(event, 이벤트, 발송, TODO를 검색한 결과가 없다) |
| 알림 | 승인, 반려, 채점, 승급의 알림 | 예: API 821, 845(dossier-classes.md 5절 32번) | 구현하지 않았다는 주석 5곳(`EnrollmentService:256`, `DevProjectService:220, 262`, `ExamAttemptService:239`, `SubmissionService:188`) | 없다 |
| 캐시 | 과정 목록(API 539), 차수 목록(API 684), 공지 목록(API 1469, 1487, 1496, 1506, 1524), 권한(API 1633)의 캐시 무효화 | 왼쪽 | 캐시가 없다 | 캐시가 없다. 공지 모듈도 무효화하지 않는다 |
| 감사 로그 | 대량 추출(API 144), 역할과 사용자의 모든 변경(API 1633 "변경자, 대상, 변경 전후"), 시스템 처리의 `actor`(API 1761) | 왼쪽 | 생략한다는 주석 5곳(`CourseService:115`, `DevCurriculumService:494`, `RoleService:36`, `UserRoleService:28`, `UserService:42`) | 없다. 테이블도 없다 |
| 권한의 적용 시점 | 이미 발급된 토큰은 유지하고 권한은 매 요청 DB(또는 캐시)에서 읽는다 | API 1633 | `AuthContextLoader`가 요청마다 DB를 읽는다 | `loadCurrentUser`가 빈 구현이다 |
| `LEARNER` 자동 부여 | 사용자 생성과 일괄 등록의 같은 트랜잭션 | API 1632 | `UserDirectory.create` | 없다 |

---

## 10. 결정이 필요한 것

규칙(CLAUDE.md)과 명세만으로는 정해지지 않는 것이다. "제안"은 이 분석에서 내가 임의로 선택한 방향이고 정해진 것이 아니다.

- 구현의 모양이 달라지므로 먼저 정해야 하는 것: D5, D6, D10, D12, D13, D14, D23
- 기반 단계에서 한 번에 정하면 모듈 작업이 서로 기다리지 않는 것: D1~D4, D7, D9, D11, D20, D24
- 범위와 기록에 관한 것: D8, D15~D19, D21, D22, D25, D26

### 10.1 공통 기반 (D1~D4)

**D1. 추출과 가져오기의 파일 형식**

- 사실: 명세는 추출이 `xlsx`(기본)와 `csv`이고(API 134) 가져오기가 xlsx 또는 csv이다(API 151). v2는 csv만 지원하고 `xlsx`는 400이다(SMOKE 154). `build.gradle`에 xlsx 라이브러리가 없다(8.1). 대상은 추출 11개, 가져오기 4개이다(2.1).
- 선택지: (가) 명세대로 두 형식을 지원한다. xlsx를 읽고 쓰는 라이브러리(예: Apache POI)를 추가한다 (나) csv만 지원하고 `format`이 누락된 경우 csv로 처리한다. 명세와 다르므로 차이로 기록한다(D25) (다) 추출은 두 형식, 가져오기는 csv만 지원한다.
- 제안: (가). 명세가 기준이다. 형식의 차이는 공통 기반이 처리하고 모듈은 열 이름과 행의 값만 넘긴다(D2). 어떤 라이브러리를 쓸지는 확인하지 않았다(미확인).

**D2. 추출과 가져오기 공통 코드의 자리와 모양**

- 사실: `common` 바로 아래에는 클래스를 두지 않고 하위 패키지는 다섯이다. 필요한 것은 파일 쓰기와 읽기, 내려받기 응답으로의 변환, 형식과 모드의 enum, 가져오기의 응답 DTO와 요청 DTO, 상한 값이다(1.1, 2.6). v2는 `CsvFiles` 하나가 이 일을 모두 하고 Service가 `ResponseEntity<byte[]>`를 반환한다(2.2).
- 패키지: (가) 새 하위 패키지 `common.file`을 추가한다. CLAUDE.md의 패키지 목록에 한 줄이 늘어난다 (나) 파일 읽기와 쓰기는 `common.util`, 응답 변환과 멀티파트 예외는 `common.web`에 나눈다. enum과 DTO를 둘 곳이 마땅치 않다. 제안은 (가)이다.
- Service의 반환: 2.6의 1번. 제안은 Service가 파일의 이름, 형식, 내용을 담은 객체를 반환하는 것이다. Controller가 그것을 응답으로 변환하는 방식(static 호출 한 번, 또는 `common.web`의 `HttpMessageConverter`)은 "Controller의 본문은 Service 호출 한 줄"(cookbook.md 1.1)을 유지할지에 따라 정한다.
- enum: `format`과 `mode`를 enum(가칭 `ExportFormat`, `ImportMode`)으로 받으면 올바르지 않은 값이 `COMMON_TYPE_MISMATCH`가 된다(공지의 `status`와 같은 방식). v2는 문자열로 받아 본문에서 검사한다.
- 상한: 50,000건, 1,000행, 10MB(2.2, 2.3). 상수로 둘지 설정으로 둘지 정한다. 제안은 공통 클래스의 상수이다(명세가 값을 적고 있고 v2도 상수이다).
- 요청 DTO: (가) 추출 요청이 검색 요청을 상속한다. `createQueryCriteria`를 함께 쓸 수 있지만 `page`, `size`가 추출 API의 문서에도 포함된다 (나) 필드를 두 DTO에 각각 적는다. 공지에는 상속하는 요청 DTO가 없다. 제안은 없다(명시성과 중복 가운데 어느 쪽을 택할지의 문제이다).
- 가져오기 응답의 계산(유효 행 수 = 전체 - 오류가 있는 행의 수): DTO는 값만 담으므로 공통 static 메서드나 각 Service의 `toResponse`가 한다. 제안은 공통 static 메서드 하나이다(세 모듈이 같은 계산을 한다).

**D3. 가져오기의 행 검증과 사유 문장**

- 사실: 2.6의 5~7번. validate의 응답(200)과 commit의 오류(400)가 같은 행 오류를 다른 모양으로 응답한다. v2는 `Validator`를 주입받아 행을 검사하고 한국어 문장을 그대로 응답한다. NEW의 Service는 `Validator`도 `ErrorMessages`도 주입받을 수 없고 사유는 요청의 언어로 생성해야 한다. v2의 `MultipartBindingAdvice`는 `file` 자리에 문자열이 온 경우를 파일이 없는 것으로 처리한다(1.1).
- 선택지: 사유 문장은 (가) 메시지를 읽는 static 수단을 공통에 둔다 (나) Service는 행 오류를 필드, 값, 사유 코드로만 모으고 문장은 `common.web`의 한 곳에서 채운다 (다) 가져오기의 Service에 한해 `ErrorMessages`의 주입을 허용한다. 행의 검사는 (가) 본문에 직접 적는다 (나) 공통 static 메서드가 Bean Validation을 실행한다.
- 제안: 사유 문장은 (나), 행의 검사는 (가)이다. 행 오류를 `ApiException`의 위반 목록과 같은 타입으로 모으면 commit은 그 목록으로 예외를 던지고 validate는 같은 목록을 응답에 담는다. 문장을 채우는 곳이 예외 응답과 같은 곳(`ErrorMessages`)이 된다. 대가는 validate의 응답 DTO에 Service가 채우지 않는 필드(`reason`)가 생기고 그것을 채우는 장치가 `common.web`에 하나 필요하다는 점이다. `MultipartBindingAdvice`는 옮기지 않는다(문자열이 온 경우는 `COMMON_TYPE_MISMATCH`가 된다).

**D4. 새 사유 코드**

- 사실: 1.3. 명세의 사유 코드는 11개이고(API 101~110) v2가 문장으로 넘기던 사유 가운데 아홉 종류가 그 안에 없다(타입이 다른 두 필드의 순서, 목록 안의 중복, 없는 대상, 이미 사용 중인 값, 다른 값에 따라 정해지는 범위, 개수, 유형에 따른 필수, 지정할 수 없는 사용자, 파일). `error.COMMON_SIZE`의 문장은 최대 길이만 표현한다(`NEWR messages/common.properties:20`). enum에 없는 제약 애너테이션을 쓰면 명세에 없는 코드가 응답된다(`NEW common/web/GlobalExceptionHandler.java:136-143`).
- 선택지: (가) 종류마다 공통 사유 코드를 하나씩 추가한다 (나) 모듈의 오류 코드 enum에 사유 코드를 둔다 (다) 본문에서 검사하는 위반을 사유 코드 하나로 묶는다. 메시지가 코드마다 하나이므로(`error.{코드}`) 문장을 구분할 수 없다.
- 제안: (가). 기반 단계에서 목록을 한 번에 정해 `CommonErrorCode`와 메시지 파일에 추가하고 모듈 작업자는 그 목록의 코드만 쓴다. 쓸 수 있는 제약 애너테이션도 함께 정한다. `COMMON_SIZE`의 문장은 최소와 최대를 함께 표현하도록 수정한다(그 문장을 확인하는 기존 테스트가 있는지는 확인하지 않았다. 미확인). 명세에 없는 코드는 D25의 목록에 적는다.

### 10.2 보안, identity (D5~D9)

**D5. 인증만 요구하는 메서드의 표시**

- 사실: 3.4. `GET /auth/context`는 권한이 필요 없다(API 1612). 명세는 권한 선언이 "`@RequirePermission` 또는 공개" 가운데 하나라고 적고(API 121) CLAUDE.md는 모든 공개 메서드에 `@RequirePermission`을 붙인다고 적는다. 담당자로 지정할 수 있는 사용자인지 묻는 메서드도 호출하는 사용자에게 `user:read`가 없다(6.6의 ①).
- 선택지: (가) `security`에 인증만 요구하는 애너테이션을 둔다(`@PreAuthorize("isAuthenticated()")`의 메타 애너테이션). 이름을 정해야 한다. v2의 `@PublicApi`는 인증도 필요 없다는 뜻으로 읽힌다 (나) 표시 없이 둔다. HTTP 경로는 `SecurityConfig`가 인증을 요구하지만(`NEW security/SecurityConfig.java:45`) 선언이 누락된 메서드와 구분되지 않는다 (다) 모든 역할에 부여하는 권한 코드를 추가한다. 명세 6.3의 권한 목록(89개)과 달라진다.
- 제안: (가). 쓰는 곳은 내 정보 조회와 identity의 판단 메서드(`UserService.isAssignable(userId, roleCode)`. 이름은 identity 도시에의 제안이다)로 한정한다. 인증된 사용자라면 누구나 "그 사용자가 활성이고 그 역할을 갖는가"의 예, 아니오를 알 수 있게 된다.

**D6. 현재 사용자의 조회(`loadCurrentUser`)**

- 사실: `UserContextUtil.loadCurrentUser`가 null을 반환하므로 지금은 어떤 토큰으로도 인증되지 않는다(3.1). 구현하면 `USERS`, `USER_ROLE`, `ROLE`, `ROLE_PERMISSION`, `PERMISSION`을 읽어야 한다(V2 identity/service/UserDirectory.java:118-135. 없거나 활성이 아닌 사용자는 null이다). static 메서드는 매퍼를 주입받을 수 없다. 인증 전에 실행되므로 `@RequirePermission`도 D5의 표시도 붙일 수 없다. v2는 `security`가 identity의 `UserDirectory`를 주입받아 두 모듈이 서로 참조한다(6.1).
- 선택지: (가) `AuthContextLoader`(이미 빈이다)가 `security`의 전용 매퍼를 주입받아 직접 읽는다. `security`의 SQL이 identity의 테이블을 읽지만 identity의 코드를 참조하지 않으므로 순환이 없다. `UserContextUtil.loadCurrentUser`는 삭제한다 (나) identity의 Service에 인증용 조회 메서드를 두고 `AuthContextLoader`가 주입받는다. 그 메서드는 권한 선언이 없는 공개 메서드가 되고 `security`와 identity가 서로 참조한다.
- 제안: (가). CLAUDE.md의 "인증에 쓰는 사용자 정보의 조회(`loadCurrentUser`)는 `UserContextUtil`에 함께 둔다"와 "아직 구현하지 않은 것"의 첫 항목이 달라진다. 사용자 생성에 필요한 `PasswordEncoder`의 주입은 D23에서 정한다.

**D7. `QuestionType`, `SurveyQuestionType`, 문항 규칙의 자리**

- 사실: `QuestionType`(`MULTIPLE`, `SHORT`, `ESSAY`)은 course 3, development 6, learning 9개 파일이, `SurveyQuestionType`(`RATING`, `CHOICE`, `TEXT`)은 course 3, development 4, survey 5개 파일이 쓴다(1.1). 문항 규칙(`QuestionRules`)은 development와 learning이 쓴다. NEW에서 enum의 자리는 모듈의 `repository.dto`이고 `common`의 다섯 패키지에는 둘 곳이 없다.
- 선택지: (가) 의존의 가장 아래인 course에 둔다(enum은 `course.repository.dto`, 규칙 검사는 course의 static 클래스). development는 이미 course를 참조하고, learning과 survey가 course를 직접 참조하게 된다 (나) `common`에 하위 패키지를 추가한다. 공통에 업무 개념이 들어간다 (다) 모듈마다 같은 enum을 둔다. 복제할 때는 문자열로 넘기고 값이 늘면 세 곳을 수정한다.
- 제안: (가). 문항의 원본은 과정의 표준 구성이고 개발과 차수의 문항은 그것과 같은 모양의 복제이다(SYS 189, 199). 선택지 JSON의 읽기는 `JsonUtil`에 추가한다(1.4의 ③).

**D8. 로그인 API**

- 사실: 로그인은 명세의 범위 밖이다(API 116, 1629). v2에는 `POST /auth/login`이 있고 SMOKE가 그것으로 토큰을 받는다(87~99). NEW에는 코드가 없고 `SecurityConfig:44`의 permitAll, `OpenApiConfig:54-55`의 설명, 호출하는 곳이 없는 `JwtService.issue`가 남아 있다. 로그인이 없으면 실행한 서버의 API를 호출할 토큰을 받을 수 없다. 테스트는 인증을 직접 넣으므로 영향이 없다(3.5).
- 선택지: (가) 옮기지 않는다 (나) 개발용으로 옮긴다. 로그인은 인증 전에 실행되므로 `@RequirePermission`도 D5의 표시도 붙일 수 없는 공개 메서드가 된다.
- 제안은 없다. 독자가 서버를 실행해 API를 호출해 볼 수 있어야 하는지에 달려 있다. (가)이면 남은 것 셋을 그대로 둘지도 정한다(D24).

**D9. 시드**

- 사실: 4절. NEW에는 설정만 있고 코드가 없다. v2의 시드는 `ROLE`이 비어 있으면 실행되고 기본값이 켜짐이며 `postgres` 프로파일에서도 꺼지지 않는다. 명세와는 권한 1개, 역할 3개의 부여 권한이 다르다(4.2). 시작 시점에는 현재 사용자가 없어 `@RequirePermission`이 붙은 Service를 부를 수 없다(4.4).
- 정할 것: ① 옮길지 ② 클래스의 자리(Service가 아니므로 주입 규칙에 자리가 없다) ③ 실행 조건과 기본값, 테스트에서 끄는 방법 ④ 권한 목록을 모듈의 `{Entity}Permissions` 상수에서 모을지 따로 적을지 ⑤ 자기 모듈의 매퍼로 직접 넣을지 시스템 주체로 Service를 부를지 ⑥ 코드가 아니라 SQL 스크립트로 넣을지.
- 제안: 옮긴다. 클래스는 identity에 두고 자기 모듈의 매퍼로 직접 넣는다. `app.seed.enabled`의 기본값을 false로 변경하고 로컬 실행에서만 켠다(전체 컨텍스트를 띄우는 테스트가 영향을 받지 않고, 테스트는 공지의 E2E처럼 필요한 행을 직접 넣는다). 권한과 역할별 권한은 v2의 목록을 복사하지 않고 명세 6.3, 6.4의 표를 기준으로 다시 작성한다. 기본값을 변경하면 서버를 실행하기만 해서는 계정이 생성되지 않으므로 실행 방법의 안내가 함께 필요하다.

### 10.3 시스템 처리 (D10, D11)

**D10. 시스템 주체**

- 사실: 5.1, 5.4. 명세는 `SYSTEM` 주체로 명시해서 실행한다고 적는다(API 1761). NEW의 `@RequirePermission`은 `hasAuthority`이고 `UserContextUtil`은 `CurrentUser`가 아닌 주체에 401을 반환한다.
- 정할 것: ① 주체의 표현과 실행 수단 ② 시스템 주체의 권한(5.5의 (가) 시스템 전용 권한 하나, (나) 전체 권한, (다) 둘 다) ③ 시스템만 부르는 공개 메서드의 선언 ④ `actor`의 기록 ⑤ 대기자 승급(명세 7.4)도 시스템 주체로 실행할지.
- 제안: ① `security`의 static 클래스(오케스트레이션 메모의 이름은 `SystemContextUtil.runAsSystem`)가 `SecurityContextHolder`의 인증을 시스템 주체로 교체해 실행하고 복원한다 ② (가) ③ `@RequirePermission(시스템 권한 상수)`. "모든 공개 메서드에 권한 선언"이 그대로 유지되고 시스템 처리의 입구가 상수 하나로 검색된다 ④ 기록하지 않는다. 네 처리가 쓰는 테이블에 실행 주체의 컬럼이 없고 감사 로그 테이블도 없다(5.3의 3, D18) ⑤ 실행하지 않는다. 승급은 사용자의 요청과 같은 Service의 private 메서드이고 다른 권한이 필요하지 않다(5.4의 11). 명세가 승급을 시스템 처리에 넣은 것과 표현이 달라지므로 D25에 적는다.
- 주의: 시스템 주체의 `CurrentUser`에는 ID가 필요하다. `USERS`에 없는 값이면 사용자 ID 컬럼(`GRADED_BY` 등)에 저장하는 코드를 시스템 처리의 경로가 지나지 않아야 한다(5.4의 3). (가)를 택하면 시스템 처리의 경로가 일반 메서드(`ClassService.isOperator` 등)를 부를 때 403이 된다.

**D11. 배치(Job)**

- 사실: 5.4의 6, 8, 9, 10. v2의 Job은 `classes.service`, `learning.service`에 있고 하나는 매퍼를 직접 주입받는다(5.2).
- 정할 것: ① Job 클래스의 자리와 주입받는 것 ② cron과 "오늘"의 시간대 ③ 주기 값을 설정으로 둘지 ④ 전체 컨텍스트를 띄우는 테스트에서 스케줄을 끄는 방법 ⑤ 시험 만료의 트랜잭션 단위.
- 제안: ① 모듈에 `batch` 패키지를 두고(Controller의 `rest`와 같은 진입의 층) Job은 Service만 주입받아 시스템 주체로 부른다 ② `app.default-time-zone`을 쓴다(cron의 `zone`, 그 시간대의 오늘) ③ v2의 값(매일 0시 10분, 60초)을 상수로 둔다 ④ Job 빈에 조건을 붙여 테스트 설정에서 끈다. Job이 부르는 로직은 Service 테스트가 확인하고 스케줄 자체는 테스트하지 않는다(스프링의 기본 동작이다) ⑤ Job이 만료된 응시의 ID 목록을 조회하고 건마다 Service를 호출해 건별 트랜잭션으로 처리한다(v2와 같다).

### 10.4 모듈 사이 (D12~D16)

**D12. 차수 개설 때의 과제, 시험, 설문 복제**

- 사실: 차수 개설은 한 트랜잭션에서 복제하고(API 664~665) 응답에 복제 건수 `copied`를 담는다(API 657). 개설하는 `COURSE_MANAGER`에게는 `assignment:create`, `exam:create`, `survey:create`가 없다(6.6의 ②). classes는 learning, survey를 참조하지 않는다(의존 방향). NEW의 주입 규칙에는 확장점의 목록 주입도 이벤트 발행기도 없다. 명세는 "이벤트 핸들러와 배치는 항상 `SYSTEM` 주체로 실행한다"와 "허용 대상은 네 가지로 한정한다"를 함께 적고(API 1761) 복제는 그 네 가지에 없다.
- 선택지: (가) 스프링 이벤트(동기, 같은 트랜잭션). classes가 차수 개설 이벤트를 발행하고 learning, survey의 핸들러가 자기 모듈의 Service를 불러 복제한다. 건수는 저장한 뒤 SQL로 센다(표시용 값이다) (나) v2의 확장점(`CurriculumCopier`의 목록 주입). 주입 규칙의 예외가 된다 (다) 복제를 classes의 SQL(`INSERT ... SELECT`)로 한다. classes의 매퍼가 다른 모듈의 테이블에 쓴다 (라) 차시만 개설의 트랜잭션에서 복제하고 과제, 시험, 설문은 별도 요청으로 복제한다. 명세의 "한 트랜잭션"과 달라진다.
- (가)의 실행 주체: ① 사용자 그대로 실행하고 복제 메서드의 권한을 유스케이스의 권한 `class:create`로 선언한다. "권한은 유스케이스 단위"(API 117)와 일치하지만 "이벤트 핸들러는 항상 `SYSTEM`"과 어긋난다 ② 시스템 주체로 실행한다. "허용 대상은 네 가지"와 어긋난다. 어느 쪽이든 명세의 문장 하나와 어긋나므로 D25에 적어야 한다.
- 제안: (가)의 ①. 시스템 처리의 범위를 넓히지 않고, learning의 Service 메서드에 `ClassPermissions.CREATE`를 선언해 "차수 개설의 일부"임을 드러낸다. 핸들러는 Service만 주입받는 얇은 클래스로 두고 자리(가칭 `{모듈}.event`)를 정한다. 이벤트 클래스는 classes에 둔다. 이벤트는 호출의 흐름이 코드에서 이어지지 않는다는 대가가 있다(개설 메서드만 읽어서는 복제가 일어나는지 알 수 없다).
- 테스트: Service 테스트는 다른 모듈을 띄우지 않으므로 classes의 테스트는 이벤트가 발행되는지만, learning과 survey의 테스트는 복제 메서드만 확인한다. 개설부터 복제까지는 E2E가 확인한다(7.3).

**D13. 수료 판정의 자리**

- 사실: 조건 넷이 진도(classes), 과제와 시험(learning), 설문(survey)에 걸쳐 있고 결과는 수강 건(classes)의 상태 변경이다. 시작하는 곳은 일곱이다(5.2). 채점하는 강사에게는 설문의 권한이 없고 수료로 변경하는 권한 코드가 없어 시스템 주체로 실행해야 한다(6.6의 ③, API 124의 ⑦). 수강 응답의 학습 현황(API 805)은 판정과 같은 조건을 건수로 표시한다. v2는 판정과 현황에 같은 `CompletionCondition`을 썼다(V2 classes/service/CompletionService.java:35-67).
- 선택지: (가) 최상위에 `completion` 모듈을 두고 이벤트로 시작한다. 학습 활동이 이벤트를 발행하고 핸들러가 시스템 주체로 각 모듈 Service의 판단 메서드를 불러 조건을 확인한 뒤 수강의 Service에 수료 처리를 시킨다. "판단은 그 모듈의 Service에 묻는다"와 일치한다. 새 모듈, 이벤트, 모듈마다 시스템 전용 판단 메서드가 필요하다. 현황(SQL, D16)과 판정(Service)이 같은 조건을 두 번 구현한다 (나) classes에 두고 조건을 SQL로 읽는다. learning, survey의 Service가 의존 방향대로 수강의 Service를 직접 부른다(시스템 주체로 감싼다). 이벤트와 새 모듈이 필요 없고 현황과 판정이 같은 SQL 조각을 쓸 수 있다. classes의 매퍼가 `ASSIGNMENT`, `SUBMISSION`, `EXAM`, `EXAM_ATTEMPT`, `SURVEY`, `SURVEY_RESPONSE`를 판단용으로 읽는다. CLAUDE.md의 "조인으로 읽는 것은 표시용 값뿐"과 어긋나고 의존 방향의 반대쪽 테이블을 읽는다 (다) v2의 확장점.
- 제안: (나). 현황과 판정이 어긋나지 않는 것과 호출이 코드에서 이어지는 것을 더 무겁게 보았다. SQL이 다른 모듈의 테이블로 판단하는 선례는 게시된 공지에 있다(6.5). 오케스트레이션 메모의 잠정안은 (가)이다(ORCHESTRATION.md 44~47줄). 어느 쪽이든 CLAUDE.md의 규칙 하나를 넓혀야 한다((가)는 주입 규칙에 이벤트 발행기, (나)는 SQL로 읽는 범위).
- (나)를 택하면: 수료 처리 메서드는 수강의 Service에 시스템 권한으로 선언한다. 진도 저장은 같은 모듈의 다른 Service에서 시작되므로 같은 모듈의 Service를 주입받을 수 있는지가 함께 정해져야 한다(D23).

**D14. 판단에 쓰는 수강 건의 값을 얻는 방법**

- 사실: learning과 survey의 학습자 API는 `enrollmentId`를 받아 본인의 수강 건인지(아니면 404), `ENROLLED`인지(아니면 400 `ENROLLMENT_NOT_ENROLLED`), 그 수강 건의 차수가 대상의 차수와 같은지를 확인한다(V2 classes/service/ClassAccess.java:116-131, SMOKE 843~844, 855). 목록 API는 학습자이면 그 차수의 학습 중인 수강 건을 찾아 본인의 제출, 응시, 응답을 함께 반환한다(수강 건의 ID가 필요하다). 강사와 운영자의 조회는 제출물이나 응시의 수강 건에서 차수를 알아낸 뒤 담당인지 확인한다(V2 learning/service/SubmissionService.java:224-228). 다른 모듈의 Service는 응답 DTO를 반환하고 그 Service의 접근 확인이 적용된다(6.5).
- 선택지: (가) 판단 메서드만 둔다(`isOwner(enrollmentId, userId)`, `isEnrolled(enrollmentId)` 등. 이름은 learning 도시에의 제안이다). 값이 필요한 곳(학습 중인 수강 건의 ID, 수강 건의 차수)은 자기 모듈의 조회 SQL이 `ENROLLMENT`를 조인해 읽는다 (나) 수강의 조회 메서드를 불러 응답 DTO에서 소유자, 차수, 상태를 읽는다. 그 메서드의 접근 확인이 함께 적용되어 범위 밖이면 호출받는 쪽의 404가 된다 (다) 판단까지 SQL로 한다(게시된 공지의 `selectVisible` 방식). 404와 400 `ENROLLMENT_NOT_ENROLLED`를 SQL 하나로는 구분할 수 없다.
- `ENROLLMENT_NOT_ENROLLED`의 생성: 오류 코드는 수강 영역의 enum에 있다. learning, survey의 Service 본문이 classes의 `EnrollmentExceptions`(static)를 불러 던질지, 자기 모듈의 `{Entity}Exceptions`가 수강 영역의 오류 코드를 참조해 생성할지 정한다. CLAUDE.md는 "오류 코드와 `details`의 이름은 `{Entity}Exceptions`만 안다"고 적는다.
- 제안: (가)와 classes의 `EnrollmentExceptions`를 부르는 방식이다. 판단 메서드의 수(소유, 수강 중, 차수 일치)만큼 조회가 늘어나므로 하나의 판단 메서드로 묶을지도 정한다.

**D15. 날짜를 일시로 변환할 때의 시간대**

- 사실: 차수 개설의 복제가 과제, 시험, 설문의 기본 일정을 차수의 날짜에서 계산한다(API 666). 수강 만료는 `CLASS.end_date < CURRENT_DATE`이다(API 1769). 명세는 어느 시간대의 날짜인지 적지 않았다. v2는 `Asia/Seoul`을 상수로 쓴다(8.3). NEW의 `RequestContextUtil.getTimeZone()`은 요청 안에서는 `X-Time-Zone`의 값을, 요청 밖에서는 기본 시간대를 반환한다(`NEW common/web/RequestContextUtil.java:18-26`).
- 선택지: (가) 저장되는 값을 정하는 변환은 서버의 기본 시간대(`app.default-time-zone`)로 한다 (나) 요청의 시간대로 한다. 같은 차수를 다른 시간대의 화면에서 개설하면 일정이 달라진다.
- 제안: (가). 조회 기간처럼 화면의 조건을 해석하는 변환만 요청의 시간대를 쓴다. 요청 안에서 기본 시간대만 읽는 수단이 `RequestContextUtil`에 없으므로 추가해야 한다(스프링에 그 값을 읽는 공개 메서드가 있는지는 확인하지 않았다. 미확인).

**D16. 수강 응답의 학습 현황**

- 사실: 6.6의 ④. `completedLessons/totalLessons`, `assignmentDone/Total`, `examPassed/Total`, `surveyDone/Total`(필수 항목 기준, API 805)은 learning, survey의 데이터이고 조회하는 강사와 과정 총괄 관리자에게 설문의 권한이 없다. v2는 수강 건마다 조건을 실행했다(V2 classes/service/EnrollmentService.java:274).
- 선택지: (가) 수강의 조회 SQL이 서브쿼리로 읽는다(표시용 값) (나) 응답에서 빼고 화면이 모듈마다 따로 조회한다. 명세와 달라진다.
- 제안: (가). 목록과 단건이 같은 SQL 조각을 쓰고 D13의 (나)를 택하면 판정도 같은 조각을 쓴다.

### 10.5 명세의 요구 가운데 구현 여부를 정해야 하는 것 (D17~D19)

**D17. 권한 선언 누락의 검사**

- 사실: 명세는 선언이 누락되면 아키텍처 테스트(ArchUnit)가 실패해야 한다고 적는다(API 121, 124의 ⑧). CLAUDE.md는 "규칙 준수는 테스트하지 않는다. 나중에 별도의 수단으로 검증한다"고 적는다. `build.gradle`에 ArchUnit이 없다. 이식하면 Service의 공개 메서드가 백 개를 넘는다(API 수는 공지를 빼고 약 112개이다, ORCHESTRATION.md 22줄).
- 선택지: (가) 이번에 테스트로 추가한다 (나) 추가하지 않고 차이로 기록한다 (다) 저장소에 넣지 않는 검사(스크립트)로 이식 중에만 확인한다.
- 제안: (다). 여러 작업자가 나누어 작성하므로 누락을 기계적으로 확인하는 수단은 필요하고, 저장소에 테스트로 둘지는 사용자의 기준(CLAUDE.md)에 따른다.

**D18. 감사 로그, 캐시 무효화, 알림**

- 사실: 명세가 요구한다(감사 로그 API 144, 1633, 1761. 캐시 무효화 API 539, 684, 1469, 1487, 1496, 1506, 1524, 1633. 알림 API 821, 845). v2는 모두 생략했고(9.3) NEW의 공지도 구현하지 않았다. 감사 로그 테이블이 스키마에 없고 캐시 자체가 없다.
- 선택지: (가) 구현하지 않고 차이로 기록한다 (나) 자리만 주석으로 표시한다 (다) 구현한다. 감사 로그는 테이블을 추가해야 하고 엔티티 정의서에 없다.
- 제안: (가). 캐시가 없으므로 무효화할 대상이 없다. CLAUDE.md는 "이벤트 발송은 자리만 표시해 두었다"고 적지만 NEW의 main에는 그 표시가 없으므로(9.3) 주석을 둘지의 기준을 공지에서 얻을 수 없다.

**D19. 전체 범위 역할이 없는 차수를 지정할 때의 응답**

- 사실: `canCreate`가 전체 범위이면 차수를 확인하지 않아 없는 차수에 작성하면 외래키 오류(400 `COMMON_CONSTRAINT_VIOLATION`)가 된다(CLAUDE.md "아직 구현하지 않은 것"). v2는 404이다(SMOKE 731). 같은 모양이 설문 등록(dossier-survey.md 요약 5), 과제와 시험 등록(dossier-learning-a.md 1541줄)에도 생긴다. `NOTICE_MANAGER`, `SURVEY_MANAGER`에게는 `class:read`가 없어 차수의 Service에 존재를 물을 수 없다(6.6의 ⑤).
- 선택지: (가) 그대로 둔다(400) (나) 차수의 존재를 묻는 판단 메서드를 두고 D5의 표시로 선언한다. 인증된 사용자라면 누구나 차수 ID의 존재를 알 수 있게 된다 (다) 작성하는 SQL이 차수의 존재를 조건으로 넣어 0행이면 404를 반환한다.
- 제안은 없다. 모듈마다 다르게 하지 않고 한 가지로 정해야 한다(cookbook.md의 Q19와 같은 항목이다).

### 10.6 테스트, 문서, 진행 (D20~D26)

**D20. API 문서의 태그**

- 사실: 태그의 이름과 설명은 `OpenApiConfig`에 모여 있고(`NEW common/web/OpenApiConfig.java:34-52, 61, 63`) 머리말에 접두어의 설명이 있다(24). `NoticeApiDocsTest`는 문서의 태그가 정확히 "게시된 공지", "공지 관리" 둘인지 확인한다(`NEWT notice/rest/NoticeApiDocsTest.java:111`, `containsInAnyOrder`). 태그를 하나라도 추가하면 이 테스트가 실패한다.
- 선택지: (가) 기반 단계에서 모든 모듈의 태그를 한 번에 추가하고 그 테스트의 기대를 수정한다 (나) 문서를 모듈별 그룹으로 나눈다. 테스트가 읽는 경로(`/v3/api-docs`)가 달라진다 (다) 태그의 설명을 Controller의 `@Tag`에 두고 `OpenApiConfig`는 수정하지 않는다. 그 테스트는 여전히 실패한다.
- 제안: (가). 태그의 이름은 명세의 영역 구분을 따라 한 번에 정한다. 공지의 테스트를 수정하게 되므로 D24와 함께 정한다.

**D21. E2E의 준비 데이터와 여러 모듈에 걸친 E2E의 자리**

- 사실: 공지의 E2E는 외래키를 켜고 `JdbcTemplate`으로 다른 모듈의 행을 직접 넣는다(7.3). 상위 모듈일수록 준비할 행이 많다(수료 판정은 사용자, 과정, 차수, 차시, 수강, 진도, 과제, 제출, 시험, 응시, 설문이 필요하다). 차수 개설의 복제와 수료 판정은 여러 모듈의 Service가 함께 떠야 확인된다.
- 선택지: (가) 테스트마다 직접 넣는다 (나) 테스트 공용의 준비 도우미를 둔다 (다) 다른 모듈의 API를 호출해 준비한다. 테스트가 다른 모듈의 기능에 의존하게 된다(CLAUDE.md "테스트 클래스는 자기 기능만 확인한다").
- 제안: (나). 여러 모듈에 걸친 E2E는 그 처리를 시작하는 모듈에 둔다(복제는 classes, 수료 판정은 D13에서 정한 모듈).

**D22. 과제의 파일 업로드**

- 사실: 2.5. v2의 `FileStorage`는 `app.upload-dir`을 읽는 빈이다. 명세는 MIME 검사를 요구하고(API 123) v2는 하지 않는다. 내려받는 API는 명세에 없다. 트랜잭션이 롤백되어도 저장한 파일은 남는다.
- 정할 것: ① 저장 클래스의 자리와 주입(D23) ② MIME 검사를 구현할지 ③ 테스트에서의 저장 경로.
- 제안: ① learning의 빈으로 두고 주입을 허용한다(설정 값을 읽어야 하므로 static으로 둘 수 없다) ② 요청에 담긴 `Content-Type`과 확장자가 일치하는지만 확인한다 ③ 테스트는 임시 폴더를 설정으로 준다.

**D23. Service가 주입받을 수 있는 것**

- 사실: 지금의 규칙은 자기 모듈의 매퍼, 다른 모듈의 Service, 자기 모듈의 `{Entity}AccessChecker`뿐이다. 이식에서 주입이 필요해지는 후보는 이벤트 발행기(D12, D13의 (가)), `PasswordEncoder`(D6), 파일 저장(D22), 같은 모듈의 다른 Service(D13의 (나)), `Validator`와 `ErrorMessages`(D3)이다.
- 선택지: 후보마다 (가) 예외로 허용한다 (나) static으로 대체한다 (다) 필요하지 않게 설계한다.
- 제안: 이벤트 발행기, `PasswordEncoder`, 파일 저장은 허용한다(스프링 또는 설정이 생성하는 빈이라 static으로 대체하면 시작할 때 값을 넣어 두는 장치가 필요하다). `Validator`와 `ErrorMessages`는 허용하지 않는다(D3). 같은 모듈의 다른 Service는 자기 모듈의 매퍼로 대체할 수 있는지를 먼저 확인하고, 대체하면 같은 로직이 두 Service에 생기는 곳에서만 허용한다. 허용한 것은 CLAUDE.md "보조 클래스"의 목록에 추가해야 한다.

**D24. 공용 파일의 수정과 복제한 원본의 수정 범위**

- 사실: 8.5의 파일들은 여러 모듈의 작업자가 함께 수정하게 된다. 그 가운데 일부는 복제한 공지, 공통, 보안의 코드와 테스트이다(`NoticeApiDocsTest`, `OpenApiConfig`, `GlobalExceptionHandler`, `ApiException`, `SecurityConfig`, `UserContextUtil`, `ClassService`, `ClassMapper.xml`). 오케스트레이션 메모는 복제한 코드를 사용자의 기준으로 삼는다(ORCHESTRATION.md 58줄).
- 정할 것: ① 원본 가운데 수정해도 되는 파일의 목록 ② 수정하는 주체와 시점 ③ 모듈이 서로 요구하는 판단 메서드의 시그니처를 누가 먼저 확정하는지.
- 제안: 기반 단계가 8.5의 파일을 한 번에 수정하고 그 뒤의 모듈 작업은 자기 모듈의 파일과 메시지 파일, `spring.messages.basename`만 수정한다. 다른 모듈에 요구하는 판단 메서드(6.7)는 설계 문서에 시그니처로 먼저 적는다.

**D25. 명세와 달라지는 곳의 기록**

- 사실: DOCS는 이 작업에서 수정할 수 없다(RULES.md). CLAUDE.md는 "API의 요청, 응답, 오류 코드를 변경하면 정의서도 함께 수정한다"고 적는다. 이식하면 명세와 달라지거나 명세가 정하지 않은 것을 정하게 되는 곳이 생긴다: 새 사유 코드(D4), 형식(D1), 시스템 처리의 범위와 표현(D10, D12), 감사 로그와 캐시와 알림(D18), 선언 누락의 검사(D17), 상한 초과와 commit 오류 행의 필드 표기(2.4), 인증만 요구하는 판단 메서드(D5), "Controller는 … 입력 검증"(API 117)과 Service의 검증, 검사 면제 경로를 두지 않는다는 문장(API 119)과 시스템 전용 메서드.
- 정할 것: 차이의 목록을 어디에 남기고 누가 명세에 반영하는지.
- 제안: 설계 문서(PORTING-GUIDE.md)에 "명세와의 차이" 절을 두고 모듈 작업자가 항목을 추가한다. 명세의 수정은 사용자에게 목록으로 넘긴다.

**D26. 공지 이력의 설명이 두 문서에서 다르다**

- 사실: 시스템 설계서는 공지 이력을 "공지의 생성, 수정, 상태 변경 이력"이라고 적고(SYS 119) API 정의서와 코드는 수정, 게시, 보관만 남긴다(API 1514, CLAUDE.md "변경 이력").
- 이식에는 영향이 없다(공지는 이미 구현되어 있다). DOCS의 수정은 이 작업의 범위 밖이므로 사용자에게 알릴 항목이다.

### 10.7 확인하지 못한 것과 임의로 정한 것

확인하지 못한 것:

- 이 분석은 코드와 문서를 읽기만 했다. gradle과 v2의 서버, `smoke.py`를 실행하지 않았다. SMOKE의 기대는 스크립트의 문장으로 확인한 것이다.
- 6.6의 통과 여부는 명세 6.4의 표와 호출 관계를 대조한 판단이고 실행으로 확인하지 않았다.
- 목록의 원소에 붙인 제약의 필드 경로(1.3), springdoc이 `MultipartFile` 필드를 가진 요청 객체를 문서에 표현하는 방식(2.6의 10번), 제출물 응답에 파일 경로가 포함되는 방식(2.5), xlsx 라이브러리의 선택(D1), `COMMON_SIZE`의 문장을 확인하는 기존 테스트의 유무(D4), 기본 시간대만 읽는 수단(D15).
- v2의 역할별 권한 수는 세지 않았다. 4.2의 개수는 명세의 표에서 센 것이고 v2와의 차이는 코드별 대조로 확인했다.
- 다른 도시에(classes, course, development, identity, learning-a, learning-b, survey)와 cookbook.md는 필요한 곳만 검색해 읽었다. 그 문서들의 결정 항목과 이 문서의 D 번호를 서로 대조하지 않았다.

임의로 정한 것:

- 10절의 "제안"과 5.5, 6.7, 7.3의 내용은 내 판단이다. 6.7의 메서드 이름은 모듈 도시에의 제안을 따랐다.
- D13의 제안((나))은 오케스트레이션 메모의 잠정안((가))과 다르다.
- 6.2의 "유형"(판단, 값, 표시, 지시, 확장점)은 과제가 준 목적 구분(판단, 표시용 값, 생성과 변경의 지시, 확장점 구현)에 "값"(판단이나 처리에 쓰려고 읽는 값)을 하나 더한 것이다.
