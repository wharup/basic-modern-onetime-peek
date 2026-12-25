# 도시에: 설문 (설문, 설문 문항, 설문 응답, 응답 집계)

작성일 2026-12-25. 분석만 했다. BASIC, V2, DOCS, NEW의 어떤 파일도 생성, 수정, 삭제하지 않았고 gradle과 git은 실행하지 않았다. 원문을 읽어 확인한 것만 사실로 적었다. 내 판단은 "제안", 확인하지 못한 것은 "미확인"이라고 적었고, 정해야 하는 것은 10절에 모았다("결정 N"은 10절의 번호이다).

근거의 표기

- `API n`: `D:\11_집필\261213_예제기능설계\04. API 정의서.md`의 n번째 줄. 같은 폴더의 `UC n`은 `02. 유스케이스 정의서.md`, `ENT n`은 `03. 엔티티 정의서.md`, `SYS n`은 `01. 시스템 설계서.md`이다.
- `DDL n`: NEW `src\main\resources\db\schema-h2.sql`의 n번째 줄(`schema.sql`과는 `CHOICES_JSON`의 타입만 다르다).
- `V2 파일:줄`: `D:\50_dev\52_repos_npb\261215_example\lms-api-v2\src\main\java\com\example\lms\` 아래의 파일. `V2X 파일:줄`은 `...\lms-api-v2\src\main\resources\mapper\` 아래의 매퍼 XML, `V2-smoke n`은 `...\lms-api-v2\scripts\smoke.py`의 n번째 줄이다(v2에는 `src/test`가 없고 이 스크립트가 기대하는 상태 코드를 담고 있다).
- `NEW 파일:줄`: `D:\50_dev\52_repos_npb\261215_example\basic-modern-onetime-peek\src\main\java\com\example\lms\` 아래의 파일. `NEWX 파일:줄`은 `...\src\main\resources\mapper\` 아래의 매퍼 XML이다.
- 이 문서에서 "설문 관리자"는 `SURVEY_MANAGER` 역할을 보유한 사용자, "운영자"는 그 차수의 `CLASS_STAFF`에 `OPERATOR`로 지정된 사용자, "학습 중"은 수강 상태가 `ENROLLED` 또는 `COMPLETED`인 것을 뜻한다.

## 요약

1. 범위는 API 8개(4장 ⑭ ⑮ ⑯, 5장 ⑫ ⑬ ⑭ ⑮, ㉟)와 테이블 4개(`SURVEY`, `SURVEY_QUESTION`, `SURVEY_RESPONSE`, `SURVEY_ANSWER`)이다. 테이블은 NEW의 스키마에 이미 있다. 설문에는 상태 컬럼도 이력 테이블도 없고, 동작을 가르는 것은 설문 기간(`open_at <= now < close_at`)과 "응답이 1건이라도 있는가" 두 가지뿐이다.
2. 업무 로직은 v2의 것을 옮길 수 있다. 응답 제출(수강 등록당 1회, 문항당 답변 1개, 유형별 값 검증), 응답이 있는 설문의 문항 변경과 삭제 제한, 집계(평점 평균은 소수 첫째 자리, 값별 건수, 서술 응답 100건)이다.
3. 접근 제어는 v2를 옮기지 않고 다시 작성한다. v2는 "그 권한을 부여한 역할"과 차수의 단일 담당자 컬럼으로 판단하고 범위 유형의 역할이 없으면 403이다. 명세 6.2는 권한의 합집합(없으면 403), 전체는 `SURVEY_MANAGER` 보유, 담당은 `CLASS_STAFF`의 `OPERATOR` 지정(강사 자리는 범위가 아니다), 본인은 학습 중인 차수와 본인의 수강 건으로 판단하고 범위 밖은 항상 404이다.
4. 설문 등록(5장 ⑫)의 범위 밖은 공지의 403(`NOTICE_CREATE_FORBIDDEN`)과 달리 404이다(UC 619, API 124 ②, V2-smoke 524).
5. `SURVEY_MANAGER`에는 `class:read`와 `enrollment:read`가 없다(API 1600). 접근 판단은 전체 범위를 먼저 확인해 차수와 수강의 Service에 묻지 않아야 한다. 같은 이유로 설문 관리자가 없는 차수에 요청하면 목록은 빈 배열, 등록은 외래키 오류(400)가 되는데 이를 404로 반환할 수단이 지금은 없다(결정 3).
6. 익명은 저장이 아니라 응답과 추출의 규칙이다. DB에는 응답자를 식별하는 `SURVEY_RESPONSE.ENROLLMENT_ID`가 있고, 집계(5장 ⑮)와 추출(㉟)은 문항 ID, 유형, 평균, 값별 건수, 서술 응답의 본문만 반환한다. 응답 원본을 반환하는 API는 없다. 응답 여부(`submitted`, `surveyDone`)는 명세가 응답에 포함하도록 정한 값이다. 최소 응답 수와 서술 응답의 순서는 명세에 없다(4.7절, 결정 14).
7. 응답이 1건이라도 있으면 `title`, `required`, `openAt`, `closeAt`만 변경할 수 있고 `questions`는 기존과 같아야 한다(API 1303, 위반은 `COMMON_INVALID_STATE`). v2는 정렬 순서로 문항을 대응시켜 유형, 문항 내용, 선택지(순서 포함)를 비교한다. 응답이 없으면 문항을 모두 삭제하고 다시 등록하므로 문항 ID가 변경된다. 확인과 저장 사이를 막는 잠금은 없다(4.3절, 4.11절).
8. 이 범위가 다른 모듈에 필요로 하는 것: 차수의 운영자 판단(있다), 수강의 판단 셋(학습 중인가, 수강 건이 본인의 것인가, `ENROLLED`인가. 없다), 수료 재검사의 시작(없다), 과정 설문의 조회(없다), 추출과 선택지 JSON 변환의 공통 기능(없다).
9. 다른 모듈이 이 범위에 필요로 하는 것: 차수 개설 때의 설문 복제와 건수, 수료 조건 ④의 판단, 수강 응답의 `surveyDone`, `surveyTotal`이다. v2는 차수 모듈의 인터페이스(`CurriculumCopier`, `CompletionCondition`)를 구현해 연결했고 NEW의 주입 규칙으로는 그대로 옮길 수 없다(7절).
10. NEW의 규칙을 그대로 적용하기 어려운 곳: 본문에서 하는 조건부 검증의 필드 이름과 사유 코드, `COMMON_INVALID_STATE`의 고정 메시지, 응답 DTO의 이름(`SurveyResponse`가 설문의 응답 DTO이자 설문 응답 엔티티의 이름이다), `/classes/{classId}/surveys`의 Controller, 중복 제출의 동시 요청, 추출이다(8.9절).
11. 테스트 대상은 유스케이스 6개의 API 8개와 다른 모듈에 제공하는 기능 2개(복제, 수료 조건)이고 기능 84개(정상 28, 대안 14, 예외 42)로 정리했다(9절). v2에는 테스트 코드가 없고 `scripts/smoke.py`의 기대만 있다.
12. 결정이 필요한 것은 26개이다(10절). 여러 모듈이 함께 정해야 하는 것은 본인 범위의 판단 방식, 본문 검증의 사유 코드, 수강 영역의 예외, 추출, 수료 재검사의 시작과 시스템 처리, 복제와 수료 조건의 연결이다.

## 1. API 목록

접근 범위는 SYS 291~293, 310~313, 333의 "접근 범위" 열이다. API 정의서의 URI 표는 4장에만 괄호로 범위를 적었고(API 904~906) 5장의 설문 API에는 적지 않았다(API 1137~1140, 1160).

| No | 메서드 경로 | 권한 | 접근 범위 | 성공 | 유스케이스 | v2 Controller → Service | 명세 줄 |
|---|---|---|---|---|---|---|---|
| 4장 ⑭ | GET /classes/{classId}/surveys | `survey:read` | 본인, 담당, 전체 | 200 | UC-L14 (담당 차수의 설문 목록으로도 쓴다. API 1165) | `SurveyController.list`(V2 survey/rest/SurveyController.java:41-44) → `SurveyService.list`(V2 survey/service/SurveyService.java:72-78) | API 904, 1079~1085 |
| 4장 ⑮ | GET /surveys/{surveyId}/survey-questions | `survey:read` | 본인, 담당, 전체 | 200 | UC-L14 | `SurveyController.questions`(:63-66) → `SurveyService.questions`(:80-88) | API 905, 1087~1093 |
| 4장 ⑯ | POST /surveys/{surveyId}/survey-responses | `survey_response:create` | 본인 | 201 | UC-L15 | `SurveyController.respond`(:68-73) → `SurveyService.respond`(:91-136) | API 906, 1095~1118 |
| 5장 ⑫ | POST /classes/{classId}/surveys | `survey:create` | 담당, 전체 | 201 | UC-M04 | `SurveyController.create`(:46-50) → `SurveyService.create`(:138-151) | API 1137, 1281~1297 |
| 5장 ⑬ | PUT /surveys/{surveyId} | `survey:update` | 담당, 전체 | 200 | UC-M05 | `SurveyController.update`(:52-55) → `SurveyService.update`(:154-172) | API 1138, 1299~1310 |
| 5장 ⑭ | DELETE /surveys/{surveyId} | `survey:delete` | 담당, 전체 | 204 | UC-M05 | `SurveyController.delete`(:57-61) → `SurveyService.delete`(:174-182) | API 1139, 1312~1315 |
| 5장 ⑮ | GET /surveys/{surveyId}/survey-responses/summary | `survey_response:read` | 담당, 전체 | 200 | UC-M06 | `SurveyController.summary`(:75-78) → `SurveyService.summary`(:185-190) | API 1140, 1317~1329 |
| 5장 ㉟ | GET /surveys/{surveyId}/survey-responses/summary/export | `survey_response:export` | 담당, 전체 | 200 | UC-M24 | `SurveyController.export`(:80-83) → `SurveyService.export`(:193-214) | API 1160, 1167, 126~145 |

API가 없는 기능(다른 모듈이 사용한다. 7절)

| 기능 | 근거 | v2 구현 |
|---|---|---|
| 차수 개설 때 과정의 설문과 문항을 차수의 설문으로 복제한다 | API 657, 665~666 | `SurveyCurriculumCopier.copyFromCourse`(V2 survey/service/SurveyCurriculumCopier.java:36-64) |
| 수료 조건 ④의 값(응답한 필수 설문 수, 필수 설문 수)을 제공한다 | API 1765, 805 | `SurveyCompletionCondition.progress`(V2 survey/service/SurveyCompletionCondition.java:24-28) |
| 필수 설문에 응답하면 수료 조건의 재검사를 시작한다 | API 1117, 1765 | `SurveyService.respond`(:132-134) → `CompletionService.recheck` |

이 범위에는 배치가 없다. 설문 기간의 시작과 종료는 응답을 제출할 때의 시각으로만 판단하고, 기간이 지났다고 변경되는 데이터는 없다.

## 2. API별 명세 요약

### 2.0 공통으로 적용되는 규칙(1장)

- 경로는 `/api/v1`로 시작한다(API 9). 본문은 JSON, 필드 이름은 camelCase이다(API 10).
- 일시는 요청에서 오프셋을 포함한 ISO 8601, 응답에서 UTC(`Z`)이다. 오프셋이 없는 값은 400이다(API 11).
- ID는 UUIDv7 문자열이고 형식이 올바르지 않으면 400이다. 값이 없을 수 있는 필드는 `null`로 응답한다(API 13).
- 학습자 API는 요청에 `userId`를 받지 않고 인증 정보의 사용자로만 동작한다(API 14).
- 응답 DTO는 엔티티당 `{Entity}Response` 하나, 요청은 `{Entity}CreateRequest`, `{Entity}UpdateRequest`(PUT 전체 교체)이다(API 17).
- 호출자 기준 필드(`submitted` 등)는 호출자에게 해당하는 기록이 없으면 `null`(boolean은 `false`)이다(API 18).
- PUT은 수정 가능한 모든 필드를 본문에 담는다. 하나라도 누락된 경우 400이다(API 19). CLAUDE.md는 "API 요청 시 누락된 선택 필드는 기본값이나 null로 저장한다"라고 적어 이 문장과 다르다(결정 23).
- 상태 코드는 조회 200, 생성 201, 본문 없는 성공 204이다(API 21).
- 오류 응답은 `{code, message, details, errors[]}`이고 `errors[]`의 항목은 `{field, value, code, reason}`이다(API 67~70). 이 범위에 해당하는 코드는 아래와 같다.

| HTTP | 코드 | 상황 | `details` | 근거 |
|---|---|---|---|---|
| 400 | `COMMON_VALIDATION_FAILED` | 요청값 검증 실패 | - | API 76 |
| 400 | `COMMON_INVALID_STATE` | "응시, 응답 기록이 있는 문항 변경" 등 | - | API 77 |
| 400 | `ENROLLMENT_NOT_ENROLLED` | 수강 상태가 `ENROLLED`가 아님 | - | API 84 |
| 400 | `SURVEY_NOT_OPEN` | 설문 기간 외 | - | API 90 |
| 400 | `SURVEY_ALREADY_SUBMITTED` | 설문 중복 제출 | - | API 91 |
| 403 | `COMMON_FORBIDDEN` | 필요한 권한 코드가 없음 | `permission` | API 95 |
| 404 | `COMMON_NOT_FOUND` | 대상 없음, 접근 범위 밖의 대상 | 찾으려던 대상의 ID. 대상이 없을 때와 범위 밖일 때 같은 값 | API 97 |

### 2.1 4장 ⑭ 설문 목록 (API 1079~1085)

- 요청: 경로의 `classId`뿐이다. 쿼리 파라미터(검색, 페이지, 정렬)가 없다.
- 응답: `SurveyResponse[]`. 배열이며 `PageResponse`가 아니다.

| 필드 | 타입 | 값 |
|---|---|---|
| `id` | uuid | 설문 ID |
| `classId` | uuid | 차수 ID |
| `title` | string | 제목 |
| `required` | boolean | 수료 조건 포함 여부 |
| `openAt` | datetime | 응답 시작 일시 |
| `closeAt` | datetime | 응답 종료 일시 |
| `responseCount` | 정수 | 응답 수 |
| `submitted` | boolean | "본인 제출 여부, 학습자가 아니면 false"(API 1082) |

- 고유 오류: `404 COMMON_NOT_FOUND` "수강 중(ENROLLED, COMPLETED)이 아닌 학습자, 담당이 아닌 운영자"(API 1085).
- 명세에 없는 것: 목록의 순서(v2는 `open_at, id`. V2X survey/SurveyMapper.xml:56-58), 학습자에게 반환하는 `responseCount`의 값(v2는 본인이 제출했으면 1, 아니면 0. V2 survey/service/SurveyService.java:327-328), 설문 기간이 지난 설문을 목록에 포함하는지(v2는 기간과 무관하게 모두 반환한다).
- v2가 기대하는 동작: 수강 중인 학습자는 200이고 응답 전에는 `isSubmitted = false`, `responseCount = 0`(V2-smoke 675~676), 수강하지 않는 학습자는 404(679), 다른 운영자는 404(680), 제출한 뒤에는 `isSubmitted = true`, `responseCount = 1`(697. 이때 수강 건은 수료 상태이다).

### 2.2 4장 ⑮ 설문 문항 (API 1087~1093)

- 요청: 경로의 `surveyId`뿐이다.
- 응답: `SurveyQuestionResponse[]`(배열).

| 필드 | 타입 | 값 |
|---|---|---|
| `id` | uuid | 문항 ID |
| `surveyId` | uuid | 설문 ID |
| `type` | SurveyQuestionType | `RATING`, `CHOICE`, `TEXT`(API 1794) |
| `question` | string | 문항 내용 |
| `choices` | string[] | 선택지. `CHOICE`가 아니면 v2는 `null`(V2 common/ChoicesJson.java의 `toList`) |
| `sortOrder` | 정수 | 정렬 순서 |

- 고유 오류: `404 COMMON_NOT_FOUND` "수강 중이 아닌 학습자, 담당이 아닌 운영자"(API 1093).
- 명세에 없는 것: 문항의 순서(v2는 `sort_order, id`. V2X survey/SurveyQuestionMapper.xml:42-44), 설문 기간 밖의 조회(v2는 기간이 지난 설문의 문항도 조회된다. V2-smoke 869).

### 2.3 4장 ⑯ 응답 제출 (API 1095~1118)

- 요청(본문)

| 필드 | 타입 | 필수 | 범위 |
|---|---|---|---|
| `enrollmentId` | uuid | 필수 | "내 수강 등록, `ENROLLED` 상태"(API 1098) |
| `answers[]` | 배열 | 필수 | "문항당 1개, 모든 문항에 응답"(API 1099) |
| `answers[].surveyQuestionId` | uuid | 필수 | 그 설문의 문항 ID |
| `answers[].ratingValue` | 정수 | `RATING`일 때 필수 | 1~5 |
| `answers[].textValue` | string | `CHOICE`, `TEXT`일 때 필수 | `CHOICE`는 선택지 값, `TEXT`는 1~2,000자 |

- 응답(201): `surveyResponseId`(uuid, 생성된 응답 ID), `submittedAt`(datetime, 제출 일시).
- 고유 오류
  - `400 COMMON_VALIDATION_FAILED`: 평점 범위 오류, 문항 누락, 설문에 없는 문항 ID(API 1109)
  - `400 SURVEY_NOT_OPEN`: 설문 기간(`open_at <= now < close_at`) 밖(API 1110)
  - `400 ENROLLMENT_NOT_ENROLLED`: 수강 상태가 `ENROLLED`가 아님(API 1111)
  - `400 SURVEY_ALREADY_SUBMITTED`: 이미 제출함(수강 등록당 1회)(API 1112)
- 처리: (1) 설문 기간과 수강 상태를 검증한다. (2) `SURVEY_RESPONSE`와 `SURVEY_ANSWER`를 한 트랜잭션에 저장한다. (3) 필수 설문(`required = true`)이면 수료 조건을 재검사한다. (4) 제출한 뒤에는 수정할 수 없다(API 1115~1118).
- 명세에 없고 v2가 정한 것(4.5절): 확인의 순서, 같은 문항에 두 번 답한 경우(400), `CHOICE`에 선택지에 없는 값(400. 명세의 "CHOICE는 선택지 값"에 해당한다), 수강 건의 차수와 설문의 차수가 다른 경우(404), `RATING` 문항에 함께 온 `textValue`와 `CHOICE`, `TEXT` 문항에 함께 온 `ratingValue`(저장하지 않는다), `TEXT`의 공백뿐인 값(400).

### 2.4 5장 ⑫ 설문 등록 (API 1281~1297)

- 요청(본문)

| 필드 | 타입 | 필수 | 범위와 기본값 |
|---|---|---|---|
| `title` | string | 필수 | 1~200자 |
| `required` | boolean | 선택 | 수료 조건 포함 여부, 기본 false |
| `openAt`, `closeAt` | datetime | 필수 | `openAt < closeAt` |
| `questions[]` | 배열 | 필수 | 1~50개 |
| `questions[].type` | SurveyQuestionType | 필수 | `RATING`, `CHOICE`, `TEXT` |
| `questions[].question` | string | 필수 | 1~500자 |
| `questions[].choices` | string[] | `CHOICE`일 때 필수 | 2~10개, 각 1~500자 |
| `questions[].sortOrder` | 정수 | 필수 | 1 이상, 설문 안에서 중복 불가 |

- 응답(201): `surveyId`(생성된 설문 ID).
- 고유 오류: `400 COMMON_VALIDATION_FAILED` sortOrder 중복(API 1297).
- 명세에 없는 것: `CHOICE`가 아닌 문항에 온 `choices`(v2는 저장하지 않는다. V2 survey/service/SurveyService.java:310), `openAt`이 현재 이후여야 하는지(조건이 없다. v2는 이미 지난 기간의 설문도 등록한다. V2-smoke 867~868), 제목의 앞뒤 공백(v2는 제거한다. :144), 차수의 상태나 학습 기간과 설문 기간의 관계(조건이 없다).

### 2.5 5장 ⑬ 설문 수정 (API 1299~1310)

- 요청: ⑫와 같은 필드로 전체를 교체한다(API 1302).
- 규칙: "응답이 1건이라도 있으면 `title`, `required`, `openAt`, `closeAt`만 바꿀 수 있고 `questions`는 기존과 같아야 한다"(API 1303).
- 응답(200): `SurveyResponse`에 `questions[]`(`SurveyQuestionResponse[]`)를 더한 것(API 1306~1307).
- 고유 오류: `400 COMMON_INVALID_STATE` 응답이 있는 설문의 문항 변경(API 1310).
- 유스케이스는 "응답이 하나라도 있으면 문항은 바꿀 수 없고 제목과 기간만 바꿀 수 있다"(UC 631)라고 적어 `required`가 없다. API 정의서를 따른다(v2도 `required`의 변경을 허용한다. V2-smoke 706~707의 요청에 `isRequired`가 있다). 결정 25.
- 명세에 없는 것: "기존과 같다"의 기준, 응답이 없을 때 문항 ID가 유지되는지, 응답의 `responseCount`와 `submitted`의 값(v2는 전체 응답 수와 false. :171, 328). 4.3절.

### 2.6 5장 ⑭ 설문 삭제 (API 1312~1315)

- 요청: 경로의 `surveyId`뿐이다. 응답은 204이다.
- 고유 오류: `400 COMMON_INVALID_STATE` 응답이 있는 설문(API 1315).
- v2는 문항을 삭제한 뒤 설문을 삭제한다(:180-181). 외래키에 삭제 연쇄가 없으므로(DDL 624~629) 이 순서여야 한다.

### 2.7 5장 ⑮ 응답 집계 (API 1317~1329)

- 요청: 경로의 `surveyId`뿐이다.
- 응답(200)

| 필드 | 타입 | 값 |
|---|---|---|
| `responseCount` | 정수 | 전체 응답 수 |
| `questions[].surveyQuestionId` | uuid | 문항 ID |
| `questions[].type` | SurveyQuestionType | 문항 유형 |
| `questions[].average` | 소수 | 평점 평균 1.0~5.0(`RATING`만) |
| `questions[].distribution` | 객체 | 값별 건수 |
| `questions[].textAnswers` | string[] | 서술 응답, 최대 100건 |

- 처리: (1) 응답자 식별 정보 없이 익명으로 집계한다. (2) 응답자를 식별할 수 있는 원시 데이터는 어떤 API로도 반환하지 않는다(API 1328~1329).
- 유스케이스: "평점 평균과 분포, 선택지 분포, 서술형 응답", 응답이 없으면 빈 결과, "응답자를 알 수 없도록 익명으로 집계한다"(UC 642~645).
- 명세에 없는 것: 평균의 자릿수와 반올림, 응답이 없는 문항의 `average`, `distribution`의 키와 0건인 값의 포함 여부, 문항 유형에 해당하지 않는 필드의 값, 서술 응답 100건의 선택 기준과 순서. v2가 정한 값은 4.6절에 있다.

### 2.8 5장 ㉟ 설문 집계 추출 (API 1160, 1167, 공통 126~145)

- 요청: 경로의 `surveyId`, 쿼리 `format`(선택. `xlsx`가 기본, `csv`)(API 134). 필터는 "해당 목록 API와 같은 필터"인데(API 135) 집계에는 필터가 없다.
- 응답: 파일 다운로드(`Content-Disposition: attachment`)(API 138).
- 고유 오류: `400 COMMON_VALIDATION_FAILED` 서버 상한(예: 50,000건) 초과(API 141).
- 처리: 대량 추출은 감사 로그를 남긴다(API 144). 설문 추출에는 응답자 식별 정보를 포함하지 않는다(API 145). 유스케이스도 "설문은 익명 집계만 추출한다"(UC 861)라고 적는다.
- 명세에 없는 것: 파일의 열과 행의 구성, 파일 이름, 서술 응답을 100건까지만 담는지. v2의 구현은 4.8절에 있다.

## 3. 엔티티와 테이블

네 테이블은 NEW의 `schema-h2.sql`과 `schema.sql`에 이미 있다. 이식할 때 스키마를 변경할 필요는 없다. 컬럼 이름과 타입은 엔티티 정의서(ENT 474~524)와 같다.

### 3.1 SURVEY (설문) — DDL 434~444, ENT 474~487

| 컬럼 | 타입 | NULL | 기본값 | 설명 |
|---|---|---|---|---|
| `ID` | UUID | N | - | 식별자(PK) |
| `CLASS_ID` | UUID | N | - | 차수. FK → `CLASS (ID)`(DDL 624 `FK_SURVEY_CLASS_ID`) |
| `TITLE` | VARCHAR(200) | N | - | 제목 |
| `REQUIRED` | BOOLEAN | N | FALSE | 수료 조건 포함 여부 |
| `OPEN_AT` | TIMESTAMP WITH TIME ZONE | N | - | 응답 시작 일시 |
| `CLOSE_AT` | TIMESTAMP WITH TIME ZONE | N | - | 응답 종료 일시 |
| `CREATED_AT` | TIMESTAMP WITH TIME ZONE | N | CURRENT_TIMESTAMP | 생성 일시 |
| `UPDATED_AT` | TIMESTAMP WITH TIME ZONE | N | CURRENT_TIMESTAMP | 수정 일시 |

- 인덱스: `IX_SURVEY_1 (CLASS_ID, REQUIRED)`(DDL 446). 차수의 필수 설문을 세는 수료 조건 조회에 쓰인다.
- 없는 것: 상태 컬럼, 정렬 순서 컬럼, 등록자와 수정자 컬럼, `OPEN_AT < CLOSE_AT`을 강제하는 CHECK 제약. 과정 설문(`COURSE_SURVEY`)에는 `SORT_ORDER`가 있지만(DDL 201) 차수의 설문에는 없어 복제할 때 정렬 순서는 옮겨지지 않는다.

### 3.2 SURVEY_QUESTION (설문 문항) — DDL 449~459, ENT 489~501

| 컬럼 | 타입 | NULL | 기본값 | 설명 |
|---|---|---|---|---|
| `ID` | UUID | N | - | 식별자(PK) |
| `SURVEY_ID` | UUID | N | - | 설문. FK → `SURVEY (ID)`(DDL 625) |
| `TYPE` | VARCHAR(20) | N | - | `RATING`, `CHOICE`, `TEXT` |
| `QUESTION` | VARCHAR(500) | N | - | 문항 |
| `CHOICES_JSON` | H2는 VARCHAR, PostgreSQL은 JSONB(`schema.sql` 454) | Y | - | 선택지(`CHOICE`). 문자열의 JSON 배열 |
| `SORT_ORDER` | INTEGER | N | - | 정렬 순서 |
| `CREATED_AT` | TIMESTAMP WITH TIME ZONE | N | CURRENT_TIMESTAMP | 생성 일시 |

- 유일 제약: `UNIQUE (SURVEY_ID, SORT_ORDER)`(DDL 458). `UPDATED_AT`은 없다.
- `CHOICES_JSON`의 저장: 공지 이력의 `BEFORE_DATA`가 같은 모양(H2는 VARCHAR, PostgreSQL은 JSONB. `schema-h2.sql` 519, `schema.sql` 519)이고 엔티티의 `String` 필드를 `#{beforeData}`로 그대로 저장한다(NEW notice/repository/dto/NoticeHistoryEntity.java:28, NEWX notice/NoticeMapper.xml:147). PostgreSQL의 접속 URL에 `stringtype=unspecified`가 있어 문자열을 JSONB 컬럼에 넣을 수 있다(NEW `application.yml` 59행). 같은 방식으로 `String choicesJson`을 쓸 수 있다.

