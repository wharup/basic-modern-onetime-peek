# 도시에: 학습 B (시험, 시험 문항, 응시, 답안, 자동 채점, 서술형 채점, 시험 만료 자동 제출)

작성일 2026-12-25. 분석만 했다. BASIC, V2, DOCS, NEW의 파일은 읽기만 했고 gradle과 git은 실행하지 않았다. 원문에서 확인한 것만 사실로 적었다. "제안"이라고 적은 것은 정해진 것이 아니며, 정해야 하는 것은 10절에 모았다. 확인하지 못한 것은 "미확인"이라고 적었다.

## 요약

1. 범위는 API 18개(4장 ⑧~⑬, 5장 ④~⑪, ⑱, ⑲, ㉝, ㉞), 시스템 처리 1개(7.3 시험 만료 자동 제출), 다른 모듈에 제공하는 것 2개(차수 개설 시 시험과 문항의 복제, 수료 판정의 시험 조건)이다. 테이블은 `EXAM`, `EXAM_QUESTION`, `EXAM_ATTEMPT`, `EXAM_ANSWER`이고 NEW의 스키마에 이미 있다(스키마는 변경하지 않는다).
2. v2는 `ExamService`(시험, 문항), `ExamAttemptService`(응시, 답안, 채점, 추출), `ExamGrader`(제출과 확정), `ExamExpiryJob`(배치)으로 구현했다. 업무 로직은 참고할 수 있지만 접근 판단, 오류 코드, 필드 이름, 매퍼와 DTO의 모양은 NEW의 기준과 달라 다시 작성한다.
3. 응시의 상태는 `IN_PROGRESS → SUBMITTED → GRADED`이다. 채점을 기다리는 서술형 답안이 없으면 제출과 동시에 `GRADED`가 된다. 점수는 `FLOOR(획득 점수 * 100 / 총 배점)`, 합격은 `score >= pass_score`, 종료 시각은 `LEAST(started_at + time_limit_min, close_at)`이다(4.5~4.8절).
4. 정답(`answer`)은 5장 ⑪(문항 목록)과 문항 수정의 응답에만 포함된다. 학습자의 응답(4장 ⑨, ⑩)에는 정답 필드가 없고 결과(⑬)에는 정답 여부(`correct`)만 있다(4.9절).
5. 배치는 1분 주기이다. 대상 조회에 트랜잭션 하나, 응시마다 트랜잭션 하나를 쓰고 실패한 응시는 다음 주기에 다시 처리한다. v2에는 잠금도 상태 조건이 붙은 저장도 없어 학습자의 제출과 배치가 겹치면 두 번 처리될 수 있고, 두 강사가 같은 응시의 서술형을 동시에 채점하면 응시가 확정되지 않은 채 남을 수 있다(4.11, 4.12절).
6. 접근 판단은 명세 6.2로 다시 작성한다. 전체는 `COURSE_MANAGER` 보유, 담당은 `CLASS_STAFF`의 자리(운영자, 강사), 본인은 수강 건의 소유이고 범위 밖은 모두 404이다. v2는 권한을 부여한 역할로 판단해 403을 반환하는 곳이 여러 군데이다(5, 6절).
7. 자리별 판단(명세에 API별 표가 없어 추론했다): 시험과 문항의 등록, 수정, 삭제는 운영자 자리, 서술형 채점은 강사 자리, 조회와 추출은 운영자 또는 강사 자리, 응시와 답안 저장과 제출은 본인 수강 건이다.
8. 설계에서 가장 어려운 곳은 세 가지이다. ① 시스템 처리(배치, 확정 뒤의 수료 재검사)를 "모든 공개 메서드에 `@RequirePermission`" 규칙 아래에서 실행하는 방법, ② 시험과 차수, 수강, 수료 판정 사이의 순환 의존, ③ 제출과 서술형 채점이 함께 쓰는 확정 로직의 위치(Service는 같은 모듈의 Service를 주입받지 않는다)이다(8.6절).
9. 명세 안의 충돌이 있다. UC-L09는 진행 중인 응시가 있으면 그 응시를 이어서 조회한다고 적고 API 4장 ⑨는 400 `COMMON_INVALID_STATE`라고 적는다. 응답 DTO의 규칙(엔티티당 `{Entity}Response` 하나)과 ④ ⑦ ⑫ ⑬ ⑲의 개별 응답도 서로 다르다.
10. NEW에 없어서 먼저 있어야 하는 것은 `ClassService`의 강사 지정 확인, 수강 건의 소유와 상태를 확인하는 Service, 수료 판정, 과정의 시험을 읽는 Service, 추출 공통 기능, `SYSTEM` 주체의 실행 수단, JSON 문자열을 목록으로 읽는 기능이다.
11. 과제와 제출은 다른 담당자(`dossier-learning-a.md`)의 범위이다. 이 문서에는 경계만 적었다(7.4절).

## 0. 표기와 읽은 범위

