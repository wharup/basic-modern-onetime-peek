# 도시에: 차수, 차시, 차수 담당자, 수강 신청, 수료 판정, 수강 만료 (classes)

분석만 했다. BASIC, V2, DOCS, NEW의 어떤 파일도 변경하지 않았고 gradle도 실행하지 않았다. 원문을 읽어 확인한 것만 사실로 적었고, 내 판단은 "제안", 확인하지 못한 것은 "미확인"이라고 적었다.

근거의 표기

- `API n`: `D:\11_집필\261213_예제기능설계\04. API 정의서.md`의 n번째 줄. 같은 폴더의 `UC n`은 `02. 유스케이스 정의서.md`, `ENT n`은 `03. 엔티티 정의서.md`, `SYS n`은 `01. 시스템 설계서.md`이다.
- `DDL n`: NEW `src\main\resources\db\schema-h2.sql`의 n번째 줄.
- `V2 파일:줄`: `D:\50_dev\52_repos_npb\261215_example\lms-api-v2\src\main\java\com\example\lms\` 아래의 파일. `V2X 파일:줄`은 `...\lms-api-v2\src\main\resources\mapper\` 아래의 매퍼 XML이다.
- `NEW 파일:줄`: `D:\50_dev\52_repos_npb\261215_example\basic-modern-onetime-peek\src\main\java\com\example\lms\` 아래의 파일. `NEWX 파일:줄`은 `...\src\main\resources\mapper\` 아래의 매퍼 XML이다.

## 요약

1. 범위는 API 22개(3장 ①~㉑, 5장 ㉚)와 시스템 처리 3개(7.1 수료 판정, 7.2 수강 기간 만료, 7.4 대기자 승급)이다. 테이블은 `CLASS`, `CLASS_STAFF`, `LESSON`, `ENROLLMENT`이다.
2. NEW의 스키마는 이미 명세와 같다(담당자는 `CLASS_STAFF`, 불리언은 `COMPLETED`). v2는 `class.operator_id`, `instructor_id` 단일 컬럼과 `is_completed`를 쓰므로 v2의 엔티티와 SQL은 그대로 옮길 수 없다.
3. 가장 큰 차이는 접근 제어이다. v2는 "그 권한을 부여한 역할"로 범위를 정하고 범위 유형의 역할이 없으면 403이다. 명세 6.2는 권한의 합집합(없으면 403)과 데이터 접근(전체는 `COURSE_MANAGER` 보유, 담당은 `CLASS_STAFF` 지정, 본인)을 따로 확인하고, 범위 밖은 항상 404, 목록은 빈 목록이다.
4. 명세의 접근 범위는 ① ② ⑧이 본인, 담당, 전체, ⑯ ⑳ ㉚이 담당, 전체, ③ ⑦이 전체, 변경(④⑤⑥⑨⑩⑪㉑⑰⑱⑲)이 담당이다(SYS 252~272, 328). 담당은 자리별로 판단한다고만 적혀 있어(API 1542), 조회와 추출은 운영자와 강사 두 자리, 변경은 운영자 자리로 판단하고 변경에도 전체 범위를 포함하는 것으로 제안했다(API 1602, 10절 2~3번).
5. 수강 신청, 취소, 반려, 강제 취소는 `CLASS` 행을 `SELECT ... FOR UPDATE`로 잠근 트랜잭션에서 처리한다(API 882, 1777). v2는 `EnrollmentService.apply`와 private `cancel`에 구현했다.
6. v2의 확장점 `CurriculumCopier`, `CompletionCondition`, `LessonProgressProbe`는 classes와 learning, survey 사이의 순환을 인터페이스로 뒤집은 것이다. NEW의 규칙(Service는 자기 매퍼, 다른 모듈의 Service, 자기 AccessChecker만 주입)으로는 그대로 옮길 수 없다.
7. 시스템 처리를 실행할 수단이 NEW에 없다. `UserContextUtil.getCurrentUser()`는 요청 밖에서 401이고, 강사는 `survey:read`가 없어 채점 뒤의 수료 판정이 사용자 권한으로는 설문 조건을 확인할 수 없다.
8. 추출과 가져오기(⑳㉑㉚)의 공통 도우미가 NEW에 없다. v2는 csv만 지원하고 명세의 기본 형식은 xlsx이다.
9. NEW에 이미 있는 것은 `ClassService.isOperator`, `ClassMapper.existsStaff`, `ClassPermissions.READ`, `ClassStaffRole`뿐이다. 과정(course)과 사용자(identity)의 Service는 아직 없다.
10. 명세만으로 정해지지 않는 것(목록의 본인 범위, 기본 정렬, 본문 검증의 사유 코드, 대기열의 빈틈 등)은 10절에 37개로 정리했다.

## 1. API 목록

접근 범위는 SYS 252~272, 328의 "접근 범위" 열이다. API 정의서의 URI 표(API 593~613, 1155)에는 권한 옆의 괄호로만 적혀 있다.

| No | 메서드 경로 | 권한 | 접근 범위 | 성공 | 유스케이스 | v2 Controller → Service | 명세 줄 |
|---|---|---|---|---|---|---|---|
| ① | GET /classes | `class:read` | 본인, 담당, 전체 | 200 | UC-E05, UC-M08 | `ClassController.list`(V2 classes/rest/ClassController.java:56) → `ClassService.list`(V2 classes/service/ClassService.java:79-90) | API 593, 617~631 |
| ② | GET /classes/{classId} | `class:read` | 본인(준비 상태 제외), 담당, 전체 | 200 | UC-E06 | `ClassController.get`(:66) → `ClassService.get`(:92-96) | API 594, 633~639 |
| ③ | POST /classes | `class:create` | 전체 | 201 | UC-E01 | `ClassController.create`(:72) → `ClassService.create`(:99-141) | API 595, 641~666 |
| ④ | PUT /classes/{classId} | `class:update` | 담당 | 200 | UC-E03 | `ClassController.update`(:77) → `ClassService.update`(:143-179) | API 596, 668~684 |
| ⑤ | POST /classes/{classId}/open | `class:open` | 담당 | 200 | UC-E02 | `ClassController.open`(:82) → `ClassService.open`(:181-198) | API 597, 686~694 |
| ⑥ | POST /classes/{classId}/close | `class:close` | 담당 | 200 | UC-E02 | `ClassController.close`(:87) → `ClassService.close`(:200-213) | API 598, 696~709 |
| ⑦ | PUT /classes/{classId}/assignees | `class:assign` | 전체 | 200 | UC-E04 | `ClassController.assign`(:92) → `ClassService.assign`(:216-226) | API 599, 711~729 |
| ⑧ | GET /classes/{classId}/lessons | `lesson:read` | 본인, 담당, 전체 | 200 | UC-E06, UC-E03 | `ClassController.lessons`(:97) → `LessonService.list`(V2 classes/service/LessonService.java:42-49) | API 600, 731~740 |
| ⑨ | POST /classes/{classId}/lessons | `lesson:create` | 담당 | 201 | UC-E03 | `ClassController.createLesson`(:103) → `LessonService.create`(:51-64) | API 601, 742~755 |
| ⑩ | PUT /classes/{classId}/lessons/{lessonId} | `lesson:update` | 담당 | 200 | UC-E03 | `ClassController.updateLesson`(:114) → `LessonService.update`(:66-83) | API 602, 757~766 |
| ⑪ | DELETE /classes/{classId}/lessons/{lessonId} | `lesson:delete` | 담당 | 204 | UC-E03 | `ClassController.deleteLesson`(:121) → `LessonService.delete`(:85-94) | API 603, 768~771 |
| ⑫ | POST /classes/{classId}/enrollments | `enrollment:create` | 본인 | 201 | UC-E07 | `ClassController.apply`(:127) → `EnrollmentService.apply`(V2 classes/service/EnrollmentService.java:64-94) | API 604, 773~791 |
| ⑬ | GET /enrollments | `enrollment:read` | 본인 | 200 | UC-E08 | `EnrollmentController.listMine`(V2 classes/rest/EnrollmentController.java:36) → `EnrollmentService.listMine`(:96-109) | API 605, 793~806 |
| ⑭ | GET /enrollments/{enrollmentId} | `enrollment:read` | 본인 | 200 | UC-E09 | `EnrollmentController.get`(:41) → `EnrollmentService.get`(:111-115) | API 606, 808~811 |
| ⑮ | DELETE /enrollments/{enrollmentId} | `enrollment:delete` | 본인 | 204 | UC-E10, UC-E15 | `EnrollmentController.cancel`(:47) → `EnrollmentService.cancelMine`(:118-122) | API 607, 813~821 |
| ⑯ | GET /classes/{classId}/enrollments | `enrollment:read` | 담당, 전체 | 200 | UC-E11, UC-M07 | `ClassController.enrollments`(:132) → `EnrollmentService.listByClass`(:124-136) | API 608, 823~832 |
| ⑰ | POST /enrollments/{enrollmentId}/approve | `enrollment:approve` | 담당 | 200 | UC-E12 | `EnrollmentController.approve`(:52) → `EnrollmentService.approve`(:138-153) | API 609, 834~845 |
| ⑱ | POST /enrollments/{enrollmentId}/reject | `enrollment:reject` | 담당 | 200 | UC-E13, UC-E15 | `EnrollmentController.reject`(:57) → `EnrollmentService.reject`(:155-161) | API 610, 847~861 |
| ⑲ | POST /enrollments/{enrollmentId}/force-cancel | `enrollment:cancel` | 담당 | 200 | UC-E14, UC-E15 | `EnrollmentController.forceCancel`(:63) → `EnrollmentService.forceCancel`(:164-172) | API 611, 863~878 |
| ⑳ | GET /classes/export | `class:export` | 담당, 전체 | 200 | UC-M24 | `ClassController.export`(:61) → `ClassService.export`(:228-244) | API 612, 615, 126~145 |
| ㉑ | POST /classes/{classId}/lessons/import | `lesson:import` | 담당(차수가 DRAFT일 때만) | 200 | UC-E03 | `ClassController.importLessons`(:109) → `LessonService.importLessons`(:96-150) | API 613, 615, 147~167 |
| 5장 ㉚ | GET /classes/{classId}/enrollments/export | `enrollment:export` | 담당, 전체 | 200 | UC-M24 | `ClassController.exportEnrollments`(:137) → `EnrollmentService.export`(:175-196) | API 1155, 1167, 126~145 |

시스템 처리(사용자의 요청이 아니다. API 1761)

| 처리 | 유스케이스 | v2 구현 | 명세 줄 |
|---|---|---|---|
| 7.1 수료 판정 | UC-M13 (UC 719~729) | `CompletionService.recheck`(V2 classes/service/CompletionService.java:48-67), 현황 집계 `stats`(:35-45) | API 1763~1765 |
| 7.2 수강 기간 만료 | UC-M14 (UC 731~741) | `EnrollmentExpiryJob.expireEnrollments`(V2 classes/service/EnrollmentExpiryJob.java:25-32) → `EnrollmentMapper.expireEnded`(V2X classes/EnrollmentMapper.xml:131-135) | API 1767~1769 |
| 7.4 대기자 승급과 동시성 제어 | UC-E15 (UC 379~389) | `EnrollmentService.apply`(:64-94), private `cancel`(:216-258), `approve`의 잠금(:142) | API 1775~1777, 880~883 |

## 2. API별 명세 요약

모든 API에 공통인 것(API 9~23, 27~43, 112): 경로는 `/api/v1`로 시작한다. 일시는 오프셋을 포함한 ISO 8601로 받고 응답은 UTC이다. 날짜는 `yyyy-MM-dd`이다. 목록은 `page`(기본 0), `size`(기본 20, 1~100), `sort`(`필드,asc` 또는 `필드,desc`, API별 허용 필드만)를 받고 `PageResponse`(`items`, `page`, `size`, `totalElements`, `totalPages`)로 반환한다. 공통 오류 `400 COMMON_VALIDATION_FAILED`, `401 COMMON_UNAUTHENTICATED`, `403 COMMON_FORBIDDEN`(`details.permission`), `404 COMMON_NOT_FOUND`(`details`에 찾으려던 ID)는 각 API의 "고유 오류"에 다시 적지 않는다.

### ① 차수 목록 (API 617~631)

- 요청(Query): `keyword`(선택, 1~50자, 과정명), `mine`(선택. true이면 본인이 담당자(운영자, 강사)로 지정된 차수만. 담당자로 지정된 차수가 없으면 빈 목록), `status`(선택, `ClassStatus`), `courseId`(선택, uuid), `applyStatus`(선택, `OPEN`, `FULL`, `CLOSED`, `APPLIED`), `page`, `size`, `sort`(`applyEndAt`, `startDate`, `title`, `createdAt`. 기본 정렬은 적혀 있지 않다).
- 응답: `PageResponse<ClassResponse>`. `ClassResponse`의 필드는 `id`, `courseId`, `courseVersion`, `title`, `cohortName`, `description`, `status`, `applyStartAt`, `applyEndAt`, `startDate`, `endDate`, `capacity`, `enrolledCount`, `waitingCount`, `minProgressRate`, `lessonCount`, `operators[]`{`userId`, `name`}, `instructors[]`{`userId`, `name`}, `createdBy`, `applyStatus`, `myEnrollmentStatus`(null 가능)이다.
- 고유 오류: 없다.
- 처리: 결과 범위는 호출자가 가진 역할 범위의 합집합이다. `LEARNER`는 OPEN, CLOSED 차수, 운영자와 강사는 본인 담당 차수(모든 상태), `COURSE_MANAGER`는 모든 차수이다. 학습자가 `status=DRAFT`를 지정하면 빈 목록이다(API 631).
- 명세에 없는 것: `applyStatus`와 `myEnrollmentStatus`를 정하는 규칙(API 1789는 "조회용 파생값"이라고만 한다), `waitingCount`와 `lessonCount`의 정의, 기본 정렬. `myEnrollmentStatus`는 호출자의 기록이 없으면 null이다(API 18).

### ② 차수 상세 (API 633~639)

- 응답: `ClassResponse`.
- 고유 오류: `404 COMMON_NOT_FOUND`(차수가 없음, 학습자에게 DRAFT 차수).

### ③ 차수 개설 (API 641~666)

- 요청(Body): `courseId`(필수, `ACTIVE` 상태의 과정), `cohortName`(필수, 1~100자), `title`(필수, 1~200자), `description`(선택, 0~10,000자), `applyStartAt`, `applyEndAt`(필수. `applyStartAt < applyEndAt <= endDate` 말일), `capacity`(필수, 1 이상), `minProgressRate`(선택, 0~100. 기본은 과정의 `default_min_progress_rate`), `startDate`, `endDate`(필수. `startDate <= endDate`), `operatorIds`(선택. `COURSE_OPERATOR` 역할을 가진 활성 사용자 ID의 배열. 생략하면 빈 배열), `instructorIds`(선택. `COURSE_INSTRUCTOR` 역할을 가진 활성 사용자 ID의 배열. 생략하면 빈 배열).
- 응답: `ClassResponse`(`status = DRAFT`)와 `copied`{`lessons`, `assignments`, `exams`, `examQuestions`, `surveys`, `surveyQuestions`}(복제 건수).
- 고유 오류: `400 COMMON_VALIDATION_FAILED`(기간, 정원 오류, 담당자 역할 불일치, 비활성 사용자, 같은 배열 안의 중복), `400 COMMON_INVALID_STATE`(과정이 DEPRECATED).
- 처리: (1) 한 트랜잭션에서 `CLASS`를 생성하고 `course_version`을 기록한다. (2) `COURSE_*`를 `LESSON`, `ASSIGNMENT`, `EXAM`, `EXAM_QUESTION`, `SURVEY`, `SURVEY_QUESTION`으로 복제한다(새 UUIDv7. 정답, 배점, 필수 여부 포함). 복제한 뒤 차수의 데이터는 과정과 독립이다. (3) 복제한 과제, 시험, 설문의 일정은 기본값으로 채운다. 과제 마감은 `endDate` 23:59:59, 시험과 설문은 `startDate` 00:00:00부터 `endDate` 23:59:59까지이다. 운영자는 개설한 뒤 5장의 수정 API로 조정한다(DRAFT 상태이거나 응시, 제출 기록이 없을 때).
- 명세에 없는 것: 없는 `courseId`의 응답, "말일"과 일정 기본값의 시간대, `created_by`에 무엇을 넣는지(ENT 270은 "개설자").

### ④ 차수 수정 (API 668~684)

- 요청(Body): ③에서 `courseId`를 뺀 필드로 전체를 교체한다(`courseId`, `courseVersion`은 변경할 수 없다). 상태별 규칙은 다음과 같다. DRAFT는 전체 필드를 수정할 수 있다. OPEN은 `title`, `description`, `applyEndAt`(연장만), `capacity`(`enrolledCount` 이상만), `endDate`(연장만)만 수정할 수 있고 `minProgressRate`는 변경할 수 없다. CLOSED는 수정할 수 없다.
- 응답: `ClassResponse`.
- 고유 오류: `400 COMMON_VALIDATION_FAILED`(정원이 점유 인원 미만, 기간 단축), `400 COMMON_INVALID_STATE`(CLOSED 차수 수정).
- 처리: 변경한 뒤 차수 목록 캐시를 무효화한다(API 684).
- 명세에 없는 것: Body에 `operatorIds`, `instructorIds`가 포함되는지(문면은 "③에서 `courseId`를 뺀 필드"라 포함된다), OPEN 상태에서 수정할 수 없는 필드(`cohortName`, `applyStartAt`, `startDate`, `minProgressRate`)를 변경했을 때의 오류 코드, `minProgressRate`를 생략했을 때의 값.

### ⑤ 오픈 (API 686~694)

- 응답: `classId`, `status`(`OPEN`), `warnings[]`(강사가 한 명도 없으면 `INSTRUCTOR_NOT_ASSIGNED`).
- 고유 오류: `400 COMMON_INVALID_STATE`(DRAFT가 아님, 차시 0건, 신청 기간 종료).

### ⑥ 마감 (API 696~709)

- 응답: `classId`, `status`(`CLOSED`), `warnings[]`(경고 목록. 코드는 정의되어 있지 않다).
- 고유 오류: `400 COMMON_INVALID_STATE`(OPEN이 아님).
- 처리: (1) 신규 신청만 막는다. (2) 이미 `ENROLLED`인 학습자의 학습은 `end_date`까지 유지되고 그 뒤에는 7.2가 만료 처리한다. (3) `APPLIED`, `WAITING` 신청은 운영자가 계속 승인, 반려할 수 있다.

### ⑦ 담당자 지정 (API 711~729)

- 요청(Body): `operatorIds`(필수. `COURSE_OPERATOR` 역할을 가진 활성 사용자 ID의 배열. 빈 배열이면 담당 운영자를 모두 비운다), `instructorIds`(필수. `COURSE_INSTRUCTOR` 역할을 가진 활성 사용자 ID의 배열. 빈 배열이면 담당 강사를 모두 비운다).
- 응답: `classId`, `operators[]`{`userId`, `name`, `email`}, `instructors[]`{`userId`, `name`, `email`}(비우면 빈 배열). ①의 `operators[]`에는 `email`이 없다.
- 고유 오류: `400 COMMON_VALIDATION_FAILED`(해당 역할이 없는 사용자, 비활성 사용자, 같은 배열 안의 중복).
- 처리: (1) 요청의 두 배열로 `CLASS_STAFF`를 전체 교체한다. 한 사용자를 운영자와 강사로 함께 지정할 수 있다. (2) 과거 채점 기록(`graded_by`)은 유지한다. (3) 목록에서 빠진 담당자는 그 차수를 담당 범위로 다룰 수 없다. (4) 강사가 한 명도 없으면 오픈할 때 경고(`INSTRUCTOR_NOT_ASSIGNED`)가 반환된다.
- 관련: 담당자는 해당 역할을 가진 활성 사용자만 지정할 수 있다. 지정한 뒤 역할을 회수하면 지정은 남지만 권한이 없어 담당 기능을 수행할 수 없다(API 1536).

### ⑧ 차시 목록 (API 731~740)

- 응답: `LessonResponse[]`(`id`, `classId`, `title`, `sortOrder`, `durationSec`, `contentUrl`). `sortOrder` 오름차순이고 페이지는 없다.
- 고유 오류: `404 COMMON_NOT_FOUND`(차수가 없음, 학습자에게 DRAFT 차수).
- 처리: `contentUrl`은 그 차수의 ENROLLED, COMPLETED 수강생과 담당, 전체 범위 사용자에게만 반환하고 그 밖에는 null이다.

### ⑨ 차시 등록 (API 742~755)

- 요청(Body): `title`(필수, 1~200자), `sortOrder`(필수, 1 이상, 차수 안에서 중복 불가), `durationSec`(필수, 1 이상), `contentUrl`(선택, 0~500자).
- 응답: `lessonId`.
- 고유 오류: `400 COMMON_VALIDATION_FAILED`(sortOrder 중복), `400 COMMON_INVALID_STATE`(CLOSED 차수).

### ⑩ 차시 수정 (API 757~766)

- 요청(Body): ⑨과 같은 필드로 전체를 교체한다.
- 응답: `LessonResponse`.
- 고유 오류: `400 COMMON_INVALID_STATE`(진도 기록이 있는 차시의 길이 변경, CLOSED 차수). sortOrder 중복은 ⑨의 규칙(차수 안에서 중복 불가)이 그대로 적용된다고 읽는다(고유 오류에는 적혀 있지 않다).

### ⑪ 차시 삭제 (API 768~771)

- 고유 오류: `400 COMMON_INVALID_STATE`(진도 기록이 있는 차시, CLOSED 차수).

### ㉑ 차수 차시 일괄 가져오기 (API 613, 147~167)

- 요청(multipart/form-data): `file`(필수. xlsx 또는 csv, 최대 10MB, 최대 1,000행), `mode`(선택. `validate`(기본, 검증만), `commit`(저장)).
- 응답: `mode`, `totalRows`, `validRows`, `errorRows`, `errors[]`{`row`, `field`, `reason`}, `createdCount`(`commit`일 때).
- 고유 오류: `400 COMMON_VALIDATION_FAILED`(파일 형식, 크기 오류, `commit`인데 오류 행이 있음), `400 COMMON_INVALID_STATE`(DRAFT가 아닌 차수. API 163).
- 처리: `commit`은 오류 행이 1건이라도 있으면 전체를 저장하지 않고(롤백), 모두 유효할 때만 한 트랜잭션으로 저장한다(API 166).
- 명세에 없는 것: 파일의 열. 사용자 일괄 등록의 열만 적혀 있다(API 153).

### ⑫ 수강 신청 (API 773~791)

- 요청: 본문이 없다. 사용자는 인증 정보에서 읽는다.
- 응답: `enrollmentId`, `status`(`APPLIED`(정원 여유) 또는 `WAITING`(정원 초과)), `waitingNo`(대기이면 1 이상, 아니면 null).
- 고유 오류: `400 ENROLLMENT_APPLY_PERIOD_CLOSED`(차수가 OPEN이 아니거나 신청 기간 밖), `400 ENROLLMENT_ALREADY_APPLIED`(같은 차수에 활성 신청(`APPLIED`, `WAITING`, `ENROLLED`)이 있음).
- 처리: (1) `CLASS` 행을 `SELECT ... FOR UPDATE`로 잠근다. (2) `enrolled_count < capacity`이면 `enrolled_count`를 1 올리고 `APPLIED`로 저장한다. (3) 아니면 `WAITING`으로 저장하고 `waiting_no`를 부여한다. (4) `CANCELED`, `EXPIRED`, `COMPLETED` 이후의 재신청은 새 `ENROLLMENT` 행을 생성하며 이전 수강 기록과 섞이지 않는다.

### ⑬ 내 수강 목록 (API 793~806)

- 요청(Query): `status`(선택, `EnrollmentStatus`, 반복 가능. 신청 현황은 `APPLIED, WAITING, CANCELED`, 교육 현황은 `ENROLLED, COMPLETED, EXPIRED`), `keyword`(선택, 1~50자, 과정명), `page`, `size`, `sort`(`appliedAt`, `approvedAt`, `endDate`. 기본 `appliedAt,desc`).
- 응답: `PageResponse<EnrollmentResponse>`. 필드는 `id`, `userId`, `userName`, `email`, `classId`, `classTitle`, `status`, `waitingNo`, `appliedAt`, `approvedAt`, `startDate`, `endDate`, `progressRate`(0.00~100.00), `completedLessons`, `totalLessons`, `assignmentDone`, `assignmentTotal`, `examPassed`, `examTotal`, `surveyDone`, `surveyTotal`(필수 항목 기준), `completed`, `canCancel`(APPLIED, WAITING이면 true)이다.

### ⑭ 수강 상세 (API 808~811)

- 응답: `EnrollmentResponse`(⑬와 같은 필드). 본인의 수강 건이 아니면 404이다(API 97, 1556. UC 315).

### ⑮ 신청, 대기 취소 (API 813~821)

- 고유 오류: `400 COMMON_INVALID_STATE`(APPLIED, WAITING이 아님).
- 처리: (1) 상태를 `CANCELED`로 변경하고 `canceled_by = LEARNER`, `canceled_at`을 기록한다. (2) 정원을 점유한 신청이었다면 `enrolled_count`를 1 줄이고 대기 1순위를 `APPLIED`로 승급한다(`enrolled_count` 다시 +1). (3) 남은 대기자의 `waiting_no`를 1씩 당기고 승급자와 취소 대상자에게 알림을 발송한다.

### ⑯ 차수 수강 목록 (API 823~832)

- 요청(Query): `status`(선택, `EnrollmentStatus`, 반복 가능, 기본 전체), `keyword`(선택, 1~50자, 이름 또는 이메일), `completed`(선택, boolean), `page`, `size`, `sort`(`appliedAt`, `waitingNo`, `name`, `progressRate`. 기본 정렬은 적혀 있지 않다).
- 응답: `PageResponse<EnrollmentResponse>`(⑬와 같은 필드).
- 관련: 차수별 학습 현황(수강생별 진도, UC-M07)도 이 API를 쓴다(API 1165).

### ⑰ 승인 (API 834~845)

- 응답: `enrollmentId`, `status`(`ENROLLED`).
- 고유 오류: `400 COMMON_INVALID_STATE`(APPLIED가 아님).
- 처리: (1) `APPLIED → ENROLLED`만 가능하다. 대기자는 먼저 `APPLIED`로 승급된 뒤에만 승인할 수 있다. (2) `approved_at`, `approved_by`를 기록하고 신청자에게 승인 알림을 발송한다.

### ⑱ 반려 (API 847~861)

- 요청(Body): `reason`(필수, 1~500자).
- 응답: `enrollmentId`, `status`(`CANCELED`).
- 고유 오류: `400 COMMON_INVALID_STATE`(APPLIED, WAITING이 아님).
- 처리: (1) 상태를 `CANCELED`로 변경하고 `reject_reason`, `canceled_at`을 기록한다(`canceled_by`는 적혀 있지 않다). (2) ⑮와 같은 방식으로 정원을 해제하고 대기열을 승계한다.

### ⑲ 강제 취소 (API 863~878)

- 요청(Body): `reason`(필수, 1~500자).
- 응답: `enrollmentId`, `status`(`CANCELED`).
- 고유 오류: `400 COMMON_INVALID_STATE`(APPLIED, WAITING, ENROLLED가 아님).
- 처리: (1) 상태를 `CANCELED`로 변경하고 `cancel_reason`, `canceled_by = MANAGER`, `canceled_at`을 기록한다. (2) 학습 기록(진도, 제출 등)은 보존한다. (3) ⑮와 같은 방식으로 정원을 해제하고 대기열을 승계한다.

### ⑫~⑲ 공통 규칙 (API 880~883)

- 신청, 취소, 반려, 강제 취소는 같은 `CLASS` 행을 `FOR UPDATE`로 잠근 트랜잭션에서 처리한다.
- 학습자 본인의 취소는 `APPLIED`, `WAITING`에서만 가능하고, 학습이 시작된 `ENROLLED`는 운영자의 강제 취소만 가능하다.

### ⑳ 차수 목록 추출, ㉚ 신청, 수강 현황 추출 (API 126~145)

- 요청: Path(㉚만 `classId`), `format`(선택. `xlsx`(기본), `csv`), 필터(선택. 해당 목록 API와 같은 필터. ⑳은 ①, ㉚은 ⑯. 페이지는 적용하지 않는다).
- 응답: 파일 다운로드(`Content-Disposition: attachment`).
- 고유 오류: `400 COMMON_VALIDATION_FAILED`(서버 상한(예: 50,000건) 초과).
- 처리: 대량 추출은 감사 로그를 남긴다(API 144).
- 명세에 없는 것: 파일의 열, ⑳에서 `mine`과 `applyStatus` 필터를 받는지.

### 7.1 수료 판정 (API 1765)

- 시점: 진도 저장, 과제 제출, 채점, 반려, 시험 제출, 서술형 채점, 설문 응답 직후.
- 규칙: `ENROLLED` 상태의 수강 건이 네 조건을 모두 충족하면 `status = COMPLETED`, `completed = true`, `completed_at = now`로 변경한다. ① 진도: `progress_rate >= CLASS.min_progress_rate`. ② 과제: 그 차수의 `required = true` 과제를 모두 제출했다(`status IN ('SUBMITTED', 'GRADED')`. `REJECTED`는 제외). ③ 시험: `required = true`인 시험마다 `passed = true`인 응시가 1건 이상 있다. ④ 설문: `required = true`인 설문에 대한 `SURVEY_RESPONSE`가 모두 있다. 하나라도 충족하지 못하면 상태를 유지한다.
- 호출 지점(다른 모듈): 4장 ② 진도 저장(API 938. 완료 상태가 `0 → 1`로 변경된 경우에만 `ENROLLMENT.progress_rate`(완료 차시 수 / 전체 차시 수 × 100)를 갱신하고 재검사), 4장 ④ 과제 제출(API 972), ⑥ 재제출(API 997), ⑫ 시험 제출(API 1065), ⑯ 설문 응답(API 1117. 필수 설문일 때), 5장 ⑰ 과제 채점, 반려(API 1360), ⑲ 서술형 채점(API 1390), 7.3 시험 만료 자동 제출(API 1773).

### 7.2 수강 기간 만료 처리 (API 1769)

- 배치가 매일 실행해 `CLASS.end_date < CURRENT_DATE`이면서 수료하지 못한 `ENROLLED` 수강 건을 `status = EXPIRED`로 변경한다. 실행 시각과 `CURRENT_DATE`의 시간대는 적혀 있지 않다.

### 7.4 대기자 승급과 동시성 제어 (API 1777)

- 수강 신청, 취소, 반려, 강제 취소는 해당 `CLASS` 행에 비관적 락(`SELECT ... FOR UPDATE`)을 건 트랜잭션 안에서 처리한다.
- 신청: `enrolled_count < capacity`이면 `enrolled_count`를 1 올리고 `APPLIED`로, 아니면 `WAITING`으로 두고 순번(`waiting_no`)을 부여한다.
- 취소, 반려: 정원을 차지하는 상태(`APPLIED`, `ENROLLED`)의 수강 건이 취소 또는 반려되면 `enrolled_count`를 1 줄이고, `WAITING` 중 가장 빠른 1건을 `APPLIED`로 승급하면서(`waiting_no = NULL`) `enrolled_count`를 1 올리고 남은 대기자의 `waiting_no`를 1씩 당긴다.

### 시스템 처리의 실행 방식 (API 1761, 117~121, 124)

- 사용자 권한을 검사하지 않고 `SYSTEM` 주체로 명시해서 실행한다. 허용 대상은 7장의 네 가지로 한정한다. 이벤트 핸들러와 배치는 항상 이 방식으로 실행한다. 사용자 행위에서 이어지는 처리는 시작한 사용자의 ID를 `actor`로 감사 로그와 이력에 남기되 권한 판단에는 쓰지 않는다.
- 확인할 것으로 적힌 테스트: "학습자가 시험을 제출하면 수료 재검사가 권한 부족(403) 없이 동작하는지"(API 124 ⑦).

## 3. 엔티티와 테이블

NEW의 `schema-h2.sql`과 `schema.sql`은 아래 네 테이블의 정의가 같다(두 파일을 비교하면 `JSONB`와 `VARCHAR`가 다른 7줄뿐이고 이 범위의 테이블은 아니다). 컬럼의 설명은 엔티티 정의서의 것이다. CHECK 제약은 어느 테이블에도 없으므로 "1 이상", "0~100" 같은 범위는 코드가 지킨다.

### 3.1 CLASS (차수) — DDL 218~240, ENT 252~274

| 컬럼 | 타입 | NULL | 기본값 | 설명 |
|---|---|---|---|---|
| ID | UUID | N | - | 식별자 |
| COURSE_ID | UUID | N | - | 개설 근거 과정 |
| COURSE_VERSION | INTEGER | N | 1 | 개설 시점 과정 버전 |
| COHORT_NAME | VARCHAR(100) | N | - | 차수명 |
| TITLE | VARCHAR(200) | N | - | 과정명 |
| DESCRIPTION | TEXT | Y | - | 설명 |
| STATUS | VARCHAR(20) | N | 'DRAFT' | DRAFT, OPEN, CLOSED |
| APPLY_START_AT | TIMESTAMP WITH TIME ZONE | N | - | 신청 시작 일시 |
| APPLY_END_AT | TIMESTAMP WITH TIME ZONE | N | - | 신청 종료 일시 |
| CAPACITY | INTEGER | N | - | 정원(1 이상) |
| ENROLLED_COUNT | INTEGER | N | 0 | 정원 점유 인원(APPLIED, ENROLLED), 0 이상 capacity 이하 |
| MIN_PROGRESS_RATE | NUMERIC(5,2) | N | 80.00 | 수료 최소 진도율(0~100) |
| START_DATE | DATE | N | - | 학습 시작일 |
| END_DATE | DATE | N | - | 학습 종료일 |
| CREATED_BY | UUID | Y | - | 개설자 |
| CREATED_AT | TIMESTAMP WITH TIME ZONE | N | CURRENT_TIMESTAMP | 생성 일시 |
| UPDATED_AT | TIMESTAMP WITH TIME ZONE | N | CURRENT_TIMESTAMP | 수정 일시 |

- 기본키 `ID`(DDL 236). 인덱스 `IX_CLASS_1 (COURSE_ID, COURSE_VERSION)`(DDL 239), `IX_CLASS_2 (STATUS, APPLY_END_AT)`(DDL 240).
- 외래키 `FK_CLASS_COURSE_ID` → `COURSE (ID)`(DDL 600), `FK_CLASS_CREATED_BY` → `USERS (ID)`(DDL 601).
- 담당자 컬럼(`OPERATOR_ID`, `INSTRUCTOR_ID`)은 없다. 담당자는 `CLASS_STAFF`에 있다.
- 상태 enum `ClassStatus`: `DRAFT`(준비 상태), `OPEN`, `CLOSED`(API 1788). 전이는 4.1절에 적었다.

### 3.2 CLASS_STAFF (차수 담당자) — DDL 243~252, ENT 276~286

| 컬럼 | 타입 | NULL | 기본값 | 설명 |
|---|---|---|---|---|
| CLASS_ID | UUID | N | - | 차수 |
| USER_ID | UUID | N | - | 담당자로 지정한 사용자 |
| STAFF_ROLE | VARCHAR(20) | N | - | OPERATOR(운영자, `COURSE_OPERATOR` 역할 보유자), INSTRUCTOR(강사, `COURSE_INSTRUCTOR` 역할 보유자) |
| ASSIGNED_AT | TIMESTAMP WITH TIME ZONE | N | CURRENT_TIMESTAMP | 지정 일시 |
| ASSIGNED_BY | UUID | Y | - | 지정한 사용자 |

- 기본키 `(CLASS_ID, USER_ID, STAFF_ROLE)`(DDL 249). 식별자 컬럼이 따로 없다. 한 사용자가 같은 차수의 운영자와 강사를 함께 맡을 수 있고(API 726), 같은 자리에 두 번 지정할 수는 없다.
- 인덱스 `IX_CLASS_STAFF_1 (USER_ID, STAFF_ROLE)`(DDL 252). "내가 담당하는 차수"를 찾는 조건에 쓴다.
- 외래키 `FK_CLASS_STAFF_CLASS_ID`(DDL 602), `FK_CLASS_STAFF_USER_ID`(DDL 603), `FK_CLASS_STAFF_ASSIGNED_BY`(DDL 604).
- enum `ClassStaffRole`(`OPERATOR`, `INSTRUCTOR`)은 NEW에 이미 있다(NEW classes/repository/dto/ClassStaffRole.java).
- 한 차수에 운영자와 강사를 각각 여러 명 둘 수 있다(SYS 191).

### 3.3 LESSON (차시) — DDL 255~266, ENT 288~301

| 컬럼 | 타입 | NULL | 기본값 | 설명 |
|---|---|---|---|---|
| ID | UUID | N | - | 식별자 |
| CLASS_ID | UUID | N | - | 차수 |
| TITLE | VARCHAR(200) | N | - | 차시명 |
| SORT_ORDER | INTEGER | N | - | 정렬 순서(1 이상) |
| DURATION_SEC | INTEGER | N | - | 재생 시간(초, 1 이상) |
| CONTENT_URL | VARCHAR(500) | Y | - | 콘텐츠 경로 |
| CREATED_AT | TIMESTAMP WITH TIME ZONE | N | CURRENT_TIMESTAMP | 생성 일시 |
| UPDATED_AT | TIMESTAMP WITH TIME ZONE | N | CURRENT_TIMESTAMP | 수정 일시 |

- 기본키 `ID`(DDL 264). 유일 제약 `UNIQUE (CLASS_ID, SORT_ORDER)`(DDL 265). 외래키 `FK_LESSON_CLASS_ID`(DDL 605).
- 상태가 없다. 과정의 표준 차시(`COURSE_LESSON`)를 복제한 독립 데이터이다(SYS 199).
- 유일 제약 때문에 두 차시의 정렬 순서를 서로 교환하는 수정은 한 건씩 수정하는 ⑩로는 할 수 없다(빈 번호를 거쳐야 한다. v2도 같다).

### 3.4 ENROLLMENT (수강 등록) — DDL 269~290, ENT 303~324

| 컬럼 | 타입 | NULL | 기본값 | 설명 |
|---|---|---|---|---|
| ID | UUID | N | - | 식별자 |
| USER_ID | UUID | N | - | 수강생 |
| CLASS_ID | UUID | N | - | 차수 |
| STATUS | VARCHAR(20) | N | 'APPLIED' | APPLIED, WAITING, ENROLLED, COMPLETED, EXPIRED, CANCELED |
| WAITING_NO | INTEGER | Y | - | 대기 순번(1 이상) |
| CANCELED_BY | VARCHAR(20) | Y | - | LEARNER, MANAGER |
| REJECT_REASON | VARCHAR(500) | Y | - | 반려 사유 |
| CANCEL_REASON | VARCHAR(500) | Y | - | 강제 취소 사유 |
| PROGRESS_RATE | NUMERIC(5,2) | N | 0.00 | 진도율(비정규화, 0~100) |
| COMPLETED | BOOLEAN | N | FALSE | 수료 여부(비정규화) |
| APPLIED_AT | TIMESTAMP WITH TIME ZONE | N | CURRENT_TIMESTAMP | 신청 일시 |
| APPROVED_AT | TIMESTAMP WITH TIME ZONE | Y | - | 승인 일시 |
| APPROVED_BY | UUID | Y | - | 승인자 |
| CANCELED_AT | TIMESTAMP WITH TIME ZONE | Y | - | 취소 일시 |
| COMPLETED_AT | TIMESTAMP WITH TIME ZONE | Y | - | 수료 일시 |
| UPDATED_AT | TIMESTAMP WITH TIME ZONE | N | CURRENT_TIMESTAMP | 수정 일시 |

- 기본키 `ID`(DDL 286). 인덱스 `IX_ENROLLMENT_1 (CLASS_ID, STATUS, WAITING_NO)`(DDL 289. 대기 1순위 조회), `IX_ENROLLMENT_2 (USER_ID, STATUS)`(DDL 290. 내 수강 목록).
- 외래키 `FK_ENROLLMENT_USER_ID`(DDL 606), `FK_ENROLLMENT_CLASS_ID`(DDL 607), `FK_ENROLLMENT_APPROVED_BY`(DDL 608).
- 부분 유일 인덱스 `UX_ENROLLMENT_ACTIVE ON ENROLLMENT (USER_ID, CLASS_ID) WHERE STATUS IN ('APPLIED', 'WAITING', 'ENROLLED')`(ENT 324)는 NEW `src\main\resources\db\schema-postgresql.sql` 3줄에만 있다. 같은 파일 1줄의 주석대로 H2는 부분 인덱스를 지원하지 않는다. 그래서 H2에서는 같은 사용자의 중복된 활성 신청을 DB가 막지 않고, 차수 행 잠금과 본문의 검사만 막는다.
- 한 사용자가 같은 차수에 여러 행을 가질 수 있다(재신청). 활성 상태(신청, 대기, 수강 중)는 한 건뿐이다(SYS 192, 197).
- 상태 enum `EnrollmentStatus`: `APPLIED`, `WAITING`, `ENROLLED`, `COMPLETED`, `EXPIRED`, `CANCELED`(API 1790). 취소 주체 enum `CanceledBy`: `LEARNER`, `MANAGER`(ENT 312). 전이는 4.2절에 적었다.
- 수강 건에는 이력 테이블이 없다. 승인, 취소, 수료의 주체와 일시는 이 테이블의 컬럼에 남는다.

### 3.5 이 범위가 읽는 다른 테이블

| 테이블 | DDL | 읽는 컬럼 | 어디에 쓰는가 |
|---|---|---|---|
| `COURSE` | 124~140 | `STATUS`, `VERSION_NO`, `DEFAULT_MIN_PROGRESS_RATE` | ③의 사전 확인, `COURSE_VERSION`과 `MIN_PROGRESS_RATE`의 기본값 |
| `COURSE_LESSON` | 145~154 | `TITLE`, `SORT_ORDER`, `DURATION_SEC`, `CONTENT_URL` | ③의 차시 복제 |
| `USERS` | 528~538 | `NAME`, `EMAIL`, `STATUS` | 담당자와 수강생의 이름, 이메일 표시. 담당자로 지정할 수 있는지 |
| `ROLE`, `USER_ROLE` | 541~551, 564~570 | `CODE`, `USER_ID`, `ROLE_ID` | 담당자로 지정할 수 있는지(역할 보유) |
| `LESSON_PROGRESS` | 293~307 | `LESSON_ID`, `ENROLLMENT_ID`, `COMPLETED` | 진도 기록이 있는 차시인지, 완료 차시 수 |
| `ASSIGNMENT`, `SUBMISSION` | 310~321, 326~343 | `REQUIRED`, `STATUS` | 수료 조건 ②, `assignmentDone`, `assignmentTotal` |
| `EXAM`, `EXAM_ATTEMPT` | 367~380, 398~412 | `REQUIRED`, `PASSED` | 수료 조건 ③, `examPassed`, `examTotal` |
| `SURVEY`, `SURVEY_RESPONSE` | 434~444, 462~469 | `REQUIRED` | 수료 조건 ④, `surveyDone`, `surveyTotal` |

이 범위의 테이블을 참조하는 다른 테이블의 외래키: `LESSON_PROGRESS`(DDL 609, 610), `ASSIGNMENT.CLASS_ID`(611), `SUBMISSION.ENROLLMENT_ID`(613), `EXAM.CLASS_ID`(617), `EXAM_ATTEMPT.ENROLLMENT_ID`(620), `SURVEY.CLASS_ID`(624), `SURVEY_RESPONSE.ENROLLMENT_ID`(627), `NOTICE.CLASS_ID`(631).

### 3.6 v2 엔티티와 다른 점

| 항목 | v2 | NEW(스키마와 규칙) |
|---|---|---|
| 차수 담당자 | `CourseClass.operatorId`, `instructorId`(V2 classes/repository/entity/CourseClass.java:36, 39), 컬럼 `class.operator_id`, `instructor_id`. 한 명씩이다 | `CLASS_STAFF` 테이블. 여러 명이다. 엔티티(`ClassStaffEntity`)와 매퍼 SQL을 새로 작성한다 |
| 수료 여부 | 필드는 `completed`(V2 classes/repository/entity/Enrollment.java:44)이지만 컬럼은 `is_completed`(V2X classes/EnrollmentMapper.xml:94, 165), 응답은 `isCompleted` | 컬럼 `COMPLETED`, 필드와 JSON 모두 `completed` |
| 시각의 타입 | `OffsetDateTime` | `Instant` |
| 클래스 이름과 위치 | `CourseClass`, `Enrollment`, `Lesson`(`repository.entity`) | `ClassEntity`, `EnrollmentEntity`, `LessonEntity`(`repository.dto`). 변수 이름은 `courseClass` |
| 매퍼 | `Optional<T>` 반환, default 메서드 `update` → `updateRow`, `resultMap`, `findBy~`, `search`, `countSearch` | 엔티티나 null 반환, default 메서드 없음, `resultType`, `select~`, `insert~`, `update~`, `delete~` |
| 목록의 조회 조건 | `ClassSearch`(`me`, `all`, `operator`, `instructor`, `learner`, `mine`, `keyword`, `status`, `courseId`, `applyStatus`, `now`). 역할별 플래그로 범위를 표현한다 | `ClassQueryCriteria`. 역할 플래그가 아니라 범위를 한정할 사용자 ID와 `PageQuery`를 담는다 |
| 건수 | `ClassCountRow`(classId, cnt)로 차시 수와 대기자 수를 따로 읽어 합친다 | 표시용 값이므로 조회 SQL의 서브쿼리로 읽으면 이 클래스가 필요 없다 |
| 정렬 | 허용 필드의 맵과 `${p.orderBy}` 문자열 치환 | 정렬 enum(`SortOption`)과 매퍼 XML의 `<choose>` |

## 4. 업무 규칙

### 4.1 차수의 상태와 전이

`ClassStatus`는 `DRAFT`(준비 상태) → `OPEN` → `CLOSED` 한 방향이다(API 1788). 되돌리는 전이와 차수를 삭제하는 API는 없다(`class`의 권한에 `delete`가 없다. API 1569).

| 전이 | API | 조건(명세) | v2 구현 |
|---|---|---|---|
| (없음) → DRAFT | ③ | 과정이 `ACTIVE`(API 644, 661) | `ClassService.create`(V2 classes/service/ClassService.java:99-141) |
| DRAFT → OPEN | ⑤ | DRAFT가 아니거나, 차시가 0건이거나, 신청 기간이 종료되었으면 `COMMON_INVALID_STATE`(API 694) | `ClassService.open`(:181-198). 신청 기간 종료는 `!applyEndAt.isAfter(now)`(:190) |
| OPEN → CLOSED | ⑥ | OPEN이 아니면 `COMMON_INVALID_STATE`(API 704) | `ClassService.close`(:200-213) |

상태별로 할 수 있는 일

| 기능 | DRAFT | OPEN | CLOSED | 근거 |
|---|---|---|---|---|
| ④ 차수 수정 | 전체 필드 | `title`, `description`, `applyEndAt`(연장만), `capacity`(`enrolledCount` 이상만), `endDate`(연장만) | 수정할 수 없다(`COMMON_INVALID_STATE`) | API 672~674, 681 |
| ⑦ 담당자 지정 | 가능 | 가능 | 가능 | 명세에 상태 조건이 없다. v2도 확인하지 않는다(:216-226) |
| ⑨ ⑩ ⑪ 차시 등록, 수정, 삭제 | 가능 | 가능(진도 기록이 있으면 길이 변경과 삭제는 할 수 없다) | 할 수 없다(`COMMON_INVALID_STATE`) | API 755, 766, 771 |
| ㉑ 차시 일괄 가져오기 | 가능 | 할 수 없다 | 할 수 없다 | API 163, 613 |
| ⑫ 수강 신청 | 4.3절 참고 | 신청 기간 안이면 가능 | `ENROLLMENT_APPLY_PERIOD_CLOSED` | API 784 |
| ⑰ ⑱ ⑲ 승인, 반려, 강제 취소 | (수강 건이 없다) | 가능 | 가능 | API 709 |
| 학습자의 조회(① ② ⑧) | 조회되지 않는다 | 조회된다 | 조회된다 | API 631, 639, 737 |

### 4.2 수강 건의 상태와 전이

| 전이 | 계기 | 조건 | 함께 기록하는 것 | v2 구현 |
|---|---|---|---|---|
| (없음) → APPLIED | ⑫ 신청 | `enrolled_count < capacity` | `enrolled_count` +1 | `EnrollmentService.apply`(V2 classes/service/EnrollmentService.java:85-87) |
| (없음) → WAITING | ⑫ 신청 | 정원이 찼다 | `waiting_no` 부여 | `apply`(:88-91) |
| WAITING → APPLIED | 7.4 승급(UC-E15) | 정원을 차지하던 수강 건이 취소 또는 반려되었다 | `waiting_no = NULL`, `enrolled_count` +1, 남은 대기자의 순번 -1 | `EnrollmentService.cancel`(:241-252) |
| APPLIED → ENROLLED | ⑰ 승인 | APPLIED만(대기자는 승급된 뒤에만) | `approved_at`, `approved_by` | `approve`(:138-153) |
| APPLIED, WAITING → CANCELED | ⑮ 본인 취소 | 본인의 수강 건 | `canceled_by = LEARNER`, `canceled_at` | `cancelMine`(:118-122) |
| APPLIED, WAITING → CANCELED | ⑱ 반려 | 담당 차수의 수강 건 | `reject_reason`, `canceled_at` | `reject`(:155-161) |
| APPLIED, WAITING, ENROLLED → CANCELED | ⑲ 강제 취소 | 담당 차수의 수강 건 | `cancel_reason`, `canceled_by = MANAGER`, `canceled_at` | `forceCancel`(:164-172) |
| ENROLLED → COMPLETED | 7.1 수료 판정 | 네 조건을 모두 충족 | `completed = true`, `completed_at` | `CompletionService.recheck`(V2 classes/service/CompletionService.java:48-67) |
| ENROLLED → EXPIRED | 7.2 만료 | `CLASS.end_date < CURRENT_DATE` | - | `EnrollmentExpiryJob.expireEnrollments`(V2 classes/service/EnrollmentExpiryJob.java:25-32) |

- `COMPLETED`, `EXPIRED`, `CANCELED`에서 나가는 전이는 없다. 그 뒤의 재신청은 새 행이다(API 791).
- 상태의 묶음(명세의 말과 v2의 상수)
  - 활성 신청: `APPLIED`, `WAITING`, `ENROLLED`(API 785). v2 `ClassService.ACTIVE`(ClassService.java:63-64).
  - 정원을 차지하는 상태: `APPLIED`, `ENROLLED`(ENT 266, API 1777).
  - 학습자가 취소할 수 있는 상태: `APPLIED`, `WAITING`(API 806, 816, 883). v2 `EnrollmentService.PENDING`(:55).
  - 학습 중: `ENROLLED`, `COMPLETED`(API 740, 947). v2 `ClassAccess.LEARNING`(V2 classes/service/ClassAccess.java:33-34).
- 반려는 `canceled_by`를 기록하지 않는다. 명세(API 860)와 v2(:158-159) 모두 `reject_reason`과 `canceled_at`만 적는다.

### 4.3 검증

요청 객체의 검증(애너테이션)

| 규칙 | 명세 | v2 | NEW에서의 표현(제안) |
|---|---|---|---|
| `cohortName` 1~100자, `title` 1~200자, `description` 0~10,000자 | API 645~647 | `ClassCreateRequest`의 `@NotBlank @Size(max = ...)` | 동일 |
| `capacity` 1 이상 | API 649 | `@NotNull @Min(1)` | 동일 |
| `minProgressRate` 0~100 | API 650 | `@DecimalMin("0") @DecimalMax("100")` | `@Min(0) @Max(100)`. `@DecimalMin`은 사유 코드가 `COMMON_DECIMAL_MIN`이 되는데 `CommonErrorCode`에 없어 메시지 파일의 문장을 쓰지 못한다(NEW common/web/GlobalExceptionHandler.java:136-143) |
| `applyStartAt < applyEndAt` | API 648 | `ClassService.validatePeriod`(:295-297) | `@Ordered(first = "applyStartAt", second = "applyEndAt", strict = true)` |
| `startDate <= endDate` | API 651 | `validatePeriod`(:292-294) | `@Ordered(first = "startDate", second = "endDate")`. `@Ordered`는 `@Repeatable`이라 한 클래스에 두 번 붙일 수 있다(NEW common/validation/Ordered.java:26) |
| `operatorIds`, `instructorIds`는 ③에서 선택, ⑦에서 필수 | API 652~653, 714~715 | 단수 `operatorId`, `instructorId` | ③은 `List<UUID>`(누락된 경우 빈 목록), ⑦은 `@NotNull List<UUID>` |
| 차시의 `title` 1~200자, `sortOrder` 1 이상, `durationSec` 1 이상, `contentUrl` 0~500자 | API 745~748 | `LessonCreateRequest`의 `@NotBlank @Size(max = 200)`, `@NotNull @Min(1)`, `@Size(max = 500)` | 동일 |
| 반려와 강제 취소의 `reason` 1~500자 | API 850, 866 | `@NotBlank @Size(max = 500)` | 동일 |
| `keyword` 1~50자 | API 620, 797, 827 | `PageRequest.like`가 50자를 초과하면 400 | `@Size(max = 50)`(공지의 검색 요청과 동일) |
| 정렬 | API 625, 798, 829 | 허용 필드의 맵 | `@SortOptions({정렬 enum}.class)` |
| ID 파라미터 | - | 없음 | Service 공개 메서드의 `@NotNull UUID classId` 등 |

본문에서 하는 검증(저장된 값이나 다른 모듈에 물어야 하는 것)

| 규칙 | 명세 | v2 |
|---|---|---|
| `applyEndAt <= endDate`의 마지막 시각 | API 648 | `validatePeriod`(:298-300). `endDate` 23:59:59를 `ZoneId.systemDefault()`로 변환해 비교한다 |
| 과정이 있고 `ACTIVE`이다 | API 644, 661 | `create`(:104-110). 없으면 404, `ACTIVE`가 아니면 `INVALID_STATE` |
| 담당자는 해당 역할을 가진 활성 사용자이고 같은 배열 안에 중복이 없다 | API 660, 723, 1536 | `UserDirectory.requireAssignable`(V2 identity/service/UserDirectory.java:87-98). 단수라 중복 검사는 없다 |
| OPEN 차수는 정해진 필드만, 연장만 | API 673 | `update`(:150-164). 수정할 수 없는 필드의 변경은 필드 `status`의 검증 오류 |
| 정원은 점유 인원 이상 | API 673, 680 | `update`(:165-167). 상태와 무관하게 확인한다 |
| CLOSED 차수는 수정할 수 없다 | API 674, 681 | `update`(:146-148) |
| `sortOrder`는 차수 안에서 중복될 수 없다 | API 746, 754 | `LessonService.requireUniqueSortOrder`(V2 classes/service/LessonService.java:179-183). 수정은 값이 변경된 경우에만 확인한다(:71-73) |
| 진도 기록이 있는 차시는 길이를 변경하거나 삭제할 수 없다 | API 766, 771 | `update`(:74-76), `delete`(:90-92), `hasProgress`(:160-162) |
| CLOSED 차수의 차시는 변경할 수 없다 | API 755, 766, 771 | `requireNotClosed`(:173-177) |
| 경로의 차시가 경로의 차수에 속한다 | (명시 없음) | `lessonOf`(:155-158). 다른 차수의 차시이면 404 |
| 차시 가져오기는 DRAFT 차수만 | API 163 | `importLessons`(:100-102) |
| 신청은 OPEN이고 신청 기간 안 | API 784 | `apply`(:74-77). `applyStartAt <= now < applyEndAt`. 그 전에 DRAFT이면 404(:72) |
| 같은 차수에 활성 신청이 없다 | API 785 | `apply`(:78-80) |
| 승인, 취소, 반려, 강제 취소의 허용 상태 | API 816, 841, 857, 873 | `approve`(:145-147), `cancel`(:222-224) |

### 4.4 계산식과 파생값

| 값 | 명세 | v2의 계산 |
|---|---|---|
| `applyStatus` | "조회용 파생값"(API 1789). 규칙은 없다 | 응답: 현재 사용자의 활성 신청이 있으면 `APPLIED`, 아니면 `status == OPEN && applyStartAt <= now < applyEndAt`일 때 `enrolledCount < capacity`이면 `OPEN`, 아니면 `FULL`, 그 밖에는 `CLOSED`(ClassService.java:343-351). 필터: 같은 규칙의 SQL(V2X classes/CourseClassMapper.xml:91-98, 122-138) |
| `myEnrollmentStatus` | 기록이 없으면 null(API 18, 628) | 현재 사용자의 그 차수 수강 건을 신청 일시 오름차순으로 읽어, 활성 신청이 있으면 그 상태, 없으면 가장 최근 신청의 상태(:330-337, V2X classes/EnrollmentMapper.xml:97-102). 활성 신청이 있는 동안에는 새로 신청할 수 없으므로 결과는 가장 최근 신청의 상태와 같다 |
| `enrolledCount` | 정원 점유 인원(ENT 266) | `CLASS.enrolled_count` 컬럼을 그대로 쓴다. 신청, 취소, 승급 때만 변경한다 |
| `waitingCount` | (정의 없음) | `status = 'WAITING'`인 수강 건의 수(V2X classes/EnrollmentMapper.xml:109-113) |
| `lessonCount` | (정의 없음) | 차수의 차시 수(V2X classes/LessonMapper.xml:61) |
| `waiting_no` | 순번을 부여한다(API 790) | `COALESCE(MAX(waiting_no), 0) + 1`. `WAITING`인 것만 센다(V2X classes/EnrollmentMapper.xml:115-117, EnrollmentService.java:90) |
| `courseVersion` | 개설 시점 과정 버전(API 664) | `course.getVersionNo()`(ClassService.java:117) |
| `minProgressRate`의 기본값 | 과정의 `default_min_progress_rate`(API 650) | 요청에 누락된 경우 `course.getDefaultMinProgressRate()`(:124-125) |
| `progressRate` | 완료 차시 수 / 전체 차시 수 × 100(API 938) | `completed * 100 / total`, 소수 둘째 자리, `HALF_UP`(V2 learning/service/LessonProgressService.java:120-123). 이 범위가 아니라 진도 저장이 계산한다 |
| `completedLessons`, `totalLessons` | (정의 없음) | 완료한 차시 진도의 수, 차수의 차시 수(V2 learning/service/LessonCompletionCondition.java) |
| `assignmentDone`, `assignmentTotal` | 필수 항목 기준(API 805) | 필수 과제 가운데 `SUBMITTED`, `GRADED`인 제출의 수(V2X learning/SubmissionMapper.xml:103-108), 차수의 필수 과제 수(V2X learning/AssignmentMapper.xml:62-64) |
| `examPassed`, `examTotal` | 필수 항목 기준 | 합격한 응시가 있는 필수 시험의 수(`COUNT(DISTINCT t.exam_id)`, V2X learning/ExamAttemptMapper.xml:104-109), 차수의 필수 시험 수(V2X learning/ExamMapper.xml:66-68) |
| `surveyDone`, `surveyTotal` | 필수 항목 기준 | 응답이 있는 필수 설문의 수(V2X survey/SurveyMapper.xml:64-68), 차수의 필수 설문 수(:60-62) |
| `canCancel` | APPLIED, WAITING이면 true(API 806) | `PENDING.contains(status)`(EnrollmentService.java:284) |
| `contentUrl` | 그 차수의 ENROLLED, COMPLETED 수강생과 담당, 전체 범위 사용자에게만(API 740) | `view.isStaff() \|\| view.getEnrollment() != null`(LessonService.java:47). 수강 건은 `ENROLLED`, `COMPLETED` 가운데 가장 최근 건이다(ClassAccess.java:111-113) |
| 복제한 일정의 기본값 | 과제 마감은 `endDate` 23:59:59, 시험과 설문은 `startDate` 00:00:00 ~ `endDate` 23:59:59(API 666) | learning, survey의 복제 구현이 KST로 고정해 계산한다(V2 learning/service/LearningCurriculumCopier.java, V2 survey/service/SurveyCurriculumCopier.java) |
| 수료 조건의 충족 | 7.1(API 1765) | `Progress.satisfied()`는 `done >= total`이다(V2 classes/service/CompletionCondition.java). 필수 항목이 0건이면 충족이다 |

### 4.5 동시성: v2의 7.4 구현

수강 신청(`EnrollmentService.apply`, EnrollmentService.java:64-94)

1. `@RequirePermission("enrollment:create")`를 통과한 뒤 `access.asLearner("enrollment:create")`가 false이면 403이다(:66-68).
2. `classMapper.findByIdForUpdate(classId)`로 차수 행을 잠그면서 읽는다(:71). SQL은 `SELECT ... FROM class WHERE id = #{id} FOR UPDATE`이다(V2X classes/CourseClassMapper.xml:83-85). 차수가 없거나 `DRAFT`이면 404이다(:72).
3. 잠근 뒤의 값으로 판단한다. `status != OPEN`이거나 `now < applyStartAt`이거나 `now >= applyEndAt`이면 `APPLY_PERIOD_CLOSED`이다(:74-77).
4. 같은 사용자, 같은 차수의 활성 신청을 찾아(`findLatest`, V2X classes/EnrollmentMapper.xml:85-91) 있으면 `ALREADY_APPLIED`이다(:78-80). 잠금 안에서 확인하므로 같은 사용자가 동시에 두 번 신청해도 한 건만 통과한다(:70의 주석).
5. `enrolledCount < capacity`이면 `updateEnrolledCount(classId, enrolledCount + 1)`(V2X classes/CourseClassMapper.xml:87-89)을 실행하고 `APPLIED`로 둔다. 아니면 `WAITING`으로 두고 `waitingNo = maxWaitingNo(classId) + 1`을 넣는다(:85-91).
6. 새 행을 저장한다(:92). 재신청도 항상 새 행이다(:81의 주석).

