# API 이식 범위 대조 보고서

기준: 2026-12-25, `basic-modern-onetime-peek`의 커밋 `83f2591`(소스 기준). 코드의 품질은 검토하지 않았고, 소스를 읽어 대조했을 뿐 서버를 실행해 확인하지는 않았다.

- 정의서: `D:/11_집필/261213_예제기능설계/04. API 정의서.md`(이하 "정의서". 줄 번호는 이 파일의 줄이다)
- 새 프로젝트와 v2의 줄 번호는 `src/main/java/com/example/lms` 아래의 파일 기준이다.
- 비교 방법: 정의서의 장별 표에 있는 HTTP 메서드와 경로(앞에 `/api/v1`을 붙임)를 Controller의 `@RequestMapping`과 메서드 매핑을 합친 경로와 비교했다. 경로 변수의 이름까지 같은지도 비교했다. 매핑 애너테이션의 수를 grep으로 따로 세어 추출한 수와 같은지 확인했다(새 프로젝트 124, v2 123).

## 1. 요약

| 항목 | 결과 |
|---|---|
| 정의서의 API | 123개(2장 34, 3장 21, 4장 16, 5장 36, 6장 16) |
| 새 프로젝트의 엔드포인트 | 124개 |
| v2의 엔드포인트 | 123개 |
| (a) 정의서에 있는데 새 프로젝트에 없는 API | 0개 |
| (b) 새 프로젝트에 있는데 정의서에 없는 API | 1개(`POST /api/v1/auth/login`) |
| (c) v2에 있는데 새 프로젝트에 없는 API | 0개 |
| (d) 경로나 HTTP 메서드가 정의서와 다른 API | 0개(경로 변수의 이름도 모두 같다) |
| 시스템 처리(7장) | 7.2, 7.3, 7.4는 있다. 7.1은 호출하는 자리와 조건 메서드만 있고 판정은 작성 중이다 |
| 권한 코드(6.3) | 89개 모두 상수가 있고 모두 Service에서 쓰인다. 6.3에 없는 코드는 쓰지 않는다 |

**남은 일**: `LearningActivityEvent`를 받는 리스너와 `CompletionService`가 새 프로젝트에 없어(작업 폴더에서 작성 중), 지금은 이벤트를 발행해도 수료로 변경되지 않는다(4절).

## 2. 대조 결과

### (a) 정의서에 있는데 새 프로젝트에 없는 API

없다. 다만 엔드포인트는 있으나 PORTING-GUIDE 2절에 따라 기능의 일부를 구현하지 않기로 한 것이 있다.

| 구분 | 해당 API | 구현하지 않기로 한 부분 | 근거 |
|---|---|---|---|
| 추출 11개 | 2장 ㉝㉞, 3장 ⑳, 5장 ㉚㉛㉜㉝㉞㉟, 6장 ⑭⑯ | `format=xlsx`(400). 정의서 1.5의 기본값은 xlsx인데 `format`을 생략하면 csv이다 | `common/file/CsvUtil.java:41-49` |
| 가져오기 4개 | 2장 ㉛㉜, 3장 ㉑, 6장 ⑮ | xlsx 파일. 파일 이름이 `.csv`로 끝나야 한다 | `common/file/CsvUtil.java:106` |
| 사용자-역할 추출 | 6장 ⑯ | 변경 이력의 추출. 지금 부여된 역할만 추출한다 | `identity/service/UserService.java:349-360`, 정의서 1627줄 |

v2도 csv만 지원한다(`common/CsvFiles.java:17`). 감사 로그, 캐시 무효화, 알림, MIME 검사, ArchUnit 테스트도 2절에서 구현하지 않기로 한 것이다. 엔드포인트가 아니므로 이 표에 넣지 않았다. 첨부 파일 내려받기 API는 정의서의 표에도 없다.

### (b) 새 프로젝트에 있는데 정의서에 없는 API

| 메서드 | 경로 | 새 프로젝트 | v2 | 비고 |
|---|---|---|---|---|
| POST | `/api/v1/auth/login` | `identity/rest/AuthController.java:34` | `identity/rest/AuthController.java:25` | 정의서 1.4(116줄)와 6.6은 로그인을 범위 밖이라고 적었다. PORTING-GUIDE 4.6이 v2대로 옮기기로 정했다 |

### (c) v2에 있는데 새 프로젝트에 없는 API

없다. v2의 123개가 모두 같은 메서드와 경로로 있다. 반대로 새 프로젝트에만 있는 것은 `DELETE /api/v1/notices/{noticeId}`(정의서 5장 ㊱) 하나이다.

### (d) 경로나 HTTP 메서드가 정의서와 다른 API

없다. 성공 코드도 Controller의 `@ResponseStatus`를 기준으로 비교했고 정의서의 표와 다른 것이 없다.

## 3. 전체 목록

"권한"은 Controller가 부르는 Service 메서드의 `@RequirePermission` 값이다. 123개 모두 정의서 표의 권한과 같다(6장 ①은 정의서가 권한 불필요라고 적었고 코드는 `@PublicApi`이다). "정의서"는 표의 줄 번호이다.


### 2장 교육 과정 개발

