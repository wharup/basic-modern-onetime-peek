# 도시에: 교육 과정 개발 (개발 프로젝트, 개발 커리큘럼)

대상은 API 정의서 2장 ①~㉕, ㉛~㉝과 엔티티 정의서 3.3.1~3.3.8이다. ㉖(과정 등록)은 과정 모듈의 담당자가 분석하므로 여기에는 개발 프로젝트가 넘겨주는 것만 적는다(7.1, 7.4). 분석만 했다. 코드는 작성하지 않았고 gradle과 git은 실행하지 않았다.

근거는 `약어:줄`로 적는다.

| 약어 | 경로 |
|---|---|
| SPEC | `D:\11_집필\261213_예제기능설계\04. API 정의서.md` |
| UC | `D:\11_집필\261213_예제기능설계\02. 유스케이스 정의서.md` |
| ENT | `D:\11_집필\261213_예제기능설계\03. 엔티티 정의서.md` |
| SYS | `D:\11_집필\261213_예제기능설계\01. 시스템 설계서.md` |
| V2 | `D:\50_dev\52_repos_npb\261215_example\lms-api-v2\src\main\java\com\example\lms` |
| V2R | `D:\50_dev\52_repos_npb\261215_example\lms-api-v2\src\main\resources` |
| NEW | `D:\50_dev\52_repos_npb\261215_example\basic-modern-onetime-peek\src\main\java\com\example\lms` |
| NEWR | `D:\50_dev\52_repos_npb\261215_example\basic-modern-onetime-peek\src\main\resources` |
| NEWT | `D:\50_dev\52_repos_npb\261215_example\basic-modern-onetime-peek\src\test\java\com\example\lms` |

## 요약

1. 범위는 API 28개(①~㉕, ㉛~㉝)와 테이블 8개(`COURSE_DEV_PROJECT`, `DEV_COURSE`, `DEV_LESSON`, `DEV_ASSIGNMENT`, `DEV_EXAM`, `DEV_EXAM_QUESTION`, `DEV_SURVEY`, `DEV_SURVEY_QUESTION`)이다. 테이블은 NEW 스키마에 이미 있어 스키마 변경은 없다.
2. 권한은 `dev_project` 8개, `dev_curriculum` 6개이다. 접근 범위는 전체(`COURSE_DEV_MANAGER` 역할 보유)와 담당(`course_developer_id`가 현재 사용자) 둘이다. 범위 밖의 프로젝트는 없는 프로젝트와 동일한 404이고, 목록은 오류 없이 범위 안의 프로젝트만 조회된다.
3. 상태는 `DRAFT → DEVELOPING → REVIEWING → APPROVED | REJECTED`이다. `REVIEWING`, `APPROVED`에서는 프로젝트와 커리큘럼을 변경할 수 없다(400 `COMMON_INVALID_STATE`). 항목을 변경하면 `DRAFT`, `REJECTED`는 `DEVELOPING`으로 자동 전환된다.
4. 이 범위의 오류 코드는 모두 `COMMON_`이다(업무 접두어가 없다). 다만 `errors[].code`에 쓸 사유 코드가 명세에 없는 검증이 있다(순서 중복, 지정할 수 없는 사용자, 개정 대상 코드 불일치, 설계 완결성).
5. v2는 "그 권한을 준 역할"로 범위를 판단하고 범위 유형의 역할이 없으면 403을 반환한다. 명세는 권한(합집합)과 범위(역할 보유, 지정)를 따로 판단하므로 404와 빈 목록이 된다. 두 역할을 함께 가진 사용자의 결과도 달라진다(5장 2, 3).
6. 그 밖의 차이는 `isRequired` → `required`, 오류 응답 형식, 정렬 허용 조합, PUT의 선택 필드, 추출과 가져오기의 csv 한정, 삭제에서의 자동 전환이다(5장).
7. course 모듈에는 개정 대상 과정의 확인과 표준 구성, 코드 중복 여부를 묻고 과정 등록(㉖)을 시킨다. identity 모듈에는 담당자로 지정할 수 있는 사용자인지를 묻는다. 담당자의 이름과 등록된 과정의 ID는 조회 SQL의 조인으로 읽는다(7장).
8. v2 코드에서 다른 모듈이 development를 참조하는 곳은 없다(단방향). ㉖을 course 모듈이 맡아 development에 묻게 하면 순환이 생긴다(7.3).
9. 공통 기반에 추가가 필요하다. 여러 필드의 위반을 담는 `ApiException`, 새 사유 코드, JSON 목록 읽기, 추출과 가져오기의 기반, 멀티파트 예외 처리, `QuestionType`과 문항 규칙을 둘 곳, API 문서 태그이다(7.5, 8.6).
10. Service의 주입 규칙 때문에 v2의 `DevCurriculumSupport` 같은 공용 빈은 둘 수 없다. Service 둘(`CourseDevProjectService`, `DevCurriculumService`)이 매퍼 둘(`CourseDevProjectMapper`, `DevCurriculumMapper`)을 함께 주입받는 구성을 제안한다(8장).
11. 결정이 필요한 것은 10장에 정리했다. 구현을 막는 것은 identity에 묻는 메서드의 권한(10장 1), 사유 코드(10장 2), 추출과 가져오기의 범위(10장 3)이다.

## 0. 읽은 것과 확인하지 못한 것

읽은 것은 다음과 같다.

- SPEC 1~632줄(1장, 2장), 1500~1796줄(6장, 7장, 8장). 3~5장(633~1499줄)은 범위 밖이라 읽지 않았다.
- UC 60~209줄(UC-D01~UC-D10), 848~863줄(UC-M24). ENT 1~260줄. SYS는 180~247줄(3.2 관계, 4.1 API 표)만 읽었다.
- V2 `development` 패키지의 자바 59개(Controller 2, Service 3, DTO 37, 매퍼 8, 엔티티와 enum 9)와 `mapper/development`의 XML 8개 전부.
- V2 `common`의 `QuestionRules`, `ChoicesJson`, `CsvFiles`, `ImportRequest`, `ImportResult`, `ExportRequest`, `MultipartBindingAdvice`, `ApiException`, `ErrorCode`, `ErrorResponse`, `PageRequest`, `SortablePageRequest`, `GlobalExceptionHandler`, `security`의 `Access`, `Roles`, `CurrentUser`, `identity/service/UserDirectory`, `course/service`의 `CourseLookup`, `CourseCurriculumReader`, `CourseDraft`, `CourseRegistrationService`, `CoursePublishRequest`, `CourseMapper`(+XML). `scripts/smoke.py`의 과정 개발 부분(203~364줄, 797~832줄).
- NEW `notice` 전체(자바, XML 2개, 메시지), `common`(error, paging, util, validation, web의 `GlobalExceptionHandler`, `OpenApiConfig`), `security`(`JwtService`, `SecurityConfig` 제외), `classes` 전체, `identity`의 엔티티, `build.gradle`, `db/schema-h2.sql`(1~260줄, 520~640줄), `application.yml`(비밀번호와 시크릿 줄은 제외하고 읽었다).
- NEW 테스트는 `ServiceTestConfig`, `ClassServiceTest`, `NoticeE2ETest` 전부와 `NoticeServiceTest`의 1~660줄, 1030~1162줄.
- NOTES의 `RULES.md`, `ORCHESTRATION.md`, `testlist-00-notice.txt`(앞 80줄). `PORTING-GUIDE.md`와 `cookbook.md`는 이 문서를 쓰는 시점에 없었다.

확인하지 못한 것은 다음과 같다.

- 실행해서 확인한 것은 없다. 아래는 코드를 읽고 판단한 것이라 구현할 때 확인해야 한다.
  - 목록 원소에 붙인 제약(`List<@NotBlank @Size(max = 500) String> choices`)의 위반 경로가 `GlobalExceptionHandler.fieldOf`(`NEW/common/web/GlobalExceptionHandler.java:87-91`)를 거쳐 어떤 필드 이름이 되는지. 공지에는 이런 제약이 없다.
  - 요청 본문에서 기본형 필드(`boolean required`, `int maxScore`)에 `null`을 넣었을 때 Jackson 3이 어떻게 처리하는지.
  - `resultType`만으로 조인한 컬럼을 별칭으로 받는 방식이 H2(`DATABASE_TO_LOWER=TRUE`)와 PostgreSQL에서 같게 동작하는지(공지의 `EDITOR_NAME`이 같은 방식이라 문제는 없을 것으로 판단한다. `NEWR/mapper/notice/NoticeMapper.xml:153-167`).
- V2에는 `src/test`가 없다. v2의 동작은 코드와 `scripts/smoke.py`로만 확인했다.
- `NoticeMapperTest`는 1~95줄, `NoticeApiDocsTest`는 24~70줄과 100~118줄만 읽었다. `NoticeErrorResponseTest`, `PublishedNotice~Test`는 읽지 않았다. 테스트 코드의 작성 방식은 `cookbook.md`의 범위로 판단했다.
- 다른 범위의 도시에는 `dossier-course.md`의 요약, 2.1, 2.7, 7장, 8.2, 8.3, 10장만 읽었다(㉖과 과정 Service의 메서드 이름을 그 문서와 같게 적기 위해서이다). 그 문서는 작성 중이었으므로 이 문서가 인용한 절 번호와 이름(`CourseService.get`, `isCodeUsed`, `isPublished`, `publish`, D1 등)은 이후에 변경되었을 수 있다. `dossier-identity.md`는 8.4, "유스케이스에 없는 기능", D2, D3, D8, D13, D19만 읽었다(⑤가 묻는 판단 메서드의 이름을 그 문서와 같게 적기 위해서이다). `dossier-classes.md`, `dossier-learning-a.md`, `dossier-learning-b.md`는 `QuestionType`이 나오는 줄만 검색했다. 다른 도시에는 다른 에이전트가 작성한 자료이며 결정이 아니다.
- V2 `CourseService`는 공개 메서드의 이름과 권한만 확인했다(`V2/course/service/CourseService.java:47-106`). course 모듈의 내부는 과정 모듈의 도시에가 다룬다.

## 1. API 목록

접근 범위 열은 SYS 4.1의 표(`SYS:213-245`)에 적힌 값이다. 그 표의 접근 범위는 "그 API를 쓸 수 있는 역할의 범위 유형"이다(`SYS:207`). 실제 판단 규칙은 6장에 적었다.

유스케이스 열에서 ㉛㉜는 UC-D05, ㉝은 UC-M24라고 문서에 적혀 있다(`SPEC:210`). 나머지는 "UC-D01~UC-D10"이라고만 적혀 있어 API별 대응은 유스케이스의 내용으로 판단했다. "없음"은 전용 유스케이스가 없다는 뜻이다.

v2 열의 Controller는 `V2/development/rest/CourseDevProjectController.java`(①~⑨, ㉖)와 `V2/development/rest/DevCurriculumController.java`(⑩~㉕, ㉛~㉝), Service는 `V2/development/service/DevProjectService.java`와 `V2/development/service/DevCurriculumService.java`이다. 괄호는 줄이다.

| 번호 | 메서드, 경로(`/api/v1` 생략) | 권한 | 접근 범위 | 성공 | 유스케이스 | v2 Controller → Service | SPEC 줄 |
|---|---|---|---|---|---|---|---|
| 2장 ① | GET `/course-dev-projects` | `dev_project:read` | 담당, 전체 | 200 | 없음 | `list`(42-45) → `list`(75-100) | 175, 214-224 |
| ② | POST `/course-dev-projects` | `dev_project:create` | 담당, 전체 | 201 | UC-D01, UC-D02 | `create`(47-51) → `create`(106-146) | 176, 226-248 |
| ③ | GET `/course-dev-projects/{courseDevProjectId}` | `dev_project:read` | 담당, 전체 | 200 | 없음 | `get`(53-56) → `get`(149-155) | 177, 250-256 |
| ④ | PUT `/course-dev-projects/{courseDevProjectId}` | `dev_project:update` | 담당 | 200 | 없음 | `update`(58-62) → `update`(158-174) | 178, 258-272 |
| ⑤ | PUT `/course-dev-projects/{courseDevProjectId}/assignees` | `dev_project:assign` | 전체 | 200 | UC-D03 | `assign`(64-68) → `assign`(177-189) | 179, 274-285 |
| ⑥ | DELETE `/course-dev-projects/{courseDevProjectId}` | `dev_project:delete` | 전체 | 204 | 없음 | `delete`(70-74) → `delete`(192-203) | 180, 287-290 |
| ⑦ | POST `/course-dev-projects/{courseDevProjectId}/submit` | `dev_project:submit` | 담당 | 200 | UC-D06 | `submit`(76-79) → `submit`(206-222) | 181, 292-306 |
| ⑧ | POST `/course-dev-projects/{courseDevProjectId}/approve` | `dev_project:approve` | 전체 | 200 | UC-D07 | `approve`(81-85) → `approve`(225-232) | 182, 308-324 |
| ⑨ | POST `/course-dev-projects/{courseDevProjectId}/reject` | `dev_project:reject` | 전체 | 200 | UC-D08 | `reject`(87-91) → `reject`(235-238) | 183, 326-341 |
| ⑩ | GET `/course-dev-projects/{courseDevProjectId}/curriculum` | `dev_curriculum:read` | 담당, 전체 | 200 | UC-D04(조회), UC-D07 1단계 | `curriculum`(55-58) → `getCurriculum`(102-112) | 184, 343-349 |
| ⑪ | POST `…/dev-lessons` | `dev_curriculum:create` | 담당 | 201 | UC-D04 | `createLesson`(67-72) → `createLesson`(116-123) | 185, 351-367 |
| ⑫ | PUT `…/dev-lessons/{devLessonId}` | `dev_curriculum:update` | 담당 | 200 | UC-D04 | `updateLesson`(74-78) → `updateLesson`(125-131) | 186, 369-378 |
| ⑬ | DELETE `…/dev-lessons/{devLessonId}` | `dev_curriculum:delete` | 담당 | 204 | UC-D04 | `deleteLesson`(80-84) → `deleteLesson`(133-136) | 187, 380-383 |
| ⑭ | POST `…/dev-assignments` | `dev_curriculum:create` | 담당 | 201 | UC-D04 | `createAssignment`(93-98) → `createAssignment`(152-163) | 188, 385-398 |
| ⑮ | PUT `…/dev-assignments/{devAssignmentId}` | `dev_curriculum:update` | 담당 | 200 | UC-D04 | `updateAssignment`(100-104) → `updateAssignment`(165-176) | 189, 400-409 |
| ⑯ | DELETE `…/dev-assignments/{devAssignmentId}` | `dev_curriculum:delete` | 담당 | 204 | UC-D04 | `deleteAssignment`(106-110) → `deleteAssignment`(178-181) | 190, 411-414 |
| ⑰ | POST `…/dev-exams` | `dev_curriculum:create` | 담당 | 201 | UC-D04 | `createExam`(114-119) → `createExam`(185-197) | 191, 416-431 |
| ⑱ | PUT `…/dev-exams/{devExamId}` | `dev_curriculum:update` | 담당 | 200 | UC-D04 | `updateExam`(121-125) → `updateExam`(199-210) | 192, 433-442 |
| ⑲ | DELETE `…/dev-exams/{devExamId}` (문항 포함) | `dev_curriculum:delete` | 담당 | 204 | UC-D04 | `deleteExam`(127-131) → `deleteExam`(213-218) | 193, 444-450 |
| ⑳ | POST `…/dev-exams/{devExamId}/dev-exam-questions` | `dev_curriculum:create` | 담당 | 201 | UC-D04 | `createExamQuestion`(135-140) → `createExamQuestion`(222-232) | 194, 452-467 |
| ㉑ | PUT `…/dev-exams/{devExamId}/dev-exam-questions/{devExamQuestionId}` | `dev_curriculum:update` | 담당 | 200 | UC-D04 | `updateExamQuestion`(142-147) → `updateExamQuestion`(234-242) | 195, 469-478 |
| ㉒ | DELETE `…/dev-exams/{devExamId}/dev-exam-questions/{devExamQuestionId}` | `dev_curriculum:delete` | 담당 | 204 | UC-D04 | `deleteExamQuestion`(149-154) → `deleteExamQuestion`(244-248) | 196, 480-483 |
| ㉓ | POST `…/dev-surveys` (문항 포함) | `dev_curriculum:create` | 담당 | 201 | UC-D04 | `createSurvey`(164-169) → `createSurvey`(277-288) | 197, 485-502 |
| ㉔ | PUT `…/dev-surveys/{devSurveyId}` (문항 전체 교체) | `dev_curriculum:update` | 담당 | 200 | UC-D04 | `updateSurvey`(171-175) → `updateSurvey`(291-301) | 198, 504-513 |
| ㉕ | DELETE `…/dev-surveys/{devSurveyId}` | `dev_curriculum:delete` | 담당 | 204 | UC-D04 | `deleteSurvey`(177-181) → `deleteSurvey`(304-309) | 199, 515-521 |
| ㉛ | POST `…/dev-lessons/import` | `dev_curriculum:import` | 담당 | 200 | UC-D05 | `importLessons`(86-89) → `importLessons`(348-374) | 205, 210, 147-166 |
| ㉜ | POST `…/dev-exams/{devExamId}/dev-exam-questions/import` | `dev_curriculum:import` | 담당 | 200 | UC-D05 | `importExamQuestions`(156-160) → `importExamQuestions`(377-411) | 206, 210, 147-166 |
| ㉝ | GET `/course-dev-projects/{courseDevProjectId}/export` | `dev_curriculum:export` | 전체 | 200 | UC-M24 | `export`(60-63) → `export`(466-496) | 207, 210, 130-145 |
| (㉖) | POST `/course-dev-projects/{courseDevProjectId}/publish-course` | `course:publish` | 전체 | 201 | UC-D09 | `publishCourse`(94-99) → `publishCourse`(244-251) | 200, 523-539 |

`…`은 `/course-dev-projects/{courseDevProjectId}`이다. 권한 코드의 정의는 `SPEC:1566-1567`, 역할별 부여는 `SPEC:1594-1595`이다.

- `COURSE_DEVELOPER`(담당): `dev_project:read`, `create`, `update`, `submit`, `dev_curriculum:read`, `create`, `update`, `delete`, `import`, `course:read`
- `COURSE_DEV_MANAGER`(전체): `dev_project:read`, `create`, `approve`, `reject`, `assign`, `delete`, `dev_curriculum:read`, `export`, `course:read`, `update`, `publish`, `deprecate`, `export`

그래서 기본 역할만 보면 검수자는 ④, ⑦, ⑪~㉕, ㉛㉜의 권한이 없고, 과정 개발자는 ⑤, ⑥, ⑧, ⑨, ㉝, ㉖의 권한이 없다.

## 2. API별 명세 요약

모든 API에 공통인 오류는 400 `COMMON_VALIDATION_FAILED`(필드, 형식), 401 `COMMON_UNAUTHENTICATED`, 403 `COMMON_FORBIDDEN`(권한 없음, `details.permission`), 404 `COMMON_NOT_FOUND`(대상 없음 또는 범위 밖, `details`는 찾으려던 ID)이며 아래에는 적지 않는다(`SPEC:112`). 경로의 ID는 모두 `uuid`이고 형식이 올바르지 않으면 400이다(`SPEC:13`).

응답의 일시는 UTC이고(`SPEC:11`) NEW에서는 `Instant`이다. 값이 없을 수 있는 필드는 `null`로 응답한다(`SPEC:13`).

### ① 프로젝트 목록 (`SPEC:214-224`)

요청(Query)

| 이름 | 타입 | 필수 | 범위, 기본값 |
|---|---|---|---|
| `status` | `DevProjectStatus`, 반복 가능 | 선택 | 여러 개면 그 가운데 하나에 해당하는 프로젝트 |
| `keyword` | 문자열 | 선택 | 1~50자. 프로젝트명, 과정명, 과정 코드에서 찾는다 |
| `mine` | 불리언 | 선택 | true면 현재 사용자가 과정 개발자 또는 검수자인 프로젝트만 |
| `page` | 정수 | 선택 | 기본 0, 0 이상(`SPEC:31`) |
| `size` | 정수 | 선택 | 기본 20, 1~100(`SPEC:32`) |
| `sort` | `필드,asc` 또는 `필드,desc` | 선택 | 허용 필드는 createdAt, updatedAt, title. 그 외는 400(`SPEC:33`). 기본 정렬은 명세에 없다 |

응답은 `PageResponse<CourseDevProjectResponse>`이다.

- `CourseDevProjectResponse`: `id`, `title`, `status`, `course`, `courseDeveloper{userId, name}`, `reviewer{userId, name}`, `targetCourseId`, `rejectReason`, `submittedAt`, `reviewedAt`, `updatedAt`
- `course`는 `DevCourseResponse`: `id`, `code`, `title`, `objective`, `description`
- `PageResponse`: `items`, `page`, `size`, `totalElements`, `totalPages`(`SPEC:35-43`)

고유 오류는 없다.

처리 규칙

- 전체 범위가 아니면 현재 사용자가 과정 개발자로 지정된 프로젝트만 조회된다(`SPEC:175`, `SPEC:1544`). 범위 안의 프로젝트가 없으면 오류 없이 빈 목록이다.
- `mine`은 범위 안에서 한 번 더 한정하는 조건이다. 검수자가 자신이 검수자이거나 과정 개발자인 프로젝트만 조회할 때 쓴다.

v2: `list`(75-100). 범위 유형의 역할이 없으면 403(78-81). 기본 정렬 `createdAt,desc`, 세 필드 모두 양방향 허용, 같은 값이면 `p.id` 순(61-62, 87). 검색은 `LOWER(p.title)`, `LOWER(dc.title)`, `LOWER(dc.code)`의 부분 일치(`V2R/mapper/development/CourseDevProjectMapper.xml:52-70`). 응답에 `publishedCourseId`를 포함한다(97-99).

### ② 프로젝트 생성 (`SPEC:226-248`)

요청(Body)

| 이름 | 타입 | 필수 | 범위, 기본값 |
|---|---|---|---|
| `title` | 문자열 | 필수 | 프로젝트명, 1~200자 |
| `course` | 객체 | 필수 | 개발과정 |
| `course.code` | 문자열 | 필수 | 2~50자, 영문 대문자와 숫자와 밑줄. 생성 후 변경 불가 |
| `course.title` | 문자열 | 필수 | 과정명, 1~200자 |
| `course.objective` | 문자열 | 선택 | 0~5,000자 |
| `course.description` | 문자열 | 선택 | 0~10,000자 |
| `targetCourseId` | uuid | 선택 | null이면 신규 개발, 값이 있으면 `ACTIVE` 과정의 개정. 생성 후 변경 불가 |

응답은 `CourseDevProjectResponse`이고 `status`는 `DRAFT`이다.

고유 오류

| HTTP | 코드 | 상황 |
|---|---|---|
| 400 | `COMMON_DUPLICATE_CODE` | 코드 중복(신규 개발인데 기존 과정이나 다른 개발과정의 코드와 같음) |
| 400 | `COMMON_INVALID_STATE` | 대상 과정이 `DEPRECATED` |
| 404 | `COMMON_NOT_FOUND` | `targetCourseId`에 해당하는 과정이 없음 |

처리 규칙

1. 한 트랜잭션에서 `COURSE_DEV_PROJECT`와 `DEV_COURSE`를 함께 생성한다(`SPEC:246`).
2. `COURSE_DEVELOPER` 역할 사용자가 생성하면 `course_developer_id`는 본인이고, `COURSE_DEV_MANAGER` 역할 사용자가 생성하면 미지정이다(`SPEC:247`).
3. 개정 프로젝트는 같은 트랜잭션에서 대상 과정의 표준 구성(`COURSE_*`)을 `DEV_*`로 복사한 상태로 시작한다(`SPEC:248`, `UC:108`).
4. 코드 규칙: 신규 개발은 기존 과정, 개발과정과 중복 불가, 개정은 대상 과정의 `code`와 같아야 한다(`SPEC:231`, `ENT:43`). 개정에서 코드가 다를 때의 오류 코드는 명세에 없다.

v2: `create`(106-146). 개정이면 대상 과정 없음 → 404(115-117), `DEPRECATED` → `INVALID_STATE`(118-120), 코드 불일치 → `VALIDATION_FAILED`(필드 `course.code`, 121-123). 신규이면 `devCourseMapper.countByCode(code) > 0 || courses.existsByCode(code)` → `DUPLICATE_CODE`(124-126). 개정은 다른 개발과정과의 중복을 검사하지 않는다(같은 코드의 개발과정이 이미 있을 수밖에 없다). `createdBy`는 현재 사용자(131). 복사는 `DevCurriculumSupport.copyFromCourse`(`V2/development/service/DevCurriculumSupport.java:121-180`).

### ③ 프로젝트 상세 (`SPEC:250-256`)

응답은 `CourseDevProjectResponse`에 다음이 더해진다.

- `counts`: `{lessons, assignments, exams, examQuestions, surveys, surveyQuestions}`
- `totalDurationSec`: 차시의 총 재생 시간(차시 `durationSec`의 합)
- `publishedCourseId`: 등록된 과정의 ID(없으면 null)

고유 오류는 없다. v2: `get`(149-155), 건수와 합은 `DevCurriculumSupport.Curriculum.counts`(74-78), `totalDurationSec`(80-82).

### ④ 프로젝트 기본 정보 수정 (`SPEC:258-272`)

요청(Body)

| 이름 | 타입 | 필수 | 범위 |
|---|---|---|---|
| `title` | 문자열 | 필수 | 1~200자 |
| `course` | 객체 | 필수 | |
| `course.title` | 문자열 | 필수 | 1~200자 |
| `course.objective` | 문자열 | 선택 | 0~5,000자 |
| `course.description` | 문자열 | 선택 | 0~10,000자 |

`course.code`, `targetCourseId`는 변경할 수 없다(`SPEC:266`). 응답은 `CourseDevProjectResponse`이다.

고유 오류: 400 `COMMON_INVALID_STATE`(`REVIEWING`, `APPROVED` 상태의 수정).

처리 규칙: `REJECTED`인 프로젝트를 수정하면 `DEVELOPING`으로 자동 전환된다(`SPEC:212` "`REJECTED → DEVELOPING`(수정 시, 자동)").

v2: `update`(158-174). `REJECTED`만 `DEVELOPING`으로 변경하고(169-171) `DRAFT`는 그대로 둔다.

### ⑤ 과정 개발자, 검수자 지정 (`SPEC:274-285`)

요청(Body)

| 이름 | 타입 | 필수 | 범위 |
|---|---|---|---|
| `courseDeveloperId` | uuid | 필수 | `COURSE_DEVELOPER` 역할을 가진 활성 사용자의 ID. null이면 비운다 |
| `reviewerId` | uuid | 필수 | `COURSE_DEV_MANAGER` 역할을 가진 활성 사용자의 ID. null이면 비운다 |

응답은 `CourseDevProjectResponse`이다.

고유 오류

| HTTP | 코드 | 상황 |
|---|---|---|
| 400 | `COMMON_VALIDATION_FAILED` | 해당 역할이 없는 사용자, 비활성 사용자 |
| 400 | `COMMON_INVALID_STATE` | `APPROVED` 프로젝트 |

처리 규칙: 담당자는 해당 역할을 가진 활성 사용자만 지정할 수 있다. 지정한 뒤 역할을 회수하면 기존 지정은 남지만 권한이 없어 담당 기능을 쓸 수 없고 새로 지정할 수도 없다(`SPEC:1536`).

v2: `assign`(177-189). `APPROVED`만 막으므로 `REVIEWING`에서도 지정할 수 있다(180-182). 검증은 `UserDirectory.requireAssignable`(`V2/identity/service/UserDirectory.java:87-98`)이며 null은 통과, 없는 사용자와 `ACTIVE`가 아닌 사용자는 "활성 사용자가 아닙니다.", 역할이 없으면 "{역할} 역할이 없는 사용자입니다."이다. 필드는 `courseDeveloperId`, `reviewerId`이다. 두 값 모두 매번 다시 검증한다.

### ⑥ 프로젝트 삭제 (`SPEC:180`, `SPEC:287-290`)

요청과 응답 본문은 없다(204). 대상은 미등록 `DRAFT`, `DEVELOPING`, `REJECTED` 프로젝트이다.

고유 오류: 400 `COMMON_INVALID_STATE`(`DRAFT`, `DEVELOPING`, `REJECTED`가 아님, 이미 과정이 등록된 프로젝트).

v2: `delete`(192-203). 개발 커리큘럼(문항 먼저), 개발과정, 프로젝트의 순서로 삭제한다(198-202, `DevCurriculumSupport.deleteAll` 110-118). 외래키에 삭제 연쇄가 없으므로(`NEWR/db/schema-h2.sql:585-591`) 이 순서가 필요하다.

### ⑦ 검수 요청 (`SPEC:292-306`)

요청 본문은 없다. 응답은 `courseDevProjectId`, `status`(`REVIEWING`), `submittedAt`이다.

고유 오류

| HTTP | 코드 | 상황 |
|---|---|---|
| 400 | `COMMON_VALIDATION_FAILED` | 설계 완결성 미충족(`errors`에 항목별 사유) |
| 400 | `COMMON_INVALID_STATE` | `DRAFT`, `DEVELOPING`, `REJECTED`가 아님 |

처리 규칙

1. 완결성 검사: 차시 1건 이상, 모든 시험은 문항 1건 이상이며 `MULTIPLE` 문항은 선택지와 정답 필수, 모든 설문은 문항 1건 이상(`SPEC:304`).
2. `status = REVIEWING`, `submitted_at` 기록, 이전 `reject_reason` 초기화(`SPEC:305`).
3. 이후 개발 항목의 변경을 잠그고 검수자에게 알림을 발송한다(`SPEC:306`).

v2: `submit`(206-222), `checkCompleteness`(267-291). 상태 검사가 완결성 검사보다 먼저이다. `errors`의 필드는 `lessons`, `exams[i].questions`, `exams[i].questions[j]`, `surveys[i].questions`이고 i, j는 정렬 순서로 읽은 목록의 0부터 시작하는 위치이다. `MULTIPLE`은 `choicesJson == null || answer == null`이면 위반이다(279). 알림은 생략했다(220).

### ⑧ 검수 승인 (`SPEC:308-324`)

요청(Body): `comment`(선택, 0~500자). 응답은 `courseDevProjectId`, `status`(`APPROVED`), `reviewedAt`이다.

고유 오류

| HTTP | 코드 | 상황 |
|---|---|---|
| 400 | `COMMON_INVALID_STATE` | `REVIEWING`이 아님 |
| 403 | `COMMON_FORBIDDEN` | 과정 개발자 본인의 승인 |

처리 규칙: `reviewed_at`을 기록하고 산출물을 잠근다(수정 불가). 과정 개발자, 등록 권한자에게 알림을 발송한다(`SPEC:323-324`). 과정 개발자는 자신의 프로젝트를 승인할 수 없다(`SPEC:1554`, `UC:169`). 403의 `details.permission`은 권한이 없는 경우에만 담는다(`SPEC:95`).

v2: `approve`(225-232), `review`(253-264). 본인 승인 검사(228-230)가 상태 검사(255-257)보다 먼저이다. `comment`는 저장할 컬럼이 없어 검증만 한다(224). Controller는 본문을 생략할 수 있게 받는다(`@RequestBody(required = false)`, `CourseDevProjectController.java:83`). 알림은 생략했다(262).

### ⑨ 검수 반려 (`SPEC:326-341`)

요청(Body): `reason`(필수, 1~500자). 응답은 `courseDevProjectId`, `status`(`REJECTED`), `reviewedAt`이다.