취소, 반려, 강제 취소(private `cancel`, :216-258). 세 공개 메서드는 허용하는 상태의 집합과 API마다 다른 값만 넘긴다(:121, 158-159, 167-170).

1. 호출하기 전에 범위 검사를 마친다. 본인 취소는 `classAccess.myEnrollment`(:120), 반려와 강제 취소는 `staffEnrollment`(:201-206. 수강 건을 읽고 소속 차수의 담당 여부를 확인한다)이다.
2. 차수 행을 `findByIdForUpdate`로 잠근다(:218-219).
3. 수강 건을 다시 읽는다(:220). 잠금을 기다리는 동안 다른 요청이 상태를 변경했을 수 있으므로 다시 읽은 상태로 판단한다(:210의 주석).
4. 상태가 허용 집합에 없으면 `INVALID_STATE`이다(:222-224).
5. `status = CANCELED`, `waitingNo = null`, `canceledAt = now`와 API마다 다른 값을 넣어 저장한다(:226-230).
6. 취소한 건이 `WAITING`이었고 순번이 있으면 그보다 뒤의 대기자 순번을 1씩 당긴다(:234-237). SQL은 `UPDATE enrollment SET waiting_no = waiting_no - 1 ... WHERE class_id = ? AND status = 'WAITING' AND waiting_no > #{after}`이다(V2X classes/EnrollmentMapper.xml:126-129).
7. 취소한 건이 `APPLIED`나 `ENROLLED`였으면 메모리의 `enrolledCount`를 1 줄인다(:238-240).
8. `enrolledCount < capacity`이면 대기 1순위를 찾는다(:241-242). SQL은 `WHERE class_id = ? AND status = 'WAITING' ORDER BY waiting_no, applied_at, id LIMIT 1`이다(V2X :119-124). 있으면 `APPLIED`, `waitingNo = null`로 저장하고(:246-248), 그 순번보다 뒤의 대기자를 1씩 당기고(:249), `enrolledCount`를 1 올린다(:250).
9. `enrolledCount`가 처음 값과 다르면 `updateEnrolledCount`로 저장한다(:253-255). 정원을 차지하던 건이 취소되고 대기자가 승급되면 값이 같아 저장하지 않는다.
10. 승급자와 취소 대상자의 알림은 구현하지 않았다(:256).

