# 도시에: 학습 A (차시 진도, 과제, 과제 제출과 채점, 제출 이력)

작성일 2026-12-25. 분석만 했다. BASIC, V2, DOCS, NEW의 파일은 읽기만 했고 gradle은 실행하지 않았다. git은 작업을 마친 뒤 NEW와 BASIC에서 `git status --short`(조회)만 한 번 실행해 변경된 파일이 없음을 확인했다. 이 문서에서 "제안"이라고 적은 것은 정해진 것이 아니다. 정해야 하는 것은 10절에 모았다.

## 요약

1. 범위는 API 14개(4장 ①~⑦, 5장 ①~③, ⑯, ⑰, ㉛, ㉜)와 테이블 4개(`LESSON_PROGRESS`, `ASSIGNMENT`, `SUBMISSION`, `SUBMISSION_HISTORY`)이다. 테이블은 NEW의 스키마에 이미 있고 불리언 컬럼에 `IS_`가 없다.
2. 업무 로직은 v2의 것을 그대로 옮길 수 있다. 진도 인정(5초 이상 30초 이하, 배속 상한 2.0, 여유 2초, 시청 맵, 90% 완료), 제출과 재제출(채점 후의 재제출만 이력에 보관하고 `version_no + 1`), 채점(상태와 관계없이 덮어쓰는 멱등 동작), 제출물이 있는 과제의 수정과 삭제 제약이다.
3. 접근 제어는 v2를 옮기지 않고 다시 작성한다. v2는 "그 권한을 부여한 역할"과 차수의 단일 담당자 컬럼(`operator_id`, `instructor_id`)으로 판단하고 범위 유형의 역할이 없으면 403을 반환한다. 명세 6.2는 권한의 합집합, 전체 범위 역할(`COURSE_MANAGER`) 보유, `CLASS_STAFF`의 자리별 지정, 본인 수강 건으로 판단하고 권한이 있으면 범위 밖은 항상 404이다.
4. 범위 유형(본인, 담당, 전체)은 시스템 설계서 4.3, 4.4의 표에 있다. 담당의 자리(운영자, 강사)는 API별 표가 없어 6.2와 6.4에서 유도했다: 과제의 등록, 수정, 삭제는 운영자 자리, 채점은 강사 자리, 조회와 추출은 운영자 또는 강사 자리, 진도의 조회와 저장, 제출과 재제출은 본인 수강 건이다. 전체 범위 역할을 보유하면 "담당"만 적힌 API도 모든 차수가 범위이다(API 1602).
5. NEW의 `ClassService`에는 `isOperator`만 있다. 강사 지정 여부, 수강 건의 소유와 상태와 차수, 차시의 길이와 소속과 개수, 진도율 저장, 수료 재검사가 차수, 수강, 수료 판정 쪽에 있어야 이 범위를 구현할 수 있다.
6. 차시 진도는 수강 건과 차시를 읽고 쓰는 일이 대부분이다. 차수, 수강 모듈에 두면 모듈 사이의 호출과 v2의 확장점(`LessonProgressProbe`)이 필요 없다. 엔티티 정의서의 묶음도 "차수, 수강"이다. 과제와 제출은 시험과 같은 모듈에 둔다.
7. 파일 업로드: v2 `FileStorage`는 확장자와 크기(20MB)만 검사하고 `submissions/{UUIDv7}.{확장자}`에 저장한다. MIME 검사와 내려받기 API는 없다. NEW의 `GlobalExceptionHandler`에는 multipart 예외의 처리가 없어 지금은 크기 초과가 500이 된다.
8. 추출(㉛, ㉜): v2는 csv만 지원한다. 명세의 기본 형식은 xlsx이고 NEW의 `build.gradle`에는 xlsx 라이브러리가 없다. 감사 로그도 v2에 없다.
9. 규칙만으로 정해지지 않는 것이 많다(응답 DTO의 이름과 필드, 본문에서 내는 검증 오류의 사유 코드, 파일 저장 클래스의 형태, 수료 재검사의 호출 방식, 404의 `details`, 제출물 저장의 동시성). 10절에 24개를 적었다.

## 0. 표기와 읽은 범위

근거는 "파일 줄"로 적는다. 파일은 아래의 약칭을 쓴다.

