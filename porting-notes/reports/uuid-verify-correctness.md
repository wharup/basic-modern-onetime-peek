# UuidV7 반박 검증 기록

대상: `lms-api-basic/src/main/java/com/example/lms/common/util/UuidV7.java` (작업 트리, 1,658바이트, sha256 `24f0da56...1c2d36`)
환경: Windows 11, JDK 25.0.4(Microsoft), SecureRandom 알고리즘 DRBG, H2 2.5.252. 측정하는 동안 메인 세션이 같은 PC에서 gradle 테스트를 실행하고 있었으므로 절대값은 흔들린다. 구현끼리의 비교는 한 프로세스에서 번갈아 측정했다.

결론: 정확성(비트 구성, 단조 증가, 동시성, H2 정렬)에서 틀린 곳을 찾지 못했다. 찾은 것은 성능과 테스트 범위, 문서에 관한 minor 4건이다.

## 1. 비트 구성

| 확인 | 결과 |
|---|---|
| `msb = (millis << 16) \| 0x7000 \| sequence` | 시각 48비트, 버전 니블 7, 순번 12비트. 첫 값 `01a2ac73-7e26-7172-a5ef-...`의 14번째 문자 7, 19번째 문자 a |
| `lsb = (nextLong & 0x3FFF...) \| 0x8000...` | 변형 2비트(10), 무작위 62비트. `UUID.variant()==2` |
| 순번의 범위 | 값이 나오는 곳은 `nextInt(0x800)`(0~2047), `lastSequence + 1`(조건 `< 0x0FFF`이라 최대 4095), `0` 셋뿐이다. 버전 비트를 넘는 경로는 없다 |
| 실제 클래스에서 순번 최대 | 리플렉션으로 상태를 (t, 0xFFE)로 두고 세 번 호출: `...-7fff-...` → `(t+1)-7000-...` → `(t+1)-7001-...`. 모두 버전 7 |
| 새 밀리초의 시작 순번 | 상태를 과거로 되돌려 200,000회 강제: 최소 0, 최대 2047 |
| 48비트 경계(참고) | 시각이 2^47(서기 6429년쯤) 이상이면 msb가 음수가 되어 `UUID.compareTo`(부호 있는 비교)의 순서가 깨지고, 2^48 이상이면 시각이 잘린다. 현실의 문제는 아니다 |

## 2. 단조 증가 (시각을 주입한 모델)

모델은 실제 소스에서 `System.currentTimeMillis()`를 주입 가능한 시계로, `SecureRandom`을 주입 가능한 난수로 문자열 치환해 생성했다(`model/UuidV7Model.java`, 알고리즘 본문은 그대로). 호출마다 독립된 명세(새 밀리초면 시각=시계이고 순번<0x800, 아니고 순번<0xFFF면 시각 유지와 순번+1, 아니면 시각+1과 순번 0)와 비교하고 (시각, 순번)이 직전보다 엄격히 큰지, msb가 부호 없는 비교와 부호 있는 비교 모두에서 커지는지, 시각이 시계보다 뒤지지 않는지 확인했다.

| 실험 | 호출 수 | 실패 |
|---|---|---|
| A. 상태 전수: lastSequence 0~4095 × 시계 차이 {-1,000,000, -2, -1, 0, 1, 2, 1,000,000} × 시작 순번 {0, 1, 0x7FE, 0x7FF, 무작위}, 각 2회 호출 | 286,720 | 0 |
| B. 초기 상태 (0,0)에서 시계 0, 1, 2, 현재 | 8 | 0 |
| C. 시계 고정, k회마다 1ms 진행 (k = 1, 2, 100, 2047, 2048, 2049, 2050, 4095, 4096, 4097, 5000, 8192, 10000) × 시작 순번 3종 | 126,000,000 | 0 |
| D. 무작위 시계(전진, 후퇴, 1년 후퇴, 1시간 전진 포함) 12개 구성 | 48,000,000 | 0 |
| D2. 작은 걸음(±1~5, 후퇴 최대 2000ms) 16개 구성 | 80,000,000 | 0 |
| E. 뒤로 가지 않는 시계에서 앞섬의 상한 | 20,000,000 | 0 |

분기별 실행 횟수(A~E 합): 새 밀리초 13,672,087 / 같은 밀리초 또는 후퇴 180,583,733 / 순번 소진 30,908. D2까지 합쳐 약 2억 7천만 호출에서 실패 0.

앞섬의 상한(E): 시계가 뒤로 가지 않으면 `앞선 ms × 2049 ≤ 마지막으로 시계와 맞은 뒤의 호출 수`(측정한 최댓값 0.9995). 곧 n개를 한꺼번에 생성해도 생성기의 시각은 실제보다 n/2049 ms 이상 앞서지 못한다. 50,000개면 최대 약 24ms이다.

## 3. 동시성과 성능 (실제 클래스 파일)