근거는 "약칭 줄"로 적는다. 표기는 `dossier-learning-a.md`와 맞추었다.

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
| NEW-XML | `D:\50_dev\52_repos_npb\261215_example\basic-modern-onetime-peek\src\main\resources\mapper\` 아래 |
| NEW-스키마 | `D:\50_dev\52_repos_npb\261215_example\basic-modern-onetime-peek\src\main\resources\db\schema-h2.sql` (`schema.sql`과는 `CHOICES_JSON`, `BEFORE_DATA`의 타입만 다르다) |
| NEW-TEST | `D:\50_dev\52_repos_npb\261215_example\basic-modern-onetime-peek\src\test\java\com\example\lms\` 아래 |
| NOTES | `C:\Users\wharu\AppData\Local\Temp\claude\s\873004704476\scratchpad\peek\` 아래 |

읽은 것

- API 1장(1~168), 3장 ③(641~666)과 ⑬의 응답, 4장의 표(889~908)와 ⑧~⑬(1007~1077), 5장의 표(1122~1167)와 ④~⑪(1197~1279), ⑱ ⑲(1362~1390), ㉕(1447~1469, 작성 응답의 관례 비교용), 6.1~6.5(1528~1607), 7장(1759~1777), 8장(1781~1796).
- UC-L08~L13(477~547), UC-M02, M03(587~609), UC-M07, M08(647~669), UC-M11~M13(695~729), UC-M24(851~861), UC-E01(211~221).
- ENT 3.3.24~3.3.27(403~470), 3.3.17 `CLASS_STAFF`. SYS 4장의 표(205~355).
- NEW의 스키마, `notice` 전체(Controller, Service, DTO, 엔티티, 매퍼와 XML, 메시지), `classes`, `security`, `common`(error, paging, validation, web, util), `LmsApplication`, `build.gradle`, `application.yml`(설정 키만. 비밀번호와 JWT 시크릿은 읽지 않았다), 테스트의 `ServiceTestConfig`, `NoticeServiceTest`의 앞부분과 도우미, `NoticeE2ETest`의 앞부분, `ErrorCodeTest`, 나머지 테스트의 메서드 목록.
- V2 `learning`의 `ExamService`, `ExamAttemptService`, `ExamGrader`, `ExamExpiryJob`, `ExamCompletionCondition`, `LearningAccess`, `LearningCurriculumCopier` 전부, 두 Controller, 시험에 관한 DTO와 엔티티, 매퍼 4개와 XML. `common`의 `QuestionRules`, `ChoicesJson`, `QuestionType`, `CsvFiles`, `PageRequest`, `ErrorCode`, `ApiException`. `security/Access`, `classes`의 `ClassAccess`, `CompletionService`, `CompletionCondition`, `CurriculumCopier`, `EnrollmentMapper`와 `findLatest`, `Enrollment`. `scripts/smoke.py`의 시험 부분(504~519, 604~672, 838~923).
- NOTES의 `RULES.md`, `ORCHESTRATION.md`(잠정 설계 방향), `test_table.py`와 `testlist-00-notice.txt`(기능 목록의 형식), `dossier-learning-a.md`(요약, 7절, 8절)와 `dossier-classes.md`의 요약(둘 다 작성 중이었다).

확인하지 못한 것

- 아무것도 실행하지 않았다. H2에서 SQL이 동작하는지, 스프링의 메서드 보안이 인증 정보 없이 어떻게 반응하는지는 코드와 주석으로만 판단했다.
- `PORTING-GUIDE.md`와 `cookbook.md`는 NOTES에 아직 없었다. 8절의 제안은 CLAUDE.md, 공지 모듈, `ORCHESTRATION.md` 42~50줄의 잠정 방향에 맞춘 것이다.
- API 2장(개발 시험, 과정 시험)은 ⑳ 문항 규칙(452~467)이 5장 ⑦과 같다는 것만 확인했다.
- `ON CONFLICT ... DO UPDATE`, 불리언을 집계하는 함수, `SELECT ... FOR UPDATE`가 H2(PostgreSQL 모드)에서 PostgreSQL과 같게 동작하는지 확인하지 않았다(8.6절 11, 15, 16번). 목록의 항목에 붙인 검증의 오류 `field`가 어떻게 응답되는지도 확인하지 않았다(8.6절 5번).
- `dossier-learning-a.md`는 9절까지 작성된 상태에서 7절과 8절을 대조했다(10절은 아직 없었다). 다른 도시에는 요약과 일부만 읽었다.
- 유스케이스와 API의 대응, API별로 필요한 자리는 명세에 표가 없어 추론했다(10.2절).

## 1. API 목록

접근 범위의 "전체"는 `COURSE_MANAGER` 역할의 보유(API 1548), "담당"은 `CLASS_STAFF`의 지정(운영자 자리, 강사 자리), "본인"은 본인의 수강 건이다. 자리의 구분은 API 1542와 6.4(1597, 1598)에서 추론했다(10절 2번). 관련 유스케이스는 API가 장 단위로만 적으므로(908, 1167) API별 대응은 내가 유스케이스의 내용으로 연결했다. ㉝ ㉞ → UC-M24만 명세(1167)에 직접 적혀 있다.

| 번호 | 메서드와 경로 | 권한 코드 | 접근 범위 | 성공 | 유스케이스 | v2 Controller → Service | 명세의 줄 |
|---|---|---|---|---|---|---|---|
| 4장 ⑧ | GET `/classes/{classId}/exams` | `exam:read` | 본인(그 차수를 `ENROLLED` 또는 `COMPLETED`로 수강), 담당(운영자 또는 강사), 전체 | 200 | UC-L08, UC-M08 | `ExamController.list`(V2 learning/rest/ExamController.java 38) → `ExamService.list`(55~61) | 표 898, 1007~1013 |
| 4장 ⑨ | POST `/exams/{examId}/exam-attempts` | `exam_attempt:create` | 본인(요청의 `enrollmentId`가 본인의 수강 건이고 시험이 그 차수의 것) | 201 | UC-L09 | `ExamAttemptController.start`(43) → `ExamAttemptService.start`(74~106) | 표 899, 1015~1032 |
| 4장 ⑩ | GET `/exam-attempts/{examAttemptId}` | `exam_attempt:read` | 본인(응시의 수강 건이 본인의 것) | 200 | UC-L09, UC-L10 | `ExamAttemptController.attempt`(69) → `ExamAttemptService.get`(108~117) | 표 900, 1034~1039 |
| 4장 ⑪ | PUT `/exam-attempts/{examAttemptId}/exam-answers/{examQuestionId}` | `exam_attempt:update` | 본인 | 204 | UC-L10 | `saveAnswer`(74) → `saveAnswer`(119~146) | 표 901, 1041~1050 |
| 4장 ⑫ | POST `/exam-attempts/{examAttemptId}/submit` | `exam_attempt:submit` | 본인 | 200 | UC-L11(종료 시각이 지났으면 UC-L13) | `submit`(81) → `submit`(149~158) → `ExamGrader.submit`(42~85) | 표 902, 1052~1067 |
| 4장 ⑬ | GET `/exam-attempts/{examAttemptId}/result` | `exam_attempt:read` | 본인, 담당(운영자 또는 강사), 전체 | 200 | UC-L12, UC-M07 | `result`(86) → `result`(161~190) | 표 903, 1069~1077 |
| 5장 ④ | POST `/classes/{classId}/exams` | `exam:create` | 담당(운영자) | 201 | UC-M02 | `ExamController.create`(43) → `ExamService.create`(63~78) | 표 1129, 1197~1208 |
| 5장 ⑤ | PUT `/exams/{examId}` | `exam:update` | 담당(운영자) | 200 | UC-M02 | `update`(49) → `update`(80~103) | 표 1130, 1210~1222 |
| 5장 ⑥ | DELETE `/exams/{examId}` | `exam:delete` | 담당(운영자) | 204 | UC-M02 | `delete`(54) → `delete`(105~111) | 표 1131, 1224~1227 |
| 5장 ⑦ | POST `/exams/{examId}/exam-questions` | `exam:update` | 담당(운영자) | 201 | UC-M03 | `createQuestion`(65) → `createQuestion`(123~135) | 표 1132, 1229~1244 |
| 5장 ⑧ | PUT `/exams/{examId}/exam-questions/{examQuestionId}` | `exam:update` | 담당(운영자) | 200 | UC-M03 | `updateQuestion`(72) → `updateQuestion`(137~150) | 표 1133, 1246~1255 |
| 5장 ⑨ | DELETE `/exams/{examId}/exam-questions/{examQuestionId}` | `exam:update` | 담당(운영자) | 204 | UC-M03 | `deleteQuestion`(78) → `deleteQuestion`(152~158) | 표 1134, 1257~1260 |
| 5장 ⑩ | GET `/exams/{examId}/exam-attempts` | `exam_attempt:read` | 담당(운영자 또는 강사), 전체 | 200 | UC-M07 | `ExamAttemptController.attempts`(49) → `ExamAttemptService.listByExam`(194~204) | 표 1135, 1262~1270 |
| 5장 ⑪ | GET `/exams/{examId}/exam-questions` | `exam:read` | 담당(운영자 또는 강사), 전체 | 200 | UC-M03, UC-M12(채점할 때 문항 확인) | `ExamController.questions`(60) → `ExamService.questions`(116~121) | 표 1136, 1272~1279 |
| 5장 ⑱ | GET `/exams/{examId}/exam-answers` | `exam_answer:read` | 담당(운영자 또는 강사), 전체. API의 표에는 범위 표기가 없고 SYS 316이 "담당, 전체"라고 적는다 | 200 | UC-M11 | `essayAnswers`(59) → `essayAnswers`(206~216) | 표 1143, 1362~1370 |
| 5장 ⑲ | POST `/exam-answers/{examAnswerId}/grade` | `exam_answer:grade` | 담당(강사로 지정된 차수. API 1542) | 200 | UC-M12 | `grade`(91) → `grade`(218~243) → `ExamGrader.confirmIfGraded`(92~109) | 표 1144, 1372~1390 |
| 5장 ㉝ | GET `/exams/{examId}/exam-attempts/export` | `exam_attempt:export` | 담당(운영자 또는 강사), 전체(SYS 331) | 200 | UC-M24 | `exportAttempts`(54) → `exportAttempts`(246~260) | 표 1158, 상세 없음(공통 126~145) |
| 5장 ㉞ | GET `/exams/{examId}/exam-answers/export` | `exam_answer:export` | 담당(운영자 또는 강사), 전체(SYS 332) | 200 | UC-M24 | `exportAnswers`(64) → `exportAnswers`(263~276) | 표 1159, 상세 없음(공통 126~145) |

API가 아닌 것

| 항목 | 명세 | 유스케이스 | v2 |
|---|---|---|---|
| 시험 만료 자동 제출, 자동 채점(시스템 처리) | API 7.3(1773), 4장 ⑫ 처리 4(1067) | UC-L13 | `ExamExpiryJob.submitExpiredAttempts`(V2 learning/service/ExamExpiryJob.java 24~40) → `ExamGrader.findExpired`(112~115), `ExamGrader.submit`(42~85) |
| 수료 판정에 시험 조건을 제공 | API 7.1 ③(1765) | UC-M13 | `ExamCompletionCondition.progress`(V2 learning/service/ExamCompletionCondition.java 25~29) |
| 차수 개설 시 시험과 문항의 복제 | API 3장 ③ 처리 2, 3(665, 666), 응답 `copied`(657) | UC-E01 | `LearningCurriculumCopier.copyFromCourse`의 시험 부분(V2 learning/service/LearningCurriculumCopier.java 64~90) |
| 수강 응답의 `examPassed`, `examTotal` | API 3장 ⑬의 `EnrollmentResponse`(805) | UC-E08, E09 | `ExamCompletionCondition` → `CompletionService.stats`(V2 classes/service/CompletionService.java 35~45) → `EnrollmentService`(273~284) |

SYS 207은 표의 접근 범위를 "그 API를 쓸 수 있는 역할의 범위 유형"이라고 정의한다. 그래서 "담당"만 적힌 API(④~⑨, ⑲)는 그 권한을 가진 기본 역할이 담당 유형뿐이라는 뜻이며, 전체 범위 역할(`COURSE_MANAGER`)을 가진 사용자가 다른 역할로 그 권한까지 가지면 모든 차수에 쓸 수 있다고 읽는 것이 API 1602("두 역할을 함께 가지면 모든 차수를 개설하고 운영한다")와 일치한다. 다만 ⑲는 API 1542가 "강사로 지정된 차수에만 허용한다"고 적어 해석이 갈린다(10절 2번).

## 2. API별 명세 요약

공통(API 1.1~1.3)

- 모든 API는 401 `COMMON_UNAUTHENTICATED`(94), 403 `COMMON_FORBIDDEN`(`details.permission`, 95), 404 `COMMON_NOT_FOUND`(찾으려던 대상의 ID, 대상이 없을 때와 범위 밖일 때가 같은 응답, 97), 400 `COMMON_VALIDATION_FAILED`(`errors[]`의 `field`, `value`, `code`, `reason`)를 공통으로 갖는다. 아래에는 그 API의 고유 오류만 적는다.
- 고유 오류 `EXAM_NOT_OPEN`, `EXAM_ATTEMPT_LIMIT_EXCEEDED`, `EXAM_ATTEMPT_EXPIRED`, `ENROLLMENT_NOT_ENROLLED`, `COMMON_INVALID_STATE`는 모두 400이고 명세의 `details` 칸은 "-"이다(77, 84, 87~89). 409는 쓰지 않는다.
- 요청의 일시는 오프셋을 포함한 ISO 8601, 응답의 일시는 UTC이다. ID는 UUID이고 형식이 올바르지 않으면 400이다(13).
- 학습자 API는 요청에 `userId`를 받지 않는다(14). PUT은 전체 교체이다(19). 채점과 제출 같은 상태 변경 동작은 POST이다(20).
- 목록의 `page`는 기본 0, `size`는 기본 20(1~100), `sort`는 `필드,asc|desc`이고 API마다 허용하는 필드만 받는다(25~43).

### 4장 ⑧ 시험 목록 (API 1007~1013)

- 요청: 경로 `classId`. 쿼리는 없다(페이지와 정렬이 없다).
- 응답: `ExamResponse[]`(배열이다. `PageResponse`가 아니다). `id`, `classId`, `title`, `timeLimitMin`, `passScore`, `maxAttempts`, `required`, `openAt`, `closeAt`, `ungradedAnswerCount`(미채점 서술형 수), `myAttempt{attemptCount, bestScore(null 가능), passed(null 가능), canAttempt}`(학습자가 아니면 null).
- 고유 오류: 404 `COMMON_NOT_FOUND` — 수강 중(`ENROLLED`, `COMPLETED`)이 아닌 학습자, 담당이 아닌 운영자, 강사(1013).
- 처리: 명세에 처리 항이 없다. 목록의 순서, `canAttempt`와 `bestScore`의 정의, 학습자에게 응답하는 `ungradedAnswerCount`의 값이 적혀 있지 않다. v2의 정의는 4.10절에 적었다.
- 관련 규칙: 호출자 기준 필드(`myAttempt`)는 호출자에게 해당하는 기록이 없으면 null이다(18). 담당 차수의 시험 목록도 이 API를 사용한다(1165). 여러 번 응시했으면 한 번이라도 합격하면 합격이다(1076, UC 535).

### 4장 ⑨ 응시 시작 (API 1015~1032)

- 요청: `enrollmentId`(필수, uuid). 본인의 수강 등록이고 `ENROLLED` 상태여야 한다(1018).
- 응답(201): `ExamAttemptResponse` — `id`, `examId`, `enrollmentId`, `userId`, `userName`, `attemptNo`, `status`, `score`(null 가능), `passed`(null 가능), `startedAt`, `expiresAt`, `submittedAt`(null 가능). `questions[]` — `id`, `type`, `question`, `choices[]`, `points`, `sortOrder`(정답 제외).
- 고유 오류: 400 `EXAM_NOT_OPEN`(응시 기간 밖), 400 `ENROLLMENT_NOT_ENROLLED`(수강 상태가 `ENROLLED`가 아님), 400 `EXAM_ATTEMPT_LIMIT_EXCEEDED`(응시 횟수 초과), 400 `COMMON_INVALID_STATE`(진행 중인 응시가 있음).
- 처리: ① 응시 기간(`open_at <= now < close_at`), `max_attempts`, 진행 중인 응시가 없음을 검증한다. ② `expires_at = LEAST(started_at + time_limit_min, close_at)`을 계산한다.
- 유스케이스와 다른 점: UC-L09의 대안 흐름(UC 497)은 "진행 중인 응시가 있으면 그 응시를 이어서 보여준다"이다(10절 1번).

### 4장 ⑩ 응시 정보 (API 1034~1039)

- 요청: 경로 `examAttemptId`.
- 응답: `ExamAttemptResponse`(⑨와 같은 필드), `questions[]`(⑨와 같은 필드, 정답 제외), `savedAnswers[]` — `examQuestionId`, `answerText`.
- 고유 오류와 처리: 적혀 있지 않다. 제출한 뒤의 응시도 조회되는지 적혀 있지 않다(v2는 상태와 관계없이 반환한다).

### 4장 ⑪ 답안 임시 저장 (API 1041~1050)

- 요청: 경로 `examAttemptId`, `examQuestionId`. 본문은 전체 교체이고 `answerText`(필수)이다. `MULTIPLE`은 선택지 번호(1~선택지 수), `SHORT`는 1~500자, `ESSAY`는 1~5,000자이다.
- 응답: 204.
- 고유 오류: 400 `COMMON_VALIDATION_FAILED`(답안의 형식, 범위 오류), 400 `COMMON_INVALID_STATE`(`IN_PROGRESS`가 아님), 400 `EXAM_ATTEMPT_EXPIRED`(제한 시간 만료, `now > expires_at`).
- 처리: 적혀 있지 않다. 그 문항이 그 응시의 시험에 속하지 않을 때의 응답이 적혀 있지 않다(v2는 404).

### 4장 ⑫ 제출 (API 1052~1067)

- 요청: 경로 `examAttemptId`. 본문은 없다.
- 응답(200): `examAttemptId`, `status`(`SUBMITTED` 또는 `GRADED`), `score`(0~100 백분율, 확정 전 null), `passed`(확정 전 null).
- 고유 오류: 400 `COMMON_INVALID_STATE`(이미 제출함).
- 처리: ① 객관식과 단답은 자동 채점한다. ② 서술형이 없으면 `FLOOR(획득점수 * 100 / 총배점)`로 환산해 `GRADED`로 확정하고 `passed = (score >= pass_score)`를 기록한 뒤 수료 조건을 재검사한다. ③ 서술형이 있으면 `SUBMITTED`로 두고 강사 채점(5장 ⑲) 후 확정한다. ④ 만료 시각이 지난 뒤 제출 요청이 오면 오류 없이 만료 시점까지 저장된 답안으로 즉시 자동 제출, 채점한다. 미제출 만료 건은 배치가 같은 로직으로 처리한다.

### 4장 ⑬ 결과 조회 (API 1069~1077)

- 요청: 경로 `examAttemptId`.
- 응답: `attemptNo`, `score`, `passed`, `submittedAt`, `answers[]` — `examQuestionId`, `question`, `answerText`, `correct`, `score`, `points`, `feedback`.
- 고유 오류: 적혀 있지 않다. 아직 제출하지 않은 응시의 결과를 요청했을 때의 응답이 없다(v2는 400).
- 처리: ① 여러 번 응시했으면 한 번이라도 합격하면 합격이다. ② 정답 공개 범위는 시험 정책으로 정한다(정책을 담는 필드는 `EXAM`에 없다. 10절 15번).
- 유스케이스: 서술형 채점이 끝나지 않았으면 채점 중이라고 안내한다(UC 533). 응답으로는 `score`, `passed`가 null인 것으로 구분한다.

### 5장 ④ 시험 등록 (API 1197~1208)

- 요청: 경로 `classId`. `title`(필수, 1~200자), `timeLimitMin`(필수, 1~300), `passScore`(필수, 0~100 백분율), `maxAttempts`(필수, 1~10), `required`(선택, 기본 true), `openAt`, `closeAt`(필수, `openAt < closeAt`).
- 응답(201): `examId`.
- 고유 오류: 적혀 있지 않다(범위 오류는 공통 400).
- 처리: 적혀 있지 않다. 차수의 상태(준비 상태, 오픈, 마감)에 따른 제약이 없다.

### 5장 ⑤ 시험 수정 (API 1210~1222)

- 요청: 경로 `examId`. 본문은 ④와 같은 필드의 전체 교체이다.
- 응답(200): `ExamResponse`.
- 고유 오류: 400 `COMMON_INVALID_STATE` — 응시 기록이 있는 시험의 제한 시간, 합격 점수, 최대 응시 횟수, 필수 여부 변경.
- 처리: 응시 기록이 있는 시험은 `title`과 `closeAt`(연장만)만 수정할 수 있다. 이 문장대로면 `openAt`의 변경과 `closeAt`의 단축도 같은 오류이다(고유 오류의 설명에는 네 항목만 있다). v2는 처리 문장대로 구현했다(V2 learning/service/ExamService.java 87~90).

### 5장 ⑥ 시험 삭제 (API 1224~1227)

- 응답: 204. 고유 오류: 400 `COMMON_INVALID_STATE`(응시 기록이 있는 시험). 문항을 함께 삭제한다는 문장은 없다(v2는 문항을 먼저 삭제한다. FK `FK_EXAM_QUESTION_EXAM_ID`가 있어 순서가 필요하다).

### 5장 ⑦ 문항 등록 (API 1229~1244)

- 요청: 경로 `examId`. `type`(필수: `MULTIPLE`, `SHORT`, `ESSAY`), `question`(필수, 1~2,000자), `choices`(`MULTIPLE`일 때 필수, 2~10개, 각 1~500자), `answer`(`MULTIPLE`, `SHORT`일 때 필수. `MULTIPLE`은 1~선택지 수, `SHORT`는 1~500자), `points`(필수, 1~100), `sortOrder`(필수, 1 이상, 시험 안에서 중복 불가).
- 응답(201): `examQuestionId`.
- 고유 오류: 400 `COMMON_VALIDATION_FAILED`(`sortOrder` 중복), 400 `COMMON_INVALID_STATE`(응시 기록이 있는 시험).

### 5장 ⑧ 문항 수정 (API 1246~1255), ⑨ 문항 삭제 (API 1257~1260)

- ⑧ 요청: ⑦과 같은 필드의 전체 교체. 응답(200): `ExamQuestionResponse`. 고유 오류: 400 `COMMON_INVALID_STATE`(응시 기록이 있는 시험). `sortOrder` 중복은 ⑧의 고유 오류에 적혀 있지 않지만 ⑦의 필드 규칙을 그대로 쓰므로 같은 400이다.
- ⑨ 응답: 204. 고유 오류: 400 `COMMON_INVALID_STATE`(응시 기록이 있는 시험).
- 경로의 `examQuestionId`가 그 시험의 문항이 아닐 때의 응답은 적혀 있지 않다(v2는 404).

### 5장 ⑩ 시험 응시 현황 (API 1262~1270)

- 요청: 경로 `examId`. 쿼리 `status`(선택, `AttemptStatus`), `keyword`(선택, 1~50자, 이름), `page`, `size`, `sort`(`submittedAt`, `score`).
- 응답: `PageResponse<ExamAttemptResponse>`(4장 ⑨와 같은 필드, `questions` 제외).
- 기본 정렬이 적혀 있지 않다(v2는 `submittedAt,desc`).

### 5장 ⑪ 시험 문항 목록 (API 1272~1279)

- 응답: `ExamQuestionResponse[]`(배열) — `id`, `examId`, `type`, `question`, `choices`, `answer`, `points`, `sortOrder`.
- 처리: ① 학습자용 응시 조회(4장 ⑩)와 달리 정답(`answer`)을 포함한다. ② 담당 범위의 운영자, 강사와 전체 범위 역할만 조회할 수 있다.

### 5장 ⑱ 서술형 답안 목록 (API 1362~1370)

- 요청: 경로 `examId`. 쿼리 `graded`(선택: false면 채점 대기만, true면 채점 완료만, 생략하면 전체), `page`, `size`, `sort`(`answeredAt`).
- 응답: `PageResponse<ExamAnswerResponse>` — `examAnswerId`, `examAttemptId`, `userName`, `examQuestionId`, `question`, `answerText`, `points`, `score`(null 가능), `answeredAt`. `ESSAY` 문항의 답안만 대상이다.
- 진행 중인 응시의 답안을 포함하는지, 기본 정렬이 무엇인지 적혀 있지 않다(v2는 진행 중인 응시를 제외하고 `answeredAt,asc`).

### 5장 ⑲ 서술형 채점 (API 1372~1390)

- 요청: 경로 `examAnswerId`. `score`(필수, 0~문항의 `points`), `feedback`(선택, 0~2,000자).
- 응답(200): `examAnswerId`, `score`(부여 점수), `attemptScore`(응시 총점. 모든 서술형의 채점이 끝났을 때만, 아니면 null), `attemptStatus`.
- 고유 오류: 400 `COMMON_VALIDATION_FAILED`(점수 범위 오류), 400 `COMMON_INVALID_STATE`(`ESSAY`가 아닌 문항, 응시가 아직 제출되지 않음).
- 처리: ① 응시의 모든 `ESSAY` 문항이 채점되면 총점을 백분율(0~100)로 계산해 `EXAM_ATTEMPT.score`, `passed`, `status = GRADED`를 확정한다. ② 확정 후 수료 조건을 재검사하고 학습자에게 결과 알림을 발송한다.
- 이미 채점한 답안을 다시 채점할 수 있는지 적혀 있지 않다(v2는 허용한다). 채점자는 `EXAM_ANSWER.graded_by`에 남고(ENT 466), 담당자가 변경되어도 과거의 채점 기록은 유지한다(API 3장 ⑦ 처리 2, 727).

### 5장 ㉝ 응시, 점수 추출, ㉞ 문항별 답안 추출 (API 1158, 1159, 공통 126~145)

- 상세 절이 없다(5장의 상세는 ㉙에서 ㊱으로 건너뛴다). 요청과 응답은 1.5를 따른다(1167).
- 요청: 경로 `examId`. 쿼리 `format`(선택: `xlsx`(기본), `csv`), 해당 목록 API와 같은 필터(페이지는 적용하지 않는다). ㉝의 목록 API는 ⑩(`status`, `keyword`)이다. ㉞는 대응하는 목록이 ⑱(`graded`)인지 적혀 있지 않다.
- 응답: 파일(`Content-Disposition: attachment`).
- 고유 오류: 400 `COMMON_VALIDATION_FAILED`(서버 상한(예: 50,000건) 초과).
- 처리: 대량 추출은 감사 로그를 남긴다(144). 파일의 열은 적혀 있지 않다.

## 3. 엔티티와 테이블

네 테이블 모두 NEW의 스키마에 있다. NEW-스키마의 첫 줄은 "엔티티 정의서에서 생성한다(scripts/gen_persistence.py). 직접 수정하지 않는다."이다. 컬럼은 ENT와 일치한다. 이 범위에는 이력 테이블이 없다.

### 3.1 EXAM (NEW-스키마 367~380, ENT 403~419)

| 컬럼 | 타입 | Null | 기본값 | 설명 |
|---|---|---|---|---|
| `ID` | UUID | N | - | 식별자 |
| `CLASS_ID` | UUID | N | - | 차수. FK `FK_EXAM_CLASS_ID`(617) |
| `TITLE` | VARCHAR(200) | N | - | 제목 |
| `TIME_LIMIT_MIN` | INTEGER | N | - | 제한 시간(분, 1~300) |
| `PASS_SCORE` | INTEGER | N | - | 합격 점수(0~100 백분율) |
| `MAX_ATTEMPTS` | INTEGER | N | 1 | 최대 응시 횟수(1~10) |
| `REQUIRED` | BOOLEAN | N | TRUE | 수료 조건 포함 여부(합격 필요) |
| `OPEN_AT` | TIMESTAMP WITH TIME ZONE | N | - | 응시 시작 일시 |
| `CLOSE_AT` | TIMESTAMP WITH TIME ZONE | N | - | 응시 종료 일시 |
| `CREATED_AT` | TIMESTAMP WITH TIME ZONE | N | CURRENT_TIMESTAMP | 생성 일시 |
| `UPDATED_AT` | TIMESTAMP WITH TIME ZONE | N | CURRENT_TIMESTAMP | 수정 일시 |

제약: PK(`ID`). 인덱스가 없다(`ASSIGNMENT`에는 `IX_ASSIGNMENT_1 (CLASS_ID, REQUIRED)`가 있지만 `EXAM`에는 `CLASS_ID`의 인덱스가 없다). 상태 컬럼이 없다. 시험이 응시할 수 있는 상태인지는 `OPEN_AT`, `CLOSE_AT`과 현재 시각으로 판단한다.

### 3.2 EXAM_QUESTION (NEW-스키마 383~395, ENT 421~435)

| 컬럼 | 타입 | Null | 기본값 | 설명 |
|---|---|---|---|---|
| `ID` | UUID | N | - | 식별자 |
| `EXAM_ID` | UUID | N | - | 시험. FK `FK_EXAM_QUESTION_EXAM_ID`(618) |
| `TYPE` | VARCHAR(20) | N | - | `MULTIPLE`, `SHORT`, `ESSAY` |
| `QUESTION` | TEXT | N | - | 문항 |
| `CHOICES_JSON` | VARCHAR(H2), JSONB(`schema.sql` 388) | Y | - | 선택지(`MULTIPLE`). 문자열 목록의 JSON |
| `ANSWER` | VARCHAR(500) | Y | - | 정답(`MULTIPLE`은 선택지 번호의 문자열, `SHORT`는 정답 문자열) |
| `POINTS` | INTEGER | N | - | 배점(1~100) |
| `SORT_ORDER` | INTEGER | N | - | 정렬 순서 |
| `CREATED_AT` | TIMESTAMP WITH TIME ZONE | N | CURRENT_TIMESTAMP | 생성 일시 |

제약: PK(`ID`), `UNIQUE (EXAM_ID, SORT_ORDER)`(394). `UPDATED_AT`이 없다. `CHOICES_JSON`은 PostgreSQL에서 JSONB이고 JDBC URL의 `stringtype=unspecified`(NEW `application.yml` 59)로 문자열을 그대로 저장한다(공지 이력의 `BEFORE_DATA`와 같은 방식).

### 3.3 EXAM_ATTEMPT (NEW-스키마 398~415, ENT 437~453)

| 컬럼 | 타입 | Null | 기본값 | 설명 |
|---|---|---|---|---|
| `ID` | UUID | N | - | 식별자 |
| `EXAM_ID` | UUID | N | - | 시험. FK(619) |
| `ENROLLMENT_ID` | UUID | N | - | 수강 등록. FK(620). 응시자는 수강 건으로만 알 수 있다(`USER_ID` 컬럼이 없다) |
| `ATTEMPT_NO` | INTEGER | N | - | 응시 회차(1부터) |
| `SCORE` | INTEGER | Y | - | 점수(0~100 백분율). 확정 전 NULL |
| `PASSED` | BOOLEAN | Y | - | 합격 여부. 확정 전 NULL |
| `STATUS` | VARCHAR(20) | N | 'IN_PROGRESS' | `IN_PROGRESS`, `SUBMITTED`, `GRADED` |
| `STARTED_AT` | TIMESTAMP WITH TIME ZONE | N | - | 시작 일시 |
| `EXPIRES_AT` | TIMESTAMP WITH TIME ZONE | N | - | 종료 일시(`LEAST(started_at + time_limit_min, close_at)`) |
| `SUBMITTED_AT` | TIMESTAMP WITH TIME ZONE | Y | - | 제출 일시(만료 자동 제출 포함) |
| `UPDATED_AT` | TIMESTAMP WITH TIME ZONE | N | CURRENT_TIMESTAMP | 수정 일시 |

제약: PK(`ID`), `UNIQUE (EXAM_ID, ENROLLMENT_ID, ATTEMPT_NO)`(411), `IX_EXAM_ATTEMPT_1 (ENROLLMENT_ID, EXAM_ID, PASSED)`(414, 수료 조건의 조회용), `IX_EXAM_ATTEMPT_2 (STATUS, EXPIRES_AT)`(415, 배치의 대상 조회용). `CREATED_AT`이 없다.

### 3.4 EXAM_ANSWER (NEW-스키마 418~431, ENT 455~470)

| 컬럼 | 타입 | Null | 기본값 | 설명 |
|---|---|---|---|---|
| `ID` | UUID | N | - | 식별자 |
| `ATTEMPT_ID` | UUID | N | - | 시험 응시. FK(621) |
| `QUESTION_ID` | UUID | N | - | 시험 문항. FK(622) |
| `ANSWER_TEXT` | TEXT | Y | - | 답안 |
| `CORRECT` | BOOLEAN | Y | - | 정답 여부(객관식, 단답). 서술형은 NULL |
| `SCORE` | INTEGER | Y | - | 문항 점수. 채점 전 NULL |
| `FEEDBACK` | TEXT | Y | - | 서술형 피드백 |
| `GRADED_BY` | UUID | Y | - | 서술형 채점자(강사). FK → `USERS`(623) |
| `ANSWERED_AT` | TIMESTAMP WITH TIME ZONE | N | CURRENT_TIMESTAMP | 답안 저장 일시 |
| `UPDATED_AT` | TIMESTAMP WITH TIME ZONE | N | CURRENT_TIMESTAMP | 수정 일시 |

제약: PK(`ID`), `UNIQUE (ATTEMPT_ID, QUESTION_ID)`(430). 채점 일시의 컬럼은 없다(`UPDATED_AT`만 있다).

### 3.5 상태 enum과 상태 전이

- `QuestionType`: `MULTIPLE`, `SHORT`, `ESSAY`(API 1792). 개발 시험 문항, 과정 시험 문항, 시험 문항이 함께 쓴다.
- `AttemptStatus`: `IN_PROGRESS`, `SUBMITTED`, `GRADED`(API 1793).

| 전이 | 일어나는 때 | 명세 | v2 |
|---|---|---|---|
| (없음) → `IN_PROGRESS` | 응시 시작 | API 1031~1032 | `ExamAttemptService.start`(V2 learning/service/ExamAttemptService.java 96~104) |
| `IN_PROGRESS` → `SUBMITTED` | 제출, 만료 뒤의 제출 요청, 배치의 자동 제출. 채점을 기다리는 서술형 답안이 있을 때 이 상태에 머문다 | API 1066, 1773 | `ExamGrader.submit`(V2 learning/service/ExamGrader.java 79~81) |
| `IN_PROGRESS` → `GRADED` | 채점을 기다리는 서술형 답안이 없는 응시의 제출. v2는 같은 트랜잭션에서 `SUBMITTED`로 저장한 뒤 곧바로 `GRADED`로 다시 저장한다 | API 1065, 1773 | `ExamGrader.submit` 82~84 → `confirmIfGraded` 103~106 |
| `SUBMITTED` → `GRADED` | 응시의 모든 서술형 답안이 채점된 때 | API 1389 | `ExamAttemptService.grade` 240 → `confirmIfGraded` |
| `GRADED` → `GRADED`(점수 다시 계산) | 확정된 응시의 서술형을 다시 채점한 때. 명세에 없다 | - | `grade`가 `GRADED`를 막지 않는다(229~231은 `IN_PROGRESS`만 막는다) |

되돌아가는 전이는 없다. 시험에는 상태가 없다.

### 3.6 이 범위가 읽는 다른 테이블

- `CLASS_STAFF`(NEW-스키마 243~252): PK `(CLASS_ID, USER_ID, STAFF_ROLE)`, `IX_CLASS_STAFF_1 (USER_ID, STAFF_ROLE)`. 담당 판단에 쓴다. NEW는 `ClassService.isOperator`로 묻는다.
- `ENROLLMENT`: `USER_ID`(응시자), `CLASS_ID`, `STATUS`. 본인 판단, 응시 시작의 상태 확인, 응시자 이름의 조인 경로이다. PostgreSQL에서만 `UX_ENROLLMENT_ACTIVE (USER_ID, CLASS_ID) WHERE STATUS IN ('APPLIED', 'WAITING', 'ENROLLED')`가 있다(NEW `resources/db/schema-postgresql.sql` 3). 그래서 한 사용자가 한 차수에 `COMPLETED`인 수강 건과 `ENROLLED`인 수강 건을 함께 가질 수 있다.
- `USERS`: 응시자 이름(`NAME`), 채점자(`GRADED_BY`).
- `CLASS`: 시험의 소속 차수. v2는 차수의 `START_DATE`, `END_DATE`로 복제한 시험의 기본 일정을 정한다.
- `COURSE_EXAM`(NEW-스키마 169~179), `COURSE_EXAM_QUESTION`(182~193): 차수 개설 때 복제하는 원본이다.

### 3.7 v2 엔티티 클래스와 다른 점

| 항목 | v2 | NEW의 기준 |
|---|---|---|
| 클래스 이름 | `Exam`, `ExamQuestion`, `ExamAttempt`, `ExamAnswer`(V2 learning/repository/entity) | `ExamEntity`처럼 `{이름}Entity` |
| 일시의 타입 | `OffsetDateTime` | `Instant` |
| 불리언 컬럼 | `is_required`, `is_passed`, `is_correct`(V2 `resources/db/schema-h2.sql` 359~423). 필드는 `required`, `passed`, `correct`이고 `resultMap`으로 맞춘다 | 컬럼도 `REQUIRED`, `PASSED`, `CORRECT`. `resultType`만 쓴다(`map-underscore-to-camel-case`, NEW `application.yml` 30) |
| 조인 결과 | `ExamAttemptRow extends ExamAttempt`(+`userId`, `userName`), `ExamAnswerRow extends ExamAnswer`(+`userName`, `type`, `question`, `points`, `sortOrder`) | `Row` 접미어를 쓰지 않는다. 표시용 값은 엔티티의 필드로 두거나(`NoticeHistoryEntity.editorName`) 조회 전용 `Entity`를 따로 둔다(상속하지 않는다) |
| 매퍼 | `Optional<T> findById`, `default update`가 수정 일시를 넣고 `updateRow`를 부른다, `find~`, `count~`, `search~` | 엔티티를 그대로 반환(null), default 메서드 없음, `select~`, `insert~`, `update~`, `delete~` |
| 쓰지 않는 매퍼 메서드 | `ExamMapper.findByClassId`, `countByClassId`, `deleteByClassId`, `ExamQuestionMapper.countByExamId`, `ExamAttemptMapper.deleteById`, `findByExamId`, `deleteByExamId`, `findByEnrollmentId`, `countByEnrollmentId`, `deleteByEnrollmentId`, `ExamAnswerMapper.deleteById`, `countByAttemptId`, `deleteByAttemptId`, `findByQuestionId`, `countByQuestionId`, `deleteByQuestionId`(V2 전체에서 호출하는 곳이 없다) | 옮기지 않는다 |
| 엔티티의 기본값 | `ExamAttempt.status = IN_PROGRESS`, `ExamAnswer.answeredAt = now`, `Exam.maxAttempts = 1`, `Exam.required = true`, `id = UuidV7.next()` | `id = UuidV7.next()`는 같다. 나머지는 Service가 넣는 것이 공지의 방식이다(`NoticeService.insert`) |
| 선택지 | `String choicesJson`과 `ChoicesJson.toJson`, `toList`(V2 common/ChoicesJson.java 19~26) | `JsonUtil`에는 `toJson`과 `toMap`만 있다(NEW common/util/JsonUtil.java 22~29). 목록으로 읽는 기능이 필요하다 |

## 4. 업무 규칙

v2의 줄 번호는 따로 적지 않으면 `ExamService`는 V2 learning/service/ExamService.java, `ExamAttemptService`는 V2 learning/service/ExamAttemptService.java, `ExamGrader`는 V2 learning/service/ExamGrader.java의 것이다.

### 4.1 시험의 등록, 수정, 삭제

| 규칙 | 명세 | v2 구현 | 이식할 때 |
|---|---|---|---|
| 입력 범위 | `title` 1~200자, `timeLimitMin` 1~300, `passScore` 0~100, `maxAttempts` 1~10(API 1200~1203) | `ExamCreateRequest`, `ExamUpdateRequest`의 `@NotBlank @Size(max = 200)`, `@NotNull @Min @Max`. 검증은 Controller의 `@Valid` | 요청 DTO의 애너테이션, Service의 `@Valid` |
| 응시 기간 | `openAt < closeAt`(API 1205) | `ExamService.requirePeriod`(167~171). `!openAt.isBefore(closeAt)`이면 `closeAt` 필드의 오류 | `@Ordered(first = "openAt", second = "closeAt", strict = true)`. 사유 코드 `COMMON_ORDERED` |
| `required`의 기본값 | API 요청 시 누락된 경우 true(API 1204) | `getIsRequired() == null \|\| getIsRequired()`(73, 84) | `private boolean required = true;`. 요청 DTO에 `@AllArgsConstructor`를 붙이지 않는다 |
| 응시 기록이 있는 시험의 수정 | `title`과 `closeAt`(연장만)만 수정할 수 있다(API 1219, 1222) | `ExamService.update`(85~93). `examAttemptMapper.countByExamId(examId) > 0`이고 `timeLimitMin`, `passScore`, `maxAttempts`, `required` 가운데 하나라도 다르거나 `openAt`이 다르거나 `closeAt`이 저장된 값보다 빠르면 `INVALID_STATE` | 같은 규칙. 응시 기록은 진행 중인 응시도 포함한다 |
| 삭제 | 응시 기록이 있으면 삭제할 수 없다(API 1227) | `ExamService.delete`(105~111). `requireNoAttempt`(173~177) → `examQuestionMapper.deleteByExamId` → `examMapper.deleteById` | 같은 순서(문항 먼저) |
| 차수의 상태 | 등록, 수정, 삭제의 조건으로 적힌 것이 없다. 3장 ③ 처리 3(API 666)에만 "(DRAFT 상태 또는 응시, 제출 기록이 없을 때)"라는 괄호가 있다 | 차수의 상태를 확인하지 않는다 | 10절 17번 |
| 응답 | 등록은 `examId`(API 1208), 수정은 `ExamResponse`(API 1216) | 등록은 `ExamCreatedResponse{examId}`(77). 수정은 `toResponse(exam, true, null)`(102)이라 `ungradedAnswerCount`를 계산하고 `myAttempt`는 null이다 | 10절 8번 |

### 4.2 문항의 등록, 수정, 삭제

| 규칙 | 명세 | v2 구현 | 이식할 때 |
|---|---|---|---|
| 공통 범위 | `question` 1~2,000자, `points` 1~100, `sortOrder` 1 이상(API 1233, 1236, 1237) | `ExamQuestionCreateRequest`, `ExamQuestionUpdateRequest`: `@NotNull type`, `@NotBlank @Size(max = 2000) question`, `@NotNull @Min(1) @Max(100) points`, `@NotNull @Min(1) sortOrder` | 요청 DTO의 애너테이션 |
| 유형별 필수와 범위 | `choices`는 `MULTIPLE`일 때 필수(2~10개, 각 1~500자), `answer`는 `MULTIPLE`(1~선택지 수), `SHORT`(1~500자)일 때 필수(API 1234~1235) | `QuestionRules.checkQuestion`(V2 common/QuestionRules.java 29~48). `MULTIPLE`: 선택지가 null이 아니고 2~10개이며 각 항목이 비어 있지 않고 500자 이하, 정답은 `Integer.parseInt(trim)`이 1~선택지 수. `SHORT`: 정답이 비어 있지 않고 500자 이하. `ESSAY`: 검사 없음. 위반을 모아 한 번에 반환한다(`validateQuestion` 16~21) | Service 본문의 검증. NEW의 `ApiException.validation`은 필드 하나만 담는다(NEW common/error/ApiException.java 98~106). 사유 코드는 10절 9번 |
| 유형에 필요 없는 값 | 적혀 있지 않다 | `ExamService.apply`(186~194). 선택지는 `MULTIPLE`일 때만 JSON으로 저장하고 아니면 null, 정답은 `ESSAY`면 null이고 아니면 `answer.trim()` | 같은 규칙 |
| `sortOrder` 중복 | 시험 안에서 중복 불가, 400 `COMMON_VALIDATION_FAILED`(API 1237, 1243) | `requireUniqueSortOrder`(179~183). `countByExamIdAndSortOrder > 0`이면 `sortOrder` 필드의 오류. 수정은 값이 변경된 경우에만 검사한다(143~145). DB에도 `UNIQUE (EXAM_ID, SORT_ORDER)`가 있다 | 같은 규칙. 사유 코드가 필요하다 |
| 응시 기록 | 응시 기록이 있으면 등록, 수정, 삭제할 수 없다(API 1244, 1255, 1260, UC 607) | `requireNoAttempt`(173~177) | `ExamExceptions`가 예외를 생성한다 |
| 문항의 소속 | 적혀 있지 않다 | `question(examId, examQuestionId)`(162~165). 그 시험의 문항이 아니면 404 | 404, `details.examQuestionId` |
| 검사 순서 | - | 등록: 접근 → 응시 기록 → 유형 규칙 → 순서 중복(125~128). 수정: 접근 → 문항 소속 → 응시 기록 → 유형 규칙 → 순서 중복(139~145). 삭제: 접근 → 문항 소속 → 응시 기록(154~156) | NEW의 순서(권한, 요청 객체 검증, 데이터 접근, 업무 규칙)로 다시 배열한다 |

### 4.3 응시 시작

v2 `ExamAttemptService.start`(74~106)의 순서는 다음과 같다.

1. 수강 건을 확인한다(76, V2 classes/service/ClassAccess.java 116~131). `LEARNER` 역할이 그 권한을 부여하지 않으면 403, 본인의 수강 건이 아니면 404, 상태가 `ENROLLED`가 아니면 `NOT_ENROLLED`이다.
2. 시험을 조회한다. 없거나 시험의 차수가 수강 건의 차수와 다르면 404이다(77~78).
3. `now < openAt`이거나 `now >= closeAt`이면 `EXAM_NOT_OPEN`이다(80~82). 명세의 `open_at <= now < close_at`(API 1031)과 같다.
4. 그 수강 건의 그 시험 응시를 회차순으로 조회한다(83). 진행 중인 응시가 있고 `now < expiresAt`이면 `INVALID_STATE`이다(86~88). 종료 시각이 지난 채 남은 진행 중 응시는 그 자리에서 자동 제출하고 계속한다(89~90). 이 자동 제출은 명세에 없다(API 1067은 제출 요청과 배치만 적는다).
5. 응시 수가 `maxAttempts` 이상이면 `ATTEMPT_LIMIT_EXCEEDED`이다(93~95). 진행 중이었다가 방금 자동 제출된 응시도 횟수에 포함된다.
6. `attemptNo = 응시 수 + 1`(99), `startedAt = now`(100), `expiresAt`(102~103, 4.8절)을 넣어 저장한다(104). 상태는 엔티티의 기본값 `IN_PROGRESS`이다.
7. 응시와 정답을 뺀 문항을 반환한다(105).

그 밖에 확인한 것

- 합격한 뒤의 재응시를 막는 규칙은 명세에도 v2에도 없다. 횟수가 남으면 다시 응시한다(V2-smoke 656~658은 합격한 뒤에도 `canAttempt`가 true인 것을 기대한다).
- 응시 횟수는 상태와 관계없이 그 수강 건의 그 시험 응시를 모두 센다.
- 문항이 하나도 없는 시험의 응시를 막는 규칙은 없다.

### 4.4 답안 임시 저장

v2 `ExamAttemptService.saveAnswer`(119~146)의 순서는 다음과 같다.

1. 본인의 응시인지 확인한다(122, `myAttempt` 281~288).
2. 상태가 `IN_PROGRESS`가 아니면 `INVALID_STATE`이다(123~125).
3. `now > expiresAt`이면 `ATTEMPT_EXPIRED`이다(126~129). `isAfter`이므로 종료 시각과 같은 시각의 요청은 저장된다. 명세의 `now > expires_at`(API 1050)과 같다.
4. 문항이 그 응시의 시험에 속하지 않으면 404이다(130~131).
5. 유형별 형식을 검사한다(132, V2 common/QuestionRules.java 51~67). `MULTIPLE`은 `Integer.parseInt(trim)`이 1~선택지 수여야 하고, `SHORT`는 500자 이하여야 한다. `ESSAY`의 5,000자와 빈 값은 DTO(`ExamAnswerSaveRequest`의 `@NotBlank @Size(max = 5000)`)가 막는다.
6. 그 응시의 그 문항 답안이 있으면 수정하고 없으면 저장한다(133~145). `answerText.trim()`을 저장하고 `answeredAt`을 현재 시각으로 넣는다.

주의할 점: 객관식 답안은 입력한 문자열을 앞뒤 공백만 제거해 그대로 저장한다. `"02"`나 `"+2"`는 5번의 형식 검사를 통과하지만(`Integer.parseInt`가 2로 읽는다) 채점은 정답 `"2"`와 문자열로 비교하므로(4.5절) 오답이 된다. 이식할 때는 번호를 정규화해 저장하거나 숫자로 비교해야 한다(10절 20번).

### 4.5 제출과 자동 채점

v2 `ExamAttemptService.submit`(149~158)은 본인의 응시인지 확인하고, 상태가 `IN_PROGRESS`가 아니면 `INVALID_STATE`를 던지고(152~154), `examGrader.submit(attempt)`를 부른 뒤(155) `examAttemptId`, `status`, `score`, `passed`를 반환한다(156~157). 종료 시각은 검사하지 않는다. 그래서 종료 시각이 지난 뒤의 제출 요청도 오류 없이 처리된다(API 1067). 종료 시각 뒤에는 답안 저장이 막히므로(4.4절 3번) 저장된 답안은 만료 시점까지의 것이다.

`ExamGrader.submit`(42~85)의 계산은 다음과 같다.

1. 시험의 문항을 정렬 순서로 조회하고(44) 응시의 답안을 문항 ID로 묶는다(45~46).
2. 문항마다 다음을 한다(48~76).
   - 답안 행이 없으면 답이 null인 답안을 생성한다(50~56). 답하지 않은 문항에도 채점 결과를 남기기 위한 것이다. `answered_at`에는 엔티티의 기본값(생성 시각)이 들어간다.
   - `ESSAY`(58~64): 답이 null이거나 공백뿐이면 `score = 0`으로 둔다(60~61). 답이 있으면 점수를 비워 두고 채점 대기로 표시한다(63). `correct`는 넣지 않는다.
   - `MULTIPLE`, `SHORT`(65~70): `correct = 답 != null && 정답 != null && 답.trim().equalsIgnoreCase(정답.trim())`(66~67), `score = correct ? points : 0`(69).
   - 생성한 답안은 저장하고 있던 답안은 수정한다(71~75).
3. `submittedAt`은 현재 시각이 `expiresAt`보다 뒤면 `expiresAt`, 아니면 현재 시각이다(79). 상태를 `SUBMITTED`로 저장한다(80~81).
4. 채점 대기인 서술형 답안이 없으면 확정한다(82~84, 4.7절).

| 규칙 | 명세 | v2 |
|---|---|---|
| 자동 채점의 대상 | 객관식과 단답(API 1064, 1773) | `MULTIPLE`, `SHORT` |
| 정답과 일치하는지의 판정 | 적혀 있지 않다 | 앞뒤 공백을 제거하고 대소문자를 무시한 문자열 비교. 객관식도 번호의 문자열 비교이다 |
| 부분 점수 | 적혀 있지 않다 | 없다. 배점 전부 또는 0점이다 |
| 답하지 않은 문항 | 적혀 있지 않다 | 0점. 답안 행을 생성한다 |
| 바로 확정하는 조건 | "서술형이 없으면"(API 1065, 1773) | 채점 대기인 서술형 답안이 없으면. 서술형 문항이 있어도 모두 답하지 않았으면 바로 `GRADED`가 된다(60~61, 82) |
| 제출 일시 | "제출 일시(만료 자동 제출 포함)"(ENT 450) | 만료 뒤의 제출은 종료 시각으로 기록한다(79) |
| 만료 뒤의 제출 요청 | 오류 없이 저장된 답안으로 제출, 채점한다(API 1067, UC 521) | 종료 시각을 검사하지 않는다 |

### 4.6 서술형 채점

v2 `ExamAttemptService.grade`(218~243)의 순서는 다음과 같다.

1. 전체, 운영자, 강사 역할 가운데 그 권한을 부여한 역할이 없으면 403이다(221).
2. 답안을 조회한다. 없으면 404이다(222). 응시를 조회한다(223).
3. 응시의 시험이 속한 차수를 담당하는지 확인한다(224, V2 learning/service/LearningAccess.java 39~44). 범위 밖이면 404이다.
4. 문항을 조회하고 `ESSAY`가 아니면 `INVALID_STATE`이다(225~228).
5. 응시가 `IN_PROGRESS`이면 `INVALID_STATE`이다(229~231).
6. `score > points`이면 `score` 필드의 오류이다(232~234). 음수는 DTO(`ExamAnswerGradeRequest`의 `@NotNull @Min(0)`), `feedback`의 길이는 `@Size(max = 2000)`이 막는다.
7. `score`, `feedback`, `gradedBy = 현재 사용자`를 저장한다(235~238).
8. 확정을 시도한다(240, 4.7절). 응답의 `attemptScore`는 확정되었을 때만 값이 있고 아니면 null이다(241~242).

| 규칙 | 명세 | v2 |
|---|---|---|
| 점수의 범위 | 0~문항의 `points`(API 1375, UC 715) | 같다 |
| 채점할 수 있는 답안 | `ESSAY` 문항이고 응시가 제출된 것(API 1386) | 같다 |
| 확정 | 응시의 모든 `ESSAY` 문항이 채점되면 `score`, `passed`, `status = GRADED`(API 1389) | 모든 답안에 점수가 있으면 확정한다(4.7절) |
| 확정 뒤 | 수료 조건을 재검사하고 학습자에게 결과 알림을 발송한다(API 1390) | 수료 재검사만 한다. 알림은 구현하지 않았다(239의 주석) |
| 다시 채점 | 적혀 있지 않다 | 막지 않는다. 확정된 응시(`GRADED`)의 답안을 다시 채점하면 점수와 합격 여부를 다시 계산해 저장한다. 합격이 불합격으로 변경되어도 이미 수료한 수강 건은 되돌리지 않는다(`CompletionService.recheck`는 `ENROLLED`일 때만 동작한다. V2 classes/service/CompletionService.java 50~52) |
| 채점자의 자리 | 강사로 지정된 차수에만 허용한다(API 1542) | 자리를 구분하지 않는다. 그 권한을 부여한 역할의 담당이면 통과한다(V2 security/Access.java 63~67). 운영자 역할에는 `exam_answer:grade`가 없어 결과만 같다(V2-smoke 643) |
| 답하지 않은 서술형 | 적혀 있지 않다 | 제출 때 0점이 되어 채점 대기 목록에 조회되지 않는다. 채점 자체는 막지 않는다 |

### 4.7 응시의 확정: 점수 환산과 합격 판정

v2 `ExamGrader.confirmIfGraded`(92~109)가 제출(82~84)과 서술형 채점(`ExamAttemptService` 240) 두 곳에서 불린다.

1. 응시의 답안을 다시 조회한다(94).
2. 응시가 `IN_PROGRESS`이거나 점수가 null인 답안이 하나라도 있으면 확정하지 않고 false를 반환한다(95~97).
3. 총 배점은 시험의 모든 문항의 `points` 합이다(99). 획득 점수는 응시의 답안의 `score` 합이다(100). 제출 때 모든 문항에 답안 행을 생성하므로 답안의 합이 곧 획득 점수이다.
4. `score = 총 배점이 0이면 0, 아니면 획득 점수 * 100 / 총 배점`이다(102). 정수 나눗셈이므로 소수점 아래를 버린다.
5. `passed = score >= exam.passScore`이다(104). 상태를 `GRADED`로 저장한다(105~106).
6. 수료 조건의 재검사를 요청한다(`completionService.recheck(attempt.getEnrollmentId())`, 107).

- 명세: `FLOOR(획득점수 * 100 / 총배점)`, `passed = (score >= pass_score)`(API 1065, 1389, 1773). 가중치를 적용하지 않는 0~100의 정수이다(API 1765).
- 예: 배점 50, 50에서 50점과 40점이면 90점이다(V2-smoke 646~647). 배점이 같은 세 문항 가운데 둘이 정답이면 66점이다.
- 경계: 점수가 합격 점수와 같으면 합격이다. 문항이 없는 시험(총 배점 0)은 0점이고 `passScore`가 0일 때만 합격이다. 총 배점이 0일 때의 처리는 명세에 없다.
- 확정과 수료 재검사는 같은 트랜잭션이다(4.11절).

### 4.8 응시 종료 시각의 계산과 쓰임

계산은 `expires_at = LEAST(started_at + time_limit_min, close_at)`이다(API 1032, 1773, ENT 449, UC 499). v2는 `limit = now.plusMinutes(exam.getTimeLimitMin())`, `expiresAt = limit.isBefore(exam.getCloseAt()) ? limit : exam.getCloseAt()`이고 `startedAt = now`이다(`ExamAttemptService` 100~103). 시작할 때 한 번 계산해 저장하고 그 뒤에는 변경하지 않는다.

| 쓰는 곳 | 조건 | v2의 위치 |
|---|---|---|
| 응시 시작 | 진행 중인 응시가 있고 `now < expiresAt`이면 오류, 아니면 그 응시를 자동 제출한다 | `ExamAttemptService` 86~90 |
| 답안 임시 저장 | `now > expiresAt`이면 `ATTEMPT_EXPIRED` | `ExamAttemptService` 127 |
| 제출 | 검사하지 않는다. 제출 일시를 `min(now, expiresAt)`으로 기록한다 | `ExamGrader` 79 |
| 배치 | `status = 'IN_PROGRESS' AND expires_at < #{now}` | V2-XML learning/ExamAttemptMapper.xml 98~102 |
| 시험 목록의 `canAttempt` | 진행 중이고 `now < expiresAt`인 응시가 있으면 false | `ExamService` 210~211 |

