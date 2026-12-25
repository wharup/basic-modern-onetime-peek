package com.example.lms.classes.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.assertj.core.groups.Tuple;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import com.example.lms.ServiceTestConfig;
import com.example.lms.classes.repository.ClassMapper;
import com.example.lms.classes.repository.EnrollmentMapper;
import com.example.lms.classes.repository.LessonMapper;
import com.example.lms.classes.repository.LessonProgressMapper;
import com.example.lms.classes.repository.dto.ClassEntity;
import com.example.lms.classes.repository.dto.ClassStaffRole;
import com.example.lms.classes.repository.dto.ClassStatus;
import com.example.lms.classes.repository.dto.EnrollmentStatus;
import com.example.lms.classes.repository.dto.LessonEntity;
import com.example.lms.classes.service.dto.LessonCreateRequest;
import com.example.lms.classes.service.dto.LessonCreateResponse;
import com.example.lms.classes.service.dto.LessonImportRequest;
import com.example.lms.classes.service.dto.LessonResponse;
import com.example.lms.classes.service.dto.LessonUpdateRequest;
import com.example.lms.common.error.ApiException;
import com.example.lms.common.error.ApiException.FieldViolation;
import com.example.lms.common.error.CommonErrorCode;
import com.example.lms.common.error.ErrorMessages;
import com.example.lms.common.file.ImportMode;
import com.example.lms.common.file.ImportResult;
import com.example.lms.common.file.ImportResult.RowError;
import com.example.lms.common.util.UuidV7;
import com.example.lms.security.AuthContextLoader;
import com.example.lms.security.CurrentUser;
import com.example.lms.security.Permissions;
import com.example.lms.security.Roles;

import jakarta.validation.ConstraintViolationException;

/**
 * 차시의 기능을 유스케이스별로 묶어 확인한다. 매퍼는 목으로 대체하고, Service가 매퍼에 무엇을 넘기고 응답에 무엇을 담는지를 확인한다.
 * 권한 확인과 검증도 실제로 동작한다({@link ServiceTestConfig}).
 */
@SpringJUnitConfig({ServiceTestConfig.class, LessonService.class, ClassAccessChecker.class,
        LessonImportValidator.class, ErrorMessages.class, LessonServiceTest.Config.class})
class LessonServiceTest {

    /** 행별 오류의 문장은 실제 메시지 파일에서 읽는다. */
    @TestConfiguration
    static class Config {

        @Bean
        MessageSource messageSource() {
            ResourceBundleMessageSource messageSource = new ResourceBundleMessageSource();
            messageSource.setBasename("messages/common");
            messageSource.setDefaultEncoding(StandardCharsets.UTF_8.name());
            messageSource.setFallbackToSystemLocale(false);
            return messageSource;
        }
    }

    private static final UUID CURRENT_USER_ID = UUID.fromString("019b0000-0000-7000-8000-000000000001");

    private static final Set<String> PERMISSIONS = Set.of(Permissions.LESSON_READ, Permissions.LESSON_CREATE,
            Permissions.LESSON_UPDATE, Permissions.LESSON_DELETE, Permissions.LESSON_IMPORT);

    @Autowired
    private LessonService lessonService;

    @MockitoBean
    private LessonMapper lessonMapper;

    @MockitoBean
    private ClassMapper classMapper;

    @MockitoBean
    private EnrollmentMapper enrollmentMapper;

    @MockitoBean
    private LessonProgressMapper lessonProgressMapper;