승인(`approve`, :138-153). 명세는 승인을 잠금 대상으로 적지 않았지만(API 882, 1777) v2는 취소, 반려와 겹치지 않도록 같은 차수 행을 잠근 뒤 수강 건을 다시 읽고 `APPLIED`인지 확인한다(:141-147).

차수의 저장(`ClassService.lock`, ClassService.java:252-254). 차수 수정, 오픈, 마감, 담당자 지정은 범위 검사 뒤에 차수 행을 잠그고 다시 읽은 값으로 작업한다(:145, 183, 202, 218). 차수의 저장이 모든 컬럼을 쓰므로 그 사이에 수강 신청이 변경한 `enrolled_count`를 덮어쓰지 않으려는 것이다(:248-251의 주석). ④의 "정원은 점유 인원 이상"(:165-167)도 잠근 뒤의 값과 비교한다.

그 밖의 사실

- 잠그는 순서는 어느 경로나 차수 행, 수강 건의 순서이고 한 트랜잭션이 두 차수를 잠그는 경로는 없다.
- 잠그지 않는 변경이 셋 있다. 수료 판정(`CompletionService.recheck`, CompletionService.java:48-67), 진도율 저장(`ClassAccess.saveEnrollment`, ClassAccess.java:148-150), 만료 배치(V2X classes/EnrollmentMapper.xml:131-135)이다. 앞의 둘은 읽은 수강 건의 모든 컬럼을 저장하므로 강제 취소와 겹치면 `CANCELED`를 덮어쓸 수 있다. 만료 배치는 `WHERE status = 'ENROLLED'` 조건의 UPDATE 한 문장이라 덮어쓰지 않는다.
- v2에는 테스트가 없고(`src/test`가 없다) `scripts/smoke.py`가 순차 시나리오로만 확인한다(정원 초과 시 대기 443줄, 본인 취소 뒤 승급 455~459줄, 반려 465~467줄, 강제 취소 뒤 승급 486~488줄). 동시 요청은 확인하지 않는다.