### 3.3 SURVEY_RESPONSE (설문 응답) — DDL 462~469, ENT 503~512

| 컬럼 | 타입 | NULL | 기본값 | 설명 |
|---|---|---|---|---|
| `ID` | UUID | N | - | 식별자(PK) |
| `SURVEY_ID` | UUID | N | - | 설문. FK → `SURVEY (ID)`(DDL 626) |
| `ENROLLMENT_ID` | UUID | N | - | 수강 등록. FK → `ENROLLMENT (ID)`(DDL 627) |
| `SUBMITTED_AT` | TIMESTAMP WITH TIME ZONE | N | CURRENT_TIMESTAMP | 제출 일시 |

- 유일 제약: `UNIQUE (SURVEY_ID, ENROLLMENT_ID)`(DDL 468). "수강 등록당 1회"(API 1112)를 DB가 보장한다.
- 사용자 ID 컬럼은 없다. 응답자는 `ENROLLMENT_ID`를 거쳐서만 알 수 있다. 수정 일시도 없다(제출한 뒤에는 수정할 수 없다. API 1118).

### 3.4 SURVEY_ANSWER (설문 답변) — DDL 472~480, ENT 514~524

| 컬럼 | 타입 | NULL | 기본값 | 설명 |
|---|---|---|---|---|
| `ID` | UUID | N | - | 식별자(PK) |
| `RESPONSE_ID` | UUID | N | - | 설문 응답. FK → `SURVEY_RESPONSE (ID)`(DDL 628) |
| `QUESTION_ID` | UUID | N | - | 설문 문항. FK → `SURVEY_QUESTION (ID)`(DDL 629) |
| `RATING_VALUE` | INTEGER | Y | - | 평점(`RATING`, 1~5) |
| `TEXT_VALUE` | TEXT | Y | - | 선택값(`CHOICE`) 또는 서술 답변(`TEXT`) |

- 유일 제약: `UNIQUE (RESPONSE_ID, QUESTION_ID)`(DDL 479). "문항당 1개"(API 1099)를 DB가 보장한다.
- 평점의 범위(1~5)를 강제하는 CHECK 제약은 없다. 생성 일시 컬럼도 없다.

### 3.5 외래키와 삭제 순서

외래키 6개(DDL 624~629)에는 삭제 연쇄(`ON DELETE CASCADE`)가 없다. 그러므로 삭제는 자식부터 한다. 설문 삭제는 문항 → 설문 순서이고(응답이 있으면 삭제할 수 없으므로 응답과 답변은 삭제할 일이 없다), 응답이 없는 설문의 문항 교체는 문항 삭제 → 문항 등록이다. 수강 건(`ENROLLMENT`)이나 차수(`CLASS`)를 삭제하는 API는 없다(강제 취소도 학습 기록을 보존한다. API 877).

### 3.6 enum과 상태

- `SurveyQuestionType`: `RATING`, `CHOICE`, `TEXT`(API 1794). 과정 설문 문항, 개발 설문 문항과 같은 enum이다(v2는 `common.type.SurveyQuestionType` 하나를 세 모듈이 쓴다. V2 common/type/SurveyQuestionType.java:3-5). NEW에서의 위치는 결정 17이다.
- 상태 enum은 없다. 저장된 상태가 없으므로 상태 전이도 없고, 아래 두 가지가 파생 상태로 동작한다.

| 파생 상태 | 판단 | 영향 | 변경되는 경우 |
|---|---|---|---|
| 설문 기간 | `OPEN_AT <= now < CLOSE_AT`(API 1110) | 기간 안에서만 응답을 제출할 수 있다. 조회, 수정, 삭제, 집계는 기간과 무관하다 | 시간이 지나거나 설문 수정(5장 ⑬)으로 기간을 변경한 경우. 응답이 있어도 기간은 변경할 수 있다(API 1303) |
| 응답 유무 | 그 설문의 `SURVEY_RESPONSE`가 1건 이상인가 | 응답이 있으면 문항을 변경할 수 없고 설문을 삭제할 수 없다(API 1303, 1310, 1315) | 응답 없음 → 응답 있음(응답 제출). 되돌아가는 경로는 없다. 응답을 삭제하는 API가 없고 수강 건의 강제 취소도 학습 기록을 보존한다(API 877) |

### 3.7 v2의 엔티티, 매퍼와 다른 점

| 항목 | v2 | NEW(스키마와 CLAUDE.md의 규칙) |
|---|---|---|
| 필수 여부 컬럼 | `is_required`(V2X survey/SurveyMapper.xml:9, 17, 29, 61) | `REQUIRED`(DDL 438). 불리언에 `is`를 붙이지 않는다 |
| 엔티티 이름 | `Survey`, `SurveyQuestion`, `SurveyResponse`, `SurveyAnswer`(V2 survey/repository/entity/) | `SurveyEntity`, `SurveyQuestionEntity`, `SurveyResponseEntity`, `SurveyAnswerEntity`. 접미어 덕분에 v2의 이름 충돌(응답 DTO `SurveyResponse`와 엔티티 `SurveyResponse`. V2 survey/service/SurveyService.java:55, 116-117)이 엔티티 쪽에서는 없어진다. 응답 DTO 쪽은 8.9절 (6) |
| 일시 타입 | `OffsetDateTime`(V2 survey/repository/entity/Survey.java:28-37) | `Instant` |
| 엔티티의 패키지 | `survey.repository.entity` | `survey.repository.dto` |
| 컬럼 대응 | `resultMap`과 `<sql id="columns">`(V2X survey/SurveyMapper.xml:5-18) | `resultType`. 이름이 표기만 다르면 MyBatis가 맞춘다. SELECT의 컬럼은 한 줄에 하나씩 적는다 |
| SQL 표기 | 소문자 | 키워드, 테이블, 컬럼, 별칭 모두 대문자 |
| 단건 조회의 반환 | `Optional<Survey>`(V2 survey/repository/SurveyMapper.java:28) | 엔티티 그대로, 없으면 null |
| 수정 일시 | 매퍼의 default 메서드가 넣는다(V2 survey/repository/SurveyMapper.java:19-22) | 매퍼에 default 메서드를 두지 않는다. Service의 private 메서드가 넣는다 |
| 설문 수정이 저장하는 컬럼 | `class_id`도 SET에 포함(V2X survey/SurveyMapper.xml:25-34) | 변경할 수 있는 컬럼만 저장한다(제안: `TITLE`, `REQUIRED`, `OPEN_AT`, `CLOSE_AT`, `UPDATED_AT`). 공지의 `update`가 작성자와 대상 차수를 저장하지 않는 것과 같다 |
| 매퍼 메서드의 이름 | `find~`, `count~`, `exists~`, `deleteBy~` | `select~`, `insert~`, `update~`, `delete~` |
| 쓰지 않는 매퍼 메서드 | 생성된 메서드가 많이 남아 있다(아래) | 쓰지 않는 것은 두지 않는다 |
| 선택지의 변환 | `ChoicesJson.toJson`, `toList`(V2 common/ChoicesJson.java:19-26) | `JsonUtil`에는 `toJson(Object)`, `toMap(String)`만 있다(NEW common/util/JsonUtil.java:22-29). 문자열 목록으로 읽는 메서드가 없다(결정 17) |
| 유형별 검증의 위치 | 설문 문항과 답변의 검증은 `SurveyService`의 private 메서드 `validate`, `validateAnswer`이다(V2 survey/service/SurveyService.java:249-285). `common`의 `QuestionRules`(V2 common/QuestionRules.java:10-67)는 시험 문항(`QuestionType`)과 답안의 검증이고 설문은 쓰지 않는다. `QuestionRules`를 쓰는 곳은 `DevCurriculumService`, `ExamService`, `ExamAttemptService`뿐이다(검색으로 확인). 선택지의 조건(2~10개, 각 1~500자)은 두 곳의 식이 같다(V2 common/QuestionRules.java:32-33, V2 survey/service/SurveyService.java:258-260). `QuestionRules.checkQuestion`은 위반을 모아 반환하고(:29-48) 설문의 검증은 첫 위반에서 멈춘다 | 본문의 검증으로 옮긴다(8.9절 (3), 결정 8) |

v2의 Service와 확장점 구현이 실제로 쓰는 매퍼 메서드는 다음뿐이다. 나머지(`findByClassId`, `countByClassId`, `deleteByClassId`, 문항과 응답과 답변의 `update`, `deleteById`, `findById`, `findByResponseId`, `findByQuestionId`, `findByEnrollmentId` 등)는 쓰이지 않으므로 옮기지 않는다.

| 매퍼 | 쓰이는 메서드 | 쓰는 곳 |
|---|---|---|
| `SurveyMapper` | `insert`, `update`(→ `updateRow`), `deleteById`, `findById`, `findByClassIdOrderByOpenAt`, `countRequiredByClassId`, `countRequiredAnswered` | `SurveyService`, `SurveyCurriculumCopier`(`insert`), `SurveyCompletionCondition`(뒤의 둘) |
| `SurveyQuestionMapper` | `insert`, `findBySurveyId`, `deleteBySurveyId` | `SurveyService`, `SurveyCurriculumCopier`(`insert`) |
| `SurveyResponseMapper` | `insert`, `countBySurveyId`, `existsBySurveyIdAndEnrollmentId` | `SurveyService` |
| `SurveyAnswerMapper` | `insert`, `findBySurveyId` | `SurveyService` |

## 4. 업무 규칙

v2의 줄 번호는 따로 적지 않으면 `V2 survey/service/SurveyService.java`의 것이다.

### 4.1 설문 기간

| 규칙 | 명세 | v2 구현 |
|---|---|---|
| 응답할 수 있는 기간 | `open_at <= now < close_at`(API 1110). 시작 시각은 포함하고 종료 시각은 포함하지 않는다 | `now.isBefore(openAt) \|\| !now.isBefore(closeAt)`이면 `SURVEY_NOT_OPEN`(:96-99). `now`는 서버의 현재 시각이다 |
| 기간의 순서 | `openAt < closeAt`(API 1286). 같은 값도 안 된다 | `!openAt.isBefore(closeAt)`이면 400, 필드 `closeAt`(`validate` :250-252) |
| 기간과 현재 시각 | 조건이 없다 | 이미 지난 기간으로도 등록된다(V2-smoke 867~868) |
| 기간과 조회 | 조건이 없다 | 목록과 문항 조회는 기간과 무관하다. 기간이 지난 설문의 문항도 조회된다(V2-smoke 869) |
| 기간과 수정, 삭제, 집계 | 조건이 없다 | 기간과 무관하다 |
| 복제된 설문의 기간 | 차수의 `startDate` 00:00:00부터 `endDate` 23:59:59까지(API 666) | 한국 시간 상수로 계산한다(V2 survey/service/SurveyCurriculumCopier.java:30, 38-40) |

- NEW의 표현(제안): 기간의 순서는 요청 DTO에 `@Ordered(first = "openAt", second = "closeAt", strict = true)`를 붙인다. 위반은 `closeAt` 필드의 `COMMON_ORDERED`이다(NEW common/validation/OrderedValidator.java:34-42, API 110). 공지의 `startAt`, `endAt`과 같은 방식이다.
- 현재 시각: 공지는 Service에서 `Instant.now()`를 직접 쓴다(NEW notice/service/PublishedNoticeService.java:47, 78, 92). 설문 기간의 확인도 같은 방식으로 쓰고 테스트는 현재를 기준으로 한 `openAt`, `closeAt`을 가진 설문으로 확인하면 된다(제안).
- 관찰: 복제된 설문의 `closeAt`은 23:59:59이고 조건이 `now < close_at`이므로 종료일의 마지막 1초에는 응답할 수 없다.

### 4.2 설문 등록 (5장 ⑫)

| 규칙 | 명세 | v2 구현 |
|---|---|---|
| `title` 1~200자 | API 1284 | `@NotBlank @Size(max = 200)`(V2 survey/service/dto/SurveyCreateRequest.java:21-23). 저장할 때 앞뒤 공백을 제거한다(:144) |
| `required` 기본 false | API 1285 | `Boolean isRequired`를 `Boolean.TRUE.equals`로 읽는다(dto :25, Service :145) |
| `openAt`, `closeAt` 필수 | API 1286 | `@NotNull`(dto :27-31) |
| `questions` 1~50개 | API 1287 | `@NotNull @Size(min = 1, max = 50) List<@NotNull @Valid SurveyQuestionRequest>`(dto :33-35) |
| `type` 필수 | API 1288 | `@NotNull SurveyQuestionType`(V2 survey/service/dto/SurveyQuestionRequest.java:22-23) |
| `question` 1~500자 | API 1289 | `@NotBlank @Size(max = 500)`(:25-27) |
| `choices`는 `CHOICE`일 때 필수, 2~10개, 각 1~500자 | API 1290 | 본문의 `validate`(:258-262). null, 2개 미만, 10개 초과, 항목이 null이거나 공백뿐이거나 500자 초과이면 400, 필드 `questions.choices` |
| `CHOICE`가 아닌 문항의 `choices` | 규정이 없다 | 검사하지 않고 저장하지도 않는다(`insertQuestions` :310) |
| `sortOrder` 필수, 1 이상 | API 1291 | `@NotNull @Min(1)`(dto :31-33) |
| `sortOrder` 설문 안에서 중복 불가 | API 1291, 1297 | 본문의 `validate`(:253-257). 400, 필드 `questions.sortOrder` |
| 저장 | - | 설문을 저장한 뒤 문항을 하나씩 저장한다(:148-149, 304-314). 한 트랜잭션이다(클래스의 `@Transactional` :59) |
| 응답 | `surveyId`(API 1294) | `SurveyCreateResponse(surveyId)`(:150) |

v2가 기대하는 동작: 운영자의 등록 201(V2-smoke 522), 설문 관리자가 다른 차수에 등록 201(523), 그 차수의 운영자가 아닌 운영자 404(524), 강사 403(525), sortOrder 중복 400(526).

### 4.3 설문 수정과 문항 변경 제한 (5장 ⑬)

**(1) 명세의 문장**

- "Body: ⑫와 같은 필드로 전체를 교체한다."(API 1302)
- "응답이 1건이라도 있으면 `title`, `required`, `openAt`, `closeAt`만 바꿀 수 있고 `questions`는 기존과 같아야 한다."(API 1303)
- 고유 오류 "`400 COMMON_INVALID_STATE`: 응답이 있는 설문의 문항 변경"(API 1310). 공통 표의 `COMMON_INVALID_STATE`에도 "응시, 응답 기록이 있는 문항 변경"이 있고 `details`는 `-`이다(API 77).
- 유스케이스: "응답이 하나라도 있으면 문항은 바꿀 수 없고 제목과 기간만 바꿀 수 있다."(UC 631). `required`가 없다(결정 25).
- 차수 개설: "운영자는 개설 후 5장의 수정 API로 조정한다(DRAFT 상태 또는 응시, 제출 기록이 없을 때)."(API 666). 설문에는 `DRAFT` 상태가 없으므로 설문에 해당하는 조건은 "응답이 없을 때"이고, 기간은 응답이 있어도 조정할 수 있다(API 1303).

**(2) v2의 처리 순서** (`update` :154-172)

1. 접근 확인: `staffSurvey(surveyId, "survey:update")`(:156, 219-224).
2. 요청 검증: `validate`(기간의 순서, sortOrder 중복, `CHOICE`의 선택지)(:157).
3. 응답 수를 조회한다(`countBySurveyId(surveyId) > 0`. :158).
4. 응답이 있으면 저장된 문항과 요청의 문항을 `sameQuestions`로 비교하고, 다르면 `ApiException.invalidState("응답이 있는 설문의 문항은 바꿀 수 없습니다.")`를 던진다(:159-161). 같으면 문항 테이블은 그대로 둔다(문항 ID가 유지된다).
5. 응답이 없으면 문항을 모두 삭제하고 요청의 문항을 다시 등록한다(:163-164).
6. 설문의 `title`(앞뒤 공백 제거), `required`, `openAt`, `closeAt`을 저장한다(:166-170). 수정 일시는 매퍼의 default 메서드가 넣는다.
7. 응답: `toResponse(survey, true, null, questionResponses(surveyId))`(:171). `responseCount`는 전체 응답 수, `isSubmitted`는 false, `questions`는 저장된 문항이다.

**(3) "기존과 같다"의 기준** (`sameQuestions` :288-302). 명세에는 기준이 없고 v2가 정한 것이다.

| 비교 | 기준 | 위치 |
|---|---|---|
| 문항 수 | 같아야 한다 | :289-291 |
| 문항의 대응 | 저장된 문항마다 같은 `sortOrder`의 요청 문항이 있어야 한다. 문항 ID로 대응시키지 않는다(요청에 문항 ID가 없다) | :292-296 |
| `type` | 같아야 한다 | :296 |
| `question` | 문자열이 완전히 같아야 한다(`equals`). 앞뒤 공백이나 대소문자만 달라도 다른 것이다 | :296 |
| `choices` | `CHOICE` 문항은 선택지 목록이 순서까지 같아야 한다(`Objects.equals`) | :299-300 |
| `CHOICE`가 아닌 문항의 `choices` | 비교하지 않는다(저장된 값이 없고 요청값도 저장하지 않는다) | :299 |
| 요청 배열 안의 문항 순서 | 비교하지 않는다(`sortOrder`로 대응시킨다) | :292-293 |

그러므로 응답이 있는 설문에서는 다음이 모두 `COMMON_INVALID_STATE`이다. 문항의 추가와 삭제, 정렬 순서의 변경(두 문항의 `sortOrder`를 서로 교환하는 것 포함), 유형의 변경, 문항 내용의 변경(오타 수정 포함), 선택지의 추가, 삭제, 변경, 순서 변경이다.

**(4) 응답이 있어도 변경할 수 있는 것과 그 영향**

| 필드 | 제한 | 영향 |
|---|---|---|
| `title` | 없다 | - |
| `required` | 없다(API 1303) | true → false이면 수료 조건 ④에서 빠지고 false → true이면 들어간다. 명세 7.1의 재검사 시점은 "진도 저장, 과제 제출, 채점, 반려, 시험 제출, 서술형 채점, 설문 응답 직후"이고 설문 수정은 없다(API 1765). v2도 수정 뒤에 재검사하지 않는다. 재검사는 `ENROLLED`인 수강 건만 대상이라(V2 classes/service/CompletionService.java:50-53) 이미 수료한 수강 건은 변하지 않고, true → false로 조건을 모두 채우게 된 수강 건은 다음 학습 활동 때 수료된다. 결정 20 |
| `openAt`, `closeAt` | 순서(`openAt < closeAt`)뿐이다 | 종료된 설문의 기간을 다시 열 수 있고 진행 중인 설문을 닫을 수도 있다 |

**(5) 응답이 없는 설문의 문항 교체**

- 삭제한 뒤 다시 등록하므로 내용이 같아도 문항 ID와 `CREATED_AT`이 모두 새 값이 된다.
- 문항을 조회해 답을 작성하던 학습자가 수정 전의 문항 ID로 제출하면 "설문에 없는 문항"으로 400이 된다(:107-110).
- 문항 ID를 유지하려면 `sortOrder`로 대응시켜 변경된 문항만 수정하는 방식이 필요하다. 명세는 문항 ID의 유지 여부를 정하지 않았다(결정 12).

**(6) 확인의 순서가 응답에 미치는 영향**

- v2는 요청 검증(2)이 응답 유무 확인(3, 4)보다 앞이다. 응답이 있는 설문에 sortOrder가 중복된 문항을 요청하면 `COMMON_INVALID_STATE`가 아니라 `COMMON_VALIDATION_FAILED`가 반환된다.
- NEW의 실행 순서는 권한 확인, 요청 객체 검증, 데이터 접근 확인, 업무 규칙 검증이다(CLAUDE.md "검증"). 애너테이션 검증은 프록시가 하므로 접근 확인보다 앞이고, 본문의 조건부 검증(sortOrder 중복, 선택지)은 접근 확인 뒤, 문항 비교 앞의 `//2. 요청 검증` 단계에 두면 v2와 같은 결과가 된다(제안).

**(7) 오류 응답**

- `400 COMMON_INVALID_STATE`. 명세의 `details`는 `-`이다(API 77).
- NEW의 메시지는 코드마다 하나이고 `COMMON_INVALID_STATE`는 "허용되지 않는 상태 전이입니다."이다(NEW `resources/messages/common.properties`). v2는 "응답이 있는 설문의 문항은 바꿀 수 없습니다."처럼 상황마다 문장을 주었다(:160, 178). 공지는 `NoticeExceptions.invalidState(noticeId)`가 같은 코드에 `noticeId`를 `details`로 담는다(NEW notice/common/NoticeExceptions.java:24-26). 결정 10.

**(8) v2 스모크가 확인하는 것과 확인하지 않는 것**

- 확인한다: 응답이 없는 설문의 문항 수 변경 200(V2-smoke 527~528), 응답이 있는 설문의 문항 변경 400 `INVALID_STATE`(706~707), 그 차수의 운영자가 아닌 운영자의 수정 404(529).
- 확인하지 않는다: 응답이 있는 설문을 문항은 그대로 두고 제목, 필수 여부, 기간만 수정하는 정상 경우. 이식할 때 테스트로 추가해야 한다.

### 4.4 설문 삭제 (5장 ⑭)

| 규칙 | 명세 | v2 구현 |
|---|---|---|
| 응답이 있으면 삭제할 수 없다 | `400 COMMON_INVALID_STATE`(API 1315) | `countBySurveyId(surveyId) > 0`이면 `invalidState("응답이 있는 설문은 삭제할 수 없습니다.")`(:177-179) |
| 삭제 순서 | - | 문항을 삭제한 뒤 설문을 삭제한다(:180-181) |
| 기간과의 관계 | 조건이 없다 | 진행 중인 설문도 응답이 없으면 삭제된다 |
| 필수 설문의 삭제 | 규정이 없다 | 수료 조건에서 빠진다. 재검사는 시작하지 않는다 |

v2가 기대하는 동작: 운영자의 삭제 204(V2-smoke 531), 설문 관리자의 삭제 204(532), 응답이 있는 설문의 삭제 400 `INVALID_STATE`(708).

### 4.5 응답 제출 (4장 ⑯)

명세의 처리 1은 "설문 기간과 수강 상태를 검증한다"(API 1115)뿐이고, 여러 오류가 겹칠 때 어느 것을 반환하는지는 정하지 않았다. v2의 순서는 다음과 같다(`respond` :91-136).

