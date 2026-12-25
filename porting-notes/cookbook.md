# 작성 예시집: 공지 모듈은 실제로 어떻게 작성되어 있는가

2026-12-25 작성. 분석만 했다. NEW, BASIC, V2, DOCS의 파일은 수정하지 않았고 gradle도 실행하지 않았다.

이 문서는 CLAUDE.md의 규칙을 다시 적지 않는다. 규칙에 적혀 있지 않지만 공지 모듈의 코드와 테스트에서 일관되게 지켜지는 모양을 적는다. 새 모듈을 작성할 때는 CLAUDE.md, 이 문서, 공지의 실제 파일 순서로 확인한다. 이 문서와 실제 파일이 다르면 실제 파일이 기준이다.

## 표기

- `NEW:` = `D:\50_dev\52_repos_npb\261215_example\basic-modern-onetime-peek\src\main\java\com\example\lms\`
- `NEWRES:` = `D:\50_dev\52_repos_npb\261215_example\basic-modern-onetime-peek\src\main\resources\`
- `NEWTEST:` = `D:\50_dev\52_repos_npb\261215_example\basic-modern-onetime-peek\src\test\java\com\example\lms\`
- `V2:` = `D:\50_dev\52_repos_npb\261215_example\lms-api-v2\src\main\java\com\example\lms\`, `V2XML:` = `D:\50_dev\52_repos_npb\261215_example\lms-api-v2\src\main\resources\mapper\`
- `API:` = `D:\11_집필\261213_예제기능설계\04. API 정의서.md`
- 위치는 `파일:줄`로 적는다. NEW의 줄 번호는 커밋 `86a51a9`(lms-api-basic `5a6436f`의 복제) 기준이다. 2026-12-25 11:51에 NEW의 작업 폴더가 그 커밋과 같음을 확인했다.
- "규칙"은 CLAUDE.md에 있는 것, "관례"는 CLAUDE.md에 없지만 코드에서 지켜지는 것, "어긋남"은 규칙이나 관례와 코드가 다른 곳이다.
- `Q1`~`Q26`은 6절의 결정 항목 번호이다.

## 요약

1. 모듈 하나는 `common`(오류 코드 enum, 예외 생성, 권한 상수), `rest`, `service`(+ `dto`), `repository`(+ `dto`)의 자바 파일과 `mapper/{모듈}/*.xml`, `messages/{영역}[_en].properties`로 이루어진다. 공지는 자바 28개, XML 2개, 메시지 2개, 테스트 클래스 8개이다.
2. 요청 DTO는 두 가지 모양이다. 본문은 `@Data @NoArgsConstructor (@Ordered) @Schema`이고 필드마다 "검증 → `@Schema`" 순서이다. 쿼리는 `@Getter @Setter (@Ordered)`이고 필드마다 "`@Parameter` → 검증" 순서이다. page, size, sort 필드는 모든 검색 요청에서 글자까지 같다(1.12, 1.13).
3. Service의 공개 메서드는 `@RequirePermission`(조회는 다음 줄에 `@Transactional(readOnly = true)`), `@NotNull` ID와 `@Valid` 요청, 고정된 문구의 단계 주석으로 이루어진 같은 모양이다(1.2).
4. 엔티티의 id, 생성 일시, 수정 일시, 기본 상태는 필드 초기화로 `new`하는 순간 정해지고 INSERT는 모든 컬럼을 적는다. 그래서 저장한 객체로 바로 응답을 생성한다. 조회할 때 SELECT에서 컬럼이 빠지면 null이 아니라 이 기본값이 남는다(1.9, 3.5).
5. 매퍼 XML은 `resultType`(전체 클래스 이름), 한 글자 대문자 별칭, 목록과 건수가 함께 쓰는 `<sql>` 조건, `<bind>` 검색어, `<choose>` 정렬 뒤의 `, {별칭}.ID DESC`, `LIMIT #{page.size} OFFSET #{page.offset}`로 이루어진다(1.8).
6. HTTP 상태는 오류 코드 enum이 아니라 `ApiException`이 갖는다. 오류 코드는 상수 이름만 있는 enum이고 메시지는 `error.{코드}` 키로 메시지 파일에 있다. Service는 `{Entity}Exceptions`만 부른다(1.4, 3.1).
7. 검증 사유 코드는 애너테이션 이름에서 정해진다(`@NotBlank` → `COMMON_NOT_BLANK`). `CommonErrorCode`에 없는 제약(`@Email`, `@Pattern`, `@Positive`, `@DecimalMin` 등)을 쓰면 설계 문서에 없는 사유 코드가 응답에 포함된다(3.3).
8. 목록의 조회 범위는 SQL의 서브쿼리가 다른 모듈의 테이블을 직접 읽어 한정하고, 단건의 판단만 `{Entity}AccessChecker`가 다른 모듈의 Service에 묻는다. 다른 모듈의 Service를 호출하면 그 권한 확인이 현재 사용자에게 적용되므로 판단 순서가 중요하다(1.3).
9. 새 모듈이 손대야 하는 공통 파일은 `application.yml`의 `spring.messages.basename`, `OpenApiConfig`(태그 상수, 태그 설명, 접두어 목록), 메시지 파일 두 개이다. `OpenApiConfig`에 태그를 추가하면 `NoticeApiDocsTest`의 111줄 단언이 실패한다. basename의 누락은 `ErrorCodeTest`가 잡지 못한다(3.7).
10. 테스트는 묶음마다 설정이 다르다. Service 테스트는 `@SpringJUnitConfig({ServiceTestConfig.class, ...})`와 `@MockitoBean` 매퍼, 매퍼 테스트는 `@MybatisTest`와 외래키 끔, E2E는 `@SpringBootTest`와 외래키 켬이다. H2 DB 이름은 클래스마다 다르다(4절).
11. Service 테스트는 유스케이스마다 `@Nested`이고 묶음마다 같은 종류의 테스트가 있다(정상, 담당 범위, 범위 밖 404, 권한 없음 403, 입력 오류, 상태 규칙, 조회한 뒤 상태 변경, 이력). `NoticeServiceTest`는 8묶음 66개이다(4.1).
12. v2에서 옮기는 변환은 대부분 기계적이다(2절). `Optional` → null과 `find~OrThrow`, `findBy~` → `select~`, `Notice`·`~Row` → `~Entity`, `NoticeSearch` → `NoticeQueryCriteria`(`page` 포함), `Access`·`ClassAccess` → `{Entity}AccessChecker`와 다른 모듈 Service의 판단 메서드, 문장을 넘기는 `ApiException` → `{Entity}Exceptions`.
13. basic에 없는 기반이 있다. 파일 추출과 가져오기, 멀티파트, 권한 선언 없이 인증만 요구하는 메서드, 시스템 처리의 실행 주체, 캐시 무효화와 감사 로그이다. 규칙과 코드가 어긋난 곳과 함께 6절에 결정 항목으로 적었다.

---

## 1. 파일 종류별 모양

### 1.0 모든 파일에 공통인 것

| 항목 | 모양 | 근거 |
|---|---|---|
| 인코딩과 줄바꿈 | UTF-8(BOM 없음), LF, 파일 끝에 줄바꿈 | NEW의 java, xml, properties, yml, sql 전체를 확인했다. 예외가 없다 |
| 들여쓰기 | 공백 4칸이고 탭은 없다. 이어지는 줄은 8칸을 더 들인다 | `NEW:notice/rest/NoticeController.java:54-55, 81-82`. `build.gradle`만 탭이다 |
| 줄 길이 | 코드와 Javadoc은 120자에서 줄바꿈한다(main 3,495줄 가운데 120자를 초과하는 줄은 31줄이고, 설명 문자열을 빼면 최대 131자이다). `@Operation`, `@Schema`, `@Parameter`의 설명 문자열은 길어도 줄바꿈하지 않는다 | `NEW:notice/service/dto/NoticeCreateRequest.java:48`, `NoticeController.java:77` |
| import | `java.*` → `org.*` → `com.*` → 그 밖(`io.*`, `jakarta.*`, `lombok.*`, `tools.*`)의 네 묶음이다. 묶음 사이에 빈 줄을 두고 묶음 안은 알파벳순이다. 와일드카드는 없다. static import는 맨 위에 두고 테스트에서만 쓴다 | `NEW:notice/service/NoticeService.java:3-35`, `NEWTEST:notice/service/NoticeServiceTest.java:3-66` |
| Lombok | 주입은 `@RequiredArgsConstructor`와 `private final` 필드로 한다. `@Builder`, `@Slf4j`는 쓰지 않는다. record는 `ApiException.FieldViolation` 하나뿐이다 | 전체 검색 결과 |
| 지역 변수 | 타입을 적는다. `var`는 쓰지 않는다. `Optional`도 main 코드에 없다 | 전체 검색 결과 |
| 단계 주석 | `//1. 조회 및 접근 제어`처럼 번호 뒤에 마침표와 공백을 둔다. 하위 단계는 `//3.1 이력 저장`처럼 마침표가 없다. 문구는 명사형이다 | `NoticeService.java:126-152` |
| 구분 주석 | `// ---------- 이름 ----------` | `NEW:notice/repository/NoticeMapper.java:36`, `NEW:security/UserContextUtil.java:34`, 매퍼 테스트 |
| 클래스 Javadoc | 값만 나열한 enum과 `NoticeSort`를 빼면 모든 클래스에 있다. "무엇이다. 무엇을 한다. 이웃한 일은 `{@link 다른 클래스}`가 맡는다"의 순서이다 | `NoticeService.java:37-41`, `NEW:notice/service/PublishedNoticeService.java:29-33` |
| 메서드 Javadoc | 규칙이나 이유가 있을 때만 한 줄(`/** ... */`)로 적는다. 이름만으로 알 수 있는 메서드(`search`, `get`, `publish`)에는 없다 | `NoticeService.java:92, 123, 168, 222` |
| 말투 | "~다."로 끝나는 문장이다. 필드의 Javadoc은 명사구이고 마침표가 없다(`/** 식별자 */`) | `NEW:notice/repository/dto/NoticeEntity.java:16-53` |

따라 하지 않는 것: `NoticeService.java`에는 공백만 있는 줄이 6줄(87, 131, 136, 272, 297, 307) 있고 빈 줄이 두 번 이어지는 곳(287-288, 307-308)이 있다. 다른 파일에는 없다.

### 1.1 Controller

`NEW:notice/rest/NoticeController.java:43-52`

```java
@Tag(name = OpenApiConfig.TAG_NOTICE)
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class NoticeController {

    private static final String JSON = "application/json";

    private final NoticeService noticeService;
    private final PublishedNoticeService publishedNoticeService;
```

`NEW:notice/rest/NoticeController.java:96-104`

```java
    @Operation(summary = "공지 게시",
            description = "작성 중인 공지를 게시한다. 게시된 공지는 게시 시작 일시부터 사용자에게 보인다.")
    @ApiResponse(responseCode = "400", description = "`NOTICE_NOT_DRAFT`: 작성 중(`DRAFT`) 상태가 아닌 공지는 게시할 수 없음. `details`는 `noticeId`, `status`(현재 상태)임",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class)))
    @PostMapping("/notices/{noticeId}/publish")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void publish(@Parameter(description = "공지 ID") @PathVariable UUID noticeId) {
        noticeService.publish(noticeId);
    }
```

`NEW:notice/rest/NoticeController.java:80-84`

```java
    @PutMapping("/notices/{noticeId}")
    public NoticeResponse update(@Parameter(description = "공지 ID") @PathVariable UUID noticeId,
            @RequestBody NoticeUpdateRequest request) {
        return noticeService.update(noticeId, request);
    }
```

| 항목 | 관례 |
|---|---|
| 클래스 애너테이션의 순서 | `@Tag` → `@RestController` → `@RequestMapping("/api/v1")` → `@RequiredArgsConstructor`. 클래스에는 `/api/v1`만 두고 나머지 경로는 메서드의 매핑에 모두 적는다(`@GetMapping("/notices/{noticeId}")`) |
| 클래스 Javadoc | 어떤 경로의 API인지와 "공통 오류(400, 401, 403, 404)는 CommonErrorResponsesCustomizer가 문서에 넣는다"는 문장이 두 Controller에 모두 있다(`NoticeController.java:37-42`, `NEW:notice/rest/PublishedNoticeController.java:22-26`) |
| 필드 | Service만 주입한다. 이름에 대상을 붙인다(`noticeService`, `publishedNoticeService`). "매퍼가 하나면 `mapper`"는 Service 안의 매퍼 필드에 대한 규칙이고 Controller에는 적용되어 있지 않다 |
| `JSON` 상수 | `@ApiResponse`를 적는 Controller에만 둔다. `PublishedNoticeController`에는 없다 |
| 메서드 애너테이션의 순서 | `@Operation` → `@ApiResponse`(있을 때) → `@XxxMapping` → `@ResponseStatus`(200이 아닐 때) |
| `@Operation` | `summary`는 명사구이고 API 정의서의 절 제목과 같다("공지 목록", "공지 게시", "게시된 공지 상세". "변경 이력"만 "공지 변경 이력"으로 대상을 붙였다). `description`은 다음 줄에 적고 "~한다."로 끝나는 한두 문장이다 |
| `@ApiResponse` | 400만 적는다. 설명은 백틱으로 감싼 오류 코드, 쌍점, 사유, `details`에 담기는 이름의 순서이고 문장은 "~음", "~임"으로 끝난다(위 발췌의 98줄). `content`는 다음 줄에 적는다 |
| 경로의 ID | `@Parameter(description = "공지 ID") @PathVariable UUID noticeId`. 이름은 `{entity}Id`, 타입은 `UUID`이다 |
| 요청 객체 | 쿼리는 `@ParameterObject {Entity}SearchRequest request`, 본문은 `@RequestBody {Entity}{동작}Request request`이다. 변수 이름은 항상 `request`이고 `@Valid`는 없다 |
| 반환과 상태 | 조회는 응답 DTO(200), 작성은 `@ResponseStatus(HttpStatus.CREATED)`와 응답 DTO, 수정은 응답 DTO(200), 삭제와 상태 변경(게시, 보관)과 읽음 처리는 `void`와 `@ResponseStatus(HttpStatus.NO_CONTENT)`이다. `ResponseEntity`는 쓰지 않는다 |
| 본문 | Service 호출 한 줄이다 |
| 메서드의 순서 | 목록 → 상세 → 작성 → 수정 → 삭제 → 상태 변경(게시, 보관) → 하위 목록(변경 이력) → 다른 Service로 넘기는 것(읽음 처리). `NoticeController.java:54-130` |
| 메서드의 이름 | Service의 메서드와 같다(`search`, `get`, `create`, `update`, `delete`, `publish`, `archive`, `searchHistories`, `markRead`) |

`@ApiResponse`에 400만 적는 이유가 코드에 있다. `CommonErrorResponsesCustomizer`는 Controller가 같은 상태 코드를 적었으면 공통 설명을 넣지 않고, 400만 공통 설명 뒤에 Controller의 설명을 덧붙인다(`NEW:common/web/CommonErrorResponsesCustomizer.java:43-47, 58-61`). 그래서 Controller에 403이나 404를 적으면 그 API의 문서에서 공통 설명(`details.permission`, 찾으려던 ID)이 사라진다. 공지 작성의 403 `NOTICE_CREATE_FORBIDDEN`도 `create`(68-74)에 적지 않고 태그 설명(`NEW:common/web/OpenApiConfig.java:49`)에 적었다.

### 1.2 Service

`NEW:notice/service/NoticeService.java:42-49`

```java
@Service
@Validated
@RequiredArgsConstructor
@Transactional
public class NoticeService {

    private final NoticeMapper mapper;
    private final NoticeAccessChecker accessChecker;
```

`NEW:notice/service/NoticeService.java:79-90` (조회)

```java
    @RequirePermission(NoticePermissions.READ)
    @Transactional(readOnly = true)
    public NoticeResponse get(@NotNull UUID noticeId) {
        //1. 조회 및 접근 제어
        NoticeEntity notice = findNoticeOrThrow(noticeId);
        if (!accessChecker.canRead(notice)) {
            throw NoticeExceptions.notFound(noticeId);
        }

        //2. 응답 생성 및 반환
        return toResponse(notice);
    }
```

`NEW:notice/service/NoticeService.java:206-220` (상태 변경의 뒷부분. 앞부분 198-204는 위의 `get`과 같고 `canRead` 대신 `canWrite`를 쓴다)

```java
        //2. 요청 검증
        if (!notice.isDraft()) {
            throw NoticeExceptions.notDraft(notice);
        }

        //3. 수정
        //3.1 이력 저장용 현재 데이터 보관
        String before = toSnapshot(notice);
        //3.2 수정
        if (updateStatus(notice, NoticeStatus.PUBLISHED) == 0) {
            throw NoticeExceptions.invalidState(noticeId);
        }
        //3.3 이력 저장
        insertHistory(noticeId, NoticeHistoryAction.PUBLISH, before, false);
    }
```

`NEW:notice/service/NoticeService.java:64-77` (요청을 조회 조건으로 변환)

```java
    private NoticeQueryCriteria createQueryCriteria(NoticeSearchRequest request) {
        NoticeQueryCriteria queryCriteria = new NoticeQueryCriteria();
        queryCriteria.setKeyword(request.getKeyword());
        queryCriteria.setClassId(request.getClassId());
        queryCriteria.setStatus(request.getStatus());
        queryCriteria.setType(request.getType());
        queryCriteria.setPeriod(request.getFrom(), request.getTo(), RequestContextUtil.getTimeZone());
        queryCriteria.setPage(PageQuery.of(request.getPage(), request.getSize(), NoticeSort.class, request.getSort()));

        if (!accessChecker.isNoticeManager()) {
            queryCriteria.setOperatorId(UserContextUtil.getCurrentUserId());
        }
        return queryCriteria;
    }
```

`NEW:notice/service/NoticeService.java:191-196, 247-253` (매퍼 호출을 감싸는 private 메서드)

```java
    private int updateStatus(NoticeEntity notice, NoticeStatus to) {
        NoticeStatus from = notice.getStatus();
        notice.setStatus(to);
        notice.setUpdatedAt(Instant.now());
        return mapper.update(notice, from);
    }

    private NoticeEntity findNoticeOrThrow(UUID noticeId) {
        NoticeEntity notice = mapper.selectById(noticeId);
        if (notice == null) {
            throw NoticeExceptions.notFound(noticeId);
        }
        return notice;
    }
```

| 항목 | 관례 |
|---|---|
| 클래스 애너테이션의 순서 | `@Service` → `@Validated` → `@RequiredArgsConstructor` → `@Transactional`. `ClassService`도 같다(`NEW:classes/service/ClassService.java:22-25`) |
| 메서드 애너테이션의 순서 | Javadoc → `@RequirePermission(상수)` → `@Transactional(readOnly = true)`(조회일 때만). 변경 메서드는 클래스의 `@Transactional`을 그대로 쓴다 |
| 파라미터 | ID가 먼저이고 요청 객체가 다음이다(`update(@NotNull UUID noticeId, @Valid NoticeUpdateRequest request)`). 이름은 Controller와 같다 |
| 반환 | 조회, 작성, 수정은 응답 DTO, 목록은 `PageResponse<T>`, 삭제와 상태 변경은 `void`이다. 다른 모듈이 묻는 판단은 `boolean`이다(`ClassService.isOperator`) |
| 지역 변수의 이름 | 엔티티는 대상 이름(`notice`, `notices`, `history`, `histories`), 조회 조건은 `queryCriteria`, 건수는 `total`, 응답은 `response`와 `responses`, 페이지는 `page`, 스냅샷은 `before`이다. 현재 사용자를 두 번 이상 쓰면 `currentUserId`에 담는다(`PublishedNoticeService.java:46`) |
| 단계 사이 | 단계 사이에는 빈 줄을 두고 하위 단계(`//3.1`, `//3.2`) 사이에는 두지 않는다 |
| `if` | 항상 중괄호를 쓰고 안에는 `throw {Entity}Exceptions.x(...)` 한 줄을 둔다 |
| 요청을 엔티티로 | `new` 뒤에 setter를 한 줄씩 적는다. 제목의 앞뒤 공백 제거(`request.getTitle().trim()`)도 여기서 한다(`NoticeService.java:108-121, 156-166`) |
| 시각 | Service가 `Instant.now()`를 직접 부른다(`Clock`을 주입하지 않는다). 조회 조건의 현재 시각도 Service가 넣는다(`PublishedNoticeService.java:47, 92`). SQL의 `CURRENT_TIMESTAMP`는 `insertRead`의 읽은 일시에만 쓴다. 그래서 매퍼 테스트는 조회 시각을 고정 값으로 넘긴다 |
| 목록 | `mapper.selectList(queryCriteria)` → `mapper.selectCount(queryCriteria)` → `PageResponse.of(responses, queryCriteria.getPage(), total)`. 같은 조건 객체를 두 번 넘긴다(`NoticeService.java:53-62`) |
| 저장 뒤의 응답 | 저장한 엔티티 객체로 응답을 생성한다. 다시 조회하지 않는다(`NoticeService.java:102-105, 153`) |
| private 메서드의 이름 | 매퍼 호출을 감싸면 매퍼의 동사(`insert(request)`, `update(request, notice)`, `updateStatus(notice, to)`, `insertHistory(...)`), 없을 때 예외를 던지면 `find{대상}OrThrow`, 변환은 `to~`(`toResponse`, `toResponses`, `toHistoryResponse`, `toSnapshot`), 조회 조건은 `createQueryCriteria`이다 |
| private 메서드의 자리 | `NoticeService`는 그 메서드를 쓰는 공개 메서드의 바로 아래에 둔다(`search` → `createQueryCriteria`, `create` → `insert`, `update` → `update(request, notice)`). 여럿이 쓰는 것은 뒤에 있다. `PublishedNoticeService`는 `// ---------- 내부 ----------`(87줄) 아래에 모았다. 두 방식이 섞여 있다(Q2) |

단계 주석의 문구는 메서드의 종류마다 정해져 있다.

| 메서드의 종류 | 단계 주석 | 위치 |
|---|---|---|
| 목록, 상세 | `//1. 조회 및 접근 제어` → `//2. 응답 생성 및 반환` | `NoticeService.java:54-61, 82-89` |
| 작성 | `//1. 접근 제어` → `//2. 생성` → `//3. 응답 생성 및 반환` | 95-105 |
| 수정 | `//1. 조회 및 접근 제어` → `//2. 요청 검증` → `//3. 수정`(`//3.1 이력 저장용 현재 데이터 보관`, `//3.2 수정`, `//3.3 읽음 기록 삭제`, `//3.4 이력 저장`) → `//4. 응답 생성 및 반환` | 126-153 |
| 상태 변경 | `//1. 조회 및 접근 제어` → `//2. 요청 검증` → `//3. 수정`(`//3.1 이력 저장용 현재 데이터 보관`, `//3.2 수정`, `//3.3 이력 저장`) | 200-219, 225-244 |
| 삭제 | `//1. 조회 및 접근 제어` → `//2. 요청 검증` → `//3. 삭제`(`//3.1 이력 삭제`, `//3.2 공지 삭제`) | 171-188 |
| 하위 목록 | `//1. 조회 및 접근 제어` → `//2. 검색` → `//3. 응답 생성 및 반환` | 292-305 |
| 다른 기록의 저장 | `//1. 조회 및 접근 제어` → `//2. 읽음 기록` | `PublishedNoticeService.java:76-84` |

"요청 검증"은 저장된 상태에 따른 규칙의 검사를 가리킨다(`if (!notice.isDraft())`). 요청 객체의 검증은 `@Valid`가 본문에 들어오기 전에 끝낸다.

### 1.3 {Entity}AccessChecker