명세와 v2가 모두 정하지 않은 빈틈(10절에서 결정이 필요하다)

- ④에서 정원을 늘려도 대기자를 승급하지 않는다(:165-177). 그 뒤의 새 신청은 `enrolledCount < capacity`라 기존 대기자보다 먼저 `APPLIED`가 된다(EnrollmentService.java:85-87).
- v2의 `cancel`은 대기 중인 건을 취소할 때도 빈자리가 있으면 1순위를 승급한다(:241). 명세는 정원을 차지하던 건의 취소, 반려만 적었다(API 1777). 평소에는 대기자가 있으면 빈자리가 없으므로 차이가 없고, 위의 경우에만 차이가 난다.
- 수료와 만료는 `enrolled_count`를 줄이지 않는다. 엔티티 정의서의 설명은 "정원 점유 인원(APPLIED, ENROLLED)"이라 `COMPLETED`, `EXPIRED`가 된 건은 정의상 점유가 아니다.

### 4.6 시스템 처리

수료 판정(v2 `CompletionService`, `@Service`, 권한 선언 없음)

- `recheck(enrollmentId)`: 수강 건이 없거나 `ENROLLED`가 아니면 아무것도 하지 않는다(:50-53). `progressRate >= minProgressRate`(:55)이고 `LESSON`이 아닌 모든 조건이 `satisfied()`이면(:56-60) `COMPLETED`, `completed = true`, `completedAt = now`로 저장한다(:61-66).
- 조건의 구현은 다른 모듈에 있다. `AssignmentCompletionCondition`, `ExamCompletionCondition`, `LessonCompletionCondition`(V2 learning/service), `SurveyCompletionCondition`(V2 survey/service). `LessonCompletionCondition`은 판정이 아니라 현황(`completedLessons`, `totalLessons`)에만 쓰인다.
- 호출하는 곳: `LessonProgressService`(V2 learning/service/LessonProgressService.java:124), `SubmissionService`(:83 제출, :129 재제출, :189 채점과 반려), `ExamGrader`(V2 learning/service/ExamGrader.java:107), `SurveyService`(V2 survey/service/SurveyService.java:133).
- `stats(enrollment)`(:35-45): 수강 응답의 현황 값을 종류별로 모은다. `EnrollmentService.toResponse`가 수강 건마다 호출한다(EnrollmentService.java:274). 목록에서는 수강 건 수만큼 조건 SQL이 실행된다.

수강 기간 만료(v2 `EnrollmentExpiryJob`, `@Component`)

- `@Scheduled(cron = "0 10 0 * * *")`, `@Transactional`로 매일 0시 10분에 `enrollmentMapper.expireEnded(LocalDate.now())`를 실행한다(EnrollmentExpiryJob.java:25-32). 날짜는 JVM의 시간대 기준이다.
- SQL은 `UPDATE enrollment SET status = 'EXPIRED', updated_at = CURRENT_TIMESTAMP WHERE status = 'ENROLLED' AND class_id IN (SELECT c.id FROM class c WHERE c.end_date < #{today})`이다(V2X classes/EnrollmentMapper.xml:131-135). `completed`는 변경하지 않는다.
- NEW에는 `@EnableScheduling`이 이미 있고(NEW LmsApplication.java:8) `@Scheduled`를 쓰는 곳은 아직 없다.

실행 주체

- v2는 `CompletionService`와 `EnrollmentExpiryJob`에 권한 선언을 두지 않는 것으로 시스템 처리를 표현한다. `@PublicApi`(V2 security/PublicApi.java:11)는 `AuthService`에서만 쓴다. `SYSTEM` 주체나 `actor` 기록은 구현하지 않았다.
- 대기자 승급(UC-E15)은 별도의 처리가 아니라 취소, 반려, 강제 취소와 같은 트랜잭션 안의 코드이다(`cancel`, :241-252).

### 4.7 이력, 알림, 캐시, 감사 로그

- 차수와 수강에는 이력 테이블이 없다. 수강 건의 `approved_at`, `approved_by`, `canceled_by`, `canceled_at`, `reject_reason`, `cancel_reason`, `completed_at`, 담당자의 `assigned_at`, `assigned_by`, 차수의 `created_by`가 기록의 전부이다.
- 담당자를 변경해도 과거의 채점 기록(`graded_by`)은 유지한다(API 727). 채점 기록은 learning의 테이블에 있어 이 범위에서 할 일은 없다.
- 알림(⑮ 승급자와 취소 대상자 API 821, ⑰ 승인 API 845), 차수 목록 캐시 무효화(④ API 684), 대량 추출의 감사 로그(API 144)는 v2가 구현하지 않았다. NEW에도 알림, 캐시, 감사 로그의 수단이 없고, 공지는 이벤트 발송을 "자리만 표시"했다(CLAUDE.md "아직 구현하지 않은 것").

## 5. v2와 현재 명세의 차이

"명세"는 설계 문서와 NEW의 스키마, "NEW의 방식"은 CLAUDE.md와 공지 모듈이다. v2의 줄 번호는 `V2 classes/service/` 아래의 파일이다(다른 폴더는 경로를 적었다).

담당자

| 번호 | 항목 | 명세 | v2 |
|---|---|---|---|
| 1 | 저장 | `CLASS_STAFF`에 운영자와 강사를 각각 여러 명(ENT 276~286, SYS 191) | `class.operator_id`, `instructor_id` 한 명씩(V2 classes/repository/entity/CourseClass.java:36, 39) |
| 2 | 요청 필드 | `operatorIds[]`, `instructorIds[]`(API 652~653, 714~715). ③은 누락된 경우 빈 배열, ⑦은 필수 | `operatorId`, `instructorId` 단수. null이면 비운다(`ClassCreateRequest`, `ClassAssignRequest`) |
| 3 | 응답 필드 | ① ②는 `operators[]`, `instructors[]`{userId, name}(API 628), ⑦은 {userId, name, email}(API 719~720) | `operator`, `instructor` 객체 한 개씩(`ClassResponse`, `ClassAssigneesResponse`) |
| 4 | 검증 | 해당 역할이 없는 사용자, 비활성 사용자, 같은 배열 안의 중복(API 660, 723). 한 사용자를 운영자와 강사로 함께 지정할 수 있다(API 726) | 역할과 활성만 확인한다(V2 identity/service/UserDirectory.java:87-98) |
| 5 | 강사 미지정 경고 | 강사가 한 명도 없으면 `INSTRUCTOR_NOT_ASSIGNED`(API 691) | `instructorId == null`(ClassService.java:195) |
| 6 | ④의 담당자 필드 | 문면은 "③에서 `courseId`를 뺀 필드"라 `operatorIds`, `instructorIds`가 포함된다(API 671) | `ClassUpdateRequest`에 담당자 필드가 없다. 담당자는 ⑦로만 변경한다 |
| 7 | 지정 기록 | `assigned_at`, `assigned_by`(ENT 283~284) | 없다 |

접근 제어

| 번호 | 항목 | 명세 | v2 |
|---|---|---|---|
| 8 | 범위를 정하는 기준 | 권한은 모든 역할의 합집합이고 어느 역할에서 왔는지 따지지 않는다. 역할을 직접 확인하는 것은 전체 범위뿐이다(API 1540) | "그 권한을 부여한 역할"로 범위의 유형을 정한다. `all`, `asOperator`, `asInstructor`, `asLearner`가 `me().grants(역할, 권한)`이다(V2 security/Access.java:36-55) |
| 9 | 담당 판단 | `CLASS_STAFF`에 지정되어 있는지, 자리별로(API 1540, 1542) | `me.equals(operatorId)`, `me.equals(instructorId)`(Access.java:63-67) |
| 10 | 범위 밖의 응답 | 권한이 있으면 단건은 항상 404, 목록은 범위 안의 데이터만(API 1544) | 범위 유형의 역할이 없으면 403이다. `requireStaffScope`(Access.java:77-81), `outOfScope(false)`(:99-101), `asLearner`가 아니면 403(EnrollmentService.java:66-68, 99-101, ClassAccess.java:117-119), `scoped`의 403(ClassService.java:266-268) |
| 11 | 운영자의 ⑬ 내 수강 목록 | `enrollment:read`가 있으므로 빈 목록 | 403(`scripts/smoke.py` 437줄) |
| 12 | 학습자의 ⑯ 차수 수강 목록 | `enrollment:read`가 있으므로 404 | 403(smoke.py 444줄) |
| 13 | ③의 전체 범위 | 전체(SYS 254) | `!access.all("class:create")`이면 403(ClassService.java:101-103) |
| 14 | 404의 `details` | 찾으려던 대상의 ID. 없을 때와 범위 밖일 때 같은 값(API 97) | 없다(`ApiException.notFound()`) |
| 15 | 권한 선언 | `@RequirePermission({모듈}Permissions.X)`, 검증은 Service(NEW의 방식) | `@RequirePermission("class:read")` 문자열, `@Valid`는 Controller(V2 classes/rest/ClassController.java:72, 77) |

오류와 이름

| 번호 | 항목 | 명세 | v2 |
|---|---|---|---|
| 16 | 오류 코드 | `ENROLLMENT_APPLY_PERIOD_CLOSED`, `ENROLLMENT_ALREADY_APPLIED`, `ENROLLMENT_NOT_ENROLLED`, `COMMON_INVALID_STATE`, `COMMON_VALIDATION_FAILED`, `COMMON_NOT_FOUND`, `COMMON_FORBIDDEN`(API 76~97) | 접두어가 없다. `APPLY_PERIOD_CLOSED`, `ALREADY_APPLIED`, `NOT_ENROLLED`, `INVALID_STATE`, `VALIDATION_FAILED`, `NOT_FOUND`, `FORBIDDEN`(V2 common/ErrorCode.java) |
| 17 | 오류 응답 | `{code, message, details, errors[{field, value, code, reason}]}`(API 65~70). 메시지는 `Accept-Language`를 따른다 | `{code, message, errors[{field, reason}]}`. 사유 코드가 없고 문장을 코드에 직접 적는다 |
| 18 | 수료 여부 | `completed`(API 806, ENT 316) | 응답 `isCompleted`, 컬럼 `is_completed` |
| 19 | 시각 | `Instant`, 응답은 UTC(API 11) | `OffsetDateTime` |
| 20 | 시간대 | 요청의 `X-Time-Zone`, 없으면 `app.default-time-zone`(API 12) | `ZoneId.systemDefault()`(ClassService.java:298), 복제 일정은 KST 고정, 만료 배치는 `LocalDate.now()`(EnrollmentExpiryJob.java:28) |
| 21 | 매퍼와 엔티티의 이름 | `select~`, `insert~`, `update~`, `delete~`, `{이름}Entity`(NEW의 방식) | `findBy~`, `search`, `countSearch`, `updateRow`, `CourseClass` |

요청, 응답, 처리

| 번호 | 항목 | 명세 | v2 |
|---|---|---|---|
| 22 | 정렬 | 허용 필드만 적었다(API 625, 798, 829). 기본 정렬은 ⑬만 `appliedAt,desc` | 허용 필드마다 asc, desc를 모두 허용하고 `${p.orderBy}`로 치환한다. 기본은 ① `createdAt,desc`(ClassService.java:82), ⑬ `appliedAt,desc`(EnrollmentService.java:102), ⑯ `appliedAt,asc`(:128) |
| 23 | 추출의 형식 | `xlsx`(기본), `csv`(API 134) | csv만 지원하고 xlsx는 400이다(V2 common/CsvFiles.java:31-33). 가져오기도 csv만이다(:78-80) |
| 24 | 추출의 상한 | 초과하면 `COMMON_VALIDATION_FAILED`(API 141) | `MAX_EXPORT_ROWS = 50_000`(CsvFiles.java:21). 한 건 더 읽어 `CsvFiles.export`가 확인한다(:34-36). 필드는 `format`이다 |
| 25 | 가져오기 | 최대 10MB, 1,000행(API 151) | `MAX_IMPORT_ROWS = 1_000`(CsvFiles.java:22, 98-100). 열은 `title`, `sortOrder`, `durationSec`, `contentUrl`(LessonService.java:96) |
| 26 | ⑥의 경고 | `warnings[]`의 코드가 정의되지 않았다(API 701) | 신청, 대기 건이 남아 있으면 `PENDING_ENROLLMENTS_EXIST`(ClassService.java:209-212) |
| 27 | ④ OPEN에서 수정할 수 없는 필드의 변경 | 오류 코드가 적혀 있지 않다(API 673) | `VALIDATION_FAILED`, 필드 `status`(ClassService.java:151-157) |
| 28 | ④의 `minProgressRate` | ③과 같은 필드라 선택으로 읽힌다(API 650, 671). 한편 PUT은 수정 가능한 필드가 하나라도 누락되면 400이고(API 19) 컬럼은 NOT NULL이다(DDL 230) | `ClassUpdateRequest`에서 필수(`@NotNull`) |
| 29 | ③의 없는 `courseId` | 적혀 있지 않다 | 404(ClassService.java:104-107) |
| 30 | ⑫ 준비 상태의 차수 | "차수가 OPEN이 아니거나 신청 기간 밖"은 `ENROLLMENT_APPLY_PERIOD_CLOSED`(API 784). 학습자에게 비공개인 DRAFT 차수는 404(API 97) | 404(EnrollmentService.java:72, smoke.py 424줄) |
| 31 | 시스템 처리의 주체 | `SYSTEM` 주체로 명시해 실행하고 `actor`를 남긴다(API 1761) | 권한 선언이 없는 Service와 Job. 주체와 `actor`가 없다 |
| 32 | 알림, 캐시, 감사 로그 | 알림(API 821, 845), 캐시 무효화(API 684), 감사 로그(API 144) | 구현하지 않았다(EnrollmentService.java:256) |
| 33 | 가져오기 `commit`의 오류 | `400 COMMON_VALIDATION_FAILED`(API 162) | 행마다 필드 `rows[n].{필드}`의 오류를 모아 반환한다(LessonService.java:143-147) |
| 34 | UC-M08의 건수 | "담당 차수와 과제 제출 수, 미채점 서술형 수"(UC 666) | 없다. API 정의서의 `ClassResponse`(API 628)에도 없다(설계 문서 사이의 불일치) |
| 35 | 수강 현황 값의 조회 | - | 수강 건마다 조건 SQL을 실행한다(EnrollmentService.java:274). 목록이면 건수만큼 반복된다 |

같은 것(확인한 것): `class`, `lesson`, `enrollment`, `progress` 권한의 역할별 부여는 v2의 `PermissionCatalog`(V2 identity/service/PermissionCatalog.java:60-97)와 API 1592~1598이 같다. 수강 신청과 취소의 잠금, 대기 순번의 부여와 승급 순서(`waiting_no, applied_at, id`)는 API 1777, UC 386과 같다.

## 6. 접근 제어 정리

실행 순서는 권한 확인, 요청 객체 검증, 데이터 접근 확인, 업무 규칙 검증이다(CLAUDE.md "검증").

판단의 재료

| 이름 | 판단 | 근거 |
|---|---|---|
| 전체 | 현재 사용자가 `COURSE_MANAGER` 역할을 보유한다(`UserContextUtil.getCurrentUser().hasRole(Roles.COURSE_MANAGER)`) | API 1540, 1548 |
| 담당(운영자) | `CLASS_STAFF`에 `(classId, currentUserId, 'OPERATOR')`가 있다 | API 1542, 1548, 1597 |
| 담당(강사) | `CLASS_STAFF`에 `(classId, currentUserId, 'INSTRUCTOR')`가 있다 | API 1542, 1548, 1598 |
| 본인(차수) | 차수가 준비 상태가 아니다(`STATUS <> 'DRAFT'`) | API 1548, 631, 639 |
| 본인(수강 건) | `ENROLLMENT.USER_ID = currentUserId` | API 1540, 1556 |

API별 정리. "데이터 접근 판단"의 자리 구분과 전체 범위의 포함은 명세의 접근 범위(SYS 252~272, 328)에 6.2와 6.4를 적용한 제안이며, 10절의 1~4번이 결정되어야 확정된다.

| API | 권한 확인 | 데이터 접근 판단 | 범위 밖의 응답 |
|---|---|---|---|
| ① 차수 목록 | `class:read` | 목록이다. 조회 조건을 현재 사용자의 범위로 한정한다(아래) | 오류가 없다. 범위 밖의 차수는 결과에 없다 |
| ② 차수 상세 | `class:read` | 전체, 담당(운영자 또는 강사), 준비 상태가 아닌 차수 | 404(`classId`). 차수가 없을 때와 같다 |
| ③ 차수 개설 | `class:create` | 전체 | 대상이 없어 404를 쓸 수 없다. 403(10절 4번) |
| ④ ⑤ ⑥ 수정, 오픈, 마감 | `class:update`, `class:open`, `class:close` | 전체, 담당(운영자) | 404(`classId`) |
| ⑦ 담당자 지정 | `class:assign` | 전체 | 404(`classId`) |
| ⑧ 차시 목록 | `lesson:read` | ②와 같다. `contentUrl`은 전체, 담당, 그 차수의 `ENROLLED`, `COMPLETED` 수강생에게만 반환한다 | 404(`classId`) |
| ⑨ ⑩ ⑪ ㉑ 차시 등록, 수정, 삭제, 가져오기 | `lesson:create`, `lesson:update`, `lesson:delete`, `lesson:import` | 차수 기준으로 ④와 같다. ⑩ ⑪은 차시가 경로의 차수에 속하는지도 확인한다 | 404(`classId`). 차시가 없거나 다른 차수의 차시이면 404(`lessonId`) |
| ⑫ 수강 신청 | `enrollment:create` | 신청할 차수를 조회할 수 있는가(②와 같다. 10절 5번) | 404(`classId`) |
| ⑬ 내 수강 목록 | `enrollment:read` | 목록이다. `E.USER_ID = #{currentUserId}`로 한정한다 | 오류가 없다. 수강 건이 없는 사용자는 빈 목록이다 |
| ⑭ 수강 상세 | `enrollment:read` | 본인의 수강 건 | 404(`enrollmentId`) |
| ⑮ 신청, 대기 취소 | `enrollment:delete` | 본인의 수강 건 | 404(`enrollmentId`) |
| ⑯ 차수 수강 목록 | `enrollment:read` | 차수 기준으로 전체, 담당(운영자 또는 강사). 범위 안이면 그 차수의 수강 건 전체가 대상이다 | 404(`classId`). 학습자도 권한은 있으므로 404이다 |
| ⑰ ⑱ ⑲ 승인, 반려, 강제 취소 | `enrollment:approve`, `enrollment:reject`, `enrollment:cancel` | 수강 건의 소속 차수 기준으로 전체, 담당(운영자)(API 1556 ②) | 404(`enrollmentId`). 수강 건이 없을 때와 같다 |
| ⑳ 차수 목록 추출 | `class:export` | 목록이다. 전체이면 조건이 없고, 아니면 담당자로 지정된 차수만 | 오류가 없다. 범위 안의 차수만 파일에 담는다 |
| ㉚ 신청, 수강 현황 추출 | `enrollment:export` | ⑯과 같다 | 404(`classId`) |
| 7.1, 7.2, 7.4 | 사용자 권한을 확인하지 않는다(API 1761) | - | - |

