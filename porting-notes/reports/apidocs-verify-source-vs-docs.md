# API 문서와 Controller 소스의 대조 결과

수정 후의 문서(`apidocs-run/api-docs-after.json`)의 API 124개를 작업 폴더(`wt/apidocs`, 브랜치 w6-apidocs, HEAD fa51907)의 Controller 소스와 하나씩 대조했다. 작업자의 보고는 근거로 쓰지 않았다. 작업 폴더의 파일은 수정하지 않았고 gradle도 실행하지 않았다.

## 결론

- 문서와 소스가 어긋나는 API는 없다. 124개 모두 문서의 2xx 응답이 하나이고, 그 코드가 소스에서 정해지는 성공 상태와 같으며, 본문의 스키마가 반환 타입과 일치한다.
- 이번에 변경한 47개는 모두 200 응답이 추가되었고, 수정 전의 문서와 비교해 달라진 것은 그 47개의 200 응답과 그 응답이 참조하는 스키마 14개뿐이다. 사라지거나 내용이 달라진 응답은 없다.
- 문서와 소스의 대조 밖에서 확인한 것 두 가지를 아래 "그 밖에 확인한 것"에 적었다(작업 폴더의 CLAUDE.md가 사실과 다르게 남은 것, 보고에 없는 smoke.py의 변경).

## 확인한 방법

- `apidocs-run/vsd_check.py`: Controller 20개의 소스를 읽어 클래스의 `@RequestMapping`과 메서드의 매핑을 합친 경로, HTTP 메서드, `@ResponseStatus`, `@ApiResponse`, 반환 타입, 본문을 뽑고 문서의 API와 (HTTP 메서드, 경로)로 짝지었다. 소스 124개와 문서 124개가 남김없이 일대일로 짝지어졌고, 문서의 `operationId`가 모두 소스의 메서드 이름과 같다. 소스의 매핑 애너테이션은 grep으로 세어도 124개(GET 47, POST 40, PUT 22, DELETE 15)이고 `@ResponseStatus`는 39개(201 20개, 204 19개)로 스크립트가 읽은 수와 같다.
- 성공 상태: `@ResponseStatus`가 있으면 그 값, 없으면 200으로 정했다. Controller에는 `HttpServletResponse`나 `ResponseEntity.status(...)`로 상태를 정하는 코드가 없다. `ResponseEntity`를 반환하는 메서드는 추출 11개뿐이고 모두 `FileResponseUtil.attachment`(`ResponseEntity.ok()`, `src/main/java/com/example/lms/common/file/FileResponseUtil.java:23`)이므로 200이다. 응답을 가로채 상태를 변경하는 `ResponseBodyAdvice`나 인터셉터는 없다.
- 본문: 반환 타입이 DTO이면 `application/json`의 `$ref`가 그 이름의 스키마인지, `PageResponse<X>`이면 `PageResponseX`이고 그 `items`가 X의 배열인지, `List<X>`이면 X의 배열인지, `void`이면 본문이 없는지, 추출이면 `text/csv`의 `string/binary`인지 확인했다. 성공 응답에 `ErrorResponse`가 들어 있는지, 응답과 본문에 `description`, `content`, `schema` 외의 키가 있는지도 확인했다.
- `apidocs-run/vsd_schema.py`: 성공 응답이 가리키는 스키마 93개(중첩 포함)의 속성 이름이 같은 이름의 자바 클래스의 필드와 같은지 확인했다. 모두 같고, 같은 단순 이름의 클래스가 둘 이상인 것은 없다(다른 클래스의 스키마를 가리키는 일이 없다).
- `apidocs-run/vsd_errors.py`: 소스의 `@ApiResponse` 135개(오류 97개 포함)의 응답 코드와 설명이 문서에 그대로 있는지 확인했다. 모두 있다. 문서가 이 소스에서 생성되었다는 근거이다.
- 수정 전의 문서(`smoke-run/api-docs.json`)와 API마다 응답을 비교하고, `paths`와 `components` 밖의 내용, 응답 외의 항목(파라미터, 요청 본문, 설명)도 비교했다.

## API별 결과

"변경"은 이번에 성공 응답을 추가한 47개이다. 경로는 `/api/v1`을 생략했다. 파일의 위치는 `src/main/java/com/example/lms` 아래이다.