고유 오류: 400 `COMMON_INVALID_STATE`(`REVIEWING`이 아님).

처리 규칙: `reject_reason`, `reviewed_at`을 기록하고 잠금을 해제한다. 과정 개발자에게 알림을 발송한다(`SPEC:340-341`). 반려 사유는 다음 검수 요청 때 초기화된다(`SPEC:305`).

v2: `reject`(235-238), `review`(253-264).

### ⑩ 개발 커리큘럼 전체 조회 (`SPEC:343-349`)

응답

- `lessons[]`: 개발 차시(`DevLessonResponse`)
- `assignments[]`: 개발 과제(`DevAssignmentResponse`)
- `exams[]`: 개발 시험(`DevExamResponse`), 각 시험에 `questions[]`(정답 포함)
- `surveys[]`: 개발 설문(`DevSurveyResponse`), 각 설문에 `questions[]`

하위 구성을 함께 응답하는 조합 조회이다(`SPEC:17`). 고유 오류는 없다.

v2: `getCurriculum`(102-112). 모든 목록은 `sort_order, id` 순이다(`V2R/mapper/development/DevLessonMapper.xml` 등의 `findByDevCourseId`). 시험과 설문마다 문항을 따로 읽는다(`DevCurriculumSupport.load` 98-107).

### ⑪~⑬ 개발 차시 (`SPEC:351-383`)

⑪ 요청(Body)

| 이름 | 타입 | 필수 | 범위 |
|---|---|---|---|
| `title` | 문자열 | 필수 | 1~200자 |
| `sortOrder` | 정수 | 필수 | 1 이상, 개발과정 안에서 중복 불가 |
| `durationSec` | 정수 | 필수 | 1 이상 |
| `contentUrl` | 문자열 | 선택 | 0~500자 |

- ⑪ 응답: `devLessonId`(생성된 개발 차시의 ID). ⑫ 요청: ⑪과 같은 필드로 전체 교체. ⑫ 응답: `DevLessonResponse`(`id`, `title`, `sortOrder`, `durationSec`, `contentUrl`). ⑬은 본문이 없다.
- 고유 오류: 400 `COMMON_VALIDATION_FAILED`(sortOrder 중복, ⑪에만 적혀 있다), 400 `COMMON_INVALID_STATE`(`REVIEWING`, `APPROVED` 상태, ⑪⑫⑬).
- 처리 규칙: 프로젝트가 `DRAFT` 또는 `REJECTED`이면 `DEVELOPING`으로 자동 전환한다. "(⑪~㉕ 등록, 수정 공통)"이라고 적혀 있다(`SPEC:367`).

v2: `createLesson`(116-123), `updateLesson`(125-131), `deleteLesson`(133-136), 순서 중복 검사 `apply`(138-148, 자신을 제외한 같은 개발과정의 차시와 비교, 필드 `sortOrder`, 수정에서도 검사).

### ⑭~⑯ 개발 과제 (`SPEC:385-414`)

⑭ 요청(Body)

| 이름 | 타입 | 필수 | 범위, 기본값 |
|---|---|---|---|
| `title` | 문자열 | 필수 | 1~200자 |
| `description` | 문자열 | 필수 | 1~10,000자 |
| `maxScore` | 정수 | 선택 | 1~1000, 기본 100 |
| `required` | 불리언 | 선택 | 기본 true |
| `sortOrder` | 정수 | 필수 | 1 이상 |

- ⑭ 응답: `devAssignmentId`. ⑮ 요청: ⑭와 같은 필드로 전체 교체. ⑮ 응답: `DevAssignmentResponse`(`id`, `title`, `description`, `maxScore`, `required`, `sortOrder`). ⑯은 본문이 없다.
- 고유 오류: 400 `COMMON_INVALID_STATE`(`REVIEWING`, `APPROVED` 상태).
- 순서 중복 금지는 적혀 있지 않고 DB에도 유일 제약이 없다(`NEWR/db/schema-h2.sql:55-66`).

v2: `createAssignment`(152-163), `updateAssignment`(165-176), `deleteAssignment`(178-181). 수정 요청은 `maxScore`, `isRequired`가 `@NotNull`이다(`V2/development/service/dto/DevAssignmentUpdateRequest.java:26-32`).

### ⑰~⑲ 개발 시험 (`SPEC:416-450`)

⑰ 요청(Body)

| 이름 | 타입 | 필수 | 범위, 기본값 |
|---|---|---|---|
| `title` | 문자열 | 필수 | 1~200자 |
| `timeLimitMin` | 정수 | 필수 | 1~300 |
| `passScore` | 정수 | 필수 | 0~100 |
| `maxAttempts` | 정수 | 필수 | 1~10 |
| `required` | 불리언 | 선택 | 기본 true |
| `sortOrder` | 정수 | 필수 | 1 이상 |

- 일정(`openAt`, `closeAt`)은 개발 단계에 없다(`SPEC:425`, `ENT:14`).
- ⑰ 응답: `devExamId`. ⑱ 요청: ⑰과 같은 필드로 전체 교체. ⑱ 응답: `DevExamResponse`(`id`, `title`, `timeLimitMin`, `passScore`, `maxAttempts`, `required`, `sortOrder`). ⑲는 본문이 없고 소속 문항도 함께 삭제한다(`SPEC:447`).
- 고유 오류: 400 `COMMON_INVALID_STATE`(`REVIEWING`, `APPROVED` 상태).

v2: `createExam`(185-197), `updateExam`(199-210, 응답에 문항 없음), `deleteExam`(213-218, 문항을 먼저 삭제).

### ⑳~㉒ 개발 시험 문항 (`SPEC:452-483`)

⑳ 요청(Body)

| 이름 | 타입 | 필수 | 범위 |
|---|---|---|---|
| `type` | `QuestionType` | 필수 | `MULTIPLE`, `SHORT`, `ESSAY` |
| `question` | 문자열 | 필수 | 1~2,000자 |
| `choices` | 문자열 목록 | `MULTIPLE`일 때 필수 | 2~10개, 각 1~500자 |
| `answer` | 문자열 | `MULTIPLE`, `SHORT`일 때 필수 | `MULTIPLE`은 1~선택지 수, `SHORT`는 1~500자 |
| `points` | 정수 | 필수 | 1~100 |
| `sortOrder` | 정수 | 필수 | 1 이상, 시험 안에서 중복 불가 |

- ⑳ 응답: `devExamQuestionId`. ㉑ 요청: ⑳과 같은 필드로 전체 교체. ㉑ 응답: `DevExamQuestionResponse`(`id`, `type`, `question`, `choices`, `answer`, `points`, `sortOrder`). ㉒는 본문이 없다.
- 고유 오류: 400 `COMMON_VALIDATION_FAILED`(sortOrder 중복, ⑳에만 적혀 있다), 400 `COMMON_INVALID_STATE`(`REVIEWING`, `APPROVED` 상태).

v2: `createExamQuestion`(222-232), `updateExamQuestion`(234-242), `deleteExamQuestion`(244-248), `apply`(250-262), `fill`(265-273).

- 시험이 그 프로젝트의 것이 아니면 404이다(`exam(...)` 549-552, `examQuestion(...)` 559-563).
- 유형별 규칙은 `QuestionRules.checkQuestion`(`V2/common/QuestionRules.java:29-48`)이다. `MULTIPLE`은 선택지가 null이 아니고 2~10개이며 각각 공백이 아니고 500자 이하여야 하고(필드 `choices`), 정답은 1~선택지 수의 정수여야 한다(필드 `answer`). `SHORT`는 정답이 공백이 아니고 500자 이하여야 한다. `ESSAY`는 검사하지 않는다.
- 유형 규칙의 위반과 순서 중복을 모아 한 번에 반환한다(252-260).
- 저장: 선택지는 `MULTIPLE`일 때만 JSON 문자열로 저장하고 그 외는 null, 정답은 `ESSAY`면 null이고 그 외는 앞뒤 공백을 제거한다(269-270).
- 수정에서 유형을 변경할 수 있다(`smoke.py:274-276`).

### ㉓~㉕ 개발 설문 (`SPEC:485-521`)

㉓ 요청(Body)

| 이름 | 타입 | 필수 | 범위, 기본값 |
|---|---|---|---|
| `title` | 문자열 | 필수 | 1~200자 |
| `required` | 불리언 | 선택 | 기본 false |
| `sortOrder` | 정수 | 필수 | 1 이상 |
| `questions[]` | 목록 | 필수 | 1~50개 |
| `questions[].type` | `SurveyQuestionType` | 필수 | `RATING`, `CHOICE`, `TEXT` |
| `questions[].question` | 문자열 | 필수 | 1~500자 |
| `questions[].choices` | 문자열 목록 | `CHOICE`일 때 필수 | 2~10개, 각 1~500자 |
| `questions[].sortOrder` | 정수 | 필수 | 1 이상, 설문 안에서 중복 불가 |

- 일정 필드는 개발 단계에 없다(`SPEC:496`).
- ㉓ 응답: `devSurveyId`. ㉔ 요청: ㉓과 같은 필드로 전체 교체(문항 전체 교체). ㉔ 응답: `DevSurveyResponse`(`id`, `title`, `required`, `sortOrder`, `questions[]`). ㉕는 본문이 없고 소속 문항도 함께 삭제한다(`SPEC:518`).
- 문항 응답의 필드는 명세에 없다. v2는 `id`, `type`, `question`, `choices`, `sortOrder`이다(`V2/development/service/dto/DevSurveyQuestionResponse.java:19-27`).
- 고유 오류: 400 `COMMON_INVALID_STATE`(`REVIEWING`, `APPROVED` 상태).

v2: `createSurvey`(277-288), `updateSurvey`(291-301, 기존 문항을 모두 삭제하고 다시 등록, 응답의 문항은 `sortOrder` 순), `deleteSurvey`(304-309), `checkSurveyQuestions`(312-327: `CHOICE`인데 `choices`가 null이면 `questions[i].choices`, 요청 안에서 순서가 겹치면 `questions[i].sortOrder`), `saveQuestions`(329-343: 선택지는 `CHOICE`일 때만 저장).

### ㉛ 개발 차시 일괄 가져오기, ㉜ 개발 시험 문항 일괄 가져오기 (`SPEC:205-206`, `SPEC:147-166`)

요청(multipart/form-data)

| 이름 | 타입 | 필수 | 범위, 기본값 |
|---|---|---|---|
| `file` | 파일 | 필수 | xlsx 또는 csv, 최대 10MB, 최대 1,000행 |
| `mode` | 문자열 | 선택 | `validate`(기본, 검증만), `commit`(저장) |

응답: `mode`, `totalRows`, `validRows`, `errorRows`, `errors[]`(`row`, `field`, `reason`), `createdCount`(`commit`일 때).

고유 오류

| HTTP | 코드 | 상황 |
|---|---|---|
| 400 | `COMMON_VALIDATION_FAILED` | 파일 형식, 크기 오류, `commit`인데 오류 행이 있음 |
| 400 | `COMMON_INVALID_STATE` | 잠금 상태의 개발 프로젝트 |

처리 규칙: `commit`은 오류 행이 1건이라도 있으면 전체를 저장하지 않고 오류를 반환하며, 모두 유효할 때만 한 트랜잭션으로 저장한다(`SPEC:166`). 형식 오류가 있으면 오류의 위치를 응답하고 등록하지 않는다(`UC:145`).

파일의 열 이름은 명세에 없다. v2는 다음과 같다.

- ㉛: `title`, `sortOrder`, `durationSec`, `contentUrl`(`DevCurriculumService.java:347`)
- ㉜: `type`, `question`, `choices`(`|`로 구분), `answer`, `points`, `sortOrder`(`DevCurriculumService.java:376`)

v2: `importLessons`(348-374), `importExamQuestions`(377-411), `importRows`(418-444), `CsvFiles.read`(`V2/common/CsvFiles.java:73-111`), `ImportResult`(`V2/common/ImportResult.java`).

- 순서: `mode` 검증(`CsvFiles.isCommit` 62-70, `validate`와 `commit` 외의 값은 필드 `mode`의 오류) → 프로젝트 조회, 범위, 잠금 확인(`validate`에서도 잠금이면 400) → ㉜는 시험의 소속 확인 → 파일 읽기 → 행마다 검증.
- 파일: csv만 받는다. 비었으면 "파일이 필요합니다.", 확장자가 `.csv`가 아니면 오류, 10MB 초과면 오류, 열 이름 행이 없으면 오류, 1,000행 초과면 오류이다(필드는 모두 `file`). 값은 앞뒤 공백을 제거하고 빈 값은 null이다.
- 행 번호는 열 이름 행을 뺀 1부터이다(424).
- 행 검증은 등록 요청 DTO의 Bean Validation을 그대로 쓰고(447-450), 정수가 아니면 "정수여야 합니다."(452-463), 순서는 저장된 것과 파일의 앞선 행 모두와 비교한다(354-362, 383-401). ㉜는 유형 이름이 올바르지 않으면 필드 `type`의 오류이고 `QuestionRules.checkQuestion`도 적용한다.
- `validate`는 저장하지 않고 결과를 반환한다(432-434). `commit`인데 오류가 있으면 400이고 `errors`의 필드는 `rows[행].필드`이다(435-438). 저장할 행이 있으면 프로젝트를 `DEVELOPING`으로 전환한 뒤 저장한다(439-442).
- `errorRows`는 오류가 있는 행의 수(중복 제거), `validRows`는 `totalRows - errorRows`이다(`ImportResult.of` 44-48).

### ㉝ 개발 커리큘럼 추출 (`SPEC:207`, `SPEC:130-145`)

요청(Query): `format`(선택) `xlsx`(기본), `csv`. 목록 API와 같은 필터를 받는다고 되어 있으나 ㉝에는 필터가 없다(프로젝트 하나의 커리큘럼). 페이징은 없다.

응답: 파일 다운로드(`Content-Disposition: attachment`).

고유 오류: 400 `COMMON_VALIDATION_FAILED`(서버 상한(예: 50,000건) 초과).

처리 규칙: 대량 추출은 감사 로그를 남긴다(`SPEC:144`). 범위 밖의 대상이면 오류를 반환한다(`UC:859`).

파일의 열은 명세에 없다. v2: `export`(466-496).

- 한 파일에 항목 유형별 행으로 낸다. 열은 `itemType`, `parentTitle`, `sortOrder`, `title`, `type`, `isRequired`, `durationSec`, `contentUrl`, `description`, `maxScore`, `timeLimitMin`, `passScore`, `maxAttempts`, `choices`, `answer`, `points`이다(472-474).
- `itemType`은 `LESSON`, `ASSIGNMENT`, `EXAM`, `EXAM_QUESTION`, `SURVEY`, `SURVEY_QUESTION`이다. 문항 행의 `parentTitle`은 시험이나 설문의 제목, `title`은 문항의 내용이고 선택지는 `|`로 잇는다(476-493, 498-501).
- 파일 이름은 `dev-curriculum-{과정 코드}.csv`이다(495). csv만 지원한다. `format`이 누락된 경우 csv이고, `csv`가 아닌 값(`xlsx` 포함)은 필드 `format`의 오류이다(`CsvFiles.export` 29-44). BOM을 붙인 UTF-8, 줄 끝은 CRLF, `text/csv; charset=UTF-8`이다.
- 감사 로그는 생략했다(494).

## 3. 엔티티와 테이블

테이블 8개는 NEW의 스키마에 이미 있다(`NEWR/db/schema-h2.sql:3-121`, PostgreSQL용은 `NEWR/db/schema.sql`). 두 파일의 과정 개발 부분은 `CHOICES_JSON`의 타입만 다르다(H2는 `VARCHAR`, PostgreSQL은 `JSONB`. 두 파일의 89, 116줄). 스키마 파일은 엔티티 정의서에서 생성한 것이라 직접 수정하지 않는다고 첫 줄에 적혀 있다(`NEWR/db/schema-h2.sql:1`). 이 범위에서 스키마를 변경할 일은 없다.

### 3.1 컬럼 (스키마 기준)

일시 컬럼은 모두 `TIMESTAMP WITH TIME ZONE`이고, `CREATED_AT`과 `UPDATED_AT`은 `NOT NULL DEFAULT CURRENT_TIMESTAMP`이다. 기본키는 모두 `ID UUID`이며 앱에서 UUIDv7을 생성한다(공지는 엔티티의 초기값으로 생성한다. `NEW/notice/repository/dto/NoticeEntity.java:17`).

`COURSE_DEV_PROJECT` 과정 개발 프로젝트 (`NEWR/db/schema-h2.sql:4-18`, `ENT:16-33`)

| 컬럼 | 타입 | NULL | 기본값 | 설명 |
|---|---|---|---|---|
| `TITLE` | `VARCHAR(200)` | N | - | 프로젝트명 |
| `TARGET_COURSE_ID` | `UUID` | Y | - | 개정 대상 과정. NULL이면 신규 개발. FK → `COURSE(ID)` |
| `COURSE_DEVELOPER_ID` | `UUID` | Y | - | 담당 과정 개발자. 담당 범위의 기준 필드이다. FK → `USERS(ID)` |
| `REVIEWER_ID` | `UUID` | Y | - | 지정 검수자. FK → `USERS(ID)` |
| `STATUS` | `VARCHAR(20)` | N | `'DRAFT'` | `DevProjectStatus` |
| `REJECT_REASON` | `VARCHAR(500)` | Y | - | 최근 반려 사유 |
| `SUBMITTED_AT` | 일시 | Y | - | 최근 검수 요청 일시 |
| `REVIEWED_AT` | 일시 | Y | - | 최근 승인, 반려 일시 |
| `CREATED_BY` | `UUID` | Y | - | 생성자. FK → `USERS(ID)` |
| `CREATED_AT`, `UPDATED_AT` | 일시 | N | 현재 시각 | |

인덱스는 `(STATUS)`, `(COURSE_DEVELOPER_ID)`, `(REVIEWER_ID)`이다(`NEWR/db/schema-h2.sql:20-22`). 외래키는 581~584줄이다.

`DEV_COURSE` 개발과정 (`NEWR/db/schema-h2.sql:25-36`, `ENT:35-50`)

| 컬럼 | 타입 | NULL | 기본값 | 설명 |
|---|---|---|---|---|
| `PROJECT_ID` | `UUID` | N | - | 프로젝트. FK → `COURSE_DEV_PROJECT(ID)`, `UNIQUE (PROJECT_ID)` |
| `CODE` | `VARCHAR(50)` | N | - | 과정 코드. 인덱스 `(CODE)`만 있고 유일 제약은 없다(38줄) |
| `TITLE` | `VARCHAR(200)` | N | - | 과정명 |
| `OBJECTIVE` | `TEXT` | Y | - | 교육 목표 |
| `DESCRIPTION` | `TEXT` | Y | - | 설명 |
| `CREATED_AT`, `UPDATED_AT` | 일시 | N | 현재 시각 | |

`DEV_LESSON` 개발 차시 (`NEWR/db/schema-h2.sql:41-52`, `ENT:52-65`)

| 컬럼 | 타입 | NULL | 기본값 | 설명 |
|---|---|---|---|---|
| `DEV_COURSE_ID` | `UUID` | N | - | 개발과정. FK → `DEV_COURSE(ID)` |
| `TITLE` | `VARCHAR(200)` | N | - | 차시명 |
| `SORT_ORDER` | `INTEGER` | N | - | 정렬 순서. `UNIQUE (DEV_COURSE_ID, SORT_ORDER)` |
| `DURATION_SEC` | `INTEGER` | N | - | 재생 시간(초, 1 이상) |
| `CONTENT_URL` | `VARCHAR(500)` | Y | - | 콘텐츠 경로 |
| `CREATED_AT`, `UPDATED_AT` | 일시 | N | 현재 시각 | |

`DEV_ASSIGNMENT` 개발 과제 (`NEWR/db/schema-h2.sql:55-66`, `ENT:67-81`)

| 컬럼 | 타입 | NULL | 기본값 | 설명 |
|---|---|---|---|---|
| `DEV_COURSE_ID` | `UUID` | N | - | 개발과정. FK → `DEV_COURSE(ID)` |
| `TITLE` | `VARCHAR(200)` | N | - | 제목 |
| `DESCRIPTION` | `TEXT` | N | - | 설명 |
| `MAX_SCORE` | `INTEGER` | N | `100` | 만점(1~1000) |
| `REQUIRED` | `BOOLEAN` | N | `TRUE` | 수료 조건 포함 여부 |
| `SORT_ORDER` | `INTEGER` | N | `1` | 정렬 순서. 유일 제약이 없다 |
| `CREATED_AT`, `UPDATED_AT` | 일시 | N | 현재 시각 | |

`DEV_EXAM` 개발 시험 (`NEWR/db/schema-h2.sql:69-81`, `ENT:83-98`)

| 컬럼 | 타입 | NULL | 기본값 | 설명 |
|---|---|---|---|---|
| `DEV_COURSE_ID` | `UUID` | N | - | 개발과정. FK → `DEV_COURSE(ID)` |
| `TITLE` | `VARCHAR(200)` | N | - | 제목 |
| `TIME_LIMIT_MIN` | `INTEGER` | N | - | 제한 시간(분) |
| `PASS_SCORE` | `INTEGER` | N | - | 합격 점수(0~100 백분율) |
| `MAX_ATTEMPTS` | `INTEGER` | N | `1` | 최대 응시 횟수 |
| `REQUIRED` | `BOOLEAN` | N | `TRUE` | 수료 조건 포함 여부(합격 필요) |
| `SORT_ORDER` | `INTEGER` | N | `1` | 정렬 순서. 유일 제약이 없다 |
| `CREATED_AT`, `UPDATED_AT` | 일시 | N | 현재 시각 | |

`DEV_EXAM_QUESTION` 개발 시험 문항 (`NEWR/db/schema-h2.sql:84-96`, `ENT:100-114`)

| 컬럼 | 타입 | NULL | 기본값 | 설명 |
|---|---|---|---|---|
| `DEV_EXAM_ID` | `UUID` | N | - | 개발 시험. FK → `DEV_EXAM(ID)` |
| `TYPE` | `VARCHAR(20)` | N | - | `QuestionType` |
| `QUESTION` | `TEXT` | N | - | 문항 |
| `CHOICES_JSON` | `VARCHAR`(H2), `JSONB`(PostgreSQL) | Y | - | 선택지(`MULTIPLE`) |
| `ANSWER` | `VARCHAR(500)` | Y | - | 정답(`MULTIPLE`, `SHORT`) |
| `POINTS` | `INTEGER` | N | - | 배점(1~100) |
| `SORT_ORDER` | `INTEGER` | N | - | 정렬 순서. `UNIQUE (DEV_EXAM_ID, SORT_ORDER)` |
| `CREATED_AT` | 일시 | N | 현재 시각 | `UPDATED_AT`은 없다 |

`DEV_SURVEY` 개발 설문 (`NEWR/db/schema-h2.sql:99-108`, `ENT:116-128`)

| 컬럼 | 타입 | NULL | 기본값 | 설명 |
|---|---|---|---|---|
| `DEV_COURSE_ID` | `UUID` | N | - | 개발과정. FK → `DEV_COURSE(ID)` |
| `TITLE` | `VARCHAR(200)` | N | - | 제목 |
| `REQUIRED` | `BOOLEAN` | N | `FALSE` | 수료 조건 포함 여부 |
| `SORT_ORDER` | `INTEGER` | N | `1` | 정렬 순서. 유일 제약이 없다 |
| `CREATED_AT`, `UPDATED_AT` | 일시 | N | 현재 시각 | |

`DEV_SURVEY_QUESTION` 개발 설문 문항 (`NEWR/db/schema-h2.sql:111-121`, `ENT:130-142`)

| 컬럼 | 타입 | NULL | 기본값 | 설명 |
|---|---|---|---|---|
| `DEV_SURVEY_ID` | `UUID` | N | - | 개발 설문. FK → `DEV_SURVEY(ID)` |
| `TYPE` | `VARCHAR(20)` | N | - | `SurveyQuestionType` |
| `QUESTION` | `VARCHAR(500)` | N | - | 문항 |
| `CHOICES_JSON` | `VARCHAR`(H2), `JSONB`(PostgreSQL) | Y | - | 선택지(`CHOICE`) |
| `SORT_ORDER` | `INTEGER` | N | - | 정렬 순서. `UNIQUE (DEV_SURVEY_ID, SORT_ORDER)` |
| `CREATED_AT` | 일시 | N | 현재 시각 | `UPDATED_AT`은 없다 |

### 3.2 관계

- 프로젝트와 개발과정은 1:1이다. 프로젝트를 생성할 때 함께 생성한다(`ENT:37`, `SYS:188-189`, `UNIQUE (PROJECT_ID)`).
- 차시, 과제, 시험, 설문은 프로젝트가 아니라 개발과정에 속한다(`DEV_COURSE_ID`). 경로는 프로젝트 아래에 있으므로 프로젝트 → 개발과정 → 항목의 순서로 소속을 확인해야 한다.
- 시험 문항은 시험에, 설문 문항은 설문에 속한다.
- 프로젝트와 과정은 서로를 참조한다. `COURSE_DEV_PROJECT.TARGET_COURSE_ID → COURSE.ID`(개정 대상), `COURSE.SOURCE_PROJECT_ID → COURSE_DEV_PROJECT.ID`(등록의 원본)이다(`NEWR/db/schema-h2.sql:581`, `592`, `SYS:198`).
- 개발 항목에는 일정(`due_at`, `open_at`, `close_at`)이 없다. 일정은 차수를 개설할 때 정한다(`ENT:14`).

### 3.3 스키마에서 확인한 것 (구현에 영향을 준다)

1. 값의 범위(1~1000, 0~100 등)를 지키는 검사 제약이 없다. 엔티티 정의서의 제약 줄에도 기본키, 외래키, 유일, 인덱스만 있다(`ENT:33`, `50`, `65`, `81`, `98`, `114`, `128`, `142`). 범위는 앱의 검증만 지킨다.
2. `DEV_COURSE.CODE`에는 유일 제약이 없다. 개정 프로젝트의 개발과정은 대상 과정과 같은 코드를 쓰므로 둘 수 없다. 코드 중복은 앱에서 확인하며(`ENT:43`), 같은 코드의 신규 프로젝트 둘을 동시에 생성하면 둘 다 저장될 수 있다.
3. 외래키에 삭제 연쇄가 없다(`NEWR/db/schema-h2.sql:581-591`). 프로젝트를 삭제하려면 시험 문항 → 설문 문항 → 시험 → 설문 → 과제 → 차시 → 개발과정 → 프로젝트의 순서로 삭제해야 한다.
4. 차시의 순서, 시험 문항의 순서, 설문 문항의 순서에는 유일 제약이 있다. 앱의 중복 확인을 통과한 두 요청이 동시에 저장하면 DB가 막고, NEW에서는 400 `COMMON_VALIDATION_FAILED`(필드 `body`, 사유 `COMMON_CONSTRAINT_VIOLATION`)가 된다(`NEW/common/web/GlobalExceptionHandler.java:176-180`). 두 차시의 순서를 서로 맞교환하려면 한 건씩 저장하므로 비어 있는 순서를 한 번 거쳐야 한다(v2도 같다).
5. 문항 테이블 둘에는 `UPDATED_AT`이 없다. 문항 엔티티에 `updatedAt`을 두지 않는다.
6. `CHOICES_JSON`은 H2에서 `VARCHAR`, PostgreSQL에서 `JSONB`이다. 공지 이력의 `BEFORE_DATA`가 같은 구성이며(`NEWR/db/schema-h2.sql:519`, `NEWR/db/schema.sql:519`), 엔티티의 문자열 필드를 `#{beforeData}`로 그대로 저장한다(`NEWR/mapper/notice/NoticeMapper.xml:132-151`). PostgreSQL 접속 URL에 `stringtype=unspecified`가 있어 문자열이 `JSONB`로 들어간다(`NEWR/application.yml:59`). 선택지도 같은 방식(엔티티의 필드는 `String choicesJson`)으로 저장할 수 있다. PostgreSQL에서 실행해 확인하지는 않았다.
7. `COURSE_DEVELOPER_ID`, `REVIEWER_ID`, `CREATED_BY`는 `USERS`를, `TARGET_COURSE_ID`는 `COURSE`를 참조한다. E2E 테스트는 프로젝트를 넣기 전에 그 행을 먼저 넣어야 한다. 공지의 매퍼 테스트는 `SET REFERENTIAL_INTEGRITY FALSE`로 외래키를 끄고 시작하지만(`NEWT/notice/repository/NoticeMapperTest.java:47-50`), 조인 값(담당자 이름, 등록된 과정 ID)을 확인하는 테스트는 그 행이 있어야 한다. ⑤에서 없는 사용자의 ID가 앱의 검증에서 걸러지지 않으면 외래키 위반(400 `COMMON_CONSTRAINT_VIOLATION`)이 된다.
8. DB에 기본값이 있지만 공지의 INSERT는 모든 컬럼을 적으므로(`NEWR/mapper/notice/NoticeMapper.xml:5-36`) 같은 방식이면 엔티티의 초기값이 저장된다. 엔티티의 초기값을 DB의 기본값과 같게 둔다(`status = DRAFT`, `maxScore = 100`, 과제와 시험의 `required = true`, 설문의 `required = false`, `maxAttempts = 1`, `sortOrder = 1`).

### 3.4 상태 enum과 전이

`DevProjectStatus`는 `DRAFT`, `DEVELOPING`, `REVIEWING`, `APPROVED`, `REJECTED`이다(`SPEC:1786`, `ENT:25`). 전이는 `SPEC:212`가 정한다.

| 전 | 후 | 계기 | 근거 |
|---|---|---|---|
| (없음) | `DRAFT` | ② 생성 | `SPEC:226-248`, `UC:96` |
| `DRAFT` | `DEVELOPING` | 개발 항목의 등록, 수정(자동) | `SPEC:212`, `SPEC:367` |
| `REJECTED` | `DEVELOPING` | ④ 수정, 개발 항목의 등록, 수정(자동) | `SPEC:212`, `SPEC:367` |
| `DRAFT`, `DEVELOPING`, `REJECTED` | `REVIEWING` | ⑦ 검수 요청 | `SPEC:212`, `SPEC:292-306` |
| `REVIEWING` | `APPROVED` | ⑧ 승인 | `SPEC:308-324` |
| `REVIEWING` | `REJECTED` | ⑨ 반려 | `SPEC:326-341` |
| `APPROVED` | (없음) | 종료 상태. 수정하려면 `targetCourseId`를 지정한 새 프로젝트로 개정한다 | `SPEC:212` |

- 삭제(⑥)는 `DRAFT`, `DEVELOPING`, `REJECTED`에서만 할 수 있다(`SPEC:287-290`).
- `REVIEWING`, `APPROVED`는 잠금 상태이다. 프로젝트의 기본 정보(④)와 개발 항목(⑪~㉕, ㉛㉜)을 변경할 수 없다.
- `DRAFT`인 프로젝트의 기본 정보를 수정(④)해도 `DRAFT`로 남는다. 명세의 자동 전환은 "첫 항목 등록"과 "`REJECTED`의 수정"뿐이다(`SPEC:212`).
- 개정 프로젝트는 항목이 복사된 채 `DRAFT`로 시작하고, 변경 없이 바로 검수를 요청할 수 있다(`DRAFT → REVIEWING`).
- 과정 등록(㉖)은 프로젝트의 상태를 변경하지 않는다. 등록한 뒤에도 `APPROVED`이다.

