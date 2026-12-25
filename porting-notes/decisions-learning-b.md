# 결정 기록: learning-b (시험, 문항, 응시, 답안, 채점, 시험 만료 배치)

형식은 "무엇을 — 왜 — 명세, CLAUDE.md와 다른 점"이다. 다른 점이 없으면 적지 않는다.

## 구조

- Service를 `ExamService`(시험, 문항, 복제, 수료 조건)와 `ExamAttemptService`(응시, 답안, 채점, 추출, 만료 자동 제출)로 나누고 Controller도 같은 단위로 나눴다 — 한 Service가 너무 커지지 않게 하려는 것이다 — CLAUDE.md의 "Controller는 경로를 따른다"대로면 `/exams/{examId}/exam-attempts`가 `ExamController`에 있어야 하지만, 차수 모듈처럼 Service 단위를 따랐다.
- 접근 판단은 `ExamAccessChecker` 하나가 시험과 응시를 함께 맡는다 — 응시의 판단이 본인 확인 하나와 시험의 판단을 합친 것뿐이다.
- 채점과 점수, 종료 시각의 계산은 static 클래스 `ExamScoreCalculator`에 두었다 — 차수 모듈의 `WatchTimeCalculator`와 같은 방식이다.
- 예외는 대상마다 `ExamExceptions`(시험, 문항), `ExamAttemptExceptions`, `ExamAnswerExceptions`가 생성한다. 오류 코드는 `ExamErrorCode` 하나이다.
- 권한 상수는 권한 코드의 영역마다 `ExamPermissions`, `ExamAttemptPermissions`, `ExamAnswerPermissions`로 나눴다. 문항의 등록, 수정, 삭제는 명세대로 `exam:update`이다.

## 다른 모듈에 묻는 것

- 학습자의 시험 목록에서 수강 중이거나 수료한 수강 건은 `ExamMapper.selectLearningEnrollmentId`가 `ENROLLMENT`를 직접 읽는다 — `EnrollmentService`에 이 사용자의 최근 수강 건 ID를 반환하는 메서드가 없고 classes 모듈은 수정하지 않기로 했다 — CLAUDE.md의 "판단에 쓰는 값은 그 모듈의 Service에 묻는다"와 다르다. `EnrollmentService`에 메서드를 추가하면 대체할 수 있다. 과제 목록도 같은 값이 필요하다.
- 응시할 시험이 수강 건의 차수에 속하는지는 `ExamMapper.selectByIdAndEnrollmentId`가 `ENROLLMENT`를 조인해 확인한다 — 본인 여부는 `EnrollmentService.isOwner`, 수강 중인지는 `isOwnEnrolled`에 묻는다 — 차수 소속의 판단이 SQL 조인에 있다는 점이 CLAUDE.md와 다르다.
- 수료 조건(`isRequiredAllPassed`)도 수강 건의 차수를 SQL 조인으로 얻는다. 필수 시험이 없으면 true이고, 시험마다 한 번이라도 합격했으면 된다(4장 ⑬ 처리 1).
- 복제할 때 차수의 시작일과 종료일은 `ClassService.get`, 과정의 시험은 `CourseService.get`으로 읽는다 — 차수를 개설하는 과정 총괄 관리자는 `class:read`, `course:read`를 모두 가지고 있다. 개설 권한만 있고 이 둘이 없는 사용자이면 개설 전체가 403이 된다.

## 시험과 문항