| 번호 | 메서드 | 경로(`/api/v1` 생략) | 정의서 | 새 프로젝트(Controller.메서드:줄) | 권한 | v2(Controller.메서드:줄) | 비고 |
|---|---|---|---|---|---|---|---|
| ① | GET | `/course-dev-projects` | 175 | `CourseDevProjectController.search:64` | `dev_project:read` | `CourseDevProjectController.list:42` |  |
| ② | POST | `/course-dev-projects` | 176 | `CourseDevProjectController.create:75` | `dev_project:create` | `CourseDevProjectController.create:47` |  |
| ③ | GET | `/course-dev-projects/{courseDevProjectId}` | 177 | `CourseDevProjectController.get:83` | `dev_project:read` | `CourseDevProjectController.get:53` |  |
| ④ | PUT | `/course-dev-projects/{courseDevProjectId}` | 178 | `CourseDevProjectController.update:92` | `dev_project:update` | `CourseDevProjectController.update:58` |  |
| ⑤ | PUT | `/course-dev-projects/{courseDevProjectId}/assignees` | 179 | `CourseDevProjectController.assign:103` | `dev_project:assign` | `CourseDevProjectController.assign:64` |  |
| ⑥ | DELETE | `/course-dev-projects/{courseDevProjectId}` | 180 | `CourseDevProjectController.delete:114` | `dev_project:delete` | `CourseDevProjectController.delete:70` |  |
| ⑦ | POST | `/course-dev-projects/{courseDevProjectId}/submit` | 181 | `CourseDevProjectController.submit:124` | `dev_project:submit` | `CourseDevProjectController.submit:76` |  |
| ⑧ | POST | `/course-dev-projects/{courseDevProjectId}/approve` | 182 | `CourseDevProjectController.approve:134` | `dev_project:approve` | `CourseDevProjectController.approve:81` |  |
| ⑨ | POST | `/course-dev-projects/{courseDevProjectId}/reject` | 183 | `CourseDevProjectController.reject:145` | `dev_project:reject` | `CourseDevProjectController.reject:87` |  |
| ⑩ | GET | `/course-dev-projects/{courseDevProjectId}/curriculum` | 184 | `DevCurriculumController.get:77` | `dev_curriculum:read` | `DevCurriculumController.curriculum:55` |  |
| ⑪ | POST | `/course-dev-projects/{courseDevProjectId}/dev-lessons` | 185 | `DevCurriculumController.createLesson:86` | `dev_curriculum:create` | `DevCurriculumController.createLesson:67` |  |
| ⑫ | PUT | `/course-dev-projects/{courseDevProjectId}/dev-lessons/{devLessonId}` | 186 | `DevCurriculumController.updateLesson:98` | `dev_curriculum:update` | `DevCurriculumController.updateLesson:74` |  |
| ⑬ | DELETE | `/course-dev-projects/{courseDevProjectId}/dev-lessons/{devLessonId}` | 187 | `DevCurriculumController.deleteLesson:110` | `dev_curriculum:delete` | `DevCurriculumController.deleteLesson:80` |  |
| ⑭ | POST | `/course-dev-projects/{courseDevProjectId}/dev-assignments` | 188 | `DevCurriculumController.createAssignment:133` | `dev_curriculum:create` | `DevCurriculumController.createAssignment:93` |  |
| ⑮ | PUT | `/course-dev-projects/{courseDevProjectId}/dev-assignments/{devAssignmentId}` | 189 | `DevCurriculumController.updateAssignment:145` | `dev_curriculum:update` | `DevCurriculumController.updateAssignment:100` |  |
| ⑯ | DELETE | `/course-dev-projects/{courseDevProjectId}/dev-assignments/{devAssignmentId}` | 190 | `DevCurriculumController.deleteAssignment:157` | `dev_curriculum:delete` | `DevCurriculumController.deleteAssignment:106` |  |
| ⑰ | POST | `/course-dev-projects/{courseDevProjectId}/dev-exams` | 191 | `DevCurriculumController.createExam:169` | `dev_curriculum:create` | `DevCurriculumController.createExam:114` |  |
| ⑱ | PUT | `/course-dev-projects/{courseDevProjectId}/dev-exams/{devExamId}` | 192 | `DevCurriculumController.updateExam:181` | `dev_curriculum:update` | `DevCurriculumController.updateExam:121` |  |
| ⑲ | DELETE | `/course-dev-projects/{courseDevProjectId}/dev-exams/{devExamId}` | 193 | `DevCurriculumController.deleteExam:193` | `dev_curriculum:delete` | `DevCurriculumController.deleteExam:127` |  |
| ⑳ | POST | `/course-dev-projects/{courseDevProjectId}/dev-exams/{devExamId}/dev-exam-questions` | 194 | `DevCurriculumController.createExamQuestion:205` | `dev_curriculum:create` | `DevCurriculumController.createExamQuestion:135` |  |
| ㉑ | PUT | `/course-dev-projects/{courseDevProjectId}/dev-exams/{devExamId}/dev-exam-questions/{devExamQuestionId}` | 195 | `DevCurriculumController.updateExamQuestion:218` | `dev_curriculum:update` | `DevCurriculumController.updateExamQuestion:142` |  |
| ㉒ | DELETE | `/course-dev-projects/{courseDevProjectId}/dev-exams/{devExamId}/dev-exam-questions/{devExamQuestionId}` | 196 | `DevCurriculumController.deleteExamQuestion:231` | `dev_curriculum:delete` | `DevCurriculumController.deleteExamQuestion:149` |  |
| ㉓ | POST | `/course-dev-projects/{courseDevProjectId}/dev-surveys` | 197 | `DevCurriculumController.createSurvey:256` | `dev_curriculum:create` | `DevCurriculumController.createSurvey:164` |  |
| ㉔ | PUT | `/course-dev-projects/{courseDevProjectId}/dev-surveys/{devSurveyId}` | 198 | `DevCurriculumController.updateSurvey:268` | `dev_curriculum:update` | `DevCurriculumController.updateSurvey:171` |  |
| ㉕ | DELETE | `/course-dev-projects/{courseDevProjectId}/dev-surveys/{devSurveyId}` | 199 | `DevCurriculumController.deleteSurvey:280` | `dev_curriculum:delete` | `DevCurriculumController.deleteSurvey:177` |  |
| ㉖ | POST | `/course-dev-projects/{courseDevProjectId}/publish-course` | 200 | `CourseDevProjectController.publishCourse:156` | `course:publish` | `CourseDevProjectController.publishCourse:94` |  |
| ㉗ | GET | `/courses` | 201 | `CourseController.search:55` | `course:read` | `CourseController.list:63` |  |
| ㉘ | GET | `/courses/{courseId}` | 202 | `CourseController.get:73` | `course:read` | `CourseController.get:100` |  |
| ㉙ | PUT | `/courses/{courseId}` | 203 | `CourseController.update:82` | `course:update` | `CourseController.update:121` |  |
| ㉚ | POST | `/courses/{courseId}/deprecate` | 204 | `CourseController.deprecate:92` | `course:deprecate` | `CourseController.deprecate:141` |  |
| ㉛ | POST | `/course-dev-projects/{courseDevProjectId}/dev-lessons/import` | 205 | `DevCurriculumController.importLessons:122` | `dev_curriculum:import` | `DevCurriculumController.importLessons:86` | csv만 지원 |
| ㉜ | POST | `/course-dev-projects/{courseDevProjectId}/dev-exams/{devExamId}/dev-exam-questions/import` | 206 | `DevCurriculumController.importExamQuestions:244` | `dev_curriculum:import` | `DevCurriculumController.importExamQuestions:156` | csv만 지원 |
| ㉝ | GET | `/course-dev-projects/{courseDevProjectId}/export` | 207 | `DevCurriculumController.export:294` | `dev_curriculum:export` | `DevCurriculumController.export:60` | csv만 지원 |
| ㉞ | GET | `/courses/export` | 208 | `CourseController.export:66` | `course:export` | `CourseController.export:83` | csv만 지원 |