    @BeforeEach
    void 과정_총괄_관리자이고_저장은_성공한다() {
        login(Roles.COURSE_MANAGER);
        when(lessonMapper.update(any())).thenReturn(1);
        when(lessonMapper.delete(any())).thenReturn(1);
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void 차수나_차시의_ID가_null이면_입력_오류를_반환한다() {
        //1. ID에 null을 넘기면 그 파라미터의 입력 오류를 반환하는지 확인
        UUID id = UUID.randomUUID();
        assertInvalid(() -> lessonService.search(null), "search.classId");
        assertInvalid(() -> lessonService.create(null, createRequest(1)), "create.classId");
        assertInvalid(() -> lessonService.update(null, id, updateRequest()), "update.classId");
        assertInvalid(() -> lessonService.update(id, null, updateRequest()), "update.lessonId");
        assertInvalid(() -> lessonService.delete(null, id), "delete.classId");
        assertInvalid(() -> lessonService.delete(id, null), "delete.lessonId");
        assertInvalid(() -> lessonService.importFile(null, importRequest("validate", "소개,1,600,")),
                "importFile.classId");
    }

    @Nested
    @DisplayName("차시 목록 조회")
    class Search {

        @Test
        void 차수의_차시가_매퍼가_준_순서대로_모두_조회된다() {
            //1. 차시가 둘인 차수 준비
            UUID classId = courseClass(ClassStatus.OPEN).getId();
            LessonEntity first = lesson(classId, 1);
            LessonEntity second = lesson(classId, 2);
            when(lessonMapper.selectListByClassId(classId)).thenReturn(List.of(first, second));

            //2. 조회
            List<LessonResponse> response = lessonService.search(classId);

            //3. 차시의 값이 담겼는지 확인
            assertThat(response)
                    .extracting(LessonResponse::getId, LessonResponse::getClassId, LessonResponse::getTitle,
                            LessonResponse::getSortOrder, LessonResponse::getDurationSec,
                            LessonResponse::getContentUrl)
                    .containsExactly(tuple(first.getId(), classId, "1강", 1, 600, "/1.mp4"),
                            tuple(second.getId(), classId, "2강", 2, 600, "/2.mp4"));
        }

        @Test
        void 차시가_없으면_빈_목록이다() {
            //1. 차시가 없는 차수를 조회하면 빈 목록인지 확인
            assertThat(lessonService.search(courseClass(ClassStatus.OPEN).getId())).isEmpty();
        }

        @Test
        void 콘텐츠_경로는_그_차수의_담당자와_수강생에게_응답한다() {
            //1. 운영자와 강사는 지정된 차수의 콘텐츠 경로를 조회하는지 확인
            login(Roles.COURSE_OPERATOR);
            UUID operating = classWithLesson(ClassStatus.OPEN);
            assign(operating, ClassStaffRole.OPERATOR);
            assertThat(contentUrl(operating)).isEqualTo("/1.mp4");
            login(Roles.COURSE_INSTRUCTOR);
            UUID teaching = classWithLesson(ClassStatus.OPEN);
            assign(teaching, ClassStaffRole.INSTRUCTOR);
            assertThat(contentUrl(teaching)).isEqualTo("/1.mp4");

            //2. 수강 중이거나 수료한 학습자가 조회하는지 확인
            login(Roles.LEARNER);
            UUID enrolled = classWithLesson(ClassStatus.CLOSED);
            when(enrollmentMapper.existsByStatuses(enrolled, CURRENT_USER_ID,
                    List.of(EnrollmentStatus.ENROLLED, EnrollmentStatus.COMPLETED))).thenReturn(true);
            assertThat(contentUrl(enrolled)).isEqualTo("/1.mp4");
        }

        @Test
        void 수강생이_아닌_학습자에게는_콘텐츠_경로를_응답하지_않는다() {
            //1. 수강 중이 아닌 학습자로 로그인
            login(Roles.LEARNER);
            UUID classId = classWithLesson(ClassStatus.OPEN);

            //2. 차시는 조회되고 콘텐츠 경로만 null인지 확인
            assertThat(lessonService.search(classId)).singleElement().satisfies(lesson -> {
                assertThat(lesson.getTitle()).isEqualTo("1강");
                assertThat(lesson.getContentUrl()).isNull();
            });
        }

        @Test
        void 담당하지_않는_준비_상태의_차수는_없는_차수와_같은_404이다() {
            //1. 학습자는 준비 상태의 차수를 찾을 수 없는지 확인
            login(Roles.LEARNER);
            UUID classId = courseClass(ClassStatus.DRAFT).getId();
            assertNotFound(() -> lessonService.search(classId), "classId", classId);

            //2. 없는 차수도 같은 응답인지 확인
            UUID missing = UUID.randomUUID();
            assertNotFound(() -> lessonService.search(missing), "classId", missing);

            //3. 담당자는 준비 상태의 차수도 조회하는지 확인
            assign(classId, ClassStaffRole.INSTRUCTOR);
            assertThat(lessonService.search(classId)).isEmpty();
        }

        @Test
        void 조회_권한이_없으면_403이다() {
            //1. 조회 권한이 없는 사용자로 로그인
            loginWithout(Permissions.LESSON_READ);

            //2. 조회하면 403인지 확인
            assertForbidden(() -> lessonService.search(UUID.randomUUID()), Permissions.LESSON_READ);
        }

        private String contentUrl(UUID classId) {
            return lessonService.search(classId).getFirst().getContentUrl();
        }

        private UUID classWithLesson(ClassStatus status) {
            UUID classId = courseClass(status).getId();
            LessonEntity lesson = lesson(classId, 1);
            when(lessonMapper.selectListByClassId(classId)).thenReturn(List.of(lesson));
            return classId;
        }
    }

    @Nested
    @DisplayName("차시 등록")
    class Create {

        @Test
        void 준비_상태와_모집_중인_차수에_차시를_등록한다() {
            for (ClassStatus status : List.of(ClassStatus.DRAFT, ClassStatus.OPEN)) {
                //1. 차시명의 앞뒤에 공백이 있는 요청으로 등록
                UUID classId = courseClass(status).getId();
                LessonCreateRequest request = createRequest(3);
                request.setTitle(" 3강 ");
                LessonCreateResponse response = lessonService.create(classId, request);

                //2. 요청의 값이 그 차수의 차시로 저장되었는지 확인
                LessonEntity saved = savedLessons(status == ClassStatus.DRAFT ? 1 : 2).getLast();
                assertThat(saved.getClassId()).isEqualTo(classId);
                assertThat(saved.getTitle()).isEqualTo("3강");
                assertThat(saved.getSortOrder()).isEqualTo(3);
                assertThat(saved.getDurationSec()).isEqualTo(600);
                assertThat(saved.getContentUrl()).isEqualTo("/3.mp4");

                //3. ID와 생성 일시가 채워지고 수정 일시가 생성 일시와 같은지 확인
                assertThat(saved.getId()).isNotNull();
                assertThat(saved.getCreatedAt()).isNotNull();
                assertThat(saved.getUpdatedAt()).isEqualTo(saved.getCreatedAt());

                //4. 저장한 차시의 ID를 반환하는지 확인
                assertThat(response.getLessonId()).isEqualTo(saved.getId());
            }
        }

        @Test
        void 운영자는_운영하는_차수에_등록한다() {
            //1. 운영자로 지정된 차수에 등록되는지 확인
            login(Roles.COURSE_OPERATOR);
            UUID classId = courseClass(ClassStatus.DRAFT).getId();
            assign(classId, ClassStaffRole.OPERATOR);
            lessonService.create(classId, createRequest(1));
            savedLessons(1);
        }

        @Test
        void 콘텐츠_경로가_누락된_경우_null로_저장한다() {
            //1. 콘텐츠 경로가 누락된 요청으로 등록하면 null로 저장되는지 확인
            LessonCreateRequest request = createRequest(1);
            request.setContentUrl(null);
            lessonService.create(courseClass(ClassStatus.DRAFT).getId(), request);
            assertThat(savedLessons(1).getFirst().getContentUrl()).isNull();
        }

        @Test
        void 정렬_순서가_중복되면_등록할_수_없다() {
            //1. 이미 사용 중인 정렬 순서로 등록하면 오류를 반환하는지 확인
            UUID classId = courseClass(ClassStatus.DRAFT).getId();
            when(lessonMapper.existsBySortOrder(classId, 1)).thenReturn(true);
            assertViolations(() -> lessonService.create(classId, createRequest(1)),
                    tuple("sortOrder", CommonErrorCode.COMMON_DUPLICATE_VALUE));
            verify(lessonMapper, never()).insert(any());
        }

        @Test
        void 마감된_차수에는_등록할_수_없다() {
            //1. 마감된 차수에 등록하면 오류를 반환하는지 확인
            UUID classId = courseClass(ClassStatus.CLOSED).getId();
            assertRejected(() -> lessonService.create(classId, createRequest(1)), "classId", classId);
            verify(lessonMapper, never()).insert(any());
        }

        @Test
        void 필수_항목이_누락되거나_값이_허용_범위를_벗어나면_등록할_수_없다() {
            //1. 빈 요청이면 필수 항목마다 입력 오류를 반환하는지 확인
            UUID classId = courseClass(ClassStatus.DRAFT).getId();
            assertInvalid(() -> lessonService.create(classId, new LessonCreateRequest()), "create.request.title",
                    "create.request.sortOrder", "create.request.durationSec");

            //2. 길이와 범위를 벗어난 값이면 입력 오류를 반환하는지 확인
            LessonCreateRequest range = new LessonCreateRequest();
            range.setTitle("가".repeat(201));
            range.setSortOrder(0);
            range.setDurationSec(0);
            range.setContentUrl("a".repeat(501));
            assertInvalid(() -> lessonService.create(classId, range), "create.request.title",
                    "create.request.sortOrder", "create.request.durationSec", "create.request.contentUrl");

            //3. 공백뿐인 차시명도 오류를 반환하는지 확인
            LessonCreateRequest blank = createRequest(1);
            blank.setTitle(" ");
            assertInvalid(() -> lessonService.create(classId, blank), "create.request.title");
            verify(lessonMapper, never()).insert(any());
        }

        @Test
        void 범위_밖의_차수는_없는_차수와_같은_404이다() {
            //1. 담당하지 않거나 강사로만 지정된 차수, 없는 차수가 모두 404인지 확인
            assertOutOfScopeNotFound(classId -> lessonService.create(classId, createRequest(1)));
        }

        @Test
        void 등록_권한이_없으면_입력_오류가_있어도_403이다() {
            //1. 등록 권한이 없는 사용자로 로그인
            loginWithout(Permissions.LESSON_CREATE);

            //2. 빈 요청으로 등록해도 403인지 확인
            assertForbidden(() -> lessonService.create(UUID.randomUUID(), new LessonCreateRequest()),
                    Permissions.LESSON_CREATE);
        }
    }

    @Nested
    @DisplayName("차시 수정")
    class Update {

        @Test
        void 차시의_모든_필드를_수정한다() {
            //1. 모집 중인 차수의 차시 준비
            UUID classId = courseClass(ClassStatus.OPEN).getId();
            LessonEntity lesson = lesson(classId, 1);
            Instant updatedAt = lesson.getUpdatedAt();

            //2. 모든 필드를 변경하고 콘텐츠 경로가 누락된 요청으로 수정
            LessonUpdateRequest request = updateRequest();
            request.setTitle(" 변경한 차시 ");
            request.setSortOrder(5);
            request.setDurationSec(900);
            request.setContentUrl(null);
            LessonResponse response = lessonService.update(classId, lesson.getId(), request);

            //3. 변경한 값과 수정 일시를 저장했는지 확인. 누락된 콘텐츠 경로는 null이다
            verify(lessonMapper).update(lesson);
            assertThat(lesson.getTitle()).isEqualTo("변경한 차시");
            assertThat(lesson.getSortOrder()).isEqualTo(5);
            assertThat(lesson.getDurationSec()).isEqualTo(900);
            assertThat(lesson.getContentUrl()).isNull();
            assertThat(lesson.getUpdatedAt()).isAfter(updatedAt);

            //4. 수정한 차시를 반환하는지 확인
            assertThat(response.getId()).isEqualTo(lesson.getId());
            assertThat(response.getTitle()).isEqualTo("변경한 차시");
            assertThat(response.getSortOrder()).isEqualTo(5);
        }

        @Test
        void 정렬_순서를_변경하지_않으면_중복으로_판단하지_않는다() {
            //1. 자기 정렬 순서가 사용 중인 차시를 같은 순서로 수정하면 저장되는지 확인
            UUID classId = courseClass(ClassStatus.OPEN).getId();
            LessonEntity lesson = lesson(classId, 1);
            when(lessonMapper.existsBySortOrder(classId, 1)).thenReturn(true);
            lessonService.update(classId, lesson.getId(), updateRequest());
            verify(lessonMapper).update(lesson);
        }

        @Test
        void 다른_차시의_정렬_순서로_변경할_수_없다() {
            //1. 다른 차시가 사용 중인 순서로 변경하면 오류를 반환하는지 확인
            UUID classId = courseClass(ClassStatus.OPEN).getId();
            LessonEntity lesson = lesson(classId, 1);
            when(lessonMapper.existsBySortOrder(classId, 2)).thenReturn(true);
            LessonUpdateRequest request = updateRequest();
            request.setSortOrder(2);
            assertViolations(() -> lessonService.update(classId, lesson.getId(), request),
                    tuple("sortOrder", CommonErrorCode.COMMON_DUPLICATE_VALUE));
            verify(lessonMapper, never()).update(any());
        }

        @Test
        void 진도_기록이_있는_차시는_재생_시간만_변경할_수_없다() {
            //1. 진도 기록이 있는 차시 준비
            UUID classId = courseClass(ClassStatus.OPEN).getId();
            LessonEntity lesson = lesson(classId, 1);
            when(lessonProgressMapper.existsByLessonId(lesson.getId())).thenReturn(true);

            //2. 재생 시간을 변경하면 오류를 반환하는지 확인
            LessonUpdateRequest duration = updateRequest();
            duration.setDurationSec(601);
            assertRejected(() -> lessonService.update(classId, lesson.getId(), duration), "lessonId", lesson.getId());
            verify(lessonMapper, never()).update(any());

            //3. 재생 시간이 같으면 나머지는 수정되는지 확인
            LessonUpdateRequest title = updateRequest();
            title.setTitle("변경한 차시");
            lessonService.update(classId, lesson.getId(), title);
            assertThat(lesson.getTitle()).isEqualTo("변경한 차시");
        }

        @Test
        void 마감된_차수의_차시는_수정할_수_없다() {
            //1. 마감된 차수의 차시를 수정하면 오류를 반환하는지 확인
            UUID classId = courseClass(ClassStatus.CLOSED).getId();
            UUID lessonId = lesson(classId, 1).getId();
            assertRejected(() -> lessonService.update(classId, lessonId, updateRequest()), "classId", classId);
            verify(lessonMapper, never()).update(any());
        }

        @Test
        void 필수_항목이_누락되거나_값이_허용_범위를_벗어나면_수정할_수_없다() {
            //1. 빈 요청이면 필수 항목마다 입력 오류를 반환하는지 확인
            UUID classId = courseClass(ClassStatus.OPEN).getId();
            UUID lessonId = lesson(classId, 1).getId();
            assertInvalid(() -> lessonService.update(classId, lessonId, new LessonUpdateRequest()),
                    "update.request.title", "update.request.sortOrder", "update.request.durationSec");

            //2. 길이와 범위를 벗어난 값이면 입력 오류를 반환하는지 확인
            LessonUpdateRequest range = new LessonUpdateRequest();
            range.setTitle("가".repeat(201));
            range.setSortOrder(0);
            range.setDurationSec(0);
            range.setContentUrl("a".repeat(501));
            assertInvalid(() -> lessonService.update(classId, lessonId, range), "update.request.title",
                    "update.request.sortOrder", "update.request.durationSec", "update.request.contentUrl");
            verify(lessonMapper, never()).update(any());
        }

        @Test
        void 다른_차수의_차시는_없는_차시와_같은_404이다() {
            //1. 다른 차수의 차시와 없는 차시, 수정하기 전에 삭제된 차시가 모두 404인지 확인
            UUID classId = courseClass(ClassStatus.OPEN).getId();
            UUID other = lesson(UUID.randomUUID(), 1).getId();
            assertNotFound(() -> lessonService.update(classId, other, updateRequest()), "lessonId", other);
            UUID missing = UUID.randomUUID();
            assertNotFound(() -> lessonService.update(classId, missing, updateRequest()), "lessonId", missing);
            verify(lessonMapper, never()).update(any());
            UUID deleted = lesson(classId, 1).getId();
            when(lessonMapper.update(any())).thenReturn(0);
            assertNotFound(() -> lessonService.update(classId, deleted, updateRequest()), "lessonId", deleted);
        }

        @Test
        void 범위_밖의_차수는_없는_차수와_같은_404이다() {
            //1. 담당하지 않거나 강사로만 지정된 차수, 없는 차수가 모두 404인지 확인
            assertOutOfScopeNotFound(
                    classId -> lessonService.update(classId, lesson(classId, 1).getId(), updateRequest()));
        }

        @Test
        void 수정_권한이_없으면_403이다() {
            //1. 수정 권한이 없는 사용자로 로그인
            loginWithout(Permissions.LESSON_UPDATE);

            //2. 수정하면 403인지 확인
            assertForbidden(
                    () -> lessonService.update(UUID.randomUUID(), UUID.randomUUID(), new LessonUpdateRequest()),
                    Permissions.LESSON_UPDATE);
        }
    }

    @Nested
    @DisplayName("차시 삭제")
    class Delete {

        @Test
        void 진도_기록이_없는_차시를_삭제한다() {
            //1. 준비 상태와 모집 중인 차수의 차시가 삭제되는지 확인
            for (ClassStatus status : List.of(ClassStatus.DRAFT, ClassStatus.OPEN)) {
                UUID classId = courseClass(status).getId();
                UUID lessonId = lesson(classId, 1).getId();
                lessonService.delete(classId, lessonId);
                verify(lessonMapper).delete(lessonId);
            }
        }

        @Test
        void 진도_기록이_있는_차시는_삭제할_수_없다() {
            //1. 진도 기록이 있는 차시를 삭제하면 오류를 반환하는지 확인
            UUID classId = courseClass(ClassStatus.OPEN).getId();
            UUID lessonId = lesson(classId, 1).getId();
            when(lessonProgressMapper.existsByLessonId(lessonId)).thenReturn(true);
            assertRejected(() -> lessonService.delete(classId, lessonId), "lessonId", lessonId);
            verify(lessonMapper, never()).delete(any());
        }

        @Test
        void 마감된_차수의_차시는_삭제할_수_없다() {
            //1. 마감된 차수의 차시를 삭제하면 오류를 반환하는지 확인
            UUID classId = courseClass(ClassStatus.CLOSED).getId();
            UUID lessonId = lesson(classId, 1).getId();
            assertRejected(() -> lessonService.delete(classId, lessonId), "classId", classId);
            verify(lessonMapper, never()).delete(any());
        }

        @Test
        void 다른_차수의_차시는_없는_차시와_같은_404이다() {
            //1. 다른 차수의 차시와 없는 차시, 먼저 삭제된 차시가 모두 404인지 확인
            UUID classId = courseClass(ClassStatus.OPEN).getId();
            UUID other = lesson(UUID.randomUUID(), 1).getId();
            assertNotFound(() -> lessonService.delete(classId, other), "lessonId", other);
            UUID missing = UUID.randomUUID();
            assertNotFound(() -> lessonService.delete(classId, missing), "lessonId", missing);
            verify(lessonMapper, never()).delete(any());
            UUID deleted = lesson(classId, 1).getId();
            when(lessonMapper.delete(deleted)).thenReturn(0);
            assertNotFound(() -> lessonService.delete(classId, deleted), "lessonId", deleted);
        }

        @Test
        void 범위_밖의_차수는_없는_차수와_같은_404이다() {
            //1. 담당하지 않거나 강사로만 지정된 차수, 없는 차수가 모두 404인지 확인
            assertOutOfScopeNotFound(classId -> lessonService.delete(classId, lesson(classId, 1).getId()));
        }

        @Test
        void 삭제_권한이_없으면_403이다() {
            //1. 삭제 권한이 없는 사용자로 로그인
            loginWithout(Permissions.LESSON_DELETE);

            //2. 삭제하면 403인지 확인
            assertForbidden(() -> lessonService.delete(UUID.randomUUID(), UUID.randomUUID()),
                    Permissions.LESSON_DELETE);
        }
    }

    @Nested
    @DisplayName("차시 일괄 가져오기")
    class ImportFile {

        @Test
        void 검증만_하면_행_수를_반환하고_저장하지_않는다() {
            //1. 유효한 두 행의 파일을 검증만 하거나 모드를 선택하지 않고 가져오기
            UUID classId = courseClass(ClassStatus.DRAFT).getId();
            for (String mode : new String[] { "validate", null }) {
                ImportResult result = lessonService.importFile(classId,
                        importRequest(mode, "1강,1,600,/1.mp4", "2강,2,300,"));

                //2. 행 수가 담기고 생성 건수는 없는지 확인
                assertThat(result.getMode()).isEqualTo(ImportMode.VALIDATE);
                assertThat(result.getTotalRows()).isEqualTo(2);
                assertThat(result.getValidRows()).isEqualTo(2);
                assertThat(result.getErrorRows()).isZero();
                assertThat(result.getErrors()).isEmpty();
                assertThat(result.getCreatedCount()).isNull();
            }

            //3. 저장하지 않았는지 확인
            verify(lessonMapper, never()).insert(any());
        }

        @Test
        void 저장하면_행마다_차시를_등록한다() {
            //1. 유효한 두 행의 파일을 저장
            UUID classId = courseClass(ClassStatus.DRAFT).getId();
            ImportResult result = lessonService.importFile(classId,
                    importRequest("commit", "1강,1,600,/1.mp4", "2강,2,300,"));

            //2. 행마다 그 차수의 차시로 저장했는지 확인. 빈 콘텐츠 경로는 null이다
            List<LessonEntity> saved = savedLessons(2);
            assertThat(saved)
                    .extracting(LessonEntity::getClassId, LessonEntity::getTitle, LessonEntity::getSortOrder,
                            LessonEntity::getDurationSec, LessonEntity::getContentUrl)
                    .containsExactly(tuple(classId, "1강", 1, 600, "/1.mp4"), tuple(classId, "2강", 2, 300, null));

            //3. 행마다 새 ID와 생성 일시가 채워지고 수정 일시가 생성 일시와 같은지 확인
            assertThat(saved).extracting(LessonEntity::getId).doesNotContainNull().doesNotHaveDuplicates();
            assertThat(saved).allSatisfy(lesson -> {
                assertThat(lesson.getCreatedAt()).isNotNull();
                assertThat(lesson.getUpdatedAt()).isEqualTo(lesson.getCreatedAt());
            });

            //4. 생성한 건수가 담겼는지 확인
            assertThat(result.getMode()).isEqualTo(ImportMode.COMMIT);
            assertThat(result.getTotalRows()).isEqualTo(2);
            assertThat(result.getCreatedCount()).isEqualTo(2);
        }

        @Test
        void 오류_행을_행_번호와_필드와_사유와_함께_반환한다() {
            //1. 유효한 행 사이에 오류 행이 있는 파일을 검증
            ImportResult result = lessonService.importFile(courseClass(ClassStatus.DRAFT).getId(),
                    importRequest("validate", "1강,1,600,", ",0,abc,", "3강,3,600,",
                            "가".repeat(201) + ",,1.5," + "a".repeat(501)));

            //2. 오류가 있는 행만 오류 행으로 세는지 확인
            assertThat(result.getTotalRows()).isEqualTo(4);
            assertThat(result.getValidRows()).isEqualTo(2);
            assertThat(result.getErrorRows()).isEqualTo(2);

            //3. 행 번호는 열 이름 다음 행이 1이고 위반마다 필드가 담겼는지 확인
            assertThat(result.getErrors()).extracting(RowError::getRow, RowError::getField)
                    .containsExactly(tuple(2, "durationSec"), tuple(2, "sortOrder"), tuple(2, "title"),
                            tuple(4, "contentUrl"), tuple(4, "durationSec"), tuple(4, "sortOrder"),
                            tuple(4, "title"));

            //4. 사유가 메시지 파일의 문장이고 허용하는 값이 채워졌는지 확인
            assertThat(result.getErrors()).extracting(RowError::getReason)
                    .allMatch(reason -> !reason.isBlank() && !reason.contains("error.") && !reason.contains("{"));
            assertThat(result.getErrors().getLast().getReason()).contains("200");
        }

        @Test
        void 이미_있거나_파일_안에서_중복된_정렬_순서의_행은_오류_행이다() {
            //1. 정렬 순서 1을 사용하는 차시가 있는 차수 준비
            UUID classId = courseClass(ClassStatus.DRAFT).getId();
            LessonEntity existing = lesson(classId, 1);
            when(lessonMapper.selectListByClassId(classId)).thenReturn(List.of(existing));

            //2. 이미 있는 순서와 파일 안에서 중복된 순서가 있는 파일을 검증
            ImportResult result = lessonService.importFile(classId,
                    importRequest("validate", "가,1,600,", "나,2,600,", "다,2,600,"));

            //3. 이미 사용 중인 행과 중복된 뒤의 행이 오류 행인지 확인
            assertThat(result.getErrors()).extracting(RowError::getRow, RowError::getField)
                    .containsExactly(tuple(1, "sortOrder"), tuple(3, "sortOrder"));
        }

        @Test
        void 오류_행이_하나라도_있으면_저장하지_않는다() {
            //1. 두 번째 행이 올바르지 않은 파일을 저장하면 행 번호가 붙은 오류를 반환하는지 확인
            UUID classId = courseClass(ClassStatus.DRAFT).getId();
            assertViolations(
                    () -> lessonService.importFile(classId,
                            importRequest("commit", "1강,1,600,", ",1,abc,")),
                    tuple("rows[2].durationSec", CommonErrorCode.COMMON_TYPE_MISMATCH),
                    tuple("rows[2].title", CommonErrorCode.COMMON_NOT_BLANK),
                    tuple("rows[2].sortOrder", CommonErrorCode.COMMON_DUPLICATE_VALUE));

            //2. 유효한 행도 저장하지 않았는지 확인
            verify(lessonMapper, never()).insert(any());
        }

        @Test
        void 파일이_누락되거나_모드가_올바르지_않으면_오류를_반환한다() {
            //1. 파일이 누락된 요청이면 오류를 반환하는지 확인
            UUID classId = courseClass(ClassStatus.DRAFT).getId();
            LessonImportRequest noFile = new LessonImportRequest();
            assertViolationFields(() -> lessonService.importFile(classId, noFile), "file");

            //2. 정해진 모드가 아니면 오류를 반환하는지 확인
            assertViolationFields(() -> lessonService.importFile(classId, importRequest("save", "1강,1,600,")),
                    "mode");
            verify(lessonMapper, never()).insert(any());
        }

        @Test
        void 준비_상태가_아닌_차수에는_가져올_수_없다() {
            //1. 모집 중이거나 마감된 차수에 가져오면 오류를 반환하는지 확인
            for (ClassStatus status : List.of(ClassStatus.OPEN, ClassStatus.CLOSED)) {
                UUID classId = courseClass(status).getId();
                assertRejected(() -> lessonService.importFile(classId, importRequest("commit", "1강,1,600,")),
                        "classId", classId);
            }
            verify(lessonMapper, never()).insert(any());
        }

        @Test
        void 범위_밖의_차수는_없는_차수와_같은_404이다() {
            //1. 담당하지 않거나 강사로만 지정된 차수, 없는 차수가 모두 404인지 확인
            assertOutOfScopeNotFound(
                    classId -> lessonService.importFile(classId, importRequest("commit", "1강,1,600,")));
        }

        @Test
        void 가져오기_권한이_없으면_403이다() {
            //1. 가져오기 권한이 없는 사용자로 로그인
            loginWithout(Permissions.LESSON_IMPORT);

            //2. 가져오면 403인지 확인
            assertForbidden(() -> lessonService.importFile(UUID.randomUUID(), new LessonImportRequest()),
                    Permissions.LESSON_IMPORT);
        }
    }

    private static LessonImportRequest importRequest(String mode, String... rows) {
        String content = "title,sortOrder,durationSec,contentUrl\n" + String.join("\n", rows) + "\n";
        LessonImportRequest request = new LessonImportRequest();
        request.setFile(new MockMultipartFile("file", "lessons.csv", "text/csv",
                content.getBytes(StandardCharsets.UTF_8)));
        request.setMode(mode);
        return request;
    }

    /** 담당하지 않거나 강사로만 지정된 차수는 없는 차수와 같은 404이다. */
    private void assertOutOfScopeNotFound(Consumer<UUID> call) {
        login(Roles.COURSE_OPERATOR);
        UUID notAssigned = courseClass(ClassStatus.DRAFT).getId();
        UUID teaching = courseClass(ClassStatus.DRAFT).getId();
        assign(teaching, ClassStaffRole.INSTRUCTOR);
        for (UUID classId : List.of(notAssigned, teaching, UUID.randomUUID())) {
            assertNotFound(() -> call.accept(classId), "classId", classId);
        }
        verify(lessonMapper, never()).insert(any());
        verify(lessonMapper, never()).update(any());
        verify(lessonMapper, never()).delete(any());
    }

    private static void assertNotFound(ThrowingCallable call, String idName, UUID id) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ApiException.class, e -> {
            assertThat(e.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
            assertThat(e.getDetails()).containsExactly(Map.entry(idName, id));
        });
    }

