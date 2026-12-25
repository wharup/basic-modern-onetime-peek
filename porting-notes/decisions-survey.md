# survey 모듈에서 정한 것

- 설문과 문항의 조회 범위: 학습자는 ENROLLED와 COMPLETED를 모두 포함한다(API 정의서 ⑭⑮). `EnrollmentService.isEnrolled`는 ENROLLED만 답하므로 `SurveyMapper.existsLearner`가 ENROLLMENT를 직접 읽는다. 차수 모듈에 같은 판단 메서드가 생기면 그것으로 대체할 수 있다.
- 강사는 설문의 접근 범위에 넣지 않았다. 범위는 설문 관리자(전체), 그 차수의 운영자(담당), 학습자(조회만)이다.
- 범위 밖이면 목록과 등록은 차수 404(`classId`), 나머지는 설문 404(`surveyId`), 응답 제출의 수강 건은 수강 404(`enrollmentId`)이다.
- 설문 관리자가 없는 차수로 목록을 조회하면 빈 목록이고, 등록하면 외래키 오류(400 COMMON_CONSTRAINT_VIOLATION)이다. 공지와 같다.
- 응답 제출의 확인 순서: 본인의 수강 건, 수강 건의 차수에 속한 설문, 수강 중, 응답 기간, 중복 제출, 답변 검증.
- 응답 기간은 시작 일시를 포함하고 종료 일시를 포함하지 않는다.
- 답변의 위반은 모두 모아 한 번에 반환한다. 답하지 않은 문항이 있으면 필드 `answers`, 사유 COMMON_REQUIRED이다. 서술 답변은 2,000자까지이다.
- 유형에 해당하지 않는 값(서술 문항의 ratingValue, CHOICE가 아닌 문항의 choices)은 오류가 아니며 저장하지 않는다.
- 동시에 같은 수강 건으로 제출하면 `ON CONFLICT DO NOTHING`의 0행으로 SURVEY_ALREADY_SUBMITTED를 반환한다.
- 응답이 있는 설문을 수정할 때 문항이 그대로인지는 정렬 순서가 같은 문항끼리 유형, 문항, 선택지(순서 포함)로 비교한다. 다르면 COMMON_INVALID_STATE이다.
- 응답이 없는 설문을 수정하면 문항을 모두 삭제하고 다시 등록하므로 문항의 ID가 변경된다.
- 설문을 조회한 뒤 다른 요청이 수정했으면(UPDATED_AT 비교) COMMON_INVALID_STATE를 반환한다.
- 필수 여부의 변경과 설문의 삭제는 수료 판정을 다시 요청하지 않는다. 필수 설문의 응답 제출만 LearningActivityEvent를 발행한다.
- 목록의 responseCount는 조회하는 사람과 무관하게 전체 응답 수이다. v2는 학습자에게 본인 응답 수(0 또는 1)를 반환했다.
- 목록의 submitted는 그 차수의 가장 최근 수강 건(ENROLLED, COMPLETED)을 기준으로 한다.
- 집계의 익명성: 응답 ID, 수강 건 ID, 제출 일시를 조회하지 않는다. 서술 답변은 문항마다 먼저 제출된 100건을 내용의 순서로 반환해 문항 사이에서 같은 응답자의 답변이 이어지지 않게 했다. 최소 응답 수의 제한은 두지 않았다.
- 집계의 평균은 소수 첫째 자리까지 반올림하고 응답이 없으면 null이다. distribution에는 응답이 있는 값만 있다.
- 추출은 csv만 지원한다. 열은 questionOrder, type, question, value, count이고 평균은 value가 `average`인 행이다. xlsx와 감사 로그는 구현하지 않았다.
- 차수 개설의 복제: 응답 기간은 요청 시간대로 학습 시작일 0시부터 학습 종료일 23시 59분 59초까지이다. 권한은 class:create이다.
- 필수 설문이 없는 차수의 `isRequiredAllSubmitted`는 true이다.
- 이벤트 리스너의 클래스 이름이 다른 모듈(learning)과 같아 빈 이름을 `surveyClassCreatedEventListener`로 정했다. 다른 모듈은 기본 이름을 써도 충돌하지 않지만, 그런 모듈이 둘이면 둘 가운데 하나는 이름을 따로 정해야 한다.
- 문항과 답변의 검사는 static 클래스 `SurveyRequestValidator`에 모았다.

## 테스트에서 정한 것

- 응답 기간의 경계(시작 일시 포함, 종료 일시 제외)는 Service가 현재 시각을 직접 읽어 고정할 수 없으므로 `SurveyEntityTest`(순수 단위)가 확인한다.
- `SurveyMapperTest`의 응답은 `jdbc`가 아니라 `SurveyResponseMapper`로 저장한다. 같은 트랜잭션에서 같은 조회를 반복하면 MyBatis의 1차 캐시가 남아 `jdbc`로 넣은 행이 보이지 않는다.
- API 문서 테스트는 두지 않았다. 설문에는 페이지와 정렬이 없어 모듈 고유로 확인할 항목이 없다. 오류 응답은 `SurveyErrorResponseTest`가 고유 오류 코드의 메시지(한국어, 영어)만 확인한다.
- 이벤트를 받아 복제하는 흐름과 차수 개설 응답의 `copied`는 설문의 테스트 목록에 넣지 않았다. completion의 E2E와 classes가 확인한다.