### 3장 차수 개설 및 수강 신청

| 번호 | 메서드 | 경로(`/api/v1` 생략) | 정의서 | 새 프로젝트(Controller.메서드:줄) | 권한 | v2(Controller.메서드:줄) | 비고 |
|---|---|---|---|---|---|---|---|
| ① | GET | `/classes` | 593 | `ClassController.search:60` | `class:read` | `ClassController.list:55` |  |
| ② | GET | `/classes/{classId}` | 594 | `ClassController.get:76` | `class:read` | `ClassController.get:65` |  |
| ③ | POST | `/classes` | 595 | `ClassController.create:85` | `class:create` | `ClassController.create:70` |  |
| ④ | PUT | `/classes/{classId}` | 596 | `ClassController.update:95` | `class:update` | `ClassController.update:76` |  |
| ⑤ | POST | `/classes/{classId}/open` | 597 | `ClassController.open:105` | `class:open` | `ClassController.open:81` |  |
| ⑥ | POST | `/classes/{classId}/close` | 598 | `ClassController.close:114` | `class:close` | `ClassController.close:86` |  |
| ⑦ | PUT | `/classes/{classId}/assignees` | 599 | `ClassController.assign:123` | `class:assign` | `ClassController.assign:91` |  |
| ⑧ | GET | `/classes/{classId}/lessons` | 600 | `LessonController.search:56` | `lesson:read` | `ClassController.lessons:96` |  |
| ⑨ | POST | `/classes/{classId}/lessons` | 601 | `LessonController.create:65` | `lesson:create` | `ClassController.createLesson:101` |  |
| ⑩ | PUT | `/classes/{classId}/lessons/{lessonId}` | 602 | `LessonController.update:76` | `lesson:update` | `ClassController.updateLesson:113` |  |
| ⑪ | DELETE | `/classes/{classId}/lessons/{lessonId}` | 603 | `LessonController.delete:86` | `lesson:delete` | `ClassController.deleteLesson:119` |  |
| ⑫ | POST | `/classes/{classId}/enrollments` | 604 | `EnrollmentController.apply:62` | `enrollment:create` | `ClassController.apply:125` |  |
| ⑬ | GET | `/enrollments` | 605 | `EnrollmentController.search:70` | `enrollment:read` | `EnrollmentController.listMine:35` |  |
| ⑭ | GET | `/enrollments/{enrollmentId}` | 606 | `EnrollmentController.get:77` | `enrollment:read` | `EnrollmentController.get:40` |  |
| ⑮ | DELETE | `/enrollments/{enrollmentId}` | 607 | `EnrollmentController.cancel:104` | `enrollment:delete` | `EnrollmentController.cancel:45` |  |
| ⑯ | GET | `/classes/{classId}/enrollments` | 608 | `EnrollmentController.searchByClass:84` | `enrollment:read` | `ClassController.enrollments:131` |  |
| ⑰ | POST | `/enrollments/{enrollmentId}/approve` | 609 | `EnrollmentController.approve:114` | `enrollment:approve` | `EnrollmentController.approve:51` |  |
| ⑱ | POST | `/enrollments/{enrollmentId}/reject` | 610 | `EnrollmentController.reject:123` | `enrollment:reject` | `EnrollmentController.reject:56` |  |
| ⑲ | POST | `/enrollments/{enrollmentId}/force-cancel` | 611 | `EnrollmentController.forceCancel:133` | `enrollment:cancel` | `EnrollmentController.forceCancel:62` |  |
| ⑳ | GET | `/classes/export` | 612 | `ClassController.export:69` | `class:export` | `ClassController.export:60` | csv만 지원 |
| ㉑ | POST | `/classes/{classId}/lessons/import` | 613 | `LessonController.importFile:97` | `lesson:import` | `ClassController.importLessons:108` | csv만 지원 |

### 4장 과정 학습

