# 2차 이식(development, classes) 뒤의 상태

3차 이후의 작업자가 W1-NOTES.md 다음에 읽는다.

## 현재 main의 상태

- identity, course, development, classes의 main 코드가 main에 있다. 전체 테스트는 647개이고 모두 통과한다(classes의 새 테스트는 다른 작업자가 작성하는 중이라 아직 main에 없다).
- 정한 것의 기록: `decisions-development.md`, `decisions-classes.md`. classes가 정한 것(수강의 상태, 잠금, 이벤트를 발행하는 자리)은 learning, survey, completion이 그대로 따른다.

## classes 모듈이 제공하는 것(실제 코드)

classes/service/ClassService.java
  88: @RequirePermission(ClassPermissions.READ)
  90: public PageResponse<ClassResponse> search(@Valid ClassSearchRequest request) {
  122: @RequirePermission(ClassPermissions.EXPORT)
  124: public ExportFile export(@Valid ClassExportRequest request) {
  160: @RequirePermission(ClassPermissions.READ)
  162: public ClassResponse get(@NotNull UUID classId) {
  177: @RequirePermission(ClassPermissions.CREATE)
  178: public ClassResponse create(@Valid ClassCreateRequest request) {
  246: @RequirePermission(ClassPermissions.UPDATE)
  247: public ClassResponse update(@NotNull UUID classId, @Valid ClassUpdateRequest request) {
  320: @RequirePermission(ClassPermissions.OPEN)
  321: public ClassStatusResponse open(@NotNull UUID classId) {
  352: @RequirePermission(ClassPermissions.CLOSE)
  353: public ClassStatusResponse close(@NotNull UUID classId) {
  391: @RequirePermission(ClassPermissions.ASSIGN)
  392: public ClassAssigneesResponse assign(@NotNull UUID classId, @Valid ClassAssignRequest request) {
  471: @RequirePermission(ClassPermissions.READ)
  473: public boolean isOperator(@NotNull UUID classId, @NotNull UUID userId) {
  478: @RequirePermission(ClassPermissions.READ)
  480: public boolean isInstructor(@NotNull UUID classId, @NotNull UUID userId) {
  485: @RequirePermission(ClassPermissions.READ)
  487: public boolean isStaff(@NotNull UUID classId, @NotNull UUID userId) {

classes/service/EnrollmentService.java
  73: @RequirePermission(EnrollmentPermissions.CREATE)
  74: public EnrollmentApplyResponse apply(@NotNull UUID classId) {
  122: @RequirePermission(EnrollmentPermissions.READ)
  124: public PageResponse<EnrollmentResponse> search(@Valid EnrollmentSearchRequest request) {
  145: @RequirePermission(EnrollmentPermissions.READ)
  147: public EnrollmentResponse get(@NotNull UUID enrollmentId) {
  158: @RequirePermission(EnrollmentPermissions.READ)
  160: public PageResponse<EnrollmentResponse> searchByClass(@NotNull UUID classId,
  189: @RequirePermission(EnrollmentPermissions.EXPORT)
  191: public ExportFile exportByClass(@NotNull UUID classId, @Valid ClassEnrollmentExportRequest request) {
  227: @RequirePermission(EnrollmentPermissions.DELETE)
  228: public void cancel(@NotNull UUID enrollmentId) {
  257: @RequirePermission(EnrollmentPermissions.APPROVE)
  258: public EnrollmentStatusResponse approve(@NotNull UUID enrollmentId) {
  290: @RequirePermission(EnrollmentPermissions.REJECT)
  291: public EnrollmentStatusResponse reject(@NotNull UUID enrollmentId, @Valid EnrollmentRejectRequest request) {
  323: @RequirePermission(EnrollmentPermissions.CANCEL)
  324: public EnrollmentStatusResponse forceCancel(@NotNull UUID enrollmentId,
  408: @PublicApi
  410: public boolean isEnrolled(@NotNull UUID classId, @NotNull UUID userId) {
  415: @PublicApi
  417: public boolean isOwnEnrolled(@NotNull UUID enrollmentId, @NotNull UUID userId, @NotNull UUID classId) {
  424: @PublicApi
  426: public boolean isOwner(@NotNull UUID enrollmentId, @NotNull UUID userId) {
  434: @RequireSystem
  436: public boolean isProgressSatisfied(@NotNull UUID enrollmentId) {
  449: @RequireSystem
  450: public void complete(@NotNull UUID enrollmentId) {
  467: @RequireSystem
  468: public int expire(@NotNull LocalDate today) {

classes/service/LessonService.java
  59: @RequirePermission(LessonPermissions.READ)
  61: public List<LessonResponse> search(@NotNull UUID classId) {
  79: @RequirePermission(LessonPermissions.CREATE)
  80: public LessonCreateResponse create(@NotNull UUID classId, @Valid LessonCreateRequest request) {
  116: @RequirePermission(LessonPermissions.UPDATE)
  117: public LessonResponse update(@NotNull UUID classId, @NotNull UUID lessonId, @Valid LessonUpdateRequest request) {
  155: @RequirePermission(LessonPermissions.DELETE)
  156: public void delete(@NotNull UUID classId, @NotNull UUID lessonId) {
  182: @RequirePermission(LessonPermissions.IMPORT)
  183: public ImportResult importFile(@NotNull UUID classId, @Valid LessonImportRequest request) {

classes/service/LessonProgressService.java
  65: @RequirePermission(LessonProgressPermissions.READ)
  67: public List<LessonProgressResponse> search(@NotNull UUID enrollmentId) {
  105: @RequirePermission(LessonProgressPermissions.UPDATE)
  106: public LessonProgressUpdateResponse update(@NotNull UUID enrollmentId, @NotNull UUID lessonId,
  202: @RequirePermission(LessonProgressPermissions.EXPORT)
  204: public ExportFile exportByClass(@NotNull UUID classId, @Valid LessonProgressExportRequest request) {

classes/common: ClassCreatedEvent.java ClassExceptions.java ClassPermissions.java EnrollmentErrorCode.java EnrollmentExceptions.java EnrollmentPermissions.java LearningActivityEvent.java LessonExceptions.java LessonPermissions.java LessonProgressPermissions.java 
classes/event, job: src/main/java/com/example/lms/classes/job: EnrollmentExpiryJob.java 

- 이벤트를 발행하는 곳: classes/service/ClassService.java:208:        eventPublisher.publishEvent(new ClassCreatedEvent(courseClass.getId(), course.getId()));;classes/service/LessonProgressService.java:146:        eventPublisher.publishEvent(new LearningActivityEvent(enrollmentId));;
- `EnrollmentExceptions`의 메서드: notFound(UUID enrollmentId);invalidState(UUID enrollmentId);applyPeriodClosed(UUID classId);alreadyApplied(UUID classId);notEnrolled(UUID enrollmentId);

## 주의할 것

- 차수 개설 응답의 `copied`(과제, 시험, 설문의 수)는 classes의 조회 SQL이 센다. learning과 survey는 `copyFromCourse`로 자기 테이블에 저장만 하면 된다.
- 학습 활동을 저장한 뒤에는 `LearningActivityEvent(enrollmentId)`를 발행한다(PORTING-GUIDE 4.3). 받는 쪽(completion)은 나중에 작성되므로 지금은 발행만 한다.
- 다른 작업자가 같은 시각에 다른 모듈을 작성한다. classes, course, identity, development, notice의 코드는 수정하지 않는다. 꼭 필요하면 범위 밖 수정으로 보고한다.
