package com.example.lms.classes.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import com.example.lms.ServiceTestConfig;
import com.example.lms.classes.common.EnrollmentErrorCode;
import com.example.lms.classes.common.LearningActivityEvent;
import com.example.lms.classes.common.LessonProgressPermissions;
import com.example.lms.classes.repository.ClassMapper;
import com.example.lms.classes.repository.EnrollmentMapper;
import com.example.lms.classes.repository.LessonMapper;
import com.example.lms.classes.repository.LessonProgressMapper;
import com.example.lms.classes.repository.dto.ClassEntity;
import com.example.lms.classes.repository.dto.ClassStaffRole;
import com.example.lms.classes.repository.dto.ClassStatus;
import com.example.lms.classes.repository.dto.EnrollmentEntity;
import com.example.lms.classes.repository.dto.EnrollmentStatus;
import com.example.lms.classes.repository.dto.LessonEntity;
import com.example.lms.classes.repository.dto.LessonProgressEntity;
import com.example.lms.classes.repository.dto.LessonProgressExportEntity;
import com.example.lms.classes.service.dto.LessonProgressExportRequest;
import com.example.lms.classes.service.dto.LessonProgressResponse;
import com.example.lms.classes.service.dto.LessonProgressUpdateRequest;
import com.example.lms.classes.service.dto.LessonProgressUpdateResponse;
import com.example.lms.common.error.ApiException;
import com.example.lms.common.error.ApiException.FieldViolation;
import com.example.lms.common.error.CommonErrorCode;
import com.example.lms.common.error.ErrorCode;
import com.example.lms.common.file.ExportFile;
import com.example.lms.common.paging.PageQuery;
import com.example.lms.common.util.UuidV7;
import com.example.lms.security.AuthContextLoader;
import com.example.lms.security.CurrentUser;
import com.example.lms.security.Roles;

import jakarta.validation.ConstraintViolationException;

/**
 * 학습 진도의 기능을 유스케이스별로 묶어 확인한다. 매퍼는 목으로 대체하고, Service가 매퍼에 무엇을 넘기고 응답에 무엇을 담는지를
 * 확인한다. 시청으로 인정하는 간격과 거리의 경계는 {@code WatchTimeCalculatorTest}가 확인한다. 권한 확인과 검증도 실제로
 * 동작한다({@link ServiceTestConfig}).
 */
@SpringJUnitConfig({ServiceTestConfig.class, LessonProgressService.class, EnrollmentAccessChecker.class,
        ClassAccessChecker.class})
@RecordApplicationEvents
class LessonProgressServiceTest {

    private static final UUID CURRENT_USER_ID = UUID.fromString("019b0000-0000-7000-8000-000000000001");
    private static final UUID KIM = UUID.fromString("019b0000-0000-7000-8000-000000000002");

    private static final Set<String> PERMISSIONS = Set.of(LessonProgressPermissions.READ,
            LessonProgressPermissions.UPDATE, LessonProgressPermissions.EXPORT);

    @Autowired
    private LessonProgressService lessonProgressService;

    @MockitoBean
    private LessonProgressMapper lessonProgressMapper;

    @MockitoBean
    private EnrollmentMapper enrollmentMapper;

    @MockitoBean
    private LessonMapper lessonMapper;

    @MockitoBean
    private ClassMapper classMapper;