- 등록, 수정, 삭제는 과정 총괄 관리자와 그 차수의 운영자, 조회와 추출은 과정 총괄 관리자와 그 차수의 운영자, 강사이다 — 명세에 자리별 표가 없어 6.2와 역할별 권한으로 정했다.
- 작성할 수 없는 차수이면 403이 아니라 404(`details.classId`)이다 — 6.2의 "범위 밖은 404"를 따랐다. 5장 ④에는 고유 에러가 없다 — 공지의 `NOTICE_CREATE_FORBIDDEN` 방식과 다르다.
- 과정 총괄 관리자가 없는 차수에 등록하면 외래키 오류(400 `COMMON_CONSTRAINT_VIOLATION`)이다 — 공지의 `canCreate`와 같은 동작이다.
- 응시 기록이 있으면 제목의 수정과 `closeAt`의 연장만 허용하고 나머지는 `COMMON_INVALID_STATE`이다. 진행 중인 응시의 `expiresAt`은 다시 계산하지 않는다 — 이미 안내된 종료 시각을 유지한다.
- 문항의 유형별 위반은 `QuestionValidator`가 반환한 것을 모두 응답한다. 정렬 순서의 중복은 `COMMON_DUPLICATE_VALUE`이다.
- 과정에서 복제한 시험의 응시 기간은 요청 시간대로 차수 시작일 0시부터 종료일 23시 59분 59초까지이다 — 명세에 없어 v2를 따랐다. v2와 달리 시간대를 상수로 적지 않고 `RequestContextUtil.getTimeZone()`을 쓴다.
- 시험 목록의 순서는 `OPEN_AT, ID`이다 — 명세에 없다.
- `ungradedAnswerCount`는 학습자에게 0으로 응답한다 — 다른 응시자의 정보이다. `myAttempt`는 응시 기록이 없어도 수강생이면 객체로 응답하고 담당자이면서 수강생이면 null이다. 시험 수정의 응답에서도 null이다.
- 차수의 상태(CLOSED 등)에 따라 시험의 등록, 수정을 막지 않는다 — 명세에 없다.

## 응시

- 진행 중인 응시가 있는데 시작하면 `COMMON_INVALID_STATE`이고 `details.examAttemptId`로 그 응시를 알 수 있다 — 유스케이스 문서는 이어서 응시한다고 되어 있으나 API 정의서를 따랐다. 화면이 이 ID로 응시 정보를 조회한다.
- 종료 시각이 지났는데 제출되지 않은 응시가 있으면 시작할 때 자동 제출한 뒤 새로 시작한다 — 배치가 실행되기 전 최대 1분 동안 응시할 수 없는 것을 막는다. 새 응시를 시작하지 못하면(횟수 초과) 이 자동 제출도 롤백되고 배치가 처리한다.
- 만료의 경계는 어디서나 `now > expiresAt`이다. 같은 시각까지는 저장할 수 있다.
- 만료된 뒤 제출되면 `submittedAt`은 `expiresAt`이다 — 명세의 "만료 시점까지 저장된 답안으로 제출"에 맞췄다.
- 제출은 상태를 먼저 변경(`update(attempt, IN_PROGRESS)`)하고 채점한다 — 두 요청이 함께 채점하지 않게 한다. 답안 저장은 응시 행을 잠근 뒤 상태를 다시 확인한다.
- 같은 시험을 동시에 두 번 시작하면 한 요청은 `UNIQUE(EXAM_ID, ENROLLMENT_ID, ATTEMPT_NO)` 위반(400 `COMMON_CONSTRAINT_VIOLATION`)이다 — 따로 잠그지 않았다.
- 답하지 않은 문항은 제출할 때 0점인 빈 답안을 저장한다. 답하지 않은 서술형도 0점으로 채점된 것으로 처리하므로 답한 서술형이 없으면 바로 `GRADED`가 된다 — v2와 같다 — 명세의 "서술형이 있으면 SUBMITTED"를 문자 그대로 읽으면 다르다.
- 객관식 정답은 숫자로 비교한다(`"02"`와 `"2"`는 같다). 단답형은 앞뒤 공백을 제거하고 대소문자를 구분하지 않는다.
- 문항이 없는 시험도 응시할 수 있고 점수는 0이다 — 명세에 없다.
- 제출하지 않은 응시의 결과를 조회하면 `COMMON_INVALID_STATE`이다 — 명세에 없다. 결과에 정답은 담지 않는다(정답 공개 정책이 정해지지 않았다).
- 응시 정보(⑩)는 본인만 조회하고 제출한 뒤에도 조회할 수 있다. 결과(⑬)는 본인, 담당자, 과정 총괄 관리자가 조회한다.