| 약칭 | 파일 |
|---|---|
| API | `D:\11_집필\261213_예제기능설계\04. API 정의서.md` |
| UC | `D:\11_집필\261213_예제기능설계\02. 유스케이스 정의서.md` |
| ENT | `D:\11_집필\261213_예제기능설계\03. 엔티티 정의서.md` |
| SYS | `D:\11_집필\261213_예제기능설계\01. 시스템 설계서.md` |
| V2 | `D:\50_dev\52_repos_npb\261215_example\lms-api-v2\src\main\java\com\example\lms\` 아래 |
| V2-XML | `D:\50_dev\52_repos_npb\261215_example\lms-api-v2\src\main\resources\mapper\` 아래 |
| V2-smoke | `D:\50_dev\52_repos_npb\261215_example\lms-api-v2\scripts\smoke.py` (v2에는 `src/test`가 없고 이 스크립트가 기대 상태 코드를 담고 있다) |
| NEW | `D:\50_dev\52_repos_npb\261215_example\basic-modern-onetime-peek\src\main\java\com\example\lms\` 아래 |
| NEW-스키마 | `D:\50_dev\52_repos_npb\261215_example\basic-modern-onetime-peek\src\main\resources\db\schema-h2.sql` (`schema.sql`과는 `CHOICES_JSON`, `BEFORE_DATA`의 타입만 다르다) |

읽은 것: API 1장(1~168), 3장의 표와 ③ ⑩ ⑪ ⑬ ⑭ ⑯ ⑲, 4장 ①~⑦(887~1006), 5장의 표와 ①~③ ⑯ ⑰(1122~1196, 1331~1361), 6.1~6.5(1528~1607), 7장, 8장. UC-L01~L07, UC-M01, M07~M10, M13, M24. ENT 3.3.16~3.3.23. SYS 1~127(개요, 기능, 엔티티 목록), 248~355(API 목록 4.2~4.5). NEW의 스키마, `notice` 전체, `classes`, `common`, `security`, 테스트의 설정과 `ClassServiceTest`, `ErrorCodeTest`, `NoticeServiceTest`의 앞부분. V2 `learning`의 진도, 과제, 제출에 관한 Controller, Service, DTO, 엔티티, 매퍼와 XML 전부, `classes`의 `ClassAccess`, `ClassService`, `EnrollmentService`, `LessonService`, `CompletionService`와 확장점, `security/Access`, `common`의 오류와 페이지, `CsvFiles`, `MultipartBindingAdvice`, `GlobalExceptionHandler`, `identity`의 `UserDirectory`, `PermissionCatalog`, `course`의 `CourseCurriculumReader`.

읽지 않은 것: API 2장(과정의 과제 `COURSE_ASSIGNMENT`를 다루는 API), SYS 128~247(ERD, 4.1 교육 과정 개발 API), V2의 시험 쪽 Service 본문(경계만 확인했다), V2 `README.md`의 세부.

## 1. API 목록

경로는 `/api/v1`을 생략했다. "접근 범위" 열은 그 API를 쓸 수 있는 역할의 범위 유형이다(SYS 207). 4장은 API 정의서의 표(API 891~897)와 SYS 278~284에 같은 값이 있다. 5장은 API 정의서의 표(API 1126~1128, 1141~1142, 1156~1157)에 범위가 적혀 있지 않아 SYS 4.4의 표(299~301, 314~315, 329~330)에서 옮겼다. 판단 방법은 6절에 정리했다.

| 번호 | 메서드 | 경로 | 권한 코드 | 접근 범위 | 성공 | 유스케이스 | v2 Controller.메서드 | v2 Service.메서드 | 명세의 줄 |
|---|---|---|---|---|---|---|---|---|---|
| 4장 ① | GET | /enrollments/{enrollmentId}/lesson-progresses | `progress:read` | 본인 | 200 | UC-L01 | `LessonProgressController.list` (32~35) | `LessonProgressService.list` (54~67) | API 891, 910~914 |
| 4장 ② | PUT | /enrollments/{enrollmentId}/lesson-progresses/{lessonId} | `progress:update` | 본인 | 200 | UC-L02 (UC-M13으로 이어진다) | `LessonProgressController.save` (37~41) | `LessonProgressService.save` (69~127) | API 892, 916~939 |
| 4장 ③ | GET | /classes/{classId}/assignments | `assignment:read` | 본인, 담당, 전체 | 200 | UC-L03 (담당자의 과제 목록도 이 API이다. API 1165) | `AssignmentController.list` (34~37) | `AssignmentService.list` (37~43) | API 893, 941~950 |
| 4장 ④ | POST | /assignments/{assignmentId}/submissions | `submission:create` | 본인 | 201 | UC-L04 (UC-M13으로 이어진다) | `SubmissionController.submit` (42~46) | `SubmissionService.submit` (64~85) | API 894, 952~972 |
| 4장 ⑤ | GET | /assignments/{assignmentId}/submissions/{submissionId} | `submission:read` | 본인, 담당, 전체 | 200 | UC-L05 (담당자의 제출물 조회도 이 API이다. API 1165) | `SubmissionController.get` (58~61) | `SubmissionService.get` (133~139) | API 895, 974~977 |
| 4장 ⑥ | PUT | /assignments/{assignmentId}/submissions/{submissionId} | `submission:update` | 본인 | 200 | UC-L06 (UC-M13으로 이어진다) | `SubmissionController.resubmit` (63~67) | `SubmissionService.resubmit` (87~131) | API 896, 979~997 |
| 4장 ⑦ | GET | /assignments/{assignmentId}/submissions/{submissionId}/submission-histories | `submission:read` | 본인, 담당, 전체 | 200 | UC-L07 | `SubmissionController.histories` (69~73) | `SubmissionService.histories` (141~152) | API 897, 999~1005 |
| 5장 ① | POST | /classes/{classId}/assignments | `assignment:create` | 담당 | 201 | UC-M01 | `AssignmentController.create` (39~44) | `AssignmentService.create` (45~57) | API 1126, 1169~1179 |
| 5장 ② | PUT | /assignments/{assignmentId} | `assignment:update` | 담당 | 200 | UC-M01 | `AssignmentController.update` (46~50) | `AssignmentService.update` (59~75) | API 1127, 1181~1190 |
| 5장 ③ | DELETE | /assignments/{assignmentId} | `assignment:delete` | 담당 | 204 | UC-M01 | `AssignmentController.delete` (52~56) | `AssignmentService.delete` (77~84) | API 1128, 1192~1195 |
| 5장 ⑯ | GET | /assignments/{assignmentId}/submissions | `submission:read` | 담당, 전체 | 200 | UC-M09 | `SubmissionController.list` (48~51) | `SubmissionService.list` (156~165) | API 1141, 1331~1339 |
| 5장 ⑰ | POST | /assignments/{assignmentId}/submissions/{submissionId}/grade | `submission:grade` | 담당 (API 1163 "채점 API의 접근 범위는 6.2를 따른다") | 200 | UC-M10 (UC-M13으로 이어진다) | `SubmissionController.grade` (75~79) | `SubmissionService.grade` (167~192) | API 1142, 1341~1360 |
| 5장 ㉛ | GET | /classes/{classId}/lesson-progresses/export | `progress:export` | 담당, 전체 | 200 | UC-M24 | `LessonProgressController.export` (43~46) | `LessonProgressService.export` (129~143) | API 1156, 공통은 1.5(126~145) |
| 5장 ㉜ | GET | /assignments/{assignmentId}/submissions/export | `submission:export` | 담당, 전체 | 200 | UC-M24 | `SubmissionController.export` (53~56) | `SubmissionService.export` (194~208) | API 1157, 공통은 1.5(126~145) |

v2의 파일 위치는 `V2 learning/rest/{LessonProgress,Assignment,Submission}Controller.java`, `V2 learning/service/{LessonProgress,Assignment,Submission}Service.java`이다. `SubmissionController`는 클래스에 `@RequestMapping("/api/v1/assignments/{assignmentId}/submissions")`(36)를 두고 나머지 둘은 `/api/v1`만 둔다.

권한 코드의 정의는 API 1572~1574(`progress`: read, update, export / `assignment`: read, create, update, delete / `submission`: read, create, update, export, grade)이다. 역할별 부여(API 1592~1598)에서 이 범위에 해당하는 것은 다음과 같다. v2의 시드(`V2 identity/service/PermissionCatalog.java` 61~92)도 같다.

| 역할 | 이 범위의 권한 |
|---|---|
| `LEARNER` | `progress:read`, `progress:update`, `assignment:read`, `submission:read`, `submission:create`, `submission:update` |
| `COURSE_MANAGER` | `progress:read`, `progress:export`, `assignment:read`, `submission:read`, `submission:export` |
| `COURSE_OPERATOR` | `progress:read`, `progress:export`, `assignment:read`, `assignment:create`, `assignment:update`, `assignment:delete`, `submission:read`, `submission:export` |
| `COURSE_INSTRUCTOR` | `progress:read`, `progress:export`, `assignment:read`, `submission:read`, `submission:grade`, `submission:export` |

## 2. API별 명세 요약

공통(API 1장): 경로의 ID는 uuid이고 형식이 올바르지 않으면 400(`COMMON_VALIDATION_FAILED`, API 13). 일시는 오프셋을 포함한 ISO 8601로 받고 응답은 UTC(API 11). 생성 201, 조회 200, 본문 없는 성공 204(API 21). 고유 오류에는 그 API에서만 나는 것만 적고 공통(검증 400, 401, 403, 404)은 생략한다(API 112).

### 4장 ① 차시별 진도 (API 910~914)

- 요청: 경로 `enrollmentId`만 있다. 페이지와 정렬은 없다.
- 응답: `LessonProgressResponse[]`. 필드는 `lessonId`, `title`, `sortOrder`, `durationSec`, `lastPositionSec`, `watchedSec`, `completed`, `completedAt`이다.
- 처리: 진도 행이 없는 차시는 미시작(`completed = false`, `watchedSec = 0`)으로 응답한다(914). 순서는 명세에 없다. v2는 차시의 `sort_order, id` 순이다(`V2-XML classes/LessonMapper.xml` 44~46).
- 고유 오류: 없다. UC-L01(UC 399, 401)은 사전 상태가 "수강 중인 수강 건"이고 수강 중이 아닌 경우를 대안 흐름으로 적었다. 명세에는 그 오류가 없고 v2는 수강 상태를 확인하지 않는다(10절 3번).

### 4장 ② 진도 저장 (API 916~939)

- 요청(전체 교체, 919)
  - `positionSec`(필수): 현재 재생 위치(초). 0 이상, 차시 길이 이하(920)
  - `playbackRate`(선택): 0.5~2.0, 기본 1.0. 서버 상한(2.0)을 초과하는 값은 상한으로 처리한다(921)
  - 누적 시청 시간은 받지 않고 서버가 계산한다. 권장 호출 주기는 재생 중 10초마다, 일시 정지와 종료 시 1회이다(922)
- 응답(925~928): `lastPositionSec`, `watchedSec`, `completed`, `progressRate`(수강 진도율 0.00~100.00). 응답 DTO의 이름은 명세에 없다.
- 고유 오류(931~932)
  - `400 COMMON_VALIDATION_FAILED`: 값의 범위 오류. `watchedSec`처럼 서버가 계산하는 필드가 요청에 있으면 무시하며 오류가 아니다
  - `400 ENROLLMENT_NOT_ENROLLED`: 수강 상태가 `ENROLLED`가 아님
- 처리(935~939)
  1. `LESSON_PROGRESS` 행을 잠그고(upsert) 직전 값(`last_position_sec`, `last_heartbeat_at`)과 비교한다.
  2. 시청 인정 조건: 직전 저장이 있고, 경과 시간 `elapsed`가 5초 이상 30초 이하이며, `adv = positionSec - last_position_sec`가 `0 < adv ≤ elapsed × min(playbackRate, 2.0) + 2초`일 때만 `[last_position_sec, positionSec)` 구간을 시청 맵에 기록한다. 첫 저장, 30초 초과 공백, 뒤로 이동한 위치, 앞으로 건너뛴 위치는 적립 없이 위치와 저장 시각만 갱신한다. 5초 미만의 연속 호출은 저장하지 않고 현재 값을 그대로 응답한다.
  3. `watched_sec`는 시청 맵에 표시된 비트 수이다(같은 구간의 반복은 다시 계산되지 않는다). `watched_sec / duration_sec >= 90%`이면 `completed = true`, `completed_at = now`이다. 완료된 차시는 되돌리지 않고 별도의 완료 API는 없다.
  4. 완료 상태가 0에서 1로 변경된 경우에만 `ENROLLMENT.progress_rate`(완료 차시 수 / 전체 차시 수 × 100)를 갱신하고 수료 조건(7.1)을 재검사한다. 충족하면 `COMPLETED`가 된다.
  5. 브라우저 종료 시의 저장용 POST(`navigator.sendBeacon`)는 "별도로 정의할 수 있다"고만 적혀 있다. 정의된 API가 아니므로 범위 밖이다.

### 4장 ③ 과제 목록 (API 941~950)

- 요청: 경로 `classId`만 있다. 페이지와 정렬은 없다.
- 응답(944): `AssignmentResponse[]`. `id`, `classId`, `title`, `dueAt`, `maxScore`, `required`, `submissionCount`, `mySubmission{submissionId, status, score(null 가능)}`. `mySubmission`은 제출이 없거나 학습자가 아니면 null이다.
- 고유 오류(947): `404 COMMON_NOT_FOUND`. 수강 중(`ENROLLED`, `COMPLETED`)이 아닌 학습자, 담당이 아닌 운영자와 강사.
- 처리(950): 학습자의 `mySubmission`은 호출자의 해당 차수 수강 등록(`ENROLLED`, `COMPLETED` 가운데 가장 최근)에 속한 제출물이 기준이다.
- 명세에 없는 것: 순서(v2는 `due_at, id`), `description`(v2의 응답에는 있다. 5절 C2), `submissionCount`의 의미(v2는 학습자에게 본인의 제출 여부만 센다. 5절 D2).

### 4장 ④ 과제 제출 (API 952~972)

- 요청(multipart/form-data, 954~957)
  - `enrollmentId`(필수): 내 수강 등록, `ENROLLED` 상태
  - `content`(조건부 필수): 0~10,000자. `content`와 `file` 가운데 하나 이상이 있어야 한다
  - `file`(조건부 필수): 최대 20MB. 확장자의 예시는 pdf, docx, hwp, zip, png, jpg
- 응답(960~962): `submissionId`, `status`(`SUBMITTED`), `submittedAt`
- 고유 오류(965~968)
  - `400 COMMON_VALIDATION_FAILED`: `content`와 `file`이 모두 없음, 파일의 크기와 확장자 오류
  - `400 ASSIGNMENT_DUE_DATE_PASSED`: 마감 후 제출
  - `400 ENROLLMENT_NOT_ENROLLED`: 수강 상태가 `ENROLLED`가 아님
  - `400 ASSIGNMENT_ALREADY_SUBMITTED`: 이미 제출함(이후의 변경은 ⑥으로 한다)
- 처리(971~972): 수강 등록과 과제마다 제출 행은 1건이다. 제출 후 수료 조건을 재검사한다(필수 과제 제출 수).
- 공통 규칙: 업로드 파일은 확장자, 크기(과제 20MB), MIME을 검사하고 저장 경로는 서버가 생성한다(API 123).

### 4장 ⑤ 제출물 조회 (API 974~977)

- 응답(977): `SubmissionResponse`. `submissionId`, `assignmentId`, `content`, `fileUrl`, `fileName`, `status`, `score`, `feedback`, `versionNo`, `submittedAt`, `gradedAt`.
- 고유 오류: 없다. 다른 사용자의 제출물은 404이다(UC 449, API 124 ④).

### 4장 ⑥ 재제출 (API 979~997)

- 요청(multipart/form-data, 전체 교체, 981~983): `content`(0~10,000자), `file`(최대 20MB). 둘 가운데 하나 이상이 있어야 한다. `enrollmentId`는 받지 않는다.
- 응답(986): `SubmissionResponse`(⑤와 같은 필드)
- 고유 오류(989~991)
  - `400 COMMON_VALIDATION_FAILED`: `content`와 `file`이 모두 없음, 파일 오류
  - `400 ASSIGNMENT_DUE_DATE_PASSED`: 마감 후 재제출
  - `400 ENROLLMENT_NOT_ENROLLED`: 수강 상태가 `ENROLLED`가 아님
- 처리(994~997)
  1. 마감(`dueAt`) 전까지만 할 수 있다.
  2. 채점 전(`SUBMITTED`)의 재제출은 현재 행을 덮어쓰고 이력을 남기지 않는다. 이전 파일은 삭제할 수 있다.
  3. 채점 후(`GRADED`, `REJECTED`)의 재제출은 같은 트랜잭션에서 이전 본을 `SUBMISSION_HISTORY`에 보관하고, 현재 행을 `SUBMITTED`로 초기화(점수, 피드백, 채점 정보 null)한 뒤 `version_no + 1`로 올린다. 이력이 참조하는 이전 파일은 삭제하지 않는다.
  4. 재제출 후 수료 조건을 재검사한다(반려 후 재제출하면 다시 제출한 것으로 계산한다).

### 4장 ⑦ 제출 이력 (API 999~1005)

- 요청(1002): Query `page`, `size`(선택). 정렬은 `versionNo desc`로 고정이다. `sort`는 받지 않는다.
- 응답(1005): `PageResponse<SubmissionHistoryResponse>`. `versionNo`, `content`, `fileUrl`, `fileName`, `score`, `feedback`, `status`, `submittedAt`, `gradedAt`, `archivedAt`.
- 공통: `page` 기본 0, `size` 기본 20(1~100). `PageResponse`는 `items`, `page`, `size`, `totalElements`, `totalPages`이다(API 1.2).

### 5장 ① 과제 등록 (API 1169~1179)

- 요청(1172~1176)
  - `title`(필수): 1~200자
  - `description`(필수): 1~10,000자
  - `dueAt`(필수): 마감 일시, 현재 이후
  - `maxScore`(필수): 만점, 1~1000 (기본 100). "필수"와 "기본 100"이 함께 적혀 있다. v2는 필수(`@NotNull`)로 구현했다(`V2 learning/service/dto/AssignmentCreateRequest.java`)
  - `required`(선택): 수료 조건 포함 여부, 기본 true
- 응답(1179): `assignmentId`(생성된 과제 ID). 응답 DTO의 이름은 명세에 없다.
- 고유 오류: 없다.

### 5장 ② 과제 수정 (API 1181~1190)

- 요청(1184): ①과 같은 필드로 전체를 교체한다. 제출물이 있으면 `dueAt`은 연장만 할 수 있고 `maxScore`는 변경할 수 없다.
- 응답(1187): `AssignmentResponse`
- 고유 오류(1190): `400 COMMON_INVALID_STATE`. 제출물이 있는 과제의 만점 변경. 마감 일시를 앞당긴 경우의 오류는 적혀 있지 않다(10절 9번).
- 관련: 차수 개설로 복제된 과제의 일정은 운영자가 이 API로 조정한다(API 666).

### 5장 ③ 과제 삭제 (API 1192~1195)

- 응답: 본문 없음(204)
- 고유 오류(1195): `400 COMMON_INVALID_STATE`. 제출물이 있는 과제.

### 5장 ⑯ 과제 제출 목록 (API 1331~1339)

- 요청(1334~1336): Query `status`(선택, `SubmissionStatus`), `keyword`(선택, 1~50자, 이름), `page`, `size`, `sort`(선택, `submittedAt`). 기본 정렬은 명세에 없다. v2는 `submittedAt,desc`이다.
- 응답(1339): `PageResponse<SubmissionResponse>`. `submissionId`, `enrollmentId`, `userName`, `status`, `score`, `versionNo`, `submittedAt`, `gradedAt`. ⑤의 `SubmissionResponse`와 필드가 다르다(10절 6번).
- 고유 오류: 없다. 담당하지 않는 차수의 과제는 404이다(UC 679).

### 5장 ⑰ 과제 채점, 반려 (API 1341~1360)

- 요청(1344~1346)
  - `score`(필수): 0~과제의 `maxScore`
  - `feedback`(선택): 0~2,000자
  - `status`(선택): `GRADED` 또는 `REJECTED`, 기본 `GRADED`
- 응답(1349~1352): `submissionId`, `status`(처리 후 상태), `score`, `gradedAt`
- 고유 오류(1355): `400 COMMON_VALIDATION_FAILED`. 점수의 범위 오류.
- 처리(1358~1360)
  1. 같은 요청을 반복하면 값을 덮어쓰는 멱등 동작이며 채점 값 자체는 이력으로 남기지 않는다.
  2. `GRADED`는 학습자에게 채점 완료 알림을 발송한다.
  3. `REJECTED`는 제출 완료에서 제외되므로 수료 조건을 재검사하고 재제출 안내 알림을 발송한다.
- 관련: 채점자는 `graded_by`에 남고, 차수의 담당자를 변경해도 과거의 채점 기록은 유지한다(API 3장 ⑦의 처리, 727).

### 5장 ㉛ 진도 추출, ㉜ 제출물과 성적 추출 (API 1156~1157, 공통 126~145)

- 요청: 경로의 대상 ID. Query `format`(선택): `xlsx`(기본), `csv`. Query 필터는 해당 목록 API와 같고 페이지는 적용하지 않는다(134~135). ㉜의 필터는 ⑯과 같은 `status`, `keyword`이다. ㉛은 대응하는 목록 API가 이 범위에 없어 필터가 정해져 있지 않다(v2는 `format`만 받는다).
- 응답: 파일 내려받기(`Content-Disposition: attachment`, 138). 열의 구성은 명세에 없다.
- 고유 오류(141): `400 COMMON_VALIDATION_FAILED`. 서버 상한(예: 50,000건) 초과.
- 처리(144): 대량 추출은 감사 로그를 남긴다.

## 3. 엔티티와 테이블

컬럼은 NEW-스키마 기준이다. `schema.sql`(PostgreSQL)도 같은 줄에 같은 내용이다. 스키마 파일의 첫 줄에 "엔티티 정의서에서 생성한다. 직접 수정하지 않는다"는 주석이 있고, 이 범위의 테이블은 수정할 것이 없다.

### 3.1 LESSON_PROGRESS (NEW-스키마 293~307, ENT 326~342)

| 컬럼 | 타입 | NULL | 기본값 | 설명 |
|---|---|---|---|---|
| ID | UUID | N | - | 식별자 |
| ENROLLMENT_ID | UUID | N | - | 수강 등록 |
| LESSON_ID | UUID | N | - | 차시 |
| LAST_POSITION_SEC | INTEGER | N | 0 | 마지막 재생 위치(초) |
| WATCHED_SEC | INTEGER | N | 0 | 인정된 고유 시청 시간(초). 서버가 시청 맵에서 계산한다 |
| WATCHED_MAP | BYTEA | N | 없음 | 시청 맵. 1초에 1비트, 인정된 구간만 표시한다(최대 약 9시간) |
| LAST_HEARTBEAT_AT | TIMESTAMP(3) WITH TIME ZONE | Y | - | 마지막 진도 저장 수신 시각(서버 시각). 경과 시간 검증의 기준 |
| COMPLETED | BOOLEAN | N | FALSE | 완료 여부(되돌리지 않는다) |
| COMPLETED_AT | TIMESTAMP WITH TIME ZONE | Y | - | 완료 일시 |
| CREATED_AT | TIMESTAMP WITH TIME ZONE | N | CURRENT_TIMESTAMP | 생성 일시 |
| UPDATED_AT | TIMESTAMP WITH TIME ZONE | N | CURRENT_TIMESTAMP | 수정 일시 |

- 제약: `PRIMARY KEY (ID)`, `UNIQUE (ENROLLMENT_ID, LESSON_ID)`(306), FK `ENROLLMENT_ID → ENROLLMENT(ID)`(609), FK `LESSON_ID → LESSON(ID)`(610). 별도의 인덱스는 없다.
- ENT 335는 `watched_map`의 기본값을 "빈 값"으로 적었지만 DDL에는 DEFAULT가 없다. INSERT할 때 빈 바이트 배열을 넣어야 한다(v2 엔티티의 기본값이 `new byte[0]`이다).
- 상태: `COMPLETED`는 false에서 true로만 변경된다. 행이 없는 것이 미시작이다.

### 3.2 ASSIGNMENT (NEW-스키마 310~321, 323, ENT 346~360)

| 컬럼 | 타입 | NULL | 기본값 | 설명 |
|---|---|---|---|---|
| ID | UUID | N | - | 식별자 |
| CLASS_ID | UUID | N | - | 차수 |
| TITLE | VARCHAR(200) | N | - | 제목 |
| DESCRIPTION | TEXT | N | - | 설명 |
| DUE_AT | TIMESTAMP WITH TIME ZONE | N | - | 마감 일시 |
| MAX_SCORE | INTEGER | N | 100 | 만점(1~1000). CHECK 제약은 없다 |
| REQUIRED | BOOLEAN | N | TRUE | 수료 조건 포함 여부 |
| CREATED_AT | TIMESTAMP WITH TIME ZONE | N | CURRENT_TIMESTAMP | 생성 일시 |
| UPDATED_AT | TIMESTAMP WITH TIME ZONE | N | CURRENT_TIMESTAMP | 수정 일시 |

- 제약: `PRIMARY KEY (ID)`, `IX_ASSIGNMENT_1 (CLASS_ID, REQUIRED)`(323), FK `CLASS_ID → CLASS(ID)`(611).
- 상태 enum은 없다. 작성자 컬럼도 없다.
- 복제 원본은 `COURSE_ASSIGNMENT`(NEW-스키마 157~166: `TITLE`, `DESCRIPTION`, `MAX_SCORE`, `REQUIRED`, `SORT_ORDER`)이다. `ASSIGNMENT`에는 `SORT_ORDER`가 없고 `COURSE_ASSIGNMENT`에는 `DUE_AT`이 없다(일정은 차수를 개설할 때 정한다. ENT 14).

### 3.3 SUBMISSION (NEW-스키마 326~343, 345, ENT 362~381)

| 컬럼 | 타입 | NULL | 기본값 | 설명 |
|---|---|---|---|---|
| ID | UUID | N | - | 식별자 |
| ASSIGNMENT_ID | UUID | N | - | 과제 |
| ENROLLMENT_ID | UUID | N | - | 수강 등록 |
| CONTENT | TEXT | Y | - | 제출 내용 |
| FILE_URL | VARCHAR(500) | Y | - | 첨부 파일 경로 |
| FILE_NAME | VARCHAR(255) | Y | - | 원본 파일 이름 |
| SCORE | INTEGER | Y | - | 점수(0~과제의 만점) |
| FEEDBACK | TEXT | Y | - | 피드백 |
| STATUS | VARCHAR(20) | N | 'SUBMITTED' | SUBMITTED, GRADED, REJECTED |
| VERSION_NO | INTEGER | N | 1 | 현재 본의 회차(채점 후 재제출마다 +1) |
| SUBMITTED_AT | TIMESTAMP WITH TIME ZONE | N | CURRENT_TIMESTAMP | 제출 일시 |
| GRADED_AT | TIMESTAMP WITH TIME ZONE | Y | - | 채점 일시 |
| GRADED_BY | UUID | Y | - | 채점자(강사) |
| UPDATED_AT | TIMESTAMP WITH TIME ZONE | N | CURRENT_TIMESTAMP | 수정 일시 |

- 제약: `PRIMARY KEY (ID)`, `UNIQUE (ASSIGNMENT_ID, ENROLLMENT_ID)`(342), `IX_SUBMISSION_1 (ENROLLMENT_ID, STATUS)`(345), FK `ASSIGNMENT_ID → ASSIGNMENT(ID)`(612), FK `ENROLLMENT_ID → ENROLLMENT(ID)`(613), FK `GRADED_BY → USERS(ID)`(614).
- `CREATED_AT`이 없다. 최초 제출 일시는 재제출하면 남지 않는다(`SUBMITTED_AT`이 갱신된다).
- 제출자의 사용자 ID 컬럼이 없다. 제출자는 `ENROLLMENT.USER_ID`로 안다.
- 상태 `SubmissionStatus`(API 1791)와 전이

| 전이 | 계기 | 함께 변경되는 것 |
|---|---|---|
| (없음) → SUBMITTED | 제출(④) | `VERSION_NO = 1`, `SUBMITTED_AT = now` |
| SUBMITTED → SUBMITTED | 채점 전의 재제출(⑥) | 내용과 파일을 덮어쓴다. `VERSION_NO`는 그대로, `SUBMITTED_AT = now`, 이력 없음 |
| SUBMITTED → GRADED 또는 REJECTED | 채점, 반려(⑰) | `SCORE`, `FEEDBACK`, `GRADED_AT = now`, `GRADED_BY = 현재 사용자` |
| GRADED ↔ REJECTED, GRADED → GRADED, REJECTED → REJECTED | 채점의 반복(⑰, 멱등 덮어쓰기) | 위와 같다. 이력 없음 |
| GRADED 또는 REJECTED → SUBMITTED | 채점 후의 재제출(⑥) | 이전 본을 이력에 보관한다. `VERSION_NO + 1`, `SCORE`, `FEEDBACK`, `GRADED_AT`, `GRADED_BY`를 null로, `SUBMITTED_AT = now` |

### 3.4 SUBMISSION_HISTORY (NEW-스키마 348~364, ENT 383~401)

| 컬럼 | 타입 | NULL | 기본값 | 설명 |
|---|---|---|---|---|
| ID | UUID | N | - | 식별자 |
| SUBMISSION_ID | UUID | N | - | 과제 제출 |
| VERSION_NO | INTEGER | N | - | 보관된 회차 |
| CONTENT | TEXT | Y | - | 제출 내용 |
| FILE_URL | VARCHAR(500) | Y | - | 첨부 파일 경로 |
| FILE_NAME | VARCHAR(255) | Y | - | 원본 파일 이름 |
| SCORE | INTEGER | Y | - | 점수 |
| FEEDBACK | TEXT | Y | - | 피드백 |
| STATUS | VARCHAR(20) | N | - | GRADED, REJECTED(보관되는 것은 채점된 본뿐이다. ENT 395) |
| SUBMITTED_AT | TIMESTAMP WITH TIME ZONE | N | - | 제출 일시 |
| GRADED_AT | TIMESTAMP WITH TIME ZONE | Y | - | 채점 일시 |
| GRADED_BY | UUID | Y | - | 채점자(강사) |
| ARCHIVED_AT | TIMESTAMP WITH TIME ZONE | N | CURRENT_TIMESTAMP | 보관 일시 |

- 제약: `PRIMARY KEY (ID)`, `UNIQUE (SUBMISSION_ID, VERSION_NO)`(363), FK `SUBMISSION_ID → SUBMISSION(ID)`(615), FK `GRADED_BY → USERS(ID)`(616).
- 공지의 이력(`NOTICE_HISTORY`, JSON 스냅샷)과 달리 컬럼을 그대로 복사한 행이다. `JsonUtil`은 필요 없다.

### 3.5 이 범위가 읽는 다른 테이블

| 테이블 | NEW-스키마 | 이 범위가 쓰는 컬럼 |
|---|---|---|
| `ENROLLMENT` | 269~287, 인덱스 289~290 | `USER_ID`(소유), `CLASS_ID`, `STATUS`, `PROGRESS_RATE NUMERIC(5,2)`(진도 저장이 갱신), `APPLIED_AT`(가장 최근 수강 건의 기준), `APPROVED_AT`(진도 추출의 대상) |
| `LESSON` | 255~266 | `CLASS_ID`, `TITLE`, `SORT_ORDER`, `DURATION_SEC` |
| `CLASS` | 218~237 | `MIN_PROGRESS_RATE`(수료 판정), `END_DATE`(복제된 과제의 마감) |
| `CLASS_STAFF` | 243~250, 인덱스 252 | PK `(CLASS_ID, USER_ID, STAFF_ROLE)`. `STAFF_ROLE`은 `OPERATOR`, `INSTRUCTOR` |
| `USERS` | 528~ | `NAME`(제출 목록의 `userName`), `EMAIL`(진도 추출) |
| `COURSE_ASSIGNMENT` | 157~166 | 차수 개설 시의 복제 원본 |

`ENROLLMENT`의 부분 유일 인덱스(`UX_ENROLLMENT_ACTIVE`: `(USER_ID, CLASS_ID) WHERE STATUS IN ('APPLIED', 'WAITING', 'ENROLLED')`)는 `schema-postgresql.sql` 3줄에만 있다. 한 사용자가 같은 차수에 수강 건을 여러 개 가질 수 있으므로(취소, 만료, 수료 후의 재신청) 과제 목록의 `mySubmission`은 "가장 최근" 수강 건으로 정한다.

### 3.6 v2 엔티티와 다른 점

v2의 엔티티는 `V2 learning/repository/entity/{Assignment,LessonProgress,Submission,SubmissionHistory}.java`와 `SubmissionStatus.java`이다. V2 스키마는 `lms-api-v2\src\main\resources\db\schema-h2.sql` 285~355이다.

| 항목 | v2 | NEW(목표) |
|---|---|---|
| 불리언 컬럼 | `lesson_progress.is_completed`, `assignment.is_required`(필드는 `completed`, `required`이고 `resultMap`으로 연결) | `COMPLETED`, `REQUIRED`. `resultType`으로 읽는다 |
| 시각 타입 | `OffsetDateTime` | `Instant` |
| 클래스 이름과 패키지 | `Assignment`, `repository/entity` | `AssignmentEntity`, `repository/dto` |
| 그 밖의 컬럼 | 타입, 기본값, 유일 제약, 인덱스, FK가 NEW와 같다 | 같다 |
| 조회 결과 객체 | `SubmissionRow extends Submission`(+`userId`, `userName`), `LessonProgressExportRow` | 상속하지 않는 조회 전용 `~Entity`. `Row` 접미어를 쓰지 않는다 |
| 엔티티의 기본값 | `id = UuidV7.next()`, `status = SUBMITTED`, `versionNo = 1`, `submittedAt = now`, `watchedMap = new byte[0]`, `maxScore = 100`, `required = true` | 공지의 `NoticeEntity`와 같은 방식으로 필드 초기값을 둔다 |

차수 쪽의 차이도 이 범위에 영향을 준다. v2의 `class` 테이블에는 `operator_id`, `instructor_id`가 있고 `class_staff`가 없다(V2 스키마 218~238). `enrollment.is_completed`도 v2에만 있는 이름이다.

## 4. 업무 규칙

"v2 위치"의 클래스는 `V2 learning/service/` 아래에 있다. 다른 폴더의 것은 경로를 적었다. 줄 번호는 2026-12-25에 다시 읽어 확인했다.

### 4.1 진도 저장의 시청 인정 (4장 ②)

| 순서 | 규칙 | 명세 | v2 구현 | v2 위치 |
|---|---|---|---|---|
| 1 | 수강 건 | 본인 수강 건이어야 하고 `ENROLLED`가 아니면 `ENROLLMENT_NOT_ENROLLED`(API 932) | 본인 것이 아니면 404, `ENROLLED`가 아니면 `NOT_ENROLLED` | `LessonProgressService.save` 71, `V2 classes/service/ClassAccess.myActiveEnrollment` 125~131 |
| 2 | 차시 | 경로의 `lessonId`. 수강 건의 차수에 속해야 한다는 문장은 없다 | 차시가 없으면 404, 차시의 차수가 수강 건의 차수와 다르면 404 | `save` 72~75 |
| 3 | 재생 위치 | `positionSec`는 0 이상, 차시 길이 이하(API 920) | DTO의 `@NotNull @Min(0)`, 길이를 초과하면 검증 오류(필드 `positionSec`). 길이와 같으면 저장한다 | `dto/LessonProgressUpdateRequest`, `save` 76~79 |
| 4 | 배속 | 0.5~2.0, 기본 1.0, 2.0을 초과하면 2.0으로 처리(API 921) | `@DecimalMin("0.5")`만 검증한다. null이면 1.0, `Math.min(값, 2.0)` | `dto/LessonProgressUpdateRequest`, `save` 80 |
| 5 | 행 잠금 | `LESSON_PROGRESS` 행을 잠그고(upsert) 직전 값과 비교(API 935) | `SELECT ... FOR UPDATE`로 읽고, 없으면 INSERT한다 | `save` 83, `V2-XML learning/LessonProgressMapper.xml` 74~78 |
| 6 | 첫 저장 | 적립 없이 위치와 저장 시각만 갱신(API 936) | 위치와 저장 시각을 넣은 행을 INSERT하고 반환한다. `watched_sec` 0, 빈 시청 맵 | `save` 84~93 |
| 7 | 최소 간격 | 5초 미만의 연속 호출은 저장하지 않고 현재 값을 그대로 응답(API 936) | 경과 시간(밀리초 단위로 계산)이 5초 미만이면 아무것도 저장하지 않고 저장되어 있는 행으로 응답한다 | `save` 94~98, 상수 43 |
| 8 | 인정 조건 | `5 ≤ elapsed ≤ 30`이고 `0 < adv ≤ elapsed × min(playbackRate, 2.0) + 2`(API 936) | `elapsed <= 30 && advance > 0 && advance <= elapsed * rate + 2` | `save` 99~101, 상수 45~46 |
| 9 | 시청 맵 | `[last_position_sec, positionSec)` 구간을 기록. `watched_sec`는 표시된 비트 수(API 936~937) | `BitSet.valueOf(watchedMap)`, `set(min(직전 위치, 32768), min(현재 위치, 32768))`, `watchedSec = cardinality()` | `save` 102~106, 상수 48 |
| 10 | 완료 | `watched_sec / duration_sec >= 90%`이면 `completed = true`, `completed_at = now`. 되돌리지 않는다(API 937) | 완료되지 않은 행이고 `watchedSec * 10 >= durationSec * 9`(정수 비교)이면 완료로 변경한다 | `save` 107~112 |
| 11 | 위치와 저장 시각 | 인정하지 않는 경우에도 위치와 저장 시각은 갱신(API 936) | 5초 이상이면 인정 여부와 관계없이 `lastPositionSec`, `lastHeartbeatAt`을 갱신하고 UPDATE한다 | `save` 114~116 |
| 12 | 진도율 | 완료가 0에서 1로 변경된 경우에만 `ENROLLMENT.progress_rate` = 완료 차시 수 / 전체 차시 수 × 100(API 938) | `completed × 100 / total`, 소수 둘째 자리, `HALF_UP`. 수강 건을 저장한다 | `save` 117~123 |
| 13 | 수료 재검사 | 같은 경우에 수료 조건(7.1)을 재검사(API 938) | `completionService.recheck(enrollmentId)` | `save` 124 |
| 14 | 응답 | `lastPositionSec`, `watchedSec`, `completed`, `progressRate`(API 925~928) | 진도 행의 값과 수강 건의 진도율 | `toSaved` 145~148 |

v2에서 확인한 세부 사항이다. 명세에 적혀 있지 않은 것은 그렇게 적었다.

- 5초 미만의 호출은 위치도 갱신하지 않는다. 응답의 `lastPositionSec`는 요청한 값이 아니라 저장되어 있는 값이다.
- 30초를 초과한 공백, 뒤로 이동한 위치, 인정 범위를 초과해 앞으로 이동한 위치는 위치와 저장 시각만 갱신한다. 그다음 호출부터 다시 인정된다.
- 완료된 뒤에도 시청 맵과 `watched_sec`는 계속 갱신된다. 완료 여부와 완료 일시만 유지된다. 진도율 갱신과 수료 재검사는 완료가 새로 된 호출에서만 한다.
- 시청 맵은 `java.util.BitSet.toByteArray()`의 표현이다(리틀 엔디언, 뒤쪽의 0 바이트는 생략). 상한은 32,768비트(4096바이트)이고 그 뒤의 구간은 기록되지 않는다. 그래서 길이가 36,409초(약 10.1시간) 이상인 차시는 90%에 도달할 수 없다. 명세와 ENT 335는 "최대 약 9시간 분량"이라고만 적었다.
- 배속은 클라이언트가 준 값이다. 항상 2.0을 주면 10초마다 22초까지 인정된다. 명세의 규칙 그대로이다.
- 차수의 학습 기간(`start_date`, `end_date`)과 차수의 상태에 따른 제약은 명세와 v2에 없다. 수강 상태만 확인한다. 마감(`CLOSED`)된 차수에서도 `ENROLLED` 수강 건의 학습은 계속된다(API 708).
- 첫 저장의 경합: 같은 수강 건과 차시의 첫 저장이 동시에 두 번 오면 둘 다 행이 없다고 읽고 INSERT하여 한쪽이 `UNIQUE (ENROLLMENT_ID, LESSON_ID)` 위반이 된다. v2에서는 400(검증 오류, 필드 `body`)이 된다(`V2 common/GlobalExceptionHandler` 85~89). 명세는 "행을 잠그고(upsert)"이다.
- 진도율 저장: `classAccess.saveEnrollment`는 71줄에서 읽은 수강 건의 모든 컬럼을 저장한다(`V2-XML classes/EnrollmentMapper.xml` 33~51). 그 사이에 다른 요청이 수강 건의 상태를 변경했다면(강제 취소 등) 이전 상태로 덮어쓴다. NEW에서는 진도율만 변경하는 UPDATE를 쓴다.

### 4.2 차시별 진도 조회 (4장 ①)

| 규칙 | 명세 | v2 구현 | v2 위치 |
|---|---|---|---|
| 대상 | 본인 수강 건 | `LEARNER` 역할이 `progress:read`를 부여하지 않으면 403, 본인 것이 아니면 404. 수강 상태는 확인하지 않는다 | `LessonProgressService.list` 57, `V2 classes/service/ClassAccess.myEnrollment` 116~122 |
| 목록 | 차시마다 한 항목. 진도 행이 없으면 미시작(API 914) | 수강 건의 진도 행을 차시 ID로 묶고 차수의 차시 목록(`sort_order, id` 순)을 따라 응답을 생성한다. 행이 없으면 0, 0, false, null | `list` 58~66, `V2-XML classes/LessonMapper.xml`의 `findByClassId` |

### 4.3 과제 등록, 수정, 삭제 (5장 ①~③)

| 규칙 | 명세 | v2 구현 | v2 위치 |
|---|---|---|---|
| 입력 | `title` 1~200자, `description` 1~10,000자, `maxScore` 1~1000, `required` 기본 true(API 1172~1176) | `@NotBlank @Size(max = 200)`, `@NotBlank @Size(max = 10000)`, `@NotNull @Min(1) @Max(1000)`, `Boolean isRequired`(null이면 true) | `dto/AssignmentCreateRequest`, `dto/AssignmentUpdateRequest`, `AssignmentService.apply` 86~93 |
| 마감 일시(등록) | 현재 이후(API 1174) | `dueAt`이 현재보다 뒤가 아니면 검증 오류(필드 `dueAt`). 현재와 같아도 오류이다 | `AssignmentService.create` 48~50 |
| 등록의 응답 | `assignmentId`(API 1179) | `AssignmentCreatedResponse(assignmentId)` | `create` 56 |
| 수정 | ①과 같은 필드로 전체 교체(API 1184) | 모든 필드를 덮어쓴다. "현재 이후"는 검사하지 않는다 | `update` 71~73 |
| 수정: 만점 | 제출물이 있으면 변경할 수 없다. `400 COMMON_INVALID_STATE`(API 1184, 1190) | 제출물 수가 0보다 크고 만점이 다르면 `INVALID_STATE` | `update` 62~66 |
| 수정: 마감 일시 | 제출물이 있으면 연장만 할 수 있다(API 1184). 오류 코드는 적혀 있지 않다 | 제출물이 있고 요청의 `dueAt`이 저장된 값보다 앞이면 검증 오류(필드 `dueAt`). 같은 값은 허용한다 | `update` 67~69 |
| 수정의 응답 | `AssignmentResponse`(API 1187) | `toResponse(assignment, null)`. `mySubmission`은 null, `submissionCount`는 전체 제출 수 | `update` 74 |
| 삭제 | 제출물이 있으면 `400 COMMON_INVALID_STATE`(API 1195) | 제출물 수가 0보다 크면 `INVALID_STATE`, 아니면 행을 삭제한다 | `delete` 80~83 |

- 차수의 상태에 따른 제약은 과제에 없다. 차시에는 `CLOSED` 차수에서 변경할 수 없다는 규칙이 있다(API 755, 766, 771).
- 과제를 등록, 수정, 삭제한 뒤에는 수료 조건을 재검사하지 않는다(명세 7.1의 시점 목록에도 없다). 필수 과제를 삭제하거나 필수 여부를 해제해서 조건을 충족하게 된 수강 건은 그 수강생의 다음 학습 활동 때 수료로 변경된다.
- 작성자를 저장하는 컬럼이 없다.

### 4.4 과제 제출 (4장 ④)

v2의 확인 순서 그대로 적는다(`SubmissionService.submit` 64~85).

| 순서 | 규칙 | 명세 | v2 구현 | v2 위치 |
|---|---|---|---|---|
| 1 | 수강 건 | `enrollmentId`는 내 수강 등록이고 `ENROLLED`(API 955, 967) | 누락되면 검증 오류(Controller의 `@Valid`), 본인 것이 아니면 404, `ENROLLED`가 아니면 `NOT_ENROLLED` | `dto/SubmissionCreateRequest`, `submit` 69 |
| 2 | 과제 | 경로의 `assignmentId` | 과제가 없거나 수강 건의 차수에 속하지 않으면 404 | `submit` 70~71 |
| 3 | 본문 | `content`와 `file` 가운데 하나 이상, `content`는 10,000자 이하(API 956~957, 965) | 공백뿐인 내용과 빈 파일은 없는 것으로 다룬다. 둘 다 없으면 검증 오류(필드 `content`), 10,000자를 초과하면 검증 오류 | `validateBody` 235~244 |
| 4 | 마감 | 마감 후에는 `ASSIGNMENT_DUE_DATE_PASSED`(API 966) | 현재가 `dueAt`보다 뒤이면 `DUE_DATE_PASSED`. 같은 시각은 허용한다 | `requireBeforeDue` 246~250 |
| 5 | 중복 | 수강 등록과 과제마다 1건. 이미 있으면 `ASSIGNMENT_ALREADY_SUBMITTED`(API 968, 971) | 같은 과제와 수강 건의 제출물이 있으면 `ALREADY_SUBMITTED` | `submit` 75~77 |
| 6 | 저장 | `SUBMITTED` | 내용(공백뿐이면 null), 파일을 저장하고 `fileUrl`, `fileName`을 넣는다. `status = SUBMITTED`, `versionNo = 1`, `submittedAt = now` | `submit` 78~82, `setBody` 253~263 |
| 7 | 수료 재검사 | 제출 후 재검사(API 972) | `completionService.recheck(enrollmentId)` | `submit` 83 |
| 8 | 응답 | `submissionId`, `status`, `submittedAt`(API 960~962) | `SubmissionCreatedResponse` | `submit` 84 |

- 파일의 확장자와 크기는 6번의 파일 저장 안에서 검사한다. 그래서 확장자가 올바르지 않은 파일이라도 마감이 지났으면 마감 오류가, 이미 제출했으면 중복 오류가 먼저 반환된다.
- 동시성: 5번은 조회한 뒤에 INSERT하는 방식이다. 같은 제출이 동시에 두 번 오면 한쪽은 `UNIQUE (ASSIGNMENT_ID, ENROLLMENT_ID)` 위반이 되어 400(검증 오류, 필드 `body`)이 된다.

### 4.5 재제출 (4장 ⑥)

`SubmissionService.resubmit` 87~131의 순서이다.

| 순서 | 규칙 | 명세 | v2 구현 | v2 위치 |
|---|---|---|---|---|
| 1 | 본인 범위 | 본인(API 896) | `LEARNER` 역할이 `submission:update`를 부여하지 않으면 403 | `resubmit` 92~94 |
| 2 | 제출물 | 경로의 과제와 제출물 | 제출물이 없거나 경로의 과제에 속하지 않으면 404 | `resubmit` 95~98, `find` 213~216 |
| 3 | 수강 건 | `ENROLLED`가 아니면 `ENROLLMENT_NOT_ENROLLED`(API 991) | 제출물의 수강 건이 본인 것이 아니면 404, `ENROLLED`가 아니면 `NOT_ENROLLED`. 수료한 수강 건도 재제출할 수 없다 | `resubmit` 100 |
| 4 | 본문, 마감 | ④와 같다(API 989~990, 994) | ④와 같은 검사 | `resubmit` 101~102 |
| 5 | 채점 전 | 현재 행을 덮어쓰고 이력을 남기지 않는다(API 995) | `status`가 `SUBMITTED`이면 이력 없이 내용만 교체한다. `versionNo`는 그대로이다 | `resubmit` 103, 125 |
| 6 | 채점 후 | 이전 본을 `SUBMISSION_HISTORY`에 보관하고 `SUBMITTED`로 초기화(점수, 피드백, 채점 정보 null), `version_no + 1`(API 996) | `versionNo`, `content`, `fileUrl`, `fileName`, `score`, `feedback`, `status`, `submittedAt`, `gradedAt`, `gradedBy`를 복사한 이력을 INSERT하고 현재 행을 초기화한다 | `resubmit` 103~124 |
| 7 | 전체 교체 | 요청은 전체 교체(API 981) | 파일이 없으면 기존 첨부(`fileUrl`, `fileName`)를 비우고, 내용이 없으면 null로 저장한다 | `setBody` 253~263 |
| 8 | 제출 일시 | 적혀 있지 않다 | `submittedAt = now`(채점 전의 재제출도 갱신한다) | `resubmit` 126 |
| 9 | 이전 파일 | 채점 전의 재제출은 이전 파일을 삭제할 수 있다. 이력이 참조하는 파일은 삭제하지 않는다(API 995~996) | 어느 경우에도 삭제하지 않는다 | - |
| 10 | 수료 재검사 | 재제출 후 재검사(API 997) | `completionService.recheck` | `resubmit` 129 |
| 11 | 응답 | `SubmissionResponse`(API 986) | `toResponse(submission, 제출자 이름)` | `resubmit` 130 |

이력의 `archived_at`은 엔티티의 기본값(생성 시각)이다. 이력의 `status`에는 `GRADED`나 `REJECTED`만 들어간다(6번의 조건).

### 4.6 채점, 반려 (5장 ⑰)

| 규칙 | 명세 | v2 구현 | v2 위치 |
|---|---|---|---|
| 대상 | 과제와 그 과제의 제출물 | 과제가 범위 밖이면 403 또는 404, 제출물이 없거나 경로의 과제에 속하지 않으면 404 | `SubmissionService.grade` 170~174 |
| 점수 | 필수, 0~과제의 `maxScore`(API 1344, 1355) | DTO의 `@NotNull @Min(0)`, 만점을 초과하면 검증 오류(필드 `score`) | `dto/SubmissionGradeRequest`, `grade` 175~177 |
| 피드백 | 선택, 0~2,000자(API 1345) | `@Size(max = 2000)`. 누락되면 null로 덮어쓴다 | `dto/SubmissionGradeRequest`, `grade` 183 |
| 상태 | `GRADED` 또는 `REJECTED`, 기본 `GRADED`(API 1346) | 타입은 `SubmissionStatus`이다. null이면 `GRADED`, `SUBMITTED`이면 검증 오류(필드 `status`) | `grade` 178~181 |
| 저장 | 같은 요청을 반복하면 값을 덮어쓴다. 채점 값은 이력으로 남기지 않는다(API 1358) | 현재 상태와 관계없이 `score`, `feedback`, `status`, `gradedAt = now`, `gradedBy = 현재 사용자`를 저장한다 | `grade` 182~187 |
| 수료 재검사 | `REJECTED`는 제출 완료에서 제외되므로 재검사(API 1360). 7.1은 "채점, 반려 직후" | `GRADED`와 `REJECTED` 모두 재검사한다 | `grade` 189 |
| 알림 | `GRADED`는 채점 완료 알림, `REJECTED`는 재제출 안내 알림(API 1359~1360) | 구현하지 않았다(주석만 있다) | `grade` 188 |
| 응답 | `submissionId`, `status`, `score`, `gradedAt`(API 1349~1352) | `SubmissionGradedResponse` | `grade` 190~191 |

- 반복한 요청의 결과는 `score`, `feedback`, `status`가 같고 `gradedAt`만 갱신된다.
- 마감 전에도 채점할 수 있다(제약이 없다). 반려에도 `score`는 필수이다(명세와 v2가 같다).
- 수료(`COMPLETED`)한 수강 건의 제출물을 반려해도 수료는 되돌리지 않는다. 재검사는 `ENROLLED` 수강 건만 다룬다(`V2 classes/service/CompletionService.recheck` 50~53, API 1765).

### 4.7 과제 목록 (4장 ③), 제출 목록 (5장 ⑯), 제출물과 이력 조회 (4장 ⑤, ⑦)

| 규칙 | 명세 | v2 구현 | v2 위치 |
|---|---|---|---|
| 과제 목록의 순서 | 적혀 있지 않다 | `due_at, id` | `V2-XML learning/AssignmentMapper.xml` 58~60 |
| `mySubmission` | 호출자의 해당 차수 수강 등록(`ENROLLED`, `COMPLETED` 가운데 가장 최근)에 속한 제출물. 없거나 학습자가 아니면 null(API 944, 950) | 담당, 전체 범위로 접근하면 null. 학습자로 접근하면 그 수강 건(`applied_at DESC, id DESC`의 첫 건)의 제출물을 과제마다 한 번씩 조회한다 | `AssignmentService.toResponse` 96~99, `V2 classes/service/ClassAccess.myLearning` 111~113, `V2-XML classes/EnrollmentMapper.xml` 85~91 |
| `submissionCount` | 필드만 적혀 있다 | 담당, 전체 범위이면 그 과제의 제출 수, 학습자이면 본인의 제출 여부(0 또는 1) | `toResponse` 100~101 |
| 제출 목록의 조건 | `status`, `keyword`(이름, 1~50자)(API 1334~1335) | `s.status = ?`, `LOWER(u.name) LIKE ?`(앞뒤 공백 제거, 소문자, 부분 일치). 50자를 초과하면 검증 오류, 공백뿐이면 조건 없음 | `SubmissionService.list` 160~161, `V2 common/PageRequest.like` 43~51, `V2-XML learning/SubmissionMapper.xml` 92~96 |
| 제출 목록의 정렬 | `sort`는 `submittedAt`(API 1336). 기본값은 적혀 있지 않다 | 기본 `submittedAt,desc`. 방향을 생략하면 asc, 같은 값은 `s.id` 순 | `list` 162, `V2 common/SortablePageRequest.toQuery` 19~37 |
| 제출 목록의 이름 | `userName`(API 1339) | `submission` → `enrollment` → `users`를 조인한다 | `SubmissionMapper.xml` 86~90, 110~115 |
| 제출물 조회 | `SubmissionResponse`(API 977) | 본인의 제출물이거나 담당, 전체 범위이면 반환한다. 학습자 본인은 수강 상태와 관계없이 조회한다 | `SubmissionService.get` 133~139, `readable` 219~233 |
| 이력 | `versionNo desc` 고정, 페이지(API 1002) | `version_no DESC, id`. 접근 판단은 제출물 조회와 같다 | `SubmissionService.histories` 141~152, `V2-XML learning/SubmissionHistoryMapper.xml` 67~71 |

### 4.8 파일 업로드

v2에서 과제 제출의 첨부 파일이 처리되는 과정이다.

- 요청: Controller가 `consumes = multipart/form-data`로 받고, 폼의 필드(`enrollmentId`, `content`, `file`)를 요청 객체에 바인딩한다(`V2 learning/rest/SubmissionController` 42~46, 63~67, `dto/SubmissionCreateRequest`, `dto/SubmissionUpdateRequest`). 제출에는 Controller에 `@Valid`가 있고 재제출에는 없다.
- 바인딩 보조: 파일 필드의 이름으로 파일이 아닌 문자열이 오면 형식 오류로 다루지 않고 파일이 없는 것으로 다룬다(`V2 common/MultipartBindingAdvice` 14~26).
- 설정: `spring.servlet.multipart.max-file-size: 20MB`, `max-request-size: 25MB`, `app.upload-dir: ./data/uploads`. NEW의 `application.yml`에도 같은 값이 이미 있다(22~24, 50). `/data/`는 두 프로젝트의 `.gitignore`에 있다.
- 검사와 저장(`FileStorage.store` 42~62)
  - 원본 이름에서 경로를 떼고(`Path.of(이름).getFileName()`, 이름이 null이면 `file`) 마지막 점 뒤를 소문자로 변환해 확장자로 쓴다.
  - 허용 확장자는 `pdf`, `docx`, `hwp`, `hwpx`, `zip`, `png`, `jpg`, `jpeg`, `txt`이다(22~23). 아니면 검증 오류(필드 `file`)이다. 확장자가 없는 파일도 오류이다.
  - 크기가 20MB를 초과하면 검증 오류(필드 `file`)이다(24, 50~52). 서블릿의 한도도 20MB라서 실제로는 Controller에 도달하기 전에 `MaxUploadSizeExceededException`이 먼저 발생하고, v2는 이것을 400(필드 `file`)으로 변환한다(`V2 common/GlobalExceptionHandler` 80~83).
  - 저장 경로는 서버가 생성한다. `{upload-dir}/submissions/{UUIDv7}.{확장자}`이다(53~57). 폴더가 없으면 생성한다. 입출력 오류는 `IllegalStateException`(500)이다.
  - 반환값은 상대 경로(`submissions/...`)와 원본 이름이다. 원본 이름이 255자를 초과하면 뒤의 255자만 남긴다(61).
- 저장되는 값: `SUBMISSION.FILE_URL`에 상대 경로, `FILE_NAME`에 원본 이름이 들어가고 응답의 `fileUrl`, `fileName`으로 그대로 반환된다.
- v2에 없는 것
  - MIME 검사(API 123은 확장자, 크기, MIME을 요구한다)
  - 첨부 파일을 내려받는 API나 정적 리소스 매핑(`app.upload-dir`을 읽는 곳은 `FileStorage` 28줄뿐이다). `fileUrl`은 호출자가 그대로 열 수 있는 주소가 아니다
  - 이전 파일의 삭제
  - 트랜잭션이 롤백된 경우의 파일 정리(파일을 저장한 뒤 INSERT나 UPDATE, 수료 재검사가 실패하면 파일만 남는다)
- NEW의 현재 상태: `MultipartFile`을 쓰는 코드가 없다. `GlobalExceptionHandler`에 `MaxUploadSizeExceededException`, `MissingServletRequestPartException`의 처리가 없어(NEW `common/web/GlobalExceptionHandler` 51~187의 처리 목록) 크기를 초과한 요청은 마지막의 `Exception` 처리(187)로 가서 500이 된다. 검증 오류의 `value`는 위반한 필드의 값을 `String.valueOf`로 변환해 100자까지 담으므로(NEW `common/web/GlobalExceptionHandler` 97~108, `common/error/ErrorMessages` 84~96) 파일 필드에 제약 애너테이션을 붙이면 `MultipartFile` 객체의 클래스 이름이 응답에 포함된다.

### 4.9 추출 (5장 ㉛, ㉜)

| 규칙 | 명세 | v2 구현 | v2 위치 |
|---|---|---|---|
| 형식 | `format`은 `xlsx`(기본), `csv`(API 134) | csv만 지원한다. 누락되면 csv, 그 밖의 값은 검증 오류(필드 `format`) | `V2 common/CsvFiles.export` 29~33 |
| 상한 | 서버 상한(예: 50,000건)을 초과하면 `400 COMMON_VALIDATION_FAILED`(API 141) | 50,000행. 모두 조회한 뒤에 행 수를 확인한다 | `CsvFiles` 21, 34~36 |
| 파일 | 파일 내려받기(`Content-Disposition: attachment`)(API 138) | UTF-8 BOM, 줄 끝은 CRLF, 쉼표, 따옴표, 줄바꿈이 있는 값은 따옴표로 감싼다. `text/csv; charset=UTF-8`, 파일 이름은 `lesson-progresses.csv`, `submissions.csv` | `CsvFiles` 37~59 |
| 감사 로그 | 대량 추출은 감사 로그를 남긴다(API 144) | 없다 | - |
| ㉛의 행 | 적혀 있지 않다 | 승인된 적이 있는 수강 건(`approved_at IS NOT NULL`)과 차시의 조합마다 한 행. 진도 행이 없으면 시청 시간 0, 미완료. 순서는 `applied_at, 수강 건 ID, sort_order, 차시 ID` | `LessonProgressService.export` 129~143, `V2-XML learning/LessonProgressMapper.xml` 84~95 |
| ㉛의 열 | 적혀 있지 않다 | `enrollmentId`, `userName`, `email`, `status`, `progressRate`, `lessonOrder`, `lessonTitle`, `durationSec`, `watchedSec`, `isCompleted`, `completedAt` | `export` 140~142 |
| ㉜의 조건 | ⑯과 같은 필터, 페이지 없음(API 135) | `status`, `keyword`. 순서는 `submitted_at, id` | `SubmissionService.export` 194~208, `SubmissionMapper.xml` 123~128 |
| ㉜의 열 | 적혀 있지 않다 | `submissionId`, `enrollmentId`, `userName`, `status`, `score`, `versionNo`, `submittedAt`, `gradedAt`, `fileName` | `export` 206~207 |

- v2는 값이 `=`, `+`, `-`, `@`로 시작하는 경우(스프레드시트가 수식으로 해석한다)를 처리하지 않는다. 이름, 차시 제목, 파일 이름은 사용자가 입력한 값이다.
- Service가 `ResponseEntity<byte[]>`를 반환한다.

### 4.10 수료 판정과 수강 현황에 이 범위가 제공하는 값

수료 판정(7.1)과 수강 건의 응답은 차수, 수강 쪽의 범위이다. 이 범위의 테이블에서 읽는 값만 적는다.

| 값 | 명세 | v2 구현 | v2 위치 |
|---|---|---|---|
| 진도 조건 | `progress_rate >= CLASS.min_progress_rate`(API 1765 ①) | 4.1의 12번이 저장한 진도율을 비교한다 | `V2 classes/service/CompletionService.recheck` 55 |
| 과제 조건 | `required = true` 과제를 모두 제출. `status IN ('SUBMITTED', 'GRADED')`, `REJECTED` 제외(API 1765 ②) | 필수 과제의 제출 가운데 `SUBMITTED`, `GRADED`인 수 ≥ 그 차수의 필수 과제 수. 필수 과제가 0건이면 충족이다 | `AssignmentCompletionCondition` 26~29, `SubmissionMapper.xml` 103~108, `AssignmentMapper.xml` 62~64 |
| 완료 차시 수, 전체 차시 수 | `completedLessons`, `totalLessons`(API 804) | `countCompleted(enrollmentId)`, 차수의 차시 수 | `LessonCompletionCondition` 26~29, `LessonProgressMapper.xml` 80~82 |
| 과제 제출 수, 필수 과제 수 | `assignmentDone/Total`(필수 항목 기준, API 805) | 과제 조건과 같은 두 값 | `V2 classes/service/EnrollmentService.toResponse` 273~285 |
| 진도 기록 유무 | 진도 기록이 있는 차시는 길이를 변경하거나 삭제할 수 없다(API 766, 771) | `LESSON_PROGRESS`에 그 차시의 행이 1건이라도 있으면 기록이 있는 것이다(첫 저장만 한 행도 포함) | `LearningLessonProgressProbe` 20~22, `LessonProgressMapper.xml` 66~68 |

### 4.11 차수 개설 시의 과제 복제

차수 개설(3장 ③)은 차수 쪽의 범위이지만 `ASSIGNMENT`에 행을 넣는 일은 이 범위의 테이블에 대한 것이다.

| 규칙 | 명세 | v2 구현 | v2 위치 |
|---|---|---|---|
| 복제 | `COURSE_ASSIGNMENT`를 `ASSIGNMENT`로 복제(새 UUIDv7, 필수 여부 포함). 복제 후에는 과정과 독립(API 665) | 과정의 과제마다 `title`, `description`, `maxScore`, `required`를 복사해 INSERT한다. `sort_order`는 옮길 컬럼이 없다 | `LearningCurriculumCopier.copyFromCourse` 51~62 |
| 마감 | 과제의 마감은 `endDate` 23:59:59(API 666) | `endDate`의 23:59:59를 `Asia/Seoul` 상수로 시각으로 변환한다 | `LearningCurriculumCopier` 36~37, 49 |
| 건수 | 응답의 `copied.assignments`(API 657) | 복제한 건수를 Map으로 반환한다 | `LearningCurriculumCopier` 61, `V2 classes/service/ClassService.create` 133~139 |

복제한 과제의 마감이 이미 지난 시각일 수 있다(종료일이 과거인 차수). 등록의 "현재 이후" 검사는 복제에 적용되지 않는다.

### 4.12 동시성 정리

| 상황 | 명세 | v2 |
|---|---|---|
| 같은 수강 건, 같은 차시의 진도 저장이 겹침 | 행을 잠그고(upsert) 비교(API 935) | 행이 있으면 `FOR UPDATE`로 직렬화된다. 첫 저장은 4.1의 경합이 있다 |
| 진도율 저장과 수강 건의 다른 변경이 겹침 | 적혀 있지 않다 | 수강 건의 모든 컬럼을 저장해 덮어쓸 수 있다 |
| 최초 제출이 겹침 | `ASSIGNMENT_ALREADY_SUBMITTED`(API 968) | 한쪽이 유일 제약 위반(400, 필드 `body`)이 된다 |
| 재제출과 채점이 겹침 | 적혀 있지 않다 | 락과 상태 비교가 없고 두 쪽 모두 제출물의 모든 컬럼을 저장한다(`SubmissionMapper.xml`의 `updateRow`). 재제출이 채점 결과를 이력 없이 덮어쓰거나, 채점이 재제출한 내용을 조회했을 때의 이전 내용으로 되돌릴 수 있다 |
| 과제 수정(만점, 마감)과 최초 제출이 겹침 | 적혀 있지 않다 | 제출물 수를 조회한 뒤에 저장하므로 그 사이의 제출은 반영되지 않는다 |
| 과제 삭제와 제출이 겹침 | 적혀 있지 않다 | 제출물 수를 조회한 뒤에 삭제하므로, 먼저 저장된 쪽이 아닌 다른 쪽이 외래키 위반(400)이 된다 |

### 4.13 시각

- v2는 `OffsetDateTime.now()`를 Service 본문에서 직접 읽는다. NEW의 공지도 `Instant.now()`를 본문에서 읽는다(NEW `notice/service/PublishedNoticeService` 47).
- 이 범위에는 날짜(`yyyy-MM-dd`)로 받는 값이 없다. 요청의 시간대(`X-Time-Zone`)가 필요한 곳은 없다.
- 시간대가 필요한 곳은 과제 복제의 마감 시각 하나이다(4.11). NEW는 시간대를 상수로 적지 않는다.

## 5. v2와 현재 명세의 차이

이식은 명세를 따른다. "기준" 열은 NEW가 따를 값이다. 명세만으로 정해지지 않는 것은 10절의 번호를 적었다.

### A. 접근 제어

| ID | 항목 | v2 | 기준(명세, NEW의 규칙) |
|---|---|---|---|
| A1 | 담당자의 저장 | `class.operator_id`, `class.instructor_id`(한 명씩). `ClassAccess.isStaff` 59~61 | `CLASS_STAFF`(자리마다 여러 명). NEW-스키마 243~250, API 1548 |
| A2 | 범위 판단의 기준 | 그 권한을 부여한 역할로 판단한다(`CurrentUser.grants(역할, 권한)`). `V2 security/Access` 36~66 | 권한은 보유한 모든 역할의 합집합이고 어느 역할에서 왔는지 따지지 않는다. 전체는 전체 범위 역할의 보유, 담당은 지정 여부, 본인은 소유로 판단한다(API 1540). NEW의 `CurrentUser`에는 `grants`가 없다 |
| A3 | 범위 유형의 역할이 없을 때 | 403(`requireStaffScope` 77~81, `outOfScope(false)` 99~101, `ClassAccess.myEnrollment` 117~119, `SubmissionService.resubmit` 92~94) | 권한이 있으면 범위 밖은 항상 404(API 1544). 403은 권한이 없을 때뿐이다 |
| A4 | 전체 범위 역할과 운영 권한을 함께 가진 사용자 | `COURSE_MANAGER`는 `assignment:create`를 부여하지 않으므로 운영자로 지정되지 않은 차수에는 등록할 수 없다(404) | 모든 차수에 등록, 수정, 삭제할 수 있다(API 1602 "두 역할을 함께 가지면 모든 차수를 개설하고 운영한다") |
| A5 | 자리의 구분 | 운영자 역할이 부여한 권한이면 `operator_id`, 강사 역할이 부여한 권한이면 `instructor_id`와 비교한다(`Access.isStaff` 63~67) | 지정된 자리(`staff_role`)로 판단하고 역할은 확인하지 않는다(API 1542). API별 자리는 6절 |
| A6 | 차시별 진도 조회의 수강 상태 | 확인하지 않는다 | UC-L01은 수강 중인 수강 건이 사전 상태이다. API ①에는 오류가 없다(10절 3번) |
| A7 | 학습자의 제출 목록(⑯) 호출 | 403(V2-smoke 596) | 학습자도 `submission:read`가 있으므로 403이 아니다. 과제가 담당, 전체 범위가 아니므로 404로 판단했다(10절 21번) |
| A8 | `LEARNER` 역할이 없는 담당자, 전체 범위 역할 보유자의 차시별 진도 조회(①) | 403(`LEARNER` 역할도 있으면 404) | `progress:read`가 있으므로 403이 아니다. 본인의 수강 건이 아니므로 404이다 |

v2와 결과가 같은 것도 있다. 강사의 과제 등록(V2-smoke 497), 운영자의 채점(578), 강사의 진도 저장(538)은 v2도 명세도 403이다. 그 권한이 그 역할에 없기 때문이다.

### B. 오류 응답

| ID | 항목 | v2 | 기준 |
|---|---|---|---|
| B1 | 오류 코드 | 접두어가 없다. `NOT_ENROLLED`, `DUE_DATE_PASSED`, `ALREADY_SUBMITTED`, `INVALID_STATE`, `VALIDATION_FAILED`, `FORBIDDEN`, `NOT_FOUND`(`V2 common/ErrorCode`) | `ENROLLMENT_NOT_ENROLLED`, `ASSIGNMENT_DUE_DATE_PASSED`, `ASSIGNMENT_ALREADY_SUBMITTED`, `COMMON_INVALID_STATE`, `COMMON_VALIDATION_FAILED`, `COMMON_FORBIDDEN`, `COMMON_NOT_FOUND`(API 76~97) |
| B2 | `details` | 없다 | 403은 `details.permission`, 404는 찾으려던 대상의 ID(API 95, 97). 404에 어느 ID를 담을지는 10절 8번 |
| B3 | 검증 오류의 항목 | `{field, reason}` | `{field, value, code, reason}`(API 70) |
| B4 | 메시지 | 한국어 문장을 코드에 적는다 | `messages/{영역}[_en].properties`, `Accept-Language` |
| B5 | 과제의 마감을 앞당긴 수정 | `VALIDATION_FAILED`(필드 `dueAt`) | 고유 오류에 적혀 있지 않다(10절 9번) |
| B6 | 겹친 최초 제출 | 유일 제약 위반의 `VALIDATION_FAILED`(필드 `body`) | `ASSIGNMENT_ALREADY_SUBMITTED`가 맞다(10절 19번) |
| B7 | 409 | 쓰지 않는다 | 쓰지 않는다(같다) |

### C. 요청과 응답

| ID | 항목 | v2 | 기준 |
|---|---|---|---|
| C1 | 불리언의 이름 | 요청과 응답의 `isRequired`, 응답의 `isCompleted`, 추출 열의 `isCompleted` | `required`, `completed`(API 913, 927, 944, 1176) |
| C2 | `AssignmentResponse.description` | 있다 | ③의 필드 목록에 없다(API 944). 수정 화면에는 설명이 필요하고 과제의 단건 조회 API는 없다(10절 6번) |
| C3 | `SubmissionResponse` | 필드 13개로 ⑤와 ⑯을 함께 응답한다(`enrollmentId`, `userName` 포함) | ⑤는 11개(API 977), ⑯은 8개(API 1339)로 서로 다르다(10절 6번) |
| C4 | 채점 요청의 `status` | `SubmissionStatus` 전체를 받고 `SUBMITTED`를 본문에서 확인한다 | `GRADED` 또는 `REJECTED`(API 1346). 표현 방법은 10절 17번 |
| C5 | `playbackRate` | 하한만 검증한다 | 0.5~2.0이고 2.0을 초과하면 상한으로 처리한다(API 921). 초과는 오류가 아니므로 결과는 같다 |
| C6 | `sort` | 문자열 하나. 허용하는 필드와 SQL 식의 Map으로 변환해 `${p.orderBy}`에 넣는다 | `List<String> sort`와 정렬 enum, `@SortOptions`, XML의 `<choose>` |
| C7 | `format` | csv만 지원하고 기본값도 csv | 기본 `xlsx`, `csv`(API 134). 10절 16번 |
| C8 | 일시 | `OffsetDateTime`. `spring.jackson.time-zone: Asia/Seoul`이라 응답이 `+09:00`이다 | `Instant`, 응답은 UTC(`Z`) |
| C9 | `keyword` | 50자 초과를 본문에서 확인한다 | 요청 DTO의 `@Size(max = 50)`(공지의 선례) |
| C10 | 등록, 제출, 채점의 응답 | `AssignmentCreatedResponse`, `SubmissionCreatedResponse`, `SubmissionGradedResponse`, `LessonProgressSavedResponse` | 필드는 명세와 같다. 이름은 10절 6번 |

### D. 동작

| ID | 항목 | v2 | 기준 |
|---|---|---|---|
| D1 | 진도의 첫 저장 | 조회한 뒤 INSERT(경합이 있다) | 행을 잠그고(upsert)(API 935) |
| D2 | 학습자의 `submissionCount` | 본인의 제출 여부(0 또는 1) | 명세에 규칙이 없다(10절 20번) |
| D3 | 담당자이면서 수강생인 호출자의 `mySubmission` | 담당, 전체 범위로 판단되면 null | "제출이 없거나 학습자가 아니면 null"(API 944). 10절 20번 |
| D4 | 과제 수정의 "현재 이후" | 검사하지 않는다 | "①과 같은 필드"(API 1184). 10절 9번 |
| D5 | MIME 검사 | 없다 | 확장자, 크기, MIME을 검사한다(API 123) |
| D6 | 허용 확장자 | 9개(명세의 예시에 `hwpx`, `jpeg`, `txt`를 더했다) | "확장자 예시: pdf, docx, hwp, zip, png, jpg"(API 957). 10절 13번 |
| D7 | 이전 파일 | 삭제하지 않는다 | 채점 전의 재제출은 "삭제할 수 있다"(API 995) |
| D8 | 알림 | 구현하지 않았다 | 채점 완료, 재제출 안내 알림(API 1359~1360). NEW에도 알림이나 이벤트의 코드가 없다. CLAUDE.md는 "이벤트 발송은 자리만 표시해 두었다"고 적었으나 NEW의 `src/main`을 검색해도 그 표시가 없다(10절 17번) |
| D9 | 추출의 감사 로그, xlsx | 없다 | API 134, 144 |
| D10 | 과제 복제의 마감 시각 | `Asia/Seoul` 상수 | 시간대를 상수로 적지 않는다(NEW의 규칙). 10절 23번 |
| D11 | 저장 | 수강 건과 제출물의 모든 컬럼을 저장한다 | 변경하는 값만 저장하고, 조회한 뒤 다른 요청이 변경한 경우를 확인한다(공지의 `update(notice, expectedStatus)`). 10절 19번 |

### E. 구조(NEW의 규칙과 다른 v2의 방식)

| ID | v2 | NEW의 규칙 |
|---|---|---|
| E1 | Service가 `Access`, `ClassAccess`, `LearningAccess`, `FileStorage`, `UserDirectory`, `CompletionService`를 주입받는다 | Service가 주입받는 것은 자기 모듈의 매퍼, 다른 모듈의 Service, 자기 모듈의 `{Entity}AccessChecker`뿐이다 |
| E2 | 접근 판단 클래스가 예외를 던진다(`classAccess.staff`가 403이나 404를 던진다) | 판단 메서드는 boolean만 반환하고 예외는 `{Entity}Exceptions`가 생성해 Service의 본문이 던진다 |
| E3 | `@RequirePermission("progress:read")`처럼 문자열을 직접 적는다 | 권한 상수 클래스 |
| E4 | Service에 `@Validated`가 없고 Controller에 `@Valid`가 있다 | Service에 `@Validated`, 요청 객체에 `@Valid`, ID에 `@NotNull`. Controller에는 `@Valid`를 붙이지 않는다 |
| E5 | 매퍼에 default 메서드(`update`가 `updatedAt`을 넣고 `updateRow`를 호출), `Optional` 반환, 쓰지 않는 생성 메서드(`findByAssignmentId`, `deleteByEnrollmentId` 등) | 매퍼의 메서드는 SQL 하나와 일대일, `select~`는 없으면 null, 쓰지 않는 메서드는 남기지 않는다 |
| E6 | XML의 `resultMap`, 소문자 SQL, `SELECT s.*`, 컬럼을 한 줄에 나열 | `resultType`, 모두 대문자, 컬럼은 한 줄에 하나 |
| E7 | 요청 DTO의 `@AllArgsConstructor`, 응답 DTO의 생성자 | 요청 DTO에는 `@AllArgsConstructor`를 붙이지 않는다. 응답 DTO는 setter로 채우고 변환은 Service의 `toResponse`가 한다 |
| E8 | `ApiException.validation(필드, 문장)`, `ApiException.invalidState(문장)`을 Service에서 직접 생성한다 | `{Entity}Exceptions`만 예외를 생성한다 |
| E9 | 조회 결과 객체가 엔티티를 상속한다(`SubmissionRow extends Submission`) | 상속하지 않고 필요한 필드만 둔다. 표시용 값은 엔티티에 필드를 두고 조인으로 채운 선례가 있다(`NoticeHistoryEntity.editorName`) |
| E10 | 확장점 인터페이스(`CurriculumCopier`, `CompletionCondition`, `LessonProgressProbe`)의 구현을 목록으로 주입받는다 | 규칙에 없는 형태이다(7절 (c)) |
| E11 | 테스트가 없다(`scripts/smoke.py`만 있다) | E2E, 매퍼, Service, 순수 단위 테스트 |

### F. 누락

- 이 범위의 API 14개는 v2에 모두 구현되어 있다. 누락된 API는 없다.
- 누락된 기능은 알림(D8), 감사 로그와 xlsx(D9), MIME 검사(D5), 첨부 파일 내려받기(4.8)이다.
- 명세에 없는데 v2에 있는 것은 `AssignmentResponse.description`(C2), `SubmissionResponse`의 `enrollmentId`, `userName`(⑤의 응답, C3), 허용 확장자 3개(D6)이다.

## 6. 접근 제어 정리

### 6.1 판단에 쓰는 것

| 이름 | 판단 방법 | NEW의 현재 상태 |
|---|---|---|
| 권한 | Service의 공개 메서드에 `@RequirePermission({Resource}Permissions.X)`. 없으면 403 `COMMON_FORBIDDEN`, `details.permission` | 방식은 있다. 이 범위의 권한 상수는 없다 |
| 전체 | `UserContextUtil.getCurrentUser().hasRole(Roles.COURSE_MANAGER)`. 차수와 하위 데이터의 전체 범위 역할은 `COURSE_MANAGER`이다(API 1548) | `Roles.COURSE_MANAGER`, `CurrentUser.hasRole`이 있다. 공지의 `NoticeAccessChecker.isNoticeManager()`와 같은 자리이다 |
| 운영자 | `classService.isOperator(classId, currentUserId)` | 있다(NEW `classes/service/ClassService` 34~38) |
| 강사 | `classService.isInstructor(classId, currentUserId)` | 없다. `ClassMapper.existsStaff(classId, userId, ClassStaffRole.INSTRUCTOR)`는 이미 쓸 수 있으므로 Service의 메서드만 추가하면 된다 |
| 본인 | 수강 건의 `USER_ID`가 현재 사용자인가(API 1556 ①) | 수강 건을 다루는 코드가 없다 |
| 수강 중 | 수강 건의 `STATUS`가 `ENROLLED`인가. 접근 판단이 아니라 업무 규칙이다(범위 안인데 상태가 다르면 404가 아니라 `ENROLLMENT_NOT_ENROLLED`) | 없다 |

`classService.isOperator`에는 `class:read`가 필요하다. 기본 역할 네 개(`LEARNER`, `COURSE_MANAGER`, `COURSE_OPERATOR`, `COURSE_INSTRUCTOR`)는 모두 `class:read`를 가진다(API 1592, 1596~1598). 사용자 정의 역할로 `class:read` 없이 이 범위의 권한만 가진 사용자는 판단 도중에 `class:read`의 403을 받는다. CLAUDE.md의 "그 Service의 권한 확인이 그대로 적용된다"의 결과이다.

### 6.2 API별 표

"전체", "운영자", "강사", "본인"은 6.1의 판단이다. 판단의 차수는 대상에서 거슬러 올라가 구한다(과제의 `CLASS_ID`, 제출물은 과제를 거친다. API 1556 ②). 404의 `details`는 제안이다(10절 8번).

| API | 권한 확인 | 데이터 접근 판단(하나라도 참이면 범위 안) | 범위 밖일 때의 응답 |
|---|---|---|---|
| 4장 ① 차시별 진도 | `progress:read` | 수강 건이 본인의 것 | 404(`enrollmentId`). 없는 수강 건과 같다 |
| 4장 ② 진도 저장 | `progress:update` | 수강 건이 본인의 것. 이어서 차시가 그 수강 건의 차수에 속하는지 확인한다 | 404(`enrollmentId`). 차시가 없거나 다른 차수의 것이면 404(`lessonId`) |
| 4장 ③ 과제 목록 | `assignment:read` | 전체, 그 차수의 운영자, 그 차수의 강사, 그 차수에 `ENROLLED`나 `COMPLETED` 수강 건이 있는 본인 | 404(`classId`). 없는 차수와 같다(API 947) |
| 4장 ④ 과제 제출 | `submission:create` | 요청의 `enrollmentId`가 본인의 수강 건. 이어서 과제가 그 수강 건의 차수에 속하는지 확인한다 | 404(`enrollmentId`). 과제가 없거나 다른 차수의 것이면 404(`assignmentId`) |
| 4장 ⑤ 제출물 조회, ⑦ 제출 이력 | `submission:read` | 제출물이 경로의 과제에 속하고, 제출물의 수강 건이 본인의 것이거나, 전체이거나, 과제의 차수의 운영자 또는 강사 | 404(`submissionId`) |
| 4장 ⑥ 재제출 | `submission:update` | 제출물이 경로의 과제에 속하고 제출물의 수강 건이 본인의 것 | 404(`submissionId`) |
| 5장 ① 과제 등록 | `assignment:create` | 전체, 그 차수의 운영자 | 404(`classId`). 없는 차수와 같다 |
| 5장 ② 과제 수정, ③ 과제 삭제 | `assignment:update`, `assignment:delete` | 전체, 과제의 차수의 운영자 | 404(`assignmentId`) |
| 5장 ⑯ 제출 목록, ㉜ 제출물 추출 | `submission:read`, `submission:export` | 전체, 과제의 차수의 운영자 또는 강사 | 404(`assignmentId`). 빈 목록이 아니다(6.4) |
| 5장 ⑰ 채점, 반려 | `submission:grade` | 전체, 과제의 차수의 강사. 이어서 제출물이 경로의 과제에 속하는지 확인한다 | 404(`assignmentId`). 제출물이 없거나 다른 과제의 것이면 404(`submissionId`) |
| 5장 ㉛ 진도 추출 | `progress:export` | 전체, 그 차수의 운영자 또는 강사 | 404(`classId`) |

과제 등록에는 공지의 `NOTICE_CREATE_FORBIDDEN` 같은 403 코드가 없다(API 96은 공지 전용이다). 등록할 수 없는 차수는 404이다. V2-smoke 498도 다른 운영자의 등록을 404로 기대한다.

### 6.3 자리와 전체 범위에 대한 근거

API 정의서에는 "이 API는 운영자 자리, 저 API는 강사 자리"를 적은 표가 없다. 아래에서 유도했다.

- 범위 유형: SYS 278~284, 299~301, 314~315, 329~330의 "접근 범위" 열.
- 자리: "담당 범위는 지정된 자리별로 판단한다. 운영자로 지정된 차수와 강사로 지정된 차수를 구분하며, 채점처럼 강사의 담당 범위를 요구하는 API는 강사로 지정된 차수에만 허용한다"(API 1542)와 역할별 범위(API 1597 "담당(운영자로 지정된 차수)", 1598 "담당(강사로 지정된 차수)").

| 권한 | 그 권한을 가진 담당 역할(API 1597~1598) | 요구하는 자리 |
|---|---|---|
| `assignment:create`, `assignment:update`, `assignment:delete` | `COURSE_OPERATOR` | 운영자 |
| `submission:grade` | `COURSE_INSTRUCTOR` | 강사 |
| `assignment:read`, `submission:read`, `submission:export`, `progress:export` | 둘 다 | 운영자 또는 강사 |
| `progress:read` | 둘 다 가지지만 ①은 본인 범위뿐이다(SYS 278) | 없음. 담당자는 3장 ⑯(차수 수강 목록)과 ㉛(추출)로 진도를 확인한다(API 1165) |

- "담당"만 적힌 API(5장 ①~③, ⑰)에도 전체를 판단에 넣었다. 두 단계는 독립이고 전체는 전체 범위 역할의 보유로 판단하며(API 1540), `COURSE_MANAGER`와 `COURSE_OPERATOR`를 함께 가지면 모든 차수를 운영한다(API 1602). `COURSE_MANAGER`만 가진 사용자는 그 권한이 없어 권한 확인에서 403이므로, 판단에 전체를 넣어도 `COURSE_MANAGER`만으로 운영 작업을 할 수 있게 되지 않는다. 공지의 `NoticeAccessChecker.isInScope`도 같은 모양이다.
- 채점에는 "강사로 지정된 차수에만 허용한다"는 문장(API 1542)이 있어 `COURSE_MANAGER`와 `COURSE_INSTRUCTOR`를 함께 가진 사용자가 지정되지 않은 차수를 채점할 수 있는지가 두 가지로 읽힌다(10절 1번).
- 자리는 역할을 확인하지 않고 지정 여부만 확인한다. 지정한 뒤 역할을 회수한 사용자는 지정이 남아 있어도 권한이 없어 403이다(API 1536).

### 6.4 목록 API

이 범위의 목록(4장 ①, ③, ⑦, 5장 ⑯)과 추출(㉛, ㉜)은 모두 경로의 부모(수강 건, 차수, 제출물, 과제) 아래에 있다. 조회 조건을 현재 사용자의 범위로 한정하는 목록은 없다. 부모를 읽어 범위 밖이면 404를 반환하고, 범위 안이면 그 부모의 것을 모두 조회한다.

- 근거: ③은 범위 밖을 404로 적었다(API 947). ⑯은 "담당하지 않는 과정이면 찾을 수 없다"(UC 679). 공지의 변경 이력 목록이 같은 방식이다(NEW `notice/service/NoticeService.searchHistories` 289~306: 공지를 읽고 `canRead`가 아니면 `NoticeExceptions.notFound(noticeId)`).
- "목록은 비어 있고 단건은 404"(API 1544)는 `/notices`처럼 부모가 없는 관리 목록에 대한 문장으로 읽었다(API 124 ①의 "관리 목록"). ⑯을 빈 목록으로 읽을 여지가 있어 10절 21번에 적었다.
- ③에서 현재 사용자에 따라 달라지는 것은 행이 아니라 행 안의 값이다. `mySubmission`은 현재 사용자의 그 차수 수강 건(`ENROLLED`, `COMPLETED` 가운데 `APPLIED_AT`이 가장 최근인 것)의 제출물만 조인한다. 조회 SQL에 그 수강 건의 ID를 넘긴다(없으면 null).
- ⑯의 검색 조건(`status`, `keyword`, 페이지, 정렬)은 `SubmissionQueryCriteria`에 담고 `assignmentId`도 함께 담는다. 범위를 위한 조건은 없다.

### 6.5 판단을 표현하는 방법

NEW에는 선례가 두 가지 있다.

| 방법 | 선례 | 이 범위에 쓰면 |
|---|---|---|
| (가) `{Entity}AccessChecker`가 대상을 받아 다른 모듈의 Service에 판단을 묻는다 | `NoticeAccessChecker`가 `ClassService.isOperator`를 호출한다(NEW `notice/service/NoticeAccessChecker`) | 전체, 운영자, 강사의 판단에 그대로 맞는다. 본인의 판단까지 이 방법으로 하려면 수강 쪽 Service에 판단 메서드가 있어야 한다 |
| (나) 조회 조건으로 판단한다. 조회할 수 없는 대상은 없는 것으로 다룬다 | `PublishedNoticeService.get`이 `mapper.selectVisible(noticeId, currentUserId, now)`를 호출하고, 그 SQL이 `ENROLLMENT`와 `CLASS_STAFF`를 서브쿼리로 읽는다(NEW `notice/service/PublishedNoticeService` 44~54, `mapper/notice/PublishedNoticeMapper.xml` 7~16, 60~75) | 본인의 판단을 조회 SQL의 `ENROLLMENT.USER_ID = #{userId}`로 표현할 수 있다. CLAUDE.md의 "판단에 쓰는 값은 그 모듈의 Service에 묻는다"와는 다른 방향이다 |

