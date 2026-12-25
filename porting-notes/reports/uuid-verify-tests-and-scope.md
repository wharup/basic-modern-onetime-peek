# 테스트의 검출력과 변경 범위 확인

측정은 모두 스크래치 폴더에서 `javac`와 `java`로 했다. 두 프로젝트와 설계 문서는 읽기만 했고 gradle은 실행하지 않았다.
측정하는 동안 메인 세션의 전체 테스트가 같은 PC에서 실행 중이었으므로, 시간에 좌우되는 비율(변이 c, d, e, l)은 한가한 PC에서 더 높게 나올 수 있다.

- 실행기: `test-src/com/example/lms/common/util/Runner.java`. 프로젝트의 `UuidV7Test.java`를 그대로 복사해 컴파일하고(assertj 3.27.7, junit-jupiter-api 6.1.3은 gradle 캐시의 jar), 테스트 메서드를 리플렉션으로 호출한다. 순서는 JUnit의 기본 순서(`ReflectionUtils.defaultMethodSorter`, 이름의 hashCode)와 같게 했고 T1 → T3 → T2이다.
- T1 = `생성한_값은_UUIDv7이다`, T2 = `같은_밀리초에_생성한_값도_생성한_순서대로_커진다`, T3 = `여러_스레드가_동시에_생성해도_순번이_겹치지_않는다`
- 시도마다 JVM을 새로 띄웠다(gradle의 테스트 JVM에서도 이 테스트는 한 번만 실행된다).

## 1. 변경 범위

| 확인 | 결과 |
|---|---|
| basic-modern `git status --short --untracked-files=all` | ` M UuidV7.java`, ` M NoticeController.java`, ` M NoticeApiDocsTest.java`, `?? UuidV7Test.java` 네 개뿐이다 |
| basic-modern `git diff --stat` | UuidV7 +28/-10, NoticeController +1, NoticeApiDocsTest +24. 그 밖의 줄은 없다. `git diff --check` 통과 |
| 새 프로젝트 `git status --short --untracked-files=all` | ` M CLAUDE.md`, ` M CODE-REVIEW.md`, ` M UuidV7.java`, `?? UuidV7Test.java` |
| 줄 끝(파이썬으로 바이트 확인) | 네 파일 모두 CRLF 0, CR 0, BOM 없음, 마지막 줄바꿈 있음(UuidV7 LF 45, UuidV7Test LF 56, NoticeController LF 132, NoticeApiDocsTest LF 143) |
| 두 프로젝트의 파일 비교(sha256 앞 16자리) | UuidV7.java `24f0da560fe471ee` 동일, UuidV7Test.java `13e9170c72a8eaf5` 동일, NoticeController.java `5201a4432ddc2430` 동일 |

참고: basic-modern은 `core.autocrlf=true`라 `git diff`가 "LF will be replaced by CRLF" 경고를 낸다. 인덱스는 LF이고 작업 트리의 109개 파일 가운데 103개가 이미 LF이므로 이번 변경이 줄 끝을 바꾼 것은 아니다.

## 2. UuidV7Test의 변이 확인

"junit"은 세 테스트를 JUnit 순서로 한 JVM에서 실행한 것, "단독"은 그 테스트만 새 JVM에서 실행한 것이다. 숫자는 실패한(변이를 잡은) JVM 수이다.

| 변이 | 내용 | junit 40회 | 단독 40회 | 잡은 테스트 | 가짜 시계 하니스 |
|---|---|---|---|---|---|
| a | 수정 전 구현 | 40/40 | - | T2 40, T3 40 | - |
| b | `synchronized` 제거 | 40/40 | T3 40/40 | T3 | - |
| c | `MAX_SEQUENCE = 0xFFFF` | 2/40 | T2 0/40 | T2 | 실패(결정적) |
| d | 순번 소진 시 시각을 올리지 않고 순번만 0 | 1/40 | T2 0/40 | T2 | 실패(결정적) |
| e | `millis != lastMillis`이면 현재 시각을 그대로 사용 | 0/40 | T2 0/40 | 없음 | 실패(결정적) |
| f | 시작 순번을 `nextInt(0x1000)` | 0/40 | - | 없음 | 통과(결함 아님) |
| g1 | 변형 비트 `\| 0x8000…`를 제거 | 40/40 | - | T1 | - |
| g2 | 마스크를 `0x7FFF…`로 | 40/40 | - | T1 | - |
| g3 | 변형 비트를 `0xC000…`로 | 40/40 | - | T1 | - |
| h | 버전을 `0x4000`으로(추가) | 40/40 | - | T1 | - |
| i | 뒤 62비트를 무작위가 아닌 0으로(추가) | 0/40 | - | 없음 | - |
| j | 시작 순번을 항상 0으로(추가) | 0/40 | - | 없음 | 통과 |
| k | `millis >= lastMillis`이면 순번을 새로 시작(추가) | 40/40 | - | T2 40, T3 40 | - |
| l | `lastSequence <= MAX_SEQUENCE`(경계 하나 차이, 추가) | 0/40 | T2 0/40 | 없음 | 실패(결정적) |

