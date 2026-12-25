# 도시에: 과정 (과정 등록, 목록, 상세, 수정, 사용 중단, 과정 커리큘럼)

2026-12-25 작성. 분석만 했다. NEW, BASIC, V2, DOCS의 파일은 수정하지 않았고 gradle도 실행하지 않았다.
원문을 읽어 확인한 것만 사실로 적었다. 명세에 없어 제안한 것은 "제안", 명세가 정하지 않은 것은 "명세에 없다", 확인하지 못한 것은 "확인하지 못했다"로 구분했다.

## 표기

- `API` = `D:\11_집필\261213_예제기능설계\04. API 정의서.md`, `UC` = `02. 유스케이스 정의서.md`, `ENT` = `03. 엔티티 정의서.md`, `SYS` = `01. 시스템 설계서.md` (같은 폴더)
- `V2:` = `D:\50_dev\52_repos_npb\261215_example\lms-api-v2\src\main\java\com\example\lms\`, `V2XML:` = `D:\50_dev\52_repos_npb\261215_example\lms-api-v2\src\main\resources\mapper\`
- `NEW:` = `D:\50_dev\52_repos_npb\261215_example\basic-modern-onetime-peek\src\main\java\com\example\lms\`, `NEWRES:` = `...\basic-modern-onetime-peek\src\main\resources\`, `NEWTEST:` = `...\basic-modern-onetime-peek\src\test\java\com\example\lms\`
- 위치는 `파일:줄`로 적는다. `API:523-539`는 API 정의서의 523~539줄이다.
- 용어: 명세는 `COURSE_LESSON` 등 여섯 테이블을 "표준 구성"(표준 차시, 과제, 시험, 설문)이라고 쓴다(API:202, 248, 556-558, 585). v2는 같은 것을 "과정 커리큘럼"이라고 쓴다. CLAUDE.md는 용어를 설계 문서에 맞추므로 새 코드의 주석과 API 문서에는 "표준 구성"을 쓴다. 이 문서에서는 둘을 같은 뜻으로 쓴다.
- `D1`~`D20`은 10절의 결정 항목 번호이다.

## 요약

1. 범위의 API는 여섯 개이다. ㉖ 과정 등록, ㉗ 과정 목록, ㉘ 과정 상세(표준 구성 포함), ㉙ 메타 정보 수정, ㉚ 사용 중단, ㉞ 과정 목록 추출. 테이블은 `COURSE`와 표준 구성 여섯 개이고 NEW의 스키마에 이미 있다(불리언 컬럼은 `REQUIRED`).
2. 과정에는 접근 범위가 없다(API:1552). 권한 다섯 개(`course:read`, `update`, `export`, `publish`, `deprecate`)만 확인하고 목록의 조회 조건도 한정하지 않는다. v2도 동일하다.
3. 상태는 `ACTIVE → DEPRECATED` 한 방향이고 되돌리는 API가 없다. `DEPRECATED` 과정은 수정, 재중단, 개정 대상 지정, 새 차수 개설을 할 수 없다. 과정에는 이력 테이블도 시스템 처리(7장)도 없다.
4. 과정 등록은 승인된 프로젝트의 `DEV_*`를 `COURSE_*`로 새 ID로 복제한다. 신규는 버전 1, 개정은 같은 코드의 `MAX(version_no) + 1`이다. 경로가 `/course-dev-projects` 아래라 Controller는 개발 모듈에 두고, 개발 모듈이 흐름을 맡아 과정 Service를 호출해야(의존 방향 development → course) 두 Service가 서로를 주입하는 순환이 생기지 않는다.
5. v2에서 과정 커리큘럼을 읽어 가는 곳은 다섯 곳이다. 차수 개설(차시), 학습 모듈(과제, 시험, 시험 문항), 설문 모듈(설문, 설문 문항), 개정 프로젝트 생성(전부), 과정 상세(전부). v2는 권한 선언이 없는 내부 컴포넌트(`CourseCurriculumReader`, `CourseLookup`)로 제공하지만, 명세(API:119)와 NEW의 기준은 권한을 선언한 Service의 공개 메서드로 묻게 한다.
6. v2가 명세와 다른 곳은 22가지, 구현 방식이 NEW의 기준과 다른 곳은 11가지를 찾았다(5절). 큰 것은 오류 형식(`COMMON_` 접두어, `details`, `errors[].value`와 `code`), `isRequired` → `required`, 추출 형식(명세는 xlsx 기본, v2는 csv만), ㉖의 응답 필드, 감사 로그와 캐시 무효화의 생략, 상태 조건 없이 모든 컬럼을 저장하는 `update`이다.
7. NEW에 없는 기반이 네 가지 있다. 파일 추출(xlsx, csv), 선택지(`choices`)의 JSON 목록 변환, 문항 유형 enum을 둘 자리, 개발 모듈. 앞의 세 가지는 여러 모듈이 함께 쓰므로 공통 결정이 필요하다.
8. `@DecimalMin`, `@DecimalMax`를 쓰면 NEW에서는 사유 코드가 `COMMON_DECIMAL_MIN`이 되어 명세의 사유 코드 목록(API:101-110)에 없는 값이 된다. 0~100은 `@Min(0) @Max(100)`으로 적어야 `COMMON_MIN`, `COMMON_MAX`가 된다(NEW:common/web/GlobalExceptionHandler.java:127-144).
9. 결정이 필요한 것은 20개이다(10절). 구현 전에 정해야 하는 것은 ㉖의 모듈 분담과 입력 객체(D1), 다른 모듈이 호출하는 메서드와 그 권한(D2), `CourseResponse` 하나로 세 가지 응답을 표현하는 방법(D6), 추출의 공통 기반(D8)이다. 여러 모듈에 공통인 것은 D8, D11, D12, D20이다.

---

## 1. API 목록

| 번호 | 메서드 | 경로(`/api/v1` 생략) | 권한 | 접근 범위 | 성공 | 유스케이스 | v2 Controller.메서드 | v2 Service.메서드 | 명세의 줄(API) |
|---|---|---|---|---|---|---|---|---|---|
| 2장 ㉖ | POST | `/course-dev-projects/{courseDevProjectId}/publish-course` | `course:publish` | 과정은 범위 없음. SYS의 표는 "전체"(SYS:238) → D3 | 201 | UC-D09 과정 등록 | `CourseDevProjectController.publishCourse` (V2:development/rest/CourseDevProjectController.java:93-99) | `DevProjectService.publishCourse` (V2:development/service/DevProjectService.java:240-251) → `CourseRegistrationService.register` (V2:course/service/CourseRegistrationService.java:51-81) | 표 200, 상세 523-539 |
| 2장 ㉗ | GET | `/courses` | `course:read` | 범위 없음 | 200 | 전용 유스케이스 없음 → D18 | `CourseController.list` (V2:course/rest/CourseController.java:63-66) | `CourseService.list` (V2:course/service/CourseService.java:47-57) | 표 201, 상세 541-550 |
| 2장 ㉘ | GET | `/courses/{courseId}` | `course:read` | 범위 없음 | 200 | 전용 유스케이스 없음 → D18 | `CourseController.get` (같은 파일:100-103) | `CourseService.get` (같은 파일:60-74) | 표 202, 상세 552-558 |
| 2장 ㉙ | PUT | `/courses/{courseId}` | `course:update` | 범위 없음 | 200 | UC-D10 과정 수정, 사용 중단 | `CourseController.update` (:121-125) | `CourseService.update` (:77-89) | 표 203, 상세 560-573 |
| 2장 ㉚ | POST | `/courses/{courseId}/deprecate` | `course:deprecate` | 범위 없음 | 200 | UC-D10 | `CourseController.deprecate` (:141-144) | `CourseService.deprecate` (:92-101) | 표 204, 상세 575-585 |
| 2장 ㉞ | GET | `/courses/export` | `course:export` | 범위 없음 | 200 | UC-M24 현황, 성적 추출 | `CourseController.export` (:83-86) | `CourseService.export` (:104-118) | 표 208, 공통 126-146. 2장에 별도 절이 없다(2장은 587줄에서 끝난다) |

표에 관한 근거와 주의

- 접근 범위: "접근 범위는 6.2를 따른다"(API:210). 6.2의 표는 과정을 "범위 구분 없음(`course:*` 권한 보유자)"로 적는다(API:1552). SYS의 API 표는 ㉗~㉚, ㉞의 접근 범위를 "-", ㉖을 "전체"로 적는다(SYS:238-242, 246).
- 유스케이스: "관련 유스케이스는 UC-D01~UC-D10이다 … ㉝㉞는 UC-M24에 해당하는 가져오기와 추출 API이며 요청과 응답은 1.5를 따른다"(API:210). UC-D09는 UC:185-195, UC-D10은 UC:197-207, UC-M24는 UC:851-861이다. 과정 목록과 상세만을 다루는 유스케이스는 유스케이스 정의서에 없다. 두 API는 UC-D02(개정 대상 선택, UC:101-111), UC-D10(수정할 과정 조회), UC-E01(차수 개설 시 과정 선택, UC:211-221)에서 쓰인다.
- 권한 코드: `course` | read, update, export, publish, deprecate(API:1568). `course:create`, `course:delete`는 없다.
- 기본 역할(API:1594-1596): `COURSE_DEVELOPER`는 `course:read`, `COURSE_DEV_MANAGER`는 `course:read`, `course:update`, `course:publish`, `course:deprecate`, `course:export`, `COURSE_MANAGER`는 `course:read`. 그 밖의 역할에는 `course` 권한이 없다. v2의 시드도 같다(V2:identity/service/PermissionCatalog.java:42, 67-79).
- UC-D09, UC-D10의 행위자 "검수자"는 `COURSE_DEV_MANAGER` 역할이다(API:1536, SYS:22).

---

## 2. API별 명세 요약

### 2.0 여섯 API에 공통으로 적용되는 규칙(1장)

- 기본 경로는 `/api/v1`, 본문은 JSON, 필드명은 camelCase이다(API:9-10).
- 응답의 일시는 항상 UTC이다(API:11). 과정에는 일시를 받는 요청 필드가 없고 응답의 `publishedAt`만 해당한다. 날짜로 받는 조회 기간이 없어 `X-Time-Zone`은 쓰이지 않는다.
- ID는 UUIDv7 문자열이고 형식이 올바르지 않으면 400 `COMMON_VALIDATION_FAILED`이다. 값이 없을 수 있는 필드는 `null`로 응답한다(API:13).
- 응답 DTO는 엔티티당 `{Entity}Response` 하나이고 목록은 `PageResponse<{Entity}Response>`이다. 하위 구성을 함께 반환하는 조합 조회는 개발 커리큘럼 전체 조회(⑩)와 과정 상세(㉘)뿐이다(API:17).
- 수정은 PUT이고 엔티티 전체를 받는다. 값이 없는 선택 필드는 `null`로 받는다(API:19). 누락된 필드의 처리는 5.5절 참고.
- 등록과 사용 중단은 상태 변경 동작이라 POST이다(API:20). 조회 200, 생성 201(API:21).
- 추출은 `GET .../export`로 파일(`xlsx`, `csv`)을 받는다(API:23).
- 페이징(API:29-33): `page` 기본 0(0 이상), `size` 기본 20(1~100), `sort`는 `필드,asc` 또는 `필드,desc`이고 API가 허용하는 필드만 쓴다(그 외는 400).
- 오류 응답은 `{code, message, details, errors[]}`이다(API:45-70). 과정이 쓰는 코드는 `COMMON_VALIDATION_FAILED`, `COMMON_INVALID_STATE`, `COMMON_UNAUTHENTICATED`(401), `COMMON_FORBIDDEN`(403, `details.permission`), `COMMON_NOT_FOUND`(404, `details`는 찾으려던 대상의 ID)이다(API:76-77, 94-97). **영역 접두어 목록(API:67)에 `COURSE_`는 없고 과정 전용 오류 코드도 없다.**
- 각 API의 "고유 오류"에는 그 API에서만 나는 것만 적혀 있다. 400(필드, 형식 오류), 401, 403, 404는 모든 API에 공통이라 생략되어 있다(API:112).

### 2.1 ㉖ 과정 등록 (API:523-539)

`POST /course-dev-projects/{courseDevProjectId}/publish-course`, 권한 `course:publish`, 성공 201.

요청

| 위치 | 이름 | 타입 | 필수 | 범위와 기본값 |
|---|---|---|---|---|
| Path | `courseDevProjectId` | uuid | 필수 | 과정 개발 프로젝트 ID |
| Body | `defaultMinProgressRate` | 수(컬럼은 `NUMERIC(5,2)`) | 선택 | 0~100, 기본 80 (API:526) |
| Body | `deprecatePrevious` | boolean | 선택 | 기본 false. true이면 같은 `code`의 이전 `ACTIVE` 버전을 `DEPRECATED`로 전환한다 (API:527) |

응답 (API:530-531)

- `CourseResponse`: `id`, `code`, `versionNo`, `title`, `status`, `publishedAt`
- `counts`: `{lessons, assignments, exams, examQuestions, surveys, surveyQuestions}`

고유 오류 (API:534)

| HTTP | 코드 | 상황 |
|---|---|---|
| 400 | `COMMON_INVALID_STATE` | 프로젝트가 `APPROVED`가 아님 |
| 400 | `COMMON_INVALID_STATE` | 이미 등록됨 |
| 400 | `COMMON_INVALID_STATE` | 개정 대상 과정이 `DEPRECATED` |

공통 오류로 생략된 것: `defaultMinProgressRate`가 범위 밖이면 400, 권한이 없으면 403(`details.permission = course:publish`), 프로젝트가 없으면 404.

처리 규칙 (API:537-539)

1. 한 트랜잭션에서 `DEV_COURSE`의 과정명, 교육 목표, 설명으로 `COURSE`를 생성하고 `DEV_*`를 `COURSE_*`로 복제한다(새 UUIDv7).
2. 신규(`target_course_id = NULL`)는 `code = dev_course.code`, `version_no = 1`이고, 개정은 같은 `code`의 `MAX(version_no) + 1`이다.
3. `deprecatePrevious = true`이면 이전 `ACTIVE` 버전을 `DEPRECATED`로 전환하고 과정 목록 캐시를 무효화한다.

유스케이스 UC-D09 (UC:185-195): 사전 상태는 승인된 프로젝트. 신규 프로젝트이면 과정을 새로 생성하고, 개정 프로젝트이면 같은 과정의 새 버전을 생성하며 선택에 따라 이전 버전을 사용 중단으로 변경한다. 대안 흐름은 이미 등록된 프로젝트는 다시 등록할 수 없다고 안내하는 것이다(UC:193). 비고는 "이미 개설된 차수는 개설 시점의 내용을 유지한다"(UC:195).

이 API와 이어진 개발 API의 규칙(개발 범위이지만 과정이 답해야 한다)

- ② 프로젝트 생성(API:226-248): `targetCourseId`가 null이면 신규, 값이 있으면 `ACTIVE` 과정의 개정이다. `course.code`는 신규이면 기존 과정, 개발과정과 중복될 수 없고 개정이면 대상 과정의 `code`와 같아야 한다(API:231, 235). 오류는 `400 COMMON_DUPLICATE_CODE`(코드 중복), `400 COMMON_INVALID_STATE`(대상 과정이 `DEPRECATED`), `404 COMMON_NOT_FOUND`(`targetCourseId`의 과정이 없음)(API:241-243). 개정 프로젝트는 같은 트랜잭션에서 대상 과정의 표준 구성(`COURSE_*`)을 `DEV_*`로 복사한 상태로 시작한다(API:248).
- ③ 프로젝트 상세(API:256): `publishedCourseId`는 등록된 과정 ID이고 없으면 null이다.
- ⑥ 프로젝트 삭제(API:290): 이미 과정이 등록된 프로젝트는 `400 COMMON_INVALID_STATE`이다.
- `APPROVED`는 종료 상태이며 수정하려면 새 프로젝트(`targetCourseId` 지정)로 개정한다(API:212).

명세에 없는 것: 본문을 생략할 수 있는지(D16), `counts`를 담는 객체의 이름, 같은 프로젝트를 동시에 등록할 때의 응답(D13), 개정 대상 과정을 찾지 못할 때의 응답(D15).

### 2.2 ㉗ 과정 목록 (API:541-550)

`GET /courses`, 권한 `course:read`, 성공 200.

요청(Query, 모두 선택)

| 이름 | 타입 | 범위와 기본값 |
|---|---|---|
| `status` | CourseStatus(`ACTIVE`, `DEPRECATED`, API:1787) | 없으면 모든 상태 |
| `code` | string | 과정 코드 (API:545) |
| `keyword` | string | 1~50자 (API:546) |
| `page` | int | 기본 0, 0 이상 |
| `size` | int | 기본 20, 1~100 |
| `sort` | string | `publishedAt`, `title`, `versionNo`. 기본 `publishedAt desc` (API:547) |

응답: `PageResponse<CourseResponse>`. `CourseResponse`의 필드는 `id`, `code`, `versionNo`, `title`, `objective`, `description`, `status`, `defaultMinProgressRate`, `sourceProjectId`, `publishedAt`, `classCount`이다(API:550). `PageResponse`는 `items`, `page`, `size`, `totalElements`, `totalPages`이다(API:37-43).

고유 오류: 없다. 공통 오류는 400(`page`, `size` 범위 밖은 `COMMON_MIN`, `COMMON_MAX`. `keyword` 길이 초과는 `COMMON_SIZE`. 허용하지 않는 정렬은 `COMMON_SORT_NOT_ALLOWED`. `status`가 열거형 값이 아니면 `COMMON_TYPE_MISMATCH`), 401, 403이다. NEW에서 쿼리 값의 형식 오류는 Controller 단계의 바인딩 실패로 처리된다(NEW:common/web/GlobalExceptionHandler.java:68-72, 110-114).

명세에 없는 것: `keyword`가 찾는 필드, `code`의 일치 방식(D10), `classCount`의 정의, 같은 값일 때의 2차 정렬 기준(D19). v2의 구현은 4절 R17, R18.

### 2.3 ㉘ 과정 상세 (API:552-558)

`GET /courses/{courseId}`, 권한 `course:read`, 성공 200. 요청은 Path `courseId`(uuid)뿐이다.

응답

- `CourseResponse`(㉗과 같은 필드)
- `lessons[]`, `assignments[]`: 표준 차시, 과제
- `exams[]`: 표준 시험, 각 시험에 `questions[]`
- `surveys[]`: 표준 설문, 각 설문에 `questions[]`

고유 오류: 없다. 공통 오류는 400(`courseId`의 형식이 올바르지 않음. NEW에서는 `COMMON_TYPE_MISMATCH`이고 필드는 `courseId`이다, NEW:common/web/GlobalExceptionHandler.java:160-164), 403, 404(과정이 없음. `details`에 `courseId`)이다. ㉙, ㉚도 같다.

명세에 없는 것: 하위 항목의 필드(2.7절), 정렬 순서, 시험 문항의 정답을 포함하는지(D7). ⑩ 개발 커리큘럼 전체 조회에는 "정답 포함, 과정 개발자, 검수자용"이라고 적혀 있으나(API:348) ㉘에는 그 문구가 없다.

### 2.4 ㉙ 과정 메타 정보 수정 (API:560-573)

`PUT /courses/{courseId}`, 권한 `course:update`, 성공 200.

요청(Body)

| 이름 | 타입 | 필수 | 범위 |
|---|---|---|---|
| `title` | string | 필수 | 1~200자 |
| `objective` | string | 선택 | 0~5,000자 |
| `description` | string | 선택 | 0~10,000자 |
| `defaultMinProgressRate` | 수 | 필수 | 0~100 |

표준 차시, 과제, 시험, 설문은 변경할 수 없다(API:567).

응답: `CourseResponse`(API:570).

고유 오류 (API:573)

| HTTP | 코드 | 상황 |
|---|---|---|
| 400 | `COMMON_INVALID_STATE` | `DEPRECATED` 과정 |

공통 오류: 400(`title` 누락이나 공백은 `COMMON_NOT_BLANK`, 길이 초과는 `COMMON_SIZE`, `defaultMinProgressRate` 누락은 `COMMON_NOT_NULL`, 범위 밖은 `COMMON_MIN`, `COMMON_MAX`), 403, 404.

유스케이스 UC-D10 (UC:197-207): 사전 상태는 등록된 과정. 검수자가 소개 정보를 수정하거나 사용 중단을 요청하면 시스템이 변경 내용을 저장한다.

명세에 없는 것: 수정이 `code`, `versionNo`를 변경하지 않는다는 문장은 없으나 요청 필드에 없으므로 변경할 수 없다. 과정명의 앞뒤 공백 처리(D17).

### 2.5 ㉚ 과정 사용 중단 (API:575-585)

`POST /courses/{courseId}/deprecate`, 권한 `course:deprecate`, 성공 200. 요청 본문은 없다.

응답: `CourseResponse`(`status = DEPRECATED`)(API:578). 공지의 게시, 보관(204, 본문 없음)과 달리 본문이 있다.

고유 오류 (API:581)

| HTTP | 코드 | 상황 |
|---|---|---|
| 400 | `COMMON_INVALID_STATE` | 이미 `DEPRECATED` |

처리 규칙 (API:584-585)

1. 이미 개설된 차수는 영향받지 않고 새 차수 개설만 할 수 없게 된다.
2. 표준 구성(`COURSE_*`)은 변경할 수 없으며, 보정이 필요하면 개정 프로젝트로 새 버전을 등록한다.

유스케이스 UC-D10의 대안 흐름: "이미 사용 중단된 과정은 다시 중단할 수 없다"(UC:205). 비고: "사용 중단해도 이미 개설된 차수에는 영향이 없다"(UC:207).

사용 중단의 결과가 나타나는 다른 API: 3장 ③ 차수 개설의 `courseId`는 `ACTIVE` 상태 과정이어야 하고(API:644) `DEPRECATED`이면 `400 COMMON_INVALID_STATE`이다(API:661). 2장 ②의 개정 대상도 `ACTIVE` 과정이어야 한다(API:235, 242). 유스케이스도 같다. UC-D02의 대안 흐름은 사용 중단된 과정을 개정 대상으로 선택할 수 없다는 것이고(UC:109), UC-E01의 대안 흐름은 사용 중단된 과정을 선택할 수 없다는 것이다(UC:219).

### 2.6 ㉞ 과정 목록 추출 (API:208, 126-146)

`GET /courses/export`, 권한 `course:export`, 성공 200. 2장에 상세 절이 없어 1.5 추출 공통이 전부이다.

요청(Query)

| 이름 | 타입 | 필수 | 범위와 기본값 |
|---|---|---|---|
| `format` | string | 선택 | `xlsx`(기본), `csv` (API:134) |
| 필터 | - | 선택 | 목록 API(㉗)와 같은 필터. 곧 `status`, `code`, `keyword`. 페이징은 적용하지 않는다 (API:135) |

응답: 파일 다운로드(`Content-Disposition: attachment`)(API:138).

고유 오류 (API:141)

| HTTP | 코드 | 상황 |
|---|---|---|
| 400 | `COMMON_VALIDATION_FAILED` | 서버 상한(예: 50,000건) 초과. 조건을 더 지정해 다시 요청해야 한다 |

처리 규칙 (API:144-145)

1. 대량 추출은 감사 로그를 남긴다.
2. 설문 추출에는 응답자 식별 정보를, 사용자 추출에는 비밀번호 해시를 포함하지 않는다(과정에는 해당 없음).

유스케이스 UC-M24 (UC:851-861): 행위자에 검수자가 있다. 비고의 대상 목록("신청, 수강, 진도, 제출물, 응시, 답안, 설문 집계, 차수 목록 등")에 과정 목록은 적혀 있지 않다.

명세에 없는 것: 열의 구성과 순서, 파일 이름, 행의 정렬, `sort`를 받는지, 상한 초과 오류의 `errors[]` 내용(필드와 사유 코드), "대량"의 기준, 지원하지 않는 `format` 값의 오류(D8, D9).

### 2.7 표준 구성 응답의 필드

명세는 ㉘의 `lessons[]` 등의 필드를 나열하지 않는다. 아래는 개발 커리큘럼의 응답 필드(같은 내용을 복제한 것이므로 모양이 같다), 엔티티 정의서, v2의 DTO를 근거로 한 것이다. 불리언은 `required`이다(v2의 `isRequired`가 아니다).

| 응답 | 필드 | 근거 |
|---|---|---|
| `CourseLessonResponse` | `id`, `title`, `sortOrder`, `durationSec`, `contentUrl` | API:375(`DevLessonResponse`), ENT:168-179, V2:course/service/dto/CourseLessonResponse.java:19-31 |
| `CourseAssignmentResponse` | `id`, `title`, `description`, `maxScore`, `required`, `sortOrder` | API:406, ENT:181-193, V2:…/CourseAssignmentResponse.java:19-34 |
| `CourseExamResponse` | `id`, `title`, `timeLimitMin`, `passScore`, `maxAttempts`, `required`, `sortOrder`, `questions[]` | API:439, 557, ENT:195-208, V2:…/CourseExamResponse.java:21-42 |
| `CourseExamQuestionResponse` | `id`, `type`, `question`, `choices`, `answer`, `points`, `sortOrder` | API:475, ENT:210-223, V2:…/CourseExamQuestionResponse.java:22-40 |
| `CourseSurveyResponse` | `id`, `title`, `required`, `sortOrder`, `questions[]` | API:510, 558, ENT:225-235, V2:…/CourseSurveyResponse.java:21-33 |
| `CourseSurveyQuestionResponse` | `id`, `type`, `question`, `choices`, `sortOrder` | ENT:237-248, V2:…/CourseSurveyQuestionResponse.java:22-34 |

- `type`: 시험 문항은 QuestionType(`MULTIPLE`, `SHORT`, `ESSAY`, API:1792), 설문 문항은 SurveyQuestionType(`RATING`, `CHOICE`, `TEXT`, API:1794).
- `choices`: 문자열의 배열이다. v2는 `choices_json` 컬럼의 JSON 문자열을 목록으로 변환하고 값이 없으면 null이다(V2:common/ChoicesJson.java:24-26).
- 정렬: v2는 모든 목록을 `ORDER BY sort_order, id`로 읽는다(V2XML:course/CourseLessonMapper.xml:42, CourseAssignmentMapper.xml:44, CourseExamMapper.xml:46, CourseExamQuestionMapper.xml:46, CourseSurveyMapper.xml:40, CourseSurveyQuestionMapper.xml:42).

---

## 3. 엔티티와 테이블

근거는 NEW의 실제 DDL `NEWRES:db/schema-h2.sql`(1줄: 엔티티 정의서에서 생성한 파일이며 직접 수정하지 않는다)과 ENT 3.3.9~3.3.15(ENT:144-248)이다. 두 문서는 아래 한 가지만 다르다.

- `CHOICES_JSON`: 엔티티 정의서와 `schema.sql`(PostgreSQL)은 `JSONB`, `schema-h2.sql`은 `VARCHAR`이다(ENT:218, 245; schema-h2.sql:187, 211). 엔티티에서는 문자열로 다룬다(공지의 `BEFORE_DATA`와 같은 방식).

"과정 차시, 과제, 시험, 시험 문항, 설문, 설문 문항은 등록 시점의 불변 스냅샷이다. 등록 후 수정, 삭제하지 않으며 생성, 수정 일시를 갖지 않는다"(ENT:146). 그래서 표준 구성 여섯 테이블에는 `CREATED_AT`, `UPDATED_AT`이 없다.

### 3.1 COURSE (schema-h2.sql:124-140, ENT:148-166)

| 컬럼 | 타입 | NULL | 기본값 | 설명 |
|---|---|---|---|---|
| `ID` | UUID | N | - | 식별자 |
| `SOURCE_PROJECT_ID` | UUID | Y | - | 산출 근거 개발 프로젝트 |
| `CODE` | VARCHAR(50) | N | - | 과정 코드(버전이 달라도 동일) |
| `VERSION_NO` | INTEGER | N | 1 | 버전 번호(개정 시 +1) |
| `TITLE` | VARCHAR(200) | N | - | 과정명 |
| `OBJECTIVE` | TEXT | Y | - | 교육 목표 |
| `DESCRIPTION` | TEXT | Y | - | 설명 |
| `DEFAULT_MIN_PROGRESS_RATE` | NUMERIC(5,2) | N | 80.00 | 차수 개설 시 기본 최소 진도율(0~100) |
| `STATUS` | VARCHAR(20) | N | 'ACTIVE' | `ACTIVE`, `DEPRECATED` |
| `PUBLISHED_AT` | TIMESTAMP WITH TIME ZONE | N | CURRENT_TIMESTAMP | 등록 일시 |
| `CREATED_BY` | UUID | Y | - | 등록자 |
| `CREATED_AT` | TIMESTAMP WITH TIME ZONE | N | CURRENT_TIMESTAMP | 생성 일시 |
| `UPDATED_AT` | TIMESTAMP WITH TIME ZONE | N | CURRENT_TIMESTAMP | 수정 일시 |

제약과 인덱스: `PRIMARY KEY (ID)`, `UNIQUE (CODE, VERSION_NO)`(:139), `IX_COURSE_1 (STATUS)`(:142), FK `SOURCE_PROJECT_ID → COURSE_DEV_PROJECT (ID)`(:592), FK `CREATED_BY → USERS (ID)`(:593).

### 3.2 표준 구성 여섯 테이블

COURSE_LESSON (schema-h2.sql:145-154, ENT:168-179)

| 컬럼 | 타입 | NULL | 기본값 | 설명 |
|---|---|---|---|---|
| `ID` | UUID | N | - | |
| `COURSE_ID` | UUID | N | - | FK → `COURSE (ID)`(:594) |
| `TITLE` | VARCHAR(200) | N | - | 차시명 |
| `SORT_ORDER` | INTEGER | N | - | 정렬 순서 |
| `DURATION_SEC` | INTEGER | N | - | 재생 시간(초, 1 이상) |
| `CONTENT_URL` | VARCHAR(500) | Y | - | 콘텐츠 경로 |

제약: `PRIMARY KEY (ID)`, `UNIQUE (COURSE_ID, SORT_ORDER)`(:153).

COURSE_ASSIGNMENT (schema-h2.sql:157-166, ENT:181-193)

| 컬럼 | 타입 | NULL | 기본값 | 설명 |
|---|---|---|---|---|
| `ID` | UUID | N | - | |
| `COURSE_ID` | UUID | N | - | FK → `COURSE (ID)`(:595) |
| `TITLE` | VARCHAR(200) | N | - | 제목 |
| `DESCRIPTION` | TEXT | N | - | 설명 |
| `MAX_SCORE` | INTEGER | N | 100 | 만점(1~1000) |
| `REQUIRED` | BOOLEAN | N | TRUE | 수료 조건 포함 여부 |
| `SORT_ORDER` | INTEGER | N | 1 | 정렬 순서 |

제약: `PRIMARY KEY (ID)`. 정렬 순서에 유일 제약이 없다.

COURSE_EXAM (schema-h2.sql:169-179, ENT:195-208)

| 컬럼 | 타입 | NULL | 기본값 | 설명 |
|---|---|---|---|---|
| `ID` | UUID | N | - | |
| `COURSE_ID` | UUID | N | - | FK → `COURSE (ID)`(:596) |
| `TITLE` | VARCHAR(200) | N | - | 제목 |
| `TIME_LIMIT_MIN` | INTEGER | N | - | 제한 시간(분) |
| `PASS_SCORE` | INTEGER | N | - | 합격 점수(0~100 백분율) |
| `MAX_ATTEMPTS` | INTEGER | N | 1 | 최대 응시 횟수 |
| `REQUIRED` | BOOLEAN | N | TRUE | 수료 조건 포함 여부(합격 필요) |
| `SORT_ORDER` | INTEGER | N | 1 | 정렬 순서 |

제약: `PRIMARY KEY (ID)`. 정렬 순서에 유일 제약이 없다.

COURSE_EXAM_QUESTION (schema-h2.sql:182-193, ENT:210-223)

| 컬럼 | 타입 | NULL | 기본값 | 설명 |
|---|---|---|---|---|
| `ID` | UUID | N | - | |
| `COURSE_EXAM_ID` | UUID | N | - | FK → `COURSE_EXAM (ID)`(:597) |
| `TYPE` | VARCHAR(20) | N | - | `MULTIPLE`, `SHORT`, `ESSAY` |
| `QUESTION` | TEXT | N | - | 문항 |
| `CHOICES_JSON` | VARCHAR(H2), JSONB(PostgreSQL) | Y | - | 선택지(`MULTIPLE`) |
| `ANSWER` | VARCHAR(500) | Y | - | 정답(`MULTIPLE`, `SHORT`) |
| `POINTS` | INTEGER | N | - | 배점(1~100) |
| `SORT_ORDER` | INTEGER | N | - | 정렬 순서 |

제약: `PRIMARY KEY (ID)`, `UNIQUE (COURSE_EXAM_ID, SORT_ORDER)`(:192).

COURSE_SURVEY (schema-h2.sql:196-203, ENT:225-235)

| 컬럼 | 타입 | NULL | 기본값 | 설명 |
|---|---|---|---|---|
| `ID` | UUID | N | - | |
| `COURSE_ID` | UUID | N | - | FK → `COURSE (ID)`(:598) |
| `TITLE` | VARCHAR(200) | N | - | 제목 |
| `REQUIRED` | BOOLEAN | N | FALSE | 수료 조건 포함 여부 |
| `SORT_ORDER` | INTEGER | N | 1 | 정렬 순서 |

제약: `PRIMARY KEY (ID)`. 정렬 순서에 유일 제약이 없다.

COURSE_SURVEY_QUESTION (schema-h2.sql:206-215, ENT:237-248)

| 컬럼 | 타입 | NULL | 기본값 | 설명 |
|---|---|---|---|---|
| `ID` | UUID | N | - | |
| `COURSE_SURVEY_ID` | UUID | N | - | FK → `COURSE_SURVEY (ID)`(:599) |
| `TYPE` | VARCHAR(20) | N | - | `RATING`, `CHOICE`, `TEXT` |
| `QUESTION` | VARCHAR(500) | N | - | 문항 |
| `CHOICES_JSON` | VARCHAR(H2), JSONB(PostgreSQL) | Y | - | 선택지(`CHOICE`) |
| `SORT_ORDER` | INTEGER | N | - | 정렬 순서 |

제약: `PRIMARY KEY (ID)`, `UNIQUE (COURSE_SURVEY_ID, SORT_ORDER)`(:214).

### 3.3 스키마에서 확인한 것(구현에 영향을 준다)

- 값의 범위(0~100, 1~1000, 1 이상)를 지키는 CHECK 제약은 없다. 범위는 개발 모듈이 개발 항목을 등록할 때 검증한 값이 그대로 복제되어 지켜진다.
- `COURSE.SOURCE_PROJECT_ID`에 유일 제약이 없다. "이미 등록됨"은 코드로만 확인한다. 같은 프로젝트를 동시에 등록하는 요청은 `UNIQUE (CODE, VERSION_NO)` 위반으로만 중단된다(D13).
- `DEV_*` 테이블의 유일 제약은 `COURSE_*`와 동일하다(`DEV_LESSON`: schema-h2.sql:51, `DEV_EXAM_QUESTION`:95, `DEV_SURVEY_QUESTION`:120). 그래서 복제가 `COURSE_*`의 유일 제약을 위반하지 않는다.
- 과정을 참조하는 다른 테이블: `COURSE_DEV_PROJECT.TARGET_COURSE_ID → COURSE (ID)`(:581), `CLASS.COURSE_ID → COURSE (ID)`(:600). `CLASS`에는 `COURSE_VERSION INTEGER NOT NULL DEFAULT 1`(:221)과 `IX_CLASS_1 (COURSE_ID, COURSE_VERSION)`(:239)이 있다. `classCount`의 서브쿼리가 이 인덱스를 쓴다.
- 과정과 개발 프로젝트는 서로를 참조한다(SYS:198). 매퍼 테스트는 공지처럼 `SET REFERENTIAL_INTEGRITY FALSE`로 외래키를 끄고 필요한 행만 넣는다(NEWTEST:notice/repository/NoticeMapperTest.java:48-50).
- 차수 쪽 테이블 `ASSIGNMENT`(:310-321), `EXAM`(:367-380), `SURVEY`(:434-444)에는 `SORT_ORDER` 컬럼이 없다. 과정 과제, 시험, 설문의 정렬 순서는 차수로 복제되지 않는다.
- 과정과 표준 구성에는 삭제가 없다(ENT:146, API에 삭제 API 없음).

### 3.4 상태 enum과 전이

`CourseStatus { ACTIVE, DEPRECATED }`(API:1787, ENT:160).

| 전이 | 계기 | 근거 |
|---|---|---|
| (없음) → `ACTIVE` | ㉖ 과정 등록 | 컬럼 기본값 'ACTIVE'(ENT:160) |
| `ACTIVE` → `DEPRECATED` | ㉚ 사용 중단 | API:575-585 |
| `ACTIVE` → `DEPRECATED` | ㉖에서 `deprecatePrevious = true`(같은 코드의 이전 `ACTIVE` 버전 모두) | API:527, 539 |
| `DEPRECATED` → (없음) | 종료 상태이다. 되돌리는 API가 없다 | API 2장에 없음. V2:course/rest/CourseController.java:132 |

### 3.5 v2의 엔티티와 다른 점

| 항목 | v2 | NEW에서 |
|---|---|---|
| 클래스 이름과 위치 | `course.repository.entity.Course`, `CourseLesson` … | `course.repository.dto.CourseEntity`, `CourseLessonEntity` … (CLAUDE.md "이름") |
| 일시의 타입 | `OffsetDateTime`(V2:course/repository/entity/Course.java:44, 50, 53) | `Instant` |
| 불리언 컬럼 | `is_required`를 `resultMap`으로 `required`에 연결(V2XML:course/CourseAssignmentMapper.xml:11) | 컬럼이 `REQUIRED`라 `resultType`만 쓴다(NEWRES:application.yml:30 `map-underscore-to-camel-case`) |
| 목록 결과 | `CourseListRow extends Course`에 `classCount`(V2:course/repository/CourseListRow.java:11-13) | 테이블 엔티티를 상속하지 않는다. 8.4절 |
| 문항 유형 | `common.type.QuestionType`, `SurveyQuestionType` | 둘 자리가 정해지지 않았다(D11) |
| 기본값 | `versionNo = 1`, `defaultMinProgressRate = 80.00`, `status = ACTIVE`, `publishedAt = now`(Course.java:26, 38, 41, 44) | 동일하게 필드 초기값으로 둔다(`NoticeEntity`의 방식, NEW:notice/repository/dto/NoticeEntity.java:17-53) |
| 테이블과 컬럼 이름의 대소문자 | 소문자 | 대문자(CLAUDE.md "조회와 매퍼") |

---

## 4. 업무 규칙

| 번호 | 규칙 | 명세 | v2 구현(위치) | 이식할 때의 주의 |
|---|---|---|---|---|
| R1 | 등록은 승인된 프로젝트만 할 수 있다 | `APPROVED`가 아니면 400 `COMMON_INVALID_STATE`(API:534). UC-D09 사전 상태(UC:191) | `DevProjectService.publishCourse`가 확인한다(V2:development/service/DevProjectService.java:247-249). 과정 쪽은 확인하지 않는다(V2:course/service/CourseRegistrationService.java:33-34) | 프로젝트의 상태는 개발 모듈의 데이터이므로 개발 모듈이 확인한다 |
| R2 | 이미 등록한 프로젝트는 다시 등록할 수 없다 | 400 `COMMON_INVALID_STATE`(API:534). UC-D09 대안(UC:193) | `CourseRegistrationService.register`(:53-55)가 `CourseMapper.findIdBySourceProjectId`(V2XML:course/CourseMapper.xml:102-104)로 확인한다 | 과정 모듈이 확인한다. 유일 제약이 없어 동시 요청은 막지 못한다(R20) |
| R3 | 개정 대상 과정이 `DEPRECATED`이면 등록할 수 없다 | 400 `COMMON_INVALID_STATE`(API:534) | `register`(:56-60). 대상 과정을 찾지 못하면 오류 없이 진행한다(`.orElse(false)`, :58) | 찾지 못할 때의 처리는 D15 |
| R4 | 버전 번호 | 신규는 1, 개정은 같은 `code`의 `MAX(version_no) + 1`(API:538) | `register`(:71), `CourseMapper.maxVersionNo`(CourseMapper.xml:94-96, `COALESCE(MAX(version_no), 0)`) | 개정인지는 프로젝트의 `target_course_id`가 null이 아닌지로 판단한다(:56) |
| R5 | 과정 코드 | 신규는 `code = dev_course.code`(API:538). 개정은 대상 과정과 같은 코드(API:231) | `register`(:70) `draft.getCode()`를 그대로 쓴다. 개정의 코드 일치는 프로젝트 생성 때 확인한다(DevProjectService.java:121-123) | 과정 모듈은 받은 코드를 그대로 저장한다 |
| R6 | 이전 버전 사용 중단 | `deprecatePrevious = true`이면 같은 code의 이전 `ACTIVE` 버전을 `DEPRECATED`로 전환(API:527, 539) | `register`(:61-67). 같은 코드의 `ACTIVE` 과정을 모두 읽어(`findByCodeAndStatus`, CourseMapper.xml:98-100) 하나씩 `DEPRECATED`로 저장한다. **새 과정을 넣기 전에** 한다 | 순서를 지킨다. R3의 확인 뒤, 새 과정의 생성 전이다. 생성 뒤에 하면 새 과정까지 `DEPRECATED`가 된다 |
| R7 | 기본 최소 진도율 | 0~100, 기본 80(API:526) | 요청 값이 있으면 그 값, 없으면 엔티티의 기본값 `80.00`(register :75-77, Course.java:38) | 범위 검증은 `@Min(0) @Max(100)`(8.3절) |
| R8 | 과정의 내용 | `DEV_COURSE`의 과정명, 교육 목표, 설명으로 생성(API:537) | `register`(:72-74) | |
| R9 | 등록한 프로젝트, 등록자, 등록 일시 | `source_project_id`, `created_by`(등록자), `published_at`(등록 일시)(ENT:153, 161, 162) | `register`(:69, 78), `publishedAt`은 엔티티의 초기값(Course.java:44) | 등록자는 `UserContextUtil.getCurrentUserId()` |
| R10 | 표준 구성 복제 | `DEV_*`를 `COURSE_*`로 복제한다(새 UUIDv7)(API:537) | `copyCurriculum`(:83-148). 차시(제목, 정렬 순서, 재생 시간, 콘텐츠 경로), 과제(제목, 설명, 만점, 필수 여부, 정렬 순서), 시험(제목, 제한 시간, 합격 점수, 최대 응시 횟수, 필수 여부, 정렬 순서)과 문항(유형, 문항, 선택지, 정답, 배점, 정렬 순서), 설문(제목, 필수 여부, 정렬 순서)과 문항(유형, 문항, 선택지, 정렬 순서). 문항은 새로 생성한 시험, 설문의 ID를 참조한다(:117, 137) | 선택지는 JSON 문자열 그대로 복제한다 |
| R11 | 복제 건수 | `counts: {lessons, assignments, exams, examQuestions, surveys, surveyQuestions}`(API:531) | `copyCurriculum`의 반환(:146-147) | |
| R12 | 한 트랜잭션 | 과정 생성과 복제는 한 트랜잭션(API:537) | 클래스의 `@Transactional`(:37). 개발 모듈의 트랜잭션에 참여한다 | |
| R13 | 메타 정보 수정 | `title`, `objective`, `description`, `defaultMinProgressRate`만 수정한다(API:563-567) | `CourseService.update`(V2:course/service/CourseService.java:83-87) | 코드, 버전, 등록한 프로젝트, 등록 일시, 등록자는 저장 대상에서 뺀다(8.4절 `update`) |
| R14 | `DEPRECATED` 과정은 수정할 수 없다 | 400 `COMMON_INVALID_STATE`(API:573) | `update`(:80-82) | |
| R15 | 표준 구성은 변경할 수 없다 | API:567, 585, ENT:146 | 표준 구성을 수정하는 API가 없다 | 표준 구성의 update, delete 매퍼 메서드를 두지 않는다 |
| R16 | 사용 중단 | 이미 `DEPRECATED`이면 400 `COMMON_INVALID_STATE`(API:581). 이미 개설된 차수는 영향받지 않는다(API:584) | `CourseService.deprecate`(:92-101). 차수 테이블은 수정하지 않는다 | 응답은 `status = DEPRECATED`인 `CourseResponse`이다 |
| R17 | 목록의 조건, 정렬, 페이지 | `status`, `code`, `keyword`(1~50자), 정렬 `publishedAt`, `title`, `versionNo`(기본 `publishedAt desc`)(API:544-547) | `CourseService.list`(:47-57). `status`는 일치, `code`는 앞뒤 공백을 제거한 뒤 정확히 일치(:128-130), `keyword`는 과정명 또는 과정 코드의 부분 일치이고 대소문자를 구분하지 않는다(CourseMapper.xml:58-70, V2:common/PageRequest.java:43-51). 정렬은 필드 하나와 방향이고 2차 기준은 `c.id`(:40-41, 50) | D10, D19 |
| R18 | `classCount` | 응답 필드(API:550). 정의는 명세에 없다 | 그 과정 ID로 개설한 차수의 건수이다. 상태를 구분하지 않는다(CourseMapper.xml:75, 86-88). 과정 ID는 버전마다 다르므로 버전별 건수이다 | 표시용 값이므로 과정의 조회 SQL이 `CLASS`를 서브쿼리로 읽는다(7절) |
| R19 | 추출 | 형식 `xlsx`(기본), `csv`. 필터는 목록과 같고 페이징은 없다. 상한(예: 50,000건)을 초과하면 400. 대량 추출은 감사 로그(API:134-144) | `CourseService.export`(:104-118), `CsvFiles.export`(V2:common/CsvFiles.java:29-44). csv만 지원하고 상한 + 1건을 읽어 초과를 판단한다. 열은 `id, code, versionNo, title, status, defaultMinProgressRate, sourceProjectId, publishedAt, classCount`, 정렬은 등록 일시 내림차순, 파일은 UTF-8(BOM)과 CRLF, 이름은 `courses.csv`이다 | D8, D9 |
| R20 | 동시성 | 과정에 관한 락 규칙은 명세에 없다(7.4의 비관적 락은 수강 신청의 `CLASS` 행에 대한 것이다, API:1777) | 락을 쓰지 않는다. `update`는 상태 조건 없이 모든 컬럼을 저장한다(CourseMapper.xml:30-44). 수정과 사용 중단이 겹치면 나중에 저장한 쪽이 앞의 변경을 덮어쓴다 | NEW의 기준은 `update(entity, expectedStatus)`이고 변경된 행이 0이면 `invalidState`이다(NEW:notice/service/NoticeService.java:141-143, NEWRES:mapper/notice/NoticeMapper.xml:40-52) |
| R21 | 시스템 처리, 이력 | 7장의 시스템 처리 네 가지(API:1761-1777)에 과정은 없다. 과정의 변경 이력 테이블은 없다 | 없음 | 이력을 남기는 코드가 없다. 추출의 감사 로그만 해당한다(R19) |
| R22 | 캐시 | ㉖ 처리 3 "과정 목록 캐시를 무효화한다"(API:539) | 생략(CourseRegistrationService.java:66) | NEW에는 캐시가 없다. 공지의 명세에도 캐시 무효화가 있으나(API:1469, 1487) NEW의 공지 코드에는 없다(D14) |

과정의 규칙이 다른 모듈에서 적용되는 곳

| 규칙 | 명세 | v2 위치 |
|---|---|---|
| `DEPRECATED` 과정으로는 차수를 개설할 수 없다 | API:644, 661 | `ClassService.create`(V2:classes/service/ClassService.java:108-110) |
| 차수는 과정의 버전을 기록하고 최소 진도율의 기본값을 과정에서 가져온다 | API:650, 664 | `ClassService.create`(:116-117, 124-125) |
| 차수 개설 시 표준 구성을 복제한다(정답, 배점, 필수 여부 포함) | API:665-666 | `ClassService.copyLessons`(:304-316), `LearningCurriculumCopier.copyFromCourse`(V2:learning/service/LearningCurriculumCopier.java:44-97), `SurveyCurriculumCopier.copyFromCourse`(V2:survey/service/SurveyCurriculumCopier.java:36-64) |
| `DEPRECATED` 과정은 개정 대상이 될 수 없다 | API:235, 242 | `DevProjectService.create`(V2:development/service/DevProjectService.java:118-120) |
| 신규 프로젝트의 과정 코드는 기존 과정과 중복될 수 없다 | API:231, 241 | `DevProjectService.create`(:124-126) → `CourseLookup.existsByCode`(V2:course/service/CourseLookup.java:31-33) |
| 과정을 등록한 프로젝트는 삭제할 수 없다 | API:290 | `DevProjectService.delete`(:195) → `CourseLookup.publishedCourseId`(:36-38) |

---

## 5. v2와 현재 명세의 차이

### 5.1 v2가 명세와 다른 것 (이식할 때 명세를 따른다)

| 번호 | 항목 | v2 | 명세 |
|---|---|---|---|
| 1 | 오류 코드의 접두어 | `INVALID_STATE`, `NOT_FOUND`, `FORBIDDEN`, `VALIDATION_FAILED`(V2:common/ErrorCode.java, V2:course/rest/CourseController.java:58, 98, 115) | `COMMON_` 접두어(API:67, 74-97) |
| 2 | 404의 `details` | 찾으려던 ID가 없다(`ApiException::notFound`, V2:course/service/CourseService.java:121, V2:development/service/DevProjectService.java:246) | 찾으려던 대상의 ID(API:97) |
| 3 | 403의 `details.permission` | 없다(V2:security/PermissionAdvisorConfig.java) | 필요한 권한(API:95) |
| 4 | `errors[]`의 항목 | `{field, reason}`(V2:common/ErrorResponse.java) | `{field, value, code, reason}`(API:70) |
| 5 | 메시지 | 한국어 문장을 코드에 직접 적는다(CourseService.java:81, 96; CourseRegistrationService.java:54, 59; DevProjectService.java:248) | `Accept-Language`에 따라 한국어 또는 영어(API:68) |
| 6 | 응답의 불리언 이름 | `isRequired`(V2:course/service/dto/CourseAssignmentResponse.java:31, CourseExamResponse.java:36, CourseSurveyResponse.java:27) | `required`(API:406, 439, 510) |
| 7 | 컬럼 이름 | `is_required`(V2XML:course/CourseAssignmentMapper.xml:11, 16, 30; CourseExamMapper.xml:12, 17, 32; CourseSurveyMapper.xml:9, 14, 26) | `required`(ENT:190, 205, 232; NEWRES:db/schema-h2.sql:163, 176, 200) |
| 8 | 일시의 타입 | `OffsetDateTime`(V2:course/repository/entity/Course.java:44; CourseResponse.java:58) | 응답은 항상 UTC(API:11). NEW는 `Instant` |
| 9 | ㉖의 응답 | `CourseResponse`의 모든 필드와 `classCount: 0`, `counts`(CourseRegistrationService.java:80; CourseResponse.java:79-83) | `id, code, versionNo, title, status, publishedAt`과 `counts`(API:530-531) → D6 |
| 10 | ㉖의 본문 | 생략할 수 있다(`@RequestBody(required = false)`, V2:development/rest/CourseDevProjectController.java:97). Service가 `request != null`을 확인한다(CourseRegistrationService.java:61, 75) | 두 필드가 선택이라고만 적는다(API:526-527) → D16 |
| 11 | ㉖의 접근 범위 | 프로젝트의 범위를 판단하지 않는다(DevProjectService.java:241-246) | SYS의 API 표는 "전체"(SYS:238) → D3 |
| 12 | ㉗ `keyword` | 빈 문자열(길이 0)은 길이 오류이다(`@Size(min = 1, max = 50)`, V2:course/service/dto/CourseFilter.java:21). 공백뿐인 검색어는 길이 검증을 통과한 뒤 조건을 적용하지 않는다(V2:common/PageRequest.java:44-46). 과정명 또는 과정 코드에서 찾는다(CourseMapper.xml:66-68) | "1~50자"만 적는다(API:546) → D10 |
| 13 | ㉗ 정렬 오류 | `errors[].field = sort`에 문장만 담는다(V2:common/SortablePageRequest.java:24-34) | 사유 코드 `COMMON_SORT_NOT_ALLOWED`(API:109) |
| 14 | ㉗ `page`, `size` 검증 | Service가 직접 확인한다(V2:common/PageRequest.java:30-39) | 사유 코드 `COMMON_MIN`, `COMMON_MAX`(API:60, 105) |
| 15 | 범위 검증의 사유 코드 | `@DecimalMin("0") @DecimalMax("100")`(V2:course/service/dto/CoursePublishRequest.java:18-19; CourseUpdateRequest.java:37-38) | `COMMON_MIN`, `COMMON_MAX`(API:105). NEW의 변환 규칙은 8.3절 |
| 16 | ㉞ 형식 | csv만 지원한다. 생략하면 csv이고 xlsx는 400이다(V2:common/CsvFiles.java:31-33; CourseExportRequest.java:12-13) | `xlsx`(기본), `csv`(API:134) → D8 |
| 17 | ㉞ 상한 초과의 오류 | `format` 필드의 검증 오류로 반환한다(CsvFiles.java:34-36) | `400 COMMON_VALIDATION_FAILED`만 적는다(API:141) → D8 |
| 18 | ㉞ 감사 로그 | 생략(CourseService.java:115) | 대량 추출은 감사 로그를 남긴다(API:144) → D8 |
| 19 | ㉖ 캐시 무효화 | 생략(CourseRegistrationService.java:66) | 과정 목록 캐시를 무효화한다(API:539) → D14 |
| 20 | Service 간 호출의 권한 | `CourseCurriculumReader`, `CourseLookup`은 권한 선언이 없는 내부 컴포넌트이다(V2:course/service/CourseCurriculumReader.java:25-31; CourseLookup.java:15-21) | 호출받는 Service가 현재 사용자 기준으로 동일하게 확인하고 확인을 면제하는 경로를 두지 않는다(API:119) → D2 |
| 21 | 차수 개설의 담당자(차수 범위) | `operatorId`, `instructorId` 한 명씩(V2:classes/service/ClassService.java:112-113, 128-129) | `operatorIds`, `instructorIds`(API:652-653) |
| 22 | 복제한 일정의 시간대(학습, 설문 범위) | `Asia/Seoul` 상수(V2:learning/service/LearningCurriculumCopier.java:36; V2:survey/service/SurveyCurriculumCopier.java:30) | NEW는 시간대를 상수로 적지 않는다(CLAUDE.md "요청의 언어와 시간대") |

### 5.2 v2가 명세와 일치하는 것 (업무 로직을 그대로 가져온다)

- 접근 범위가 없고 권한만 확인한다(CourseService.java:34 주석, API:1552).
- 권한 코드와 기본 역할의 부여(PermissionCatalog.java:42, 67-79, API:1568, 1594-1596).
- 버전 계산, 이미 등록됨, 개정 대상 `DEPRECATED`, `deprecatePrevious`, 기본 최소 진도율 80, 표준 구성 복제와 건수(4절 R2~R11).
- `DEPRECATED` 과정의 수정과 재중단 요청에 400 오류를 반환한다(R14, R16).
- 목록의 필터와 정렬 필드, 기본 정렬 `publishedAt desc`(R17).
- 추출의 상한 50,000건과 `Content-Disposition: attachment`(CsvFiles.java:21, 41).

### 5.3 명세가 정하지 않았고 v2가 정한 것 (그대로 따를지 정한다)

| 항목 | v2 | 결정 |
|---|---|---|
| `keyword`가 찾는 필드 | 과정명 또는 과정 코드 | D10 |
| `code`의 일치 방식 | 앞뒤 공백 제거 뒤 정확히 일치 | D10 |
| `classCount`의 정의 | 그 과정 ID로 개설한 차수의 건수(상태 무관) | 그대로 따른다(제안) |
| 표준 구성 응답의 필드와 순서 | 2.7절. `ORDER BY sort_order, id` | 그대로 따르되 `isRequired`는 `required`로 |
| ㉘의 시험 문항 정답 | 포함한다(CourseController.java:92) | D7 |
| 추출의 열, 정렬, 파일 이름 | R19 | D9 |
| 정렬의 2차 기준 | `c.id` 오름차순 | D19 |
| 개정 대상 과정이 없을 때 | 오류 없이 진행 | D15 |
| ㉙, ㉚의 응답에 `classCount` | 포함한다(`countClasses`를 다시 조회, CourseService.java:124-126) | 포함한다(명세의 `CourseResponse`는 ㉗과 같은 필드) |

### 5.4 v2의 구현 방식이 NEW의 기준(CLAUDE.md, 공지 모듈)과 다른 것

| 번호 | v2 | NEW의 기준 |
|---|---|---|
| 23 | `update`가 상태 조건 없이 모든 컬럼을 저장한다(V2:course/repository/CourseMapper.java:21-27; CourseMapper.xml:30-44) | `update(entity, expectedStatus)`. 변경하지 않는 컬럼은 저장하지 않는다 |
| 24 | Controller에서 검증한다(`@Valid`, CourseController.java:64, 84, 123) | Service에서 검증한다(`@Validated`, `@Valid`, ID에 `@NotNull`) |
| 25 | 단건 조회가 `Optional`(CourseMapper.java:31), 매퍼에 default 메서드(:22-25), 쓰지 않는 매퍼 메서드(`deleteById`, 표준 구성의 `update`, `deleteById`, `findById`, `countBy…`, `deleteBy…`) | 엔티티를 그대로 반환하고 Service가 null을 확인한다. 매퍼에 코드를 두지 않는다. 쓰지 않는 메서드는 두지 않는다 |
| 26 | `CourseListRow extends Course`(CourseListRow.java:11) | 조회 결과는 테이블 엔티티를 상속하지 않는다 |
| 27 | DTO에 변환 메서드(`of`, `detail`, `from`)와 `@AllArgsConstructor`, 클래스 단위 `@JsonInclude(NON_NULL)`(CourseResponse.java:20-25, 79-92) | DTO는 값만 담고 Service의 `toResponse`가 setter로 채운다 |
| 28 | Service가 `ResponseEntity<byte[]>`를 반환한다(CourseService.java:106) | Service는 웹의 타입을 알지 않는다(D8) |
| 29 | 권한을 문자열로 적는다(`@RequirePermission("course:read")`), `Access`를 주입한다(CourseRegistrationService.java:48, 78) | `CoursePermissions` 상수, `UserContextUtil.getCurrentUserId()` |
| 30 | `resultMap`, 소문자 SQL, 컬럼을 한 줄에 나열, 정렬을 문자열로 끼워 넣는다(`ORDER BY ${p.orderBy}`, CourseMapper.xml:78) | `resultType`, 대문자 SQL, 컬럼은 한 줄에 하나, 정렬은 enum과 `<choose>` |
| 31 | 과정 상세가 시험, 설문마다 문항을 한 번씩 조회한다(CourseService.java:68-71) | 과정 ID로 한 번에 읽어 Service에서 묶는 것을 제안한다(8.4절) |
| 32 | 과정명의 앞뒤 공백을 제거하지 않는다(CourseService.java:83) | 공지는 제거한다(NEW:notice/service/NoticeService.java:112, 157) → D17 |
| 33 | Service가 셋으로 나뉘고(`CourseService`, `CourseRegistrationService`) 내부 컴포넌트가 둘이다(`CourseCurriculumReader`, `CourseLookup`) | Service는 API의 묶음에 맞춘다. 다른 모듈은 Service에 묻는다(8.1절) |

### 5.5 명세와 NEW의 기준이 서로 다른 곳 (v2와 무관하다. 기준의 순서대로 CLAUDE.md, 공지 모듈을 따른다)

- 검증의 위치: 명세는 "Controller는 토큰 인증과 입력 검증만 맡는다"(API:117). CLAUDE.md는 요청 객체의 검증을 Service에서 한다.
- PUT의 누락된 필드: 명세는 수정 가능한 필드가 하나라도 누락되면 400이라고 적는다(API:19). CLAUDE.md는 누락된 선택 필드를 기본값이나 null로 저장한다. ㉙에서는 `objective`, `description`이 누락된 경우 null로 저장한다. v2도 같다.
- `COMMON_INVALID_STATE`의 `details`: 명세의 표는 "-"이다(API:77). 공지는 `noticeId`를 담는다(NEW:notice/common/NoticeExceptions.java:24-26). → D5

---

## 6. 접근 제어 정리

과정에는 데이터 접근 범위가 없다(API:1552). 그래서 두 단계 가운데 1단계(권한)만 있고, "범위 밖일 때의 응답"이 생기는 경우가 없다. 404는 대상이 없을 때만 난다.

| API | 권한 확인 | 데이터 접근 판단 | 범위 밖일 때의 응답 |
|---|---|---|---|
| ㉖ 과정 등록 | `course:publish`. 개발 모듈의 Service와 과정 Service가 각각 확인한다(v2: DevProjectService.java:244, CourseRegistrationService.java:51) | 과정에는 없다. 프로젝트 쪽은 v2가 판단하지 않는다(프로젝트를 매퍼로 바로 읽는다, DevProjectService.java:246). SYS의 표는 "전체"(SYS:238) | 적용한다면 프로젝트가 없을 때와 같은 404(`details.courseDevProjectId`). → D3 |
| ㉗ 과정 목록 | `course:read` | 없다. 조회 조건을 현재 사용자의 범위로 한정하지 않는다 | 해당 없음 |
| ㉘ 과정 상세 | `course:read` | 없다 | 해당 없음. 없는 과정은 404(`details.courseId`) |
| ㉙ 메타 정보 수정 | `course:update` | 없다 | 해당 없음. 없는 과정은 404 |
| ㉚ 사용 중단 | `course:deprecate` | 없다 | 해당 없음. 없는 과정은 404 |
| ㉞ 목록 추출 | `course:export` | 없다 | 해당 없음 |

- 권한이 없으면 403 `COMMON_FORBIDDEN`이고 `details.permission`에 필요한 권한을 담는다(API:95, 1544). NEW에서는 `@RequirePermission`과 `PermissionDeniedHandler`가 한다.
- 실행 순서는 권한 확인, 요청 객체 검증, (데이터 접근 확인), 업무 규칙 검증이다(CLAUDE.md "검증"). 권한이 없으면 입력 오류가 있어도 403이다(공지의 테스트: NEWTEST:notice/service/NoticeServiceTest.java:516).
- 목록의 조회 조건 한정: 하지 않는다. `CourseQueryCriteria`에는 공지의 `operatorId`(NEW:notice/repository/dto/NoticeQueryCriteria.java:19-20) 같은 범위 필드를 두지 않는다. v2도 필터만 넘긴다(CourseService.java:54-55).
- 역할을 직접 확인하는 곳이 없다. 6.2는 역할을 직접 확인하는 것을 전체 범위 판단으로 한정하는데(API:1540) 과정에는 전체 범위 판단이 없다. 그래서 `isNoticeManager()`에 해당하는 메서드가 필요 없다. `CourseAccessChecker`를 둘지는 D4.
- 다른 모듈이 과정 Service를 호출할 때도 과정 Service의 권한 확인이 그대로 적용된다(API:119, CLAUDE.md "보조 클래스"). 공지가 `ClassService.isOperator`를 호출할 때 `class:read`가 확인되는 것과 같다(NEW:classes/service/ClassService.java:34-38). 그래서 공지의 E2E 사용자는 `class:read`도 갖는다(NEWTEST:notice/NoticeE2ETest.java:42-44). 과정을 읽는 다른 모듈의 사용자에게는 `course:read`가 필요하다(D2).

---

## 7. 다른 모듈과의 관계

### 7.1 (a) 과정이 다른 모듈에 묻거나 시키는 것

v2의 `course` 패키지는 다른 업무 모듈을 import하지 않는다(`common`, `security`, 자기 패키지뿐임을 검색으로 확인했다). 다른 모듈의 Service를 호출하는 곳이 없다.

| 대상 | 무엇을 | v2 위치 | NEW에서 |
|---|---|---|---|
| 차수(`CLASS` 테이블) | `classCount`. 그 과정으로 개설한 차수의 건수 | SQL로 직접 읽는다(V2XML:course/CourseMapper.xml:75, 86-88) | 표시용 값이므로 과정의 조회 SQL이 `CLASS`를 서브쿼리로 읽는다(CLAUDE.md "보조 클래스"의 조인 규칙). 공지에 선례가 있다. 게시된 공지의 조회가 `CLASS`를 조인해 차수 이름을 읽고(NEWRES:mapper/notice/PublishedNoticeMapper.xml:35, 40), 이력 조회가 `USERS`를 조인해 변경자 이름을 읽는다(NEWRES:mapper/notice/NoticeMapper.xml:161-163). `ClassService`를 호출하지 않는다. 호출하면 차수가 과정을 호출하는 방향과 순환한다 |
| 보안 | 현재 사용자의 ID(등록자) | `access.myId()`(V2:course/service/CourseRegistrationService.java:78) | `UserContextUtil.getCurrentUserId()` |
| 공통 | 추출 파일 생성, 선택지 JSON 변환, 문항 유형 enum | `CsvFiles`, `ChoicesJson`, `common.type.QuestionType`, `SurveyQuestionType` | NEW에 없다(D8, D11, D12) |
| 개발 | 없다 | v2에서도 과정은 개발 모듈을 호출하지 않는다 | 없어야 한다(7.3절) |

### 7.2 (b) 다른 모듈이 과정에 묻거나 시키는 것

v2에서 과정 커리큘럼(`CourseCurriculumReader`)을 쓰는 곳은 아래 다섯 곳이 전부이다(V2 전체를 검색했다. `course` 패키지 밖에서 `com.example.lms.course`를 import하는 파일은 여섯 개이다: `ClassService`, `CourseDevProjectController`, `DevCurriculumSupport`, `DevProjectService`, `LearningCurriculumCopier`, `SurveyCurriculumCopier`).

| 번호 | 호출하는 쪽 | 읽는 것 | v2 위치 | 용도 |
|---|---|---|---|---|
| 1 | 차수 `ClassService.create` | `course(courseId)`: 존재, `status`, `versionNo`, `defaultMinProgressRate` | V2:classes/service/ClassService.java:73, 104-110, 116-117, 124-125 | 차수 개설의 사전 확인과 값 |
| 1 | 차수 `ClassService.copyLessons` | `lessons(courseId)`: 제목, 정렬 순서, 재생 시간, 콘텐츠 경로 | :304-316 | 표준 차시를 `LESSON`으로 복제 |
| 2 | 학습 `LearningCurriculumCopier.copyFromCourse` | `assignments(courseId)`: 제목, 설명, 만점, 필수 여부. `exams(courseId)`: 제목, 제한 시간, 합격 점수, 최대 응시 횟수, 필수 여부. `examQuestions(courseExamId)`: 유형, 문항, 선택지, 정답, 배점, 정렬 순서 | V2:learning/service/LearningCurriculumCopier.java:39, 52-62, 66-90 | 과제, 시험, 시험 문항을 차수로 복제. 과제와 시험의 정렬 순서는 복제하지 않는다 |
| 3 | 설문 `SurveyCurriculumCopier.copyFromCourse` | `surveys(courseId)`: 제목, 필수 여부. `surveyQuestions(courseSurveyId)`: 유형, 문항, 선택지, 정렬 순서 | V2:survey/service/SurveyCurriculumCopier.java:32, 43-62 | 설문, 설문 문항을 차수로 복제 |
| 4 | 개발 `DevCurriculumSupport.copyFromCourse` | 여섯 가지 전부 | V2:development/service/DevCurriculumSupport.java:55, 121-180 | 개정 프로젝트를 생성할 때 `COURSE_*`를 `DEV_*`로 복사(API:248) |
| 5 | 과정 `CourseService.get` | 여섯 가지 전부 | V2:course/service/CourseService.java:44, 60-74 | ㉘ 과정 상세 |

차수 개설의 복제는 v2에서 차수 모듈의 확장점 `CurriculumCopier`(V2:classes/service/CurriculumCopier.java:11-18)를 학습과 설문 모듈이 구현하고, `ClassService.create`가 목록으로 주입받아 호출하는 방식이다(ClassService.java:74, 137-139).

커리큘럼 밖에서 과정에 묻거나 시키는 것

| 번호 | 호출하는 쪽 | 무엇을 왜 | v2 위치 | NEW에서 필요한 것(제안) |
|---|---|---|---|---|
| 6 | 개발 `DevProjectService.publishCourse` | 과정 등록을 시킨다. 승인된 프로젝트의 개발과정과 개발 커리큘럼을 `CourseDraft`(V2:course/service/CourseDraft.java)로 변환해 넘긴다 | DevProjectService.java:250, `DevCurriculumSupport.toDraft`(:183-203) → `CourseRegistrationService.register` | `CourseService.publish`(8.2절, D1) |
| 7 | 개발 `DevProjectService.create` | 개정 대상 과정을 읽는다. 없으면 404, `DEPRECATED`이면 400, 코드가 다르면 검증 오류 | :113-123 → `CourseLookup.course` | `CourseService.get(targetCourseId)` 한 번으로 상태, 코드, 복사할 표준 구성을 모두 얻는다(번호 4와 합친다) |
| 8 | 개발 `DevProjectService.create` | 신규 프로젝트의 과정 코드를 쓰는 과정이 있는지 묻는다(버전, 상태 무관). 있으면 `COMMON_DUPLICATE_CODE` | :124-126 → `CourseLookup.existsByCode` | 판단 메서드(8.2절 `isCodeUsed`) |
| 9 | 개발 `DevProjectService.delete` | 이미 과정을 등록한 프로젝트인지 묻는다. 등록했으면 삭제할 수 없다 | :195 → `CourseLookup.publishedCourseId` | 판단 메서드(8.2절 `isPublished`) |
| 10 | 개발 `DevProjectService.list`, `toResponse` | 프로젝트로 등록한 과정의 ID(`publishedCourseId`) | :97, 305 → `CourseLookup.publishedCourseIds`, `publishedCourseId` | 표시용 값이다. 개발 모듈의 조회 SQL이 `COURSE`를 서브쿼리로 읽는다(`SELECT C.ID FROM COURSE C WHERE C.SOURCE_PROJECT_ID = P.ID`). 과정 Service에 메서드가 필요 없다 |
| 11 | 개발 `CourseDevProjectController` | 과정의 DTO(`CoursePublishRequest`, `CourseResponse`)를 요청과 응답으로 쓴다 | V2:development/rest/CourseDevProjectController.java:96-98 | ㉖의 응답은 `CourseResponse`이다(API:530). 개발 모듈의 Controller가 과정의 DTO를 쓴다 |

NEW에는 지금 과정을 호출하는 코드가 없다(`course`, `development`, `learning`, `survey` 패키지가 없고 `classes`에는 `isOperator`뿐이다).

기본 역할로 호출 경로를 확인한 결과(API:1594-1596): 개정 프로젝트 생성은 `COURSE_DEVELOPER`나 `COURSE_DEV_MANAGER`가 하고 둘 다 `course:read`가 있다. 과정 등록과 프로젝트 삭제는 `COURSE_DEV_MANAGER`가 하고 `course:read`, `course:publish`가 있다. 차수 개설은 `COURSE_MANAGER`가 하고 `course:read`가 있다. 그래서 다른 모듈이 호출하는 조회와 판단의 권한을 `course:read`로 두면 기본 역할에서는 403이 나지 않는다. 직접 구성한 역할(예: `class:create`는 있고 `course:read`는 없는 역할)은 차수 개설에서 403(`details.permission = course:read`)이 된다. 명세 1.4(API:119)가 정한 동작이다.

### 7.3 (c) 순환 의존

- 데이터는 서로를 참조한다. `COURSE.SOURCE_PROJECT_ID → COURSE_DEV_PROJECT`, `COURSE_DEV_PROJECT.TARGET_COURSE_ID → COURSE`(schema-h2.sql:581, 592, SYS:198).
- v2의 코드는 한 방향이다. development → course, classes → course, learning → course와 classes, survey → course와 classes. course는 어느 업무 모듈도 호출하지 않는다.
- 순환이 생길 수 있는 곳과 피하는 방법
  1. ㉖의 흐름을 과정 Service가 맡으면(프로젝트와 개발 커리큘럼을 개발 Service에서 읽으면) course → development가 생긴다. 개발 모듈은 번호 7, 8, 9 때문에 이미 course를 호출하므로 두 Service가 서로를 주입하게 된다. v2처럼 개발 모듈이 흐름을 맡고 과정에는 "이 내용으로 과정을 생성하라"만 시킨다(D1).
  2. `classCount`를 `ClassService`에 물으면 course → classes가 생기고 차수 개설의 classes → course와 순환한다. 표시용 값이므로 SQL의 서브쿼리로 읽는다.
  3. 과정의 입력 객체가 개발 모듈의 DTO나 엔티티를 받으면 패키지 수준의 순환이 생긴다. 과정이 소유한 타입으로 받는다(D1).
- 오케스트레이션 메모(`C:\Users\wharu\AppData\Local\Temp\claude\s\873004704476\scratchpad\peek\ORCHESTRATION.md`:46)의 잠정 방향 "identity ← course ← development; course ← classes"와 일치한다.

---

## 8. 목표 구조 제안

기준은 CLAUDE.md, 공지 모듈(`NEW:notice`)과 그 테스트이다. NOTES와 NEW에 `PORTING-GUIDE.md`는 아직 없다(2026-12-25 확인). 아래는 제안이며 D 번호가 붙은 곳은 결정에 따라 달라진다.

### 8.1 패키지와 클래스

```
com.example.lms.course
├─ common
│   ├─ CoursePermissions        READ, UPDATE, EXPORT, PUBLISH, DEPRECATE ("course:read" …)
│   └─ CourseExceptions         notFound(courseId), invalidState(courseId) … (static)
├─ rest
│   └─ CourseController         /courses: search, export, get, update, deprecate
├─ service
│   ├─ CourseService
│   └─ dto
│       ├─ CourseSearchRequest, CourseExportRequest, CourseUpdateRequest
│       ├─ CoursePublishRequest, (등록할 내용을 담는 입력 객체. 이름은 D1)
│       ├─ CourseResponse, (counts를 담는 객체)
│       ├─ CourseLessonResponse, CourseAssignmentResponse
│       ├─ CourseExamResponse, CourseExamQuestionResponse
│       ├─ CourseSurveyResponse, CourseSurveyQuestionResponse
│       └─ CourseSort
└─ repository
    ├─ CourseMapper
    └─ dto
        ├─ CourseEntity
        ├─ CourseLessonEntity, CourseAssignmentEntity
        ├─ CourseExamEntity, CourseExamQuestionEntity
        ├─ CourseSurveyEntity, CourseSurveyQuestionEntity
        ├─ CourseQueryCriteria
        └─ CourseStatus (문항 유형 enum의 자리는 D11)