제안은 다음과 같다. 정해진 것이 아니다(10절 22번).

- 전체, 운영자, 강사는 (가)로 한다. `AssignmentAccessChecker.canRead(assignment)`(전체, 운영자, 강사), `canWrite(assignment)`(전체, 운영자), `canCreate(classId)`(전체, 운영자), `canGrade(assignment)`(전체, 강사)이다. `canGrade`는 CLAUDE.md의 `canRead`, `canWrite` 두 가지에 없는 이름이다. 조회와 변경의 자리가 다르고 변경 안에서도 등록, 수정, 삭제(운영자)와 채점(강사)의 자리가 달라서 필요하다.
- 본인은 수강 쪽 Service에 판단을 묻는다. 차시 진도를 차수, 수강 모듈에 두면 진도 쪽은 같은 모듈의 매퍼로 수강 건을 읽어 직접 비교한다.
- 판단 메서드는 boolean만 반환하고, 404는 Service의 본문이 `{Entity}Exceptions`가 생성한 예외로 던진다.

### 6.6 실행 순서

CLAUDE.md의 순서(권한 확인, 요청 객체 검증, 데이터 접근 확인, 업무 규칙 검증)를 이 범위에 적용하면 다음과 같다. 공지의 `NoticeService.update`가 `//1. 조회 및 접근 제어`, `//2. 요청 검증`, `//3. 수정`, `//4. 응답 생성 및 반환`의 순서이다(NEW `notice/service/NoticeService` 125~154).

