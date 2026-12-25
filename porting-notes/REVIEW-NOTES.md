# 코드 리뷰 메모 (Fable, 2026-12-25 13:20~). 대상: NEW main(복제한 공지·공통·보안 + 기반 + course + identity)

경로는 NEW 기준 `src/main/java/com/example/lms/` 아래. 확인한 것만 적는다. [기준]=복제한 사용자의 코드, [이식]=새로 쓴 코드, [기반]=내가 쓴 것.

## 설계(기준 자체)
- D1 [기준] 접근 판단이 두 방식이다. `NoticeService.get`(notice/service/NoticeService.java:81)은 읽은 뒤 `accessChecker.canRead` → `classService.isOperator`. 그런데 목록(`NoticeMapper.xml:80-82`)과 게시된 공지(`PublishedNoticeMapper.xml:7-16`, 단건 `selectVisible` 포함)는 SQL이 CLASS_STAFF, ENROLLMENT를 직접 읽어 판단한다. "판단에 쓰는 값은 그 모듈의 Service에 묻는다", "담당자가 어떻게 저장되어 있는지는 그 모듈만 안다"가 목록에서는 지켜지지 않는다. 같은 규칙('OPERATOR' 담당)이 ClassMapper.xml:6과 NoticeMapper.xml:81 두 곳에 있다 → 어긋날 위험. 모듈이 늘면 모든 목록 SQL이 CLASS_STAFF/ENROLLMENT 조건을 복제한다.
- D2 [기준] 엔티티의 필드 초기값(`id = UuidV7.next()`, `createdAt = Instant.now()`: NoticeEntity.java:17,50,53, CourseEntity.java:18,45,51,54). SELECT마다 버려질 UUID와 시각을 생성하고, SELECT에서 컬럼이 빠지면 null이 아니라 그럴듯한 값(방금 시각, 새 ID)이 들어간다. 저장용 기본값과 조회 결과 객체가 한 클래스라 생기는 일.
- D3 [기준] 시계가 둘이다. 대부분 애플리케이션 시계(Instant.now()), 읽음 기록만 DB 시계(`PublishedNoticeMapper.xml:89` CURRENT_TIMESTAMP).
- D4 [기준] SELECT 컬럼 목록이 문장마다 반복된다(NoticeMapper.xml selectById/selectList, PublishedNoticeMapper selectList/selectVisible, CourseMapper.xml은 세 번: 53-66, 87-100, 123-136). resultMap과 <sql> 조각을 쓰지 않기로 한 대가.
- D5 [기준] LIKE 검색어의 %, _를 이스케이프하지 않는다(NoticeMapper.xml:85, PublishedNoticeMapper.xml:22, CourseMapper.xml:80).
- D6 [기준] `NoticeService.toResponse`는 static이 아니다(255행). CLAUDE.md는 private static이라고 한다. PublishedNoticeService는 static(99행). 주입 필드 이름도 `mapper`/`accessChecker` vs ClassService의 `classMapper`.
- D7 [기준] `NoticeService.searchHistories`가 private 메서드들 뒤(289행)에 있고 빈 줄이 불규칙. `toResponses`는 지역 변수에 담았다가 반환(273-276).
- D8 [기준] `NoticeService.update`의 3.2 `update(request, notice)`가 엔티티를 바꾼 뒤 저장 → 0행이면 예외인데 그 전에 notice 객체는 이미 변경됨(응답에는 안 쓰이므로 무해).
- D9 [기준] `PublishedNoticeService.markRead`는 READ가 아니라 MARK_READ 권한. get/search는 READ. `notice:read` 하나로 관리 조회(NoticeService.search)와 게시된 공지 조회가 묶여 있다 → 학습자도 notice:read를 가져야 하고, 그러면 /notices(관리 목록)도 권한은 통과한다. 범위는 createQueryCriteria가 operatorId로 한정(학습자는 운영 차수가 없어 빈 목록). 권한 코드가 기능을 구분하지 못한다.

