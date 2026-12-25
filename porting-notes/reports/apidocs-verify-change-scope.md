# 변경 범위와 테스트의 검증 (w6-apidocs)

대상: `C:/Users/wharu/AppData/Local/Temp/claude/s/873004704476/scratchpad/peek/wt/apidocs`, 브랜치 `w6-apidocs`, `main`(aa6a151)...`HEAD`(fa51907). 작업 트리는 변경 없이 HEAD와 같다(`git status --short`가 비어 있다).

검증자는 읽기만 했다. gradle과 서버는 실행하지 않았다. 실행한 것은 이 폴더의 `vcs_*.py`(소스와 문서를 읽는 스크립트)와 `scripts/test-list/test_table.py --check`(읽기만 한다)이다.

## 결론

- 결함은 찾지 못했다. src/main의 변경은 Controller 메서드 47개에 성공 응답 애너테이션을 추가한 56줄뿐이고, 수정 전후 문서의 차이는 47개 API의 200 응답과 새 스키마 14개뿐이다. 수정 후 문서에 2xx가 없는 API는 0개이다.
- 작은 문제 4건과 확인이 필요한 것 1건이 있다(아래 "문제").

## 1. diff

`git diff main...HEAD --stat`: 19개 파일, 129줄 추가, 삭제 0줄.

| 구분 | 파일 | 줄 |
|---|---|---|
| src/main | Controller 17개 | +56 |
| src/test | `ApiDocsTest.java`(새 파일) | +69 |
| scripts | `scripts/smoke/smoke.py` | +4 |

- src/main에 추가된 56줄은 세 가지 줄뿐이다(`git diff -U0`의 `+` 줄을 종류별로 셈). 삭제된 줄은 없다.
  - `@ApiResponse(responseCode = "200", useReturnTypeSchema = true)` 38줄
  - `@ApiResponse(responseCode = "200", description = "첨부 파일. UTF-8(BOM 포함) 형식이고 첫 줄은 열 이름임",` 9줄
  - `content = @Content(mediaType = "text/csv", schema = @Schema(type = "string", format = "binary")))` 9줄
- import는 추가되지 않았다. 추출 9개가 있는 8개 파일은 main에서 이미 `Content`, `Schema`를 import해 쓰고 있었다(예: `UserController.java:36-37`, main에서 `@Content` 6회 사용).
- 메서드 단위 비교(`vcs_source.py`): main과 HEAD의 Controller 메서드는 124개로 같고 매핑의 집합도 같다. 애너테이션 묶음이나 시그니처가 달라진 메서드는 47개이고, 그 집합은 `no2xx-before.json`의 47개와 같다. 47개 모두 추가한 줄을 빼면 main의 묶음과 글자까지 같다(한 줄 38, csv 두 줄 9, 그 밖 0). 동작, 오류 응답, 설명, 매핑이 달라진 곳은 없다.
- 메서드 하나에 2xx `@ApiResponse`가 둘인 곳, 같은 코드가 두 번인 곳, `@ResponseStatus`와 2xx `@ApiResponse`가 함께 있는 곳은 없다. HEAD의 124개는 다음 네 가지뿐이다.
  - 오류 `@ApiResponse` + 200 `@ApiResponse`, `@ResponseStatus` 없음: 49 (이번 47 + 원래 있던 추출 2)
  - 애너테이션 없음(자동 200): 36
  - `@ResponseStatus` + 오류 `@ApiResponse`: 36
  - `@ResponseStatus`만: 3
- 위치와 글자(`vcs_order.py`): 성공 응답 49개 모두 `@Operation` 바로 뒤, 오류 `@ApiResponse` 바로 앞에 있다. csv 두 줄 11개(새 9 + 원래 2)는 글자까지 같다. 예: `ClassController.java:67-68`(추출), `ClassController.java:95`(수정).
- csv 두 줄을 추가한 9개는 지시된 9개 경로와 같다. `FileResponseUtil.attachment`를 부르는 Controller 메서드는 11개이고(`grep`), `ResponseEntity<byte[]>`를 반환하는 메서드도 그 11개뿐이다. 11개 모두 csv 두 줄이 있다.
- 설명이 실제와 일치하는지: `FileResponseUtil.java`는 `text/csv`(UTF-8)와 `Content-Disposition: attachment`로 응답하고, 추출 11개는 모두 `CsvUtil.toExportFile`로 파일을 생성하며 이 메서드는 BOM 뒤에 열 이름을 먼저 쓴다(`CsvUtil.java:54-55`).
- 한 줄을 추가한 38개의 문서 스키마는 Controller의 반환 타입과 같다(`vcs_types.py`, 38개 모두 일치. 예: `PUT /users/{userId}/user-roles`는 `List<UserRoleResponse>`이고 문서는 `UserRoleResponse`의 배열).
- `NoticeApiDocsTest.java`는 diff에 없다. `git diff main HEAD -- src/test/java/com/example/lms/notice`가 비어 있다(공지의 Controller 둘만 불러오는 구성, 테스트 3개).