| API | 순서 |
|---|---|
| ② 진도 저장 | 권한(403) → `positionSec`, `playbackRate`의 애너테이션 검증(400) → 수강 건이 본인의 것(404) → 차시의 소속(404) → 수강 상태(`ENROLLMENT_NOT_ENROLLED`) → 위치가 차시 길이 이하(400) → 4.1의 계산 |
| ④ 제출 | 권한(403) → `enrollmentId`, `content` 길이의 애너테이션 검증(400) → 수강 건이 본인의 것(404) → 과제의 소속(404) → 수강 상태 → 내용과 파일이 모두 없음(400) → 파일 검사(400) → 마감 → 중복 → 저장 |
| ⑥ 재제출 | 권한 → 애너테이션 검증 → 제출물과 본인 판단(404) → 수강 상태 → 내용과 파일, 파일 검사 → 마감 → 저장(조회한 뒤 다른 요청이 변경한 경우의 확인 포함) |
| ⑰ 채점 | 권한 → `score`, `feedback`, `status`의 애너테이션 검증 → 과제와 강사 판단(404) → 제출물의 소속(404) → 점수가 만점 이하(400) → 저장 |
| 5장 ② 수정 | 권한 → 애너테이션 검증 → 과제와 운영자 판단(404) → 마감 일시의 검증 → 제출물이 있을 때의 만점, 마감 제약 → 저장 |

v2는 수강 상태를 과제의 소속보다 먼저 확인한다(4.4). 어느 쪽이든 과제의 존재 여부는 드러나지 않는다. 업무 규칙끼리의 순서(마감과 중복, 파일 검사의 위치)는 명세에 없다.

## 7. 다른 모듈과의 관계

모듈 이름은 v2의 패키지(`classes`, `identity`, `course`, `learning`)로 적는다. 수료 판정은 v2에서 `classes`에 있다.

### (a) 이 범위가 다른 모듈에 묻거나 시키는 것

| 대상 | 묻거나 시키는 것 | v2의 호출 위치 | NEW에 있는가 |
|---|---|---|---|
| 차수 | 현재 사용자가 그 차수의 운영자로 지정되어 있는가 | `ClassAccess.staff` 64~69, `isStaff` 59~61. 호출하는 곳은 `LearningAccess.staffAssignment` 34, `AssignmentService.create` 47, `LessonProgressService.export` 133, `SubmissionService.readable` 228 | `ClassService.isOperator` |
| 차수 | 현재 사용자가 그 차수의 강사로 지정되어 있는가 | 위와 같다 | 없다 |
| 차수 | 그 차수가 있는가(전체 범위 역할 보유자가 없는 차수에 과제를 등록하는 경우) | `ClassAccess.staff` 66 | 없다. 공지에는 같은 경우가 외래키 오류로 끝나는 문제가 남아 있다(CLAUDE.md "아직 구현하지 않은 것") |
| 수강 | 수강 건이 현재 사용자의 것인가 | `ClassAccess.myEnrollment` 116~122. 호출하는 곳은 `LessonProgressService.list` 57, `save` 71, `SubmissionService.submit` 69, `resubmit` 100 | 없다 |
| 수강 | 수강 건의 상태가 `ENROLLED`인가 | `ClassAccess.myActiveEnrollment` 125~131 | 없다 |
| 수강 | 수강 건의 차수(과제나 차시가 그 차수의 것인지 비교) | `SubmissionService.submit` 70~71, `LessonProgressService.save` 73 | 없다 |
| 수강 | 제출물의 수강 건의 소유자와 차수(제출물의 접근 판단) | `ClassAccess.getEnrollment` 106~108. 호출하는 곳은 `SubmissionService.get` 137, `readable` 224 | 없다 |
| 수강 | 현재 사용자의 그 차수 수강 건 가운데 `ENROLLED`, `COMPLETED`인 가장 최근 건 | `ClassAccess.myLearning` 111~113, `view` 92. 호출하는 곳은 `AssignmentService.list` 40 | 없다 |
| 수강 | 진도율을 저장한다 | `ClassAccess.saveEnrollment` 148~150. 호출하는 곳은 `LessonProgressService.save` 123 | 없다 |
| 차시 | 차수의 차시 목록(순서, 제목, 길이), 차시 한 건, 차시 수 | `ClassAccess.lessons` 134~136, `lesson` 143~145, `lessonCount` 138~140. 호출하는 곳은 `LessonProgressService.list` 60, `save` 72, 120 | 없다 |
| 수료 판정 | 수강 건의 수료 조건을 재검사한다 | `CompletionService.recheck` 49~67. 호출하는 곳은 `LessonProgressService.save` 124, `SubmissionService.submit` 83, `resubmit` 129, `grade` 189 | 없다 |
| 사용자 | 제출자의 이름(표시용) | `UserDirectory.name` 76. 호출하는 곳은 `SubmissionService.resubmit` 130, `get` 138. 목록은 SQL이 `users`를 조인한다(`SubmissionMapper.xml` 86~90) | SQL 조인으로 읽는다(CLAUDE.md, `NoticeHistoryEntity.editorName`) |
| 사용자 | 채점자의 ID | `Access.myId` 20~22. 호출하는 곳은 `SubmissionService.grade` 186 | `UserContextUtil.getCurrentUserId()` |
| 과정 | 과정의 과제 목록(복제의 원본) | `CourseCurriculumReader.assignments` 50. 호출하는 곳은 `LearningCurriculumCopier` 52 | 없다 |
| 공통 | CSV 응답 생성, 검색어의 LIKE 변환, 페이지와 정렬 | `CsvFiles.export` 29~44, `PageRequest.like` 43~51, `SortablePageRequest.toQuery` 19~37 | 페이지와 정렬은 있다(`PageQuery`, `@SortOptions`). 추출 도우미는 없다 |

### (b) 다른 모듈이 이 범위에 묻거나 시키는 것

V2 전체를 검색한 결과이다. `learning` 밖에서 `com.example.lms.learning`을 import하는 곳은 없다. 다른 모듈의 매퍼 XML이 `lesson_progress`, `assignment`, `submission`, `submission_history` 테이블을 읽는 곳도 없다. 연결은 차수 모듈이 정의한 인터페이스 세 개를 학습 모듈이 구현하는 방식뿐이다.

| 묻는 쪽 | 묻거나 시키는 것 | v2의 호출 위치 | 이 범위의 구현 |
|---|---|---|---|
| 차수(개설) | 과정의 과제를 차수의 과제로 복제하고 건수를 반환한다 | `V2 classes/service/ClassService.create` 133~139, 인터페이스 `CurriculumCopier` | `LearningCurriculumCopier.copyFromCourse` 51~62(같은 메서드가 시험과 문항도 복제한다) |
| 차시(수정, 삭제) | 그 차시에 진도 기록이 있는가 | `V2 classes/service/LessonService.update` 74~76, `delete` 90~92, `hasProgress` 160~162, 인터페이스 `LessonProgressProbe` | `LearningLessonProgressProbe.hasProgress` 20~22 |
| 수료 판정 | 필수 과제 가운데 제출한 수와 필수 과제의 수 | `V2 classes/service/CompletionService.recheck` 56~60, 인터페이스 `CompletionCondition` | `AssignmentCompletionCondition.progress` 26~29 |
| 수강(응답) | 완료한 차시 수와 차시 수, 과제의 제출 수와 필수 과제 수(`EnrollmentResponse`의 `completedLessons`, `totalLessons`, `assignmentDone`, `assignmentTotal`) | `V2 classes/service/EnrollmentService.toResponse` 274, `CompletionService.stats` 36~45 | `LessonCompletionCondition.progress` 26~29, `AssignmentCompletionCondition.progress` |
| 수강(강제 취소) | 시키는 것이 없다. 학습 기록(진도, 제출)은 보존한다(API 877) | `V2 classes/service/EnrollmentService.forceCancel` 163~172 | - |
| 공지, 설문, 과정, 개발, 사용자 | 관계가 없다(검색 결과 없음) | - | - |

### (c) 순환 의존

- 방향이 두 가지이다. 학습은 차수, 수강에 판단과 값을 묻고 진도율 저장과 수료 재검사를 시킨다. 차수, 수강은 학습에 과제 복제를 시키고 진도 기록의 유무와 수료 조건의 값을 묻는다.
- v2의 해법: 차수 모듈이 인터페이스(`CurriculumCopier`, `CompletionCondition`, `LessonProgressProbe`)를 정의하고 학습 모듈이 구현한다. 컴파일 의존은 학습 → 차수의 한 방향이다. 차수 쪽 Service는 구현의 목록(`List<CurriculumCopier>` 등)을 주입받는다.
- NEW의 규칙으로는 이 형태를 그대로 옮길 수 없다. Service가 주입받는 것은 자기 모듈의 매퍼, 다른 모듈의 Service, 자기 모듈의 `{Entity}AccessChecker`뿐이기 때문이다.
- 이 범위에서 순환을 줄일 수 있는 것
  - 차시 진도를 차수, 수강 모듈에 두면 "진도 기록의 유무", "완료한 차시 수", "진도율 저장", "수강 건과 차시 조회"가 모두 같은 모듈 안의 일이 된다. 남는 것은 진도 완료 뒤의 수료 재검사뿐이다.
  - `EnrollmentResponse`의 과제 건수는 표시용 값이다. 수강 조회 SQL이 `ASSIGNMENT`, `SUBMISSION`을 서브쿼리로 읽으면 Service 사이의 호출이 필요 없다(CLAUDE.md "표시하기만 하는 값은 조회 SQL에서 그 테이블을 조인해 함께 읽는다").
  - 수료 판정의 과제 조건은 판단이다. 수료 판정을 별도의 모듈로 두고 그 모듈이 학습의 Service에 판단을 묻는 방향이면(수료 판정 → 학습) 순환이 아니다. 그러려면 학습이 수료 판정을 직접 호출하지 않아야 한다.
- 이 범위만으로 풀 수 없는 것(전체 구조에서 정한다. 10절 4번, 5번, 23번)
  - 학습 활동 뒤의 수료 재검사를 누가 시작하는가. ORCHESTRATION.md의 잠정 방향은 스프링 이벤트(동기, 같은 트랜잭션)이다.
  - 차수 개설 시의 과제 복제. 차수가 학습을 직접 호출하면 학습 → 차수와 순환이 된다. 응답에 복제 건수(`copied.assignments`)가 있어야 한다(API 657).
  - 시스템 처리의 권한. 수료 판정은 사용자 권한을 검사하지 않는다(API 1761). 수료 판정이 학습의 공개 메서드(`@RequirePermission`)에 과제 조건을 물으면 현재 사용자의 권한이 적용된다. 이 범위에서 재검사를 시작하는 사용자는 학습자(진도 저장, 제출, 재제출)와 강사(채점)이고, 둘 다 `assignment:read`, `submission:read`를 가진다.