    @BeforeEach
    void 학습자이다() {
        login(Roles.LEARNER);
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void ID가_null이면_입력_오류를_반환한다() {
        //1. ID에 null을 넘기면 그 파라미터의 입력 오류를 반환하는지 확인
        UUID id = UUID.randomUUID();
        assertInvalid(() -> lessonProgressService.search(null), "search.enrollmentId");
        assertInvalid(() -> lessonProgressService.update(null, id, request(10)), "update.enrollmentId");
        assertInvalid(() -> lessonProgressService.update(id, null, request(10)), "update.lessonId");
        assertInvalid(() -> lessonProgressService.exportByClass(null, new LessonProgressExportRequest()),
                "exportByClass.classId");
    }

    @Nested
    @DisplayName("차시별 진도 조회")
    class Search {

        @Test
        void 차수의_모든_차시가_이어보기_위치와_시청_시간과_함께_조회된다() {
            //1. 완료한 차시와 진도 기록이 없는 차시 준비
            EnrollmentEntity enrollment = enrollment(CURRENT_USER_ID, EnrollmentStatus.ENROLLED);
            LessonEntity first = lesson(enrollment.getClassId(), 1, 600);
            LessonEntity second = lesson(enrollment.getClassId(), 2, 300);
            when(lessonMapper.selectListByClassId(enrollment.getClassId())).thenReturn(List.of(first, second));
            LessonProgressEntity progress = progress(enrollment, first, 590, 560);
            progress.setCompleted(true);
            progress.setCompletedAt(Instant.parse("2026-01-01T00:00:00Z"));
            when(lessonProgressMapper.selectListByEnrollmentId(enrollment.getId())).thenReturn(List.of(progress));

            //2. 조회
            List<LessonProgressResponse> response = lessonProgressService.search(enrollment.getId());

            //3. 차시가 정렬 순서대로 담겼는지 확인
            assertThat(response)
                    .extracting(LessonProgressResponse::getLessonId, LessonProgressResponse::getTitle,
                            LessonProgressResponse::getSortOrder, LessonProgressResponse::getDurationSec)
                    .containsExactly(tuple(first.getId(), "1강", 1, 600), tuple(second.getId(), "2강", 2, 300));

            //4. 진도가 담기고 기록이 없는 차시는 시청하지 않은 것인지 확인
            assertThat(response)
                    .extracting(LessonProgressResponse::getLastPositionSec, LessonProgressResponse::getWatchedSec,
                            LessonProgressResponse::isCompleted, LessonProgressResponse::getCompletedAt)
                    .containsExactly(tuple(590, 560, true, progress.getCompletedAt()), tuple(0, 0, false, null));
        }

        @Test
        void 수강이_종료되거나_취소된_뒤에도_조회한다() {
            //1. 상태마다 오류 없이 조회되는지 확인
            for (EnrollmentStatus status : EnrollmentStatus.values()) {
                assertThat(lessonProgressService.search(enrollment(CURRENT_USER_ID, status).getId())).isEmpty();
            }
        }

        @Test
        void 다른_사용자의_수강_건은_없는_수강_건과_같은_404이다() {
            //1. 과정 총괄 관리자도 다른 사용자의 수강 건을 찾을 수 없는지 확인
            login(Roles.COURSE_MANAGER);
            UUID others = enrollment(KIM, EnrollmentStatus.ENROLLED).getId();
            assertNotFound(() -> lessonProgressService.search(others), "enrollmentId", others);

            //2. 없는 수강 건도 같은 응답인지 확인
            UUID missing = UUID.randomUUID();
            assertNotFound(() -> lessonProgressService.search(missing), "enrollmentId", missing);
        }

        @Test
        void 조회_권한이_없으면_403이다() {
            //1. 조회 권한이 없는 사용자로 로그인
            loginWithout(LessonProgressPermissions.READ);

            //2. 조회하면 403인지 확인
            assertForbidden(() -> lessonProgressService.search(UUID.randomUUID()), LessonProgressPermissions.READ);
        }
    }

    @Nested
    @DisplayName("학습 진도 저장")
    class Update {

        private EnrollmentEntity enrollment;
        private LessonEntity lesson;

        /** 진도율이 25%이고 재생 시간이 100초인 차시를 수강 중이다. */
        @BeforeEach
        void 수강_중이다() {
            enrollment = enrollment(CURRENT_USER_ID, EnrollmentStatus.ENROLLED);
            enrollment.setProgressRate(new BigDecimal("25.00"));
            lesson = lesson(enrollment.getClassId(), 1, 100);
        }

        @Test
        void 첫_저장은_위치만_저장하고_시청_시간은_0이다(ApplicationEvents events) {
            //1. 진도 기록이 없는 차시의 40초 위치를 저장
            when(lessonProgressMapper.insert(any())).thenReturn(1);
            LessonProgressUpdateResponse response = update(request(40));

            //2. 위치와 저장 일시가 담긴 새 기록을 저장했는지 확인
            ArgumentCaptor<LessonProgressEntity> created = ArgumentCaptor.forClass(LessonProgressEntity.class);
            verify(lessonProgressMapper).insert(created.capture());
            assertThat(created.getValue().getEnrollmentId()).isEqualTo(enrollment.getId());
            assertThat(created.getValue().getLessonId()).isEqualTo(lesson.getId());
            assertThat(created.getValue().getLastPositionSec()).isEqualTo(40);
            assertThat(created.getValue().getWatchedSec()).isZero();
            assertThat(created.getValue().getWatchedMap()).isEmpty();
            assertThat(created.getValue().isCompleted()).isFalse();
            assertThat(created.getValue().getLastHeartbeatAt()).isNotNull();

            //3. ID와 생성 일시가 채워지고 수정 일시가 생성 일시와 같은지 확인
            assertThat(created.getValue().getId()).isNotNull();
            assertThat(created.getValue().getCreatedAt()).isNotNull();
            assertThat(created.getValue().getUpdatedAt()).isEqualTo(created.getValue().getCreatedAt());

            //4. 저장한 값과 지금의 진도율을 반환하는지 확인
            assertResponse(response, 40, 0, false, "25.00");
            assertNotCompleted(events);
        }

        @Test
        void 재생한_구간을_시청_시간에_더하고_위치를_저장한다(ApplicationEvents events) {
            //1. 10초 전에 20초 위치까지 저장한 진도 준비
            LessonProgressEntity progress = savedProgress(20, 20, 10);
            Instant lastHeartbeatAt = progress.getLastHeartbeatAt();

            //2. 30초 위치를 저장
            LessonProgressUpdateResponse response = update(request(30));

            //3. 시청 시간이 10초 늘고 위치와 저장 일시가 변경되었는지 확인
            verify(lessonProgressMapper).update(progress);
            assertThat(progress.getWatchedSec()).isEqualTo(30);
            assertThat(WatchTimeCalculator.countWatchedSec(progress.getWatchedMap())).isEqualTo(30);
            assertThat(progress.getLastPositionSec()).isEqualTo(30);
            assertThat(progress.getLastHeartbeatAt()).isAfter(lastHeartbeatAt);

            //4. 완료되지 않았으므로 진도율은 그대로인지 확인
            assertResponse(response, 30, 30, false, "25.00");
            assertNotCompleted(events);
        }

        @Test
        void 배속으로_재생한_구간도_시청_시간에_더한다() {
            //1. 10초 동안 2배속으로 20초를 재생하면 20초가 더해지는지 확인
            savedProgress(20, 20, 10);
            LessonProgressUpdateRequest request = request(40);
            request.setPlaybackRate(new BigDecimal("2.0"));
            assertResponse(update(request), 40, 40, false, "25.00");
        }

        @Test
        void 직전_저장에서_5초가_지나지_않으면_저장하지_않고_저장된_값을_반환한다() {
            //1. 1초 전에 저장한 진도에 다시 저장
            LessonProgressEntity progress = savedProgress(20, 20, 1);
            LessonProgressUpdateResponse response = update(request(21));

            //2. 저장된 값을 반환하고 변경하지 않았는지 확인
            assertResponse(response, 20, 20, false, "25.00");
            assertThat(progress.getLastPositionSec()).isEqualTo(20);
            verify(lessonProgressMapper, never()).update(any());
        }

        @Test
        void 건너뛰거나_되감거나_오래_멈춘_뒤에는_위치만_저장한다() {
            //1. 10초 동안 60초를 건너뛰면 위치만 변경되는지 확인
            savedProgress(20, 20, 10);
            assertResponse(update(request(80)), 80, 20, false, "25.00");

            //2. 되감으면 위치만 변경되는지 확인
            savedProgress(20, 20, 10);
            assertResponse(update(request(5)), 5, 20, false, "25.00");

            //3. 60초 만에 저장하면 위치만 변경되는지 확인
            savedProgress(20, 20, 60);
            assertResponse(update(request(30)), 30, 20, false, "25.00");
        }

        @Test
        void 이미_시청한_구간을_다시_시청하면_시청_시간이_늘지_않는다() {
            //1. 50초까지 시청하고 10초 위치로 되감은 진도 준비
            LessonProgressEntity progress = savedProgress(50, 50, 10);
            progress.setLastPositionSec(10);

            //2. 10초를 다시 재생해도 시청 시간이 그대로인지 확인
            assertResponse(update(request(20)), 20, 50, false, "25.00");
        }

        @Test
        void 차시를_90퍼센트_이상_시청하면_완료하고_진도율을_갱신하고_수료_판정을_요청한다(ApplicationEvents events) {
            //1. 80초까지 시청한 진도와, 저장한 뒤 4개 가운데 2개를 완료한 상태 준비
            LessonProgressEntity progress = savedProgress(80, 80, 10);
            when(lessonProgressMapper.selectCompletedCount(enrollment.getId())).thenReturn(2L);
            when(lessonMapper.selectCountByClassId(enrollment.getClassId())).thenReturn(4L);

            //2. 90초 위치를 저장
            LessonProgressUpdateResponse response = update(request(90));

            //3. 완료로 저장했는지 확인
            assertThat(progress.isCompleted()).isTrue();
            assertThat(progress.getCompletedAt()).isNotNull();

            //4. 수강 건의 진도율을 갱신하고 갱신한 값을 반환하는지 확인
            verify(enrollmentMapper).updateProgressRate(enrollment.getId(), new BigDecimal("50.00"),
                    progress.getCompletedAt());
            assertResponse(response, 90, 90, true, "50.00");

            //5. 그 수강 건의 수료 판정을 한 번 요청했는지 확인
            assertThat(events.stream(LearningActivityEvent.class)).extracting(LearningActivityEvent::getEnrollmentId)
                    .containsExactly(enrollment.getId());
        }

        @Test
        void 이미_완료한_차시는_완료_일시를_유지하고_진도율을_다시_갱신하지_않는다(ApplicationEvents events) {
            //1. 완료한 차시의 진도 준비
            LessonProgressEntity progress = savedProgress(90, 90, 10);
            Instant completedAt = Instant.parse("2026-01-01T00:00:00Z");
            progress.setCompleted(true);
            progress.setCompletedAt(completedAt);

            //2. 이어서 시청하면 시청 시간과 위치만 변경되는지 확인
            assertResponse(update(request(100)), 100, 100, true, "25.00");
            assertThat(progress.getCompletedAt()).isEqualTo(completedAt);
            assertNotCompleted(events);
        }

        @Test
        void 차시의_끝까지_저장할_수_있고_재생_시간을_초과하면_오류를_반환한다() {
            //1. 재생 시간보다 1초 뒤의 위치이면 오류를 반환하는지 확인
            when(lessonProgressMapper.insert(any())).thenReturn(1);
            assertThatThrownBy(() -> update(request(101))).isInstanceOfSatisfying(ApiException.class,
                    e -> assertThat(e.getViolations()).extracting(FieldViolation::field, FieldViolation::reason)
                            .containsExactly(tuple("positionSec", CommonErrorCode.COMMON_MAX)));
            assertNotSaved();

            //2. 재생 시간과 같은 위치는 저장되는지 확인
            assertThat(update(request(100)).getLastPositionSec()).isEqualTo(100);
        }

        @Test
        void 재생_위치가_누락되거나_음수이거나_배속이_0_5보다_작으면_오류를_반환한다() {
            //1. 재생 위치와 배속이 null이면 입력 오류를 반환하는지 확인
            LessonProgressUpdateRequest empty = new LessonProgressUpdateRequest();
            empty.setPlaybackRate(null);
            assertInvalid(() -> update(empty), "update.request.positionSec", "update.request.playbackRate");

            //2. 최소보다 작은 값이면 입력 오류를 반환하는지 확인
            LessonProgressUpdateRequest tooSmall = request(-1);
            tooSmall.setPlaybackRate(new BigDecimal("0.49"));
            assertInvalid(() -> update(tooSmall), "update.request.positionSec", "update.request.playbackRate");
            assertNotSaved();
        }

        @Test
        void 수강_중이_아니면_저장할_수_없다() {
            //1. 수강 중이 아닌 상태마다 오류를 반환하는지 확인
            for (EnrollmentStatus status : EnrollmentStatus.values()) {
                if (status == EnrollmentStatus.ENROLLED) {
                    continue;
                }
                enrollment.setStatus(status);
                assertThatThrownBy(() -> update(request(10))).isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(e.getCode()).isEqualTo(EnrollmentErrorCode.ENROLLMENT_NOT_ENROLLED);
                    assertThat(e.getDetails()).containsEntry("enrollmentId", enrollment.getId());
                });
            }
            assertNotSaved();
        }