resources/mapper/course/CourseMapper.xml
```

- Service는 하나이다. API의 묶음이 `/courses` 하나이기 때문이다(CLAUDE.md "Controller와 Service"). v2의 `CourseRegistrationService`, `CourseCurriculumReader`, `CourseLookup`은 `CourseService`의 공개 메서드로 합친다. 다른 모듈은 Service에 묻는다는 기준과, 모든 공개 메서드에 권한을 선언한다는 기준을 함께 지키는 방법이다.
- Controller도 하나이다. ㉖은 경로가 `/course-dev-projects` 아래이므로 개발 모듈의 Controller에 두고(CLAUDE.md "Controller는 경로를 따른다". 공지의 읽음 처리가 선례이다, NEW:notice/rest/NoticeController.java:126-128) 과정 모듈에는 Controller 메서드를 두지 않는다.
- `CourseErrorCode`와 `messages/course.properties`는 두지 않는다. 명세에 `COURSE_` 코드가 없다(API:67). 그래서 `NEWRES:application.yml:6`의 `spring.messages.basename`도 수정하지 않는다(D5). 오류 코드 enum을 추가하면 `ErrorCodeTest`가 그 코드의 한국어, 영어 메시지를 함께 확인한다(`com.example.lms` 아래의 `ErrorCode` 구현 enum을 모두 찾는다, NEWTEST:common/error/ErrorCodeTest.java:16-41, 53-65).
- `CourseAccessChecker`는 두지 않는 것을 제안한다(D4).
- 과정 범위 밖에서 수정이 필요한 공용 파일: `NEW:common/web/OpenApiConfig.java`(태그 상수와 설명. 34-52줄, 61-63줄이 공지의 예이다). 여러 에이전트가 같은 파일을 수정하게 되므로 조율이 필요하다. 이 파일에 태그를 추가하면 공지의 문서 테스트에 영향이 있을 수 있다(8.6절).

### 8.2 Service의 공개 메서드

```java
@Service @Validated @RequiredArgsConstructor @Transactional
public class CourseService {