### (d) 시험 쪽(learning-b)과의 경계

시험 쪽은 다른 담당자가 분석한다. v2에서 이 범위와 맞닿은 곳만 적는다.

| 공유하는 것 | v2 | 이식할 때 |
|---|---|---|
| 접근 판단 클래스 | `LearningAccess` 한 클래스에 `staffAssignment` 31~36과 `staffExam` 39~44가 함께 있다 | `{Entity}AccessChecker`는 대상마다 둔다(`AssignmentAccessChecker`, 시험 쪽은 그쪽의 것). 전체, 운영자, 강사를 묻는 private 메서드가 중복된다 |
| 복제 | `LearningCurriculumCopier.copyFromCourse`가 과제(51~62)와 시험, 문항(64~90)을 한 메서드에서 복제한다 | 과제 부분과 시험 부분을 나눈다 |
| 수료 조건 | `AssignmentCompletionCondition`, `ExamCompletionCondition`이 같은 인터페이스의 구현이다 | 전체 구조의 결정에 따른다 |
| 수료 재검사의 호출 | 이 범위는 `LessonProgressService` 124, `SubmissionService` 83, 129, 189. 시험 쪽은 `ExamGrader` 107 | 같은 방식으로 호출한다 |
| 패키지와 폴더 | `learning` 패키지, `mapper/learning` 폴더 | 같은 모듈에 두면 `learning/common`의 권한 상수, 오류 코드 enum, 메시지 파일, `OpenApiConfig`의 태그를 함께 쓴다(10절 24번) |
| 파일 저장 | `FileStorage`는 과제 제출에서만 쓴다(저장 폴더가 `submissions/`로 고정) | 시험 쪽에는 업로드가 없다(v2 기준) |
| 수강 건의 판단 | `ClassAccess.myActiveEnrollment`, `myEnrollment`, `getEnrollment`, `isStaff`를 시험 쪽(`ExamService`, `ExamAttemptService`)도 쓴다 | 수강 쪽에 요청할 판단 메서드가 같다 |

## 8. 목표 구조 제안

모두 제안이다. NEW의 CLAUDE.md와 `notice` 모듈의 모양을 따랐다. 규칙만으로 정해지지 않는 곳은 8.7에 선택지를 적었다.

### 8.1 모듈 배치

| 대상 | 제안 | 근거 | 다른 선택지 |
|---|---|---|---|
| 차시 진도(4장 ①, ②, 5장 ㉛) | `classes` 모듈 | 진도 저장은 수강 건(소유, 상태, 진도율 저장)과 차시(길이, 소속, 개수)를 읽고 쓴다. 같은 모듈이면 그 매퍼를 직접 주입받는다. 다른 모듈에 두면 진도율을 저장하는 공개 메서드가 수강 쪽에 필요한데, `enrollment` 리소스에는 그에 맞는 권한이 없다(API 1571에 `update`가 없다). 차시 수정, 삭제의 "진도 기록 유무"도 같은 모듈의 매퍼로 읽는다. ENT 250~342와 SYS 91~95도 차시 진도를 "차수, 수강" 묶음에 둔다. ORCHESTRATION.md의 잠정 방향과 같다 | `learning`(v2의 위치). 7절 (c)의 순환을 풀어야 한다 |
| 과제, 제출, 제출 이력 | `learning` 모듈(시험과 같은 모듈) | ENT의 묶음 "과제, 시험"(344줄~), v2의 위치 | 과제만의 모듈. 오류 코드의 접두어(`ASSIGNMENT_`)와 모듈의 이름이 같아진다 |

### 8.2 패키지와 클래스

```
classes                                  (차시 진도를 여기에 둘 때. 차수, 수강의 클래스는 그 담당의 도시에를 따른다)
├─ common
│   └─ ProgressPermissions               READ, UPDATE, EXPORT
├─ rest
│   └─ LessonProgressController          4장 ①, ②, 5장 ㉛
├─ service
│   ├─ LessonProgressService
│   ├─ WatchTimeCalculator               시청 인정 계산(static, 순수)
│   └─ dto
│       ├─ LessonProgressUpdateRequest   positionSec, playbackRate
│       ├─ LessonProgressResponse        ①의 항목
│       ├─ (②의 응답. 이름은 10절 6번)
│       └─ LessonProgressExportRequest   format
└─ repository
    ├─ LessonProgressMapper
    └─ dto
        ├─ LessonProgressEntity
        └─ LessonProgressExportEntity    추출 전용 조회 결과

learning
├─ common
│   ├─ AssignmentPermissions             READ, CREATE, UPDATE, DELETE
│   ├─ SubmissionPermissions             READ, CREATE, UPDATE, EXPORT, GRADE
│   ├─ AssignmentErrorCode               ASSIGNMENT_DUE_DATE_PASSED, ASSIGNMENT_ALREADY_SUBMITTED
│   ├─ AssignmentExceptions
│   └─ SubmissionExceptions
├─ rest
│   ├─ AssignmentController              4장 ③, 5장 ①, ②, ③
│   └─ SubmissionController              4장 ④~⑦, 5장 ⑯, ⑰, ㉜
├─ service
│   ├─ AssignmentService
│   ├─ SubmissionService
│   ├─ AssignmentAccessChecker           전체, 운영자, 강사의 판단
│   ├─ SubmissionAccessChecker           본인의 판단을 더한다
│   └─ dto
│       ├─ AssignmentCreateRequest, AssignmentUpdateRequest, AssignmentResponse
│       ├─ SubmissionCreateRequest, SubmissionUpdateRequest, SubmissionGradeRequest
│       ├─ SubmissionSearchRequest, SubmissionHistorySearchRequest, SubmissionExportRequest
│       ├─ SubmissionResponse, SubmissionHistoryResponse
│       └─ SubmissionSort
└─ repository
    ├─ AssignmentMapper
    ├─ SubmissionMapper                  제출 이력 포함(공지가 이력을 NoticeMapper에 둔 것과 같다)
    └─ dto
        ├─ AssignmentEntity, SubmissionEntity, SubmissionHistoryEntity
        ├─ SubmissionStatus              SUBMITTED, GRADED, REJECTED
        └─ SubmissionQueryCriteria       assignmentId, status, keyword, page
```

- 리소스: 매퍼 XML은 `resources/mapper/classes/LessonProgressMapper.xml`, `resources/mapper/learning/AssignmentMapper.xml`, `SubmissionMapper.xml`. 메시지는 `resources/messages/assignment.properties`, `assignment_en.properties`이고 `application.yml`의 `spring.messages.basename`(지금은 `messages/common,messages/notice`)에 추가한다. `ErrorCodeTest`는 `ErrorCode`를 구현한 모든 enum의 상수에 한국어와 영어 메시지가 있는지 확인하므로 enum을 추가하면 두 파일이 함께 있어야 한다.
- 오류 코드 enum의 이름이 접두어를 정한다(NEW `common/error/ErrorCode`의 주석: `NoticeErrorCode`는 `NOTICE_`). `AssignmentErrorCode`는 `ASSIGNMENT_`이다.
- `OpenApiConfig`(NEW `common/web/OpenApiConfig` 34~63)에 태그 상수와 설명을 추가한다.
- 엔티티는 `@Getter @Setter` class이고 `id = UuidV7.next()`와 생성 시각을 필드 초기값으로 둔다(`NoticeEntity`의 모양). 상태를 묻는 메서드(`isSubmitted()` 등)를 엔티티에 둘 때는 JSON으로 변환하지 않도록 한다. 제출 이력은 컬럼을 복사한 행이라 `JsonUtil`이 필요 없다.
- 제출 목록의 제출자 이름은 `SubmissionEntity.userName`에 조인으로 채운다(`NoticeHistoryEntity.editorName`의 선례). 과제 목록의 `submissionCount`와 내 제출물(ID, 상태, 점수)도 같은 방식으로 `AssignmentEntity`에 조회 전용 필드를 두거나 조회 전용 결과 객체를 따로 둔다.

### 8.3 Service의 공개 메서드

메서드 이름은 Controller와 같게 한다. 주 대상은 이름에 넣지 않는다(CLAUDE.md "이름"). 모든 메서드에 `@RequirePermission`, ID 파라미터에 `@NotNull`, 요청 객체에 `@Valid`를 붙인다.

| Service | 메서드 | API | 권한 상수 | v2의 이름 |
|---|---|---|---|---|
| `LessonProgressService` | `search(enrollmentId)` | 4장 ① | `ProgressPermissions.READ` | `list` |
| | `update(enrollmentId, lessonId, request)` | 4장 ② | `ProgressPermissions.UPDATE` | `save` |
| | `export(classId, request)` | 5장 ㉛ | `ProgressPermissions.EXPORT` | `export` |
| `AssignmentService` | `search(classId)` | 4장 ③ | `AssignmentPermissions.READ` | `list` |
| | `create(classId, request)` | 5장 ① | `AssignmentPermissions.CREATE` | `create` |
| | `update(assignmentId, request)` | 5장 ② | `AssignmentPermissions.UPDATE` | `update` |
| | `delete(assignmentId)` | 5장 ③ | `AssignmentPermissions.DELETE` | `delete` |
| `SubmissionService` | `create(assignmentId, request)` | 4장 ④ | `SubmissionPermissions.CREATE` | `submit` |
| | `get(assignmentId, submissionId)` | 4장 ⑤ | `SubmissionPermissions.READ` | `get` |
| | `update(assignmentId, submissionId, request)` | 4장 ⑥ | `SubmissionPermissions.UPDATE` | `resubmit` |
| | `searchHistories(assignmentId, submissionId, request)` | 4장 ⑦ | `SubmissionPermissions.READ` | `histories` |
| | `search(assignmentId, request)` | 5장 ⑯ | `SubmissionPermissions.READ` | `list` |
| | `grade(assignmentId, submissionId, request)` | 5장 ⑰ | `SubmissionPermissions.GRADE` | `grade` |
| | `export(assignmentId, request)` | 5장 ㉜ | `SubmissionPermissions.EXPORT` | `export` |

- 제출과 재제출의 이름은 요청 DTO의 이름(`SubmissionCreateRequest`, `SubmissionUpdateRequest`. API 17의 규칙)과 권한(`submission:create`, `submission:update`)에 맞춰 `create`, `update`로 적었다. 업무의 말을 쓴다면 `submit`, `resubmit`이다. 진도 저장도 같은 이유로 `update`로 적었고 업무의 말은 `save`이다.
- 같은 클래스의 공개 메서드끼리 부르지 않는다. ⑤와 ⑦이 함께 쓰는 접근 판단, ④와 ⑥이 함께 쓰는 본문 검증과 파일 저장, ⑯과 ㉜이 함께 쓰는 조회 조건 생성은 private 메서드로 둔다(`findSubmissionOrThrow`, `createQueryCriteria` 등).
- 다른 모듈이 호출하게 될 메서드(형태는 전체 구조의 결정에 따른다): 수료 판정이 묻는 "그 수강 건이 필수 과제를 모두 제출했는가", 차수 개설이 시키는 "과정의 과제를 그 차수로 복제한다". 누구에 대해 묻는지는 묻는 쪽이 넘기고, 이 메서드는 현재 사용자를 읽지 않는다.

### 8.4 매퍼의 메서드

이름은 SQL의 동사로 시작한다. `select~`는 없으면 null이나 빈 목록을 반환한다. `Optional`과 default 메서드를 쓰지 않는다.

| 매퍼 | 메서드 | SQL | 쓰는 곳 |
|---|---|---|---|
| `LessonProgressMapper` | `insert(progress)` | `INSERT ... ON CONFLICT DO NOTHING`. 변경된 행 수를 반환한다(1이면 첫 저장) | ② |
| | `selectForUpdate(enrollmentId, lessonId)` | `SELECT ... WHERE ENROLLMENT_ID = ? AND LESSON_ID = ? FOR UPDATE` | ② |
| | `update(progress)` | 위치, 시청 시간, 시청 맵, 저장 시각, 완료 여부, 완료 일시, 수정 일시 | ② |
| | `selectListByEnrollmentId(enrollmentId)` | 수강 건의 진도 행. 차시와 합치는 방법은 8.7의 12번 | ① |
| | `selectCompletedCount(enrollmentId)` | `COUNT(*) ... COMPLETED = TRUE` | ②, 수강 현황 |
| | `selectExportList(classId)` | 4.9의 ㉛(수강 건, 사용자, 차시, 진도의 조인) | ㉛ |
| | `existsByLessonId(lessonId)` | `SELECT EXISTS (...)`(`ClassMapper.existsStaff`의 선례) | 차시 수정, 삭제 |
| (수강 쪽 매퍼) | `updateProgressRate(enrollmentId, progressRate, updatedAt)` | 진도율만 변경한다 | ② |
| `AssignmentMapper` | `insert(assignment)`, `update(assignment)`, `delete(id)`, `selectById(id)` | | 5장 ①~③ |
| | `selectListByClassId(classId, enrollmentId)` | 과제, 제출 건수(서브쿼리), 그 수강 건의 제출물(LEFT JOIN). `enrollmentId`는 null일 수 있다 | ③ |
| | `selectRequiredCountByClassId(classId)` | `COUNT(*) ... REQUIRED = TRUE` | 수료 조건 |
| `SubmissionMapper` | `insert(submission)` | 8.7의 9번에 따라 `ON CONFLICT DO NOTHING`을 붙인다 | ④ |
| | `update(submission, ...)` | 조회했을 때의 값과 다르면 한 행도 변경하지 않는다(8.7의 9번) | ⑥, ⑰ |
| | `selectById(id)` | | ⑤, ⑥, ⑦, ⑰ |
| | `selectList(criteria)`, `selectCount(criteria)` | `SUBMISSION`, `ENROLLMENT`, `USERS`의 조인. 정렬은 `<choose>` | ⑯ |
| | `selectExportList(criteria)` | 같은 조건, 페이지 없음, 순서 고정 | ㉜ |
| | `existsByAssignmentId(assignmentId)` | | 5장 ②, ③ |
| | `insertHistory(history)` | | ⑥ |
| | `selectHistoriesBySubmissionId(submissionId, page)`, `selectHistoryCountBySubmissionId(submissionId)` | `ORDER BY VERSION_NO DESC`. `page`는 `PageQuery<Void>`(`NoticeMapper.selectHistoriesByNoticeId`의 모양) | ⑦ |
| | `selectRequiredSubmittedCount(enrollmentId)` | 4.10의 과제 조건 | 수료 조건 |

- `AssignmentService`는 `AssignmentMapper`와 `SubmissionMapper`(제출물의 유무)를 함께 주입받는다. 자기 모듈의 매퍼이고 둘 이상이므로 구분되는 이름을 쓴다.
- SQL은 모두 대문자로 쓰고 SELECT와 INSERT의 컬럼, VALUES는 한 줄에 하나씩 적는다. `resultType`을 쓴다.
- 검색어는 공지의 XML과 같은 모양으로 쓴다(`<bind name="keywordPattern" value="'%' + keyword.trim().toLowerCase() + '%'"/>`, `LOWER(U.NAME) LIKE #{keywordPattern}`).

### 8.5 요청과 응답 DTO

| DTO | 필드와 검증 | 비고 |
|---|---|---|
| `LessonProgressUpdateRequest` | `@NotNull @Min(0) Integer positionSec`, `Double playbackRate`(하한의 검증은 8.7의 5번) | `@Data @NoArgsConstructor`. JSON 본문 |
| `AssignmentCreateRequest`, `AssignmentUpdateRequest` | `@NotBlank @Size(max = 200) title`, `@NotBlank @Size(max = 10000) description`, `@NotNull Instant dueAt`, `@NotNull @Min(1) @Max(1000) Integer maxScore`, `boolean required = true` | `@AllArgsConstructor`를 붙이지 않는다. `required`는 8.7의 6번 |
| `SubmissionCreateRequest` | `@NotNull UUID enrollmentId`, `@Size(max = 10000) String content`, `MultipartFile file` | `@Getter @Setter`. multipart 폼에서 바인딩한다 |
| `SubmissionUpdateRequest` | `@Size(max = 10000) String content`, `MultipartFile file` | 위와 같다 |
| `SubmissionGradeRequest` | `@NotNull @Min(0) Integer score`, `@Size(max = 2000) String feedback`, `status`(8.7의 7번) | JSON 본문 |
| `SubmissionSearchRequest` | `SubmissionStatus status`, `@Size(max = 50) String keyword`, `@Min(0) int page = 0`, `@Min(1) @Max(100) int size = 20`, `@SortOptions(SubmissionSort.class) List<String> sort` | `@Getter @Setter`, `@ParameterObject`(`NoticeSearchRequest`의 모양) |
| `SubmissionHistorySearchRequest` | `page`, `size` | `NoticeHistorySearchRequest`와 같은 모양 |
| `SubmissionExportRequest`, `LessonProgressExportRequest` | `format`, (제출물은 `status`, `keyword`) | 10절 16번 |
| `SubmissionSort` | `SUBMITTED_AT_DESC(true, "submittedAt,desc")`, `SUBMITTED_AT_ASC(false, "submittedAt,asc")` | 기본 정렬은 10절 21번 |
| `LessonProgressResponse` | `lessonId`, `title`, `sortOrder`, `durationSec`, `lastPositionSec`, `watchedSec`, `completed`, `completedAt` | API 913 |
| `AssignmentResponse` | `id`, `classId`, `title`, `dueAt`, `maxScore`, `required`, `submissionCount`, `mySubmission{submissionId, status, score}` | API 944. `description`은 10절 6번 |
| `SubmissionResponse` | ⑤: `submissionId`, `assignmentId`, `content`, `fileUrl`, `fileName`, `status`, `score`, `feedback`, `versionNo`, `submittedAt`, `gradedAt`. ⑯: `submissionId`, `enrollmentId`, `userName`, `status`, `score`, `versionNo`, `submittedAt`, `gradedAt` | API 977, 1339. 식별자의 이름이 `id`가 아니라 `submissionId`이다 |
| `SubmissionHistoryResponse` | `versionNo`, `content`, `fileUrl`, `fileName`, `score`, `feedback`, `status`, `submittedAt`, `gradedAt`, `archivedAt` | API 1005 |

응답 DTO는 setter로 채우고 변환은 Service의 private 메서드 `toResponse`, `toHistoryResponse`가 한다. CLAUDE.md는 private static이라고 적었다. NEW의 `PublishedNoticeService.toResponse`(99)는 static이고 `NoticeService.toResponse`(255)는 static이 아니다. 일시는 `Instant`이다.

### 8.6 Controller

- `@Tag(name = OpenApiConfig.TAG_...) @RestController @RequestMapping("/api/v1")`. 메서드는 Service에 넘기기만 한다. `@Valid`를 붙이지 않는다.
- JSON 본문은 `@RequestBody`, 쿼리는 `@ParameterObject`, multipart는 `consumes = MediaType.MULTIPART_FORM_DATA_VALUE`와 요청 객체 하나로 받는다.
- 생성은 `@ResponseStatus(HttpStatus.CREATED)`, 삭제는 `@ResponseStatus(HttpStatus.NO_CONTENT)`.
- Controller는 경로를 따른다(CLAUDE.md). 경로의 첫 마디가 `/enrollments`, `/classes`, `/assignments`로 나뉘지만 리소스로 묶어 `LessonProgressController`(①, ②, ㉛), `AssignmentController`(③, 5장 ①~③), `SubmissionController`(④~⑦, ⑯, ⑰, ㉜)로 두는 것을 제안한다. v2와 같은 분할이다. 공지의 읽음 처리처럼 "경로가 속한 Controller에 둔다"를 엄격하게 적용하면 ①, ②가 수강의 Controller에, ③과 5장 ①, ㉛이 차수의 Controller에 들어간다(10절 24번).
- 그 API에서만 나는 오류만 `@ApiResponse`로 적는다(`ENROLLMENT_NOT_ENROLLED`, `ASSIGNMENT_DUE_DATE_PASSED`, `ASSIGNMENT_ALREADY_SUBMITTED`, `COMMON_INVALID_STATE`).

### 8.7 규칙을 적용하기 어려운 곳과 선택지

| 번호 | 곳 | 어려운 점 | 선택지 |
|---|---|---|---|
| 1 | multipart 요청 객체 | "Service는 Controller가 받은 요청 객체를 그대로 받는다"를 따르면 Service가 `MultipartFile`(웹 타입)을 받는다 | (가) 그대로 받는다. Service 테스트는 `MockMultipartFile`을 쓴다 (나) Controller가 파일을 이름과 바이트로 변환한다. "Controller는 넘기기만 한다"와 어긋난다 |
| 2 | 파일 저장 클래스 | 저장 폴더(`app.upload-dir`)라는 설정값이 필요하다. Service가 주입받을 수 있는 것에 이런 빈이 없다 | (가) static 클래스로 두고 설정 클래스가 시작할 때 폴더를 넣는다(`MessageConfig`가 기본 시간대를 넣는 방식). 테스트에서는 목으로 대체할 수 없어 임시 폴더를 넣는다 (나) 빈으로 두고 Service가 주입받는다. 규칙에 예외를 적어야 하고 Service 테스트에서 `@MockitoBean`으로 대체할 수 있다 |
| 3 | 내용과 파일 가운데 하나 이상 | 두 필드 사이의 검증인데 클래스에 붙이는 검증 애너테이션은 `@Ordered` 하나뿐이다 | 본문에서 확인하고 `{Entity}Exceptions`가 검증 예외(`ApiException.validation(...)`)를 생성한다. 필드와 사유 코드는 10절 10번 |
| 4 | 저장된 값과 비교하는 범위 검증 | `positionSec ≤ 차시 길이`, `score ≤ maxScore`는 요청 객체만으로 검증할 수 없다 | 본문에서 확인한다. `COMMON_MAX`의 메시지(`{value} 이하여야 합니다.`)에 차시 길이나 만점을 `value`로 넘길 수 있다(`ApiException.validation(field, value, reason, params)`) |
| 5 | `playbackRate`의 하한 0.5 | `@DecimalMin`은 `GlobalExceptionHandler.constraintError`(NEW 127~144)에서 `COMMON_DECIMAL_MIN`이 되는데 `CommonErrorCode`와 메시지에 없다. 그러면 Bean Validation의 기본 문장이 그대로 반환된다 | (가) 공통에 `COMMON_DECIMAL_MIN`을 추가한다 (나) 본문에서 확인하고 `COMMON_MIN`으로 반환한다(메시지의 `{value}`에 0.5) |
| 6 | `required`의 기본값 | CLAUDE.md는 생략할 수 있는 불리언을 `boolean`으로 두어 생략하면 false가 되게 한다. 명세의 기본값은 true이다 | `private boolean required = true;`로 둔다. 요청 DTO에 `@AllArgsConstructor`를 붙이지 않으므로 필드 초기값이 유지된다. PUT에서 누락된 경우에도 true가 된다 |
| 7 | 채점 요청의 `status` | 허용하는 값이 `SubmissionStatus`의 일부이다 | (가) `SubmissionStatus`로 받고 `SUBMITTED`를 본문에서 확인한다(v2) (나) 채점 전용 enum(`GRADED`, `REJECTED`)을 둔다. 다른 값은 형식 오류(`COMMON_TYPE_MISMATCH`)가 된다 |
| 8 | 등록, 제출, 채점, 진도 저장의 응답 | 명세의 응답이 엔티티의 일부 필드이다(`assignmentId` 하나, `submissionId`, `status`, `submittedAt` 등). "응답 DTO 이름은 `{Entity}Response`"와 맞는 이름이 없다 | 10절 6번 |
| 9 | 제출물의 저장 | 공지는 `update(notice, expectedStatus)`로 조회한 뒤 다른 요청이 상태를 변경한 경우를 확인한다. 제출물은 상태가 같은 채로 내용이 변경되는 경우(채점 전의 재제출)가 있어 상태만으로는 확인되지 않는다 | (가) 상태와 함께 `VERSION_NO`, `SUBMITTED_AT`을 비교한다 (나) `SELECT ... FOR UPDATE`로 제출물 행을 잠근다. 최초 제출은 `INSERT ... ON CONFLICT DO NOTHING`의 변경된 행 수가 0이면 `ASSIGNMENT_ALREADY_SUBMITTED`로 한다(10절 19번) |
| 10 | 추출의 반환 | Service가 `ResponseEntity`를 반환하면 웹 타입을 알게 되고, Controller가 헤더를 조립하면 "넘기기만 한다"를 벗어난다 | (가) Service가 파일 이름, 형식, 내용을 담은 객체를 반환하고 Controller가 그대로 응답으로 변환한다 (나) Service가 `ResponseEntity<byte[]>`를 반환한다(v2). 전체 구조에서 정한다(10절 16번) |
| 11 | 수료 재검사 | 사용자 권한을 검사하지 않는 시스템 처리인데 CLAUDE.md는 모든 공개 메서드에 `@RequirePermission`을 요구한다 | 10절 4번 |
| 12 | 차시별 진도의 조회 | 차시(다른 테이블)와 진도 행을 합쳐야 한다 | (가) 차시 목록과 진도 행을 각각 읽어 Service가 합친다(v2). 미시작의 기본값이 Service에 있어 Service 테스트로 확인한다 (나) `LESSON LEFT JOIN LESSON_PROGRESS` 한 번으로 읽는다. 조회 전용 결과 객체가 필요하고 기본값을 SQL이 정하므로 매퍼 테스트로 확인한다 |
| 13 | 진도 행의 잠금 | NEW에 `FOR UPDATE`를 쓰는 SQL이 없다. Service 테스트는 매퍼가 목이라 잠금을 확인하지 못한다 | 매퍼 테스트는 SQL이 실행되는지만 확인하고, 겹친 요청의 직렬화는 테스트하지 않는다고 적어 둔다. H2에서의 동작은 실행해 확인하지 못했다(v2는 같은 H2 모드에서 썼다) |
| 14 | 시각에 의존하는 계산 | 5초, 30초의 경계를 `Instant.now()`로는 안정적으로 테스트할 수 없다 | 계산을 static 클래스(`WatchTimeCalculator`)로 분리하고 현재 시각을 파라미터로 받는다. 경계는 순수 단위 테스트로, Service 테스트는 여유 있는 값(직전 저장을 10초 전으로)으로 확인한다 |
| 15 | 제출물의 접근 판단 | `canRead(submission)`이 대상을 그대로 받으려면 판단에 필요한 값(수강 건의 소유자, 과제의 차수)을 판단 클래스가 구해야 한다 | (가) `SubmissionAccessChecker`가 과제를 읽는 매퍼와 수강 쪽 Service를 주입받는다 (나) `canRead(submission, assignment)`처럼 Service가 이미 읽은 과제를 함께 넘긴다 |
| 16 | E2E 테스트의 사전 데이터 | 수강 건, 차시, 차수, 담당자 지정이 있어야 한다 | 공지의 E2E처럼 `JdbcTemplate`으로 넣는다(NEW `notice/PublishedNoticeE2ETest`). multipart는 MockMvc의 `multipart()`를 쓰고 PUT은 `multipart(HttpMethod.PUT, ...)`이다 |