## course [이식]
- C1 `CourseService.publish(@Valid CourseSourceRequest source, @Valid CoursePublishRequest request)`(204행): 요청 객체가 둘. `CourseSourceRequest`는 API 요청이 아닌데 이름이 Request이고, 중첩 목록에는 @Valid가 없어 최상위 필드만 검증된다(CourseSourceRequest.java:45-55). "다른 모듈이 불러도 검증되게"라는 규칙의 취지와 반쯤만 맞는다.
- C2 course의 SQL이 CLASS 테이블을 읽는다(CourseMapper.xml:66,100,136 CLASS_COUNT). 모듈 의존은 classes → course인데 SQL은 반대 방향. "표시용 값은 조인" 규칙이 만드는 숨은 순환.
- C3 `selectListByCodeAndStatus`(CourseMapper.xml:122)는 사용 중단 처리용인데 CLASS_COUNT까지 센다.
- C4 추출이 목록 SQL을 size=50,001로 재사용(CourseService.java:112). 5만 건을 엔티티로 메모리에 올린다. 검색 조건 3개가 SearchRequest/ExportRequest와 createQueryCriteria 두 벌에 중복.
- C5 `QuestionValidator.isChoiceNo`가 "01", "+1", " 1 "을 통과시키고 정규화하지 않는다(106-113). 저장된 정답과 답안을 문자열로 비교하면 틀린다.
- C6 선택지 수 위반의 사유 코드가 어색하다(2개 미만 = NOT_ALLOWED_VALUE, 10개 초과 = LIMIT_EXCEEDED). [기반]에서 내가 추가한 포괄 사유 코드가 원인. 클라이언트가 이유를 알 수 없다.
- C7 publish의 버전 번호는 MAX+1(동시 등록이면 유일 제약 위반 400에 맡김), `existsBySourceProjectId` 확인 후 저장도 같은 경합.
- C8 요청 DTO의 Lombok이 섞여 있다(@Getter/@Setter vs @Data @NoArgsConstructor). 공지도 같은지 확인할 것.