| 순서 | 확인 | 아닐 때 | v2 위치 |
|---|---|---|---|
| 0 | 권한 `survey_response:create` | 403 | :91 |
| 1 | 요청 객체: `enrollmentId` 필수, `answers` 필수(빈 배열 불가), 항목의 `surveyQuestionId` 필수 | 400 | V2 survey/service/dto/SurveyResponseCreateRequest.java:20-24, SurveyAnswerRequest.java:17-18 |
| 2 | 수강 건이 있고 본인의 것인가 | 404(학습자 역할이 그 권한을 부여하지 않으면 403) | V2 classes/service/ClassAccess.java:116-122 |
| 3 | 수강 상태가 `ENROLLED`인가 | `NOT_ENROLLED` | V2 classes/service/ClassAccess.java:125-131 |
| 4 | 설문이 있고 그 수강 건의 차수의 설문인가 | 404 | :94-95 |
| 5 | 설문 기간 안인가 | `SURVEY_NOT_OPEN` | :96-99 |
| 6 | 그 수강 건이 이미 제출했는가 | `ALREADY_SUBMITTED` | :100-102 |
| 7 | 답변마다 그 설문의 문항인가, 같은 문항에 두 번 답하지 않았는가 | 400, 필드 `answers` | :106-110 |
| 8 | 답변마다 유형에 맞는 값인가(아래) | 400 | :111, 266-285 |
| 9 | 모든 문항에 답했는가 | 400, 필드 `answers` | :113-115 |
| 10 | 저장: `SURVEY_RESPONSE` 1건과 문항 수만큼의 `SURVEY_ANSWER` | - | :116-131 |
| 11 | 필수 설문이면 수료 조건을 재검사한다 | - | :132-134 |
| 12 | 응답: `surveyResponseId`, `submittedAt`(201) | - | :135 |

유형별 값의 검증(`validateAnswer` :266-285)

| 유형 | 조건 | 위반의 필드 |
|---|---|---|
| `RATING` | `ratingValue`가 null이 아니고 1 이상 5 이하 | `answers.ratingValue` |
| `CHOICE` | `textValue`가 null이 아니고 그 문항의 선택지 가운데 하나와 정확히 일치한다(`List.contains`) | `answers.textValue` |
| `TEXT` | `textValue`가 null이 아니고 공백뿐이 아니며 2,000자 이하 | `answers.textValue` |

- 저장하는 값(:124-129): `RATING`은 `RATING_VALUE`만, `CHOICE`와 `TEXT`는 `TEXT_VALUE`만 저장한다. 유형에 해당하지 않는 쪽의 요청값은 오류가 아니며 저장하지 않는다. `TEXT`의 앞뒤 공백은 제거하지 않는다.
- "수강 등록당 1회"(API 1112): 기준은 사용자가 아니라 수강 건이다(DDL 468). 같은 사용자가 그 차수를 다시 수강해 새 수강 건이 생기면 다시 응답할 수 있다.
- 수료한 수강 건(`COMPLETED`)은 응답할 수 없다. 순서 3에서 `ENROLLMENT_NOT_ENROLLED`이다. v2 스모크의 다시 제출은 `ALREADY_SUBMITTED` 또는 `NOT_ENROLLED`를 허용하는데(V2-smoke 696), 필수 설문에 응답해 이미 수료된 뒤라(694~695) 실제로는 순서 3이 먼저 걸린다. 그러므로 `SURVEY_ALREADY_SUBMITTED`는 응답한 뒤에도 수강 상태가 `ENROLLED`인 수강 건(필수가 아닌 설문이거나 다른 수료 조건을 채우지 못한 경우)에서만 반환된다.
- 수료 재검사: 필수 설문일 때만 시작한다(API 1117, v2 :132). 필수가 아닌 설문의 응답은 조건 ④와 무관하므로 "설문 응답 직후"(API 1765)와 결과가 같다.
- v2가 기대하는 동작: 문항 누락 400(V2-smoke 687), 평점 9는 400(688~689), 선택지에 없는 값 400(690~691), 다른 학습자의 수강 건 ID 404(692), 제출 201(693), 제출 뒤 수료(694~695), 기간이 지난 설문 400 `SURVEY_NOT_OPEN`(870~871).
- NEW의 실행 순서와의 관계: 순서 2와 4는 데이터 접근 확인(404), 3, 5, 6은 업무 규칙, 7~9는 저장된 문항과 비교하는 본문의 검증이다. v2는 2 → 3 → 4인데 NEW의 순서(접근 확인을 끝낸 뒤 업무 규칙)에 맞추면 2 → 4 → 3이 된다. 차이가 나는 경우는 `ENROLLED`가 아닌 본인의 수강 건으로 다른 차수의 설문에 제출할 때뿐이다(v2는 `ENROLLMENT_NOT_ENROLLED`, 순서를 변경하면 404). 결정 9.

### 4.6 응답 집계의 계산 (5장 ⑮)

v2의 `summarize`(:226-247)가 정한 값이다. 명세는 필드와 "평점 평균 1.0~5.0 (RATING만)", "값별 건수", "서술 응답, 최대 100건"만 정했다(API 1320~1325).

| 값 | 계산 | 위치 |
|---|---|---|
| `responseCount` | 그 설문의 `SURVEY_RESPONSE` 건수 | :246, V2X survey/SurveyResponseMapper.xml:41-43 |
| 문항의 순서 | `sort_order, id` | :229, V2X survey/SurveyQuestionMapper.xml:42-44 |
| `RATING`의 `average` | `Math.round(평균 × 10) / 10.0`. 소수 첫째 자리까지이다. 답변이 없으면 null | :240-243 |
| `RATING`의 `distribution` | 평점 값을 문자열로 변환한 키("1"~"5")별 건수. 응답이 있는 값만 키로 가진다 | :236-239 |
| `CHOICE`의 `distribution` | 선택한 값(`text_value`)별 건수. 응답이 있는 값만 키로 가진다. 키의 순서는 사전순(`TreeMap`)이고 선택지를 정의한 순서가 아니다 | :236-239 |
| `RATING`, `CHOICE`의 `textAnswers` | null | :244 |
| `CHOICE`의 `average` | null | :240-243 |
| `TEXT`의 `textAnswers` | `text_value`가 null이 아닌 답변의 앞 100건(`MAX_TEXT_ANSWERS`). 순서는 답변 ID의 오름차순이다. ID가 UUIDv7이라 제출한 순서가 된다 | :62, 232-233, V2X survey/SurveyAnswerMapper.xml:68 |
| `TEXT`의 `distribution`, `average` | 빈 객체 `{}`, null | :232 |

- 응답이 없는 설문: 오류가 아니라 200이다(UC 643). `responseCount`는 0, `RATING`과 `CHOICE` 문항은 `average` null, `distribution` `{}`, `TEXT` 문항은 `textAnswers` `[]`이다.
- v2는 설문의 모든 답변을 한 번에 읽어 메모리에서 문항별로 묶는다(:227-228). 읽는 행 수는 응답 수 × 문항 수이다.
- v2가 기대하는 동작: 응답 1건일 때 `responseCount == 1`, 평점 문항의 `average == 5.0`, 선택 문항의 `distribution["예"] == 1`, 서술 문항의 `textAnswers == ["좋아요"]`(V2-smoke 701~703).
- NEW로 옮길 때(제안): 값별 건수는 SQL의 `GROUP BY`로 읽고 평균은 그 건수로 자바에서 계산한다(Σ(값 × 건수) / Σ건수). DB마다 다른 소수 처리와 반올림을 피하고, 응답 ID를 읽지 않게 된다(4.7절). 서술 응답은 문항마다 100건으로 제한해야 하므로 윈도 함수를 쓰거나 `TEXT` 문항마다 조회한다(8.9절 (9)).

### 4.7 익명 집계

**(1) 명세의 문장**

- URI 표의 이름이 "응답 집계(익명)", "설문 집계 추출(익명)"이다(API 1140, 1160).
- "응답자 식별 정보 없이 익명으로 집계한다."(API 1328)
- "응답자를 식별할 수 있는 원시 데이터는 어떤 API로도 내려주지 않는다."(API 1329)
- "설문 추출에는 응답자 식별 정보를, 사용자 추출에는 비밀번호 해시를 포함하지 않는다."(API 145)
- `SURVEY_MANAGER`의 용도는 "설문 등록, 수정 및 익명 집계 조회, 추출"이다(API 1600).
- 유스케이스: "응답자를 알 수 없도록 익명으로 집계한다."(UC 645), "설문은 익명 집계만 추출한다."(UC 861)
- `survey_response`의 액션은 `read`, `create`, `export`뿐이고(API 1579) `read`와 `export`를 쓰는 API는 집계와 집계 추출 둘뿐이다(API 1140, 1160). 응답 한 건이나 응답 목록을 조회하는 API는 없다.

**(2) 저장된 데이터는 익명이 아니다**

- `SURVEY_RESPONSE.ENROLLMENT_ID`(DDL 465)가 수강 건을, 수강 건이 사용자를 가리킨다. 이 컬럼과 `UNIQUE (SURVEY_ID, ENROLLMENT_ID)`(DDL 468)는 수강 등록당 1회 제한(API 1112)과 수료 조건 ④(API 1765)에 필요하다.
- `SURVEY_ANSWER.RESPONSE_ID`(DDL 474)로 한 응답자의 답변이 묶인다.
- 그러므로 익명은 저장 구조가 아니라 "API의 응답과 추출 파일에 무엇을 담는가"의 규칙이다.

**(3) 응답자 식별 정보로 볼 것**. 집계 응답, 추출 파일에 담지 않는다. 앞의 두 줄은 명세가 말하는 식별 정보이고 나머지는 "응답자를 식별할 수 있는 원시 데이터"(API 1329)를 해석한 것이다(제안).

| 값 | 이유 |
|---|---|
| 사용자 ID, 이름, 이메일 | 응답자 자신이다 |
| `SURVEY_RESPONSE.ENROLLMENT_ID` | 수강 건에서 사용자를 알 수 있다 |
| `SURVEY_RESPONSE.ID` | 응답 한 건을 가리킨다. 제출한 본인은 이 값을 응답으로 받았다(API 1105). UUIDv7이라 생성 시각이 들어 있다 |
| `SURVEY_RESPONSE.SUBMITTED_AT` | 제출 시각으로 응답자를 추정할 수 있다 |
| `SURVEY_ANSWER.ID` | UUIDv7이라 생성 시각이 들어 있다 |
| `SURVEY_ANSWER.RESPONSE_ID`, 답변을 응답 단위로 묶은 행 | 한 응답자의 답변이 문항 사이에 연결되어 응답자별 답안이 복원된다 |

**(4) 집계와 추출이 반환하는 것**: 전체 응답 수, 문항 ID, 유형, 평균, 값별 건수, 서술 응답의 본문이다. 추출은 여기에 문항의 정렬 순서와 내용을 더한다(v2).

**(5) v2 구현의 확인**

- 집계의 응답 DTO에 식별 필드가 없다(V2 survey/service/dto/SurveySummaryResponse.java:15-17, SurveyQuestionSummaryResponse.java:25-33).
- 집계용 조회 `SurveyAnswerMapper.findBySurveyId`는 주석에 "집계용이며 응답자 식별 정보는 쓰지 않는다"라고 적었지만(V2 survey/repository/SurveyAnswerMapper.java:37-38) SQL은 `a.id`, `a.response_id`를 함께 읽는다(V2X survey/SurveyAnswerMapper.xml:63-69). Service가 `questionId`, `ratingValue`, `textValue`만 사용할 뿐이다(:227-244).
- 추출은 집계 결과만으로 행을 생성한다(:200-211).
- 스모크는 집계 응답의 JSON에 `userId`라는 문자열이 없는지(V2-smoke 703), 추출 본문에 응답자의 로그인 ID(`learner1`)가 없는지(705) 확인한다.

**(6) 익명이 아닌 값**. 명세가 응답에 포함하도록 정한 것이다. 익명의 대상은 "무엇을 답했는가"이고 "응답했는가"는 대상이 아니다.

| 값 | 누구에게 | 근거 |
|---|---|---|
| `submitted` | 본인(설문 목록) | API 1082 |
| `surveyDone`, `surveyTotal` | 본인과, 차수 수강 목록(3장 ⑯)을 조회하는 운영자, 강사, 과정 총괄 관리자. 수강생별 필수 설문 응답 수이다 | API 805, 1165 |
| 수료 여부 | 수료 조건 ④가 수강 건의 상태에 반영된다 | API 1765 |
| `surveyResponseId`, `submittedAt` | 제출한 본인(제출의 응답). 이 ID로 조회하는 API는 없다 | API 1105~1106 |

**(7) 명세에 없어 정해야 하는 것** (결정 14)

- 최소 응답 수: 응답이 1건이면 집계가 곧 그 사람의 답이다. (6)의 `surveyDone`과 함께 조회하면 운영자는 응답자와 답을 연결할 수 있다. 명세와 v2에는 응답 수의 하한이 없다.
- 서술 응답의 순서와 100건의 선택 기준: v2는 제출한 순서의 앞 100건이다. 모든 서술 문항의 목록이 같은 순서라서, 100건 이하이면 목록의 같은 위치에 있는 답변이 같은 응답자의 것이다. 제출 순서는 `surveyDone`이 변한 시점과 맞추어 볼 수도 있다.
- 서술 응답의 본문에 응답자가 직접 적은 이름 같은 내용은 시스템이 판단하지 않는다(v2).
- 추출의 감사 로그(API 144)와 애플리케이션 로그에는 요청한 사용자만 남기고 응답 ID, 수강 건 ID를 남기지 않는다(제안).

**(8) 구현 지침**(제안)

- 집계 전용 조회 결과 클래스를 두고 문항 ID, 값, 건수만 읽는다. `SurveyResponseEntity`와 `SurveyAnswerEntity`는 저장에만 쓰고 집계에 쓰지 않는다.
- 집계 SQL은 `SURVEY_ANSWER`와 `SURVEY_QUESTION`을 조인해 `Q.SURVEY_ID = #{surveyId}`로 한정하면 `SURVEY_RESPONSE`를 읽지 않아도 된다. 전체 응답 수만 `SURVEY_RESPONSE`에서 센다.
- 응답과 답변의 엔티티를 응답 DTO로 변환하는 메서드를 두지 않는다. 제출의 응답(`surveyResponseId`, `submittedAt`)만 예외이다.
- 서술 응답 조회의 `ORDER BY`는 결정 14에서 정한 대로 쓴다.
- 테스트: 집계 응답과 추출 파일에 수강 건 ID, 사용자 ID와 이름, 응답 ID, 제출 일시가 없는지 확인한다(9절).

### 4.8 집계 추출 (5장 ㉟)

| 규칙 | 명세 | v2 구현 |
|---|---|---|
| 형식 | `xlsx`(기본), `csv`(API 134) | `format`이 있고 `csv`가 아니면 400, 필드 `format`. 생략하면 csv이다(V2 common/CsvFiles.java:31-33, V2 common/ExportRequest.java) |
| 내용 | 익명 집계만(API 145, UC 861) | 집계(`summarize`)의 결과로 행을 생성한다(:200-211) |
| 행의 구성 | 규정이 없다 | 열은 `questionOrder`, `type`, `question`, `value`, `count`(:212-213). 문항마다 평균이 있으면 `(정렬 순서, 유형, 문항, "average", 평균)`, 분포의 값마다 `(…, 값, 건수)`, 서술 응답마다 `(…, 본문, 1)`이다 |
| 서술 응답 | 규정이 없다 | 집계와 같은 100건까지이다 |
| 상한 | 서버 상한(예: 50,000건)을 초과하면 400(API 141) | 행 수가 50,000을 초과하면 400(V2 common/CsvFiles.java:21, 34-36). 문항이 최대 50개이고 문항당 행이 최대 100이라 이 API에서는 상한에 닿지 않는다 |
| 응답 | `Content-Disposition: attachment`(API 138) | UTF-8 BOM을 붙인 CSV, 파일 이름 `survey-summary.csv`, `text/csv`(V2 common/CsvFiles.java:37-43) |
| 감사 로그 | 대량 추출은 감사 로그를 남긴다(API 144) | 없다 |

v2가 기대하는 동작: 운영자의 추출 200, 본문에 서술 응답이 있고 응답자의 로그인 ID가 없다(V2-smoke 705). NEW에는 추출의 공통 기능과 xlsx 라이브러리가 없다(`build.gradle`에 해당 의존성이 없다). 결정 15.

### 4.9 설문 목록의 `submitted`와 `responseCount` (4장 ⑭)

v2의 `toResponse`(:323-331)와 `ClassAccess.view`(V2 classes/service/ClassAccess.java:81-98)가 정한 값이다.

| 호출자 | `submitted` | `responseCount` |
|---|---|---|
| 설문 관리자, 그 차수의 운영자 | false | 전체 응답 수 |
| 그 차수를 학습 중인 학습자 | 그 차수의 학습 중인 가장 최근 수강 건(V2 classes/service/ClassAccess.java:111-113)이 응답했는가 | 본인이 제출했으면 1, 아니면 0(:327-328의 주석 "학습자에게는 전체 응답 수를 드러내지 않는다") |
| 운영자이면서 그 차수의 수강생 | false(담당 여부를 먼저 확인한다. V2 classes/service/ClassAccess.java:88-90) | 전체 응답 수 |

- 명세의 `responseCount`에는 호출자에 따른 구분이 없다(API 1082). `submitted`는 "본인 제출 여부, 학습자가 아니면 false"이다. 결정 13.
- `submitted`의 기준이 수강 건이므로, 같은 차수의 예전 수강 건(취소, 만료)으로 응답한 기록은 반영되지 않는다.
- v2는 설문마다 존재 확인 1회와 건수 조회 1회를 실행한다. NEW에서는 목록 SQL의 서브쿼리로 함께 읽을 수 있다(공지의 `READ`가 선례이다. NEWX notice/PublishedNoticeMapper.xml:38).

### 4.10 차수 개설 때의 복제와 수료 조건

**복제** (API 665~666, v2 `SurveyCurriculumCopier.copyFromCourse`. V2 survey/service/SurveyCurriculumCopier.java:36-64)

- 과정의 설문(`COURSE_SURVEY`)마다 차수의 설문을 생성한다. `title`과 `required`를 옮기고 기간은 기본값으로 채운다(:44-50).
- 과정 설문의 문항(`COURSE_SURVEY_QUESTION`)마다 문항을 생성한다. `type`, `question`, `choicesJson`, `sortOrder`를 그대로 옮긴다(:52-61). ID는 새 UUIDv7이다.
- 기간의 기본값: `openAt`은 차수 시작일 00:00:00, `closeAt`은 종료일 23:59:59이고 시간대는 상수 `Asia/Seoul`이다(:30, 38-40). NEW는 시간대를 상수로 적지 않고 `RequestContextUtil.getTimeZone()`이나 `app.default-time-zone`을 쓴다(CLAUDE.md "요청의 언어와 시간대"). 결정 19.
- 반환: `{"surveys": 설문 수, "surveyQuestions": 문항 수}`(:63). 차수 개설 응답의 `copied`에 들어간다(API 657, V2-smoke 376).
- 검증과 권한 선언은 없다. 차수 개설의 트랜잭션 안에서 호출된다(V2 classes/service/ClassService.java:137-139).

**수료 조건 ④** (API 1765, v2 `SurveyCompletionCondition.progress`. V2 survey/service/SurveyCompletionCondition.java:24-28)

- `total`은 그 차수의 필수 설문 수(V2X survey/SurveyMapper.xml:60-62), `done`은 그 가운데 이 수강 건이 응답한 설문 수이다(:64-68). `total`이 0이면 `done`도 0이다.
- 충족은 `done >= total`이다(V2 classes/service/CompletionCondition.java:34-36). 필수 설문이 없으면 충족이다.
- 같은 값이 수강 응답의 `surveyDone`, `surveyTotal`이 된다(API 805, V2 classes/service/EnrollmentService.java:274-278).

### 4.11 동시성

명세는 수강 신청, 취소, 반려, 강제 취소에만 비관적 락을 요구한다(API 1777). 설문에는 락의 규정이 없고 v2에도 없다. 아래 표의 "v2에서 일어나는 일"은 코드와 제약을 읽고 판단한 것이며 실행해 확인하지 않았다(미확인).

| 상황 | v2에서 일어나는 일 | 데이터를 지키는 것 | NEW의 선택지 |
|---|---|---|---|
| 같은 수강 건이 같은 설문에 동시에 두 번 제출 | 두 요청이 모두 존재 확인을 통과하면 뒤의 insert가 유일 제약을 위반해 400 `VALIDATION_FAILED`(필드 `body`)가 된다(V2 common/GlobalExceptionHandler.java:85-89). `ALREADY_SUBMITTED`가 아니다 | `UNIQUE (SURVEY_ID, ENROLLMENT_ID)`(DDL 468) | (가) `ON CONFLICT DO NOTHING`으로 저장하고 변경된 행이 0이면 `SURVEY_ALREADY_SUBMITTED`를 던진다. 공지의 읽음 기록이 같은 SQL을 쓴다(NEWX notice/PublishedNoticeMapper.xml:91) (나) 수강 건이나 설문 행을 `SELECT ... FOR UPDATE`로 잠근다 (다) 그대로 두어 400 `COMMON_CONSTRAINT_VIOLATION`을 반환한다 |
| 수정에서 응답 유무를 확인한 뒤 문항을 삭제하기 전에 응답이 제출됨 | 문항 삭제가 답변의 외래키를 위반하거나, 제출 쪽의 답변 저장이 삭제된 문항을 참조해 외래키를 위반한다. 어느 쪽이든 400(필드 `body`)이다 | `FK_SURVEY_ANSWER_QUESTION_ID`(DDL 629) | (가) 수정, 삭제, 응답 제출이 설문 행을 `SELECT ... FOR UPDATE`로 잠근다 (나) 그대로 둔다 |
| 삭제에서 응답 유무를 확인한 뒤 응답이 제출됨 | 문항 또는 설문의 삭제가 외래키를 위반한다 | DDL 626, 629 | 위와 같다 |
| 응답이 없는 설문을 두 요청이 동시에 수정 | 두 요청이 모두 문항을 삭제하고 등록한다. `sortOrder`가 겹치면 한쪽이 유일 제약 위반으로 400이고, 겹치지 않으면 두 요청의 문항이 함께 남을 수 있다 | `UNIQUE (SURVEY_ID, SORT_ORDER)`(DDL 458)는 겹칠 때만 지킨다 | (가) 설문 행을 잠근다 (나) 공지처럼 조회했을 때의 값을 조건으로 저장하고 변경된 행이 0이면 오류를 반환한다(설문에는 상태 컬럼이 없어 `UPDATED_AT`을 조건으로 써야 한다) (다) 그대로 둔다 |

NEW에서 제약 위반은 400 `COMMON_VALIDATION_FAILED`, 필드 `body`, 사유 코드 `COMMON_CONSTRAINT_VIOLATION`이다(NEW common/web/GlobalExceptionHandler.java:176-180). 결정 11.

### 4.12 이력, 시스템 처리, 감사 로그

- 설문에는 이력 테이블이 없다. 등록자와 수정자를 기록하는 컬럼도 없다(DDL 434~444). 공지의 `NOTICE_HISTORY`에 해당하는 처리는 없다.
- 7장의 시스템 처리 네 가지(수료 판정, 수강 기간 만료, 시험 만료 자동 제출, 대기자 승급) 가운데 이 범위가 수행하는 것은 없다. 응답 제출이 수료 판정을 시작시키고(API 1117), 수료 판정이 조건 ④를 이 범위에 묻는다(7절).
- 감사 로그는 추출에만 해당한다(API 144). NEW에는 감사 로그를 남기는 수단이 없다(결정 15).
- 이벤트나 알림의 발송은 명세에 없다.

## 5. v2와 현재 명세의 차이

이식할 때는 명세와 NEW의 규칙(CLAUDE.md)을 따른다. "명세"가 설계 문서의 내용이면 근거에 `API`, `UC`, `SYS`를, NEW의 규칙이면 "규칙"이라고 적었다.

### 5.1 접근 제어