원자료: `results-mutants.txt`

### 잡히지 않는 변이의 판단

- **c, d, l(순번 소진 분기)과 e(시계 역행 분기)는 실제 결함이고, 테스트가 약한 것이다.** 가짜 시계 하니스(`sim-src/.../SimHarness.java`, `System.currentTimeMillis()`만 가짜 시계로 치환한 사본)에서 올바른 구현은 시계 정지 10,000개(순번 소진 2회), 5초 역행, 1ms 흔들림을 모두 통과했고, c, d, e, l은 첫 시나리오에서 바로 실패했다.
  - 원인: 테스트가 순번 소진에 이르지 못한다. 새 JVM에서 연달아 10,000개를 생성하는 데 약 75ms가 걸렸고 한 밀리초에 가장 많이 생성된 개수가 1,097개였다(20회 가운데 순번 소진 0회). 순번 소진에는 한 밀리초에 2,049~4,096개가 필요하다. 그래서 `UuidV7.java` 33~36행(순번을 다 쓰면 다음 밀리초로)은 테스트가 통과해도 거의 실행되지 않는다.
  - 개수를 늘려도 확실하지 않다. T2와 같은 확인을 100,000개로 하면 c 1/20, d 2/20, e 3/20, l 0/20, 1,000,000개(약 0.65초)로 해도 c 18/20, d 20/20, e 18/20, l 18/20이다(`big.sh`).
  - 영향: 이 분기가 틀려도 뒤 62비트가 무작위라 ID가 겹치지는 않는다. 깨지는 것은 "생성한 순서대로 커진다"뿐이고, 한 JVM이 한 밀리초에 2,049개 이상을 생성하거나 시계가 뒤로 갈 때만 드러난다.
- **f, j는 결함이 아니다.** 순서와 유일성에 영향이 없다(가짜 시계 하니스 통과). f는 순번 소진이 조금 더 자주 일어날 뿐이다. 테스트로 잡을 필요가 없다.
- **i(뒤 62비트가 무작위가 아님)는 한 JVM 안에서는 드러나지 않는 결함이다.** 앞 64비트만으로 유일하기 때문이다. 서버가 둘 이상이거나 재시작한 뒤에는 유일성이 시작 순번 11비트에만 기대게 된다. T1이 10,000개의 뒤 64비트가 서로 다른지 한 줄로 확인하면 잡힌다. 필수는 아니다.

### 결정적으로 확인하려면(제안, 구조 변경이라 대화가 먼저다)

시각을 인자로 받는 package-private 메서드를 하나 두고 `next()`가 `System.currentTimeMillis()`를 넘기게 하면, 같은 시각으로 10,000개를 생성해 순번 소진을, 더 이른 시각을 넘겨 시계 역행을 확인할 수 있다. 주의할 점은 상태가 static이라 테스트가 미래의 시각을 넘기면 그 JVM의 나머지 ID가 모두 그 시각에 묶인다는 것이다. 테스트는 현재 시각 이하만 넘겨야 한다.

## 3. UuidV7Test의 오탐

| 실행 | 결과 |
|---|---|
| 올바른 구현, 새 JVM 300회(세 테스트) | 실패 0 |
| 한 JVM에서 500회 반복(순번 소진이 잦은 상태) | 실패 0 (46.9초, 1회 약 94ms) |
| 다른 스레드 4개가 `next()`를 계속 부르는 동안 100회 반복 | 실패 0 |
| 다른 스레드 12개가 `next()`를 계속 부르는 동안 50회 반복 | 실패 0 |
| 가짜 시계: 정지, 5초 역행, 진행, 1ms 흔들림 | 모두 통과 |

원자료: `results-orig.txt`

