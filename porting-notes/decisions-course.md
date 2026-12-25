# course 모듈에서 정한 것

## main 코드 (2026-12-25)

- 과정 등록의 메서드: `CourseService.publish(CourseSourceRequest source, CoursePublishRequest request)`. source는 development가 채우는 등록 내용(프로젝트 ID, 개정 대상, 코드, 과정명, 표준 구성), request는 ㉖의 본문이다(D1). 프로젝트의 존재, 범위, `APPROVED` 확인은 development가 한다.
- `CourseSourceRequest`의 항목은 중첩 클래스(`Lesson`, `Assignment`, `Exam`, `ExamQuestion`, `Survey`, `SurveyQuestion`)이고 항목의 값은 다시 검증하지 않는다. 개발 커리큘럼에 등록할 때 검증한 값이기 때문이다.
- 선택지는 JSON 문자열이 아니라 `List<String> choices`(없으면 null)로 주고받는다. `CourseService.get`의 응답과 모양이 같아 저장 형식이 모듈 밖에 드러나지 않는다. 엔티티의 `choicesJson`을 변환할 때 `JsonUtil.toList(null)`은 빈 목록이므로 null을 먼저 확인한다.
- ㉖의 응답은 `CoursePublishResponse`(명세의 여섯 필드와 `counts`), 건수는 `CourseCountsResponse`이다. ㉗과 필드가 다른 API는 응답을 따로 둔다는 PORTING-GUIDE 6절을 따랐다(도시에 D6과 다르다).
- `CourseResponse`는 목록, 상세, 수정, 사용 중단이 함께 쓰고 상세가 아니면 `lessons`, `assignments`, `exams`, `surveys`가 null이다. `@JsonInclude`는 쓰지 않는다(PORTING-GUIDE 6절).
- 과정 상세의 시험 문항에는 정답을 포함한다(D7). 명세 ㉘에는 문구가 없다. 다른 모듈이 `get`으로 표준 구성을 복제하려면 필요하다.
- `CourseAccessChecker`, `CourseErrorCode`, 메시지 파일은 두지 않는다. 과정에는 접근 범위도 전용 오류 코드도 없다(D4, D5).
- `COMMON_INVALID_STATE`의 `details`: 과정이 대상이면 `courseId`(개정 대상 과정 포함), "이미 등록됨"은 `courseDevProjectId`이다.
- 개정 대상 과정을 찾지 못하면 404(`courseId`)이다(D15). 명세에 없다.
- 0~100의 검증은 `@Min(0) @Max(100)`이다. 명세의 사유 코드(`COMMON_MIN`, `COMMON_MAX`)와 일치한다. 소수 자릿수는 검증하지 않는다(D16). 수정의 응답은 요청한 값 그대로(`75.5`)이고 다시 조회하면 DB의 자릿수(`75.50`)이다.
- `CoursePublishRequest.defaultMinProgressRate`가 null이면 엔티티의 기본값 80.00을 쓴다. 기본값을 DTO에 다시 적지 않는다.
- 검색어는 과정명과 과정 코드에서 찾고, `code`는 앞뒤 공백을 제거해 정확히 일치하는 것만 조회한다(D10). 공백뿐인 값은 조건을 적용하지 않는다.
- 추출의 열, 정렬(등록 일시 최신순), 파일 이름(`courses.csv`)은 v2를 따랐다(D9).
- 이전 버전의 사용 중단에서 변경된 행이 0이면 다른 요청이 이미 사용 중단한 것이므로 오류로 다루지 않는다.
- 같은 프로젝트를 동시에 등록하면 `UNIQUE (CODE, VERSION_NO)` 위반(400 `COMMON_VALIDATION_FAILED`)이 된다(D13). 명세의 `COMMON_INVALID_STATE`와 다르다.
- 다른 모듈이 묻는 판단은 `isCodeUsed(code)`, `isPublished(courseDevProjectId)`이고 권한은 `course:read`이다. development가 묻기 전에는 호출하는 곳이 없다.
- `QuestionValidator`는 `checkQuestion`(시험 문항), `checkSurveyQuestion`(설문 문항), `checkAnswer`(응시자의 답안)이다. 위반 목록(`List<FieldViolation>`)을 반환하고 예외는 부르는 쪽이 자기 `{Entity}Exceptions`로 생성한다. 필드 이름은 `choices`, `choices[n]`, `answer`, `answerText`이고 앞에 붙일 위치(`questions[0].`)는 부르는 쪽이 붙인다.
- `QuestionValidator`의 사유 코드: 누락은 `COMMON_REQUIRED`, 공백은 `COMMON_NOT_BLANK`, 500자 초과는 `COMMON_SIZE`, 선택지가 1개이거나 선택지 번호가 아니면 `COMMON_NOT_ALLOWED_VALUE`, 10개 초과는 `COMMON_LIMIT_EXCEEDED`이다. PORTING-GUIDE 4.5의 네 코드 외에 이미 있는 코드도 썼다(뜻이 정확히 일치한다).
- 정렬 순서의 중복은 저장된 문항이나 목록 전체를 봐야 하므로 `QuestionValidator`가 검사하지 않는다. 부르는 쪽이 `COMMON_DUPLICATE_VALUE`로 처리한다.

## 명세에 있으나 구현하지 않음

- 추출의 `format=xlsx`(명세의 기본값). csv만 지원하고 xlsx는 400이다.
- 추출의 감사 로그, 과정 등록의 과정 목록 캐시 무효화.
- 과정 등록 API(2장 ㉖)의 Controller. development 모듈이 작성한다.

## 테스트 (2026-12-25)

- 테스트 클래스는 `CourseServiceTest`, `CourseMapperTest`, `CourseE2ETest`, `QuestionValidatorTest`(순수 단위)이다.
- `CourseErrorResponseTest`와 `CourseApiDocsTest`는 두지 않았다. 과정에는 전용 오류 코드가 없고, 오류 응답과 문서의 공통 처리는 공지와 `common.web`의 테스트가 확인한다. 과정의 태그와 정렬이 API 문서에 있는지를 확인하는 테스트는 없다.
- 과정 등록 API의 Controller가 development에 있으므로 `CourseE2ETest`는 `CourseService.publish`를 직접 불러 과정을 등록하고, 조회부터 추출까지는 API로 확인한다.
- 유스케이스가 없는 목록과 상세는 테스트 목록에 "(유스케이스 없음)"으로 적었다(D18).
- `QuestionValidator`는 선택지의 번호를 숫자로 해석하므로 `01`, `+1`, ` 1 `도 통과한다(v2와 같다). 채점이 문자열을 비교하면 `01`과 `1`이 다르므로, learning은 채점할 때 숫자로 비교해야 한다.