문항의 유형은 `QuestionType`(`MULTIPLE`, `SHORT`, `ESSAY`, `SPEC:1792`)과 `SurveyQuestionType`(`RATING`, `CHOICE`, `TEXT`, `SPEC:1794`)이다.

### 3.5 v2의 엔티티와 다른 점

| 항목 | v2 | NEW에서 |
|---|---|---|
| 클래스 이름과 위치 | `repository/entity`의 `CourseDevProject`, `DevCourse`, `DevLesson`, `DevAssignment`, `DevExam`, `DevExamQuestion`, `DevSurvey`, `DevSurveyQuestion` | `repository.dto`의 `{이름}Entity`(CLAUDE.md "이름") |
| 일시 | `OffsetDateTime`(`V2/development/repository/entity/CourseDevProject.java:37-49`) | `Instant` |
| 불리언 컬럼 | `is_required`(`V2R/mapper/development/DevAssignmentMapper.xml:11`, `18`, `32`) | `REQUIRED`. 필드는 v2도 `required`이다 |
| 숫자 필드 | `Integer`와 초기값(`maxScore = 100`, `sortOrder = 1`, `DevAssignment.java:28`, `34`) | NULL을 허용하지 않는 컬럼이므로 공지처럼 기본형과 초기값으로 둘 수 있다(`NEW/notice/repository/dto/NoticeEntity.java:35-38`) |
| 상태 판단 | Service가 enum을 비교한다(`OPEN_STATUSES`, `requireUnlocked`) | 엔티티에 상태를 묻는 메서드를 둔다(공지의 `isDraft()`, `NoticeEntity.java:57-70`) |
| 조인 값 | 엔티티에 없다. Service가 개발과정, 담당자 이름, 등록된 과정 ID를 따로 읽어 조립한다(`DevProjectService.java:91-99`) | 조회 SQL의 조인으로 읽어 엔티티의 필드에 담는다(8.3) |
| 매퍼 XML | `resultMap`, 소문자 SQL, `<include refid="columns"/>` | `resultType`, 대문자, 컬럼을 한 줄에 하나씩 |
| 이력 | 없다 | 없다. 이력 테이블이 없고 프로젝트 행에 "최근" 값(`reject_reason`, `submitted_at`, `reviewed_at`)만 남는다(`ENT:26-28`) |

## 4. 업무 규칙

명세의 규칙과 v2의 구현을 나란히 적는다. v2 열의 줄은 따로 적지 않으면 `V2/development/service/DevProjectService.java`(P)와 `V2/development/service/DevCurriculumService.java`(C), `V2/development/service/DevCurriculumSupport.java`(S)이다.

### 4.1 상태와 잠금

| 번호 | 규칙 | 명세 | v2 구현 |
|---|---|---|---|
| R1 | `REVIEWING`, `APPROVED`에서는 ④, ⑪~㉕, ㉛㉜가 400 `COMMON_INVALID_STATE`이다 | 2장의 각 API, `SPEC:147-166` | `S.requireUnlocked`(87-91). 호출은 `P.update`(161), `C.unlocked`(516-520) |
| R2 | 개발 항목을 등록, 수정하면 `DRAFT`, `REJECTED`인 프로젝트가 `DEVELOPING`이 된다 | `SPEC:212`, `SPEC:367` | `C.editable`(527-530) → `C.startDeveloping`(532-537). 등록, 수정뿐 아니라 삭제에서도 전환한다. 가져오기는 저장할 행이 있을 때 전환한다(`C.importRows` 439-441) |
| R3 | `REJECTED`인 프로젝트의 기본 정보를 수정하면 `DEVELOPING`이 된다. `DRAFT`는 그대로이다 | `SPEC:212` | `P.update`(169-171) |
| R4 | 검수 요청은 `DRAFT`, `DEVELOPING`, `REJECTED`에서만 한다 | `SPEC:292-306` | `P.OPEN_STATUSES`(63-64), `P.submit`(209-211) |
| R5 | 승인, 반려는 `REVIEWING`에서만 한다 | `SPEC:308-341` | `P.review`(255-257) |
| R6 | 삭제는 과정을 등록하지 않은 `DRAFT`, `DEVELOPING`, `REJECTED` 프로젝트만 한다 | `SPEC:180`, `SPEC:287-290` | `P.delete`(195-197). 상태와 등록 여부를 한 조건으로 확인한다 |
| R7 | 담당자 지정은 `APPROVED`에서만 할 수 없다 | `SPEC:274-285` | `P.assign`(180-182). `REVIEWING`에서는 지정할 수 있다 |
| R8 | 과정 등록은 `APPROVED`에서만 한다 | `SPEC:523-539` | `P.publishCourse`(247-249) |

과정을 등록한 프로젝트는 항상 `APPROVED`이다. 등록은 `APPROVED`에서만 할 수 있고(R8) `APPROVED`에서 다른 상태로 가는 전이가 없기 때문이다. 그래서 R6의 "과정을 등록하지 않은"은 상태 조건(`APPROVED`가 아님)에 이미 포함된다.

### 4.2 프로젝트 생성

| 번호 | 규칙 | 명세 | v2 구현 |
|---|---|---|---|
| R9 | 프로젝트와 개발과정을 한 트랜잭션에서 함께 생성한다. 상태는 `DRAFT`이다 | `SPEC:246`, `UC:96` | `P.create`(127-140) |
| R10 | `COURSE_DEVELOPER` 역할 사용자가 생성하면 본인이 과정 개발자가 되고, `COURSE_DEV_MANAGER` 역할 사용자가 생성하면 지정하지 않는다 | `SPEC:247` | `P.create`(108, 130). `access.asDeveloper("dev_project:create")`가 참이면 본인을 지정한다. 두 역할을 함께 가진 사용자는 본인이 지정된다 |
| R11 | 생성자를 기록한다 | `ENT:29` | `P.create`(131) |
| R12 | 신규 개발의 과정 코드는 기존 과정, 다른 개발과정의 코드와 같을 수 없다(400 `COMMON_DUPLICATE_CODE`) | `SPEC:231`, `SPEC:78`, `ENT:43` | `P.create`(124-126). `devCourseMapper.countByCode(code) > 0 \|\| courses.existsByCode(code)`. 과정은 버전과 상태를 가리지 않는다(`V2R/mapper/course/CourseMapper.xml:90-92`) |
| R13 | 개정의 과정 코드는 대상 과정의 코드와 같아야 한다 | `SPEC:231`, `ENT:43` | `P.create`(121-123). 필드 `course.code`의 검증 오류. 개정은 다른 개발과정과의 중복을 확인하지 않는다 |
| R14 | 개정 대상 과정이 없으면 404, `DEPRECATED`이면 400 `COMMON_INVALID_STATE`이다 | `SPEC:226-248`, `UC:109` | `P.create`(114-120) |
| R15 | 개정 프로젝트는 대상 과정의 표준 구성(차시, 과제, 시험과 문항, 설문과 문항)을 복사한 상태로 시작한다 | `SPEC:248`, `UC:108` | `S.copyFromCourse`(121-180). 새 ID로 복사하고 값과 정렬 순서는 그대로이다. 선택지는 JSON 문자열을 그대로 옮긴다(156, 175) |
| R16 | 과정 코드와 개정 대상은 생성한 뒤 변경할 수 없다 | `SPEC:226-248`, `SPEC:258-272` | 수정 요청 DTO에 두 필드가 없다(`V2/development/service/dto/CourseDevProjectUpdateRequest.java:17-23`) |

### 4.3 담당자 지정

| 번호 | 규칙 | 명세 | v2 구현 |
|---|---|---|---|
| R17 | 과정 개발자는 `COURSE_DEVELOPER`, 검수자는 `COURSE_DEV_MANAGER` 역할을 가진 활성 사용자만 지정할 수 있다. null이면 비운다 | `SPEC:274-285`, `SPEC:1536`, `ENT:23-24` | `P.assign`(183-184) → `UserDirectory.requireAssignable`(`V2/identity/service/UserDirectory.java:87-98`). 없는 사용자와 `ACTIVE`가 아닌 사용자, 역할이 없는 사용자를 각각 필드의 검증 오류로 반환한다 |
| R18 | 지정한 뒤 역할을 회수하면 기존 지정은 남지만 권한이 없어 담당 기능을 쓸 수 없고 새로 지정할 수도 없다 | `SPEC:1536` | 따로 구현한 것이 없다. 권한 확인(403)과 R17의 결과이다 |

v2는 변경하지 않는 쪽의 담당자도 매번 다시 검증한다. 과정 개발자의 역할이 회수된 프로젝트에서 검수자만 변경하려 해도, 요청의 `courseDeveloperId`에 기존 값을 그대로 담으면 오류가 반환된다.

### 4.4 검수

| 번호 | 규칙 | 명세 | v2 구현 |
|---|---|---|---|
| R19 | 완결성: 차시 1건 이상, 모든 시험은 문항 1건 이상이고 `MULTIPLE` 문항은 선택지와 정답이 있어야 하며, 모든 설문은 문항 1건 이상이다. 위반하면 400 `COMMON_VALIDATION_FAILED`이고 `errors`에 항목별 사유를 담는다 | `SPEC:304`, `SPEC:76`, `UC:157` | `P.checkCompleteness`(267-291). 상태 확인(209-211)이 완결성 확인(212-215)보다 먼저이다. 위반을 모두 모아 한 번에 반환한다 |
| R20 | 검수 요청이 성공하면 `status = REVIEWING`, `submitted_at`을 기록하고 이전 `reject_reason`을 비운다 | `SPEC:305` | `P.submit`(216-219) |
| R21 | 과정 개발자는 자신의 프로젝트를 승인할 수 없다(403 `COMMON_FORBIDDEN`) | `SPEC:1554`, `SPEC:95`, `UC:169` | `P.approve`(228-230). 현재 사용자의 ID가 `course_developer_id`와 같으면 403이다. 상태 확인보다 먼저이다 |
| R22 | 승인하면 `status = APPROVED`, `reviewed_at`을 기록한다 | `SPEC:323` | `P.review`(258-261) |
| R23 | 반려하면 `status = REJECTED`, `reject_reason`, `reviewed_at`을 기록한다. 사유는 필수(1~500자)이다 | `SPEC:326-341`, `UC:181` | `P.reject`(235-238), `P.review`(258-261) |
| R24 | 승인 의견(`comment`, 0~500자)을 받는다 | `SPEC:308-324` | 길이만 검증하고 저장하지 않는다. 저장할 컬럼이 없다(`P` 224, `ENT:16-33`) |

`MULTIPLE` 문항의 완결성 위반은 정상적인 경로로는 생기지 않는다. 문항을 등록, 수정, 가져올 때 같은 규칙(R28)을 이미 확인하고, 개정의 복사 원본도 승인을 거친 과정이기 때문이다. 명세에 있는 규칙이므로 구현하되, Service 테스트는 매퍼의 반환값으로 그런 문항을 꾸며야 한다.

### 4.5 개발 항목

| 번호 | 규칙 | 명세 | v2 구현 |
|---|---|---|---|
| R25 | 경로의 하위 ID는 그 프로젝트의 것이어야 한다. 아니면 없는 항목과 동일한 404이다 | `SPEC:1556` | `C.lesson`, `assignment`, `exam`, `survey`(539-557)는 `devCourseId`를 비교하고, `C.examQuestion`(559-563)은 시험의 소속을 확인한 뒤 문항의 `devExamId`를 비교한다 |
| R26 | 차시의 순서는 개발과정 안에서 겹칠 수 없다(400 `COMMON_VALIDATION_FAILED`) | `SPEC:355`, `SPEC:363` | `C.apply`(138-148). 자신을 뺀 차시와 비교하며 등록과 수정 모두 확인한다. 필드 `sortOrder` |
| R27 | 시험 문항의 순서는 시험 안에서 겹칠 수 없다 | `SPEC:452-467` | `C.apply`(253-257) |
| R28 | 시험 문항의 유형 규칙. `MULTIPLE`은 선택지 2~10개(각 1~500자)와 1~선택지 수의 정답, `SHORT`는 1~500자의 정답이 필요하다. `ESSAY`는 선택지와 정답이 필요 없다 | `SPEC:452-467` | `QuestionRules.checkQuestion`(`V2/common/QuestionRules.java:29-48`). 유형 규칙의 위반과 순서 중복을 모아 한 번에 반환한다(`C.apply` 252-260) |
| R29 | 유형이 쓰지 않는 값은 저장하지 않는다. 선택지는 `MULTIPLE`(설문은 `CHOICE`)일 때만, 정답은 `ESSAY`가 아닐 때만 저장하고 정답의 앞뒤 공백을 제거한다 | 명세에 없다. 엔티티 정의서는 "선택지(MULTIPLE)", "정답(MULTIPLE, SHORT)"이라고 적는다(`ENT:108-109`, `ENT:138`) | `C.fill`(265-273), `C.saveQuestions`(336) |
| R30 | 설문은 문항과 함께 등록한다. 문항은 1~50개이고 `CHOICE` 문항은 선택지 2~10개가 필요하며, 문항의 순서는 설문 안에서 겹칠 수 없다 | `SPEC:485-502` | `C.createSurvey`(277-288), `C.checkSurveyQuestions`(312-327). 순서는 요청 안에서만 비교한다 |
| R31 | 설문을 수정하면 문항 전체를 교체한다 | `SPEC:504-513` | `C.updateSurvey`(291-301). 기존 문항을 모두 삭제하고 새로 등록하므로 문항의 ID가 새로 생성된다 |
| R32 | 시험을 삭제하면 문항도, 설문을 삭제하면 문항도 함께 삭제한다 | `SPEC:447`, `SPEC:518` | `C.deleteExam`(213-218), `C.deleteSurvey`(304-309). 문항을 먼저 삭제한다 |
| R33 | 과제, 시험, 설문의 순서는 겹쳐도 된다 | 중복 금지가 적혀 있지 않고 DB에도 유일 제약이 없다 | 확인하지 않는다 |
| R34 | 기본값. 과제의 만점은 100, 과제와 시험의 `required`는 true, 설문의 `required`는 false이다 | `SPEC:385-398`, `SPEC:416-431`, `SPEC:485-502`, `ENT:75-76`, `ENT:93`, `ENT:123` | 등록은 null이면 기본값을 넣는다(`C` 158-159, 193, 283). 수정 요청은 `maxScore`, `isRequired`가 필수이다 |

### 4.6 계산과 표시

| 번호 | 규칙 | 명세 | v2 구현 |
|---|---|---|---|
| R35 | `counts`는 차시, 과제, 시험, 시험 문항, 설문, 설문 문항의 건수이다 | `SPEC:254` | `S.Curriculum.counts`(74-78). 모든 항목을 읽어 메모리에서 센다 |
| R36 | `totalDurationSec`은 차시의 `durationSec`의 합이다 | `SPEC:255` | `S.Curriculum.totalDurationSec`(80-82). `long`이다 |
| R37 | `publishedCourseId`는 그 프로젝트로 등록한 과정의 ID이고 없으면 null이다 | `SPEC:256` | `CourseLookup.publishedCourseId`(`V2/course/service/CourseLookup.java:36-38`) → `SELECT id FROM course WHERE source_project_id = #{sourceProjectId} ORDER BY published_at LIMIT 1`(`V2R/mapper/course/CourseMapper.xml:102-104`) |
| R38 | 담당자는 `{userId, name}`으로 응답한다 | `SPEC:214-224` | `P.assignee`(317-320). 사용자를 ID로 모아 읽는다(`UserDirectory.byIds`, `V2/identity/service/UserDirectory.java:60-66`) |
| R39 | 가져오기 결과의 `errorRows`는 오류가 있는 행의 수, `validRows`는 `totalRows - errorRows`이다 | `SPEC:147-166` | `ImportResult.of`(`V2/common/ImportResult.java:44-48`) |

### 4.7 동시성

- 명세에는 과정 개발의 잠금 규정이 없다. 비관적 잠금은 수강 신청에만 정해져 있다(`SPEC:1775-1777`).
- v2에는 잠금도 상태 조건도 없다. 프로젝트의 저장은 `WHERE id = #{id}`뿐이고 모든 컬럼을 저장한다(`V2R/mapper/development/CourseDevProjectMapper.xml:29-42`). 두 요청이 같은 프로젝트를 동시에 변경하면 나중의 저장이 앞의 결과를 덮는다(예: 승인과 반려를 동시에 요청하면 둘 다 성공한다).
- NEW의 기준은 조회했을 때의 상태를 조건으로 저장하는 것이다. 공지는 `update(notice, expectedStatus)`가 `WHERE ID = #{notice.id} AND STATUS = #{expectedStatus}`로 저장하고(`NEWR/mapper/notice/NoticeMapper.xml:40-52`) 변경된 행이 0이면 `invalidState`를 던진다. 프로젝트의 수정, 지정, 검수 요청, 승인, 반려, 삭제, 자동 전환에 같은 방식을 쓴다.
- 그래도 남는 경우가 하나 있다. 상태가 `DEVELOPING`인 프로젝트에서 항목의 변경과 검수 요청이 동시에 처리되면, 항목의 변경은 프로젝트 행을 저장하지 않으므로 상태 조건에 걸리지 않고 검수 요청이 끝난 뒤에 커리큘럼이 변경될 수 있다. v2도 같다. 막으려면 항목을 변경할 때마다 프로젝트 행을 상태 조건으로 저장하거나 행을 잠가야 한다(10장 16).
- 순서의 중복 확인과 코드의 중복 확인은 조회한 뒤 저장하는 방식이라 동시 요청에는 완전하지 않다. 순서는 DB의 유일 제약이 막고(3.3의 4), 코드는 막는 것이 없다(3.3의 2).

### 4.8 시스템 처리, 이력, 알림

- 시스템 처리(7장)에는 과정 개발에 해당하는 것이 없다. 수료 판정, 수강 기간 만료, 시험 만료 자동 제출, 대기자 승급의 네 가지뿐이다(`SPEC:1759-1777`).
- 이력 테이블이 없다. 변경 이력을 남기지 않는다.
- 명세는 알림을 세 곳에 적는다. 검수 요청 시 검수자에게(`SPEC:306`), 승인 시 과정 개발자와 등록 권한자에게(`SPEC:324`), 반려 시 과정 개발자에게(`SPEC:341`)이다. v2는 모두 생략하고 주석만 남겼다(`P` 220, 262).
- 명세는 대량 추출의 감사 로그를 적는다(`SPEC:144`). v2는 생략했다(`C` 494).
- NEW와 BASIC의 `src/main/java`에는 알림, 감사 로그, 이벤트의 구현도 자리를 표시한 주석도 없다(검색으로 확인했다). CLAUDE.md는 "이벤트 발송은 자리만 표시해 두었다"고 적지만 코드에서 그 표시를 찾지 못했다.

## 5. v2와 현재 명세의 차이

이식할 때는 명세를 따른다(RULES.md "설계 문서와 다르면 설계 문서를 따른다").

### 5.1 v2가 명세와 다른 것

| 번호 | 무엇이 | v2 | 명세(NEW가 따를 것) |
|---|---|---|---|
| 1 | 오류 응답 | 접두어 없는 코드(`VALIDATION_FAILED`, `INVALID_STATE`, `DUPLICATE_CODE`), `errors[]`는 `{field, reason}`, `details` 없음, 404에 찾으려던 ID 없음(`ApiException.notFound()`) | `COMMON_` 접두어, `{code, message, details, errors[]}`, `errors[]`는 `{field, value, code, reason}`, 404의 `details`는 찾으려던 ID(`SPEC:45-110`) |
| 2 | 범위의 판단 방식 | 그 권한을 준 역할로 판단한다. 전체는 `COURSE_DEV_MANAGER`가 그 권한을 줄 때, 담당은 `COURSE_DEVELOPER`가 그 권한을 주고 본인이 지정되어 있을 때이다(`V2/security/Access.java:25-38`, `48-50`, `84-86`) | 권한은 모든 역할의 합집합으로만 확인하고, 범위는 따로 판단한다. 전체는 `COURSE_DEV_MANAGER`를 보유했는지, 담당은 `course_developer_id`로 지정되어 있는지이다. 권한이 어느 역할에서 왔는지는 따지지 않는다(`SPEC:1540`) |
| 3 | 범위 유형의 역할이 없을 때 | 403이다. 단건은 `outOfScope(false)`(`Access.java:99-101`), 목록은 `P.list`(78-81), 생성은 `P.create`(108-111) | 권한이 있으면 403이 아니다. 단건은 없는 대상과 동일한 404, 목록은 빈 목록이다(`SPEC:1544`, `SPEC:124`). 생성에는 범위 판단이 없다(`SPEC:1554`) |
| 4 | 불리언 이름 | 요청, 응답, 추출 파일의 열이 `isRequired`, 컬럼이 `is_required` | `required`, `REQUIRED`(`SPEC:385-398` 등, `ENT:76`) |
| 5 | 삭제에서의 자동 전환 | 항목을 삭제해도 `DRAFT`, `REJECTED`가 `DEVELOPING`이 된다(`C` 135, 180, 215, 247, 306) | "등록, 수정 공통"이라고 적혀 있다(`SPEC:367`). 삭제는 해석이 필요하다(10장 9) |
| 6 | 추출, 가져오기의 형식 | csv만 지원한다. `format`이 누락된 경우 csv이고 `csv`가 아닌 값(`xlsx` 포함)은 400이다(`V2/common/CsvFiles.java:29-44`). 가져오기도 `.csv`만 받는다 | `xlsx`(기본), `csv`. 가져오기도 xlsx 또는 csv(`SPEC:130-166`) |
| 7 | 정렬 | 단일 값 `sort`. 세 필드의 양방향을 문자열로 해석하고 기본은 `createdAt,desc`이다(`P` 61-62, 87, `V2/common/SortablePageRequest.java:19-37`) | 허용 필드는 createdAt, updatedAt, title이고 그 밖은 400이다(`SPEC:33`, `SPEC:214-224`). 기본 정렬은 적혀 있지 않다. NEW는 허용 조합을 enum으로 정한다(8.4) |
| 8 | 목록 응답의 필드 | `publishedCourseId`를 목록에도 포함하고, `counts`와 `totalDurationSec`은 값이 없으면 생략한다(`V2/development/service/dto/CourseDevProjectResponse.java:45-51`) | 세 필드는 ③에만 적혀 있다(`SPEC:250-256`) |
| 9 | ⑧의 본인 승인 403 | 메시지를 따로 적은 403이고 `details`가 없다(`P` 229) | `COMMON_FORBIDDEN`이고 `details.permission`은 권한이 없는 경우에만 담는다(`SPEC:95`). 메시지는 코드에서 정해진다(8.5) |
| 10 | ⑤의 필수 | 키의 누락과 null을 구분하지 않는다. 검증 애너테이션이 없다(`V2/development/service/dto/CourseDevProjectAssignRequest.java:15-17`) | 두 필드 모두 필수이고 null이면 비운다(`SPEC:274-285`). 10장 11 |
| 11 | 알림, 감사 로그 | 생략(4.8) | 명세에 있다(`SPEC:306`, `324`, `341`, `144`). 10장 15 |
| 12 | ㉖의 범위 | 프로젝트의 범위를 판단하지 않는다(`P` 241-246) | 시스템 설계서의 표는 "전체"이다(`SYS:238`). API 정의서의 6.2에는 ㉖에 관한 문장이 없다. 10장 4 |
| 13 | 가져오기 `commit`의 오류 필드 | `rows[행].필드`(`C` 435-438) | `errors[]`의 모양이 가져오기 응답(`row`, `field`, `reason`)과 오류 응답(`field`, `value`, `code`, `reason`)의 두 가지인데 `commit`의 400이 어느 쪽인지 적혀 있지 않다(`SPEC:147-166`). 10장 3 |

2번과 3번은 결과가 다른 사용자가 있다.

- `COURSE_DEVELOPER`와 `COURSE_DEV_MANAGER`를 함께 가진 사용자. v2에서는 `dev_curriculum:create`를 `COURSE_DEV_MANAGER`가 주지 않으므로 전체 범위가 아니고, 본인이 지정된 프로젝트의 커리큘럼만 변경할 수 있다. 명세에서는 권한이 있고(과정 개발자 역할) 전체 범위 역할을 보유하므로(검수자 역할) 모든 프로젝트의 커리큘럼을 변경할 수 있다. 차수 영역의 같은 경우를 명세가 예로 든다(`SPEC:1602`).
- 권한은 있지만 두 역할이 모두 없는 사용자(직접 구성한 역할). v2에서는 403, 명세에서는 목록은 빈 목록이고 단건은 404이며 생성은 할 수 있다.

### 5.2 v2가 명세와 일치하는 것 (업무 로직을 그대로 가져온다)

- 상태 전이와 잠금(R1, R3~R8), 생성의 코드 규칙과 개정의 복사(R9~R16), 담당자 지정의 검증(R17), 완결성(R19)과 검수의 처리(R20~R23), 항목의 소속 확인(R25), 순서의 중복 확인(R26, R27, R30), 문항의 유형 규칙(R28), 문항을 포함한 삭제(R32), 설문 문항의 전체 교체(R31), 계산(R35~R37).

### 5.3 명세가 정하지 않았고 v2가 정한 것 (그대로 따를지 정한다)

| 무엇을 | v2 | 위치 |
|---|---|---|
| 목록의 기본 정렬과 2차 기준 | `createdAt,desc`, 같은 값이면 `p.id` 오름차순 | `P` 87 |
| `keyword`가 찾는 방식 | 프로젝트명, 과정명, 과정 코드의 부분 일치(대소문자 무시). 길이는 `@Size(min = 1, max = 50)` | `V2R/mapper/development/CourseDevProjectMapper.xml:66-68`, `V2/development/service/dto/CourseDevProjectSearchRequest.java:21-22` |
| 개정에서 과정 코드가 다를 때 | 필드 `course.code`의 검증 오류 | `P` 121-123 |
| 검수 요청의 확인 순서 | 상태 → 완결성 | `P` 209-215 |
| 승인의 확인 순서 | 본인 승인 → 상태 | `P` 228-231 |
| 완결성 오류의 필드 이름 | `lessons`, `exams[i].questions`, `exams[i].questions[j]`, `surveys[i].questions` | `P` 267-291 |
| 승인의 본문 | 생략할 수 있다 | `V2/development/rest/CourseDevProjectController.java:83` |
| 항목 변경의 확인 순서 | 프로젝트의 범위 → 잠금 → 자동 전환 → 항목의 소속 → 입력의 업무 검증 | `C` 516-530, 539-563 |
| 유형이 쓰지 않는 값의 저장 | 저장하지 않는다(R29) | `C` 265-273, 336 |
| 수정에서 문항의 유형 변경 | 할 수 있다 | `C` 234-242, `scripts/smoke.py:274-276` |
| 설문 문항 응답의 필드 | `id`, `type`, `question`, `choices`, `sortOrder` | `V2/development/service/dto/DevSurveyQuestionResponse.java:19-27` |
| 목록의 순서 | 모든 항목과 문항이 `sort_order, id` 순 | `V2R/mapper/development`의 각 XML |
| 가져오기 파일의 열, 행 번호 | 2장 ㉛㉜에 적었다 | `C` 347, 376, 424 |
| 가져오기의 확인 순서 | `mode` → 프로젝트의 범위와 잠금(`validate`에서도) → 시험의 소속 → 파일 → 행 | `C` 349-356, 378-385, 418-444 |
| 가져오기의 순서 중복 | 저장된 것과 파일의 앞선 행 모두와 비교한다 | `C` 354-362, 383-401 |
| 추출 파일의 구성과 이름 | 2장 ㉝에 적었다 | `C` 466-496 |

### 5.4 v2의 구현 방식이 NEW의 기준과 다른 것

기능은 같고 작성 방식만 다르다. NEW의 기준(CLAUDE.md, 공지 모듈)으로 다시 작성한다.

| v2 | NEW의 기준 |
|---|---|
| 권한 선언이 없는 내부 컴포넌트가 여러 Service에 주입된다. `DevCurriculumSupport`(`S` 40-46), `UserDirectory`, `CourseLookup`, `CourseCurriculumReader`, `Access` | Service가 주입받는 것은 자기 모듈의 매퍼, 다른 모듈의 Service, 자기 모듈의 `{Entity}AccessChecker`뿐이다. 다른 모듈에는 권한을 선언한 Service의 공개 메서드로 묻는다(`SPEC:119`) |
| 범위 판단이 예외를 던진다(`access.requireProjectAccess`) | 판단은 boolean만 반환하고 응답은 Service의 본문이 던진다 |
| Controller에 `@Valid`를 붙이고 Service에는 검증이 없다 | Service의 클래스에 `@Validated`, 요청 객체에 `@Valid`, ID에 `@NotNull` |
| Service가 `new ApiException(...)`, `ApiException.invalidState("문장")`을 직접 쓴다 | `{Entity}Exceptions`가 생성한다. 메시지는 오류 코드로 메시지 파일에서 찾는다 |
| 요청, 응답 DTO에 `@AllArgsConstructor`, 응답 DTO에 `from(...)` | 붙이지 않는다. 변환은 Service의 private static 메서드가 한다 |
| 매퍼가 `Optional`을 반환하고 default 메서드에서 수정 일시를 넣는다(`V2/development/repository/CourseDevProjectMapper.java:21-30`). 메서드 이름은 `findById`, `search`, `countSearch`, `deleteById` | `selectById`(없으면 null), `selectList`, `selectCount`, `delete`. default 메서드를 두지 않는다 |
| 매퍼 XML의 `resultMap`, 소문자 SQL, `ORDER BY ${p.orderBy}` | `resultType`, 대문자 SQL, 정렬은 `<choose>` |
| 프로젝트의 저장이 모든 컬럼을 상태 조건 없이 저장한다 | 변경되는 컬럼만, 조회했을 때의 상태를 조건으로 저장한다 |
| 표시용 값을 ID로 모아 다시 읽는다(`P` 91-97) | 조회 SQL에서 조인해 함께 읽는다 |
| 시험과 설문마다 문항을 따로 읽는다(`S.load` 98-107) | 규칙은 없지만 개발과정의 문항을 한 번에 읽을 수 있다(8.4) |
| Service가 `ResponseEntity<byte[]>`를 반환하고(`C` 468) `jakarta.validation.Validator`를 주입받는다(`C` 99) | 공통 기반의 결정에 따른다(7.5) |
| 일시가 `OffsetDateTime`, 현재 사용자가 `access.myId()` | `Instant`, `UserContextUtil.getCurrentUserId()` |

### 5.5 명세와 NEW의 기준이 서로 다른 곳

v2와 무관하다. 기준의 순서(CLAUDE.md, 공지 모듈)를 따르되 구현하는 쪽이 알고 있어야 한다.

| 명세 | NEW의 기준 | 이 범위에서 해당하는 곳 |
|---|---|---|
| PUT은 수정할 수 있는 모든 필드를 담아야 하고 하나라도 누락되면 400이다. 값이 없는 선택 필드는 `null`로 적는다(`SPEC:19`) | API 요청 시 누락된 선택 필드는 기본값이나 null로 저장한다(CLAUDE.md "요청 DTO의 기본값"). 공지의 수정은 선택 필드가 누락된 요청을 받는다(`NEWT/notice/NoticeE2ETest.java:175-183`) | ④, ⑫, ⑮, ⑱, ㉑, ㉔ |
| Controller는 토큰 인증과 입력 검증을 맡는다(`SPEC:117`) | 요청 객체의 검증은 Service에서 한다 | 전부 |
| 권한 선언은 `@RequirePermission` 또는 공개 가운데 하나이다(`SPEC:121`) | 모든 공개 메서드에 `@RequirePermission`을 붙인다. 공개를 선언하는 수단이 NEW에 없다 | identity에 묻는 메서드(10장 1) |
| `COMMON_INVALID_STATE`의 `details`는 "-"이다(`SPEC:77`) | 공지는 대상의 ID를 담는다(`NEW/notice/common/NoticeExceptions.java:24-26`) | 상태 오류 전부 |
| 응답 DTO는 엔티티당 `{Entity}Response` 하나이다(`SPEC:17`) | 같다. 다만 명세가 ID만 응답하는 API(⑪, ⑭, ⑰, ⑳, ㉓)와 동작의 결과만 응답하는 API(⑦, ⑧, ⑨)를 정하고 있어 그 응답의 DTO가 따로 필요하다 | 8.3 |