## identity [이식] (경로는 identity/..., 커밋 16ede6c 기준 줄 번호)
- I1 Service가 매퍼 말고도 빈을 주입받는다: `UserService`(service/UserService.java:71-74)가 `PasswordEncoder`, `ErrorMessages`. "Service가 주입받는 것은 매퍼, 다른 모듈의 Service, AccessChecker뿐. 나머지는 static"이 유지되지 않는다. 같은 규칙 때문에 `UserImportValidator`(service/UserImportValidator.java:22)는 스프링의 Validator를 못 받아 `Validation.buildDefaultValidatorFactory()`로 두 번째 검증기를 만들고, 제약 이름 → 사유 코드 변환(40-45, `CommonErrorCode.valueOf`)을 공통 코드와 따로 한 벌 더 갖는다.
- I2 `hasPermissionManager()`가 UserService:167-170과 RoleService:187-190에 글자까지 같게 두 벌. RoleService가 UserMapper를, UserService가 RoleMapper를 주입받는다. 여러 Service가 함께 쓰는 업무 규칙을 둘 자리가 기준에 없다(AccessChecker는 접근 판단 전용).
- I3 마지막 권한 관리자 보호가 "먼저 저장하고, 확인하고, 예외로 되돌린다"(UserService:148-153, 306-310, 340-346, RoleService:149-155). 문서의 순서(권한 → 검증 → 접근 → 업무 규칙 → 저장)와 다르고 트랜잭션 롤백에 기대며, 동시 요청 둘이 각각 통과할 수 있다(잠금 없음).
- I4 `toResponses`(UserService:388-398)가 변환 메서드인데 DB를 읽는다(`selectRolesByUserIds`). "ID를 모아 다시 읽지 않는다"와도 어긋난다. 1:N을 resultMap 없이 읽으려니 생긴 일. CourseService.get(132-139)과 toExamResponses(411-419)의 수작업 조립도 같은 원인. 같은 "사용자의 역할"을 목록은 2차 조회+자바 조립, 추출은 STRING_AGG(UserMapper.xml:111)로 읽는다.
- I5 security ↔ identity 순환: security/AuthContextLoader → identity.service.AuthService → security.CurrentUser, JwtService, UserContextUtil, PublicApi. (내 설계 결정. 인터페이스를 security에 두는 안을 버린 결과)
- I6 `@PublicApi`인 `UserService.isAssignable`(375), `AuthService.loadCurrentUser`(99): 명세 1.4 "별도의 내부 전용 API나 검사 면제 경로를 두지 않는다"와 어긋난다. (내 설계 결정. 6.4의 역할-권한 표로는 담당자 지정자가 user:read를 못 가져서)
- I7 `AuthService.login`(53-59): 없는 계정이면 비밀번호 대조를 건너뛴다 → 응답 시간으로 계정 존재가 드러난다. AuthExceptions의 주석은 "존재 여부가 드러나지 않게"라고 한다.
- I8 `AuthService.getContext`(70-74)는 DB를 읽지 않는데 @Transactional(readOnly=true).
- I9 오류 모양이 둘: 역할 코드 중복은 최상위 코드 `COMMON_DUPLICATE_CODE`(RoleExceptions:24-26, details 없음), 이메일 중복은 검증 오류의 사유 `COMMON_DUPLICATE_VALUE`(UserExceptions:32-34). 명세 확인 필요.
- I10 `RoleService.findPermissions`(236-239)는 권한 전체를 읽어 자바에서 거른다. `RoleService.delete`(193-211)는 delete의 반환값을 확인하지 않는다(공지는 0행이면 invalidState).
- I11 `DataSeeder`(seed/DataSeeder.java): 매퍼를 직접 써서 `UserService.insert`와 같은 저장을 한 벌 더 갖는다(118-129). `app.seed.enabled: true`가 기본 설정이라 postgres 프로파일에서도 개발용 계정 10개(관리자 포함, 공통 비밀번호)가 생긴다. 역할이 하나라도 있으면 건너뛰므로 코드에 권한을 추가해도 기존 DB에는 반영되지 않는다(코드의 카탈로그와 PERMISSION 테이블이 따로 논다).
- I12 매퍼 XML의 모양이 한 모듈 안에서 둘: RoleMapper.xml:40-51은 `<sql id="select">`로 컬럼을 공유, UserMapper.xml은 세 번 반복(36-42, 48-54, 87-93). 목록이 PASSWORD_HASH까지 읽는다(89).
- I13 `selectByEmail`은 대소문자 무시(UserMapper.xml:56), 저장은 입력 그대로(UserService:116). 유일 제약은 대소문자 구분일 것 → 확인 필요.
- I14 응답 모양: `UserResponse.userId`(공지·과정은 `id`), `searchRoles`/`searchPermissions`는 PageResponse가 아니라 List. 명세 확인 필요.
- I15 `PermissionCatalog`(common/PermissionCatalog.java:18-37)가 모든 모듈의 권한 코드를 문자열로 다시 적는다(순환을 피하려고). 모듈의 `{X}Permissions` 상수와 두 벌이며 컴파일러가 어긋남을 잡지 못한다. "권한 문자열은 모듈의 상수 클래스에 두고 직접 적지 않는다"의 예외가 됐다.
- I16 `UserImportRequest`(service/dto)가 `MultipartFile`을 갖고 Service가 그대로 받는다. `CsvUtil.read(MultipartFile)`, `FileResponseUtil`의 `ResponseEntity`까지 웹 타입이 Service와 common.file에 들어온다. "Service는 Controller가 받은 요청 객체를 그대로 받는다"의 귀결.
- I17 추출의 페이지 관용구가 모듈마다 다르다: course는 `new PageQuery<>(0, MAX_ROWS + 1, CourseSort.PUBLISHED_AT_DESC)`(CourseService:112), identity는 `PageQuery.of(0, MAX_ROWS + 1, UserSort.class, null)`(UserService:191), 역할 추출은 매퍼에 limit 숫자를 직접(UserService:354). [기반]에 공통 도우미가 없어서 생긴 차이.
- I18 `UserCreateRequest.initialPassword`의 최소 길이를 @Pattern으로 검사 → 8자 미만의 사유가 COMMON_PATTERN("허용되는 형식이 아닙니다").
- I19 Controller가 한 메서드짜리로 쪼개진다(UserRoleController, PermissionController). "Controller는 경로를 따른다"의 귀결.