- 경계가 한 군데 다르다. 현재 시각이 종료 시각과 같을 때 답안 저장은 허용하고(127) 배치는 대상으로 보지 않지만(`<`) 응시 시작은 만료로 보고 자동 제출한다(86의 `isBefore`가 false). 명세의 만료는 `now > expires_at`(API 1050)이므로 시작도 그 기준에 맞추는 것이 일관된다.
- 응시 기록이 있는 시험은 `timeLimitMin`을 변경할 수 없고 `closeAt`은 연장만 할 수 있다(4.1절). 연장해도 진행 중인 응시의 `expires_at`은 다시 계산하지 않는다(v2에 그런 코드가 없고 명세에도 없다. 10절 21번).
- NEW에서는 `Instant`와 `Duration.ofMinutes(timeLimitMin)`으로 계산한다. 시점의 계산이라 요청의 시간대와 무관하다. 현재 시각은 공지처럼 Service가 `Instant.now()`로 얻는다(NEW notice/service/PublishedNoticeService.java가 `Instant.now()`를 매퍼에 넘긴다).

### 4.9 정답을 응답에서 빼는 규칙

| 응답 | 정답(`answer`) | 근거 | v2 |
|---|---|---|---|
| 4장 ⑧ 시험 목록 `ExamResponse` | 문항 자체가 없다 | API 1010 | `ExamResponse`에 문항 필드가 없다 |
| 4장 ⑨ 응시 시작, ⑩ 응시 정보의 `questions[]` | 포함하지 않는다. `id`, `type`, `question`, `choices[]`, `points`, `sortOrder`만 있다 | API 1022, 1038, 표 900 "문항(정답 제외)", UC 496 | 정답 필드가 없는 `ExamAttemptQuestionResponse`를 따로 둔다(`ExamAttemptService.attemptQuestions` 290~295) |
| 4장 ⑩의 `savedAnswers[]` | `examQuestionId`, `answerText`만 있다. 정답 여부와 점수도 없다 | API 1039 | `ExamSavedAnswerResponse`(114~115) |
| 4장 ⑬ 결과의 `answers[]` | 정답 자체는 없다. `correct`(정답 여부), `score`, `points`, `feedback`이 있다. 서술형의 `correct`는 null이다 | API 1073, 1077("정답 공개 범위는 시험 정책으로 정한다") | `ExamResultAnswerResponse`에 정답 필드가 없다(181~187). 공개 정책은 구현하지 않았다 |
| 5장 ⑧ 문항 수정의 응답, ⑪ 문항 목록 `ExamQuestionResponse` | 포함한다 | API 1275, 1278~1279 | `ExamService.toResponse(ExamQuestion)`(218~221). 담당, 전체 범위만 통과한다(119) |
| 5장 ⑱ 서술형 답안 `ExamAnswerResponse` | 서술형이라 정답이 없다 | API 1369 | - |
| 5장 ㉞ 답안 추출 | v2의 열에 정답이 없다(`question`, `answerText`, `isCorrect`, `score`, `points`) | 명세에 열이 없다 | `ExamAttemptService` 274~275 |

이식할 때의 원칙(제안)

- 학습자용 문항 응답은 정답 필드가 없는 클래스로 따로 둔다. 한 클래스에서 값을 null로 비우거나 `@JsonInclude`로 감추는 방식은 쓰지 않는다. 필드가 없으면 실수로 값이 채워질 수 없다.
- 학습자용 조회는 `ANSWER` 컬럼을 읽지 않는 조회 전용 결과를 쓰면 SQL 단계에서도 정답을 읽지 않는다. 다만 제출의 채점은 정답을 읽어야 하므로 문항 엔티티의 조회(`selectListByExamId`)와는 별도의 SQL이 된다(매퍼 메서드가 하나 늘어난다).
- 테스트로 "응시 정보의 문항에 정답 키가 없다"를 확인한다(E2E에서 JSON의 `questions[0].answer`가 존재하지 않는 것).
- 5장 ⑪은 학습자도 `exam:read` 권한을 가지므로(API 1592) 권한 확인만으로는 막히지 않는다. 데이터 접근 판단(담당 또는 전체)이 정답을 지킨다. 본인 범위를 이 API에 허용하면 안 된다.

### 4.10 조회 규칙(v2의 정의)

시험 목록(`ExamService.list` 55~61, `toResponse` 196~216)

- 순서는 `open_at, id`이다(V2-XML learning/ExamMapper.xml 62~64). 명세에는 순서가 없다.
- 담당 또는 전체로 접근하면 `ungradedAnswerCount`를 계산하고 `myAttempt`는 null이다. 학습자로 접근하면 `ungradedAnswerCount`는 0이고 `myAttempt`를 계산한다(197~199). 담당자이면서 그 차수의 수강생인 사용자는 담당으로 먼저 판단되어 `myAttempt`가 null이다(V2 classes/service/ClassAccess.java 88~90).
- 학습자의 수강 건은 그 차수의 `ENROLLED`, `COMPLETED` 가운데 신청 일시가 가장 최근인 것이다(`ClassAccess.myLearning` 111~113, V2-XML classes/EnrollmentMapper.xml 85~91).
- `attemptCount`는 그 수강 건의 그 시험 응시 수(진행 중 포함), `bestScore`는 점수가 있는 응시의 최댓값(없으면 null), `passed`는 합격한 응시가 하나라도 있으면 true, 없고 확정된 응시가 있으면 false, 확정된 응시가 없으면 null이다(202~206).
- `canAttempt`는 수강 건이 `ENROLLED`이고, `openAt <= now < closeAt`이고, 응시 수가 `maxAttempts`보다 작고, 종료 시각이 지나지 않은 진행 중 응시가 없을 때 true이다(208~211). 응시 시작의 검증(4.3절)과 같은 조건이다.
- `ungradedAnswerCount`는 `q.type = 'ESSAY' AND t.status = 'SUBMITTED' AND a.score IS NULL`인 답안의 수이다(V2-XML learning/ExamAnswerMapper.xml 114~120).
- 시험마다 쿼리를 한두 개씩 더 실행한다. NEW에서는 조회 SQL의 서브쿼리로 함께 읽는 것이 "표시용 값은 조회 SQL에서 함께 읽는다"는 규칙과 일치한다.

응시 정보(`ExamAttemptService.get` 108~117)

- 상태와 관계없이 반환한다. `savedAnswers`는 그 응시의 답안 행 전부이다. 제출한 뒤에는 제출 때 생성된 빈 답안(`answerText`가 null)도 포함된다.

결과(`ExamAttemptService.result` 161~190)

- 본인의 응시이거나 담당, 전체 범위이면 조회한다(165~175). `IN_PROGRESS`이면 `INVALID_STATE`이다(176~178). 이 오류는 명세에 없다.
- 시험의 모든 문항을 정렬 순서대로 반환하고, 답안이 없는 문항은 답과 점수가 null이다(181~187). `SUBMITTED`(채점 대기)인 응시도 반환하며 `score`, `passed`와 서술형 답안의 점수가 null이다.

응시 현황(`ExamAttemptService.listByExam` 194~204, V2-XML learning/ExamAttemptMapper.xml 80~90, 111~122)

- 조건은 `status` 일치, 응시자 이름의 부분 일치(소문자로 비교)이다. `PageRequest.like`는 검색어가 비어 있으면 조건을 적용하지 않고 50자를 초과하면 검증 오류를 반환한다(V2 common/PageRequest.java 43~51).
- 정렬은 `submittedAt`, `score`이고 기본은 `submittedAt,desc`, 값이 같으면 `t.id` 순이다(200~201).
- 진행 중인 응시는 `submitted_at`이 null이다. NEW의 H2 URL에는 `DEFAULT_NULL_ORDERING=HIGH`가 있어(NEW `application.yml` 10) PostgreSQL의 기본과 같이 내림차순에서 null이 먼저 조회된다.
- `userId`, `userName`은 `enrollment`, `users`를 조인해 읽는다.

서술형 답안(`ExamAttemptService.essayAnswers` 206~216, V2-XML learning/ExamAnswerMapper.xml 81~93, 100~112)

- 조건은 `q.type = 'ESSAY'`, 응시가 `IN_PROGRESS`가 아님, `graded`가 true면 `a.score IS NOT NULL`, false면 `a.score IS NULL`이다. 기본 정렬은 `answeredAt,asc`이다(211).
- 답하지 않아 제출 때 0점이 된 빈 서술형 답안은 점수가 null이 아니므로 "채점 완료"로 조회된다.

### 4.11 시험 만료 자동 제출 배치의 트랜잭션 단위

v2 `ExamExpiryJob`(V2 learning/service/ExamExpiryJob.java)

- `@Scheduled(fixedDelay = 60_000, initialDelay = 60_000)`(24). 앞의 실행이 끝난 뒤 60초 뒤에 다시 실행한다. `LmsApplication`에 `@EnableScheduling`이 있다(V2 LmsApplication.java 10. NEW의 `LmsApplication` 8에도 있지만 NEW에는 `@Scheduled`를 쓰는 클래스가 아직 없다).
- `submitExpiredAttempts()`(25~40) 자신에는 `@Transactional`이 없다.
- 트랜잭션 1: `examGrader.findExpired()`(26). `@Transactional(readOnly = true)`(`ExamGrader` 112~115)이고 `status = 'IN_PROGRESS' AND expires_at < now`인 응시를 `expires_at, id` 순으로 모두 읽는다. 건수 제한이 없다.
- 트랜잭션 2~N: 응시마다 `examGrader.submit(attempt)`(30). `@Transactional`(`ExamGrader` 42)이므로 호출마다 트랜잭션이 하나이다. 이 한 트랜잭션에 문항 조회, 답안 조회, 답안의 저장과 수정, 응시의 `SUBMITTED` 저장, 확정(`confirmIfGraded`는 같은 클래스 안의 호출이라 같은 트랜잭션이다), 응시의 `GRADED` 저장, 수료 재검사(`CompletionService.recheck`의 `@Transactional`은 기본 전파라 같은 트랜잭션에 참여한다)와 수강 건의 수정이 모두 들어간다.
- 한 응시가 `RuntimeException`으로 실패하면 그 응시의 트랜잭션만 롤백되고 경고 로그를 남긴 뒤 다음 응시를 처리한다(28~36). 실패한 응시는 여전히 `IN_PROGRESS`이므로 다음 주기에 다시 대상이 된다.
- 권한: 배치에는 사용자가 없다. `ExamGrader`와 `CompletionService`는 `@RequirePermission`이 없는 빈이라 권한 확인 없이 실행된다(`ExamGrader` 27~30의 주석). 명세의 "`SYSTEM` 주체로 명시해서 실행"(API 1761)에 해당하는 코드는 없다.
- 잠금이 없다. 트랜잭션 1에서 읽은 응시 객체를 그대로 트랜잭션 2~N에 넘기므로 그 사이에 학습자가 제출하면 같은 응시를 두 번 처리한다(4.12절).
- 서버가 여러 대이면 서버마다 실행된다. 중복 실행을 막는 장치는 없다.

NEW에서 지켜야 할 것(제안)

- 응시마다 트랜잭션을 나누려면 배치가 Service의 공개 메서드를 응시마다 한 번씩 불러야 한다. 공지의 Service는 클래스에 `@Transactional`을 붙이므로(NEW notice/service/NoticeService.java) 프록시를 거친 호출 하나가 트랜잭션 하나이다. 배치 클래스의 메서드에는 `@Transactional`을 붙이지 않는다.
- 대상 조회는 ID만 읽고, 처리하는 트랜잭션 안에서 응시를 다시 읽어 상태와 종료 시각을 확인한다. 저장은 `update(attempt, expectedStatus)`로 한다. 그 사이에 학습자가 제출했으면 0행이 되어 건너뛴다.
- 한 응시의 실패가 다음 응시를 막지 않게 배치가 예외를 잡는다. 검증 프록시와 권한 프록시가 던지는 예외도 `RuntimeException`이다.
- 사용자 없이 실행하는 방법과 수료 재검사를 부르는 방법은 8.6절 1, 2번에 적었다.

### 4.12 동시성

명세의 잠금 규칙은 수강 신청 영역에만 있다(API 1777의 `SELECT ... FOR UPDATE`). 시험 영역에는 잠금 규칙이 없다. v2의 시험 코드에는 행 잠금도 상태 조건이 붙은 저장도 없고(`examAttemptMapper.update`는 조건 없이 저장한다), 다음은 DB의 유일 제약만이 막는다.

| 경합 | v2에서 일어나는 일 | NEW의 수단(제안) |
|---|---|---|
| 같은 학습자의 응시 시작이 동시에 두 번 | 둘 다 같은 `attemptNo`를 계산한다. `UNIQUE (EXAM_ID, ENROLLMENT_ID, ATTEMPT_NO)`가 뒤의 저장을 막는다 | 유일 제약에 맡기면 NEW에서는 400 `COMMON_CONSTRAINT_VIOLATION`(필드 `body`)이 된다(NEW common/web/GlobalExceptionHandler.java 176~180). 명세의 `COMMON_INVALID_STATE`(진행 중인 응시가 있음)로 맞출지는 10절 16번 |
| 같은 문항의 답안 저장이 동시에 두 번 | 둘 다 "없음"으로 읽고 저장한다. `UNIQUE (ATTEMPT_ID, QUESTION_ID)`가 뒤의 저장을 막는다 | 같다 |
| 학습자의 제출과 배치(또는 제출의 중복 요청) | 둘 다 채점한다. 응시의 저장에 조건이 없어 둘 다 성공하고 수료 재검사도 두 번 호출된다. 답하지 않은 문항이 있으면 빈 답안의 저장이 유일 제약에 걸려 한쪽이 롤백된다 | `update(attempt, expectedStatus)`. 상태를 `SUBMITTED`로 저장하는 일을 답안의 채점보다 먼저 하면 뒤의 요청은 0행이 되어 400 `COMMON_INVALID_STATE`(배치는 건너뜀)가 된다 |
| 두 강사가 같은 응시의 서로 다른 서술형 답안을 동시에 채점 | 각 트랜잭션은 상대의 저장을 아직 읽지 못해 "점수가 null인 답안이 있다"고 판단하고 둘 다 확정하지 않는다. 모든 답안이 채점되었는데 응시가 `SUBMITTED`로 남는다. 다시 채점하지 않으면 확정되지 않는다 | 채점을 시작할 때 응시 행을 잠근다(`SELECT ... FOR UPDATE`, 또는 응시의 수정 일시를 먼저 저장해 행을 잡는다). `expectedStatus`만으로는 막지 못한다. 양쪽 다 저장을 시도하지 않기 때문이다. 10절 16번 |
| 문항이나 시험의 수정과 응시 시작 | 응시 기록이 없음을 확인한 뒤 저장하기 전에 응시가 시작될 수 있다 | 명세에 규칙이 없다. 드문 경우라 v2처럼 두는 선택지도 있다 |

### 4.13 다른 모듈에 제공하는 것

수료 판정의 시험 조건(API 1765 ③ "`required = true`인 시험마다 `passed = true`인 응시가 1건 이상 있다")

- v2 `ExamCompletionCondition.progress`(V2 learning/service/ExamCompletionCondition.java 25~29)가 `(합격한 필수 시험 수, 필수 시험 수)`를 반환한다.
- 합격한 필수 시험 수: `SELECT COUNT(DISTINCT t.exam_id) FROM exam_attempt t JOIN exam x ON x.id = t.exam_id WHERE t.enrollment_id = #{enrollmentId} AND x.is_required = TRUE AND t.is_passed = TRUE`(V2-XML learning/ExamAttemptMapper.xml 104~109).
- 필수 시험 수: `SELECT COUNT(*) FROM exam WHERE class_id = #{classId} AND is_required = TRUE`(V2-XML learning/ExamMapper.xml 66~68).
- 충족은 `done >= total`이다(V2 classes/service/CompletionCondition.java 34~36). 필수 시험이 없으면 충족이다.
- 합격은 그 수강 건(`enrollment_id`)의 응시만 센다. 같은 사용자의 다른 수강 건에서 합격한 것은 세지 않는다.
- 같은 두 값이 수강 응답의 `examPassed`, `examTotal`로도 쓰인다(V2 classes/service/EnrollmentService.java 273~284, API 805 "필수 항목 기준").

차수 개설 시의 복제(API 665~666)

- v2 `LearningCurriculumCopier.copyFromCourse`(V2 learning/service/LearningCurriculumCopier.java 44~97)의 시험 부분(64~90)이다. 과정의 시험마다 `title`, `timeLimitMin`, `passScore`, `maxAttempts`, `required`를 복사하고 `openAt`은 차수의 `startDate` 00:00:00, `closeAt`은 `endDate` 23:59:59로 넣는다(48~49, 74~75). 문항은 `type`, `question`, `choicesJson`, `answer`, `points`, `sortOrder`를 복사한다(78~89). ID는 새로 생성한다.
- 복제 건수를 `exams`, `examQuestions`로 반환한다(92~96). 차수 개설의 응답 `copied`에 들어간다(API 657).
- 차수 개설과 같은 트랜잭션에서 실행된다(V2 classes/service/ClassService.java 137~139).
- 일정의 시간대를 `ZoneId.of("Asia/Seoul")` 상수로 적었다(36). 명세 666은 시간대를 적지 않는다. NEW는 Service에 시간대를 상수로 적지 않는다(10절 17번과 함께 정한다).
- 과제의 복제(51~62)는 다른 담당자의 범위이다.

### 4.14 추출(v2의 구현)

- ㉝ `exportAttempts`(`ExamAttemptService` 246~260): 필터는 ⑩과 같은 `status`, `keyword`이고 순서는 `t.started_at, t.id`이다(V2-XML learning/ExamAttemptMapper.xml 124~129). 열은 `examAttemptId`, `enrollmentId`, `userName`, `attemptNo`, `status`, `score`, `isPassed`, `startedAt`, `submittedAt`이다.
- ㉞ `exportAnswers`(263~276): 필터가 없다. 모든 유형의 문항이 대상이고 진행 중인 응시의 답안도 포함된다(`WHERE t.exam_id = #{examId}`, V2-XML learning/ExamAnswerMapper.xml 122~128). 순서는 `t.started_at, t.id, q.sort_order`이다. 열은 `examAttemptId`, `userName`, `questionOrder`, `type`, `question`, `answerText`, `isCorrect`, `score`, `points`이다. 답안 행이 없는 문항(진행 중인 응시에서 답하지 않은 문항)은 추출되지 않는다.
- 파일은 `CsvFiles.export`(V2 common/CsvFiles.java 29~44)가 생성한다. `format`이 csv가 아니면 400, 50,000행을 초과하면 400(모두 읽은 뒤에 센다), BOM이 붙은 UTF-8 CSV, 파일 이름은 `exam-attempts.csv`, `exam-answers.csv`이다.
- 명세와 다른 점: 기본 형식이 `xlsx`가 아니다. 감사 로그를 남기지 않는다. NEW의 `build.gradle`에는 xlsx 라이브러리가 없고 NEW에 감사 로그 기능도 없다.

### 4.15 이력과 감사 로그

- 이 범위에는 이력 테이블이 없다. 응시는 회차마다 새 행으로 남으므로 이전 응시가 그대로 남는다. 답안의 수정은 덮어쓴다.
- 서술형 채점자는 `EXAM_ANSWER.GRADED_BY`에 남는다. 담당자가 변경되어도 과거의 채점 기록은 유지한다(API 727).
- 명세는 사용자 행위에서 이어지는 시스템 처리에 "시작한 사용자의 ID를 `actor`로 감사 로그와 이력에 남기되 권한 판단에는 쓰지 않는다"고 적는다(API 1761). v2에는 감사 로그가 없다.

## 5. v2와 현재 명세의 차이

이식할 때는 명세를 따른다. "이식할 때" 열은 명세와 NEW의 규칙으로 정해지는 것만 적었고, 정해지지 않는 것은 10절의 번호를 적었다.

### 5.1 접근 제어

| 번호 | 항목 | v2 | 명세 | 이식할 때 |
|---|---|---|---|---|
| A1 | 담당자의 저장 | `class.operator_id`, `class.instructor_id`(차수마다 한 명씩). `ClassAccess.isStaff`가 두 컬럼을 넘긴다(V2 classes/service/ClassAccess.java 59~61) | `CLASS_STAFF`. 자리마다 여러 명이다(API 1540, 1548, NEW-스키마 243~252) | 차수 모듈의 Service에 묻는다(`ClassService.isOperator`, 강사는 아직 없다) |
| A2 | 범위 판단의 기준 | "그 권한을 부여한 역할"(V2 security/Access.java 11). 전체는 `COURSE_MANAGER`가 그 권한을 부여할 때(36~38), 담당은 운영자 역할이 그 권한을 부여하면 운영자 컬럼과, 강사 역할이 부여하면 강사 컬럼과 비교한다(63~67) | 권한은 보유한 모든 역할의 합집합이고 어느 역할에서 왔는지 따지지 않는다. 전체는 전체 범위 역할의 보유, 담당은 지정, 본인은 소유로 판단한다(API 1540) | 권한 확인과 데이터 접근 판단을 따로 한다 |
| A3 | A2 때문에 결과가 다른 경우 | `COURSE_MANAGER`와 `COURSE_OPERATOR`를 함께 가진 사용자가 지정되지 않은 차수에 시험을 등록하면 404이다(`exam:create`를 부여한 역할이 운영자뿐이라 전체로 판단하지 않는다) | 두 역할을 함께 가지면 모든 차수를 운영한다(API 1602) | 10절 2번 |
| A4 | 필요한 자리 | 권한표로 정해진다. 운영자 역할에 `exam_answer:grade`가 없으므로 운영자 자리로는 채점할 수 없다 | 자리별로 판단하고, 채점은 강사로 지정된 차수에만 허용한다(API 1542). 권한의 부여는 권한 관리자가 변경할 수 있다(API 1542 첫 문장) | API마다 필요한 자리를 코드에 정한다(6.2절) |
| A5 | 권한은 있지만 그 범위 유형의 역할이 없을 때 | 403(V2 security/Access.java 77~81, 99~101, `ExamAttemptService.myAttempt` 282~284, `ClassAccess.myEnrollment` 117~119). 학습자가 5장 ⑪을 요청하면 403(V2-smoke 610), 5장 ⑩도 403(661)이다 | 권한이 있으면 범위 밖은 항상 404이다(API 1544). 학습자는 `exam:read`, `exam_attempt:read`를 가진다(API 1592) | 404. 403은 권한이 없을 때뿐이다 |
| A6 | 404의 `details` | 없다(`ApiException.notFound()`) | 찾으려던 대상의 ID(API 97) | `ExamExceptions`가 ID를 담아 생성한다 |
| A7 | 학습자의 차수 접근 | `LEARNER` 역할이 그 권한을 부여하고, 차수가 `DRAFT`가 아니고, `ENROLLED` 또는 `COMPLETED`인 수강 건이 있을 때(V2 classes/service/ClassAccess.java 91~95) | 수강 중(`ENROLLED`, `COMPLETED`)이 아닌 학습자는 404(API 1013) | 수강 건의 상태로 판단한다. `LEARNER` 역할의 보유는 따로 확인하지 않는다(권한 확인으로 충분하다) |
| A8 | 본인의 응시 판단 | 수강 건의 `user_id`가 현재 사용자인지만 확인한다. 수강 상태는 확인하지 않아 강제 취소된 수강 건의 결과도 조회된다(V2-smoke 916, 920) | 본인의 수강 건에 속한 데이터(API 1540 ③, 1556 ①) | 같다. 수강 상태는 응시 시작에서만 확인한다 |
| A9 | 판단하는 클래스 | `Access`, `ClassAccess`, `LearningAccess`가 판단하고 예외도 던진다 | - | `{Entity}AccessChecker`는 boolean만 반환하고 Service의 본문이 던진다 |