## 6. 접근 제어 정리

### 6.1 판단의 기준

명세의 두 단계(`SPEC:1540-1556`)를 NEW의 방식(CLAUDE.md "접근 제어")으로 옮기면 다음과 같다.

- 1단계 권한: Service의 공개 메서드에 `@RequirePermission`을 붙인다. 모든 역할의 권한을 합쳐 판단하고, 없으면 403 `COMMON_FORBIDDEN`(`details.permission`)이다.
- 2단계 데이터 접근: `CourseDevProjectAccessChecker`가 boolean으로 답하고 응답은 Service의 본문이 던진다.
  - 전체 범위: `COURSE_DEV_MANAGER` 역할을 보유했는지(`UserContextUtil.getCurrentUser().hasRole(Roles.COURSE_DEV_MANAGER)`, `NEW/security/Roles.java:9`, `NEW/security/CurrentUser.java:50-52`). 역할을 직접 확인하는 것은 이것뿐이다.
  - 담당 범위: 현재 사용자의 ID가 프로젝트의 `course_developer_id`와 같은지. 역할은 확인하지 않는다(`SPEC:1540`).
  - 조회(`canRead`)와 변경(`canWrite`)의 범위는 같다. 명세는 조회, 수정, 설계, 검수 요청을 같은 범위로 적는다(`SPEC:1551`, `SPEC:1554`).
  - 검수자로 지정된 것(`reviewer_id`)만으로는 범위가 생기지 않는다. 기준 필드는 `course_developer_id` 하나이다(`SPEC:1540`, `SPEC:1551`). `reviewer_id`는 목록의 `mine` 조건과 표시에만 쓰인다.
- 범위 밖: 없는 프로젝트와 동일한 404 `COMMON_NOT_FOUND`(`details.courseDevProjectId`)이다. 두 경우 모두 같은 메서드(`CourseDevProjectExceptions.notFound(courseDevProjectId)`)로 생성한다.
- 다른 모듈에 물을 것이 없다. 담당자가 자기 테이블의 컬럼이라 `CourseDevProjectAccessChecker`는 다른 Service를 주입받지 않는다. 공지의 `NoticeAccessChecker`가 `ClassService`에 묻는 것(`NEW/notice/service/NoticeAccessChecker.java:26`, `56`)과 다르다.

### 6.2 API별 정리

| API | (권한 확인) | (데이터 접근 판단) | (범위 밖 응답) |
|---|---|---|---|
| ① 목록 | `dev_project:read` | 조회 조건을 현재 사용자의 범위로 한정한다(6.3) | 오류 없음. 범위 안의 프로젝트가 없으면 빈 목록 |
| ② 생성 | `dev_project:create` | 없다. 아직 대상이 없고 명세가 생성에 범위를 두지 않는다(`SPEC:1554`) | - |
| ③ 상세 | `dev_project:read` | `canRead(project)` | 404 `courseDevProjectId` |
| ④ 수정 | `dev_project:update` | `canWrite(project)` | 404 |
| ⑤ 지정 | `dev_project:assign` | `canWrite(project)` | 404 |
| ⑥ 삭제 | `dev_project:delete` | `canWrite(project)` | 404 |
| ⑦ 검수 요청 | `dev_project:submit` | `canWrite(project)` | 404 |
| ⑧ 승인 | `dev_project:approve` | `canWrite(project)`. 그리고 현재 사용자가 그 프로젝트의 과정 개발자이면 403이다(R21) | 404. 본인 승인은 403 `COMMON_FORBIDDEN`(`details.permission` 없음) |
| ⑨ 반려 | `dev_project:reject` | `canWrite(project)` | 404 |
| ⑩ 커리큘럼 조회 | `dev_curriculum:read` | `canRead(project)` | 404 |
| ⑪ ⑭ ⑰ ㉓ 등록 | `dev_curriculum:create` | `canWrite(project)` | 404 |
| ⑳ 문항 등록 | `dev_curriculum:create` | `canWrite(project)`, 시험이 그 프로젝트의 것인지 | 404 `courseDevProjectId`, 404 `devExamId` |
| ⑫ ⑮ ⑱ ㉔ 수정 | `dev_curriculum:update` | `canWrite(project)`, 항목이 그 프로젝트의 것인지 | 404 `courseDevProjectId`, 404 항목의 ID |
| ㉑ 문항 수정 | `dev_curriculum:update` | `canWrite(project)`, 시험의 소속, 문항이 그 시험의 것인지 | 404 `courseDevProjectId`, `devExamId`, `devExamQuestionId` |
| ⑬ ⑯ ⑲ ㉕ 삭제 | `dev_curriculum:delete` | 수정과 같다 | 수정과 같다 |
| ㉒ 문항 삭제 | `dev_curriculum:delete` | ㉑과 같다 | ㉑과 같다 |
| ㉛ 차시 가져오기 | `dev_curriculum:import` | `canWrite(project)` | 404 |
| ㉜ 문항 가져오기 | `dev_curriculum:import` | `canWrite(project)`, 시험의 소속 | 404 `courseDevProjectId`, `devExamId` |
| ㉝ 추출 | `dev_curriculum:export` | `canRead(project)` | 404 |
| (㉖) 과정 등록 | `course:publish` | 정해지지 않았다(10장 4). v2는 판단하지 않는다 | 판단하면 404 |

- 하위 ID의 검증(`SPEC:1556`): 차시, 과제, 시험, 설문은 `DEV_COURSE_ID`가 그 프로젝트의 개발과정 ID와 같은지, 문항은 `DEV_EXAM_ID`가 경로의 `devExamId`와 같은지 확인한다. 아니면 없는 항목과 동일한 404이며 `details`는 그 단계에서 찾으려던 ID이다(`devLessonId`, `devAssignmentId`, `devExamId`, `devExamQuestionId`, `devSurveyId`).
- 실행 순서는 권한 확인 → 요청 객체 검증 → 데이터 접근 확인(프로젝트, 하위 항목의 소속) → 업무 규칙(잠금, 순서 중복, 유형 규칙)이다(CLAUDE.md "검증"). 그래서 권한이 없으면 입력 오류가 있어도 403이고, 범위 밖의 프로젝트는 잠금 상태여도 404이다.

### 6.3 목록 API의 조회 조건 한정

①만 목록 API이다. 공지의 방식(`NEW/notice/service/NoticeService.java:64-77`, `NEWR/mapper/notice/NoticeMapper.xml:78-93`)을 따른다.

- Service의 `createQueryCriteria`가 조회 조건 객체(`CourseDevProjectQueryCriteria`)를 생성한다. 전체 범위가 아니면 `developerId`에 현재 사용자의 ID를 넣는다.

```java
if (!accessChecker.isCourseDevManager()) {
    queryCriteria.setDeveloperId(UserContextUtil.getCurrentUserId());
}
if (request.isMine()) {
    queryCriteria.setMineId(UserContextUtil.getCurrentUserId());
}
```

- 매퍼 XML은 `developerId`가 있으면 `AND P.COURSE_DEVELOPER_ID = #{developerId}`, `mineId`가 있으면 `AND (P.COURSE_DEVELOPER_ID = #{mineId} OR P.REVIEWER_ID = #{mineId})`를 붙인다(v2의 조건과 같다. `V2R/mapper/development/CourseDevProjectMapper.xml:56-61`).
- 건수 조회(`selectCount`)도 같은 조건 객체를 받는다.
- 범위를 판단하는 SQL이 다른 모듈의 테이블을 읽지 않는다. 공지처럼 `CLASS_STAFF`를 서브쿼리로 읽는 일이 없다.

### 6.4 역할 조합별 결과

기본 역할(`SPEC:1594-1595`)과 위의 판단을 합친 결과이다. 테스트의 사용자를 정할 때 쓴다.

| 사용자 | 결과 |
|---|---|
| `COURSE_DEVELOPER`만 | ①은 본인이 과정 개발자인 프로젝트만. ②를 할 수 있고 본인이 과정 개발자가 된다. ③, ④, ⑦, ⑩~㉕, ㉛, ㉜는 본인이 과정 개발자인 프로젝트에서만 할 수 있고 다른 프로젝트는 404이다. ⑤, ⑥, ⑧, ⑨, ㉝, ㉖은 권한이 없어 403이다 |
| `COURSE_DEV_MANAGER`만 | ①은 모든 프로젝트. ②를 할 수 있고 과정 개발자는 지정되지 않는다. ③, ⑤, ⑥, ⑧, ⑨, ⑩, ㉝, ㉖을 모든 프로젝트에 할 수 있다. ④, ⑦, ⑪~㉕, ㉛, ㉜는 권한이 없어 403이다 |
| 두 역할을 함께 | 모든 API를 모든 프로젝트에 할 수 있다. 본인이 과정 개발자인 프로젝트의 승인(⑧)만 403이다 |
| 권한은 있지만 두 역할이 없고 지정되지도 않은 사용자(직접 구성한 역할) | ①은 빈 목록, 단건은 404, ②는 할 수 있다(`SPEC:1544`) |
| 과정 개발자로 지정된 뒤 `COURSE_DEVELOPER` 역할이 회수된 사용자 | 지정은 남지만 권한이 없어 403이다(`SPEC:1536`) |
| `SYSTEM_ADMIN`만, `LEARNER`만 | 모든 API가 403이다(`SPEC:124`) |

명세 1.4가 요구하는 테스트(`SPEC:124`) 가운데 이 범위에 해당하는 것은 다음과 같다. 필요한 권한이 없는 사용자의 호출은 403, 권한은 있지만 담당이 아닌 사용자의 관리 목록은 빈 목록, 다른 사용자의 프로젝트를 과정 개발자가 수정하면 404, `SYSTEM_ADMIN` 역할만 가진 사용자의 업무 API 호출은 403, 여러 역할의 권한은 합집합, 담당자를 지정할 때 해당 역할이 없는 사용자는 오류를 반환한다.

## 7. 다른 모듈과의 관계

### 7.1 (a) 이 범위가 다른 모듈에 묻거나 시키는 것

v2 열의 줄은 `V2/development/service/DevProjectService.java`이다.

| 번호 | 대상 모듈 | 무엇을 왜 | v2의 호출 위치 | NEW에서(제안) |
|---|---|---|---|---|
| 1 | course | ② 개정. 대상 과정이 있는지, 사용 중단되었는지, 코드가 무엇인지 확인한다 | `create`(114-123) → `CourseLookup.course`(`V2/course/service/CourseLookup.java:26-28`) | `CourseService.get(targetCourseId)`(㉘, `course:read`)의 응답에서 `status`, `code`를 읽는다. 없는 과정이면 과정 모듈이 404를 던진다(10장 5) |
| 2 | course | ② 개정. 대상 과정의 표준 구성을 읽어 개발 커리큘럼으로 복사한다 | `create`(143) → `DevCurriculumSupport.copyFromCourse`(121-180) → `CourseCurriculumReader`(55) | 1번의 응답에 표준 구성(차시, 과제, 시험과 문항, 설문과 문항)이 함께 있다(㉘은 조합 조회이다. `SPEC:17`, `SPEC:552-558`). 한 번 호출해 확인과 복사에 모두 쓴다. 응답의 `choices`는 목록이므로 저장할 때 JSON 문자열로 변환한다 |
| 3 | course | ② 신규. 그 코드를 쓰는 과정이 있는지 묻는다(버전, 상태 무관). 있으면 400 `COMMON_DUPLICATE_CODE` | `create`(124) → `CourseLookup.existsByCode`(31-33) | 과정 Service의 판단 메서드. 과정 도시에는 `CourseService.isCodeUsed(code)`(`course:read`)를 제안한다(`dossier-course.md` 8.2) |
| 4 | course | ⑥. 그 프로젝트로 등록한 과정이 있는지 묻는다. 있으면 삭제할 수 없다 | `delete`(195) → `CourseLookup.publishedCourseId`(36-38) | 상태 조건에 포함되므로(4.1) 묻지 않아도 결과가 같다. 묻는다면 과정 도시에가 제안한 `CourseService.isPublished(courseDevProjectId)`이다(10장 6) |
| 5 | course | ①, ③ 등의 응답. 등록된 과정의 ID(`publishedCourseId`)를 표시한다 | `list`(97), `toResponse`(305) → `CourseLookup.publishedCourseIds`, `publishedCourseId` | 표시용 값이다. 프로젝트의 조회 SQL이 `COURSE`를 서브쿼리로 읽는다. 과정 Service를 호출하지 않는다 |
| 6 | course | ㉖. 승인된 프로젝트의 내용으로 과정을 등록하게 한다 | `publishCourse`(250) → `CourseRegistrationService.register`(`V2/course/service/CourseRegistrationService.java:51-81`) | 과정 Service의 등록 메서드(과정 도시에의 `CourseService.publish`). 넘기는 내용은 7.4 |
| 7 | identity | ⑤. 지정하려는 사용자가 그 역할을 가진 활성 사용자인지 묻는다 | `assign`(183-184) → `UserDirectory.requireAssignable`(`V2/identity/service/UserDirectory.java:87-98`) | identity Service의 판단 메서드(boolean). identity 도시에는 `UserService.isAssignable(@NotNull UUID userId, @NotNull String roleCode)`를 제안하고, 없는 사용자와 비활성 사용자와 그 역할이 없는 사용자에 모두 false를 반환한다고 적는다(`dossier-identity.md` 8.4, D3). 응답(필드의 검증 오류)은 개발 Service의 본문이 던진다. 그 메서드의 권한이 문제이다(10장 1) |
| 8 | identity | 응답의 담당자 이름(`courseDeveloper.name`, `reviewer.name`) | `list`(95-96), `toResponse`(304) → `UserDirectory.byIds`(60-66) | 표시용 값이다. 프로젝트의 조회 SQL이 `USERS`를 조인한다(`USERS.NAME`, `NEWR/db/schema-h2.sql:528-538`). identity Service를 호출하지 않는다 |
| 9 | security | 현재 사용자의 ID와 역할 | `Access`(`V2/security/Access.java`) | `UserContextUtil.getCurrentUserId()`, `CurrentUser.hasRole` |
| 10 | common | 문항 규칙, 선택지의 JSON 변환, 파일 읽기와 쓰기 | `QuestionRules`, `ChoicesJson`, `CsvFiles`, `ImportRequest`, `ImportResult`, `ExportRequest` | NEW에 없다(7.5) |

다른 모듈의 Service를 호출하면 그 Service의 권한 확인이 그대로 적용된다(`SPEC:119`, CLAUDE.md "보조 클래스").

- 1~3번은 `course:read`를 요구한다. 기본 역할에서는 `COURSE_DEVELOPER`와 `COURSE_DEV_MANAGER`가 모두 `course:read`를 가지므로(`SPEC:1594-1595`) 문제가 없다. `dev_project:create`는 있고 `course:read`는 없는 역할(직접 구성)은 신규든 개정이든 프로젝트 생성에서 403(`details.permission = course:read`)이 된다.
- 6번은 `course:publish`를 요구한다. 개발 쪽 메서드가 요구하는 권한과 같다.
- 7번이 `user:read`를 요구하면 기본 역할로는 ⑤를 쓸 수 없다. `user:read`는 `SYSTEM_ADMIN`에게만 있고(`SPEC:1593`) ⑤를 호출하는 `COURSE_DEV_MANAGER`에게는 없다(`SPEC:1595`). 차수의 담당자 지정(3장 ⑦, `COURSE_MANAGER`)도 같은 문제를 갖는다.

### 7.2 (b) 다른 모듈이 이 범위에 묻거나 시키는 것

없다. v2에서 `development` 패키지 밖의 코드가 `development`를 참조하는 곳은 없다(검색으로 확인했다. 나오는 것은 `course/rest/CourseController.java:36`의 문서 문자열, `Access.java:30`의 권한 리소스 이름, `PermissionCatalog`, 스키마, `scripts/gen_persistence.py`뿐이다). NEW에도 없다.

㉖을 과정 모듈이 맡아 프로젝트와 개발 커리큘럼을 개발 Service에서 읽게 하면 이 항목이 생기고 순환이 된다(7.3).

### 7.3 (c) 순환 의존

- 데이터는 서로를 참조한다(3.2). 시스템 설계서도 순환 관계라고 적는다(`SYS:198`).
- v2의 코드는 한 방향이다. development → course, identity, security, common. course는 development를 호출하지 않는다.
- ㉖의 경로는 `/course-dev-projects` 아래이고 권한은 `course:publish`이며 저장되는 것은 과정이다. 맡는 쪽을 정하는 방법은 둘이다.
  1. 개발 모듈이 흐름을 맡는다(v2와 같다). 개발의 Controller와 Service(`publishCourse`)가 프로젝트를 읽어 `APPROVED`인지 확인하고, 등록할 내용을 과정 모듈이 소유한 입력 객체에 담아 과정 Service에 시킨다. 의존은 development → course 한 방향이다.
  2. 과정 모듈이 흐름을 맡는다. 과정 Service가 프로젝트와 개발 커리큘럼을 개발 Service에서 읽어야 하므로 course → development가 생긴다. 개발은 ②(7.1의 1~3번) 때문에 이미 course를 호출하므로 두 Service가 서로를 주입한다.
- 1번을 제안한다. 오케스트레이션 메모의 잠정 방향("identity ← course ← development", `ORCHESTRATION.md`)과 과정 도시에의 제안(`dossier-course.md` 7.3, D1)과도 일치한다.
- 1번에서도 지켜야 할 것이 있다. 과정의 입력 객체가 개발 모듈의 DTO나 엔티티를 참조하면 패키지 수준의 순환이 생긴다. 입력 객체는 과정 모듈이 소유하고 개발 모듈이 채운다.
- identity와의 순환은 없다. identity는 development를 알지 못한다.

### 7.4 ㉖에서 개발 프로젝트 쪽이 넘겨주는 것

v2는 `DevCurriculumSupport.toDraft`(183-203)가 프로젝트, 개발과정, 개발 커리큘럼 전체를 `CourseDraft`로 변환하고, `CourseRegistrationService.register(CourseDraft, CoursePublishRequest)`를 호출한다. `CourseDraft`는 과정 모듈의 클래스이다(`V2/course/service/CourseDraft.java`).

| 넘기는 값 | 원천 | v2 `CourseDraft`의 필드(줄) |
|---|---|---|
| 원본 프로젝트의 ID | `COURSE_DEV_PROJECT.ID` | `sourceProjectId`(22) |
| 개정 대상 과정의 ID | `COURSE_DEV_PROJECT.TARGET_COURSE_ID`. null이면 신규 | `targetCourseId`(24) |
| 과정 코드, 과정명, 교육 목표, 설명 | `DEV_COURSE`의 `CODE`, `TITLE`, `OBJECTIVE`, `DESCRIPTION` | `code`(26), `title`(28), `objective`(30), `description`(32) |
| 차시 | `DEV_LESSON`의 `title`, `sortOrder`, `durationSec`, `contentUrl` | `lessons`(34), `Lesson`(44-52) |
| 과제 | `DEV_ASSIGNMENT`의 `title`, `description`, `maxScore`, `required`, `sortOrder` | `assignments`(36), `Assignment`(57-67) |
| 시험과 문항 | `DEV_EXAM`의 `title`, `timeLimitMin`, `passScore`, `maxAttempts`, `required`, `sortOrder`와 문항의 `type`, `question`, `choicesJson`, `answer`, `points`, `sortOrder` | `exams`(38), `Exam`(72-86), `ExamQuestion`(92-104) |
| 설문과 문항 | `DEV_SURVEY`의 `title`, `required`, `sortOrder`와 문항의 `type`, `question`, `choicesJson`, `sortOrder` | `surveys`(40), `Survey`(109-117), `SurveyQuestion`(122-130) |
| 등록 옵션 | 요청 본문의 `defaultMinProgressRate`, `deprecatePrevious`. 개발 쪽은 값을 읽지 않고 그대로 넘긴다 | `CoursePublishRequest`(`V2/course/service/dto/CoursePublishRequest.java:18-22`) |

- 항목의 ID는 넘기지 않는다. 과정 쪽이 새 UUIDv7로 복제한다(`SPEC:537`).
- 목록은 정렬 순서대로 넘긴다(`sort_order, id`).
- v2는 선택지를 JSON 문자열(`choicesJson`) 그대로 넘긴다. NEW에서 문자열로 넘길지 목록으로 넘길지는 과정 모듈의 입력 객체가 정한다.

확인과 처리의 분담은 다음과 같다(v2의 분담이며 NEW에서도 유지할 것을 제안한다).

| 확인, 처리 | 맡는 쪽 | v2 위치 | 응답 |
|---|---|---|---|
| 권한 `course:publish` | 개발의 `publishCourse`와 과정의 등록 메서드가 각각 선언한다 | `DevProjectService.java:244`, `CourseRegistrationService.java:51` | 403 |
| 프로젝트가 있는지 | 개발 | `DevProjectService.java:246` | 404 `courseDevProjectId` |
| 프로젝트의 범위 | 개발(판단하기로 정하면) | 없다 | 404 |
| 프로젝트가 `APPROVED`인지 | 개발 | `DevProjectService.java:247-249` | 400 `COMMON_INVALID_STATE` |
| 넘길 내용의 생성 | 개발 | `DevCurriculumSupport.java:183-203` | - |
| 이미 등록한 프로젝트인지 | 과정(`COURSE.SOURCE_PROJECT_ID`) | `CourseRegistrationService.java:53-55` | 400 `COMMON_INVALID_STATE` |
| 개정 대상이 `DEPRECATED`인지 | 과정 | `CourseRegistrationService.java:56-60` | 400 `COMMON_INVALID_STATE` |
| 이전 버전의 사용 중단, 버전 계산, 과정 생성, 표준 구성의 복제 | 과정 | `CourseRegistrationService.java:61-81` | 201 `CourseResponse` |

- 한 트랜잭션이다. 개발 Service의 트랜잭션에 과정 Service가 참여한다(`SPEC:537`).
- 응답(`CourseResponse`와 건수)과 요청 본문(`CoursePublishRequest`)은 과정 모듈의 DTO이고, 개발 모듈의 Controller가 그대로 받고 반환한다(v2 `V2/development/rest/CourseDevProjectController.java:94-99`).
- 등록한 뒤 프로젝트의 상태와 값은 변경되지 않는다. 등록 여부는 `COURSE.SOURCE_PROJECT_ID`에만 남는다.
- 입력 객체의 이름은 과정 모듈이 정한다. v2의 `CourseDraft`는 NEW의 접미어 규칙(`Request`, `Response`, `Entity`, `QueryCriteria`)에 해당하지 않는다. 과정 도시에는 `Request`로 끝나는 이름(예: `CourseSourceRequest`)을 제안한다(`dossier-course.md` D1). 이 문서를 쓰는 시점에는 정해지지 않았다.

### 7.5 여러 모듈이 함께 쓰는 것 (공통으로 정해야 한다)

| 무엇을 | v2의 위치 | 함께 쓰는 곳 | NEW의 현재 |
|---|---|---|---|
| 문항 유형 enum `QuestionType`, `SurveyQuestionType` | `V2/common/type` | 개발, 과정, 학습(시험), 설문 | 없다. `common`에 `type` 패키지가 없고 enum은 모듈의 `repository.dto`에 둔다 |
| 문항의 유형 규칙 | `V2/common/QuestionRules.java:29-48` | 개발(⑳, ㉑, ㉜), 학습(차수의 시험 문항) | 없다 |
| 선택지의 JSON 변환 | `V2/common/ChoicesJson.java` | 개발, 과정, 학습, 설문 | `JsonUtil`에는 `toJson`과 `toMap`뿐이고 목록으로 읽는 메서드가 없다(`NEW/common/util/JsonUtil.java:22-29`) |
| 가져오기의 요청과 결과, 파일 읽기 | `V2/common/ImportRequest.java`, `ImportResult.java`, `CsvFiles.read`(73-111) | 개발(㉛, ㉜), 차수(차시 가져오기) 등 | 없다. `build.gradle`에 xlsx 라이브러리도 없다 |
| 추출의 요청, 파일 쓰기, 상한 | `V2/common/ExportRequest.java`, `CsvFiles.export`(29-44), `MAX_EXPORT_ROWS`(21) | 개발(㉝), 과정(㉞)과 3~6장의 추출 | 없다 |
| 멀티파트 요청의 오류 처리 | `V2/common/MultipartBindingAdvice.java` | 가져오기 전부 | `GlobalExceptionHandler`에 파일 크기 초과, 파일 파트 누락의 처리기가 없다(`NEW/common/web/GlobalExceptionHandler.java:51-192`). 처리기가 없는 예외는 500이 된다(187-192) |
| 담당자로 지정할 수 있는 사용자인지의 판단 | `V2/identity/service/UserDirectory.java:87-98` | 개발(⑤), 차수(담당자 지정) | identity에 Service가 없다(`NEW/identity`에는 엔티티뿐이다) |
| 여러 필드의 위반을 담는 예외 | `ApiException.validation(List<FieldError>)` | 개발(⑦, ⑳, ㉑, ㉓, ㉔, ㉛, ㉜)과 다른 모듈 | `ApiException.validation`은 위반 하나만 받는다. 목록을 받는 생성자는 private이다(`NEW/common/error/ApiException.java:41-46`, `98-106`) |

## 8. 목표 구조 제안

기준은 CLAUDE.md와 공지 모듈이다. 아래는 제안이고, 규칙만으로 정해지지 않는 곳은 10장의 번호를 적었다. `PORTING-GUIDE.md`가 작성되면 그 결정이 우선한다.

### 8.1 패키지와 클래스

```
com.example.lms.development
├─ common
│   ├─ DevProjectPermissions           dev_project의 권한 8개(READ, CREATE, UPDATE, DELETE, SUBMIT, APPROVE, REJECT, ASSIGN)
│   ├─ DevCurriculumPermissions        dev_curriculum의 권한 6개(READ, CREATE, UPDATE, DELETE, EXPORT, IMPORT)
│   ├─ CourseDevProjectExceptions      프로젝트의 예외(static)
│   └─ DevCurriculumExceptions         개발 항목의 예외(static)
├─ rest
│   ├─ CourseDevProjectController      ①~⑨, ㉖
│   └─ DevCurriculumController         ⑩~㉕, ㉛~㉝
├─ service
│   ├─ CourseDevProjectService         프로젝트의 조회, 생성, 수정, 지정, 삭제, 검수, 과정 등록
│   ├─ DevCurriculumService            개발 커리큘럼의 조회, 항목의 등록, 수정, 삭제, 가져오기, 추출
│   ├─ CourseDevProjectAccessChecker   접근 판단(빈)
│   └─ dto                             요청, 응답 DTO, CourseDevProjectSort
└─ repository
    ├─ CourseDevProjectMapper          COURSE_DEV_PROJECT, DEV_COURSE
    ├─ DevCurriculumMapper             DEV_LESSON, DEV_ASSIGNMENT, DEV_EXAM, DEV_EXAM_QUESTION, DEV_SURVEY, DEV_SURVEY_QUESTION
    └─ dto                             엔티티 8개, DevCurriculumCountsEntity, CourseDevProjectQueryCriteria, DevProjectStatus

resources/mapper/development/CourseDevProjectMapper.xml, DevCurriculumMapper.xml
```

- 모듈의 오류 코드 enum과 메시지 파일은 두지 않는다. 이 범위의 오류 코드가 모두 `COMMON_`이고 명세의 접두어 목록에 과정 개발의 접두어가 없다(`SPEC:67`). 그래서 `spring.messages.basename`(`NEWR/application.yml:6`)도 변경하지 않는다. 새로 필요한 사유 코드는 `CommonErrorCode`에 추가한다(10장 2).
- 권한 상수는 리소스가 둘(`dev_project`, `dev_curriculum`)이라 클래스를 둘로 제안한다. 같은 이름의 상수(READ, CREATE, UPDATE, DELETE)가 겹치기 때문이다. 공지는 두 리소스(`notice`, `notice_read`)를 한 클래스에 둔다(`NEW/notice/common/NoticePermissions.java:6-19`). 한 클래스로 두면 `PROJECT_READ`, `CURRICULUM_READ`처럼 구분해야 한다(10장 14).
- ㉖의 권한 상수는 과정 모듈의 것(`course:publish`)을 쓴다.
- 접근 판단 클래스의 이름은 `{Entity}AccessChecker`이고 대상은 프로젝트 하나이다. 개발 항목의 접근은 프로젝트의 접근과 소속 확인으로 정해지므로 클래스를 따로 두지 않는다.

`CourseDevProjectAccessChecker`의 메서드(공지의 모양, `NEW/notice/service/NoticeAccessChecker.java:22-57`)

```java
@Component
public class CourseDevProjectAccessChecker {

    /** 모든 프로젝트를 다루는 전체 범위인가. 목록 조회가 조회 조건을 한정할지 정할 때도 묻는다. */
    public boolean isCourseDevManager() {
        return UserContextUtil.getCurrentUser().hasRole(Roles.COURSE_DEV_MANAGER);
    }

    public boolean canRead(CourseDevProjectEntity project)  { return isInScope(project); }

    public boolean canWrite(CourseDevProjectEntity project) { return isInScope(project); }

    /** 검수자이거나 그 프로젝트의 과정 개발자로 지정되어 있는가. */
    private boolean isInScope(CourseDevProjectEntity project) {
        return isCourseDevManager() || UserContextUtil.getCurrentUserId().equals(project.getCourseDeveloperId());
    }
}
```

`canCreate`는 두지 않는다. 생성에는 범위 판단이 없다(6.2).

### 8.2 Service와 Controller의 분할, 공개 메서드

- Service는 API의 묶음대로 둘로 나눈다. 프로젝트(①~⑨, ㉖)와 개발 커리큘럼(⑩~㉕, ㉛~㉝)이다. v2의 분할과 같다.
- Controller도 같은 단위로 둘이다. 경로가 모두 `/course-dev-projects` 아래라 "Controller는 경로를 따른다"만으로는 나뉘지 않으므로 Service의 단위를 따른다. ㉝의 경로(`/course-dev-projects/{courseDevProjectId}/export`)는 프로젝트 바로 아래이지만 권한과 내용이 개발 커리큘럼이라 `DevCurriculumController`에 둔다(v2와 같다, `V2/development/rest/DevCurriculumController.java:60-63`).
- Controller의 모양은 공지와 같다. 클래스에 `@RequestMapping("/api/v1")`, 메서드에 전체 경로를 적고(`NEW/notice/rest/NoticeController.java:45`, `56`), 본문은 `@RequestBody`, 쿼리는 `@ParameterObject`로 받아 Service에 그대로 넘긴다. Controller와 Service의 메서드 이름은 같게 한다.