| 번호 | 항목 | v2 | 명세, 규칙 |
|---|---|---|---|
| 1 | 담당자의 저장 | 차수의 단일 컬럼 `operator_id`, `instructor_id`(V2 classes/service/ClassAccess.java:59-61, 67) | `CLASS_STAFF`에 여러 명(API 1549, DDL 243~250). 판단은 `ClassService.isOperator`(NEW classes/service/ClassService.java:34-38) |
| 2 | 판단의 기준 | "그 권한을 부여한 역할"로 범위를 정한다. `me().grants(역할, 권한)`(V2 security/Access.java:36-55) | 권한은 모든 역할의 합집합으로 확인하고 어느 역할에서 왔는지 따지지 않는다. 전체 범위만 역할 보유를 확인하고 담당 범위는 지정 여부만 확인한다(API 1540) |
| 3 | 강사 | 강사 역할이 그 권한을 부여하고 강사로 지정된 차수이면 담당으로 판단한다(V2 security/Access.java:63-67). 시드 권한에서는 강사에게 설문 권한이 없어 403이다(V2-smoke 525, 699) | 설문의 담당 범위는 운영자 자리뿐이다(API 1549, 1542). 강사에게 설문 권한을 부여해도 강사로 지정된 차수는 범위가 아니다 |
| 4 | 403과 404 | 범위 유형의 역할이 하나도 없으면 403이다(`requireStaffScope`. V2 security/Access.java:77-81, `outOfScope(false)` :99-101, `myEnrollment` V2 classes/service/ClassAccess.java:117-119). 시드 역할에서는 권한 확인에서 이미 걸리므로 차이가 드러나지 않고, 직접 생성한 역할로 권한을 받은 사용자에게서만 달라진다 | 권한이 없을 때만 403이다. 권한이 있으면 범위 밖은 항상 404이다(API 1544) |
| 5 | 404의 `details` | 없다(`ApiException.notFound()`. :95, 221) | 찾으려던 대상의 ID(API 97) |
| 6 | 운영자이면서 수강생 | 담당으로 다룬다(V2 classes/service/ClassAccess.java:88-90) | 규정이 없다(결정 13) |
| 7 | 차수에 묻는 판단의 권한 | `ClassAccess`는 권한 선언이 없는 컴포넌트이다 | `ClassService.isOperator`는 `class:read`를 요구한다(NEW classes/service/ClassService.java:34). `SURVEY_MANAGER`에는 `class:read`가 없다(API 1600) |
| 8 | 학습자와 `DRAFT` 차수 | 학습자에게 `DRAFT` 차수는 범위 밖이다(V2 classes/service/ClassAccess.java:91, 97) | ⑭ ⑮는 수강 여부만 정했다(API 1085). 학습 중인 수강 건이 있는 차수만 범위이므로 이 조건은 따로 필요 없다(판단) |
| 9 | 없는 차수 | 누구에게나 404이다(V2 classes/service/ClassAccess.java:66, 84-87) | 404(API 97). NEW에서 설문 관리자는 차수의 존재를 확인할 수단이 없다(결정 3) |

### 5.2 오류

| 번호 | 항목 | v2 | 명세, 규칙 |
|---|---|---|---|
| 10 | 코드 이름 | 접두어가 없다. `ALREADY_SUBMITTED`(과제와 함께 쓴다), `NOT_ENROLLED`, `INVALID_STATE`, `VALIDATION_FAILED`, `NOT_FOUND`, `FORBIDDEN`(V2 common/ErrorCode.java:7-15) | `SURVEY_ALREADY_SUBMITTED`, `ENROLLMENT_NOT_ENROLLED`, `COMMON_INVALID_STATE`, `COMMON_VALIDATION_FAILED`, `COMMON_NOT_FOUND`, `COMMON_FORBIDDEN`(API 76~97). `SURVEY_NOT_OPEN`은 같다 |
| 11 | `errors[]`의 항목 | `field`, `reason`. 문장을 코드에 직접 적는다(:109, 114, 251, 256, 261, 270, 276, 281) | `field`, `value`, `code`, `reason`(API 70). 문장은 메시지 파일에 둔다(규칙) |
| 12 | 검증 오류의 필드 이름 | 인덱스가 없다. `answers`, `answers.ratingValue`, `answers.textValue`, `questions.sortOrder`, `questions.choices`, `closeAt` | 애너테이션 검증의 위반 경로는 `fieldOf`가 "메서드.파라미터" 뒤를 이어 붙인다(NEW common/web/GlobalExceptionHandler.java:87-91). 목록 안의 필드는 `questions[0].question` 모양이 될 것이다(코드로 판단, 미확인). 본문 검증의 필드 이름은 결정 8 |
| 13 | 기간의 순서 위반 | 본문 검증, 필드 `closeAt`(:250-252) | `@Ordered`, 사유 코드 `COMMON_ORDERED`, 필드 `closeAt`(API 110) |
| 14 | 문항 변경, 삭제의 메시지 | 상황마다 다른 문장(:160, 178) | 코드마다 메시지 하나(결정 10) |
| 15 | 403의 `details` | 없다 | `permission`(API 95). `@RequirePermission`이 처리한다 |
| 16 | 오류를 던지는 방식 | Service가 `new ApiException(ErrorCode.X)`, `ApiException.validation(...)`을 직접 쓴다 | `SurveyExceptions`가 생성하고 Service의 본문이 던진다. Service에서 `new ApiException`을 쓰지 않는다(규칙) |
| 17 | 동시에 두 번 제출 | 유일 제약 위반으로 400(필드 `body`) | 4.11절, 결정 11 |

### 5.3 요청과 응답

| 번호 | 항목 | v2 | 명세, 규칙 |
|---|---|---|---|
| 18 | 필수 여부의 이름 | `isRequired`(요청, 응답. V2 survey/service/dto/SurveyCreateRequest.java:25, SurveyResponse.java:31) | `required`(API 1082, 1285) |
| 19 | 제출 여부의 이름 | `isSubmitted`(V2 survey/service/dto/SurveyResponse.java:39) | `submitted`(API 1082) |
| 20 | 필수 여부의 타입 | `Boolean`(생략하면 null, Service가 false로 읽는다) | 기본형 `boolean`(생략하면 false)(규칙) |
| 21 | 일시 | `OffsetDateTime` | `Instant`. 응답은 UTC(`Z`)(API 11) |
| 22 | `SurveyResponse.questions` | `@JsonInclude(NON_NULL)`로 목록에서는 필드가 빠진다(V2 survey/service/dto/SurveyResponse.java:41-42) | ⑭의 필드에는 `questions`가 없고 ⑬의 응답에만 있다(API 1082, 1306~1307). 값이 없는 필드는 null로 응답한다(API 13). 결정 7 |
| 23 | 학습자의 `responseCount` | 0 또는 1(:327-328) | 구분이 없다(API 1082). 결정 13 |
| 24 | DTO의 생성자 | 요청, 응답 모두 `@AllArgsConstructor` | 요청 DTO와 응답 DTO에 붙이지 않는다. 응답은 setter로 채운다(규칙) |
| 25 | 요청 검증의 위치 | Controller의 `@Valid`(V2 survey/rest/SurveyController.java:46-73) | Service의 `@Validated`와 `@Valid`. ID 파라미터에는 `@NotNull`(규칙) |
| 26 | 변환 | Service의 `toResponse`가 조회 쿼리를 실행한다(:325-328) | `toResponse`는 값을 옮기기만 한다. 건수와 제출 여부는 조회 SQL에서 읽는다(제안) |

### 5.4 동작

| 번호 | 항목 | v2 | 명세, 규칙 |
|---|---|---|---|
| 27 | 추출의 형식 | csv만 지원하고 기본값도 csv이다(V2 common/CsvFiles.java:31-33) | `xlsx`가 기본이고 `csv`도 지원한다(API 134) |
| 28 | 추출의 감사 로그 | 없다 | 대량 추출은 감사 로그를 남긴다(API 144) |
| 29 | 복제된 설문의 기간 | 한국 시간 상수(V2 survey/service/SurveyCurriculumCopier.java:30) | 시간대를 상수로 적지 않는다(규칙). 결정 19 |
| 30 | 수료 재검사의 시작 | 차수 모듈의 `CompletionService.recheck`를 직접 호출한다(:132-134). 권한 선언이 없다 | 시스템 주체로 실행한다(API 1761). 방식은 결정 16 |
| 31 | 설문 목록의 조회 | 설문마다 존재 확인과 건수 조회를 실행한다(:325-328) | 목록 SQL의 서브쿼리(제안) |
| 32 | 집계의 조회 | 모든 답변을 응답 ID와 함께 읽는다(V2X survey/SurveyAnswerMapper.xml:63-69) | 집계 전용 조회(4.7절 (8)) |
| 33 | 설문 수정의 저장 | `class_id`를 포함한 모든 컬럼(V2X survey/SurveyMapper.xml:25-34) | 변경할 수 있는 컬럼만(제안) |

### 5.5 구조

| 번호 | 항목 | v2 | 규칙 |
|---|---|---|---|
| 34 | Service | `SurveyService` 하나와 확장점 구현 둘(`SurveyCurriculumCopier`, `SurveyCompletionCondition`. 둘 다 `@Component`) | 8절 |
| 35 | 접근 판단 | `Access`, `ClassAccess`를 주입받아 판단과 예외를 함께 맡긴다(`classAccess.staff`가 예외를 던진다) | `SurveyAccessChecker`가 boolean만 반환하고 응답은 Service의 본문이 던진다 |
| 36 | 권한 문자열 | `@RequirePermission("survey:read")`처럼 직접 적는다 | 상수 클래스 |
| 37 | 매퍼 | 테이블마다 하나씩 네 개. default 메서드, `Optional`, `resultMap`, 소문자 SQL, 쓰지 않는 메서드 | 3.7절 |
| 38 | Service 메서드의 이름 | `list`, `questions`, `respond`, `create`, `update`, `delete`, `summary`, `export` | 8.4절 |
| 39 | 테스트 | `src/test`가 없다. `scripts/smoke.py`가 실행 중인 서버를 호출해 확인한다 | E2E, 매퍼, Service, 순수 단위, 공통 동작(규칙) |

### 5.6 v2가 명세와 같은 것

그대로 옮길 수 있는 업무 로직이다. 설문 기간의 조건(:96-99), 수강 등록당 1회(:100-102), 문항당 답변 1개와 모든 문항 응답(:106-115), 유형별 값의 검증(:266-285), 응답이 있는 설문의 문항 고정과 삭제 불가(:158-161, 177-179), `required`의 변경 허용, 서술 응답 100건(:62), 집계의 익명(4.7절), 범위 밖의 404, 권한 코드와 시드 역할의 설문 권한(V2 identity/service/PermissionCatalog.java:52-53, 65, 87-88, 96-97. API 1578~1579, 1592, 1597, 1600과 같다).

### 5.7 누락된 API와 필드

- API 8개는 모두 v2에 구현되어 있다. 경로와 메서드, 성공 코드도 명세와 같다(V2 survey/rest/SurveyController.java:41-83).
- 정렬과 페이지 파라미터는 명세와 v2 모두에 없다. ⑭ ⑮의 응답은 배열이다.
- v2에 없는 것은 추출의 xlsx와 감사 로그, 테스트 코드이다.

### 5.8 설계 문서끼리 다른 곳

| 번호 | 내용 | 따를 것 |
|---|---|---|
| 1 | 응답이 있는 설문에서 변경할 수 있는 것: UC 631은 "제목과 기간만", API 1303은 `title`, `required`, `openAt`, `closeAt` | API 정의서(v2도 같다). 결정 25 |
| 2 | 추출의 범위 밖: UC 859는 "범위 밖의 대상이면 거부한다"라고만 적었고 API 97, 1544는 404이다 | API 정의서 |
| 3 | 5장 URI 표의 설문 API에는 접근 범위가 적혀 있지 않다(API 1137~1140, 1160). 시스템 설계서에는 "담당, 전체"가 있다(SYS 310~313, 333) | 시스템 설계서와 6.2(API 1549, 1163) |
| 4 | "응답 DTO는 엔티티당 `{Entity}Response` 하나"(API 17)인데 ⑫의 응답은 `surveyId`, ⑯의 응답은 `surveyResponseId`와 `submittedAt`, ⑮의 응답은 집계이다(API 1294, 1105~1106, 1320~1325) | 결정 7 |
| 5 | PUT에서 필드가 누락된 경우: API 19는 400, CLAUDE.md는 누락된 선택 필드를 기본값이나 null로 저장한다 | 결정 23 |
| 6 | "목록은 현재 사용자의 범위로 한정해 조회한다"(API 118, 1544)와 ⑭의 404(API 1085) | ⑭는 차수 아래의 목록이므로 차수를 기준으로 판단한다(6.3절) |
| 7 | 본인 범위의 표현: 6.2의 표는 "본인 수강 차수의 설문 응답"(API 1549), ⑭ ⑮는 "수강 중(ENROLLED, COMPLETED)"(API 1085), ⑯은 `ENROLLED`(API 1098) | 조회는 학습 중, 응답은 `ENROLLED` |

## 6. 접근 제어 정리

### 6.1 판단의 재료

| 범위 | 판단 | 묻는 곳 | NEW에 있는가 |
|---|---|---|---|
| 전체 | `SURVEY_MANAGER` 역할을 보유한다(API 1549). 역할을 직접 확인하는 유일한 경우이다(API 1540) | `UserContextUtil.getCurrentUser().hasRole(Roles.SURVEY_MANAGER)`. 공지의 `isNoticeManager`와 같은 모양이다(NEW notice/service/NoticeAccessChecker.java:29-31) | 있다(NEW security/Roles.java:14) |
| 담당 | 설문의 차수에 `OPERATOR`로 지정되어 있다(API 1549). 강사로 지정된 차수는 범위가 아니다 | `classService.isOperator(classId, currentUserId)` | 있다. `class:read`를 요구한다(NEW classes/service/ClassService.java:34-38) |
| 본인(조회) | 설문의 차수에 `ENROLLED` 또는 `COMPLETED`인 본인의 수강 건이 있다(API 1085, 1093) | 수강의 Service, 또는 조회 SQL의 조건(6.5절) | 없다 |
| 본인(응답) | 요청의 `enrollmentId`가 본인의 수강 건이고(API 1098, 1556 ①) 설문이 그 수강 건의 차수의 설문이다 | 수강의 Service | 없다 |

평가 순서는 전체, 담당, 본인이다. 전체 범위이면 차수와 수강에 묻지 않는다. 설문 관리자에게는 `class:read`와 `enrollment:read`가 없어(API 1600) 물으면 403이 되기 때문이다. 공지의 `isInScope`가 같은 순서이다(NEW notice/service/NoticeAccessChecker.java:49-57). 운영자와 학습자에게는 `class:read`와 `enrollment:read`가 있다(API 1592, 1597).

### 6.2 API별 정리

| API | 권한 확인 | 데이터 접근 판단 | 범위 밖일 때의 응답 |
|---|---|---|---|
| 4장 ⑭ 설문 목록 | `survey:read` | 경로의 차수를 기준으로 전체, 그 차수의 운영자, 그 차수를 학습 중인 본인 | 404 `COMMON_NOT_FOUND`, `details.classId`(API 1085). 범위 안이면 그 차수의 설문 전부를 반환한다 |
| 4장 ⑮ 설문 문항 | `survey:read` | 설문을 조회한 뒤 설문의 차수를 기준으로 위와 같다 | 404, `details.surveyId`(API 1093). 설문이 없을 때와 같다 |
| 4장 ⑯ 응답 제출 | `survey_response:create` | 요청의 수강 건이 본인의 것인가. 설문이 그 수강 건의 차수의 설문인가 | 수강 건은 404 `details.enrollmentId`, 설문은 404 `details.surveyId`. 수강 상태(`ENROLLED`)는 접근 판단이 아니라 업무 규칙이다(`ENROLLMENT_NOT_ENROLLED`) |
| 5장 ⑫ 설문 등록 | `survey:create` | 경로의 차수를 기준으로 전체, 그 차수의 운영자 | 404, `details.classId`(UC 619, API 124 ②, V2-smoke 524). 공지 작성의 403(`NOTICE_CREATE_FORBIDDEN`)과 다르다 |
| 5장 ⑬ 설문 수정 | `survey:update` | 설문의 차수를 기준으로 전체, 운영자 | 404, `details.surveyId`(V2-smoke 529) |
| 5장 ⑭ 설문 삭제 | `survey:delete` | 위와 같다 | 404, `details.surveyId` |
| 5장 ⑮ 응답 집계 | `survey_response:read` | 위와 같다. 본인 범위는 없다(SYS 313) | 404, `details.surveyId`(V2-smoke 700) |
| 5장 ㉟ 집계 추출 | `survey_response:export` | 위와 같다(SYS 333) | 404, `details.surveyId` |

- `details`에 담는 ID의 이름은 명세가 "찾으려던 대상의 ID(`noticeId`, `classId` 등)"(API 97)라고만 정했으므로 위의 이름은 제안이다(결정 2).
- 권한이 없으면 모든 API가 403 `COMMON_FORBIDDEN`, `details.permission`이다(API 95). `@RequirePermission`이 처리한다.
- 설문 등록이 공지 작성과 다른 이유: 공지는 "전체 공지"라는 차수가 없는 대상이 있어 작성할 수 없는 대상을 403으로 정했다(API 96, 1556 ③). 설문에는 그런 대상이 없고 명세가 "찾을 수 없다"(UC 619)와 404(API 124 ②)로 적었다. 그러므로 `NoticeExceptions.createForbidden`에 해당하는 예외는 두지 않고 차수를 찾지 못한 404를 던진다.

### 6.3 목록 API의 조회 조건

- ⑭는 차수 아래의 목록이고 명세가 범위 밖을 404로 정했다(API 1085). 조회 조건을 현재 사용자의 범위로 한정하지 않고, 차수를 기준으로 판단한 뒤 그 차수의 설문을 모두 조회한다(`WHERE S.CLASS_ID = #{classId}`).
- "목록 조회는 오류 없이 범위 안의 데이터만 돌려준다"(API 1544)는 부모가 없는 관리 목록(공지의 `/notices`)에 해당하는 문장으로 읽는다. 과제와 시험의 도시에(`dossier-learning-a.md` 6.4절)도 같은 해석이다.
- 설문 전체를 대상으로 하는 관리 목록 API(`GET /surveys`)는 명세에 없다. 검색 조건, 페이지, 정렬 파라미터도 없으므로 검색 요청 DTO, 조회 조건 객체, 정렬 enum이 필요 없다.
- ⑮(문항 목록)도 설문을 기준으로 판단한 뒤 그 설문의 문항을 모두 조회한다.
- 전체 범위 사용자가 없는 차수의 ID로 ⑭를 요청하면 판단은 true이고 조회 결과가 없어 빈 배열 200이 된다(결정 3).

### 6.4 권한만으로 403이 되는 조합

시드 역할 하나만 가진 사용자를 기준으로 한다(API 1592~1600).

| 역할 | 403이 되는 API |
|---|---|
| `LEARNER` | 5장 ⑫ ⑬ ⑭ ⑮ ㉟ |
| `COURSE_OPERATOR` | 4장 ⑯ |
| `SURVEY_MANAGER` | 4장 ⑯ |
| `COURSE_INSTRUCTOR`, `COURSE_MANAGER`, `COURSE_DEVELOPER`, `COURSE_DEV_MANAGER`, `NOTICE_MANAGER`, `SYSTEM_ADMIN` | 8개 모두 |

- 권한은 합집합이므로(API 1532) `LEARNER`와 `COURSE_OPERATOR`를 함께 가진 사용자가 다른 차수를 수강하면 그 차수의 설문에 응답할 수 있다.
- 운영자로 지정된 뒤 `COURSE_OPERATOR` 역할이 회수되면 지정은 남아도 권한이 없어 403이다(API 1536).
- `survey:read`를 직접 생성한 역할로만 받고 `class:read`가 없는 사용자는 운영자 판단(`ClassService.isOperator`)에서 403(`details.permission`은 `class:read`)이 된다. 시드 역할에서는 일어나지 않는다.

### 6.5 본인 범위를 판단하는 방식

NEW에는 두 가지 선례가 모두 있다(결정 1).

| 방식 | 내용 | 선례와 근거 |
|---|---|---|
| (가) 수강의 Service에 묻는다 | `SurveyAccessChecker`가 수강의 Service에 "이 사용자가 이 차수를 학습 중인가"를 묻는다. 응답 제출은 수강 건의 소유, 상태, 소속 차수를 묻는다 | CLAUDE.md "판단에 쓰는 값은 그 모듈의 Service에 묻는다", `NoticeAccessChecker` → `ClassService.isOperator`. 수강의 Service에 판단 메서드가 있어야 한다(`dossier-classes.md` 8.2절, 10절 32번) |
| (나) 조회 SQL의 조건으로 판단한다 | 설문의 매퍼 XML이 `ENROLLMENT`와 `CLASS_STAFF`를 서브쿼리로 읽는다 | 게시된 공지가 조회할 수 있는지를 SQL로 판단한다(NEWX notice/PublishedNoticeMapper.xml:7-16, NEW notice/service/PublishedNoticeService.java:47-50). 공지의 관리 목록도 `CLASS_STAFF` 서브쿼리로 한정한다(NEWX notice/NoticeMapper.xml:81) |

- (가)는 수강 상태의 의미(`ENROLLED`, `COMPLETED`가 학습 중)를 수강 모듈만 알게 한다. (나)는 다른 모듈의 Service가 없어도 구현할 수 있지만 수강 상태의 의미가 설문의 SQL에도 적힌다.
- 응답 제출의 수강 건 확인은 값(수강 건의 상태와 차수)이 필요하고 오류 코드가 수강 영역의 것(`ENROLLMENT_NOT_ENROLLED`)이라 (가)가 맞다(제안). 조회의 본인 범위는 어느 쪽이든 가능하다.
- 목록의 `submitted`는 표시용 값이므로 어느 방식이든 목록 SQL의 `EXISTS` 서브쿼리로 읽을 수 있다(4.9절).

## 7. 다른 모듈과의 관계

모듈 이름은 ORCHESTRATION.md의 잠정 구성(identity, development, course, classes, learning, survey, notice, completion)을 따랐다. 확정된 구성이 아니다.

### 7.1 이 범위가 다른 모듈에 묻거나 시키는 것

| 번호 | 대상 | 무엇을 | 왜 | v2의 호출 위치 | NEW에 있는가 |
|---|---|---|---|---|---|
| 1 | classes(차수) | 이 사용자가 이 차수의 운영자인가 | 담당 범위의 판단(4장 ⑭ ⑮, 5장 ⑫ ⑬ ⑭ ⑮ ㉟) | `classAccess.enrolled`(:75, 86), `classAccess.staff`(:140, 222) → V2 classes/service/ClassAccess.java:59-69, 88 | 있다. `ClassService.isOperator(classId, userId)` |
| 2 | classes(차수) | 이 차수가 있는가 | 설문 관리자의 등록과 목록에서 없는 차수를 404로 반환하려면 필요하다 | `classMapper.findById(classId)`가 없으면 404(V2 classes/service/ClassAccess.java:66, 84-87) | 없다. 설문 관리자에게 `class:read`가 없다(결정 3) |
| 3 | classes(수강) | 이 사용자가 이 차수를 학습 중인가. 그 수강 건의 ID | 본인 범위의 조회(4장 ⑭ ⑮)와 `submitted`의 기준 | `classAccess.enrolled` → `myLearning`(V2 classes/service/ClassAccess.java:77-79, 91-95, 111-113) | 없다 |
| 4 | classes(수강) | 이 수강 건이 이 사용자의 것인가. 상태가 `ENROLLED`인가. 어느 차수의 수강 건인가 | 응답 제출(4장 ⑯)의 접근 확인과 업무 규칙 | `classAccess.myActiveEnrollment`(:93) → V2 classes/service/ClassAccess.java:116-131 | 없다 |
| 5 | completion(v2는 classes의 `CompletionService`) | 이 수강 건의 수료 조건을 재검사하라 | 필수 설문 응답 직후(API 1117, 1765) | `completionService.recheck(enrollment.getId())`(:132-134) → V2 classes/service/CompletionService.java:48-67 | 없다 |
| 6 | course(과정) | 이 과정의 설문과 문항 | 차수 개설 때의 복제 원본(API 665) | `curriculumReader.surveys(courseId)`, `surveyQuestions(courseSurveyId)`(V2 survey/service/SurveyCurriculumCopier.java:43, 52) → V2 course/service/CourseCurriculumReader.java:62-68 | 없다 |
| 7 | common | 추출 파일의 생성(형식, 상한, 응답 헤더)과 감사 로그 | 5장 ㉟ | `CsvFiles.export`(:212-213) | 없다 |
| 8 | common | 선택지의 JSON 변환, `SurveyQuestionType` | 문항의 저장과 조회, 답변 검증 | `ChoicesJson`(:274, 300, 310, 319), `common.type.SurveyQuestionType` | 없다 |
| 9 | security | 시스템 주체로 실행하는 수단 | 5번이 응답한 학습자의 권한과 무관하게 동작해야 한다(API 124 ⑦, 1761) | v2는 `CompletionService`에 권한 선언을 두지 않았다 | 없다(`Roles`에 `SYSTEM`이 없다) |

- 2번은 운영자와 학습자에게는 필요 없다. 없는 차수는 운영자로 지정되어 있지도, 학습 중이지도 않으므로 판단이 false가 되어 404이다(`ClassService.isOperator`는 차수가 없을 때도 false이다. NEW classes/service/ClassService.java:31-32).
- 4번에서 `ENROLLMENT_NOT_ENROLLED`는 수강 영역의 오류 코드이다(API 84). 예외를 수강 모듈의 `{Entity}Exceptions`가 생성하면 설문의 Service가 다른 모듈의 예외 팩토리를 부르게 되고, 설문의 `SurveyExceptions`가 생성하면 다른 영역의 오류 코드 enum을 참조하게 된다(결정 9). 과제와 시험도 같은 문제를 가진다(`dossier-classes.md` 8.6절 (8), `dossier-learning-b.md` 8.6절 6번).

### 7.2 다른 모듈이 이 범위에 묻거나 시키는 것