## 공통·보안 [기준]과 [기반]
- G1 [기준] `GlobalExceptionHandler.java:190-194`: DataIntegrityViolationException 전부를 400 COMMON_VALIDATION_FAILED(field "body", 사유 COMMON_CONSTRAINT_VIOLATION)로 바꾼다. 서버 버그(NOT NULL 컬럼을 채우지 않음)도 클라이언트 오류가 되고 경고 로그만 남는다. 확인 후 저장하는 모든 중복 검사(이메일, 역할 코드, 과정 버전)의 경합이 여기로 떨어져, 같은 상황이 본문의 검사를 통과했는지에 따라 다른 오류 코드가 된다.
- G2 [기준] `GlobalExceptionHandler.java:196-199`: 허용하지 않는 HTTP 메서드(405)도 404로 응답한다.
- G3 [기준] 제약 이름 → 사유 코드 변환이 enum에 없으면 문자열 코드로 그대로 응답한다(140-145). 응답에 enum에 없는 코드가 나갈 수 있고 그 문장은 Hibernate의 기본 메시지(요청의 언어와 무관).
- G4 [기준] SecurityConfig.java:46 `anyRequest().permitAll()` + 기본 프로파일의 H2 콘솔, 기본 JWT 시크릿, [이식] 시드 계정. 기본 프로파일은 개발 전용이라는 전제인데 시드만 postgres 프로파일에서도 켜진다(I11).
- G5 [기반] 명세 1.3의 사유 코드 표에 없는 사유 코드 10개를 추가했다(COMMON_EMAIL, PATTERN, NOT_EMPTY, POSITIVE, DECIMAL_MIN, DECIMAL_MAX, DUPLICATE_VALUE, INVALID_REFERENCE, NOT_ALLOWED_VALUE, LIMIT_EXCEEDED). 설계 문서는 수정하지 않았다 → 명세와 코드가 어긋난 상태. NOT_ALLOWED_VALUE, LIMIT_EXCEEDED는 뜻이 넓어 클라이언트가 이유를 알 수 없다(C6).
- G6 [기반] SYSTEM 주체로 @RequirePermission 메서드를 부르면 PermissionDeniedHandler → PermissionChecker → UserContextUtil.getCurrentUser()에서 401이 된다(403이 아니라). 프로그래밍 오류가 "인증되지 않음"으로 보인다.
- G7 [기반] `@PublicApi`는 확인하는 것이 없는 표시. "모든 공개 메서드에 권한 선언"이 "셋 중 하나"로 바뀌면서 규칙 검사(ArchUnit 등)가 없으면 빠뜨려도 드러나지 않는다. 지금은 grep으로만 확인.
- G8 [기반] `CsvUtil`(common/file/CsvUtil.java)이 추출 형식 검사, 상한 검사, 파일 생성, 가져오기 모드 변환, 파일 읽기를 다 한다. 상한 초과의 필드가 "format"(51-53)인 것은 어색하다. 수식 주입 방지(작은따옴표)는 숫자 문자열 "-5"에도 붙는다(문자열로 온 음수).

## 명세와의 관계 (확인함: API 정의서 1.3, 2장 ㉖~㉚, 6.5, 6.6)
- 역할 코드 중복 = 최상위 `COMMON_DUPLICATE_CODE`, 이메일 중복 = `COMMON_VALIDATION_FAILED` → 명세가 그렇게 정했다(I9는 코드가 아니라 명세의 불일치).
- `UserResponse.userId`, `PermissionResponse[]`, `UserRoleResponse[]`(페이지 없음)도 명세대로(I14는 결함 아님).
- 명세 6.6 공통 규칙의 "모든 변경은 감사 로그", "권한 캐시 무효화"는 구현하지 않았다(PORTING-GUIDE 2절).
- 명세 6.6 ⑯ "부여 현황, 변경 이력 추출" 가운데 변경 이력은 없다(테이블 없음).