`NEW:notice/service/NoticeAccessChecker.java:22-31`

```java
@Component
@RequiredArgsConstructor
public class NoticeAccessChecker {

    private final ClassService classService;

    /** 모든 공지를 다루는 전체 범위인가. 목록 조회가 조회 조건을 한정할지 정할 때도 묻는다. */
    public boolean isNoticeManager() {
        return UserContextUtil.getCurrentUser().hasRole(Roles.NOTICE_MANAGER);
    }
```

`NEW:notice/service/NoticeAccessChecker.java:43-57`

```java
    /** 이 대상(전체는 null, 차수는 차수 ID)에 공지를 작성할 수 있는가. 아직 공지가 없으므로 공지가 아니라 작성할 대상으로 묻는다. */
    public boolean canCreate(UUID classId) {
        return isInScope(classId);
    }

    /** 공지 관리자이거나 그 차수의 운영자인가. 공지 관리자면 차수의 담당자인지 묻지 않는다. */
    private boolean isInScope(UUID classId) {
        if (isNoticeManager()) {
            return true;
        }
        if (classId == null) {
            return false;
        }
        return classService.isOperator(classId, UserContextUtil.getCurrentUserId());
    }
```

| 항목 | 관례 |
|---|---|
| 클래스 | `@Component` → `@RequiredArgsConstructor`. 자리는 `{모듈}.service`이다 |
| 필드 | 다른 모듈의 Service만 주입한다. 자기 모듈의 매퍼는 주입하지 않는다(대상은 Service가 읽어서 넘긴다) |
| 공개 메서드 | `is{전체 범위 역할}()`, `canRead(엔티티)`, `canWrite(엔티티)`, `canCreate(작성할 곳의 ID)`. 모두 `boolean`이고 예외를 던지지 않는다 |
| Javadoc | 메서드마다 "~인가."로 끝나는 한 줄과 누가 묻는지를 적는다 |
| 판단의 순서 | ① 전체 범위 역할이면 true ② 담당을 판단할 값이 없으면(전체 공지는 `classId`가 null) false ③ 다른 모듈의 Service에 묻는다 |

판단의 순서는 결과에 영향을 준다. `ClassService.isOperator`에는 `@RequirePermission(ClassPermissions.READ)`가 있어서(`NEW:classes/service/ClassService.java:34`) 부르는 순간 현재 사용자에게 `class:read`가 있는지 확인한다. 기본 역할 표에서 `NOTICE_MANAGER`의 권한은 `notice:*` 여섯 개뿐이고 `class:read`가 없다(`API:1599`). 전체 범위 역할을 먼저 확인하므로 공지 관리자는 차수 Service를 거치지 않는다. 순서가 반대이면 공지 관리자의 요청이 403 `COMMON_FORBIDDEN`(`details.permission = class:read`)이 된다. 다른 모듈의 `{Entity}AccessChecker`도 "전체 범위 역할 → 다른 모듈의 Service" 순서로 작성하고, 그 Service의 권한이 담당 범위 역할에 있는지 `API` 6.4에서 확인한다(Q11).

접근 판단은 세 자리에 나뉘어 있다.

| 무엇을 판단하는가 | 어디서 | 근거 |
|---|---|---|
| 이 기능을 쓸 수 있는가(권한) | Service 공개 메서드의 `@RequirePermission` | `NoticeService.java:51, 79, 93, 124, 169, 198, 223, 289` |
| 이 한 건을 다룰 수 있는가(관리) | Service 본문이 대상을 읽은 뒤 `accessChecker.canRead`, `canWrite`, `canCreate`에 묻는다 | `NoticeService.java:83-86, 96-99` |
| 목록의 범위 | Service가 조회 조건에 현재 사용자를 넣고(`setOperatorId`), XML의 서브쿼리가 다른 모듈의 테이블을 직접 읽어 한정한다 | `NoticeService.java:73-75`, `NEWRES:mapper/notice/NoticeMapper.xml:80-82` |
| 상태, 기간, 수강, 담당이 함께 걸린 "조회할 수 있는 조건" | 목록도 단건도 XML의 WHERE가 판단한다. 단건은 결과가 null이면 404이다. `{Entity}AccessChecker`를 쓰지 않는다 | `NEWRES:mapper/notice/PublishedNoticeMapper.xml:7-16, 74`, `PublishedNoticeService.java:47-50` |

CLAUDE.md는 "조인으로 읽는 것은 표시용 값뿐이고, 판단에 쓰는 값은 그 모듈의 Service에 묻는다"고 한다. 실제 코드에서 이 규칙은 관리 API의 단건 판단에만 적용되어 있고, 목록의 범위와 게시된 공지의 조회 조건은 `CLASS_STAFF`, `ENROLLMENT`를 SQL에서 직접 읽는다(Q12).

### 1.4 {Entity}Exceptions

`NEW:notice/common/NoticeExceptions.java:18-33`

```java
    /** 공지가 없을 때와 범위 밖일 때 동일하게 사용한다. 응답으로 공지의 존재 여부가 드러나지 않게 한다. */
    public static ApiException notFound(UUID noticeId) {
        return ApiException.notFound("noticeId", noticeId);
    }

    /** 지금의 상태에서는 할 수 없는 변경이다. 보관된 공지를 수정할 때와, 공지를 조회한 뒤 다른 요청이 상태를 변경했거나 공지를 삭제했을 때 사용한다. */
    public static ApiException invalidState(UUID noticeId) {
        return new ApiException(CommonErrorCode.COMMON_INVALID_STATE).detail("noticeId", noticeId);
    }

    /** 작성 중(DRAFT)이 아닌 공지는 게시하거나 삭제할 수 없다. 지금의 상태를 응답에 포함한다. */
    public static ApiException notDraft(NoticeEntity notice) {
        return new ApiException(NoticeErrorCode.NOTICE_NOT_DRAFT)
                .detail("noticeId", notice.getId())
                .detail("status", notice.getStatus());
    }
```

| 항목 | 관례 |
|---|---|
| 클래스 | `public final class {Entity}Exceptions`이고 private 생성자를 맨 위에 둔다(15-16줄). 메서드는 모두 `public static ApiException`이다 |
| 메서드의 이름 | 오류 코드에서 영역 접두어를 떼고 camelCase로 쓴다(`NOTICE_NOT_DRAFT` → `notDraft`, `NOTICE_ALREADY_ARCHIVED` → `alreadyArchived`, `NOTICE_CREATE_FORBIDDEN` → `createForbidden`). 공통 코드는 `notFound`, `invalidState`이다 |
| 파라미터 | `details`에 담을 값만 받는다. ID 하나면 `UUID {entity}Id`, 엔티티의 값이 둘 이상 필요하면 엔티티를 그대로 받는다(`notDraft(NoticeEntity notice)`) |
| `details`의 이름 | 경로 변수, 응답 필드와 같은 camelCase이다(`noticeId`, `classId`, `status`). 값은 UUID나 enum을 그대로 넣는다 |
| 상태별 생성 | 400은 `new ApiException(코드)`, 사유가 따로 있는 403은 `ApiException.forbidden(코드)`, 404는 `ApiException.notFound("{entity}Id", id)`이다. `.detail()`은 값이 null이면 붙지 않으므로 전체 공지의 `createForbidden(null)`에는 `classId`가 없다(`NoticeExceptions.java:44-46`) |
| Javadoc | 메서드마다 언제 사용하는지를 한두 문장으로 적는다 |
| 공통 코드 | `COMMON_INVALID_STATE`, `COMMON_NOT_FOUND`도 모듈의 Exceptions를 거친다. Service는 `CommonErrorCode`와 `ApiException`을 import하지 않는다(`NoticeService.java:11-31`) |

### 1.5 오류 코드 enum

`NEW:notice/common/NoticeErrorCode.java:5-16`

```java
/** 공지 오류 코드. */
public enum NoticeErrorCode implements ErrorCode {

    /** 작성 중(DRAFT)이 아닌 공지를 게시하거나 삭제하려 함. details: noticeId, status */
    NOTICE_NOT_DRAFT,

    /** 이미 보관된 공지를 다시 보관하려 함. details: noticeId */
    NOTICE_ALREADY_ARCHIVED,

    /** 작성할 수 없는 대상에 공지를 작성하려 함(전체 범위가 아닌 사용자의 전체 공지, 운영하지 않는 차수). details: classId(전체 공지면 없음) */
    NOTICE_CREATE_FORBIDDEN
}
```

- 생성자와 필드가 없다. HTTP 상태와 메시지를 enum에 두지 않는다.
- 상수마다 "무엇을 하려 함. details: 이름, 이름"의 Javadoc을 두고 상수 사이에 빈 줄을 둔다. 마지막 상수 뒤에 세미콜론이 없다.
- 이름은 `{영역}_{사유}`이다. 상태 규칙은 `NOT_{상태}`, `ALREADY_{상태}`, 접근은 `{동작}_FORBIDDEN`이다.
- 공통 코드로 표현되는 것(`COMMON_INVALID_STATE`, `COMMON_NOT_FOUND`)은 모듈의 enum에 다시 두지 않는다. 공지의 세 코드는 `API` 1.3의 표에 있는 것과 같다(`API:92-93, 96`).

### 1.6 권한 상수

`NEW:notice/common/NoticePermissions.java:16-22`

```java
    public static final String ARCHIVE = "notice:archive";

    /** 읽음 처리. 리소스가 공지가 아니라 읽음 기록(notice_read)이다. */
    public static final String MARK_READ = "notice_read:create";

    private NoticePermissions() {
    }
```

- `public final class {Entity}Permissions`이고 클래스 Javadoc은 "{영역} 영역의 권한 코드. `@RequirePermission`에는 문자열 대신 이 상수를 쓴다."이다(3줄).
- 상수의 이름은 액션이다(`READ`, `CREATE`, `UPDATE`, `DELETE`, `PUBLISH`, `ARCHIVE`). 순서는 `API` 6.3 표의 액션 순서와 같다. 상수 사이에 빈 줄을 둔다.
- 리소스가 다른 권한이 섞이면 동작으로 이름을 짓고 Javadoc으로 리소스를 밝힌다(`MARK_READ`). 공지는 리소스가 둘(`notice`, `notice_read`)이지만 상수 클래스는 하나이다(Q7).
- private 생성자는 맨 아래에 둔다(상수만 있는 클래스. `Roles`, `ClassPermissions`도 같다). 메서드가 있는 static 클래스(`NoticeExceptions`, `JsonUtil`, `UserContextUtil`)는 생성자를 위쪽에 둔다.
- 쓰는 것만 둔다(`NEW:classes/common/ClassPermissions.java:3-6`은 `READ` 하나이다).

### 1.7 매퍼 인터페이스

`NEW:notice/repository/NoticeMapper.java:19-34`

```java
@Mapper
public interface NoticeMapper {

    int insert(NoticeEntity notice);

    int update(@Param("notice") NoticeEntity notice, @Param("expectedStatus") NoticeStatus expectedStatus);

    int delete(@Param("id") UUID id, @Param("expectedStatus") NoticeStatus expectedStatus);

    NoticeEntity selectById(@Param("id") UUID id);

    List<NoticeEntity> selectList(NoticeQueryCriteria criteria);

    long selectCount(NoticeQueryCriteria criteria);

    int deleteReadsByNoticeId(@Param("noticeId") UUID noticeId);
```

`NEW:notice/repository/NoticeMapper.java:36-44`

```java
    // ---------- 변경 이력 ----------
    int insertHistory(NoticeHistoryEntity history);

    List<NoticeHistoryEntity> selectHistoriesByNoticeId(@Param("noticeId") UUID noticeId,
                                                        @Param("page") PageQuery<Void> page);

    long selectHistoryCountByNoticeId(@Param("noticeId") UUID noticeId);

    int deleteHistoriesByNoticeId(@Param("noticeId") UUID noticeId);
```

| 항목 | 관례 |
|---|---|
| 클래스 Javadoc | "{대상} 매퍼. 무엇을 다룬다. SQL은 resources/mapper/{모듈}/{Mapper}.xml에 있다."와 이웃 매퍼의 `{@link}` |
| 메서드의 순서 | insert → update → delete → selectById → selectList → selectCount → 하위 대상(구분 주석 아래). XML의 문도 같은 순서이다 |
| 반환 | insert, update, delete는 `int`(변경된 행 수), 건수는 `long`, 존재 여부는 `boolean`이다(`NEW:classes/repository/ClassMapper.java:15`) |
| `@Param` | 파라미터가 엔티티나 조회 조건 객체 하나면 붙이지 않는다(XML에서 `#{title}`처럼 속성을 바로 쓴다). 값 하나이거나 둘 이상이면 모두 붙인다(XML에서 `#{notice.title}`, `#{expectedStatus}`, `#{page.size}`) |
| 이름 | 주 대상은 이름에 넣지 않는다(`insert`, `selectById`, `selectList`, `selectCount`). 하위 대상은 `{동사}{대상}By{부모}Id`이다(`selectHistoriesByNoticeId`, `selectHistoryCountByNoticeId`, `deleteReadsByNoticeId`). 조건이 업무 개념이면 그 말을 쓴다(`selectVisible`) |
| `exists~` | 존재 여부를 묻는 `ClassMapper.existsStaff`가 있다. "SQL의 동사로 시작한다"는 규칙과 다른 유일한 이름이다 |
| 조회한 뒤의 상태 | 수정과 삭제는 `expectedStatus`를 함께 받는다(`update`, `delete`). 0을 반환하면 Service가 `invalidState`를 던진다 |
| 메서드 Javadoc | 이름만으로 알 수 있으면 적지 않는다(`NoticeMapper`에는 하나도 없다). 조건이 복잡하면 메서드마다 적고(`NEW:notice/repository/PublishedNoticeMapper.java:23-44`), `@return`은 0이 될 수 있을 때만 적는다 |
| 엔티티가 없는 테이블 | 객체로 조회하지 않는 테이블은 엔티티 클래스를 두지 않고 값을 낱개로 받는다(`insertRead(id, noticeId, userId)`, `PublishedNoticeMapper.java:18, 44`) |

### 1.8 매퍼 XML

`NEWRES:mapper/notice/NoticeMapper.xml:38-52`

```xml
    <!-- 내용과 상태를 변경한다. 작성자(AUTHOR_ID)와 대상(CLASS_ID)은 작성한 뒤 변경되지 않으므로 저장하지 않는다.
         공지를 조회한 뒤 상태가 변경되었으면(expectedStatus와 다르면) 한 행도 변경하지 않는다. -->
    <update id="update">
        UPDATE NOTICE SET
            TITLE = #{notice.title},
            CONTENT = #{notice.content},
            TYPE = #{notice.type},
            PINNED = #{notice.pinned},
            POPUP = #{notice.popup},
            START_AT = #{notice.startAt},
            END_AT = #{notice.endAt},
            STATUS = #{notice.status},
            UPDATED_AT = #{notice.updatedAt}
        WHERE ID = #{notice.id} AND STATUS = #{expectedStatus}
    </update>
```

`NEWRES:mapper/notice/NoticeMapper.xml:77-93`

```xml
    <!-- 목록과 건수가 함께 쓰는 검색 조건. 제목은 검색어의 앞뒤 공백을 제거하고 대소문자를 구분하지 않고 찾는다. -->
    <sql id="searchWhere">
        <where>
            <if test="operatorId != null">
                AND N.CLASS_ID IN (SELECT S.CLASS_ID FROM CLASS_STAFF S WHERE S.USER_ID = #{operatorId} AND S.STAFF_ROLE = 'OPERATOR')
            </if>
            <if test="classId != null">AND N.CLASS_ID = #{classId}</if>
            <if test="keyword != null and !keyword.isBlank()">
                <bind name="keywordPattern" value="'%' + keyword.trim().toLowerCase() + '%'"/>
                AND LOWER(N.TITLE) LIKE #{keywordPattern}
            </if>
            <if test="status != null">AND N.STATUS = #{status}</if>
            <if test="type != null">AND N.TYPE = #{type}</if>
            <if test="fromAt != null">AND N.START_AT >= #{fromAt}</if>
            <if test="toAt != null">AND N.START_AT &lt; #{toAt}</if>
        </where>
    </sql>
```

`NEWRES:mapper/notice/NoticeMapper.xml:109-116` (목록의 끝부분)

```xml
        FROM NOTICE N
        <include refid="searchWhere"/>
        ORDER BY
        <choose>
            <when test="page.sort.name() == 'CREATED_AT_DESC'">N.CREATED_AT DESC</when>
        </choose>
        , N.ID DESC
        LIMIT #{page.size} OFFSET #{page.offset}
```

`NEWRES:mapper/notice/PublishedNoticeMapper.xml:77-92`

```xml
    <!-- 이미 읽은 공지면(NOTICE_ID, USER_ID가 같은 행이 있으면) 넣지 않고 넘어간다. 같은 요청이 동시에 와도 오류가 나지 않는다. -->
    <insert id="insertRead">
        INSERT INTO NOTICE_READ (
            ID,
            NOTICE_ID,
            USER_ID,
            READ_AT
        )
        VALUES (
            #{id},
            #{noticeId},
            #{userId},
            CURRENT_TIMESTAMP
        )
        ON CONFLICT DO NOTHING
    </insert>
```

| 항목 | 관례 |
|---|---|
| 파일의 틀 | XML 선언, DOCTYPE, `<mapper namespace="매퍼의 전체 이름">`의 세 줄 뒤에 빈 줄을 둔다. 문 사이와 `</mapper>` 앞에도 빈 줄을 둔다. 들여쓰기는 4칸이다 |
| 타입 | `parameterType`은 쓰지 않는다. `resultType`에는 전체 클래스 이름을 적고(별칭 없음), 건수는 `long`, 존재 여부는 `boolean`이다. `resultMap`은 없다 |
| 조인한 컬럼 | `AS`로 필드 이름에 맞춘다(`U.NAME AS EDITOR_NAME`, `C.TITLE AS CLASS_TITLE`, `EXISTS (...) AS READ`) |
| INSERT | 컬럼과 값을 한 줄에 하나씩 12칸에 적고 모든 컬럼을 적는다. 스키마에 DEFAULT가 있는 컬럼(`STATUS`, `CREATED_AT`)도 엔티티의 값을 넣는다(`NoticeMapper.xml:5-36`). 컬럼의 순서는 스키마와 엔티티 필드의 순서이다 |
| UPDATE | `UPDATE T SET` 뒤에 줄을 나누어 `컬럼 = #{...},`를 한 줄에 하나씩 적고, `WHERE`는 한 줄에 적는다 |
| DELETE | 한 줄에 적는다(`NoticeMapper.xml:56, 127, 176`) |
| SELECT | `SELECT ID,` 뒤의 컬럼을 15칸에 맞춰 한 줄에 하나씩 적는다. `FROM`, `JOIN`, `WHERE`, `ORDER BY`, `LIMIT`은 8칸에서 시작한다 |
| 별칭 | 조인이나 서브쿼리가 없으면 별칭을 쓰지 않는다(`selectById`). 있으면 한 글자 대문자이다(N, S, H, U, C, E, R) |
| 조건 | 목록과 건수가 함께 쓰는 조건은 `<sql id="~Where">`에 두고 `<include refid>`로 쓴다. 선택 조건은 `<where>` 안의 `<if test="x != null">AND ...</if>`이고 짧으면 한 줄이다. 고정 조건이 있으면 `WHERE <include refid="publishedWhere"/>` 뒤에 `AND`로 시작하는 선택 조건을 잇는다(`PublishedNoticeMapper.xml:41-42`) |
| 검색어 | `<if test="keyword != null and !keyword.isBlank()">` 안에서 `<bind>`로 앞뒤 공백을 제거하고 소문자로 변환해 `%`를 붙인다. Service는 요청 값을 그대로 넘긴다. LIKE의 `%`, `_`는 이스케이프하지 않는다 |
| 부등호 | `>=`와 `>`는 그대로, `<`는 `&lt;`로 쓴다. CDATA는 쓰지 않는다 |
| enum 값 | 파라미터는 `#{status}`로 넘기고(이름으로 저장된다), 고정 값은 SQL에 문자열로 적는다(`'PUBLISHED'`, `'OPERATOR'`, `('ENROLLED', 'COMPLETED')`) |
| 정렬 | `ORDER BY` 다음 줄에 `<choose>`를 두고 enum 상수마다 `<when test="page.sort.name() == '상수'">컬럼 방향</when>`을 적는다. `<otherwise>`는 없다. 다음 줄에 `, {별칭}.ID DESC`를 항상 붙이고 그다음 줄에 `LIMIT #{page.size} OFFSET #{page.offset}`를 적는다. 정렬을 받지 않는 목록은 `ORDER BY H.CREATED_AT DESC, H.ID DESC`처럼 고정한다(`NoticeMapper.xml:165-166`) |
| 치환 | `${}`는 쓰지 않는다 |
| 한 번만 넣는 행 | `ON CONFLICT DO NOTHING`을 쓴다. 스키마의 `UNIQUE (NOTICE_ID, USER_ID)`에 기댄다(`NEWRES:db/schema-h2.sql:510`) |
| DB의 시각 | 엔티티 없이 넣는 행의 일시만 `CURRENT_TIMESTAMP`로 넣는다 |
| 주석 | `<!-- -->`를 문 위에 두고 이유나 규칙이 있을 때만 적는다. 둘째 줄은 9칸을 들인다 |

조인 없이 한 테이블만 읽는 존재 확인은 한 줄이다(`NEWRES:mapper/classes/ClassMapper.xml:5-7`): `SELECT EXISTS (SELECT 1 FROM CLASS_STAFF WHERE CLASS_ID = #{classId} AND USER_ID = #{userId} AND STAFF_ROLE = #{staffRole})`.

### 1.9 엔티티

`NEW:notice/repository/dto/NoticeEntity.java:11-23`

```java
/** 공지 (notice) */
@Getter
@Setter
public class NoticeEntity {

    /** 식별자 */
    private UUID id = UuidV7.next();

    /** 작성자 */
    private UUID authorId;

    /** 대상 차수. NULL이면 전체 공지 */
    private UUID classId;
```

`NEW:notice/repository/dto/NoticeEntity.java:46-60`

```java
    /** DRAFT, PUBLISHED, ARCHIVED */
    private NoticeStatus status = NoticeStatus.DRAFT;

    /** 생성 일시 */
    private Instant createdAt = Instant.now();

    /** 수정 일시 */
    private Instant updatedAt = Instant.now();

    // 상태를 묻는 메서드이다. 값이 아니므로 이력의 스냅샷(JSON)에는 넣지 않는다.

    @JsonIgnore
    public boolean isDraft() {
        return getStatus() == NoticeStatus.DRAFT;
    }
```