권한이 없으면 어느 API든 403(`COMMON_FORBIDDEN`, `details.permission`)이다. 기본 역할 하나만 가진 사용자를 기준으로 하면(API 1592~1598) 권한이 없어 403인 API는 다음과 같다. 학습자는 ③~⑦, ⑨~⑪, ⑰~㉑, ㉚이다(⑯은 `enrollment:read`가 있으므로 403이 아니라 404이다). 과정 총괄 관리자는 ④ ⑤ ⑥, ⑨~⑫, ⑮, ⑰~⑲, ㉑이다. 운영자는 ③, ⑦, ⑫, ⑮이다. 강사는 ③~⑦, ⑨~⑫, ⑮, ⑰~㉑, ㉚이다.

목록의 조회 조건을 현재 사용자의 범위로 한정하는 방법(제안. 공지의 `NoticeService.createQueryCriteria`와 NEWX notice/NoticeMapper.xml:80-82가 선례이다)

- ① 차수 목록: 전체 범위이면 조건을 넣지 않는다. 아니면 조건 객체에 현재 사용자의 ID를 넣고 SQL이 합집합을 표현한다.

```
<if test="visibleUserId != null">
    AND (C.STATUS IN ('OPEN', 'CLOSED')
         OR C.ID IN (SELECT S.CLASS_ID FROM CLASS_STAFF S WHERE S.USER_ID = #{visibleUserId}))
</if>
```

- ①의 `mine=true`와 ⑳(전체 범위가 아닐 때): 담당자로 지정된 차수만 조회한다. `mine=true`는 전체 범위의 사용자에게도 적용한다(API 621. v2도 같다. smoke.py 389줄).

```
<if test="staffUserId != null">
    AND C.ID IN (SELECT S.CLASS_ID FROM CLASS_STAFF S WHERE S.USER_ID = #{staffUserId})
</if>
```

- ①의 `status=DRAFT`를 학습자가 지정하면 위의 합집합 조건과 `C.STATUS = 'DRAFT'`가 함께 걸려 담당 차수가 아닌 한 결과가 없다(API 631의 "빈 목록").
- ⑬: `E.USER_ID = #{userId}`. ⑯ ㉚: 차수의 범위를 본문에서 확인한 뒤 `E.CLASS_ID = #{classId}`.

v2와 달라지는 동작(제안대로 구현할 때)

- 학습자 역할이 없는 운영자나 강사도 `class:read`가 있으면 담당하지 않는 OPEN, CLOSED 차수를 ① ② ⑧에서 조회한다. v2는 "권한을 부여한 역할"이 `LEARNER`가 아니면 조회되지 않았다(V2X classes/CourseClassMapper.xml:102-110). 준비 상태의 차수는 지금처럼 담당자와 전체 범위에게만 조회된다(smoke.py 387줄의 경우는 그대로 404이다).
- 운영자의 ⑬은 403이 아니라 빈 목록, 학습자의 ⑯은 403이 아니라 404이다(5절 11, 12번).

다른 모듈이 묻는 판단 메서드의 권한: `ClassService.isOperator`는 `class:read`를 요구한다(NEW classes/service/ClassService.java:34). `NOTICE_MANAGER`, `SURVEY_MANAGER`만 가진 사용자는 `class:read`가 없으므로(API 1599~1600) 묻는 쪽이 전체 범위를 먼저 확인해 차수에 묻지 않아야 한다. 공지는 이미 그렇게 한다(NEW notice/service/NoticeAccessChecker.java:49-57).

## 7. 다른 모듈과의 관계

### 7.1 (a) 이 범위가 다른 모듈에 묻거나 시키는 것

v2의 classes가 import하는 다른 모듈의 타입은 `course`의 `CourseCurriculumReader`, `Course`, `CourseLesson`, `CourseStatus`와 `identity`의 `UserDirectory`, `UserDirectory.UserRef`, `User`뿐이다. learning과 survey는 import하지 않고 확장점으로 받는다.

| 번호 | 대상 | 무엇을 | 왜 | v2 위치 | 종류 |
|---|---|---|---|---|---|
| 1 | course | 과정 한 건(있는지, `status`, `versionNo`, `defaultMinProgressRate`) | ③의 사전 확인과 `COURSE_VERSION`, `MIN_PROGRESS_RATE`의 값 | ClassService.java:104-110, 117, 124-125 → `CourseCurriculumReader.course`(V2 course/service/CourseCurriculumReader.java:42-44) | 읽기 |
| 2 | course | 표준 차시 목록(제목, 정렬 순서, 재생 시간, 콘텐츠 경로) | ③의 차시 복제 | ClassService.java:304-316 → `CourseCurriculumReader.lessons`(:46-48) | 읽기 |
| 3 | identity | 이 사용자를 운영자(강사)로 지정할 수 있는가(활성이고 해당 역할을 보유) | ③ ⑦의 검증 | ClassService.java:112-113, 219-220 → `UserDirectory.requireAssignable`(V2 identity/service/UserDirectory.java:87-98) | 판단 |
| 4 | identity | 사용자의 이름, 이메일 | 응답의 `operators[]`, `instructors[]`, `userName`, `email` | ClassService.java:338, 224-225, EnrollmentService.java:265 → `UserDirectory.byIds`, `ref` | 표시 |
| 5 | learning | 과제, 시험, 시험 문항을 차수로 복제하고 건수를 반환 | ③ | ClassService.java:137-139 → `LearningCurriculumCopier.copyFromCourse`(V2 learning/service/LearningCurriculumCopier.java:33) | 시키기 |
| 6 | survey | 설문, 설문 문항을 차수로 복제하고 건수를 반환 | ③ | ClassService.java:137-139 → `SurveyCurriculumCopier.copyFromCourse`(V2 survey/service/SurveyCurriculumCopier.java:28) | 시키기 |
| 7 | learning | 이 차시에 진도 기록이 있는가 | ⑩ ⑪의 규칙 | LessonService.java:160-162 → `LearningLessonProgressProbe.hasProgress`(V2 learning/service/LearningLessonProgressProbe.java:15) | 판단 |
| 8 | learning | 완료 차시 수, 필수 과제의 제출 수와 총수, 필수 시험의 합격 수와 총수 | 수료 판정(과제, 시험)과 수강 응답의 현황 | CompletionService.java:41-43, 56-60 → `LessonCompletionCondition`, `AssignmentCompletionCondition`, `ExamCompletionCondition` | 판단, 표시 |
| 9 | survey | 필수 설문의 응답 수와 총수 | 수료 판정(설문)과 수강 응답의 현황 | CompletionService.java:41-43, 56-60 → `SurveyCompletionCondition` | 판단, 표시 |

NEW에서 필요한 것(제안)

- 1, 2번: course의 Service로 읽는다. 과정 총괄 관리자는 `course:read`가 있다(API 1596). 같은 폴더의 과정 도시에(`dossier-course.md` 7.2절)도 차수 개설이 과정과 표준 차시를 읽는 것으로 적었다.
- 3번: identity의 Service에 판단을 묻는다. 과정 총괄 관리자는 `user:read`가 없으므로(API 1596) 그 판단 메서드가 요구할 권한을 정해야 한다(10절 33번). NEW의 identity에는 엔티티만 있고 Service와 매퍼가 없다.
- 4번: 표시용 값이므로 조회 SQL에서 `USERS`를 조인한다(CLAUDE.md "보조 클래스").
- 5, 6번: 7.3절과 8.6절.
- 7번: 차시 진도(`LESSON_PROGRESS`)를 이 모듈에 두면 자기 매퍼로 확인한다(8.6절).
- 8, 9번의 현황 값(`completedLessons`부터 `surveyTotal`까지)은 표시용이므로 수강 조회 SQL의 서브쿼리로 읽을 수 있다. 수료 판정은 판단이므로 그 모듈의 Service에 물어야 한다.

### 7.2 (b) 다른 모듈이 이 범위에 묻거나 시키는 것

V2 전체를 검색했다. `classes` 패키지 밖에서 `com.example.lms.classes`를 import하는 파일은 16개이다. learning 12개(`AssignmentCompletionCondition`, `AssignmentService`, `ExamAttemptService`, `ExamCompletionCondition`, `ExamGrader`, `ExamService`, `LearningAccess`, `LearningCurriculumCopier`, `LearningLessonProgressProbe`, `LessonCompletionCondition`, `LessonProgressService`, `SubmissionService`), survey 3개(`SurveyCompletionCondition`, `SurveyCurriculumCopier`, `SurveyService`), notice 1개(`NoticeService`)이다. import하는 타입은 `Enrollment`(10곳), `ClassAccess`(9), `CompletionService`(4), `CompletionCondition`(4), `ClassAccess.ClassView`(3), `CourseClass`(3), `CurriculumCopier`(2), `LessonProgressProbe`(1), `Lesson`(1), `EnrollmentStatus`(1)이다. course, development, identity는 import하지 않는다.

| 묻는 쪽(v2 위치) | 무엇을 왜 | v2가 부르는 것 |
|---|---|---|
| learning `AssignmentService`(:47), `ExamService`(:65), `LearningAccess`(:34, 42) | 과제, 시험의 등록, 수정, 삭제와 채점에서 그 차수를 담당하는가 | `classAccess.staff(classId, permission)` |
| learning `LessonProgressService`(:133) | 진도 추출에서 그 차수를 담당하는가 | `classAccess.staff(classId, "progress:export")` |
| learning `AssignmentService`(:40), `ExamService`(:58), survey `SurveyService`(:75, 86) | 과제, 시험, 설문의 조회에서 담당, 전체이거나 그 차수를 학습 중(`ENROLLED`, `COMPLETED`)인가. 학습자이면 그 수강 건(내 제출, 내 응시의 기준) | `classAccess.enrolled(classId, permission)` → `ClassView` |
| learning `SubmissionService`(:69, 100), `ExamAttemptService`(:76), `LessonProgressService`(:71), survey `SurveyService`(:93) | 제출, 응시, 진도 저장, 설문 응답에서 요청의 `enrollmentId`가 본인의 수강 건이고 `ENROLLED`인가. 아니면 404, `NOT_ENROLLED` | `classAccess.myActiveEnrollment(enrollmentId, permission)` |
| learning `ExamAttemptService`(:113, 286), `LessonProgressService`(:57) | 응시, 진도의 조회에서 본인의 수강 건인가 | `classAccess.myEnrollment(enrollmentId, permission)` |
| learning `SubmissionService`(:137, 224), `ExamAttemptService`(:171) | 제출물, 응시의 수강 건(소유자, 소속 차수)을 읽는다 | `classAccess.getEnrollment(enrollmentId)`(범위 검사 없음) |
| learning `SubmissionService`(:228), `ExamAttemptService`(:173) | 그 수강 건의 차수를 담당하는가 | `classAccess.isStaff(classAccess.get(classId), permission)` |
| learning `ExamService`(:208) | 응시할 수 있는지 표시하려고 수강 건이 `ENROLLED`인지 확인한다 | `EnrollmentStatus.ENROLLED` |
| learning `LessonProgressService`(:60, 72, 120), `LessonCompletionCondition`(:28) | 차수의 차시 목록, 차시 한 건, 차시 수 | `classAccess.lessons`, `lesson`, `lessonCount` |
| learning `LessonProgressService`(:121-123) | 진도율을 수강 건에 저장한다 | `classAccess.saveEnrollment(enrollment)` |
| learning `LessonProgressService`(:124), `SubmissionService`(:83, 129, 189), `ExamGrader`(:107), survey `SurveyService`(:133) | 수료 조건을 다시 확인하게 한다(7.1) | `completionService.recheck(enrollmentId)` |
| survey `SurveyService`(:140, 222) | 설문의 등록, 수정, 삭제, 집계에서 그 차수를 담당하는가 | `classAccess.staff(classId, permission)` |
| notice `NoticeService`(:269-270) | 그 차수의 운영자인가 | `classAccess.get(classId)`를 읽어 `getOperatorId()`와 비교한다 |
| course(`V2X course/CourseMapper.xml:75, 87`) | 과정의 차수 수(`classCount`) | `class` 테이블을 SQL로 직접 센다(import 없음) |

SQL 수준에서 다른 모듈의 매퍼 XML이 이 범위의 테이블을 직접 읽는 곳: `V2X learning/SubmissionMapper.xml:88`, `learning/ExamAttemptMapper.xml:82`, `learning/ExamAnswerMapper.xml:85`(`JOIN enrollment`), `learning/LessonProgressMapper.xml:89-91`(진도 추출이 `enrollment`와 `lesson`을 조인한다), `notice/NoticeMapper.xml:76, 85, 115`(`class`, `enrollment`). NEW의 공지도 `CLASS`, `CLASS_STAFF`, `ENROLLMENT`를 SQL로 직접 읽는다(NEWX notice/NoticeMapper.xml:80-82, NEWX notice/PublishedNoticeMapper.xml의 `publishedWhere`). 표시와 목록의 범위 한정에 쓰는 것이다.

NEW에서 이 범위가 제공해야 하는 것(제안. 이름은 8.2절)

- 담당 판단: 운영자(`isOperator`, 이미 있다), 강사(`isInstructor`. 채점은 강사로 지정된 차수에만 허용한다. API 1542), 운영자 또는 강사(`isStaff`).
- 수강 판단: 그 차수를 학습 중인가, 그 수강 건이 그 사용자의 것인가, 그 수강 건이 `ENROLLED`인가. 수강 건의 소속 차수와 학습 중인 수강 건의 ID처럼 값이 필요한 것도 있다(10절 32번).
- 차시: 목록, 한 건(길이, 소속 차수), 개수. 차시 진도를 이 모듈에 두면 필요 없다.
- 진도율 저장, 수료 판정의 실행(8.6절).
- notice의 운영자 판단은 `ClassService.isOperator`로 이미 구현되어 있다.

### 7.3 (c) 순환 의존과 v2의 확장점

순환이 생기는 쌍은 classes와 learning, classes와 survey이다. classes와 course, classes와 identity는 한 방향이다(course의 `classCount`는 SQL이라 Service의 순환이 아니다).

- learning, survey → classes: 접근 판단, 수강 건과 차시의 조회, 진도율 저장, 수료 재검사(7.2절).
- classes → learning, survey: 차수 개설의 복제, 차시의 진도 기록 확인, 수료 조건과 수강 현황(7.1절 5~9번).

v2는 classes에 인터페이스를 두고 learning과 survey가 구현하게 해서 컴파일 의존을 learning, survey → classes 한 방향으로 두었다. classes는 구현을 `List<...>`로 주입받는다.

| 확장점 | 정의 | 구현 | 쓰는 곳 | 뒤집은 의존 |
|---|---|---|---|---|
| `CurriculumCopier` | `Map<String, Integer> copyFromCourse(CourseClass courseClass)`(V2 classes/service/CurriculumCopier.java:11-19) | `LearningCurriculumCopier`(과제, 시험, 시험 문항), `SurveyCurriculumCopier`(설문, 설문 문항) | `ClassService.create`가 차수를 저장하고 차시를 복제한 뒤 호출해 반환된 건수를 `copied`에 합친다(ClassService.java:133-139). 같은 트랜잭션이다 | 차수 개설이 과제, 시험, 설문의 저장을 시키는 방향(classes → learning, survey) |
| `CompletionCondition` | `Kind kind()`(`LESSON`, `ASSIGNMENT`, `EXAM`, `SURVEY`), `Progress progress(Enrollment enrollment)`, `Progress`는 `done`, `total`과 `satisfied()`(V2 classes/service/CompletionCondition.java:11-43) | `LessonCompletionCondition`, `AssignmentCompletionCondition`, `ExamCompletionCondition`, `SurveyCompletionCondition` | `CompletionService.recheck`(판정), `CompletionService.stats`(현황), `EnrollmentService.toResponse`(EnrollmentService.java:274) | 수료 판정과 수강 응답이 제출, 응시, 설문 응답의 집계를 읽는 방향 |
| `LessonProgressProbe` | `boolean hasProgress(UUID lessonId)`(V2 classes/service/LessonProgressProbe.java:9-12) | `LearningLessonProgressProbe`(`lesson_progress`의 건수) | `LessonService.update`, `delete`(LessonService.java:74, 90, 160-162) | 차시의 수정, 삭제가 차시 진도를 읽는 방향 |

확장점이 아닌 두 클래스도 같은 목적에 쓰인다.

- `ClassAccess`(V2 classes/service/ClassAccess.java:28-151, `@Component`): 다른 모듈이 classes의 매퍼를 직접 쓰지 않고 차수와 수강 건을 읽는 창구이다(:23-27의 주석). 범위를 검사하는 메서드(`staff`, `readable`, `enrolled`, `myEnrollment`, `myActiveEnrollment`)와 검사하지 않는 읽기, 쓰기(`get`, `getEnrollment`, `myLearning`, `lessons`, `lesson`, `lessonCount`, `saveEnrollment`)가 함께 있다. 권한 선언이 없다. 진입점 Service가 아니라서 v2의 "권한 선언 누락 방지"의 대상이 아니다.
- `CompletionService`(V2 classes/service/CompletionService.java:26-68): learning과 survey가 부르는 시스템 처리이다. 수강 건의 상태를 변경하므로 classes에 있고, 조건은 `CompletionCondition`으로 받는다. 권한 선언이 없다.

NEW의 규칙을 적용하면 다음이 걸린다. Service가 주입받는 것은 자기 모듈의 매퍼, 다른 모듈의 Service, 자기 모듈의 `{Entity}AccessChecker`뿐이므로 인터페이스 목록의 주입은 규칙에 없다. `ClassAccess`의 범위 검사 없는 읽기와 쓰기는 "별도의 내부 전용 API나 검사 면제 경로를 두지 않는다"(API 119)와 어긋난다. `CompletionService`처럼 권한 선언이 없는 공개 메서드는 "Service의 모든 공개 메서드에 `@RequirePermission`"과 어긋난다. 선택지는 8.6절에 적었다.

## 8. 목표 구조 제안

이 절은 전부 제안이다. NEW에 이미 있는 것은 `ClassPermissions.READ`, `ClassMapper.existsStaff`, `ClassStaffRole`, `ClassService.isOperator`(NEW classes/service/ClassService.java:34-38), `mapper/classes/ClassMapper.xml`, `ClassServiceTest`, `ClassMapperTest`이다. 공지(`NoticeAccessChecker`)가 `isOperator`를 쓰므로 시그니처와 동작을 유지한다.

### 8.1 패키지와 클래스

```
com.example.lms.classes
├─ common
│   ├─ ClassPermissions        READ(있음), CREATE, UPDATE, EXPORT, ASSIGN, OPEN, CLOSE
│   ├─ LessonPermissions       READ, CREATE, UPDATE, DELETE, IMPORT
│   ├─ EnrollmentPermissions   READ, CREATE, DELETE, EXPORT, APPROVE, REJECT, CANCEL
│   ├─ EnrollmentErrorCode     ENROLLMENT_APPLY_PERIOD_CLOSED, ENROLLMENT_ALREADY_APPLIED, ENROLLMENT_NOT_ENROLLED
│   ├─ ClassExceptions         notFound(classId), invalidState(classId), createForbidden(), 본문 검증의 예외
│   ├─ LessonExceptions        notFound(lessonId), invalidState(lessonId), 본문 검증의 예외
│   └─ EnrollmentExceptions    notFound(enrollmentId), invalidState(enrollmentId), applyPeriodClosed(classId), alreadyApplied(classId)
├─ rest
│   ├─ ClassController         /classes 아래의 경로(①~⑫, ⑯, ⑳, ㉑, ㉚)
│   └─ EnrollmentController    /enrollments 아래의 경로(⑬ ⑭ ⑮ ⑰ ⑱ ⑲)
├─ service
│   ├─ ClassService            ①~⑦, ⑳과 다른 모듈이 묻는 담당 판단
│   ├─ LessonService           ⑧~⑪, ㉑
│   ├─ EnrollmentService       ⑫~⑲, ㉚과 다른 모듈이 묻는 수강 판단
│   ├─ ClassAccessChecker      차수의 접근 판단
│   ├─ EnrollmentAccessChecker 수강 건의 접근 판단
│   └─ dto                     요청, 응답 DTO, 정렬 enum
└─ repository
    ├─ ClassMapper, LessonMapper, EnrollmentMapper
    └─ dto                     ClassEntity, ClassStaffEntity, LessonEntity, EnrollmentEntity,
                               ClassStatus, ClassStaffRole(있음), EnrollmentStatus, CanceledBy, ApplyStatus,
                               ClassQueryCriteria, EnrollmentQueryCriteria
```