| 변경 | 메서드 | 경로 | Controller.메서드 (파일:줄) | 소스의 성공 상태 | 반환 타입 | 문서의 2xx와 스키마 | 판정 |
|---|---|---|---|---|---|---|---|
|  | DELETE | `/assignments/{assignmentId}` | `AssignmentController.delete` (learning/rest/AssignmentController.java:86) | 204 (`@ResponseStatus`) | `void` | 204 본문 없음 | 일치 |
| 변경 | PUT | `/assignments/{assignmentId}` | `AssignmentController.update` (learning/rest/AssignmentController.java:75) | 200 (지정 없음) | `AssignmentResponse` | 200 application/json: AssignmentResponse | 일치 |
|  | GET | `/assignments/{assignmentId}/submissions` | `SubmissionController.search` (learning/rest/SubmissionController.java:64) | 200 (지정 없음) | `PageResponse<SubmissionResponse>` | 200 application/json: PageResponseSubmissionResponse | 일치 |
|  | POST | `/assignments/{assignmentId}/submissions` | `SubmissionController.submit` (learning/rest/SubmissionController.java:95) | 201 (`@ResponseStatus`) | `SubmissionCreateResponse` | 201 application/json: SubmissionCreateResponse | 일치 |
| 변경 | GET | `/assignments/{assignmentId}/submissions/export` | `SubmissionController.export` (learning/rest/SubmissionController.java:76) | 200 (`ResponseEntity.ok()`) | `ResponseEntity<byte[]>` | 200 text/csv: string/binary | 일치 |
|  | GET | `/assignments/{assignmentId}/submissions/{submissionId}` | `SubmissionController.get` (learning/rest/SubmissionController.java:84) | 200 (지정 없음) | `SubmissionResponse` | 200 application/json: SubmissionResponse | 일치 |
| 변경 | PUT | `/assignments/{assignmentId}/submissions/{submissionId}` | `SubmissionController.resubmit` (learning/rest/SubmissionController.java:107) | 200 (지정 없음) | `SubmissionResponse` | 200 application/json: SubmissionResponse | 일치 |
| 변경 | POST | `/assignments/{assignmentId}/submissions/{submissionId}/grade` | `SubmissionController.grade` (learning/rest/SubmissionController.java:128) | 200 (지정 없음) | `SubmissionGradeResponse` | 200 application/json: SubmissionGradeResponse | 일치 |
|  | GET | `/assignments/{assignmentId}/submissions/{submissionId}/submission-histories` | `SubmissionController.searchHistories` (learning/rest/SubmissionController.java:115) | 200 (지정 없음) | `PageResponse<SubmissionHistoryResponse>` | 200 application/json: PageResponseSubmissionHistoryResponse | 일치 |
|  | GET | `/auth/context` | `AuthController.getContext` (identity/rest/AuthController.java:42) | 200 (지정 없음) | `AuthContextResponse` | 200 application/json: AuthContextResponse | 일치 |
|  | POST | `/auth/login` | `AuthController.login` (identity/rest/AuthController.java:35) | 200 (지정 없음) | `LoginResponse` | 200 application/json: LoginResponse | 일치 |
|  | GET | `/classes` | `ClassController.search` (classes/rest/ClassController.java:61) | 200 (지정 없음) | `PageResponse<ClassResponse>` | 200 application/json: PageResponseClassResponse | 일치 |
|  | POST | `/classes` | `ClassController.create` (classes/rest/ClassController.java:89) | 201 (`@ResponseStatus`) | `ClassResponse` | 201 application/json: ClassResponse | 일치 |
| 변경 | GET | `/classes/export` | `ClassController.export` (classes/rest/ClassController.java:72) | 200 (`ResponseEntity.ok()`) | `ResponseEntity<byte[]>` | 200 text/csv: string/binary | 일치 |
|  | GET | `/classes/{classId}` | `ClassController.get` (classes/rest/ClassController.java:79) | 200 (지정 없음) | `ClassResponse` | 200 application/json: ClassResponse | 일치 |
| 변경 | PUT | `/classes/{classId}` | `ClassController.update` (classes/rest/ClassController.java:99) | 200 (지정 없음) | `ClassResponse` | 200 application/json: ClassResponse | 일치 |
| 변경 | PUT | `/classes/{classId}/assignees` | `ClassController.assign` (classes/rest/ClassController.java:130) | 200 (지정 없음) | `ClassAssigneesResponse` | 200 application/json: ClassAssigneesResponse | 일치 |
|  | GET | `/classes/{classId}/assignments` | `AssignmentController.search` (learning/rest/AssignmentController.java:54) | 200 (지정 없음) | `List<AssignmentResponse>` | 200 application/json: array<AssignmentResponse> | 일치 |
|  | POST | `/classes/{classId}/assignments` | `AssignmentController.create` (learning/rest/AssignmentController.java:64) | 201 (`@ResponseStatus`) | `AssignmentCreateResponse` | 201 application/json: AssignmentCreateResponse | 일치 |
| 변경 | POST | `/classes/{classId}/close` | `ClassController.close` (classes/rest/ClassController.java:120) | 200 (지정 없음) | `ClassStatusResponse` | 200 application/json: ClassStatusResponse | 일치 |
|  | GET | `/classes/{classId}/enrollments` | `EnrollmentController.searchByClass` (classes/rest/EnrollmentController.java:85) | 200 (지정 없음) | `PageResponse<EnrollmentResponse>` | 200 application/json: PageResponseEnrollmentResponse | 일치 |
|  | POST | `/classes/{classId}/enrollments` | `EnrollmentController.apply` (classes/rest/EnrollmentController.java:64) | 201 (`@ResponseStatus`) | `EnrollmentApplyResponse` | 201 application/json: EnrollmentApplyResponse | 일치 |
| 변경 | GET | `/classes/{classId}/enrollments/export` | `EnrollmentController.exportByClass` (classes/rest/EnrollmentController.java:97) | 200 (`ResponseEntity.ok()`) | `ResponseEntity<byte[]>` | 200 text/csv: string/binary | 일치 |
|  | GET | `/classes/{classId}/exams` | `ExamController.search` (learning/rest/ExamController.java:59) | 200 (지정 없음) | `List<ExamResponse>` | 200 application/json: array<ExamResponse> | 일치 |
|  | POST | `/classes/{classId}/exams` | `ExamController.create` (learning/rest/ExamController.java:67) | 201 (`@ResponseStatus`) | `ExamCreateResponse` | 201 application/json: ExamCreateResponse | 일치 |
| 변경 | GET | `/classes/{classId}/lesson-progresses/export` | `LessonProgressController.exportByClass` (classes/rest/LessonProgressController.java:76) | 200 (`ResponseEntity.ok()`) | `ResponseEntity<byte[]>` | 200 text/csv: string/binary | 일치 |
|  | GET | `/classes/{classId}/lessons` | `LessonController.search` (classes/rest/LessonController.java:57) | 200 (지정 없음) | `List<LessonResponse>` | 200 application/json: array<LessonResponse> | 일치 |
|  | POST | `/classes/{classId}/lessons` | `LessonController.create` (classes/rest/LessonController.java:67) | 201 (`@ResponseStatus`) | `LessonCreateResponse` | 201 application/json: LessonCreateResponse | 일치 |
| 변경 | POST | `/classes/{classId}/lessons/import` | `LessonController.importFile` (classes/rest/LessonController.java:100) | 200 (지정 없음) | `ImportResult` | 200 application/json: ImportResult | 일치 |
|  | DELETE | `/classes/{classId}/lessons/{lessonId}` | `LessonController.delete` (classes/rest/LessonController.java:89) | 204 (`@ResponseStatus`) | `void` | 204 본문 없음 | 일치 |
| 변경 | PUT | `/classes/{classId}/lessons/{lessonId}` | `LessonController.update` (classes/rest/LessonController.java:78) | 200 (지정 없음) | `LessonResponse` | 200 application/json: LessonResponse | 일치 |
| 변경 | POST | `/classes/{classId}/open` | `ClassController.open` (classes/rest/ClassController.java:110) | 200 (지정 없음) | `ClassStatusResponse` | 200 application/json: ClassStatusResponse | 일치 |
|  | GET | `/classes/{classId}/surveys` | `SurveyController.search` (survey/rest/SurveyController.java:55) | 200 (지정 없음) | `List<SurveyResponse>` | 200 application/json: array<SurveyResponse> | 일치 |
|  | POST | `/classes/{classId}/surveys` | `SurveyController.create` (survey/rest/SurveyController.java:73) | 201 (`@ResponseStatus`) | `SurveyCreateResponse` | 201 application/json: SurveyCreateResponse | 일치 |
|  | GET | `/course-dev-projects` | `CourseDevProjectController.search` (development/rest/CourseDevProjectController.java:65) | 200 (지정 없음) | `PageResponse<CourseDevProjectResponse>` | 200 application/json: PageResponseCourseDevProjectResponse | 일치 |
|  | POST | `/course-dev-projects` | `CourseDevProjectController.create` (development/rest/CourseDevProjectController.java:77) | 201 (`@ResponseStatus`) | `CourseDevProjectResponse` | 201 application/json: CourseDevProjectResponse | 일치 |
|  | DELETE | `/course-dev-projects/{courseDevProjectId}` | `CourseDevProjectController.delete` (development/rest/CourseDevProjectController.java:118) | 204 (`@ResponseStatus`) | `void` | 204 본문 없음 | 일치 |
|  | GET | `/course-dev-projects/{courseDevProjectId}` | `CourseDevProjectController.get` (development/rest/CourseDevProjectController.java:84) | 200 (지정 없음) | `CourseDevProjectResponse` | 200 application/json: CourseDevProjectResponse | 일치 |
| 변경 | PUT | `/course-dev-projects/{courseDevProjectId}` | `CourseDevProjectController.update` (development/rest/CourseDevProjectController.java:94) | 200 (지정 없음) | `CourseDevProjectResponse` | 200 application/json: CourseDevProjectResponse | 일치 |
| 변경 | POST | `/course-dev-projects/{courseDevProjectId}/approve` | `CourseDevProjectController.approve` (development/rest/CourseDevProjectController.java:139) | 200 (지정 없음) | `CourseDevProjectReviewResponse` | 200 application/json: CourseDevProjectReviewResponse | 일치 |
| 변경 | PUT | `/course-dev-projects/{courseDevProjectId}/assignees` | `CourseDevProjectController.assign` (development/rest/CourseDevProjectController.java:106) | 200 (지정 없음) | `CourseDevProjectResponse` | 200 application/json: CourseDevProjectResponse | 일치 |
|  | GET | `/course-dev-projects/{courseDevProjectId}/curriculum` | `DevCurriculumController.get` (development/rest/DevCurriculumController.java:78) | 200 (지정 없음) | `DevCurriculumResponse` | 200 application/json: DevCurriculumResponse | 일치 |
|  | POST | `/course-dev-projects/{courseDevProjectId}/dev-assignments` | `DevCurriculumController.createAssignment` (development/rest/DevCurriculumController.java:137) | 201 (`@ResponseStatus`) | `DevAssignmentIdResponse` | 201 application/json: DevAssignmentIdResponse | 일치 |
|  | DELETE | `/course-dev-projects/{courseDevProjectId}/dev-assignments/{devAssignmentId}` | `DevCurriculumController.deleteAssignment` (development/rest/DevCurriculumController.java:162) | 204 (`@ResponseStatus`) | `void` | 204 본문 없음 | 일치 |
| 변경 | PUT | `/course-dev-projects/{courseDevProjectId}/dev-assignments/{devAssignmentId}` | `DevCurriculumController.updateAssignment` (development/rest/DevCurriculumController.java:149) | 200 (지정 없음) | `DevAssignmentResponse` | 200 application/json: DevAssignmentResponse | 일치 |
|  | POST | `/course-dev-projects/{courseDevProjectId}/dev-exams` | `DevCurriculumController.createExam` (development/rest/DevCurriculumController.java:174) | 201 (`@ResponseStatus`) | `DevExamIdResponse` | 201 application/json: DevExamIdResponse | 일치 |
|  | DELETE | `/course-dev-projects/{courseDevProjectId}/dev-exams/{devExamId}` | `DevCurriculumController.deleteExam` (development/rest/DevCurriculumController.java:199) | 204 (`@ResponseStatus`) | `void` | 204 본문 없음 | 일치 |
| 변경 | PUT | `/course-dev-projects/{courseDevProjectId}/dev-exams/{devExamId}` | `DevCurriculumController.updateExam` (development/rest/DevCurriculumController.java:186) | 200 (지정 없음) | `DevExamResponse` | 200 application/json: DevExamResponse | 일치 |
|  | POST | `/course-dev-projects/{courseDevProjectId}/dev-exams/{devExamId}/dev-exam-questions` | `DevCurriculumController.createExamQuestion` (development/rest/DevCurriculumController.java:211) | 201 (`@ResponseStatus`) | `DevExamQuestionIdResponse` | 201 application/json: DevExamQuestionIdResponse | 일치 |
| 변경 | POST | `/course-dev-projects/{courseDevProjectId}/dev-exams/{devExamId}/dev-exam-questions/import` | `DevCurriculumController.importExamQuestions` (development/rest/DevCurriculumController.java:251) | 200 (지정 없음) | `ImportResult` | 200 application/json: ImportResult | 일치 |
|  | DELETE | `/course-dev-projects/{courseDevProjectId}/dev-exams/{devExamId}/dev-exam-questions/{devExamQuestionId}` | `DevCurriculumController.deleteExamQuestion` (development/rest/DevCurriculumController.java:238) | 204 (`@ResponseStatus`) | `void` | 204 본문 없음 | 일치 |
| 변경 | PUT | `/course-dev-projects/{courseDevProjectId}/dev-exams/{devExamId}/dev-exam-questions/{devExamQuestionId}` | `DevCurriculumController.updateExamQuestion` (development/rest/DevCurriculumController.java:224) | 200 (지정 없음) | `DevExamQuestionResponse` | 200 application/json: DevExamQuestionResponse | 일치 |
|  | POST | `/course-dev-projects/{courseDevProjectId}/dev-lessons` | `DevCurriculumController.createLesson` (development/rest/DevCurriculumController.java:88) | 201 (`@ResponseStatus`) | `DevLessonIdResponse` | 201 application/json: DevLessonIdResponse | 일치 |
| 변경 | POST | `/course-dev-projects/{courseDevProjectId}/dev-lessons/import` | `DevCurriculumController.importLessons` (development/rest/DevCurriculumController.java:125) | 200 (지정 없음) | `ImportResult` | 200 application/json: ImportResult | 일치 |
|  | DELETE | `/course-dev-projects/{courseDevProjectId}/dev-lessons/{devLessonId}` | `DevCurriculumController.deleteLesson` (development/rest/DevCurriculumController.java:113) | 204 (`@ResponseStatus`) | `void` | 204 본문 없음 | 일치 |
| 변경 | PUT | `/course-dev-projects/{courseDevProjectId}/dev-lessons/{devLessonId}` | `DevCurriculumController.updateLesson` (development/rest/DevCurriculumController.java:100) | 200 (지정 없음) | `DevLessonResponse` | 200 application/json: DevLessonResponse | 일치 |
|  | POST | `/course-dev-projects/{courseDevProjectId}/dev-surveys` | `DevCurriculumController.createSurvey` (development/rest/DevCurriculumController.java:264) | 201 (`@ResponseStatus`) | `DevSurveyIdResponse` | 201 application/json: DevSurveyIdResponse | 일치 |
|  | DELETE | `/course-dev-projects/{courseDevProjectId}/dev-surveys/{devSurveyId}` | `DevCurriculumController.deleteSurvey` (development/rest/DevCurriculumController.java:289) | 204 (`@ResponseStatus`) | `void` | 204 본문 없음 | 일치 |
| 변경 | PUT | `/course-dev-projects/{courseDevProjectId}/dev-surveys/{devSurveyId}` | `DevCurriculumController.updateSurvey` (development/rest/DevCurriculumController.java:276) | 200 (지정 없음) | `DevSurveyResponse` | 200 application/json: DevSurveyResponse | 일치 |
|  | GET | `/course-dev-projects/{courseDevProjectId}/export` | `DevCurriculumController.export` (development/rest/DevCurriculumController.java:302) | 200 (`ResponseEntity.ok()`) | `ResponseEntity<byte[]>` | 200 text/csv: string/binary | 일치 |
|  | POST | `/course-dev-projects/{courseDevProjectId}/publish-course` | `CourseDevProjectController.publishCourse` (development/rest/CourseDevProjectController.java:163) | 201 (`@ResponseStatus`) | `CoursePublishResponse` | 201 application/json: CoursePublishResponse | 일치 |
| 변경 | POST | `/course-dev-projects/{courseDevProjectId}/reject` | `CourseDevProjectController.reject` (development/rest/CourseDevProjectController.java:151) | 200 (지정 없음) | `CourseDevProjectReviewResponse` | 200 application/json: CourseDevProjectReviewResponse | 일치 |
| 변경 | POST | `/course-dev-projects/{courseDevProjectId}/submit` | `CourseDevProjectController.submit` (development/rest/CourseDevProjectController.java:128) | 200 (지정 없음) | `CourseDevProjectSubmitResponse` | 200 application/json: CourseDevProjectSubmitResponse | 일치 |
|  | GET | `/courses` | `CourseController.search` (course/rest/CourseController.java:56) | 200 (지정 없음) | `PageResponse<CourseResponse>` | 200 application/json: PageResponseCourseResponse | 일치 |
|  | GET | `/courses/export` | `CourseController.export` (course/rest/CourseController.java:67) | 200 (`ResponseEntity.ok()`) | `ResponseEntity<byte[]>` | 200 text/csv: string/binary | 일치 |
|  | GET | `/courses/{courseId}` | `CourseController.get` (course/rest/CourseController.java:74) | 200 (지정 없음) | `CourseResponse` | 200 application/json: CourseResponse | 일치 |
| 변경 | PUT | `/courses/{courseId}` | `CourseController.update` (course/rest/CourseController.java:84) | 200 (지정 없음) | `CourseResponse` | 200 application/json: CourseResponse | 일치 |
| 변경 | POST | `/courses/{courseId}/deprecate` | `CourseController.deprecate` (course/rest/CourseController.java:95) | 200 (지정 없음) | `CourseResponse` | 200 application/json: CourseResponse | 일치 |
|  | GET | `/enrollments` | `EnrollmentController.search` (classes/rest/EnrollmentController.java:71) | 200 (지정 없음) | `PageResponse<EnrollmentResponse>` | 200 application/json: PageResponseEnrollmentResponse | 일치 |
|  | DELETE | `/enrollments/{enrollmentId}` | `EnrollmentController.cancel` (classes/rest/EnrollmentController.java:108) | 204 (`@ResponseStatus`) | `void` | 204 본문 없음 | 일치 |
|  | GET | `/enrollments/{enrollmentId}` | `EnrollmentController.get` (classes/rest/EnrollmentController.java:78) | 200 (지정 없음) | `EnrollmentResponse` | 200 application/json: EnrollmentResponse | 일치 |
| 변경 | POST | `/enrollments/{enrollmentId}/approve` | `EnrollmentController.approve` (classes/rest/EnrollmentController.java:118) | 200 (지정 없음) | `EnrollmentStatusResponse` | 200 application/json: EnrollmentStatusResponse | 일치 |
| 변경 | POST | `/enrollments/{enrollmentId}/force-cancel` | `EnrollmentController.forceCancel` (classes/rest/EnrollmentController.java:139) | 200 (지정 없음) | `EnrollmentStatusResponse` | 200 application/json: EnrollmentStatusResponse | 일치 |
|  | GET | `/enrollments/{enrollmentId}/lesson-progresses` | `LessonProgressController.search` (classes/rest/LessonProgressController.java:53) | 200 (지정 없음) | `List<LessonProgressResponse>` | 200 application/json: array<LessonProgressResponse> | 일치 |
| 변경 | PUT | `/enrollments/{enrollmentId}/lesson-progresses/{lessonId}` | `LessonProgressController.update` (classes/rest/LessonProgressController.java:63) | 200 (지정 없음) | `LessonProgressUpdateResponse` | 200 application/json: LessonProgressUpdateResponse | 일치 |
| 변경 | POST | `/enrollments/{enrollmentId}/reject` | `EnrollmentController.reject` (classes/rest/EnrollmentController.java:128) | 200 (지정 없음) | `EnrollmentStatusResponse` | 200 application/json: EnrollmentStatusResponse | 일치 |
| 변경 | POST | `/exam-answers/{examAnswerId}/grade` | `ExamAttemptController.gradeAnswer` (learning/rest/ExamAttemptController.java:158) | 200 (지정 없음) | `ExamAnswerGradeResponse` | 200 application/json: ExamAnswerGradeResponse | 일치 |
|  | GET | `/exam-attempts/{examAttemptId}` | `ExamAttemptController.get` (learning/rest/ExamAttemptController.java:76) | 200 (지정 없음) | `ExamAttemptResponse` | 200 application/json: ExamAttemptResponse | 일치 |
|  | PUT | `/exam-attempts/{examAttemptId}/exam-answers/{examQuestionId}` | `ExamAttemptController.saveAnswer` (learning/rest/ExamAttemptController.java:86) | 204 (`@ResponseStatus`) | `void` | 204 본문 없음 | 일치 |
| 변경 | GET | `/exam-attempts/{examAttemptId}/result` | `ExamAttemptController.getResult` (learning/rest/ExamAttemptController.java:108) | 200 (지정 없음) | `ExamAttemptResultResponse` | 200 application/json: ExamAttemptResultResponse | 일치 |
| 변경 | POST | `/exam-attempts/{examAttemptId}/submit` | `ExamAttemptController.submit` (learning/rest/ExamAttemptController.java:98) | 200 (지정 없음) | `ExamAttemptSubmitResponse` | 200 application/json: ExamAttemptSubmitResponse | 일치 |
|  | DELETE | `/exams/{examId}` | `ExamController.delete` (learning/rest/ExamController.java:89) | 204 (`@ResponseStatus`) | `void` | 204 본문 없음 | 일치 |
| 변경 | PUT | `/exams/{examId}` | `ExamController.update` (learning/rest/ExamController.java:78) | 200 (지정 없음) | `ExamResponse` | 200 application/json: ExamResponse | 일치 |
|  | GET | `/exams/{examId}/exam-answers` | `ExamAttemptController.searchAnswers` (learning/rest/ExamAttemptController.java:135) | 200 (지정 없음) | `PageResponse<ExamAnswerResponse>` | 200 application/json: PageResponseExamAnswerResponse | 일치 |
| 변경 | GET | `/exams/{examId}/exam-answers/export` | `ExamAttemptController.exportAnswers` (learning/rest/ExamAttemptController.java:147) | 200 (`ResponseEntity.ok()`) | `ResponseEntity<byte[]>` | 200 text/csv: string/binary | 일치 |
|  | GET | `/exams/{examId}/exam-attempts` | `ExamAttemptController.search` (learning/rest/ExamAttemptController.java:115) | 200 (지정 없음) | `PageResponse<ExamAttemptResponse>` | 200 application/json: PageResponseExamAttemptResponse | 일치 |
|  | POST | `/exams/{examId}/exam-attempts` | `ExamAttemptController.start` (learning/rest/ExamAttemptController.java:68) | 201 (`@ResponseStatus`) | `ExamAttemptResponse` | 201 application/json: ExamAttemptResponse | 일치 |
| 변경 | GET | `/exams/{examId}/exam-attempts/export` | `ExamAttemptController.export` (learning/rest/ExamAttemptController.java:127) | 200 (`ResponseEntity.ok()`) | `ResponseEntity<byte[]>` | 200 text/csv: string/binary | 일치 |
|  | GET | `/exams/{examId}/exam-questions` | `ExamController.searchQuestions` (learning/rest/ExamController.java:96) | 200 (지정 없음) | `List<ExamQuestionResponse>` | 200 application/json: array<ExamQuestionResponse> | 일치 |
|  | POST | `/exams/{examId}/exam-questions` | `ExamController.createQuestion` (learning/rest/ExamController.java:106) | 201 (`@ResponseStatus`) | `ExamQuestionCreateResponse` | 201 application/json: ExamQuestionCreateResponse | 일치 |
|  | DELETE | `/exams/{examId}/exam-questions/{examQuestionId}` | `ExamController.deleteQuestion` (learning/rest/ExamController.java:129) | 204 (`@ResponseStatus`) | `void` | 204 본문 없음 | 일치 |
| 변경 | PUT | `/exams/{examId}/exam-questions/{examQuestionId}` | `ExamController.updateQuestion` (learning/rest/ExamController.java:117) | 200 (지정 없음) | `ExamQuestionResponse` | 200 application/json: ExamQuestionResponse | 일치 |
|  | GET | `/notices` | `NoticeController.search` (notice/rest/NoticeController.java:57) | 200 (지정 없음) | `PageResponse<NoticeResponse>` | 200 application/json: PageResponseNoticeResponse | 일치 |
|  | POST | `/notices` | `NoticeController.create` (notice/rest/NoticeController.java:72) | 201 (`@ResponseStatus`) | `NoticeResponse` | 201 application/json: NoticeResponse | 일치 |
|  | DELETE | `/notices/{noticeId}` | `NoticeController.delete` (notice/rest/NoticeController.java:93) | 204 (`@ResponseStatus`) | `void` | 204 본문 없음 | 일치 |
|  | GET | `/notices/{noticeId}` | `NoticeController.get` (notice/rest/NoticeController.java:64) | 200 (지정 없음) | `NoticeResponse` | 200 application/json: NoticeResponse | 일치 |
| 변경 | PUT | `/notices/{noticeId}` | `NoticeController.update` (notice/rest/NoticeController.java:82) | 200 (지정 없음) | `NoticeResponse` | 200 application/json: NoticeResponse | 일치 |
|  | POST | `/notices/{noticeId}/archive` | `NoticeController.archive` (notice/rest/NoticeController.java:113) | 204 (`@ResponseStatus`) | `void` | 204 본문 없음 | 일치 |
|  | GET | `/notices/{noticeId}/notice-histories` | `NoticeController.searchHistories` (notice/rest/NoticeController.java:120) | 200 (지정 없음) | `PageResponse<NoticeHistoryResponse>` | 200 application/json: PageResponseNoticeHistoryResponse | 일치 |
|  | POST | `/notices/{noticeId}/notice-reads` | `NoticeController.markRead` (notice/rest/NoticeController.java:129) | 204 (`@ResponseStatus`) | `void` | 204 본문 없음 | 일치 |
|  | POST | `/notices/{noticeId}/publish` | `NoticeController.publish` (notice/rest/NoticeController.java:103) | 204 (`@ResponseStatus`) | `void` | 204 본문 없음 | 일치 |
|  | GET | `/permissions` | `PermissionController.searchPermissions` (identity/rest/PermissionController.java:31) | 200 (지정 없음) | `List<PermissionResponse>` | 200 application/json: array<PermissionResponse> | 일치 |
|  | GET | `/published-notices` | `PublishedNoticeController.search` (notice/rest/PublishedNoticeController.java:38) | 200 (지정 없음) | `PageResponse<PublishedNoticeResponse>` | 200 application/json: PageResponsePublishedNoticeResponse | 일치 |
|  | GET | `/published-notices/{noticeId}` | `PublishedNoticeController.get` (notice/rest/PublishedNoticeController.java:45) | 200 (지정 없음) | `PublishedNoticeResponse` | 200 application/json: PublishedNoticeResponse | 일치 |
|  | GET | `/roles` | `RoleController.search` (identity/rest/RoleController.java:56) | 200 (지정 없음) | `PageResponse<RoleResponse>` | 200 application/json: PageResponseRoleResponse | 일치 |
|  | POST | `/roles` | `RoleController.create` (identity/rest/RoleController.java:73) | 201 (`@ResponseStatus`) | `RoleResponse` | 201 application/json: RoleResponse | 일치 |
|  | DELETE | `/roles/{roleId}` | `RoleController.delete` (identity/rest/RoleController.java:94) | 204 (`@ResponseStatus`) | `void` | 204 본문 없음 | 일치 |
|  | GET | `/roles/{roleId}` | `RoleController.get` (identity/rest/RoleController.java:63) | 200 (지정 없음) | `RoleResponse` | 200 application/json: RoleResponse | 일치 |
| 변경 | PUT | `/roles/{roleId}` | `RoleController.update` (identity/rest/RoleController.java:83) | 200 (지정 없음) | `RoleResponse` | 200 application/json: RoleResponse | 일치 |
|  | DELETE | `/surveys/{surveyId}` | `SurveyController.delete` (survey/rest/SurveyController.java:95) | 204 (`@ResponseStatus`) | `void` | 204 본문 없음 | 일치 |
| 변경 | PUT | `/surveys/{surveyId}` | `SurveyController.update` (survey/rest/SurveyController.java:84) | 200 (지정 없음) | `SurveyResponse` | 200 application/json: SurveyResponse | 일치 |
|  | GET | `/surveys/{surveyId}/survey-questions` | `SurveyController.searchQuestions` (survey/rest/SurveyController.java:62) | 200 (지정 없음) | `List<SurveyQuestionResponse>` | 200 application/json: array<SurveyQuestionResponse> | 일치 |
|  | POST | `/surveys/{surveyId}/survey-responses` | `SurveyResponseController.create` (survey/rest/SurveyResponseController.java:57) | 201 (`@ResponseStatus`) | `SurveyResponseCreateResponse` | 201 application/json: SurveyResponseCreateResponse | 일치 |
|  | GET | `/surveys/{surveyId}/survey-responses/summary` | `SurveyResponseController.getSummary` (survey/rest/SurveyResponseController.java:65) | 200 (지정 없음) | `SurveySummaryResponse` | 200 application/json: SurveySummaryResponse | 일치 |
| 변경 | GET | `/surveys/{surveyId}/survey-responses/summary/export` | `SurveyResponseController.exportSummary` (survey/rest/SurveyResponseController.java:76) | 200 (`ResponseEntity.ok()`) | `ResponseEntity<byte[]>` | 200 text/csv: string/binary | 일치 |
| 변경 | GET | `/user-roles/export` | `UserRoleController.exportRoles` (identity/rest/UserRoleController.java:43) | 200 (`ResponseEntity.ok()`) | `ResponseEntity<byte[]>` | 200 text/csv: string/binary | 일치 |
|  | GET | `/users` | `UserController.search` (identity/rest/UserController.java:66) | 200 (지정 없음) | `PageResponse<UserResponse>` | 200 application/json: PageResponseUserResponse | 일치 |
|  | POST | `/users` | `UserController.create` (identity/rest/UserController.java:76) | 201 (`@ResponseStatus`) | `UserResponse` | 201 application/json: UserResponse | 일치 |
| 변경 | GET | `/users/export` | `UserController.export` (identity/rest/UserController.java:98) | 200 (`ResponseEntity.ok()`) | `ResponseEntity<byte[]>` | 200 text/csv: string/binary | 일치 |
| 변경 | POST | `/users/import` | `UserController.importFile` (identity/rest/UserController.java:108) | 200 (지정 없음) | `ImportResult` | 200 application/json: ImportResult | 일치 |
| 변경 | PUT | `/users/{userId}` | `UserController.update` (identity/rest/UserController.java:86) | 200 (지정 없음) | `UserResponse` | 200 application/json: UserResponse | 일치 |
|  | GET | `/users/{userId}/user-roles` | `UserController.searchRoles` (identity/rest/UserController.java:115) | 200 (지정 없음) | `List<UserRoleResponse>` | 200 application/json: array<UserRoleResponse> | 일치 |
| 변경 | PUT | `/users/{userId}/user-roles` | `UserController.replaceRoles` (identity/rest/UserController.java:125) | 200 (지정 없음) | `List<UserRoleResponse>` | 200 application/json: array<UserRoleResponse> | 일치 |
|  | DELETE | `/users/{userId}/user-roles/{roleId}` | `UserController.revokeRole` (identity/rest/UserController.java:136) | 204 (`@ResponseStatus`) | `void` | 204 본문 없음 | 일치 |