| 항목 | 관례 |
|---|---|
| 클래스 | Javadoc은 `/** 한글 이름 (테이블 이름) */` 한 줄이다. `@Getter` → `@Setter`만 붙인다(`@Data`가 아니다). 생성자를 적지 않는다 |
| 필드 | 스키마의 컬럼 순서 그대로이다. 필드마다 한 줄 Javadoc(명사구, 마침표 없음)을 두고 필드 사이에 빈 줄을 둔다. enum 필드의 Javadoc에는 값을 나열한다(`/** DRAFT, PUBLISHED, ARCHIVED */`) |
| 타입 | `UUID`, `String`, enum, `boolean`(기본형), `Instant`이다. JSON 컬럼은 `String`이다(`NoticeHistoryEntity.beforeData`) |
| 기본값 | 필드 초기화로 둔다. `id = UuidV7.next()`, 생성 일시와 수정 일시는 `Instant.now()`, 스키마에 DEFAULT가 있는 컬럼은 같은 값이다(`type = NoticeType.GENERAL`, `pinned = false`, `popup = false`, `status = NoticeStatus.DRAFT`, `readReset = false`). 스키마의 DEFAULT는 `NEWRES:db/schema-h2.sql:489-496`에 있다 |
| 상태를 묻는 메서드 | 필드 뒤에 `// 상태를 묻는 메서드이다. ...` 주석을 두고 `@JsonIgnore public boolean is{상태}()`를 둔다. 본문은 `getStatus() == ...` 한 줄이다. `@JsonIgnore`가 없으면 `JsonUtil.toJson(entity)`의 스냅샷에 `draft`, `published` 같은 키가 포함된다 |
| 조인으로 채우는 표시용 필드 | 맨 끝에 두고 Javadoc에 테이블의 컬럼이 아님을 적는다(`NEW:notice/repository/dto/NoticeHistoryEntity.java:36-37`) |
| 자리와 이름 | `{모듈}.repository.dto.{이름}Entity`이다. enum(`NoticeStatus`, `NoticeType`, `NoticeHistoryAction`)도 같은 패키지에 둔다 |
| import | `com.example...UuidV7` → `com.fasterxml.jackson.annotation.JsonIgnore` → `lombok.*`가 빈 줄 없이 이어진다(`NoticeEntity.java:6-9`, `NoticeHistoryEntity.java:6-8`). 1.0의 네 묶음과 다른 곳이다 |

엔티티의 기본값은 조회에도 영향을 준다. MyBatis는 기본 생성자로 객체를 생성한 뒤 SELECT한 컬럼만 setter로 채운다. 그래서 SELECT에서 컬럼을 빠뜨리면 그 필드는 null이 아니라 필드 초기화의 값(새 UUID, 지금 시각, `DRAFT`)으로 남고 오류도 나지 않는다. 매퍼마다 "모든 필드를 그대로 읽는다" 테스트를 두는 이유이며, 그 테스트는 모든 필드를 기본값과 다른 값으로 채운다(4.2). 이 동작은 MyBatis의 일반적인 동작에 따른 판단이고 실행해 확인하지는 않았다.

### 1.10 조회 전용 결과

`NEW:notice/repository/dto/PublishedNoticeEntity.java:9-15, 29-33, 39-40`

```java
/**
 * 사용자가 조회할 수 있는 현재 게시 중인 공지의 조회 결과. 공지에 대상 차수의 이름과 호출자의 읽음 여부를 더한 읽기 전용 객체이며
 * 엔티티가 아니다.
 */
@Getter
@Setter
public class PublishedNoticeEntity {

    /** 대상 차수. 전체 공지면 null */
    private UUID classId;

    /** 대상 차수의 이름. 전체 공지면 null */
    private String classTitle;

    /** 호출자가 읽었는지 여부 */
    private boolean read;
```

- 테이블 엔티티를 상속하지 않고 SELECT가 읽는 필드만 둔다. 필드의 순서는 SELECT의 컬럼 순서이다(`NEWRES:mapper/notice/PublishedNoticeMapper.xml:28-38`).
- 기본값을 두지 않는다. `UuidV7`, `Instant.now()`가 없다.
- Javadoc은 설명이 필요한 필드(null의 의미, 조인이나 서브쿼리로 채우는 값)에만 둔다.
- 응답에 없는 값은 읽지 않는다(status, authorId, createdAt, updatedAt이 없다).

### 1.11 조회 조건

`NEW:notice/repository/dto/NoticeQueryCriteria.java:34-41`

```java
    /** 페이지와 정렬. 목록 조회에 쓰고 건수 조회에는 쓰지 않는다. */
    private PageQuery<? extends SortOption> page;

    /** 날짜로 받은 기간을 시간대의 하루로 변환해 담는다. to는 당일을 포함하므로 다음 날의 시작 전까지이다. null인 쪽은 조건을 두지 않는다. */
    public void setPeriod(LocalDate from, LocalDate to, ZoneId timeZone) {
        this.fromAt = from == null ? null : from.atStartOfDay(timeZone).toInstant();
        this.toAt = to == null ? null : to.plusDays(1).atStartOfDay(timeZone).toInstant();
    }
}
```

| 항목 | 관례 |
|---|---|
| 클래스 | Javadoc("~의 조회 조건. 값이 null인 필터는 적용하지 않는다")과 `@Getter` → `@Setter`이다. 자리는 `{모듈}.repository.dto.{Entity}QueryCriteria`이다 |
| 필드의 순서 | ① 현재 사용자의 범위(`operatorId`, 게시된 공지는 `userId`와 `now`) ② 요청의 필터(`classId`, `keyword`, `status`, `type`) ③ 변환한 기간(`fromAt`, `toAt`) ④ `page` |
| 범위 필드 | null이면 범위를 한정하지 않는다는 뜻이다(`operatorId`가 null이면 전체 범위). Javadoc으로 뜻을 적는다(`NoticeQueryCriteria.java:19-20`) |
| 검색어 | 요청 값을 그대로 담는다. `%`를 붙이거나 소문자로 변환하지 않는다(XML의 `<bind>`가 한다) |
| 기간 | 요청은 날짜(`from`, `to`)이고 조건은 시점(`fromAt`, `toAt`)이다. `fromAt`은 포함하고 `toAt`은 포함하지 않는다(XML은 `>=`와 `&lt;`) |
| `page` | 타입은 `PageQuery<? extends SortOption>`이고 Service가 `PageQuery.of(...)`로 생성해 넣는다 |

`setPeriod`는 값만 담는 객체에 있는 유일한 변환 코드이다. CLAUDE.md의 "이야기만 하고 정하지 않은 것"에 있으므로 새 모듈에서 같은 메서드를 둘지는 정해야 한다(Q5).

### 1.12 요청 DTO: 본문(작성, 수정)

`NEW:notice/service/dto/NoticeCreateRequest.java:17-27`

```java
/** 공지 작성 요청. classId가 null이면 전체 공지이다. pinned, popup을 생략하면 false이다. */
@Data
@NoArgsConstructor
@Ordered(first = "startAt", second = "endAt", strict = true)
@Schema(description = "공지 작성 요청")
public class NoticeCreateRequest {

    @NotBlank
    @Size(max = 200)
    @Schema(description = "제목(1~200자). 공백만으로 이루어질 수 없으며 앞뒤 공백은 제거하고 저장한다", example = "3월 정기 점검 안내")
    private String title;
```

`NEW:notice/service/dto/NoticeCreateRequest.java:38-49`

```java
    @Schema(description = "대상 차수의 ID. null이면 전체 공지이며, 전체 공지는 공지 관리자만 지정할 수 있다", nullable = true)
    private UUID classId;

    @Schema(description = "상단 고정 여부. 기본값은 false이다", defaultValue = "false")
    private boolean pinned;

    @Schema(description = "로그인 팝업 여부. true이면 공지를 읽지 않은 사용자에게 로그인 시 팝업으로 표시한다. 기본값은 false이다", defaultValue = "false")
    private boolean popup;

    @NotNull
    @Schema(description = "게시 시작 일시. 게시된 공지는 이 일시부터 사용자에게 보인다. UTC와의 차이(오프셋)를 포함한 ISO 8601 형식이어야 하며 `+09:00`, `Z` 등 어떤 오프셋이든 같은 시점으로 저장한다", example = "2026-03-10T09:00:00+09:00")
    private Instant startAt;
```

| 항목 | 관례 |
|---|---|
| 클래스 애너테이션의 순서 | `@Data` → `@NoArgsConstructor` → `@Ordered`(있을 때) → `@Schema(description = "{대상} {동작} 요청")` |
| 클래스 Javadoc | "{대상} {동작} 요청."과 null이나 생략의 뜻을 한 줄로 적는다 |
| 필드 애너테이션의 순서 | 검증(`@NotBlank`나 `@NotNull` → `@Size`) → `@Schema` → 필드 |
| 필드의 순서 | API 정의서의 요청 필드 순서이다(`title`, `content`, `type`, `classId`, `pinned`, `popup`, `startAt`, `endAt`) |
| 필수 값 | 문자열은 `@NotBlank`, 그 밖은 `@NotNull`이다. 길이는 `@Size(max = n)`만 적는다(최소 길이는 `@NotBlank`가 맡는다). 메시지를 애너테이션에 적지 않는다 |
| 선택 불리언 | 기본형 `boolean`, `@Schema(..., defaultValue = "false")`, 설명의 끝에 "기본값은 false이다" |
| 선택 값 | `@Schema(..., nullable = true)`와 설명에 null의 뜻("null이면 전체 공지이며") |
| `@Schema`의 문장 | 마침표 없는 "~다" 문장이다. 길이 제약은 괄호로 적고("제목(1~200자)"), enum은 값과 뜻을 나열하며("`` `GENERAL` ``(일반), `` `URGENT` ``(긴급), ..."), 다른 필드는 백틱으로 가리킨다("`` `startAt` `` 이후여야 한다"). 예시가 도움이 되면 `example`을 준다 |
| 일시 | 타입은 `Instant`이다. 설명에 오프셋을 포함한 ISO 8601 형식임을 적고 예시는 오프셋이 있는 값이다(`2026-03-10T09:00:00+09:00`). 둘째 일시는 "형식은 `` `startAt` ``과 같다"로 줄인다(`NoticeCreateRequest.java:51`) |
| 수정 요청 | 작성 요청의 필드를 다시 적는다(상속하거나 함께 쓰지 않는다). 수정할 수 없는 필드(`classId`)는 뺀다. 엔티티의 값이 아닌 동작 옵션(`resetReadStatus`)은 맨 끝에 둔다(`NEW:notice/service/dto/NoticeUpdateRequest.java:27-55`) |
| 두 필드의 순서 | `@Ordered(first, second, strict = true)`이다. 같은 값도 오류이다 |
| import | 이 두 파일만 `jakarta` 뒤에 빈 줄을 두고 `lombok`을 적었다(`NoticeCreateRequest.java:12-14`). 다른 파일은 빈 줄이 없다 |

### 1.13 요청 DTO: 쿼리(검색)

`NEW:notice/service/dto/NoticeSearchRequest.java:22-33`

```java
/** 공지 목록의 검색 조건(쿼리 파라미터). from, to는 게시 시작일 기준이며 요청의 시간대(X-Time-Zone 헤더)의 날짜로 해석한다. */
@Getter
@Setter
@Ordered(first = "from", second = "to")
public class NoticeSearchRequest {

    @Parameter(description = "조회할 차수의 ID. 지정하지 않으면 접근 범위 안의 모든 공지를 조회한다")
    private UUID classId;

    @Parameter(description = "제목 검색어(1~50자). 제목에 검색어가 포함된 공지를 조회하며 대소문자는 구분하지 않는다", example = "점검")
    @Size(max = 50)
    private String keyword;
```

`NEW:notice/service/dto/NoticeSearchRequest.java:41-59`

```java
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    @Parameter(description = "게시 시작일의 조회 시작 날짜(`X-Time-Zone` 헤더의 시간대의 날짜, 당일 포함). `to` 이전이어야 한다", example = "2026-03-01")
    private LocalDate from;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    @Parameter(description = "게시 시작일의 조회 종료 날짜(`X-Time-Zone` 헤더의 시간대의 날짜, 당일 포함)", example = "2026-03-31")
    private LocalDate to;

    @Parameter(description = "페이지 번호. 0부터 시작한다", schema = @Schema(type = "integer", defaultValue = "0"))
    @Min(0)
    private int page = 0;

    @Parameter(description = "한 페이지의 항목 수", schema = @Schema(type = "integer", defaultValue = "20"))
    @Min(1)
    @Max(100)
    private int size = 20;

    @SortOptions(NoticeSort.class)
    private List<String> sort;
```

| 항목 | 관례 |
|---|---|
| 클래스 애너테이션 | `@Getter` → `@Setter` → `@Ordered`(있을 때). `@Data`도 클래스의 `@Schema`도 없다. 본문 요청과 다르다 |
| 필드 애너테이션의 순서 | `@Parameter` → 검증 → 필드. 본문 요청("검증 → `@Schema`")과 반대이다. `@DateTimeFormat`만 `@Parameter` 앞에 둔다 |
| 필드의 순서 | 필터 → 기간(`from`, `to`) → `page` → `size` → `sort` |
| page, size, sort | 세 검색 요청에서 선언과 문구가 글자까지 같다(`NoticeSearchRequest.java:49-59`, `NEW:notice/service/dto/PublishedNoticeSearchRequest.java:28-38`, `NEW:notice/service/dto/NoticeHistorySearchRequest.java:15-22`). 새 검색 요청은 이 열한 줄을 그대로 옮기고 `@SortOptions`의 enum만 변경한다 |
| `sort` | `@Parameter`를 붙이지 않는다. `SortOptionsOperationCustomizer`가 `@SortOptions`의 enum을 읽어 허용 값과 기본 정렬을 문서에 넣는다. 정렬을 받지 않는 목록은 `sort` 필드를 두지 않는다 |
| 기본값 | `int page = 0`, `int size = 20`이다. 기본형이므로 `@NotNull`이 필요 없다 |
| 날짜 | `@DateTimeFormat(iso = DateTimeFormat.ISO.DATE)`와 `LocalDate`이다. 설명에 어느 시간대의 날짜인지와 당일을 포함하는지를 적는다 |
| 기간의 순서 | `@Ordered(first = "from", second = "to")`이고 `strict`는 주지 않는다. 같은 날은 하루를 조회하는 요청이다 |
| enum 필터 | enum 타입으로 받는다(`NoticeStatus status`). 값이 올바르지 않으면 Controller 단계의 400 `COMMON_TYPE_MISMATCH`이다 |
| 검색어 | `@Size(max = 50)`이다. 빈 문자열과 공백만 있는 값은 오류가 아니고 XML이 조건을 적용하지 않는다 |

### 1.14 응답 DTO

`NEW:notice/service/dto/NoticeResponse.java:13-23, 37-41`

```java
/** 담당, 전체 범위용 공지 응답. 모든 상태의 공지를 다룬다. classId가 null이면 전체 공지이다. */
@Data
@NoArgsConstructor
@Schema(description = "공지(관리용). 모든 상태의 공지를 나타낸다")
public class NoticeResponse {

    @Schema(description = "공지 ID")
    private UUID id;

    @Schema(description = "제목", example = "3월 정기 점검 안내")
    private String title;

    @Schema(description = "대상 차수의 ID. 전체 공지이면 null이다", nullable = true)
    private UUID classId;

    @Schema(description = "공지 상태. `DRAFT`(작성 중), `PUBLISHED`(게시), `ARCHIVED`(보관)")
    private NoticeStatus status;
```

| 항목 | 관례 |
|---|---|
| 클래스 애너테이션 | `@Data` → `@NoArgsConstructor` → `@Schema(description = "무엇. 무엇을 나타낸다")` |
| 필드 | 필드마다 `@Schema(description = ...)`를 붙인다. 검증 애너테이션과 기본값은 없다. 순서는 API 정의서의 응답 필드 순서와 같다(`API:1437`의 `id, title, content, type, pinned, popup, classId, status, authorId, startAt, endAt, createdAt, updatedAt`) |
| null일 수 있는 값 | `nullable = true`와 "~이면 null이다" |
| 일시 | `Instant`이다. 첫 일시 필드의 설명에 "응답의 일시는 모두 UTC(`` `Z` ``)이다"를 적고 예시는 `Z`로 끝난다(`NoticeResponse.java:46`) |
| 불리언 | 기본형 `boolean`이고 이름에 `is`가 없다 |
| enum | enum 타입 그대로 두고 설명에 값과 뜻을 나열한다. `repository.dto`의 enum을 import한다. DTO가 아는 다른 층의 타입은 enum뿐이다 |
| 다른 대상의 값 | ID(`classId`, `authorId`, `editorId`)와, 조인으로 읽은 표시용 이름(`classTitle`, `editorName`)만 둔다. 다른 응답 객체를 중첩하지 않는다 |
| JSON으로 저장한 값 | `Map<String, Object>`이다. 설명에 키를 나열한다(`NEW:notice/service/dto/NoticeHistoryResponse.java:34-35`). 엔티티에 필드를 추가하면 이 설명도 수정해야 한다 |

### 1.15 정렬 enum

`NEW:notice/service/dto/PublishedNoticeSort.java:9-24`

```java
/** 게시된 공지 목록이 허용하는 정렬. 정렬을 지정하지 않으면 상단 고정 공지가 먼저 조회되고 나머지는 게시 시작 일시의 최신순이다. */
@Getter
public enum PublishedNoticeSort implements SortOption {

    PINNED_LATEST(true, "pinned,desc", "startAt,desc"),
    LATEST(false, "startAt,desc"),
    OLDEST(false, "startAt,asc");

    private final boolean defaultSort;
    private final List<String> orders;

    PublishedNoticeSort(boolean defaultSort, String... orders) {
        this.defaultSort = defaultSort;
        this.orders = List.of(orders);
    }
}
```

- 이름은 `{Entity}Sort`, 자리는 `{모듈}.service.dto`이다. 상수 아래의 두 필드와 생성자는 두 enum에서 글자까지 같다(`NEW:notice/service/dto/NoticeSort.java:14-20`).
- 상수 하나가 허용하는 정렬 조합 하나이다. `orders`의 문자열은 API의 `sort` 파라미터에 적는 값 그대로이다(응답 필드의 이름과 소문자 방향).
- 상수의 이름은 뜻으로 짓거나(`PINNED_LATEST`, `LATEST`, `OLDEST`) `{필드}_{방향}`으로 짓는다(`CREATED_AT_DESC`).
- 기본 정렬(`true`)은 정확히 하나이다. 없으면 `SortValidator.toSortOption`이 `IllegalStateException`을 던진다(`NEW:common/paging/SortValidator.java:29-43`).
- XML의 `<when test="page.sort.name() == '상수'">`가 상수와 일대일이어야 한다. 빠진 상수가 있으면 `ORDER BY` 뒤가 비어 SQL 오류가 난다. 매퍼 테스트의 `selectList는_모든_정렬_값을_XML에서_처리한다`가 이것을 확인한다(4.2).

### 1.16 메시지 properties

`NEWRES:messages/notice.properties:1-4`

```properties
# 공지 오류 메시지(한국어, 기본)
error.NOTICE_NOT_DRAFT=작성 중인 공지만 게시하거나 삭제할 수 있습니다. (현재 상태: {status})
error.NOTICE_ALREADY_ARCHIVED=이미 보관된 공지입니다.
error.NOTICE_CREATE_FORBIDDEN=이 대상에는 공지를 작성할 수 없습니다.
```

| 항목 | 관례 |
|---|---|
| 파일 | `messages/{영역}.properties`(한국어, 기본)와 `messages/{영역}_en.properties`(영어)이다. 첫 줄은 `# {영역 이름} 오류 메시지(한국어, 기본)`과 `# {Name} error messages (English)`이다 |
| 키 | `error.{오류 코드}`이다. enum 상수와 같은 순서로 적는다. `=`의 앞뒤에 공백이 없다 |
| 값 | 한국어는 "~습니다."로 끝나는 문장이다(코드 주석과 문서의 "~다"와 다르다). 한글은 유니코드 이스케이프 없이 UTF-8로 적는다 |
| 값의 자리 | `{이름}`은 `details`의 이름이다(`{status}`). 검증 사유는 애너테이션의 속성이다(`{max}`, `{value}`, `{first}`, `{second}`). 값이 없는 자리는 그대로 남는다(`NEW:common/error/ErrorMessages.java:72-81`) |
| 기본 이름 | `{영역}`에 밑줄을 쓰지 않는다. `ErrorCodeTest`가 이름에 `_`가 없는 파일만 기본 이름으로 읽는다(`NEWTEST:common/error/ErrorCodeTest.java:75`) |
| 두 언어 | 한국어와 영어가 모두 있어야 하고, 영어가 한국어와 같으면 안 되며, `{이름}` 자리가 같아야 한다. `ErrorCodeTest`가 모든 영역의 enum에 대해 확인한다(같은 파일 26-40줄) |

### 1.17 그 밖의 파일

값만 나열한 enum은 Javadoc 없이 세 줄이다(`NEW:notice/repository/dto/NoticeStatus.java:3-5`).

```java
public enum NoticeStatus {
    DRAFT, PUBLISHED, ARCHIVED
}
```

스키마는 `NEWRES:db/schema.sql`(PostgreSQL)과 `NEWRES:db/schema-h2.sql`(H2) 두 파일에 같은 내용으로 있고, PostgreSQL에서만 쓰는 제약은 `NEWRES:db/schema-postgresql.sql`에 있다. 두 파일은 JSON 컬럼의 타입만 다르다(`BEFORE_DATA` 한 곳과 `CHOICES_JSON` 여섯 곳이 PostgreSQL은 `JSONB`, H2는 `VARCHAR`이다). 엔티티에서 JSON 컬럼은 `String`이고 XML은 변환 없이 `#{beforeData}`로 넣는다. PostgreSQL에서는 접속 URL의 `stringtype=unspecified`(`NEWRES:application.yml:59`)에 기댄다. 39개 테이블이 이미 들어 있어서 새 모듈이 테이블을 추가할 일은 대부분 없다. 수정해야 하면 두 파일을 함께 수정한다. 테이블의 모양은 다음과 같다(`NEWRES:db/schema-h2.sql:503-511`).

```sql
-- 공지 읽음
CREATE TABLE NOTICE_READ (
    ID UUID NOT NULL,
    NOTICE_ID UUID NOT NULL,
    USER_ID UUID NOT NULL,
    READ_AT TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (ID),
    UNIQUE (NOTICE_ID, USER_ID)
);
```

외래키는 파일 끝에 `ALTER TABLE {테이블} ADD CONSTRAINT FK_{테이블}_{컬럼} FOREIGN KEY ({컬럼}) REFERENCES {대상} (ID);`로 모여 있다(`schema-h2.sql:630-635`). 인덱스는 `IX_{테이블}_{번호}`이다.

---

## 2. v2 → basic 변환표

v2의 공지는 자바 21개와 XML 3개이고 테스트가 없다(v2에는 테스트 파일이 하나도 없다). basic의 공지는 자바 28개, XML 2개, 메시지 2개, 테스트 8개 클래스이다. 다른 모듈을 옮길 때는 2.1의 대응을 따라 파일을 정하고 2.2의 행을 위에서부터 적용한다. v2의 코드는 업무 로직을 참고하는 자료이고 설계 문서와 다르면 설계 문서를 따른다(2.4).

### 2.1 파일 대응