## 2. 수정 전후의 문서 (`vcs_docs.py`)

| 항목 | 수정 전 | 수정 후 |
|---|---|---|
| 경로 수 | 90 | 90 |
| API 수 | 124 | 124 |
| 2xx가 없는 API | 47 | 0 |
| components.schemas | 137 | 151 |

- 수정 전에 2xx가 없던 47개는 `no2xx-before.json`과 같은 집합이다(PUT 21, POST 16, GET 10).
- 달라진 API는 47개이고 누락 목록과 같은 집합이다. 47개 모두 차이는 `responses/200`이 추가된 것 하나뿐이다. 응답이나 파라미터가 사라지거나 설명, 스키마가 달라진 API는 없다.
- 수정 후 124개 모두 2xx 응답이 정확히 하나이다(200이 85, 201이 20, 204가 19). 소스의 `@ResponseStatus`와 문서의 2xx 코드가 124개 모두 일치한다.
- 추가된 200의 모양: 38개는 설명 `OK`, `application/json`으로 원래 자동 생성된 200 36개와 같다. 9개는 원래 있던 추출 2개와 같다. `/export`로 끝나는 11개의 200 응답은 JSON으로 비교해 한 종류이다.
- components: schemas에 14개가 새로 생겼고(Assignee, ClassAssigneesResponse, ClassStatusResponse, CourseDevProjectReviewResponse, CourseDevProjectSubmitResponse, EnrollmentStatusResponse, ExamAnswerGradeResponse, ExamAttemptResultResponse, ExamAttemptSubmitResponse, ExamResultAnswerResponse, ImportResult, LessonProgressUpdateResponse, RowError, SubmissionGradeResponse), 사라지거나 달라진 것은 없다. 14개 모두 추가된 200 응답에서 도달할 수 있고 다른 요청이나 응답은 참조하지 않는다. securitySchemes와 문서의 최상위 항목(info, servers, tags, security)은 같다.
- 스크립트가 찾은 문제 수는 0이다.

## 3. `ApiDocsTest`

`src/test/java/com/example/lms/ApiDocsTest.java`(69줄).

- 모든 경로와 모든 HTTP 메서드를 보는가: `readResponses`(59-68행)가 `paths`의 모든 경로와 경로 항목의 모든 키를 `"GET /api/v1/..."` 모양의 키로 모은다. 빠지는 메서드는 없다.
- 2xx의 판단: 응답 코드가 `2`로 시작하는지 본다(39행). 200, 201, 204, `2XX`를 인정하고 `default`는 인정하지 않는다.
- 추출 API를 찾는 기준: 키가 `/export`로 끝나는지 본다(48행). 문서의 11개가 모두 해당하고, 경로에 `export`가 들어간 API도 그 11개뿐이다.
- 빈 문서: 두 테스트 모두 확인할 대상이 비어 있으면 실패한다(35행, 49행).
- 실패 메시지: 조건에 걸린 API의 목록이 `as(...)`의 설명과 함께 출력된다(38-41행, 52-55행).
- 같은 판단을 문서 파일에 적용한 결과(`vcs_testlogic.py`):

| 문서 | 테스트 1 | 테스트 2 |
|---|---|---|
| 수정 전 | 실패(47개) | 실패(9개) |
| 수정 후 | 통과 | 통과(11개 확인) |
| 빈 문서 | 실패 | 실패 |
| 수정 후에서 `PUT /notices/{noticeId}`의 200 삭제 | 실패(그 API 1개) | 통과 |
| 수정 후에서 `users/export`의 200을 application/json으로 변경 | 통과 | 실패(그 API 1개) |
| 수정 후에서 추출 API를 모두 삭제 | 통과 | 실패 |