```java
@Service @Validated @RequiredArgsConstructor @Transactional
public class CourseDevProjectService {

    private final CourseDevProjectMapper projectMapper;
    private final DevCurriculumMapper curriculumMapper;
    private final CourseDevProjectAccessChecker accessChecker;
    private final CourseService courseService;          // 과정 모듈. ② 개정과 코드 중복, ㉖
    private final UserService userService;              // identity 모듈. ⑤의 판단(10장 1)

    @RequirePermission(DevProjectPermissions.READ)    @Transactional(readOnly = true)
    public PageResponse<CourseDevProjectResponse> search(@Valid CourseDevProjectSearchRequest request)            // ①

    @RequirePermission(DevProjectPermissions.CREATE)
    public CourseDevProjectResponse create(@Valid CourseDevProjectCreateRequest request)                          // ②

    @RequirePermission(DevProjectPermissions.READ)    @Transactional(readOnly = true)
    public CourseDevProjectResponse get(@NotNull UUID courseDevProjectId)                                         // ③

    @RequirePermission(DevProjectPermissions.UPDATE)
    public CourseDevProjectResponse update(@NotNull UUID courseDevProjectId,
            @Valid CourseDevProjectUpdateRequest request)                                                         // ④

    @RequirePermission(DevProjectPermissions.ASSIGN)
    public CourseDevProjectResponse assign(@NotNull UUID courseDevProjectId,
            @Valid CourseDevProjectAssignRequest request)                                                         // ⑤

    @RequirePermission(DevProjectPermissions.DELETE)
    public void delete(@NotNull UUID courseDevProjectId)                                                          // ⑥

    @RequirePermission(DevProjectPermissions.SUBMIT)
    public CourseDevProjectSubmitResponse submit(@NotNull UUID courseDevProjectId)                                // ⑦

    @RequirePermission(DevProjectPermissions.APPROVE)
    public CourseDevProjectReviewResponse approve(@NotNull UUID courseDevProjectId,
            @Valid CourseDevProjectApproveRequest request)                                                        // ⑧

    @RequirePermission(DevProjectPermissions.REJECT)
    public CourseDevProjectReviewResponse reject(@NotNull UUID courseDevProjectId,
            @Valid CourseDevProjectRejectRequest request)                                                         // ⑨

    @RequirePermission(CoursePermissions.PUBLISH)
    public CourseResponse publishCourse(@NotNull UUID courseDevProjectId, @Valid CoursePublishRequest request)    // ㉖
}
```

```java
@Service @Validated @RequiredArgsConstructor @Transactional
public class DevCurriculumService {

    private final CourseDevProjectMapper projectMapper;
    private final DevCurriculumMapper curriculumMapper;
    private final CourseDevProjectAccessChecker accessChecker;

    @RequirePermission(DevCurriculumPermissions.READ)    @Transactional(readOnly = true)
    public DevCurriculumResponse get(@NotNull UUID courseDevProjectId)                                            // ⑩

    @RequirePermission(DevCurriculumPermissions.CREATE)
    public DevLessonIdResponse createLesson(@NotNull UUID courseDevProjectId, @Valid DevLessonCreateRequest request)          // ⑪
    @RequirePermission(DevCurriculumPermissions.UPDATE)
    public DevLessonResponse updateLesson(@NotNull UUID courseDevProjectId, @NotNull UUID devLessonId,
            @Valid DevLessonUpdateRequest request)                                                                // ⑫
    @RequirePermission(DevCurriculumPermissions.DELETE)
    public void deleteLesson(@NotNull UUID courseDevProjectId, @NotNull UUID devLessonId)                         // ⑬

    // 과제 ⑭~⑯: createAssignment, updateAssignment, deleteAssignment (ID는 devAssignmentId)
    // 시험 ⑰~⑲: createExam, updateExam, deleteExam (ID는 devExamId)
    // 시험 문항 ⑳~㉒: createExamQuestion(courseDevProjectId, devExamId, request),
    //                 updateExamQuestion(courseDevProjectId, devExamId, devExamQuestionId, request),
    //                 deleteExamQuestion(courseDevProjectId, devExamId, devExamQuestionId)
    // 설문 ㉓~㉕: createSurvey, updateSurvey, deleteSurvey (ID는 devSurveyId)

    @RequirePermission(DevCurriculumPermissions.IMPORT)
    public (가져오기 결과) importLessons(@NotNull UUID courseDevProjectId, @Valid (가져오기 요청) request)            // ㉛
    @RequirePermission(DevCurriculumPermissions.IMPORT)
    public (가져오기 결과) importExamQuestions(@NotNull UUID courseDevProjectId, @NotNull UUID devExamId,
            @Valid (가져오기 요청) request)                                                                        // ㉜

    @RequirePermission(DevCurriculumPermissions.EXPORT)    @Transactional(readOnly = true)
    public (추출 결과) export(@NotNull UUID courseDevProjectId, @Valid (추출 요청) request)                          // ㉝
}
```

- Service의 주 대상은 이름에 넣지 않는다. `CourseDevProjectService`는 `search`, `get`, `create`이고, `DevCurriculumService`의 주 대상은 개발 커리큘럼이라 ⑩은 `get`, 항목은 `createLesson`처럼 대상을 적는다. v2의 `list`, `getCurriculum`은 `search`, `get`이 된다.
- 가져오기와 추출의 요청, 결과의 타입은 공통 기반의 결정을 따른다(10장 3).
- 같은 클래스의 공개 메서드끼리 호출하지 않는다. 승인과 반려는 v2처럼 private 메서드(`review`) 하나로 합치지 않고 각각 같은 모양으로 적는다(CLAUDE.md "변경 이력"의 "이 흐름을 private 메서드로 감추지 않는다"와 같은 취지이다).

private 메서드(공지와 같은 이름을 쓴다)

| Service | 메서드 | 하는 일 |
|---|---|---|
| 둘 다 | `findProjectOrThrow(courseDevProjectId)` | `projectMapper.selectById`. null이면 `CourseDevProjectExceptions.notFound` |
| `CourseDevProjectService` | `createQueryCriteria(request)` | 요청을 조회 조건으로 변환하고 범위로 한정한다(6.3) |
| | `insert(request, …)` | 프로젝트와 개발과정을 생성한다 |
| | `update(request, project)` | 값과 수정 일시를 넣고 `projectMapper.update(project, 조회했을 때의 상태)`를 호출한다. `REJECTED`이면 `DEVELOPING`으로 변경한다 |
| | `updateStatus(project, to)` | 조회했을 때의 상태를 잡아 두고 상태와 수정 일시를 넣어 저장한다(공지의 `updateStatus`, `NEW/notice/service/NoticeService.java:191`) |
| | `toResponse(project)`, `toResponses(projects)` | 엔티티를 응답으로 변환한다(private static, setter로 채운다) |
| | 과정 등록에 넘길 내용을 생성하는 메서드 | 7.4의 값을 과정 모듈의 입력 객체에 담는다 |
| `DevCurriculumService` | `findLessonOrThrow(project, devLessonId)` 등 다섯 | 항목을 읽고 그 프로젝트의 것이 아니면 없는 항목과 동일한 404를 던진다 |
| | `startDeveloping(project)` | `DRAFT`, `REJECTED`이면 `DEVELOPING`으로 저장한다. 변경된 행이 0이면 `invalidState` |
| | `toLessonResponse(lesson)` 등 | 항목의 응답 변환 |

본문의 모양(단계 주석은 공지와 같다, `NEW/notice/service/NoticeService.java:124-154`)

```java
@RequirePermission(DevProjectPermissions.UPDATE)
public CourseDevProjectResponse update(@NotNull UUID courseDevProjectId, @Valid CourseDevProjectUpdateRequest request) {
    //1. 조회 및 접근 제어
    CourseDevProjectEntity project = findProjectOrThrow(courseDevProjectId);
    if (!accessChecker.canWrite(project)) {
        throw CourseDevProjectExceptions.notFound(courseDevProjectId);
    }

    //2. 요청 검증
    if (project.isLocked()) {
        throw CourseDevProjectExceptions.invalidState(courseDevProjectId);
    }

    //3. 수정
    //3.1 프로젝트 수정. 반려된 프로젝트는 개발 중으로 전환한다
    if (update(request, project) == 0) {
        throw CourseDevProjectExceptions.invalidState(courseDevProjectId);
    }
    //3.2 개발과정 수정
    updateDevCourse(request.getCourse(), project.getDevCourseId());

    //4. 응답 생성 및 반환
    return toResponse(projectMapper.selectById(courseDevProjectId));
}
```

```java
@RequirePermission(DevCurriculumPermissions.UPDATE)
public DevLessonResponse updateLesson(@NotNull UUID courseDevProjectId, @NotNull UUID devLessonId,
        @Valid DevLessonUpdateRequest request) {
    //1. 조회 및 접근 제어
    CourseDevProjectEntity project = findProjectOrThrow(courseDevProjectId);
    if (!accessChecker.canWrite(project)) {
        throw CourseDevProjectExceptions.notFound(courseDevProjectId);
    }
    DevLessonEntity lesson = findLessonOrThrow(project, devLessonId);

    //2. 요청 검증
    if (project.isLocked()) {
        throw CourseDevProjectExceptions.invalidState(courseDevProjectId);
    }
    if (curriculumMapper.existsLessonBySortOrder(lesson.getDevCourseId(), request.getSortOrder(), devLessonId)) {
        throw DevCurriculumExceptions.duplicateSortOrder("sortOrder", request.getSortOrder());
    }

    //3. 수정
    //3.1 DRAFT, REJECTED인 프로젝트를 DEVELOPING으로 전환
    startDeveloping(project);
    //3.2 차시 수정
    update(request, lesson);

    //4. 응답 생성 및 반환
    return toLessonResponse(lesson);
}
```

- 저장한 뒤의 프로젝트 응답은 다시 조회해 생성한다. 응답에 조인 값(담당자의 이름, 개발과정, 등록된 과정의 ID)이 있어 메모리의 엔티티만으로는 채울 수 없다(⑤는 새로 지정한 사용자의 이름이 필요하다). 공지는 조인 값이 없어 저장한 엔티티로 응답을 생성한다(`NEW/notice/service/NoticeService.java:102-105`).
- 자동 전환은 검증을 모두 통과한 뒤에 저장한다. 그래야 오류를 반환하는 요청이 프로젝트 행을 저장하지 않는다(v2는 먼저 저장하고 예외가 나면 트랜잭션의 롤백에 맡긴다. `C` 527-530).
- 개발 커리큘럼 전체를 읽는 일(차시, 과제, 시험, 시험 문항, 설문, 설문 문항)은 ⑩, ㉝(`DevCurriculumService`)과 ⑦, ㉖(`CourseDevProjectService`)에서 필요하다. 두 Service가 각각 매퍼를 호출한다(8.8의 1).

### 8.3 엔티티, 요청과 응답 DTO

엔티티(`development.repository.dto`). `@Getter @Setter`의 class이고 ID와 일시는 초기값으로 채운다(`NEW/notice/repository/dto/NoticeEntity.java:12-53`).

| 클래스 | 필드 |
|---|---|
| `CourseDevProjectEntity` | 컬럼: `id`, `title`, `targetCourseId`, `courseDeveloperId`, `reviewerId`, `status`, `rejectReason`, `submittedAt`, `reviewedAt`, `createdBy`, `createdAt`, `updatedAt`. 조인 값(조회할 때만 채워지고 저장하지 않는다): `devCourseId`, `courseCode`, `courseTitle`, `courseObjective`, `courseDescription`, `courseDeveloperName`, `reviewerName`, `publishedCourseId`. 상태를 묻는 메서드: `isDraft()`, `isRejected()`, `isReviewing()`, `isApproved()`, `isLocked()`(`REVIEWING` 또는 `APPROVED`) |
| `DevCourseEntity` | `id`, `projectId`, `code`, `title`, `objective`, `description`, `createdAt`, `updatedAt` |
| `DevLessonEntity` | `id`, `devCourseId`, `title`, `sortOrder`, `durationSec`, `contentUrl`, `createdAt`, `updatedAt` |
| `DevAssignmentEntity` | `id`, `devCourseId`, `title`, `description`, `maxScore`, `required`, `sortOrder`, `createdAt`, `updatedAt` |
| `DevExamEntity` | `id`, `devCourseId`, `title`, `timeLimitMin`, `passScore`, `maxAttempts`, `required`, `sortOrder`, `createdAt`, `updatedAt` |
| `DevExamQuestionEntity` | `id`, `devExamId`, `type`, `question`, `choicesJson`, `answer`, `points`, `sortOrder`, `createdAt` |
| `DevSurveyEntity` | `id`, `devCourseId`, `title`, `required`, `sortOrder`, `createdAt`, `updatedAt` |
| `DevSurveyQuestionEntity` | `id`, `devSurveyId`, `type`, `question`, `choicesJson`, `sortOrder`, `createdAt` |
| `DevCurriculumCountsEntity` | 조회 전용. `lessons`, `assignments`, `exams`, `examQuestions`, `surveys`, `surveyQuestions`, `totalDurationSec` |
| `CourseDevProjectQueryCriteria` | `developerId`, `mineId`, `statuses`, `keyword`, `page`(`PageQuery<? extends SortOption>`). 공지의 모양(`NEW/notice/repository/dto/NoticeQueryCriteria.java:15-42`) |

- 조인 값을 엔티티의 필드로 두는 것은 공지 이력의 `editorName`과 같은 방식이다(CLAUDE.md "보조 클래스", `NEWR/mapper/notice/NoticeMapper.xml:153-167`). 프로젝트와 개발과정은 1:1이라 조회할 때마다 함께 필요하고, 목록에서 개발과정을 ID로 모아 다시 읽지 않으려면 조인해야 한다. 다른 방법은 조회 전용 결과 객체를 따로 두는 것이다(`PublishedNoticeEntity`의 방식). 그러면 저장용과 조회용 클래스가 둘이 된다(10장 14).
- 상태를 묻는 메서드에 공지는 `@JsonIgnore`를 붙인다. 엔티티를 이력의 스냅샷으로 변환하기 때문이다(`NEW/notice/repository/dto/NoticeEntity.java:55-70`). 프로젝트는 스냅샷이 없어 필요하지 않다.

요청 DTO(`development.service.dto`). 본문은 `@Data @NoArgsConstructor`, 쿼리는 `@Getter @Setter`이고 `@AllArgsConstructor`를 붙이지 않는다(`NEW/notice/service/dto/NoticeCreateRequest.java:18-22`, `NoticeSearchRequest.java:23-61`).

| DTO | 필드와 검증 |
|---|---|
| `CourseDevProjectSearchRequest` | `List<DevProjectStatus> status`, `@Size(max = 50) String keyword`, `boolean mine`, `@Min(0) int page = 0`, `@Min(1) @Max(100) int size = 20`, `@SortOptions(CourseDevProjectSort.class) List<String> sort` |
| `CourseDevProjectSort` | `CREATED_AT_DESC(true, "createdAt,desc")`, `CREATED_AT_ASC`, `UPDATED_AT_DESC`, `UPDATED_AT_ASC`, `TITLE_ASC`, `TITLE_DESC`. 명세의 세 필드와 두 방향이다. 모양은 `NoticeSort`(`NEW/notice/service/dto/NoticeSort.java`). 기본 정렬은 10장 12 |
| `CourseDevProjectCreateRequest` | `@NotBlank @Size(max = 200) String title`, `@NotNull @Valid DevCourseCreateRequest course`, `UUID targetCourseId` |
| `DevCourseCreateRequest` | `code`(2~50자, 영문 대문자와 숫자와 밑줄. 검증 방법은 10장 19), `@NotBlank @Size(max = 200) String title`, `@Size(max = 5000) String objective`, `@Size(max = 10000) String description` |
| `CourseDevProjectUpdateRequest` | `@NotBlank @Size(max = 200) String title`, `@NotNull @Valid DevCourseUpdateRequest course` |
| `DevCourseUpdateRequest` | `title`, `objective`, `description`(생성과 같은 검증) |
| `CourseDevProjectAssignRequest` | `UUID courseDeveloperId`, `UUID reviewerId`. null을 허용한다 |
| `CourseDevProjectApproveRequest` | `@Size(max = 500) String comment` |
| `CourseDevProjectRejectRequest` | `@NotBlank @Size(max = 500) String reason` |
| `DevLessonCreateRequest`, `DevLessonUpdateRequest` | `@NotBlank @Size(max = 200) String title`, `@NotNull @Min(1) Integer sortOrder`, `@NotNull @Min(1) Integer durationSec`, `@Size(max = 500) String contentUrl` |
| `DevAssignmentCreateRequest`, `DevAssignmentUpdateRequest` | `@NotBlank @Size(max = 200) String title`, `@NotBlank @Size(max = 10000) String description`, `@Min(1) @Max(1000) int maxScore = 100`, `boolean required = true`, `@NotNull @Min(1) Integer sortOrder` |
| `DevExamCreateRequest`, `DevExamUpdateRequest` | `@NotBlank @Size(max = 200) String title`, `@NotNull @Min(1) @Max(300) Integer timeLimitMin`, `@NotNull @Min(0) @Max(100) Integer passScore`, `@NotNull @Min(1) @Max(10) Integer maxAttempts`, `boolean required = true`, `@NotNull @Min(1) Integer sortOrder` |
| `DevExamQuestionCreateRequest`, `DevExamQuestionUpdateRequest` | `@NotNull QuestionType type`, `@NotBlank @Size(max = 2000) String question`, `@Size(min = 2, max = 10) List<@NotBlank @Size(max = 500) String> choices`, `@Size(max = 500) String answer`, `@NotNull @Min(1) @Max(100) Integer points`, `@NotNull @Min(1) Integer sortOrder` |
| `DevSurveyCreateRequest`, `DevSurveyUpdateRequest` | `@NotBlank @Size(max = 200) String title`, `boolean required`, `@NotNull @Min(1) Integer sortOrder`, `@NotNull @Size(min = 1, max = 50) List<@NotNull @Valid DevSurveyQuestionRequest> questions` |
| `DevSurveyQuestionRequest` | `@NotNull SurveyQuestionType type`, `@NotBlank @Size(max = 500) String question`, `@Size(min = 2, max = 10) List<@NotBlank @Size(max = 500) String> choices`, `@NotNull @Min(1) Integer sortOrder` |

- 검증 애너테이션은 v2의 요청 DTO에서 가져왔다(`V2/development/service/dto`의 각 파일). 이름만 `isRequired`에서 `required`로 변경했다.
- 필수인 숫자는 `Integer`와 `@NotNull`로 둔다. 기본형이면 누락된 값이 0이 되어 사유가 `COMMON_NOT_NULL`이 아니라 `COMMON_MIN`이 된다.
- 생략할 수 있고 기본값이 있는 필드는 기본형과 초기값으로 둔다(`boolean required = true`, `int maxScore = 100`). CLAUDE.md의 규칙은 "생략하면 false"인 경우만 적고 있고 기본값이 true인 필드는 공지에 선례가 없다. 수정 요청도 같은 기본값을 쓴다(10장 10). 본문에 `null`을 명시했을 때의 동작은 확인하지 못했다(0절).
- 유형에 따라 필수인 값(`MULTIPLE`의 `choices`와 `answer`, `SHORT`의 `answer`, `CHOICE`의 `choices`)은 애너테이션으로 표현하지 않는다. 클래스에 붙이는 검증 애너테이션은 `@Ordered` 하나만 쓰기 때문이다(CLAUDE.md "검증"). Service의 본문에서 확인한다(8.5).

응답 DTO(`development.service.dto`). `@Data @NoArgsConstructor`이고 Service의 변환 메서드가 setter로 채운다.

| DTO | 필드 | 쓰는 API |
|---|---|---|
| `CourseDevProjectResponse` | `id`, `title`, `status`, `course`, `courseDeveloper`, `reviewer`, `targetCourseId`, `rejectReason`, `submittedAt`, `reviewedAt`, `updatedAt`, `publishedCourseId`, `counts`, `totalDurationSec` | ①~⑤. 뒤의 세 필드는 명세가 ③에만 적는다(10장 13) |
| `DevCourseResponse` | `id`, `code`, `title`, `objective`, `description` | `course` |
| `CourseDevProjectAssigneeResponse` | `userId`, `name` | `courseDeveloper`, `reviewer`. 지정되지 않았으면 null |
| `DevCurriculumCountsResponse` | `lessons`, `assignments`, `exams`, `examQuestions`, `surveys`, `surveyQuestions` | ③의 `counts` |
| `CourseDevProjectSubmitResponse` | `courseDevProjectId`, `status`, `submittedAt` | ⑦ |
| `CourseDevProjectReviewResponse` | `courseDevProjectId`, `status`, `reviewedAt` | ⑧, ⑨ |
| `DevCurriculumResponse` | `lessons`, `assignments`, `exams`, `surveys` | ⑩ |
| `DevLessonResponse` | `id`, `title`, `sortOrder`, `durationSec`, `contentUrl` | ⑩, ⑫ |
| `DevAssignmentResponse` | `id`, `title`, `description`, `maxScore`, `required`, `sortOrder` | ⑩, ⑮ |
| `DevExamResponse` | `id`, `title`, `timeLimitMin`, `passScore`, `maxAttempts`, `required`, `sortOrder`, `questions` | ⑩, ⑱. `questions`는 ⑩에만 있다 |
| `DevExamQuestionResponse` | `id`, `type`, `question`, `choices`, `answer`, `points`, `sortOrder` | ⑩, ㉑ |
| `DevSurveyResponse` | `id`, `title`, `required`, `sortOrder`, `questions` | ⑩, ㉔ |
| `DevSurveyQuestionResponse` | `id`, `type`, `question`, `choices`, `sortOrder` | ⑩, ㉔ |
| `DevLessonIdResponse` 등 다섯 | `devLessonId`, `devAssignmentId`, `devExamId`, `devExamQuestionId`, `devSurveyId` 가운데 하나 | ⑪, ⑭, ⑰, ⑳, ㉓ |

- 이름은 명세가 적은 것(`CourseDevProjectResponse`, `DevCourseResponse`, `DevLessonResponse`, `DevAssignmentResponse`, `DevExamResponse`, `DevExamQuestionResponse`, `DevSurveyResponse`)을 그대로 쓰고, 명세에 이름이 없는 것은 v2의 이름을 따랐다. `DevCurriculumCountsResponse`만 v2의 `DevCurriculumCounts`에 접미어를 붙였다.
- `choices`는 문자열의 목록이다. 엔티티의 `choicesJson`을 Service의 변환 메서드가 목록으로 변환한다. 값이 없으면 null이다.

### 8.4 매퍼

메서드 이름은 SQL의 동사로 시작하고 XML의 SQL과 일대일이다. 단건은 없으면 null을 반환한다.

`CourseDevProjectMapper`

| 메서드 | SQL |
|---|---|
| `insert(project)` | `COURSE_DEV_PROJECT`의 모든 컬럼 |
| `update(@Param("project") project, @Param("expectedStatus") expectedStatus)` | `TITLE`, `COURSE_DEVELOPER_ID`, `REVIEWER_ID`, `STATUS`, `REJECT_REASON`, `SUBMITTED_AT`, `REVIEWED_AT`, `UPDATED_AT`을 저장한다. `WHERE ID = #{project.id} AND STATUS = #{expectedStatus}`. 개정 대상, 생성자, 생성 일시는 저장하지 않는다 |
| `delete(@Param("id") id, @Param("expectedStatus") expectedStatus)` | 상태가 같을 때만 삭제한다(공지의 `delete`, `NEW/notice/repository/NoticeMapper.java:26`) |
| `selectById(id)` | 프로젝트와 조인 값(아래) |
| `selectList(criteria)`, `selectCount(criteria)` | 조건은 6.3과 `statuses`, `keyword`. 정렬은 `<choose>` |
| `insertDevCourse(devCourse)`, `updateDevCourse(devCourse)` | `DEV_COURSE`. 수정은 `TITLE`, `OBJECTIVE`, `DESCRIPTION`, `UPDATED_AT`만 저장한다(코드는 변경할 수 없다) |
| `deleteDevCourseByProjectId(projectId)` | ⑥ |
| `existsDevCourseByCode(code)` | ② 신규의 코드 중복. `exists~`의 선례는 `ClassMapper.existsStaff`이다(`NEW/classes/repository/ClassMapper.java:15-16`) |

조회 SQL의 조인(대문자, 컬럼은 한 줄에 하나씩 적는다)

```sql
SELECT P.ID,
       ...
       DC.ID AS DEV_COURSE_ID,
       DC.CODE AS COURSE_CODE,
       DC.TITLE AS COURSE_TITLE,
       DC.OBJECTIVE AS COURSE_OBJECTIVE,
       DC.DESCRIPTION AS COURSE_DESCRIPTION,
       DU.NAME AS COURSE_DEVELOPER_NAME,
       RU.NAME AS REVIEWER_NAME,
       (SELECT C.ID FROM COURSE C WHERE C.SOURCE_PROJECT_ID = P.ID ORDER BY C.PUBLISHED_AT LIMIT 1) AS PUBLISHED_COURSE_ID
FROM COURSE_DEV_PROJECT P
JOIN DEV_COURSE DC ON DC.PROJECT_ID = P.ID
LEFT JOIN USERS DU ON DU.ID = P.COURSE_DEVELOPER_ID
LEFT JOIN USERS RU ON RU.ID = P.REVIEWER_ID
```

- `resultType`만으로 별칭을 엔티티의 필드에 담는다(`map-underscore-to-camel-case`, `NEWR/application.yml:30`).
- v2는 `DEV_COURSE`를 `LEFT JOIN`한다(`V2R/mapper/development/CourseDevProjectMapper.xml:54`). 개발과정은 프로젝트와 항상 함께 생성되므로 결과는 같다.
- 검색어는 공지의 방식을 따른다. 공백뿐이면 적용하지 않고, 앞뒤 공백을 제거한 소문자 패턴으로 `LOWER(P.TITLE)`, `LOWER(DC.TITLE)`, `LOWER(DC.CODE)`를 비교한다(`NEWR/mapper/notice/NoticeMapper.xml:84-87`).
- 정렬은 `page.sort.name()`으로 분기하고 2차 기준과 `LIMIT #{page.size} OFFSET #{page.offset}`을 붙인다(`NEWR/mapper/notice/NoticeMapper.xml:111-116`).
- 이 SQL은 작성만 했고 실행해 확인하지 않았다.

`DevCurriculumMapper`

| 대상 | 메서드 |
|---|---|
| 차시 | `insertLesson`, `updateLesson`, `deleteLesson(id)`, `selectLessonById(id)`, `selectLessonsByDevCourseId(devCourseId)`, `existsLessonBySortOrder(devCourseId, sortOrder, excludeId)`, `deleteLessonsByDevCourseId(devCourseId)` |
| 과제 | `insertAssignment`, `updateAssignment`, `deleteAssignment(id)`, `selectAssignmentById(id)`, `selectAssignmentsByDevCourseId(devCourseId)`, `deleteAssignmentsByDevCourseId(devCourseId)` |
| 시험 | `insertExam`, `updateExam`, `deleteExam(id)`, `selectExamById(id)`, `selectExamsByDevCourseId(devCourseId)`, `deleteExamsByDevCourseId(devCourseId)` |
| 시험 문항 | `insertExamQuestion`, `updateExamQuestion`, `deleteExamQuestion(id)`, `selectExamQuestionById(id)`, `selectExamQuestionsByDevExamId(devExamId)`, `selectExamQuestionsByDevCourseId(devCourseId)`, `existsExamQuestionBySortOrder(devExamId, sortOrder, excludeId)`, `deleteExamQuestionsByDevExamId(devExamId)`, `deleteExamQuestionsByDevCourseId(devCourseId)` |
| 설문 | `insertSurvey`, `updateSurvey`, `deleteSurvey(id)`, `selectSurveyById(id)`, `selectSurveysByDevCourseId(devCourseId)`, `deleteSurveysByDevCourseId(devCourseId)` |
| 설문 문항 | `insertSurveyQuestion`, `selectSurveyQuestionsByDevSurveyId(devSurveyId)`, `selectSurveyQuestionsByDevCourseId(devCourseId)`, `deleteSurveyQuestionsByDevSurveyId(devSurveyId)`, `deleteSurveyQuestionsByDevCourseId(devCourseId)` |
| 건수 | `selectCounts(devCourseId)` → `DevCurriculumCountsEntity`. 여섯 건수와 `COALESCE(SUM(DURATION_SEC), 0)` |

- 목록은 모두 `ORDER BY SORT_ORDER, ID`이다(v2와 같다).
- `~ByDevCourseId`로 문항을 읽거나 삭제하는 SQL은 시험(설문) 테이블을 거친다. 예: `WHERE DEV_EXAM_ID IN (SELECT ID FROM DEV_EXAM WHERE DEV_COURSE_ID = #{devCourseId})`. v2는 시험마다 문항을 따로 읽는다(`S.load` 98-107).
- 설문 문항에는 수정과 단건 조회가 없다. 설문을 수정하면 문항 전체를 교체하기 때문이다(R31).
- 가져오기의 저장은 행마다 `insertLesson`, `insertExamQuestion`을 호출한다(최대 1,000행).
- 메서드가 서른다섯 개쯤 된다. 항목마다 매퍼를 나누는 방법(v2는 테이블마다 하나씩 여덟 개)도 있다. 그러면 Service가 주입받는 매퍼가 늘어난다(10장 14).

### 8.5 예외와 사유 코드

예외는 `development.common`의 두 클래스가 생성하고 Service의 본문이 던진다. 오류 코드와 `details`의 이름은 이 클래스들만 안다.

| 메서드 | 응답 | 쓰는 곳 |
|---|---|---|
| `CourseDevProjectExceptions.notFound(courseDevProjectId)` | 404 `COMMON_NOT_FOUND`, `details.courseDevProjectId` | 없는 프로젝트, 범위 밖의 프로젝트 |
| `invalidState(courseDevProjectId)` | 400 `COMMON_INVALID_STATE`, `details.courseDevProjectId` | 잠금(④, 항목, 가져오기), ⑤의 `APPROVED`, ⑥, ⑦, ⑧, ⑨의 상태, ㉖의 `APPROVED` 아님, 조회한 뒤 다른 요청이 상태를 변경한 경우 |
| `targetCourseDeprecated(courseId)` | 400 `COMMON_INVALID_STATE`, `details.courseId` | ② 개정 |
| `duplicateCode(code)` | 400 `COMMON_DUPLICATE_CODE` | ② 신규 |
| `courseCodeMismatch(code)` | 400 `COMMON_VALIDATION_FAILED`, `errors[]`의 필드 `course.code` | ② 개정 |
| `notAssignable(field, userId)` | 400 `COMMON_VALIDATION_FAILED`, `errors[]`의 필드 `courseDeveloperId` 또는 `reviewerId` | ⑤ |
| `selfApprovalForbidden(courseDevProjectId)` | 403 `COMMON_FORBIDDEN`. `details.permission`은 없다 | ⑧ |
| `incomplete(violations)` | 400 `COMMON_VALIDATION_FAILED`, `errors[]`에 위반 전부 | ⑦ |
| `DevCurriculumExceptions.lessonNotFound(devLessonId)`, `assignmentNotFound`, `examNotFound`, `examQuestionNotFound`, `surveyNotFound` | 404 `COMMON_NOT_FOUND`, `details`는 그 ID | 없는 항목, 다른 프로젝트(시험)의 항목 |
| `duplicateSortOrder(field, sortOrder)` | 400 `COMMON_VALIDATION_FAILED`, `errors[]`의 필드 `sortOrder` | ⑪, ⑫, ⑳, ㉑ |
| `invalidQuestion(violations)` | 400 `COMMON_VALIDATION_FAILED`, `errors[]`에 위반 전부 | ⑳, ㉑, ㉓, ㉔ |