    /** 지금의 상태에서는 할 수 없는 요청의 오류 */
    private static void assertRejected(ThrowingCallable call, String idName, UUID id) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ApiException.class, e -> {
            assertThat(e.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
            assertThat(e.getCode()).isEqualTo(CommonErrorCode.COMMON_INVALID_STATE);
            assertThat(e.getDetails()).containsEntry(idName, id);
        });
    }

    /** 요청 객체의 검증에서 난 입력 오류 */
    private static void assertInvalid(ThrowingCallable call, String... paths) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ConstraintViolationException.class,
                e -> assertThat(e.getConstraintViolations()).extracting(v -> v.getPropertyPath().toString())
                        .containsExactlyInAnyOrder(paths));
    }

    /** Service의 본문에서 난 입력 오류. 위반은 필드와 사유 코드이다. */
    private static void assertViolations(ThrowingCallable call, Tuple... violations) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ApiException.class, e -> {
            assertThat(e.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
            assertThat(e.getCode()).isEqualTo(CommonErrorCode.COMMON_VALIDATION_FAILED);
            assertThat(e.getViolations()).extracting(FieldViolation::field, FieldViolation::reason)
                    .containsExactly(violations);
        });
    }

    private static void assertViolationFields(ThrowingCallable call, String... fields) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ApiException.class,
                e -> assertThat(e.getViolations()).extracting(FieldViolation::field).containsExactly(fields));
    }

    private static void assertForbidden(ThrowingCallable call, String permission) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ApiException.class, e -> {
            assertThat(e.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
            assertThat(e.getCode()).isEqualTo(CommonErrorCode.COMMON_FORBIDDEN);
            assertThat(e.getDetails()).containsEntry("permission", permission);
        });
    }

    /** 매퍼에 저장한 차시 */
    private List<LessonEntity> savedLessons(int count) {
        ArgumentCaptor<LessonEntity> lessons = ArgumentCaptor.forClass(LessonEntity.class);
        verify(lessonMapper, times(count)).insert(lessons.capture());
        return lessons.getAllValues();
    }

    private ClassEntity courseClass(ClassStatus status) {
        ClassEntity courseClass = new ClassEntity();
        courseClass.setId(UuidV7.next());
        courseClass.setStatus(status);
        when(classMapper.selectById(courseClass.getId())).thenReturn(courseClass);
        return courseClass;
    }

    /** 재생 시간이 600초인 차시를 준비한다. */
    private LessonEntity lesson(UUID classId, int sortOrder) {
        LessonEntity lesson = new LessonEntity();
        lesson.setId(UuidV7.next());
        lesson.setClassId(classId);
        lesson.setTitle(sortOrder + "강");
        lesson.setSortOrder(sortOrder);
        lesson.setDurationSec(600);
        lesson.setContentUrl("/" + sortOrder + ".mp4");
        lesson.setUpdatedAt(Instant.parse("2026-01-01T00:00:00Z"));
        when(lessonMapper.selectById(lesson.getId())).thenReturn(lesson);
        return lesson;
    }

    private static LessonCreateRequest createRequest(int sortOrder) {
        LessonCreateRequest request = new LessonCreateRequest();
        request.setTitle(sortOrder + "강");
        request.setSortOrder(sortOrder);
        request.setDurationSec(600);
        request.setContentUrl("/" + sortOrder + ".mp4");
        return request;
    }

    /** 정렬 순서가 1인 차시와 같은 값의 수정 요청 */
    private static LessonUpdateRequest updateRequest() {
        LessonUpdateRequest request = new LessonUpdateRequest();
        request.setTitle("1강");
        request.setSortOrder(1);
        request.setDurationSec(600);
        request.setContentUrl("/1.mp4");
        return request;
    }

    /** 현재 사용자를 그 차수의 담당자로 지정한다. */
    private void assign(UUID classId, ClassStaffRole staffRole) {
        when(classMapper.existsStaff(classId, CURRENT_USER_ID, staffRole)).thenReturn(true);
    }

    /** 차시의 권한을 모두 가진 사용자로 로그인한다. 역할은 다룰 수 있는 범위만 정한다. */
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