    private final CourseMapper mapper;

    @RequirePermission(CoursePermissions.READ)      @Transactional(readOnly = true)
    public PageResponse<CourseResponse> search(@Valid CourseSearchRequest request)            // ㉗

    @RequirePermission(CoursePermissions.READ)      @Transactional(readOnly = true)
    public CourseResponse get(@NotNull UUID courseId)                                         // ㉘. 다른 모듈의 복제 원본

    @RequirePermission(CoursePermissions.UPDATE)
    public CourseResponse update(@NotNull UUID courseId, @Valid CourseUpdateRequest request)  // ㉙

    @RequirePermission(CoursePermissions.DEPRECATE)
    public CourseResponse deprecate(@NotNull UUID courseId)                                   // ㉚

    @RequirePermission(CoursePermissions.EXPORT)    @Transactional(readOnly = true)
    public (반환 형식은 D8) export(@Valid CourseExportRequest request)                         // ㉞

    @RequirePermission(CoursePermissions.PUBLISH)
    public CourseResponse publish(@Valid (등록할 내용) source, @Valid CoursePublishRequest request)  // ㉖. 개발 모듈이 호출한다(D1)

    @RequirePermission(CoursePermissions.READ)      @Transactional(readOnly = true)
    public boolean isCodeUsed(@NotBlank String code)                                          // 개발 ②(D2)