## 9. 기능 목록(테스트 대상)

### 9.1 유스케이스, API, 기능

`NOTES/testlist-00-notice.txt`와 같은 형식이다(`#유스케이스|API|표 이름`, `=묶음`, `>구분|기능`, `확인하는 내용|경우|테스트`). 테스트가 아직 없으므로 마지막 칸은 비워 두었다. "결정 N"은 10절의 번호이고 그 결정에 따라 내용이 달라진다. 권한이 없는 경우의 403은 `COMMON_FORBIDDEN`, 404는 `COMMON_NOT_FOUND`, 코드를 적지 않은 400은 `COMMON_VALIDATION_FAILED`이다.

```text
#UC-L01 차시별 진도 조회|GET /enrollments/{enrollmentId}/lesson-progresses|Lesson Progress
=수강 건의 차시별 진도를 조회한다
>정상|차시별 재생 위치, 시청 시간, 완료 여부가 차시 순서대로 조회된다
수강 건이 속한 차수의 모든 차시가 순서대로 조회된다|차시의 제목, 순서, 길이를 응답에 포함한다|
저장된 진도의 마지막 재생 위치, 시청 시간, 완료 여부, 완료 일시가 조회된다|다른 수강 건의 진도는 포함되지 않는다|
>대안|시청하지 않은 차시는 미시작으로 조회된다
진도 기록이 없는 차시는 재생 위치 0, 시청 시간 0, 미완료로 조회된다|완료 일시는 null이다|
>대안|차시가 없는 차수의 수강 건이면 빈 목록이 조회된다
오류 없이 빈 목록이 조회된다||
=입력이 올바르지 않으면 오류를 반환한다
>예외|수강 건 ID가 null이면 오류를 반환한다
수강 건 ID가 null이면 오류를 반환한다(400)|다른 모듈이 Service를 직접 호출한 경우이다. 사유 코드는 COMMON_NOT_NULL|
=권한이 없거나 범위 밖이면 오류를 반환한다
>예외|조회 권한이 없으면 오류를 반환한다
조회 권한이 없으면 오류를 반환한다(403)|필요한 권한(progress:read)을 응답에 포함한다|
>예외|다른 사용자의 수강 건은 없는 수강 건과 동일하게 찾을 수 없다
없는 수강 건은 찾을 수 없다(404)||
다른 사용자의 수강 건은 찾을 수 없다(404)|그 차수의 운영자, 강사, 과정 총괄 관리자가 조회해도 동일하다|
// 결정 3: 수강 중이 아닌 수강 건의 조회를 허용하지 않기로 하면 예외가 하나 추가된다.

#UC-L02 학습 진도 저장|PUT /enrollments/{enrollmentId}/lesson-progresses/{lessonId}|Lesson Progress
=재생 위치를 저장하고 시청 시간을 계산한다
>정상|직전 저장 이후 실제로 시청한 구간이 시청 시간에 더해진다
직전 저장부터 5초 이상 30초 이하가 지났고 위치가 인정 범위 안에서 앞으로 이동했으면 그 구간이 시청 시간에 더해진다|인정 범위는 경과 시간 × 배속 + 2초이다. 10초 뒤에 10초 이동|
배속을 지정하면 경과 시간에 배속을 곱한 만큼까지 인정된다|2.0을 초과하는 값은 2.0으로 계산하고 누락된 경우 1.0으로 계산한다|
이미 시청한 구간을 다시 시청해도 시청 시간은 늘지 않는다|시청 맵의 같은 위치|
마지막 재생 위치와 저장 시각이 갱신된다||
마지막 재생 위치, 시청 시간, 완료 여부, 수강 진도율을 응답에 포함한다||
>정상|차시 길이의 90% 이상을 시청하면 완료된다
시청 시간이 차시 길이의 90% 이상이면 완료 여부와 완료 일시가 저장된다|90%이면 완료되고 90% 미만이면 완료되지 않는다|
차시가 완료되면 수강 진도율이 갱신된다|완료 차시 수 / 전체 차시 수 × 100, 소수 둘째 자리까지. 수강 건의 다른 값은 변경되지 않는다|
차시가 완료되면 수료 조건을 재검사한다|완료되지 않은 저장에서는 재검사하지 않는다|
이미 완료된 차시는 다시 저장해도 완료 여부와 완료 일시가 유지된다|진도율 갱신과 수료 재검사를 다시 하지 않는다|
>대안|첫 저장은 시청 시간 없이 위치와 저장 시각만 남긴다
진도 기록이 없는 차시의 첫 저장은 시청 시간 0으로 저장된다||
같은 수강 건과 차시의 진도 기록은 한 건만 생성된다|결정 18|
>대안|위치만 크게 이동한 구간은 시청으로 인정하지 않는다
인정 범위를 초과해 앞으로 이동했으면 시청 시간은 그대로이고 위치와 저장 시각만 갱신된다||
뒤로 이동했거나 위치가 같으면 시청 시간은 그대로이고 위치와 저장 시각만 갱신된다||
직전 저장부터 30초를 초과했으면 시청 시간은 그대로이고 위치와 저장 시각만 갱신된다|30초이면 인정된다|
>대안|5초 미만 간격의 요청은 저장하지 않는다
직전 저장부터 5초가 지나지 않았으면 저장하지 않고 저장되어 있는 값을 응답한다|위치도 갱신하지 않는다. 5초이면 저장한다|
=입력이 올바르지 않으면 오류를 반환한다
>예외|재생 위치가 누락되었거나 범위를 벗어나면 오류를 반환한다
재생 위치가 누락된 경우 오류를 반환한다(400)||
재생 위치가 음수이면 오류를 반환한다(400)|-1|
재생 위치가 차시 길이를 초과하면 오류를 반환한다(400)|차시 길이와 같으면 저장된다. 사유 코드는 결정 10|
>예외|배속이 0.5 미만이면 오류를 반환한다
배속이 0.5 미만이면 오류를 반환한다(400)|0.4. 사유 코드는 결정 11|
>예외|수강 건 ID나 차시 ID가 null이면 오류를 반환한다
수강 건 ID나 차시 ID가 null이면 오류를 반환한다(400)|다른 모듈이 Service를 직접 호출한 경우이다|
=수강 중이 아니면 오류를 반환한다
>예외|수강 상태가 수강 중이 아니면 저장할 수 없다
수강 상태가 ENROLLED가 아니면 오류를 반환한다(400 ENROLLMENT_NOT_ENROLLED)|신청, 대기, 수료, 만료, 취소|
=권한이 없거나 범위 밖이면 오류를 반환한다
>예외|저장 권한이 없으면 오류를 반환한다
저장 권한이 없으면 오류를 반환한다(403)|필요한 권한(progress:update)을 응답에 포함한다. 운영자, 강사, 과정 총괄 관리자의 기본 역할에는 이 권한이 없다|
>예외|다른 사용자의 수강 건은 없는 수강 건과 동일하게 찾을 수 없다
없는 수강 건은 찾을 수 없다(404)||
다른 사용자의 수강 건은 찾을 수 없다(404)||
>예외|수강 건의 차수에 속하지 않는 차시는 없는 차시와 동일하게 찾을 수 없다
없는 차시는 찾을 수 없다(404)||
다른 차수의 차시는 찾을 수 없다(404)||

#UC-L03 과제 목록 조회|GET /classes/{classId}/assignments|Assignment
=차수의 과제를 조회한다
>정상|차수의 과제가 마감 일시 순으로 조회된다
과제의 제목, 마감 일시, 만점, 수료 필수 여부가 조회된다|다른 차수의 과제는 포함되지 않는다|
마감 일시가 빠른 과제부터 조회된다|순서는 결정 20|
과제별 제출 건수가 함께 조회된다|학습자에게 응답할 값은 결정 20|
>정상|학습자에게는 내 제출 상태와 점수가 함께 조회된다
제출한 과제는 내 제출물의 ID, 상태, 점수가 조회된다|채점 전이면 점수는 null이다|
제출하지 않은 과제는 내 제출이 null로 조회된다|다른 수강생의 제출물은 내 제출로 조회되지 않는다|
수강 건이 여러 개이면 수강 중이거나 수료한 가장 최근 수강 건의 제출물이 기준이다|취소되었거나 만료된 수강 건의 제출물은 제외된다|
>정상|담당자와 과정 총괄 관리자에게도 조회된다
운영자나 강사로 지정된 차수의 과제가 조회된다|수강 건이 없으면 내 제출은 null이다|
과정 총괄 관리자에게는 모든 차수의 과제가 조회된다||
>대안|과제가 없으면 빈 목록이 조회된다
오류 없이 빈 목록이 조회된다||
=입력이 올바르지 않으면 오류를 반환한다
>예외|차수 ID가 null이면 오류를 반환한다
차수 ID가 null이면 오류를 반환한다(400)|다른 모듈이 Service를 직접 호출한 경우이다|
=권한이 없거나 범위 밖이면 오류를 반환한다
>예외|조회 권한이 없으면 오류를 반환한다
조회 권한이 없으면 오류를 반환한다(403)|필요한 권한(assignment:read)을 응답에 포함한다|
>예외|수강 중이거나 수료한 수강 건이 없는 학습자는 차수를 찾을 수 없다
신청, 대기, 취소, 만료 상태의 수강 건만 있는 학습자는 차수를 찾을 수 없다(404)||
수강 건이 없는 학습자는 차수를 찾을 수 없다(404)||
>예외|담당하지 않는 차수는 없는 차수와 동일하게 찾을 수 없다
없는 차수는 찾을 수 없다(404)||
다른 사용자가 담당하는 차수는 찾을 수 없다(404)|운영자, 강사|

#UC-L04 과제 제출|POST /assignments/{assignmentId}/submissions|Submission
=과제를 제출한다
>정상|내용이나 파일로 과제를 제출한다
내용만으로 제출한다|파일 경로와 파일 이름은 null로 저장된다|
파일만으로 제출한다|내용은 null로 저장된다|
내용과 파일을 함께 제출한다||
제출물은 제출 상태, 1회차로 저장된다|제출물 ID, 상태, 제출 일시를 응답에 포함한다|
첨부 파일은 서버가 생성한 경로에 저장되고 원본 파일 이름이 함께 저장된다|경로에 원본 파일 이름을 쓰지 않는다|
>정상|제출하면 수료 조건을 재검사한다
제출이 저장된 뒤 그 수강 건의 수료 조건을 재검사한다||
=입력이 올바르지 않으면 오류를 반환한다
>예외|내용과 파일이 모두 없으면 오류를 반환한다
내용과 파일이 모두 누락된 경우 오류를 반환한다(400)|사유 코드는 결정 10|
내용이 공백뿐이고 파일이 비어 있으면 오류를 반환한다(400)||
>예외|내용이 10,000자를 초과하면 오류를 반환한다
내용이 10,000자를 초과하면 오류를 반환한다(400)|10,001자|
>예외|파일이 올바르지 않으면 오류를 반환한다
허용하지 않는 확장자의 파일이면 오류를 반환한다(400)|확장자가 없는 파일 포함. 허용 목록은 결정 13|
파일이 20MB를 초과하면 오류를 반환한다(400)|결정 14|
>예외|수강 건 ID가 누락된 경우 오류를 반환한다
수강 건 ID가 누락된 경우 오류를 반환한다(400)||
=제출할 수 없는 상태이면 오류를 반환한다
>예외|마감이 지난 과제는 제출할 수 없다
마감 일시가 지났으면 오류를 반환한다(400 ASSIGNMENT_DUE_DATE_PASSED)||
>예외|수강 중이 아니면 제출할 수 없다
수강 상태가 ENROLLED가 아니면 오류를 반환한다(400 ENROLLMENT_NOT_ENROLLED)|신청, 대기, 수료, 만료, 취소|
>예외|이미 제출한 과제는 다시 제출할 수 없다
같은 수강 건으로 이미 제출한 과제이면 오류를 반환한다(400 ASSIGNMENT_ALREADY_SUBMITTED)|반려된 제출물이 있어도 동일하다. 변경은 재제출로 한다|
=권한이 없거나 범위 밖이면 오류를 반환한다
>예외|제출 권한이 없으면 오류를 반환한다
제출 권한이 없으면 오류를 반환한다(403)|필요한 권한(submission:create)을 응답에 포함한다|
>예외|다른 사용자의 수강 건으로는 제출할 수 없다
다른 사용자의 수강 건은 없는 수강 건과 동일하게 찾을 수 없다(404)||
>예외|수강 건의 차수에 속하지 않는 과제는 없는 과제와 동일하게 찾을 수 없다
없는 과제는 찾을 수 없다(404)||
다른 차수의 과제는 찾을 수 없다(404)||

#UC-L05 제출물 조회|GET /assignments/{assignmentId}/submissions/{submissionId}|Submission
=제출물을 조회한다
>정상|제출 내용, 점수, 피드백, 회차가 조회된다
내용, 파일 경로, 파일 이름, 상태, 점수, 피드백, 회차, 제출 일시, 채점 일시가 조회된다|채점 전이면 점수, 피드백, 채점 일시는 null이다|
>정상|학습자는 본인의 제출물을 조회한다
본인의 수강 건으로 제출한 제출물이 조회된다|수강 상태와 관계없이 조회된다(수료, 만료, 취소)|
>정상|담당자와 과정 총괄 관리자는 범위 안의 제출물을 조회한다
운영자나 강사로 지정된 차수의 제출물이 조회된다||
과정 총괄 관리자에게는 모든 차수의 제출물이 조회된다||
=입력이 올바르지 않으면 오류를 반환한다
>예외|과제 ID나 제출물 ID가 null이면 오류를 반환한다
과제 ID나 제출물 ID가 null이면 오류를 반환한다(400)|다른 모듈이 Service를 직접 호출한 경우이다|
=권한이 없거나 범위 밖이면 오류를 반환한다
>예외|조회 권한이 없으면 오류를 반환한다
조회 권한이 없으면 오류를 반환한다(403)|필요한 권한(submission:read)을 응답에 포함한다|
>예외|조회할 수 없는 제출물은 없는 제출물과 동일하게 찾을 수 없다
없는 제출물은 찾을 수 없다(404)||
다른 사용자의 제출물은 찾을 수 없다(404)|같은 차수의 다른 수강생|
담당하지 않는 차수의 제출물은 찾을 수 없다(404)|다른 차수의 운영자, 강사|
경로의 과제에 속하지 않는 제출물은 찾을 수 없다(404)|과제 ID와 제출물 ID가 서로 다른 과제의 것|

#UC-L06 과제 재제출|PUT /assignments/{assignmentId}/submissions/{submissionId}|Submission
=제출물을 다시 제출한다
>정상|채점 전의 제출물은 덮어쓴다
내용과 파일이 요청한 값으로 교체된다|파일이 누락된 경우 기존 첨부가 제거되고 내용이 누락된 경우 내용이 제거된다|
회차는 그대로이고 이력을 남기지 않는다||
제출 일시가 갱신된다||
>정상|채점되었거나 반려된 제출물은 이전 본을 이력에 남기고 다시 제출 상태가 된다
이전 본의 회차, 내용, 파일, 점수, 피드백, 상태, 제출 일시, 채점 일시, 채점자가 이력에 남는다|채점 완료와 반려 모두|
제출물은 제출 상태가 되고 점수, 피드백, 채점 일시, 채점자가 비워진다||
회차가 1 증가한다|1회차에서 2회차|
변경된 제출물을 응답에 포함한다|제출물 조회와 같은 항목|
>정상|재제출하면 수료 조건을 재검사한다
재제출이 저장된 뒤 그 수강 건의 수료 조건을 재검사한다|반려된 뒤 재제출하면 다시 제출한 과제로 계산된다|
=입력이 올바르지 않으면 오류를 반환한다
>예외|내용과 파일이 모두 없으면 오류를 반환한다
내용과 파일이 모두 누락된 경우 오류를 반환한다(400)||
>예외|내용이 10,000자를 초과하면 오류를 반환한다
내용이 10,000자를 초과하면 오류를 반환한다(400)|10,001자|
>예외|파일이 올바르지 않으면 오류를 반환한다
허용하지 않는 확장자의 파일이면 오류를 반환한다(400)||
=재제출할 수 없는 상태이면 오류를 반환한다
>예외|마감이 지난 과제는 재제출할 수 없다
마감 일시가 지났으면 오류를 반환한다(400 ASSIGNMENT_DUE_DATE_PASSED)||
>예외|수강 중이 아니면 재제출할 수 없다
수강 상태가 ENROLLED가 아니면 오류를 반환한다(400 ENROLLMENT_NOT_ENROLLED)|수료한 수강 건 포함|
>예외|조회한 뒤 다른 요청이 제출물을 변경한 경우 오류를 반환한다
조회한 뒤 다른 요청이 제출물을 변경한 경우 오류를 반환한다(400 COMMON_INVALID_STATE)|결정 19|
=권한이 없거나 범위 밖이면 오류를 반환한다
>예외|재제출 권한이 없으면 오류를 반환한다
재제출 권한이 없으면 오류를 반환한다(403)|필요한 권한(submission:update)을 응답에 포함한다|
>예외|다른 사용자의 제출물은 없는 제출물과 동일하게 찾을 수 없다
없는 제출물은 찾을 수 없다(404)||
다른 사용자의 제출물은 찾을 수 없다(404)|그 차수의 운영자, 강사, 과정 총괄 관리자도 재제출할 수 없다|
경로의 과제에 속하지 않는 제출물은 찾을 수 없다(404)||

#UC-L07 제출 이력 조회|GET /assignments/{assignmentId}/submissions/{submissionId}/submission-histories|Submission
=제출 이력을 조회한다
>정상|이전 제출물이 최근 회차부터 조회된다
회차, 내용, 파일 경로, 파일 이름, 점수, 피드백, 상태, 제출 일시, 채점 일시, 보관 일시가 조회된다||
회차가 큰 것부터 조회된다|다른 제출물의 이력은 포함되지 않는다|
전체 건수가 함께 조회된다||
>대안|이력이 없으면 빈 목록이 조회된다
채점 전에만 재제출한 제출물은 빈 목록과 0건이 조회된다||
>대안|페이지 단위로 선택하여 조회한다
선택한 페이지의 이력만 조회된다|선택하지 않으면 첫 페이지에 20건이다|
=입력이 올바르지 않으면 오류를 반환한다
>예외|페이지가 허용 범위 밖이면 오류를 반환한다
페이지 번호가 음수이면 오류를 반환한다(400)|-1|
한 페이지의 건수가 1~100을 벗어나면 오류를 반환한다(400)|0건, 101건|
=권한이 없거나 범위 밖이면 오류를 반환한다
>예외|조회 권한이 없으면 오류를 반환한다
조회 권한이 없으면 오류를 반환한다(403)|필요한 권한(submission:read)을 응답에 포함한다|
>예외|조회할 수 없는 제출물의 이력은 없는 제출물과 동일하게 찾을 수 없다
다른 사용자의 제출물의 이력은 찾을 수 없다(404)||
담당하지 않는 차수의 제출물의 이력은 찾을 수 없다(404)||

#UC-M01 과제 등록, 수정, 삭제|POST /classes/{classId}/assignments|Assignment
=과제를 등록한다
>정상|담당 차수에 과제를 등록한다
제목, 설명, 마감 일시, 만점, 수료 필수 여부가 저장된다|생성된 과제의 ID를 응답에 포함한다|
수료 필수 여부가 누락된 경우 필수로 저장된다|요청 DTO의 기본값이다|
운영자로 지정된 차수에 등록한다|운영자가 여러 명인 차수에서는 그 가운데 한 명이면 된다|
과정 총괄 관리자 역할을 함께 가진 운영자는 지정되지 않은 차수에도 등록한다|결정 1|
=입력이 올바르지 않으면 오류를 반환한다
>예외|제목이 누락되었거나 200자를 초과하면 오류를 반환한다
제목이 누락되었거나 공백뿐이면 오류를 반환한다(400)||
제목이 200자를 초과하면 오류를 반환한다(400)|201자|
>예외|설명이 누락되었거나 10,000자를 초과하면 오류를 반환한다
설명이 누락되었거나 공백뿐이면 오류를 반환한다(400)||
설명이 10,000자를 초과하면 오류를 반환한다(400)|10,001자|
>예외|마감 일시가 누락되었거나 현재 이후가 아니면 오류를 반환한다
마감 일시가 누락된 경우 오류를 반환한다(400)||
마감 일시가 현재 이후가 아니면 오류를 반환한다(400)|과거의 일시. 사유 코드는 결정 9|
>예외|만점이 누락되었거나 1~1000을 벗어나면 오류를 반환한다
만점이 누락된 경우 오류를 반환한다(400)|결정 12|
만점이 1~1000을 벗어나면 오류를 반환한다(400)|0, 1001|
=권한이 없거나 범위 밖이면 오류를 반환한다
>예외|등록 권한이 없으면 오류를 반환한다
등록 권한이 없으면 오류를 반환한다(403)|필요한 권한(assignment:create)을 응답에 포함한다. 강사와 과정 총괄 관리자의 기본 역할에는 이 권한이 없다|
>예외|운영자로 지정되지 않은 차수는 없는 차수와 동일하게 찾을 수 없다
없는 차수는 찾을 수 없다(404)||
다른 운영자가 담당하는 차수는 찾을 수 없다(404)||
강사로만 지정된 차수는 찾을 수 없다(404)|등록 권한이 있는 사용자가 강사 자리에만 지정된 경우|

#UC-M01 과제 등록, 수정, 삭제|PUT /assignments/{assignmentId}|Assignment
=과제를 수정한다
>정상|과제의 모든 항목을 교체한다
제목, 설명, 마감 일시, 만점, 수료 필수 여부가 요청한 값으로 변경된다|변경된 과제를 응답에 포함한다|
>대안|제출물이 있는 과제는 마감 일시를 연장할 수 있다
제출물이 있어도 마감 일시를 뒤로 변경할 수 있다|만점이 같고 마감 일시가 같거나 뒤이면 수정된다|
=입력이 올바르지 않으면 오류를 반환한다
>예외|입력값이 허용 범위를 벗어나면 오류를 반환한다
제목, 설명, 마감 일시, 만점이 등록과 같은 범위를 벗어나면 오류를 반환한다(400)|수정에 현재 이후를 적용할지는 결정 9|
=수정할 수 없는 상태이면 오류를 반환한다
>예외|제출물이 있는 과제의 만점은 변경할 수 없다
제출물이 있는 과제의 만점을 변경하면 오류를 반환한다(400 COMMON_INVALID_STATE)|제출물이 없으면 변경된다|
>예외|제출물이 있는 과제의 마감 일시는 앞당길 수 없다
제출물이 있는 과제의 마감 일시를 앞당기면 오류를 반환한다(400)|오류 코드는 결정 9. 제출물이 없으면 변경된다|
=권한이 없거나 범위 밖이면 오류를 반환한다
>예외|수정 권한이 없으면 오류를 반환한다
수정 권한이 없으면 오류를 반환한다(403)|필요한 권한(assignment:update)을 응답에 포함한다|
>예외|운영자로 지정되지 않은 차수의 과제는 없는 과제와 동일하게 찾을 수 없다
없는 과제는 찾을 수 없다(404)||
다른 운영자가 담당하는 차수의 과제는 찾을 수 없다(404)||

#UC-M01 과제 등록, 수정, 삭제|DELETE /assignments/{assignmentId}|Assignment
=과제를 삭제한다
>정상|제출물이 없는 과제를 삭제한다
과제가 삭제되어 과제 목록에 조회되지 않는다||
=삭제할 수 없는 상태이면 오류를 반환한다
>예외|제출물이 있는 과제는 삭제할 수 없다
제출물이 있는 과제를 삭제하면 오류를 반환한다(400 COMMON_INVALID_STATE)|과제는 그대로 남는다|
=권한이 없거나 범위 밖이면 오류를 반환한다
>예외|삭제 권한이 없으면 오류를 반환한다
삭제 권한이 없으면 오류를 반환한다(403)|필요한 권한(assignment:delete)을 응답에 포함한다|
>예외|운영자로 지정되지 않은 차수의 과제는 없는 과제와 동일하게 찾을 수 없다
없는 과제는 찾을 수 없다(404)||
다른 운영자가 담당하는 차수의 과제는 찾을 수 없다(404)||

#UC-M09 과제 제출 목록 조회|GET /assignments/{assignmentId}/submissions|Submission
=과제의 제출물을 조회한다
>정상|과제의 제출물이 제출자 이름과 함께 조회된다
제출물 ID, 수강 건 ID, 제출자 이름, 상태, 점수, 회차, 제출 일시, 채점 일시가 조회된다|다른 과제의 제출물은 포함되지 않는다|
전체 건수가 함께 조회된다|건수도 목록과 같은 조건으로 센다|
정렬을 선택하지 않으면 최근에 제출한 것부터 조회된다|기본 정렬은 결정 21|
>정상|담당자와 과정 총괄 관리자가 조회한다
강사로 지정된 차수의 과제의 제출물이 조회된다||
운영자로 지정된 차수의 과제의 제출물이 조회된다|결정 1|
과정 총괄 관리자에게는 모든 차수의 과제의 제출물이 조회된다||
>대안|제출물이 없으면 빈 목록이 조회된다
오류 없이 빈 목록과 0건이 조회된다||
=검색하여 조회한다
>대안|상태별 목록을 조회한다
선택한 상태의 제출물만 조회된다|제출, 채점 완료, 반려|
>대안|제출자 이름으로 검색한다
이름에 검색어가 들어 있는 제출자의 제출물만 조회된다|앞뒤 공백과 대소문자는 무시한다|
검색어가 공백뿐이면 검색 조건을 적용하지 않는다||
=정렬과 페이지를 선택하여 조회한다
>대안|선택한 정렬로 조회한다
선택한 순서대로 조회된다|제출 일시의 오름차순, 내림차순|
>대안|페이지 단위로 선택하여 조회한다
선택한 페이지의 제출물만 조회된다|선택하지 않으면 첫 페이지에 20건이다. 전체 건수는 페이지와 무관하다|
=입력이 올바르지 않으면 오류를 반환한다
>예외|검색어가 50자를 초과하면 오류를 반환한다
검색어가 50자를 초과하면 오류를 반환한다(400)|51자|
>예외|페이지와 정렬이 허용 범위 밖이면 오류를 반환한다
페이지 번호가 음수이면 오류를 반환한다(400)|-1|
한 페이지의 건수가 1~100을 벗어나면 오류를 반환한다(400)|0건, 101건|
허용하지 않는 정렬이면 오류를 반환한다(400)|점수로 정렬. 사유 코드는 COMMON_SORT_NOT_ALLOWED|
=권한이 없거나 범위 밖이면 오류를 반환한다
>예외|조회 권한이 없으면 오류를 반환한다
조회 권한이 없으면 오류를 반환한다(403)|필요한 권한(submission:read)을 응답에 포함한다|
>예외|담당하지 않는 차수의 과제는 없는 과제와 동일하게 찾을 수 없다
없는 과제는 찾을 수 없다(404)||
다른 사용자가 담당하는 차수의 과제는 찾을 수 없다(404)||
그 차수를 수강하는 학습자가 조회하면 과제를 찾을 수 없다(404)|결정 21|

#UC-M10 과제 채점, 반려|POST /assignments/{assignmentId}/submissions/{submissionId}/grade|Submission
=제출물을 채점한다
>정상|점수와 피드백으로 채점한다
제출물이 채점 완료 상태가 되고 점수, 피드백, 채점 일시, 채점자가 저장된다|상태가 누락된 경우 채점 완료로 처리한다|
제출물 ID, 상태, 점수, 채점 일시를 응답에 포함한다||
0점과 만점으로 채점할 수 있다|경계|
피드백이 누락된 경우 피드백 없이 채점된다||
>정상|제출물을 반려한다
제출물이 반려 상태가 되고 점수, 피드백, 채점 일시, 채점자가 저장된다||
>정상|채점하거나 반려하면 수료 조건을 재검사한다
채점이 저장된 뒤 그 수강 건의 수료 조건을 재검사한다|채점 완료일 때의 재검사는 결정 17|
>대안|같은 요청을 반복하면 값을 덮어쓴다
이미 채점된 제출물을 다시 채점하면 점수, 피드백, 상태가 요청한 값으로 변경된다|채점 완료에서 반려로, 반려에서 채점 완료로. 이력을 남기지 않는다|
=입력이 올바르지 않으면 오류를 반환한다
>예외|점수가 누락되었거나 범위를 벗어나면 오류를 반환한다
점수가 누락된 경우 오류를 반환한다(400)||
점수가 음수이면 오류를 반환한다(400)|-1|
점수가 과제의 만점을 초과하면 오류를 반환한다(400)|만점 + 1. 사유 코드는 결정 10|
>예외|피드백이 2,000자를 초과하면 오류를 반환한다
피드백이 2,000자를 초과하면 오류를 반환한다(400)|2,001자|
>예외|상태가 채점 완료나 반려가 아니면 오류를 반환한다
상태가 제출이면 오류를 반환한다(400)|결정 17|
=권한이 없거나 범위 밖이면 오류를 반환한다
>예외|채점 권한이 없으면 오류를 반환한다
채점 권한이 없으면 오류를 반환한다(403)|필요한 권한(submission:grade)을 응답에 포함한다. 운영자, 과정 총괄 관리자, 학습자의 기본 역할에는 이 권한이 없다|
>예외|강사로 지정되지 않은 차수의 제출물은 없는 제출물과 동일하게 찾을 수 없다
없는 과제나 없는 제출물은 찾을 수 없다(404)||
다른 강사가 담당하는 차수의 제출물은 찾을 수 없다(404)||
운영자로만 지정된 차수의 제출물은 찾을 수 없다(404)|채점 권한이 있는 사용자가 운영자 자리에만 지정된 경우|
경로의 과제에 속하지 않는 제출물은 찾을 수 없다(404)||

#UC-M24 현황, 성적 추출|GET /classes/{classId}/lesson-progresses/export|Lesson Progress
=차수의 진도를 파일로 내려받는다
>정상|수강 건과 차시마다 한 행으로 진도가 추출된다
승인된 수강 건마다 차시별 시청 시간과 완료 여부가 한 행씩 추출된다|대상은 결정 16|
진도 기록이 없는 차시는 시청 시간 0, 미완료로 추출된다||
첨부 파일로 내려받도록 응답한다|파일 이름과 형식은 결정 16|
=입력이 올바르지 않으면 오류를 반환한다
>예외|지원하지 않는 형식이면 오류를 반환한다
지원하지 않는 형식이면 오류를 반환한다(400)|결정 16|
>예외|추출 건수가 상한을 초과하면 오류를 반환한다
추출할 행이 50,000건을 초과하면 오류를 반환한다(400)|결정 16|
=권한이 없거나 범위 밖이면 오류를 반환한다
>예외|추출 권한이 없으면 오류를 반환한다
추출 권한이 없으면 오류를 반환한다(403)|필요한 권한(progress:export)을 응답에 포함한다. 학습자의 기본 역할에는 이 권한이 없다|
>예외|담당하지 않는 차수는 없는 차수와 동일하게 찾을 수 없다
없는 차수는 찾을 수 없다(404)||
다른 사용자가 담당하는 차수는 찾을 수 없다(404)||

#UC-M24 현황, 성적 추출|GET /assignments/{assignmentId}/submissions/export|Submission
=과제의 제출물과 점수를 파일로 내려받는다
>정상|과제의 제출물이 한 행씩 추출된다
제출물 ID, 수강 건 ID, 제출자 이름, 상태, 점수, 회차, 제출 일시, 채점 일시, 파일 이름이 추출된다|열은 결정 16|
>대안|제출 목록과 같은 조건으로 추출한다
선택한 상태와 검색어에 일치하는 제출물만 추출된다|페이지는 적용하지 않는다|
=입력이 올바르지 않으면 오류를 반환한다
>예외|지원하지 않는 형식이면 오류를 반환한다
지원하지 않는 형식이면 오류를 반환한다(400)|결정 16|
=권한이 없거나 범위 밖이면 오류를 반환한다
>예외|추출 권한이 없으면 오류를 반환한다
추출 권한이 없으면 오류를 반환한다(403)|필요한 권한(submission:export)을 응답에 포함한다. 학습자의 기본 역할에는 이 권한이 없다|
>예외|담당하지 않는 차수의 과제는 없는 과제와 동일하게 찾을 수 없다
없는 과제는 찾을 수 없다(404)||
다른 사용자가 담당하는 차수의 과제는 찾을 수 없다(404)||
```