| 번호 | 메서드 | 경로(`/api/v1` 생략) | 정의서 | 새 프로젝트(Controller.메서드:줄) | 권한 | v2(Controller.메서드:줄) | 비고 |
|---|---|---|---|---|---|---|---|
| ① | GET | `/enrollments/{enrollmentId}/lesson-progresses` | 891 | `LessonProgressController.search:52` | `progress:read` | `LessonProgressController.list:32` |  |
| ② | PUT | `/enrollments/{enrollmentId}/lesson-progresses/{lessonId}` | 892 | `LessonProgressController.update:61` | `progress:update` | `LessonProgressController.save:37` |  |
| ③ | GET | `/classes/{classId}/assignments` | 893 | `AssignmentController.search:53` | `assignment:read` | `AssignmentController.list:34` |  |
| ④ | POST | `/assignments/{assignmentId}/submissions` | 894 | `SubmissionController.submit:91` | `submission:create` | `SubmissionController.submit:42` |  |
| ⑤ | GET | `/assignments/{assignmentId}/submissions/{submissionId}` | 895 | `SubmissionController.get:81` | `submission:read` | `SubmissionController.get:58` |  |
| ⑥ | PUT | `/assignments/{assignmentId}/submissions/{submissionId}` | 896 | `SubmissionController.resubmit:102` | `submission:update` | `SubmissionController.resubmit:63` |  |
| ⑦ | GET | `/assignments/{assignmentId}/submissions/{submissionId}/submission-histories` | 897 | `SubmissionController.searchHistories:111` | `submission:read` | `SubmissionController.histories:69` |  |
| ⑧ | GET | `/classes/{classId}/exams` | 898 | `ExamController.search:58` | `exam:read` | `ExamController.list:38` |  |
| ⑨ | POST | `/exams/{examId}/exam-attempts` | 899 | `ExamAttemptController.start:66` | `exam_attempt:create` | `ExamAttemptController.start:43` |  |
| ⑩ | GET | `/exam-attempts/{examAttemptId}` | 900 | `ExamAttemptController.get:75` | `exam_attempt:read` | `ExamAttemptController.attempt:69` |  |
| ⑪ | PUT | `/exam-attempts/{examAttemptId}/exam-answers/{examQuestionId}` | 901 | `ExamAttemptController.saveAnswer:84` | `exam_attempt:update` | `ExamAttemptController.saveAnswer:74` |  |
| ⑫ | POST | `/exam-attempts/{examAttemptId}/submit` | 902 | `ExamAttemptController.submit:96` | `exam_attempt:submit` | `ExamAttemptController.submit:81` |  |
| ⑬ | GET | `/exam-attempts/{examAttemptId}/result` | 903 | `ExamAttemptController.getResult:105` | `exam_attempt:read` | `ExamAttemptController.result:86` |  |
| ⑭ | GET | `/classes/{classId}/surveys` | 904 | `SurveyController.search:54` | `survey:read` | `SurveyController.list:41` |  |
| ⑮ | GET | `/surveys/{surveyId}/survey-questions` | 905 | `SurveyController.searchQuestions:61` | `survey:read` | `SurveyController.questions:63` |  |
| ⑯ | POST | `/surveys/{surveyId}/survey-responses` | 906 | `SurveyResponseController.create:55` | `survey_response:create` | `SurveyController.respond:68` |  |

### 5장 과정 운영 및 평가