### 5.2 오류 코드와 details

| 번호 | 항목 | v2 | 명세 | 이식할 때 |
|---|---|---|---|---|
| B1 | 코드 이름 | `ATTEMPT_LIMIT_EXCEEDED`, `ATTEMPT_EXPIRED`, `NOT_ENROLLED`, `INVALID_STATE`, `VALIDATION_FAILED`, `NOT_FOUND`, `FORBIDDEN`(V2 common/ErrorCode.java). `EXAM_NOT_OPEN`만 같다 | `EXAM_ATTEMPT_LIMIT_EXCEEDED`, `EXAM_ATTEMPT_EXPIRED`, `ENROLLMENT_NOT_ENROLLED`, `COMMON_INVALID_STATE`, `COMMON_VALIDATION_FAILED`, `COMMON_NOT_FOUND`, `COMMON_FORBIDDEN`(API 76~97) | 명세의 이름. `EXAM_`은 `ExamErrorCode`, `ENROLLMENT_`은 10절 10번 |
| B2 | 403의 `details` | 없다 | `details.permission`(API 95) | NEW의 `PermissionDeniedHandler`가 넣는다(NEW security/PermissionDeniedHandler.java 17~29) |
| B3 | 검증 오류의 항목 | 필드와 문장(`"선택지는 2~10개, 각 1~500자여야 합니다."`) | `errors[]`의 `field`, `value`, `code`(사유 코드), `reason`(API 99~110) | 사유 코드가 필요하다(10절 9번) |
| B4 | 고유 오류의 `details` | 없다 | 표에 "-"로 적혀 있다(API 77, 84, 87~89) | 공지는 대상의 ID를 담는다(NEW notice/common/NoticeExceptions.java 24~38). 10절 10번 |
| B5 | `INVALID_STATE`의 문장 | 상황마다 다른 문장("진행 중인 응시가 있습니다.", "이미 제출한 응시입니다." 등) | 코드 하나에 메시지 하나(NEW `messages/common.properties`의 `error.COMMON_INVALID_STATE`) | 상황을 구분하려면 `details`나 고유 코드가 필요하다(10절 10번) |
| B6 | 응시 시작의 검사 순서 | 수강 상태를 시험의 소속보다 먼저 검사한다. 다른 차수의 수료한 수강 건으로 응시하면 `NOT_ENROLLED`이다(V2-smoke 854~855) | 적혀 있지 않다 | NEW의 순서는 데이터 접근 확인 다음에 업무 규칙이다. 시험이 그 수강 건의 차수에 속하지 않으면 404를 먼저 반환한다(제안) |

### 5.3 필드 이름과 응답

| 번호 | 항목 | v2 | 명세 | 이식할 때 |
|---|---|---|---|---|
| C1 | 불리언 | `isRequired`, `isPassed`, `isCorrect`(JSON과 CSV의 열 이름) | `required`, `passed`, `correct` | 명세의 이름 |
| C2 | 일시 | `OffsetDateTime`. JVM의 시간대를 `Asia/Seoul`로 정한다(V2 LmsApplication.java 15) | 응답은 UTC | `Instant` |
| C3 | `questions`, `savedAnswers` | 값이 없으면 키를 생략한다(`ExamAttemptResponse`의 `@JsonInclude(NON_NULL)`. V2-smoke 657~659는 목록의 항목에 `questions` 키가 없는 것을 확인한다) | 5장 ⑩은 "`questions` 제외"(API 1270) | 10절 8번 |
| C4 | 응답 DTO의 수 | API마다 따로 둔다(`ExamCreatedResponse`, `ExamQuestionCreatedResponse`, `ExamAttemptSubmitResponse`, `ExamAttemptResultResponse`, `ExamAnswerGradedResponse`). 모두 `@AllArgsConstructor` | "엔티티당 `{Entity}Response` 하나"(API 17)라고 적지만 ④ ⑦ ⑫ ⑬ ⑲의 응답 필드는 따로 적혀 있다 | 10절 8번 |
| C5 | `myAttempt` | 담당 또는 전체로 접근하면 null, 학습자로 접근하면 응시가 없어도 객체이다(`attemptCount = 0`, `canAttempt = true`. V2-smoke 604~606) | "학습자가 아니면 null"(API 1010), "호출자에게 해당하는 기록이 없으면 null"(API 18) | 10절 22번 |
| C6 | `ungradedAnswerCount` | 학습자에게는 0 | 적혀 있지 않다 | 10절 22번 |
| C7 | 요청의 `required` | `Boolean isRequired`(null이면 true) | `required`(선택, 기본 true) | `boolean required = true` |
| C8 | 등록의 응답 | `{examId}`, `{examQuestionId}` | 같다(API 1208, 1240). 공지의 작성은 `NoticeResponse`를 반환한다(API 1460) | 명세대로 ID만 반환한다. 응답 클래스의 이름은 10절 8번 |

### 5.4 정렬과 목록

| 번호 | 항목 | v2 | 명세 | 이식할 때 |
|---|---|---|---|---|
| D1 | 정렬의 처리 | `필드,방향` 문자열을 허용 목록(Map)으로 컬럼에 대응하고 `ORDER BY ${p.orderBy}`로 붙인다(V2-XML learning/ExamAttemptMapper.xml 111~116) | API마다 허용하는 필드만 받는다(⑩ `submittedAt`, `score`. ⑱ `answeredAt`) | `SortOption` enum, `@SortOptions`, XML의 `<choose>` |
| D2 | 허용하지 않는 정렬 | `VALIDATION_FAILED`와 문장 | 400, 사유 코드 `COMMON_SORT_NOT_ALLOWED`(API 109) | `@SortOptions`가 검사한다 |
| D3 | 기본 정렬 | ⑩ `submittedAt,desc`, ⑱ `answeredAt,asc`. 값이 같으면 ID 순 | 적혀 있지 않다 | 10절 12번 |
| D4 | 이름 검색 | Service가 소문자 `%...%`로 변환한다. 50자를 초과하면 오류 | 1~50자 | 요청 DTO의 `@Size(max = 50)`, XML의 `<bind>`(NEW-XML notice/PublishedNoticeMapper.xml 21~24의 방식) |
| D5 | 배열 응답의 순서 | ⑧ `open_at, id`, ⑪ `sort_order, id` | 적혀 있지 않다 | v2와 같게 한다(제안) |
| D6 | 페이지 | `LIMIT #{p.limit} OFFSET #{p.offset}` | `page`, `size`(1~100) | `PageQuery`를 조회 조건 객체의 `page`에 담는다 |

### 5.5 추출

| 번호 | 항목 | v2 | 명세 | 이식할 때 |
|---|---|---|---|---|
| E1 | 형식 | csv만 지원한다. `format`이 누락된 경우 csv로 처리하고 csv가 아닌 값은 400이다(V2 common/CsvFiles.java 31~33) | `xlsx`(기본), `csv`(API 134) | 10절 13번 |
| E2 | 상한 | 50,000행. 모두 읽은 뒤에 센다(V2 common/CsvFiles.java 21, 34~36) | 서버 상한(예: 50,000건) 초과는 400 `COMMON_VALIDATION_FAILED`(API 141) | 건수를 먼저 조회한다(제안) |
| E3 | 감사 로그 | 없다 | 대량 추출은 감사 로그를 남긴다(API 144) | NEW에 수단이 없다(10절 13번) |
| E4 | ㉞의 필터 | 없다. 모든 유형의 문항이 대상이다 | "해당 목록 API와 같은 필터"(API 135). ㉞에 대응하는 목록이 ⑱인지 적혀 있지 않다 | 10절 13번 |
| E5 | Service의 반환 | `ResponseEntity<byte[]>` | - | Service가 웹의 타입을 반환하는 것은 NEW의 층 구분과 다르다(8.6절 9번) |

### 5.6 명세에 없는데 v2가 하는 것

| 번호 | v2의 동작 | 위치 | 판단 |
|---|---|---|---|
| F1 | 응시 시작이 종료 시각이 지난 진행 중 응시를 그 자리에서 자동 제출하고 새 응시를 시작한다 | `ExamAttemptService` 86~90 | 배치가 1분 안에 처리하지만 그 사이의 시작 요청을 위해 필요하다. 없으면 "진행 중인 응시가 있음"(400)이 최대 1분 동안 반환된다. 10절 14번 |
| F2 | 진행 중인 응시의 결과를 요청하면 400 `INVALID_STATE` | `ExamAttemptService` 176~178 | 10절 14번 |
| F3 | 답하지 않은 서술형은 제출 때 0점이 된다. 서술형 문항이 있어도 모두 답하지 않았으면 바로 확정한다 | `ExamGrader` 60~61, 82 | 명세의 "서술형이 없으면"(API 1065)과 문장이 다르다. 10절 14번 |
| F4 | 제출 때 답하지 않은 문항의 빈 답안 행을 생성한다 | `ExamGrader` 50~56 | 결과(⑬)와 답안 추출(㉞)이 이 행에 기대고 있다. 10절 14번 |
| F5 | 서술형 답안 목록은 진행 중인 응시의 답안을 제외한다 | V2-XML learning/ExamAnswerMapper.xml 89~93 | 제출 전의 답안은 채점할 수 없으므로(API 1386) 제외하는 것이 일관된다(제안) |
| F6 | 이미 채점한 서술형을 다시 채점할 수 있고 확정된 응시의 점수를 다시 계산한다 | `ExamAttemptService` 229~243 | 과제 채점은 "멱등 덮어쓰기"라고 명세에 적혀 있지만(API 1358) 서술형 채점에는 문장이 없다. 10절 14번 |
| F7 | 만료 뒤의 제출은 제출 일시를 종료 시각으로 기록한다 | `ExamGrader` 79 | ENT 450 "제출 일시(만료 자동 제출 포함)"와 어긋나지 않는다. 10절 14번 |
| F8 | 경로의 문항이 그 시험(또는 그 응시의 시험)의 것이 아니면 404 | `ExamService` 162~165, `ExamAttemptService` 130~131 | 경로의 부모와 자식이 일치하지 않으면 찾을 수 없는 것이다(제안: 그대로) |
| F9 | 응시 정보(⑩)는 제출한 뒤에도 반환한다 | `ExamAttemptService` 108~117 | 명세에 제약이 없다(제안: 그대로) |
| F10 | 응시 기록이 있는 시험의 `openAt` 변경과 `closeAt` 단축도 오류이다 | `ExamService` 87~90 | 명세의 처리 문장(API 1222)과 일치한다(그대로) |
| F11 | 정답의 비교는 앞뒤 공백을 제거하고 대소문자를 무시한다. 답안과 정답은 앞뒤 공백을 제거해 저장한다 | `ExamGrader` 66~67, `ExamService` 193, `ExamAttemptService` 136, 142 | 명세에 비교 규칙이 없다. 10절 20번 |
| F12 | `sortOrder` 중복 검사는 수정에서 값이 변경된 경우에만 한다 | `ExamService` 143~145 | 자기 자신과의 중복을 피하기 위한 것이다(그대로) |
| F13 | 문항이 없는 시험은 0점이다 | `ExamGrader` 102 | 명세에 없다. 0으로 나누지 않게 하는 처리는 필요하다 |

### 5.7 명세에 있는데 v2가 하지 않은 것

| 번호 | 명세 | v2 |
|---|---|---|
| G1 | 서술형 채점으로 확정된 뒤 학습자에게 결과 알림을 발송한다(API 1390) | 구현하지 않았다(`ExamAttemptService` 239의 주석). NEW에도 알림의 수단이 없다(10절 19번) |
| G2 | 시스템 처리는 `SYSTEM` 주체로 명시해서 실행하고 시작한 사용자를 `actor`로 남긴다(API 1761) | 권한 선언이 없는 빈(`ExamGrader`, `CompletionService`)을 직접 호출한다. `actor`의 기록이 없다 |
| G3 | 추출의 기본 형식 xlsx, 감사 로그(API 134, 144) | 5.5절 E1, E3 |
| G4 | 정답 공개 범위는 시험 정책으로 정한다(API 1077) | 정책이 없다. 결과에는 정답 여부만 있다 |
| G5 | 진행 중인 응시가 있으면 그 응시를 이어서 조회한다(UC 497) | API 정의서대로 400이다(`ExamAttemptService` 86~88, V2-smoke 618). 10절 1번 |

### 5.8 코드의 모양

NEW의 규칙과 다른 v2의 모양이다. 업무 로직이 아니므로 옮기지 않는다.

- 검증의 `@Valid`가 Controller에 있다. NEW는 Service에 둔다.
- DTO가 모두 `@Data @NoArgsConstructor @AllArgsConstructor`이다. NEW의 요청, 응답 DTO에는 `@AllArgsConstructor`를 붙이지 않는다.
- Service가 `new ApiException(ErrorCode.X)`와 `ApiException.invalidState("문장")`을 직접 쓴다. NEW는 `{Entity}Exceptions`가 생성하고 문장은 메시지 파일에 둔다.
- 매퍼가 `Optional`을 반환하고 default 메서드로 수정 일시를 넣는다. `resultMap`을 쓴다.
- `ExamGrader`(제출과 확정)가 Service가 아닌 빈이고 `ExamAttemptService`와 `ExamExpiryJob`이 주입받는다. NEW의 Service는 자기 모듈의 매퍼, 다른 모듈의 Service, 자기 모듈의 `{Entity}AccessChecker`만 주입받는다(8.6절 4번).
- `ExamService`와 `ExamAttemptService`가 서로 다른 Service의 매퍼를 모두 주입받는다(둘 다 매퍼 4개).
- 한 Service의 공개 메서드가 같은 클래스의 공개 메서드를 부르는 곳은 `ExamGrader.submit → confirmIfGraded`(82~84)이다. NEW에서는 private 메서드로 뺀다.
- 일정의 시간대를 `ZoneId.of("Asia/Seoul")` 상수로 적었다(V2 learning/service/LearningCurriculumCopier.java 36).
- 단계 주석(`//1.`)이 없다.

## 6. 접근 제어 정리

### 6.1 판단에 쓰는 것

| 판단 | 방법 | NEW의 현재 |
|---|---|---|
| 권한 | Service의 공개 메서드에 `@RequirePermission(...)`. 사용자가 가진 모든 역할의 권한을 합쳐서 판단한다. 없으면 403 `COMMON_FORBIDDEN`, `details.permission` | 있다(NEW security/RequirePermission.java, PermissionDeniedHandler.java 17~29) |
| 전체 | `UserContextUtil.getCurrentUser().hasRole(Roles.COURSE_MANAGER)`. 역할을 직접 확인하는 것은 이 판단뿐이다 | 공지의 `isNoticeManager()`와 같은 모양으로 작성한다(NEW notice/service/NoticeAccessChecker.java 29~31) |
| 담당(운영자 자리) | `classService.isOperator(classId, currentUserId)` | 있다(NEW classes/service/ClassService.java 34~38). `class:read` 권한을 요구한다 |
| 담당(강사 자리) | 차수 모듈의 Service에 강사로 지정되었는지 묻는다 | 없다. `ClassMapper.existsStaff(classId, userId, staffRole)`(NEW-XML classes/ClassMapper.xml 5~7)는 자리를 파라미터로 받으므로 Service의 메서드만 추가하면 된다 |
| 본인(수강 건) | 수강 건의 `USER_ID`가 현재 사용자인가 | 수강의 Service가 없다. 판단 방법은 10절 24번 |
| 본인(차수) | 현재 사용자가 그 차수에 `ENROLLED` 또는 `COMPLETED`인 수강 건을 가졌는가 | 수강의 Service가 없다. 공지는 SQL의 서브쿼리로 판단한다(NEW-XML notice/PublishedNoticeMapper.xml 13) |

다른 모듈의 Service를 부르면 그 Service의 권한 확인이 그대로 적용된다. `ClassService.isOperator`는 `class:read`를 요구하고, 이 범위를 쓰는 네 역할(`LEARNER`, `COURSE_MANAGER`, `COURSE_OPERATOR`, `COURSE_INSTRUCTOR`)은 모두 `class:read`와 `enrollment:read`를 가진다(API 1592, 1596~1598). 권한 관리자가 `exam:read`만 가진 역할을 새로 작성하면 담당 판단에서 403(`details.permission = class:read`)이 반환된다. 공지도 같은 구조이다(NEW-TEST notice/NoticeE2ETest.java의 권한 목록에 `ClassPermissions.READ`가 들어 있다).

### 6.2 API별 판단

"전체"는 `COURSE_MANAGER`의 보유, "운영자", "강사"는 그 차수의 그 자리에 지정된 것, "수강"은 그 차수를 `ENROLLED` 또는 `COMPLETED`로 수강하는 것, "본인"은 그 수강 건의 소유이다. 자리의 배정은 API 1542, 1596~1598, 1602와 SYS 4.3, 4.4의 표(SYS 285~290, 302~309, 316~317, 331~332)에서 추론했다(10절 2번).

| API | 권한 확인 | 데이터 접근 판단 | 범위 밖일 때의 응답 | v2의 응답 |
|---|---|---|---|---|
| 4장 ⑧ 시험 목록 | `exam:read` | 경로의 차수에 대해 전체 또는 운영자 또는 강사 또는 수강 | 404, `details.classId` | 범위 유형의 역할이 있으면 404, 없으면 403 |
| 4장 ⑨ 응시 시작 | `exam_attempt:create` | 요청의 `enrollmentId`가 본인의 수강 건이고, 경로의 시험이 그 수강 건의 차수에 속한다 | 수강 건은 404 `details.enrollmentId`, 시험은 404 `details.examId` | 학습자 역할이 아니면 403, 다른 사용자의 수강 건은 404(V2-smoke 612) |
| 4장 ⑩ 응시 정보 | `exam_attempt:read` | 응시의 수강 건이 본인의 것 | 404, `details.examAttemptId` | 학습자 역할이 아니면 403, 아니면 404(V2-smoke 628) |
| 4장 ⑪ 답안 저장 | `exam_attempt:update` | 응시의 수강 건이 본인의 것. 경로의 문항이 그 응시의 시험에 속한다 | 404 `details.examAttemptId`, 문항은 404 `details.examQuestionId` | 같다(V2-smoke 623) |
| 4장 ⑫ 제출 | `exam_attempt:submit` | 응시의 수강 건이 본인의 것 | 404, `details.examAttemptId` | 같다(V2-smoke 630) |
| 4장 ⑬ 결과 | `exam_attempt:read` | 본인의 응시이거나, 응시의 시험이 속한 차수에 대해 전체 또는 운영자 또는 강사 | 404, `details.examAttemptId` | 404(V2-smoke 652, 653) |
| 5장 ④ 시험 등록 | `exam:create` | 경로의 차수에 대해 전체 또는 운영자 | 404, `details.classId`(공지의 작성은 403이다. 10절 3번) | 404 |
| 5장 ⑤ 시험 수정 | `exam:update` | 시험의 차수에 대해 전체 또는 운영자 | 404, `details.examId` | 404 |
| 5장 ⑥ 시험 삭제 | `exam:delete` | 같다 | 404, `details.examId` | 404 |
| 5장 ⑦ 문항 등록 | `exam:update` | 같다 | 404, `details.examId` | 404 |
| 5장 ⑧ 문항 수정, ⑨ 문항 삭제 | `exam:update` | 같다. 경로의 문항이 그 시험에 속한다 | 404 `details.examId`, 문항은 404 `details.examQuestionId` | 404 |
| 5장 ⑩ 응시 현황 | `exam_attempt:read` | 시험의 차수에 대해 전체 또는 운영자 또는 강사 | 404, `details.examId` | 학습자는 403(V2-smoke 661), 다른 차수의 운영자는 404(662) |
| 5장 ⑪ 문항 목록(정답 포함) | `exam:read` | 같다. 수강은 범위가 아니다 | 404, `details.examId` | 학습자는 403(V2-smoke 610), 다른 차수의 강사는 404(517) |
| 5장 ⑱ 서술형 답안 목록 | `exam_answer:read` | 같다 | 404, `details.examId` | 다른 차수의 강사는 404(V2-smoke 641) |
| 5장 ⑲ 서술형 채점 | `exam_answer:grade` | 답안의 응시의 시험이 속한 차수에 대해 강사(전체를 허용할지는 10절 2번) | 404, `details.examAnswerId` | 다른 차수의 강사는 404(V2-smoke 644) |
| 5장 ㉝ 응시 추출 | `exam_attempt:export` | 시험의 차수에 대해 전체 또는 운영자 또는 강사 | 404, `details.examId` | 404 |
| 5장 ㉞ 답안 추출 | `exam_answer:export` | 같다 | 404, `details.examId` | 404 |
| 7.3 만료 자동 제출 | 사용자 권한을 확인하지 않는다(`SYSTEM` 주체) | 판단하지 않는다 | - | 권한 선언이 없는 빈을 호출한다 |

판단의 순서는 CLAUDE.md의 "권한 확인, 요청 객체 검증, 데이터 접근 확인, 업무 규칙 검증"이다. 그래서 다른 사용자의 응시에 형식이 올바르지 않은 답안을 저장하면 400이 먼저 반환된다(요청 객체 검증이 데이터 접근 확인보다 앞이다). 유형별 답안 형식처럼 대상을 읽어야 알 수 있는 검증은 데이터 접근 확인 뒤의 업무 규칙이다.

### 6.3 범위 밖과 없음의 구분

- 대상이 없을 때와 범위 밖일 때는 같은 메서드로 예외를 생성한다(`ExamExceptions.notFound(examId)`처럼). 응답으로 대상의 존재 여부가 드러나지 않는다.
- 하위 대상의 ID로 접근할 때는 소속 차수까지 거슬러 올라간다(API 1556 ②). 답안 → 응시(`ATTEMPT_ID`) → 시험(`EXAM_ID`) → 차수(`CLASS_ID`), 응시 → 수강 건(`ENROLLMENT_ID`) → 사용자(`USER_ID`)이다. `EXAM_ATTEMPT`, `EXAM`은 자기 모듈의 테이블이므로 답안과 응시의 조회 SQL에서 조인해 `EXAM_ID`, `CLASS_ID`를 함께 읽을 수 있다. 수강 건의 `USER_ID`는 다른 모듈의 테이블의 값이고 판단에 쓰는 값이다(10절 24번).
- `details`의 ID는 경로나 요청에 있던 ID로 한다. 답안은 있는데 범위 밖인 채점 요청은 `details.examAnswerId`이다. 거슬러 올라가다 알게 된 ID(시험, 차수)는 담지 않는다.
- 4장 ⑬은 본인 판단을 먼저 하면 학습자의 요청에서 차수 Service의 호출을 생략할 수 있다. 순서는 결과에 영향을 주지 않는다.
- 전체 범위를 가진 사용자가 없는 차수의 ID로 4장 ⑧이나 5장 ④를 요청하는 경우가 남는다. `ClassService.isOperator`는 차수가 없어도 false를 반환할 뿐이고(NEW classes/service/ClassService.java 31~32의 주석) 전체 범위는 차수를 확인하지 않으므로, 그대로 두면 ⑧은 빈 배열, ④는 외래키 오류(400 `COMMON_CONSTRAINT_VIOLATION`)가 된다. 공지에도 같은 문제가 남아 있다(CLAUDE.md "아직 구현하지 않은 것"의 마지막 항목). 차수가 있는지를 묻는 메서드가 차수 모듈에 필요하다(7.1절).

### 6.4 목록 API의 조회 조건

- 이 범위의 목록은 모두 부모(차수 또는 시험)의 아래에 있다. 부모에 대한 접근을 먼저 판단해 범위 밖이면 404를 반환하고, 통과하면 부모의 ID로 조회한다. 조회 조건에 현재 사용자의 범위를 넣지 않는다.
  - ⑧: `CLASS_ID = #{classId}`. 페이지 없음.
  - ⑩, ㉝: `EXAM_ID = #{examId}`와 `status`, `keyword`.
  - ⑪: `EXAM_ID = #{examId}`. 페이지 없음.
  - ⑱: `Q.EXAM_ID = #{examId} AND Q.TYPE = 'ESSAY'`와 `graded`.
- 현재 사용자로 한정하는 곳은 ⑧의 `myAttempt` 하나이다. 현재 사용자의 그 차수 수강 건(`ENROLLED`, `COMPLETED` 가운데 가장 최근)의 응시만 집계한다.
- 명세 6.2의 "목록 조회는 오류 없이 범위 안의 데이터만 돌려준다"(API 1544)는 부모가 없는 목록(`/notices`, `/classes`)에 해당하는 문장으로 읽었다. 근거는 ⑧의 고유 오류가 404인 것(API 1013), UC-M07과 UC-M11의 대안 흐름 "담당하지 않는 과정이면 찾을 수 없다고 안내한다"(UC 655, 703), v2의 동작(V2-smoke 641, 662)이다. 공지의 목록(`NoticeService.createQueryCriteria`가 `operatorId`로 한정한다. NEW notice/service/NoticeService.java 73~75)과는 모양이 다르다.

## 7. 다른 모듈과의 관계

모듈의 이름은 `ORCHESTRATION.md` 42~50줄의 잠정 방향을 따랐다(identity, development, course, classes(차수, 담당자, 차시, 수강, 차시 진도), learning(과제, 제출, 시험, 문항, 응시, 답안), survey, notice, completion(수료 판정)). 정해진 것이 아니다.

### 7.1 이 범위가 다른 모듈에 묻거나 시키는 것

| 상대 | 무엇을 | 왜 | v2의 호출 위치 | NEW의 현재 |
|---|---|---|---|---|
| 차수 | 이 사용자가 이 차수의 운영자로 지정되었는가 | 시험과 문항의 관리(5장 ④~⑨), 조회와 추출의 담당 판단 | `ClassAccess.staff`(`ExamService` 65, `LearningAccess` 42), `ClassAccess.enrolled`(`ExamService` 58), `classAccess.isStaff`(`ExamAttemptService` 173) | `ClassService.isOperator`가 있다 |
| 차수 | 이 사용자가 이 차수의 강사로 지정되었는가 | 서술형 채점(5장 ⑲), 조회와 추출의 담당 판단 | 같은 곳(v2는 자리를 권한표로 구분한다) | 없다 |
| 차수 | 이 차수가 있는가 | 전체 범위 사용자의 요청에서 없는 차수를 404로 응답하기 위해(6.3절) | `classMapper.findById(...).orElseThrow`(V2 classes/service/ClassAccess.java 66, 84) | 없다 |
| 수강 | 이 수강 건이 이 사용자의 것인가. 수강 건의 상태와 소속 차수 | 응시 시작(본인, `ENROLLED`, 시험과 같은 차수), 응시와 답안의 본인 판단 | `ClassAccess.myActiveEnrollment`(`ExamAttemptService` 76), `myEnrollment`(113, 286), `getEnrollment`(171) | 없다 |
| 수강 | 이 사용자가 이 차수를 `ENROLLED` 또는 `COMPLETED`로 수강하는가. 그 가운데 가장 최근의 수강 건 | 시험 목록의 본인 판단과 `myAttempt` | `ClassAccess.enrolled`(`ExamService` 58) → `myLearning`(V2 classes/service/ClassAccess.java 111~113) | 없다 |
| 수강, 사용자 | 응시자의 `userId`, `userName` | 응답의 표시용 값(4장 ⑨ ⑩, 5장 ⑩ ⑱, 추출) | SQL 조인(V2-XML learning/ExamAttemptMapper.xml 80~84, ExamAnswerMapper.xml 81~87), 단건은 `UserDirectory.name`(`ExamAttemptService` 297~308) | 표시용 값은 조회 SQL에서 조인한다(CLAUDE.md "보조 클래스") |
| 수료 판정 | 이 수강 건의 수료 조건을 다시 검사하라 | 응시가 확정된 뒤(제출, 서술형 채점, 만료 자동 제출. API 1065, 1390, 1773) | `ExamGrader` 107 `completionService.recheck(attempt.getEnrollmentId())` | 없다 |
| 과정 | 과정의 시험과 문항 | 차수 개설 때의 복제 원본 | `LearningCurriculumCopier` 66, 78(`CourseCurriculumReader.exams`, `examQuestions`) | 없다 |
| 공통(문항) | `QuestionType`, 유형별 문항 규칙, 선택지 JSON의 변환 | 개발 시험 문항, 과정 시험 문항과 같은 규칙(API 452~467과 1229~1244가 같다) | V2 common/QuestionType.java, QuestionRules.java, ChoicesJson.java | 없다(10절 18번) |
| 알림 | 응시 결과의 알림 | 서술형 채점으로 확정된 뒤(API 1390) | 구현하지 않았다 | 수단이 없다 |
| 감사 로그 | 추출의 기록 | API 144 | 구현하지 않았다 | 수단이 없다 |