    @RequirePermission(CoursePermissions.READ)      @Transactional(readOnly = true)
    public boolean isPublished(@NotNull UUID courseDevProjectId)                              // 개발 ⑥(D2)
}
```

- Controller와 Service의 메서드 이름을 같게 한다: `search`, `export`, `get`, `update`, `deprecate`. ㉖은 개발 모듈의 `publishCourse`가 과정의 `publish`를 호출한다.
- 같은 클래스의 공개 메서드끼리 호출하지 않는다. `publish`의 "이미 등록됨" 확인과 `isPublished`는 같은 매퍼 메서드를 각각 호출한다.
- private 메서드(공지와 같은 이름): `createQueryCriteria(request)`, `findCourseOrThrow(courseId)`, `update(request, course)`(수정 일시를 넣고 `mapper.update(course, course.getStatus())`), `updateStatus(course, to)`(조회했을 때의 상태를 잡아 두고 `mapper.update(course, from)`), `toResponse(course)`, 표준 구성의 변환 메서드(`toLessonResponse` 등).
- 본문은 단계 주석으로 나눈다. `update`의 예:

```java
//1. 조회
CourseEntity course = findCourseOrThrow(courseId);

//2. 요청 검증
if (course.isDeprecated()) {
    throw CourseExceptions.invalidState(courseId);
}