| 번호 | 메서드 | 경로(`/api/v1` 생략) | 정의서 | 새 프로젝트(Controller.메서드:줄) | 권한 | v2(Controller.메서드:줄) | 비고 |
|---|---|---|---|---|---|---|---|
| ① | POST | `/classes/{classId}/assignments` | 1126 | `AssignmentController.create:62` | `assignment:create` | `AssignmentController.create:39` |  |
| ② | PUT | `/assignments/{assignmentId}` | 1127 | `AssignmentController.update:73` | `assignment:update` | `AssignmentController.update:46` |  |
| ③ | DELETE | `/assignments/{assignmentId}` | 1128 | `AssignmentController.delete:83` | `assignment:delete` | `AssignmentController.delete:52` |  |
| ④ | POST | `/classes/{classId}/exams` | 1129 | `ExamController.create:65` | `exam:create` | `ExamController.create:43` |  |
| ⑤ | PUT | `/exams/{examId}` | 1130 | `ExamController.update:76` | `exam:update` | `ExamController.update:49` |  |
| ⑥ | DELETE | `/exams/{examId}` | 1131 | `ExamController.delete:86` | `exam:delete` | `ExamController.delete:54` |  |
| ⑦ | POST | `/exams/{examId}/exam-questions` | 1132 | `ExamController.createQuestion:103` | `exam:update` | `ExamController.createQuestion:65` |  |
| ⑧ | PUT | `/exams/{examId}/exam-questions/{examQuestionId}` | 1133 | `ExamController.updateQuestion:114` | `exam:update` | `ExamController.updateQuestion:72` |  |
| ⑨ | DELETE | `/exams/{examId}/exam-questions/{examQuestionId}` | 1134 | `ExamController.deleteQuestion:125` | `exam:update` | `ExamController.deleteQuestion:78` |  |
| ⑩ | GET | `/exams/{examId}/exam-attempts` | 1135 | `ExamAttemptController.search:112` | `exam_attempt:read` | `ExamAttemptController.attempts:49` |  |
| ⑪ | GET | `/exams/{examId}/exam-questions` | 1136 | `ExamController.searchQuestions:94` | `exam:read` | `ExamController.questions:60` |  |
| ⑫ | POST | `/classes/{classId}/surveys` | 1137 | `SurveyController.create:71` | `survey:create` | `SurveyController.create:46` |  |
| ⑬ | PUT | `/surveys/{surveyId}` | 1138 | `SurveyController.update:82` | `survey:update` | `SurveyController.update:52` |  |
| ⑭ | DELETE | `/surveys/{surveyId}` | 1139 | `SurveyController.delete:92` | `survey:delete` | `SurveyController.delete:57` |  |
| ⑮ | GET | `/surveys/{surveyId}/survey-responses/summary` | 1140 | `SurveyResponseController.getSummary:64` | `survey_response:read` | `SurveyController.summary:75` |  |
| ⑯ | GET | `/assignments/{assignmentId}/submissions` | 1141 | `SubmissionController.search:63` | `submission:read` | `SubmissionController.list:48` |  |
| ⑰ | POST | `/assignments/{assignmentId}/submissions/{submissionId}/grade` | 1142 | `SubmissionController.grade:123` | `submission:grade` | `SubmissionController.grade:75` |  |
| ⑱ | GET | `/exams/{examId}/exam-answers` | 1143 | `ExamAttemptController.searchAnswers:130` | `exam_answer:read` | `ExamAttemptController.essayAnswers:59` |  |
| ⑲ | POST | `/exam-answers/{examAnswerId}/grade` | 1144 | `ExamAttemptController.gradeAnswer:150` | `exam_answer:grade` | `ExamAttemptController.grade:91` |  |
| ⑳ | GET | `/published-notices` | 1145 | `PublishedNoticeController.search:37` | `notice:read` | `NoticeController.listPublished:38` |  |
| ㉑ | GET | `/published-notices/{noticeId}` | 1146 | `PublishedNoticeController.get:44` | `notice:read` | `NoticeController.getPublished:43` |  |
| ㉒ | POST | `/notices/{noticeId}/notice-reads` | 1147 | `NoticeController.markRead:126` | `notice_read:create` | `NoticeController.markRead:48` |  |
| ㉓ | GET | `/notices` | 1148 | `NoticeController.search:56` | `notice:read` | `NoticeController.list:54` |  |
| ㉔ | GET | `/notices/{noticeId}` | 1149 | `NoticeController.get:63` | `notice:read` | `NoticeController.get:59` |  |
| ㉕ | POST | `/notices` | 1150 | `NoticeController.create:70` | `notice:create` | `NoticeController.create:64` |  |
| ㉖ | PUT | `/notices/{noticeId}` | 1151 | `NoticeController.update:80` | `notice:update` | `NoticeController.update:70` |  |
| ㉗ | POST | `/notices/{noticeId}/publish` | 1152 | `NoticeController.publish:100` | `notice:publish` | `NoticeController.publish:75` |  |
| ㉘ | POST | `/notices/{noticeId}/archive` | 1153 | `NoticeController.archive:110` | `notice:archive` | `NoticeController.archive:81` |  |
| ㉙ | GET | `/notices/{noticeId}/notice-histories` | 1154 | `NoticeController.searchHistories:118` | `notice:read` | `NoticeController.histories:87` |  |
| ㉚ | GET | `/classes/{classId}/enrollments/export` | 1155 | `EnrollmentController.exportByClass:94` | `enrollment:export` | `ClassController.exportEnrollments:136` | csv만 지원 |
| ㉛ | GET | `/classes/{classId}/lesson-progresses/export` | 1156 | `LessonProgressController.exportByClass:72` | `progress:export` | `LessonProgressController.export:43` | csv만 지원 |
| ㉜ | GET | `/assignments/{assignmentId}/submissions/export` | 1157 | `SubmissionController.export:73` | `submission:export` | `SubmissionController.export:53` | csv만 지원 |
| ㉝ | GET | `/exams/{examId}/exam-attempts/export` | 1158 | `ExamAttemptController.export:122` | `exam_attempt:export` | `ExamAttemptController.exportAttempts:54` | csv만 지원 |
| ㉞ | GET | `/exams/{examId}/exam-answers/export` | 1159 | `ExamAttemptController.exportAnswers:140` | `exam_answer:export` | `ExamAttemptController.exportAnswers:64` | csv만 지원 |
| ㉟ | GET | `/surveys/{surveyId}/survey-responses/summary/export` | 1160 | `SurveyResponseController.exportSummary:73` | `survey_response:export` | `SurveyController.export:80` | csv만 지원 |
| ㊱ | DELETE | `/notices/{noticeId}` | 1161 | `NoticeController.delete:90` | `notice:delete` | 없음 | v2에 없음 |

### 6장 시스템 관리

| 번호 | 메서드 | 경로(`/api/v1` 생략) | 정의서 | 새 프로젝트(Controller.메서드:줄) | 권한 | v2(Controller.메서드:줄) | 비고 |
|---|---|---|---|---|---|---|---|
| ① | GET | `/auth/context` | 1612 | `AuthController.getContext:41` | `@PublicApi` | `AuthController.context:30` |  |
| ② | GET | `/users` | 1613 | `UserController.search:65` | `user:read` | `UserController.search:46` |  |
| ③ | POST | `/users` | 1614 | `UserController.create:74` | `user:create` | `UserController.create:51` |  |
| ④ | PUT | `/users/{userId}` | 1615 | `UserController.update:84` | `user:update` | `UserController.update:57` |  |
| ⑤ | GET | `/permissions` | 1616 | `PermissionController.searchPermissions:30` | `role:read` | `RoleController.permissions:37` |  |
| ⑥ | GET | `/roles` | 1617 | `RoleController.search:55` | `role:read` | `RoleController.search:42` |  |
| ⑦ | GET | `/roles/{roleId}` | 1618 | `RoleController.get:62` | `role:read` | `RoleController.get:47` |  |
| ⑧ | POST | `/roles` | 1619 | `RoleController.create:71` | `role:create` | `RoleController.create:52` |  |
| ⑨ | PUT | `/roles/{roleId}` | 1620 | `RoleController.update:81` | `role:update` | `RoleController.update:58` |  |
| ⑩ | DELETE | `/roles/{roleId}` | 1621 | `RoleController.delete:91` | `role:delete` | `RoleController.delete:63` |  |
| ⑪ | GET | `/users/{userId}/user-roles` | 1622 | `UserController.searchRoles:110` | `user_role:read` | `UserController.userRoles:72` |  |
| ⑫ | PUT | `/users/{userId}/user-roles` | 1623 | `UserController.replaceRoles:119` | `user_role:update` | `UserController.replaceUserRoles:77` |  |
| ⑬ | DELETE | `/users/{userId}/user-roles/{roleId}` | 1624 | `UserController.revokeRole:129` | `user_role:delete` | `UserController.revokeUserRole:83` |  |
| ⑭ | GET | `/users/export` | 1625 | `UserController.export:94` | `user:export` | `UserController.export:62` | csv만 지원 |
| ⑮ | POST | `/users/import` | 1626 | `UserController.importFile:103` | `user:import` | `UserController.importUsers:67` | csv만 지원 |
| ⑯ | GET | `/user-roles/export` | 1627 | `UserRoleController.exportRoles:40` | `user_role:export` | `UserController.exportUserRoles:89` | csv만 지원, 변경 이력 제외 |