- `COMMON_INVALID_STATE`의 `details`에 대상의 ID를 담는 것은 공지의 방식이다(`NEW/notice/common/NoticeExceptions.java:24-26`). 메시지는 상황과 무관하게 "허용되지 않는 상태 전이입니다."이다(`NEWR/messages/common.properties:3`). 상황별 문장을 주려면 오류 코드를 나눠야 하는데 명세는 이 범위의 상태 오류를 모두 `COMMON_INVALID_STATE`로 적는다.
- 본인 승인의 403은 메시지가 "권한이 없습니다."(`NEWR/messages/common.properties:9`)가 된다. 권한이 없는 403과는 `details.permission`이 없는 것으로만 구분된다(10장 8).
- `errors[]`의 항목에는 사유 코드(`ErrorCode`)가 필요하다(`NEW/common/error/ApiException.java:98-109`). 이 범위의 업무 검증에 쓸 코드를 정리하면 다음과 같다.

| 검증 | 필드 | 기존 코드로 가능한가 |
|---|---|---|
| `MULTIPLE`인데 선택지가 없음, `CHOICE`인데 선택지가 없음 | `choices`, `questions[i].choices` | `COMMON_REQUIRED` |
| `MULTIPLE`, `SHORT`인데 정답이 없음 | `answer` | `COMMON_REQUIRED` |
| `MULTIPLE`의 정답이 정수가 아님 | `answer` | `COMMON_TYPE_MISMATCH` |
| `MULTIPLE`의 정답이 1~선택지 수를 벗어남 | `answer` | `COMMON_MIN`, `COMMON_MAX`(메시지의 `{value}`에 1과 선택지 수) |
| 완결성: 차시 없음, 문항 없는 시험이나 설문, 선택지나 정답이 없는 `MULTIPLE` 문항 | `lessons`, `exams[i].questions`, `exams[i].questions[j].choices`, `surveys[i].questions` 등 | `COMMON_REQUIRED`. 필드 이름은 10장 22 |
| 순서가 겹침 | `sortOrder`, `questions[i].sortOrder` | 없다. 새 코드가 필요하다 |
| 지정할 수 없는 사용자(역할 없음, 비활성, 없는 사용자) | `courseDeveloperId`, `reviewerId` | 없다. 새 코드가 필요하다. 차수의 담당자 지정도 같은 코드를 쓴다 |
| 개정인데 과정 코드가 대상 과정과 다름 | `course.code` | 없다. 새 코드가 필요하다 |

- 위반을 여러 개 담는 예외는 지금 생성할 수 없다(`ApiException.validation`은 위반 하나만 받는다. 7.5).

### 8.6 공통 기반에 필요한 추가

이 범위를 구현하려면 모듈 밖의 파일을 수정해야 한다. 다른 범위와 겹치므로 누가 수정할지 먼저 정해야 한다(10장 23).

| 번호 | 파일 | 필요한 것 | 필요한 API |
|---|---|---|---|
| 1 | `NEW/common/error/ApiException.java` | 위반의 목록을 받는 공개 생성 메서드(예: `validation(List<FieldViolation>)`). 응답으로 변환하는 쪽은 이미 목록을 처리한다(`NEW/common/error/ErrorMessages.java:33-40`) | ⑦, ⑳, ㉑, ㉓, ㉔, ㉛, ㉜ |
| 2 | `NEW/common/error/CommonErrorCode.java`, `NEWR/messages/common.properties`, `common_en.properties` | 새 사유 코드 셋(순서 중복, 지정할 수 없는 사용자, 코드 불일치)과 메시지. 명세 1.3의 사유 코드 목록(`SPEC:101-110`)에도 추가해야 한다 | ②, ⑤, ⑪, ⑫, ⑳, ㉑, ㉓, ㉔, ㉛, ㉜ |
| 3 | 같은 파일 | `@Pattern`의 사유 코드. 지금은 `COMMON_PATTERN`이 enum에 없어 코드 문자열과 애너테이션의 문장이 그대로 응답된다(`NEW/common/web/GlobalExceptionHandler.java:136-143`) | ② |
| 4 | `NEWR/messages/common.properties` | `error.COMMON_SIZE`의 문장이 "{max}자 이하여야 합니다."라서(20줄) 목록의 개수(`choices` 2~10개, `questions` 1~50개)와 최소 길이의 위반에는 올바르지 않은 문장이 된다 | ②, ⑳, ㉑, ㉓, ㉔ |
| 5 | `NEW/common/util/JsonUtil.java` | JSON 배열을 문자열 목록으로 읽는 메서드. 쓰는 것은 `toJson`으로 된다 | ⑩, ⑳~㉔, ㉝, ㉖ |
| 6 | 위치 미정 | `QuestionType`, `SurveyQuestionType`, 문항의 유형 규칙을 검사하는 static 클래스(10장 18) | ⑳, ㉑, ㉓, ㉔, ㉜ |
| 7 | 위치 미정, `build.gradle`, `NEW/common/web/GlobalExceptionHandler.java` | 추출과 가져오기의 기반(10장 3) | ㉛, ㉜, ㉝ |
| 8 | `NEW/common/web/OpenApiConfig.java`, `NEWT/notice/rest/NoticeApiDocsTest.java` | 태그 상수와 설명 둘(예: "과정 개발 프로젝트", "개발 커리큘럼"). 지금은 공지의 태그 둘만 있다(34-52, 61-63). 태그를 `OpenApiConfig`에 추가하면 문서의 태그가 정확히 그 둘인지 확인하는 공지의 테스트가 실패하므로(`NoticeApiDocsTest.java:111`) 그 테스트도 함께 수정해야 한다 | 전부 |
| 9 | identity 모듈 | 담당자로 지정할 수 있는 사용자인지 답하는 Service 메서드. identity 도시에의 제안은 `UserService.isAssignable(userId, roleCode)`이다(10장 1) | ⑤ |
| 10 | course 모듈 | `CourseService`의 조회, 코드 사용 여부 판단, 등록 메서드와 그 입력 객체(7.1, 7.4) | ②, ㉖ |
| 11 | `NEW/common/web/GlobalExceptionHandler.java` | 목록 원소의 제약(`List<@NotBlank String>`)을 위반했을 때 `fieldOf`(87-91)가 반환하는 필드 이름을 확인해야 한다. 원소의 경로가 그대로 붙으면 필드 이름에 원소 노드의 이름이 들어간다 | ⑳, ㉑, ㉓, ㉔ |

### 8.7 테스트 클래스

공지의 구성을 따른다(CLAUDE.md "테스트", `NEWT/notice`의 배치).

| 묶음 | 클래스 | 구성 |
|---|---|---|
| E2E | `development/CourseDevProjectE2ETest` | `@SpringBootTest`와 `@AutoConfigureMockMvc`. H2 DB 이름을 다른 테스트와 다르게 준다(예: `jdbc:h2:mem:lms-development-e2e;…`, `NEWT/notice/NoticeE2ETest.java`의 방식). 사용자는 `authentication(AuthContextLoader.authenticationOf(user))`로 요청에 넣고, `USERS` 등 필요한 행은 JDBC로 넣는다. 주 정상 시나리오 하나만 확인한다(9장 끝) |
| 매퍼 | `development/repository/CourseDevProjectMapperTest`, `DevCurriculumMapperTest` | `@MybatisTest`, 자기 H2 DB 이름, `SET REFERENTIAL_INTEGRITY FALSE`(`NEWT/notice/repository/NoticeMapperTest.java:29-50`). 매퍼마다 모든 필드를 확인하는 테스트를 하나 둔다 |
| Service | `development/service/CourseDevProjectServiceTest` | `@SpringJUnitConfig({ServiceTestConfig.class, CourseDevProjectService.class, CourseDevProjectAccessChecker.class})`. 매퍼 둘과 `CourseService`, identity의 Service는 `@MockitoBean`, 접근 판단은 실제 클래스. 유스케이스마다 `@Nested`와 `@DisplayName` |
| Service | `development/service/DevCurriculumServiceTest` | `@SpringJUnitConfig({ServiceTestConfig.class, DevCurriculumService.class, CourseDevProjectAccessChecker.class})`. 매퍼 둘은 `@MockitoBean` |
| 공통 동작 | `development/rest`의 API 문서 테스트 | 공지의 `NoticeApiDocsTest`처럼 Service를 `@MockitoBean`으로 대체하고 문서에 공통 오류, 허용 정렬, 태그가 포함되는지 확인한다(`NEWT/notice/rest/NoticeApiDocsTest.java:27-46`). 필요한 범위는 `cookbook.md`를 따른다 |

- Service 테스트의 사용자는 역할과 권한을 함께 정한다. 범위 판단이 역할(`COURSE_DEV_MANAGER`)을 확인하기 때문이다. `new CurrentUser(USER_ID, "tester", List.of(), Map.of(역할, 권한 집합))`을 `SecurityContextHolder`에 넣고 끝난 뒤 제거한다(`NEWT/classes/service/ClassServiceTest.java`의 `login`).
- 범위 밖의 404는 매퍼가 다른 사용자의 `courseDeveloperId`를 가진 프로젝트를 반환하게 하고 확인한다. 없는 프로젝트의 404와 응답이 같은지도 확인한다.
- 다른 모듈의 Service(`CourseService`)는 목으로 대체하므로 그 권한 확인(`course:read`)은 개발의 Service 테스트에서 일어나지 않는다. 호출 여부와 넘긴 값만 확인한다.
- 테스트는 기능을 확인한다. 애너테이션이 붙어 있는지, 요청 DTO의 기본값, 트랜잭션의 롤백은 테스트하지 않는다.

### 8.8 규칙을 적용하기 어려운 곳과 선택지

| 번호 | 곳 | 왜 어려운가 | 선택지 | 제안 |
|---|---|---|---|---|
| 1 | 두 Service가 같은 일을 한다(프로젝트 조회와 접근 판단, 자동 전환, 커리큘럼 전체 읽기) | Service는 보조 빈을 주입받을 수 없어 v2의 `DevCurriculumSupport`를 둘 수 없다 | ① 두 Service가 매퍼 둘을 함께 주입받고 각각 private 메서드로 적는다 ② Service를 하나로 합친다(공개 메서드 28개) ③ `DevCurriculumService`가 `CourseDevProjectService`의 공개 메서드를 호출한다 | ①. ③은 같은 모듈의 Service 주입이 규칙의 목록에 없고, 호출받는 메서드의 권한(`dev_project:read`)이 적용되며 응답 DTO만 얻을 수 있다 |
| 2 | 저장한 뒤의 응답 | 응답에 조인 값이 있다 | ① 저장한 뒤 `selectById`로 다시 읽는다 ② 조인 값을 Service가 엔티티에 채운다 | ① |
| 3 | ②의 자동 지정 | "역할을 직접 확인하는 것은 전체 범위 판단뿐"인데 명세는 역할로 정한다(`SPEC:247`) | 10장 7 | |
| 4 | 유형에 따른 필수 값 | 클래스 검증 애너테이션은 `@Ordered`뿐이다 | Service 본문에서 검사한다. 규칙은 학습 모듈과 함께 쓰는 static 클래스에 둔다 | 8.5, 10장 18 |
| 5 | ID만 응답하는 API, 동작의 결과만 응답하는 API | "응답 DTO는 엔티티당 하나"(`SPEC:17`)인데 명세가 다른 모양의 응답을 정했다 | 그 응답의 DTO를 따로 둔다 | 8.3의 이름 |
| 6 | ③에만 있는 필드 | 값이 없을 수 있는 필드는 null로 응답한다(`SPEC:13`). 그러면 목록의 항목마다 `counts: null`이 응답된다 | ① null로 응답한다 ② 그 필드만 생략한다(`@JsonInclude(NON_NULL)`. NEW의 선례는 `ErrorResponse`뿐이다, `NEW/common/error/ErrorResponse.java:14`, `36`) | 10장 13 |
| 7 | 승인의 본문 | v2는 본문을 생략할 수 있다. NEW의 Controller에는 `@RequestBody(required = false)`가 없다 | ① 본문을 필수로 두고 빈 객체 `{}`를 허용한다 ② 생략을 허용하고 Service가 null을 받는다 | 10장 20 |
| 8 | 가져오기 | Service가 `MultipartFile`을 받게 된다. 행의 검증에 요청 DTO의 Bean Validation을 다시 쓰려면 `Validator`가 필요한데 Service는 주입받을 수 없다. 행별 사유의 문장을 요청의 언어로 생성하려면 `ErrorMessages`(빈)가 필요하다 | 공통 기반이 static으로 제공한다 | 10장 3 |
| 9 | 추출 | Service가 `ResponseEntity`를 반환하면 웹의 타입이 Service에 들어온다 | Service는 파일의 내용과 이름을 담은 객체를 반환하고 Controller가 응답으로 변환한다 | 10장 3 |
| 10 | `CourseDevProjectAccessChecker`가 빈이어야 하는가 | CLAUDE.md는 "다른 모듈의 Service에 물어야 하므로 빈"이라고 하는데 이 클래스는 묻지 않는다 | ① 빈 ② static | ①. Service의 주입 규칙과 Service 테스트의 구성(실제 클래스를 함께 띄운다)이 빈을 전제로 한다 |
| 11 | 하위 항목의 확인 순서 | CLAUDE.md의 순서(데이터 접근 확인 → 업무 규칙)를 따르면 v2와 순서가 달라진다 | 10장 17 | |
| 12 | 기본값이 true인 불리언 | CLAUDE.md는 "생략하면 false"만 적는다 | 필드의 초기값(`= true`) | 8.3 |

### 8.9 구현 순서의 선행 조건

- 과정 모듈의 `CourseService`(조회, 코드 사용 여부, 등록)가 먼저 있어야 ②와 ㉖을 구현할 수 있다. 오케스트레이션 메모의 순서(course → development)와 일치한다.
- identity의 판단 메서드가 있어야 ⑤를 구현할 수 있다.
- 공통 기반(8.6의 1~7)이 있어야 ⑦, ⑳~㉔의 여러 위반과 ㉛~㉝을 구현할 수 있다.
- 선행 조건 없이 구현할 수 있는 것은 ①, ②의 신규(코드 중복의 과정 쪽 확인 제외), ③, ④, ⑥, ⑧, ⑨, ⑩, ⑪~⑲이다.

## 9. 기능 목록(테스트 대상)

유스케이스 → API → 기능의 순서로 적는다. 한 줄이 기능 하나이고 테스트 하나 이상에 대응한다.

- 줄 끝의 대괄호는 확인할 곳이다. `S`는 Service 테스트(`CourseDevProjectServiceTest`, `DevCurriculumServiceTest`), `M`은 매퍼 테스트(`CourseDevProjectMapperTest`, `DevCurriculumMapperTest`), `E`는 E2E(`CourseDevProjectE2ETest`)이다.
- 괄호의 숫자는 HTTP 상태이고 `R`은 4장의 규칙 번호이다. 결정에 따라 달라지는 줄에는 10장의 번호를 적었다.
- 403은 `COMMON_FORBIDDEN`이고 필요한 권한을 `details.permission`에 담는다. 404는 `COMMON_NOT_FOUND`이고 찾으려던 ID를 `details`에 담는다. 입력 검증의 400은 `COMMON_VALIDATION_FAILED`이고 `errors[]`에 필드와 사유 코드를 담는다. 상태 오류의 400은 `COMMON_INVALID_STATE`이다.
- Service 테스트는 유스케이스마다 `@Nested`와 `@DisplayName`으로 묶는다. 전용 유스케이스가 없는 API는 API 하나를 한 묶음으로 한다.
- 이 목록은 명세와 v2의 코드를 읽고 작성했다. 실행해서 확인한 것은 없다.

### 9.1 프로젝트 목록 조회 (전용 유스케이스 없음)

API ① `GET /course-dev-projects` → `CourseDevProjectService.search`

- 정상: 전체 범위의 사용자(`COURSE_DEV_MANAGER` 보유)에게는 모든 프로젝트가 조회된다 [S: 조회 조건에 `developerId`가 없다, M]
- 정상: 전체 범위가 아닌 사용자에게는 본인이 과정 개발자로 지정된 프로젝트만 조회된다. 다른 사용자의 프로젝트와 본인이 검수자로만 지정된 프로젝트는 제외된다 [S: 조회 조건의 `developerId`가 현재 사용자의 ID이다, M]
- 정상: 프로젝트마다 개발과정(과정 코드, 과정명, 교육 목표, 설명), 과정 개발자와 검수자의 ID와 이름, 개정 대상, 반려 사유, 검수 요청 일시, 검수 일시, 수정 일시가 함께 조회된다. 지정되지 않은 담당자는 null이다 [S, M]
- 정상: 전체 건수가 함께 조회된다. 건수도 목록과 같은 조건으로 센다 [S, M]
- 정상: 조회할 수 있는 프로젝트가 없으면 오류 없이 빈 목록과 0건이 조회된다. 권한은 있지만 전체 범위가 아니고 지정된 프로젝트도 없는 사용자가 해당한다 [S]
- 정상: 정렬을 선택하지 않으면 생성 일시의 최신순으로 조회된다(10장 12) [S, M]
- 대안: 상태별 목록 조회. 선택한 상태의 프로젝트만 조회되고, 여러 개를 선택하면 그 가운데 하나에 해당하는 프로젝트가 조회된다 [S, M]
- 대안: 검색어가 프로젝트명, 과정명, 과정 코드 가운데 하나에 들어 있는 프로젝트만 조회된다. 대소문자와 앞뒤 공백은 무시하고, 검색어가 공백뿐이면 검색 조건을 적용하지 않는다 [S, M]
- 대안: `mine`이 true이면 범위 안에서 현재 사용자가 과정 개발자이거나 검수자인 프로젝트만 조회된다 [S, M]
- 대안: 선택한 정렬(생성 일시, 수정 일시, 프로젝트명의 오름차순과 내림차순)로 조회된다. 값이 같으면 2차 기준을 따른다(10장 12) [S, M]
- 대안: 선택한 페이지의 프로젝트만 조회된다. 선택하지 않으면 첫 페이지에 20건이고 전체 건수는 페이지와 무관하다 [S, M]
- 대안: 과정을 등록한 프로젝트는 등록된 과정의 ID가 함께 조회된다(10장 13) [M]
- 예외: 검색어가 50자를 초과하면 오류를 반환한다(400) [S]
- 예외: 페이지 번호가 음수이거나 한 페이지의 건수가 1~100을 벗어나면 오류를 반환한다(400) [S]
- 예외: 허용하지 않는 정렬이면 오류를 반환한다(400, 사유 코드 `COMMON_SORT_NOT_ALLOWED`) [S]
- 예외: 조회 권한(`dev_project:read`)이 없으면 오류를 반환한다(403) [S]

상태 값이 `DevProjectStatus`가 아닐 때의 400은 Controller 단계의 형식 오류이다. 스프링의 바인딩이므로 테스트하지 않는다.

### 9.2 UC-D01 개발 프로젝트 생성 – 신규

API ② `POST /course-dev-projects` → `CourseDevProjectService.create`(`targetCourseId`가 null)

- 정상: 프로젝트명, 과정 코드, 과정명으로 생성하면 프로젝트와 빈 개발과정이 `DRAFT` 상태로 함께 저장된다. 생성자는 현재 사용자이고 개정 대상은 null이다(R9, R11) [S, E]
- 정상: `COURSE_DEVELOPER` 역할 사용자가 생성하면 본인이 과정 개발자로 지정된다. 검수자는 지정되지 않는다(R10) [S]
- 대안: `COURSE_DEV_MANAGER` 역할 사용자가 생성하면 과정 개발자가 지정되지 않는다(R10) [S]
- 대안: 두 역할을 함께 가진 사용자, 두 역할이 모두 없는 사용자가 생성했을 때의 과정 개발자는 10장 7의 결정을 따른다 [S]
- 대안: API 요청 시 교육 목표와 설명이 누락된 경우 null로 저장된다 [S]
- 대안: 응답에 개발과정과 과정 개발자의 이름이 포함된다 [S]
- 예외: 그 과정 코드를 쓰는 과정이 이미 있으면 오류를 반환한다(400 `COMMON_DUPLICATE_CODE`). 과정의 버전과 상태는 따지지 않는다(R12) [S: 과정 Service의 판단이 true이다]
- 예외: 그 과정 코드를 쓰는 개발과정이 이미 있으면 오류를 반환한다(400 `COMMON_DUPLICATE_CODE`, R12) [S, M: `existsDevCourseByCode`]
- 예외: 프로젝트명이 누락되었거나 공백뿐이거나 200자를 초과하면 오류를 반환한다(400) [S]
- 예외: 개발과정(`course`)이 누락된 경우 오류를 반환한다(400) [S]
- 예외: 과정 코드가 누락되었거나 2~50자의 영문 대문자, 숫자, 밑줄이 아니면 오류를 반환한다(400, 필드 `course.code`. 사유 코드는 10장 19) [S]
- 예외: 과정명이 누락되었거나 200자를 초과하면, 교육 목표가 5,000자를 초과하면, 설명이 10,000자를 초과하면 오류를 반환한다(400) [S]
- 예외: 오류를 반환한 경우 프로젝트와 개발과정을 저장하지 않는다 [S: 매퍼의 `insert`, `insertDevCourse`가 호출되지 않는다]
- 예외: 생성 권한(`dev_project:create`)이 없으면 오류를 반환한다(403). 입력 오류가 함께 있어도 403이다 [S]

과정 Service의 권한(`course:read`)이 없는 사용자가 생성하면 403이 된다(7.1). 과정 Service를 목으로 대체하는 Service 테스트에서는 확인할 수 없고, 기본 역할에서는 생기지 않는다.

### 9.3 UC-D02 개발 프로젝트 생성 – 기존 과정 개정

API ② `POST /course-dev-projects` → `CourseDevProjectService.create`(`targetCourseId`가 있음)

- 정상: 개정할 과정을 선택해 생성하면 그 과정의 표준 구성(차시, 과제, 시험과 문항, 설문과 문항)이 개발 커리큘럼으로 복사된다. 항목의 ID는 새로 생성되고 값과 순서는 동일하다(R15) [S: 매퍼에 넘긴 항목의 값, E: 과정 모듈이 구현된 뒤]
- 정상: 프로젝트에 개정 대상이 기록되고 상태는 `DRAFT`이다 [S]
- 정상: 같은 코드를 쓰는 과정과 개발과정이 있어도 생성된다. 개정은 코드의 중복을 확인하지 않는다(R13) [S]
- 대안: 시험 문항과 설문 문항의 선택지가 그대로 복사된다. 선택지가 없는 문항은 null이다 [S]
- 예외: 사용 중단된(`DEPRECATED`) 과정을 선택하면 오류를 반환한다(400 `COMMON_INVALID_STATE`, R14) [S]
- 예외: 개정 대상 과정이 없으면 찾을 수 없다(404). `details`의 이름은 10장 5 [S]
- 예외: 과정 코드가 대상 과정의 코드와 다르면 오류를 반환한다(400 `COMMON_VALIDATION_FAILED`, 필드 `course.code`, R13) [S]
- 예외: 오류를 반환한 경우 프로젝트, 개발과정, 복사할 항목을 저장하지 않는다 [S]

### 9.4 프로젝트 상세 조회 (전용 유스케이스 없음)

API ③ `GET /course-dev-projects/{courseDevProjectId}` → `CourseDevProjectService.get`

- 정상: 프로젝트의 내용이 개발과정, 담당자의 이름과 함께 조회된다 [S, M, E]
- 정상: 항목의 건수(차시, 과제, 시험, 시험 문항, 설문, 설문 문항)와 차시의 총 재생 시간이 함께 조회된다. 항목이 없으면 모두 0이다(R35, R36) [S, M: `selectCounts`]
- 정상: 과정을 등록한 프로젝트는 등록된 과정의 ID가, 등록하지 않은 프로젝트는 null이 조회된다(R37) [M]
- 정상: 전체 범위의 사용자는 모든 프로젝트를, 그 밖의 사용자는 본인이 과정 개발자인 프로젝트를 조회한다. 프로젝트의 상태와 무관하다 [S]
- 예외: 없는 프로젝트는 찾을 수 없다(404, `details.courseDevProjectId`) [S]
- 예외: 담당하지 않는 프로젝트는 없는 프로젝트와 동일하게 찾을 수 없다(404). 본인이 검수자로만 지정된 프로젝트도 전체 범위가 아니면 같다 [S]
- 예외: 조회 권한(`dev_project:read`)이 없으면 오류를 반환한다(403) [S]
- 예외: 프로젝트 ID가 null이면 오류를 반환한다(400, 필드 `courseDevProjectId`, 사유 코드 `COMMON_NOT_NULL`) [S]

### 9.5 프로젝트 기본 정보 수정 (전용 유스케이스 없음)

API ④ `PUT /course-dev-projects/{courseDevProjectId}` → `CourseDevProjectService.update`

- 정상: 프로젝트명과 개발과정의 과정명, 교육 목표, 설명이 요청의 값으로 교체되고 수정 일시가 갱신된다 [S, M]
- 정상: 과정 코드와 개정 대상은 변경되지 않는다(R16) [M]
- 정상: `DRAFT`, `DEVELOPING`인 프로젝트는 상태가 그대로이다(R3) [S]
- 대안: `REJECTED`인 프로젝트를 수정하면 `DEVELOPING`으로 전환된다. 반려 사유는 남는다(R3) [S]
- 대안: API 요청 시 교육 목표와 설명이 누락된 경우 null로 저장된다(10장 10) [S]
- 예외: `REVIEWING`, `APPROVED`인 프로젝트는 수정할 수 없다(400 `COMMON_INVALID_STATE`, R1) [S]
- 예외: 조회한 뒤 다른 요청이 상태를 변경한 경우 오류를 반환한다(400 `COMMON_INVALID_STATE`) [S: `update`가 0을 반환한다, M: `expectedStatus`가 다르면 한 행도 변경하지 않는다]
- 예외: 프로젝트명이나 과정명이 누락되었거나 200자를 초과하면, `course`가 누락되면, 교육 목표가 5,000자를 초과하면, 설명이 10,000자를 초과하면 오류를 반환한다(400) [S]
- 예외: 없는 프로젝트, 담당하지 않는 프로젝트는 찾을 수 없다(404). `REVIEWING`, `APPROVED` 상태여도 404이다 [S]
- 예외: 수정 권한(`dev_project:update`)이 없으면 오류를 반환한다(403) [S]

### 9.6 UC-D03 개발 프로젝트 담당자 지정

API ⑤ `PUT /course-dev-projects/{courseDevProjectId}/assignees` → `CourseDevProjectService.assign`

- 정상: 과정 개발자와 검수자를 지정하면 저장되고 응답에 두 담당자의 ID와 이름이 포함된다(R17) [S, M]
- 대안: null이면 그 담당자를 비운다 [S]
- 대안: `REVIEWING`인 프로젝트에도 지정할 수 있다(R7) [S]
- 예외: `COURSE_DEVELOPER` 역할이 없는 사용자를 과정 개발자로 지정하면 오류를 반환한다(400 `COMMON_VALIDATION_FAILED`, 필드 `courseDeveloperId`) [S: identity Service의 판단이 false이다]
- 예외: `COURSE_DEV_MANAGER` 역할이 없는 사용자를 검수자로 지정하면 오류를 반환한다(400, 필드 `reviewerId`) [S]
- 예외: 비활성 사용자나 없는 사용자를 지정하면 오류를 반환한다(400). 역할이 없는 경우와 사유를 구분할지는 10장 1 [S]
- 예외: `APPROVED`인 프로젝트는 지정할 수 없다(400 `COMMON_INVALID_STATE`, R7) [S]
- 예외: 조회한 뒤 다른 요청이 상태를 변경한 경우 오류를 반환한다(400) [S]
- 예외: 오류를 반환한 경우 담당자를 저장하지 않는다 [S]
- 예외: 없는 프로젝트는 찾을 수 없다(404). 지정 권한은 있지만 전체 범위가 아닌 사용자에게는 담당하지 않는 프로젝트도 같다 [S]
- 예외: 지정 권한(`dev_project:assign`)이 없으면 오류를 반환한다(403) [S]

요청에서 키가 누락된 경우와 변경하지 않는 담당자를 다시 검증할지는 10장 11의 결정에 따라 기능이 추가된다.

### 9.7 프로젝트 삭제 (전용 유스케이스 없음)

API ⑥ `DELETE /course-dev-projects/{courseDevProjectId}` → `CourseDevProjectService.delete`

- 정상: `DRAFT`, `DEVELOPING`, `REJECTED`인 프로젝트를 삭제하면 개발과정과 개발 커리큘럼(차시, 과제, 시험과 문항, 설문과 문항)이 함께 삭제된다(R6) [S: 삭제의 순서, M: 외래키를 켠 상태에서 그 순서로 삭제된다]
- 예외: `REVIEWING`, `APPROVED`인 프로젝트는 삭제할 수 없다(400 `COMMON_INVALID_STATE`, R6). 과정을 등록한 프로젝트는 항상 `APPROVED`이다 [S]
- 예외: 조회한 뒤 다른 요청이 상태를 변경한 경우 오류를 반환한다(400) [S, M: 상태가 다르면 삭제하지 않는다]
- 예외: 없는 프로젝트, 담당하지 않는 프로젝트는 찾을 수 없다(404) [S]
- 예외: 삭제 권한(`dev_project:delete`)이 없으면 오류를 반환한다(403) [S]

### 9.8 UC-D04 커리큘럼 설계

#### 개발 커리큘럼 조회

API ⑩ `GET /course-dev-projects/{courseDevProjectId}/curriculum` → `DevCurriculumService.get`

- 정상: 차시, 과제, 시험, 설문이 각각 순서(`sortOrder`, 같으면 ID)대로 조회되고 시험과 설문에는 문항이 순서대로 포함된다 [S, M]
- 정상: 시험 문항에는 정답이 포함되고 선택지는 목록으로 조회된다. 선택지가 없는 문항은 null이다 [S]
- 정상: 항목이 없으면 네 목록이 모두 빈 목록이다 [S]
- 정상: `REVIEWING`, `APPROVED`인 프로젝트의 커리큘럼도 조회된다. 검수자가 검토할 때 쓴다(UC-D07의 1단계) [S]
- 예외: 없는 프로젝트, 담당하지 않는 프로젝트는 찾을 수 없다(404) [S]
- 예외: 조회 권한(`dev_curriculum:read`)이 없으면 오류를 반환한다(403) [S]

#### 항목의 등록, 수정, 삭제에 공통인 것 (⑪~㉕)

- 정상: `DRAFT`, `REJECTED`인 프로젝트의 항목을 등록하거나 수정하면 프로젝트가 `DEVELOPING`으로 전환된다. `DEVELOPING`이면 그대로이다(R2) [S, E]
- 대안: 항목을 삭제할 때 전환할지는 10장 9의 결정을 따른다 [S]
- 예외: `REVIEWING`, `APPROVED`인 프로젝트의 항목은 등록, 수정, 삭제할 수 없다(400 `COMMON_INVALID_STATE`, R1) [S]
- 예외: 없는 프로젝트, 담당하지 않는 프로젝트는 찾을 수 없다(404) [S]
- 예외: 그 프로젝트의 것이 아닌 항목은 없는 항목과 동일하게 찾을 수 없다(404, `details`는 그 항목의 ID. R25). 잠금 상태와의 확인 순서는 10장 17 [S]
- 예외: 오류를 반환한 경우 프로젝트의 상태를 전환하지 않는다 [S: `projectMapper.update`가 호출되지 않는다]
- 예외: 전환을 저장할 때 조회한 뒤 다른 요청이 상태를 변경한 경우 오류를 반환한다(400) [S]
- 예외: 등록 권한(`dev_curriculum:create`), 수정 권한(`dev_curriculum:update`), 삭제 권한(`dev_curriculum:delete`)이 없으면 오류를 반환한다(403) [S]