| v2 (`V2:notice/`) | basic (`NEW:notice/`) | 달라진 것 |
|---|---|---|
| `rest/NoticeController.java`(API 10개) | `rest/NoticeController.java`(9개: 관리 8개와 읽음 처리) + `rest/PublishedNoticeController.java`(2개) | 경로(`/notices`, `/published-notices`)에 따라 나누었다. 삭제 API(㊱)를 추가했다. `@Valid`를 삭제하고 `@Tag`, `@Operation`, `@ApiResponse`, `@Parameter`를 붙였다 |
| `service/NoticeService.java`(324줄, 주입 7개) | `service/NoticeService.java`(관리) + `service/PublishedNoticeService.java`(게시된 공지, 읽음 처리) + `service/NoticeAccessChecker.java` + `common/NoticeExceptions.java` + `common/NoticePermissions.java` | API의 묶음에 따라 Service를 나누고 접근 판단, 예외 생성, 권한 문자열을 따로 두었다 |
| `service/dto/NoticeCreateRequest.java` | 같은 이름 | `@AllArgsConstructor` 삭제, `Boolean isPinned` → `boolean pinned`, `OffsetDateTime` → `Instant`, `@Ordered`와 `@Schema` 추가 |
| `service/dto/NoticeUpdateRequest.java` | 같은 이름 | 위와 같다. `classId`를 삭제했다(대상은 변경할 수 없다) |
| `service/dto/NoticeSearchRequest.java` | 같은 이름 | `implements SortablePageRequest` 삭제, `Integer page`·`size` → `int`와 기본값과 `@Min`·`@Max`, `String sort` → `@SortOptions List<String> sort`, `@Ordered(from, to)`, `@Size(max = 50)`, 모든 필드에 `@Parameter` |
| `service/dto/PublishedNoticeSearchRequest.java` | 같은 이름 | 위와 같다 |
| `service/dto/NoticeHistorySearchRequest.java` | 같은 이름 | `implements PageRequest` 삭제, `int`와 기본값과 검증 |
| `service/dto/NoticeResponse.java`, `PublishedNoticeResponse.java`, `NoticeHistoryResponse.java` | 같은 이름 | `@AllArgsConstructor` 삭제, `Boolean isPinned` → `boolean pinned`, 필드마다 `@Schema` |
| (없음) | `service/dto/NoticeSort.java`, `PublishedNoticeSort.java` | 새로 두었다. v2는 Service 안의 `Map.of("startAt", "n.start_at")`였다 |
| `repository/NoticeMapper.java` | `repository/NoticeMapper.java`(관리, 변경 이력, 읽음 기록 삭제) + `repository/PublishedNoticeMapper.java`(게시된 공지 조회, 읽음 기록 저장) | 쓰는 Service에 맞춰 나누었다 |
| `repository/NoticeHistoryMapper.java`(8개 메서드) | `NoticeMapper`의 `insertHistory`, `selectHistoriesByNoticeId`, `selectHistoryCountByNoticeId`, `deleteHistoriesByNoticeId` | 테이블마다 두던 매퍼를 합쳤다. 쓰지 않는 `update`, `deleteById`, `findById`, `findByNoticeId`를 삭제했다 |
| `repository/NoticeReadMapper.java`(11개 메서드) | `PublishedNoticeMapper.insertRead`, `NoticeMapper.deleteReadsByNoticeId` | 합쳤다. 나머지 메서드를 삭제했다. `existsByNoticeIdAndUserId`는 조회 SQL의 `EXISTS (...) AS READ`와 `ON CONFLICT DO NOTHING`이 대신한다 |
| `repository/NoticeSearch.java` | `repository/dto/NoticeQueryCriteria.java` | 이름과 패키지. `page`를 포함한다. 검색어는 요청 값을 그대로 담는다 |
| (없음. 낱개 파라미터 다섯 개) | `repository/dto/PublishedNoticeQueryCriteria.java` | 새로 두었다 |
| `repository/PublishedNoticeRow.java`(`extends Notice`) | `repository/dto/PublishedNoticeEntity.java` | 상속을 삭제하고 필요한 필드만 두었다 |
| `repository/entity/Notice.java` | `repository/dto/NoticeEntity.java` | 이름과 패키지(`entity` → `dto`), `OffsetDateTime` → `Instant`, 상태를 묻는 메서드 추가 |
| `repository/entity/NoticeHistory.java` | `repository/dto/NoticeHistoryEntity.java` | 위와 같다. 조인으로 채우는 `editorName` 추가 |
| `repository/entity/NoticeRead.java` | (삭제) | 객체로 조회하지 않으므로 엔티티를 두지 않는다 |
| `repository/entity/NoticeStatus.java`, `NoticeType.java` | `repository/dto/`의 같은 이름 | 패키지만 |
| `repository/entity/NoticeHistoryAction.java` | `repository/dto/NoticeHistoryAction.java` | `CREATE, UPDATE, STATUS` → `UPDATE, PUBLISH, ARCHIVE` |
| `V2XML:notice/NoticeMapper.xml` | `mapper/notice/NoticeMapper.xml` + `mapper/notice/PublishedNoticeMapper.xml` | 2.2의 "매퍼와 SQL" |
| `V2XML:notice/NoticeHistoryMapper.xml` | `NoticeMapper.xml`의 `<!-- 변경 이력 -->` 아래 | |
| `V2XML:notice/NoticeReadMapper.xml` | `PublishedNoticeMapper.xml`의 `insertRead`, `NoticeMapper.xml`의 `deleteReadsByNoticeId` | |
| (없음. 공통 enum 하나와 Service 안의 문장) | `common/NoticeErrorCode.java`, `NEWRES:messages/notice.properties`, `notice_en.properties` | 새로 두었다 |
| (없음) | `NEWTEST:notice/` 아래 테스트 8개 클래스 | 새로 두었다 |

### 2.2 코드 수준의 변환 규칙

**매퍼와 SQL**

| v2 | basic | 위치(v2 → basic) |
|---|---|---|
| `Optional<Notice> findById(id)`와 `.orElseThrow(ApiException::notFound)` | `NoticeEntity selectById(id)`(없으면 null)와 Service의 `find{대상}OrThrow` | `V2:notice/repository/NoticeMapper.java`, `V2:notice/service/NoticeService.java:248` → `NoticeMapper.java:28`, `NoticeService.java:247-253` |
| `findById`, `findBy{X}`, `countBy{X}`, `deleteById`, `deleteBy{X}`, `search`, `countSearch`, `findPublished`, `countPublished`, `findPublishedById` | `selectById`, `select{대상}By{부모}Id`, `select{대상}CountBy{부모}Id`, `delete`, `delete{대상}By{부모}Id`, `selectList`, `selectCount`, (게시된 공지 매퍼의) `selectList`, `selectCount`, `selectVisible` | 1.7 |
| 매퍼의 default 메서드가 수정 일시를 넣는다(`update` → `updateRow`) | 매퍼에는 SQL만 둔다. 수정 일시는 Service의 private 메서드가 넣는다 | `V2:notice/repository/NoticeMapper.java:21-24` → `NoticeService.java:156-166, 191-196` |
| `update(notice)`. 조건은 ID뿐이다 | `update(notice, expectedStatus)`. 0행이면 `invalidState`. 작성자와 대상은 저장하지 않는다 | `V2:notice/service/NoticeService.java:182, 285` → `NoticeMapper.java:24`, `NoticeMapper.xml:40-52` |
| 테이블마다 매퍼가 있고 쓰지 않는 CRUD가 있다 | 쓰는 Service마다 매퍼가 있고 쓰는 메서드만 있다 | 2.1 |
| `search(@Param("f") NoticeSearch f, @Param("p") PageQuery p)`, XML은 `#{f.status}`, `#{p.limit}` | `selectList(NoticeQueryCriteria criteria)`, XML은 `#{status}`, `#{page.size}` | `V2:notice/repository/NoticeMapper.java:55-57` → `NoticeMapper.java:30-32` |
| 게시된 공지 조회에 낱개 파라미터(`userId`, `now`, `classId`, `keyword`, `p`) | `PublishedNoticeQueryCriteria` 하나 | `V2:notice/repository/NoticeMapper.java:44-48` → `PublishedNoticeMapper.java:27-30` |
| 검색어를 Service가 LIKE 패턴으로 변환한다(`PageRequest.like`: 50자를 초과하면 오류, 소문자, `%`) | 길이는 요청 DTO의 `@Size(max = 50)`, 패턴은 XML의 `<bind>` | `V2:common/PageRequest.java:43-51` → `NoticeSearchRequest.java:31-33`, `NoticeMapper.xml:84-87` |
| `<resultMap>`, `<sql id="columns">`, `is_pinned` 컬럼 | `resultType`과 컬럼 나열, `PINNED` 컬럼 | `V2XML:notice/NoticeMapper.xml:5-22` → `NoticeMapper.xml:59-75` |
| SQL이 소문자이고 INSERT가 한 줄이다 | 모두 대문자이고 컬럼과 값이 한 줄에 하나이다 | `V2XML:notice/NoticeMapper.xml:25-26` → `NoticeMapper.xml:5-36` |
| 운영자의 범위: `class.operator_id = #{f.operatorId}` | `CLASS_STAFF`에서 `STAFF_ROLE = 'OPERATOR'`인 행 | `V2XML:notice/NoticeMapper.xml:115` → `NoticeMapper.xml:80-82` |
| 다른 모듈의 이름을 ID로 모아 다시 읽는다(`userDirectory.byIds`) | 조회 SQL에서 `USERS`를 조인한다(`U.NAME AS EDITOR_NAME`) | `V2:notice/service/NoticeService.java:219` → `NoticeMapper.xml:153-167` |

**페이징과 정렬**

| v2 | basic | 위치(v2 → basic) |
|---|---|---|
| 요청 DTO가 `PageRequest`나 `SortablePageRequest`를 구현하고 `toQuery(...)`가 범위를 검사해 `ApiException.validation`을 던진다 | 요청 DTO의 `@Min(0)`, `@Min(1) @Max(100)`이 검사한다. `PageQuery.of(page, size, ...)`는 변환만 한다 | `V2:common/PageRequest.java:30-40` → `NoticeSearchRequest.java:49-56`, `NoticeService.java:71` |
| `Integer page`, `Integer size`(null이면 기본값) | `int page = 0`, `int size = 20` | `V2:notice/service/dto/NoticeHistorySearchRequest.java:14-18` → `NoticeHistorySearchRequest.java:15-22` |
| `String sort`와 `toQuery(기본 정렬, Map.of(필드, 컬럼), 보조 정렬)`, XML은 `ORDER BY ${p.orderBy}` | `@SortOptions({Entity}Sort.class) List<String> sort`와 `PageQuery.of(page, size, {Entity}Sort.class, sort)`, XML은 `<choose>` | `V2:common/SortablePageRequest.java:19-37`, `V2XML:notice/NoticeMapper.xml:98, 131` → `NoticeSearchRequest.java:58-59`, `NoticeMapper.xml:111-116` |
| `PageResponse.of(rows, query, total, this::toResponse)` | `toResponses(...)` 뒤에 `PageResponse.of(responses, queryCriteria.getPage(), total)` | `V2:notice/service/NoticeService.java:84` → `NoticeService.java:59-61` |
| `PageQuery`의 `limit`, `orderBy` | `PageQuery<S>`의 `size`, `offset`, `sort`(enum) | `V2:common/PageQuery.java:11-28` → `NEW:common/paging/PageQuery.java:14-43` |

**DTO**

| v2 | basic | 위치(v2 → basic) |
|---|---|---|
| `@Data @NoArgsConstructor @AllArgsConstructor` | `@AllArgsConstructor` 삭제. 본문 요청과 응답은 `@Data @NoArgsConstructor`, 쿼리 요청은 `@Getter @Setter` | `V2:notice/service/dto/NoticeResponse.java:14-16` → `NoticeResponse.java:14-16` |
| `Boolean isPinned`, `Boolean isPopup`과 `Boolean.TRUE.equals(...)` | `boolean pinned`, `boolean popup`과 `request.isPinned()` | `V2:notice/service/NoticeService.java:178-179` → `NoticeService.java:160-161` |
| `OffsetDateTime` | `Instant`(DB는 `TIMESTAMP WITH TIME ZONE`) | `V2:notice/repository/entity/Notice.java:40-52` → `NoticeEntity.java:40-53` |
| 응답을 전체 인자 생성자로 생성한다 | `new` 뒤에 setter를 한 줄씩 적는다 | `V2:notice/service/NoticeService.java:222-225, 314-323` → `NoticeService.java:255-271, 309-320` |
| 응답 DTO에 `@Schema`가 없고 검색 요청은 page, size, sort에만 `@Parameter`가 있다 | 모든 필드에 `@Schema`나 `@Parameter`를 붙인다(`sort`만 빼고) | 1.12~1.14 |
| 기간의 순서를 Service가 검사한다(`requirePeriod`, 목록의 from과 to 비교) | 요청 DTO의 `@Ordered(first, second[, strict = true])` | `V2:notice/service/NoticeService.java:118-120, 275-279` → `NoticeCreateRequest.java:20`, `NoticeSearchRequest.java:25` |
| Controller의 `@Valid @RequestBody` | Controller에는 `@RequestBody`만, Service 클래스에 `@Validated`, 파라미터에 `@Valid`와 `@NotNull` | `V2:notice/rest/NoticeController.java:66, 71` → `NoticeController.java:72, 81-82`, `NoticeService.java:43, 81, 94, 125` |

**접근 제어**

| v2 | basic | 위치(v2 → basic) |
|---|---|---|
| `@RequirePermission("notice:read")` | `@RequirePermission(NoticePermissions.READ)` | `V2:notice/service/NoticeService.java:71` → `NoticeService.java:51` |
| `access.myId()`, 변수 이름 `me` | `UserContextUtil.getCurrentUserId()`, 변수 이름 `currentUserId` | `V2:notice/service/NoticeService.java:239, 292` → `PublishedNoticeService.java:46` |
| `access.all(permission)`, `access.asOperator(permission)`, `access.asLearner(permission)`: 그 권한을 가진 역할의 범위 유형을 묻는다 | 권한은 `@RequirePermission`이 모든 역할을 합쳐 판단하고, 범위는 `accessChecker.is{전체 범위 역할}()`과 다른 모듈 Service의 판단 메서드로 묻는다 | `V2:security/Access.java:36-53` → `NoticeAccessChecker.java:28-57` |
| 권한은 있지만 전체 범위도 담당 범위도 아니면 403 | 목록은 빈 목록, 단건은 404, 작성은 403 `NOTICE_CREATE_FORBIDDEN` | `V2:notice/service/NoticeService.java:114-117, 245-247, 260-262` → `NoticeService.java:73-75, 83-86, 96-99` |
| 게시된 공지는 학습자 범위만 조회한다(`requireLearner`) | 권한(`notice:read`)만 확인하고, 조회할 수 있는 공지는 SQL이 정한다(전체 공지, 수강하는 차수, 운영자나 강사로 담당하는 차수) | `V2:notice/service/NoticeService.java:231-235` → `PublishedNoticeMapper.xml:7-16` |
| `classAccess.get(classId)`로 차수를 읽어 `getOperatorId()`와 비교한다 | `classService.isOperator(classId, currentUserId)`. 대상을 통째로 읽지 않고 판단을 묻는다 | `V2:notice/service/NoticeService.java:269-271` → `NoticeAccessChecker.java:56` |
| 운영자가 전체 공지를 수정, 게시, 보관하면 403(문장) | 범위 밖은 모두 같은 404(`NoticeExceptions.notFound`) | `V2:notice/service/NoticeService.java:263-266` → `NoticeService.java:127-130` |
| 없는 차수에 작성하면 404(`classAccess.get`) | 운영하는 차수가 아니므로 같은 403(`createForbidden`). 차수의 존재 여부가 드러나지 않는다 | `V2:notice/service/NoticeService.java:269` → `NoticeService.java:96-99` |
| 범위 확인 메서드가 예외를 던진다(`requireScope`, `managed`) | 판단 메서드는 `boolean`만 반환하고 Service 본문이 던진다 | `V2:notice/service/NoticeService.java:244-273` → `NoticeService.java:83-86` |

**예외와 오류 코드**

| v2 | basic | 위치(v2 → basic) |
|---|---|---|
| `ApiException.invalidState("문장")`, `ApiException.forbidden("문장")`, `ApiException.validation("endAt", "문장")` | `NoticeExceptions.notDraft(notice)`처럼 모듈의 Exceptions가 코드와 `details`로 생성한다. 문장은 메시지 파일에 있다 | `V2:notice/service/NoticeService.java:167, 197, 207, 265, 277` → `NoticeExceptions.java:18-46` |
| 상태 규칙의 위반이 모두 `INVALID_STATE`이다 | 사유마다 코드가 있다(`NOTICE_NOT_DRAFT`, `NOTICE_ALREADY_ARCHIVED`). 보관된 공지의 수정과 조회한 뒤 다른 요청이 상태를 변경한 경우만 `COMMON_INVALID_STATE`이다 | `V2:common/ErrorCode.java:14` → `NoticeErrorCode.java:8-15` |
| `ErrorCode` enum 하나가 HTTP 상태와 기본 메시지를 갖는다 | `ErrorCode` 인터페이스, 영역마다 enum, HTTP 상태는 `ApiException`, 메시지는 `messages/{영역}[_en].properties` | `V2:common/ErrorCode.java:6-42` → `NEW:common/error/ErrorCode.java`, `NoticeErrorCode.java`, `NEWRES:messages/notice.properties` |
| 오류 코드에 접두어가 없다(`NOT_FOUND`) | 영역 접두어가 있다(`COMMON_NOT_FOUND`, `NOTICE_NOT_DRAFT`) | 같은 곳 |
| 오류 응답이 `{code, message, errors[{field, reason}]}`이다 | `{code, message, details, errors[{field, value, code, reason}]}` | `V2:common/ErrorResponse.java:18-38` → `NEW:common/error/ErrorResponse.java` |

**변경 이력과 읽음 기록**

| v2 | basic | 위치(v2 → basic) |
|---|---|---|
| 작성도 이력(`CREATE`)을 남긴다 | 작성은 이력을 남기지 않는다 | `V2:notice/service/NoticeService.java:158` → `NoticeService.java:92` |
| 게시와 보관의 이력이 모두 `STATUS`이다 | `PUBLISH`, `ARCHIVE`로 나뉜다 | `V2:notice/service/NoticeService.java:286` → `NoticeService.java:219, 244` |
| `changeStatus`가 스냅샷, 저장, 이력을 감춘다 | 공개 메서드마다 스냅샷, 저장, 0행 확인, 이력의 네 단계를 그대로 적는다 | `V2:notice/service/NoticeService.java:282-287` → `NoticeService.java:211-219` |
| `snapshot`이 키 9개를 하나씩 적는다(`isPinned`, `isPopup`) | `JsonUtil.toJson(notice)`. 엔티티의 필드 13개가 그대로 키이다(`pinned`, `popup`) | `V2:notice/service/NoticeService.java:300-312` → `NoticeService.java:322-324` |
| Service가 `JsonMapper`를 주입받는다 | `JsonUtil`(static) | `V2:notice/service/NoticeService.java:66` → `NEW:common/util/JsonUtil.java:22-27` |
| 읽음 처리: 읽었는지 확인한 뒤 저장한다(`if (!notice.isRead()) insert`) | 확인 없이 `insertRead`를 부르고 SQL의 `ON CONFLICT DO NOTHING`이 중복을 넘긴다 | `V2:notice/service/NoticeService.java:95-105` → `PublishedNoticeService.java:74-85`, `PublishedNoticeMapper.xml:78-92` |
| 수정할 때 대상 차수(`classId`)를 변경할 수 있다 | 변경할 수 없다(요청에 필드가 없고 UPDATE가 저장하지 않는다) | `V2:notice/service/NoticeService.java:169-174` → `NoticeUpdateRequest.java:16-25`, `NoticeMapper.xml:38-39` |
| 삭제가 없다 | 작성 중인 공지를 이력과 함께 삭제한다 | → `NoticeService.java:168-189` |

**시각, 시간대, 이름**

| v2 | basic | 위치(v2 → basic) |
|---|---|---|
| `private static final ZoneId KST`와 `atStartOfDay(KST)`, `spring.jackson.time-zone: Asia/Seoul` | `RequestContextUtil.getTimeZone()`(`X-Time-Zone` 헤더, 기본은 `app.default-time-zone`). Jackson의 시간대는 정하지 않고 응답은 UTC이다 | `V2:notice/service/NoticeService.java:56, 127-128` → `NoticeService.java:70` |
| Service의 필드 `noticeMapper`, `noticeReadMapper`, `noticeHistoryMapper` | 매퍼가 하나이므로 `mapper` | `V2:notice/service/NoticeService.java:60-62` → `NoticeService.java:48` |
| 메서드 이름 `list`, `listPublished`, `getPublished`, `histories` | `search`, (게시된 공지 Service의) `search`, `get`, `searchHistories` | `V2:notice/rest/NoticeController.java:38-90` → `NoticeController.java:54-130` |
| private 메서드 `managed`, `visible`, `history`, `snapshot`, `toPublished` | `findNoticeOrThrow`, `mapper.selectVisible`의 null 확인, `insertHistory`, `toSnapshot`, `toResponse` | 1.2 |
| 변수 이름 `row`, `rows`, `f`, `p`, `n` | 대상 이름(`notice`, `notices`), `criteria`, `page` | |
| 주석과 메시지의 말(게시 기간을 가리키는 옛 표현, "바꾸다", "나온다") | RULES.md의 "글의 규칙"의 말(게시 기간, 변경하다, 조회된다) | |

### 2.3 공통과 보안 기반의 대응

| v2 | basic | 달라진 것 |
|---|---|---|
| `common/ApiException.java` | `common/error/ApiException.java` | 문장을 받는 생성 방법이 없어지고 코드와 `detail(name, value)`로 생성한다. HTTP 상태를 예외가 갖는다 |
| `common/ErrorCode.java`(enum) | `common/error/ErrorCode.java`(인터페이스), `CommonErrorCode.java`, `ErrorMessages.java`, 모듈의 enum | 2.2의 "예외와 오류 코드" |
| `common/ErrorResponse.java` | `common/error/ErrorResponse.java` | `details`와 `errors[].value`, `errors[].code` 추가 |
| `common/GlobalExceptionHandler.java` | `common/web/GlobalExceptionHandler.java` | Service의 검증 실패(`ConstraintViolationException`)를 처리하고 사유 코드를 애너테이션 이름에서 정한다 |
| `common/OpenApiConfig.java` | `common/web/OpenApiConfig.java`, `CommonErrorResponsesCustomizer.java`, `CommonRequestHeadersCustomizer.java`, `common/paging/SortOptionsOperationCustomizer.java` | 공통 오류, 공통 헤더, 허용 정렬을 문서에 자동으로 넣는다 |
| `common/PageQuery.java`, `PageResponse.java` | `common/paging/`의 같은 이름 | `PageQuery`가 정렬 enum을 갖는다. `PageResponse.of`가 변환 함수를 받지 않는다 |
| `common/PageRequest.java`, `SortablePageRequest.java` | (삭제) | 요청 DTO의 검증 애너테이션, `SortOption`, `SortValidator`, `@SortOptions`가 대신한다 |
| `common/UuidV7.java`, `UuidTypeHandler.java` | `common/util/`의 같은 이름 | 패키지만. `mybatis.type-handlers-package`도 `com.example.lms.common.util`로 변경되었다 |
| (없음) | `common/util/JsonUtil.java`, `common/validation/Ordered*.java`, `SortOptions*.java`, `common/web/RequestContextUtil.java`, `RequestLocaleContextResolver.java`, `MessageConfig.java` | 새로 두었다 |
| `common/ChoicesJson.java`, `QuestionRules.java`, `common/type/QuestionType.java`, `SurveyQuestionType.java` | (없음) | 문항에 관한 업무 코드이다. `common` 바로 아래에는 클래스를 두지 않으므로 옮길 자리를 정해야 한다(Q17) |
| `common/CsvFiles.java`, `ExportRequest.java`, `ImportRequest.java`, `ImportResult.java`, `MultipartBindingAdvice.java` | (없음) | 추출과 가져오기의 기반이다. basic에는 없다(Q16) |
| `security/Access.java`(빈), `Auth.java`(static) | `security/UserContextUtil.java`(현재 사용자), `PermissionChecker.java`(권한), 모듈의 `{Entity}AccessChecker`(범위) | `Access`의 `asOperator`, `requireStaff`, `canAccessProject` 같은 범위 메서드는 그 대상을 가진 모듈의 `{Entity}AccessChecker`와 Service의 판단 메서드로 옮긴다 |
| `security/PermissionAdvisorConfig.java`(자체 어드바이저) | `security/MethodSecurityConfig.java`, `PermissionDeniedHandler.java` | `@RequirePermission`이 `@PreAuthorize`의 메타 애너테이션이다 |
| `security/PublicApi.java` | (없음) | 권한 선언 없이 인증만 요구하거나 인증 없이 부르는 메서드의 표현이 없다(Q9) |
| `security/AuthContextLoader.java`, `CurrentUser.java`, `JwtService.java`, `RequirePermission.java`, `Roles.java`, `SecurityConfig.java` | 같은 이름 | |
| `classes/service/ClassAccess.java`(`get(classId)`가 차수를 반환) | `classes/service/ClassService.java`의 판단 메서드(`isOperator`) | 판단만 필요하면 대상을 읽지 않고 판단을 묻는다 |
| `identity/service/UserDirectory.java`(`byIds`, `name`, `loadCurrentUser` 등) | 표시용 이름은 SQL의 JOIN, 현재 사용자의 조회는 `UserContextUtil.loadCurrentUser`(빈 구현) | Q8 |
| `application.yml`의 `spring.jackson.time-zone` | (삭제). `spring.messages.basename`, `app.default-time-zone` 추가 | |