## 집계

| 반환 타입의 종류 | 성공 상태 | 변경 | 그대로 | 문서의 설명 |
|---|---|---|---|---|
| 파일(`ResponseEntity<byte[]>`) | 200 | 9 | 2 | 첨부 파일. UTF-8(BOM 포함) 형식이고 첫 줄은 열 이름임 |
| 응답 DTO | 200 | 37 | 13 | OK |
| 응답 DTO | 201 | 0 | 20 | Created |
| `List<X>` | 200 | 1 | 9 | OK |
| `void` | 204 | 0 | 19 | No Content |
| `PageResponse<X>` | 200 | 0 | 14 | OK |

합계는 변경 47개, 그대로 77개이다.

- 같은 타입을 반환하는 API 사이에 이번에 추가한 응답과 자동 생성된 응답의 차이는 없다. 200으로 응답하는 DTO, 목록, 페이지 74개는 추가한 38개와 자동 생성된 36개 모두 설명이 `OK`이고 미디어 타입이 `application/json`이며 본문이 반환 타입의 스키마이다. 같은 반환 타입이 양쪽에 있는 경우(예: `ClassResponse`의 `GET /classes/{classId}`와 `PUT /classes/{classId}`, `List<UserRoleResponse>`의 `GET`과 `PUT /users/{userId}/user-roles`)에 응답의 내용이 글자까지 같다.
- 변경한 47개의 소스: 38개는 `@ApiResponse(responseCode = "200", useReturnTypeSchema = true)` 한 줄이고 설명이 없다. 9개는 지정된 두 줄이다. `git diff main...HEAD --numstat -- src/main`은 추가 56줄(38 + 9×2), 삭제 0줄이다.