        @Test
        void 다른_차수의_차시는_없는_차시와_같은_404이다() {
            //1. 다른 차수의 차시와 없는 차시가 모두 404인지 확인
            UUID other = lesson(UUID.randomUUID(), 1, 100).getId();
            for (UUID lessonId : List.of(other, UUID.randomUUID())) {
                assertNotFound(() -> lessonProgressService.update(enrollment.getId(), lessonId, request(10)),
                        "lessonId", lessonId);
            }
            assertNotSaved();
        }

        @Test
        void 다른_사용자의_수강_건은_없는_수강_건과_같은_404이다() {
            //1. 다른 사용자의 수강 건과 없는 수강 건이 모두 404인지 확인
            UUID others = enrollment(KIM, EnrollmentStatus.ENROLLED).getId();
            for (UUID enrollmentId : List.of(others, UUID.randomUUID())) {
                assertNotFound(() -> lessonProgressService.update(enrollmentId, lesson.getId(), request(10)),
                        "enrollmentId", enrollmentId);
            }
            assertNotSaved();
        }

        @Test
        void 저장_권한이_없으면_403이다() {
            //1. 저장 권한이 없는 사용자로 로그인
            loginWithout(LessonProgressPermissions.UPDATE);

            //2. 저장하면 403인지 확인
            assertForbidden(() -> update(new LessonProgressUpdateRequest()), LessonProgressPermissions.UPDATE);
        }