- 느린 PC: 시간에 대한 단언이 없다. 느리면 "같은 밀리초"가 덜 생길 뿐이고 실패하지 않는다(대신 확인하는 것이 줄어든다).
- 시계 조정: 뒤로 가도 구현이 직전 시각을 유지하므로 T2가 실패하지 않는다(가짜 시계로 확인).
- 같은 JVM의 다른 테스트: `next()`가 전역으로 단조 증가라 다른 스레드가 끼어들어도 한 스레드가 본 값은 순서대로이다(잡음 스레드로 확인). `build.gradle`에 병렬 설정이 없고 `junit-platform.properties`도 없다.
- 스레드 풀 종료: `try (ExecutorService …)`는 Java 19 이상에서 `close()`가 종료를 기다린다(프로젝트는 Java 25). `prefixes`는 main 스레드만 변경한다.
- `isSorted()`는 `UUID.compareTo`(부호 있는 비교)를 쓴다. 시각 48비트의 맨 위 비트가 1이 되는 것은 약 6429년이라 문제가 없다.

## 4. `API_문서의_모든_API에_성공_응답이_포함된다`

판정 코드를 그대로 옮겨 합성 문서로 실행했다(`docs-src/DocsCheck.java`, json-path 3.0.0).

| 문서 | 결과 |
|---|---|
| 200과 400 | 통과 |
| 400뿐 | 실패(`PUT /a`) |
| `default`뿐, `default`와 400 | 실패(성공 응답이 없는 것으로 판정) |
| `2XX` | 통과 |
| 302뿐 | 실패 |
| 경로 수준 `parameters`, `servers`(배열) | `ClassCastException`(JSONArray → Map) |
| 경로 수준 `summary`, `$ref`(문자열) | `ClassCastException`(String → Map) |
| 경로 수준 `x-…` 확장(객체), `responses`가 없는 operation | `NullPointerException` |
| `paths`가 빈 객체 | 실패(`isNotEmpty`) |
| `paths` 없음 | `PathNotFoundException` |

- 이 프로젝트의 customizer 셋(`CommonErrorResponsesCustomizer`, `CommonRequestHeadersCustomizer`, `SortOptionsOperationCustomizer`)은 operation만 변경하고 경로 수준 키를 넣지 않는다(앞의 둘은 `item.readOperations()`의 operation, 셋째는 `OperationCustomizer`이다. 셋 다 코드로 확인했다). 지금은 영향이 없다.
- 경로 수준 키가 생기면 조용히 통과하지 않고 예외로 실패한다. 다만 "성공 응답이 없는 API"라는 메시지가 아니라 `ClassCastException`이라 원인을 알기 어렵다.
- `@ApiResponse`의 `responseCode` 기본값은 `"default"`이다. 코드를 생략한 `@ApiResponse(description = …)`만 적은 API는 이 테스트에서 실패한다. 이 프로젝트의 관례(상태 코드를 항상 적는다)에서는 타당하다.
- 범위: 테스트의 설정이 `NoticeController`, `PublishedNoticeController`만 가져온다. basic-modern의 Controller는 이 둘뿐이라 지금은 "모든 API"가 맞다. 모듈이 늘면 이름과 달라진다(새 프로젝트는 그래서 최상위 `ApiDocsTest`로 분리했다).

### 기능 확인인가 규칙 검사인가

경계에 있고, 규칙 검사에 더 가깝다고 본다.

- 같은 파일의 기존 셋은 이 프로젝트의 코드(customizer 셋)가 문서에 넣은 결과를 확인한다. 그 코드를 삭제하면 실패한다.
- 새 테스트가 확인하는 성공 응답은 프로젝트의 코드가 넣는 것이 아니다. springdoc이 넣거나, 오류 `@ApiResponse`를 적은 메서드에서는 개발자가 `@ApiResponse(responseCode = "200", …)`를 적어야 들어간다. 실패하는 원인은 "애너테이션 한 줄을 빠뜨렸다"뿐이다. CLAUDE.md 165행이 테스트하지 않겠다고 한 "애너테이션이 붙어 있는지 같은 규칙 준수"와 원인이 같다.
- 다른 점은 애너테이션의 유무가 아니라 결과(문서)를 확인한다는 것이다. 기존 테스트도 `post.responses['201']`의 존재(120행)와 태그처럼 애너테이션에서 나온 결과를 확인한 선례가 있다. 그리고 실제 결함(PUT의 문서에 2xx 없음)을 잡았다.
- 그래서 남길 근거는 충분하지만, 남긴다면 CLAUDE.md "API 문서" 절에 규칙(오류를 적으면 성공 응답도 적는다)과 이 테스트가 그것을 확인한다는 문장이 필요하다. 지금은 규칙이 문서에 없고 테스트만 있다.