- `lastMillis`, `lastSequence`를 읽고 쓰는 곳은 `synchronized static next()` 안뿐이다(파일 전체 45줄 확인).
- 교착: 잠금 순서는 `UuidV7.class` → SecureRandom 내부 잠금 한 방향이고 SecureRandom은 UuidV7을 부르지 않는다.
- 여러 스레드(1, 2, 4, 8, 16, 32개, 합 4,000,000개): 앞 64비트 중복 0, 스레드 안에서 줄어든 값 0. 수정 전 구현은 같은 실험에서 앞 64비트 중복 86만~133만.
- 한 스레드 2,000,000개 × 5회: 정렬 어긋남 0, 중복 0, 버전과 변형 오류 0.

호출당 시간(ns, 2,000,000개, 3회):

| 구현 | 1스레드 | 8스레드(벽시계 기준) |
|---|---|---|
| 수정 전(잠금 없음, `nextBytes(10)` 1회) | 277~282 | 470~475 |
| 현재(잠금, `nextInt` + `nextLong`) | 563~568 | 807~815 |
| 잠금 + `nextBytes(8)` 1회 | 283~292 | 451~454 |
| 무작위 값을 잠금 밖에서 생성 | 281~286 | 491~521 |

현재 구현이 수정 전의 약 2배인 원인은 잠금이 아니라 `nextLong()`이다. `java.util.Random.nextLong()`은 `next(32)`를 두 번 부르고 SecureRandom은 그때마다 `nextBytes(4)`를 한다. 실제 클래스 파일로 따로 측정해도 616~646ns였다. 메인 세션이 적은 "호출당 약 260ns"는 이 파일에서는 재현되지 않았다.

## 4. DB의 정렬

H2(`MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH`, 프로젝트와 같은 옵션), UUID 컬럼, `setObject(UUID)`로 바인딩(`UuidTypeHandler`와 같음), 300,000행을 무작위 순서로 넣고 읽었다. ID 다음에 `Instant.now()`를 잡는 순서도 엔티티의 필드 초기값과 같게 했다. 서로 다른 `Instant.now()`는 278개뿐이었다(같은 `CREATED_AT`이 대부분).

| 쿼리 | 현재 구현 | 수정 전 구현 |
|---|---|---|
| `ORDER BY ID` / `ORDER BY ID DESC` (기본키 있음, 없음) | 어긋난 행 0 | 299,820 |
| `WHERE NOTICE_ID = ? ORDER BY CREATED_AT DESC, ID DESC` (기본키 있음, 없음) | 어긋난 행 0 | 299,609 |
| 같은 쿼리를 `LIMIT 500 OFFSET k`로 40쪽 | 어긋난 행 0 | 19,988 |

H2의 UUID 비교는 부호 없는 비교이다. 경계값 8개를 넣어 `00.. < 7f.. < 80.. < ff..`, 같은 앞 64비트에서 뒤 64비트도 `00 < 7f < 80 < bf` 순서임을 확인했고, 소스(`org.h2.value.ValueUuid.compareTypeSafe`)도 `Long.compareUnsigned(high)` 다음 `Long.compareUnsigned(low)`이다.

PostgreSQL은 실행하지 못했다(이 PC에 PostgreSQL, docker 없음). 근거만 확인했다.
- PostgreSQL `src/backend/utils/adt/uuid.c`(REL_17_STABLE): `uuid_internal_cmp`는 `memcmp(arg1->data, arg2->data, UUID_LEN)`이다. 16바이트를 앞에서부터 부호 없이 비교한다.
- pgjdbc 42.7.14 `PgPreparedStatement.setUuid`: `Oid.UUID`로 바인딩하고 msb 8바이트, lsb 8바이트를 빅엔디언으로 쓴다.
- 두 스키마(`schema.sql`, `schema-h2.sql`)의 `NOTICE_HISTORY.ID`는 모두 `UUID`이다.
따라서 PostgreSQL의 순서도 (시각, 순번)의 순서와 같다고 판단한다.

## 5. 원래 문제와 남은 경로

