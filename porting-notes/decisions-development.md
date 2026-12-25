# development 이식에서 정한 것

도시에와 정의서에 없거나 서로 다른 것만 적는다. 경로는 `src/main/java/com/example/lms/development` 기준이다.

## 접근과 상태
- 확인 순서는 권한, 요청 객체 검증, 프로젝트의 접근(404), 하위 항목의 소속(404), 상태(400 `COMMON_INVALID_STATE`), 업무 검증, `DEVELOPING` 전환, 저장이다.
- 접근 범위는 과정 개발 관리자(전체)와 `course_developer_id`로 지정된 사용자(담당)이다. 검수자로 지정된 것만으로는 범위가 생기지 않는다. 읽기와 쓰기의 범위가 같다.
- `mine=true`는 접근 범위 안에서 본인이 과정 개발자나 검수자인 프로젝트로 한 번 더 한정한다.
- 생성한 사용자가 `COURSE_DEVELOPER` 역할을 가지면 본인을 과정 개발자로 지정한다. `COURSE_DEV_MANAGER`를 함께 가져도 같다.
- 항목의 삭제에서도 프로젝트를 `DEVELOPING`으로 전환한다. 정의서는 "⑪~㉕ 등록, 수정 공통"이라 삭제를 명시하지 않았고 v2는 전환했다.
- ④ 수정은 `REJECTED`만 `DEVELOPING`으로 전환한다. `DRAFT`는 그대로이다. 반려 사유는 다시 검수를 요청할 때까지 남는다.
- ⑤ 지정은 `APPROVED`만 막는다. 저장된 값과 달라진 담당자만 역할을 확인한다. 키가 누락된 것과 null을 구분하지 않고 둘 다 비운다.
- ⑥ 삭제는 상태만 확인하고 과정 등록 여부는 묻지 않는다. 등록된 프로젝트는 항상 `APPROVED`이기 때문이다. 그래서 `CourseService.isPublished`를 부르는 곳이 없다.
- ⑧ 본인 승인의 403은 `COMMON_FORBIDDEN`에 `details.courseDevProjectId`를 담는다. 상태보다 먼저 확인한다. ⑨ 과정 개발자 본인의 반려는 정의서에 없어 막지 않는다.
- ⑧ `comment`는 저장할 컬럼이 없어 길이만 검증한다. 본문은 필수이고 빈 객체를 허용한다.
- ㉖ 이미 등록했는지와 개정할 과정이 사용 중단되었는지는 `CourseService.publish`가 확인한다. 프로젝트는 변경하지 않는다.

## 검증
- 개정인데 과정 코드가 다르면 `COMMON_VALIDATION_FAILED`(필드 `course.code`, 사유 `COMMON_NOT_ALLOWED_VALUE`)이다. 정의서에 오류 코드가 없다.
- 순서의 중복은 차시(개발과정 안), 시험 문항(시험 안), 설문 문항(요청 안)만 확인한다. 사유는 `COMMON_DUPLICATE_VALUE`이다. 과제, 시험, 설문의 순서는 겹쳐도 된다.
- 선택지의 개수와 길이는 애너테이션이 아니라 `QuestionValidator`가 검사한다. 설문의 문항이 null인 것도 본문에서 확인한다. 애너테이션으로 검사하면 필드 이름이 `questions[0].<list element>`가 된다.
- 문항의 위반은 모두 모아 반환한다. 처음에는 첫 위반만 반환하려 했으나 `QuestionValidator`가 목록을 반환하므로 그대로 쓴다.
- 유형이 쓰지 않는 선택지와 정답은 오류가 아니라 null로 저장한다.
- ⑦ 완결성의 위반은 모두 모으고 필드는 ⑩ 응답의 위치(`exams[0].questions`)이다.

## 가져오기와 추출
- ㉛ 열은 `title, sortOrder, durationSec, contentUrl`, ㉜ 열은 `type, question, choices, answer, points, sortOrder`이고 선택지는 `|`로 구분한다(v2와 같다).
- 상태와 접근은 `validate`에서도 확인한다. 위반은 열마다 하나만 남기고 `choices[n]`의 위반은 `choices` 열의 위반이다.
- 빈 선택지(`a||b`)는 버리지 않고 오류로 다룬다. v2는 마지막의 빈 선택지를 버렸다.
- ㉝의 파일 이름은 `dev-curriculum-{과정 코드}.csv`이고 v2의 열 `isRequired`는 `required`로 변경했다. 선택지 안에 `|`가 있으면 구분할 수 없다.
- 행 검증은 `UserImportValidator`와 같은 방식의 `DevCurriculumImportValidator`에 두었다. 위반을 사유 코드로 변환하는 메서드와 `toImportResult`, `toRowError`는 identity와 같은 코드가 한 벌 더 있다. identity를 수정하지 않기로 해서 공통으로 빼지 않았다.

## 구조
- 프로젝트의 매퍼(`CourseDevProjectMapper`)가 개발과정의 저장을 맡고, 커리큘럼의 매퍼는 `DevCurriculumMapper` 하나이다.
- 생성, 수정, 지정의 응답은 저장한 뒤 `selectById`로 다시 조회한다. 담당자의 이름이 조인 값이기 때문이다.
- 전용 오류 코드와 메시지 파일은 두지 않았다.
- `counts`, `totalDurationSec`은 상세에서만 채우고 `publishedCourseId`는 목록에서도 채운다.

## 구현하지 않은 것
- xlsx, 감사 로그, 알림(⑦⑧⑨), 캐시 무효화.
- 항목 변경과 검수 요청이 동시에 일어나면 검수 중에 항목이 변경될 수 있다. 이미 `DEVELOPING`인 프로젝트는 상태를 다시 저장하지 않아 충돌을 알 수 없다.
- 신규 과정 코드의 중복 확인은 동시 요청을 막지 못한다. `dev_course.code`에 유일 제약이 없다.
- `CLAUDE.md`의 패키지 구조와 "아직 이식하지 않았다"는 문장은 수정하지 않았다.

## 테스트에서 정한 것
- 가져오기의 순서가 이미 위반(누락, 정수 아님, 1 미만)이면 중복은 확인하지 않는다. 0이 두 행이면 같은 열의 위반이 두 개가 되어 "열마다 하나"와 어긋났으므로 `DevCurriculumService`를 수정했다.
- 항목 15개 API에 공통인 규칙(상태 전환, 잠금, 404, 권한)은 API마다 테스트를 두지 않고 `DevCurriculumServiceTest.ItemRules`가 15개를 모두 실행해 확인한다.
- 문항의 유형 규칙 위반과 순서의 중복은 함께 반환하지 않는다. 도시에 9.8은 함께 담는다고 적었으나 지금의 구현(먼저 유형 규칙, 다음에 중복)을 따랐다.
- 외래키를 켠 상태의 삭제 순서는 매퍼 테스트가 아니라 E2E(`파일로_차시와_문항을_…_삭제한다`)가 확인한다.
- E2E의 사용자는 시드의 계정이고 권한은 `PermissionCatalog`의 기본 역할 권한이다. 기본 역할만으로 흐름이 이어지는지도 확인된다.