## 5. 규칙 준수

| 항목 | 결과 |
|---|---|
| 테스트 이름이 한글 문장 | 네 개 모두 맞다 |
| 단계 주석 `//1.` | 맞다(`// 1.` 없음) |
| 주석의 문체 | 문장은 "~다", 단계 주석은 기존과 같은 명사형("…생성", "…확인") |
| 쓰지 않는 표현(노출, 보내다, 거부, 초안, 고치다, 바꾸다, 만들다, 지우다, 돌려준다) | 두 프로젝트의 추가된 줄에 없다(grep) |
| 이름 | `next()`는 그대로, `lastMillis`, `lastSequence`, `MAX_SEQUENCE`. 불리언 없음. 클래스 이름은 변경하지 않았다 |
| UuidV7.java의 주석 | 클래스 Javadoc 2문단, 분기마다 1줄씩 3줄. 분기 주석은 각각 코드만으로 알 수 없는 이유(`0x0800`의 뜻, 시계 역행, 순번 소진)를 적었다. 불필요한 주석은 없다고 본다 |

사소한 것 둘.

- `NoticeApiDocsTest`의 클래스 Javadoc(32행)은 "공통 오류 응답, 공통 헤더, 페이지 범위와 허용 정렬"만 적고 성공 응답이 없다.
- T3의 이름은 "순번이 겹치지 않는다"인데 확인하는 것은 시각과 순번을 합친 앞 64비트이다(순번만은 밀리초가 다르면 겹친다). 단계 주석은 정확하다.

## 6. 문서와의 정합

### basic-modern의 CLAUDE.md

이번 변경으로 틀린 문장이 된 것은 없다. 빠진 것은 다음과 같다.

| 줄 | 지금 | 빠진 것 |
|---|---|---|
| 14 | "기본키는 UUIDv7, …" | 같은 밀리초에 생성한 값도 생성한 순서대로 커지고 한 JVM 안에서만 보장한다는 것(새 프로젝트 CLAUDE.md 15행에 해당) |
| 160~162("API 문서" 절) | springdoc, 태그, 공통 오류 세 줄 | 오류를 `@ApiResponse`로 적는 메서드에는 성공 응답도 적는다는 규칙과 이유(새 프로젝트 CLAUDE.md 173행에 해당) |
| 173 | 순수 단위: `SortValidatorTest`, `OrderedTest`, `PermissionCheckerTest`, `ErrorCodeTest` | `UuidV7Test` |
| 174 | "공지의 오류 응답과 API 문서는 … (`NoticeErrorResponseTest`, `NoticeApiDocsTest`)" | 틀리지 않다. `NoticeApiDocsTest`가 모든 API의 성공 응답을 확인한다는 것을 적을지는 선택이다 |
| 165 | "애너테이션이 붙어 있는지 같은 규칙 준수 … 는 테스트하지 않는다" | 4절의 판단에 따라 새 테스트와의 관계를 정해야 한다 |

### 설계 문서

수정이 필요한 문장은 없다.

- `03. 엔티티 정의서.md` 6행 "모든 식별자(`id`)는 UUIDv7이며 컬럼 타입은 `UUID`이다": 그대로 맞다. 생성 방식(순번)은 적혀 있지 않다.
- `04. API 정의서.md` 13행(ID는 UUIDv7 문자열), 1151행(㉖ 공지 수정, 성공 200), 1478행(응답 `NoticeResponse`): 코드와 같다. 이번 변경은 문서에 빠져 있던 것을 넣은 것이라 정의서는 이미 맞다.
- `04. API 정의서.md` 1511행(㉙ 변경 이력) "정렬은 createdAt desc 고정": 같은 일시일 때의 순서(ID 내림차순)는 적혀 있지 않다. 원래 없던 것이고 이번 변경으로 틀려진 것은 아니다.

### 새 프로젝트