//3. 수정
if (update(request, course) == 0) {
    throw CourseExceptions.invalidState(courseId);
}

//4. 응답 생성 및 반환
return toResponse(course);
```

- `deprecate`도 같은 모양이다. 이미 `DEPRECATED`이면 `invalidState`, `updateStatus(course, CourseStatus.DEPRECATED) == 0`이면 `invalidState`(조회한 뒤 다른 요청이 상태를 변경한 경우). 공지의 게시, 보관과 달리 `CourseResponse`를 반환한다(API:578).
- `publish`의 순서(v2의 순서를 유지한다, 4절 R2~R11): ① 이미 등록한 프로젝트인지 확인 ② 개정이면 대상 과정의 상태 확인 ③ `deprecatePrevious`이면 같은 코드의 `ACTIVE` 과정을 `DEPRECATED`로 변경 ④ 버전을 계산해 과정 생성 ⑤ 표준 구성 복제 ⑥ 건수를 담아 응답. ③에서 변경된 행이 0인 과정은 다른 요청이 이미 `DEPRECATED`로 변경한 것이므로 오류로 다루지 않는다.
- `get`은 과정과 표준 구성을 한 트랜잭션에서 읽는다. 다른 모듈(차수 개설, 개정 프로젝트 생성)의 쓰기 트랜잭션 안에서 호출되면 그 트랜잭션에 참여한다.

### 8.3 요청, 응답 DTO

요청 DTO는 `@Data @NoArgsConstructor`(본문)나 `@Getter @Setter`(쿼리)이고 `@AllArgsConstructor`를 붙이지 않는다(CLAUDE.md "요청 DTO의 기본값").

| DTO | 필드와 검증 |
|---|---|
| `CourseSearchRequest` | `CourseStatus status`, `String code`, `@Size(max = 50) String keyword`, `@Min(0) int page = 0`, `@Min(1) @Max(100) int size = 20`, `@SortOptions(CourseSort.class) List<String> sort` (공지의 모양: NEW:notice/service/dto/NoticeSearchRequest.java:31-59) |
| `CourseExportRequest` | `CourseStatus status`, `String code`, `@Size(max = 50) String keyword`, `format`(타입과 검증은 D8). v2처럼 `CourseFilter`를 상속하는 방식(V2:course/service/dto/CourseFilter.java)은 공지에 선례가 없으므로 필드를 각각 둔다 |
| `CourseUpdateRequest` | `@NotBlank @Size(max = 200) String title`, `@Size(max = 5000) String objective`, `@Size(max = 10000) String description`, `@NotNull @Min(0) @Max(100) BigDecimal defaultMinProgressRate` |
| `CoursePublishRequest` | `@Min(0) @Max(100) BigDecimal defaultMinProgressRate`(누락된 경우 80, D16), `boolean deprecatePrevious`(기본형. 누락된 경우 false) |
| `CourseSort` | `PUBLISHED_AT_DESC(true, "publishedAt,desc")`, `PUBLISHED_AT_ASC`, `TITLE_ASC`, `TITLE_DESC`, `VERSION_NO_ASC`, `VERSION_NO_DESC`. 명세의 세 필드(API:547)와 두 방향(API:33)의 조합이다. 모양은 `NoticeSort`(NEW:notice/service/dto/NoticeSort.java:9-21)이고, 값이 여러 개인 선례는 `PublishedNoticeSort`이다(NEW:notice/service/dto/PublishedNoticeSort.java:13-15, XML의 `<choose>`는 NEWRES:mapper/notice/PublishedNoticeMapper.xml:43-50). 요청은 enum 하나의 `orders`와 순서까지 일치해야 하고 방향을 생략하면 asc이다(NEW:common/paging/SortValidator.java:29-43, 74-100). `sort` 파라미터의 문서(허용 조합, 기본값)는 `@SortOptions`에서 자동으로 생성된다(NEW:common/paging/SortOptionsOperationCustomizer.java:42-56) |

**범위 검증의 애너테이션**: NEW의 `GlobalExceptionHandler.constraintError`는 사유 코드를 `"COMMON_" + 제약 이름`으로 정한다(NEW:common/web/GlobalExceptionHandler.java:136-143). v2의 `@DecimalMin`, `@DecimalMax`를 그대로 가져오면 `COMMON_DECIMAL_MIN`, `COMMON_DECIMAL_MAX`가 되는데 `CommonErrorCode`에 없어(NEW:common/error/CommonErrorCode.java:22-32) 메시지 파일의 문장 대신 Bean Validation의 기본 문장이 사유(`reason`)가 되고(:141-143), 명세의 사유 코드 목록(API:101-110)에도 없다. `BigDecimal`에도 쓸 수 있는 `@Min(0) @Max(100)`으로 적으면 `COMMON_MIN`, `COMMON_MAX`가 되고 메시지 `{value} 이상이어야 합니다.`, `{value} 이하여야 합니다.`가 적용된다(NEWRES:messages/common.properties:21-22).

응답 DTO는 `@Data @NoArgsConstructor`이고 Service의 `toResponse`가 setter로 채운다.

| DTO | 필드 |
|---|---|
| `CourseResponse` | `UUID id`, `String code`, `int versionNo`, `String title`, `String objective`, `String description`, `CourseStatus status`, `BigDecimal defaultMinProgressRate`, `UUID sourceProjectId`, `Instant publishedAt`, `long classCount`, `counts`(㉖만), `lessons`, `assignments`, `exams`, `surveys`(㉘만). 해당하지 않는 필드의 표현은 D6 |
| 표준 구성 응답 여섯 개 | 2.7절. 불리언은 `boolean required` |
| counts | `int lessons, assignments, exams, examQuestions, surveys, surveyQuestions`. 클래스 이름은 v2의 `CourseCurriculumCounts`에 `Response`를 붙이는 식으로 정한다(같은 모양이 개발 ③의 `counts`와 차수 ③의 `copied`에도 있다, API:254, 657) |

### 8.4 매퍼

공지처럼 Service 하나에 매퍼 하나를 둔다(`NoticeMapper`가 `NOTICE`, `NOTICE_HISTORY`를 함께 다루는 것이 선례이다, NEW:notice/repository/NoticeMapper.java:22-44). 메서드가 스무 개쯤 되므로 표준 구성 여섯 테이블을 `CourseCurriculumMapper`로 나누는 선택지도 있다(D19).

| 매퍼 메서드 | SQL | 쓰는 곳 |
|---|---|---|
| `int insert(CourseEntity course)` | `INSERT INTO COURSE` (13개 컬럼) | publish |
| `int update(@Param("course") CourseEntity course, @Param("expectedStatus") CourseStatus expectedStatus)` | `TITLE`, `OBJECTIVE`, `DESCRIPTION`, `DEFAULT_MIN_PROGRESS_RATE`, `STATUS`, `UPDATED_AT`만 저장한다. `WHERE ID = #{course.id} AND STATUS = #{expectedStatus}`. 코드, 버전, 등록한 프로젝트, 등록 일시, 등록자, 생성 일시는 저장하지 않는다 | update, deprecate, publish(이전 버전) |
| `CourseEntity selectById(@Param("id") UUID id)` | 13개 컬럼과 `(SELECT COUNT(*) FROM CLASS CL WHERE CL.COURSE_ID = C.ID) AS CLASS_COUNT` | get, update, deprecate, publish(개정 대상) |
| `List<CourseEntity> selectList(CourseQueryCriteria criteria)` | 위와 같은 컬럼. `<sql id="searchWhere">`: `C.STATUS = #{status}`, `C.CODE = #{code}`, 검색어(`<bind>`로 앞뒤 공백 제거와 소문자 변환, 공백뿐이면 적용하지 않음). `ORDER BY <choose>…</choose>, C.ID DESC LIMIT #{page.size} OFFSET #{page.offset}` | search, export |
| `long selectCount(CourseQueryCriteria criteria)` | 같은 `searchWhere`. `page`는 쓰지 않는다 | search, export |
| `List<CourseEntity> selectListByCodeAndStatus(code, status)` | `ORDER BY VERSION_NO` | publish(`deprecatePrevious`) |
| `int selectMaxVersionNoByCode(code)` | `SELECT COALESCE(MAX(VERSION_NO), 0)` | publish(개정) |
| `long selectCountByCode(code)` | | isCodeUsed |
| `long selectCountBySourceProjectId(sourceProjectId)` | | publish(이미 등록됨), isPublished |
| `int insertLesson(CourseLessonEntity)`, `insertAssignment`, `insertExam`, `insertExamQuestion`, `insertSurvey`, `insertSurveyQuestion` | 한 행씩 넣는다. `<foreach>`로 여러 행을 한 번에 넣는 방식도 SQL 하나라 기준에 맞는다 | publish |
| `selectLessonsByCourseId(courseId)`, `selectAssignmentsByCourseId`, `selectExamsByCourseId`, `selectSurveysByCourseId` | `ORDER BY SORT_ORDER, ID` | get |
| `selectExamQuestionsByCourseId(courseId)`, `selectSurveyQuestionsByCourseId(courseId)` | 시험(설문)을 조인해 그 과정의 문항을 한 번에 읽는다. `ORDER BY Q.COURSE_EXAM_ID, Q.SORT_ORDER, Q.ID`. Service가 시험(설문) ID로 묶는다 | get |

