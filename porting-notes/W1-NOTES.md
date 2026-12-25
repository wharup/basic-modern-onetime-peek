# 1차 이식(identity, course) 뒤의 상태와 주의할 것

2차 이후의 작업자가 PORTING-GUIDE 다음에 읽는다. PORTING-GUIDE와 다르면 이 파일이 최신이다.

## 현재 main의 상태

- identity(로그인, 사용자, 역할, 권한 목록, 기본 데이터)와 course(과정, 문항 유형과 검사)가 main에 있다. 전체 테스트는 436개이고 모두 통과한다.
- 정한 것의 기록: `decisions-identity.md`, `decisions-course.md`. 비슷한 것을 정할 때 먼저 읽고 같은 방식으로 한다.

## 다른 모듈이 부를 수 있는 메서드(실제 코드)

course/service/CourseService.java
  72: @RequirePermission(CoursePermissions.READ)
  74: public PageResponse<CourseResponse> search(@Valid CourseSearchRequest request) {
  95: @RequirePermission(CoursePermissions.EXPORT)
  97: public ExportFile export(@Valid CourseExportRequest request) {
  124: @RequirePermission(CoursePermissions.READ)
  126: public CourseResponse get(@NotNull UUID courseId) {
  144: @RequirePermission(CoursePermissions.UPDATE)
  145: public CourseResponse update(@NotNull UUID courseId, @Valid CourseUpdateRequest request) {
  173: @RequirePermission(CoursePermissions.DEPRECATE)
  174: public CourseResponse deprecate(@NotNull UUID courseId) {
  203: @RequirePermission(CoursePermissions.PUBLISH)
  204: public CoursePublishResponse publish(@Valid CourseSourceRequest source, @Valid CoursePublishRequest request) {
  352: @RequirePermission(CoursePermissions.READ)
  354: public boolean isCodeUsed(@NotBlank String code) {
  359: @RequirePermission(CoursePermissions.READ)
  361: public boolean isPublished(@NotNull UUID courseDevProjectId) {

identity/service/UserService.java (다른 모듈은 isAssignable만 부른다)
  373: @PublicApi
  375: public boolean isAssignable(@NotNull UUID userId, @NotNull String roleCode) {

classes/service/ClassService.java (basic-modern의 코드)
  34: @RequirePermission(ClassPermissions.READ)
  36: public boolean isOperator(@NotNull UUID classId, @NotNull UUID userId) {

- `CourseService.get`은 상세(차시, 과제, 시험과 문항, 설문과 문항)를 포함한 `CourseResponse`를 반환한다. 선택지는 `List<String>`(없으면 null)이다.
- `CourseService.publish(source, request)`의 `source`는 `course.service.dto.CourseSourceRequest`이다. 부르는 쪽(development)이 승인된 프로젝트의 구성을 옮겨 채운다.

## 주의할 것

- `UuidV7.next()`는 같은 밀리초 안에서는 생성한 순서와 ID의 순서가 다를 수 있다. 테스트에서 "나중에 저장한 것이 먼저 조회된다"를 ID의 순서에 기대어 확인하지 않는다. 정렬을 확인할 때는 정렬 기준 컬럼의 값을 서로 다르게 준다(1차에서 이 문제로 테스트 하나가 병합 뒤에 실패했다).
- `JsonUtil.toList(null)`은 빈 목록을 반환한다. null과 빈 목록을 구분해야 하면 먼저 null을 확인한다.
- `QuestionValidator`는 선택지 번호 `01`, `+1`도 통과시킨다. 정답과 답안은 문자열이 아니라 숫자로 비교한다.
- 전체 컨텍스트를 띄우는 테스트에서는 기본 데이터(권한 89개, 역할 9개, 개발용 계정 10개)가 저장된다. 건수를 확인하는 E2E는 이 행들을 고려한다. H2 DB 이름은 테스트 클래스마다 다르게 준다.
- 추출은 목록 SQL을 `PageQuery.of(0, ExportFile.MAX_ROWS + 1, {Sort}.class, null)`로 조회해 `CsvUtil.toExportFile`에 넘긴다(identity의 `UserService.export`와 같은 모양으로 통일한다).
- `application.yml`을 통째로 출력하지 않는다. 필요한 키만 grep하고, password와 secret이 들어간 줄은 출력하지 않는다(1차에서 한 작업자가 설정을 확인하다가 비밀값을 자기 출력에 표시했다).
- 다른 작업자가 같은 시각에 다른 모듈을 작성한다. `CommonErrorCode`, `messages/common*.properties`, `application.yml`처럼 함께 쓰는 파일은 꼭 필요할 때만, 파일의 끝이 아니라 관련된 항목 옆에 한 줄씩 추가하고 범위 밖 수정으로 보고한다.