| 번호 | 누가 | 무엇을 | 왜 | v2의 위치 |
|---|---|---|---|---|
| 1 | classes(차수 개설) | 과정의 설문을 이 차수의 설문으로 복제하고 건수(`surveys`, `surveyQuestions`)를 반환하라 | API 657, 665~666 | `ClassService.create` → `CurriculumCopier.copyFromCourse`(V2 classes/service/ClassService.java:137-139) → `SurveyCurriculumCopier`(V2 survey/service/SurveyCurriculumCopier.java:36-64) |
| 2 | completion(수료 판정) | 이 수강 건이 그 차수의 필수 설문에 모두 응답했는가(응답한 필수 설문 수, 필수 설문 수) | 수료 조건 ④(API 1765) | `CompletionService.recheck` → `CompletionCondition.progress`(V2 classes/service/CompletionService.java:56-60) → `SurveyCompletionCondition`(V2 survey/service/SurveyCompletionCondition.java:24-28) |
| 3 | classes(수강의 응답) | `surveyDone`, `surveyTotal` | 수강 응답의 학습 현황(API 805) | `EnrollmentService.toResponse` → `completionService.stats`(V2 classes/service/EnrollmentService.java:274-278, V2 classes/service/CompletionService.java:35-45) |

그 밖에는 없다. v2에서 `survey` 패키지 밖의 코드가 `com.example.lms.survey`를 import하는 곳은 0건이고, 다른 모듈의 매퍼 XML이 설문 테이블을 읽는 곳도 0건이다(검색으로 확인). 개발 설문(`DEV_SURVEY`)과 과정 설문(`COURSE_SURVEY`)은 다른 모듈의 테이블이고 이 범위는 과정 설문을 복제의 원본으로 읽기만 한다. 공지, 과정 개발, 사용자 모듈은 설문과 관계가 없다.

### 7.3 순환 의존

- 순환이 생기는 곳은 둘이다. survey → classes(판단 1, 3, 4)와 classes → survey(복제, 현황), 그리고 survey → completion(재검사의 시작)과 completion → survey(수료 조건)이다.
- v2의 해결: classes가 인터페이스(`CurriculumCopier`, `CompletionCondition`)를 정의하고 survey가 `@Component`로 구현한다. classes는 구현의 목록을 주입받아 호출하므로(V2 classes/service/ClassService.java:74, V2 classes/service/CompletionService.java:32) 컴파일 의존은 survey → classes 한 방향이다.
- NEW의 규칙으로는 그대로 옮길 수 없다. Service가 주입받는 것은 자기 모듈의 매퍼, 다른 모듈의 Service, 자기 모듈의 `{Entity}AccessChecker`뿐이고(CLAUDE.md "보조 클래스") 인터페이스 구현의 목록은 여기에 없다. 두 모듈의 Service가 서로를 주입하면 빈의 순환 참조가 된다.
- ORCHESTRATION.md의 잠정 방향은 의존을 한 방향(`classes ← survey`, `completion → classes, learning, survey`)으로 두고, 반대 방향의 일은 스프링 이벤트(동기, 같은 트랜잭션)로, 표시용 건수는 조회 SQL의 서브쿼리로 처리하는 것이다. 이것을 설문에 적용하면 다음과 같다.

| 관계 | 적용 | 남는 문제 |
|---|---|---|
| 복제(7.2절 1번) | classes가 차수 개설 이벤트를 발행하고 survey의 핸들러가 복제한다 | 응답의 `copied` 건수를 핸들러에서 받는 방법. 핸들러의 권한(개설하는 `COURSE_MANAGER`에게는 `survey:create`가 없다. API 1596). 과정 설문을 읽는 주체와 권한(`course:read`) |
| 재검사의 시작(7.1절 5번) | survey가 "설문에 응답했다"는 이벤트를 발행하고 completion의 핸들러가 재검사한다 | 핸들러는 시스템 주체로 실행한다(API 1761). survey가 completion의 Service를 직접 호출하면 아래의 수료 조건과 순환이 된다 |
| 수료 조건(7.2절 2번) | completion이 survey의 Service의 공개 메서드를 호출한다 | 그 메서드에 붙일 권한. 재검사가 강사의 채점에서 시작되면 그 사용자에게는 `survey:read`가 없다(API 1598). 시스템 주체로 실행한다면 시스템 주체가 통과할 수 있어야 한다 |
| 현황(7.2절 3번) | 수강 조회 SQL의 서브쿼리로 `SURVEY`와 `SURVEY_RESPONSE`를 읽는다 | classes의 매퍼 XML이 설문의 테이블을 읽게 된다. 수료 조건(위)과 같은 계산이 두 곳에 있게 된다 |

- 명세는 Service 사이의 호출에도 같은 두 단계 확인을 요구하고 "별도의 내부 전용 API나 검사 면제 경로를 두지 않는다"(API 119). 예외는 `SYSTEM` 주체로 명시해 실행하는 7장의 네 가지뿐이다(API 1761). 차수 개설 때의 복제는 그 네 가지에 없으므로 사용자의 권한으로 실행해야 한다. 복제 메서드가 `class:create`를 선언하는 안(`dossier-classes.md` 8.6절 (1))이 여기에 해당한다(결정 18).
- 과제, 시험(learning)도 복제, 수료 조건, 재검사의 시작이 같은 모양이다. 설문만 따로 정하지 않고 같은 방식으로 맞춘다(`dossier-learning-b.md` 7.3절, `dossier-classes.md` 7.3절).

## 8. 목표 구조 제안

이 절은 전부 제안이다. NEW에 설문의 코드는 없고 스키마의 테이블 4개와 `Roles.SURVEY_MANAGER`(NEW security/Roles.java:14)만 있다. 파일의 모양(애너테이션의 순서, 단계 주석, 매퍼 XML의 모양)은 공지의 실제 파일을 따른다. NOTES의 `cookbook.md`가 공지 모듈의 모양을 정리하고 있다(이 문서를 쓰는 동안 작성 중이었다).

### 8.1 패키지와 클래스

```
com.example.lms.survey
├─ common
│   ├─ SurveyErrorCode             SURVEY_NOT_OPEN, SURVEY_ALREADY_SUBMITTED
│   ├─ SurveyPermissions           권한 상수(응답의 권한을 함께 둘지는 결정 5)
│   └─ SurveyExceptions            예외 생성(static)
├─ rest
│   └─ SurveyController            Controller의 분할은 결정 6
├─ service
│   ├─ SurveyService               설문과 문항(4장 ⑭ ⑮, 5장 ⑫ ⑬ ⑭)
│   ├─ SurveyResponseService       응답 제출과 집계(4장 ⑯, 5장 ⑮ ㉟)
│   ├─ SurveyAccessChecker         접근 판단(빈)
│   └─ dto
│       ├─ SurveyCreateRequest, SurveyUpdateRequest, SurveyQuestionRequest
│       ├─ SurveyResponse, SurveyQuestionResponse, 등록의 응답(이름은 결정 7)
│       ├─ SurveyResponseCreateRequest, SurveyAnswerRequest, 제출의 응답(이름은 결정 7)
│       ├─ SurveySummaryResponse, SurveyQuestionSummaryResponse
│       └─ 추출 요청(format. 공통 기능에 따라 정한다. 결정 15)
└─ repository
    ├─ SurveyMapper                설문과 문항
    ├─ SurveyResponseMapper        응답, 답변, 집계
    └─ dto
        ├─ SurveyEntity, SurveyQuestionEntity, SurveyResponseEntity, SurveyAnswerEntity
        ├─ 목록 조회 결과(설문에 응답 수와 제출 여부를 더한 읽기 전용 객체)
        ├─ 집계 조회 결과(문항 ID, 값, 건수), 서술 응답 조회 결과(문항 ID, 본문)
        └─ SurveyQuestionType(위치는 결정 17)
resources/mapper/survey/SurveyMapper.xml, SurveyResponseMapper.xml
resources/messages/survey.properties, survey_en.properties
```

- 두지 않는 것: 검색 요청 DTO, 조회 조건 객체(`{Entity}QueryCriteria`), 정렬 enum. 목록 API에 검색 조건, 페이지, 정렬이 없기 때문이다(6.3절).
- 조회 결과 객체는 테이블 엔티티를 상속하지 않고 필요한 필드만 두며 이름에 `Entity`를 붙인다(CLAUDE.md "조회와 매퍼", `PublishedNoticeEntity`가 선례이다. NEW notice/repository/dto/PublishedNoticeEntity.java:9-15). 이름의 후보는 `SurveyListEntity`, `SurveyAnswerCountEntity`, `SurveyTextAnswerEntity`이다.
- 엔티티는 공지와 같은 모양으로 쓴다. `@Getter @Setter`, `id = UuidV7.next()`, `createdAt = Instant.now()`, `updatedAt = Instant.now()`, `required = false`이다(NEW notice/repository/dto/NoticeEntity.java:12-53).
- 설문 기간의 판단은 엔티티의 상태를 묻는 메서드로 둘 수 있다(예: `SurveyEntity.isOpen(Instant now)`). 공지의 `isDraft()`가 같은 종류이고 JSON에 포함되지 않도록 `@JsonIgnore`를 붙였다(NEW notice/repository/dto/NoticeEntity.java:55-60). 경계(`OPEN_AT`과 같은 시각은 가능, `CLOSE_AT`과 같은 시각은 불가)를 스프링 없이 확인할 수 있다.

### 8.2 Service의 분할

- 제안: 리소스(권한의 리소스와 같다)를 기준으로 둘로 나눈다. CLAUDE.md의 "Service는 API의 묶음에 맞춰 나눈다"에 해당한다.

| Service | API | 주입받는 것 |
|---|---|---|
| `SurveyService` | 4장 ⑭ ⑮, 5장 ⑫ ⑬ ⑭ | `SurveyMapper`, `SurveyResponseMapper`(응답 유무와 응답 수), `SurveyAccessChecker` |
| `SurveyResponseService` | 4장 ⑯, 5장 ⑮ ㉟ | `SurveyResponseMapper`, `SurveyMapper`(설문과 문항의 조회), `SurveyAccessChecker`, 수강의 Service(7.1절 4번), 재검사를 시작하는 수단(결정 16) |

- 같은 모듈의 Service는 서로 주입하지 않는다(CLAUDE.md "보조 클래스"의 목록에 없다). 그래서 두 Service가 상대의 매퍼를 직접 주입받는다. 주입받는 매퍼가 둘이므로 필드 이름은 `mapper`가 아니라 구분되게 쓴다(`surveyMapper`, `responseMapper`).
- 문항 목록(4장 ⑮)은 권한이 `survey:read`이고 설문의 하위 구성이라 `SurveyService`에 둔다.
- 대안: v2처럼 `SurveyService` 하나에 모두 둔다. 공개 메서드가 8개(다른 모듈이 부르는 것을 더하면 10개)이고 `NoticeService`도 8개이다. 이 경우 응답 쪽 메서드의 이름에 대상을 적는다(`createResponse`, `getResponseSummary`, `exportResponseSummary`). 결정 5.
- 재검사의 시작을 이벤트로 한다면 Service가 이벤트 발행기를 주입받게 되는데, 이것도 CLAUDE.md의 주입 목록에 없다(결정 16).

### 8.3 Service의 공개 메서드

| Service | 메서드 | API | 권한 | 반환 | v2의 메서드 |
|---|---|---|---|---|---|
| `SurveyService` | `search(@NotNull UUID classId)` | 4장 ⑭ | `survey:read` | `List<SurveyResponse>` | `list` |
| | `searchQuestions(@NotNull UUID surveyId)` | 4장 ⑮ | `survey:read` | `List<SurveyQuestionResponse>` | `questions` |
| | `create(@NotNull UUID classId, @Valid SurveyCreateRequest request)` | 5장 ⑫ | `survey:create` | 등록의 응답(`surveyId`) | `create` |
| | `update(@NotNull UUID surveyId, @Valid SurveyUpdateRequest request)` | 5장 ⑬ | `survey:update` | `SurveyResponse`(`questions` 포함) | `update` |
| | `delete(@NotNull UUID surveyId)` | 5장 ⑭ | `survey:delete` | `void` | `delete` |
| `SurveyResponseService` | `create(@NotNull UUID surveyId, @Valid SurveyResponseCreateRequest request)` | 4장 ⑯ | `survey_response:create` | 제출의 응답(`surveyResponseId`, `submittedAt`) | `respond` |
| | `getSummary(@NotNull UUID surveyId)` | 5장 ⑮ | `survey_response:read` | `SurveySummaryResponse` | `summary` |
| | `exportSummary(@NotNull UUID surveyId, @Valid 추출 요청)` | 5장 ㉟ | `survey_response:export` | 결정 15 | `export` |

다른 모듈이 부르는 메서드는 구조의 결정(결정 16, 18)에 따라 위치와 모양이 정해진다.

| 용도 | 모양의 후보 | v2 |
|---|---|---|
| 차수 개설 때의 복제 | `SurveyService`의 공개 메서드(차수 ID, 기간의 기본값, 과정 설문을 받아 건수를 반환) 또는 차수 개설 이벤트의 핸들러 | `SurveyCurriculumCopier.copyFromCourse` |
| 수료 조건 ④ | 판단을 묻는 메서드(예: `hasAnsweredAllRequired(@NotNull UUID classId, @NotNull UUID enrollmentId)`가 boolean을 반환). CLAUDE.md는 "판단만 필요하면 … 판단을 묻는 메서드를 쓴다"라고 정했다 | `SurveyCompletionCondition.progress`(건수 둘을 반환) |
| 수강 응답의 `surveyDone`, `surveyTotal` | 수강 조회 SQL의 서브쿼리(표시용 값) 또는 건수를 반환하는 메서드 | `CompletionService.stats` |

- 목록에는 `search`, 단건에는 `get`을 쓰는 규칙에 따라 ⑭는 검색 조건이 없어도 `search`로 적었다. 주 대상이 아닌 것만 이름에 적는다(`searchQuestions`. 공지의 `searchHistories`와 같다).
- Controller의 메서드 이름은 Service와 같게 한다(CLAUDE.md "조회와 매퍼").
- 공개 메서드끼리 부르지 않으므로 `getSummary`와 `exportSummary`가 함께 쓰는 집계는 private 메서드로 뺀다(v2의 `summarize`와 같다. :226).

### 8.4 본문의 흐름

공지의 단계 주석(`//1. 조회 및 접근 제어`, `//2. 요청 검증`, `//3. 수정`, `//4. 응답 생성 및 반환`. NEW notice/service/NoticeService.java:126-152)에 맞춘 흐름이다.

| 메서드 | 흐름 |
|---|---|
| `SurveyService.search` | 접근 제어(차수 기준. 아니면 차수를 찾을 수 없다는 404) → 목록 조회(응답 수와 제출 여부를 함께 읽는다) → 응답 |
| `searchQuestions` | 설문 조회(없으면 404) → `canRead`(아니면 같은 404) → 문항 조회 → 응답 |
| `create` | 접근 제어(`canCreate`. 아니면 404) → 요청 검증(정렬 순서의 중복, `CHOICE` 문항의 선택지) → 설문 저장, 문항 저장 → 응답 |
| `update` | 설문 조회와 `canWrite` → 요청 검증(등록과 같다) → 응답 유무 확인. 응답이 있으면 문항 비교(다르면 `COMMON_INVALID_STATE`), 없으면 문항 삭제와 등록 → 설문 저장 → 응답 |
| `delete` | 설문 조회와 `canWrite` → 응답이 있으면 `COMMON_INVALID_STATE` → 문항 삭제, 설문 삭제 |
| `SurveyResponseService.create` | 수강 건이 본인의 것인가(아니면 404) → 설문 조회, 수강 건의 차수의 설문인가(아니면 404) → 수강 상태, 설문 기간, 이미 제출했는가 → 답변 검증 → 응답과 답변 저장 → 필수 설문이면 재검사의 시작 → 응답 |
| `getSummary` | 설문 조회와 접근 판단 → 응답 수, 문항, 값별 건수, 서술 응답 조회 → 평균 계산과 응답 |
| `exportSummary` | 설문 조회와 접근 판단 → 집계 → 파일 |

- 단건 조회는 `findSurveyOrThrow(surveyId)`로 뺀다(공지의 `findNoticeOrThrow`. NEW notice/service/NoticeService.java:247-253). 두 Service에 같은 private 메서드가 생긴다.
- 변환은 Service의 private 메서드 `toResponse`, `toQuestionResponse`가 하고 값만 옮긴다. v2처럼 변환 안에서 조회하지 않는다(5.3절 26번). CLAUDE.md는 `private static`이라고 적었는데 `NoticeService.toResponse`는 `static`이 아니고(NEW notice/service/NoticeService.java:255) `PublishedNoticeService.toResponse`는 `static`이다(NEW notice/service/PublishedNoticeService.java:99).
- 제목은 앞뒤 공백을 제거해 저장한다(v2 :144, 166. 공지도 같다. NEW notice/service/NoticeService.java:112).
- 문항 비교, 답변 검증, 집계 계산은 DB와 무관한 로직이다. Service의 private 메서드로 두면 Service 테스트로, static 보조 클래스로 빼면 순수 단위 테스트로 확인한다. 어느 쪽이든 규칙에 어긋나지 않는다.

### 8.5 SurveyAccessChecker

`@Component`이고 `ClassService`를 주입받는다. 본인 범위를 수강의 Service에 묻는다면 그것도 주입받는다(결정 1).

| 메서드 | 판단 | 쓰는 곳 |
|---|---|---|
| `isSurveyManager()` | `SURVEY_MANAGER`를 보유하는가 | 아래 판단의 첫 단계 |
| `canRead(SurveyEntity survey)` | 전체, 설문의 차수의 운영자, 그 차수를 학습 중인 본인 | 4장 ⑮ |
| `canWrite(SurveyEntity survey)` | 전체, 설문의 차수의 운영자 | 5장 ⑬ ⑭ |
| `canCreate(UUID classId)` | 전체, 그 차수의 운영자 | 5장 ⑫ |
| 차수를 기준으로 한 조회 판단(이름 미정. 예: `canSearch(UUID classId)`) | `canRead`와 같은 판단을 차수 ID로 한다 | 4장 ⑭ |
| 집계의 판단(이름 미정) | `canWrite`와 같다 | 5장 ⑮ ㉟ |

- 공지와 달리 읽을 수 있는 범위(본인 포함)와 수정할 수 있는 범위(본인 제외)가 다르다. CLAUDE.md가 `canRead`와 `canWrite`를 나눈 이유에 해당하는 경우이다.
- 집계는 조회이지만 범위가 "담당, 전체"이다(SYS 313, 333). `canRead`를 쓰면 학습자에게 집계가 조회되므로 안 되고, `canWrite`를 쓰면 판단은 맞지만 이름이 조회와 맞지 않는다. 같은 판단을 다른 이름(`canReadSummary` 등)으로 두는 선택지가 있다(결정 4).
- ⑭는 대상(설문)이 아니라 차수가 기준이다. `canCreate(classId)`가 작성할 곳으로 묻는 것처럼 차수 ID를 받는다.
- 응답 제출의 접근 판단(수강 건이 본인의 것인가)은 대상이 수강 건이므로 `SurveyAccessChecker`가 아니라 수강 모듈에 묻는다. 설문이 그 수강 건의 차수의 설문인지는 Service의 본문에서 두 값을 비교한다.
- 판단 메서드는 boolean만 반환하고 404는 Service의 본문이 던진다.

### 8.6 SurveyExceptions, 오류 코드, 메시지

| 메서드(제안) | 응답 | 쓰는 곳 |
|---|---|---|
| `notFound(UUID surveyId)` | 404 `COMMON_NOT_FOUND`, `details.surveyId` | 설문이 없거나 범위 밖(4장 ⑮ ⑯, 5장 ⑬ ⑭ ⑮ ㉟) |
| `classNotFound(UUID classId)` | 404, `details.classId` | 4장 ⑭, 5장 ⑫의 범위 밖 |
| `enrollmentNotFound(UUID enrollmentId)` | 404, `details.enrollmentId` | 4장 ⑯에서 수강 건이 없거나 본인의 것이 아님(수강 모듈이 생성할 수도 있다. 결정 9) |
| `notOpen(...)` | 400 `SURVEY_NOT_OPEN` | 4장 ⑯ |
| `alreadySubmitted(...)` | 400 `SURVEY_ALREADY_SUBMITTED` | 4장 ⑯ |
| 응답이 있는 설문의 문항 변경, 삭제 | 400 `COMMON_INVALID_STATE` | 5장 ⑬ ⑭(결정 10) |
| 본문 검증의 위반(정렬 순서의 중복, 선택지, 답변) | 400 `COMMON_VALIDATION_FAILED`와 `errors[]` | 5장 ⑫ ⑬, 4장 ⑯(결정 8) |
| 수강 상태가 `ENROLLED`가 아님 | 400 `ENROLLMENT_NOT_ENROLLED` | 4장 ⑯(결정 9) |

- `SurveyErrorCode`는 `SURVEY_NOT_OPEN`, `SURVEY_ALREADY_SUBMITTED` 둘이다(API 90~91). 명세의 `details`는 둘 다 `-`이다. HTTP 상태는 기본 400이다(NEW common/error/ErrorCode.java의 Javadoc, `ApiException(ErrorCode)`).
- 메시지: `messages/survey.properties`와 `survey_en.properties`에 `error.SURVEY_NOT_OPEN`, `error.SURVEY_ALREADY_SUBMITTED`를 둔다. v2의 문구는 "설문 기간이 아닙니다."(V2 common/ErrorCode.java:11)와 과제와 함께 쓰던 "이미 제출했습니다."(:15)이다.
- `application.yml`의 `spring.messages.basename`(6행. 지금은 `messages/common,messages/notice`)에 `messages/survey`를 추가해야 한다.
- 권한 상수: 공지는 모듈의 상수 클래스 하나에 다른 리소스의 권한(`notice_read:create`)을 `MARK_READ`로 함께 두었다(NEW notice/common/NoticePermissions.java:18-19). ORCHESTRATION.md의 잠정 방향은 리소스별 클래스이다. 결정 5.

### 8.7 매퍼

`SurveyMapper`(`mapper/survey/SurveyMapper.xml`)

| 메서드 | SQL | 쓰는 곳 |
|---|---|---|
| `int insert(SurveyEntity survey)` | 모든 컬럼을 저장한다 | 등록, 복제 |
| `int update(SurveyEntity survey)` | `TITLE`, `REQUIRED`, `OPEN_AT`, `CLOSE_AT`, `UPDATED_AT`을 저장한다 | 수정 |
| `int delete(UUID id)` | | 삭제 |
| `SurveyEntity selectById(UUID id)` | | 단건 조회 |
| `List<목록 조회 결과> selectListByClassId(...)` | 설문에 응답 수(서브쿼리)와 제출 여부(`EXISTS`)를 더한다. `ORDER BY S.OPEN_AT, S.ID` | 4장 ⑭ |
| `int insertQuestion(SurveyQuestionEntity question)` | | 등록, 수정, 복제 |
| `int deleteQuestionsBySurveyId(UUID surveyId)` | | 수정, 삭제 |
| `List<SurveyQuestionEntity> selectQuestionsBySurveyId(UUID surveyId)` | `ORDER BY SORT_ORDER, ID` | 문항 목록, 수정의 비교, 답변 검증, 집계 |

`SurveyResponseMapper`(`mapper/survey/SurveyResponseMapper.xml`)

| 메서드 | SQL | 쓰는 곳 |
|---|---|---|
| `int insert(SurveyResponseEntity response)` | `ON CONFLICT DO NOTHING`을 붙일지는 결정 11 | 제출 |
| `int insertAnswer(SurveyAnswerEntity answer)` | | 제출 |
| `boolean existsBySurveyId(UUID surveyId)` | `SELECT EXISTS (...)` | 수정, 삭제의 응답 유무 |
| `boolean existsBySurveyIdAndEnrollmentId(UUID surveyId, UUID enrollmentId)` | | 제출의 중복 확인 |
| `long selectCountBySurveyId(UUID surveyId)` | | 집계와 수정 응답의 `responseCount` |
| `List<집계 조회 결과> selectAnswerCounts(UUID surveyId)` | 문항과 값으로 묶은 건수 | 집계 |
| `List<서술 응답 조회 결과> selectTextAnswers(...)` | `TEXT` 문항의 본문. 문항마다 100건 | 집계 |

- 수료 조건용 조회(필수 설문 수, 응답한 필수 설문 수)는 결정 18에 따라 추가한다. v2의 SQL은 V2X survey/SurveyMapper.xml:60-68이다.
- 이름의 `exists~`는 `ClassMapper.existsStaff`의 선례를 따랐다(NEWX classes/ClassMapper.xml:6). CLAUDE.md의 동사 목록(`select~`, `insert~`, `update~`, `delete~`)에는 없다.
- 매퍼의 메서드는 SQL 하나와 일대일이고 default 메서드를 두지 않는다. 문항 여러 개의 저장은 Service가 반복해 호출한다(v2 :304-314).
- 집계 SQL의 모양(4.7절 (8)을 따른 예시이다. 실행해 확인하지 않았다)