### 2.4 옮길 때 v2를 그대로 따르면 안 되는 곳

공지에서 v2의 동작이 설계 문서와 달랐던 곳이다. 다른 모듈도 같은 종류의 차이가 있을 가능성이 높으므로 먼저 확인한다(공지 밖의 모듈은 이 문서에서 대조하지 않았다).

| 종류 | 공지에서의 차이 |
|---|---|
| 담당자의 저장 | v2는 차수에 운영자가 한 명(`class.operator_id`)이다. 설계 문서와 basic은 `CLASS_STAFF`에 여러 명이다 |
| 접근 범위의 판단 | v2는 그 권한을 가진 역할의 범위 유형으로 판단하고 유형이 없으면 403이다. 설계 문서는 권한을 합쳐 판단하고 범위는 역할의 보유와 담당 지정으로 판단한다(`API` 6.2) |
| 범위 밖의 응답 | v2는 쓰기에서 403을 반환하는 곳이 있다. 설계 문서는 범위 밖과 없는 대상이 같은 404이다 |
| 오류 응답 | v2는 접두어 없는 코드와 문장이다. 설계 문서는 접두어, `details`, `errors[].value`와 `code`가 있다(`API` 1.3) |
| 불리언의 이름 | v2는 `isPinned`, `is_pinned`이다. 설계 문서는 `pinned`이다 |
| 일시와 시간대 | v2는 KST 고정이고 `OffsetDateTime`이다. 설계 문서는 요청의 시간대와 UTC 응답이다 |
| 정렬 | v2는 허용한 필드에 방향을 자유롭게 붙인다(관리 목록은 `startAt`, `createdAt`, `updatedAt`. `V2:notice/service/NoticeService.java:129-130`). 설계 문서는 API마다 허용하는 조합이 정해져 있다(관리 목록은 `createdAt,desc`만이다. `API:1434`) |
| 이력 | v2는 작성도 이력을 남기고 상태 변경이 한 종류이다 |
| 빠진 API | v2에는 삭제(㊱)가 없다 |
| 동시 요청 | v2는 조회한 뒤 다른 요청이 상태를 변경한 경우를 확인하지 않는다 |

---

## 3. 공통 기반의 사용법

### 3.1 오류: ApiException, ErrorCode, 메시지 파일

세 가지가 나뉘어 있다. 오류 코드 enum은 이름만 갖고(`NEW:common/error/ErrorCode.java`), HTTP 상태는 `ApiException`이 갖고, 문장은 메시지 파일이 갖는다. 응답으로 변환하는 일은 `GlobalExceptionHandler`와 `ErrorMessages`가 한다.

| 하려는 것 | 쓰는 방법 | 위치 |
|---|---|---|
| 400 업무 규칙 위반 | `new ApiException({Entity}ErrorCode.X).detail("이름", 값)` | `NEW:common/error/ApiException.java:33-35, 49-54` |
| 403 권한 없음 | 직접 생성하지 않는다. `@RequirePermission`이 `details.permission`과 함께 생성한다 | `ApiException.java:69-71` |
| 403 사유가 따로 있는 경우 | `ApiException.forbidden({Entity}ErrorCode.X).detail(...)` | `ApiException.java:74-76` |
| 404 대상 없음, 범위 밖 | `ApiException.notFound("{entity}Id", id)` | `ApiException.java:88-90` |
| 400 필드 하나의 검증 실패(애너테이션으로 표현할 수 없을 때) | `ApiException.validation(field, value, 사유 코드[, params])` | `ApiException.java:98-106` |
| 401 | 직접 생성하지 않는다. 필터와 `UserContextUtil.getCurrentUser()`가 생성한다 | `ApiException.java:60-62` |

지켜지는 것:

- Service는 위의 생성 방법을 직접 쓰지 않고 `{Entity}Exceptions`의 메서드만 부른다(1.4).
- `detail(name, value)`는 값이 null이면 붙이지 않는다. `details`가 비면 응답에서 `details`가 빠진다(`NEW:common/error/ErrorMessages.java:35`, `NEW:common/error/ErrorResponse.java:14`).
- 메시지의 키는 `error.{enum 상수 이름}`이다(`ErrorCode.getMessageKey()`). 메시지의 `{이름}` 자리는 `details`에서 같은 이름의 값으로 채운다. 그래서 메시지에 값을 넣으려면 `detail`의 이름과 메시지의 `{이름}`을 같게 한다(`NoticeExceptions.java:31-32`의 `status`와 `notice.properties:2`의 `{status}`).
- 메시지 파일에 키가 없거나 `spring.messages.basename`에 파일이 없으면 예외가 아니라 키 문자열(`error.NOTICE_NOT_DRAFT`)이 `message`로 응답에 포함된다(`ErrorMessages.java:73`).
- 401과 500에는 `details`를 붙이지 않는다. 404에는 찾으려던 ID만 붙인다(`ApiException.java:16-18`).
- 검증 오류의 `value`는 필드 이름에 password, secret, token이 들어 있으면 포함하지 않고, 100자를 초과하면 자른다(`ErrorMessages.java:84-96`). 새 요청 DTO의 필드 이름을 지을 때 알아야 한다.
- DB의 제약 위반(`DataIntegrityViolationException`)은 400 `COMMON_VALIDATION_FAILED`이고 `errors[0]`은 필드 `body`, 사유 `COMMON_CONSTRAINT_VIOLATION`이다(`NEW:common/web/GlobalExceptionHandler.java:176-180`). 업무 규칙으로 막아야 할 중복이나 없는 부모를 이 오류에 맡기면 사용자는 무엇이 잘못되었는지 알 수 없다.
- 처리기가 없는 예외는 500 `COMMON_INTERNAL_ERROR`이다. 멀티파트 요청의 오류(파일 크기 초과, 파일 누락)를 처리하는 곳이 없다(Q16).

### 3.2 페이징과 정렬: PageQuery, PageResponse, SortOption, @SortOptions, SortValidator

새 목록 API 하나에 필요한 것은 다음 다섯 가지이다.

| 순서 | 할 일 | 공지의 예 |
|---|---|---|
| 1 | 정렬 enum을 `service.dto`에 둔다(정렬을 받지 않으면 생략) | `PublishedNoticeSort.java:9-24` |
| 2 | 검색 요청에 page, size, sort 열한 줄을 옮기고 `@SortOptions`의 enum을 적는다 | `NoticeSearchRequest.java:49-59` |
| 3 | 조회 조건에 `private PageQuery<? extends SortOption> page;`를 둔다 | `NoticeQueryCriteria.java:34-35` |
| 4 | Service가 `PageQuery.of(request.getPage(), request.getSize(), {Entity}Sort.class, request.getSort())`를 넣고 `PageResponse.of(responses, queryCriteria.getPage(), total)`로 반환한다 | `NoticeService.java:71, 61` |
| 5 | XML에 `<choose>`의 `<when>`을 상수마다 두고 `, {별칭}.ID DESC`와 `LIMIT #{page.size} OFFSET #{page.offset}`을 붙인다 | `NoticeMapper.xml:111-116` |

동작:

- `@SortOptions(enum)`은 요청 객체를 검증할 때(`@Valid`) 요청의 `sort`가 enum의 어느 한 조합과 순서까지 같은지 검사한다. 다르면 필드 `sort`의 오류이고 사유는 `COMMON_SORT_NOT_ALLOWED`이다. 메시지의 `{requested}`, `{allowed}`에 요청한 정렬과 허용하는 조합이 들어간다(`NEW:common/paging/SortValidator.java:49-68`).
- `PageQuery.of`는 검증을 통과한 값을 enum으로 변환한다. API 요청 시 `sort` 파라미터가 누락된 경우 기본 정렬(`defaultSort = true`)을 쓴다(`SortValidator.java:29-43`).
- 방향을 생략하면 `asc`이다. `sort=a,desc`가 하나만 오면 스프링이 쉼표에서 나누어 주므로 `SortValidator.normalize`가 다시 맞춘다(`SortValidator.java:70-100`). 요청 DTO의 `sort`는 반드시 `List<String>`이다.
- 정렬을 받지 않는 목록은 `PageQuery.of(page, size)`가 `PageQuery<Void>`를 반환하고 매퍼는 `@Param("page") PageQuery<Void> page`로 받는다(`NEW:common/paging/PageQuery.java:41-43`, `NoticeMapper.java:39-40`).
- `PageResponse`의 필드는 `items`, `page`, `size`, `totalElements`, `totalPages`이고 `totalPages`는 `of`가 계산한다(`NEW:common/paging/PageResponse.java:34-38`).
- 페이지의 범위(0 이상, 1~100)는 `PageQuery`가 아니라 요청 DTO의 `@Min`, `@Max`가 검사한다. 다른 모듈의 Service를 직접 불러도 `@Valid`가 적용되므로 범위 밖의 값은 들어오지 않는다.

### 3.3 검증: @Ordered와 사유 코드

- `@Ordered(first = "a", second = "b"[, strict = true])`는 클래스에 붙인다. 둘 중 하나가 null이면 검사하지 않는다(필수 여부는 각 필드의 `@NotNull`이 정한다). 두 필드는 같은 `Comparable` 타입이어야 한다. 위반은 `second` 필드의 오류이고 사유는 `COMMON_ORDERED`이다. 한 클래스에 여러 번 붙일 수 있다(`NEW:common/validation/Ordered.java:12-51`, `NEW:common/validation/OrderedValidator.java:24-43`).
- 사유 코드는 애너테이션의 이름에서 정해진다. `GlobalExceptionHandler`가 제약 애너테이션의 클래스 이름을 대문자와 밑줄로 변환해 `COMMON_`을 붙이고, 그 이름이 `CommonErrorCode`에 있으면 메시지 파일의 문장을, 없으면 Bean Validation의 기본 문장을 쓴다(`GlobalExceptionHandler.java:136-143`).

| 애너테이션 | 사유 코드 | `CommonErrorCode`와 메시지 |
|---|---|---|
| `@NotNull` | `COMMON_NOT_NULL` | 있다 |
| `@NotBlank` | `COMMON_NOT_BLANK` | 있다 |
| `@Size(max = n)` | `COMMON_SIZE` | 있다. 메시지는 `{max}`만 쓴다("{max}자 이하여야 합니다.") |
| `@Min(n)`, `@Max(n)` | `COMMON_MIN`, `COMMON_MAX` | 있다. 메시지는 `{value}`를 쓴다 |
| `@Ordered` | `COMMON_ORDERED` | 있다 |
| `@SortOptions` | `COMMON_SORT_NOT_ALLOWED` | 있다 |
| `@NotEmpty`, `@Email`, `@Pattern`, `@Positive`, `@PositiveOrZero`, `@DecimalMin`, `@DecimalMax`, `@Future`, `@AssertTrue` 등 | `COMMON_NOT_EMPTY`, `COMMON_EMAIL`, `COMMON_PATTERN`, ... | 없다. 설계 문서의 사유 코드 표(`API` 1.3)에 없는 코드가 응답에 포함되고, 사유 문장은 메시지 파일이 아니라 Bean Validation의 기본 문장이다 |

그래서 새 모듈은 표의 위쪽 여섯 가지만 쓴다. 0~100 같은 범위는 `@Min(0) @Max(100)`으로 적는다. `@Size(min = 1, max = n)`처럼 최소 길이를 주면 메시지가 `{max}`만 말하므로 최소 길이 위반의 사유가 맞지 않는다. 다른 제약이 꼭 필요하면 `CommonErrorCode`와 `common.properties`, `common_en.properties`에 함께 추가하고 설계 문서의 표도 수정해야 한다(Q13).

- 형식 오류는 Controller 단계에서 난다. 쿼리 값의 형식이 올바르지 않으면 그 필드의 `COMMON_TYPE_MISMATCH`, 본문을 읽을 수 없으면 필드 `body`의 `COMMON_BODY_UNREADABLE`이다(`GlobalExceptionHandler.java:110-114, 160-174`). 본문의 enum 값이나 일시의 형식이 올바르지 않을 때도 `body`의 `COMMON_BODY_UNREADABLE`이고 어느 필드인지는 응답에 없다.
- Service 검증의 위반 경로는 `{메서드}.{파라미터}.{필드}`이고 응답의 `field`는 필드 부분만이다. 파라미터 자체의 위반(`@NotNull UUID noticeId`)은 파라미터 이름이다(`GlobalExceptionHandler.java:86-91`). 테스트는 경로 전체로 단언한다(4.1).

### 3.4 요청의 맥락과 권한: RequestContextUtil, UserContextUtil, PermissionChecker, @RequirePermission

| 클래스 | 메서드 | 동작 | 위치 |
|---|---|---|---|
| `RequestContextUtil` | `getTimeZone()` | `X-Time-Zone` 헤더의 시간대. 없으면 `app.default-time-zone`. 값이 시간대 ID가 아니면 읽는 시점에 400(`COMMON_TYPE_MISMATCH`, 필드 `X-Time-Zone`) | `NEW:common/web/RequestContextUtil.java:24-26`, `NEW:common/web/RequestLocaleContextResolver.java:55-61` |
| `UserContextUtil` | `getCurrentUser()`, `getCurrentUserId()` | 인증 정보의 `CurrentUser`. 인증되지 않았거나 요청 밖(배치 등)이면 401 | `NEW:security/UserContextUtil.java:22-32` |
| `CurrentUser` | `has(permission)`, `hasRole(roleCode)`, `permissions()` | 권한은 모든 역할의 합집합으로 판단한다. `hasRole`은 `permissionsByRole`에 그 역할의 키가 있는지로 판단한다 | `NEW:security/CurrentUser.java:42-52` |
| `PermissionChecker` | `hasPermission(p)`, `requirePermission(p)` | 현재 사용자에게 권한이 있는지. 없으면 403과 `details.permission` | `NEW:security/PermissionChecker.java:16-25` |
| `@RequirePermission(상수)` | Service 공개 메서드에 붙인다 | `@PreAuthorize("hasAuthority('{value}')")`의 메타 애너테이션이다. 인증되지 않았으면 401, 권한이 없으면 403이다 | `NEW:security/RequirePermission.java:20-27`, `NEW:security/PermissionDeniedHandler.java:19-29` |

지켜지는 것과 주의할 것:

- 시간대는 `createQueryCriteria`처럼 날짜를 시점으로 변환하는 자리에서만 읽는다(`NoticeService.java:70`). 날짜를 받지 않는 API는 읽지 않으므로 헤더의 값이 올바르지 않아도 오류가 나지 않는다.
- 현재 사용자는 Service와 `{Entity}AccessChecker`가 `UserContextUtil`로 직접 읽는다. Controller가 읽어 파라미터로 넘기지 않는다.
- 다른 모듈의 Service에는 누구에 대해 묻는지를 넘긴다(`classService.isOperator(classId, UserContextUtil.getCurrentUserId())`). 그 Service는 현재 사용자를 읽지 않지만 `@RequirePermission`은 현재 사용자에게 적용된다(1.3).
- `UserContextUtil.getCurrentUser()`와 `@RequirePermission`은 인증 정보가 있어야 한다. 사용자의 요청이 아닌 실행(배치, 이벤트 처리)이 Service를 부르는 방법은 basic에 없다(Q10).
- 권한 선언 없이 인증만 요구하는 메서드의 표현도 없다(Q9).
- `UserContextUtil.loadCurrentUser`는 `return null;`인 빈 구현이다(`UserContextUtil.java:37-39`). 그래서 실제 토큰으로는 인증되지 않고, 테스트는 인증 객체를 직접 넣는다(4.1, 4.3).

### 3.5 JsonUtil, UuidV7, UuidTypeHandler

- `JsonUtil.toJson(value)`와 `JsonUtil.toMap(json)`은 코드 안에서 값을 JSON 문자열로 저장하고 읽을 때 쓴다. API의 `JsonMapper` 빈과 별개의 기본 설정이다(`NEW:common/util/JsonUtil.java:14-29`). 일시는 UTC의 ISO 8601 문자열, UUID와 enum은 문자열로 저장된다(`NEWTEST:notice/service/NoticeServiceTest.java:757-763`이 확인한다). 엔티티의 getter가 모두 키가 되므로 값이 아닌 메서드에는 `@JsonIgnore`를 붙인다(1.9).
- `UuidV7.next()`는 엔티티의 `id` 필드 초기화에서 불린다. 그래서 id는 INSERT할 때가 아니라 `new {Entity}()`를 하는 순간에 정해지고, 생성 일시와 수정 일시도 같다(`NoticeEntity.java:17, 50, 53`). Service는 `insert` 전에 id를 따로 넣지 않고, 저장한 뒤 같은 객체의 id로 응답을 생성한다. 엔티티 없이 넣는 행은 Service가 `UuidV7.next()`를 직접 불러 넘긴다(`PublishedNoticeService.java:84`).
- UUIDv7은 앞의 48비트가 밀리초 시각, 그다음이 버전과 순번 12비트이고 나머지는 난수이다(`NEW:common/util/UuidV7.java`). 이식이 끝난 뒤 수정해, 한 서버(JVM) 안에서는 같은 밀리초에 생성한 ID도 생성한 순서대로 커진다(이식할 때는 순서가 무작위였고 아래의 주의는 그때 적은 것이다). 정렬의 끝에 붙이는 `ID DESC`는 순서를 고정하는 용도이고, 테스트에서 순서를 확인할 때는 일시를 다르게 넣는다.
- 수정 일시는 저장 직전에 Service가 `notice.setUpdatedAt(Instant.now())`로 넣는다(`NoticeService.java:164, 194`).
- `UuidTypeHandler`는 `mybatis.type-handlers-package`(`NEWRES:application.yml:28`)로 자동 등록된다. XML에서 UUID에 `jdbcType`이나 `typeHandler`를 적지 않는다. enum은 MyBatis의 기본 처리로 이름이 저장되고, `Instant`도 따로 적는 것이 없다.

### 3.6 API 문서의 공통 처리

| 클래스 | 자동으로 하는 일 | 새 모듈이 할 일 |
|---|---|---|
| `CommonErrorResponsesCustomizer` | 모든 API에 400, 401, 403을 넣고 경로에 `{`가 있는 API에 404를 넣는다. Controller가 적은 400은 공통 설명 뒤에 덧붙인다(`NEW:common/web/CommonErrorResponsesCustomizer.java:42-55`) | Controller에는 그 API에서만 나는 400만 `@ApiResponse`로 적는다. 403과 404는 적지 않는다(1.1) |
| `CommonRequestHeadersCustomizer` | 모든 API에 `Accept-Language`, `X-Time-Zone` 헤더를 넣는다(`NEW:common/web/CommonRequestHeadersCustomizer.java:26-34`) | 없다. 요청 DTO에 언어나 시간대 필드를 두지 않는다 |
| `SortOptionsOperationCustomizer` | 요청 객체의 `@SortOptions` 필드를 찾아 그 이름의 쿼리 파라미터에 허용 값, 허용 조합, 기본값을 넣는다(`NEW:common/paging/SortOptionsOperationCustomizer.java:42-55`) | `sort` 필드에 `@Parameter`를 붙이지 않는다 |
| `OpenApiConfig` | 문서의 머리말, 태그의 이름과 설명, 보안 스킴을 둔다(`NEW:common/web/OpenApiConfig.java:16-64`) | 태그 상수와 설명을 추가한다(3.7) |

경로에 ID가 없는 API가 404를 반환하면(본문의 ID로 대상을 찾는 작성 API 등) 문서에 404가 자동으로 들어가지 않는다. 공지에는 그런 API가 없어서 적는 방법의 예가 없다(Q14).

### 3.7 새 모듈을 추가할 때 손대야 하는 공통 파일

자동으로 적용되므로 손대지 않아도 되는 것:

| 대상 | 이유 |
|---|---|
| 매퍼 XML | `mybatis.mapper-locations: classpath:mapper/**/*.xml`(`NEWRES:application.yml:27`). `mapper/{모듈}/`에 두면 된다 |
| 매퍼 인터페이스, Service, Controller, `{Entity}AccessChecker` | `@Mapper`, `@Service`, `@RestController`, `@Component`를 `LmsApplication`의 패키지 아래에서 찾는다 |
| UUID의 변환, 컬럼과 필드의 이름 맞춤 | `type-handlers-package`, `map-underscore-to-camel-case`(`application.yml:28-30`) |
| 공통 오류, 공통 헤더, 허용 정렬의 문서 | 3.6의 세 클래스 |
| 메시지의 유무 검사 | `ErrorCodeTest`가 `com.example.lms` 아래의 모든 `ErrorCode` enum과 `messages/*.properties`를 읽는다(`NEWTEST:common/error/ErrorCodeTest.java:54-86`) |
| 테이블 | 39개 테이블이 `schema.sql`, `schema-h2.sql`에 이미 있다 |

손대야 하는 것:

| 파일 | 수정할 곳 | 수정하지 않으면 |
|---|---|---|
| `NEWRES:application.yml:6` | `spring.messages.basename`에 `messages/{영역}`을 추가한다(쉼표로 잇는다) | 응답의 `message`가 키 문자열(`error.X`)이 된다. `ErrorCodeTest`는 이 설정을 읽지 않고 파일을 직접 찾으므로 통과한다. 모듈의 오류 응답 테스트가 `message`의 문장을 단언해야 드러난다 |
| `NEWRES:messages/{영역}.properties`, `{영역}_en.properties` | 새로 둔다(1.16) | `ErrorCodeTest`가 실패한다 |
| `NEW:common/web/OpenApiConfig.java:61-63` | 태그 상수 `TAG_{이름}`을 추가한다 | Controller의 `@Tag(name = OpenApiConfig.TAG_X)`가 컴파일되지 않는다 |
| `OpenApiConfig.java:34-52` | `tags`에 `@Tag(name, description)`을 추가한다. 설명은 "무엇을 한다."와 규칙의 목록이다 | 태그의 설명이 문서에 없다 |
| `OpenApiConfig.java:24` | 머리말의 영역 접두어 목록("`COMMON_` 공통, `NOTICE_` 공지")에 접두어를 추가한다 | 문서의 설명이 실제와 달라진다 |
| `NEWTEST:notice/rest/NoticeApiDocsTest.java:111` | 문서의 태그가 정확히 "게시된 공지", "공지 관리" 둘인지 단언한다(`containsInAnyOrder`). `OpenApiConfig`에 태그를 추가하면 이 단언을 함께 수정해야 한다 | 공지의 테스트가 실패한다(실행하지 않고 코드로 판단했다) |
| `NEW:common/error/CommonErrorCode.java`, `NEWRES:messages/common.properties`, `common_en.properties` | 새 제약 애너테이션이나 새 공통 오류를 쓸 때만 추가한다(3.3) | 설계 문서에 없는 사유 코드가 응답에 포함된다 |
| `NEW:security/Roles.java` | 역할 상수 아홉 개가 이미 있다. 없는 역할을 쓸 때만 추가한다 | |
| `NEW:security/SecurityConfig.java:44-45` | 인증 없이 부르는 경로가 있을 때만 `permitAll`에 추가한다 | 401이 된다 |
| `NEWRES:db/schema.sql`, `schema-h2.sql` | 컬럼이나 제약을 변경해야 할 때만 두 파일을 함께 수정한다 | |
| 다른 모듈의 Service(`classes/service/ClassService.java` 등) | 다른 모듈에 물어야 하는 판단이 없으면 그 모듈에 판단 메서드를 추가한다 | |
| `lms-api-basic\CLAUDE.md`, 테스트 목록(`testlist-*.txt`) | 패키지 구조, "아직 구현하지 않은 것", 테스트와 유스케이스의 대응 | |