### 정의서에 없는 것

| 메서드 | 경로(`/api/v1` 생략) | 새 프로젝트 | v2 |
|---|---|---|---|
| POST | `/auth/login` | `AuthController.login:34` | `AuthController.login:25` |

## 4. 시스템 처리(정의서 7장)

### 7.1 수료 판정(정의서 1763~1765줄): 호출하는 자리는 있고 판정은 없다

completion 모듈은 새 프로젝트(커밋 `83f2591`)에 없다. 작업 폴더에는 작성 중인 파일이 있다(보고서를 쓴 시점의 확인): `wt/completion/src/main/java/com/example/lms/completion/event/LearningActivityEventListener.java`, `wt/completion/src/main/java/com/example/lms/completion/service/CompletionService.java`.

판정을 요청하는 자리(`LearningActivityEvent` 발행)는 모두 있다.

| 정의서가 정한 시점 | 발행하는 곳 | 비고 |
|---|---|---|
| 진도 저장 | `classes/service/LessonProgressService.java:146` | 차시가 새로 완료된 때만 발행한다. 4장 ②의 처리 4(938줄)와 같다 |
| 과제 제출 | `learning/service/SubmissionService.java:196` | |
| 과제 재제출 | `learning/service/SubmissionService.java:254` | 4장 ⑥의 처리 4(997줄) |
| 과제 채점, 반려 | `learning/service/SubmissionService.java:397` | |
| 시험 제출(자동 제출 포함) | `learning/service/ExamAttemptService.java:315` | 점수가 확정된 때만 발행한다. 서술형이 남아 있으면 발행하지 않는다. 4장 ⑫의 처리 2(1065줄), 7.3과 같다 |
| 서술형 채점 | `learning/service/ExamAttemptService.java:579` | 응시가 확정되지 않아도 발행한다 |
| 설문 응답 | `survey/service/SurveyResponseService.java:122` | 필수 설문일 때만 발행한다. 4장 ⑯의 처리 3(1117줄)과 같다 |

판정이 물을 조건과 수료로 변경하는 메서드도 모두 `@RequireSystem`으로 있다. 지금 이 메서드를 부르는 코드는 없다.

| 조건 | 메서드 |
|---|---|
| 진도 | `classes/service/EnrollmentService.java:436` `isProgressSatisfied` |
| 필수 과제 | `learning/service/AssignmentService.java:255` `isRequiredAllSubmitted` |
| 필수 시험 | `learning/service/ExamService.java:392` `isRequiredAllPassed` |
| 필수 설문 | `survey/service/SurveyService.java:267` `isRequiredAllSubmitted` |
| 수료로 변경 | `classes/service/EnrollmentService.java:450` `complete` |

새 프로젝트에 없는 것(작업 폴더에서 작성 중): 이벤트를 받는 리스너(`completion.event.LearningActivityEventListener`), `CompletionService.judge`(PORTING-GUIDE 4.3, 4.4).

### 7.2 ~ 7.4

| 처리 | 구현 | 근거 |
|---|---|---|
| 7.2 수강 만료 | 있다 | 매일 실행하는 배치 `classes/job/EnrollmentExpiryJob.java:24-27`(SYSTEM 주체, 주기는 `application.yml:53`) → `EnrollmentService.expire`(`classes/service/EnrollmentService.java:468`) → `mapper/classes/EnrollmentMapper.xml:76-81`(`ENROLLED`이고 `END_DATE < today`이면 `EXPIRED`) |
| 7.3 시험 만료 자동 제출 | 있다 | 60초 간격의 배치 `learning/job/ExamExpiryJob.java:28-31`(SYSTEM 주체) → `ExamAttemptService.searchExpired`, `submitExpired`(`learning/service/ExamAttemptService.java:279, 287`) → 대상 조회 `mapper/learning/ExamAttemptMapper.xml:141-146` |
| 7.3 자동 채점과 확정 | 있다 | `submitAndGrade`, `gradeAnswers`, `confirmScore`(`ExamAttemptService.java:305-365`). 채점하지 않은 서술형이 있으면 `SUBMITTED`, 없으면 `GRADED`와 합격 여부를 저장한다. 종료 시각의 계산은 `learning/service/ExamScoreCalculator.java:20-22` |
| 7.4 차수 잠금 | 있다 | 신청 81줄, 취소 236줄, 반려 299줄, 강제 취소 333줄(`classes/service/EnrollmentService.java`)이 `mapper/classes/ClassMapper.xml:97-101`의 `FOR UPDATE`를 쓴다. 클래스에 `@Transactional`이 있다(57줄) |
| 7.4 신청 때의 정원과 순번 | 있다 | `EnrollmentService.insert`(정원에 여유가 있으면 점유 인원 +1, 아니면 `WAITING`과 순번) |
| 7.4 대기자 승급 | 있다 | `EnrollmentService.releaseSeat`(취소, 반려, 강제 취소가 부른다)와 `EnrollmentMapper.xml:69-74`(순번 당기기). 한 명이 나가고 한 명이 승급하면 점유 인원을 -1, +1 하지 않고 그대로 둔다. 결과는 정의서와 같다 |

배치를 실행하는 `@EnableScheduling`은 `LmsApplication.java:8`에 있다.