## 채점과 추출

- 서술형 채점은 그 차수의 강사만 한다. 과정 총괄 관리자와 운영자도 강사로 지정되지 않았으면 404(`details.examAnswerId`)이다 — 6.2의 "강사로 지정된 차수"이다.
- 이미 채점한 답안의 재채점을 허용하고 확정된 응시이면 점수와 합격 여부를 다시 계산한다 — v2와 같다. 재채점으로 불합격이 되어도 이미 처리된 수료는 되돌리지 않는다.
- 채점은 응시 행을 잠그고 한다 — 같은 응시의 두 답안을 동시에 채점하면 둘 다 남은 답안이 있다고 판단해 확정되지 않을 수 있다.
- `LearningActivityEvent`는 제출로 확정되었을 때와 서술형 채점을 저장할 때마다 발행한다. 남은 서술형이 있는 채점에서도 발행하지만 수료 조건을 다시 검사할 뿐이다.
- 응시 현황의 기본 정렬은 `submittedAt,desc`이고 제출하지 않은 응시(null)가 먼저 온다 — H2와 PostgreSQL의 내림차순 기본 동작이다.
- 답안 추출은 제출된 응시만 포함하고 `graded` 조건을 받는다 — 1.5의 "해당 목록 API와 같은 필터"에 맞췄다 — v2는 진행 중인 응시도 포함하고 조건이 없다. 회차를 구분할 수 있도록 `attemptNo` 열을 추가했다.
- 추출 형식은 csv만 지원한다. xlsx와 감사 로그는 공통 기능이 없어 구현하지 않았다(다른 추출과 같다).

## 배치

- `ExamExpiryJob`은 `app.job.exam-expiry-delay-ms` 간격으로 만료된 응시의 ID를 조회하고 응시마다 별도 트랜잭션으로 `submitExpired`를 부른다. 실패하면 warn 로그를 남기고 다음 응시를 처리한다.

## 구현하지 않은 것

- 채점 결과의 알림(5장 ⑲ 처리 2), 추출의 감사 로그, xlsx. 모두 수단이 없다.

## 확인할 것

- 응시 기록이 있는 시험을 수정할 때 `openAt`이 저장된 값과 같은지 비교한다. DB는 마이크로초까지 저장하므로 그보다 정밀한 값으로 등록하고 같은 값을 다시 요청하면 `COMMON_INVALID_STATE`가 된다. 조회한 값을 다시 요청하면 문제가 없다.
- PostgreSQL에서는 실행하지 않았다.

## 테스트

- 배치에서 한 응시의 처리가 실패할 때의 격리는 `ExamExpiryJobTest`(다음 응시로 넘어감)와 `ExamE2ETest`(실패한 응시만 진행 중으로 남음)로 나누어 확인한다. E2E는 객관식 답안에 숫자가 아닌 값을 DB에 직접 저장해 채점이 실패하게 한다 — API로는 저장할 수 없는 값이다.
- 동시 시작, 동시 제출, 같은 응시의 서술형 동시 채점은 실제 트랜잭션과 잠금이 필요하므로 `ExamE2ETest`가 확인한다.
- `ExamE2ETest`는 `app.job.exam-expiry-delay-ms`를 하루로 정해 정해진 간격의 배치가 테스트 중에 실행되지 않게 한다.
- 수료 판정의 요청은 `@RecordApplicationEvents`로 기록한 `LearningActivityEvent`로 확인한다. 이벤트를 받아 수료를 처리하는 것은 completion의 테스트가 확인한다.
- 남은 서술형이 있는 채점에서 이벤트가 발행되는지는 확인하지 않는다 — 기능 목록은 요청하지 않는다고 적었지만 main은 발행하고, 수료 조건을 다시 검사할 뿐 결과가 같다.
- 기능 목록의 xlsx와 감사 로그는 구현하지 않았으므로 테스트 목록에서도 뺐다.