여러 에이전트가 모듈을 나누어 동시에 작업하면 위 표의 `application.yml`, `OpenApiConfig`, `NoticeApiDocsTest`, `CommonErrorCode`, `common*.properties`, 다른 모듈의 Service가 서로 겹친다. 모듈을 작성하는 쪽은 이 파일들을 수정하지 않고 필요한 변경을 보고하며, 한 곳에서 모아 반영하는 방식을 제안한다(Q15).

`application.yml`에는 지금 쓰는 코드가 없는 설정이 있다. `app.seed.*`, `app.upload-dir`, `spring.servlet.multipart.*`이다(main 코드에서 읽는 것은 `app.default-time-zone`과 `app.jwt.*`뿐이다). `LmsApplication`의 `@EnableScheduling`도 `@Scheduled`가 붙은 코드 없이 있다. v2에서 넘어온 것으로 보이며 파일 업로드와 배치를 옮길 때 쓰일 자리이다.

---

## 4. 테스트 작성법

NEW의 테스트는 16개 클래스 171개이다(`@Test`를 세었다. 실행하지는 않았다). 공지가 8개 클래스 138개, 차수가 2개 클래스 4개, 공통과 보안이 6개 클래스 29개이다.

| 묶음 | 클래스(테스트 수) | 자리 |
|---|---|---|
| Service | `NoticeServiceTest`(66), `PublishedNoticeServiceTest`(21), `ClassServiceTest`(3) | `{모듈}/service` |
| 매퍼 | `NoticeMapperTest`(24), `PublishedNoticeMapperTest`(14), `ClassMapperTest`(1) | `{모듈}/repository` |
| E2E | `NoticeE2ETest`(4), `PublishedNoticeE2ETest`(1) | `{모듈}`(모듈의 최상위 패키지) |
| 오류 응답, API 문서 | `NoticeErrorResponseTest`(5), `NoticeApiDocsTest`(3) | `{모듈}/rest` |
| 공통 동작 | `ValidationErrorResponseTest`(6), `TimeFormatTest`(5) | `common/web` |
| 순수 단위 | `SortValidatorTest`(11), `OrderedTest`(3), `PermissionCheckerTest`(3), `ErrorCodeTest`(1) | 대상 클래스의 패키지 |

### 4.0 모든 테스트에 공통인 것

| 항목 | 관례 | 근거 |
|---|---|---|
| 클래스 | package-private이다(`class NoticeServiceTest`). 클래스 Javadoc에 무엇을 확인하고 무엇은 다른 테스트가 확인하는지를 적는다 | `NEWTEST:notice/service/NoticeServiceTest.java:68-74` |
| 클래스 이름 | 프로젝트 전체에서 겹치지 않아야 한다. 테스트 목록 도구가 파일 이름을 클래스의 키로 쓴다 | `C:\Users\wharu\AppData\Local\Temp\claude\s\873004704476\scratchpad\peek\test_table.py:24-26` |
| 메서드 이름 | 밑줄로 이은 한글 문장이고 "~다"로 끝난다. `void`이고 `public`을 붙이지 않는다 | 모든 테스트 |
| `@BeforeEach`의 이름 | 전제를 서술하는 한글 문장이다(`공지_관리자이고_저장은_성공한다`, `공지를_보고_읽을_권한이_있다`, `차수를_조회할_권한이_있다`, `권한이_있는_사용자로_로그인한다`). 기술적인 준비는 영어이다(`setUp`, `setDefaultTimeZone`, `clear`) | `NoticeServiceTest.java:92-102`, `NEWTEST:notice/service/PublishedNoticeServiceTest.java:67-75` |
| 단계 주석 | `//1. 작성 중인 공지 준비`처럼 명사형이다. 확인 단계는 "~는지 확인", "~인지 확인"으로 끝난다. 단계가 하나뿐이어도 `//1.`을 적는다 | `NoticeServiceTest.java:776-787` |
| 보충 주석 | 단계 안의 이유는 `// `와 마침표 없는 "~다" 문장으로 적는다 | `NoticeServiceTest.java:506, 508, 521` |
| 단언 | AssertJ이다(`assertThat`, `assertThatThrownBy(...).isInstanceOfSatisfying(...)`, `extracting(...).containsExactly(tuple(...))`). MockMvc의 응답은 `jsonPath(...).value(...)`와 hamcrest의 `contains`로 단언한다 | `NoticeServiceTest.java:146-148`, `NEWTEST:notice/NoticeE2ETest.java:61-67, 89` |
| 목 | `@MockitoBean`, `when(...).thenReturn(...)`, `verify(...)`, `verify(..., never())`, `ArgumentCaptor`이다 | `NoticeServiceTest.java:86-90, 316-324` |
| 고정 값 | 현재 사용자는 `UUID.fromString("019b0000-0000-7000-8000-000000000001")`, 일시는 `Instant.parse("2026-03-01T00:00:00Z")` 같은 상수이다. 그 밖의 ID는 `UUID.randomUUID()`이다 | `NoticeServiceTest.java:76-78` |
| 경계값 | 한 테스트에서 양쪽을 확인한다(51자는 오류, 50자는 통과) | `NoticeServiceTest.java:270-280` |
| 헬퍼 | 클래스의 끝에 둔다. 한 묶음만 쓰는 헬퍼는 그 `@Nested` 클래스의 끝에 둔다. 준비 헬퍼의 이름은 준비하는 것의 이름이다(`notice(status)`, `classNotice(classId)`, `operatingClass()`, `fullNotice()`) | `NoticeServiceTest.java:309-324, 525-547, 1055-1161` |
| 테스트하지 않는 것 | 애너테이션의 유무, 스프링과 Jackson의 기본 동작(CLAUDE.md의 규칙) | |

테스트 목록 도구(`test_table.py`)가 소스를 읽는 방식 때문에 지켜야 하는 모양이 있다. `@Nested` 클래스는 한 단계만 두고 4칸 들여쓰기의 `class 이름 {`으로 적는다. 테스트 메서드는 `@Test` 다음에 `void 이름(`으로 적는다. 테스트 목록의 입력은 `클래스.메서드`나 `클래스.묶음.메서드`로 테스트를 가리킨다(`test_table.py:28-35`).

### 4.1 Service 테스트

설정은 다음과 같다. `ServiceTestConfig`는 메서드 보안과 검증의 프록시만 띄운다. DB와 웹은 띄우지 않는다.

`NEWTEST:ServiceTestConfig.java:15-19`

```java
@TestConfiguration
@Import({MethodSecurityConfig.class, PermissionDeniedHandler.class})
@ImportAutoConfiguration(ValidationAutoConfiguration.class)
public class ServiceTestConfig {
}
```

`NEWTEST:notice/service/NoticeServiceTest.java:73-74, 83-90`

```java
@SpringJUnitConfig({ServiceTestConfig.class, NoticeService.class, NoticeAccessChecker.class})
class NoticeServiceTest {

    @Autowired
    private NoticeService noticeService;

    @MockitoBean
    private NoticeMapper noticeMapper;

    @MockitoBean
    private ClassService classService;
```

`NEWTEST:notice/service/NoticeServiceTest.java:92-102`

```java
    @BeforeEach
    void 공지_관리자이고_저장은_성공한다() {
        login(Roles.NOTICE_MANAGER);
        when(noticeMapper.update(any(), any())).thenReturn(1);
        when(noticeMapper.delete(any(), any())).thenReturn(1);
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }
```

| 항목 | 관례 |
|---|---|
| `@SpringJUnitConfig`에 넣는 것 | `ServiceTestConfig`, 테스트하는 Service, 그 Service가 쓰는 `{Entity}AccessChecker`(실제 클래스)이다 |
| 목으로 대체하는 것 | 자기 모듈의 매퍼와 다른 모듈의 Service이다. 필드 이름은 클래스 이름 그대로이다(`noticeMapper`, `classService`) |
| 기본 전제 | `@BeforeEach`에서 가장 넓은 권한의 사용자(전체 범위 역할과 모듈의 모든 권한)로 로그인하고, 저장하는 매퍼 메서드가 1을 반환하게 한다. 테스트는 여기서 달라지는 것만 다시 준비한다 |
| 현재 사용자 | `SecurityContextHolder`에 직접 넣고 `@AfterEach`에서 `clearContext()`를 부른다. static 클래스는 목으로 대체할 수 없기 때문이다 |
| 다른 모듈의 판단 | 목이 반환하게 한다(`when(classService.isOperator(classId, CURRENT_USER_ID)).thenReturn(true)`). 준비하지 않으면 false이다. 테스트의 권한 집합에는 다른 모듈의 권한(`class:read`)이 없다. 목이므로 그 Service의 권한 확인은 적용되지 않는다 |

로그인 헬퍼는 세 가지이다.

`NEWTEST:notice/service/NoticeServiceTest.java:1146-1161`

```java
    /** 공지 관리의 권한을 모두 가진 사용자로 로그인한다. 역할은 다룰 수 있는 범위만 정한다. */
    private static void login(String role) {
        login(role, PERMISSIONS);
    }

    /** 그 권한만 없는 공지 관리자로 로그인한다. */
    private static void loginWithout(String permission) {
        Set<String> permissions = new HashSet<>(PERMISSIONS);
        permissions.remove(permission);
        login(Roles.NOTICE_MANAGER, permissions);
    }

    private static void login(String role, Set<String> permissions) {
        CurrentUser user = new CurrentUser(CURRENT_USER_ID, "tester", List.of(), Map.of(role, permissions));
        SecurityContextHolder.getContext().setAuthentication(AuthContextLoader.authenticationOf(user));
    }
```

역할과 권한을 따로 준다. 역할은 범위(전체, 담당)를 정하고 권한은 기능을 정한다. `CurrentUser.hasRole`이 `permissionsByRole`의 키로 판단하므로 `roles`에는 `List.of()`를 넣어도 된다. 403 테스트는 "그 권한 하나만 없는" 사용자로 로그인해 다른 조건이 모두 통과하는 상태에서 권한만 확인한다.

대상의 준비는 매퍼의 목이 엔티티를 반환하게 하고 ID를 받는 방식이다.

`NEWTEST:notice/service/NoticeServiceTest.java:1134-1144`

```java
    private UUID notice(UUID classId, NoticeStatus status) {
        NoticeEntity notice = new NoticeEntity();
        notice.setAuthorId(CURRENT_USER_ID);
        notice.setClassId(classId);
        notice.setTitle("제목");
        notice.setContent("본문");
        notice.setStatus(status);
        notice.setStartAt(START_AT);
        when(noticeMapper.selectById(notice.getId())).thenReturn(notice);
        return notice.getId();
    }
```

테스트가 그 객체가 필요하면 목에서 다시 꺼낸다(`NoticeEntity draft = noticeMapper.selectById(notice(NoticeStatus.DRAFT));`). Service가 같은 객체를 변경하므로 저장한 값은 그 객체와 `verify`로 확인한다.

`NEWTEST:notice/service/NoticeServiceTest.java:770-788`

```java
    @Nested
    @DisplayName("공지 게시")
    class Publish {

        @Test
        void 작성_중인_공지를_게시하고_이력을_남긴다() {
            //1. 작성 중인 공지 준비
            NoticeEntity draft = noticeMapper.selectById(notice(NoticeStatus.DRAFT));

            //2. 게시
            noticeService.publish(draft.getId());

            //3. 게시 상태로 저장했는지 확인
            assertThat(draft.getStatus()).isEqualTo(NoticeStatus.PUBLISHED);
            verify(noticeMapper).update(draft, NoticeStatus.DRAFT);

            //4. 게시 전의 상태를 이력에 남겼는지 확인
            assertHistory(draft.getId(), NoticeHistoryAction.PUBLISH, "DRAFT");
        }
```

오류의 단언은 헬퍼 다섯 개로 한다(`NoticeServiceTest.java:1056-1090`).

| 헬퍼 | 확인하는 것 |
|---|---|
| `assertInvalid(call, paths...)` | `ConstraintViolationException`이고 위반 경로가 정확히 그 목록인지. 경로는 `{메서드}.{파라미터}[.{필드}]`이다(`"create.request.title"`, `"get.noticeId"`) |
| `assertForbidden(call, permission)` | `ApiException`이고 403, `COMMON_FORBIDDEN`, `details.permission`이 그 권한인지 |
| `assertNotFound(call, noticeId)` | 404이고 `details.noticeId`가 그 ID인지 |
| `assertRejected(call, code, noticeId)` | 400이고 그 오류 코드이며 `details.noticeId`가 그 ID인지 |
| `assertOutOfScopeNotFound(Consumer<UUID> call)` | 운영자로 로그인해 다른 차수의 공지와 전체 공지가 모두 404인지. 변경하는 묶음마다 한 줄로 쓴다(`assertOutOfScopeNotFound(noticeService::publish);`) |

`assertInvalid`가 `ConstraintViolationException`을 직접 단언하는 것은 Service 테스트에 `GlobalExceptionHandler`가 없기 때문이다. 응답으로의 변환은 `ValidationErrorResponseTest`가 한 번 확인한다.

목록 조회는 매퍼에 넘어간 조회 조건을 `ArgumentCaptor`로 잡아 확인한다. 건수 조회에 같은 조건 객체를 넘겼는지도 같은 헬퍼가 확인한다.

`NEWTEST:notice/service/NoticeServiceTest.java:316-324`

```java
        /** 목록을 조회하고 매퍼에 넘어간 조회 조건을 반환한다. 건수도 같은 조건으로 세는지 함께 확인한다. */
        private NoticeQueryCriteria search(NoticeSearchRequest request) {
            noticeService.search(request);

            ArgumentCaptor<NoticeQueryCriteria> captor = ArgumentCaptor.forClass(NoticeQueryCriteria.class);
            verify(noticeMapper).selectList(captor.capture());
            verify(noticeMapper).selectCount(captor.getValue());
            return captor.getValue();
        }
```

**NoticeServiceTest의 @Nested 구성**(66개. 괄호는 메서드의 줄이다)

| 클래스(줄) | `@DisplayName` | 수 | 테스트 |
|---|---|---|---|
| (최상위) | | 1 | 공지_ID가_null이면_입력_오류를_반환한다(105) |
| `Search`(116-325) | 공지 관리 목록 조회 | 14 | 공지가_상태와_함께_조회된다(135), 공지_관리자에게는_모든_공지가_조회된다(156), 운영자에게는_운영하는_차수의_공지만_조회된다(165), 특정_상태의_공지만_조회한다(177), 차수와_유형과_제목으로_조회한다(187), 최근_등록순으로_페이지_단위로_조회한다(204), 요청에_시간대가_없으면_서버의_기본_시간대의_하루이다(215), 요청에_시간대가_있으면_그_시간대의_하루이다(225), 서머타임이_시작하는_날은_하루가_23시간이다(239), 페이지가_허용_범위_밖이면_오류를_반환한다(252), 검색어가_50자를_초과하면_오류를_반환한다(270), 허용하지_않는_정렬이면_오류를_반환한다(283), 조회_기간의_끝이_시작보다_빠르면_오류를_반환한다(291), 조회_권한이_없으면_403이다(300) |
| `Get`(327-378) | 공지 관리 상세 조회 | 4 | 운영자는_운영하는_차수의_공지를_조회한다(332), 공지_관리자는_전체_공지와_모든_차수의_공지를_조회한다(352), 운영자에게_범위_밖의_공지와_전체_공지는_없는_공지와_같은_404이다(360), 조회_권한이_없으면_403이다(371) |
| `Create`(380-548) | 공지 작성 | 10 | 공지_관리자가_작성한_전체_공지는_작성_중인_상태로_저장된다(385), 공지_관리자는_운영하지_않는_차수에도_공지를_작성한다(401), 운영자는_운영하는_차수에_공지를_작성한다(411), 제목과_본문과_유형과_게시_기간과_고정과_팝업_여부를_저장한다(424), 작성은_변경_이력을_남기지_않는다(449), 필수_항목이_누락된_경우_작성할_수_없다(458), 제목이나_본문이_길이_제한을_초과하면_작성할_수_없다(475), 게시_종료가_게시_시작과_같거나_빠르면_작성할_수_없다(487), 전체_공지든_운영하는_차수가_아니든_작성할_수_없으면_같은_403이다(500), 작성_권한이_없으면_입력_오류가_있어도_403이다(516) |
| `Update`(550-768) | 공지 수정 | 14 | 제목과_본문과_유형과_게시_기간과_고정과_팝업_여부를_수정한다(555), 운영자는_운영하는_차수의_공지를_수정한다(581), 게시된_공지도_게시_상태와_대상을_그대로_둔_채_수정한다(592), 게시된_공지는_요청하면_읽음_기록을_삭제하고_그_사실을_이력에_남긴다(608), 범위_밖의_공지는_조회와_같은_404이다(625), 수정_권한이_없으면_403이다(631), 보관된_공지는_수정할_수_없다(640), 조회한_뒤_상태가_변경되어_저장되지_않으면_읽음_기록도_이력도_그대로_두고_400이다(650), 읽음_기록은_삭제를_요청하지_않으면_그대로_둔다(667), 작성_중인_공지는_요청해도_읽음_기록을_삭제하지_않는다(677), 필수_항목이_누락된_경우_수정할_수_없다(691), 제목이나_본문이_길이_제한을_초과하면_수정할_수_없다(711), 게시_종료가_게시_시작과_같거나_빠르면_수정할_수_없다(726), 이력에는_변경_전의_공지가_모든_필드로_남는다(741) |
| `Publish`(770-835) | 공지 게시 | 6 | 작성_중인_공지를_게시하고_이력을_남긴다(775), 범위_밖의_공지는_조회와_같은_404이다(791), 게시_권한이_없으면_403이다(797), 이미_게시된_공지는_다시_게시할_수_없다(806), 보관된_공지는_다시_게시할_수_없다(815), 조회한_뒤_상태가_변경되어_저장되지_않으면_이력을_남기지_않고_400이다(824) |
| `Archive`(837-916) | 공지 보관 | 7 | 게시된_공지를_보관하고_이력을_남긴다(842), 보관해도_공지와_읽음_기록은_삭제하지_않는다(858), 범위_밖의_공지는_조회와_같은_404이다(868), 보관_권한이_없으면_403이다(874), 작성_중인_공지도_게시하지_않고_보관할_수_있다(883), 이미_보관된_공지는_다시_보관할_수_없다(896), 조회한_뒤_상태가_변경되어_저장되지_않으면_이력을_남기지_않고_400이다(905) |
| `SearchHistories`(918-996) | 공지 변경 이력 조회 | 5 | 언제_누가_어떻게_변경했는지_조회된다(923), 페이지_단위로_조회한다(954), 페이지가_허용_범위_밖이면_오류를_반환한다(969), 범위_밖의_공지는_조회와_같은_404이다(983), 조회_권한이_없으면_403이다(989) |
| `Delete`(998-1053) | 공지 삭제 | 5 | 작성_중인_공지를_이력과_함께_삭제한다(1003), 범위_밖의_공지는_조회와_같은_404이다(1018), 삭제_권한이_없으면_403이다(1024), 작성_중이_아닌_공지는_삭제할_수_없다(1033), 조회한_뒤_상태가_변경되어_삭제하지_못하면_400이다(1045) |

구성의 규칙:

- `@Nested` 클래스의 이름은 Service 메서드 이름의 PascalCase이고(`Search`, `Get`, `Create`, `Update`, `Publish`, `Archive`, `SearchHistories`, `Delete`), `@DisplayName`은 유스케이스 정의서의 유스케이스 이름이다(UC-M18 공지 관리 목록 조회, UC-M19 공지 작성, UC-M20 공지 수정, UC-M21 공지 게시, UC-M22 공지 보관, UC-M23 공지 변경 이력 조회, UC-M25 공지 삭제). 유스케이스 하나에 API가 둘이면 묶음을 나누고 이름을 구분한다("공지 관리 상세 조회"는 UC-M18의 상세 API이고, `PublishedNoticeServiceTest`의 "공지 읽음 처리"는 UC-M16의 읽음 처리 API이다). 테스트 목록의 입력도 같은 단위이다(`testlist-00-notice.txt`의 `#UC-M18 공지 관리 목록 조회|GET /notices/{noticeId}|Notice`).
- Service 메서드 없이 다른 메서드의 결과로 확인하는 유스케이스도 묶음을 둔다(`PublishedNoticeServiceTest.Popup` "팝업 공지 확인"은 목록의 응답으로 확인한다. `PublishedNoticeServiceTest.java:360-363`).
- 묶음의 순서는 목록, 상세, 작성, 수정, 상태 변경, 하위 목록, 삭제이다.
- ID에 null을 넘기는 테스트는 최상위에 하나를 두고 ID를 받는 모든 메서드를 한 번에 확인한다(`NoticeServiceTest.java:104-114`).
- 묶음 안이 길면 구분 주석으로 나눈다(`PublishedNoticeServiceTest.Search`의 `// ---------- 게시된 공지를 조회한다 ----------`, `// ---------- 검색하여 조회한다 ----------`, `// ---------- 정렬과 페이지를 선택하여 조회한다 ----------`, `// ---------- 허용 범위를 벗어난 요청에는 오류를 반환한다 ----------`. 88, 148, 172, 207줄).

묶음마다 있는 테스트의 종류는 정해져 있다. 새 모듈의 Service 테스트는 유스케이스마다 이 표의 해당하는 행을 채운다.

| 종류 | 이름의 모양 | 있는 묶음 | 확인하는 방법 |
|---|---|---|---|
| 정상 흐름 | `{대상}를_{동작}하고_{결과}한다`, `~가_조회된다` | 모두 | 저장한 엔티티(같은 객체나 `ArgumentCaptor`)와 응답 |
| 전체 범위와 담당 범위 | `공지_관리자는_~`, `운영자는_운영하는_차수의_~` | Search, Get, Create, Update | `login(Roles.X)`와 `operatingClass()` |
| 범위 밖 | `범위_밖의_공지는_조회와_같은_404이다` | 대상을 읽는 모든 묶음 | `assertOutOfScopeNotFound(noticeService::x)` |
| 권한 없음 | `{동작}_권한이_없으면_403이다` | 모두 | `loginWithout(권한)`과 `assertForbidden` |
| 실행 순서 | `작성_권한이_없으면_입력_오류가_있어도_403이다` | Create | 빈 요청으로 호출해도 403인지 |
| 입력 오류 | `필수_항목이_누락된_경우_~할_수_없다`, `~가_길이_제한을_초과하면_~`, `~가_허용_범위_밖이면_오류를_반환한다`, `허용하지_않는_정렬이면_오류를_반환한다` | 요청 객체가 있는 묶음 | `assertInvalid`와 `verify(mapper, never())` |
| 상태 규칙 | `보관된_공지는_수정할_수_없다`, `이미_게시된_공지는_다시_게시할_수_없다`, `작성_중이_아닌_공지는_삭제할_수_없다` | Update, Publish, Archive, Delete | `assertRejected(call, 코드, id)` |
| 조회한 뒤 다른 요청이 상태를 변경한 경우 | `조회한_뒤_상태가_변경되어_저장되지_않으면_~_400이다` | Update, Publish, Archive, Delete | 매퍼가 0을 반환하게 하고 `COMMON_INVALID_STATE`와 이력을 남기지 않았는지 |
| 이력 | `~하고_이력을_남긴다`, `이력에는_변경_전의_공지가_모든_필드로_남는다`, `작성은_변경_이력을_남기지_않는다` | Create, Update, Publish, Archive | `assertHistory(id, action, 변경 전 상태)`, `containsOnlyKeys(...)` |
| 대안 흐름 | `작성_중인_공지도_게시하지_않고_보관할_수_있다`, `읽음_기록은_삭제를_요청하지_않으면_그대로_둔다` | 해당하는 묶음 | |
| 시간대 | `요청에_시간대가_없으면_서버의_기본_시간대의_하루이다` 등 세 개 | 날짜로 기간을 받는 Search | 조회 조건의 `fromAt`, `toAt` |