수강 건의 상태가 응시 도중에 변경되는 경우(강제 취소, 수강 기간 만료)의 규칙은 명세에 없다. v2는 답안 저장과 제출에서 수강 상태를 확인하지 않고(소유만 확인한다), 확정 뒤의 수료 재검사는 수강 건이 `ENROLLED`가 아니면 아무것도 하지 않는다(V2 classes/service/CompletionService.java 50~52). 강제 취소된 뒤에도 응시 기록과 결과는 남는다(V2-smoke 916, 920).

### 7.2 다른 모듈이 이 범위에 묻거나 시키는 것

| 상대 | 무엇을 | 왜 | v2의 호출 위치 |
|---|---|---|---|
| 차수(개설) | 과정의 시험과 문항을 이 차수로 복제하고 건수(`exams`, `examQuestions`)를 반환하라 | 차수 개설(3장 ③)의 처리와 응답 `copied`(API 657, 665) | `ClassService`가 `CurriculumCopier` 구현을 모두 부른다(V2 classes/service/ClassService.java 137~139) → `LearningCurriculumCopier.copyFromCourse`(44~97) |
| 수료 판정 | 이 수강 건이 합격한 필수 시험의 수와 그 차수의 필수 시험의 수 | 수료 조건 ③(API 1765) | `CompletionService`가 `CompletionCondition` 구현을 모두 부른다(V2 classes/service/CompletionService.java 35~45, 56~60) → `ExamCompletionCondition.progress` |
| 수강(조회) | 같은 두 값 | 수강 응답의 `examPassed`, `examTotal`(API 805) | `EnrollmentService` 273~284 → `CompletionService.stats` |

- 수강 목록(여러 건)의 `examPassed`, `examTotal`을 수강 건마다 Service에 물으면 건마다 쿼리가 실행된다. 표시용 값이므로 수강 쪽의 조회 SQL이 `EXAM`, `EXAM_ATTEMPT`를 서브쿼리로 읽는 선택지가 있다(CLAUDE.md "표시하기만 하는 값은 조회 SQL에서 그 테이블을 조인해 함께 읽는다"). 수료 판정에 쓰는 값은 판단이므로 이 범위의 Service에 묻는다.
- 차수나 수강 건을 삭제할 때 시험 데이터를 함께 삭제하는 요청은 없다. 차수의 삭제 API가 없고(`class`의 액션에 delete가 없다. API 1569), 수강의 취소는 상태의 변경이다. v2의 `deleteByClassId`, `deleteByEnrollmentId`는 쓰이지 않는다.

### 7.3 순환 의존

| 순환 | 한쪽 | 반대쪽 |
|---|---|---|
| 시험과 차수 | 시험 → 차수: 담당 판단 | 차수 → 시험: 개설 때의 복제 |
| 시험과 수강 | 시험 → 수강: 본인 판단, 응시 시작의 상태 확인 | 수강 → 시험: `examPassed`, `examTotal` |
| 시험과 수료 판정 | 시험 → 수료 판정: 확정 뒤의 재검사 요청 | 수료 판정 → 시험: 시험 조건의 조회 |

- v2는 차수 모듈이 인터페이스(`CurriculumCopier`, `CompletionCondition`)를 갖고 학습 모듈이 구현해, 코드의 의존을 학습 → 차수 한 방향으로 두었다. V2 전체에서 `com.example.lms.learning`을 import하는 다른 모듈은 없다(grep 0건).
- NEW의 규칙으로는 이 방법을 그대로 쓸 수 없다. Service가 주입받는 것은 자기 모듈의 매퍼, 다른 모듈의 Service, 자기 모듈의 `{Entity}AccessChecker`뿐이라 인터페이스 구현의 목록을 주입받는 자리가 없다.
- `ORCHESTRATION.md`의 잠정 방향은 한 방향 의존(course ← classes ← learning, completion → classes, learning, survey)과 반대 방향의 스프링 이벤트(동기, 같은 트랜잭션)이다. 이 범위에 적용하면 다음과 같다.
  - 시험 → 수료 판정: 시험이 "응시가 확정되었다"는 이벤트(수강 건 ID)를 발행하고 수료 판정이 받아 재검사한다. 수료 판정은 시험 Service의 조건 메서드를 부른다(completion → learning, 한 방향).
  - 차수 → 시험: 차수가 "차수가 개설되었다"는 이벤트(차수 ID, 과정 ID, 시작일, 종료일)를 발행하고 시험이 받아 복제한다. 복제 건수를 개설의 응답에 담는 방법이 따로 필요하다(8.6절 3번).
  - 수강 → 시험: `examPassed`, `examTotal`은 수강 쪽 SQL의 서브쿼리로 읽거나 수료 판정 모듈이 제공한다.
- 이벤트를 받는 쪽은 시스템 처리로 실행해야 한다. 강사는 `survey:read`가 없어(API 1598) 채점 뒤의 수료 판정을 강사의 권한으로 실행하면 설문 조건을 확인할 때 403이 된다(`dossier-classes.md` 요약 7번도 같은 점을 적었다).

### 7.4 과제 쪽과의 경계

과제, 과제 제출, 제출 이력, 차시 진도는 `dossier-learning-a.md`의 범위이다. 이 문서는 다루지 않는다. 두 범위가 함께 쓰거나 맞추어야 하는 것은 다음과 같다.

| 항목 | v2에서 함께 쓰는 것 | 맞추어야 하는 것 |
|---|---|---|
| 담당 범위 판단 | `LearningAccess`가 `staffAssignment`(31~36)와 `staffExam`(39~44)을 함께 갖는다 | 자리의 규칙(등록, 수정, 삭제는 운영자 자리, 채점은 강사 자리, 조회와 추출은 운영자 또는 강사 자리). `dossier-learning-a.md` 요약 4번과 같다. 판단 클래스는 대상마다 두므로(과제 쪽은 `AssignmentAccessChecker`, `SubmissionAccessChecker`를 제안했다) 전체, 운영자, 강사를 묻는 private 메서드가 클래스마다 중복된다 |
| 본인 판단 | `ClassAccess.myEnrollment`, `myActiveEnrollment`, `enrolled` | 수강 건의 소유와 상태를 묻는 방법, `ENROLLMENT_NOT_ENROLLED`를 생성하는 곳 |
| 차수 개설의 복제 | `LearningCurriculumCopier.copyFromCourse` 한 메서드가 과제(51~62)와 시험(64~90)을 한 트랜잭션에서 복제하고 `assignments`, `exams`, `examQuestions`를 함께 반환한다 | 복제를 시작하는 방법(이벤트 또는 호출), 건수를 반환하는 방법, 일정의 시간대 |
| 수료 재검사 | `SubmissionService` 83, 129, 189와 `ExamGrader` 107이 같은 `CompletionService.recheck`를 부른다 | 재검사를 요청하는 방법(이벤트의 이름과 내용) |
| 수료 조건 | `AssignmentCompletionCondition`, `ExamCompletionCondition` | 조건을 제공하는 메서드의 모양 |
| 추출 | `CsvFiles.export` | 공통 기능의 위치, 형식, 상한, 감사 로그 |
| 모듈 | `learning` 한 모듈 | 모듈과 패키지의 이름, 메시지 파일과 오류 코드 enum을 접두어(`ASSIGNMENT_`, `EXAM_`)마다 나누는 방법 |
| 404의 `details` | 없다 | ID의 이름(`classId`, `enrollmentId`) |

## 8. 목표 구조 제안

이 절은 모두 제안이다. CLAUDE.md의 규칙과 공지 모듈의 방식에 맞추었고, 규칙만으로 정해지지 않는 것은 선택지를 적고 10절로 넘겼다. 클래스와 메서드의 이름은 원문에 없는 것이다.

### 8.1 모듈과 패키지

```
com.example.lms.learning            모듈 이름은 잠정이다(ORCHESTRATION.md 44줄. 과제, 제출과 같은 모듈)
├─ common          ExamErrorCode, ExamExceptions, 권한 상수
├─ rest            Controller
├─ job             ExamExpiryJob (@Scheduled). 공지에는 없는 자리이다
├─ service         ExamService, ExamAttemptService, ExamAccessChecker, static 보조 클래스
│   └─ dto         요청, 응답 DTO, 정렬 enum
└─ repository      ExamMapper, ExamQuestionMapper, ExamAttemptMapper, ExamAnswerMapper
    └─ dto         엔티티, 조회 결과, 조회 조건, enum

resources/mapper/learning/      ExamMapper.xml, ExamQuestionMapper.xml, ExamAttemptMapper.xml, ExamAnswerMapper.xml
resources/messages/             exam.properties, exam_en.properties
```

- 오류 코드 enum은 접두어마다 하나이다(NEW common/error/ErrorCode.java 7~8 "접두어는 enum 이름에서 ErrorCode를 뗀 것이다"). 명세의 코드가 `EXAM_`으로 시작하므로 `ExamErrorCode`이다. 과제와 같은 모듈이면 `learning.common`에 `AssignmentErrorCode`와 `ExamErrorCode`가 함께 있게 된다.
- 메시지 파일은 `messages/exam[_en].properties`이다. `ErrorCodeTest`는 `messages/*.properties`를 모두 읽으므로(NEW-TEST common/error/ErrorCodeTest.java 72~78) 파일 이름은 자유이지만, 실행 시의 설정은 `application.yml`의 `spring.messages.basename`(6줄, 지금은 `messages/common,messages/notice`)에 추가해야 한다.
- 매퍼 XML은 `mapper-locations: classpath:mapper/**/*.xml`(NEW `application.yml` 27)이라 폴더만 추가하면 된다.

### 8.2 Service의 분할과 공개 메서드

Service는 둘로 나눈다(제안). 셋으로 나누는 선택지는 10절 6번에 적었다.

`ExamService`: 시험과 문항. `@Service @Validated @RequiredArgsConstructor @Transactional`. 주입: `ExamMapper`, `ExamQuestionMapper`, `ExamAttemptMapper`(응시 기록의 확인), `ExamAccessChecker`.

| 공개 메서드 | API | 권한 | 반환 |
|---|---|---|---|
| `search(@NotNull UUID classId)` | 4장 ⑧ | `exam:read` | `List<ExamResponse>` |
| `create(@NotNull UUID classId, @Valid ExamCreateRequest request)` | 5장 ④ | `exam:create` | 시험 ID를 담은 응답 |
| `update(@NotNull UUID examId, @Valid ExamUpdateRequest request)` | 5장 ⑤ | `exam:update` | `ExamResponse` |
| `delete(@NotNull UUID examId)` | 5장 ⑥ | `exam:delete` | 없음 |
| `searchQuestions(@NotNull UUID examId)` | 5장 ⑪ | `exam:read` | `List<ExamQuestionResponse>` |
| `createQuestion(@NotNull UUID examId, @Valid ExamQuestionCreateRequest request)` | 5장 ⑦ | `exam:update` | 문항 ID를 담은 응답 |
| `updateQuestion(@NotNull UUID examId, @NotNull UUID examQuestionId, @Valid ExamQuestionUpdateRequest request)` | 5장 ⑧ | `exam:update` | `ExamQuestionResponse` |
| `deleteQuestion(@NotNull UUID examId, @NotNull UUID examQuestionId)` | 5장 ⑨ | `exam:update` | 없음 |
| 복제(이름과 모양은 8.6절 3번) | 3장 ③의 처리 | `class:create`(유스케이스의 권한) | 복제 건수 |

`ExamAttemptService`: 응시, 답안, 제출, 결과, 채점, 응시 현황, 서술형 답안, 추출, 만료 자동 제출. 주입: 매퍼 4개, 수강의 Service(본인 판단과 상태), `ExamAccessChecker`.

| 공개 메서드 | API | 권한 | 반환 |
|---|---|---|---|
| `start(@NotNull UUID examId, @Valid ExamAttemptCreateRequest request)` | 4장 ⑨ | `exam_attempt:create` | `ExamAttemptResponse`(문항 포함) |
| `get(@NotNull UUID examAttemptId)` | 4장 ⑩ | `exam_attempt:read` | `ExamAttemptResponse`(문항, 저장한 답안 포함) |
| `saveAnswer(@NotNull UUID examAttemptId, @NotNull UUID examQuestionId, @Valid ExamAnswerUpdateRequest request)` | 4장 ⑪ | `exam_attempt:update` | 없음 |
| `submit(@NotNull UUID examAttemptId)` | 4장 ⑫ | `exam_attempt:submit` | 제출 결과 응답 |
| `getResult(@NotNull UUID examAttemptId)` | 4장 ⑬ | `exam_attempt:read` | 결과 응답 |
| `search(@NotNull UUID examId, @Valid ExamAttemptSearchRequest request)` | 5장 ⑩ | `exam_attempt:read` | `PageResponse<ExamAttemptResponse>` |
| `export(@NotNull UUID examId, @Valid ExamAttemptExportRequest request)` | 5장 ㉝ | `exam_attempt:export` | 8.6절 9번 |
| `searchAnswers(@NotNull UUID examId, @Valid ExamAnswerSearchRequest request)` | 5장 ⑱ | `exam_answer:read` | `PageResponse<ExamAnswerResponse>` |
| `gradeAnswer(@NotNull UUID examAnswerId, @Valid ExamAnswerGradeRequest request)` | 5장 ⑲ | `exam_answer:grade` | 채점 결과 응답 |
| `exportAnswers(@NotNull UUID examId, @Valid ExamAnswerExportRequest request)` | 5장 ㉞ | `exam_answer:export` | 8.6절 9번 |
| `searchExpired()` | 7.3 | 8.6절 1번 | 종료 시각이 지난 진행 중 응시의 ID 목록 |
| `submitExpired(@NotNull UUID examAttemptId)` | 7.3 | 8.6절 1번 | 없음 |
| 수료 조건의 판단(예: `hasPassedRequired(@NotNull UUID classId, @NotNull UUID enrollmentId)`) | 7.1 ③ | 8.6절 1, 2번 | boolean |

- 제출(`submit`), 만료 제출(`submitExpired`), 응시 시작의 자동 제출(5.6절 F1)은 같은 private 메서드(자동 채점과 상태 저장)를 쓰고, 제출과 채점(`gradeAnswer`)은 같은 private 메서드(확정)를 쓴다. 공개 메서드끼리는 부르지 않는다.
- 이름은 "Service의 주 대상은 이름에 넣지 않는다"에 맞추었다. `ExamAttemptService`의 주 대상은 응시이므로 `start`, `get`, `submit`, `search`이고 답안은 `saveAnswer`, `searchAnswers`, `gradeAnswer`, `exportAnswers`이다.
- 순수한 계산은 static 보조 클래스로 뺀다. 이름에 하는 일이 드러나면 `Util`을 붙이지 않는다.
  - `ExamScoreCalculator`(제안): 정답과 일치하는지의 판정, 점수 환산(`획득 점수 * 100 / 총 배점`, 총 배점 0이면 0), 합격 판정(`score >= passScore`), 종료 시각(`min(startedAt + timeLimitMin, closeAt)`), 만료 여부(`now > expiresAt`).
  - `ExamQuestionValidator`(제안): 유형별 문항 규칙과 답안 형식의 검사. 위반(필드, 값, 사유)을 반환하고 예외는 Service의 본문이 `ExamExceptions`로 생성해 던진다.

### 8.3 Controller의 분할(경로 기준)

이 범위의 경로는 네 묶음이다.

| 경로 | API |
|---|---|
| `/classes/{classId}/exams` | 4장 ⑧, 5장 ④ |
| `/exams/{examId}`, `/exams/{examId}/exam-questions[/{examQuestionId}]`, `/exams/{examId}/exam-attempts[/export]`, `/exams/{examId}/exam-answers[/export]` | 5장 ⑤~⑪, 4장 ⑨, 5장 ⑱, ㉝, ㉞ |
| `/exam-attempts/{examAttemptId}[/exam-answers/{examQuestionId} \| /submit \| /result]` | 4장 ⑩~⑬ |
| `/exam-answers/{examAnswerId}/grade` | 5장 ⑲ |

| 선택지 | Controller | 문제 |
|---|---|---|
| (가) 경로의 첫 마디를 가진 모듈의 Controller | `/classes/{classId}/exams`는 차수 모듈의 `ClassController`, 나머지는 `ExamController`, `ExamAttemptController`, `ExamAnswerController` | 공지의 선례(`POST /notices/{noticeId}/notice-reads`가 `NoticeController`에 있다)를 그대로 적용한 것이다. 차수 모듈의 `rest`가 학습 모듈의 Service를 부르게 되어 모듈의 의존이 차수 → 학습이 된다. 과제(`/classes/{classId}/assignments`), 설문(`/classes/{classId}/surveys`)도 같은 모양이라 `ClassController`가 여러 모듈의 Service를 주입받는다 |
| (나) v2의 방식 | `ExamController`(시험, 문항), `ExamAttemptController`(응시, 답안, 채점, 추출) | 하위 리소스 기준이라 "Controller는 경로를 따른다"와 다르다 |
| (다) 모듈 안에서 경로를 따른다(제안) | `ClassExamController`(`/classes/{classId}/exams`), `ExamController`(`/exams/**`), `ExamAttemptController`(`/exam-attempts/**`), `ExamAnswerController`(`/exam-answers/**`) | 네 개가 된다. `ClassExamController`는 메서드 둘, `ExamAnswerController`는 하나이다 |

- `dossier-learning-a.md` 8.6절은 과제에 대해 리소스로 묶는 분할을 제안했다(`AssignmentController`가 `/classes/{classId}/assignments`와 `/assignments/{assignmentId}`를 함께 받는다. (나)에 가깝다). 두 범위가 같은 규칙을 써야 하므로 10절 7번에서 함께 정한다.
- (다)에서 `ExamController`는 `ExamService`와 `ExamAttemptService`를 함께 부른다(`/exams/{examId}/exam-attempts`의 응시 시작과 응시 현황, `/exams/{examId}/exam-answers`의 서술형 답안 목록, 두 추출). 공지의 `NoticeController`가 두 Service를 부르는 것과 같은 모양이다(NEW notice/rest/NoticeController.java 51~52).
- "Controller와 Service의 메서드 이름은 같게 한다"와 "주 대상은 이름에 넣지 않는다"가 여기서 부딪힌다. `ExamController`에서 응시 현황의 메서드를 `search`라고 하면 시험의 목록으로 읽힌다. Controller는 `searchAttempts`, Service는 `search`가 되어 이름이 달라진다(10절 7번).
- 태그는 `OpenApiConfig`의 상수로 준다(NEW common/web/OpenApiConfig.java의 `TAG_NOTICE`, `TAG_PUBLISHED_NOTICE`와 같은 방식). 공통 파일의 수정이다.
- Controller 메서드는 경로의 ID와 요청 객체 하나만 받고(`@ParameterObject`, `@RequestBody`), `@Valid`를 붙이지 않는다. 등록은 `@ResponseStatus(HttpStatus.CREATED)`, 답안 저장과 삭제는 `NO_CONTENT`이다.

### 8.4 클래스 목록

`learning.common`

| 클래스 | 내용 |
|---|---|
| `ExamErrorCode` | `EXAM_NOT_OPEN`, `EXAM_ATTEMPT_LIMIT_EXCEEDED`, `EXAM_ATTEMPT_EXPIRED`. 본문 검증의 사유 코드를 이 enum에 둘지는 10절 9번 |
| `ExamExceptions`(static) | 찾지 못함: `notFound(examId)`, `classNotFound(classId)`, `enrollmentNotFound(enrollmentId)`, `questionNotFound(examQuestionId)`, `attemptNotFound(examAttemptId)`, `answerNotFound(examAnswerId)`. 상태: `hasAttempts(examId)`, `attemptInProgress(...)`, `notInProgress(...)`, `notSubmitted(...)`, `notEssay(...)`, `invalidState(examAttemptId)`(조회한 뒤 다른 요청이 상태를 변경한 경우). 고유 코드: `notOpen(...)`, `attemptLimitExceeded(...)`, `attemptExpired(...)`. 검증: 문항 규칙, 답안 형식, 점수 범위, 정렬 순서 중복. `ENROLLMENT_NOT_ENROLLED`는 10절 10번 |
| 권한 상수 | `ExamPermissions`(`READ`, `CREATE`, `UPDATE`, `DELETE`), `ExamAttemptPermissions`(`READ`, `CREATE`, `UPDATE`, `EXPORT`, `SUBMIT`), `ExamAnswerPermissions`(`READ`, `EXPORT`, `GRADE`). 리소스마다 나눌지 한 클래스에 둘지는 10절 23번(공지는 `NoticePermissions`에 `notice_read:create`를 `MARK_READ`로 함께 둔다. NEW notice/common/NoticePermissions.java 18~19) |

메시지 파일(`messages/exam.properties`, `messages/exam_en.properties`)에는 `error.EXAM_NOT_OPEN`, `error.EXAM_ATTEMPT_LIMIT_EXCEEDED`, `error.EXAM_ATTEMPT_EXPIRED`를 둔다. `ErrorCodeTest.모든_코드에_한국어와_영어_메시지가_있다`가 모든 `ErrorCode` enum의 상수에 한국어와 영어 메시지가 있는지, 두 메시지의 `{이름}` 자리가 같은지, 영어 메시지가 한국어와 다른지를 확인하므로(NEW-TEST common/error/ErrorCodeTest.java 19~43) enum에 상수를 추가하면 두 파일에 함께 추가한다. `{이름}` 자리는 `details`의 값으로 채우므로 10절 10번의 `details`와 함께 정한다.

`learning.rest`: 8.3절의 Controller. `learning.job`: `ExamExpiryJob`.

`learning.service`

| 클래스 | 내용 |
|---|---|
| `ExamService`, `ExamAttemptService` | 8.2절 |
| `ExamAccessChecker`(`@Component`) | 주입: `ClassService`, 수강의 Service. boolean만 반환한다. `isCourseManager()`, `canSearch(classId)`(4장 ⑧: 전체, 운영자, 강사, 수강), `canCreate(classId)`(5장 ④: 전체, 운영자), `canRead(exam)`(5장 ⑩ ⑪ ⑱ ㉝ ㉞: 전체, 운영자, 강사), `canWrite(exam)`(5장 ⑤~⑨: 전체, 운영자), `canGrade(answer)`(5장 ⑲: 강사. 전체는 10절 2번), `canTake(attempt)`(4장 ⑩ ⑪ ⑫: 본인), `canReadResult(attempt)`(4장 ⑬: 본인 또는 `canRead`와 같은 범위) |
| `ExamScoreCalculator`, `ExamQuestionValidator`(static) | 8.2절 |

- 공지의 `canRead`, `canWrite`, `canCreate` 셋으로는 부족하다. 읽는 범위가 API마다 다르고(응시 정보는 본인, 결과는 본인과 담당과 전체, 문항 목록은 담당과 전체), 채점은 쓰기와 자리가 다르다. 판단 메서드의 이름과 수는 10절 6번과 함께 정한다.
- 판단 메서드는 대상을 그대로 받는다. 그러려면 응시 엔티티가 `classId`(시험에서)와 `userId`(수강 건에서)를, 답안 엔티티가 `examId`, `classId`를 함께 가져야 한다(조회 SQL의 조인. 6.3절).

`learning.service.dto`

| 종류 | 클래스 | 필드와 검증 |
|---|---|---|
| 요청 | `ExamCreateRequest`, `ExamUpdateRequest` | `title`(`@NotBlank @Size(max = 200)`), `timeLimitMin`(`@NotNull @Min(1) @Max(300)`), `passScore`(`@NotNull @Min(0) @Max(100)`), `maxAttempts`(`@NotNull @Min(1) @Max(10)`), `required`(`boolean`, 초기값 true), `openAt`, `closeAt`(`@NotNull Instant`). 클래스에 `@Ordered(first = "openAt", second = "closeAt", strict = true)` |
| 요청 | `ExamQuestionCreateRequest`, `ExamQuestionUpdateRequest` | `type`(`@NotNull`), `question`(`@NotBlank @Size(max = 2000)`), `choices`(`List<String>`), `answer`(`String`), `points`(`@NotNull @Min(1) @Max(100)`), `sortOrder`(`@NotNull @Min(1)`). 유형별 규칙은 본문에서 검사한다 |
| 요청 | `ExamAttemptCreateRequest` | `enrollmentId`(`@NotNull UUID`) |
| 요청 | `ExamAnswerUpdateRequest` | `answerText`(`@NotBlank @Size(max = 5000)`). 유형별 형식은 본문에서 검사한다. 이름은 명세의 규칙(API 17)을 따랐다. v2는 `ExamAnswerSaveRequest`이다(10절 25번) |
| 요청 | `ExamAnswerGradeRequest` | `score`(`@NotNull @Min(0)`), `feedback`(`@Size(max = 2000)`). 배점 초과는 본문에서 검사한다 |
| 요청 | `ExamAttemptSearchRequest` | `status`(`AttemptStatus`), `keyword`(`@Size(max = 50)`), `page`(`@Min(0)`, 기본 0), `size`(`@Min(1) @Max(100)`, 기본 20), `sort`(`@SortOptions(ExamAttemptSort.class)`) |
| 요청 | `ExamAnswerSearchRequest` | `graded`(`Boolean`. 생략과 false를 구분해야 하므로 기본형이 아니다), `page`, `size`, `sort`(`@SortOptions(ExamAnswerSort.class)`) |
| 요청 | `ExamAttemptExportRequest`, `ExamAnswerExportRequest` | `format`과 목록의 필터(10절 13번) |
| 정렬 | `ExamAttemptSort` | `SUBMITTED_AT_DESC("submittedAt,desc")`, `SUBMITTED_AT_ASC("submittedAt,asc")`, `SCORE_DESC("score,desc")`, `SCORE_ASC("score,asc")`. 기본값은 10절 12번 |
| 정렬 | `ExamAnswerSort` | `ANSWERED_AT_ASC("answeredAt,asc")`, `ANSWERED_AT_DESC("answeredAt,desc")`. 기본값은 10절 12번 |
| 응답 | `ExamResponse` | `id`, `classId`, `title`, `timeLimitMin`, `passScore`, `maxAttempts`, `required`, `openAt`, `closeAt`, `ungradedAnswerCount`, `myAttempt`(`attemptCount`, `bestScore`, `passed`, `canAttempt`를 담는 클래스) |
| 응답 | `ExamQuestionResponse` | `id`, `examId`, `type`, `question`, `choices`, `answer`, `points`, `sortOrder`(정답 포함) |
| 응답 | `ExamAttemptResponse` | `id`, `examId`, `enrollmentId`, `userId`, `userName`, `attemptNo`, `status`, `score`, `passed`, `startedAt`, `expiresAt`, `submittedAt`, `questions`(정답 필드가 없는 문항 클래스의 목록), `savedAnswers`(`examQuestionId`, `answerText`) |
| 응답 | 제출 결과, 응시 결과, 채점 결과, 등록 결과 | 명세의 필드대로 따로 둔다. 이름은 10절 8번 |
| 응답 | `ExamAnswerResponse` | `examAnswerId`, `examAttemptId`, `userName`, `examQuestionId`, `question`, `answerText`, `points`, `score`, `answeredAt` |

요청 DTO와 응답 DTO에는 `@AllArgsConstructor`를 붙이지 않고, 응답은 Service의 private static `toResponse`가 setter로 채운다.

`learning.repository`

| 매퍼 | 메서드(제안) |
|---|---|
| `ExamMapper` | `insert(exam)`, `update(exam)`, `delete(examId)`, `selectById(examId)`, `selectListByClassId(...)`(4장 ⑧. 조회 전용 결과), `selectRequiredCount(classId)`(수료 조건, `examTotal`) |
| `ExamQuestionMapper` | `insert(question)`, `update(question)`, `delete(examQuestionId)`, `deleteByExamId(examId)`, `selectById(examQuestionId)`, `selectListByExamId(examId)`, `existsSortOrder(examId, sortOrder, excludedId)`(차수의 `ClassMapper.existsStaff`와 같은 모양. 이름은 10절 25번) |
| `ExamAttemptMapper` | `insert(attempt)`, `update(attempt, expectedStatus)`(조회했을 때의 상태와 다르면 0행), `selectById(examAttemptId)`, `selectByIdForUpdate(examAttemptId)`(채점의 행 잠금. 10절 16번), `selectListByExamIdAndEnrollmentId(examId, enrollmentId)`, `existsByExamId(examId)`(응시 기록의 확인), `selectList(criteria)`, `selectCount(criteria)`, `selectListForExport(criteria)`, `selectExpiredIds(now)`(배치의 대상. `STATUS = 'IN_PROGRESS' AND EXPIRES_AT < #{now}`, `IX_EXAM_ATTEMPT_2`를 쓴다), 수료 조건의 조회 |
| `ExamAnswerMapper` | `insert(answer)`, `update(answer)`, `selectById(examAnswerId)`, `selectListByAttemptId(attemptId)`, `selectByAttemptIdAndQuestionId(attemptId, questionId)`, `selectEssayList(criteria)`, `selectEssayCount(criteria)`, `selectCountForExport(examId)`, `selectListForExport(examId)` |