- `CourseEntity`에는 컬럼이 아닌 `long classCount` 필드를 두고 "조회할 때 차수를 세어 채운다. 저장에는 쓰지 않는다"고 적는다. 공지 이력의 `editorName`이 선례이다(NEW:notice/repository/dto/NoticeHistoryEntity.java:36-37). 목록 전용 결과 객체를 따로 두는 방법(`PublishedNoticeEntity`의 방식)도 있으나 ㉗, ㉘, ㉙, ㉚이 모두 `classCount`를 반환하므로 엔티티의 필드가 단순하다(D19).
- `CourseEntity`에 상태를 묻는 메서드 `isActive()`, `isDeprecated()`를 둔다(`NoticeEntity.isDraft()`의 방식, NEW:notice/repository/dto/NoticeEntity.java:57-70).
- `CourseQueryCriteria`: `CourseStatus status`, `String code`, `String keyword`, `PageQuery<? extends SortOption> page`. 범위 필드는 없다.
- 추출은 `selectList`를 다시 쓴다. Service가 `new PageQuery<>(0, 상한 + 1, CourseSort.PUBLISHED_AT_DESC)`를 조건에 담거나, `selectCount`로 먼저 세어 상한을 초과하면 오류를 반환한다(요청 DTO의 `@Max(100)`은 `PageQuery`에는 적용되지 않는다).
- SQL은 모두 대문자, SELECT와 INSERT의 컬럼과 VALUES는 한 줄에 하나, `resultType`을 쓴다. `CLASS_COUNT`, `CHOICES_JSON`, `DEFAULT_MIN_PROGRESS_RATE`는 `map-underscore-to-camel-case`로 연결된다.

### 8.5 예외

```java
public final class CourseExceptions {
    public static ApiException notFound(UUID courseId)      // ApiException.notFound("courseId", courseId)
    public static ApiException invalidState(UUID courseId)  // new ApiException(CommonErrorCode.COMMON_INVALID_STATE).detail("courseId", courseId)
    // ㉖의 "이미 등록됨"은 과정 ID가 아니라 프로젝트 ID가 대상이다. details의 이름은 D5
}
```

메시지는 공통의 `error.COMMON_INVALID_STATE=허용되지 않는 상태 전이입니다.`(NEWRES:messages/common.properties:3)가 다섯 상황(사용 중단된 과정의 수정, 이미 사용 중단됨, 승인되지 않음, 이미 등록됨, 개정 대상이 사용 중단됨)의 응답에 동일하게 포함된다. 명세가 모두 `COMMON_INVALID_STATE`로 정했기 때문이다.

### 8.6 Controller와 API 문서

- `@Tag(name = OpenApiConfig.TAG_COURSE) @RestController @RequestMapping("/api/v1") @RequiredArgsConstructor`. 메서드마다 전체 경로를 적는다(`/courses`, `/courses/export`, `/courses/{courseId}`, `/courses/{courseId}/deprecate`). `@ParameterObject`, `@RequestBody`에 `@Valid`를 붙이지 않는다(NEW:notice/rest/NoticeController.java:43-128).
- 그 API에서만 나는 오류만 적는다. ㉙ `400 COMMON_INVALID_STATE`: 사용 중단된 과정, ㉚ `400 COMMON_INVALID_STATE`: 이미 사용 중단된 과정, ㉞ 400: 상한 초과. 적는 모양은 공지 수정의 `@ApiResponse(responseCode = "400", description = "`COMMON_INVALID_STATE`: 보관된 공지는 수정할 수 없음", content = …)`이다(NEW:notice/rest/NoticeController.java:78-79). 400에 적은 설명은 공통 설명 뒤에 덧붙는다(NEW:common/web/CommonErrorResponsesCustomizer.java:43-46). 404는 경로에 `{`가 있는 API에만 자동으로 들어간다(:51-53).
- 태그의 설명을 공지처럼 `OpenApiConfig`의 `@OpenAPIDefinition(tags = …)`에 추가하면 `NoticeApiDocsTest`가 실패할 수 있다. 그 테스트는 `OpenApiConfig`를 가져와 문서를 생성하고(NEWTEST:notice/rest/NoticeApiDocsTest.java:34-35) 문서의 태그가 "게시된 공지", "공지 관리" 둘뿐인지 확인한다(`$.tags[*].name`이 `containsInAnyOrder("게시된 공지", "공지 관리")`, :111). 정의에 적은 태그가 Controller가 없는 문서에도 포함되는지는 실행해 확인하지 못했다(gradle을 실행하지 않았다). 포함된다면 선택지는 두 가지이다. ① `OpenApiConfig`에 추가하고 그 테스트의 기대 값을 함께 수정한다(공지의 테스트를 수정하게 된다) ② 태그의 설명을 `CourseController`의 `@Tag(name, description)`에 둔다(공지와 다른 방식이다). 여러 모듈이 같은 문제를 만나므로 공통으로 정한다.
- `GET /courses/export`와 `GET /courses/{courseId}`는 경로가 겹치지만 고정 경로가 우선한다.

### 8.7 테스트 클래스(공지의 구성을 따른다)

| 클래스 | 방식 | 주의 |
|---|---|---|
| `course/CourseE2ETest` | `@SpringBootTest` + `@AutoConfigureMockMvc`. DB 이름을 따로 준다(`jdbc:h2:mem:lms-course-e2e;…`, NEWTEST:notice/NoticeE2ETest.java:38) | 개발 모듈이 없는 동안에는 과정과 표준 구성을 `JdbcTemplate`로 넣고 ㉗, ㉘, ㉙, ㉚, ㉞을 확인한다. ㉖의 E2E는 개발 모듈의 Controller가 생긴 뒤에 가능하다 |
| `course/repository/CourseMapperTest` | `@MybatisTest`, DB 이름 `lms-course-mapper`, `SET REFERENTIAL_INTEGRITY FALSE`(NEWTEST:notice/repository/NoticeMapperTest.java:29-31, 48-50) | 모든 필드를 확인하는 테스트에서 `BigDecimal`은 소수 둘째 자리까지 맞춘 값(`80.00`)을 쓴다. `75.5`를 넣으면 DB가 `75.50`으로 반환해 `equals`가 다르다. `classCount`는 `CLASS` 행을 `JdbcTemplate`로 넣어 확인한다 |
| `course/service/CourseServiceTest` | `@SpringJUnitConfig({ServiceTestConfig.class, CourseService.class})`, 매퍼는 `@MockitoBean`(NEWTEST:notice/service/NoticeServiceTest.java:73, 86-90). 유스케이스마다 `@Nested` | 접근 판단 클래스가 없으므로 범위 밖 404 테스트가 없다. `과정_ID가_null이면_입력_오류를_반환한다`(NoticeServiceTest.java:105-114의 방식) |
| `course/rest/CourseErrorResponseTest`, `CourseApiDocsTest` | Service를 `@MockitoBean`으로 대체하고 MockMvc로 확인(NEWTEST:notice/rest/NoticeErrorResponseTest.java:37-56) | 과정에는 전용 오류 코드가 없어 오류 응답의 형식은 공통 테스트와 겹친다. 필요한지 판단한다 |