- CLAUDE.md: 15행(UuidV7), 185행(`UuidV7Test`), 216행(`NoticeController`를 수정한 파일 목록에서 제외), "아직 구현하지 않은 것"의 간헐 실패 항목 삭제가 이번 변경과 맞다. `NoticeController.java`가 두 프로젝트에서 같으므로 216행의 제외도 맞다.
- CODE-REVIEW.md 125행: "리뷰 뒤에 수정함"이 붙었다. 위치 칸 `common/util/UuidV7.java:14-26`은 수정 전의 줄 번호이다(지금은 23~44행).
- CODE-REVIEW.md 166행 "basic-modern(`lms-api-basic`)과 `lms-api-v2`는 수정하지 않았다(`git status`가 비어 있다)": 지금은 basic-modern에 변경 넷이 있어 125행의 "basic-modern에도 반영"과 어긋난다.
- `porting-notes/cookbook.md` 1100행 "UUIDv7은 앞의 48비트가 밀리초 시각이고 나머지는 난수이다(`NEW:common/util/UuidV7.java:14-26`). 같은 밀리초에 생성한 두 ID의 순서는 생성 순서와 같다고 볼 수 없다": 낡았다.
- `porting-notes/W1-NOTES.md` 43행 "`UuidV7.next()`는 같은 밀리초 안에서는 생성한 순서와 ID의 순서가 다를 수 있다": 낡았다(작업 당시의 기록이다).

## 7. 테스트 목록 표(`build/test-list/notice-test-summary.html`)

표는 셋이다. 열은 `유스케이스 | REST API | 묶음 | 구분 | 기능 | 실제 테스트하는 내용 | 확인하는 경우`에 테스트 클래스가 이어진다.

| 표 | 테스트 클래스 열 |
|---|---|
| Published Notice | `PublishedNoticeE2ETest`, `PublishedNoticeServiceTest`, `PublishedNoticeMapperTest` |
| Notice | `NoticeE2ETest`, `NoticeServiceTest`, `NoticeMapperTest` |
| 공통 | `NoticeErrorResponseTest`, `PermissionCheckerTest`, `ValidationErrorResponseTest`, `TimeFormatTest` |

- 새 테스트 넷이 들어갈 자리는 지금 없다. 순수 단위 가운데 표에 있는 것은 `PermissionCheckerTest`뿐이고 `SortValidatorTest`(11), `OrderedTest`(3), `ErrorCodeTest`(1)는 표에 없다. `NoticeApiDocsTest`의 기존 테스트 셋도 표에 없다. `ClassServiceTest`(3), `ClassMapperTest`(1)도 없다.
- 그래서 지금의 관례대로면 새 넷도 넣지 않는 것이 일관된다. 넣는다면 "공통" 표에 열 `NoticeApiDocsTest`, `UuidV7Test`를 추가하고 다음 행을 둔다(그러면 `NoticeApiDocsTest`의 기존 셋도 같은 묶음에 넣어야 한다).

| 유스케이스 | REST API | 묶음 | 구분 | 기능 | 실제 테스트하는 내용 | 확인하는 경우 | 테스트 |
|---|---|---|---|---|---|---|---|
| 공통 | 모든 API | API 문서를 제공한다 | 정상 | 모든 API의 문서에 성공 응답을 포함한다 | 문서의 모든 API에 2xx 응답이 있다 | 공지 관리와 게시된 공지의 모든 API | `NoticeApiDocsTest.API_문서의_모든_API에_성공_응답이_포함된다` |
| 공통 | ID를 생성하는 모든 기능 | ID를 생성한다 | 정상 | 생성한 ID는 UUIDv7이다 | 연달아 생성한 값의 버전이 7이고 변형이 2이다 | 10,000개 | `UuidV7Test.생성한_값은_UUIDv7이다` |
| | | | 정상 | 같은 밀리초에 생성한 ID도 생성한 순서대로 커진다 | 연달아 생성한 값이 생성한 순서대로 커지고 겹치는 값이 없다 | 10,000개 | `UuidV7Test.같은_밀리초에_생성한_값도_생성한_순서대로_커진다` |
| | | | 정상 | 동시에 생성해도 ID가 겹치지 않는다 | 동시에 생성한 값의 앞 64비트(시각과 순번)가 모두 다르다 | 스레드 8개가 10,000개씩 | `UuidV7Test.여러_스레드가_동시에_생성해도_순번이_겹치지_않는다` |

- 이번 변경과 무관하게 본 것: `NoticeServiceTest`와 `PublishedNoticeServiceTest`의 `공지_ID가_null이면_입력_오류를_반환한다`도 표에 없다(나머지 테스트는 모두 있다).