시간대를 확인하는 묶음은 기본 시간대를 직접 넣는다(`NoticeServiceTest.java:120-132`). `MessageConfig`를 띄우지 않기 때문이다. `@BeforeEach`에서 `LocaleContextHolder.setDefaultTimeZone(TimeZone.getTimeZone("Asia/Seoul"))`를 부르고, `@AfterEach`에서는 요청의 시간대만 `LocaleContextHolder.resetLocaleContext()`로 삭제한다. 기본 시간대는 다른 테스트가 사용하므로 삭제하지 않는다. 요청의 시간대는 `LocaleContextHolder.setTimeZone(TimeZone.getTimeZone("America/New_York"))`로 넣는다(227줄).

### 4.2 매퍼 테스트

`NEWTEST:notice/repository/NoticeMapperTest.java:28-36, 47-50`

```java
/** {@link NoticeMapper}의 SQL을 메서드마다 H2에서 확인한다. 업무 규칙은 {@code NoticeServiceTest}가 확인한다. */
@MybatisTest(properties = { "spring.test.database.replace=none",
        "spring.datasource.url=jdbc:h2:mem:lms-notice-mapper;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1" })
class NoticeMapperTest {

    @SpringBootConfiguration
    @EnableAutoConfiguration
    static class Config {
    }

    @BeforeEach
    void setUp() {
        jdbc.execute("SET REFERENTIAL_INTEGRITY FALSE");
    }
```

| 항목 | 관례 |
|---|---|
| 설정 | `@MybatisTest`에 `spring.test.database.replace=none`과 그 클래스만의 DB 이름(`lms-{대상}-mapper`)을 준다. 내부의 `static class Config`가 `LmsApplication` 대신 설정이 되어 전체 컨텍스트를 띄우지 않는다. 테스트는 매퍼와 같은 패키지에 둔다 |
| 필드 | `@Autowired`인 매퍼와 `JdbcTemplate jdbc`이다. package-private이고 사이에 빈 줄이 없다. `private final UUID currentUserId = UUID.randomUUID();`처럼 테스트마다 새 값을 쓴다 |
| 외래키 | `@BeforeEach`에서 `SET REFERENTIAL_INTEGRITY FALSE`로 끈다. 그래서 부모 행(사용자, 차수) 없이 대상만 저장한다. 조인으로 읽는 행(이력의 변경자)과 서브쿼리가 읽는 행(`CLASS_STAFF`, `ENROLLMENT`)만 `jdbc.update`로 넣는다 |
| 롤백 | `@MybatisTest`가 테스트마다 롤백하므로 정리하는 코드가 없다 |
| 데이터 준비 | 자기 매퍼의 `insert`로 넣는다. 다른 테이블은 `jdbc.update("INSERT INTO CLASS_STAFF (CLASS_ID, USER_ID, STAFF_ROLE) VALUES (?, ?, ?)", ...)`처럼 한 줄 SQL로 넣는다(테스트의 짧은 INSERT는 한 줄이다. Q20) |
| 메서드 이름 | `{매퍼 메서드}는_{무엇을 한다}`이다(`selectList는_상태가_같은_공지만_조회한다`, `update는_지금의_상태가_expectedStatus와_다르면_변경하지_않는다`). 여러 메서드가 함께 쓰는 조건을 확인하는 테스트는 업무 문장이다(`게시_상태인_공지만_조회된다`) |
| 구분 | `@Nested`를 쓰지 않고 `// ---------- insert, selectById ----------`처럼 매퍼 메서드 단위의 구분 주석으로 나눈다 |
| 시각 | 조회 시각과 저장하는 일시는 고정 값이다(`BASE`, `NOW`). 매퍼가 시각을 파라미터로 받으므로 가능하다 |

데이터 준비 헬퍼는 기본값에서 필요한 값만 변경하는 모양이다.

`NEWTEST:notice/repository/NoticeMapperTest.java:466-478`

```java
    /** 작성 중인 전체 공지에서 필요한 값만 변경하여 저장한다. */
    private NoticeEntity insert(String title, Consumer<NoticeEntity> values) {
        NoticeEntity notice = new NoticeEntity();
        notice.setAuthorId(currentUserId);
        notice.setTitle(title);
        notice.setContent("본문");
        notice.setStartAt(BASE);
        notice.setCreatedAt(BASE);
        notice.setUpdatedAt(BASE);
        values.accept(notice);
        noticeMapper.insert(notice);
        return notice;
    }
```

조건을 확인하는 테스트는 제목을 조건의 값으로 지어 넣고 제목만 단언한다(`insert(status.name(), n -> n.setStatus(status));` 뒤에 `assertThat(titles(criteria -> criteria.setStatus(NoticeStatus.PUBLISHED))).containsExactly("PUBLISHED");`, 98-106줄). 목록과 건수는 헬퍼가 같은 조건으로 함께 확인한다.

`NEWTEST:notice/repository/NoticeMapperTest.java:255-262`

```java
    /** 조건에 일치하는 공지의 제목. 건수(selectCount)도 같은 조건으로 세는지 함께 확인한다. */
    private List<String> titles(Consumer<NoticeQueryCriteria> conditions) {
        NoticeQueryCriteria criteria = criteria(new PageQuery<>(0, 20, NoticeSort.CREATED_AT_DESC));
        conditions.accept(criteria);
        List<String> titles = noticeMapper.selectList(criteria).stream().map(NoticeEntity::getTitle).toList();
        assertThat(noticeMapper.selectCount(criteria)).isEqualTo(titles.size());
        return titles;
    }
```

매퍼마다 반드시 두는 테스트는 다음과 같다.

| 테스트 | 이유 | 위치 |
|---|---|---|
| `selectById는_insert로_저장한_모든_필드를_그대로_읽는다` | SELECT에서 컬럼이 빠지면 오류 없이 기본값이 남는다(1.9). 모든 필드를 기본값과 다르게 채운 `fullNotice()`를 저장하고 `usingRecursiveComparison().isEqualTo(notice)`로 비교한다 | `NoticeMapperTest.java:54-63, 448-464` |
| `selectList는_저장한_모든_필드를_그대로_읽는다` | 목록의 SELECT는 단건과 다른 문이므로 따로 확인한다 | 75줄 |
| `selectHistoriesByNoticeId는_저장한_모든_필드를_변경자의_이름과_함께_읽는다` | 조인으로 채우는 필드는 기대 객체에 값을 넣은 뒤 비교한다(`history.setEditorName("김운영")`) | 372줄 |
| `selectList는_모든_정렬_값을_XML에서_처리한다` | 정렬 enum의 모든 값으로 조회해 SQL 오류가 없는지 확인한다. enum에 상수를 추가하고 XML의 `<when>`을 빠뜨리면 여기서 드러난다 | 227-234줄 |
| `selectList는_페이지만큼_건너뛰고_selectCount는_전체를_센다` | LIMIT과 OFFSET, 건수가 페이지와 무관한지 | 236-247줄 |
| `update는_지금의_상태가_expectedStatus와_다르면_변경하지_않는다`, `delete는_~_삭제하지_않는다` | 0행을 반환하고 값이 그대로인지 | 293-303, 336줄 |
| `update는_다른_공지를_변경하지_않는다`, `delete는_그_공지만_삭제한다` | WHERE가 그 행만 가리키는지 | 306, 322줄 |
| `selectById는_없는_ID면_null이다` | 없을 때의 반환 | 66줄 |

모든 필드를 비교하는 테스트는 일시를 고정 값으로 넣는다(`BASE.plus(1, ChronoUnit.DAYS)`). 엔티티의 기본값인 `Instant.now()`를 그대로 저장하면 DB의 일시 정밀도에서 잘린 값과 비교하게 되어 어긋날 수 있다(코드로 판단했고 실행해 확인하지는 않았다).

다른 매퍼가 넣는 데이터가 필요하면 그 매퍼를 주입해 넣는다(`PublishedNoticeMapperTest`는 공지를 `NoticeMapper.insert`로 넣는다. `NEWTEST:notice/repository/PublishedNoticeMapperTest.java:44-49, 311-321`). 다만 그 매퍼의 동작을 확인하지는 않는다.

### 4.3 E2E 테스트

`NEWTEST:notice/NoticeE2ETest.java:38-50`

```java
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:lms-notice-e2e;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
class NoticeE2ETest {

    private static final Set<String> PERMISSIONS = Set.of(NoticePermissions.READ, NoticePermissions.CREATE,
            NoticePermissions.UPDATE, NoticePermissions.DELETE, NoticePermissions.PUBLISH, NoticePermissions.ARCHIVE,
            ClassPermissions.READ);

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;
```

`NEWTEST:notice/NoticeE2ETest.java:203-206`

```java
    private static RequestPostProcessor login(UUID userId, String role) {
        CurrentUser user = new CurrentUser(userId, "tester", List.of(), Map.of(role, PERMISSIONS));
        return authentication(AuthContextLoader.authenticationOf(user));
    }
```

| 항목 | 관례 |
|---|---|
| 설정 | `@SpringBootTest`에 그 클래스만의 DB 이름(`lms-{대상}-e2e`)을 주고 `@AutoConfigureMockMvc`를 붙인다. 전체 컨텍스트이고 보안 필터가 켜져 있다 |
| 현재 사용자 | `loadCurrentUser`가 빈 구현이므로 토큰 대신 요청마다 `.with(authentication(...))`으로 넣는다. 사용자마다 `RequestPostProcessor` 변수를 둔다(`manager`, `operator`, `learner`) |
| 권한 | 다른 모듈의 Service를 실제로 부르므로 그 권한도 넣는다(`ClassPermissions.READ`) |
| 외래키 | 켜져 있다. 사용자, 과정, 차수를 `jdbc.update`로 먼저 넣는다(`insertUser`, `insertClass`. 185-201줄) |
| 롤백 | 하지 않는다(`@Transactional`이 없다). 테스트마다 `UUID.randomUUID()`의 사용자와 무작위 제목을 써서 서로 겹치지 않게 하고, 목록은 그 값으로 조회해 단언한다(`param("keyword", title)`. `NEWTEST:notice/PublishedNoticeE2ETest.java:57-64`) |
| 요청 본문 | 텍스트 블록의 JSON에 `.formatted(...)`로 값을 넣는다. 응답의 값은 `JsonPath.read(response, "$.id")`로 꺼낸다(164-173줄) |
| 범위 | 주 정상 시나리오만이다. 공지 관리는 4개(작성부터 보관까지와 이력, 읽음 기록을 삭제하는 수정, 삭제, 운영자의 작성과 목록), 게시된 공지는 1개이다. 오류를 반환하는 경우는 Service 테스트가 확인한다 |
| 메서드 | `throws Exception`을 붙인다. 이름은 흐름을 그대로 적는다(`공지를_작성하고_수정하고_게시하고_보관한다`) |

### 4.4 오류 응답과 API 문서 테스트

둘 다 Controller만 띄우고 Service는 `@MockitoBean`으로 대체한다. DB를 생성하지 않고(`spring.sql.init.mode=never`) 보안 필터를 끈다(`addFilters = false`).

`NEWTEST:notice/rest/NoticeApiDocsTest.java:28-46`

```java
@SpringBootTest(properties = "spring.sql.init.mode=never")
@AutoConfigureMockMvc(addFilters = false)
class NoticeApiDocsTest {

    @SpringBootConfiguration
    @EnableAutoConfiguration
    @Import({NoticeController.class, PublishedNoticeController.class, SortOptionsOperationCustomizer.class, OpenApiConfig.class,
            CommonErrorResponsesCustomizer.class, CommonRequestHeadersCustomizer.class})
    static class Config {
    }

    @Autowired
    MockMvc mvc;

    @MockitoBean
    NoticeService noticeService;

    @MockitoBean
    PublishedNoticeService publishedNoticeService;
```

| 클래스 | `@Import`하는 것 | 확인하는 것 |
|---|---|---|
| `NoticeErrorResponseTest` | 모듈의 Controller, `GlobalExceptionHandler`, `ErrorMessages`, `MessageConfig` | Service가 던진 예외가 정해진 상태와 코드로 변환되는지, 메시지가 `Accept-Language`를 따르는지, 모듈의 오류 코드의 영어 메시지, 형식 오류(`COMMON_TYPE_MISMATCH`, `COMMON_BODY_UNREADABLE`). 예외는 `doThrow(...).when(noticeService).get(any())`로 꾸민다(`NEWTEST:notice/rest/NoticeErrorResponseTest.java:58-104`) |
| `NoticeApiDocsTest` | 모듈의 Controller, `OpenApiConfig`, 세 Customizer | `/v3/api-docs`에 공통 오류, 공통 헤더, 페이지 범위와 허용 정렬, 태그가 들어갔는지(`NoticeApiDocsTest.java:49-118`) |

새 모듈에 이 두 클래스를 둘지는 정해야 한다. 공통 처리 자체는 공지의 테스트와 `common.web`의 테스트가 이미 확인하므로, 모듈마다 확인할 것은 "모듈의 오류 코드가 메시지와 함께 응답에 포함되는지"와 "모듈의 정렬과 태그가 문서에 있는지"뿐이다(Q21). 둔다면 `NoticeErrorResponseTest`의 `spring.messages.basename` 누락을 드러내는 단언(모듈의 오류 코드의 `message` 문장)을 반드시 포함한다.

### 4.5 공통 동작 테스트

모든 API에 걸친 동작은 특정 기능에 기대지 않도록 테스트 안에 테스트용 API를 static 중첩 클래스로 둔다(`SampleController`, `SampleService`, `SampleCreateRequest`, `SampleSearchRequest`, `SampleSort`. `NEWTEST:common/web/ValidationErrorResponseTest.java:64-141`). `@Import`에 `MethodSecurityConfig`와 `PermissionDeniedHandler`를 넣어 `@RequirePermission`과 Service의 `@Valid`가 실제로 동작하게 한다. 새 모듈은 이 두 클래스(`ValidationErrorResponseTest`, `TimeFormatTest`)를 수정하지 않는다. 검증 실패의 응답 형식, 일시의 형식, 시간대 헤더를 모듈의 테스트에서 다시 확인하지 않는다.

### 4.6 순수 단위 테스트

스프링 없이 대상만 생성해 확인한다. `OrderedTest`는 `Validation.buildDefaultValidatorFactory().getValidator()`와 테스트용 static 중첩 클래스 `Sample`을 쓴다(`NEWTEST:common/validation/OrderedTest.java:16-29`). `PermissionCheckerTest`는 `SecurityContextHolder`에 사용자를 넣고 `@AfterEach`에서 삭제한다(`NEWTEST:security/PermissionCheckerTest.java:22-40`). 새 모듈에 스프링도 목도 필요 없는 계산(점수, 진도율, 수료 판정 등)이 있으면 이 묶음으로 둔다.

### 4.7 주의할 것

| 주의점 | 내용 |
|---|---|
| H2 DB 이름 | 같은 JVM에서 인메모리 DB를 함께 쓰므로 DB를 생성하는 테스트 클래스마다 이름을 다르게 준다. 지금 쓰는 이름은 `lms-notice-mapper`, `lms-published-mapper`, `lms-class-mapper`, `lms-notice-e2e`, `lms-published-e2e`이다. URL의 나머지(`;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1`)는 그대로 옮긴다 |
| DB를 생성하지 않는 테스트 | `@SpringBootTest(properties = "spring.sql.init.mode=never")`를 준다 |
| 기본 시간대 | 전체 컨텍스트를 띄우지 않는 테스트에서는 직접 넣고 삭제하지 않는다(4.1) |
| 현재 사용자 | `SecurityContextHolder`에 넣었으면 `@AfterEach`에서 `clearContext()`를 부른다 |
| 외래키 | 매퍼 테스트는 끄고 E2E는 켠다 |
| E2E의 데이터 | 롤백하지 않으므로 다른 테스트의 데이터가 남아 있다. 전체 건수나 "목록이 비어 있다"를 단언하지 않는다 |
| 다른 모듈의 권한 | Service 테스트는 다른 모듈의 Service가 목이라 그 권한이 필요 없고, E2E는 실제 Service라 필요하다. 기본 역할의 권한 표(`API` 6.4)에 그 권한이 없는 역할로 호출하는 경로는 E2E로만 드러난다(1.3, Q11) |
| 테스트 클래스의 범위 | 자기 기능만 확인한다. 다른 매퍼로 데이터를 넣더라도 그 매퍼의 동작을 단언하지 않는다 |
| gradle | 테스트는 `./gradlew test --console=plain`이다. `./gradlew --stop`은 다른 에이전트와 사용자의 빌드를 함께 중단시키므로 RULES.md가 금지한다 |

---

## 5. 모듈 하나를 추가할 때의 점검표

새 모듈이 공지와 동일한 기준인지 확인하는 항목이다. 괄호는 근거가 있는 절이다. "규칙"은 CLAUDE.md, 나머지는 이 문서의 관례이다.

### 5.1 구조와 이름

- [ ] 패키지가 `{모듈}.common`, `rest`, `service`, `service.dto`, `repository`, `repository.dto`이고 XML은 `resources/mapper/{모듈}`, 메시지는 `resources/messages`에 있다(규칙)
- [ ] 클래스 이름이 `{Entity}Controller`, `{Entity}Service`, `{Entity}AccessChecker`, `{Entity}Exceptions`, `{영역}ErrorCode`, `{Entity}Permissions`, `{Entity}Mapper`, `{Entity}Entity`, `{Entity}QueryCriteria`, `{Entity}{동작}Request`, `{Entity}SearchRequest`, `{Entity}Response`, `{Entity}Sort`이다(규칙, 1절)
- [ ] 차수는 `Class`(변수는 `courseClass`), 차시는 `Lesson`, 현재 사용자는 `currentUser`, `currentUserId`이다(규칙)
- [ ] 불리언의 필드, JSON, 컬럼에 `is`가 없다(규칙)
- [ ] `Optional`, record, `@Builder`, `@AllArgsConstructor`, `var`, 와일드카드 import, `Row`·`Dto`·`Vo` 접미어가 없다(1.0)
- [ ] import가 네 묶음이고 줄이 120자에서 나뉘며 공백으로 끝나는 줄이 없다(1.0)
- [ ] 쓰지 않는 클래스, 필드, 매퍼 메서드가 없다(규칙)

### 5.2 Controller

- [ ] 클래스에 `@Tag(name = OpenApiConfig.TAG_X)`, `@RestController`, `@RequestMapping("/api/v1")`, `@RequiredArgsConstructor`가 이 순서로 있고 경로는 메서드의 매핑에 모두 적었다(1.1)
- [ ] 메서드가 Service 호출 한 줄이고 `@Valid`가 없으며 파라미터가 경로의 ID와 요청 객체 하나이다(규칙, 1.1)
- [ ] `@Operation`의 `summary`가 API 정의서의 제목과 같은 명사구이고 `description`이 "~한다."이다(1.1)
- [ ] `@ApiResponse`는 그 API에서만 나는 400만 적었고 403과 404는 적지 않았다(1.1)
- [ ] 작성은 201과 응답, 삭제와 상태 변경은 204와 `void`이다(1.1, `API` 1.1)
- [ ] 메서드의 이름과 순서가 Service와 같다(규칙, 1.1)

### 5.3 Service

- [ ] 클래스에 `@Service`, `@Validated`, `@RequiredArgsConstructor`, `@Transactional`이 이 순서로 있다(1.2)
- [ ] 주입받는 것이 자기 모듈의 매퍼, 다른 모듈의 Service, 자기 모듈의 `{Entity}AccessChecker`뿐이다(규칙)
- [ ] 공개 메서드의 수와 `@RequirePermission`의 수가 같고 권한은 상수이다(규칙)
- [ ] 조회 메서드에 `@Transactional(readOnly = true)`가 있다(1.2)
- [ ] ID 파라미터에 `@NotNull`, 요청 객체에 `@Valid`가 있다(규칙)
- [ ] 단계 주석이 1.2의 표와 같은 문구이다(1.2)
- [ ] 같은 클래스의 공개 메서드를 부르지 않는다(규칙)
- [ ] 수정, 상태 변경, 삭제가 "조회했을 때의 상태"를 매퍼에 넘기고 0행이면 `invalidState`를 던진다(규칙, 1.7)
- [ ] 이력이 있는 대상은 스냅샷을 저장 전에 잡고 저장한 뒤 이력을 넣는다(규칙)
- [ ] 시간대는 `RequestContextUtil.getTimeZone()`, 현재 사용자는 `UserContextUtil`로 읽고 `SecurityContextHolder`, `LocaleContextHolder`를 직접 쓰지 않는다(규칙)
- [ ] 변환은 `toResponse`, `createQueryCriteria`가 하고 DTO에 `from`, `to~`가 없다(규칙)

### 5.4 접근 제어

- [ ] 단건은 대상을 읽은 뒤 `canRead`나 `canWrite`를 묻고 범위 밖이면 없는 대상과 같은 `notFound`를 던진다(규칙)
- [ ] 작성은 `canCreate(작성할 곳의 ID)`를 묻고 같은 403을 던진다(규칙)
- [ ] 목록은 조회 조건을 현재 사용자의 범위로 한정한다. 범위 유형의 역할이 없는 사용자는 빈 목록이다(1.3, 2.2)
- [ ] `{Entity}AccessChecker`의 판단 순서가 전체 범위 역할, 판단할 값의 null, 다른 모듈의 Service이다(1.3)
- [ ] 다른 모듈의 Service를 부르는 경로마다 그 Service의 권한이 호출하는 역할에 있는지 `API` 6.4에서 확인했다(1.3, Q11)
- [ ] 역할을 직접 확인하는 곳은 전체 범위 판단뿐이다(규칙)

### 5.5 예외, 오류 코드, 메시지

- [ ] Service와 Controller에 `ApiException`, `CommonErrorCode`가 없다. 예외는 `{Entity}Exceptions`가 생성한다(규칙, 1.4)
- [ ] 오류 코드가 `API` 1.3의 표와 같고 상수마다 `details`를 적은 Javadoc이 있다(1.5)
- [ ] `details`의 이름이 메시지의 `{이름}`과 같다(3.1)
- [ ] 한국어와 영어 메시지가 모두 있고 `{이름}` 자리가 같다(1.16)
- [ ] 409를 쓰지 않는다(규칙)

### 5.6 매퍼와 XML