- 권한의 값은 API 1569~1571 그대로이다(`"class:create"`, `"lesson:import"`, `"enrollment:cancel"` 등). 권한 상수 클래스를 리소스마다 두는 것은 오케스트레이션 메모의 잠정 방향이다(확정 전).
- 오류 코드의 접두어는 명세에 `ENROLLMENT_`만 있다(API 67). 차수와 차시의 업무 오류는 모두 `COMMON_INVALID_STATE`, `COMMON_VALIDATION_FAILED`, `COMMON_NOT_FOUND`이므로 `ClassErrorCode`, `LessonErrorCode`는 두지 않는다. 본문 검증의 사유 코드를 새로 두기로 하면 달라진다(10절 11번).
- 메시지 파일 `messages/enrollment.properties`, `messages/enrollment_en.properties`를 추가하고 `application.yml`의 `spring.messages.basename`에 넣는다(NEW `src\main\resources\application.yml` 6줄. 지금은 `messages/common,messages/notice`이다). `ErrorCodeTest`가 모든 오류 코드의 한국어, 영어 메시지와 `{이름}`의 일치를 확인한다(NEW `src\test\java\com\example\lms\common\error\ErrorCodeTest.java`:17-42). 세 코드는 `details`가 없다(API 82~84).
- API 문서의 태그는 `OpenApiConfig`에 상수와 설명을 추가한다(NEW common/web/OpenApiConfig.java:35-63에 공지의 두 태그만 있다). 태그를 추가하면 공지의 `NoticeApiDocsTest`가 실패한다. 태그가 정확히 "게시된 공지", "공지 관리" 둘인지 확인하기 때문이다(NEW `src\test\java\com\example\lms\notice\rest\NoticeApiDocsTest.java`:111의 `containsInAnyOrder`). 여러 모듈이 함께 수정하는 파일이므로 누가 수정할지 정해야 한다(공통).
- 수료 판정과 수강 기간 만료의 위치는 8.6절의 선택지에 따라 달라진다.

### 8.2 Service의 공개 메서드

모든 공개 메서드에 `@RequirePermission`을 붙이고, 요청 객체에는 `@Valid`, ID 파라미터에는 `@NotNull`을 붙인다. 조회는 `@Transactional(readOnly = true)`이다.

`ClassService`(주입: `ClassMapper`, `ClassAccessChecker`, 다른 모듈의 Service)

| 메서드 | API | 권한 | 반환 |
|---|---|---|---|
| `search(ClassSearchRequest request)` | ① | `ClassPermissions.READ` | `PageResponse<ClassResponse>` |
| `get(UUID classId)` | ② | `READ` | `ClassResponse` |
| `create(ClassCreateRequest request)` | ③ | `CREATE` | `ClassResponse`와 `copied` |
| `update(UUID classId, ClassUpdateRequest request)` | ④ | `UPDATE` | `ClassResponse` |
| `open(UUID classId)` | ⑤ | `OPEN` | `classId`, `status`, `warnings[]` |
| `close(UUID classId)` | ⑥ | `CLOSE` | `classId`, `status`, `warnings[]` |
| `assign(UUID classId, ClassAssignRequest request)` | ⑦ | `ASSIGN` | `classId`, `operators[]`, `instructors[]` |
| `export(ClassExportRequest request)` | ⑳ | `EXPORT` | 파일 |
| `isOperator(UUID classId, UUID userId)` | 판단 | `READ` | `boolean`(있음) |
| `isInstructor(UUID classId, UUID userId)` | 판단 | `READ` | `boolean` |
| `isStaff(UUID classId, UUID userId)` | 판단 | `READ` | `boolean`(운영자 또는 강사) |

`LessonService`(주입: `LessonMapper`, `ClassMapper`, `ClassAccessChecker`)

| 메서드 | API | 권한 | 반환 |
|---|---|---|---|
| `search(UUID classId)` | ⑧ | `LessonPermissions.READ` | `List<LessonResponse>`(페이지 없음, `sortOrder` 오름차순) |
| `create(UUID classId, LessonCreateRequest request)` | ⑨ | `CREATE` | `lessonId` |
| `update(UUID classId, UUID lessonId, LessonUpdateRequest request)` | ⑩ | `UPDATE` | `LessonResponse` |
| `delete(UUID classId, UUID lessonId)` | ⑪ | `DELETE` | 없음 |
| 가져오기(`import`는 자바의 예약어라 이름을 정해야 한다. 10절 34번) | ㉑ | `IMPORT` | 가져오기 결과 |

`EnrollmentService`(주입: `EnrollmentMapper`, `ClassMapper`, `ClassAccessChecker`, `EnrollmentAccessChecker`)

| 메서드 | API | 권한 | 반환 |
|---|---|---|---|
| `apply(UUID classId)` | ⑫ | `EnrollmentPermissions.CREATE` | `enrollmentId`, `status`, `waitingNo` |
| `search(EnrollmentSearchRequest request)` | ⑬ | `READ` | `PageResponse<EnrollmentResponse>`(현재 사용자의 수강 건) |
| `get(UUID enrollmentId)` | ⑭ | `READ` | `EnrollmentResponse` |
| `cancel(UUID enrollmentId)` | ⑮ | `DELETE` | 없음 |
| `searchByClass(UUID classId, ClassEnrollmentSearchRequest request)` | ⑯ | `READ` | `PageResponse<EnrollmentResponse>` |
| `approve(UUID enrollmentId)` | ⑰ | `APPROVE` | `enrollmentId`, `status` |
| `reject(UUID enrollmentId, EnrollmentRejectRequest request)` | ⑱ | `REJECT` | `enrollmentId`, `status` |
| `forceCancel(UUID enrollmentId, EnrollmentForceCancelRequest request)` | ⑲ | `CANCEL` | `enrollmentId`, `status` |
| `exportByClass(UUID classId, ClassEnrollmentExportRequest request)` | ㉚ | `EXPORT` | 파일 |
| 다른 모듈이 묻는 수강 판단(10절 32번) | 판단 | `READ` | `boolean` 등 |

- 수강의 Service를 하나로 둔 이유: 본인 취소(⑮), 반려(⑱), 강제 취소(⑲)가 정원 해제와 대기자 승급을 함께 쓴다. 같은 클래스의 private 메서드로 두려면 한 Service여야 한다. 본인용과 담당용으로 나누면 이 로직을 둘 곳이 없다(보조 클래스는 static이라 매퍼를 쓸 수 없다).
- 취소, 반려, 강제 취소의 공개 메서드는 공지의 수정, 게시, 보관처럼 흐름을 드러낸다(조회 및 접근 제어, 차수 잠금, 상태 확인, 저장, 정원 해제와 승급). v2처럼 `Consumer`를 넘기는 private `cancel`로 감싸지 않고, 정원 해제와 승급만 private 메서드로 뺀다.
- ⑤ ⑥ ⑦ ⑨ ⑫ ⑰ ⑱ ⑲의 응답은 `{Entity}Response`가 아니다. API 17은 "응답 DTO는 엔티티당 `{Entity}Response` 하나"라고 하지만 이 API들의 응답 필드는 `ClassResponse`, `EnrollmentResponse`와 다르게 적혀 있고 DTO의 이름은 없다. v2의 이름은 `ClassStatusResponse`, `ClassAssigneesResponse`, `LessonCreatedResponse`, `EnrollmentApplyResponse`, `EnrollmentStatusResponse`이다(10절 13번).
- 응답 변환은 각 Service의 private static `toResponse`가 setter로 채운다. `applyStatus`는 조회 SQL의 `CASE`로 한 번만 정의해 SELECT의 컬럼과 `applyStatus` 필터가 같은 조각(`<sql>`)을 쓰게 하면, v2처럼 같은 규칙을 자바와 SQL에 두 번 적지 않는다.

### 8.3 Controller

CLAUDE.md의 규칙은 "Controller는 경로를 따른다"이다. 그대로 적용하면 `/classes` 아래의 차시(⑧~⑪, ㉑)와 수강(⑫, ⑯, ㉚)이 모두 `ClassController`에 들어가고, 한 Controller가 세 Service를 부른다. 이때 "Controller와 Service의 메서드 이름은 같게 한다"를 지킬 수 없다(`search`가 셋이다). v2는 `ClassController`에 모으고 이름에 대상을 붙였다(`lessons`, `createLesson`, `updateLesson`, `deleteLesson`, `importLessons`, `apply`, `enrollments`, `exportEnrollments`. V2 classes/rest/ClassController.java:97-137). 선택지는 10절 34번에 적었다.

요청 객체: ①은 `@ParameterObject ClassSearchRequest`, 본문이 있는 것은 `@RequestBody`(`@Valid`는 붙이지 않는다), ㉑은 multipart라 `file`과 `mode`를 담은 요청 객체 하나로 받는다. 응답 코드는 ③ ⑨ ⑫가 201, ⑪ ⑮가 204이다(API 595, 601, 603, 604, 607의 표와 API 21).

### 8.4 접근 판단

`ClassAccessChecker`(`@Component`, 주입: `ClassMapper`). 담당 여부는 자기 모듈의 매퍼(`existsStaff`)로 확인한다. `ClassService.isOperator`를 부르면 두 빈이 서로를 주입하게 된다.

| 메서드 | 판단 | 쓰는 곳 |
|---|---|---|
| `isCourseManager()` | `UserContextUtil.getCurrentUser().hasRole(Roles.COURSE_MANAGER)` | 목록의 조건 한정, 아래 메서드 |
| `canRead(ClassEntity courseClass)` | 전체, 운영자 또는 강사, 준비 상태가 아닌 차수 | ② ⑧ ⑫ |
| `canManage(ClassEntity courseClass)` | 전체, 운영자 또는 강사 | ⑯ ㉚, ⑧의 `contentUrl` |
| `canWrite(ClassEntity courseClass)` | 전체, 운영자 | ④ ⑤ ⑥ ⑨ ⑩ ⑪ ㉑ |
| `canAssign(ClassEntity courseClass)` | 전체 | ⑦ |
| `canCreate()` | 전체 | ③ |

`EnrollmentAccessChecker`(`@Component`, 주입: `ClassMapper`)

| 메서드 | 판단 | 쓰는 곳 |
|---|---|---|
| `canRead(EnrollmentEntity enrollment)` | 본인의 수강 건 | ⑭ |
| `canWrite(EnrollmentEntity enrollment)` | 본인의 수강 건 | ⑮ |
| `canManage(EnrollmentEntity enrollment)` | 전체, 그 수강 건의 차수의 운영자 | ⑰ ⑱ ⑲ |

메서드의 이름(`canManage`)과 자리의 구분은 제안이다. 본문의 모양은 공지와 같다(`if (!classAccessChecker.canWrite(courseClass)) throw ClassExceptions.notFound(classId)`).

### 8.5 매퍼

`ClassMapper`

| 메서드 | SQL |
|---|---|
| `insert(ClassEntity courseClass)` | `INSERT INTO CLASS` |
| `update(courseClass, expectedStatus)` | 내용, 상태, 수정 일시를 저장한다. `WHERE ID = ? AND STATUS = #{expectedStatus}`. `ENROLLED_COUNT`, `COURSE_ID`, `COURSE_VERSION`, `CREATED_BY`는 저장하지 않는다 |
| `updateEnrolledCount(classId, enrolledCount)` | `ENROLLED_COUNT`만 변경한다 |
| `selectById(classId, currentUserId)` | 차수와 표시용 값(차시 수, 대기 인원, 현재 사용자의 가장 최근 신청 상태, `applyStatus`) |
| `selectByIdForUpdate(classId)` | `SELECT ... FROM CLASS WHERE ID = #{classId} FOR UPDATE` |
| `selectList(criteria)`, `selectCount(criteria)` | ① ⑳. 조건 객체 하나. 건수는 `page`를 보지 않는다 |
| `existsStaff(classId, userId, staffRole)` | 있음 |
| `selectStaffs(classId)` 또는 `selectStaffsByClassIds(classIds)` | `CLASS_STAFF`와 `USERS`를 조인해 이름, 이메일을 함께 읽는다 |
| `deleteStaffs(classId)`, `insertStaff(ClassStaffEntity staff)` | ⑦의 전체 교체 |

- 차수의 저장에서 `ENROLLED_COUNT`를 제외하면, v2가 차수 수정, 오픈, 마감, 담당자 지정마다 차수 행을 잠근 이유(모든 컬럼을 쓰는 저장이 점유 인원을 덮어쓰는 것. ClassService.java:248-251)가 없어진다. 남는 경합은 ④의 "정원은 점유 인원 이상"뿐이며, UPDATE의 조건에 `AND ENROLLED_COUNT <= #{courseClass.capacity}`를 넣거나 ④만 잠그면 된다(10절 26번).
- 담당자 목록은 차수 하나에 여러 행이라 `resultType`의 조인 한 번으로는 함께 읽을 수 없다. 선택지는 셋이다. (가) `resultMap`의 `<collection>`을 쓴다(매퍼 XML에 `resultMap`을 두지 않는 규칙의 예외). (나) 목록의 차수 ID 묶음으로 `CLASS_STAFF`를 한 번 더 조회한다(CLAUDE.md의 "ID를 모아 다시 읽지 않는다"와 모양이 겹치지만 같은 모듈의 테이블이다). (다) SQL에서 JSON으로 집계한다(H2와 PostgreSQL에서 같은 함수를 쓸 수 있는지는 미확인). 제안은 (나)이다(10절 35번).
- 차수 목록의 표시용 값(차시 수, 대기 인원, 내 신청 상태)은 서브쿼리로 읽고 `ClassEntity`의 표시용 필드에 담는다. 공지 이력의 `editorName`이 선례이다.

`LessonMapper`: `insert`, `update`, `delete(lessonId)`, `selectById(lessonId)`, `selectListByClassId(classId)`(`ORDER BY SORT_ORDER, ID`), `selectCountByClassId(classId)`, `existsSortOrder(classId, sortOrder)`. 차시 진도를 이 모듈에 두면 `existsProgress(lessonId)`도 여기에 둔다.

`EnrollmentMapper`

| 메서드 | SQL |
|---|---|
| `insert(EnrollmentEntity enrollment)` | `INSERT INTO ENROLLMENT` |
| `update(enrollment, expectedStatus)` | 상태와 그에 딸린 값(순번, 승인, 취소, 수료의 기록), 수정 일시. `WHERE ID = ? AND STATUS = #{expectedStatus}` |
| `selectById(enrollmentId)` | 수강 건과 표시용 값(사용자 이름, 이메일, 차수의 과정명과 학습 기간, 현황 값) |
| `selectActive(userId, classId)` | 활성 신청(`STATUS IN ('APPLIED', 'WAITING', 'ENROLLED')`) |
| `selectMaxWaitingNo(classId)` | `COALESCE(MAX(WAITING_NO), 0)`, `STATUS = 'WAITING'` |
| `selectFirstWaiting(classId)` | `ORDER BY WAITING_NO, APPLIED_AT, ID LIMIT 1` |
| `updateWaitingNos(classId, waitingNo)` | 그 순번보다 뒤의 대기자를 1씩 당긴다 |
| `selectList(criteria)`, `selectCount(criteria)` | ⑬. `CLASS`를 조인한다(과정명 검색, `endDate` 정렬) |
| `selectListByClass(criteria)`, `selectCountByClass(criteria)` | ⑯ ㉚. `USERS`를 조인한다(이름, 이메일 검색, `name` 정렬) |
| `updateExpired(today)` | 7.2. `STATUS = 'ENROLLED'`이고 차수의 `END_DATE < #{today}`인 건을 `EXPIRED`로 변경한다 |

- 수강 건의 저장에 `expectedStatus` 조건을 두면 v2의 수료 판정과 강제 취소의 경합(4.5절)에서 뒤에 저장하는 쪽이 0행이 되어 덮어쓰지 않는다. 진도율은 상태와 별개로 `updateProgressRate(enrollmentId, progressRate)`처럼 그 컬럼만 변경한다.
- ⑬과 ⑯은 검색어의 대상(과정명, 이름 또는 이메일), 정렬, 조인이 달라 SQL을 따로 둔다. 조건 객체도 둘이거나 하나에 `userId`, `classId`를 함께 둔다.
- 정렬 enum은 API마다 둔다. ① `ClassSort`(`applyEndAt`, `startDate`, `title`, `createdAt`), ⑬ `EnrollmentSort`(`appliedAt`, `approvedAt`, `endDate`), ⑯ `ClassEnrollmentSort`(`appliedAt`, `waitingNo`, `name`, `progressRate`). 허용하는 조합과 기본값은 10절 16번이다. NEW의 H2 URL(`application.yml`의 datasource와 `ClassMapperTest`의 `spring.datasource.url`)에 `DEFAULT_NULL_ORDERING=HIGH`가 있어 `WAITING_NO`가 NULL인 행의 위치가 PostgreSQL의 기본과 같다.

### 8.6 규칙을 그대로 적용하기 어려운 곳과 선택지

(1) 차수 개설의 복제(③). 과제, 시험, 설문은 learning과 survey의 테이블이라 classes가 직접 저장할 수 없고, learning과 survey의 Service를 주입하면 순환이 된다.

- A. v2처럼 인터페이스를 classes에 두고 learning, survey가 구현한다. 같은 트랜잭션에서 실행되고 건수를 반환값으로 받는다. Service의 주입 규칙에 예외가 생긴다.
- B. 스프링 이벤트(동기, 같은 트랜잭션)를 발행하고 learning, survey가 받아 복제한다(오케스트레이션 메모의 잠정 방향). Service가 `ApplicationEventPublisher`를 주입받아야 하므로 이것도 주입 규칙의 예외이다. 응답의 `copied`는 받는 쪽이 이벤트 객체에 건수를 채우거나, 복제한 뒤 classes가 SQL로 센다(표시용 건수).
- C. 차수 개설을 classes, learning, survey 위의 조정 계층에 둔다. ③의 Service가 classes 밖으로 나간다.
- 어느 쪽이든 복제의 권한은 `class:create`이다. 과정 총괄 관리자는 `assignment:create`, `exam:create`, `survey:create`가 없으므로(API 1596) learning, survey의 등록 API가 쓰는 공개 메서드를 그대로 부르면 403이다. 차수 개설의 복제는 7장의 시스템 처리 네 가지에도 들어 있지 않다(API 1761).

(2) 수료 판정(7.1). 판정은 learning, survey의 데이터가 필요하고 learning, survey는 판정을 시작시켜야 한다.

- A. v2처럼 `CompletionCondition` 인터페이스를 둔다. (1)의 A와 같은 예외이다.
- B. 수료 판정을 별도 모듈(completion)에 두어 completion → classes, learning, survey 한 방향으로 묻게 하고, learning과 survey는 completion을 직접 부르지 않고 이벤트로 시작시킨다(오케스트레이션 메모의 잠정 방향). 직접 부르면 learning → completion → learning의 순환이 된다.
- C. 판정을 SQL 한 문장으로 한다. 네 조건이 모두 건수의 비교라 가능하지만 "판단에 쓰는 값은 그 모듈의 Service에 묻는다"와 어긋난다.
- 수강 응답의 현황 값은 표시용이라 조회 SQL의 서브쿼리로 읽을 수 있다. v2의 건별 조회(5절 35번)도 없어진다.

(3) 시스템 처리의 실행. 수료 판정은 사용자의 요청 안에서 실행되지만 그 사용자의 권한으로는 할 수 없다. 강사가 과제를 채점하면 수료 판정이 설문 응답을 확인해야 하는데 강사는 `survey:read`가 없다(API 1598). 수강 건을 수료로 변경하는 권한 코드도 없다(`enrollment`의 액션은 read, create, delete, export, approve, reject, cancel이다. API 1571). 만료 배치는 요청 밖이라 `UserContextUtil.getCurrentUser()`가 401이다(NEW security/UserContextUtil.java:21-28). NEW에는 `SYSTEM` 주체로 실행하는 수단과 v2의 `@PublicApi` 같은 "공개" 표시가 없다. 오케스트레이션 메모의 잠정안은 `SystemContextUtil.runAsSystem`이다. 그 주체가 `@RequirePermission`(`@PreAuthorize("hasAuthority('{value}')")`. NEW security/RequirePermission.java:22)을 어떻게 통과하는지, `actor`를 어디에 남기는지가 정해져야 한다(10절 31번).

(4) 차시의 진도 기록 확인(⑩ ⑪). 차시 진도(`LESSON_PROGRESS`)를 classes에 두면 자기 매퍼로 확인하고 `LessonProgressProbe`가 필요 없다(오케스트레이션 메모의 잠정 방향. 엔티티 정의서도 차시 진도를 "차수, 수강" 묶음에 둔다. ENT 250, 326). learning에 두면 learning의 Service에 판단을 물어야 하고 순환이 된다.

(5) 비관적 락. `selectByIdForUpdate`는 SQL 하나와 일대일이라 매퍼 규칙에 어긋나지 않는다. 다만 "저장은 `update(entity, expectedStatus)` 하나"라는 공지의 모양과 달리 수강은 한 요청이 차수의 점유 인원, 취소한 건, 승급한 건, 남은 대기자의 순번을 함께 변경한다. Service 테스트는 매퍼가 목이라 잠금을 확인하지 못하고, H2에는 부분 유일 인덱스가 없다(10절 36번).

(6) 본문 검증의 오류. `ApiException.validation(field, value, reason)`의 `reason`에 쓸 사유 코드가 정원 미달, 기간 단축, 정렬 순서 중복, 담당자 검증에는 없다(NEW common/error/CommonErrorCode.java:21-32). 가져오기처럼 여러 필드의 오류를 한 번에 담는 공개 팩터리도 없다(NEW common/error/ApiException.java:41, 98-106). `LESSON`의 유일 제약 위반을 본문에서 미리 확인하지 않으면 필드가 `body`인 `COMMON_CONSTRAINT_VIOLATION`이 된다(NEW common/web/GlobalExceptionHandler.java:176-179).