```sql
SELECT A.QUESTION_ID,
       A.RATING_VALUE,
       A.TEXT_VALUE,
       COUNT(*) AS ANSWER_COUNT
FROM SURVEY_ANSWER A
JOIN SURVEY_QUESTION Q ON Q.ID = A.QUESTION_ID
WHERE Q.SURVEY_ID = #{surveyId}
  AND Q.TYPE IN ('RATING', 'CHOICE')
GROUP BY A.QUESTION_ID, A.RATING_VALUE, A.TEXT_VALUE
```

- 미확인: `TEXT_VALUE`는 `TEXT` 타입이다(DDL 477). H2에서 이 타입의 컬럼으로 `GROUP BY`가 되는지 실행해 확인하지 못했다. 안 되면 `CHOICE` 문항의 답변 값만 읽어 자바에서 센다.

### 8.8 요청 DTO와 Controller

요청 DTO(v2의 검증을 NEW의 규칙으로 옮긴 것)

| 클래스 | 필드와 검증 |
|---|---|
| `SurveyCreateRequest`, `SurveyUpdateRequest` | 클래스에 `@Data @NoArgsConstructor @Ordered(first = "openAt", second = "closeAt", strict = true)`. `@NotBlank @Size(max = 200) String title`, `boolean required`, `@NotNull Instant openAt`, `@NotNull Instant closeAt`, `@NotNull @Size(min = 1, max = 50) List<@NotNull @Valid SurveyQuestionRequest> questions` |
| `SurveyQuestionRequest` | `@NotNull SurveyQuestionType type`, `@NotBlank @Size(max = 500) String question`, `List<String> choices`, `@NotNull @Min(1) Integer sortOrder` |
| `SurveyResponseCreateRequest` | `@NotNull UUID enrollmentId`, `answers`(필수, 1개 이상) `List<@NotNull @Valid SurveyAnswerRequest>` |
| `SurveyAnswerRequest` | `@NotNull UUID surveyQuestionId`, `Integer ratingValue`, `String textValue` |

- `@AllArgsConstructor`를 붙이지 않는다. 선택 불리언은 기본형이다.
- 등록과 수정의 필드가 같다(API 1302). 공지처럼 클래스를 둘로 둔다(`NoticeCreateRequest`, `NoticeUpdateRequest`).
- 목록 안의 객체를 `@Valid`로 검증하는 요청 DTO는 NEW에 선례가 없다. Service의 메서드 검증에서 동작하는지와 위반의 필드 경로(`questions[0].question`)를 Service 테스트로 먼저 확인한다(미확인).
- 올바르지 않은 열거형 값(`type`)과 UUID 형식은 본문을 읽는 단계에서 400이 된다. 필드는 `body`, 사유 코드는 `COMMON_BODY_UNREADABLE`이다(NEW common/web/GlobalExceptionHandler.java:171-174).

Controller의 분할(결정 6)

| 선택지 | 내용 | 규칙과의 관계 |
|---|---|---|
| (가) `SurveyController` 하나 | v2와 같다. 한 Controller가 두 Service를 부른다(선례: `NoticeController`가 `publishedNoticeService.markRead`를 부른다. NEW notice/rest/NoticeController.java:51-52) | 두 Service의 `create`가 한 클래스에 모여 "Controller와 Service의 메서드 이름은 같게 한다"를 지킬 수 없다 |
| (나) 리소스 기준으로 둘 | `SurveyController`(설문, 문항 5개), `SurveyResponseController`(응답 3개). Service와 일대일이다 | "Controller는 경로를 따른다"와 어긋난다. `/surveys/{surveyId}/survey-responses`는 경로가 `/surveys` 아래이다 |
| (다) 경로의 첫 마디 기준 | `/classes/{classId}/surveys`(2개)는 별도 Controller, `/surveys/**`(6개)는 `SurveyController` | 경로는 따르지만 `/classes` 아래의 설문 API를 어느 모듈의 어느 클래스에 둘지 정해야 한다 |

과제와 시험도 경로의 모양이 같으므로 함께 정한다(`dossier-learning-a.md` 10절 24번, `dossier-learning-b.md` 8.3절, `dossier-classes.md` 10절 34번).

API 문서: `OpenApiConfig`에 태그 상수와 설명을 추가하고(NEW common/web/OpenApiConfig.java:34-52, 61-63) 설명문의 접두어 목록(:24)에 `SURVEY_`를 추가한다. 태그를 추가하면 `NoticeApiDocsTest`의 태그 목록 단언(NEW의 `src/test/java/com/example/lms/notice/rest/NoticeApiDocsTest.java` 111행)이 실패하므로 함께 수정해야 한다.

### 8.9 규칙을 그대로 적용하기 어려운 곳과 선택지

**(1) 등록의 범위 밖 응답.** CLAUDE.md의 "작성할 수 없으면 … 같은 403이다"는 공지의 규칙이다. 설문은 404이다(6.2절). `canCreate(classId)`의 모양은 그대로 쓰고 예외만 차수를 찾을 수 없다는 404로 던진다.

**(2) 설문 관리자와 없는 차수**(결정 3). 설문 관리자는 `canCreate`, 차수 기준의 조회 판단이 차수를 확인하지 않고 true이다. 그래서 없는 차수의 ID로 요청하면 목록은 빈 배열 200, 등록은 외래키 위반으로 400(`COMMON_CONSTRAINT_VIOLATION`)이 된다. 공지도 같은 상태이다(CLAUDE.md "아직 구현하지 않은 것"의 마지막 항목).

| 선택지 | 내용 |
|---|---|
| (가) 그대로 둔다 | 공지와 같다. 명세의 404(API 97)와 다르다 |
| (나) 차수의 Service에 존재를 묻는다 | 그 메서드의 권한이 문제이다. `class:read`를 요구하면 설문 관리자는 403이 된다 |
| (다) 설문의 SQL이 `CLASS`를 읽어 확인한다 | 판단을 SQL로 하는 방식이다(6.5절 (나)) |

**(3) 본문에서 하는 조건부 검증**(결정 8). 클래스에 붙이는 검증 애너테이션은 `@Ordered` 하나만 쓰므로(CLAUDE.md "검증") 유형에 따라 달라지는 검증은 본문에서 한다. `ApiException.validation`은 위반 하나만 담는다(NEW common/error/ApiException.java:98-107). v2도 첫 위반에서 멈춘다.

| 위반 | 필드(제안) | 사유 코드의 후보 | 문제 |
|---|---|---|---|
| 정렬 순서의 중복 | `questions[i].sortOrder` | 일치하는 코드가 없다 | `COMMON_CONSTRAINT_VIOLATION`은 DB 제약 위반과 구분되지 않는다. 코드를 추가하면 API 정의서 1.3의 표(API 99~110)도 수정해야 한다 |
| `CHOICE`인데 `choices` 누락 | `questions[i].choices` | `COMMON_REQUIRED` | - |
| 선택지 개수(2~10) | `questions[i].choices` | `COMMON_SIZE` | 메시지가 "{max}자 이하여야 합니다."라서 개수에 맞지 않는다 |
| 선택지 항목(1~500자) | `questions[i].choices[j]` | `COMMON_NOT_BLANK`, `COMMON_SIZE` | `List<@NotBlank @Size(max = 500) String>`으로 애너테이션 검증도 가능하다. 그러면 `CHOICE`가 아닌 문항의 `choices`도 검사된다 |
| 설문에 없는 문항 ID | `answers[i].surveyQuestionId` | 일치하는 코드가 없다 | 명세는 400이다(API 1109) |
| 같은 문항에 두 번 응답 | `answers[i].surveyQuestionId` | 일치하는 코드가 없다 | - |
| 문항 누락 | `answers` | `COMMON_REQUIRED` | 어느 문항이 누락되었는지 표현할 자리가 없다 |
| 평점 누락, 범위 | `answers[i].ratingValue` | `COMMON_REQUIRED`, `COMMON_MIN`, `COMMON_MAX` | 메시지의 `{value}`를 채워야 한다(`validation(field, value, reason, params)`) |
| 선택값 누락, 선택지에 없는 값 | `answers[i].textValue` | `COMMON_REQUIRED`, 일치하는 코드가 없다 | - |
| 서술 답변 누락, 2,000자 초과 | `answers[i].textValue` | `COMMON_NOT_BLANK`, `COMMON_SIZE` | 메시지의 `{max}`를 채워야 한다 |

- 목록의 개수: `questions`의 `@Size(min = 1, max = 50)`은 사유 코드가 `COMMON_SIZE`이고 메시지가 "50자 이하여야 합니다."가 된다. `answers`에 v2처럼 `@NotEmpty`를 쓰면 사유 코드 `COMMON_NOT_EMPTY`가 `CommonErrorCode`에 없어 Bean Validation의 기본 문장이 그대로 응답에 포함된다(NEW common/web/GlobalExceptionHandler.java:136-143).
- 과제, 시험, 과정 개발의 문항 검증도 같은 문제를 가진다(`dossier-learning-b.md` 8.6절 5번, `dossier-development.md`). 사유 코드는 한 번에 정한다.

**(4) `COMMON_INVALID_STATE`의 메시지**(결정 10). 4.3절 (7).

**(5) 다른 영역의 오류 코드**(결정 9). 7.1절 4번의 설명.

**(6) 응답 DTO의 이름**(결정 7)

- 설문의 응답 DTO가 `SurveyResponse`이고(API 1082) 설문 응답(`SURVEY_RESPONSE`)을 제출한 결과의 DTO는 규칙(`{Entity}Response`)대로 지으면 `SurveyResponseResponse`가 된다. v2는 `SurveyResponseCreateResponse`이다(V2 survey/service/dto/SurveyResponseCreateResponse.java:14).
- 등록의 응답은 `surveyId` 하나이다(API 1294). v2는 `SurveyCreateResponse`이다. 공지는 작성의 응답으로 `NoticeResponse` 전체를 반환하지만(NEW notice/service/NoticeService.java:93-106) 설문의 명세는 ID만이다.
- 수정의 응답은 `SurveyResponse`에 `questions`를 더한 것이다(API 1306~1307). 한 클래스에 `questions`를 두면 목록에서는 `null`로 응답된다(API 13). v2는 목록에서 필드를 뺐다. 수정 응답용 클래스를 따로 두는 선택지도 있다.

**(7) 배열 응답**(결정 21). ⑭ ⑮의 응답은 배열이다(API 1082, 1090). "목록 응답은 `PageResponse<T>`"(CLAUDE.md)와 다르지만 명세가 배열로 정했고 페이지 파라미터가 없다.

**(8) 동시 요청**(결정 11). 4.11절.

**(9) 집계의 조회.** 서술 응답은 문항마다 100건으로 제한해야 한다. SQL 하나로 하려면 윈도 함수(`ROW_NUMBER() OVER (PARTITION BY A.QUESTION_ID ORDER BY ...)`)가 필요하고, 아니면 `TEXT` 문항마다 `LIMIT 100`으로 조회한다(문항이 최대 50개이므로 최대 50회). 순서는 결정 14이다.

**(10) 추출**(결정 15). v2는 Service가 `ResponseEntity<byte[]>`를 반환한다(:195). NEW의 Controller는 요청을 넘기고 문서를 적는 일만 하므로 파일 응답(헤더, 형식)을 어디서 생성할지 공통 기능으로 정해야 한다. 6개의 추출 API(㉚~㉟)가 같은 기능을 쓴다(API 1167).

**(11) 다른 모듈이 부르는 메서드와 시스템 처리**(결정 16, 18). 7.3절.

**(12) 범위 밖 파일의 변경.** 설문을 구현하면 다음 파일을 함께 수정하게 된다.

| 파일 | 변경 |
|---|---|
| `application.yml` | `spring.messages.basename`에 `messages/survey` 추가 |
| `OpenApiConfig`, `NoticeApiDocsTest` | 태그와 접두어 추가, 태그 목록 단언의 수정 |
| classes의 Service | 수강 판단 메서드(7.1절 3, 4번), 차수의 존재 확인(2번), 차수 개설에서 복제를 시작하는 코드 |
| completion(또는 classes) | 재검사의 시작을 받는 쪽, 수료 조건 ④의 호출 |
| course의 Service | 과정 설문과 문항을 반환하는 메서드(7.1절 6번) |
| security | 시스템 주체(7.1절 9번) |
| `JsonUtil` 또는 다른 변환 수단 | 선택지 JSON을 목록으로 읽는 기능(결정 17) |
| `CommonErrorCode`, `messages/common*.properties` | 사유 코드를 추가한다면(결정 8) |
| `build.gradle` | xlsx를 지원한다면(결정 15) |
| API 정의서 | 오류 코드, 사유 코드, 응답 필드를 추가하거나 변경한다면 함께 수정해야 한다(CLAUDE.md "개요"). DOCS는 에이전트가 수정하지 않으므로 보고 대상이다 |

### 8.10 테스트 구성

| 묶음 | 클래스 | 확인하는 것 |
|---|---|---|
| E2E | `SurveyE2ETest`(`com.example.lms.survey`) | 운영자가 설문을 등록하고, 학습자가 목록과 문항을 조회해 응답을 제출하고, 운영자가 집계를 조회하는 주 정상 시나리오. 차수, 담당자, 수강 건은 SQL로 직접 넣는다 |
| 매퍼 | `SurveyMapperTest`, `SurveyResponseMapperTest`(`@MybatisTest`) | 목록의 응답 수와 제출 여부, 정렬, 수정이 저장하는 컬럼, 값별 건수, 서술 응답 100건, 매퍼마다 모든 필드를 확인하는 테스트 하나 |
| Service | `SurveyServiceTest`, `SurveyResponseServiceTest` | 유스케이스마다 `@Nested`. `@SpringJUnitConfig({ServiceTestConfig.class, 대상 Service, SurveyAccessChecker.class})`, 매퍼와 다른 모듈의 Service는 `@MockitoBean`, `SurveyAccessChecker`는 실제 클래스. 403, 400, 404, 업무 규칙을 한 클래스에서 확인한다 |
| 순수 단위 | 문항 비교, 답변 검증, 집계 계산을 static 클래스로 뺀다면 그 테스트. 설문 기간의 경계 | 스프링과 목이 없다 |
| 공통 동작 | `SurveyErrorResponseTest`, `SurveyApiDocsTest`(공지와 같은 모양) | 오류 응답의 형식과 API 문서. Service를 `@MockitoBean`으로 대체하고 MockMvc로 확인한다 |

- Service 테스트는 ID가 null일 때의 입력 오류를 기능마다 확인한다(공지의 `공지_ID가_null이면_입력_오류를_반환한다`와 같다).
- 현재 사용자는 `SecurityContextHolder`에 넣고 끝난 뒤에 제거한다. 전체 컨텍스트를 띄우는 테스트는 클래스마다 다른 H2 DB 이름을 쓴다(CLAUDE.md "명령").
- 설문 기간은 `Instant.now()`를 기준으로 한 `openAt`, `closeAt`으로 설문을 준비해 확인한다(4.1절).

## 9. 기능 목록(테스트 대상)

- 아래 블록은 NOTES의 `test_table.py`가 읽는 형식이다(`#유스케이스|REST API|표 이름`, `=묶음`, `>구분|기능`, `실제 테스트하는 내용|확인하는 경우|테스트`). 테스트가 아직 없으므로 마지막 칸은 비웠다. 구현한 뒤 테스트 이름을 채운다.
- 표 이름은 `Survey`(설문과 문항)와 `Survey Response`(응답 제출과 집계)로 나누었다. 8.2절의 Service 분할과 같다.
- "결정 N"이 적힌 줄은 10절의 결정에 따라 내용이 달라진다. `//`로 시작하는 줄은 형식상 무시되는 메모이다.
- 인증되지 않은 요청의 401, 형식이 올바르지 않은 ID와 본문, 일시의 형식은 공지의 표에 있는 공통 항목(`testlist-00-notice.txt`의 "공통")이 이미 확인하므로 적지 않았다.
- 트랜잭션의 롤백, 요청 DTO의 기본값 같은 스프링과 Jackson의 기본 동작은 테스트 대상이 아니다(CLAUDE.md "테스트"). 필수 여부가 누락된 경우는 공지의 표가 같은 종류(고정과 팝업 여부)를 E2E로 확인하고 있어 대안으로 적었다.