## 파일을 응답하는 API 11개

| 경로 | Controller.메서드 | 변경 |
|---|---|---|
| `/assignments/{assignmentId}/submissions/export` | `SubmissionController.export` | 변경 |
| `/classes/export` | `ClassController.export` | 변경 |
| `/classes/{classId}/enrollments/export` | `EnrollmentController.exportByClass` | 변경 |
| `/classes/{classId}/lesson-progresses/export` | `LessonProgressController.exportByClass` | 변경 |
| `/course-dev-projects/{courseDevProjectId}/export` | `DevCurriculumController.export` | 원래 있던 것 |
| `/courses/export` | `CourseController.export` | 원래 있던 것 |
| `/exams/{examId}/exam-answers/export` | `ExamAttemptController.exportAnswers` | 변경 |
| `/exams/{examId}/exam-attempts/export` | `ExamAttemptController.export` | 변경 |
| `/surveys/{surveyId}/survey-responses/summary/export` | `SurveyResponseController.exportSummary` | 변경 |
| `/user-roles/export` | `UserRoleController.exportRoles` | 변경 |
| `/users/export` | `UserController.export` | 변경 |

- `FileResponseUtil.attachment`를 부르는 Controller 메서드는 이 11개뿐이고 `ResponseEntity`를 반환하는 메서드도 이 11개뿐이다. 경로는 모두 `/export`로 끝나고, `/export`로 끝나는 API도 이 11개뿐이다.
- 문서의 200 응답은 11개 모두 `{"description": "첨부 파일. UTF-8(BOM 포함) 형식이고 첫 줄은 열 이름임", "content": {"text/csv": {"schema": {"type": "string", "format": "binary"}}}}`로 서로 같다. 소스의 두 줄도 11곳이 글자까지 같다(같은 줄을 grep으로 세면 설명 줄 11개, `content` 줄 11개).
- 실제 응답의 Content-Type은 `text/csv;charset=UTF-8`이다(`FileResponseUtil.java:13`의 `new MediaType("text", "csv", StandardCharsets.UTF_8)`, 25행의 `.contentType(CSV)`). 문서의 `text/csv`와 미디어 타입이 같고 문서에는 charset 파라미터만 없다. 문제로 보지 않았다.
- 설명의 내용도 소스와 같다. 추출 파일은 `CsvUtil.toExportFile` 한 곳에서만 생성하고(`new ExportFile(`은 `CsvUtil.java:59`뿐이다), BOM으로 시작해(`CsvUtil.java:54`) 열 이름을 첫 줄에 쓴다(55행). 형식은 csv뿐이다(48행).