(7) 추출과 가져오기. NEW의 `common`에 파일을 생성하고 읽는 도우미가 없다(`common/util`에는 `JsonUtil`, `UuidTypeHandler`, `UuidV7`뿐이다). xlsx 라이브러리도 `build.gradle`에 없다. Service가 파일을 어떤 타입으로 반환하는지(v2는 `ResponseEntity<byte[]>`), multipart 요청 객체를 Service가 그대로 받는지도 여러 모듈의 공통 결정이다.

(8) 다른 모듈의 오류 코드. 진도 저장, 과제 제출, 재제출, 응시 시작, 설문 응답 제출에서 수강 건이 `ENROLLED`가 아니면 `ENROLLMENT_NOT_ENROLLED`이다(API 932, 967, 991, 1026, 1111). 판단 메서드는 boolean만 반환하고 예외는 묻는 쪽이 생성하는 것이 규칙이므로, learning과 survey의 `{Entity}Exceptions`가 classes의 `EnrollmentErrorCode`를 참조하게 된다.

(9) 다른 모듈에 묻는 판단의 권한. 담당자로 지정할 수 있는지를 identity에 물을 때 과정 총괄 관리자는 `user:read`가 없다(API 1596). 과정을 읽는 `course:read`는 있다.

### 8.7 테스트 구성

공지와 같은 묶음으로 둔다(CLAUDE.md "테스트").

- E2E: `ClassE2ETest`, `EnrollmentE2ETest`(모듈의 최상위 패키지). 개설, 오픈, 신청, 승인의 주 정상 시나리오. `@SpringBootTest`마다 H2 DB 이름을 다르게 준다.
- 매퍼: `ClassMapperTest`(있음. 확장한다), `LessonMapperTest`, `EnrollmentMapperTest`. 범위 한정 조건, `applyStatus` 필터, 정렬, 대기 순번의 SQL, 조건부 저장, 모든 필드를 확인하는 테스트 하나씩.
- Service: `ClassServiceTest`(있음. 확장한다), `LessonServiceTest`, `EnrollmentServiceTest`. `@SpringJUnitConfig({ServiceTestConfig.class, ...})`, 매퍼와 다른 모듈의 Service는 `@MockitoBean`, 접근 판단은 실제 클래스를 쓴다. 9절의 기능 목록이 여기에 대응한다.
- 수료 판정과 만료는 위치가 정해지면 그 모듈의 Service 테스트와 매퍼 테스트로 확인한다.

## 9. 기능 목록(테스트 대상)

유스케이스, API, 기능의 순서이다. 기능은 정상, 대안, 예외로 나누어 한 줄에 하나씩 적었다. "(결정 n)"은 10절의 n번이 정해져야 기대 결과가 확정되는 기능이다. 인증되지 않은 요청의 401과 형식 오류(uuid, enum, 날짜)의 400은 모든 API에 공통인 동작이라 여기에 적지 않았다(`common.web`의 공통 동작 테스트가 확인한다).

### UC-E05 개설 차수 목록 조회, UC-M08 담당 차수 조회 — ① GET /classes

- 정상: 준비 상태가 아닌 차수가 조회된다(담당하지 않는 준비 상태의 차수는 제외된다)
- 정상: 과정 총괄 관리자에게는 모든 상태의 차수가 조회된다
- 정상: 운영자와 강사에게는 담당하는 준비 상태의 차수도 조회된다
- 정상: 차수마다 신청 가능 여부와 현재 사용자의 신청 상태가 함께 조회된다(결정 15)
- 정상: 신청 기록이 없으면 현재 사용자의 신청 상태는 null이다
- 정상: 차수마다 차시 수, 정원 점유 인원, 대기 인원, 운영자와 강사의 이름이 함께 조회된다
- 정상: 전체 건수가 함께 조회된다
- 정상: 조회할 수 있는 차수가 없으면 빈 목록이다
- 대안: 과정명으로 차수를 검색한다
- 대안: 특정 상태의 차수만 조회한다
- 대안: 특정 과정의 차수만 조회한다
- 대안: 신청 가능 여부별 목록 조회(OPEN, FULL, CLOSED, APPLIED)
- 대안: 담당자로 지정된 차수만 조회한다(`mine=true`. 운영자로 지정된 차수와 강사로 지정된 차수 모두)
- 대안: 담당자로 지정된 차수가 없으면 빈 목록이다(과정 총괄 관리자도 같다)
- 대안: 학습자가 준비 상태를 선택하면 빈 목록이다
- 대안: 선택한 정렬로 조회한다(신청 종료 일시, 학습 시작일, 과정명, 생성 일시)(결정 16)
- 대안: 페이지 단위로 선택하여 조회한다
- 예외: 검색어가 50자를 초과하면 오류를 반환한다(400)
- 예외: 페이지와 정렬이 허용 범위 밖이면 오류를 반환한다(400)
- 예외: 조회 권한이 없으면 오류를 반환한다(403)

### UC-E06 차수 상세 조회 — ② GET /classes/{classId}

- 정상: 차수의 소개, 모집 기간, 학습 기간, 정원, 수료 기준, 담당자가 조회된다
- 정상: 신청 가능 여부와 현재 사용자의 신청 상태가 함께 조회된다
- 대안: 담당자와 과정 총괄 관리자는 준비 상태의 차수도 조회한다
- 예외: 없는 차수는 찾을 수 없다(404)
- 예외: 담당하지 않는 준비 상태의 차수는 없는 차수와 동일하게 찾을 수 없다(404)
- 예외: 차수 ID가 null이면 오류를 반환한다(400)
- 예외: 조회 권한이 없으면 오류를 반환한다(403)

### UC-E06 차수 상세 조회 — ⑧ GET /classes/{classId}/lessons

- 정상: 차시가 정렬 순서의 오름차순으로 조회된다
- 정상: 수강 중이거나 수료한 수강생, 담당자, 과정 총괄 관리자에게는 콘텐츠 경로가 함께 조회된다
- 대안: 그 밖의 사용자에게는 콘텐츠 경로가 null이다(신청만 했거나 대기 중인 학습자, 취소되거나 만료된 수강 건의 학습자)
- 대안: 차시가 없으면 빈 목록이다
- 예외: 없거나 조회할 수 없는 차수는 찾을 수 없다(404)
- 예외: 차수 ID가 null이면 오류를 반환한다(400)
- 예외: 조회 권한이 없으면 오류를 반환한다(403)

### UC-E01 차수 개설 — ③ POST /classes

- 정상: 차수를 준비 상태로 개설한다(과정의 버전과 개설자를 남기고 정원 점유 인원은 0이다)
- 정상: 과정의 표준 차시를 차수의 차시로 복제한다
- 정상: 과제, 시험, 시험 문항, 설문, 설문 문항을 복제하고 복제한 건수를 응답에 포함한다(결정 30)
- 정상: 운영자와 강사를 함께 지정한다
- 대안: 최소 진도율이 누락된 경우 과정의 기본값으로 저장한다
- 대안: 담당자가 누락된 경우 담당자 없이 개설한다
- 대안: 한 사용자를 운영자와 강사로 함께 지정한다
- 예외: 필수 값이 누락되거나 길이, 범위가 올바르지 않으면 오류를 반환한다(400. 차수명 100자, 과정명 200자, 설명 10,000자, 정원 1 이상, 최소 진도율 0~100)
- 예외: 신청 시작 일시가 신청 종료 일시보다 빠르지 않으면 오류를 반환한다(400)
- 예외: 학습 시작일이 학습 종료일보다 늦으면 오류를 반환한다(400)
- 예외: 신청 종료 일시가 학습 종료일을 초과하면 오류를 반환한다(400)(결정 11, 23)
- 예외: 해당 역할이 없거나 비활성인 사용자를 담당자로 지정하면 오류를 반환한다(400)
- 예외: 같은 배열에 같은 사용자가 중복되면 오류를 반환한다(400)
- 예외: 사용 중단된 과정으로는 개설할 수 없다(400)
- 예외: 없는 과정이면 오류를 반환한다(결정 12)
- 예외: 전체 범위가 아닌 사용자는 개설할 수 없다(403)(결정 4)
- 예외: 개설 권한이 없으면 오류를 반환한다(403)

### UC-E03 차수 정보, 차시 관리 — ④ PUT /classes/{classId}

- 정상: 준비 상태의 차수는 모든 필드를 수정한다
- 대안: 모집 중인 차수는 과정명, 설명, 신청 종료 일시, 정원, 학습 종료일만 수정한다
- 대안: 모집 중인 차수의 신청 종료 일시와 학습 종료일은 연장할 수 있다
- 대안: 설명이 누락된 경우 null로 저장한다
- 예외: 마감된 차수는 수정할 수 없다(400)
- 예외: 모집 중인 차수의 차수명, 신청 시작 일시, 학습 시작일, 최소 진도율을 변경하면 오류를 반환한다(400)(결정 9)
- 예외: 모집 중인 차수의 신청 종료 일시나 학습 종료일을 앞당기면 오류를 반환한다(400)
- 예외: 정원이 정원 점유 인원보다 적으면 오류를 반환한다(400)
- 예외: 필수 값이 누락되거나 길이, 범위, 기간의 순서가 올바르지 않으면 오류를 반환한다(400)
- 예외: 담당하지 않는 차수는 없는 차수와 동일하게 찾을 수 없다(404)
- 예외: 조회한 뒤 다른 요청이 상태를 변경한 경우 오류를 반환한다(400)
- 예외: 차수 ID가 null이면 오류를 반환한다(400)
- 예외: 수정 권한이 없으면 오류를 반환한다(403)

### UC-E02 모집 시작, 마감 — ⑤ POST /classes/{classId}/open

- 정상: 준비 상태의 차수를 모집 중으로 변경한다
- 대안: 강사가 한 명도 없으면 경고(`INSTRUCTOR_NOT_ASSIGNED`)를 응답에 포함한다
- 예외: 준비 상태가 아닌 차수는 오픈할 수 없다(400)
- 예외: 차시가 없는 차수는 오픈할 수 없다(400)
- 예외: 신청 기간이 종료된 차수는 오픈할 수 없다(400)(결정 24)
- 예외: 담당하지 않는 차수는 없는 차수와 동일하게 찾을 수 없다(404)
- 예외: 조회한 뒤 다른 요청이 상태를 변경한 경우 오류를 반환한다(400)
- 예외: 차수 ID가 null이면 오류를 반환한다(400)
- 예외: 오픈 권한이 없으면 오류를 반환한다(403)

### UC-E02 모집 시작, 마감 — ⑥ POST /classes/{classId}/close

- 정상: 모집 중인 차수를 마감으로 변경한다
- 정상: 마감해도 수강 중인 수강 건과 신청, 대기 건은 변경되지 않는다
- 대안: 처리하지 않은 신청, 대기 건이 있으면 경고를 응답에 포함한다(결정 14)
- 예외: 모집 중이 아닌 차수는 마감할 수 없다(400)
- 예외: 담당하지 않는 차수는 없는 차수와 동일하게 찾을 수 없다(404)
- 예외: 조회한 뒤 다른 요청이 상태를 변경한 경우 오류를 반환한다(400)
- 예외: 차수 ID가 null이면 오류를 반환한다(400)
- 예외: 마감 권한이 없으면 오류를 반환한다(403)

### UC-E04 담당자 지정 — ⑦ PUT /classes/{classId}/assignees

- 정상: 운영자와 강사를 각각 여러 명 지정한다(지정 일시와 지정한 사용자를 남긴다)
- 정상: 기존 담당자를 요청의 목록으로 전체 교체한다
- 정상: 지정한 담당자의 이름과 이메일을 응답에 포함한다
- 대안: 빈 배열이면 그 자리의 담당자를 모두 비운다
- 대안: 한 사용자를 운영자와 강사로 함께 지정한다
- 대안: 요청의 목록에 없는 기존 담당자는 그 차수를 담당 범위로 다룰 수 없다
- 대안: 어느 상태의 차수든 지정할 수 있다(명세에 상태 조건이 없고 v2도 상태를 확인하지 않는다. V2 classes/service/ClassService.java:216-226)
- 예외: 해당 역할이 없는 사용자는 지정할 수 없다(400)
- 예외: 비활성 사용자는 지정할 수 없다(400)
- 예외: 같은 배열에 같은 사용자가 중복되면 오류를 반환한다(400)
- 예외: 운영자 목록이나 강사 목록이 누락된 경우 오류를 반환한다(400)
- 예외: 전체 범위가 아닌 사용자에게는 없는 차수와 동일하게 찾을 수 없다(404)
- 예외: 차수 ID가 null이면 오류를 반환한다(400)
- 예외: 지정 권한이 없으면 오류를 반환한다(403)

### UC-E03 차수 정보, 차시 관리 — ⑨ POST /classes/{classId}/lessons

- 정상: 준비 상태나 모집 중인 차수에 차시를 등록한다
- 대안: 콘텐츠 경로가 누락된 경우 null로 저장한다
- 예외: 정렬 순서가 차수 안에서 중복되면 오류를 반환한다(400)(결정 11)
- 예외: 마감된 차수에는 차시를 등록할 수 없다(400)
- 예외: 제목, 정렬 순서, 재생 시간이 누락되거나 범위가 올바르지 않으면 오류를 반환한다(400. 제목 200자, 정렬 순서와 재생 시간 1 이상, 콘텐츠 경로 500자)
- 예외: 담당하지 않는 차수는 없는 차수와 동일하게 찾을 수 없다(404)
- 예외: 차수 ID가 null이면 오류를 반환한다(400)
- 예외: 등록 권한이 없으면 오류를 반환한다(403)

### UC-E03 차수 정보, 차시 관리 — ⑩ PUT /classes/{classId}/lessons/{lessonId}

- 정상: 차시의 제목, 정렬 순서, 재생 시간, 콘텐츠 경로를 수정한다
- 대안: 진도 기록이 있는 차시도 재생 시간을 변경하지 않으면 수정할 수 있다
- 대안: 정렬 순서를 변경하지 않은 수정은 정렬 순서의 중복이 아니다
- 예외: 진도 기록이 있는 차시의 재생 시간은 변경할 수 없다(400)
- 예외: 마감된 차수의 차시는 수정할 수 없다(400)
- 예외: 변경한 정렬 순서가 다른 차시와 중복되면 오류를 반환한다(400)
- 예외: 없는 차시와 다른 차수의 차시는 찾을 수 없다(404)
- 예외: 담당하지 않는 차수는 없는 차수와 동일하게 찾을 수 없다(404)
- 예외: 입력 값의 범위가 올바르지 않거나 ID가 null이면 오류를 반환한다(400)
- 예외: 수정 권한이 없으면 오류를 반환한다(403)

### UC-E03 차수 정보, 차시 관리 — ⑪ DELETE /classes/{classId}/lessons/{lessonId}

- 정상: 차시를 삭제한다
- 예외: 진도 기록이 있는 차시는 삭제할 수 없다(400)
- 예외: 마감된 차수의 차시는 삭제할 수 없다(400)
- 예외: 없는 차시와 다른 차수의 차시는 찾을 수 없다(404)
- 예외: 담당하지 않는 차수는 없는 차수와 동일하게 찾을 수 없다(404)
- 예외: ID가 null이면 오류를 반환한다(400)
- 예외: 삭제 권한이 없으면 오류를 반환한다(403)

### UC-E03 차수 정보, 차시 관리 — ㉑ POST /classes/{classId}/lessons/import

- 정상: `mode`가 누락된 경우 검증만 하고 저장하지 않는다(전체 행 수, 유효한 행 수, 오류 행 수를 반환한다)
- 정상: `commit`이면 모든 행이 유효할 때 한 번에 저장하고 저장한 건수를 반환한다
- 대안: 검증에서 오류 행이 있으면 행 번호, 필드, 사유를 응답에 포함한다(제목, 정렬 순서, 재생 시간, 콘텐츠 경로의 범위. 파일 안의 정렬 순서 중복과 기존 차시와의 중복)
- 예외: `commit`인데 오류 행이 하나라도 있으면 한 건도 저장하지 않고 오류를 반환한다(400)(결정 18)
- 예외: 준비 상태가 아닌 차수에는 가져올 수 없다(400)
- 예외: 파일의 형식이 올바르지 않거나 크기(10MB), 행 수(1,000행)를 초과하면 오류를 반환한다(400)(결정 17)
- 예외: 담당하지 않는 차수는 없는 차수와 동일하게 찾을 수 없다(404)
- 예외: 가져오기 권한이 없으면 오류를 반환한다(403)

### UC-E07 수강 신청, 재신청 — ⑫ POST /classes/{classId}/enrollments

- 정상: 정원에 여유가 있으면 신청 상태로 접수하고 정원 점유 인원을 1 올린다
- 대안: 정원이 찼으면 대기 상태로 접수하고 마지막 순번 다음의 대기 순번을 부여한다(정원 점유 인원은 변경되지 않는다)
- 대안: 취소, 만료, 수료 이후에 다시 신청하면 새 수강 건이 생기고 이전 수강 건은 그대로 남는다
- 예외: 같은 차수에 신청, 대기, 수강 중인 수강 건이 있으면 오류를 반환한다(400 `ENROLLMENT_ALREADY_APPLIED`)
- 예외: 마감된 차수는 신청할 수 없다(400 `ENROLLMENT_APPLY_PERIOD_CLOSED`)
- 예외: 신청 기간 전이거나 신청 종료 일시 이후이면 신청할 수 없다(400 `ENROLLMENT_APPLY_PERIOD_CLOSED`)
- 예외: 없거나 조회할 수 없는 차수(담당하지 않는 준비 상태의 차수)는 찾을 수 없다(404)(결정 5)
- 예외: 차수 ID가 null이면 오류를 반환한다(400)
- 예외: 신청 권한이 없으면 오류를 반환한다(403)
- 정상: 동시에 신청해도 정원을 초과하지 않고, 같은 사용자의 동시 신청은 한 건만 접수한다(결정 36)

### UC-E08 내 수강 목록 조회 — ⑬ GET /enrollments

- 정상: 현재 사용자의 수강 건만 조회된다(다른 사용자의 수강 건은 제외된다)
- 정상: 신청, 대기, 수강 중, 수료, 만료, 취소 건이 모두 조회된다
- 정상: 수강 건마다 과정명, 학습 기간, 진도율, 완료 차시 수, 필수 과제와 시험과 설문의 현황이 함께 조회된다
- 정상: 신청, 대기 상태의 수강 건은 취소할 수 있는 것으로 조회된다(`canCancel`)
- 정상: 정렬을 선택하지 않으면 신청 일시의 최신순으로 조회된다
- 정상: 수강 건이 없으면 빈 목록이다(학습자가 아닌 사용자도 같다)(결정 6)
- 대안: 특정 상태의 수강 건만 조회한다(여러 상태를 함께 선택할 수 있다)
- 대안: 과정명으로 수강 건을 검색한다
- 대안: 선택한 정렬로 조회한다(신청 일시, 승인 일시, 학습 종료일)
- 대안: 페이지 단위로 선택하여 조회한다
- 예외: 검색어가 50자를 초과하면 오류를 반환한다(400)
- 예외: 페이지와 정렬이 허용 범위 밖이면 오류를 반환한다(400)
- 예외: 조회 권한이 없으면 오류를 반환한다(403)

### UC-E09 수강 상세 조회 — ⑭ GET /enrollments/{enrollmentId}

- 정상: 수강 건의 상태, 진도율, 과제와 시험과 설문의 현황이 조회된다
- 예외: 다른 사용자의 수강 건은 없는 수강 건과 동일하게 찾을 수 없다(404. 그 차수의 담당자와 과정 총괄 관리자도 같다)
- 예외: 수강 ID가 null이면 오류를 반환한다(400)
- 예외: 조회 권한이 없으면 오류를 반환한다(403)

### UC-E10 신청, 대기 취소 — ⑮ DELETE /enrollments/{enrollmentId}

- 정상: 신청 상태의 수강 건을 취소 상태로 변경하고 취소 주체(`LEARNER`)와 취소 일시를 남긴다
- 정상: 정원 점유 인원을 1 줄인다
- 대안: 대기자가 있으면 대기 1순위를 신청 상태로 승급한다(UC-E15)
- 대안: 대기 상태의 수강 건을 취소하면 정원 점유 인원은 변경되지 않고 뒤의 대기자의 순번을 1씩 당긴다
- 예외: 수강 중이거나 종료된(수료, 만료, 취소) 수강 건은 취소할 수 없다(400)
- 예외: 다른 사용자의 수강 건은 없는 수강 건과 동일하게 찾을 수 없다(404)
- 예외: 수강 ID가 null이면 오류를 반환한다(400)
- 예외: 취소 권한이 없으면 오류를 반환한다(403)

### UC-E11 신청자 목록 조회, UC-M07 학습 현황 조회 — ⑯ GET /classes/{classId}/enrollments

- 정상: 그 차수의 수강 건이 상태, 대기 순번과 함께 조회된다(다른 차수의 수강 건은 제외된다)
- 정상: 수강생의 이름, 이메일, 진도율, 과제와 시험과 설문의 현황이 함께 조회된다
- 정상: 과정 총괄 관리자는 모든 차수를, 운영자와 강사는 담당하는 차수를 조회한다
- 정상: 수강 건이 없으면 빈 목록이다
- 대안: 특정 상태의 수강 건만 조회한다(여러 상태를 함께 선택할 수 있다)
- 대안: 이름이나 이메일로 수강 건을 검색한다
- 대안: 수료 여부별 목록 조회
- 대안: 선택한 정렬로 조회한다(신청 일시, 대기 순번, 이름, 진도율)(결정 16)
- 대안: 페이지 단위로 선택하여 조회한다
- 예외: 담당하지 않는 차수는 없는 차수와 동일하게 찾을 수 없다(404. 학습자도 같다)
- 예외: 검색어가 50자를 초과하거나 페이지와 정렬이 허용 범위 밖이면 오류를 반환한다(400)
- 예외: 차수 ID가 null이면 오류를 반환한다(400)
- 예외: 조회 권한이 없으면 오류를 반환한다(403)