```text
#UC-L14 설문 목록, 문항 조회|GET /classes/{classId}/surveys|Survey
=차수의 설문 목록을 조회한다
>정상|차수의 설문이 응답 시작 일시의 순서로 조회된다
그 차수의 설문만 조회된다|다른 차수의 설문은 제외된다|
응답 시작 일시가 빠른 설문부터 조회된다|v2의 순서이다. 명세에는 순서가 없다(결정 21)|
설문 기간이 아닌 설문도 조회된다|시작 전의 설문, 종료된 설문|
설문의 내용이 조회된다|제목, 필수 여부, 응답 시작 일시, 응답 종료 일시, 차수 ID|
>정상|설문별로 본인의 제출 여부가 함께 조회된다
응답한 설문은 제출한 상태로, 응답하지 않은 설문은 제출하지 않은 상태로 조회된다|다른 수강생만 응답한 설문은 제출하지 않은 상태로 조회된다|
>정상|설문별로 응답 수가 함께 조회된다
운영자와 설문 관리자에게는 전체 응답 수가 조회된다|응답이 없으면 0이다|
학습자에게 조회되는 응답 수는 결정 13에 따른다|v2는 본인이 제출했으면 1, 아니면 0이다|
>정상|설문이 없는 차수는 빈 목록이다
오류 없이 빈 배열이 조회된다||
=조회 범위에 따라 조회한다
>정상|학습자는 수강 중이거나 수료한 차수의 설문 목록을 조회한다
수강 중인 차수의 설문 목록이 조회된다|수강 상태가 ENROLLED|
수료한 차수의 설문 목록이 조회된다|수강 상태가 COMPLETED|
>대안|운영자는 담당하는 차수의 설문 목록을 조회한다
운영자로 지정된 차수의 설문 목록이 조회된다|운영자가 여러 명인 차수의 운영자 가운데 한 명. 제출 여부는 제출하지 않은 상태이다|
>대안|설문 관리자는 모든 차수의 설문 목록을 조회한다
담당하지도 수강하지도 않는 차수의 설문 목록이 조회된다|차수의 담당 여부를 확인하지 않는다. 제출 여부는 제출하지 않은 상태이다|
=권한이나 조회 범위를 벗어나면 오류를 반환한다
>예외|수강하지도 담당하지도 않는 차수는 찾을 수 없다
학습자가 수강 중이거나 수료한 차수가 아니면 없는 차수와 동일하게 찾을 수 없다(404)|수강 상태가 APPLIED, WAITING, CANCELED, EXPIRED인 차수, 다른 사용자가 수강하는 차수|
운영자가 담당하지 않는 차수는 없는 차수와 동일하게 찾을 수 없다(404)|다른 운영자가 담당하는 차수, 강사로만 지정된 차수|
찾으려던 차수 ID를 응답에 포함한다|없는 차수와 범위 밖의 차수의 응답이 같다|
// 설문 관리자가 없는 차수의 ID로 요청한 경우의 응답은 결정 3에 따른다
>예외|조회 권한이 없으면 오류를 반환한다
조회 권한이 없으면 오류를 반환한다(403)|필요한 권한(survey:read)을 응답에 포함한다|
>예외|차수 ID가 누락된 경우 오류를 반환한다
차수 ID가 null이면 오류를 반환한다(400)|다른 모듈이 Service를 직접 호출하는 경우|
#UC-L14 설문 목록, 문항 조회|GET /surveys/{surveyId}/survey-questions|Survey
=설문의 문항을 조회한다
>정상|문항이 정렬 순서대로 조회된다
문항이 정렬 순서의 오름차순으로 조회된다|등록한 순서와 무관하다|
문항의 내용이 조회된다|유형, 문항, 선택지, 정렬 순서, 설문 ID|
선택 문항의 선택지는 등록한 순서대로 조회된다|평점 문항과 서술 문항에는 선택지가 없다|
>정상|설문 기간이 아닌 설문의 문항도 조회된다
시작 전이거나 종료된 설문의 문항이 조회된다||
>대안|운영자와 설문 관리자가 문항을 조회한다
운영자는 담당하는 차수의 설문 문항을 조회한다||
설문 관리자는 모든 설문의 문항을 조회한다||
=권한이나 조회 범위를 벗어나면 오류를 반환한다
>예외|없거나 조회할 수 없는 설문은 찾을 수 없다
조회할 수 없는 설문은 없는 설문과 동일하게 찾을 수 없다(404)|수강하지 않는 차수의 설문, 담당하지 않는 차수의 설문. 찾으려던 설문 ID를 응답에 포함한다|
>예외|조회 권한이 없으면 오류를 반환한다
조회 권한이 없으면 오류를 반환한다(403)|필요한 권한(survey:read)을 응답에 포함한다|
>예외|설문 ID가 누락된 경우 오류를 반환한다
설문 ID가 null이면 오류를 반환한다(400)||
#UC-L15 설문 응답 제출|POST /surveys/{surveyId}/survey-responses|Survey Response
=설문에 응답한다
>정상|모든 문항에 답하면 응답이 저장된다
응답 한 건과 문항마다 답변 한 건이 저장된다|평점, 선택, 서술 문항이 있는 설문|
응답 ID와 제출 일시가 반환된다(201)||
평점 문항은 평점만, 선택 문항과 서술 문항은 본문만 저장된다|유형에 해당하지 않는 값은 저장하지 않는다(결정 22)|
답변의 순서가 문항의 순서와 달라도 저장된다||
>정상|응답한 설문은 목록에서 제출한 상태로 조회된다
제출한 뒤 설문 목록의 제출 여부가 변경된다|E2E의 흐름으로 확인한다|
>정상|필수 설문에 응답하면 수료 조건을 재검사한다
필수 설문에 응답하면 수료 조건의 재검사를 시작한다|나머지 수료 조건을 모두 채운 수강 건은 수료 상태가 된다|
필수가 아닌 설문에 응답하면 재검사를 시작하지 않는다||
재검사는 응답한 학습자의 권한과 무관하게 동작한다|학습자에게 없는 권한 때문에 오류를 반환하지 않는다(결정 16)|
>대안|응답 시작 일시와 같은 시각에는 응답할 수 있다
응답 시작 일시부터 응답 종료 일시 직전까지 응답할 수 있다|응답 종료 일시와 같은 시각에는 응답할 수 없다|
>대안|다시 수강한 차수의 설문에는 새 수강 건으로 응답할 수 있다
응답 여부는 수강 건마다 따로 확인한다|예전 수강 건으로 응답한 설문에 새 수강 건으로 응답한다|
=응답할 수 없는 상태이면 오류를 반환한다
>예외|설문 기간이 아니면 응답할 수 없다
응답 시작 전이면 오류를 반환한다(400)|SURVEY_NOT_OPEN|
응답 종료 일시가 지났으면 오류를 반환한다(400)|SURVEY_NOT_OPEN. 응답 종료 일시와 같은 시각도 해당한다|
>예외|이미 응답한 설문에는 다시 응답할 수 없다
같은 수강 건으로 다시 제출하면 오류를 반환한다(400)|SURVEY_ALREADY_SUBMITTED. 응답한 뒤에도 수강 상태가 ENROLLED인 수강 건으로 확인한다. 먼저 저장된 응답은 그대로이다|
동시에 두 번 제출해도 응답은 하나만 저장된다|뒤의 요청에 반환하는 오류는 결정 11에 따른다|
>예외|수강 중이 아닌 수강 건으로는 응답할 수 없다
수강 상태가 ENROLLED가 아니면 오류를 반환한다(400)|ENROLLMENT_NOT_ENROLLED. 수강 상태가 COMPLETED, APPLIED, WAITING, CANCELED, EXPIRED인 수강 건|
=답변이 올바르지 않으면 오류를 반환한다
>예외|모든 문항에 답하지 않으면 오류를 반환한다
답하지 않은 문항이 있으면 오류를 반환한다(400)|문항 3개 가운데 2개만 답한 경우|
답변 목록이 누락되었거나 비어 있으면 오류를 반환한다(400)||
>예외|설문에 없는 문항에 답하면 오류를 반환한다
다른 설문의 문항이면 오류를 반환한다(400)||
같은 문항에 두 번 답하면 오류를 반환한다(400)||
문항 ID가 누락된 경우 오류를 반환한다(400)||
>예외|평점이 1~5를 벗어나면 오류를 반환한다
평점 문항의 평점이 누락되었거나 범위 밖이면 오류를 반환한다(400)|누락, 0, 6|
>예외|선택지에 없는 값을 선택하면 오류를 반환한다
선택 문항의 값이 누락되었거나 선택지에 없으면 오류를 반환한다(400)|누락, 선택지에 없는 값|
>예외|서술 답변이 비어 있거나 2,000자를 초과하면 오류를 반환한다
서술 문항의 답변이 누락되었거나 공백뿐이거나 2,000자를 초과하면 오류를 반환한다(400)|누락, 공백, 2,001자|
>예외|수강 건 ID나 설문 ID가 누락된 경우 오류를 반환한다
수강 건 ID가 누락된 경우 오류를 반환한다(400)||
설문 ID가 null이면 오류를 반환한다(400)|다른 모듈이 Service를 직접 호출하는 경우|
=권한이나 본인 범위를 벗어나면 오류를 반환한다
>예외|본인의 수강 건이 아니면 찾을 수 없다
다른 학습자의 수강 건은 없는 수강 건과 동일하게 찾을 수 없다(404)|찾으려던 수강 건 ID를 응답에 포함한다|
>예외|수강 건의 차수의 설문이 아니면 찾을 수 없다
다른 차수의 설문은 없는 설문과 동일하게 찾을 수 없다(404)|찾으려던 설문 ID를 응답에 포함한다|
>예외|응답 권한이 없으면 오류를 반환한다
응답 권한이 없으면 오류를 반환한다(403)|필요한 권한(survey_response:create)을 응답에 포함한다. 학습자 역할이 없는 운영자, 설문 관리자|
#UC-M04 설문 등록|POST /classes/{classId}/surveys|Survey
=설문을 등록한다
>정상|설문과 문항이 등록된다
제목, 필수 여부, 응답 기간이 저장된다|제목의 앞뒤 공백은 제거한다|
문항의 유형, 내용, 선택지, 정렬 순서가 저장된다|평점, 선택, 서술 문항. 선택지는 요청한 순서대로 저장된다|
등록한 설문의 ID가 반환된다(201)||
>정상|운영자가 담당하는 차수에 설문을 등록한다
운영자로 지정된 차수에 설문이 등록된다||
>정상|설문 관리자가 담당하지 않는 차수에도 설문을 등록한다
담당하지 않는 차수에 설문이 등록된다|차수의 담당 여부를 확인하지 않는다|
>대안|필수 여부가 누락된 경우 필수가 아닌 설문으로 등록한다
API 요청 시 필수 여부 파라미터가 누락된 경우 false가 된다||
>대안|이미 지난 기간으로도 등록할 수 있다
응답 기간이 현재보다 이전이어도 등록된다|명세에 현재 시각과의 조건이 없다|
>대안|선택 문항이 아닌 문항의 선택지는 저장하지 않는다
평점 문항과 서술 문항에 선택지가 있어도 저장하지 않는다|v2의 동작이다(결정 22)|
=입력이 올바르지 않으면 오류를 반환한다
>예외|필수 항목이 누락되었거나 길이 제한을 초과하면 오류를 반환한다
제목, 응답 시작 일시, 응답 종료 일시, 문항이 누락된 경우 오류를 반환한다(400)|제목이 공백뿐이어도 오류를 반환한다|
제목이 200자를 초과하면 오류를 반환한다(400)|201자|
>예외|응답 종료 일시가 응답 시작 일시와 같거나 빠르면 오류를 반환한다
응답 종료 일시가 응답 시작 일시와 같으면 오류를 반환한다(400)|오류의 필드는 closeAt이다|
>예외|문항 수가 1~50개를 벗어나면 오류를 반환한다
문항이 없거나 50개를 초과하면 오류를 반환한다(400)|0개, 51개|
>예외|문항의 항목이 올바르지 않으면 오류를 반환한다
문항의 유형, 내용, 정렬 순서가 누락된 경우 오류를 반환한다(400)|내용이 공백뿐이어도 오류를 반환한다|
문항의 내용이 500자를 초과하면 오류를 반환한다(400)|501자|
정렬 순서가 1보다 작으면 오류를 반환한다(400)|0|
>예외|정렬 순서가 중복되면 오류를 반환한다
두 문항의 정렬 순서가 같으면 오류를 반환한다(400)|사유 코드는 결정 8에 따른다|
>예외|선택 문항의 선택지가 올바르지 않으면 오류를 반환한다
선택 문항에 선택지가 누락된 경우 오류를 반환한다(400)||
선택지가 2~10개를 벗어나면 오류를 반환한다(400)|1개, 11개|
선택지가 비어 있거나 500자를 초과하면 오류를 반환한다(400)|공백, 501자|
=권한이나 관리 범위를 벗어나면 오류를 반환한다
>예외|운영자가 담당하지 않는 차수는 찾을 수 없다
담당하지 않는 차수에 등록하면 없는 차수와 동일하게 찾을 수 없다(404)|다른 운영자가 담당하는 차수, 강사로만 지정된 차수, 없는 차수. 찾으려던 차수 ID를 응답에 포함한다|
// 설문 관리자가 없는 차수에 등록한 경우의 응답은 결정 3에 따른다
>예외|등록 권한이 없으면 오류를 반환한다
등록 권한이 없으면 오류를 반환한다(403)|필요한 권한(survey:create)을 응답에 포함한다. 학습자, 강사. 입력 오류가 있어도 권한 오류를 먼저 반환한다|
>예외|차수 ID가 누락된 경우 오류를 반환한다
차수 ID가 null이면 오류를 반환한다(400)||
#UC-M05 설문 수정, 삭제|PUT /surveys/{surveyId}|Survey
=설문을 수정한다
>정상|응답이 없는 설문은 문항까지 수정한다
제목, 필수 여부, 응답 기간이 입력한 내용으로 변경된다|차수와 등록 일시는 그대로이다. 다른 설문은 변경되지 않는다|
문항이 요청한 문항으로 교체된다|문항의 추가, 삭제, 내용 변경. 문항 ID의 유지 여부는 결정 12에 따른다|
수정한 설문이 문항과 함께 반환된다|응답 수와 문항 목록이 포함된다|
>정상|운영자와 설문 관리자가 수정한다
운영자는 담당하는 차수의 설문을 수정한다||
설문 관리자는 모든 차수의 설문을 수정한다||
=응답이 있는 설문을 수정한다
>대안|응답이 있어도 문항이 그대로이면 제목, 필수 여부, 기간을 수정한다
문항이 저장된 것과 같으면 제목, 필수 여부, 응답 기간이 변경된다|문항과 문항 ID는 그대로이다|
요청의 문항 순서가 달라도 정렬 순서가 같으면 같은 문항으로 판단한다|v2의 기준이다|
>예외|응답이 있는 설문의 문항은 변경할 수 없다
문항을 추가하거나 삭제하면 오류를 반환한다(400)|COMMON_INVALID_STATE. 설문과 문항이 그대로이다|
문항의 유형, 내용, 정렬 순서를 변경하면 오류를 반환한다(400)|두 문항의 정렬 순서를 서로 교환한 경우도 해당한다|
선택지를 변경하면 오류를 반환한다(400)|선택지의 추가, 삭제, 순서 변경|
=입력이 올바르지 않으면 오류를 반환한다
>예외|등록과 같은 입력 검증을 적용한다
필수 항목의 누락, 길이 초과, 기간의 순서, 문항 수, 정렬 순서의 중복, 선택지에 오류를 반환한다(400)|등록의 예외와 같은 경우|
응답이 있는 설문이어도 입력 오류를 먼저 반환한다|정렬 순서가 중복된 요청|
=권한이나 관리 범위를 벗어나면 오류를 반환한다
>예외|없거나 범위 밖의 설문은 찾을 수 없다
운영자가 담당하지 않는 차수의 설문은 없는 설문과 동일하게 찾을 수 없다(404)|찾으려던 설문 ID를 응답에 포함한다|
>예외|수정 권한이 없으면 오류를 반환한다
수정 권한이 없으면 오류를 반환한다(403)|필요한 권한(survey:update)을 응답에 포함한다|
>예외|설문 ID가 누락된 경우 오류를 반환한다
설문 ID가 null이면 오류를 반환한다(400)||
// 응답이 없는 설문을 두 요청이 동시에 수정하는 경우와 수정 도중에 응답이 제출되는 경우는 결정 11에 따른다
#UC-M05 설문 수정, 삭제|DELETE /surveys/{surveyId}|Survey
=설문을 삭제한다
>정상|응답이 없는 설문을 문항과 함께 삭제한다
설문과 그 설문의 문항이 삭제된다(204)|다른 설문과 문항은 그대로이다|
삭제한 설문은 목록에서 조회되지 않는다||
>정상|운영자와 설문 관리자가 삭제한다
운영자는 담당하는 차수의 설문을 삭제한다||
설문 관리자는 모든 차수의 설문을 삭제한다||
=허용되지 않는 상태이면 오류를 반환한다
>예외|응답이 있는 설문은 삭제할 수 없다
응답이 한 건이라도 있으면 오류를 반환한다(400)|COMMON_INVALID_STATE. 설문과 문항이 그대로이다|
=권한이나 관리 범위를 벗어나면 오류를 반환한다
>예외|없거나 범위 밖의 설문은 찾을 수 없다
운영자가 담당하지 않는 차수의 설문은 없는 설문과 동일하게 찾을 수 없다(404)|이미 삭제한 설문도 같다|
>예외|삭제 권한이 없으면 오류를 반환한다
삭제 권한이 없으면 오류를 반환한다(403)|필요한 권한(survey:delete)을 응답에 포함한다|
>예외|설문 ID가 누락된 경우 오류를 반환한다
설문 ID가 null이면 오류를 반환한다(400)||
#UC-M06 설문 결과 집계 조회|GET /surveys/{surveyId}/survey-responses/summary|Survey Response
=응답 집계를 조회한다
>정상|전체 응답 수와 문항별 집계가 조회된다
전체 응답 수가 조회된다||
문항이 정렬 순서대로 조회된다|문항 ID와 유형|
>정상|평점 문항은 평균과 값별 건수가 조회된다
평균은 소수 첫째 자리까지 조회된다|4와 5의 평균은 4.5이다|
평점 값별 건수가 조회된다|응답이 없는 값을 포함할지는 결정 14에 따른다|
>정상|선택 문항은 선택한 값별 건수가 조회된다
선택한 값별 건수가 조회된다||
>정상|서술 문항은 서술 응답이 최대 100건 조회된다
서술 응답의 본문이 조회된다||
100건을 초과하면 100건만 조회된다|101건. 순서는 결정 14에 따른다|
>정상|운영자와 설문 관리자가 집계를 조회한다
운영자는 담당하는 차수의 설문 집계를 조회한다||
설문 관리자는 모든 설문의 집계를 조회한다||
>대안|응답이 없는 설문은 빈 결과가 조회된다
응답 수가 0이고 문항마다 평균과 건수가 비어 있다|오류를 반환하지 않는다|
=응답자를 알 수 없게 집계한다
>정상|집계에 응답자를 식별할 수 있는 값을 포함하지 않는다
수강 건 ID, 사용자 ID와 이름, 응답 ID, 제출 일시가 없다|집계 응답의 모든 필드를 확인한다|
다른 설문의 답변은 집계에 포함되지 않는다||
=권한이나 관리 범위를 벗어나면 오류를 반환한다
>예외|없거나 범위 밖의 설문은 찾을 수 없다
운영자가 담당하지 않는 차수의 설문은 없는 설문과 동일하게 찾을 수 없다(404)|찾으려던 설문 ID를 응답에 포함한다|
>예외|집계 조회 권한이 없으면 오류를 반환한다
집계 조회 권한이 없으면 오류를 반환한다(403)|필요한 권한(survey_response:read)을 응답에 포함한다. 그 차수를 수강하는 학습자, 강사, 과정 총괄 관리자|
>예외|설문 ID가 누락된 경우 오류를 반환한다
설문 ID가 null이면 오류를 반환한다(400)||
#UC-M24 현황, 성적 추출|GET /surveys/{surveyId}/survey-responses/summary/export|Survey Response
=설문 집계를 파일로 추출한다
>정상|집계와 같은 내용이 파일로 추출된다
문항별 평균, 값별 건수, 서술 응답이 파일에 담긴다|파일의 열과 형식은 결정 15에 따른다|
파일 다운로드로 응답한다|Content-Disposition이 attachment이다|
>정상|추출한 파일에 응답자를 식별할 수 있는 값을 포함하지 않는다
수강 건 ID, 사용자 ID와 이름, 응답 ID, 제출 일시가 없다||
>대안|형식을 선택하여 추출한다
형식이 누락된 경우 기본 형식으로 추출된다|명세의 기본 형식은 xlsx이다(결정 15)|
csv를 선택하면 csv로 추출된다||
=입력이 올바르지 않으면 오류를 반환한다
>예외|지원하지 않는 형식이면 오류를 반환한다
지원하지 않는 형식이면 오류를 반환한다(400)|xlsx, csv가 아닌 값|
=권한이나 관리 범위를 벗어나면 오류를 반환한다
>예외|없거나 범위 밖의 설문은 찾을 수 없다
운영자가 담당하지 않는 차수의 설문은 없는 설문과 동일하게 찾을 수 없다(404)||
>예외|추출 권한이 없으면 오류를 반환한다
추출 권한이 없으면 오류를 반환한다(403)|필요한 권한(survey_response:export)을 응답에 포함한다|
#UC-E01 차수 개설|POST /classes|Survey
=과정의 설문을 차수의 설문으로 복제한다
>정상|과정의 설문과 문항이 차수의 설문으로 복제된다
과정의 설문마다 차수의 설문이 생성된다|제목과 필수 여부가 같다. ID는 새로 생성된다|
과정 설문의 문항마다 문항이 생성된다|유형, 내용, 선택지, 정렬 순서가 같다|
복제한 설문 수와 문항 수가 반환된다|차수 개설 응답의 copied에 포함된다|
>정상|복제한 설문의 응답 기간은 차수의 학습 기간이다
응답 시작 일시는 차수 시작일의 0시, 응답 종료 일시는 종료일의 23시 59분 59초이다|날짜를 일시로 변환하는 시간대는 결정 19에 따른다|
>대안|과정에 설문이 없으면 복제하지 않는다
설문 수와 문항 수가 0으로 반환된다||
// 복제를 시작하는 방식과 권한은 결정 18에 따른다
#UC-M13 수료 판정|시스템 처리|Survey Response
=필수 설문의 응답 여부를 수료 조건으로 제공한다
>정상|차수의 필수 설문에 모두 응답한 수강 건은 조건을 충족한다
필수 설문에 모두 응답했으면 충족한다|필수가 아닌 설문의 응답 여부는 무관하다|
응답하지 않은 필수 설문이 있으면 충족하지 않는다||
다른 수강 건의 응답은 세지 않는다|같은 차수의 다른 수강생의 응답|
>대안|필수 설문이 없는 차수는 조건을 충족한다
필수 설문이 0개이면 충족한다||
>대안|필수 여부의 변경과 필수 설문의 삭제는 그 뒤의 판정에 반영된다
수정이나 삭제만으로는 재검사를 시작하지 않는다|결정 20에 따른다|
// 수강 응답의 surveyDone, surveyTotal은 수강(classes)의 기능 목록에 속한다. 값은 위의 수료 조건과 같은 기준으로 센다(결정 18)
```

배치와 범위(제안)

- `Survey` 표의 기능은 `SurveyServiceTest`(유스케이스마다 `@Nested`. `Search`, `SearchQuestions`, `Create`, `Update`, `Delete`)와 `SurveyMapperTest`가, `Survey Response` 표의 기능은 `SurveyResponseServiceTest`(`Create`, `GetSummary`, `ExportSummary`)와 `SurveyResponseMapperTest`가 확인한다. 주 정상 시나리오(등록, 목록과 문항 조회, 응답 제출, 집계 조회)는 `SurveyE2ETest`가 확인한다(8.10절).
- SQL이 판단하는 것(목록의 응답 수와 제출 여부, 순서, 값별 건수, 서술 응답 100건, 다른 설문의 답변 제외)은 매퍼 테스트에서, 본문이 판단하는 것(접근 판단, 설문 기간, 문항의 비교, 답변의 검증, 평균의 계산)은 Service 테스트에서 확인한다.
- 기능은 84개, 내용은 132줄이다(정상 28, 대안 14, 예외 42). `test_table.py`가 하는 검사(칸 수, 구분, 쓰지 않는 말, 내용 줄이 없는 기능, 떨어져 있는 묶음)와 같은 검사를 이 블록에 실행해 오류가 없는 것을 확인했다. 쓰는 파일이 이 문서 하나뿐이라 블록을 파일로 추출해 `test_table.py --check`를 실행하지는 않았다.
- 결정에 따라 내용이 달라지는 줄: 결정 3(없는 차수), 8(사유 코드), 11(동시 제출), 12(문항 ID), 13(응답 수), 14(값별 건수, 서술 응답의 순서), 15(추출의 형식과 열), 16(재검사의 시작), 18(복제와 수료 조건의 위치), 19(시간대), 20(재검사 여부), 21(순서), 22(유형에 해당하지 않는 값).
- UC-E01과 UC-M13의 두 묶음은 다른 모듈의 유스케이스이지만 이 범위가 제공하는 기능이라 함께 적었다. 연결 방식(결정 16, 18)이 정해지면 어느 클래스의 테스트가 될지 정해진다. `test_table.py`는 표 이름으로 표를 나누므로 다른 모듈의 목록과 합칠 때 표 이름을 맞춘다.

## 10. 결정이 필요한 것

규칙(CLAUDE.md)과 명세만으로 정해지지 않는 것이다. 번호는 본문의 "결정 N"과 같다. "제안"은 내 의견이고 확정된 것이 아니다. 여러 모듈이 같은 방식으로 정해야 하는 것에는 (공통)을 붙였다. 정해지지 않은 채 구현하게 되면 제안을 따르고 임의로 정했다는 것을 보고에 적는다(RULES.md "보고").

### 10.1 접근 제어

**결정 1. 본인 범위를 판단하는 방식** (공통)

- 정할 것: 학습자가 그 차수를 학습 중인지(4장 ⑭ ⑮)를 어디서 판단하는가.
- 선택지: (가) `SurveyAccessChecker`가 수강의 Service에 묻는다. (나) 설문의 조회 SQL이 `ENROLLMENT`를 읽어 판단한다(6.5절).
- 근거: NEW에 두 선례가 모두 있다. (가)는 `NoticeAccessChecker`가 `ClassService.isOperator`에 묻는 것(NEW notice/service/NoticeAccessChecker.java:49-57), (나)는 게시된 공지의 조회 조건(NEWX notice/PublishedNoticeMapper.xml:7-16)이다.
- 제안: (가). 응답 제출(4장 ⑯)은 수강 건의 소유, 상태, 차수가 필요해 수강의 Service에 물어야 하고, 수강 상태의 의미(`ENROLLED`, `COMPLETED`가 학습 중)가 한 모듈에만 남는다. 목록의 `submitted`는 표시용 값이므로 목록 SQL의 `EXISTS`로 읽는다. 수강의 Service에 둘 메서드와 그 권한은 `dossier-classes.md` 8.2절, 10절 32번과 함께 정한다.

**결정 2. 404의 `details`에 담는 ID의 이름** (공통)

- 정할 것: 범위 밖이거나 없는 대상의 404에 담는 ID의 이름. 명세는 "찾으려던 대상의 ID(`noticeId`, `classId` 등)"라고만 정했다(API 97).
- 제안: 차수를 기준으로 판단하는 4장 ⑭와 5장 ⑫는 `classId`, 설문은 `surveyId`, 응답 제출의 수강 건은 `enrollmentId`이다(6.2절).
- 함께 정할 것: `enrollmentId`는 경로가 아니라 본문의 값이다. 수강 건을 찾지 못한 404는 수강 모듈의 다른 API와 같은 이름이어야 하므로 결정 9와 함께 정한다.

**결정 3. 설문 관리자가 없는 차수의 ID로 요청한 경우** (공통: 공지도 같은 상태이다)

- 지금의 규칙대로 구현한 결과: 4장 ⑭는 빈 배열 200, 5장 ⑫는 외래키 위반으로 400(사유 코드 `COMMON_CONSTRAINT_VIOLATION`)이다. 명세는 404이다(API 97). 운영자와 학습자는 판단이 false가 되어 404이므로 해당하지 않는다(7.1절).
- 선택지: (가) 그대로 둔다. (나) 차수의 Service에 존재를 묻는다. 그 메서드가 `class:read`를 요구하면 설문 관리자는 403이 되므로 권한의 선언을 정해야 한다. (다) 설문의 SQL이 `CLASS`를 읽어 확인한다. (라) `SURVEY_MANAGER`의 시드 권한에 `class:read`를 추가하고 (나)를 쓴다(명세 6.3의 변경이다).
- 제안: 공지의 같은 문제(CLAUDE.md "아직 구현하지 않은 것"의 마지막 항목)와 한 번에 정한다. 정해지기 전에는 (가)로 둔다. 9절에서는 이 경우를 `//` 메모로만 적었다.

**결정 4. `SurveyAccessChecker`의 메서드 구성**

- 정할 것 1: 4장 ⑭는 설문이 아니라 차수를 기준으로 조회를 판단한다. 이름의 후보는 `canSearch(UUID classId)`이다. `canRead(UUID classId)`로 두면 `canRead(SurveyEntity survey)`와 인자의 뜻이 달라진다.
- 정할 것 2: 집계(5장 ⑮ ㉟)는 조회이지만 판단은 `canWrite`와 같다(본인 범위가 없다. SYS 313, 333). (가) `canWrite(survey)`를 그대로 쓴다. (나) 같은 판단을 `canReadSummary(survey)` 같은 이름으로 둔다.
- 제안: (나). 호출하는 쪽이 무엇을 묻는지 이름에 있다. CLAUDE.md의 "조회용 `canRead(notice)`와 변경용 `canWrite(notice)`로 나눈다"에 메서드를 더하는 것이므로 확인이 필요하다.

### 10.2 구조와 이름

**결정 5. Service의 분할과 권한 상수 클래스** (공통: 권한 상수)

- Service: (가) `SurveyService`(설문과 문항)와 `SurveyResponseService`(응답 제출, 집계, 추출) 둘. (나) v2처럼 하나(8.2절). 제안은 (가)이다. 권한의 리소스(`survey`, `survey_response`. API 1578~1579)와 같은 단위이고, 공지가 `NoticeService`와 `PublishedNoticeService`로 나눈 것과 같다.
- 권한 상수: (가) `SurveyPermissions` 하나에 `survey_response:*`를 함께 둔다. 공지가 `notice_read:create`를 `NoticePermissions.MARK_READ`로 둔 선례가 있다(NEW notice/common/NoticePermissions.java:18-19). (나) 리소스마다 클래스를 둔다(`SurveyPermissions`, `SurveyResponsePermissions`). ORCHESTRATION.md의 잠정 방향이다. 모든 모듈이 같은 방식이어야 한다.

**결정 6. Controller의 분할** (공통: 과제, 시험)

- 선택지: (가) `SurveyController` 하나. (나) 리소스 기준으로 `SurveyController`와 `SurveyResponseController`. (다) 경로의 첫 마디 기준으로 `/classes/{classId}/surveys`를 따로 둔다(8.8절의 표).
- 충돌하는 규칙: "Controller는 경로를 따른다"와 "Controller와 Service의 메서드 이름은 같게 한다"(CLAUDE.md). (가)는 두 Service의 `create`가 한 클래스에 모이고, (나)는 `/surveys` 아래의 경로가 두 Controller로 나뉘며, (다)는 `/classes` 아래의 설문 API를 어느 모듈에 둘지가 남는다. 차수 모듈에 두면 classes → survey 의존이 생긴다.
- 제안: (나). 설문 모듈 안에서 끝나고 Service와 일대일이다. 공지의 읽음 처리(`NoticeController`가 `PublishedNoticeService.markRead`를 부른다)와 다른 선택이므로 규칙의 문장도 함께 정해야 한다. `dossier-learning-a.md` 10절 24번, `dossier-learning-b.md` 8.3절, `dossier-classes.md` 10절 34번과 같은 결정이다.

**결정 7. 응답 DTO의 이름과 구성** (공통: 과제 제출, 시험 응시의 응답)

- 등록의 응답(`surveyId` 하나. API 1294): (가) `SurveyCreateResponse`(v2). (나) 공지처럼 `SurveyResponse` 전체를 반환한다(명세의 변경이다).
- 제출의 응답(`surveyResponseId`, `submittedAt`. API 1105~1106): 규칙(`{Entity}Response`)대로면 `SurveyResponseResponse`이다. v2는 `SurveyResponseCreateResponse`이다.
- 수정의 응답(`SurveyResponse`와 `questions`. API 1306~1307): (가) `SurveyResponse`에 `questions`를 두고 목록에서는 null로 응답한다(API 13). (나) 수정의 응답 클래스를 따로 둔다.
- 근거: "응답 DTO는 엔티티당 `{Entity}Response` 하나"(API 17)와 CLAUDE.md의 "`{Entity}Response`"만으로는 정해지지 않는다(8.9절 (6)).
- 제안: 등록은 `SurveyCreateResponse`, 제출은 `SurveyResponseCreateResponse`, 수정은 (가)이다. 명세의 필드를 그대로 두는 선택이다.

### 10.3 검증과 오류

**결정 8. 본문에서 하는 조건부 검증의 필드 이름과 사유 코드** (공통: 과제, 시험, 과정 개발의 문항)