### 9.2 API가 없는 기능(다른 모듈이 사용한다)

유스케이스와 API에 대응하지 않아 9.1의 형식에 넣지 않았다. 모두 SQL이 거르는 것이라 매퍼 테스트의 대상이다.

- 수료 조건의 과제 값(7.1 ②)
  - 차수의 필수 과제 수를 센다. 필수가 아닌 과제와 다른 차수의 과제는 제외된다.
  - 수강 건이 제출한 필수 과제 수를 센다. 제출 상태와 채점 완료 상태는 포함하고 반려 상태는 제외한다. 필수가 아닌 과제의 제출과 다른 수강 건의 제출은 제외된다.
- 진도
  - 수강 건의 완료한 차시 수를 센다. 완료되지 않은 진도 기록은 제외된다.
  - 차시에 진도 기록이 있는지 확인한다. 첫 저장만 한 기록도 포함하고 다른 차시의 기록은 포함하지 않는다(3장 ⑩, ⑪이 사용한다).
  - 진도율을 저장하면 수강 건의 진도율과 수정 일시만 변경된다.
- 과제 복제(3장 ③)
  - 과정의 과제가 차수의 과제로 복제된다(제목, 설명, 만점, 수료 필수 여부). 마감 일시는 차수 종료일의 23:59:59이다. 복제한 건수를 반환한다. 주체와 시간대는 10절 23번이다.

### 9.3 테스트 묶음별 배치(제안)

| 묶음 | 클래스(제안) | 확인하는 것 |
|---|---|---|
| Service | `LessonProgressServiceTest`, `AssignmentServiceTest`, `SubmissionServiceTest` | 9.1의 정상, 대안, 예외 흐름 대부분. `@SpringJUnitConfig({ServiceTestConfig.class, 대상 Service, 그 AccessChecker})`, 매퍼와 다른 모듈의 Service는 `@MockitoBean`, 접근 판단 클래스는 실제 클래스. 유스케이스마다 `@Nested`와 `@DisplayName`. 현재 사용자는 `SecurityContextHolder`에 넣고 끝난 뒤에 제거한다(NEW `classes/service/ClassServiceTest`, `notice/service/NoticeServiceTest`의 모양) |
| 매퍼 | `LessonProgressMapperTest`, `AssignmentMapperTest`, `SubmissionMapperTest`(`@MybatisTest`) | 9.2 전부. 제출 목록의 조건(상태, 이름), 정렬, 페이지, 건수. 과제 목록의 순서, 제출 건수, 그 수강 건의 제출물 조인. 이력의 순서. 진도 행의 유일성(같은 수강 건과 차시로 두 번 넣어도 한 건). 시청 맵(`byte[]`)의 저장과 조회. 매퍼마다 모든 필드를 확인하는 테스트 하나 |
| 순수 단위 | `WatchTimeCalculatorTest` | 4.1의 8~10번. 5초, 30초, 인정 범위, 90%의 경계와 시청 맵의 중복 구간 |
| E2E | `LessonProgressE2ETest`, `AssignmentE2ETest`, `SubmissionE2ETest`(모듈의 최상위 패키지) | 주 정상 시나리오만. 학습자가 진도를 저장하고 차시별 진도를 조회한다. 운영자가 과제를 등록, 수정하고 학습자가 과제 목록을 조회한다. 학습자가 제출하고 강사가 반려하고 학습자가 재제출한 뒤 이력을 조회한다. 테스트마다 다른 H2 DB 이름을 준다 |
| 공통 동작 | `common.web`의 테스트(테스트용 API) | multipart 요청의 오류 응답(크기 초과, 파일 필드의 형식). 10절 14번 |
| 오류 응답, API 문서 | 공지의 `NoticeErrorResponseTest`, `NoticeApiDocsTest`와 같은 모양 | 고유 오류의 응답 형식, API 문서 |

테스트하지 않는 것(CLAUDE.md "테스트"): 애너테이션이 붙어 있는지, URL 파라미터의 바인딩, 요청 DTO의 기본값(페이지의 기본값, `required`의 기본값), 트랜잭션의 롤백.

5초와 30초의 경계는 Service 테스트에서 확인하지 않는다. Service가 현재 시각을 직접 읽으므로 직전 저장 시각을 "10초 전"처럼 여유 있게 준 경우만 확인하고, 경계는 계산을 분리한 순수 단위 테스트로 확인한다(8.7의 14번).

## 10. 결정이 필요한 것

CLAUDE.md의 규칙, 명세, 공지 모듈의 선례만으로 정해지지 않은 것이다. 번호는 앞의 절에서 참조한 번호와 같다. "제안"은 이 문서의 의견이고 정해진 것이 아니다.

| 어디에서 정하는가 | 번호 |
|---|---|
| 다른 모듈, 공통 코드와 함께 정한다 | 2, 4, 5, 7, 8, 10, 13, 14, 16, 22, 23, 24 |
| 설계 문서(API 정의서)의 수정이 따를 수 있다 | 1, 3, 6, 9, 10, 11, 12, 15, 16, 17, 20, 21 |
| 이 범위 안에서 정하면 된다 | 18, 19 |

**1. 담당 자리의 API별 기준과 전체 범위 역할 보유자**

- 정할 것: (1) 6.3의 표(과제의 등록, 수정, 삭제는 운영자 자리, 채점은 강사 자리, 조회와 추출은 운영자 또는 강사 자리)를 기준으로 삼을 것인가. (2) "담당"만 적힌 API(5장 ①~③, ⑰)에서 `COURSE_MANAGER`를 함께 가진 사용자가 지정되지 않은 차수를 다룰 수 있는가.
- 근거: 자리를 API별로 적은 표가 명세에 없다. (1)은 API 1542, 1597~1598과 권한의 배정에서 유도했다. UC-M09(제출 목록)의 행위자는 강사인데 운영자의 기본 역할에도 `submission:read`가 있다(API 1597). (2)는 과제에 대해서는 API 1602("두 역할을 함께 가지면 모든 차수를 개설하고 운영한다")가 뒷받침한다. 채점은 API 1542가 "강사로 지정된 차수에만 허용한다"고 적었고 SYS 315의 범위도 "담당"뿐이다.
- 선택지: (가) 모든 "담당" API의 판단에 전체를 넣는다(6.2의 표). `COURSE_MANAGER`와 `COURSE_INSTRUCTOR`를 함께 가진 사용자는 모든 차수의 제출물을 채점한다. (나) 채점만 강사로 지정된 차수로 한정한다.
- 제안: (가). 두 단계가 독립이라는 원칙(API 1540)에 맞고 공지의 `NoticeAccessChecker`가 같은 모양이다. 채점은 확인이 필요하다.
- 함께 알아 둘 것: `classService.isOperator`, `isInstructor`에는 `class:read`가 필요하다(6.1).

**2. 차시 진도를 둘 모듈**

- 선택지: (가) `classes`. 수강 건과 차시를 같은 모듈의 매퍼로 읽고 쓴다. 차시 수정, 삭제의 진도 기록 확인과 수강 응답의 완료 차시 수도 같은 모듈 안의 일이 된다. (나) `learning`(v2의 위치). 수강 쪽에 진도율을 저장하는 공개 메서드가 필요한데 `enrollment` 리소스에는 그에 맞는 권한이 없다(API 1571).
- 제안: (가). 근거는 8.1에 적었다. 차수 쪽의 도시에도 같은 것을 결정 사항으로 적어 두었다.

**3. 차시별 진도 조회(4장 ①)의 수강 상태 조건**

- 근거: UC-L01은 사전 상태가 "수강 중인 수강 건"이고 수강 중이 아닌 경우를 대안 흐름에 적었다(UC 399, 401). API ①에는 고유 오류가 없고(API 910~914) v2는 수강 상태를 확인하지 않는다.
- 선택지: (가) 확인하지 않는다. 수료했거나 만료, 취소된 수강 건의 진도도 본인은 조회한다. (나) `ENROLLED`가 아니면 `ENROLLMENT_NOT_ENROLLED`를 반환한다. 수료한 학습자가 자신의 진도를 조회할 수 없게 된다. (다) `ENROLLED`, `COMPLETED`만 허용한다(③의 기준과 같다. API 947).
- 제안: (가). API 정의서를 따른다. 9.1의 UC-L01은 (가)로 적었다.

**4. 수료 재검사의 호출 방식**

- 정할 것: 차시 완료, 제출, 재제출, 채점 뒤에 수료 판정(7.1)을 실행하는 방법.
- 근거: 7.1은 시스템 처리이다. 사용자 권한을 검사하지 않고 `SYSTEM` 주체로 실행하며 시작한 사용자는 `actor`로만 남긴다(API 1761). NEW에는 시스템 주체로 실행하는 수단과 이벤트를 발행하는 코드가 없다. CLAUDE.md는 Service의 모든 공개 메서드에 `@RequirePermission`을 요구하고, `UserContextUtil.getCurrentUser()`는 인증 정보가 없으면 401을 던진다(NEW `security/UserContextUtil` 22~28).
- 선택지: (가) 수료 판정 Service의 공개 메서드를 직접 호출한다(v2). 채점하는 강사의 권한으로 실행되므로, 그 메서드와 그 메서드가 호출하는 다른 모듈의 판단 메서드(설문 조건 등)에는 강사가 가진 권한만 선언할 수 있다. 강사의 기본 역할에는 `survey:read`가 없다(API 1598). (나) 이벤트를 발행하고 수료 판정 쪽이 같은 트랜잭션에서 처리한다. 이 범위는 수료 판정에 의존하지 않는다. 이벤트 클래스를 둘 곳, 시스템 주체로 실행하는 수단, Service가 주입받는 것의 규칙에 없는 대상(`ApplicationEventPublisher`)이 필요하다.
- 이 범위에 미치는 영향: Service 테스트가 "재검사한다"를 확인하는 방법이 달라진다. (가)는 `@MockitoBean`으로 대체한 Service의 호출을, (나)는 발행된 이벤트를 확인한다.
- 전체 구조에서 정한다. `ORCHESTRATION.md`의 잠정 방향은 (나)이다.

**5. 순환 의존의 해소**

7절 (c)의 네 가지를 각각 정한다.

- 과제 복제(차수 개설이 학습에 시킨다): 23번.
- 수료 조건의 과제 값(수료 판정이 학습에 묻는다): (가) 학습의 Service에 판단 메서드를 둔다(예: 그 수강 건이 그 차수의 필수 과제를 모두 제출했는가). 권한 선언은 4번과 함께 정한다. (나) 수료 판정의 SQL이 `ASSIGNMENT`, `SUBMISSION`을 직접 읽는다. "판단에 쓰는 값은 그 모듈의 Service에 묻는다"(CLAUDE.md)와 다르다.
- 진도 기록의 유무(차시 수정, 삭제가 진도에 묻는다): 진도를 `classes`에 두면 같은 모듈의 매퍼로 확인한다(2번).
- 수강 응답의 건수(`completedLessons`, `totalLessons`, `assignmentDone`, `assignmentTotal`. API 804~805): 표시용 값이다. (가) 수강의 조회 SQL이 서브쿼리로 읽는다. 목록(3장 ⑬, ⑯)에서 수강 건마다 Service를 호출하지 않는다. "제출한 과제"의 정의(`SUBMITTED`, `GRADED`를 세고 `REJECTED`는 제외)가 수강 쪽 SQL과 학습 쪽 SQL 두 곳에 적힌다. (나) 학습의 Service에 건수를 묻는다. 제안: (가).

**6. 응답 DTO의 이름과 필드**

- (1) 일부 필드만 응답하는 API의 DTO 이름. 5장 ①(`assignmentId`), 4장 ④(`submissionId`, `status`, `submittedAt`), 5장 ⑰(`submissionId`, `status`, `score`, `gradedAt`), 4장 ②(`lastPositionSec`, `watchedSec`, `completed`, `progressRate`)이다. 명세에 이름이 없고 "응답 DTO는 엔티티당 `{Entity}Response` 하나"(API 17)와 맞지 않는다. v2의 이름은 `AssignmentCreatedResponse`, `SubmissionCreatedResponse`, `SubmissionGradedResponse`, `LessonProgressSavedResponse`이다. 선택지: (가) v2의 이름을 쓰고 규칙에 예외를 적는다. (나) `{Entity}Response`를 반환하고 정의서의 응답을 그에 맞춘다(공지의 작성은 `NoticeResponse`를 반환한다). 식별자의 이름이 달라진다(`assignmentId`와 `id`). 차수 쪽에도 같은 문제가 있다.
- (2) `SubmissionResponse`의 필드가 ⑤(11개)와 ⑯(8개)에서 다르다. ⑯에는 `enrollmentId`, `userName`이 있고 `assignmentId`, `content`, `fileUrl`, `fileName`, `feedback`이 없다. 선택지: (가) 한 클래스에 합치고 API마다 채우지 않는 필드는 null로 둔다. null인 필드도 응답에 포함된다(NEW의 `application.yml`에 null을 생략하는 설정이 없다). v2는 13개 필드를 두 API에서 모두 채운다. (나) 목록용 DTO를 따로 둔다. "엔티티당 하나"와 다르다. (다) 정의서를 수정해 두 응답의 필드를 같게 한다.
- (3) `AssignmentResponse.description`. ③의 필드 목록에 없다(API 944). 과제의 단건 조회 API가 없어서 학습자가 과제의 설명을 읽거나 운영자가 수정 화면을 채울 방법이 목록뿐이다. v2는 포함한다. 제안: 포함하고 정의서에 추가한다.
- (4) 식별자의 이름은 명세대로 `AssignmentResponse.id`, `SubmissionResponse.submissionId`로 둔다. 서로 다르다는 점만 적어 둔다.

**7. `ENROLLMENT_NOT_ENROLLED`의 생성, 오류 코드 enum, 메시지 파일**

- `ENROLLMENT_NOT_ENROLLED`(API 84)는 수강 영역의 코드인데 반환하는 곳은 진도 저장, 제출, 재제출과 시험 쪽이다. CLAUDE.md는 응답을 묻는 쪽의 본문이 던지고 오류 코드는 `{Entity}Exceptions`만 안다고 적었다.
- 선택지: (가) 수강 쪽의 `{Entity}Exceptions`에 생성 메서드를 두고 이 범위의 Service가 호출한다. 다른 모듈의 `common`을 참조한다. (나) 이 범위의 `SubmissionExceptions`에 생성 메서드를 두고 수강 쪽의 오류 코드 enum을 참조한다. 같은 예외를 생성하는 코드가 진도, 제출, 시험 쪽에 각각 있게 된다. (다) 수강 쪽 Service에 수강 중이 아니면 예외를 던지는 메서드를 둔다(v2의 `myActiveEnrollment`). 판단 메서드는 boolean만 반환한다는 규칙과 다르다.
- 제안: (가). 코드와 메시지가 한 곳에 있다.
- 이 범위의 오류 코드 enum은 `AssignmentErrorCode`(`ASSIGNMENT_DUE_DATE_PASSED`, `ASSIGNMENT_ALREADY_SUBMITTED`)이다. 접두어는 enum의 이름에서 정해진다(NEW `common/error/ErrorCode`의 주석). 모듈이 `learning`이면 한 모듈에 enum이 둘(`AssignmentErrorCode`와 시험 쪽의 enum)이 되므로 CLAUDE.md의 "모듈마다 enum을 둔다"를 "접두어마다"로 읽어야 한다.
- 메시지는 `messages/assignment.properties`, `assignment_en.properties`에 두고 `application.yml`의 `spring.messages.basename`에 추가한다. yml은 여러 모듈이 함께 수정하는 파일이다.
- 세 코드의 `details`는 명세에 `-`이다(API 84~86). 공지의 `invalidState`는 `details`가 `-`인 코드에도 대상의 ID를 담는다(NEW `notice/common/NoticeExceptions`). 같은 방식으로 `assignmentId`, `enrollmentId`를 담을지 정한다.

**8. 404의 `details`**

- 근거: "찾으려던 대상의 ID"를 담는다(API 97). 경로에 ID가 둘인 API(4장 ②, ⑤, ⑥, ⑦, 5장 ⑰)와 본문에 ID가 있는 API(④의 `enrollmentId`)에서 어느 ID를 담을지는 적혀 있지 않다. v2에는 `details`가 없다.
- 선택지: (가) 확인에 실패한 대상의 ID 하나(6.2의 표). 어느 대상에서 실패했는지는 `details`의 이름으로 알 수 있지만, 그 대상이 없는 경우와 범위 밖인 경우는 구분되지 않는다. (나) 경로의 마지막 ID로 통일한다. (다) 경로의 ID를 모두 담는다.
- 제안: (가).
- 전체 범위 역할 보유자가 없는 차수에 과제를 등록하는 경우에도 404(`classId`)가 되려면 차수의 존재를 확인할 수 있어야 한다(22번).

**9. 과제의 마감 일시 검증**

- (1) 등록의 "현재 이후"(API 1174)를 검증하는 자리와 사유 코드. `@Future`를 붙이면 요청 객체의 검증 단계에서 확인되지만 사유 코드가 `COMMON_FUTURE`가 되고, 이 코드는 공통 enum과 메시지, 명세의 사유 코드 표(API 101~110)에 없다. 본문에서 확인하면(v2) 접근 판단 뒤에 실행되고 사유 코드를 직접 지정해야 하는데 표에 맞는 코드가 없다.
- (2) 수정에도 "현재 이후"를 적용하는가. 명세는 "①과 같은 필드"(API 1184)이고 v2는 적용하지 않는다. 적용하면 마감이 지난 과제는 마감을 다시 미래로 지정해야 제목이나 설명을 수정할 수 있다. 제안: 적용하지 않는다.
- (3) 제출물이 있는 과제의 마감을 앞당긴 경우의 오류. 명세는 "연장만"(API 1184)이라고 적었고 고유 오류에는 만점 변경만 있다(API 1190). v2는 검증 오류(필드 `dueAt`)이다. 선택지: (가) `COMMON_INVALID_STATE`. 만점 변경과 같은 종류의 규칙(저장된 상태에 따른 규칙)이다. (나) `COMMON_VALIDATION_FAILED`(필드 `dueAt`). 제안: (가)로 하고 정의서의 고유 오류에 추가한다.
- `COMMON_INVALID_STATE`의 메시지는 "허용되지 않는 상태 전이입니다." 하나이다(NEW `messages/common.properties` 3). 만점 변경, 마감 단축, 제출물이 있는 과제의 삭제에 같은 문장이 반환된다. 무엇 때문인지는 `details`로만 구분할 수 있다.

**10. 본문에서 반환하는 검증 오류의 필드와 사유 코드**

요청 객체의 애너테이션으로 검증할 수 없어 본문에서 확인하는 것이다. 사유 코드는 명세의 표(API 101~110)에 있는 것만 그대로 쓸 수 있고, 새 코드는 정의서, 공통 enum, 메시지 두 파일을 함께 수정해야 한다.

| 경우 | 필드(제안) | 사유 코드의 선택지 |
|---|---|---|
| 내용과 파일이 모두 없음(④, ⑥) | `content`(v2와 같다) | `COMMON_REQUIRED`("필수 값입니다.") |
| 재생 위치가 차시 길이를 초과(②) | `positionSec` | `COMMON_MAX`. 메시지의 `{value}`에 차시 길이를 넣는다 |
| 점수가 만점을 초과(⑰) | `score` | `COMMON_MAX`. `{value}`에 과제의 만점을 넣는다 |
| 허용하지 않는 확장자, MIME(④, ⑥) | `file` | 맞는 코드가 없다. `COMMON_TYPE_MISMATCH`("형식이 올바르지 않습니다.") 또는 새 코드 |
| 파일 크기 초과(④, ⑥) | `file` | 맞는 코드가 없다. `COMMON_MAX`의 메시지("{value} 이하여야 합니다.")에 단위를 넣거나 새 코드를 둔다 |
| 채점의 상태가 `SUBMITTED`(⑰) | `status` | 17번 |
| 지원하지 않는 형식, 추출 상한 초과(㉛, ㉜) | `format`(v2는 상한 초과도 `format`이다) | 16번 |
| 마감 일시가 현재 이후가 아님(5장 ①) | `dueAt` | 9번 |