- 작업자의 로그에도 테스트 2가 수정 전에 실패한 기록이 있다(`logs/apidocs-csv-fail-first.log`: `ApiDocsTest.java:55`에서 실패, 17:16:11. 그 뒤 `apidocs-csv-pass.log`).
- 전체 컨텍스트의 구성: `@SpringBootTest`의 H2 DB 이름은 `lms-api-docs`이고 src 전체에서 이 이름을 쓰는 곳은 이 클래스뿐이다(DB 이름 37개가 모두 한 번씩 나온다). `@AutoConfigureMockMvc`와 URL의 나머지 옵션은 `SurveyE2ETest.java:44-45`와 같다.
- 기본 데이터와 배치: `app.seed.enabled`가 true라 `DataSeeder`가 이 DB에 기본 데이터를 저장하고, `ExamExpiryJob`(60초 뒤부터), `EnrollmentExpiryJob`(0시 10분)이 이 컨텍스트에서도 실행될 수 있다. 다른 E2E 테스트(`SurveyE2ETest` 등)와 같은 조건이고, 이 테스트는 DB를 읽지 않고 문서만 읽으므로 영향이 없다.
- 테스트 클래스에 중첩된 `@RestController`(`TimeFormatTest`, `ValidationErrorResponseTest`)는 테스트 클래스 안에 있어 전체 컨텍스트의 스캔에서 제외된다. 다만 테스트 컨텍스트의 문서가 실제 서버의 문서와 같은 124개인지는 실행하지 않아 확인하지 못했다.
- 테스트 규칙: 메서드 이름은 한글 문장이고 본문은 `//1.`, `//2.`로 나뉜다. 문서의 내용(기능)을 확인한다. 쓰지 않는 말은 없다.
- 실행 결과(작업자의 것): `build/test-results/test/TEST-com.example.lms.ApiDocsTest.xml`에 2개 통과(17:18:45), 전체 1428개에 실패 0. `test_table.py --check`가 센 소스의 테스트 수도 1428이다. 소스의 마지막 수정(17:16:19)보다 뒤의 결과이다.

## 4. `scripts/smoke/smoke.py`

- 추가한 확인(1252-1255행)은 실제 서버의 `/v3/api-docs`에서 2xx 응답이 없는 API를 모아 비어 있는지 본다. 테스트 1과 같은 판단이다. 바로 위의 `api docs operations`와 같은 모양(`check(이름, (res.status, {...}), 200, lambda)`)이고, 실패하면 `check`가 본문(API 목록)을 600자까지 출력한다.
- 실제 실행(작업자의 것): `logs/apidocs-smoke.log:690-691`에 두 확인이 OK, 713행에 `TOTAL: 653  PASS: 653  FAIL: 0`.
- 다른 점은 아래 "문제" 2에 적었다.

## 5. 남아 있거나 다시 생길 수 있는 곳

- 오류 `@ApiResponse`가 있고 `@ResponseStatus`도 성공 `@ApiResponse`도 없는 Controller 메서드는 HEAD에 없다(`vcs_source.py`). 같은 기준을 main에 적용하면 정확히 누락 목록의 47개가 나오므로 기준이 맞다.
- `@ApiResponses`로 묶어 적은 곳, 클래스에 적은 `@ApiResponse`, `@Operation(responses = ...)`, Controller가 아닌 클래스의 `@ApiResponse`는 없다. `ResponseEntity`로 상태를 정하는 Controller 메서드는 추출 11개(200)뿐이고 `HttpServletResponse`로 상태를 정하는 곳은 없다.
- 다시 생기면 `ApiDocsTest`의 테스트 1이 실패한다. 추출 API를 승인된 한 줄로 적으면 테스트 2가 실패한다.

## 문제

1. (작음) 작업 폴더의 `CLAUDE.md`가 이번 변경과 맞지 않는다.
   - 218행: "124개 API 가운데 47개에 성공 응답(2xx)이 없다. ... 수정하지 않았다"가 남아 있다. 지금은 사실이 아니다.
   - 21행: smoke의 확인이 "652개"로 적혀 있다. 지금은 653개이다(`logs/apidocs-smoke.log:713`).
   - 171행: "Controller에는 그 API에서만 나는 오류만 적는다"에 오류를 적으면 성공 응답도 함께 적는다는 내용이 없다. 이 문장만 따르면 같은 누락이 다시 생긴다(테스트가 잡기는 한다).
   - 183행: 테스트 묶음의 설명에 `ApiDocsTest`(테스트의 최상위 패키지, 전체 컨텍스트)가 없다.