- 매퍼의 메서드는 XML의 SQL 하나와 일대일이고 default 메서드를 두지 않는다. 수정 일시는 Service의 private 메서드가 넣는다.
- v2의 `findByExamIdOrderByOpenAt` 같은 이름은 `selectListByClassId`처럼 SQL의 동사로 시작하는 이름으로 변경한다. `selectList`, `selectCount`는 조건 객체 하나를 받는다.
- SQL은 모두 대문자로 쓰고 SELECT와 INSERT의 컬럼은 한 줄에 하나씩 적는다. `resultMap`을 쓰지 않는다.

`learning.repository.dto`

| 클래스 | 내용 |
|---|---|
| `ExamEntity`, `ExamQuestionEntity`, `ExamAttemptEntity`, `ExamAnswerEntity` | 테이블의 컬럼과 표시용, 판단용으로 조인한 값. `ExamAttemptEntity`에는 `userId`, `userName`, `classId`. `ExamAnswerEntity`에는 `examId`, `classId`와 문항의 `type`, `points`. 상태를 묻는 메서드(`isInProgress()` 등)는 공지의 `NoticeEntity`와 같은 방식으로 둔다 |
| 4장 ⑧의 조회 결과(예: `ClassExamEntity`) | 시험의 컬럼과 `ungradedAnswerCount`, 현재 사용자의 응시 요약(응시 수, 최고 점수, 합격한 응시의 유무, 확정된 응시의 유무, 종료 시각이 지나지 않은 진행 중 응시의 유무). 테이블 엔티티를 상속하지 않는다 |
| 서술형 답안 목록, 추출의 조회 결과 | 필요한 필드만 둔다. 이름에 `Entity`를 붙인다 |
| `ExamAttemptQueryCriteria`, `ExamAnswerQueryCriteria` | `examId`, 필터, `page`(`PageQuery`) |
| `AttemptStatus` | `IN_PROGRESS`, `SUBMITTED`, `GRADED` |
| `QuestionType` | 위치는 10절 18번 |

테스트(공지의 묶음과 같은 구성)

| 묶음 | 클래스 | 확인하는 것 |
|---|---|---|
| E2E | `ExamE2ETest`(모듈의 최상위 패키지) | 시험 등록 → 문항 등록 → 응시 시작 → 답안 저장 → 제출 → 서술형 채점 → 결과 조회의 주 정상 시나리오. DB 이름은 다른 테스트와 다르게 준다 |
| 매퍼 | `ExamMapperTest`, `ExamQuestionMapperTest`, `ExamAttemptMapperTest`, `ExamAnswerMapperTest`(`@MybatisTest`) | 필터, 정렬, 페이지, `update(attempt, expectedStatus)`의 0행, 만료 대상의 조회, 수료 조건의 집계, 모든 필드를 읽는 테스트 하나씩 |
| Service | `ExamServiceTest`, `ExamAttemptServiceTest` | 9절의 기능. 매퍼와 다른 모듈의 Service는 `@MockitoBean`, `ExamAccessChecker`는 실제 클래스 |
| 순수 단위 | `ExamScoreCalculatorTest`, `ExamQuestionValidatorTest` | 점수 환산과 버림, 합격의 경계, 종료 시각, 만료의 경계, 정답 비교, 유형별 규칙 |
| 배치 | `ExamExpiryJobTest` | Service를 목으로 대체해 응시마다 한 번씩 호출하는지, 한 응시의 실패 뒤에도 나머지를 처리하는지 |
| 공통 동작 | `ExamErrorResponseTest`, `ExamApiDocsTest` | 오류 응답의 형식과 메시지, API 문서 |

### 8.5 공개 메서드의 흐름(제출과 채점)

공지의 "스냅샷을 잡고, 저장하고, 변경된 행이 0이면 예외를 던진다"는 모양에 4.12절의 동시성 수단을 넣은 것이다. 단계의 순서가 요점이고 이름은 제안이다.

```java
@RequirePermission(ExamAttemptPermissions.SUBMIT)
public ExamAttemptSubmitResponse submit(@NotNull UUID examAttemptId) {
    //1. 조회 및 접근 제어
    ExamAttemptEntity attempt = findAttemptOrThrow(examAttemptId);
    if (!accessChecker.canTake(attempt)) {
        throw ExamExceptions.attemptNotFound(examAttemptId);
    }

    //2. 요청 검증
    if (!attempt.isInProgress()) {
        throw ExamExceptions.notInProgress(attempt);
    }

    //3. 제출
    //3.1 상태 저장: 조회한 뒤 다른 요청(중복 제출, 배치)이 상태를 변경한 경우 0행이다
    if (updateStatus(attempt, AttemptStatus.SUBMITTED) == 0) {
        throw ExamExceptions.invalidState(examAttemptId);
    }
    //3.2 자동 채점: 객관식과 단답의 정답 여부와 점수를 저장한다
    boolean essayPending = gradeAutomatically(attempt);
    //3.3 확정: 채점을 기다리는 서술형 답안이 없으면 점수와 합격 여부를 저장한다
    boolean confirmed = !essayPending && confirm(attempt);

    //4. 수료 재검사 요청(확정된 경우)

    //5. 응답 생성 및 반환
    return toSubmitResponse(attempt);
}
```

- 상태 저장(3.1)을 채점(3.2)보다 먼저 한다. 그래야 겹친 요청의 한쪽이 답안을 변경하기 전에 0행으로 끝난다. 같은 트랜잭션이므로 뒤의 단계가 실패하면 상태도 롤백된다.
- `submitExpired`는 1의 접근 제어가 없고, 2에서 진행 중이 아니거나 종료 시각이 지나지 않았으면 아무것도 하지 않고 끝내며, 3.1이 0행이어도 예외를 던지지 않는다.
- `gradeAnswer`는 1에서 답안을 읽고 접근을 판단한 뒤 응시 행을 잠그고(`selectByIdForUpdate`) 2의 규칙(서술형인가, 제출되었는가, 점수가 배점 이하인가)을 검사한다. 3에서 답안을 저장하고 `confirm`을 부른다. 잠금 없이 `confirm`만 부르면 4.12절의 경합에서 응시가 확정되지 않은 채 남는다.
- `confirm`은 응시의 답안을 다시 읽어 점수가 null인 답안이 없으면 점수와 합격 여부를 계산해 `GRADED`로 저장한다. `submit`의 본문에서 상태가 두 번 저장되는 것(`SUBMITTED`, `GRADED`)을 한 번으로 줄일지는 구현할 때 정한다.

### 8.6 규칙을 그대로 적용하기 어려운 곳

1. 시스템 처리(배치)의 실행과 권한 선언
   - 이유: Service의 모든 공개 메서드에 `@RequirePermission`을 붙이는데 배치에는 사용자가 없다. `UserContextUtil.getCurrentUser()`는 요청 밖에서 401이고(NEW security/UserContextUtil.java 21~28), 인증 정보가 없는 상태에서 `@RequirePermission`이 붙은 메서드를 부르면 권한 확인을 통과하지 못한다(어떤 예외가 되는지는 실행해 확인하지 않았다). `Roles`에 `SYSTEM`이 없다(NEW security/Roles.java 6~14).
   - 명세: 시스템 처리는 사용자 권한을 검사하지 않고 `SYSTEM` 주체로 명시해서 실행하며 대상은 네 가지로 한정한다(API 1761). 권한 선언은 "`@RequirePermission` 또는 공개 중 하나"(API 121)라고 적는다.
   - 선택지: (가) 실행하는 쪽(Job, 이벤트 핸들러)이 `SYSTEM` 주체를 `SecurityContextHolder`에 넣고 실행한 뒤 제거한다(`ORCHESTRATION.md`의 잠정 방향 `SystemContextUtil.runAsSystem`). Service의 메서드는 `@RequirePermission(ExamAttemptPermissions.SUBMIT)`처럼 기존 권한을 선언하고 `SYSTEM` 주체가 그 권한을 갖는다. 선언만으로는 "시스템만 부를 수 있다"가 드러나지 않는다. (나) 시스템 전용 권한을 따로 두고 `SYSTEM` 주체만 갖게 한다. 명세 6.3의 권한표에 없는 권한이 생긴다. (다) 시스템 전용 선언(애너테이션)을 따로 둔다. CLAUDE.md의 "모든 공개 메서드에 `@RequirePermission`"을 보완해야 한다.
   - 배치 클래스는 Controller처럼 입구이다. Service를 주입받고 업무 로직을 두지 않는다. 메서드에 `@Transactional`을 붙이지 않고 `searchExpired()`의 결과를 돌며 `submitExpired(examAttemptId)`를 한 번씩 부른다(호출 하나가 트랜잭션 하나). 예외는 배치가 잡아 로그를 남기고 다음 응시로 넘어간다.
   - 서버가 여러 대일 때의 중복 실행은 `update(attempt, expectedStatus)`가 막는다(한쪽은 0행). 배치 자체의 중복 실행을 막는 장치(잠금 테이블 등)는 명세에 없다.
2. 확정 뒤의 수료 재검사
   - 이유: 제출하는 학습자나 채점하는 강사의 권한으로 수료 판정을 실행하면 안 된다(API 124 ⑦ "학습자가 시험을 제출하면 수료 재검사가 권한 부족(403) 없이 동작하는지"). 수료 판정은 시험의 조건을 다시 물으므로 직접 부르면 순환이다(7.3절).
   - 선택지: (가) 이벤트를 발행하고 수료 판정 쪽의 핸들러가 시스템 처리로 실행한다. Service가 `ApplicationEventPublisher`를 주입받아야 하는데 CLAUDE.md의 "Service가 주입받는 것"에 없다(공지는 "이벤트 발송은 자리만 표시해 두었다"). 동기 이벤트이면 같은 트랜잭션이라 재검사가 실패하면 제출도 롤백된다(v2와 같다). (나) 수료 판정의 Service를 직접 부른다. 순환이 생기고, 시스템 주체로 전환하는 일을 부르는 쪽이 하게 된다.
   - 수료 판정이 시험 조건을 묻는 메서드에 `exam_attempt:read`를 선언하면 재검사를 시작하는 학습자와 강사는 그 권한을 가지므로 통과한다(API 1592, 1598). 그러나 강사에게는 `survey:read`가 없어 설문 조건에서 403이 되므로(7.3절) 재검사 전체를 시스템 처리로 실행해야 하고, 그때 이 메서드의 권한 선언은 1번의 결정을 따른다.
   - `actor`(시작한 사용자)를 남기려면 이벤트에 현재 사용자의 ID를 담아야 한다. 배치에서 시작된 처리에는 사용자가 없다.
3. 차수 개설 시의 복제
   - 이유: 복제는 7장의 네 가지 시스템 처리가 아니므로 개설하는 사용자의 권한으로 실행된다. 그 사용자(`COURSE_MANAGER`)는 `class:create`는 있지만 `exam:create`가 없다(API 1596). `ExamService.create`를 재사용하면 403이 된다. 권한은 "업무 기능(유스케이스) 단위로 붙는다"(API 117)이므로 복제 메서드는 `class:create`를 선언해야 한다(다른 모듈의 권한 상수를 참조한다).
   - 건수: 응답 `copied`에 `exams`, `examQuestions`가 있어야 한다. 선택지: (가) 차수 Service가 시험 Service의 복제 메서드를 직접 부르고 건수를 받는다. 차수 → 학습의 의존이 생겨 학습 → 차수(담당 판단)와 순환이 된다. (나) 이벤트로 복제하고 건수는 과정 쪽에 물어 채운다. 복제 건수는 원본의 건수와 같고, 차수 → 과정은 잠정 방향이 허용하는 의존이다. (다) 이벤트 객체에 결과를 적어 넣는다. 이벤트가 값만 담지 않게 된다. (라) 개설을 지휘하는 상위 Service가 차수, 학습, 설문의 Service를 차례로 부른다.
   - 원본(과정의 시험과 문항)은 과정 모듈의 Service로 읽는다. `course:read`는 `COURSE_MANAGER`가 가진다(API 1596).
   - 일정의 기본값(시작일 00:00:00, 종료일 23:59:59)을 어느 시간대의 날짜로 계산할지 명세에 없다(10절 17번).
4. 제출과 채점이 함께 쓰는 확정 로직
   - 이유: Service는 같은 모듈의 Service를 주입받지 않고 공개 메서드끼리 부르지 않는다. v2의 `ExamGrader`(매퍼를 주입받는 보조 빈)는 NEW의 규칙에 없는 종류이다.
   - 선택지: (가) 제출과 채점을 한 Service에 두고 private 메서드로 함께 쓴다(8.2절의 제안). Service가 커진다(공개 메서드 13개). (나) 계산만 static으로 빼고 저장의 흐름은 두 Service의 본문에 각각 적는다. 확정의 저장 코드가 두 군데가 된다. (다) `ExamAccessChecker`처럼 모듈 안의 빈을 하나 더 허용한다. 규칙을 보완해야 한다.
5. 본문에서 하는 조건부 검증
   - 이유: 유형에 따라 필수와 범위가 달라 필드 애너테이션으로 표현할 수 없고, 클래스에 붙이는 검증 애너테이션은 `@Ordered` 하나만 쓴다. 답안의 형식과 채점 점수의 상한은 저장된 문항을 읽어야 안다.
   - NEW의 수단은 `ApiException.validation(field, value, reason, params)`이고 필드 하나만 담는다(NEW common/error/ApiException.java 98~106). v2는 문항의 위반을 모아 함께 반환한다(V2 common/QuestionRules.java 16~21).
   - 사유 코드: 필수 누락은 `COMMON_REQUIRED`, 길이는 `COMMON_SIZE`, 범위는 `COMMON_MIN`, `COMMON_MAX`를 쓸 수 있다. 선택지의 개수(2~10개), 정렬 순서의 중복, 선택지 번호가 아닌 답안에는 일치하는 코드가 없다(`COMMON_SIZE`의 메시지는 "{max}자 이하여야 합니다."이다). 10절 9번.
   - 선택지 항목의 길이(각 1~500자)는 `List<@NotBlank @Size(max = 500) String>`으로 선언할 수 있지만 오류의 `field`가 어떻게 응답되는지는 확인하지 않았다.
6. 다른 영역의 오류 코드
   - `ENROLLMENT_NOT_ENROLLED`는 접두어가 `ENROLLMENT_`이라 수강 영역의 enum에 속한다. 던지는 곳은 시험 Service의 본문이다("판단은 다른 모듈에 묻더라도 응답은 묻는 쪽이 본문에서 던진다"). `ExamExceptions`가 다른 영역의 enum을 참조하거나 수강 영역의 `{Entity}Exceptions`를 그대로 쓴다(10절 10번).
7. 응답 DTO
   - 4장 ⑧과 5장 ⑪은 배열이다. CLAUDE.md의 "목록 응답은 `PageResponse<T>`"와 다르지만 명세를 따라 `List`를 반환한다.
   - `ExamAttemptResponse`는 4장 ⑨(문항 포함), ⑩(문항과 저장한 답안 포함), 5장 ⑩(둘 다 없음)에 쓰인다. 한 클래스로 두면 쓰지 않는 필드가 null로 응답된다(10절 8번).
   - 정답이 없는 문항 응답은 클래스를 따로 둔다(4.9절).
8. Controller의 분할: 8.3절.
9. 추출
   - NEW에 추출의 공통 기능이 없다. v2는 Service가 `ResponseEntity<byte[]>`를 반환한다. NEW에서는 Service가 행의 목록을 반환하고 파일로 변환하는 일은 공통 기능이 맡는 것이 층의 구분과 일치한다.
   - `format`의 검증, 상한(건수를 먼저 조회한다), xlsx 라이브러리(`build.gradle`에 없다), 감사 로그가 필요하다. 추출은 여러 모듈에 있으므로(API ㉚~㉟) 공통으로 정해야 한다(10절 13번).
10. 본인 판단의 방법
    - (가) 수강의 Service에 판단을 묻는다. CLAUDE.md의 문장("판단에 쓰는 값은 그 모듈의 Service에 묻는다")과 일치한다. 응시 한 건마다 호출이 한 번 늘어난다. (나) 응시의 조회 SQL이 `ENROLLMENT`를 조인해 `USER_ID`를 함께 읽고 `ExamAccessChecker`가 비교한다. (다) SQL의 조건으로 판단한다. 공지의 `PublishedNoticeMapper`가 이 방식이다(NEW-XML notice/PublishedNoticeMapper.xml 13~14, 74). 10절 24번.
11. 호출자 기준 필드와 집계
    - `myAttempt`와 `ungradedAnswerCount`를 시험마다 따로 조회하면 시험 수만큼 쿼리가 늘어난다(v2). 조회 SQL의 서브쿼리로 함께 읽고(조회 전용 결과), `canAttempt`는 현재 시각과 수강 상태가 필요하므로 Service의 `toResponse`에서 계산한다.
    - 합격 여부처럼 불리언을 집계하는 함수가 H2와 PostgreSQL에서 같게 동작하는지는 확인하지 않았다. 공지가 쓰는 `EXISTS (...) AS READ`(NEW-XML notice/PublishedNoticeMapper.xml 38)의 모양이 안전하다.
12. `CHOICES_JSON`의 변환
    - `JsonUtil`에는 `toJson`과 `toMap`만 있다(NEW common/util/JsonUtil.java 22~29). 문자열 목록으로 읽는 메서드를 추가하거나 TypeHandler를 둔다(`type-handlers-package`는 `com.example.lms.common.util`이다. NEW `application.yml` 28). CLAUDE.md의 "이야기만 하고 정하지 않은 것"에 있는 이력 스냅샷의 TypeHandler와 같은 주제이다.
13. 문항 유형과 규칙의 위치: 개발 시험 문항, 과정 시험 문항, 시험 문항이 같은 `QuestionType`과 규칙을 쓴다(10절 18번).
14. 현재 시각
    - 공지처럼 Service가 `Instant.now()`를 직접 부르면 응시 기간과 만료의 경계(같은 시각)를 Service 테스트로 확인하기 어렵다. 경계의 판단을 `ExamScoreCalculator`의 static 메서드로 빼 순수 단위 테스트로 확인하고, Service 테스트는 상대 시각(1시간 전, 1시간 후)의 데이터로 확인한다.
15. 답안의 저장(있으면 수정, 없으면 저장)
    - 매퍼의 메서드는 SQL 하나와 일대일이므로 `selectByAttemptIdAndQuestionId` 뒤에 `insert` 또는 `update`를 부른다(v2와 같다). 한 문장으로 하려면 `ON CONFLICT (ATTEMPT_ID, QUESTION_ID) DO UPDATE`가 필요한데 NEW에는 `ON CONFLICT DO NOTHING`의 선례만 있고(NEW-XML notice/PublishedNoticeMapper.xml 91) `DO UPDATE`가 H2(PostgreSQL 모드)에서 동작하는지는 확인하지 않았다.
16. 응시 행의 잠금
    - 공지의 `update(notice, expectedStatus)`로는 두 채점의 경합을 막지 못한다(4.12절). `SELECT ... FOR UPDATE`를 쓰는 매퍼 메서드는 NEW에 선례가 없고 H2에서의 동작은 실행해 확인하지 않았다. 명세 7.4의 수강 신청이 같은 수단을 쓰므로 차수 쪽의 방식과 맞춘다. Service 테스트는 매퍼가 목이라 잠금을 확인하지 못한다.

### 8.7 이 범위 밖의 파일에 필요한 변경

| 파일 | 변경 |
|---|---|
| `application.yml` 6줄 | `spring.messages.basename`에 `messages/exam` 추가 |
| `common/web/OpenApiConfig.java` | 태그 상수와 설명 추가 |
| `classes/service/ClassService.java` | 강사로 지정되었는지 묻는 메서드, 차수가 있는지 묻는 메서드 |
| 수강의 Service(아직 없다) | 수강 건의 소유, 상태, 차수를 묻는 메서드. 차수를 `ENROLLED` 또는 `COMPLETED`로 수강하는지와 가장 최근의 수강 건 |
| 수료 판정(아직 없다) | 재검사의 입구(이벤트 핸들러 또는 Service) |
| 과정의 Service(아직 없다) | 과정의 시험과 문항의 조회, 건수 |
| `security` | `SYSTEM` 주체와 시스템 처리의 실행 수단 |
| `common/util/JsonUtil.java` 또는 TypeHandler | JSON 문자열을 문자열 목록으로 읽는 기능 |
| `common/error/CommonErrorCode.java`, `messages/common[_en].properties` | 본문 검증의 사유 코드를 공통에 두기로 하면 추가 |
| `build.gradle` | xlsx를 지원하기로 하면 라이브러리 추가 |
| `04. API 정의서.md` | 사유 코드, `details`, 기본 정렬 등 정한 것을 반영(CLAUDE.md "API의 요청, 응답, 오류 코드를 변경하면 정의서도 함께 수정한다". 이 작업에서 DOCS는 읽기만 하므로 반영할 내용을 따로 모아 둔다) |

## 9. 기능 목록(테스트 대상)

유스케이스 → API → 기능의 순서이고 형식은 `NOTES/test_table.py`의 입력 형식이다(`#유스케이스|REST API|표 이름`, `=묶음`, `>구분|기능`, `실제 테스트하는 내용|확인하는 경우|테스트`). 테스트가 아직 없으므로 마지막 칸은 비워 두었다. 표 이름 `Exam`은 시험과 문항(`ExamService`), `Exam Attempt`는 응시, 답안, 채점(`ExamAttemptService`)이다. `//`로 시작하는 줄은 설명이며 결정이 필요한 기능 앞에 적었다.

- 유스케이스와 API의 대응은 5장 ㉝ ㉞(UC-M24)만 명세에 있고 나머지는 내가 내용으로 연결했다(1절).
- Service의 ID 파라미터가 null일 때의 400(`COMMON_NOT_NULL`)은 공지처럼 Service 테스트에 두고 이 목록에는 넣지 않았다(공지의 목록 `testlist-00-notice.txt`에도 없다).
- 인증되지 않은 요청(401), 형식이 올바르지 않은 ID와 본문(400), 오류 응답의 형식은 공통 동작의 테스트가 확인하므로 넣지 않았다.