        private LessonProgressUpdateResponse update(LessonProgressUpdateRequest request) {
            return lessonProgressService.update(enrollment.getId(), lesson.getId(), request);
        }

        /** 처음부터 그 초까지 시청하고 그 위치에서 몇 초 전에 저장한 진도를 준비한다. */
        private LessonProgressEntity savedProgress(int positionSec, int watchedSec, int secondsAgo) {
            LessonProgressEntity progress = progress(enrollment, lesson, positionSec, watchedSec);
            progress.setLastHeartbeatAt(Instant.now().minusSeconds(secondsAgo));
            when(lessonProgressMapper.insert(any())).thenReturn(0);
            when(lessonProgressMapper.selectForUpdate(enrollment.getId(), lesson.getId())).thenReturn(progress);
            return progress;
        }

        private static void assertResponse(LessonProgressUpdateResponse response, int lastPositionSec,
                int watchedSec, boolean completed, String progressRate) {
            assertThat(response.getLastPositionSec()).isEqualTo(lastPositionSec);
            assertThat(response.getWatchedSec()).isEqualTo(watchedSec);
            assertThat(response.isCompleted()).isEqualTo(completed);
            assertThat(response.getProgressRate()).isEqualTo(new BigDecimal(progressRate));
        }

        private void assertNotCompleted(ApplicationEvents events) {
            verify(enrollmentMapper, never()).updateProgressRate(any(), any(), any());
            assertThat(events.stream(LearningActivityEvent.class)).isEmpty();
        }