2. (작음) `smoke.py`의 확인은 테스트 1만 옮긴 것이다. 추출 API의 문서가 `text/csv`인지(테스트 2)는 실제 서버에서 확인하지 않는다. 또 HTTP 메서드를 get, post, put, delete로 한정한다(1250행의 기존 확인과 같은 방식). 지금은 그 밖의 메서드가 없어 결과가 같다.
3. (작음) `ApiDocsTest.readResponses`(64-66행)는 경로 항목의 모든 키를 API로 본다. 경로 항목에 `parameters`, `summary` 같은 키가 생기면 정상인 문서에서 테스트 1이 실패한다(`PARAMETERS /api/v1/...`가 성공 응답이 없는 API로 나온다). 지금의 문서에는 그런 키가 없다(수정 전후 모두 0개). 결함을 놓치는 방향은 아니다.
4. (작음) 테스트 2는 추출 API를 경로의 끝(`/export`)으로만 찾고, 200 응답에 `text/csv`가 있는지만 본다. 파일을 응답하면서 경로가 `/export`로 끝나지 않는 API가 생기면 확인하지 않고, `text/csv`와 `application/json`을 함께 적어도 통과한다. 지시된 기준 그대로이며 지금의 11개는 모두 잡는다.
5. (확인 필요) 다음 작업자의 첫 전체 실행에서 `NoticeE2ETest.공지를_작성하고_수정하고_게시하고_보관한다`가 실패했다(`logs/apidocs-full2.log:12-13`, `NoticeE2ETest.java:89`, 이력의 순서 `ARCHIVE, PUBLISH, UPDATE`의 확인). 뒤의 두 실행은 통과했다(`apidocs-full-r1.log`, `apidocs-full-r2.log`). 이 테스트와 공지의 소스는 main과 같고(`NoticeController`에 애너테이션 한 줄만 추가) DB도 `ApiDocsTest`와 다르므로 이번 변경과 무관해 보인다. 원인으로 보이는 것은 정렬의 동률이다. 이력은 `ORDER BY H.CREATED_AT DESC, H.ID DESC`(`NoticeMapper.xml:165`)이고 `UuidV7.next()`는 같은 밀리초 안에서 순서를 보장하지 않는다(난수). 재현하지 못했으므로 원인은 확인하지 못했다.

## 확인하지 못한 것

- gradle을 실행하지 않았다. 테스트가 통과한다는 것은 작업자가 남긴 `build/test-results`와 로그로만 확인했다.
- `api-docs-after.json`이 HEAD로 빌드한 서버에서 받은 것인지는 직접 확인하지 못했다. 시각(소스 17:16:19, bootJar 17:17:41, 문서 17:19)과 내용(소스의 애너테이션 124개와 문서의 2xx가 모두 일치, 추출 11개가 text/csv)은 HEAD와 맞는다.
- 테스트 컨텍스트(MockMvc)가 생성한 문서가 실제 서버의 문서와 같은지는 확인하지 못했다. `ApiDocsTest`는 API의 수(124)를 확인하지 않는다(수는 `smoke.py`가 확인한다).
- `NoticeE2ETest`가 실패한 원인(문제 5).
- 원본 `lms-api-basic`의 `PUT /notices/{noticeId}`에도 같은 누락이 있다(`NoticeController.java:76-80`, 오류 `@ApiResponse`만 있다). 읽기만 하는 저장소라 이번 변경의 범위가 아니다.

## 검증에 쓴 스크립트

모두 `C:/Users/wharu/AppData/Local/Temp/claude/s/873004704476/scratchpad/peek/apidocs-run`에 있다.

- `vcs_source.py`: main과 HEAD의 Controller를 메서드 단위로 비교하고 문서의 2xx와 대조한다.
- `vcs_docs.py`: 수정 전후 문서를 비교한다.
- `vcs_types.py`: 한 줄을 추가한 38개의 반환 타입과 문서의 스키마를 대조한다(결과는 `vcs_types.out`).
- `vcs_order.py`: 성공 응답 애너테이션의 위치와 글자를 확인한다.
- `vcs_testlogic.py`: `ApiDocsTest`의 판단을 여러 문서에 적용한다.
- `vcs_main_diff.txt`: src/main의 diff(문맥 14줄).