- 정할 것(8.9절 (3)의 표): (1) 필드 이름에 인덱스를 넣는가(`questions[1].sortOrder`. v2는 `questions.sortOrder`). (2) 일치하는 사유 코드가 없는 위반(정렬 순서의 중복, 설문에 없는 문항 ID, 같은 문항에 두 번 응답, 선택지에 없는 값)에 쓸 코드. (3) 위반을 처음 하나만 반환하는가 모두 모아 반환하는가. `ApiException.validation`은 하나만 담는다(NEW common/error/ApiException.java:98-107). v2의 설문은 첫 위반에서 멈추고 시험 문항의 `QuestionRules.checkQuestion`은 모아서 반환한다(3.7절). (4) 목록의 개수 위반의 메시지. `COMMON_SIZE`의 문장은 "{max}자 이하여야 합니다."이다. (5) 빈 목록의 검증에 `@NotEmpty`를 쓰는가. `COMMON_NOT_EMPTY`가 `CommonErrorCode`에 없다.
- 제안: 필드 이름은 애너테이션 검증의 경로와 같은 모양으로 인덱스를 넣는다. 사유 코드는 `CommonErrorCode`에 추가하고 API 정의서 1.3의 표(API 99~110)와 `messages/common*.properties`를 함께 수정한다. 코드의 이름은 다른 모듈의 문항 검증과 한 번에 정한다(`dossier-learning-b.md` 8.6절 5번, `dossier-crosscut.md` 1.3절).

**결정 9. 응답 제출의 확인 순서와 수강 영역의 예외** (공통: 과제 제출, 시험 응시)

- 접근 확인과 수강 상태의 순서: v2는 수강 건의 소유(404), 수강 상태(`ENROLLMENT_NOT_ENROLLED`), 설문의 소속(404)의 순서이다. NEW의 실행 순서(데이터 접근 확인 뒤에 업무 규칙)에 맞추면 소유, 설문의 소속, 수강 상태의 순서이다. 결과가 달라지는 경우는 `ENROLLED`가 아닌 본인의 수강 건으로 다른 차수의 설문에 제출할 때뿐이다(4.5절). 제안은 NEW의 순서이다.
- 업무 규칙 사이의 순서: v2는 수강 상태, 설문 기간, 이미 제출의 순서이다. 필수 설문에 응답해 수료한 수강 건으로 다시 제출하면 `SURVEY_ALREADY_SUBMITTED`가 아니라 `ENROLLMENT_NOT_ENROLLED`가 반환된다(4.5절. v2의 스모크는 둘 다 허용한다. V2-smoke 696). 유스케이스의 대안 흐름은 "이미 응답했으면 중복 제출이라고 안내한다"이다(UC 569). 이미 제출했는지를 수강 상태보다 먼저 확인하는 선택지가 있다. 제안은 v2의 순서이고, 9절의 예외는 이 순서를 기준으로 적었다.
- 예외의 생성: `ENROLLMENT_NOT_ENROLLED`(API 84)와 수강 건의 404는 수강 영역의 것이다. (가) 설문의 `SurveyExceptions`가 생성한다. 다른 영역의 오류 코드 enum을 참조하게 된다. (나) 설문의 Service 본문이 수강 모듈의 `{Entity}Exceptions`가 생성한 예외를 던진다. (다) 수강의 Service가 확인하고 직접 던진다. "판단은 다른 모듈에 묻더라도 응답은 묻는 쪽이 본문에서 던진다"(CLAUDE.md "접근 제어")와 어긋난다.
- 제안: (나). "오류 코드와 `details`의 이름은 `{Entity}Exceptions`만 안다"와 "던지는 일은 Service의 본문이 한다"를 함께 지킨다. `dossier-classes.md` 8.6절 (8), `dossier-learning-b.md` 8.6절 6번과 같은 결정이다.

**결정 10. `COMMON_INVALID_STATE`의 메시지와 `details`** (공통: 응시, 제출 기록이 있는 문항의 변경)

- 지금의 규칙대로 구현한 결과: 응답이 있는 설문의 문항 변경과 삭제가 모두 "허용되지 않는 상태 전이입니다."라는 문장으로 응답된다(NEW `resources/messages/common.properties` 3행). 명세의 `details`는 `-`이다(API 77).
- 선택지: (가) 공통 메시지를 그대로 쓰고 `details`에 `surveyId`를 담는다. 공지의 `NoticeExceptions.invalidState(noticeId)`와 같다(NEW notice/common/NoticeExceptions.java:24-26). (나) 설문의 오류 코드를 추가해 상황에 맞는 문장을 준다. 공지에는 상황별 코드가 있다(`NOTICE_NOT_DRAFT`, `NOTICE_ALREADY_ARCHIVED`. API 92~93). 명세의 코드(API 1310, 1315)가 변경되므로 API 정의서를 함께 수정해야 한다. (다) `COMMON_INVALID_STATE`의 문장을 상태 전이에 한정되지 않는 문장으로 변경한다.
- 제안: (가)로 구현하고 (나)와 (다)를 문서와 메시지의 정정 후보로 보고한다.

### 10.4 저장과 동시 요청

**결정 11. 동시 요청** (4.11절. 그 표의 결과는 코드와 제약을 읽고 판단한 것이며 실행해 확인하지 않았다)

- 같은 수강 건이 같은 설문에 동시에 두 번 제출: (가) `ON CONFLICT DO NOTHING`으로 저장하고 변경된 행이 0이면 `SURVEY_ALREADY_SUBMITTED`를 던진다. (나) 행을 잠근다. (다) 그대로 둔다(400, 사유 코드 `COMMON_CONSTRAINT_VIOLATION`). 제안은 (가)이다. 공지의 읽음 기록이 같은 SQL을 쓴다(NEWX notice/PublishedNoticeMapper.xml:91).
- 수정, 삭제가 응답 유무를 확인한 뒤에 응답이 제출되는 경우: 외래키가 데이터를 지키고 한쪽 요청이 400(필드 `body`)이 된다. (가) 수정, 삭제, 응답 제출이 설문 행을 잠근다. (나) 그대로 둔다. 제안은 (나)이다. 명세가 락을 요구하는 곳은 수강 신청, 취소, 반려, 강제 취소뿐이다(API 1777).
- 응답이 없는 설문을 두 요청이 동시에 수정: 정렬 순서가 겹치지 않으면 두 요청의 문항이 함께 남을 수 있다. 데이터가 섞일 수 있는 유일한 경우이다. (가) 설문 행을 잠근다. (나) 조회했을 때의 `UPDATED_AT`을 조건으로 설문을 먼저 저장하고 변경된 행이 0이면 오류를 반환한다(공지의 `expectedStatus`와 같은 방식이다. 조회한 뒤 다른 요청이 설문을 변경한 경우이다). (다) 그대로 둔다. 제안은 (나)이지만 실행해 확인한 것이 아니다.

**결정 12. 응답이 없는 설문의 문항 교체와 문항 ID**

- 선택지: (가) 문항을 모두 삭제하고 다시 등록한다(v2. 문항 ID와 등록 일시가 새 값이 된다). (나) 정렬 순서로 대응시켜 변경된 문항만 수정, 추가, 삭제한다(문항 ID가 유지된다).
- 근거: 명세는 "전체를 교체한다"(API 1302)라고만 정했다. (가)에서는 문항을 조회해 둔 학습자가 수정 전의 문항 ID로 제출하면 400이 된다(4.3절 (5)).
- 제안: (가). 응답이 없을 때만 일어나고 흐름이 단순하다.

### 10.5 조회, 집계, 추출

**결정 13. 설문 목록의 `responseCount`와 `submitted`** (4.9절)

- 학습자의 `responseCount`: (가) 본인이 제출했으면 1, 아니면 0(v2). (나) 전체 응답 수. 명세의 필드 설명에는 호출자에 따른 구분이 없다(API 1082). (다) 학습자에게는 null.
- 운영자이면서 그 차수의 수강생인 사용자: v2는 담당 여부를 먼저 확인해 `submitted`가 false이고 `responseCount`는 전체 응답 수이다. 명세는 "본인 제출 여부, 학습자가 아니면 false"이다(API 1082).
- `submitted`의 기준: v2는 그 차수의 학습 중인 가장 최근 수강 건이다. 사용자의 모든 수강 건을 기준으로 하면, 예전 수강 건으로 응답한 설문이 새 수강 건으로 응답할 수 있는데도 제출한 상태로 조회된다.
- 제안: `submitted`는 역할과 무관하게 "현재 사용자의 학습 중인 수강 건이 응답했는가"를 목록 SQL의 `EXISTS`로 읽는다. 수강 건이 없으면 false가 되어 명세와 같다. `responseCount`는 명세의 문면이면 (나), v2의 의도(주석 "학습자에게는 전체 응답 수를 드러내지 않는다". V2 survey/service/SurveyService.java:327-328)이면 (가)이다. 익명의 규칙과 관련되므로(결정 14) 명세를 정하는 쪽의 확인이 필요하다.

**결정 14. 익명 집계의 세부** (4.6절, 4.7절 (7))

- 최소 응답 수: 명세와 v2에 없다. 응답이 1건이면 집계가 곧 그 응답자의 답이고, 차수 수강 목록의 `surveyDone`과 함께 조회하면 응답자를 알 수 있다. (가) 두지 않는다. (나) 정한 건수 미만이면 문항별 집계나 서술 응답을 응답에 포함하지 않는다(명세의 변경이다).
- 서술 응답의 순서와 100건의 기준: (가) 제출한 순서의 앞 100건(v2). 모든 서술 문항의 목록이 같은 순서라서 같은 위치의 답변이 같은 응답자의 것이다. (나) 최근 100건. (다) 응답자와 무관한 순서(예: 본문의 순서).
- 값별 건수: (가) 응답이 있는 값만 키로 가진다(v2). (나) 평점 1~5와 모든 선택지를 0건으로 포함한다. 키의 순서는 v2가 사전순이고 선택지를 정의한 순서가 아니다.
- 해당하지 않는 필드의 값: v2는 `RATING`, `CHOICE`의 `textAnswers`가 null, `TEXT`의 `distribution`이 `{}`, `average`가 null이다.
- 평균의 자릿수: v2는 소수 첫째 자리이다. 명세는 "평점 평균 1.0~5.0"이다(API 1323).
- 제안: 값은 v2와 같게 둔다(v2의 스모크가 기대하는 값이다. V2-smoke 701~703). 서술 응답의 순서는 (다)를 검토한다. 최소 응답 수는 명세를 정하는 쪽의 결정이다.

**결정 15. 추출** (공통: 추출 API 6개. 4.8절, 8.9절 (10))

- 정할 것: (1) 형식의 선택, 상한, 응답 헤더를 처리하는 공통 기능의 위치와 모양. (2) xlsx를 지원하는가. 명세의 기본 형식은 xlsx이고(API 134) NEW의 `build.gradle`에는 해당 라이브러리가 없다. v2는 csv만 지원한다. (3) Service가 무엇을 반환하는가. v2는 `ResponseEntity<byte[]>`이다(V2 survey/service/SurveyService.java:195). (4) 설문 추출의 서술 응답을 집계와 같은 100건으로 두는가 모두 담는가. (5) 파일 이름과 열의 구성. v2는 `survey-summary.csv`, 열은 `questionOrder`, `type`, `question`, `value`, `count`이고 명세에는 없다. (6) 감사 로그(API 144). NEW에 수단이 없다.
- 제안: 공통 기능이 정해진 뒤에 구현한다(`dossier-crosscut.md` 2절이 같은 주제를 다룬다). 설문에서 정할 것은 (4)와 (5)이고 v2와 같게(집계와 같은 100건, 같은 열) 둔다. 익명의 규칙(4.7절)은 형식과 무관하게 적용한다.

### 10.6 다른 모듈과의 연결

**결정 16. 수료 재검사의 시작과 시스템 처리** (공통: 진도, 과제, 시험. 7.3절)

- 정할 것: (1) 필수 설문 응답 직후의 재검사(API 1117, 1765)를 어떻게 시작하는가. (가) 설문이 이벤트를 발행하고 completion의 핸들러가 재검사한다(ORCHESTRATION.md의 잠정 방향). (나) completion의 Service를 직접 호출한다. completion이 설문에 수료 조건을 묻는 것과 순환이 된다. (2) 이벤트 발행기의 주입. CLAUDE.md의 주입 목록(자기 모듈의 매퍼, 다른 모듈의 Service, 자기 모듈의 `{Entity}AccessChecker`)에 없다. (3) 시스템 주체로 전환하는 곳과 수단. `Roles`에 `SYSTEM`이 없다(NEW security/Roles.java). (4) 재검사가 실패하면 응답 제출도 롤백되는가. 동기, 같은 트랜잭션이면 롤백된다.
- 제안: (가)이고 시스템 주체로의 전환은 핸들러에서 한다. 재검사는 누가 시작하든 시스템 처리이기 때문이다(API 1761). 설문만 따로 정하지 않는다(`dossier-crosscut.md` 5절이 같은 주제를 다룬다).

**결정 17. `SurveyQuestionType`의 위치와 선택지 JSON의 변환** (공통: 과정 개발, 과정)

- 위치: 개발 설문 문항, 과정 설문 문항, 차수의 설문 문항이 같은 enum을 쓴다(API 1794. v2는 `common.type`). (가) `common` 아래의 패키지. (나) 모듈마다 따로 둔다. (다) 한 모듈에 두고 다른 모듈이 참조한다.
- 선택지의 변환: `CHOICES_JSON`은 H2에서 `VARCHAR`, PostgreSQL에서 `JSONB`이다(DDL 454, `schema.sql` 454). (가) `JsonUtil`에 문자열 목록으로 읽는 메서드를 추가하고 엔티티에는 `String choicesJson`을 둔다. 공지의 이력이 `String beforeData`를 같은 방식으로 저장한다(NEWX notice/NoticeMapper.xml:147, `application.yml` 59행의 `stringtype=unspecified`). (나) MyBatis TypeHandler로 `List<String>`을 읽고 쓴다. CLAUDE.md "이야기만 하고 정하지 않은 것"의 마지막 항목과 같은 주제이다.
- 제안: 변환은 (가). 지금 쓰는 방식과 같다. PostgreSQL에서의 실행은 확인하지 않았다(미확인). enum의 위치는 세 모듈이 함께 정한다.

**결정 18. 다른 모듈이 호출하는 기능의 위치와 권한** (공통: 과제, 시험. 7.2절, 7.3절)

- 수료 조건 ④: completion이 설문의 Service의 공개 메서드를 호출한다. 모양의 후보는 판단을 반환하는 `hasAnsweredAllRequired(classId, enrollmentId)`이다(8.3절). 정할 것은 메서드를 둘 Service, 붙일 권한, 시스템 주체가 그 권한을 통과하는 방법이다. 재검사가 강사의 채점에서 시작되면 그 사용자에게는 설문 권한이 없다(API 1598).
- 복제: (가) 설문의 Service의 공개 메서드를 차수 개설이 호출한다(classes → survey 의존이 생긴다). (나) 차수 개설 이벤트의 핸들러가 복제한다(응답의 `copied` 건수를 받는 방법이 남는다). 어느 쪽이든 개설하는 사용자의 권한으로 실행해야 하는데(API 119, 1761) `COURSE_MANAGER`에게는 `survey:create`가 없다(API 1596). `class:create`를 선언하는 안이 `dossier-classes.md` 8.6절 (1)에 있다.
- 복제의 원본: 과정 설문과 문항을 설문이 course의 Service에서 읽는가, 차수 개설이 읽어 넘기는가.
- `surveyDone`, `surveyTotal`: (가) 수강 조회 SQL의 서브쿼리로 읽는다. classes의 매퍼 XML이 설문의 테이블을 읽고, 수료 조건과 같은 계산이 두 곳에 있게 된다. (나) 설문의 메서드가 건수를 반환한다.
- 제안: 과제, 시험과 같은 방식으로 한 번에 정한다(`dossier-learning-b.md` 7.3절, `dossier-classes.md` 7.3절, `dossier-crosscut.md` 6절). 어느 방식이든 설문 쪽의 조회(필수 설문 수, 응답한 필수 설문 수)는 v2의 SQL을 옮기면 된다(V2X survey/SurveyMapper.xml:60-68).

**결정 19. 복제한 설문의 기간과 시간대** (공통: 복제한 과제의 마감, 시험의 기간)

- 명세: 차수의 `startDate` 00:00:00부터 `endDate` 23:59:59까지이다(API 666). 날짜를 일시로 변환하는 시간대는 적혀 있지 않다. v2는 상수 `Asia/Seoul`이다(V2 survey/service/SurveyCurriculumCopier.java:30).
- 선택지: (가) 요청의 시간대(`RequestContextUtil.getTimeZone()`. 차수를 개설하는 화면의 시간대이다). (나) 서버의 기본 시간대(`app.default-time-zone`). CLAUDE.md는 시간대를 상수로 적지 않는다고 정했다.
- 함께 정할 것: `closeAt`이 23:59:59이고 응답할 수 있는 조건이 `now < close_at`이라 종료일의 마지막 1초에는 응답할 수 없다(4.1절). 다음 날 0시로 두는 것은 명세의 변경이다.
- 제안: (가). 날짜로 받는 조회 기간을 요청 시간대의 하루로 변환하는 규칙(CLAUDE.md "요청의 언어와 시간대")과 같다.

### 10.7 동작과 표현

**결정 20. 필수 여부의 변경, 필수 설문의 삭제와 수료 재검사**

- 지금의 명세와 v2: `required`를 변경하거나 필수 설문을 삭제해도 재검사를 시작하지 않는다. 재검사 시점의 목록에 없다(API 1765). 조건을 모두 채우게 된 수강 건은 다음 학습 활동 때 수료된다(4.3절 (4), 4.4절).
- 선택지: (가) 그대로 둔다. (나) 수정, 삭제 뒤에 그 차수의 `ENROLLED` 수강 건을 재검사한다(명세 7.1의 변경이다).
- 제안: (가).

**결정 21. 배열 응답과 순서**

- 4장 ⑭ ⑮의 응답은 배열이다(API 1082, 1090). CLAUDE.md의 "목록 응답은 `PageResponse<T>`"와 다르다. 제안은 명세대로 배열(`List<SurveyResponse>`, `List<SurveyQuestionResponse>`)이다. 페이지가 없는 하위 목록은 배열이라는 문장을 규칙에 더할지 정한다.
- 순서는 명세에 없다. v2는 목록이 `open_at, id`(V2X survey/SurveyMapper.xml:56-58), 문항이 `sort_order, id`(V2X survey/SurveyQuestionMapper.xml:42-44)이다. 제안은 v2와 같은 순서이다.

**결정 22. 입력을 어디까지 허용하는가**

- 유형에 해당하지 않는 값: `RATING` 답변의 `textValue`, `CHOICE`와 `TEXT` 답변의 `ratingValue`, `CHOICE`가 아닌 문항의 `choices`이다. v2는 오류로 판단하지 않고 저장하지 않는다(4.2절, 4.5절). (가) v2와 같게 둔다. (나) 400을 반환한다.
- 앞뒤 공백: 제목은 제거해 저장한다(v2, 공지와 같다). 문항의 내용, 선택지, 서술 답변은 제거하지 않는다(v2). 문항의 비교가 문자열의 일치(`equals`)라서 제거 여부가 "기존과 같다"의 판단에 영향을 준다(4.3절 (3)).
- 선택지의 중복: v2는 한 문항에 같은 값의 선택지가 두 번 있어도 검사하지 않는다(V2 survey/service/SurveyService.java:258-262). 중복되면 집계에서 구분되지 않는다. 명세에 규정이 없다(API 1290).
- 제안: 앞의 둘은 v2와 같게 둔다. 선택지의 중복은 400으로 할지 정한다(결정 8의 사유 코드가 필요하다).

**결정 23. PUT에서 선택 필드가 누락된 경우** (공통)

- API 19는 수정 가능한 필드가 하나라도 누락된 경우 400이라고 하고, CLAUDE.md는 누락된 선택 필드를 기본값이나 null로 저장한다고 한다(2.0절). 설문에서 해당하는 필드는 `required` 하나이다.
- 제안: 공지와 같게 CLAUDE.md를 따른다(`boolean required`, 누락된 경우 false). 차수에도 같은 충돌이 있으므로(`dossier-classes.md` 10절 10번) API 정의서의 문장을 어떻게 둘지 함께 정한다.

**결정 24. 메시지의 문구와 API 문서의 태그**

- 메시지: `messages/survey.properties`, `survey_en.properties`의 `error.SURVEY_NOT_OPEN`, `error.SURVEY_ALREADY_SUBMITTED`이다. v2는 문장을 enum에 직접 적었고("설문 기간이 아닙니다.", 과제와 함께 쓰던 "이미 제출했습니다." V2 common/ErrorCode.java:11, 15) 메시지 파일과 영어 문구가 없다. 명세의 `details`는 둘 다 `-`이므로(API 90~91) 문장에 `{이름}` 자리를 두지 않는다.
- 태그: 공지는 "공지 관리", "게시된 공지" 둘이다(NEW의 `NoticeApiDocsTest` 111행). 설문은 Controller의 분할(결정 6)에 따라 하나 또는 둘이다.
- 제안: 문구는 "설문 기간이 아닙니다.", "이미 응답한 설문입니다."이고 태그는 "설문", "설문 응답"이다. 영어 문구는 새로 작성한다. 문구와 이름은 확인을 받는다.

### 10.8 문서

**결정 25. 응답이 있는 설문에서 변경할 수 있는 것(유스케이스 정의서와 API 정의서의 차이)**

- UC 631은 "제목과 기간만", API 1303은 `title`, `required`, `openAt`, `closeAt`이다. v2는 API 정의서와 같다(V2-smoke 706~707의 요청에 `isRequired`가 있다).
- 제안: API 정의서를 따라 구현하고 유스케이스 정의서(UC-M05의 대안 흐름)의 정정을 보고한다. DOCS는 에이전트가 수정하지 않는다.

**결정 26. 명세의 빈 곳과 문서 정정의 후보**

구현에 지장은 없지만 문서를 정하는 쪽의 확인이 필요한 것이다.

- `SURVEY_MANAGER`만 가진 사용자는 설문을 등록할 차수의 ID를 조회할 API가 없다. 차수 목록(3장 ①)은 `class:read`가 필요한데(API 593) 이 역할에는 없고(API 1600), 모든 설문을 조회하는 목록 API도 없다(6.3절). 결정 3의 (라)와 관련된다.
- 추출의 범위 밖: 유스케이스의 문장(UC 859)과 API 정의서의 404가 다르다(5.8절 2번).
- 5장 URI 표의 설문 API에는 접근 범위가 적혀 있지 않다(API 1137~1140, 1160. 5.8절 3번).
- 본인 범위의 표현이 세 곳에서 다르다(API 1549, 1085, 1098. 5.8절 7번).
- 명세에 없는 것: 응답 제출에서 여러 오류가 겹칠 때의 순서(API 1115. 결정 9), "기존과 같다"의 기준(API 1303. 4.3절 (3)), 값별 건수와 서술 응답의 세부(결정 14), 추출 파일의 열(결정 15), 목록과 문항의 순서(결정 21), 복제한 기간의 시간대(결정 19).
- 규칙과 다른 것: 응답 DTO의 규칙(API 17)과 설문 API의 응답(결정 7), PUT의 누락된 필드(API 19. 결정 23).
- 구현하면서 오류 코드, 사유 코드, 응답 필드를 추가하거나 변경하면 API 정의서를 함께 수정해야 한다(CLAUDE.md "개요").

### 10.9 확인하지 못한 것과 임의로 정한 것

- gradle, 테스트, 서버를 실행하지 않았다. 8절의 구조, 매퍼의 SQL, 요청 DTO는 컴파일하거나 실행해 확인한 것이 아니다.
- 코드를 읽고 판단했을 뿐 실행해 확인하지 못한 것: 목록 안의 객체를 `@Valid`로 검증할 때 Service의 메서드 검증이 동작하는지와 위반의 필드 경로(8.8절), `TEXT` 타입 컬럼의 `GROUP BY`(8.7절), 동시 요청의 결과(4.11절), PostgreSQL에서의 `CHOICES_JSON` 저장(결정 17).
- NEW의 테스트 코드는 `NoticeServiceTest`의 앞부분, `ServiceTestConfig`, `NoticeApiDocsTest`의 100~116행만 읽었다.
- 형제 도시에는 인용한 절만 읽었다. NOTES의 `cookbook.md`와 `dossier-crosscut.md`는 이 문서를 쓰는 동안 작성 중이었고 요약과 설문에 관한 줄만 읽었다. 읽은 범위에서는 이 문서의 사실과 다른 곳이 없었다. `dossier-crosscut.md`의 10절(결정 항목)은 아직 없었다.
- v2의 `DevCurriculumService`(개발 설문 문항의 검증)와 과제, 시험의 Service 본문은 읽지 않았다. "과제와 시험도 같은 문제를 가진다"는 형제 도시에의 해당 절을 근거로 적은 것이다.
- 임의로 정한 것: 9절의 표 이름(`Survey`, `Survey Response`), UC-E01과 UC-M13의 묶음을 설문의 목록에 넣은 것, 8절의 클래스와 메서드의 이름, 6.2절의 `details` 이름, 4.7절 (3)의 식별 정보의 범위(명세의 문장을 해석한 것이다), 머리말의 용어("설문 관리자", "운영자", "학습 중").