        private void assertNotSaved() {
            verify(lessonProgressMapper, never()).insert(any());
            verify(lessonProgressMapper, never()).update(any());
        }
    }

    @Nested
    @DisplayName("학습 진도 추출")
    class ExportByClass {

        private static final String HEADER = "enrollmentId,userName,email,status,progressRate,lessonOrder,"
                + "lessonTitle,durationSec,watchedSec,completed,completedAt";

        @BeforeEach
        void 과정_총괄_관리자이다() {
            login(Roles.COURSE_MANAGER);
        }

        @Test
        void 수강_건과_차시마다_한_줄로_csv_파일을_추출한다() {
            //1. 매퍼가 반환할 완료한 차시와 시청하지 않은 차시 준비
            UUID classId = courseClass();
            LessonProgressExportEntity first = exportProgress(1);
            first.setWatchedSec(600);
            first.setCompleted(true);
            first.setCompletedAt(Instant.parse("2026-01-01T00:00:00Z"));
            LessonProgressExportEntity second = exportProgress(2);
            when(lessonProgressMapper.selectExportList(classId, PageQuery.forExport()))
                    .thenReturn(List.of(first, second));

            //2. 추출
            ExportFile file = lessonProgressService.exportByClass(classId, new LessonProgressExportRequest());

            //3. 열 이름과 차시마다 한 줄이 있는 csv인지 확인
            assertThat(file.getFileName()).isEqualTo("lesson-progresses.csv");
            assertThat(new String(file.getContent(), StandardCharsets.UTF_8).substring(1).lines()).containsExactly(
                    HEADER,
                    first.getEnrollmentId()
                            + ",김학습,kim@example.com,ENROLLED,50.00,1,1강,600,600,true,2026-01-01T00:00:00Z",
                    second.getEnrollmentId() + ",김학습,kim@example.com,ENROLLED,50.00,2,2강,600,0,false,");
        }

        @Test
        void 운영자와_강사는_담당하는_차수를_추출한다() {
            //1. 자리마다 지정된 차수가 추출되는지 확인
            login(Roles.COURSE_OPERATOR);
            for (ClassStaffRole staffRole : ClassStaffRole.values()) {
                UUID classId = courseClass();
                when(classMapper.existsStaff(classId, CURRENT_USER_ID, staffRole)).thenReturn(true);
                assertThat(lessonProgressService.exportByClass(classId, new LessonProgressExportRequest()))
                        .isNotNull();
            }
        }

        @Test
        void 추출할_행이_상한을_초과하거나_지원하지_않는_형식이면_오류를_반환한다() {
            //1. xlsx를 선택하면 오류를 반환하는지 확인
            UUID classId = courseClass();
            LessonProgressExportRequest xlsx = new LessonProgressExportRequest();
            xlsx.setFormat("xlsx");
            assertFormatViolation(() -> lessonProgressService.exportByClass(classId, xlsx),
                    CommonErrorCode.COMMON_NOT_ALLOWED_VALUE);

            //2. 상한보다 한 행 많으면 오류를 반환하는지 확인
            when(lessonProgressMapper.selectExportList(classId, PageQuery.forExport()))
                    .thenReturn(Collections.nCopies(ExportFile.MAX_ROWS + 1, exportProgress(1)));
            assertFormatViolation(
                    () -> lessonProgressService.exportByClass(classId, new LessonProgressExportRequest()),
                    CommonErrorCode.COMMON_LIMIT_EXCEEDED);
        }

        @Test
        void 담당하지_않는_차수는_없는_차수와_같은_404이다() {
            //1. 담당하지 않는 차수와 없는 차수가 모두 404인지 확인
            login(Roles.COURSE_OPERATOR);
            for (UUID classId : List.of(courseClass(), UUID.randomUUID())) {
                assertNotFound(
                        () -> lessonProgressService.exportByClass(classId, new LessonProgressExportRequest()),
                        "classId", classId);
            }
        }

        @Test
        void 추출_권한이_없으면_403이다() {
            //1. 추출 권한이 없는 사용자로 로그인
            loginWithout(LessonProgressPermissions.EXPORT);

            //2. 추출하면 403인지 확인
            assertForbidden(() -> lessonProgressService.exportByClass(UUID.randomUUID(),
                    new LessonProgressExportRequest()), LessonProgressPermissions.EXPORT);
        }

        private UUID courseClass() {
            ClassEntity courseClass = new ClassEntity();
            courseClass.setId(UuidV7.next());
            courseClass.setStatus(ClassStatus.OPEN);
            when(classMapper.selectById(courseClass.getId())).thenReturn(courseClass);
            return courseClass.getId();
        }

        private static LessonProgressExportEntity exportProgress(int lessonOrder) {
            LessonProgressExportEntity progress = new LessonProgressExportEntity();
            progress.setEnrollmentId(UUID.randomUUID());
            progress.setUserName("김학습");
            progress.setEmail("kim@example.com");
            progress.setStatus(EnrollmentStatus.ENROLLED);
            progress.setProgressRate(new BigDecimal("50.00"));
            progress.setLessonOrder(lessonOrder);
            progress.setLessonTitle(lessonOrder + "강");
            progress.setDurationSec(600);
            return progress;
        }

        private static void assertFormatViolation(ThrowingCallable call, ErrorCode reason) {
            assertThatThrownBy(call).isInstanceOfSatisfying(ApiException.class,
                    e -> assertThat(e.getViolations()).extracting(FieldViolation::field, FieldViolation::reason)
                            .containsExactly(tuple("format", reason)));
        }
    }

    private static void assertNotFound(ThrowingCallable call, String idName, UUID id) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ApiException.class, e -> {
            assertThat(e.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
            assertThat(e.getDetails()).containsExactly(Map.entry(idName, id));
        });
    }

    /** 요청 객체의 검증에서 난 입력 오류 */
    private static void assertInvalid(ThrowingCallable call, String... paths) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ConstraintViolationException.class,
                e -> assertThat(e.getConstraintViolations()).extracting(v -> v.getPropertyPath().toString())
                        .containsExactlyInAnyOrder(paths));
    }

    private static void assertForbidden(ThrowingCallable call, String permission) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ApiException.class, e -> {
            assertThat(e.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
            assertThat(e.getCode()).isEqualTo(CommonErrorCode.COMMON_FORBIDDEN);
            assertThat(e.getDetails()).containsEntry("permission", permission);
        });
    }

    private EnrollmentEntity enrollment(UUID userId, EnrollmentStatus status) {
        EnrollmentEntity enrollment = new EnrollmentEntity();
        enrollment.setId(UuidV7.next());
        enrollment.setUserId(userId);
        enrollment.setClassId(UUID.randomUUID());
        enrollment.setStatus(status);
        when(enrollmentMapper.selectById(enrollment.getId())).thenReturn(enrollment);
        return enrollment;
    }

    private LessonEntity lesson(UUID classId, int sortOrder, int durationSec) {
        LessonEntity lesson = new LessonEntity();
        lesson.setId(UuidV7.next());
        lesson.setClassId(classId);
        lesson.setTitle(sortOrder + "강");
        lesson.setSortOrder(sortOrder);
        lesson.setDurationSec(durationSec);
        when(lessonMapper.selectById(lesson.getId())).thenReturn(lesson);
        return lesson;
    }

    /** 처음부터 watchedSec초까지 시청한 진도 */
    private static LessonProgressEntity progress(EnrollmentEntity enrollment, LessonEntity lesson, int positionSec,
            int watchedSec) {
        LessonProgressEntity progress = new LessonProgressEntity();
        progress.setId(UuidV7.next());
        progress.setEnrollmentId(enrollment.getId());
        progress.setLessonId(lesson.getId());
        progress.setLastPositionSec(positionSec);
        progress.setWatchedSec(watchedSec);
        progress.setWatchedMap(WatchTimeCalculator.mark(new byte[0], 0, watchedSec));
        return progress;
    }

    private static LessonProgressUpdateRequest request(int positionSec) {
        LessonProgressUpdateRequest request = new LessonProgressUpdateRequest();
        request.setPositionSec(positionSec);
        return request;
    }

    /** 진도의 권한을 모두 가진 사용자로 로그인한다. 역할은 다룰 수 있는 범위만 정한다. */
    private static void login(String role) {
        login(role, PERMISSIONS);
    }

    /** 그 권한만 없는 과정 총괄 관리자로 로그인한다. */
    private static void loginWithout(String permission) {
        Set<String> permissions = new HashSet<>(PERMISSIONS);
        permissions.remove(permission);
        login(Roles.COURSE_MANAGER, permissions);
    }

    private static void login(String role, Set<String> permissions) {
        CurrentUser user = new CurrentUser(CURRENT_USER_ID, "tester", List.of(), Map.of(role, permissions));
        SecurityContextHolder.getContext().setAuthentication(AuthContextLoader.authenticationOf(user));
    }
}