### 8.8 규칙을 적용하기 어려운 곳

| 규칙(CLAUDE.md) | 어려운 이유 | 선택지 |
|---|---|---|
| 접근 판단은 `{Entity}AccessChecker`가 한다 | 과정에는 범위가 없어 판단할 것이 없다 | ① 두지 않는다(제안) ② 항상 true를 반환하는 클래스를 둔다 → D4 |
| Controller는 경로를 따르고, Service는 Controller가 받은 요청 객체를 그대로 받는다 | ㉖의 Controller는 개발 모듈에 있고, 과정 Service는 본문(두 필드)만으로는 과정을 생성할 수 없다 | 개발 Service가 본문을 받아 등록할 내용과 함께 과정 Service에 넘긴다 → D1 |
| 응답 DTO는 엔티티당 하나(API:17), DTO는 값만 담는다 | ㉖, ㉗, ㉘의 필드가 서로 다르다 | ① 한 클래스에 두고 해당하지 않는 필드를 생략 ② null로 응답 ③ 클래스를 나눈다 → D6 |
| Controller는 요청을 Service에 넘기고 API 문서를 적는 일만 한다 | 추출은 파일 응답(헤더, 바이트)을 생성해야 한다 | 공통 기반이 정한다 → D8 |
| 쓰지 않는 매퍼 메서드는 남겨 두지 않는다 | `isCodeUsed`, `isPublished`, `publish`는 개발 모듈이 생기기 전에는 호출하는 곳이 없다 | ① 과정을 구현할 때 함께 넣는다(Service 테스트가 사용한다) ② 개발 모듈을 구현할 때 과정에 추가한다 → D2 |
| `common` 바로 아래에는 클래스를 두지 않는다. 구조 변경은 방향을 먼저 정한다 | 문항 유형 enum, 선택지 변환, 추출이 여러 모듈의 공통이다 | → D8, D11, D12 |
| 다른 모듈의 데이터는 그 모듈의 Service로 읽는다 | `classCount`는 차수의 데이터이다 | 표시용 값이므로 조회 SQL의 서브쿼리로 읽는다(규칙이 허용한다) |

### 8.9 구현 순서의 선행 조건

오케스트레이션 메모의 순서는 course → development ∥ classes이다(ORCHESTRATION.md:38). 과정을 먼저 구현하면 ㉗, ㉘, ㉙, ㉚은 과정 모듈만으로 끝나고, ㉖은 `CourseService.publish`와 그 Service 테스트, 매퍼 테스트까지 할 수 있다. ㉖의 Controller와 E2E, `APPROVED` 확인은 개발 모듈에서 한다. ㉞은 추출의 공통 기반(D8)이 먼저 있어야 한다.

---

## 9. 기능 목록(테스트 대상)

유스케이스 → API → 기능의 순서이다. 한 줄은 `구분 | 기능 | 비고`이다. [개발]은 개발 모듈의 테스트 대상, [매퍼]는 매퍼 테스트가 함께 확인할 것이다. 스프링과 Jackson의 기본 동작(쿼리 파라미터의 바인딩, 열거형 변환, 요청 DTO의 기본값)은 테스트 대상이 아니다(CLAUDE.md "테스트").

### UC-D09 과정 등록 | ㉖ POST /course-dev-projects/{courseDevProjectId}/publish-course

과정 모듈의 기능은 `CourseService.publish`이다.

승인된 프로젝트를 과정으로 등록한다

- 정상 | 신규 프로젝트를 등록하면 버전 1의 `ACTIVE` 과정이 생성된다 | 코드는 개발과정의 코드
- 정상 | 개발과정의 과정명, 교육 목표, 설명이 과정에 저장된다 |
- 정상 | 등록한 프로젝트, 등록자, 등록 일시가 저장된다 | 등록자는 현재 사용자
- 정상 | 차시, 과제, 시험, 시험 문항, 설문, 설문 문항이 새 ID로 복제된다 | 정렬 순서, 정답, 배점, 필수 여부, 선택지를 그대로 복제한다. 문항은 새로 생성한 시험, 설문을 참조한다 [매퍼]
- 정상 | 응답에 과정과 종류별 복제 건수가 포함된다(201) | `lessons`, `assignments`, `exams`, `examQuestions`, `surveys`, `surveyQuestions`
- 대안 | `defaultMinProgressRate`가 누락된 경우 80으로 저장한다 |
- 대안 | `defaultMinProgressRate`를 지정하면 그 값으로 저장한다 | 0과 100도 저장한다
- 대안 | 개정 프로젝트를 등록하면 같은 코드의 가장 큰 버전 + 1로 생성된다 | 버전 1, 2가 있으면 3 [매퍼]
- 대안 | `deprecatePrevious`가 true이면 같은 코드의 `ACTIVE` 과정이 모두 `DEPRECATED`로 변경된다 | 새 과정은 `ACTIVE`이다. 다른 코드의 과정은 변경되지 않는다
- 대안 | `deprecatePrevious`가 누락되었거나 false이면 이전 버전은 `ACTIVE`로 남는다 |
- 대안 | 항목이 없는 종류는 0건으로 등록된다 | 설문이 없는 과정

등록할 수 없는 요청에는 오류를 반환한다

- 예외 | 이미 과정을 등록한 프로젝트를 다시 등록하면 오류를 반환한다(400 `COMMON_INVALID_STATE`) | 과정도 표준 구성도 생성되지 않는다
- 예외 | 개정 대상 과정이 `DEPRECATED`이면 오류를 반환한다(400 `COMMON_INVALID_STATE`) | 이전 버전도 변경되지 않는다
- 예외 | `defaultMinProgressRate`가 0~100을 벗어나면 오류를 반환한다(400) | -1, 101. 사유 코드 `COMMON_MIN`, `COMMON_MAX`
- 예외 | 등록 권한이 없으면 오류를 반환한다(403) | 필요한 권한(`course:publish`)을 응답에 포함한다
- 예외 [개발] | 승인되지 않은 프로젝트이면 오류를 반환한다(400 `COMMON_INVALID_STATE`) | `DRAFT`, `DEVELOPING`, `REVIEWING`, `REJECTED`
- 예외 [개발] | 없는 프로젝트는 찾을 수 없다(404) |
- 예외 | 같은 프로젝트를 동시에 등록한 경우 | 응답이 정해지지 않았다(D13)

### (전용 유스케이스 없음) 과정 목록 조회 | ㉗ GET /courses

과정을 조회한다

- 정상 | 과정이 개설한 차수의 건수와 함께 조회된다 | 차수가 없는 과정은 0 [매퍼]
- 정상 | 조건을 선택하지 않으면 모든 상태, 모든 버전의 과정이 조회된다 | `DEPRECATED` 과정 포함 [매퍼]
- 정상 | 정렬을 선택하지 않으면 최근에 등록한 과정부터 조회된다 | `publishedAt,desc` [매퍼]
- 정상 | 전체 건수와 페이지 수가 함께 조회된다 |
- 정상 | 조건에 일치하는 과정이 없으면 빈 목록이다 |

검색하여 조회한다

- 대안 | 특정 상태의 과정만 조회한다 | [매퍼]
- 대안 | 특정 코드의 과정만 조회한다 | 한 과정의 모든 버전. 정확히 일치(D10) [매퍼]
- 대안 | 검색어로 과정을 조회한다 | 앞뒤 공백과 대소문자를 무시한다. 대상 필드는 D10 [매퍼]
- 대안 | 검색어가 공백뿐이면 검색 조건을 적용하지 않는다 | 공지의 방식 [매퍼]
- 대안 | 여러 조건에 모두 일치하는 과정만 조회한다 | [매퍼]

정렬과 페이지를 선택하여 조회한다

- 대안 | 선택한 정렬로 조회한다 | 등록 일시, 과정명, 버전의 오름차순과 내림차순 [매퍼: 모든 정렬 값을 XML에서 처리한다]
- 대안 | 페이지 단위로 선택하여 조회한다 | 선택하지 않으면 첫 페이지에 20건. 전체 건수는 페이지와 무관하다 [매퍼]

입력이 올바르지 않거나 권한이 없으면 오류를 반환한다

- 예외 | 검색어가 50자를 초과하면 오류를 반환한다(400) | 51자
- 예외 | 페이지 번호가 음수이거나 한 페이지의 건수가 1~100을 벗어나면 오류를 반환한다(400) | -1, 0건, 101건
- 예외 | 허용하지 않는 정렬이면 오류를 반환한다(400) | `createdAt,desc`. 사유 코드 `COMMON_SORT_NOT_ALLOWED`
- 예외 | 조회 권한이 없으면 오류를 반환한다(403) | 필요한 권한(`course:read`)을 응답에 포함한다

### (전용 유스케이스 없음) 과정 상세 조회 | ㉘ GET /courses/{courseId}

- 정상 | 과정의 기본 정보가 개설한 차수의 건수와 함께 조회된다 | ㉗과 같은 필드 [매퍼: `selectById`는 저장한 모든 필드를 그대로 읽는다]
- 정상 | 표준 차시, 과제, 시험, 설문이 정렬 순서대로 조회된다 | [매퍼]
- 정상 | 시험과 설문마다 그 문항이 정렬 순서대로 조회된다 | 다른 시험, 다른 과정의 문항은 섞이지 않는다 [매퍼]
- 정상 | 시험 문항의 선택지, 정답, 배점이 조회된다 | 정답 포함 여부는 D7
- 대안 | 항목이 없는 종류는 빈 배열이다 |
- 대안 | 선택지가 없는 문항의 `choices`는 null이다 | 단답, 서술형, 평점, 서술 문항
- 대안 | `DEPRECATED` 과정도 조회된다 |
- 예외 | 없는 과정은 찾을 수 없다(404) | 찾으려던 과정 ID를 응답에 포함한다
- 예외 | 과정 ID가 null이면 오류를 반환한다(400) | 다른 모듈이 Service를 직접 호출하는 경우
- 예외 | 조회 권한이 없으면 오류를 반환한다(403) |

### UC-D10 과정 수정, 사용 중단 | ㉙ PUT /courses/{courseId}

- 정상 | 과정명, 교육 목표, 설명, 기본 최소 진도율을 수정한다 | 수정 일시도 변경된다
- 정상 | 코드, 버전, 상태, 등록한 프로젝트, 등록 일시, 등록자는 변경되지 않는다 | [매퍼: `update`는 수정할 수 있는 필드만 변경한다]
- 정상 | 응답에 수정된 과정이 개설한 차수의 건수와 함께 포함된다 |
- 대안 | 교육 목표와 설명이 누락된 경우 null로 저장한다 | 전체 교체
- 예외 | 사용 중단된 과정은 수정할 수 없다(400 `COMMON_INVALID_STATE`) | 저장하지 않는다
- 예외 | 조회한 뒤 다른 요청이 상태를 변경한 경우 오류를 반환한다(400 `COMMON_INVALID_STATE`) | 변경된 행이 0 [매퍼: `update`는 지금의 상태가 `expectedStatus`와 다르면 변경하지 않는다]
- 예외 | 과정명이 누락되었거나 공백뿐이면 오류를 반환한다(400) | 사유 코드 `COMMON_NOT_BLANK`
- 예외 | 과정명, 교육 목표, 설명이 길이 제한을 초과하면 오류를 반환한다(400) | 201자, 5,001자, 10,001자
- 예외 | 기본 최소 진도율이 누락되었거나 0~100을 벗어나면 오류를 반환한다(400) | `COMMON_NOT_NULL`, `COMMON_MIN`, `COMMON_MAX`
- 예외 | 없는 과정은 찾을 수 없다(404) |
- 예외 | 수정 권한이 없으면 입력 오류가 있어도 권한 오류를 반환한다(403) | 필요한 권한(`course:update`)

### UC-D10 과정 수정, 사용 중단 | ㉚ POST /courses/{courseId}/deprecate

- 정상 | 사용 중인 과정을 사용 중단하면 `DEPRECATED`로 변경된 과정을 반환한다(200) | 수정 일시도 변경된다
- 정상 | 사용 중단해도 표준 구성과 이미 개설된 차수는 변경되지 않는다 | 과정만 저장한다
- 대안 | 사용 중단된 과정도 목록과 상세에서 조회된다 |
- 예외 | 이미 사용 중단된 과정은 다시 사용 중단할 수 없다(400 `COMMON_INVALID_STATE`) |
- 예외 | 조회한 뒤 다른 요청이 상태를 변경한 경우 오류를 반환한다(400 `COMMON_INVALID_STATE`) |
- 예외 | 없는 과정은 찾을 수 없다(404) |
- 예외 | 사용 중단 권한이 없으면 오류를 반환한다(403) | 필요한 권한(`course:deprecate`)
- 다른 모듈 | 사용 중단된 과정으로는 차수를 개설할 수 없다(차수 ③), 개정 프로젝트의 대상으로 선택할 수 없다(개발 ②) | 각 모듈의 테스트 대상

### UC-M24 현황, 성적 추출 | ㉞ GET /courses/export

- 정상 | 조건에 일치하는 과정 전체를 파일로 반환한다 | 첨부 파일(`Content-Disposition: attachment`)
- 정상 | 페이징을 적용하지 않는다 | 20건을 초과해도 모두 포함한다
- 대안 | 형식을 선택하지 않으면 xlsx이다 | csv를 선택할 수 있다(D8)
- 대안 | 목록과 같은 조건으로 추출한다 | 상태, 코드, 검색어
- 대안 | 일치하는 과정이 없으면 열 이름만 있는 파일이다 | 명세에 없다(v2의 동작)
- 예외 | 결과가 서버 상한(50,000건)을 초과하면 오류를 반환한다(400 `COMMON_VALIDATION_FAILED`) | 오류의 필드와 사유 코드는 D8
- 예외 | 지원하지 않는 형식이면 오류를 반환한다(400) | D8
- 예외 | 검색어가 50자를 초과하면 오류를 반환한다(400) |
- 예외 | 추출 권한이 없으면 오류를 반환한다(403) | `course:read`만 있고 `course:export`가 없는 경우를 포함한다
- 시스템 | 대량 추출은 감사 로그를 남긴다 | NEW에 감사 로그가 없다(D8)

### (유스케이스 없음) 다른 모듈이 묻는 판단

- 정상 | 그 코드를 쓰는 과정이 있으면 사용 중이다 | 버전, 상태와 무관하다. `DEPRECATED` 과정의 코드도 사용 중이다 [매퍼]
- 정상 | 그 프로젝트로 등록한 과정이 있으면 등록한 프로젝트이다 | [매퍼]
- 예외 | 코드나 프로젝트 ID가 누락된 경우 오류를 반환한다(400) |
- 예외 | 조회 권한이 없으면 오류를 반환한다(403) |

### 매퍼만의 확인(CourseMapperTest)

- `selectById`, `selectList`는 `insert`로 저장한 모든 필드를 그대로 읽는다(SELECT에서 컬럼이 빠지면 오류 없이 값만 비기 때문이다)
- `selectById`는 없는 ID이면 null이다
- `selectList`, `selectById`의 차수 건수는 그 과정으로 개설한 차수만 센다
- `update`는 다른 과정을 변경하지 않는다
- 표준 구성의 `insert~`와 `select~ByCourseId`는 모든 필드를 그대로 읽고 다른 과정의 항목을 포함하지 않는다
- `selectMaxVersionNoByCode`는 그 코드의 과정이 없으면 0이다

---

## 10. 결정이 필요한 것

구현 전에 정해야 하는 것은 D1, D2, D6, D8이다. 나머지는 제안대로 진행하고 결과 보고에 적어도 된다.