#### 개발 차시

API ⑪ `POST …/dev-lessons` → `createLesson`, ⑫ `PUT …/dev-lessons/{devLessonId}` → `updateLesson`, ⑬ `DELETE …/dev-lessons/{devLessonId}` → `deleteLesson`

- 정상: 차시를 등록하면 생성된 ID(`devLessonId`)가 반환된다 [S, M, E]
- 정상: 차시를 수정하면 제목, 순서, 재생 시간, 콘텐츠 주소가 요청의 값으로 교체되고 수정된 차시가 반환된다 [S, M]
- 정상: 차시를 삭제한다 [S, M]
- 대안: API 요청 시 콘텐츠 주소가 누락된 경우 null로 저장된다 [S]
- 대안: 수정할 때 순서를 그대로 두어도 자신과는 겹치지 않는다(R26) [S, M]
- 예외: 순서가 같은 개발과정의 다른 차시와 겹치면 오류를 반환한다(400, 필드 `sortOrder`). 등록과 수정에서 모두 확인한다(R26) [S, M: `existsLessonBySortOrder`]
- 예외: 제목이 누락되었거나 200자를 초과하면, 순서나 재생 시간이 누락되었거나 1 미만이면, 콘텐츠 주소가 500자를 초과하면 오류를 반환한다(400) [S]

#### 개발 과제

API ⑭ `POST …/dev-assignments` → `createAssignment`, ⑮ `PUT …/dev-assignments/{devAssignmentId}` → `updateAssignment`, ⑯ `DELETE …/dev-assignments/{devAssignmentId}` → `deleteAssignment`

- 정상: 과제를 등록하면 생성된 ID(`devAssignmentId`)가 반환된다 [S, M]
- 정상: 과제를 수정하면 요청의 값으로 교체되고 수정된 과제가 반환된다 [S, M]
- 정상: 과제를 삭제한다 [S, M]
- 대안: API 요청 시 만점이 누락된 경우 100, 필수 여부가 누락된 경우 true로 저장된다(R34). 수정 요청에서의 기본값은 10장 10 [S]
- 대안: 순서가 다른 과제와 같아도 등록된다(R33) [S]
- 예외: 제목이 누락되었거나 200자를 초과하면, 설명이 누락되었거나 10,000자를 초과하면, 만점이 1~1000을 벗어나면, 순서가 누락되었거나 1 미만이면 오류를 반환한다(400) [S]

#### 개발 시험

API ⑰ `POST …/dev-exams` → `createExam`, ⑱ `PUT …/dev-exams/{devExamId}` → `updateExam`, ⑲ `DELETE …/dev-exams/{devExamId}` → `deleteExam`

- 정상: 시험을 등록하면 생성된 ID(`devExamId`)가 반환된다 [S, M]
- 정상: 시험을 수정하면 요청의 값으로 교체되고 수정된 시험이 반환된다. 문항은 변경되지 않는다 [S, M]
- 정상: 시험을 삭제하면 소속 문항도 함께 삭제된다(R32) [S, M]
- 대안: API 요청 시 필수 여부가 누락된 경우 true로 저장된다(R34) [S]
- 대안: 순서가 다른 시험과 같아도 등록된다(R33) [S]
- 예외: 제목이 누락되었거나 200자를 초과하면, 제한 시간이 누락되었거나 1~300을 벗어나면, 합격 점수가 누락되었거나 0~100을 벗어나면, 응시 횟수가 누락되었거나 1~10을 벗어나면, 순서가 누락되었거나 1 미만이면 오류를 반환한다(400) [S]

#### 개발 시험 문항

API ⑳ `POST …/dev-exams/{devExamId}/dev-exam-questions` → `createExamQuestion`, ㉑ `PUT …/dev-exam-questions/{devExamQuestionId}` → `updateExamQuestion`, ㉒ `DELETE …/dev-exam-questions/{devExamQuestionId}` → `deleteExamQuestion`

- 정상: `MULTIPLE` 문항을 선택지, 정답과 함께 등록하면 생성된 ID(`devExamQuestionId`)가 반환된다 [S, M]
- 정상: `SHORT` 문항은 정답과 함께, `ESSAY` 문항은 선택지와 정답 없이 등록한다(R28) [S]
- 정상: 문항을 수정하면 요청의 값으로 교체되고 수정된 문항이 반환된다. 유형도 변경할 수 있다 [S, M]
- 정상: 문항을 삭제한다 [S, M]
- 대안: 유형이 쓰지 않는 값은 저장하지 않는다. `SHORT`, `ESSAY`의 선택지와 `ESSAY`의 정답은 요청에 있어도 null로 저장되고, 정답은 앞뒤 공백을 제거해 저장된다(R29) [S]
- 대안: 다른 시험의 문항과는 순서가 같아도 된다(R27) [S, M]
- 예외: `MULTIPLE`인데 선택지가 누락되었거나 2~10개가 아니거나, 공백뿐이거나 500자를 초과하는 선택지가 있으면 오류를 반환한다(400, 필드 `choices`. R28) [S]
- 예외: `MULTIPLE`의 정답이 누락되었거나 정수가 아니거나 1~선택지 수를 벗어나면 오류를 반환한다(400, 필드 `answer`. R28) [S]
- 예외: `SHORT`의 정답이 누락되었거나 500자를 초과하면 오류를 반환한다(400, 필드 `answer`. R28) [S]
- 예외: 순서가 같은 시험의 다른 문항과 겹치면 오류를 반환한다(400, 필드 `sortOrder`. R27) [S, M: `existsExamQuestionBySortOrder`]
- 예외: 유형 규칙의 위반과 순서의 중복이 함께 있으면 `errors[]`에 모두 담는다(10장 2) [S]
- 예외: 유형이 누락되면, 문제가 누락되었거나 2,000자를 초과하면, 배점이 누락되었거나 1~100을 벗어나면, 순서가 누락되었거나 1 미만이면 오류를 반환한다(400) [S]
- 예외: 그 프로젝트의 것이 아닌 시험은 찾을 수 없고(404, `details.devExamId`), 그 시험의 것이 아닌 문항도 찾을 수 없다(404, `details.devExamQuestionId`) [S]

#### 개발 설문

API ㉓ `POST …/dev-surveys` → `createSurvey`, ㉔ `PUT …/dev-surveys/{devSurveyId}` → `updateSurvey`, ㉕ `DELETE …/dev-surveys/{devSurveyId}` → `deleteSurvey`

- 정상: 설문을 문항과 함께 등록하면 생성된 ID(`devSurveyId`)가 반환된다(R30) [S, M]
- 정상: 설문을 수정하면 문항 전체가 요청의 문항으로 교체된다. 기존 문항은 삭제되고 문항의 ID는 새로 생성된다. 응답에 문항이 순서대로 포함된다(R31) [S, M]
- 정상: 설문을 삭제하면 소속 문항도 함께 삭제된다(R32) [S, M]
- 대안: API 요청 시 필수 여부가 누락된 경우 false로 저장된다(R34) [S]
- 대안: `RATING`, `TEXT` 문항의 선택지는 요청에 있어도 저장하지 않는다(R29) [S]
- 대안: 순서가 다른 설문과 같아도 등록된다(R33) [S]
- 예외: 문항이 누락되었거나 0개이거나 50개를 초과하면 오류를 반환한다(400, 필드 `questions`) [S]
- 예외: `CHOICE` 문항의 선택지가 누락되었거나 2~10개가 아니면 오류를 반환한다(400, 필드 `questions[i].choices`. R30) [S]
- 예외: 문항의 순서가 요청 안에서 겹치면 오류를 반환한다(400, 필드 `questions[i].sortOrder`. R30) [S]
- 예외: 문항의 유형이 누락되면, 문제가 누락되었거나 500자를 초과하면, 순서가 누락되었거나 1 미만이면 오류를 반환한다(400) [S]
- 예외: 제목이 누락되었거나 200자를 초과하면, 순서가 누락되었거나 1 미만이면 오류를 반환한다(400) [S]

### 9.9 UC-D05 차시, 문항 일괄 가져오기

API ㉛ `POST …/dev-lessons/import` → `DevCurriculumService.importLessons`, ㉜ `POST …/dev-exams/{devExamId}/dev-exam-questions/import` → `importExamQuestions`

공통 기반의 결정(10장 3)에 따라 달라질 수 있다. 아래는 명세와 v2의 동작이다.

- 정상: `validate`는 파일의 행을 검증만 하고 저장하지 않는다. 전체 행 수, 유효한 행 수, 오류 행 수, 오류 목록(행, 필드, 사유)을 반환한다 [S]
- 정상: `commit`은 모든 행이 유효하면 한 번에 저장하고 생성 건수를 반환한다 [S]
- 정상: `commit`으로 저장하면 `DRAFT`, `REJECTED`인 프로젝트가 `DEVELOPING`으로 전환된다. `validate`는 전환하지 않는다(R2) [S]
- 대안: API 요청 시 `mode`가 누락된 경우 `validate`로 처리한다 [S]
- 대안: 한 행에 오류가 여러 개여도 오류 행 수는 한 번만 세고, 유효한 행 수는 전체 행 수에서 오류 행 수를 뺀 값이다(R39) [S]
- 대안: 행 번호는 열 이름 행을 뺀 1부터이다 [S]
- 예외: `commit`인데 오류 행이 있으면 오류를 반환하고(400 `COMMON_VALIDATION_FAILED`) 한 행도 저장하지 않는다. 프로젝트의 상태도 전환하지 않는다 [S]
- 예외: 행의 값이 등록 API의 규칙을 위반하면 그 행의 오류로 보고한다. 필수 값의 누락, 정수가 아닌 값, 범위 밖의 값, 올바르지 않은 유형 이름, 문항의 유형 규칙 위반이다 [S]
- 예외: 순서가 저장된 항목이나 파일의 앞선 행과 겹치면 그 행의 오류로 보고한다(R26, R27) [S]
- 예외: 파일이 누락되었거나 비었으면, 형식이 올바르지 않으면, 10MB를 초과하면, 1,000행을 초과하면, 열 이름 행이 없으면 오류를 반환한다(400, 필드 `file`) [S 또는 공통 기반의 테스트]
- 예외: `mode`가 `validate`, `commit`이 아니면 오류를 반환한다(400, 필드 `mode`) [S]
- 예외: `REVIEWING`, `APPROVED`인 프로젝트는 `validate`에서도 오류를 반환한다(400 `COMMON_INVALID_STATE`, R1) [S]
- 예외: ㉜에서 그 프로젝트의 것이 아닌 시험은 찾을 수 없다(404, `details.devExamId`) [S]
- 예외: 없는 프로젝트, 담당하지 않는 프로젝트는 찾을 수 없다(404) [S]
- 예외: 가져오기 권한(`dev_curriculum:import`)이 없으면 오류를 반환한다(403) [S]

### 9.10 UC-D06 검수 요청

API ⑦ `POST /course-dev-projects/{courseDevProjectId}/submit` → `CourseDevProjectService.submit`

- 정상: `DEVELOPING`인 프로젝트의 검수를 요청하면 `REVIEWING`이 되고 검수 요청 일시가 기록된다. 응답은 프로젝트의 ID, 상태, 검수 요청 일시이다(R20) [S, E]
- 대안: `DRAFT`인 프로젝트도 요청할 수 있다. 구성을 복사한 개정 프로젝트가 해당한다(R4) [S]
- 대안: `REJECTED`인 프로젝트를 다시 요청하면 이전 반려 사유가 비워진다(R20) [S]
- 대안: 과제, 시험, 설문이 없어도 차시가 1건 이상이면 요청할 수 있다(R19) [S]
- 예외: 차시가 없으면 오류를 반환한다(400 `COMMON_VALIDATION_FAILED`, R19) [S]
- 예외: 문항이 없는 시험이 있으면 오류를 반환한다(400, R19) [S]
- 예외: 선택지나 정답이 없는 `MULTIPLE` 문항이 있으면 오류를 반환한다(400, R19). 매퍼의 반환값으로 그런 문항을 꾸며 확인한다 [S]
- 예외: 문항이 없는 설문이 있으면 오류를 반환한다(400, R19) [S]
- 예외: 위반이 여러 개이면 `errors[]`에 모두 담는다. 필드 이름은 10장 22 [S]
- 예외: 완결성을 위반한 경우 프로젝트의 상태를 변경하지 않는다 [S]
- 예외: `REVIEWING`, `APPROVED`인 프로젝트는 요청할 수 없다(400 `COMMON_INVALID_STATE`, R4). 상태를 완결성보다 먼저 확인한다 [S]
- 예외: 조회한 뒤 다른 요청이 상태를 변경한 경우 오류를 반환한다(400) [S]
- 예외: 없는 프로젝트, 담당하지 않는 프로젝트는 찾을 수 없다(404) [S]
- 예외: 검수 요청 권한(`dev_project:submit`)이 없으면 오류를 반환한다(403) [S]

검수자에게 발송하는 알림은 10장 15의 결정을 따른다. 테스트 대상이 아니다.

### 9.11 UC-D07 검수 승인

API ⑧ `POST /course-dev-projects/{courseDevProjectId}/approve` → `CourseDevProjectService.approve`. 1단계의 검토는 ③과 ⑩으로 한다(9.4, 9.8).

- 정상: `REVIEWING`인 프로젝트를 승인하면 `APPROVED`가 되고 검수 일시가 기록된다. 응답은 프로젝트의 ID, 상태, 검수 일시이다(R22) [S, E]
- 정상: 승인된 프로젝트와 그 커리큘럼은 변경할 수 없다(R1). 9.5와 9.8의 예외가 확인한다
- 대안: API 요청 시 의견(`comment`)이 누락되어도 승인된다. 의견은 저장하지 않는다(R24, 10장 20) [S]
- 대안: 과정 개발자가 지정되지 않은 프로젝트도 승인할 수 있다 [S]
- 대안: 그 프로젝트의 검수자로 지정되지 않은 사용자도 전체 범위이면 승인할 수 있다 [S]
- 예외: 현재 사용자가 그 프로젝트의 과정 개발자이면 오류를 반환한다(403 `COMMON_FORBIDDEN`. `details.permission`은 없다. R21) [S]
- 예외: `REVIEWING`이 아닌 프로젝트는 승인할 수 없다(400 `COMMON_INVALID_STATE`, R5) [S]
- 예외: 의견이 500자를 초과하면 오류를 반환한다(400) [S]
- 예외: 조회한 뒤 다른 요청이 상태를 변경한 경우 오류를 반환한다(400). 승인과 반려가 동시에 요청된 경우이다 [S]
- 예외: 없는 프로젝트, 담당하지 않는 프로젝트는 찾을 수 없다(404) [S]
- 예외: 승인 권한(`dev_project:approve`)이 없으면 오류를 반환한다(403) [S]

### 9.12 UC-D08 검수 반려

API ⑨ `POST /course-dev-projects/{courseDevProjectId}/reject` → `CourseDevProjectService.reject`

- 정상: `REVIEWING`인 프로젝트를 반려하면 `REJECTED`가 되고 반려 사유와 검수 일시가 기록된다. 응답은 프로젝트의 ID, 상태, 검수 일시이다(R23) [S]
- 정상: 반려된 프로젝트는 다시 수정하고 검수를 요청할 수 있다(R3, R4). 9.5와 9.10이 확인한다
- 대안: 현재 사용자가 그 프로젝트의 과정 개발자여도 반려할 수 있다. 명세가 막는 것은 승인뿐이다(`SPEC:1554`). v2도 같다 [S]
- 예외: 사유가 누락되었거나 공백뿐이거나 500자를 초과하면 오류를 반환한다(400, 필드 `reason`) [S]
- 예외: `REVIEWING`이 아닌 프로젝트는 반려할 수 없다(400 `COMMON_INVALID_STATE`, R5) [S]
- 예외: 조회한 뒤 다른 요청이 상태를 변경한 경우 오류를 반환한다(400) [S]
- 예외: 없는 프로젝트, 담당하지 않는 프로젝트는 찾을 수 없다(404) [S]
- 예외: 반려 권한(`dev_project:reject`)이 없으면 오류를 반환한다(403) [S]

### 9.13 UC-D09 과정 등록 (개발 프로젝트 쪽)

API ㉖ `POST /course-dev-projects/{courseDevProjectId}/publish-course` → `CourseDevProjectService.publishCourse`. 과정이 생성되는 쪽의 기능은 과정 모듈의 도시에가 다룬다.

- 정상: `APPROVED`인 프로젝트의 등록을 요청하면 개발과정과 개발 커리큘럼 전체를 순서대로 담아 과정 Service에 등록을 시키고 그 응답을 그대로 반환한다(R8) [S: 과정 Service에 넘긴 값]
- 정상: 넘기는 값은 프로젝트의 ID, 개정 대상의 ID, 과정 코드, 과정명, 교육 목표, 설명, 차시, 과제, 시험과 문항, 설문과 문항이다. 요청의 등록 옵션은 그대로 넘긴다(7.4) [S]
- 정상: 등록한 뒤 프로젝트의 상태와 값은 변경되지 않는다 [S: `projectMapper.update`가 호출되지 않는다]
- 예외: `APPROVED`가 아닌 프로젝트는 등록할 수 없다(400 `COMMON_INVALID_STATE`, R8). 과정 Service를 호출하지 않는다 [S]
- 예외: 없는 프로젝트는 찾을 수 없다(404). 프로젝트의 범위를 판단할지는 10장 4 [S]
- 예외: 등록 권한(`course:publish`)이 없으면 오류를 반환한다(403) [S]

이미 등록한 프로젝트, 사용 중단된 개정 대상, 버전의 계산, 이전 버전의 사용 중단은 과정 Service가 확인하고 처리한다(7.4).

### 9.14 UC-M24 현황, 성적 추출 (개발 커리큘럼)

API ㉝ `GET /course-dev-projects/{courseDevProjectId}/export` → `DevCurriculumService.export`

- 정상: 프로젝트의 개발 커리큘럼 전체(차시, 과제, 시험과 문항, 설문과 문항)가 파일로 반환된다. 데이터는 변경되지 않는다 [S]
- 정상: `REVIEWING`, `APPROVED`인 프로젝트도 추출할 수 있다 [S]
- 대안: 형식을 선택하지 않았을 때의 기본 형식과 `csv`의 선택은 10장 3의 결정을 따른다 [S]
- 대안: 항목이 없으면 열 이름만 있는 파일이다 [S]
- 예외: 형식이 허용하는 값이 아니면 오류를 반환한다(400, 필드 `format`) [S]
- 예외: 없는 프로젝트, 담당하지 않는 프로젝트는 찾을 수 없다(404). 유스케이스의 "범위 밖의 대상"이 이 경우이다(`UC:859`) [S]
- 예외: 추출 권한(`dev_curriculum:export`)이 없으면 오류를 반환한다(403) [S]

상한(예: 50,000건) 초과의 400은 프로젝트 하나의 커리큘럼에서는 생기기 어렵다. 공통 기반이 확인한다. 감사 로그는 10장 15의 결정을 따른다.

### 9.15 여러 API에 걸친 것

- 예외: 권한이 없으면 입력 오류가 함께 있어도 403이다(실행 순서) [S]
- 예외: 입력 오류가 있으면 없는 프로젝트여도 400이다(실행 순서) [S]
- 예외: 담당하지 않는 프로젝트는 `REVIEWING`, `APPROVED` 상태여도 404이다(실행 순서) [S]
- 정상: 여러 역할의 권한은 합집합이다. `COURSE_DEVELOPER`와 `COURSE_DEV_MANAGER`를 함께 가진 사용자는 본인이 과정 개발자로 지정되지 않은 프로젝트의 커리큘럼도 변경할 수 있다(`SPEC:1602`와 같은 경우이며 v2와 결과가 다르다. 5.1의 2) [S]
- 예외: `SYSTEM_ADMIN` 역할만 가진 사용자는 모든 API가 403이다(`SPEC:124`) [S: 권한이 없는 사용자의 403으로 확인된다]
- 예외: 과정 개발자로 지정된 뒤 `COURSE_DEVELOPER` 역할이 회수된 사용자는 권한이 없어 403이다(R18) [S: 권한이 없는 사용자의 403으로 확인된다]
- 예외: Service를 직접 호출할 때 ID(`courseDevProjectId`, `devLessonId`, `devAssignmentId`, `devExamId`, `devExamQuestionId`, `devSurveyId`)가 null이면 오류를 반환한다(400, 필드는 파라미터 이름, 사유 코드 `COMMON_NOT_NULL`). 기능마다 Service 테스트가 확인한다(CLAUDE.md "검증") [S]

인증되지 않은 요청은 401이고 경로의 ID 형식이 올바르지 않으면 400이다. 둘 다 Service에 이르기 전의 공통 동작이며 이 모듈의 테스트 대상이 아니다. 공통 동작은 `common.web`의 테스트가 다룬다(CLAUDE.md "테스트"). 그 테스트가 401과 ID의 형식 오류까지 확인하는지는 읽지 않아 확인하지 못했다.

### 9.16 매퍼 테스트가 확인하는 것

`CourseDevProjectMapperTest`

- `selectById`는 `insert`, `insertDevCourse`로 저장한 모든 필드와 조인 값(개발과정, 담당자의 이름, 등록된 과정의 ID)을 그대로 읽는다. 없는 ID면 null이다.
- 담당자가 지정되지 않았으면 이름이 null이고, 등록된 과정이 없으면 `publishedCourseId`가 null이다.
- `selectList`는 조건이 없으면 모든 프로젝트를 조회한다. `developerId`, `mineId`(과정 개발자 또는 검수자), `statuses`(여러 개), `keyword`(프로젝트명, 과정명, 과정 코드, 대소문자와 앞뒤 공백 무시, 공백뿐이면 적용하지 않음)가 각각 한정하고, 함께 주면 모두 적용된다.
- `selectList`는 정렬 값대로 조회하고 값이 같으면 2차 기준을 따른다. 선택한 페이지만 조회한다. 목록의 항목도 모든 필드가 채워진다.
- `selectCount`는 같은 조건으로 세고 페이지와 무관하다.
- `update`는 프로젝트명, 담당자, 상태, 반려 사유, 검수 요청 일시, 검수 일시, 수정 일시를 저장하고 개정 대상, 생성자, 생성 일시는 변경하지 않는다. `expectedStatus`가 저장된 상태와 다르면 한 행도 변경하지 않는다.
- `delete`는 상태가 같을 때만 삭제한다.
- `updateDevCourse`는 과정명, 교육 목표, 설명, 수정 일시를 저장하고 과정 코드는 변경하지 않는다. `deleteDevCourseByProjectId`, `existsDevCourseByCode`.

`DevCurriculumMapperTest`

- 항목마다 `insert~`로 저장한 모든 필드를 `select~ById`가 그대로 읽는다. 없는 ID면 null이다.
- `select~ByDevCourseId`는 그 개발과정의 항목만 `SORT_ORDER`, `ID` 순으로 조회한다. 문항의 `~ByDevCourseId`는 다른 개발과정의 시험, 설문에 속한 문항을 제외한다.
- `update~`는 값을 교체하고 소속(`DEV_COURSE_ID`, `DEV_EXAM_ID`)과 생성 일시는 변경하지 않는다.
- `existsLessonBySortOrder`는 같은 개발과정의 다른 차시만 대상으로 한다(자신과 다른 개발과정의 차시는 제외). `existsExamQuestionBySortOrder`는 같은 시험의 다른 문항만 대상으로 한다.
- `delete~`는 그 항목만, `delete~ByDevExamId`, `delete~ByDevSurveyId`, `delete~ByDevCourseId`는 소속 항목 전부를 삭제하고 다른 소속의 항목은 남긴다.
- `selectCounts`는 여섯 건수와 재생 시간의 합을 반환하고 항목이 없으면 모두 0이다.
- 프로젝트 삭제의 순서(문항 → 시험, 설문 → 과제, 차시 → 개발과정 → 프로젝트)로 삭제하면 외래키 위반이 없다. 이 테스트는 외래키를 켠 상태여야 한다. 공지의 매퍼 테스트는 `SET REFERENTIAL_INTEGRITY FALSE`로 시작한다(`NEWT/notice/repository/NoticeMapperTest.java:47-50`).

### 9.17 E2E의 시나리오

`CourseDevProjectE2ETest`는 주 정상 시나리오 하나를 API로 호출해 DB까지 확인한다.

1. 과정 개발자가 신규 프로젝트를 생성한다(②). 상태는 `DRAFT`이고 과정 개발자는 본인이다.
2. 차시를 등록한다(⑪). 프로젝트가 `DEVELOPING`으로 전환된다.
3. 검수를 요청한다(⑦). 상태가 `REVIEWING`이 된다.
4. 검수자가 개발 커리큘럼을 조회하고(⑩) 승인한다(⑧). 상태가 `APPROVED`가 된다.
5. 상세를 조회한다(③). 건수와 총 재생 시간, 상태가 조회된다.

- 사용자 두 명(과정 개발자, 검수자)은 `USERS`에 JDBC로 넣고 `authentication(...)`으로 요청에 넣는다.
- ②는 과정 Service(`isCodeUsed`)를 호출하므로 과정 모듈이 구현되어 있어야 한다.
- 과정 등록(㉖)까지 잇는 시나리오와 개정 프로젝트의 시나리오(②의 복사)는 과정 모듈이 구현된 뒤에 추가한다. 어느 모듈의 E2E에 둘지는 과정 모듈과 정한다.

### 9.18 시스템 처리

이 범위에는 시스템 처리(배치, 스케줄)가 없다(4.8). 자동 전환(R2, R3)은 요청 안에서 일어나며 9.5와 9.8에 적었다.

## 10. 결정이 필요한 것

규칙(CLAUDE.md, 공지 모듈)과 명세만으로는 정해지지 않는 것이다. "공통"은 다른 범위와 함께 정해야 하는 것, "구현을 막는다"는 정해지기 전에는 해당 API를 구현할 수 없는 것이다. 제안은 이 문서를 쓴 쪽의 의견이고 결정이 아니다.

| 번호 | 무엇을 | 구분 | 해당 API |
|---|---|---|---|
| 1 | identity에 묻는 메서드의 권한 | 공통, 구현을 막는다 | ⑤ |
| 2 | 사유 코드와 여러 위반을 담는 예외 | 공통, 구현을 막는다 | ②, ⑤, ⑦, ⑪, ⑫, ⑳, ㉑, ㉓, ㉔, ㉛, ㉜ |
| 3 | 추출과 가져오기의 범위 | 공통, 구현을 막는다 | ㉛, ㉜, ㉝ |
| 4 | ㉖의 분담과 프로젝트의 범위 판단 | 과정 모듈과 함께 | ㉖ |
| 5 | 개정 대상 과정을 읽는 방법과 404의 `details` 이름 | 과정 모듈과 함께 | ② |
| 6 | ⑥에서 과정 등록 여부를 과정 모듈에 물을지 | 과정 모듈과 함께 | ⑥ |
| 7 | ②의 과정 개발자 자동 지정 | | ② |
| 8 | ⑧ 본인 승인의 확인 순서와 403의 `details` | | ⑧ |
| 9 | 항목 삭제에서의 자동 전환 | | ⑬, ⑯, ⑲, ㉒, ㉕ |
| 10 | PUT의 선택 필드와 기본값 | 공통 | ④, ⑫, ⑮, ⑱, ㉑, ㉔ |
| 11 | ⑤의 키 누락과 null, 변경하지 않는 담당자의 재검증 | | ⑤ |
| 12 | 정렬의 허용 조합, 기본 정렬, 2차 기준, 검색어 | | ① |
| 13 | 응답의 모양 | 공통 | ①~⑤, ⑱, ID만 응답하는 API |
| 14 | 구조의 선택(매퍼, 엔티티, 권한 상수, Controller) | | 전부 |
| 15 | 알림, 감사 로그의 자리 표시 | 공통 | ⑦, ⑧, ⑨, ㉝ |
| 16 | 항목 변경과 검수 요청이 동시에 처리되는 경우 | | ⑦, ⑪~㉕, ㉛, ㉜ |
| 17 | 하위 항목의 확인 순서 | | ⑫~㉕ |
| 18 | `QuestionType`, 문항 규칙, 선택지 JSON 변환의 위치 | 공통 | ⑩, ⑳~㉔, ㉜, ㉖ |
| 19 | 과정 코드의 형식 검증과 `COMMON_SIZE`의 문장 | 공통 | ②, ⑳, ㉑, ㉓, ㉔ |
| 20 | 승인의 본문과 의견(`comment`)의 저장 | | ⑧ |
| 21 | 제목의 앞뒤 공백 제거 | 공통 | ②, ④, ⑪~㉔ |
| 22 | 완결성 오류의 필드 이름 | | ⑦ |
| 23 | 모듈 밖의 공용 파일을 누가 수정하는가 | 공통 | 전부 |
| 24 | 과정 코드 중복의 동시 요청 | | ② |

### 1. identity에 묻는 메서드의 권한 (공통, 구현을 막는다)

- 상황: ⑤는 지정하려는 사용자가 그 역할을 가진 활성 사용자인지 identity에 물어야 한다(R17). 판단은 그 모듈의 Service에 묻고 그 Service의 권한 확인이 그대로 적용된다(CLAUDE.md "보조 클래스", `SPEC:119`). 그 메서드가 `user:read`를 요구하면 ⑤를 호출하는 `COURSE_DEV_MANAGER`는 권한이 없어 403이 된다(`SPEC:1593`, `SPEC:1595`).
- 선택지
  - (가) 권한을 요구하지 않는 공개 메서드로 둔다. 명세의 "공개" 선언(`SPEC:121`)에 해당하지만 NEW에는 그것을 선언하는 수단이 없고, CLAUDE.md는 모든 공개 메서드에 `@RequirePermission`을 붙인다고 적는다.
  - (나) 명세 6.4를 변경해 `COURSE_DEV_MANAGER`(차수는 `COURSE_MANAGER`)에 `user:read`를 준다. 사용자 검색까지 허용된다.
  - (다) 개발 모듈의 SQL이 `USERS`, `USER_ROLE`, `ROLE`을 직접 읽는다. 판단은 그 모듈의 Service에 묻는다는 규칙에 어긋난다.
- 함께 정할 것: 메서드의 모양. identity 도시에는 `UserService.isAssignable(userId, roleCode)`가 없는 사용자, 비활성 사용자, 그 역할이 없는 사용자에 모두 false를 반환하는 것을 제안한다(`dossier-identity.md` D3). 그러면 명세가 나누어 적은 두 경우(해당 역할이 없는 사용자, 비활성 사용자. `SPEC:274-285`)의 사유가 하나가 된다. v2는 두 경우의 문장이 달랐다(`V2/identity/service/UserDirectory.java:87-98`).
- 제안: (가)와 boolean 하나. 차수의 담당자 지정(3장 ⑦)과 같은 결정을 쓴다.

### 2. 사유 코드와 여러 위반을 담는 예외 (공통, 구현을 막는다)

- 상황: 본문에서 던지는 검증 오류는 사유가 오류 코드 enum이어야 하는데(`NEW/common/error/ApiException.java:98-106`) 다음 검증에 쓸 코드가 `CommonErrorCode`에도 명세 1.3의 목록(`SPEC:101-110`)에도 없다(8.5).
  - 순서의 중복(⑪, ⑫, ⑳, ㉑, ㉓, ㉔, ㉛, ㉜)
  - 지정할 수 없는 사용자(⑤. 차수의 담당자 지정도 같다)
  - 개정인데 과정 코드가 대상 과정과 다름(②)