## 수정 전의 문서와의 비교

- API의 수는 양쪽 모두 124개이고 경로와 HTTP 메서드가 같다.
- 추가된 응답은 47개이고 모두 200이며, 그 API의 집합은 `no2xx-before.json`의 47개와 정확히 같다.
- 수정 전에 있던 응답 가운데 사라진 것, 내용이 달라진 것, 순서가 달라진 것은 없다(4xx 포함).
- 응답 외의 항목(태그, 요약, 설명, 파라미터, 요청 본문, `operationId`)이 달라진 API는 없다.
- `components.schemas`에는 14개가 추가되었고 삭제되거나 내용이 달라진 것은 없다: `Assignee`, `ClassAssigneesResponse`, `ClassStatusResponse`, `CourseDevProjectReviewResponse`, `CourseDevProjectSubmitResponse`, `EnrollmentStatusResponse`, `ExamAnswerGradeResponse`, `ExamAttemptResultResponse`, `ExamAttemptSubmitResponse`, `ExamResultAnswerResponse`, `ImportResult`, `LessonProgressUpdateResponse`, `RowError`, `SubmissionGradeResponse`. 모두 추가한 200 응답이 직접 또는 중첩으로 참조하는 것이다.
- `paths`와 `components` 밖의 내용(`info`, `servers`, `tags` 등)은 같다.

