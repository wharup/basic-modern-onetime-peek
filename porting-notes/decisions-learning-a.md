# 과제와 제출(learning-a)에서 정한 것

- 이름: Service 메서드는 submit, resubmit, grade이고 요청 DTO는 SubmissionCreateRequest, SubmissionUpdateRequest, SubmissionGradeRequest이다.
- 접근: 채점은 그 차수의 강사만 한다. 과정 총괄 관리자도 예외가 없다(명세 6.2). 과제의 등록, 수정, 삭제는 운영자와 과정 총괄 관리자, 제출 목록과 추출은 운영자, 강사, 과정 총괄 관리자가 한다.
- 접근: 과제 목록을 조회하는 학습자의 범위(수강 중이거나 수료한 최근 수강 건)는 EnrollmentService에 묻는 메서드가 없어 AssignmentMapper의 SQL이 ENROLLMENT를 읽는다.
- 응답: submissionCount는 담당자에게는 전체 건수, 학습자에게는 본인의 제출 건수(0 또는 1)이다. mySubmission은 담당자도 수강 건이 있으면 채운다. 과제의 순서는 마감 일시, ID이다.
- 응답: AssignmentResponse에 명세에 없는 description을 포함한다. SubmissionResponse 하나를 상세와 목록이 함께 쓰며 목록에서는 assignmentId, content, fileUrl, fileName, feedback이 null이다.
- 없는 차수: 과정 총괄 관리자가 없는 차수를 지정하면 과제 목록은 빈 목록이고 등록은 외래키 오류(400 COMMON_CONSTRAINT_VIOLATION)이다.
- 과제: 등록의 마감 일시가 현재 이후가 아니면 COMMON_NOT_ALLOWED_VALUE(dueAt)이다. 수정에는 이 검사를 적용하지 않는다.
- 과제: 제출물이 있는 과제의 만점 변경, 마감 앞당김, 삭제는 COMMON_INVALID_STATE이다. required는 누락된 경우 true이다(PUT 포함).
- 제출: 내용과 파일이 모두 누락되면 content의 COMMON_REQUIRED, 확장자는 file의 COMMON_NOT_ALLOWED_VALUE, 크기(20MB)는 file의 COMMON_LIMIT_EXCEEDED이다. 공백뿐인 내용과 빈 파일은 누락된 것으로 처리한다. 허용 확장자는 v2의 9개이다.
- 채점: 점수가 만점을 초과하면 score의 COMMON_MAX, status가 SUBMITTED이면 status의 COMMON_NOT_ALLOWED_VALUE, status가 누락되면 GRADED이다. 채점 완료와 반려를 모두 수료 판정 요청 대상으로 한다.
- 수료 조건: 반려된 제출은 제출한 것으로 계산하지 않는다. 필수 과제가 없으면 충족이다.
- 동시성: 최초 제출은 ON CONFLICT DO NOTHING이 0행이면 ASSIGNMENT_ALREADY_SUBMITTED, 재제출은 조회한 상태, 채점은 조회한 회차를 조건으로 저장하고 0행이면 COMMON_INVALID_STATE이다.
- 파일: 제출물을 저장한 뒤에 파일을 저장한다. 그 뒤 트랜잭션이 롤백되면 파일이 남는다. 재제출해도 이전 파일은 삭제하지 않는다.
- 오류: 404의 details는 찾지 못한 대상의 ID이다. 수강 상태, 마감, 중복 제출 오류의 details에 enrollmentId나 assignmentId를 담는다(정의서는 "-").
- 옮기지 않음: v2의 MultipartBindingAdvice, 명세에만 있는 xlsx 추출, 감사 로그, 알림, MIME 검사, 첨부 내려받기.
- 병합: ClassCreatedEventListener는 시험 쪽도 작성한다. 두 호출을 한 클래스에 합쳐야 한다. 병합 뒤에는 차수 개설 응답의 copied.assignments가 과정의 과제 수가 된다.

## 테스트에서 정한 것

- 첨부 파일의 규칙(확장자, 크기 경계, 이름, 경로)은 `SubmissionFileStorageTest`(순수 단위)가 확인하고 Service 테스트는 파일 저장을 목으로 대체한다.
- API 문서 테스트는 두지 않는다. 허용 정렬과 파일 형식이 문서에 들어가는 것은 공통 처리이고 identity의 테스트가 확인한다.
- `SubmissionE2ETest`는 첨부 파일을 `build/test-uploads`에 저장한다(`app.upload-dir`을 변경). 개발용 폴더(`data/uploads`)에 쓰지 않으려는 것이다.
- 신청, 대기, 수료, 만료, 취소 가운데 어느 상태가 수강 중이 아닌지는 classes의 판단이므로 여기서는 `isOwnEnrolled`가 false인 경우 하나로 확인한다.
- 수정하지 않은 것: 채점 전의 재제출은 회차를 변경하지 않으므로, 강사의 채점이 조회한 뒤 저장하기 전에 학습자가 재제출하면 채점이 저장된다. 명세가 정하지 않은 경합이라 그대로 둔다.