```
#UC-L08 시험 목록 조회|GET /classes/{classId}/exams|Exam
=차수의 시험을 조회한다
>정상|차수의 시험이 응시 기간과 함께 조회된다
시험의 제목, 제한 시간, 합격 점수, 최대 응시 횟수, 필수 여부, 응시 기간이 조회된다|다른 차수의 시험은 제외된다|
응시 시작 일시가 빠른 시험부터 조회된다|순서는 명세에 없어 v2의 순서를 따른 것이다|
>정상|학습자에게는 본인의 응시 횟수, 최고 점수, 합격 여부가 함께 조회된다
응시 횟수는 진행 중인 응시를 포함해 센다|다른 사용자의 응시와 다른 시험의 응시는 세지 않는다|
최고 점수는 점수가 확정된 응시 가운데 가장 높은 점수이다|확정된 응시가 없으면 null이다|
한 번이라도 합격했으면 합격으로 조회된다|불합격한 뒤 합격한 경우. 확정된 응시가 모두 불합격이면 false, 확정된 응시가 없으면 null이다|
>정상|지금 응시할 수 있는지가 함께 조회된다
응시 기간 안이고 횟수가 남았고 진행 중인 응시가 없고 수강 중이면 응시할 수 있다||
하나라도 해당하지 않으면 응시할 수 없다|응시 기간의 전과 후, 횟수를 모두 사용한 경우, 진행 중인 응시가 있는 경우, 수료한 수강 건|
//결정 필요(10절 22번): 응시 기록이 없을 때 myAttempt를 객체로 응답할지 null로 응답할지
>대안|응시한 적이 없는 시험은 응시 횟수 0으로 조회된다
응시 횟수는 0이고 최고 점수와 합격 여부는 null이다||
>대안|수료한 수강생에게도 시험이 조회된다
수료한 차수의 시험과 본인의 응시 결과가 조회된다||
>대안|시험이 없는 차수는 빈 목록이다
오류 없이 빈 목록이 조회된다||
=권한이나 조회 범위를 벗어나면 오류를 반환한다
>예외|수강 중이거나 수료한 차수가 아니면 찾을 수 없다
수강하지 않는 차수는 없는 차수와 동일하게 찾을 수 없다(404)|신청만 한 차수, 대기 중인 차수, 취소되었거나 만료된 수강 건만 있는 차수, 다른 사용자가 수강하는 차수|
>예외|조회 권한이 없으면 오류를 반환한다
조회 권한이 없으면 오류를 반환한다(403)|필요한 권한(exam:read)을 응답에 포함한다|

#UC-M08 담당 차수 조회|GET /classes/{classId}/exams|Exam
=담당하는 차수의 시험을 조회한다
>정상|운영자와 강사에게는 담당하는 차수의 시험이 조회된다
운영자로 지정된 차수와 강사로 지정된 차수의 시험이 조회된다|운영자와 강사가 여러 명인 차수에서 그 가운데 한 명이면 조회된다|
>정상|미채점 서술형 답안의 수가 함께 조회된다
제출된 응시의 서술형 답안 가운데 채점하지 않은 답안의 수가 조회된다|진행 중인 응시의 답안, 채점한 답안, 객관식과 단답의 답안은 세지 않는다|
>정상|과정 총괄 관리자에게는 모든 차수의 시험이 조회된다
담당자로 지정되지 않은 차수의 시험도 조회된다||
//결정 필요(10절 22번): 담당자이면서 그 차수의 수강생인 사용자의 myAttempt
>대안|수강 건이 없는 사용자에게는 본인의 응시 정보가 null로 조회된다
운영자, 강사, 과정 총괄 관리자의 myAttempt는 null이다||
=권한이나 조회 범위를 벗어나면 오류를 반환한다
>예외|담당하지 않는 차수는 찾을 수 없다
담당하지 않는 차수는 없는 차수와 동일하게 찾을 수 없다(404)|다른 운영자나 강사가 담당하는 차수|

#UC-L09 시험 응시 시작|POST /exams/{examId}/exam-attempts|Exam Attempt
=시험 응시를 시작한다
>정상|응시를 시작하면 진행 중인 응시가 생성된다
응시가 진행 중 상태로 저장된다|점수, 합격 여부, 제출 일시는 null이다|
회차는 그 수강 건의 그 시험 응시 수에 1을 더한 값이다|첫 응시는 1이다|
>정상|종료 시각은 제한 시간과 응시 기간의 종료 가운데 빠른 쪽이다
시작 시각에 제한 시간을 더한 시각이 응시 종료 일시보다 빠르면 그 시각이다|제한 시간 10분, 응시 종료까지 1시간|
응시 종료 일시가 더 빠르면 응시 종료 일시이다|제한 시간 60분, 응시 종료까지 10분|
>정상|정답을 제외한 문항이 함께 조회된다
문항의 유형, 내용, 선택지, 배점, 순서가 정렬 순서대로 조회된다|응답의 문항에 정답이 없다|
>대안|이전 응시를 제출했고 횟수가 남았으면 다시 응시한다
회차가 1 증가한 새 응시가 생성된다|합격한 뒤에도 횟수가 남았으면 다시 응시할 수 있다|
//결정 필요(10절 14번): 명세에 없는 v2의 동작이다
>대안|종료 시각이 지난 진행 중 응시가 남아 있으면 자동 제출하고 새 응시를 시작한다
남아 있던 응시는 저장된 답안으로 제출, 채점되고 새 응시가 생성된다|자동 제출된 응시도 응시 횟수에 포함한다|
=응시할 수 없는 상태이면 오류를 반환한다
>예외|응시 기간이 아니면 응시를 시작할 수 없다
응시 시작 일시 전이면 오류를 반환한다(400 EXAM_NOT_OPEN)||
응시 종료 일시와 같거나 지났으면 오류를 반환한다(400 EXAM_NOT_OPEN)||
>예외|응시 횟수를 모두 사용했으면 응시를 시작할 수 없다
응시 수가 최대 응시 횟수와 같으면 오류를 반환한다(400 EXAM_ATTEMPT_LIMIT_EXCEEDED)|최대 1회인 시험에 1회 응시한 경우|
//결정 필요(10절 1번): 유스케이스는 진행 중인 응시를 이어서 조회한다고 적는다
>예외|진행 중인 응시가 있으면 응시를 시작할 수 없다
종료 시각이 지나지 않은 진행 중 응시가 있으면 오류를 반환한다(400 COMMON_INVALID_STATE)|새 응시는 생성되지 않는다|
>예외|수강 중이 아닌 수강 건으로는 응시를 시작할 수 없다
수강 상태가 ENROLLED가 아니면 오류를 반환한다(400 ENROLLMENT_NOT_ENROLLED)|수료, 만료, 취소된 수강 건|
=입력이 올바르지 않으면 오류를 반환한다
>예외|수강 건 ID가 누락된 경우 오류를 반환한다
API 요청 시 enrollmentId 파라미터가 누락된 경우 오류를 반환한다(400)||
=권한이나 본인의 범위를 벗어나면 오류를 반환한다
>예외|다른 사용자의 수강 건으로는 응시를 시작할 수 없다
다른 사용자의 수강 건은 없는 수강 건과 동일하게 찾을 수 없다(404)||
>예외|수강 건의 차수에 속하지 않는 시험은 찾을 수 없다
다른 차수의 시험은 없는 시험과 동일하게 찾을 수 없다(404)|수강 상태의 확인보다 먼저 판단한다(5.2절 B6)|
>예외|응시 권한이 없으면 오류를 반환한다
응시 권한이 없으면 오류를 반환한다(403)|필요한 권한(exam_attempt:create)을 응답에 포함한다|

#UC-L09 시험 응시 시작|GET /exam-attempts/{examAttemptId}|Exam Attempt
=응시 정보를 조회한다
>정상|응시 정보와 정답을 제외한 문항이 조회된다
응시의 회차, 상태, 시작 시각, 종료 시각이 조회된다||
문항이 정렬 순서대로 조회된다|응답의 문항에 정답이 없다|
>정상|저장한 답안이 함께 조회된다
문항별로 저장한 답안이 조회된다|답하지 않은 문항은 포함하지 않는다|
>대안|제출한 응시도 조회된다
제출한 응시의 상태, 점수, 합격 여부, 제출 일시가 조회된다||
=권한이나 본인의 범위를 벗어나면 오류를 반환한다
>예외|다른 사용자의 응시는 찾을 수 없다
다른 사용자의 응시는 없는 응시와 동일하게 찾을 수 없다(404)|담당하는 차수의 응시도 이 API로는 조회할 수 없다|
>예외|조회 권한이 없으면 오류를 반환한다
조회 권한이 없으면 오류를 반환한다(403)|필요한 권한(exam_attempt:read)을 응답에 포함한다|

#UC-L10 답안 임시 저장|PUT /exam-attempts/{examAttemptId}/exam-answers/{examQuestionId}|Exam Attempt
=문항의 답안을 저장한다
>정상|문항의 답안을 저장한다
답안과 저장 일시가 저장된다|객관식은 선택지 번호, 단답과 서술형은 글이다|
>정상|같은 문항에 다시 저장하면 답안이 교체된다
답안은 문항마다 하나만 남는다|1을 저장한 뒤 2를 저장하면 2가 남는다|
>대안|종료 시각과 같은 시각까지는 저장할 수 있다
종료 시각이 지나지 않았으면 저장된다|만료는 현재 시각이 종료 시각보다 뒤일 때이다|
=답안의 형식이 올바르지 않으면 오류를 반환한다
>예외|답안이 누락되었거나 공백뿐이면 오류를 반환한다
답안이 누락되었거나 공백뿐이면 오류를 반환한다(400)||
>예외|객관식 답안이 선택지 번호가 아니면 오류를 반환한다
숫자가 아니거나 1~선택지 수를 벗어나면 오류를 반환한다(400)|선택지가 2개인 문항에 0, 9, 글자|
>예외|단답 답안이 500자를 초과하면 오류를 반환한다
단답 답안이 500자를 초과하면 오류를 반환한다(400)|501자|
>예외|서술형 답안이 5,000자를 초과하면 오류를 반환한다
서술형 답안이 5,000자를 초과하면 오류를 반환한다(400)|5,001자|
=저장할 수 없는 상태이면 오류를 반환한다
>예외|제출한 응시에는 답안을 저장할 수 없다
진행 중이 아닌 응시이면 오류를 반환한다(400 COMMON_INVALID_STATE)|제출된 응시, 채점이 완료된 응시|
>예외|종료 시각이 지났으면 답안을 저장할 수 없다
종료 시각이 지났으면 오류를 반환한다(400 EXAM_ATTEMPT_EXPIRED)|답안은 저장되지 않는다|
=권한이나 본인의 범위를 벗어나면 오류를 반환한다
>예외|다른 사용자의 응시는 찾을 수 없다
다른 사용자의 응시는 없는 응시와 동일하게 찾을 수 없다(404)||
>예외|응시의 시험에 속하지 않는 문항은 찾을 수 없다
다른 시험의 문항은 없는 문항과 동일하게 찾을 수 없다(404)||
>예외|저장 권한이 없으면 오류를 반환한다
저장 권한이 없으면 오류를 반환한다(403)|필요한 권한(exam_attempt:update)을 응답에 포함한다|

#UC-L11 시험 제출|POST /exam-attempts/{examAttemptId}/submit|Exam Attempt
=응시를 제출하고 자동 채점한다
>정상|객관식과 단답 문항을 자동 채점한다
답안이 정답과 일치하면 배점을, 일치하지 않으면 0점을 준다|문항별 정답 여부와 점수가 저장된다|
답하지 않은 문항은 0점이다|답안이 없는 문항에도 채점 결과가 남는다|
//결정 필요(10절 20번): 비교 규칙은 명세에 없고 v2의 동작이다
단답은 앞뒤 공백과 대소문자를 무시하고 비교한다|정답 서울에 앞뒤 공백이 있는 답안|
>정상|서술형이 없으면 점수와 합격 여부를 확정한다
점수는 획득 점수를 총 배점의 백분율로 환산하고 소수점 아래를 버린다|배점 30, 70에서 70점을 얻으면 70점. 배점이 같은 세 문항 가운데 둘이 정답이면 66점|
점수가 합격 점수 이상이면 합격이다|합격 점수와 같으면 합격, 1점 낮으면 불합격|
응시가 채점 완료 상태가 되고 제출 일시가 남는다|응답에 상태, 점수, 합격 여부를 포함한다|
>정상|확정되면 수료 조건을 다시 검사한다
수강 건의 수료 재검사를 요청한다|학습자의 권한으로도 권한 오류 없이 동작한다|
>대안|서술형 답안이 있으면 제출 상태로 두고 채점을 기다린다
응시가 제출 상태가 되고 점수와 합격 여부는 null이다|객관식과 단답의 채점 결과는 저장된다. 수료 재검사는 요청하지 않는다|
//결정 필요(10절 14번): 명세의 문장은 "서술형이 없으면"이다
>대안|서술형 문항에 모두 답하지 않았으면 0점으로 처리하고 확정한다
답하지 않은 서술형은 0점이고 응시가 채점 완료 상태가 된다||
>대안|종료 시각이 지난 뒤의 제출은 저장된 답안으로 제출한다
오류 없이 제출되고 자동 채점된다|종료 시각까지 저장된 답안으로 채점한다|
//결정 필요(10절 14번): 제출 일시를 종료 시각으로 남기는 것은 v2의 동작이다
제출 일시는 종료 시각으로 남는다||
=제출할 수 없는 상태이면 오류를 반환한다
>예외|이미 제출한 응시는 다시 제출할 수 없다
진행 중이 아닌 응시이면 오류를 반환한다(400 COMMON_INVALID_STATE)|제출된 응시, 채점이 완료된 응시|
>예외|조회한 뒤 다른 요청이 상태를 변경한 경우 채점하지 않고 오류를 반환한다
제출과 만료 자동 제출이 겹치면 한쪽만 처리된다|답안의 채점 결과와 수료 재검사가 두 번 처리되지 않는다|
=권한이나 본인의 범위를 벗어나면 오류를 반환한다
>예외|다른 사용자의 응시는 찾을 수 없다
다른 사용자의 응시는 없는 응시와 동일하게 찾을 수 없다(404)||
>예외|제출 권한이 없으면 오류를 반환한다
제출 권한이 없으면 오류를 반환한다(403)|필요한 권한(exam_attempt:submit)을 응답에 포함한다|

#UC-L12 시험 결과 조회|GET /exam-attempts/{examAttemptId}/result|Exam Attempt
=본인의 응시 결과를 조회한다
>정상|점수, 합격 여부, 제출 일시가 조회된다
회차, 점수, 합격 여부, 제출 일시가 조회된다||
>정상|문항별 채점 결과가 조회된다
문항마다 문항 내용, 답안, 정답 여부, 점수, 배점, 피드백이 조회된다|답하지 않은 문항도 포함한다. 응답에 정답은 없다|
>대안|서술형 채점이 끝나지 않았으면 점수와 합격 여부가 null로 조회된다
제출 상태인 응시의 점수와 합격 여부는 null이다|채점하지 않은 서술형 답안의 점수도 null이다|
>대안|수강이 취소된 뒤에도 본인의 결과가 조회된다
본인의 응시이면 수강 상태와 관계없이 조회된다|강제 취소된 수강 건의 응시|
=조회할 수 없는 상태이면 오류를 반환한다
//결정 필요(10절 14번): 명세에 없는 v2의 동작이다
>예외|아직 제출하지 않은 응시의 결과는 조회할 수 없다
진행 중인 응시이면 오류를 반환한다(400 COMMON_INVALID_STATE)||
=권한이나 조회 범위를 벗어나면 오류를 반환한다
>예외|다른 사용자의 응시는 찾을 수 없다
다른 수강생의 응시는 없는 응시와 동일하게 찾을 수 없다(404)||
>예외|조회 권한이 없으면 오류를 반환한다
조회 권한이 없으면 오류를 반환한다(403)|필요한 권한(exam_attempt:read)을 응답에 포함한다|

#UC-M07 학습 현황 조회|GET /exam-attempts/{examAttemptId}/result|Exam Attempt
=담당하는 차수의 응시 결과를 조회한다
>정상|운영자와 강사는 담당하는 차수의 응시 결과를 조회한다
운영자로 지정된 차수와 강사로 지정된 차수의 응시 결과가 조회된다||
>정상|과정 총괄 관리자는 모든 차수의 응시 결과를 조회한다
담당자로 지정되지 않은 차수의 응시 결과도 조회된다||
=권한이나 조회 범위를 벗어나면 오류를 반환한다
>예외|담당하지 않는 차수의 응시는 찾을 수 없다
담당하지 않는 차수의 응시는 없는 응시와 동일하게 찾을 수 없다(404)|다른 운영자나 강사가 담당하는 차수|

#UC-L13 시험 시간 만료 자동 제출, 채점|시스템 처리 7.3(배치)|Exam Attempt
=종료 시각이 지난 응시를 자동 제출한다
>정상|종료 시각이 지난 진행 중 응시를 저장된 답안으로 제출하고 채점한다
객관식과 단답을 자동 채점하고 응시의 상태를 변경한다|제출 일시가 남는다|
>정상|서술형이 없으면 확정하고 수료 조건을 다시 검사한다
점수와 합격 여부가 저장되고 수강 건의 수료 재검사를 요청한다||
>정상|사용자 없이 시스템 주체로 실행한다
현재 사용자가 없어도 권한 오류 없이 처리된다|실행 방식은 10절 4번|
>대안|서술형 답안이 있으면 제출 상태로 두고 채점을 기다린다
응시가 제출 상태가 되고 수료 재검사는 요청하지 않는다||
>대안|종료 시각이 지나지 않은 응시와 이미 제출한 응시는 처리하지 않는다
대상은 진행 중이고 종료 시각이 지난 응시뿐이다|종료 시각이 빠른 응시부터 처리한다|
>대안|한 응시의 처리가 실패해도 나머지 응시를 처리한다
실패한 응시의 변경만 롤백되고 다음 응시는 처리된다|응시마다 트랜잭션을 따로 쓴다. 실패한 응시는 진행 중 상태로 남아 다음 주기에 다시 처리된다|
>대안|대상을 조회한 뒤 학습자가 먼저 제출한 응시는 건너뛴다
이미 제출된 응시는 다시 채점하지 않는다|오류 없이 다음 응시로 넘어간다|

#UC-M02 시험 등록, 수정, 삭제|POST /classes/{classId}/exams|Exam
=시험을 등록한다
>정상|운영자가 담당하는 차수에 시험을 등록한다
시험이 그 차수에 저장되고 시험 ID를 반환한다||
>정상|제목, 제한 시간, 합격 점수, 최대 응시 횟수, 응시 기간, 필수 여부를 저장한다
입력한 값이 그대로 저장된다|응시 기간은 일시(시점)로 저장한다|
>대안|필수 여부가 누락된 경우 필수로 저장한다
API 요청 시 required 파라미터가 누락된 경우 true로 저장한다||
=입력이 올바르지 않으면 오류를 반환한다
>예외|필수 항목이 누락되었거나 허용 범위를 벗어나면 오류를 반환한다
제목이 누락되었거나 공백뿐이거나 200자를 초과하면 오류를 반환한다(400)|201자|
제한 시간이 1~300을 벗어나면 오류를 반환한다(400)|0, 301|
합격 점수가 0~100을 벗어나면 오류를 반환한다(400)|-1, 101|
최대 응시 횟수가 1~10을 벗어나면 오류를 반환한다(400)|0, 11|
응시 시작 일시나 응시 종료 일시가 누락된 경우 오류를 반환한다(400)||
>예외|응시 종료가 응시 시작과 같거나 빠르면 오류를 반환한다
응시 종료 일시가 응시 시작 일시와 같거나 빠르면 오류를 반환한다(400)|같은 일시, 1초 빠른 일시|
=권한이나 관리 범위를 벗어나면 오류를 반환한다
//결정 필요(10절 3번): 공지의 작성은 같은 경우에 403(NOTICE_CREATE_FORBIDDEN)이다
>예외|운영하지 않는 차수에는 시험을 등록할 수 없다
운영하지 않는 차수는 없는 차수와 동일하게 찾을 수 없다(404)|다른 운영자가 담당하는 차수, 강사로만 지정된 차수|
>예외|등록 권한이 없으면 오류를 반환한다
등록 권한이 없으면 오류를 반환한다(403)|필요한 권한(exam:create)을 응답에 포함한다|

#UC-M02 시험 등록, 수정, 삭제|PUT /exams/{examId}|Exam
=시험을 수정한다
>정상|응시 기록이 없는 시험은 모든 항목을 수정한다
제목, 제한 시간, 합격 점수, 최대 응시 횟수, 응시 기간, 필수 여부가 변경된다|수정 일시가 변경된다. 소속 차수는 변경되지 않는다|
>대안|응시 기록이 있는 시험은 제목을 수정하고 응시 종료 일시를 연장한다
제목이 변경된다||
응시 종료 일시가 더 늦은 일시로 변경된다|진행 중인 응시의 종료 시각을 다시 계산할지는 10절 21번|
//결정 필요(10절 29번): 명세 1.1은 PUT에서 누락된 필드를 오류로 적는다
>대안|필수 여부가 누락된 경우 필수로 저장한다
API 요청 시 required 파라미터가 누락된 경우 true로 저장한다|등록과 같은 기본값이다|
=입력이 올바르지 않으면 오류를 반환한다
>예외|필수 항목이 누락되었거나 허용 범위를 벗어나면 오류를 반환한다
등록과 같은 범위를 벗어나면 오류를 반환한다(400)|제목, 제한 시간, 합격 점수, 최대 응시 횟수, 응시 기간|
>예외|응시 종료가 응시 시작과 같거나 빠르면 오류를 반환한다
응시 종료 일시가 응시 시작 일시와 같거나 빠르면 오류를 반환한다(400)||
=허용되지 않는 상태이면 오류를 반환한다
>예외|응시 기록이 있는 시험의 제한 시간, 합격 점수, 최대 응시 횟수, 필수 여부는 변경할 수 없다
넷 가운데 하나라도 변경하면 오류를 반환한다(400 COMMON_INVALID_STATE)|진행 중인 응시만 있어도 응시 기록이 있는 것이다|
>예외|응시 기록이 있는 시험의 응시 시작 일시는 변경할 수 없고 응시 종료 일시는 앞당길 수 없다
응시 시작 일시를 변경하거나 응시 종료 일시를 앞당기면 오류를 반환한다(400 COMMON_INVALID_STATE)|명세의 처리 문장에 따른 것이다(2절 5장 ⑤)|
=권한이나 관리 범위를 벗어나면 오류를 반환한다
>예외|범위 밖의 시험은 찾을 수 없다
운영하지 않는 차수의 시험은 없는 시험과 동일하게 찾을 수 없다(404)|다른 운영자가 담당하는 차수, 강사로만 지정된 차수|
>예외|수정 권한이 없으면 오류를 반환한다
수정 권한이 없으면 오류를 반환한다(403)|필요한 권한(exam:update)을 응답에 포함한다|

#UC-M02 시험 등록, 수정, 삭제|DELETE /exams/{examId}|Exam
=시험을 삭제한다
>정상|응시 기록이 없는 시험을 문항과 함께 삭제한다
시험과 그 시험의 문항이 삭제된다|다른 시험과 문항은 삭제되지 않는다|
=허용되지 않는 상태이면 오류를 반환한다
>예외|응시 기록이 있는 시험은 삭제할 수 없다
응시 기록이 있으면 오류를 반환한다(400 COMMON_INVALID_STATE)|시험과 문항은 삭제되지 않는다|
=권한이나 관리 범위를 벗어나면 오류를 반환한다
>예외|범위 밖의 시험은 찾을 수 없다
운영하지 않는 차수의 시험은 없는 시험과 동일하게 찾을 수 없다(404)||
>예외|삭제 권한이 없으면 오류를 반환한다
삭제 권한이 없으면 오류를 반환한다(403)|필요한 권한(exam:delete)을 응답에 포함한다|

#UC-M03 시험 문항 등록, 수정, 삭제|POST /exams/{examId}/exam-questions|Exam
=문항을 등록한다
>정상|객관식 문항을 선택지, 정답과 함께 등록한다
선택지 목록과 정답(선택지 번호), 배점, 정렬 순서가 저장되고 문항 ID를 반환한다||
>정상|단답 문항을 정답과 함께 등록한다
정답은 앞뒤 공백을 제거해 저장한다|선택지는 저장하지 않는다|
>정상|서술형 문항을 등록한다
서술형은 선택지와 정답 없이 저장된다|요청에 선택지나 정답이 있어도 저장하지 않는다|
=입력이 올바르지 않으면 오류를 반환한다
>예외|필수 항목이 누락되었거나 허용 범위를 벗어나면 오류를 반환한다
유형이 누락된 경우 오류를 반환한다(400)||
문항 내용이 누락되었거나 공백뿐이거나 2,000자를 초과하면 오류를 반환한다(400)|2,001자|
배점이 1~100을 벗어나면 오류를 반환한다(400)|0, 101|
정렬 순서가 1보다 작으면 오류를 반환한다(400)|0|
>예외|객관식의 선택지나 정답이 올바르지 않으면 오류를 반환한다
선택지가 누락되었거나 2~10개를 벗어나면 오류를 반환한다(400)|1개, 11개|
선택지 가운데 공백뿐이거나 500자를 초과하는 항목이 있으면 오류를 반환한다(400)|501자|
정답이 누락되었거나 1~선택지 수의 번호가 아니면 오류를 반환한다(400)|선택지가 2개인 문항에 0, 3, 글자|
>예외|단답의 정답이 누락되었거나 500자를 초과하면 오류를 반환한다
단답의 정답이 누락되었거나 공백뿐이거나 500자를 초과하면 오류를 반환한다(400)|501자|
>예외|정렬 순서가 시험 안에서 중복되면 오류를 반환한다
같은 시험에 같은 정렬 순서의 문항이 있으면 오류를 반환한다(400)|다른 시험의 문항과는 같아도 된다|
=허용되지 않는 상태이면 오류를 반환한다
>예외|응시 기록이 있는 시험에는 문항을 등록할 수 없다
응시 기록이 있으면 오류를 반환한다(400 COMMON_INVALID_STATE)|진행 중인 응시만 있어도 등록할 수 없다|
=권한이나 관리 범위를 벗어나면 오류를 반환한다
>예외|범위 밖의 시험은 찾을 수 없다
운영하지 않는 차수의 시험은 없는 시험과 동일하게 찾을 수 없다(404)||
>예외|수정 권한이 없으면 오류를 반환한다
수정 권한이 없으면 오류를 반환한다(403)|필요한 권한(exam:update)을 응답에 포함한다|

#UC-M03 시험 문항 등록, 수정, 삭제|PUT /exams/{examId}/exam-questions/{examQuestionId}|Exam
=문항을 수정한다
>정상|문항의 유형, 내용, 선택지, 정답, 배점, 순서를 수정한다
입력한 값으로 전체가 교체되고 수정한 문항을 정답과 함께 반환한다|객관식을 단답으로 변경하면 선택지가 삭제된다|
>대안|정렬 순서를 그대로 두고 수정한다
자기 자신의 정렬 순서는 중복으로 판단하지 않는다||
=입력이 올바르지 않으면 오류를 반환한다
>예외|필수 항목이 누락되었거나 유형별 규칙에 어긋나면 오류를 반환한다
등록과 같은 규칙을 벗어나면 오류를 반환한다(400)|공통 범위, 객관식의 선택지와 정답, 단답의 정답|
>예외|정렬 순서가 다른 문항과 중복되면 오류를 반환한다
같은 시험의 다른 문항이 쓰는 정렬 순서로 변경하면 오류를 반환한다(400)||
=허용되지 않는 상태이면 오류를 반환한다
>예외|응시 기록이 있는 시험의 문항은 수정할 수 없다
응시 기록이 있으면 오류를 반환한다(400 COMMON_INVALID_STATE)|문항은 변경되지 않는다|
=권한이나 관리 범위를 벗어나면 오류를 반환한다
>예외|범위 밖의 시험과 그 시험에 속하지 않는 문항은 찾을 수 없다
운영하지 않는 차수의 시험은 없는 시험과 동일하게 찾을 수 없다(404)||
경로의 시험에 속하지 않는 문항은 없는 문항과 동일하게 찾을 수 없다(404)|다른 시험의 문항|
>예외|수정 권한이 없으면 오류를 반환한다
수정 권한이 없으면 오류를 반환한다(403)|필요한 권한(exam:update)을 응답에 포함한다|

#UC-M03 시험 문항 등록, 수정, 삭제|DELETE /exams/{examId}/exam-questions/{examQuestionId}|Exam
=문항을 삭제한다
>정상|문항을 삭제한다
선택한 문항만 삭제된다|같은 시험의 다른 문항은 삭제되지 않는다|
=허용되지 않는 상태이면 오류를 반환한다
>예외|응시 기록이 있는 시험의 문항은 삭제할 수 없다
응시 기록이 있으면 오류를 반환한다(400 COMMON_INVALID_STATE)|문항은 삭제되지 않는다|
=권한이나 관리 범위를 벗어나면 오류를 반환한다
>예외|범위 밖의 시험과 그 시험에 속하지 않는 문항은 찾을 수 없다
운영하지 않는 차수의 시험과 경로의 시험에 속하지 않는 문항은 찾을 수 없다(404)||
>예외|수정 권한이 없으면 오류를 반환한다
수정 권한이 없으면 오류를 반환한다(403)|필요한 권한(exam:update)을 응답에 포함한다. 문항의 삭제도 시험 수정의 권한이다|

#UC-M03 시험 문항 등록, 수정, 삭제|GET /exams/{examId}/exam-questions|Exam
=문항을 정답과 함께 조회한다
>정상|시험의 문항이 정답과 함께 조회된다
문항의 유형, 내용, 선택지, 정답, 배점, 순서가 정렬 순서대로 조회된다|다른 시험의 문항은 제외된다|
>정상|운영자, 강사, 과정 총괄 관리자가 조회한다
운영자나 강사로 지정된 차수의 시험과, 과정 총괄 관리자에게는 모든 차수의 시험의 문항이 조회된다||
>대안|문항이 없는 시험은 빈 목록이다
오류 없이 빈 목록이 조회된다||
=권한이나 조회 범위를 벗어나면 오류를 반환한다
>예외|담당하지 않는 차수의 시험은 찾을 수 없다
담당하지 않는 차수의 시험은 없는 시험과 동일하게 찾을 수 없다(404)|다른 운영자나 강사가 담당하는 차수|
>예외|수강생은 정답이 포함된 문항 목록을 조회할 수 없다
수강 중인 차수의 시험도 찾을 수 없다(404)|학습자의 기본 역할은 exam:read 권한을 가지므로 권한 오류가 아니다|
>예외|조회 권한이 없으면 오류를 반환한다
조회 권한이 없으면 오류를 반환한다(403)|필요한 권한(exam:read)을 응답에 포함한다|

#UC-M07 학습 현황 조회|GET /exams/{examId}/exam-attempts|Exam Attempt
=시험의 응시 현황을 조회한다
>정상|시험의 응시가 응시자의 이름과 함께 조회된다
응시자, 회차, 상태, 점수, 합격 여부, 시작 시각, 종료 시각, 제출 일시가 조회된다|문항과 답안은 포함하지 않는다. 다른 시험의 응시는 제외된다|
전체 건수가 함께 조회된다|건수도 목록과 같은 조건으로 센다|
>정상|운영자, 강사, 과정 총괄 관리자가 조회한다
운영자나 강사로 지정된 차수의 시험과, 과정 총괄 관리자에게는 모든 차수의 시험의 응시가 조회된다||
=검색하여 조회한다
>대안|상태별로 응시를 조회한다
선택한 상태의 응시만 조회된다|진행 중, 제출됨, 채점 완료|
>대안|응시자의 이름으로 응시를 검색한다
이름에 검색어가 들어 있는 응시자의 응시만 조회된다|대소문자는 구분하지 않는다. 일치하는 응시가 없으면 빈 목록이 조회된다|
=정렬과 페이지를 선택하여 조회한다
//결정 필요(10절 12번): 기본 정렬과 제출 일시가 없는 응시의 순서
>대안|선택한 정렬로 조회한다
제출 일시와 점수의 오름차순, 내림차순으로 조회된다|값이 같으면 순서가 항상 같다|
>대안|페이지 단위로 선택하여 조회한다
선택한 페이지의 응시만 조회된다|선택하지 않으면 첫 페이지에 20건이다. 전체 건수는 페이지와 무관하다|
=입력이 올바르지 않으면 오류를 반환한다
>예외|검색어가 50자를 초과하면 오류를 반환한다
검색어가 50자를 초과하면 오류를 반환한다(400)|51자|
>예외|페이지와 정렬이 허용 범위 밖이면 오류를 반환한다
페이지 번호가 음수이거나 한 페이지의 건수가 1~100을 벗어나면 오류를 반환한다(400)|-1, 0건, 101건|
허용하지 않는 정렬이면 오류를 반환한다(400)|시작 시각 정렬|
=권한이나 조회 범위를 벗어나면 오류를 반환한다
>예외|담당하지 않는 차수의 시험은 찾을 수 없다
담당하지 않는 차수의 시험은 없는 시험과 동일하게 찾을 수 없다(404)|빈 목록이 아니라 찾을 수 없음이다. 수강생이 요청한 경우도 같다|
>예외|조회 권한이 없으면 오류를 반환한다
조회 권한이 없으면 오류를 반환한다(403)|필요한 권한(exam_attempt:read)을 응답에 포함한다|

#UC-M11 서술형 답안 조회|GET /exams/{examId}/exam-answers|Exam Attempt
=서술형 답안을 조회한다
>정상|시험의 서술형 답안이 응시자의 이름, 문항과 함께 조회된다
응시자, 문항 내용, 답안, 배점, 점수, 답안 저장 일시가 조회된다|객관식과 단답의 답안은 제외된다|
제출된 응시의 답안만 조회된다|진행 중인 응시의 답안은 제외된다(5.6절 F5)|
>대안|채점 여부별로 답안을 조회한다
채점 대기를 선택하면 점수가 없는 답안만, 채점 완료를 선택하면 점수가 있는 답안만 조회된다|선택하지 않으면 모두 조회된다|
>대안|답안 저장 일시의 순서와 페이지를 선택하여 조회한다
선택한 순서와 페이지의 답안만 조회된다|오름차순, 내림차순. 기본 정렬은 10절 12번|
=입력이 올바르지 않으면 오류를 반환한다
>예외|페이지와 정렬이 허용 범위 밖이면 오류를 반환한다
페이지 번호, 한 페이지의 건수, 정렬이 허용 범위 밖이면 오류를 반환한다(400)|-1, 101건, 점수 정렬|
=권한이나 조회 범위를 벗어나면 오류를 반환한다
>예외|담당하지 않는 차수의 시험은 찾을 수 없다
담당하지 않는 차수의 시험은 없는 시험과 동일하게 찾을 수 없다(404)|다른 강사가 담당하는 차수|
>예외|조회 권한이 없으면 오류를 반환한다
조회 권한이 없으면 오류를 반환한다(403)|필요한 권한(exam_answer:read)을 응답에 포함한다. 학습자의 기본 역할에는 이 권한이 없다|

#UC-M12 서술형 채점|POST /exam-answers/{examAnswerId}/grade|Exam Attempt
=서술형 답안을 채점한다
>정상|점수와 피드백을 채점자와 함께 저장한다
답안의 점수, 피드백, 채점자가 저장된다|채점자는 현재 사용자이다. 피드백이 누락된 경우 null로 저장한다|
>정상|응시의 서술형 답안을 모두 채점하면 점수와 합격 여부를 확정한다
응시가 채점 완료 상태가 되고 점수와 합격 여부가 저장된다|배점 50, 50에서 자동 채점 50점과 서술형 40점이면 90점|
응답에 응시의 점수와 상태를 포함한다|확정되면 응시 점수와 GRADED|
>정상|확정되면 수료 조건을 다시 검사한다
수강 건의 수료 재검사를 요청한다|강사의 권한으로도 권한 오류 없이 동작한다|
>대안|채점하지 않은 서술형 답안이 남아 있으면 응시를 확정하지 않는다
응시는 제출 상태로 남고 응답의 응시 점수는 null이다|수료 재검사는 요청하지 않는다|
//결정 필요(10절 14번): 다시 채점하는 것을 허용할지
>대안|이미 채점한 답안을 다시 채점하면 점수와 피드백이 교체된다
확정된 응시의 답안이면 응시의 점수와 합격 여부를 다시 계산한다||
//결정 필요(10절 16번): 응시 행의 잠금
>대안|같은 응시의 서술형 답안을 동시에 채점해도 모두 채점되면 응시가 확정된다
두 채점이 겹쳐도 응시가 제출 상태로 남지 않는다||
=입력이 올바르지 않으면 오류를 반환한다
>예외|점수가 누락되었거나 음수이거나 문항의 배점을 초과하면 오류를 반환한다
점수가 누락된 경우 오류를 반환한다(400)||
점수가 음수이면 오류를 반환한다(400)|-1|
점수가 문항의 배점을 초과하면 오류를 반환한다(400)|배점 50에 51|
>예외|피드백이 2,000자를 초과하면 오류를 반환한다
피드백이 2,000자를 초과하면 오류를 반환한다(400)|2,001자|
=채점할 수 없는 상태이면 오류를 반환한다
>예외|서술형이 아닌 문항의 답안은 채점할 수 없다
객관식이나 단답의 답안이면 오류를 반환한다(400 COMMON_INVALID_STATE)||
>예외|아직 제출하지 않은 응시의 답안은 채점할 수 없다
진행 중인 응시의 답안이면 오류를 반환한다(400 COMMON_INVALID_STATE)||
=권한이나 담당 범위를 벗어나면 오류를 반환한다
//결정 필요(10절 2번): 과정 총괄 관리자가 채점 권한도 가진 경우
>예외|강사로 지정되지 않은 차수의 답안은 찾을 수 없다
범위 밖의 답안은 없는 답안과 동일하게 찾을 수 없다(404)|다른 강사가 담당하는 차수, 운영자로만 지정된 차수|
>예외|채점 권한이 없으면 오류를 반환한다
채점 권한이 없으면 오류를 반환한다(403)|필요한 권한(exam_answer:grade)을 응답에 포함한다. 운영자의 기본 역할에는 이 권한이 없다|

#UC-M13 수료 판정|수료 판정이 묻는 시험 조건(API 없음)|Exam Attempt
=수료 판정에 시험 조건을 제공한다
>정상|필수 시험마다 합격한 응시가 있으면 조건을 충족한다
그 차수의 모든 필수 시험에 그 수강 건의 합격한 응시가 하나 이상 있으면 충족이다|여러 번 응시해 한 번 합격한 시험도 합격이다|
>대안|필수가 아닌 시험은 조건에 포함하지 않는다
필수가 아닌 시험은 합격하지 않아도 충족이다||
>대안|필수 시험이 없는 차수는 조건을 충족한다
필수 시험이 하나도 없으면 충족이다||
>대안|합격하지 못한 필수 시험이 있으면 조건을 충족하지 않는다
응시하지 않은 시험, 불합격한 시험, 채점을 기다리는 시험이 있으면 충족하지 않는다|같은 사용자의 다른 수강 건에서 합격한 것은 포함하지 않는다|

#UC-M24 현황, 성적 추출|GET /exams/{examId}/exam-attempts/export|Exam Attempt
=시험의 응시와 점수를 파일로 추출한다
//결정 필요(10절 13번): 열의 구성, xlsx의 지원, 감사 로그
>정상|시험의 응시가 파일로 추출된다
응시자, 회차, 상태, 점수, 합격 여부, 시작 시각, 제출 일시가 추출된다|파일로 내려받도록 응답한다|
>정상|추출하면 감사 로그를 남긴다
추출한 사실이 감사 로그에 남는다|명세의 문장은 대량 추출이다. 대량의 기준과 남기는 항목은 10절 13번|
>대안|목록과 같은 조건으로 추출한다
상태와 응시자 이름의 조건에 해당하는 응시만 추출된다|페이지는 적용하지 않는다|
>대안|파일 형식을 선택한다
선택한 형식으로 추출된다|xlsx, csv. 선택하지 않으면 xlsx이다|
=입력이 올바르지 않으면 오류를 반환한다
>예외|허용하지 않는 형식이면 오류를 반환한다
xlsx와 csv가 아닌 형식이면 오류를 반환한다(400)||
>예외|추출 건수가 상한을 초과하면 오류를 반환한다
상한을 초과하면 파일을 생성하지 않고 오류를 반환한다(400)|상한 50,000건은 명세의 예시이다|
=권한이나 조회 범위를 벗어나면 오류를 반환한다
>예외|담당하지 않는 차수의 시험은 찾을 수 없다
담당하지 않는 차수의 시험은 없는 시험과 동일하게 찾을 수 없다(404)||
>예외|추출 권한이 없으면 오류를 반환한다
추출 권한이 없으면 오류를 반환한다(403)|필요한 권한(exam_attempt:export)을 응답에 포함한다|

#UC-M24 현황, 성적 추출|GET /exams/{examId}/exam-answers/export|Exam Attempt
=시험의 문항별 답안을 파일로 추출한다
//결정 필요(10절 13번): 대상(모든 유형인지 서술형만인지), 필터, 진행 중인 응시의 포함 여부
>정상|시험의 답안이 문항별로 파일로 추출된다
응시자, 문항의 순서와 유형과 내용, 답안, 정답 여부, 점수, 배점이 추출된다|정답은 추출하지 않는다|
>정상|추출하면 감사 로그를 남긴다
추출한 사실이 감사 로그에 남는다|명세의 문장은 대량 추출이다. 대량의 기준과 남기는 항목은 10절 13번|
>대안|파일 형식을 선택한다
선택한 형식으로 추출된다|xlsx, csv. 선택하지 않으면 xlsx이다|
=입력이 올바르지 않으면 오류를 반환한다
>예외|허용하지 않는 형식이거나 상한을 초과하면 오류를 반환한다
형식이 올바르지 않거나 추출 건수가 상한을 초과하면 오류를 반환한다(400)||
=권한이나 조회 범위를 벗어나면 오류를 반환한다
>예외|담당하지 않는 차수의 시험은 찾을 수 없다
담당하지 않는 차수의 시험은 없는 시험과 동일하게 찾을 수 없다(404)||
>예외|추출 권한이 없으면 오류를 반환한다
추출 권한이 없으면 오류를 반환한다(403)|필요한 권한(exam_answer:export)을 응답에 포함한다|

#UC-E01 차수 개설|POST /classes(시험과 문항의 복제)|Exam
=과정의 시험과 문항을 차수로 복제한다
>정상|과정의 시험이 차수의 시험으로 복제된다
제목, 제한 시간, 합격 점수, 최대 응시 횟수, 필수 여부가 복제된다|새 ID로 저장된다. 복제한 뒤에는 과정의 변경이 차수의 시험에 반영되지 않는다|
>정상|문항이 정답, 배점, 순서와 함께 복제된다
유형, 내용, 선택지, 정답, 배점, 정렬 순서가 복제된다||
//결정 필요(10절 17번): 어느 시간대의 날짜로 계산하는지
>정상|응시 기간은 차수의 시작일 0시부터 종료일 23시 59분 59초까지이다
응시 시작 일시와 응시 종료 일시가 차수의 기간으로 저장된다||
>정상|복제한 시험과 문항의 수를 개설의 응답에 포함한다
copied의 exams, examQuestions가 복제한 건수와 같다||
>정상|개설하는 사용자에게 시험 등록 권한이 없어도 복제된다
과정 총괄 관리자의 기본 역할에는 exam:create가 없다|차수 개설의 권한(class:create)으로 실행한다|
>대안|과정에 시험이 없으면 복제하지 않는다
시험과 문항의 건수가 0이다||
```