- 유형 규칙(R28, R30)과 완결성(R19)은 있는 코드(`COMMON_REQUIRED`, `COMMON_TYPE_MISMATCH`, `COMMON_MIN`, `COMMON_MAX`)로 표현할 수 있다. 그렇게 할지도 정한다.
- 여러 위반: ⑦은 위반을 항목별로 모두 담아야 하고(`SPEC:304`) v2는 ⑳, ㉑, ㉓, ㉔에서도 위반을 모아 반환한다. NEW의 `ApiException.validation`은 위반 하나만 받고 목록을 받는 생성자는 private이다(`NEW/common/error/ApiException.java:41-46`).
- 선택지: (가) `CommonErrorCode`에 사유 코드를 추가하고 두 언어의 메시지와 명세 1.3에 반영한다. `ApiException`에 위반의 목록을 받는 공개 생성 메서드를 추가한다 (나) 있는 코드로 대신하고 첫 위반만 반환한다. 뜻이 다른 코드를 쓰게 되고 ⑦이 명세와 달라진다.
- 제안: (가). 코드의 이름은 다른 범위와 함께 정한다. identity 도시에는 `COMMON_DUPLICATE`, `COMMON_NOT_EXISTS` 같은 이름을 예로 든다(`dossier-identity.md` D8).

### 3. 추출과 가져오기의 범위 (공통, 구현을 막는다)

NEW에는 기반이 없다(7.5). 정할 것이 많아 표로 적는다.

| 정할 것 | 명세 | v2 | 비고 |
|---|---|---|---|
| xlsx의 지원 | 추출의 기본이 xlsx, 가져오기는 xlsx 또는 csv(`SPEC:134`, `SPEC:151`) | csv만(`V2/common/CsvFiles.java:29-44`) | `build.gradle`에 xlsx 라이브러리가 없다 |
| 공통 클래스의 위치와 이름 | - | `common`의 `CsvFiles`, `ImportRequest`, `ImportResult`, `ExportRequest` | CLAUDE.md의 패키지 구조에 둘 곳이 없다. 결과 DTO는 `Response`로 끝나야 한다 |
| Service의 반환 타입(추출) | 파일 다운로드(`SPEC:138`) | `ResponseEntity<byte[]>`(`C` 468) | Service가 웹의 타입을 반환하지 않게 하려면 파일의 내용, 이름, 형식을 담는 값이 필요하다 |
| 멀티파트의 오류 | 파일 형식, 크기 오류는 400(`SPEC:162`) | 처리기와 `MultipartBindingAdvice` | NEW에는 처리기가 없어 500이 된다. multipart 설정은 파일 20MB, 요청 25MB인데(`NEWR/application.yml:22-24`) 규칙은 10MB이다 |
| `commit`에서 오류 행이 있을 때의 응답 | 400(`SPEC:162`, `SPEC:166`). `errors[]`의 모양은 적혀 있지 않다 | 필드를 `rows[행].필드`로 한 오류 응답(`C` 435-438) | 가져오기 응답의 `errors[]`(`row`, `field`, `reason`)와 오류 응답의 `errors[]`(`field`, `value`, `code`, `reason`)가 다르다 |
| 행의 검증 | - | 등록 요청 DTO를 `Validator`로 검사한다(`C` 447-450) | Service는 `Validator`를 주입받을 수 없다 |
| 사유 문장의 언어 | `reason`(`SPEC:158`) | 한국어 문장 | `ErrorMessages`가 빈이라 Service가 주입받을 수 없다 |
| 파일의 열 이름 | 이 범위의 열은 적혀 있지 않다 | 2장 ㉛㉜, ㉝에 적었다 | v2의 `isRequired` 열은 `required`가 되어야 한다(5.1의 4) |
| 행 번호 | `row`(`SPEC:158`) | 열 이름 행을 뺀 1부터(`C` 424) | |
| 추출 파일의 구성 | - | 한 파일에 항목 유형별 행(`C` 472-493) | xlsx라면 시트로 나눌 수도 있다 |
| `validate`에서의 잠금 | 잠금 상태면 400(`SPEC:163`) | `validate`에서도 400(`C` 349-356) | |

- 선택지: (가) 공통 기반을 먼저 정한 뒤 구현한다 (나) csv만 구현하고 명세와의 차이를 남긴다(v2와 같다) (다) ㉛~㉝을 이번 범위에서 제외한다.
- 제안: 공통의 결정을 따른다. 정해지기 전에는 ①~㉕를 먼저 구현한다(8.9).

### 4. ㉖의 분담과 프로젝트의 범위 판단 (과정 모듈과 함께)

- 분담: 개발 모듈이 흐름을 맡고 과정 Service에 등록을 시키는 것을 제안한다(7.3의 1, 7.4).
- 범위: 시스템 설계서의 표는 ㉖의 접근 범위를 "전체"라고 적고(`SYS:238`) API 정의서 6.2에는 ㉖에 관한 문장이 없다. 과정에는 범위 구분이 없고(`SPEC:1552`) 프로젝트에는 있다(`SPEC:1551`). ㉖의 경로가 가리키는 대상은 프로젝트이다. v2는 판단하지 않는다(`P` 241-246).
- 선택지
  - (가) 프로젝트를 다루는 다른 API와 같이 `canWrite(project)`를 확인한다. `course:publish`는 있지만 전체 범위가 아니고 과정 개발자로 지정되지도 않은 사용자에게는 404이다.
  - (나) 전체 범위만 허용한다(`isCourseDevManager()`가 아니면 404). 시스템 설계서의 "전체"를 그대로 옮긴 것이다. 범위를 권한이 온 역할과 무관하게 판단한다는 원칙(`SPEC:1540`)에서는 (가)와 달리 과정 개발자로 지정된 사용자를 따로 막게 된다.
  - (다) 판단하지 않는다(v2). 권한만 있으면 승인된 모든 프로젝트를 등록할 수 있다.
- 기본 역할에서는 세 선택지의 결과가 같다. `course:publish`는 `COURSE_DEV_MANAGER`에게만 있기 때문이다(`SPEC:1595`).
- 제안: (가). 과정 도시에도 이것을 결정 사항으로 적는다(`dossier-course.md` D3).

### 5. 개정 대상 과정을 읽는 방법과 404의 `details` 이름 (과정 모듈과 함께)

- 상황: ② 개정은 대상 과정이 있는지, 사용 중단되었는지, 코드가 무엇인지 확인하고 표준 구성을 복사한다(R13~R15). 과정 Service의 상세 조회(㉘)를 호출하면 한 번에 얻는다(7.1의 1, 2).
- 정할 것
  - 없는 과정의 404를 누가 던지는가. 과정 Service가 던지면 `details`는 `courseId`이고, 요청의 필드 이름은 `targetCourseId`이다.
  - ㉘의 응답 DTO가 복사에 필요한 값을 모두 담는가. 필요한 값은 차시의 `title`, `sortOrder`, `durationSec`, `contentUrl`, 과제의 `title`, `description`, `maxScore`, `required`, `sortOrder`, 시험의 `title`, `timeLimitMin`, `passScore`, `maxAttempts`, `required`, `sortOrder`와 문항의 `type`, `question`, `choices`, `answer`, `points`, `sortOrder`, 설문의 `title`, `required`, `sortOrder`와 문항의 `type`, `question`, `choices`, `sortOrder`이다. v2는 응답이 아니라 엔티티를 읽었다(`S.copyFromCourse` 121-180).
  - `DEPRECATED`일 때의 400에 담는 `details`. 과정 도시에는 대상의 ID(`courseId`)를 제안한다(`dossier-course.md` D5).
- 선택지: (가) 과정 Service의 `get`을 호출하고 그 404를 그대로 전달한다 (나) 과정 Service에 개정의 원본을 읽는 메서드를 따로 둔다 (다) 개발 Service가 먼저 있는지 묻고 자기 예외(`details.targetCourseId`)를 던진다.
- 제안: (가). 호출이 한 번이고 과정 모듈에 메서드가 늘지 않는다.

### 6. ⑥에서 과정 등록 여부를 과정 모듈에 물을지 (과정 모듈과 함께)

- 상황: 명세는 "이미 과정이 등록된 프로젝트"를 삭제할 수 없다고 적는다(`SPEC:287-290`). 과정을 등록한 프로젝트는 항상 `APPROVED`이므로 상태 조건에 이미 포함된다(4.1).
- 선택지: (가) 묻지 않는다. 상태만 확인한다 (나) v2처럼 과정 Service에 묻는다(`CourseService.isPublished`). `course:read`가 없는 사용자는 403이 된다.
- 데이터가 어긋나 `APPROVED`가 아닌데 과정이 있는 경우에는 (가)에서 외래키 위반(`COURSE.SOURCE_PROJECT_ID`, `NEWR/db/schema-h2.sql:592`)이 되어 400 `COMMON_CONSTRAINT_VIOLATION`으로 끝난다.
- 제안: (가).

### 7. ②의 과정 개발자 자동 지정

- 상황: 명세는 역할로 정한다. "`COURSE_DEVELOPER` 역할 사용자가 생성하면 본인, `COURSE_DEV_MANAGER` 역할 사용자가 생성하면 미지정"(`SPEC:247`). 두 역할을 함께 가진 사용자와 두 역할이 모두 없는 사용자(직접 구성한 역할)는 적혀 있지 않다. CLAUDE.md는 역할을 직접 확인하는 것은 전체 범위 판단뿐이라고 적는다.

| 사용자 | A: 전체 범위가 아니면 본인(`isCourseDevManager() ? null : currentUserId`) | B: `COURSE_DEVELOPER`를 보유하면 본인(`hasRole(Roles.COURSE_DEVELOPER) ? currentUserId : null`) | v2 |
|---|---|---|---|
| `COURSE_DEVELOPER`만 | 본인 | 본인 | 본인 |
| `COURSE_DEV_MANAGER`만 | 미지정 | 미지정 | 미지정 |
| 두 역할을 함께 | 미지정 | 본인 | 본인(`P` 108, 130) |
| 두 역할이 모두 없음 | 본인. 그 역할이 없는 사용자가 지정되어 R17과 어긋난다 | 미지정. 생성한 직후부터 자신의 프로젝트가 404이다 | 생성할 수 없다(403, `P` 109-111) |

- A는 규칙(역할 확인은 전체 범위 판단뿐)을 지키지만, 두 역할을 함께 가진 사용자가 설계한 프로젝트에 과정 개발자가 기록되지 않아 본인 승인 금지(R21)가 적용되지 않는다.
- B는 명세의 문장 그대로이고 v2와 결과가 같다. `COURSE_DEVELOPER` 역할을 직접 확인하므로 CLAUDE.md의 문장에 예외를 적어야 한다. 그 확인을 `CourseDevProjectAccessChecker`에 둘지(예: `isCourseDeveloper()`) Service의 본문에 둘지도 함께 정한다.
- 제안: B.

### 8. ⑧ 본인 승인의 확인 순서와 403의 `details`

- 순서: v2는 본인 승인(403) → 상태(400)이다(`P` 228-231). 명세는 본인 승인 금지를 접근 범위의 절에 적는다(`SPEC:1554`). 그래서 데이터 접근 확인의 일부로 보고 `canWrite`(404) → 본인 승인(403) → 상태(400)의 순서를 제안한다. v2와 같다.
- 판단의 위치: (가) Service의 본문에서 `project.getCourseDeveloperId()`와 현재 사용자의 ID를 비교한다 (나) `CourseDevProjectAccessChecker`에 판단 메서드를 둔다(예: `canApprove(project)`). 누구인지에 따른 판단은 접근 판단 클래스가 한다는 규칙을 따르면 (나)이다. 8.1의 예시에는 이 메서드를 넣지 않았다.
- `details`: 명세는 `permission`을 권한이 없는 경우에만 담는다고 적는다(`SPEC:95`). (가) `details`를 비운다 (나) 대상의 ID(`courseDevProjectId`)를 담는다(공지의 `invalidState`가 대상의 ID를 담는 것과 같은 방식).
- 메시지: 오류 코드에서 정해지므로 "권한이 없습니다."가 된다(`NEWR/messages/common.properties:9`). 사유를 문장으로 응답하려면 오류 코드를 새로 정해야 하는데 과정 개발에는 접두어가 없다(`SPEC:67`).
- 제안: 판단은 (나), `details`는 (나).

### 9. 항목 삭제에서의 자동 전환

- 상황: 명세는 "프로젝트가 `DRAFT` 또는 `REJECTED`이면 `DEVELOPING`으로 자동 전환한다. (⑪~㉕ 등록, 수정 공통)"이라고 적는다(`SPEC:367`). 번호의 범위에는 삭제(⑬, ⑯, ⑲, ㉒, ㉕)가 들어 있고 문장은 "등록, 수정"이다. 상태 전이의 설명은 "`DRAFT → DEVELOPING`(첫 항목 등록, 자동)"이다(`SPEC:212`). v2는 삭제에서도 전환한다(`C` 135, 180, 215, 247, 306).
- 선택지: (가) 삭제에서도 전환한다(v2) (나) 등록과 수정에서만 전환한다(문장 그대로).
- 차이가 나는 경우는 `REJECTED`인 프로젝트나 구성을 복사한 `DRAFT`의 개정 프로젝트에서 항목을 삭제만 했을 때이다. (나)에서도 검수 요청은 할 수 있으므로(R4) 흐름이 막히지는 않는다.
- 제안: (가). 번호의 범위와 v2가 같고, 반려된 뒤 보완을 시작했다는 상태의 뜻과도 일치한다. 명세의 문장을 "등록, 수정, 삭제"로 수정해야 한다.

### 10. PUT의 선택 필드와 기본값 (공통)

- 상황: 명세는 PUT이 수정할 수 있는 모든 필드를 담아야 하고 하나라도 누락되면 400이라고 적는다(`SPEC:19`). CLAUDE.md는 API 요청 시 누락된 선택 필드를 기본값이나 null로 저장한다고 적고, 공지의 수정이 그렇게 동작한다(`NEWT/notice/NoticeE2ETest.java:175-183`).
- 이 범위에서 해당하는 필드: ④의 `course.objective`, `course.description`, ⑫의 `contentUrl`, ⑮의 `maxScore`, `required`, ⑱의 `required`, ㉑의 `choices`, `answer`, ㉔의 `required`. v2는 ⑮, ⑱, ㉔의 `maxScore`, `isRequired`를 수정에서 필수(`@NotNull`)로 둔다(`V2/development/service/dto/DevAssignmentUpdateRequest.java:26-32`).
- 선택지: (가) CLAUDE.md를 따른다. 수정 요청도 등록과 같은 기본값을 쓴다 (나) 명세를 따른다. Bean Validation은 키의 누락과 null을 구분하지 못하므로 선택 필드가 누락된 요청에 400을 반환하려면 별도의 수단이 필요하다.
- 확인하지 못한 것: 기본형 필드(`boolean required`, `int maxScore`)에 본문이 `null`을 명시했을 때의 동작.
- 제안: (가). 기준의 순서가 CLAUDE.md, 공지 모듈이다. 명세 1.1의 문장과 다른 점은 설계 문서에 반영해야 한다.

### 11. ⑤의 키 누락과 null, 변경하지 않는 담당자의 재검증

- 키의 누락: 명세는 두 필드가 필수이고 null이면 비운다고 적는다(`SPEC:274-285`). 키의 누락과 null을 구분하려면 별도의 수단이 필요하다. v2는 구분하지 않는다(`V2/development/service/dto/CourseDevProjectAssignRequest.java:15-17`). 선택지: (가) 구분하지 않는다. 누락된 키는 null이고 그 담당자를 비운다 (나) 구분해 누락을 400으로 한다.
- 재검증: v2는 변경하지 않는 쪽의 담당자도 매번 다시 검증한다. 과정 개발자의 역할이 회수된 프로젝트에서 검수자만 변경하려 해도 오류가 반환된다(4.3). 명세는 "기존 지정은 남지만 … 새로 지정할 수도 없다"고 적는다(`SPEC:1536`). 선택지: (가) v2처럼 항상 검증한다 (나) 저장된 값과 달라진 쪽만 검증한다. 기존 지정을 그대로 두는 것은 새 지정이 아니라는 해석이다.
- `REVIEWING`에서의 지정: 명세가 막는 것은 `APPROVED`뿐이고 v2도 같다(R7). 그대로 둔다.
- 제안: 키는 (가), 재검증은 (나).

### 12. 정렬의 허용 조합, 기본 정렬, 2차 기준, 검색어

- 허용 조합: 명세의 세 필드(createdAt, updatedAt, title)와 두 방향으로 여섯 가지를 제안한다(8.3의 `CourseDevProjectSort`). NEW는 조합을 enum으로 정하므로 여섯 가지를 모두 XML의 `<choose>`에 적는다.
- 기본 정렬: 명세에 없다. v2는 `createdAt,desc`이다(`P` 87). 그대로 제안한다.
- 2차 기준: v2는 `p.id` 오름차순이고 공지는 `N.ID DESC`이다(`NEWR/mapper/notice/NoticeMapper.xml:115`). 공지와 같게 `P.ID DESC`를 제안한다. UUIDv7이라 생성 순서와 같다.
- 검색어: 공지는 `@Size(max = 50)`이고 공백뿐이면 적용하지 않는다. v2는 `@Size(min = 1, max = 50)`이라 빈 문자열이 400이다. 공지와 같게 제안한다.
- 요청의 이름은 `status`(명세)이고 조회 조건의 이름은 `statuses`로 제안한다.

### 13. 응답의 모양 (공통)

- `publishedCourseId`: 명세는 ③에만 적는다(`SPEC:256`). v2는 목록과 다른 응답에도 포함한다(`P` 97-99, 303-315). 조회 SQL 하나로 읽으므로 항상 포함하는 것을 제안한다.
- `counts`, `totalDurationSec`: ③에서만 채운다. 다른 API의 응답에서 null로 응답할지 생략할지 정한다. v2는 생략한다(`V2/development/service/dto/CourseDevProjectResponse.java:45-51`). 명세는 값이 없을 수 있는 필드를 null로 응답한다고 적는다(`SPEC:13`). 과정 도시에는 API마다 다른 필드에만 `@JsonInclude(NON_NULL)`을 붙이는 것을 제안한다(`dossier-course.md` D6).
- `DevExamResponse.questions`: ⑩에서만 채운다(⑱의 응답에는 없다). 같은 문제이다.
- ID만 응답하는 DTO: 필드 이름이 API마다 달라(`devLessonId` 등) 다섯 개가 필요하다. 이름은 8.3에 적었다.
- 동작의 결과만 응답하는 DTO(⑦, ⑧, ⑨)의 이름과 `DevSurveyQuestionResponse`의 필드(명세에 없다)도 8.3의 제안을 확정해야 한다.
- 제안: 세 필드(`counts`, `totalDurationSec`, `DevExamResponse.questions`)에만 `@JsonInclude(NON_NULL)`을 붙인다.

### 14. 구조의 선택

| 무엇을 | 선택지 | 제안 |
|---|---|---|
| 매퍼의 분할 | ① 둘(`CourseDevProjectMapper`, `DevCurriculumMapper`) ② v2처럼 테이블마다 여덟 ③ 프로젝트, 차시와 과제, 시험, 설문의 넷 | ①. Service가 주입받는 매퍼가 적다. `DevCurriculumMapper`의 메서드는 서른다섯 개쯤이다(8.4) |
| 조인 값을 담는 곳 | ① 엔티티의 필드(`NoticeHistoryEntity.editorName`의 방식) ② 조회 전용 결과 객체(`PublishedNoticeEntity`의 방식) | ① |
| 권한 상수 클래스 | ① 리소스마다(`DevProjectPermissions`, `DevCurriculumPermissions`) ② 모듈에 하나(`NoticePermissions`의 방식) | ①. 오케스트레이션 메모의 잠정 방향도 리소스별이다 |
| Controller의 분할 | ① Service와 같은 단위로 둘 ② 하나 | ①. ㉝은 경로가 프로젝트 바로 아래이지만 `DevCurriculumController`에 둔다(8.2) |
| 예외 클래스 | ① 둘(`CourseDevProjectExceptions`, `DevCurriculumExceptions`) ② 하나 | ① |
| Service의 이름 | ① `CourseDevProjectService`(엔티티의 이름) ② `DevProjectService`(v2, 권한 리소스의 이름) | ①. 응답 DTO의 이름(`CourseDevProjectResponse`)과 같다 |
| 패키지의 이름 | `development`(v2와 같다) | CLAUDE.md의 "패키지 구조"에 추가해야 한다 |

### 15. 알림, 감사 로그의 자리 표시 (공통)

- 상황: 명세는 알림을 세 곳(⑦, ⑧, ⑨)에, 대량 추출의 감사 로그를 한 곳(㉝)에 적는다(4.8). v2는 모두 생략했다. NEW에는 구현도 자리를 표시한 주석도 없다. 오케스트레이션 메모는 모듈의 역방향 호출을 스프링 이벤트로 한다고 적는다.
- 선택지: (가) 주석으로 자리만 표시한다 (나) 이벤트 클래스를 정의해 발행하고 받는 쪽은 두지 않는다 (다) 생략한다.
- 제안: (가). 테스트 대상이 아니다.

### 16. 항목 변경과 검수 요청이 동시에 처리되는 경우

- 상황: 4.7에 적었다. 프로젝트 행은 상태를 조건으로 저장하지만, 항목의 변경은 프로젝트가 이미 `DEVELOPING`이면 프로젝트 행을 저장하지 않는다. 그래서 검수 요청이 끝난 뒤에 항목이 변경될 수 있다. v2도 같다.
- 선택지
  - (가) 그대로 둔다. "아직 구현하지 않은 것"에 적는다.
  - (나) 항목을 변경할 때마다 프로젝트 행을 상태 조건으로 저장한다(수정 일시만 갱신). 변경된 행이 0이면 `invalidState`이다. 프로젝트의 `updatedAt`이 커리큘럼의 변경에도 갱신되어 ①의 `updatedAt` 정렬의 뜻이 달라진다. 삭제와 완결성 확인의 경합까지 막으려면 검수 요청도 상태를 먼저 저장한 뒤 완결성을 확인해야 한다(판단이며 실행해서 확인하지 않았다).
  - (다) 프로젝트 행을 잠근다(`SELECT … FOR UPDATE`). 명세의 비관적 잠금은 수강 신청에만 있다(`SPEC:1775-1777`).
- 제안: (가).

### 17. 하위 항목의 확인 순서

- 상황: CLAUDE.md의 순서는 데이터 접근 확인 → 업무 규칙이다. 하위 ID의 소속 확인은 명세가 범위 검증으로 적는다(`SPEC:1556`). v2는 프로젝트의 범위 → 잠금 → 자동 전환 → 항목의 소속 → 입력의 업무 검증의 순서이다(5.3).
- 차이가 나는 경우: `REVIEWING`인 프로젝트에서 없는 차시의 수정을 요청하면 v2는 400(잠금), CLAUDE.md의 순서로는 404이다. v2는 항목이 없어 404가 되는 요청에서도 프로젝트를 먼저 `DEVELOPING`으로 저장한다(예외가 나서 트랜잭션이 롤백된다).
- 선택지: (가) 소속(404) → 잠금(400) → 업무 검증 → 전환과 저장 (나) v2의 순서.
- 제안: (가). 8.2의 예시가 이 순서이다.

### 18. `QuestionType`, 문항 규칙, 선택지 JSON 변환의 위치 (공통)

- 상황: 개발, 과정, 학습(차수의 시험 문항), 설문이 같은 유형과 규칙을 쓴다(7.5). v2는 `common.type`과 `common`에 둔다. NEW의 `common`에는 그 자리가 없고 enum은 모듈의 `repository.dto`에 둔다.
- 선택지: ① `common`에 하위 패키지를 추가한다(CLAUDE.md의 패키지 구조를 수정한다) ② 한 모듈(과정)이 소유하고 다른 모듈이 참조한다. 개발은 이미 과정을 참조한다 ③ 모듈마다 자기 enum을 둔다. ㉖과 개정의 복사에서 변환이 필요하다.
- 함께 정할 것: 문항 규칙을 검사하는 static 클래스의 이름과 반환 모양(위반의 목록), 선택지의 JSON을 목록으로 읽는 메서드를 `JsonUtil`에 추가할지.
- 제안: 공통의 결정을 따른다. 다른 도시에들도 같은 항목을 결정 사항으로 적는다(`dossier-course.md` D11, `dossier-learning-b.md` 10절 18번).

### 19. 과정 코드의 형식 검증과 `COMMON_SIZE`의 문장 (공통)

- 과정 코드: v2는 `@Pattern(regexp = "[A-Z0-9_]{2,50}")`이다(`V2/development/service/dto/DevCourseCreateRequest.java:18-20`). NEW에서 `@Pattern`은 사유 코드가 문자열 `COMMON_PATTERN`이 되고 문장은 애너테이션의 것이 그대로 응답된다(`NEW/common/web/GlobalExceptionHandler.java:136-143`). enum에 없는 코드이고 요청의 언어를 따르지 않는다.
- 선택지: (가) `CommonErrorCode.COMMON_PATTERN`과 메시지를 추가한다. 문장이 패턴마다 다를 수 없어 일반적인 문장이 된다 (나) `validation` 패키지에 코드 형식의 검증 애너테이션을 둔다. 역할 코드 등 같은 형식이 다른 범위에도 있다(`dossier-identity.md` D8) (다) `@Size(min = 2, max = 50)`만 붙이고 문자의 종류는 Service의 본문에서 검사한다.
- `COMMON_SIZE`의 문장: "{max}자 이하여야 합니다."(`NEWR/messages/common.properties:20`)라서 최소 길이의 위반(1자의 코드)과 목록의 개수(`choices` 2~10개, `questions` 1~50개)의 위반에는 올바르지 않은 문장이 된다.
- 제안: 공통의 결정을 따른다.

### 20. 승인의 본문과 의견(`comment`)의 저장

- 의견: 저장할 컬럼이 없다(`ENT:16-33`). v2는 길이만 검증한다(`P` 224). 선택지: (가) 검증만 하고 저장하지 않는다 (나) 알림에 담는다(15번에 달려 있다) (다) 컬럼을 추가한다(엔티티 정의서의 변경이다).
- 본문: v2는 본문을 생략할 수 있다(`@RequestBody(required = false)`). 선택지: (가) 본문을 필수로 두고 빈 객체(`{}`)를 허용한다. 본문이 누락된 경우 400이다(필드 `body`, 사유 코드 `COMMON_BODY_UNREADABLE`, `NEW/common/web/GlobalExceptionHandler.java:171-174`) (나) 생략을 허용한다. Service가 null인 요청 객체를 받게 된다.
- 제안: 의견은 (가), 본문은 (가). 과정 도시에도 ㉖의 본문에 같은 방식을 제안한다(`dossier-course.md` D16).

### 21. 제목의 앞뒤 공백 제거 (공통)

- 상황: 공지는 저장할 때 제목의 앞뒤 공백을 제거한다(`NEW/notice/service/NoticeService.java:112`). v2의 개발 모듈은 정답만 제거한다(`C` 269-270).
- 선택지: (가) 프로젝트명, 과정명, 항목의 제목에 공지와 같이 적용한다 (나) v2처럼 그대로 저장한다.
- 제안: (가). 과정 도시에도 같은 제안이다(`dossier-course.md` D17).

### 22. 완결성 오류의 필드 이름

- 상황: 명세는 "`errors`에 항목별 사유"라고만 적는다(`SPEC:304`). v2는 `lessons`, `exams[i].questions`, `exams[i].questions[j]`, `surveys[i].questions`이고 i, j는 순서대로 읽은 목록의 0부터 시작하는 위치이다(`P` 267-291).
- 정할 것: 필드 이름, `errors[].value`에 담을 값, 사유 코드.
- 제안: v2의 이름을 따르되 `MULTIPLE` 문항은 `exams[i].questions[j].choices`, `exams[i].questions[j].answer`로 나눈다. 사유 코드는 `COMMON_REQUIRED`, `value`는 null이다.

### 23. 모듈 밖의 공용 파일을 누가 수정하는가 (공통)

- 상황: 이 범위를 구현하려면 8.6의 파일을 수정해야 하고 다른 범위도 같은 파일을 수정한다. `ApiException`, `CommonErrorCode`, `messages/common[_en].properties`, `JsonUtil`, `GlobalExceptionHandler`, `OpenApiConfig`, `build.gradle`, `application.yml`, CLAUDE.md이다.
- 태그: `OpenApiConfig`에 태그를 추가하면 `NoticeApiDocsTest`의 태그 검증(111줄)이 실패한다. 선택지: (가) `OpenApiConfig`에 추가하고 그 테스트를 수정한다 (나) 태그의 이름과 설명을 개발 모듈의 Controller의 `@Tag`에 둔다. 공지와 방식이 달라진다.
- 선택지: (가) 공통 기반을 맡은 쪽이 먼저 한 번에 추가한다 (나) 모듈을 구현하는 쪽이 각자 추가한다. 같은 파일을 동시에 수정하게 된다.
- 제안: (가).

### 24. 과정 코드 중복의 동시 요청

- 상황: 신규 프로젝트의 코드 중복은 조회한 뒤 저장하는 방식으로 확인한다(R12). `DEV_COURSE.CODE`에는 유일 제약이 없다(3.3의 2). 개정 프로젝트가 같은 코드를 쓰므로 둘 수도 없다. 같은 코드의 신규 프로젝트를 동시에 생성하면 둘 다 성공한다. v2도 같다.
- 그 뒤에는 과정 쪽의 유일 제약이 막는다. `COURSE`에 `UNIQUE (CODE, VERSION_NO)`가 있어(`NEWR/db/schema-h2.sql:139`) 두 프로젝트를 모두 등록할 수는 없다. 그때의 응답은 과정 모듈의 범위이다.
- 선택지: (가) 그대로 둔다. "아직 구현하지 않은 것"에 적는다 (나) 생성할 때 잠근다 (다) 스키마를 변경한다(엔티티 정의서의 범위이다).
- 제안: (가).

### 설계 문서에 반영이 필요한 것

DOCS는 이 작업에서 수정하지 않았다. 구현하면서 명세와 달라지거나 명세에 없는 것을 정하게 되는 곳이다(CLAUDE.md "API의 요청, 응답, 오류 코드를 변경하면 정의서도 함께 수정한다").

- 1.1의 PUT 문장(`SPEC:19`)과 NEW의 기준이 다르다(10번).
- 1.3의 사유 코드 목록(`SPEC:101-110`)에 새 코드가 필요하다(2번, 19번).
- 1.3의 `COMMON_INVALID_STATE`의 `details`가 "-"인데(`SPEC:77`) NEW는 대상의 ID를 담는다(5.5).
- ①의 기본 정렬, ②의 개정에서 코드가 다를 때의 오류, ⑫, ㉑, ㉓, ㉔의 순서 중복 오류(⑪, ⑳에만 적혀 있다), ㉓, ㉔의 문항 응답의 필드, ㉛~㉝의 파일의 열이 적혀 있지 않다.
- 2장의 자동 전환 문장(`SPEC:367`)이 삭제를 포함하는지 분명하지 않다(9번).
- ⑧의 403에 담는 `details`가 적혀 있지 않다(8번).
- 6.2에 ㉖의 범위에 관한 문장이 없다(4번).