## 그 밖에 확인한 것

- 작업 폴더의 `CLAUDE.md` 218행("아직 구현하지 않은 것")에 "124개 API 가운데 47개에 성공 응답(2xx)이 없다. … 어떻게 적을지 정하지 않아 수정하지 않았다"가 그대로 남아 있다. 이번 수정으로 사실과 다르다. 171행("Controller에는 그 API에서만 나는 오류만 적는다")에는 오류를 적는 메서드에는 200 응답도 함께 적는다는 내용이 없고, 183행의 테스트 묶음에는 `ApiDocsTest`가 없다. 규칙이 없으면 다음에 오류 `@ApiResponse`를 추가하는 사람이 같은 문제를 다시 만든다(그때는 `ApiDocsTest`가 실패한다).
- `scripts/smoke/smoke.py`에 "api docs success responses" 확인 4줄이 추가되어 있다(d3c35cc). 두 작업자의 보고와 승인된 수정 방법(Controller의 한 줄과 API 문서 테스트)에 없는 변경이다. 내용은 문서의 모든 API에 2xx가 있는지 확인하는 것이고 `src/main`의 동작에는 영향이 없다.
- `src/test/java/com/example/lms/notice/rest/NoticeApiDocsTest.java`는 main과 같다(`git diff main HEAD -- src/test`에는 `ApiDocsTest.java`의 추가만 있다). `ApiDocsTest`의 H2 DB 이름 `lms-api-docs`는 다른 테스트와 겹치지 않는다. 테스트 둘은 확인할 API가 하나도 없으면 실패한다(`ApiDocsTest.java:35`, 49).

## 확인하지 못한 것

- `api-docs-after.json`을 직접 생성하지 않았다. 파일의 시각(17:19)은 커밋 fa51907(17:20:35)보다 앞이다. 다만 HEAD의 소스에 있는 `@ApiResponse` 135개가 모두 문서에 있고 작업 폴더에 커밋하지 않은 변경이 없으므로, 문서는 HEAD의 소스와 같은 내용에서 생성된 것으로 본다.
- 실제 서버를 호출해 응답의 상태와 Content-Type을 확인하지 않았다. 성공 상태와 Content-Type은 소스를 읽어 정했다.
- gradle을 실행하지 않아 `ApiDocsTest`와 전체 테스트의 통과를 직접 확인하지 않았다. `build/test-results/test/TEST-com.example.lms.ApiDocsTest.xml`(17:19)에는 테스트 2개, 실패 0개로 남아 있다.
- 스키마는 속성의 이름까지만 자바 필드와 대조했다. 속성의 타입, 필수 여부, 설명은 대조하지 않았다.
- `smoke.py`의 추가된 확인과 `test_table.py --check`는 실행하지 않았다.