### UC-E12 신청 승인 — ⑰ POST /enrollments/{enrollmentId}/approve

- 정상: 신청 상태의 수강 건을 수강 중으로 변경하고 승인자와 승인 일시를 남긴다
- 대안: 마감된 차수의 신청도 승인할 수 있다
- 예외: 신청 상태가 아니면 승인할 수 없다(400. 대기 중인 수강 건도 같다)
- 예외: 담당하지 않는 차수의 수강 건은 없는 수강 건과 동일하게 찾을 수 없다(404)
- 예외: 조회한 뒤 다른 요청이 상태를 변경한 경우 오류를 반환한다(400)(결정 26)
- 예외: 수강 ID가 null이면 오류를 반환한다(400)
- 예외: 승인 권한이 없으면 오류를 반환한다(403. 강사와 과정 총괄 관리자)

### UC-E13 신청 반려 — ⑱ POST /enrollments/{enrollmentId}/reject

- 정상: 신청 상태의 수강 건을 취소 상태로 변경하고 반려 사유와 취소 일시를 남긴다
- 정상: 정원 점유 인원을 1 줄이고 대기 1순위를 승급한다(UC-E15)
- 대안: 대기 상태의 수강 건을 반려하면 뒤의 대기자의 순번을 1씩 당긴다
- 예외: 사유가 누락되거나 500자를 초과하면 오류를 반환한다(400)
- 예외: 신청, 대기 상태가 아니면 반려할 수 없다(400)
- 예외: 담당하지 않는 차수의 수강 건은 없는 수강 건과 동일하게 찾을 수 없다(404)
- 예외: 수강 ID가 null이면 오류를 반환한다(400)
- 예외: 반려 권한이 없으면 오류를 반환한다(403)

### UC-E14 수강 강제 취소 — ⑲ POST /enrollments/{enrollmentId}/force-cancel

- 정상: 수강 중인 수강 건을 취소 상태로 변경하고 취소 사유, 취소 주체(`MANAGER`), 취소 일시를 남긴다
- 정상: 정원 점유 인원을 1 줄이고 대기 1순위를 승급한다(UC-E15)
- 정상: 진도율 같은 학습 기록은 그대로 남는다
- 대안: 신청, 대기 상태의 수강 건도 강제 취소할 수 있다
- 예외: 사유가 누락되거나 500자를 초과하면 오류를 반환한다(400)
- 예외: 이미 종료된(수료, 만료, 취소) 수강 건은 강제 취소할 수 없다(400)
- 예외: 담당하지 않는 차수의 수강 건은 없는 수강 건과 동일하게 찾을 수 없다(404)
- 예외: 수강 ID가 null이면 오류를 반환한다(400)
- 예외: 강제 취소 권한이 없으면 오류를 반환한다(403)

### UC-E15 대기자 자동 승급 — ⑮ ⑱ ⑲의 처리 안에서 실행된다

- 정상: 정원을 차지하던 수강 건이 취소 또는 반려되면 순번이 가장 빠른 대기자를 신청 상태로 승급한다(대기 순번을 비운다)
- 정상: 남은 대기자의 순번을 한 칸씩 당긴다
- 정상: 처리한 뒤 정원 점유 인원이 신청, 수강 중인 수강 건의 수와 일치하고 대기 순번이 1부터 빈 번호 없이 이어진다
- 대안: 대기자가 없으면 정원 점유 인원만 줄인다
- 대안: 대기 중인 수강 건이 취소되면 승급 없이 순번만 당긴다(결정 20)

### UC-M24 현황, 성적 추출 — ⑳ GET /classes/export

- 정상: 조회할 수 있는 범위의 차수를 파일로 반환한다(과정 총괄 관리자는 전체, 운영자는 담당하는 차수)
- 정상: 목록과 같은 조건을 적용하고 페이지는 적용하지 않는다
- 대안: 형식을 선택한다(xlsx, csv)(결정 17)
- 대안: 담당하는 차수가 없으면 내용이 없는 파일을 반환한다
- 예외: 건수가 상한을 초과하면 오류를 반환한다(400)
- 예외: 추출 권한이 없으면 오류를 반환한다(403. 학습자와 강사)

### UC-M24 현황, 성적 추출 — ㉚ GET /classes/{classId}/enrollments/export

- 정상: 그 차수의 수강 건을 파일로 반환한다(⑯과 같은 조건을 적용하고 페이지는 적용하지 않는다)
- 대안: 형식을 선택한다(xlsx, csv)(결정 17)
- 예외: 담당하지 않는 차수는 없는 차수와 동일하게 찾을 수 없다(404)
- 예외: 건수가 상한을 초과하면 오류를 반환한다(400)
- 예외: 차수 ID가 null이면 오류를 반환한다(400)
- 예외: 추출 권한이 없으면 오류를 반환한다(403)

### UC-M13 수료 판정 — 시스템 처리(7.1)

- 정상: 수강 중인 수강 건이 네 조건을 모두 충족하면 수료 상태로 변경하고 수료 여부와 수료 일시를 남긴다
- 대안: 진도율이 차수의 최소 진도율보다 낮으면 수강 중을 유지한다(같으면 충족이다)
- 대안: 필수 과제 가운데 제출하지 않은 것이 있으면 수강 중을 유지한다
- 대안: 반려된 과제는 제출하지 않은 것으로 판정한다
- 대안: 필수 시험 가운데 합격한 응시가 없는 것이 있으면 수강 중을 유지한다
- 대안: 필수 설문 가운데 응답하지 않은 것이 있으면 수강 중을 유지한다
- 대안: 필수가 아닌 과제, 시험, 설문은 판정에 포함하지 않는다
- 대안: 필수 항목이 없는 종류의 조건은 충족한 것으로 판정한다
- 대안: 수강 중이 아닌 수강 건(수료, 만료, 취소)은 변경하지 않는다
- 대안: 판정하는 사이에 다른 요청이 수강 건을 취소한 경우 수료로 변경하지 않는다(제안. 8.5절의 조건부 저장. v2에는 없는 동작이다. 4.5절)
- 정상: 판정을 시작한 사용자에게 판정에 필요한 권한이 없어도 403 없이 판정한다(학습자의 시험 제출은 API 124 ⑦. 강사의 채점도 같은 경우이다)(결정 31)

### UC-M14 수강 기간 만료 처리 — 시스템 처리(7.2)

- 정상: 학습 종료일이 지난 차수의 수강 중인 수강 건을 만료 상태로 변경한다
- 대안: 학습 종료일이 오늘인 차수의 수강 건은 변경하지 않는다(결정 23)
- 대안: 수강 중이 아닌 수강 건(신청, 대기, 수료, 취소)은 변경하지 않는다
- 대안: 대상이 없으면 아무것도 변경하지 않는다

### 다른 모듈이 묻는 판단

- 정상: 운영자로 지정된 차수이면 운영자라고 답한다(`ClassServiceTest`에 있다)
- 정상: 강사로 지정된 차수이면 강사라고 답한다
- 대안: 지정되지 않았거나 없는 차수이면 아니라고 답한다
- 대안: 운영자로만 지정된 사용자는 강사가 아니다(자리별 판단)
- 예외: 차수 ID나 사용자 ID가 null이면 오류를 반환한다(400)
- 예외: 조회 권한이 없으면 오류를 반환한다(403)
- 수강 판단(수강 건의 소유, 수강 중 여부, 학습 중 여부)의 기능은 결정 32가 정해진 뒤에 적는다

## 10. 결정이 필요한 것

규칙과 명세만으로 정해지지 않는 것이다. "제안"은 내 의견이다. 여러 모듈에 걸친 것에는 (공통)을 붙였다.

접근 제어

1. ① ② ⑧에서 "준비 상태가 아닌 차수"를 누구에게 조회되게 할 것인가. API 631은 "`LEARNER`는 OPEN, CLOSED 차수"라고 하고, API 1540은 역할을 직접 확인하는 것은 전체 범위뿐이라고 한다. (A) `class:read`가 있는 모든 사용자. (B) `LEARNER` 역할을 가진 사용자만. 제안은 (A)이다. API 1548의 본인 범위는 역할 없이 "준비 상태가 아닌 차수 조회"라고만 적었다. (B)는 `hasRole(Roles.LEARNER)`로 구현할 수 있지만 전체 범위가 아닌 곳에서 역할을 직접 확인하게 된다. NEW의 `CurrentUser`에는 v2의 `grants(역할, 권한)`에 해당하는 메서드가 없다(`permissions`, `has`, `hasRole`뿐이다. NEW security/CurrentUser.java:42-52).
2. 변경 API(④ ⑤ ⑥ ⑨ ⑩ ⑪ ㉑ ⑰ ⑱ ⑲)의 범위에 전체(`COURSE_MANAGER` 보유)를 포함할 것인가. SYS 255~262, 268~270, 272는 "담당"만 적었고, API 1602는 "두 역할을 함께 가지면 모든 차수를 개설하고 운영한다"고 한다. 제안은 포함이다(권한이 있고 전체 범위이면 통과).
3. 담당 범위를 API마다 어느 자리로 판단할 것인가. API 1542는 자리별로 판단한다고만 했다. 제안은 조회와 추출(② ⑧ ⑯ ⑳ ㉚, ①의 `mine`)은 운영자와 강사 두 자리, 변경은 운영자 자리이다. 운영자 권한(`class:update`)을 가졌지만 그 차수에는 강사로만 지정된 사용자의 ④는 404가 된다.
4. ③을 권한은 있지만 전체 범위가 아닌 사용자가 호출했을 때의 응답. 대상이 없어 404를 쓸 수 없다. (A) 403 `COMMON_FORBIDDEN`(`details` 없음. API 95의 "규칙상 금지된 행위". v2도 403이다). (B) 범위를 확인하지 않고 권한만 확인한다. 제안은 (A)이다.
5. ⑫에서 준비 상태의 차수. API 784는 "차수가 OPEN이 아니거나"를 `ENROLLMENT_APPLY_PERIOD_CLOSED`라고 하고 API 97은 학습자에게 비공개인 DRAFT 차수를 404라고 한다. 제안은 신청자가 조회할 수 없는 차수이면 404, 조회할 수 있으면(마감된 차수, 담당자가 신청한 준비 상태의 차수) `ENROLLMENT_APPLY_PERIOD_CLOSED`이다.
6. ⑬을 학습자가 아닌 사용자가 호출하면 빈 목록(제안. 6.2), ⑭를 그 차수의 담당자나 과정 총괄 관리자가 호출하면 404(SYS 265가 본인만 적었다)로 두는 것이 올바른지.
7. 404의 `details` 이름. 제안은 `classId`, `lessonId`, `enrollmentId`이다. ⑩ ⑪에서 차시가 다른 차수의 것이면 `lessonId`를 담는다. (공통: 대상마다 ID의 이름을 정하는 규칙)

요청, 응답, 오류

8. ④의 본문에 `operatorIds`, `instructorIds`를 받을 것인가. 문면(API 671)은 포함하지만 담당자 지정은 `class:assign`과 전체 범위의 일이고(⑦) ④는 `class:update`와 담당 범위이다. 제안은 받지 않는 것이고 정의서의 ④를 함께 수정한다.
9. ④에서 모집 중인 차수의 수정할 수 없는 필드(`cohortName`, `applyStartAt`, `startDate`, `minProgressRate`)를 변경했을 때의 오류. (A) `COMMON_VALIDATION_FAILED`와 그 필드(v2는 필드 `status`). (B) `COMMON_INVALID_STATE`. 전체 교체라 같은 값을 다시 넣는 것은 허용해야 한다.
10. ④의 `minProgressRate`가 누락된 경우. API 19는 수정 가능한 필드가 하나라도 누락되면 400이라고 하고 CLAUDE.md는 누락된 선택 필드를 기본값이나 null로 저장한다고 한다. 컬럼은 NOT NULL이다. 제안은 ④에서는 필수이다(v2와 같다).
11. 본문에서 하는 검증의 사유 코드(`errors[].code`). 정원이 점유 인원 미만, 기간의 단축, 신청 종료 일시가 학습 종료일 초과, 정렬 순서 중복, 담당자의 역할 불일치와 비활성과 중복에 쓸 코드가 `CommonErrorCode`에 없다. (A) 있는 코드로 표현한다(정원은 `COMMON_MIN`과 `{value}` = 점유 인원, 중복은 `COMMON_CONSTRAINT_VIOLATION` 등). (B) 사유 코드를 추가한다. 추가한다면 공통에 둘지 모듈에 둘지, 모듈이면 접두어(`CLASS_`, `LESSON_`은 API 67의 목록에 없다)를 정해야 한다. (공통)
12. ③의 없는 `courseId`. (A) 404(`courseId`. v2). (B) 필드 `courseId`의 검증 오류. 과정을 읽는 권한(`course:read`)이 없는 사용자가 호출한 경우의 응답도 함께 정한다.
13. `{Entity}Response`가 아닌 응답의 DTO 이름(⑤ ⑥, ⑦, ⑨, ⑫, ⑰ ⑱ ⑲)과 ③의 `copied`를 `ClassResponse`의 필드로 둘지 별도의 응답으로 둘지. API 17은 응답 DTO가 엔티티당 하나라고 한다. (공통: 동작의 응답 이름)
14. ⑥의 `warnings[]`에 넣을 코드. v2는 `PENDING_ENROLLMENTS_EXIST`이다. 명세에는 코드가 없다.
15. `applyStatus`, `myEnrollmentStatus`, `waitingCount`, `lessonCount`의 정의. 명세에 규칙이 없다. 제안은 v2의 규칙이다(4.4절). `myEnrollmentStatus`가 가장 최근 신청의 상태(취소, 만료 포함)인 점과, 신청 시작 전의 모집 중인 차수가 `CLOSED`로 조회되는 점을 확인해야 한다.
16. 정렬. ①과 ⑯의 기본 정렬(v2는 `createdAt,desc`, `appliedAt,asc`)과 enum에 둘 조합(필드마다 오름차순, 내림차순을 모두 둘지). (공통)
17. 추출과 가져오기. xlsx를 지원할지와 라이브러리, 파일의 열(⑳, ㉚, ㉑. v2의 열은 5절 25번과 ClassService.java:241-243, EnrollmentService.java:193-195), 상한, 감사 로그, 공통 도우미의 위치, Service가 파일을 반환하는 타입, ⑳이 받는 조건(`mine`, `applyStatus`를 포함할지). (공통)
18. 가져오기 `commit`의 오류 응답. 여러 행의 오류를 `errors[]`에 담으려면 `ApiException`에 팩터리가 필요하다. 행의 사유(`reason`)를 메시지 파일의 문장으로 낼지도 정한다. (공통)

업무 규칙

19. ④에서 정원을 늘렸을 때 대기자를 승급할 것인가. 승급하지 않으면 그 뒤의 새 신청이 대기자보다 먼저 신청 상태가 된다(4.5절). 명세에 규칙이 없다.
20. 대기 중인 수강 건이 취소, 반려되었을 때 빈자리가 있으면 승급할 것인가(v2는 승급한다. API 1777은 정원을 차지하던 건의 취소, 반려만 적었다). 19번과 함께 정한다.
21. 수료와 만료가 `enrolled_count`를 줄이는가. 엔티티 정의서는 "정원 점유 인원(APPLIED, ENROLLED)"이라고 하고 v2는 줄이지 않는다. 줄이면 대기자의 승급도 따라온다. 줄이지 않으면 UC 388의 "정원 점유 수와 대기 순번이 일치한다"를 확인하는 식이 달라진다.
22. 차시를 등록, 삭제했을 때 수강 중인 수강 건의 진도율을 다시 계산하고 수료를 다시 판정할 것인가. 명세(API 938)는 완료 상태가 변경된 경우만 적었고 v2도 하지 않는다.
23. 시간대. `applyEndAt <= endDate`의 "말일"(API 648), 복제한 일정의 기본값(API 666), 만료 배치의 "오늘"(API 1769)과 실행 시각. 제안은 요청 안에서는 `RequestContextUtil.getTimeZone()`, 배치는 서버 기본 시간대(`app.default-time-zone`), 실행 시각은 v2와 같은 0시 10분이다. 사용자의 시간대에 따라 같은 요청의 검증 결과가 달라지는 점은 알고 정해야 한다.
24. ⑤의 "신청 기간 종료"는 `applyEndAt <= now`로 판정하고(v2), 신청 시작 전의 오픈은 허용하는 것이 올바른지.
25. ⑦의 전체 교체. 모두 삭제하고 다시 넣으면 변경되지 않은 담당자의 `ASSIGNED_AT`, `ASSIGNED_BY`도 새 값이 된다. 차이만 반영할지 정한다. 지정된 뒤 역할이 회수된 기존 담당자가 요청에 그대로 있으면 오류를 반환할지도 정한다(API 1536은 "새로 지정할 수도 없다"고 한다).
26. 잠금의 범위. ⑰ 승인과 차수의 저장(④ ⑤ ⑥ ⑦)에서 v2처럼 차수 행을 잠글지, `expectedStatus` 조건의 저장으로 대신할지. 제안은 신청, 취소, 반려, 강제 취소만 잠그고(API 882) 나머지는 조건부 저장이다. ④의 정원 검증만 잠금이나 UPDATE의 조건이 필요하다(8.5절).
27. 알림(API 821, 845)과 차수 목록 캐시 무효화(API 684)를 구현할지, 공지처럼 자리만 표시할지. (공통)
28. UC-M08의 "과제 제출 수, 미채점 서술형 수". API 정의서의 `ClassResponse`에 없다(UC 666, API 628). 유스케이스 정의서와 API 정의서 가운데 어느 쪽을 수정할지 정한다.

구조

29. 모듈의 경계. 차시 진도(`LESSON_PROGRESS`)를 classes에 둘지, 수료 판정과 만료를 classes에 둘지 별도 모듈에 둘지. (공통)
30. 차수 개설의 복제를 어떻게 시킬 것인가(8.6절 (1)). 인터페이스, 이벤트, 조정 계층 가운데 하나를 선택하고, 응답의 `copied`를 어떻게 채울지와 복제의 권한(`class:create`)을 어떻게 확인할지 정한다. (공통)
31. 시스템 처리의 실행 수단(8.6절 (3)). `SYSTEM` 주체가 `@RequirePermission`을 통과하는 방법, 권한 선언이 없는 공개 메서드를 허용할지, `actor`의 기록, 이벤트로 시작하는 처리의 트랜잭션. (공통)
32. 다른 모듈이 묻는 수강 판단의 모양과 권한. 수강 건의 소유, `ENROLLED` 여부, 학습 중 여부는 boolean으로 답할 수 있지만 수강 건의 소속 차수와 학습 중인 수강 건의 ID는 값이다. 판단 메서드에 붙일 권한(`enrollment:read`는 학습자, 운영자, 강사, 과정 총괄 관리자에게 있다)과 `ENROLLMENT_NOT_ENROLLED`를 어느 모듈의 `{Entity}Exceptions`가 생성할지도 정한다. (공통)
33. 담당자로 지정할 수 있는지를 identity에 묻는 방법과 그 메서드의 권한. 과정 총괄 관리자는 `user:read`가 없다(API 1596). 사용자 검색 API(6.6절 ②, API 1613)도 `user:read`가 필요한데 이 권한은 `SYSTEM_ADMIN`에게만 있다(API 1593). 과정 총괄 관리자가 담당자의 후보를 조회하는 방법은 명세에서 확인하지 못했다(미확인). 같은 폴더의 사용자 도시에(`dossier-identity.md`의 D3. 다른 에이전트의 자료이다)는 `UserService.isAssignable(userId, roleCode)`를 제안하고 같은 권한 문제를 적었다. (공통)
34. Controller의 분할과 메서드 이름(8.3절). (A) 경로 규칙대로 `ClassController`에 모으고 하위 자원의 메서드에는 대상을 붙인다(`searchLessons`가 `lessonService.search`를 부른다). (B) 자원별로 Controller를 나눈다(`LessonController`가 `/classes/{classId}/lessons`를 가진다). 가져오기의 메서드 이름(`import`는 예약어)도 정한다. (공통)
35. 수강의 Service를 하나로 둘지(제안. 8.2절) 본인용과 담당용으로 나눌지, 매퍼를 목록별로 나눌지, 한 차수에 여러 건인 담당자 목록을 조회하는 방법(8.5절).
36. 동시성의 테스트 범위. Service 테스트는 잠금을 확인하지 못하고 H2에는 부분 유일 인덱스가 없다. 동시 신청을 E2E로 확인할지, PostgreSQL에서만 확인할지, 테스트하지 않을지 정한다.
37. 여러 모듈이 함께 수정하는 파일의 수정 주체와 순서. `OpenApiConfig`의 태그(추가하면 `NoticeApiDocsTest`:111이 실패하므로 그 테스트도 함께 수정해야 한다), `application.yml`의 `spring.messages.basename`, 공통 오류 코드와 `messages/common[_en].properties`(11번에서 사유 코드를 추가하는 경우)이다. (공통)