- `errors[].value`는 요청한 값이다(API 70). NEW는 숫자와 불리언이 아닌 값을 `String.valueOf`로 변환하고 100자를 초과하면 자른다(NEW `common/error/ErrorMessages` 84~96). 파일 필드에 `MultipartFile` 객체를 그대로 넘기면 클래스 이름이 응답에 포함되므로 파일 이름을 넘기거나 null로 둔다.
- 시험 쪽에도 본문 검증의 사유 코드가 필요하다. 공통 코드를 추가할지는 함께 정한다.

**11. `playbackRate`의 하한 검증**

- 근거: 0.5 미만은 범위 오류이다(API 921, 931). `@DecimalMin("0.5")`를 붙이면 사유 코드가 `COMMON_DECIMAL_MIN`이 되는데 공통 enum과 메시지에 없어 Bean Validation의 기본 문장이 반환된다(NEW `common/web/GlobalExceptionHandler` 136~143). 명세의 사유 코드 표에도 없다.
- 선택지: (가) 공통에 `COMMON_DECIMAL_MIN`을 추가한다(enum, 메시지 두 파일, 정의서의 표). (나) 본문에서 확인하고 `COMMON_MIN`으로 반환한다(`{value}`에 0.5). 요청 객체의 검증이 아니라 접근 판단 뒤에 실행된다. (다) `GlobalExceptionHandler`가 `DecimalMin`을 `COMMON_MIN`으로 변환한다.
- 상한(2.0)은 검증하지 않는다. 초과하면 2.0으로 계산한다(API 921).

**12. `required`의 기본값과 `maxScore`**

- `required`는 선택이고 기본값이 true이다(API 1176). CLAUDE.md는 생략할 수 있는 불리언을 `boolean`으로 두어 누락된 경우 false가 되게 한다. 선택지: (가) `private boolean required = true;`. 요청 DTO에 `@AllArgsConstructor`가 없으므로 초기값이 유지된다. (나) `Boolean`으로 두고 Service가 null을 true로 변환한다(v2). 제안: (가).
- 수정(PUT)에서 누락된 경우. CLAUDE.md와 공지의 구현은 기본값으로 저장한다(공지의 `pinned`). 정의서의 원칙은 "수정 가능한 모든 필드를 요청 본문에 담아야 하고 하나라도 누락되면 400"(API 19)이라 서로 다르다. 공지와 같게 하면 PUT에서 `required`가 누락된 경우 true로 저장된다.
- `maxScore`는 "(필수) … (기본 100)"으로 적혀 있다(API 1175). 필수이면 기본값이 쓰일 일이 없다. v2는 필수로 검증한다. DB 컬럼의 기본값은 100이다(NEW-스키마 316). 선택지: (가) 필수로 둔다. (나) 선택으로 변경하고 누락된 경우 100으로 저장한다(정의서 수정). 제안: (가).

**13. 파일 저장 클래스의 형태와 검사**

- 형태: 8.7의 2번(static 클래스에 시작할 때 폴더를 넣는 방식, 또는 빈).
- 위치: 과제 제출만 쓴다면 `learning` 안에 둔다. 가져오기 API(3장 ㉑ 등)와 함께 쓸 부분(크기와 확장자의 검사)이 있으면 `common`의 하위 패키지를 정해야 한다(`common` 바로 아래에는 클래스를 두지 않는다).
- 허용 확장자: 명세는 "예시: pdf, docx, hwp, zip, png, jpg"(API 957)이고 v2는 `hwpx`, `jpeg`, `txt`를 더한 9개이다. 목록을 확정해야 하고 설정값(`application.yml`)으로 둘지도 정한다.
- MIME 검사: 명세는 요구하고(API 123) v2에는 없다. 요청의 `Content-Type`은 호출자가 정하는 값이고 `hwp`처럼 브라우저마다 다른 값이 오는 형식이 있다. 선택지: (가) 확장자와 `Content-Type`의 대응만 확인한다. (나) 파일의 앞부분(시그니처)을 확인한다. (다) 검사하지 않고 정의서에서 뺀다.
- 파일 이름: `FILE_NAME`은 255자이다(NEW-스키마 332). v2는 초과하면 뒤의 255자만 남긴다. 검증 오류로 할 수도 있다.
- 롤백된 경우에 남는 파일: 파일을 저장한 뒤 DB 저장이나 수료 재검사가 실패하면 파일만 남는다. 선택지: (가) DB 저장을 먼저 하고 파일 저장을 마지막에 한다. 파일 저장이 실패하면 롤백되고, 커밋이 실패하는 경우에만 파일이 남는다. (나) 그대로 두고 정리는 범위 밖으로 한다(v2).
- 이전 파일의 삭제: 채점 전의 재제출은 "삭제할 수 있다"(API 995). 제안: 삭제하지 않는다(v2와 같다). 삭제한다면 커밋된 뒤에 해야 한다.

**14. multipart 요청의 처리(공통 모듈)**

- NEW의 `GlobalExceptionHandler`에 `MaxUploadSizeExceededException`, `MissingServletRequestPartException`의 처리가 없다. 지금은 크기를 초과한 요청이 500이 된다. 400(`COMMON_VALIDATION_FAILED`, 필드 `file`)으로 변환하는 처리를 추가해야 한다(v2는 `V2 common/GlobalExceptionHandler` 68~73, 80~83). 사유 코드는 10번과 함께 정한다.
- 폼에서 파일을 선택하지 않으면 파일 필드의 이름으로 빈 문자열이 온다. v2의 `MultipartBindingAdvice`는 이것을 파일이 없는 것으로 다룬다. 옮기지 않으면 `COMMON_TYPE_MISMATCH`가 된다. 옮길 것인지 정한다.
- 요청 객체: `MultipartFile` 필드를 가진 요청 객체를 Service가 그대로 받는다(8.7의 1번).
- 가져오기 API도 multipart이므로 차수, 개발 쪽과 함께 정한다. 오류 응답의 확인은 `common.web`의 테스트용 API로 한다(CLAUDE.md "공통 동작").

**15. 첨부 파일을 내려받는 방법**

- 근거: 명세에 내려받기 API가 없다. `fileUrl`은 "첨부 파일 경로"(ENT 370)라고만 정의되어 있다. v2는 서버 안의 상대 경로(`submissions/{UUIDv7}.pdf`)를 그대로 응답하고 그 파일을 여는 API나 리소스 매핑이 없다(4.8). 강사가 채점하려면 파일을 열 수 있어야 한다.
- 선택지: (가) v2와 같게 경로만 저장하고 응답한다. 내려받기는 범위 밖으로 남긴다. (나) 내려받기 API를 정의서에 추가한다(권한은 `submission:read`, 접근 판단은 ⑤와 같다. 이력의 파일은 회차를 지정한다). `fileUrl`에는 그 API의 경로를 담는다. (다) 업로드 폴더를 정적 리소스로 연다. 접근 판단이 적용되지 않으므로 권하지 않는다.
- 제안: 이식은 (가)로 하고 (나)를 후속 작업으로 남긴다.

**16. 추출(5장 ㉛, ㉜)**

같은 종류의 API가 여러 모듈에 있으므로(3장 ⑳, ㉚, 2장, 시험, 설문) 공통으로 정한다.

- 형식: 명세의 기본값은 `xlsx`이다(API 134). v2는 csv만 지원하고 NEW의 `build.gradle`에 xlsx 라이브러리가 없다. 선택지: (가) 라이브러리를 추가해 둘 다 지원한다. (나) csv만 구현하고 `xlsx`에는 400을 반환한다(v2). 기본값이 명세와 달라지므로 정의서를 수정한다.
- 상한: "예: 50,000건"(API 141). 값과 확인하는 방법(조회하기 전에 건수를 세거나, v2처럼 모두 조회한 뒤 확인한다)을 정한다. ㉛은 수강 건과 차시의 조합마다 한 행이라 행이 빨리 늘어난다(수강생 500명, 차시 100개이면 50,000행이다).
- 지원하지 않는 형식과 상한 초과의 필드, 사유 코드.
- 감사 로그: "대량 추출은 감사 로그를 남긴다"(API 144). NEW의 스키마에 감사 로그 테이블이 없고 "대량"의 기준도 없다. v2는 남기지 않는다.
- Service의 반환 형태(8.7의 10번)와 공통 도우미의 위치, 이름(v2는 `common/CsvFiles`).
- 열과 헤더: 명세에 없다. v2의 열은 4.9에 적었다. `isCompleted`는 `completed`로 변경한다. 헤더를 영문 필드 이름으로 둘지 한글로 둘지, 일시를 UTC로 적을지 요청의 시간대(`X-Time-Zone`)로 적을지 정한다.
- ㉛의 대상과 필터: v2는 승인된 적이 있는 수강 건(`approved_at IS NOT NULL`. 승인된 뒤 취소되었거나 만료된 수강 건 포함)을 추출하고 필터를 받지 않는다. 명세는 "해당 목록 API와 같은 필터"(API 135)인데 ㉛에 대응하는 목록 API가 분명하지 않다(가까운 것은 3장 ⑯ 차수 수강 목록이다).
- 수식으로 해석되는 값(`=`, `+`, `-`, `@`로 시작하는 이름, 차시 제목, 파일 이름)의 처리. v2는 하지 않는다.

**17. 채점(5장 ⑰)**

- `status`의 타입(8.7의 7번): (가) `SubmissionStatus`로 받고 `SUBMITTED`를 본문에서 확인한다. 사유 코드가 필요한데 표에 맞는 코드가 없다. (나) 채점 전용 enum(`GRADED`, `REJECTED`)으로 받는다. 그 밖의 값은 요청을 읽는 단계의 형식 오류(`COMMON_TYPE_MISMATCH`)가 된다. 제안: (나). enum의 이름을 정해야 한다.
- 채점 완료일 때의 재검사: API 1360은 반려에만 재검사를 적었고 7.1(API 1765)은 "채점, 반려 직후"이다. 반려했던 제출물을 채점 완료로 다시 저장하면 과제 조건이 충족으로 변경되므로 두 경우 모두 재검사해야 한다(v2와 같다). 제안: 두 경우 모두 재검사한다.
- 알림: 채점 완료 알림과 재제출 안내 알림(API 1359~1360)은 v2가 구현하지 않았다. NEW에도 알림이나 이벤트의 코드가 없다. CLAUDE.md는 "이벤트 발송은 자리만 표시해 두었다"고 적었으나 NEW의 `src/main`을 검색해도 그 표시가 없다. 제안: 구현하지 않고 주석으로 자리만 표시한다.
- 반려에도 `score`가 필수이다(API 1344. v2도 같다). 의도한 것인지 확인이 필요하다.
- 수료한 수강 건의 제출물을 반려해도 수료는 유지된다(7.1은 `ENROLLED` 수강 건만 다룬다). 명세대로이다.
- 마감 전에도 채점할 수 있다(제약이 없다).

**18. 진도 저장의 잠금과 첫 저장**

- 근거: 명세는 "행을 잠그고(upsert)"(API 935)이다. v2는 `SELECT ... FOR UPDATE` 뒤에 행이 없으면 INSERT하므로 첫 저장이 겹치면 한쪽이 유일 제약 위반(400)이 된다.
- 선택지: (가) `INSERT ... ON CONFLICT (ENROLLMENT_ID, LESSON_ID) DO NOTHING`으로 행을 먼저 확보하고(변경된 행이 1이면 첫 저장이다) `SELECT ... FOR UPDATE`로 읽어 계산한 뒤 `UPDATE`한다. (나) v2와 같게 하고 겹친 첫 저장의 400을 그대로 둔다. (다) 잠그지 않고 `UPDATE ... WHERE LAST_HEARTBEAT_AT = #{조회한 값}`으로 확인해, 변경된 행이 0이면 저장하지 않고 현재 값을 응답한다.
- 제안: (가). `ON CONFLICT DO NOTHING`은 공지의 `insertRead`가 이미 쓴다. `FOR UPDATE`는 NEW에 선례가 없지만 7.4(수강 신청의 `CLASS` 행 잠금)에도 필요하다.
- 첫 저장에서 `WATCHED_MAP`은 `NOT NULL`이고 기본값이 없으므로(NEW-스키마 299) 빈 배열을 넣는다.
- 5초 미만의 호출은 위치도 저장하지 않는다(v2). 명세의 "저장하지 않고 현재 값을 그대로 응답"(API 936)과 같다.
- 경과 시간은 초의 소수까지 계산한다(v2는 밀리초를 1000.0으로 나눈다). `LAST_HEARTBEAT_AT`은 밀리초까지 저장된다(`TIMESTAMP(3)`, NEW-스키마 300).
- 시청 맵의 상한(32,768초)을 그대로 둘 것인가. 길이가 36,409초 이상인 차시는 완료할 수 없다(4.1). 차시 길이의 상한은 명세에 없다(`durationSec`는 1 이상. API 747).
- 시각에 의존하는 계산의 테스트: 8.7의 14번.

**19. 제출물 저장의 동시성**

- 최초 제출이 겹친 경우: (가) `INSERT ... ON CONFLICT (ASSIGNMENT_ID, ENROLLMENT_ID) DO NOTHING`의 변경된 행이 0이면 `ASSIGNMENT_ALREADY_SUBMITTED`를 반환한다. (나) 조회한 뒤 INSERT하고, 겹친 경우는 유일 제약 위반의 400(`COMMON_CONSTRAINT_VIOLATION`)으로 둔다. 제안: 먼저 조회해 대부분을 확인하고(파일을 저장하기 전에 확인할 수 있다) INSERT는 (가)로 한다.
- 재제출과 채점이 겹친 경우: (가) 저장할 때 조회한 값과 비교한다. 재제출은 `STATUS`, `VERSION_NO`, `SUBMITTED_AT`을, 채점은 `VERSION_NO`, `SUBMITTED_AT`을 비교하고 변경된 행이 0이면 `COMMON_INVALID_STATE`를 반환한다. 채점은 상태를 비교하지 않아야 같은 요청의 반복이 성공한다. (나) 제출물을 `SELECT ... FOR UPDATE`로 읽는다. 0행의 오류가 없고 뒤의 요청이 앞의 결과를 읽은 뒤 처리한다. 제안: (가). 공지의 방식(`update(notice, expectedStatus)`)과 같고, 비교할 컬럼이 상태 하나가 아닌 점만 다르다.
- 변경하는 컬럼만 저장한다. 재제출은 내용, 파일, 상태, 회차, 제출 일시와 채점 값의 초기화를, 채점은 점수, 피드백, 상태, 채점 일시, 채점자를 저장한다. 매퍼의 메서드를 둘로 나눌지 하나로 둘지 정한다(공지는 `update` 하나이다).
- 과제의 수정, 삭제와 최초 제출이 겹친 경우는 따로 다루지 않는 것을 제안한다. 삭제는 외래키가 막는다(늦은 쪽이 400이다). 만점 변경과 겹친 제출은 그대로 남는다.

**20. 과제 목록(4장 ③)의 `submissionCount`, `mySubmission`, 순서**

- `submissionCount`는 명세에 의미가 적혀 있지 않다. v2는 담당, 전체 범위의 호출자에게 그 과제의 전체 제출 수를, 학습자에게는 본인의 제출 여부(0 또는 1)를 응답한다. 선택지: (가) v2와 같게 한다. (나) 누구에게나 전체 제출 수를 응답한다. 학습자가 다른 수강생의 제출 현황을 알게 된다. (다) 학습자에게는 null을 응답한다.
- "학습자"의 판단: NEW는 권한이 어느 역할에서 왔는지 따지지 않는다. 제안: 전체, 운영자, 강사로 범위 안인 호출자에게는 전체 제출 수를, 수강 건으로만 범위 안인 호출자에게는 (가)의 값을 응답한다.
- `mySubmission`: "제출이 없거나 학습자가 아니면 null"(API 944). 담당자이면서 그 차수의 수강생인 호출자에게 v2는 null을 응답한다. 제안: 수강 건(`ENROLLED`, `COMPLETED`)이 있으면 채운다. 호출자 기준 필드의 원칙(API 18)과 같다.
- 반려된 제출물도 `mySubmission`에 포함한다(상태로 구분한다).
- 순서: 명세에 없다. v2는 마감 일시, ID 순이다. `ASSIGNMENT`에는 순서를 저장하는 컬럼이 없다. 제안: v2와 같게 한다.

**21. 제출 목록(5장 ⑯)의 정렬과 학습자의 호출**

- 정렬: "sort는 submittedAt"(API 1336)만 적혀 있다. 허용 조합을 `submittedAt,desc`, `submittedAt,asc`로 하고 기본 정렬을 정해야 한다. v2의 기본은 `submittedAt,desc`이다. 방향을 생략한 `sort=submittedAt`은 `SortValidator`가 asc로 변환한다(NEW `common/paging/SortValidator`의 `normalize`). 제출 일시가 같은 행의 순서는 ID로 고정한다.
- 학습자의 호출: 학습자의 기본 역할에도 `submission:read`가 있어 권한 확인을 통과한다. 선택지: (가) 404. 과제가 담당, 전체 범위가 아니다(UC 679, 공지의 `searchHistories`). (나) 빈 목록(API 1544). 그 과제가 있다는 것이 응답으로 드러난다. 제안: (가). v2는 403이다(V2-smoke 596).

**22. 본인 판단의 표현, 차수와 수강 쪽에 요청할 메서드**

- 표현은 6.5의 (가)와 (나) 가운데 정한다. 제출물의 접근 판단에는 수강 건의 소유자가, 제출과 재제출에는 수강 건의 상태와 차수가 필요하다.
- (가) 수강 쪽 Service에 묻는다. 필요한 것은 다음과 같다(이름은 제안이다). 누구에 대해 묻는지는 묻는 쪽이 넘긴다.

| 메서드 | 묻는 것 | 쓰는 곳 |
|---|---|---|
| `isOwner(enrollmentId, userId)` | 그 수강 건이 그 사용자의 것인가. 없는 수강 건이면 false | 4장 ①, ②, ④~⑦ |
| `isEnrolled(enrollmentId)` | 수강 상태가 `ENROLLED`인가 | ②, ④, ⑥ |
| `isOfClass(enrollmentId, classId)` | 그 수강 건이 그 차수의 것인가(과제, 차시의 소속 비교) | ②, ④ |
| `findLearningEnrollmentId(classId, userId)` | 그 사용자의 그 차수 수강 건 가운데 `ENROLLED`, `COMPLETED`인 가장 최근 건의 ID. 없으면 null | ③ |

- (가)의 부담: 판단마다 메서드를 두면 제출 한 번에 수강 쪽 호출이 세 번이다. 수강 건을 한 번에 읽는 메서드를 두면 "판단만 필요하면 대상을 통째로 읽지 않는다"(CLAUDE.md)와 다르고, 수강 상세(3장 ⑭)는 본인만 조회할 수 있어(SYS 265) 담당자가 제출물의 수강 건을 그 API의 메서드로 읽을 수 없다. 이 메서드들의 권한은 `enrollment:read`가 맞다. 학습자, 운영자, 강사, 과정 총괄 관리자의 기본 역할이 모두 가진다(API 1592, 1596~1598).
- (나) 조회 조건으로 판단한다. 제출물의 조회 SQL이 `ENROLLMENT`를 조인해 소유자, 상태, 차수를 함께 읽고 판단 클래스는 그 값을 비교한다. Service 사이의 호출이 없다. 판단에 쓰는 값을 조인으로 읽는 것은 CLAUDE.md의 문장과 다르지만 `PublishedNoticeMapper`가 `ENROLLMENT`, `CLASS_STAFF`를 직접 읽는 선례가 있다.
- 차수 쪽에는 `isInstructor(classId, userId)`가 필요하다. 전체 범위 역할 보유자가 없는 차수에 과제를 등록하면 외래키 위반(400 `COMMON_CONSTRAINT_VIOLATION`)이 되므로 차수의 존재를 묻는 메서드도 필요하다(공지에 같은 문제가 남아 있다. CLAUDE.md "아직 구현하지 않은 것"). `dossier-classes.md`의 8.2(2026-12-25 07:15의 내용)에는 `isInstructor`, `isStaff`와 "다른 모듈이 묻는 수강 판단"이 적혀 있다.
- 차시 진도를 `classes`에 두면 진도 쪽(4장 ①, ②, 5장 ㉛)은 같은 모듈의 매퍼와 판단 클래스를 쓰므로 이 항목은 과제와 제출에만 해당한다.

**23. 과제 복제(차수 개설)**

- 주체: 차수 개설의 트랜잭션 안에서 과정의 과제를 `ASSIGNMENT`로 복제하고 건수를 응답(`copied.assignments`)에 포함한다(API 657, 665). 선택지: (가) 차수의 Service가 학습의 Service를 호출한다. 학습이 차수를 호출하므로 순환이 된다. (나) 차수가 이벤트를 발행하고 학습이 처리한다. 건수를 응답에 담을 방법이 필요하다. (다) 차수 모듈의 매퍼가 `ASSIGNMENT`에 직접 넣는다(`INSERT ... SELECT`). 다른 모듈의 테이블에 쓰게 된다.
- 권한: 차수를 개설하는 사용자는 `class:create`를 가진 과정 총괄 관리자이고 기본 역할에 `assignment:create`가 없다(API 1596). 복제 메서드에 `@RequirePermission(AssignmentPermissions.CREATE)`를 붙이면 개설이 403이 된다. 복제는 과제 등록이 아니라 개설의 일부이므로 다른 권한의 선언이나 시스템 처리가 필요하다.
- 마감 시각의 시간대: "과제의 마감은 `endDate` 23:59:59"(API 666). v2는 `Asia/Seoul` 상수이다. NEW는 시간대를 상수로 적지 않는다. 선택지: (가) 서버의 기본 시간대(`app.default-time-zone`). (나) 요청의 시간대(`RequestContextUtil.getTimeZone()`). 차수의 날짜(`start_date`, `end_date`)와 만료 배치(`CLASS.end_date < CURRENT_DATE`, API 1769)의 기준과 같아야 하므로 차수 쪽과 함께 정한다.
- 종료일이 과거인 차수를 개설하면 복제된 과제의 마감이 이미 지난 시각이 된다. 등록의 "현재 이후"는 복제에 적용되지 않는다.

**24. Controller의 배치, 태그, 시험 쪽과 함께 정할 것**

- Controller(8.6): (가) 리소스별로 둔다(`LessonProgressController`, `AssignmentController`, `SubmissionController`). (나) 경로의 첫 마디를 따른다(4장 ①, ②는 수강의 Controller, ③과 5장 ①, ㉛은 차수의 Controller). (나)는 한 Controller가 여러 Service를 호출하고 "Controller와 Service의 메서드 이름은 같게 한다"를 지키기 어렵다(`search`가 여럿이다). 차수 쪽에도 같은 문제가 있다. 제안: (가).
- 태그: `OpenApiConfig`의 태그 상수와 이름. 공지는 "게시된 공지", "공지 관리"이다. 리소스별("차시 진도", "과제", "과제 제출")로 둘지 명세의 장(4장 과정 학습, 5장 과정 운영)에 따라 둘지 정한다.
- 시험 쪽과 맞출 것: 권한 상수 클래스를 리소스마다 둘지(`AssignmentPermissions`, `SubmissionPermissions`) 모듈에 하나 둘지, 메시지 파일의 단위, 전체와 운영자와 강사를 묻는 코드의 중복(판단 클래스마다 private 메서드), 수강 쪽에 요청하는 판단 메서드(22번), 수료 재검사의 호출(4번).
- 테스트 목록의 표 이름(9.1의 `Lesson Progress`, `Assignment`, `Submission`)과 파일 이름.

## 확인하지 못한 것, 임의로 정한 것

- 실행해 확인한 것이 없다(gradle을 실행하지 않았다). 아래는 코드를 읽은 것만으로 적었다.
  - H2(PostgreSQL 모드)에서 `SELECT ... FOR UPDATE`와 `INSERT ... ON CONFLICT (컬럼) DO NOTHING`의 동작과 변경된 행 수. 뒤의 것은 공지의 `insertRead`가 쓰고 있고, 앞의 것은 v2가 같은 H2 모드에서 썼다.
  - `BYTEA` 컬럼(`WATCHED_MAP`)을 `resultType`으로 `byte[]` 필드에 읽는 것.
  - multipart 요청 객체를 Service의 `@Valid`로 검증하는 것, springdoc이 multipart 요청 객체를 문서에 표시하는 모양, 크기를 초과한 요청에서 오류 응답이 호출자에게 전달되는지(서블릿 컨테이너가 연결을 끊을 수 있다).
  - `@Future`, `@DecimalMin`의 사유 코드가 `COMMON_FUTURE`, `COMMON_DECIMAL_MIN`이 된다는 것(NEW `common/web/GlobalExceptionHandler` 136~143을 읽고 판단했다).
- V2-smoke의 기대 상태 코드는 스크립트를 읽은 것이고 실행하지 않았다.
- 읽지 않은 것: API 2장(과정의 과제), SYS 128~247, V2의 시험 쪽 Service 본문, V2 `SurveyService`와 `DataSeeder`, V2 `README.md`의 세부, NEW 테스트의 대부분(`NoticeServiceTest` 140줄 이후, `NoticeE2ETest`, `NoticeMapperTest`, `NoticeErrorResponseTest`, `NoticeApiDocsTest`). 9.3의 테스트 구성은 CLAUDE.md의 "테스트" 절과 `ClassServiceTest`, `PublishedNoticeE2ETest`의 앞부분을 근거로 적었다.
- 다른 도시에(`dossier-classes.md`, `dossier-learning-b.md`)는 작성 중이거나 방금 끝난 상태에서 요약과 일부만 읽었다. 이 문서의 제안(진도를 `classes`에 둔다, 수강 쪽에 요청할 메서드, 자리의 기준)이 그 문서들의 최종 내용과 맞는지 끝까지 대조하지 못했다.
- 임의로 정한 것: 8절의 클래스와 메서드의 이름, `canGrade`라는 판단 메서드, 6.2의 404 `details`, 6.6의 업무 규칙 사이의 순서, 9.1의 기능 구분과 문장, 9.3의 테스트 클래스 이름. 모두 제안이다.
- 9.1의 블록은 `test_table.py`가 입력에 적용하는 검사(칸 수, 구분의 값, 쓰지 않는 말, 기능마다 내용 줄이 있는지, 같은 묶음이 떨어져 있지 않은지)와 같은 조건을 이 파일에서 직접 읽어 확인했다. `test_table.py` 자체는 실행하지 않았다(입력 파일을 따로 생성하지 않았다).
- 줄 번호는 2026-12-25에 읽은 파일 기준이다.