| 번호 | 무엇을 | 왜 규칙만으로 정해지지 않는가 | 제안 |
|---|---|---|---|
| D1 | ㉖의 모듈 분담과 입력 객체 | Controller는 경로를 따라 개발 모듈에 있어야 하는데, 과정 Service는 프로젝트와 개발 커리큘럼을 알 수 없다. 과정이 개발 Service를 호출하면 순환한다(7.3절) | 개발 Service(`publishCourse`)가 프로젝트의 `APPROVED`를 확인하고 등록할 내용을 과정이 소유한 입력 객체에 담아 `CourseService.publish`를 호출한다. 입력 객체는 v2의 `CourseDraft`(sourceProjectId, targetCourseId, code, title, objective, description, 표준 구성의 값들)에 해당하며 이름은 `Request`로 끝나게 정한다(예: `CourseSourceRequest`). 본문 DTO `CoursePublishRequest`는 v2처럼 과정 모듈에 두고 개발 모듈의 Controller가 그대로 받는다. 다른 선택지: 본문 DTO를 개발 모듈에 두고 과정의 입력 객체 하나에 옵션까지 담는다 |
| D2 | 다른 모듈이 호출하는 과정 Service의 메서드와 그 권한 | 모든 공개 메서드에 권한을 선언해야 하는데(CLAUDE.md, API:119, 121) v2의 내부 컴포넌트에는 권한이 없었다. 호출하는 곳이 아직 없는 메서드를 미리 둘지도 정해야 한다 | 조회와 판단은 `course:read`. 메서드는 `get`(복제 원본, 개정 대상 확인, 차수 개설의 사전 확인을 모두 이 하나로), `isCodeUsed`, `isPublished`. 차수 개설에서는 `ClassService`가 `get`을 한 번 호출하고 그 결과를 학습, 설문의 복제에 넘기면 과정을 세 번 읽지 않는다. `publish`, `isCodeUsed`, `isPublished`는 과정을 구현할 때 함께 넣고 Service 테스트로 확인한다 |
| D3 | ㉖에 개발 프로젝트의 전체 범위 판단을 적용할지 | SYS의 표는 "전체"(SYS:238)인데 API 정의서의 6.2 표에는 ㉖에 관한 문장이 없고 v2는 판단하지 않는다. 기본 역할에서는 `course:publish`를 가진 역할이 전체 범위 역할(`COURSE_DEV_MANAGER`)뿐이라 차이가 없고, 직접 구성한 역할에서만 달라진다 | 개발 범위의 결정이다. 적용하면 개발 모듈의 접근 판단이 하고 범위 밖은 404이다. 과정 Service에는 영향이 없다 |
| D4 | `CourseAccessChecker`를 둘지 | CLAUDE.md는 모듈마다 같은 역할의 클래스를 두라고 하지만 과정에는 판단할 범위가 없다(API:1552) | 두지 않는다. `CourseService`의 클래스 주석에 "과정에는 접근 범위가 없어 권한만 확인한다"고 적는다 |
| D5 | `COMMON_INVALID_STATE`의 `details`, `CourseErrorCode` | 명세의 표는 `details`를 "-"로 적고(API:77) 공지는 `noticeId`를 담는다. ㉖의 세 상황은 대상이 프로젝트이거나 개정 대상 과정이다 | `CourseErrorCode`는 두지 않는다. `details`는 공지처럼 대상의 ID를 담는다. ㉙, ㉚은 `courseId`, ㉖의 "이미 등록됨"은 `courseDevProjectId`, "개정 대상이 사용 중단됨"은 `courseId`(개정 대상 과정의 ID) |
| D6 | `CourseResponse` 하나로 ㉖, ㉗, ㉘을 표현하는 방법 | 명세는 응답 DTO를 엔티티당 하나로 정하고(API:17) 값이 없을 수 있는 필드는 null로 응답한다고 한다(API:13). 그러면 ㉗의 항목마다 `counts`, `lessons` 등이 null로 응답에 포함된다. v2는 `@JsonInclude(NON_NULL)`로 생략했다. NEW의 응답 DTO에는 `@JsonInclude`를 쓴 선례가 `ErrorResponse`뿐이다 | `counts`, `lessons`, `assignments`, `exams`, `surveys` 다섯 필드에만 `@JsonInclude(NON_NULL)`을 붙여 해당하는 API에서만 포함한다. `objective`, `description`, `sourceProjectId`는 값이 없으면 null로 응답한다. ㉖은 명세의 여섯 필드보다 많은 모든 필드를 반환한다(v2와 같다) |
| D7 | ㉘에 시험 문항의 정답을 포함할지 | ㉘에는 문구가 없다. `course:read`는 `COURSE_DEVELOPER`, `COURSE_DEV_MANAGER`, `COURSE_MANAGER`에게 있다. 차수 개설의 복제에는 정답이 필요하다(API:665) | 포함한다(v2와 같다). `get` 하나로 복제 원본까지 제공할 수 있다. 포함하지 않으면 복제용 메서드가 따로 필요하다 |
| D8 | 추출의 공통 기반 | NEW에 파일 응답과 xlsx 생성 코드, 라이브러리가 없다(`build.gradle`에 xlsx 라이브러리 없음). 추출 API는 여러 모듈에 있다(2장 ㉝㉞, 3장 ⑳ 등). 명세는 상한 초과 오류의 필드와 사유 코드, 지원하지 않는 형식의 오류, "대량"의 기준을 정하지 않았다 | 공통으로 정한다. 정할 것: ① xlsx를 지원할지와 라이브러리(지원하지 않으면 명세와 다르다) ② `format`의 타입(소문자 값 `xlsx`, `csv`를 열거형으로 받으려면 변환이 필요하다) ③ 상한(50,000건) 초과와 지원하지 않는 형식의 `errors[]` ④ Service의 반환 형식과 파일 응답으로 변환하는 위치(Service가 `ResponseEntity`를 반환하지 않게 한다) ⑤ 감사 로그(NEW에 없다. 자리만 표시할지) |
| D9 | 추출의 열, 정렬, 파일 이름 | 명세에 없다 | v2를 따른다. 열 `id, code, versionNo, title, status, defaultMinProgressRate, sourceProjectId, publishedAt, classCount`, 등록 일시 내림차순, 파일 이름 `courses`. `sort`는 받지 않는다 |
| D10 | `keyword`가 찾는 필드, `code`의 일치 방식 | 명세는 "1~50자", "과정 코드"만 적는다(API:545-546) | v2를 따른다. `keyword`는 과정명 또는 과정 코드의 부분 일치(대소문자 무시), `code`는 정확히 일치. 길이 검증은 공지처럼 `@Size(max = 50)`으로 하고 공백뿐인 검색어는 적용하지 않는다 |
| D11 | 문항 유형 enum(`QuestionType`, `SurveyQuestionType`)의 위치 | v2는 `common.type`에 두고 과정, 개발, 학습, 설문이 함께 쓴다. NEW의 `common`에는 `type` 패키지가 없고 enum은 모듈의 `repository.dto`에 둔다 | 공통으로 정한다. 선택지: ① `common`에 하위 패키지를 추가 ② 모듈마다 자기 enum을 둔다 ③ 과정은 값을 그대로 옮기기만 하므로 문자열로 둔다 |
| D12 | 선택지(`choices_json`) 변환의 위치 | NEW의 `JsonUtil`에는 `toJson`, `toMap`뿐이고 목록으로 읽는 메서드가 없다(NEW:common/util/JsonUtil.java:22-29). 과정, 개발, 학습, 설문이 모두 필요하다 | 공통으로 정한다. `JsonUtil`에 문자열 목록으로 읽는 메서드를 추가하는 것이 가장 작다. 엔티티의 필드는 문자열(`choicesJson`)로 두고 Service의 변환 메서드가 목록으로 변환한다 |
| D13 | 같은 프로젝트를 동시에 등록한 경우의 응답 | "이미 등록됨"의 확인과 저장 사이에 다른 요청이 들어오면 두 번째 저장은 `UNIQUE (CODE, VERSION_NO)` 위반이 되고, NEW에서는 400 `COMMON_VALIDATION_FAILED`(필드 `body`, 사유 `COMMON_CONSTRAINT_VIOLATION`)로 응답한다(NEW:common/web/GlobalExceptionHandler.java:176-180). 명세의 응답은 `COMMON_INVALID_STATE`이다 | 그대로 둔다(데이터는 지켜진다). 명세의 응답과 맞추려면 개발 모듈이 프로젝트 행을 잠근 뒤 호출한다 |
| D14 | ㉖ 처리 3의 과정 목록 캐시 무효화 | NEW에 캐시가 없다. 공지의 명세에도 같은 문장이 있으나 공지 코드에 없다 | 구현하지 않는다(공지와 동일하게) |
| D15 | 개정 대상 과정을 찾지 못한 경우 | 명세에 없다. v2는 오류 없이 진행한다. 외래키(`COURSE_DEV_PROJECT.TARGET_COURSE_ID`)가 있고 과정은 삭제되지 않으므로 정상 데이터에서는 일어나지 않는다 | `CourseExceptions.notFound(targetCourseId)`를 던진다(404) |
| D16 | `defaultMinProgressRate`의 세부, ㉖의 본문 | 컬럼은 `NUMERIC(5,2)`인데 명세는 0~100만 적는다. 소수 셋째 자리 이하의 값을 DB가 어떻게 저장하는지는 확인하지 못했다. 본문을 생략한 요청과 `null`을 명시한 요청의 처리도 명세에 없다 | 자릿수는 검증하지 않는다(v2와 같다). `CoursePublishRequest`의 필드 초기값을 80으로 두고, null이 오면 Service가 엔티티의 기본값을 쓴다. 본문은 필수로 두고 빈 객체 `{}`를 허용한다(공지의 Controller에는 본문을 생략할 수 있는 API가 없다) |
| D17 | 과정명의 앞뒤 공백 제거 | 명세에 없다. 공지는 제목의 앞뒤 공백을 제거하고 v2의 과정은 제거하지 않는다 | 공지와 동일하게 제거한다 |
| D18 | 과정 목록, 상세의 유스케이스 | 유스케이스 정의서에 두 API의 유스케이스가 없다. 테스트 표는 유스케이스 → API → 기능으로 정리한다 | UC-D10 아래에 "과정 조회"로 묶거나 "(유스케이스 없음)"으로 따로 둔다. 표의 구성을 정하는 쪽이 정한다 |
| D19 | 매퍼의 분할, 목록 결과 객체, 정렬의 2차 기준 | 매퍼 하나에 메서드가 스무 개쯤 된다. `classCount`는 컬럼이 아니다. 2차 기준은 명세에 없다 | 매퍼는 하나(`CourseMapper`), `classCount`는 `CourseEntity`의 필드(이력의 `editorName` 방식), 2차 기준은 공지와 동일하게 `C.ID DESC`(v2는 오름차순) |
| D20 | API 문서의 태그 설명을 두는 곳 | 공지는 태그의 이름과 설명을 `OpenApiConfig`에 둔다(NEW:common/web/OpenApiConfig.java:34-52, 61-63). 같은 방식으로 태그를 추가하면 문서의 태그가 둘뿐인지 확인하는 `NoticeApiDocsTest`(:111)가 실패할 수 있다(8.6절. 실행해 확인하지 못했다). 모든 모듈이 같은 파일과 같은 테스트를 수정하게 된다 | 공통으로 정한다. 공지와 동일하게 `OpenApiConfig`에 두고 `NoticeApiDocsTest`의 기대 값은 공지의 태그가 포함되는지만 확인하도록 한 번 수정하는 방법과, 태그의 설명을 각 Controller의 `@Tag`에 두는 방법이 있다 |

---

## 부록: 읽은 것

- 명세: API 1-258(1장, 2장 표, ①~③), 286-291(⑥), 340-590(⑩~㉚), 613-687(3장 ①~④), 1465-1470과 1484-1488(공지의 캐시 문구), 1526-1609(6.1~6.5), 1757-1800(7장, 8장). 그 밖의 줄은 "캐시", "감사 로그", "알림"을 검색해 과정에 해당하는 것이 539줄과 144줄뿐임을 확인했다. UC 99-112, 183-224, 846-867과 과정 목록, 상세의 유스케이스가 있는지 전체 검색. ENT 140-250. SYS 14-83, 180-259.
- NEW: `db/schema-h2.sql`의 1-253줄(개발, 과정, 차수의 테이블)과 차수 쪽 복제 대상 테이블, 외래키(579-601줄), `schema.sql`과의 차이, `application.yml`(메시지와 MyBatis 설정만. 비밀 값은 읽지 않았다), `build.gradle`. `notice`의 Java 28개 파일 가운데 본문에 인용한 것(`NoticeService`, `PublishedNoticeService`, 두 Controller, 두 매퍼와 XML 전체, `NoticeAccessChecker`, `NoticeExceptions`, `NoticePermissions`, 요청과 응답 DTO, 정렬 enum, 엔티티와 조회 조건)은 줄 단위로 확인했다. `common`의 `GlobalExceptionHandler`, `CommonErrorCode`, `ApiException`, `ErrorMessages`, `ErrorResponse`, `PageQuery`, `PageResponse`, `SortOption`, `SortValidator`, `SortOptionsOperationCustomizer`, `JsonUtil`, `OpenApiConfig`, `CommonErrorResponsesCustomizer`, 메시지 파일. `security`의 `RequirePermission`, `PermissionDeniedHandler`, `PermissionChecker`, `Roles`, `CurrentUser`, `UserContextUtil`. `classes`의 `ClassService`. 테스트는 `ServiceTestConfig`, `NoticeServiceTest`(구조, 보조 메서드, 테스트 이름), `NoticeE2ETest`와 `NoticeMapperTest`(설정 부분과 테스트 이름), `NoticeErrorResponseTest`(설정 부분), `NoticeApiDocsTest` 전체, `ErrorCodeTest` 전체, `ClassServiceTest`(설정 부분).
- V2: `course` 패키지의 Java 35개 파일과 `mapper/course`의 XML 7개(Service, 내부 컴포넌트, 매퍼와 XML, Controller, DTO, 엔티티를 줄 단위로 확인했다). `development`의 `DevProjectService`(과정과 이어지는 `list`, `create`, `delete`, `publishCourse`, `find`, `toResponse`), `DevCurriculumSupport`(`copyFromCourse`, `toDraft`), `CourseDevProjectController`(㉖ 부분), 개발 항목 엔티티의 필드. `classes/service/ClassService`(`create`, `copyLessons`), `CurriculumCopier`, `learning/service/LearningCurriculumCopier`, `survey/service/SurveyCurriculumCopier`. `common`의 `ErrorCode`, `ApiException`(정적 메서드 목록), `ErrorResponse`(필드), `CsvFiles`, `ChoicesJson`, `PageRequest`, `SortablePageRequest`, `type`의 두 enum. `security/PermissionAdvisorConfig`(403을 생성하는 줄), `identity/service/PermissionCatalog`(과정 권한과 세 역할). `course` 패키지 밖에서 과정을 참조하는 곳은 `import com.example.lms.course`를 V2 전체에서 검색해 여섯 파일임을 확인했다.
- 읽지 않았거나 확인하지 못한 것: V2의 개발 항목(차시, 과제, 시험, 설문) 매퍼 여섯 개의 본문(컬럼과 정렬만 검색으로 확인), `DevCurriculumService`, `UserDirectory`. NEW의 `PublishedNotice~Test`, `TimeFormatTest`, `ValidationErrorResponseTest`의 본문과 `NoticeServiceTest`, `NoticeMapperTest`, `NoticeE2ETest`의 테스트 본문 전체. V2에는 테스트가 없다(`src/test` 없음). gradle을 실행하지 않았으므로 이 문서의 제안(8절)은 컴파일하거나 실행해 확인한 것이 아니다. 특히 `BigDecimal`에 붙인 `@Min`, `@Max`의 사유 코드와 메시지(8.3절), `OpenApiConfig`의 태그 추가가 `NoticeApiDocsTest`에 주는 영향(8.6절), `NUMERIC(5,2)`에 소수 셋째 자리 이하의 값을 저장할 때의 동작(D16)은 코드를 읽어 판단한 것이다.
- 줄 번호는 2026-12-25에 다시 대조했다. 대조한 것은 이 문서가 인용한 API, UC, ENT의 줄, V2의 `course` 패키지와 매퍼 XML, `DevProjectService`, `DevCurriculumSupport`, `ClassService`, 두 `CurriculumCopier` 구현, 공통 클래스, NEW의 인용한 파일과 스키마(과정, 표준 구성, 차수 쪽 테이블, 외래키), SYS의 인용한 줄이다.