## 5. 권한 코드(정의서 6.3)

| 항목 | 결과 |
|---|---|
| 6.3의 권한 코드 | 89개 |
| 권한 상수(`*Permissions` 18개 클래스) | 89개, 6.3과 모두 같다 |
| `@RequirePermission`의 사용 | 131곳, 서로 다른 코드 89개 |
| 6.3에 있는데 어떤 Service 메서드에도 쓰이지 않는 코드 | 없다 |
| 코드에서 쓰는데 6.3에 없는 권한 코드 | 없다 |
| 상수 대신 문자열을 직접 적은 `@RequirePermission` | 없다 |
| 권한 선언(`@RequirePermission`, `@PublicApi`, `@RequireSystem`)이 없는 Service의 공개 메서드 | 없다 |

권한별로 쓰는 곳이다. API가 아니라 다른 모듈의 Service나 이벤트 리스너만 부르는 메서드도 들어 있다.

| 권한 코드 | 상수 | Service 메서드 |
|---|---|---|
| `dev_project:read` | `DevProjectPermissions.READ` | `CourseDevProjectService.search`, `CourseDevProjectService.get` |
| `dev_project:create` | `DevProjectPermissions.CREATE` | `CourseDevProjectService.create` |
| `dev_project:update` | `DevProjectPermissions.UPDATE` | `CourseDevProjectService.update` |
| `dev_project:delete` | `DevProjectPermissions.DELETE` | `CourseDevProjectService.delete` |
| `dev_project:submit` | `DevProjectPermissions.SUBMIT` | `CourseDevProjectService.submit` |
| `dev_project:approve` | `DevProjectPermissions.APPROVE` | `CourseDevProjectService.approve` |
| `dev_project:reject` | `DevProjectPermissions.REJECT` | `CourseDevProjectService.reject` |
| `dev_project:assign` | `DevProjectPermissions.ASSIGN` | `CourseDevProjectService.assign` |
| `dev_curriculum:read` | `DevCurriculumPermissions.READ` | `DevCurriculumService.get` |
| `dev_curriculum:create` | `DevCurriculumPermissions.CREATE` | `DevCurriculumService.createLesson`, `DevCurriculumService.createAssignment`, `DevCurriculumService.createExam`, `DevCurriculumService.createExamQuestion`, `DevCurriculumService.createSurvey` |
| `dev_curriculum:update` | `DevCurriculumPermissions.UPDATE` | `DevCurriculumService.updateLesson`, `DevCurriculumService.updateAssignment`, `DevCurriculumService.updateExam`, `DevCurriculumService.updateExamQuestion`, `DevCurriculumService.updateSurvey` |
| `dev_curriculum:delete` | `DevCurriculumPermissions.DELETE` | `DevCurriculumService.deleteLesson`, `DevCurriculumService.deleteAssignment`, `DevCurriculumService.deleteExam`, `DevCurriculumService.deleteExamQuestion`, `DevCurriculumService.deleteSurvey` |
| `dev_curriculum:export` | `DevCurriculumPermissions.EXPORT` | `DevCurriculumService.export` |
| `dev_curriculum:import` | `DevCurriculumPermissions.IMPORT` | `DevCurriculumService.importLessons`, `DevCurriculumService.importExamQuestions` |
| `course:read` | `CoursePermissions.READ` | `CourseService.search`, `CourseService.get`, `CourseService.isCodeUsed`, `CourseService.isPublished` |
| `course:update` | `CoursePermissions.UPDATE` | `CourseService.update` |
| `course:export` | `CoursePermissions.EXPORT` | `CourseService.export` |
| `course:publish` | `CoursePermissions.PUBLISH` | `CourseService.publish`, `CourseDevProjectService.publishCourse` |
| `course:deprecate` | `CoursePermissions.DEPRECATE` | `CourseService.deprecate` |
| `class:read` | `ClassPermissions.READ` | `ClassService.search`, `ClassService.get`, `ClassService.isOperator`, `ClassService.isInstructor`, `ClassService.isStaff` |
| `class:create` | `ClassPermissions.CREATE` | `ClassService.create`, `AssignmentService.copyFromCourse`, `ExamService.copyFromCourse`, `SurveyService.copyFromCourse` |
| `class:update` | `ClassPermissions.UPDATE` | `ClassService.update` |
| `class:export` | `ClassPermissions.EXPORT` | `ClassService.export` |
| `class:assign` | `ClassPermissions.ASSIGN` | `ClassService.assign` |
| `class:open` | `ClassPermissions.OPEN` | `ClassService.open` |
| `class:close` | `ClassPermissions.CLOSE` | `ClassService.close` |
| `lesson:read` | `LessonPermissions.READ` | `LessonService.search` |
| `lesson:create` | `LessonPermissions.CREATE` | `LessonService.create` |
| `lesson:update` | `LessonPermissions.UPDATE` | `LessonService.update` |
| `lesson:delete` | `LessonPermissions.DELETE` | `LessonService.delete` |
| `lesson:import` | `LessonPermissions.IMPORT` | `LessonService.importFile` |
| `enrollment:read` | `EnrollmentPermissions.READ` | `EnrollmentService.search`, `EnrollmentService.get`, `EnrollmentService.searchByClass` |
| `enrollment:create` | `EnrollmentPermissions.CREATE` | `EnrollmentService.apply` |
| `enrollment:delete` | `EnrollmentPermissions.DELETE` | `EnrollmentService.cancel` |
| `enrollment:export` | `EnrollmentPermissions.EXPORT` | `EnrollmentService.exportByClass` |
| `enrollment:approve` | `EnrollmentPermissions.APPROVE` | `EnrollmentService.approve` |
| `enrollment:reject` | `EnrollmentPermissions.REJECT` | `EnrollmentService.reject` |
| `enrollment:cancel` | `EnrollmentPermissions.CANCEL` | `EnrollmentService.forceCancel` |
| `progress:read` | `LessonProgressPermissions.READ` | `LessonProgressService.search` |
| `progress:update` | `LessonProgressPermissions.UPDATE` | `LessonProgressService.update` |
| `progress:export` | `LessonProgressPermissions.EXPORT` | `LessonProgressService.exportByClass` |
| `assignment:read` | `AssignmentPermissions.READ` | `AssignmentService.search` |
| `assignment:create` | `AssignmentPermissions.CREATE` | `AssignmentService.create` |
| `assignment:update` | `AssignmentPermissions.UPDATE` | `AssignmentService.update` |
| `assignment:delete` | `AssignmentPermissions.DELETE` | `AssignmentService.delete` |
| `submission:read` | `SubmissionPermissions.READ` | `SubmissionService.search`, `SubmissionService.get`, `SubmissionService.searchHistories` |
| `submission:create` | `SubmissionPermissions.CREATE` | `SubmissionService.submit` |
| `submission:update` | `SubmissionPermissions.UPDATE` | `SubmissionService.resubmit` |
| `submission:export` | `SubmissionPermissions.EXPORT` | `SubmissionService.export` |
| `submission:grade` | `SubmissionPermissions.GRADE` | `SubmissionService.grade` |
| `exam:read` | `ExamPermissions.READ` | `ExamService.search`, `ExamService.searchQuestions` |
| `exam:create` | `ExamPermissions.CREATE` | `ExamService.create` |
| `exam:update` | `ExamPermissions.UPDATE` | `ExamService.update`, `ExamService.createQuestion`, `ExamService.updateQuestion`, `ExamService.deleteQuestion` |
| `exam:delete` | `ExamPermissions.DELETE` | `ExamService.delete` |
| `exam_attempt:read` | `ExamAttemptPermissions.READ` | `ExamAttemptService.get`, `ExamAttemptService.getResult`, `ExamAttemptService.search` |
| `exam_attempt:create` | `ExamAttemptPermissions.CREATE` | `ExamAttemptService.start` |
| `exam_attempt:update` | `ExamAttemptPermissions.UPDATE` | `ExamAttemptService.saveAnswer` |
| `exam_attempt:export` | `ExamAttemptPermissions.EXPORT` | `ExamAttemptService.export` |
| `exam_attempt:submit` | `ExamAttemptPermissions.SUBMIT` | `ExamAttemptService.submit` |
| `exam_answer:read` | `ExamAnswerPermissions.READ` | `ExamAttemptService.searchAnswers` |
| `exam_answer:export` | `ExamAnswerPermissions.EXPORT` | `ExamAttemptService.exportAnswers` |
| `exam_answer:grade` | `ExamAnswerPermissions.GRADE` | `ExamAttemptService.gradeAnswer` |
| `survey:read` | `SurveyPermissions.READ` | `SurveyService.search`, `SurveyService.searchQuestions` |
| `survey:create` | `SurveyPermissions.CREATE` | `SurveyService.create` |
| `survey:update` | `SurveyPermissions.UPDATE` | `SurveyService.update` |
| `survey:delete` | `SurveyPermissions.DELETE` | `SurveyService.delete` |
| `survey_response:read` | `SurveyResponsePermissions.READ` | `SurveyResponseService.getSummary` |
| `survey_response:create` | `SurveyResponsePermissions.CREATE` | `SurveyResponseService.create` |
| `survey_response:export` | `SurveyResponsePermissions.EXPORT` | `SurveyResponseService.exportSummary` |
| `notice:read` | `NoticePermissions.READ` | `NoticeService.search`, `NoticeService.get`, `NoticeService.searchHistories`, `PublishedNoticeService.get`, `PublishedNoticeService.search` |
| `notice:create` | `NoticePermissions.CREATE` | `NoticeService.create` |
| `notice:update` | `NoticePermissions.UPDATE` | `NoticeService.update` |
| `notice:delete` | `NoticePermissions.DELETE` | `NoticeService.delete` |
| `notice:publish` | `NoticePermissions.PUBLISH` | `NoticeService.publish` |
| `notice:archive` | `NoticePermissions.ARCHIVE` | `NoticeService.archive` |
| `notice_read:create` | `NoticePermissions.MARK_READ` | `PublishedNoticeService.markRead` |
| `user:read` | `UserPermissions.READ` | `UserService.search` |
| `user:create` | `UserPermissions.CREATE` | `UserService.create` |
| `user:update` | `UserPermissions.UPDATE` | `UserService.update` |
| `user:export` | `UserPermissions.EXPORT` | `UserService.export` |
| `user:import` | `UserPermissions.IMPORT` | `UserService.importFile` |
| `role:read` | `RolePermissions.READ` | `RoleService.search`, `RoleService.get`, `RoleService.searchPermissions` |
| `role:create` | `RolePermissions.CREATE` | `RoleService.create` |
| `role:update` | `RolePermissions.UPDATE` | `RoleService.update` |
| `role:delete` | `RolePermissions.DELETE` | `RoleService.delete` |
| `user_role:read` | `UserRolePermissions.READ` | `UserService.searchRoles` |
| `user_role:update` | `UserRolePermissions.UPDATE` | `UserService.replaceRoles` |
| `user_role:delete` | `UserRolePermissions.DELETE` | `UserService.revokeRole` |
| `user_role:export` | `UserRolePermissions.EXPORT` | `UserService.exportRoles` |

## 6. 확인하지 못한 것

- 요청과 응답의 필드, 오류 코드, 업무 규칙이 정의서와 같은지는 이 대조의 범위가 아니어서 확인하지 않았다.
- 서버나 테스트를 실행하지 않았다. 성공 코드는 애너테이션으로만 비교했다.
- 수료 판정은 작성 중이므로 네 조건을 실제로 묶어 판정하는지는 확인하지 못했다.