- `NoticeHistoryEntity`는 `id = UuidV7.next()`(16행)가 `createdAt = Instant.now()`(34행)보다 먼저 초기화된다. 한 스레드에서 A 다음에 B를 생성하면 `idA < idB`이고 `createdAtA ≤ createdAtB`이므로 `CREATED_AT DESC, ID DESC`는 생성 순서의 역순이다.
- 같은 공지의 이력은 `mapper.update`(행 잠금)가 끝난 뒤 `insertHistory`에서 엔티티를 생성한다(`NoticeService` 139~150, 213~219, 238~244, 278~285행). 같은 공지를 동시에 변경해도 이력 엔티티의 생성이 뒤섞이지 않는다.
- 메인 세션의 로그(직접 실행하지 않고 읽기만 했다): `logs/repro-basic-1.log`(수정 전) 303개 중 23개 실패, `logs/repro-basic-2.log`와 `logs/repro-basic-fixed.log`(수정 후 300회 반복)는 `BUILD SUCCESSFUL`, `FAILED` 0건.
- `UuidV7.next()` 호출 지점: basic-modern 6곳(엔티티 필드 초기값 5, `PublishedNoticeService.markRead` 84행 1), 새 프로젝트 37곳(엔티티 필드 초기값 35, `PublishedNoticeService` 84행, `SubmissionFileStorage.createPath` 60행). 그 밖에서 ID를 생성하는 곳(`randomUUID`, `gen_random_uuid` 등)은 두 프로젝트의 main에 없다.
- 새 프로젝트 매퍼 XML의 INSERT 39개 가운데 ID 컬럼이 있는 36개는 모두 `#{id}`로 받는다(스크립트로 확인). DB가 시각을 생성하는 곳은 `PublishedNoticeMapper.insertRead`의 `READ_AT = CURRENT_TIMESTAMP` 하나이고, `NOTICE_READ`는 정렬해 읽지 않는다.
- 새 프로젝트에서 ID를 보조 정렬로 쓰는 곳은 grep으로 26곳을 찾았다(목록의 `, X.ID DESC` 11, `H.CREATED_AT DESC, H.ID DESC` 1, `APPLIED_AT DESC, ID DESC` 4, `SORT_ORDER, ID` 4, `E.APPLIED_AT, E.ID, L.SORT_ORDER, L.ID` 1, `DUE_AT, ID`와 `OPEN_AT, ID` 3, `VERSION_NO DESC, ID DESC` 1, `ROW_NUMBER() OVER (PARTITION BY A.QUESTION_ID ORDER BY A.ID)` 1). 수정 뒤에는 모두 한 JVM에서 `next()`를 부른 순서를 따른다.
- 새 프로젝트 `SubmissionService.resubmit`(241행)은 이력 엔티티를 수정(행 잠금) 전에 생성한다. 다만 정렬이 `VERSION_NO DESC, ID DESC`이고 이력마다 `VERSION_NO`가 다르므로 ID의 순서가 결과를 정하지 않는다.
- 남는 한계(구현의 결함이 아니다): 서버가 둘 이상이면 같은 밀리초의 순서는 보장되지 않는다(Javadoc에 적혀 있다). 시계가 뒤로 가면 `CREATED_AT` 자체가 작아지므로 ID와 무관하게 순서가 바뀐다.

## 6. 부작용

- 생성기의 시각이 실제보다 앞서는 정도(실제 클래스): 한 스레드 6,000,000개 연속 생성에서 최대 1ms(앞선 값 11,576개), 4, 8스레드에서는 0. 50,000개씩 40회(행마다 `next()`를 부르는 50,000행 조회에 해당)에서 끝났을 때 앞섬 0ms, 가장 오래 걸린 회차 29ms. 이 PC의 생성 속도(1,245~1,785개/ms)가 순번의 용량(밀리초당 2,049~4,096개)보다 낮아서이다.
- 추출(50,000건)은 `ClassExportEntity`, `LessonProgressExportEntity`, `UserExportEntity`, `UserRoleExportEntity`, `ExamAnswerExportEntity`로 읽고, 이 클래스들에는 `UuidV7.next()`가 없다. 추출에서는 행마다 `next()`가 불리지 않는다.
- 비밀 값으로 쓰는 곳: 없다. `JwtService`, `AuthService`는 UuidV7을 쓰지 않는다. `SubmissionFileStorage.createPath`의 파일 이름은 업로드 폴더 안의 저장 경로이고 정적 자원으로 제공하는 설정(`addResourceHandlers`, `static-locations`)이 없다. 뒤 62비트는 여전히 무작위이다.
- ID에서 시각을 꺼내 쓰는 코드(`getMostSignificantBits`, `timestamp()`)는 두 프로젝트의 main에 없다.

## 7. 두 파일의 동일성

| 파일 | 크기 | sha256 | 같은가 |
|---|---|---|---|
| `common/util/UuidV7.java` | 1,658 | `24f0da560fe471eeaa2573b276a252f618ca89f693aea48580dfc8ea771c2d36` | 같다 (LF 45줄, CRLF 0, BOM 없음) |
| `common/util/UuidV7Test.java` | 2,202 | `13e9170c72a8eaf54ef06f976ff3bcdf9eda17a6ec38526457e084dbcc1532eb` | 같다 (LF 56줄, CRLF 0, BOM 없음) |

검증을 마친 뒤 다시 읽어 시험한 사본과도 같음을 확인했다.

## 하니스

- `model/UuidV7Model.java`, `model/ModelCheck.java`, `model/ModelCheck2.java`: 시각을 주입한 모델
- `RealCheck.java`: 실제 클래스(리플렉션으로 분기 강제, 단일과 다중 스레드). `out-real`은 현재 구현, `out-old`는 HEAD의 구현
- `H2Check.java`: H2 정렬
- `Ahead.java`: 생성기가 시계보다 앞서는 정도
- `bench/Bench.java`: 구현 변형의 호출당 시간