- [ ] 메서드 이름이 `select~`, `insert~`, `update~`, `delete~`이고 default 메서드가 없다(규칙)
- [ ] 단건은 엔티티나 null, 건수는 `long`, 변경은 `int`를 반환한다(1.7)
- [ ] 파라미터가 객체 하나면 `@Param`이 없고 그 밖에는 모두 있다(1.7)
- [ ] 목록은 조회 조건 객체 하나를 받고 건수는 같은 객체를 받는다(규칙)
- [ ] XML에 `resultMap`, `parameterType`, `${}`, CDATA가 없고 `resultType`이 전체 클래스 이름이다(1.8)
- [ ] SQL이 모두 대문자이고 SELECT와 INSERT의 컬럼과 VALUES가 한 줄에 하나이다(규칙)
- [ ] INSERT가 모든 컬럼을 적는다(1.8)
- [ ] 목록의 정렬이 `<choose>`이고 끝에 `, {별칭}.ID DESC`가 있다(1.8)
- [ ] 목록과 건수가 조건을 `<sql>`로 함께 쓴다(1.8)
- [ ] 다른 모듈의 테이블을 조인해 읽는 값이 표시용뿐이다. 범위를 한정하는 서브쿼리는 Q12의 결정을 따른다(규칙, 1.3)

### 5.7 DTO와 엔티티

- [ ] 엔티티가 `@Getter @Setter`이고 id, 일시, DEFAULT 컬럼에 필드 초기화가 있다(1.9)
- [ ] 엔티티의 값이 아닌 메서드에 `@JsonIgnore`가 있다(이력의 스냅샷이 있는 대상. 1.9)
- [ ] 본문 요청이 `@Data @NoArgsConstructor`이고 필드가 "검증 → `@Schema`" 순서이다(1.12)
- [ ] 쿼리 요청이 `@Getter @Setter`이고 필드가 "`@Parameter` → 검증" 순서이며 page, size, sort가 공지와 같다(1.13)
- [ ] 검증 애너테이션이 `@NotNull`, `@NotBlank`, `@Size(max)`, `@Min`, `@Max`, `@Ordered`, `@SortOptions`뿐이다(3.3, Q13)
- [ ] 응답이 `@Data @NoArgsConstructor`이고 필드마다 `@Schema`가 있으며 순서가 API 정의서와 같다(1.14)
- [ ] 일시가 `Instant`이고 요청의 설명에 오프셋, 응답의 설명에 UTC를 적었다(1.12, 1.14)
- [ ] 정렬 enum의 기본 정렬이 하나이고 XML의 `<when>`이 상수마다 있다(1.15)

### 5.8 공통 파일

- [ ] `application.yml`의 `spring.messages.basename`에 `messages/{영역}`이 있다(3.7)
- [ ] `OpenApiConfig`에 태그 상수와 설명, 접두어 목록이 있고 `NoticeApiDocsTest`의 태그 단언을 함께 수정했다(3.7)
- [ ] 새 제약 애너테이션을 썼다면 `CommonErrorCode`와 `common*.properties`에 추가했다(3.3)
- [ ] API의 요청, 응답, 오류 코드를 변경했다면 API 정의서에 반영할 내용을 보고했다(DOCS는 수정하지 않는다)
- [ ] NEW의 CLAUDE.md(패키지 구조, "아직 구현하지 않은 것")에 반영할 내용을 보고했다. 여러 모듈이 함께 수정하는 파일이므로 직접 수정할지는 Q15를 따른다

### 5.9 테스트

- [ ] `{Service}Test`가 `@SpringJUnitConfig({ServiceTestConfig.class, Service, AccessChecker})`이고 매퍼와 다른 모듈의 Service가 `@MockitoBean`이다(4.1)
- [ ] 유스케이스마다 `@Nested`와 `@DisplayName`(유스케이스 이름)이 있고 묶음마다 4.1의 종류 표에 해당하는 테스트가 있다(4.1)
- [ ] ID에 null을 넘기는 테스트가 최상위에 있다(규칙, 4.1)
- [ ] `{매퍼}Test`가 `@MybatisTest`이고 모든 필드, 모든 정렬 값, 페이지, `expectedStatus`를 확인한다(4.2)
- [ ] `{Entity}E2ETest`가 주 정상 시나리오를 확인한다(4.3)
- [ ] DB를 생성하는 테스트 클래스마다 H2 DB 이름이 다르다(규칙, 4.7)
- [ ] 테스트 클래스 이름이 프로젝트에서 겹치지 않고 `@Nested`가 한 단계이다(4.0)
- [ ] 메서드 이름이 한글 문장이고 단계 주석이 `//1.`이다(규칙)
- [ ] 다른 모듈의 기능을 단언하지 않는다(규칙)
- [ ] 테스트 목록의 입력(`testlist-*.txt`)에 유스케이스, API, 기능, 테스트의 대응을 적었고 `python test_table.py --check`가 통과한다. 출력은 사용자가 지정한 `build/test-list/notice-test-summary-exp.html`이다(`ORCHESTRATION.md`의 요청 원문)

### 5.10 글

- [ ] 주석, 테스트 이름, API 문서의 문장이 RULES.md의 "글의 규칙"을 따른다. 쓰지 않는 말은 RULES.md와 `test_table.py`의 `BANNED` 목록에 있다
- [ ] 요청을 받아들이지 않는 경우를 "오류를 반환한다"로 적었다(규칙)
- [ ] 코드 주석과 문서는 "~다", 메시지 파일의 문장은 "~습니다."이다(1.16)

### 5.11 기계적으로 확인하는 명령

NEW의 루트에서 실행한다. 공지 모듈에서는 앞의 다섯 명령의 출력이 없고, 마지막 명령만 `NoticeService.java`를 출력한다(1.0에 적은 공백만 있는 줄이다). 2026-12-25에 확인했다.

```bash
M=src/main/java/com/example/lms/{모듈}; X=src/main/resources/mapper/{모듈}
grep -rn "ApiException\|CommonErrorCode" $M/service $M/rest
grep -rn "SecurityContextHolder\|LocaleContextHolder" $M
grep -rn "@Valid\b" $M/rest
grep -rn "Optional\|@AllArgsConstructor\|@Builder\|\bvar \|import .*\*;\|\brecord \|@Slf4j" $M
grep -rn 'resultMap\|parameterType\|\${\|CDATA' $X
grep -rln " $" $M
```

공개 메서드와 권한 선언의 수는 Service마다 같아야 한다(`NoticeService`는 8과 8, `PublishedNoticeService`는 3과 3, `ClassService`는 1과 1이다).

```bash
grep -c "^    public " $M/service/{Entity}Service.java; grep -c "@RequirePermission" $M/service/{Entity}Service.java
```

---

## 6. 규칙과 코드가 어긋나거나 정해지지 않은 것

공지의 코드를 그대로 따르면 되는 곳이 아니라 정해야 하는 곳이다. 같은 문제를 `C:\Users\wharu\AppData\Local\Temp\claude\s\873004704476\scratchpad\peek\dossier-crosscut.md`가 다루는 항목에는 그 번호(D)를 적었다. 그 파일은 내가 읽은 시점(2026-12-25 12:17)에 6절까지 작성되어 있었고 D 번호는 그 파일의 요약에서 확인한 것이다.

### 6.1 공지 안에서 규칙과 코드가 다른 곳

| 번호 | 무엇이 | 근거 | 제안 |
|---|---|---|---|
| Q1 | CLAUDE.md는 `toResponse`를 "private static 메서드"라고 하는데 `NoticeService`의 `toResponse`, `toHistoryResponse`, `toSnapshot`은 static이 아니다. `PublishedNoticeService.toResponse`만 `private static`이다 | `NoticeService.java:255, 309, 322`, `PublishedNoticeService.java:99` | 새 모듈은 규칙대로 `private static`으로 쓴다 |
| Q2 | private 메서드의 자리가 두 방식이다. `NoticeService`는 쓰는 공개 메서드의 바로 아래, `PublishedNoticeService`는 `// ---------- 내부 ----------` 아래이다 | `NoticeService.java:64, 108, 156`, `PublishedNoticeService.java:87` | 한 가지로 정한다. 사용자가 직접 다듬은 `NoticeService`의 방식(바로 아래)이 최근 것으로 보인다 |
| Q3 | 주입 필드의 이름이 다르다. CLAUDE.md는 매퍼가 하나면 `mapper`라고 하는데 `ClassService`는 `classMapper`이다. CLAUDE.md의 예시는 `noticeAccessChecker`인데 코드는 `accessChecker`이다 | `ClassService.java:28`, `NoticeService.java:48-49` | 새 모듈은 `mapper`, `accessChecker`로 쓴다. 다른 모듈의 Service는 `classService`처럼 대상을 붙인다 |
| Q4 | `ClassMapper.existsStaff`는 "매퍼의 메서드 이름은 SQL의 동사로 시작한다"와 다르다 | `NEW:classes/repository/ClassMapper.java:15-16` | 존재 여부를 `boolean`으로 반환하는 매퍼 메서드의 이름을 정한다(`exists~`를 허용하거나 `selectExists~`로 쓴다) |
| Q5 | `NoticeQueryCriteria.setPeriod`가 값만 담는 객체 안의 변환 코드이다(CLAUDE.md "이야기만 하고 정하지 않은 것") | `NoticeQueryCriteria.java:37-41` | 날짜로 기간을 받는 목록이 다른 모듈에 여럿이면 지금 정한다. 정하지 않으면 공지와 같게 조회 조건에 둔다 |
| Q22 | 쓰이지 않는 코드와 설정이 있다. identity의 엔티티 5개와 `UserStatus`, `PageResponse`의 `Function` import, `AuthContextLoader`의 import 7개, `application.yml`의 `app.seed.*`, `app.upload-dir`, 멀티파트 설정, `@EnableScheduling` | 3.7, `NEW:common/paging/PageResponse.java:4`, `NEW:security/AuthContextLoader.java:3-16` | identity와 파일 업로드, 배치를 옮기면 쓰이게 된다. 옮긴 뒤에도 남는 것만 삭제한다 |
| Q24 | 따라 하지 않을 사소한 어긋남이다. `NoticeService.java`의 공백만 있는 줄 6개와 빈 줄 두 번, 엔티티와 본문 요청 DTO의 import 묶음(1.9, 1.12), 클래스 Javadoc의 `@param`(`NoticeUpdateRequest.java:19`, `CurrentUser.java:16`. record가 아닌 클래스이다), `PublishedNoticeQueryCriteria.java:26`의 Javadoc에 남은 쓰지 않기로 한 표현, `NoticeErrorResponseTest.java:36`의 Javadoc("6자리 코드"), `NoticeErrorResponseTest.java:12-25`의 import 순서, `ErrorCodeTest.java:44-58`의 본문에 적은 전체 클래스 이름과 `var`, `NoticeExceptions`(common)가 `repository.dto.NoticeEntity`를 import하는 방향 | 각 위치 | 새 모듈은 1.0의 모양으로 쓴다. 공지의 이 줄들을 수정할지는 사용자가 정한다(공지는 사용자의 기준이다) |

### 6.2 공지에 선례가 없어 정해야 하는 것

| 번호 | 무엇이 | 근거 | 선택지나 제안 |
|---|---|---|---|
| Q6 | 한 모듈에 영역 접두어나 엔티티가 여럿일 때 오류 코드 enum, 메시지 파일, `{Entity}Exceptions`를 나누는 단위이다. 설계 문서의 접두어는 `ENROLLMENT_`, `ASSIGNMENT_`, `EXAM_`, `SURVEY_`, `NOTICE_`뿐이고 과정, 개발, 사용자에는 접두어가 없다. 그 모듈들의 업무 오류 코드(`COMMON_DUPLICATE_CODE`, `COMMON_ROLE_IN_USE`, `COMMON_SYSTEM_ROLE_PROTECTED`, `COMMON_LAST_ADMIN_REQUIRED`)는 이미 `CommonErrorCode`와 `common*.properties`에 있다 | `API:67, 78-81`, `NEW:common/error/ErrorCode.java:3-11`(접두어는 enum 이름에서 정해진다), `NEW:common/error/CommonErrorCode.java` | 오케스트레이터의 잠정안은 접두어마다 enum과 메시지 파일이다. `{Entity}Exceptions`는 엔티티마다 두고, 접두어가 없는 모듈은 enum과 메시지 파일 없이 `CommonErrorCode`만 쓰는 `{Entity}Exceptions`를 둔다 |
| Q7 | 권한 상수 클래스의 단위이다. 공지는 리소스가 둘(`notice`, `notice_read`)인데 `NoticePermissions` 하나에 두고 리소스가 다른 것은 동작으로 이름을 지었다(`MARK_READ`) | `NoticePermissions.java:18-19` | 오케스트레이터의 잠정안은 리소스마다 `{Resource}Permissions`이다. 공지의 선례(모듈의 주 대상 하나에 모은다)와 다르므로 어느 쪽인지 정한다 |
| Q8 | `UserContextUtil.loadCurrentUser`가 빈 구현이다. DB를 읽어야 하는데 static 메서드는 매퍼를 주입받을 수 없다 | `UserContextUtil.java:37-39`, CLAUDE.md "아직 구현하지 않은 것" | identity를 옮길 때 빈으로 되돌릴지 정한다. E2E 테스트의 로그인 방식(4.3)도 함께 정해진다 |
| Q9 | 권한 선언 없이 인증만 요구하는 메서드(`GET /auth/context`)와 인증 없이 부르는 메서드(로그인)의 표현이 없다. CLAUDE.md는 "모든 공개 메서드에 `@RequirePermission`"이고 v2는 `@PublicApi`였다 | `API` 6.6 ①, `API:121`(권한 선언은 "`@RequirePermission` 또는 공개 중 하나"), `V2:security/PublicApi.java`, `SecurityConfig.java:44` | crosscut D5 |
| Q10 | 사용자의 요청이 아닌 실행(배치, 이벤트 처리)이 Service를 부르는 방법이 없다. `UserContextUtil.getCurrentUser()`는 401이고 `@RequirePermission`은 인증 정보가 필요하다 | `API` 7장, `UserContextUtil.java:22-28` | crosscut D10. 오케스트레이터의 잠정안은 `SystemContextUtil.runAsSystem`이다. 이력의 변경자처럼 현재 사용자의 ID를 저장하는 곳에 무엇을 넣는지도 함께 정한다 |
| Q11 | 다른 모듈의 Service를 부르면 그 권한이 현재 사용자에게 적용된다. 기본 역할의 권한 표에 그 권한이 없는 역할은 403이 된다(공지 관리자와 `class:read`). 공지는 판단 순서로 피했다 | `NoticeAccessChecker.java:49-57`, `ClassService.java:34`, `API` 6.4 | 모듈 사이의 호출마다 "호출하는 역할이 그 권한을 갖는가"를 표로 확인한다. 갖지 않는 경로는 판단 순서로 피하거나, 판단 메서드의 권한을 다시 정하거나, 설계 문서의 권한 표를 수정해야 한다 |
| Q12 | 목록의 범위와 "조회할 수 있는 조건"은 SQL이 다른 모듈의 테이블(`CLASS_STAFF`, `ENROLLMENT`)을 직접 읽는다. CLAUDE.md의 "판단에 쓰는 값은 그 모듈의 Service에 묻는다"는 단건의 판단에만 적용되어 있다 | `NoticeMapper.xml:80-82`, `PublishedNoticeMapper.xml:13-14` | 공지의 선례를 규칙으로 적는다("목록의 범위는 SQL의 서브쿼리, 단건의 판단은 Service"). 담당자의 저장 방식이 변경되면 여러 모듈의 XML을 함께 수정해야 한다는 것을 받아들이는 결정이다 |
| Q13 | 설계 문서의 사유 코드에 없는 제약 애너테이션을 쓸지이다. 쓰면 `COMMON_EMAIL` 같은 코드가 응답에 포함된다 | 3.3, `GlobalExceptionHandler.java:136-143` | crosscut D4. 정하기 전에는 3.3의 표에서 `CommonErrorCode`에 있는 것만 쓴다 |
| Q14 | 경로에 ID가 없는데 404를 반환하는 API의 문서이다. 공통 처리는 경로에 `{`가 있을 때만 404를 넣는다 | `CommonErrorResponsesCustomizer.java:50-53` | Controller에 404를 적으면 공통 설명이 대신 들어가지 않으므로 설명을 직접 적어야 한다. 그런 API가 있는지 먼저 확인한다 |
| Q15 | 여러 모듈이 함께 수정하는 공통 파일을 누가 수정하는지이다 | 3.7 | 모듈을 작성하는 쪽은 필요한 변경을 보고하고 한 곳에서 반영한다 |
| Q16 | 파일 추출과 가져오기, 멀티파트 오류 처리의 기반이 없다. 설계 문서는 `xlsx`가 기본이고 v2는 csv만 지원한다 | `API` 1.5, `GlobalExceptionHandler.java:146-192`(멀티파트 처리기가 없다) | crosscut D1~D3 |
| Q17 | v2의 `common`에 있던 문항의 업무 코드(`ChoicesJson`, `QuestionRules`, `common/type`)를 둘 자리이다. `common` 바로 아래에는 클래스를 두지 않고, 시험과 설문이 함께 쓴다 | 2.3 | crosscut 1절. 한 모듈에 두고 다른 모듈이 그 모듈의 Service로 쓰거나, `common`의 새 하위 패키지를 정한다 |
| Q18 | 설계 문서의 "공지 목록 캐시를 무효화한다", 권한 캐시, 감사 로그, 이벤트 발송에 해당하는 코드도 자리 표시도 없다. CLAUDE.md는 "이벤트 발송은 자리만 표시해 두었다"고 하지만 main 코드에 그 표시가 없다 | `API:1469, 1487, 1496, 1506, 1524`(공지 목록 캐시), `API:1633`(권한 캐시), `API:144`(추출의 감사 로그), main 코드 전체 검색(event, cache, audit, TODO, 이벤트, 캐시가 없다) | 새 모듈에서 이 문장들을 구현하지 않는다면 그 사실을 CLAUDE.md의 "아직 구현하지 않은 것"에 적는다. 이벤트는 crosscut D12, D13 |
| Q19 | 전체 범위 역할이면 대상의 존재를 확인하지 않아 없는 부모에 작성하면 DB의 외래키 오류(400, 사유 `COMMON_CONSTRAINT_VIOLATION`)가 된다. 같은 모양(`canCreate`가 전체 범위면 true)을 따르면 다른 모듈에서도 반복된다 | `NoticeAccessChecker.java:49-52`, CLAUDE.md "아직 구현하지 않은 것" | 부모의 존재를 확인하는 판단 메서드를 그 모듈의 Service에 두고 404를 반환할지, 공지처럼 둘지 정한다 |
| Q20 | 테스트의 SQL 모양이다. CLAUDE.md는 "SQL은 테스트 어디서나 컬럼과 VALUES를 한 줄에 하나씩"인데 테스트의 `jdbc.update`는 한 줄이거나 두 줄이다 | `NoticeMapperTest.java:433, 481`, `NoticeE2ETest.java:195-199` | 공지의 테스트가 한 방식(대문자, 짧으면 한 줄)을 따른다 |
| Q21 | 모듈마다 `{Entity}ErrorResponseTest`, `{Entity}ApiDocsTest`를 둘지이다 | 4.4 | 적어도 모듈의 오류 코드 하나의 `message` 문장을 단언하는 테스트는 둔다(basename의 누락을 드러내는 유일한 곳이다) |
| Q23 | `ErrorCodeTest`가 `application.yml`의 basename을 읽지 않는다 | `ErrorCodeTest.java:67-86`, 3.7 | `ErrorCodeTest`가 설정의 basename으로 메시지를 읽게 하면 누락이 한 곳에서 드러난다. 공통 테스트의 수정이므로 한 곳에서 정한다 |

### 6.3 설계 문서와 규칙이 다른 곳

| 번호 | 무엇이 | 근거 | 제안 |
|---|---|---|---|
| Q25 | 설계 문서 1.4는 "Controller는 토큰 인증과 입력 검증만 맡는다"고 한다. CLAUDE.md와 공지의 코드는 요청 객체의 검증을 Service에서 하고(`@Validated`, `@Valid`) Controller에는 `@Valid`가 없다. Controller 단계에서 나는 것은 형식 오류뿐이다. v2는 Controller의 `@Valid`였다 | `API:117`, `NoticeController.java:72`, `NoticeService.java:43, 94`, `V2:notice/rest/NoticeController.java:66` | 새 모듈은 CLAUDE.md와 공지의 코드를 따른다. 설계 문서의 문장을 수정할지는 사용자가 정한다(DOCS는 수정하지 않는다) |
| Q26 | 설계 문서 1.4는 Service의 공개 메서드에 권한 선언이 없으면 아키텍처 테스트(ArchUnit)가 실패하게 한다고 한다. NEW와 V2의 `build.gradle`과 소스에는 ArchUnit이 없고, CLAUDE.md는 규칙 준수를 "나중에 별도의 수단으로 검증한다"고 한다 | `API:121`, `build.gradle`(검색 결과 없음) | 여러 에이전트가 모듈을 나누어 작성하므로 선언의 누락을 확인하는 수단이 필요하다. 정하기 전에는 5.11의 명령으로 확인한다. ArchUnit을 추가하면 `build.gradle`(공통 파일)을 수정해야 한다 |

---

## 부록: 읽은 것과 확인하지 못한 것

읽은 것(모두 읽기만 했다):

- NEW(커밋 `86a51a9`): 공지 main 28개 파일 전부, `mapper/notice` 2개와 `mapper/classes/ClassMapper.xml`, `messages` 4개, `application.yml`(비밀 값은 가리고 읽었다), `db/schema-h2.sql`의 공지 부분과 `schema.sql`과의 차이, `common` 24개와 `security` 10개 가운데 이 문서에 적은 클래스, `classes` 4개, 테스트 16개 클래스와 `ServiceTestConfig`
- V2: 공지 자바 21개와 XML 3개, `common`의 `ApiException`, `ErrorCode`, `ErrorResponse`, `PageQuery`, `PageRequest`, `SortablePageRequest`, `PageResponse`, `security/Access.java`의 메서드 목록, `classes/service/ClassAccess.java`의 `get`
- DOCS: `04. API 정의서.md` 가운데 이 문서에 줄 번호로 적은 곳(1.3의 오류 코드 표, 1.4 보안, 5장의 공지 API, 6.4의 기본 역할 표, 7장의 시스템 처리)과 `02. 유스케이스 정의서.md`의 UC-M15~M25 제목, UC-M18의 본문
- NOTES: `RULES.md`, `ORCHESTRATION.md`, `test_table.py`, `testlist-00-notice.txt`의 `#` 줄, `dossier-crosscut.md`의 표기와 요약(다른 에이전트가 작성 중인 파일이다). 다른 `dossier-*.md`는 읽지 않았다

확인하지 못한 것과 판단으로 적은 것:

- gradle을 실행하지 않았다. 테스트 수 171개는 `@Test`를 센 것이다(`ORCHESTRATION.md`에는 복제 직후 171개가 통과했다고 적혀 있다). `OpenApiConfig`에 태그를 추가하면 `NoticeApiDocsTest.java:111`이 실패한다는 것, basename이 누락되면 `message`가 키 문자열이 된다는 것, SELECT에서 빠진 컬럼이 엔티티의 기본값으로 남는다는 것, 모든 필드 비교에서 `Instant.now()`가 DB의 정밀도 때문에 어긋날 수 있다는 것은 코드를 읽고 판단한 것이다.
- 공지 밖의 모듈(v2의 identity, course, development, classes, learning, survey)과 설계 문서의 대조는 하지 않았다. 2.4의 "다른 모듈도 같은 종류의 차이가 있을 가능성"은 추정이다. 모듈별 대조는 `dossier-*.md`에 있다.
- `01. 시스템 설계서.md`와 `03. 엔티티 정의서.md`는 이 문서를 위해 읽지 않았다.
- 줄 번호는 커밋 `86a51a9` 기준이다. 사용자가 lms-api-basic을 계속 다듬고 있으므로 원본과는 달라질 수 있다.
- PostgreSQL에서의 동작(`ON CONFLICT DO NOTHING`, JSONB 컬럼에 문자열을 넣는 것)은 확인하지 않았다. 테스트는 모두 H2의 PostgreSQL 모드이다.