## 10. 결정이 필요한 것

규칙(CLAUDE.md, 공지 모듈)과 명세만으로 정해지지 않는 것이다. "제안"은 이 범위만 놓고 판단한 것이며 다른 범위와 맞추어야 한다.

### 10.1 목록

1. 진행 중인 응시가 있을 때의 응시 시작
   - UC-L09의 대안 흐름은 "진행 중인 응시가 있으면 그 응시를 이어서 보여준다"(UC 497)이고 API 4장 ⑨는 400 `COMMON_INVALID_STATE`(API 1028)이다. v2는 400이다(V2-smoke 618).
   - 선택지: (가) API대로 400을 반환하고 화면이 4장 ⑩으로 이어서 조회한다. 화면이 진행 중인 응시의 ID를 알아야 하는데 시험 목록의 `myAttempt`에는 응시 ID가 없다. (나) 진행 중인 응시를 200으로 반환한다(API 정의서의 수정이 필요하다). (다) 400의 `details`에 진행 중인 응시의 ID를 담는다.
   - 제안: (다). 오류 코드는 명세대로 두고 화면이 이어서 조회할 수 있다.
2. 전체 범위 역할을 가진 사용자의 쓰기와 채점, API별로 필요한 자리
   - 명세에 API별 자리의 표가 없다. 6.2절의 배정은 추론이다. `COURSE_MANAGER`만으로는 운영과 채점을 할 수 없고(권한이 없다) `COURSE_OPERATOR`와 함께 가지면 모든 차수를 운영한다(API 1602). 채점은 "강사로 지정된 차수에만 허용한다"(API 1542).
   - 정할 것: ① `COURSE_MANAGER`와 `exam:create`(다른 역할에서 온 것)를 함께 가진 사용자가 지정되지 않은 차수에 시험을 등록할 수 있는가(API 1602대로면 그렇다). ② `COURSE_MANAGER`와 `exam_answer:grade`를 함께 가진 사용자가 강사로 지정되지 않은 차수의 답안을 채점할 수 있는가(API 1542와 1602가 다르게 읽힌다). ③ 운영자 자리에 지정된 사용자가 `exam_answer:grade` 권한을 가졌을 때(강사 역할도 가진 경우) 그 차수의 답안을 채점할 수 있는가(API 1542대로면 없다).
   - 제안: ①은 허용, ②는 허용하지 않음(채점은 강사 자리만), ③은 허용하지 않음.
3. 5장 ④(시험 등록)의 범위 밖 응답
   - 명세 6.2의 원칙은 404이다(API 1544). 공지의 작성만 403 `NOTICE_CREATE_FORBIDDEN`이다(API 1556 ③). 시험에는 그런 고유 오류가 없다. v2도 404이다.
   - 제안: 404 `details.classId`. `canCreate(classId)`가 false이면 `ExamExceptions.classNotFound(classId)`를 던진다.
4. 시스템 처리의 실행 방식과 권한 선언(8.6절 1번)
   - `SYSTEM` 주체를 어떻게 넣는가, Service의 시스템용 공개 메서드에 무엇을 선언하는가, 배치 클래스의 패키지(`learning.job`), 여러 서버에서의 중복 실행.
   - 수강 만료 배치(7.2)와 같은 방식이어야 하므로 차수 범위와 함께 정한다.
5. 다른 모듈과의 연결(8.6절 2, 3번, 7.3절)
   - 확정 뒤의 수료 재검사를 이벤트로 요청할지 직접 부를지. 이벤트이면 Service가 `ApplicationEventPublisher`를 주입받는 것을 규칙에 추가해야 한다.
   - 차수 개설 때의 복제를 누가 시작하고 건수를 어떻게 반환하는지, 복제 메서드의 권한 선언(`class:create`).
   - 수료 조건을 제공하는 메서드의 모양(판단을 반환할지 두 건수를 반환할지)과 `examPassed`, `examTotal`을 읽는 방법(수강 쪽 SQL의 서브쿼리인지 Service 호출인지).
6. Service와 접근 판단 클래스의 분할(8.2, 8.4절)
   - Service 둘(`ExamService`, `ExamAttemptService`)인가, 답안의 조회와 추출을 `ExamAnswerService`로 빼 셋인가. 채점은 확정 로직 때문에 제출과 같은 Service에 있어야 한다(8.6절 4번).
   - `ExamAccessChecker` 하나인가, 응시용을 따로 두는가. 판단 메서드의 이름(`canTake`, `canReadResult`, `canGrade`, `canSearch`)과 수.
7. Controller의 분할과 메서드 이름(8.3절)
   - `/classes/{classId}/exams`를 어느 Controller에 두는가. 과제(`/classes/{classId}/assignments`), 설문(`/classes/{classId}/surveys`)도 같은 문제이므로 한 번에 정한다. `dossier-learning-a.md` 8.6절은 과제에 대해 리소스로 묶는 분할(`AssignmentController`가 `/classes/{classId}/assignments`와 `/assignments/{assignmentId}`를 함께 받는다. 8.3절의 (나)에 가깝다)을 제안했다. 두 범위가 같은 규칙을 써야 한다.
   - Controller와 Service의 메서드 이름이 달라지는 경우(`ExamController.searchAttempts`와 `ExamAttemptService.search`)를 허용하는가.
8. 응답 DTO
   - "엔티티당 `{Entity}Response` 하나"(API 17)와 개별 응답(④의 `examId`, ⑦의 `examQuestionId`, ⑫, ⑬, ⑲) 가운데 어느 쪽인가. 개별로 두면 이름을 정한다(예: `ExamAttemptSubmitResponse`, `ExamAttemptResultResponse`, `ExamAnswerGradeResponse`, 등록 결과).
   - `ExamAttemptResponse`의 `questions`, `savedAnswers`를 쓰지 않는 API(5장 ⑩)에서 null로 응답할지, 키를 생략할지(v2), 클래스를 나눌지.
   - 4장 ⑧, 5장 ⑪의 배열 응답을 그대로 둘지.
   - 5장 ⑤의 응답 `ExamResponse`에서 `ungradedAnswerCount`, `myAttempt`를 어떻게 채울지(v2는 미채점 수를 계산하고 `myAttempt`는 null).
9. 본문에서 하는 검증의 사유 코드(8.6절 5번)
   - 필요한 경우: 객관식의 선택지 누락과 개수(2~10개), 선택지 항목의 길이, 정답의 누락과 번호 범위, 단답 정답의 길이, 정렬 순서의 중복, 객관식 답안이 선택지 번호가 아님, 단답 답안의 길이, 채점 점수가 배점을 초과.
   - 선택지: (가) 공통 사유 코드를 재사용한다(`COMMON_REQUIRED`, `COMMON_SIZE`, `COMMON_MIN`, `COMMON_MAX`). 개수와 중복에는 일치하는 코드가 없다. (나) 공통에 코드를 추가한다(예: 중복, 개수). 명세 1.3의 사유 코드 표(API 99~110)도 수정한다. (다) `ExamErrorCode`에 사유 코드를 둔다.
   - 한 요청에서 여러 위반을 함께 반환할지(v2), 첫 위반만 반환할지(NEW의 `ApiException.validation`).
10. 고유 오류의 소유와 `details`
    - `ENROLLMENT_NOT_ENROLLED`를 어느 enum에 두고 누가 생성하는가(8.6절 6번). 과제 제출, 진도 저장, 설문 응답도 같은 오류를 쓴다.
    - 고유 오류와 `COMMON_INVALID_STATE`의 `details`에 무엇을 담는가. 명세는 "-"이고 공지는 대상의 ID(와 상태)를 담는다. 제안: `EXAM_NOT_OPEN`은 `examId`, `openAt`, `closeAt`. `EXAM_ATTEMPT_LIMIT_EXCEEDED`는 `examId`, `maxAttempts`. `EXAM_ATTEMPT_EXPIRED`는 `examAttemptId`, `expiresAt`. 상태 오류는 대상의 ID와 `status`.
    - `COMMON_INVALID_STATE`가 여러 상황에 쓰인다(응시 기록이 있는 시험, 진행 중인 응시가 있음, 이미 제출함, 서술형이 아님, 아직 제출하지 않음). 메시지가 하나라 사용자에게 상황이 구분되지 않는다. 공지처럼 고유 코드를 추가할지(`NOTICE_NOT_DRAFT`의 방식) 명세대로 둘지.
11. 판단과 검사의 순서
    - 응시 시작: 시험이 수강 건의 차수에 속하지 않을 때의 404와 수강 상태의 400 가운데 무엇이 먼저인가(v2는 400이 먼저이다. V2-smoke 854~855). 제안: 404가 먼저(데이터 접근 확인 다음에 업무 규칙).
    - 응시 시작의 업무 규칙 사이의 순서: v2는 수강 상태 → 응시 기간 → 진행 중인 응시 → 횟수이다.
    - 답안 저장: v2는 상태 → 만료 → 문항의 소속(404) → 형식이다. NEW의 순서로는 문항의 소속(404)이 상태와 만료보다 먼저이다.
    - 부모 아래의 목록(5장 ⑩ ⑱ 등)에서 범위 밖의 부모를 404로 응답하는 해석(6.4절)이 올바른가.
12. 정렬
    - 5장 ⑩, ⑱의 기본 정렬(명세에 없다. v2는 `submittedAt,desc`, `answeredAt,asc`).
    - 제출 일시가 없는 진행 중 응시의 순서. 지금의 설정으로는 내림차순에서 먼저 조회된다(4.10절).
    - `sort`를 여러 개 받을지(요청 DTO의 `sort`는 `List<String>`이다).
13. 추출(5.5절, 8.6절 9번)
    - xlsx를 지원할지(라이브러리 추가), 기본 형식, 상한과 그 확인 방법, 감사 로그의 수단과 남기는 항목, "대량 추출"(API 144)의 기준, 공통 기능의 위치, 파일 이름과 열의 구성(명세에 없다), 일시의 표기(시간대).
    - ㉞의 대상: 모든 유형의 답안인가 서술형만인가, 진행 중인 응시를 포함하는가, `graded` 필터를 받는가.
14. v2가 명세 없이 하는 동작의 채택(5.6절)
    - F1 응시 시작이 종료 시각이 지난 응시를 자동 제출한다. 제안: 채택(배치를 기다리는 동안의 400을 피한다).
    - F2 진행 중인 응시의 결과 조회는 400. 제안: 채택.
    - F3 답하지 않은 서술형은 0점, 그래서 바로 확정될 수 있다. 제안: 채택(강사가 빈 답안을 채점할 일이 없다).
    - F4 제출 때 빈 답안 행을 생성한다. 제안: 채택(결과와 추출이 단순해진다).
    - F6 다시 채점하는 것을 허용하고 확정된 응시를 다시 계산한다. 합격이 불합격으로 변경되어도 수료는 되돌리지 않는다. 결정 필요.
    - F7 만료 뒤의 제출 일시를 종료 시각으로 남긴다. 제안: 채택.
15. 정답 공개 정책
    - "정답 공개 범위는 시험 정책으로 정한다"(API 1077)의 정책을 담을 필드가 `EXAM`에 없다. 지금은 결과에 정답 여부만 있다. 정책을 구현하지 않고 정답을 응답하지 않는 것으로 둘지.
16. 동시성(4.12절)
    - 두 채점의 경합을 응시 행의 잠금으로 막을지(`SELECT ... FOR UPDATE`의 매퍼 메서드를 허용할지).
    - 응시 시작과 답안 저장의 경합에서 유일 제약 위반(400 `COMMON_CONSTRAINT_VIOLATION`)을 그대로 둘지, `COMMON_INVALID_STATE`로 변환할지.
    - 배치가 여러 서버에서 동시에 실행되는 경우를 조건부 저장만으로 둘지.
17. 차수의 상태와 일정
    - 준비 상태(`DRAFT`)나 마감(`CLOSED`)된 차수에서 시험을 등록, 수정, 삭제할 수 있는가. 명세의 5장에는 조건이 없고 3장 ③의 처리에 "(DRAFT 상태 또는 응시, 제출 기록이 없을 때)"라는 괄호만 있다(API 666). v2는 차수의 상태를 확인하지 않는다.
    - 준비 상태의 차수에는 수강생이 없으므로 응시는 일어나지 않는다. 마감된 차수의 응시를 막는 규칙은 없다(응시 기간과 수강 상태만 확인한다).
    - 복제한 시험의 일정(시작일 00:00:00, 종료일 23:59:59)을 어느 시간대의 날짜로 계산하는가. v2는 `Asia/Seoul` 상수이다. 요청의 시간대(`RequestContextUtil.getTimeZone()`)인가, 기본 시간대(`app.default-time-zone`)인가.
18. 문항 유형과 규칙의 위치
    - `QuestionType`, 유형별 문항 규칙, 선택지 JSON의 변환은 개발 시험 문항, 과정 시험 문항, 시험 문항이 함께 쓴다(v2는 `common`). `common` 바로 아래에는 클래스를 두지 않고 업무의 것을 `common`에 두는 선례가 없다.
    - 선택지: (가) 과정 모듈에 두고 개발과 학습이 참조한다(잠정 방향의 의존과 일치한다). (나) 모듈마다 따로 둔다(같은 enum과 규칙이 세 벌이 된다). (다) `common` 아래에 새 패키지를 둔다.
19. 알림
    - 서술형 채점으로 확정된 뒤의 결과 알림(API 1390). 수단이 없다. 공지처럼 자리만 표시할지.
20. 답안과 정답의 비교
    - 객관식 답안의 정규화: `"02"`가 형식 검사를 통과하고 오답으로 채점된다(4.4절). 제안: 숫자로 변환한 값을 저장한다.
    - 단답의 비교 규칙(앞뒤 공백 제거, 대소문자 무시)을 명세에 적을지. 가운데 공백과 전각 문자는 구분한다.
21. 응시 종료 일시를 연장했을 때 진행 중인 응시의 종료 시각
    - 다시 계산하지 않는다(v2). 제한 시간이 먼저 끝나는 응시에는 영향이 없고, 응시 종료 일시 때문에 줄어든 응시만 연장의 혜택을 받지 못한다. 그대로 둘지.
22. 호출자 기준 필드
    - `myAttempt`: 수강 건이 있으면 응시가 없어도 객체(v2)인가, 응시가 없으면 null(API 18)인가. 화면은 `canAttempt`가 필요하므로 객체가 편하다.
    - 담당자이면서 그 차수의 수강생인 사용자에게 `myAttempt`를 응답할지(v2는 null).
    - 한 사용자가 같은 차수에 수강 건을 여러 개 가진 경우(수료 뒤 재신청 등) 어느 수강 건의 응시를 집계하는가. 과제의 `mySubmission`은 "호출자의 해당 차수 수강 등록(ENROLLED, COMPLETED 중 가장 최근)에 속한 제출물 기준"이라고 명세에 적혀 있다(API 950). 시험에는 문장이 없다. 제안: 같은 기준.
    - `ungradedAnswerCount`를 학습자에게 0으로 응답할지 실제 값으로 응답할지.
23. 이름
    - 모듈과 패키지(`learning` 아래에 시험과 과제를 함께 두는가, `exam`을 따로 두는가), 배치의 패키지.
    - 권한 상수 클래스를 리소스마다 나눌지(`ExamPermissions`, `ExamAttemptPermissions`, `ExamAnswerPermissions`).
    - 메시지 파일의 이름(`exam`), 태그의 이름.
    - 예외를 생성하는 클래스를 엔티티마다 둘지(`ExamExceptions`, `ExamAttemptExceptions` 등. `dossier-learning-a.md` 8.2절은 `AssignmentExceptions`, `SubmissionExceptions`로 나누었다) `ExamExceptions` 하나에 둘지.
24. 본인 판단의 방법(8.6절 10번)
    - 수강의 Service에 묻는가, 조인한 `USER_ID`를 비교하는가, SQL의 조건으로 판단하는가. 과제 제출, 진도, 설문 응답도 같은 판단을 하므로 한 번에 정한다.
25. 요청 DTO, Service 메서드, 매퍼 메서드의 이름
    - 요청 DTO: 명세의 규칙은 `{Entity}CreateRequest`, `{Entity}UpdateRequest`(PUT 전체 교체), 동작 요청은 `{Entity}{Action}Request`이다(API 17). 그래서 응시 시작(POST)은 `ExamAttemptCreateRequest`, 답안 저장(PUT)은 `ExamAnswerUpdateRequest`, 채점은 `ExamAnswerGradeRequest`로 적었다. v2는 답안 저장을 `ExamAnswerSaveRequest`라고 한다. Service의 메서드 이름(`start`, `saveAnswer`)과 요청 DTO의 이름이 서로 다른 말이 되는 것을 그대로 둘지 정한다.
    - Service의 메서드: 이 문서는 업무의 말(`start`, `saveAnswer`, `submit`, `gradeAnswer`)로 적었다. `dossier-learning-a.md` 8.3절은 과제의 제출을 `create`, 재제출을 `update`로 적고(요청 DTO와 권한의 이름에 맞춘 것) 업무의 말은 `submit`, `resubmit`이라고 덧붙였다. 두 범위를 한쪽으로 맞춘다.
    - 있는지를 묻는 매퍼 메서드: CLAUDE.md는 "매퍼의 메서드 이름은 SQL의 동사로 시작한다"고 적는데 NEW의 `ClassMapper.existsStaff`는 `exists~`이다(NEW-XML classes/ClassMapper.xml 5~7). `existsByExamId`, `existsSortOrder`로 둘지 `selectCount~`로 둘지 정한다.
26. 없는 차수에 대한 전체 범위 사용자의 요청(6.3절)
    - 차수가 있는지를 묻는 메서드를 차수 모듈에 둘지. 두지 않으면 4장 ⑧은 빈 배열, 5장 ④는 외래키 오류(400)가 된다. 공지의 같은 문제와 함께 정한다.
27. 수강 상태가 변경된 뒤의 진행 중 응시(7.1절)
    - 응시 도중에 수강 건이 강제 취소되거나 만료된 경우 답안 저장과 제출을 허용할지. 명세의 오류는 응시 시작에만 `ENROLLMENT_NOT_ENROLLED`가 있다. v2는 허용한다.
28. 문항이 없는 시험
    - 응시를 시작할 수 있는가, 제출하면 몇 점인가(v2는 0점이고 합격 점수가 0일 때만 합격). 응시 시작을 막는 규칙을 둘지.
29. PUT에서 누락된 선택 필드
    - 명세 1.1은 PUT에서 수정할 수 있는 필드가 하나라도 누락되면 400이고 값이 없는 선택 필드는 `null`로 담는다고 적는다(API 19). CLAUDE.md와 공지의 구현은 누락된 선택 필드를 기본값이나 null로 저장한다. 이 범위에서는 시험 수정(5장 ⑤)의 `required`, 문항 수정(5장 ⑧)의 `choices`, `answer`가 해당한다. `dossier-identity.md`(D17)도 같은 점을 적었으므로 공통으로 정한다.
    - 제안: CLAUDE.md를 따른다. 시험 수정에서 `required`가 누락된 경우 true, 문항 수정에서 `choices`, `answer`가 누락된 경우 null로 읽고 유형별 규칙으로 검증한다.

### 10.2 이 문서에서 추론으로 정한 것

원문에 직접 적혀 있지 않아 내가 연결하거나 해석한 것이다. 올바르지 않으면 해당 절을 수정해야 한다.

- 유스케이스와 API의 대응(1절, 9절). ㉝ ㉞ → UC-M24만 명세에 있다.
- API별로 필요한 자리(6.2절). 등록, 수정, 삭제는 운영자 자리, 채점은 강사 자리, 조회와 추출은 운영자 또는 강사 자리로 읽었다.
- "담당"만 적힌 API에 전체 범위 역할의 보유자를 포함한 것(1절의 끝, 10.1의 2번).
- 부모 아래의 목록에서 범위 밖의 부모를 404로 응답한다고 읽은 것(6.4절).
- 5장 ⑤에서 응시 시작 일시의 변경과 응시 종료 일시의 단축도 오류라고 읽은 것(2절).
- 404의 `details`에 담는 ID의 이름(6.2절).
- 8절의 클래스, 메서드, 패키지의 이름 전부.

