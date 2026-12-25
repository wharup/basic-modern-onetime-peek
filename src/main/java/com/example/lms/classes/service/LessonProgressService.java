package com.example.lms.classes.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import com.example.lms.classes.common.ClassExceptions;
import com.example.lms.classes.common.EnrollmentExceptions;
import com.example.lms.classes.common.LearningActivityEvent;
import com.example.lms.classes.common.LessonExceptions;
import com.example.lms.classes.common.LessonProgressPermissions;
import com.example.lms.classes.repository.ClassMapper;
import com.example.lms.classes.repository.EnrollmentMapper;
import com.example.lms.classes.repository.LessonMapper;
import com.example.lms.classes.repository.LessonProgressMapper;
import com.example.lms.classes.repository.dto.ClassEntity;
import com.example.lms.classes.repository.dto.EnrollmentEntity;
import com.example.lms.classes.repository.dto.LessonEntity;
import com.example.lms.classes.repository.dto.LessonProgressEntity;
import com.example.lms.classes.repository.dto.LessonProgressExportEntity;
import com.example.lms.classes.service.dto.LessonProgressExportRequest;
import com.example.lms.classes.service.dto.LessonProgressResponse;
import com.example.lms.classes.service.dto.LessonProgressUpdateRequest;
import com.example.lms.classes.service.dto.LessonProgressUpdateResponse;
import com.example.lms.common.file.CsvUtil;
import com.example.lms.common.file.ExportFile;
import com.example.lms.common.paging.PageQuery;
import com.example.lms.common.util.UuidV7;
import com.example.lms.security.RequirePermission;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;

/**
 * 차시 진도. 학습자가 재생 중에 진도를 저장하고 차시별 진도를 조회한다. 차수의 진도를 파일로 추출하는 일도 맡는다. 시청 시간의 계산은
 * {@link WatchTimeCalculator}가 하고, 수료 판정은 이벤트를 받은 completion 모듈이 한다.
 */
@Service
@Validated
@RequiredArgsConstructor
@Transactional
public class LessonProgressService {

    private static final List<String> EXPORT_HEADER = List.of("enrollmentId", "userName", "email", "status",
            "progressRate", "lessonOrder", "lessonTitle", "durationSec", "watchedSec", "completed", "completedAt");

    private final LessonProgressMapper lessonProgressMapper;
    private final EnrollmentMapper enrollmentMapper;
    private final LessonMapper lessonMapper;
    private final ClassMapper classMapper;
    private final EnrollmentAccessChecker accessChecker;
    private final ClassAccessChecker classAccessChecker;
    private final ApplicationEventPublisher eventPublisher;

    /** 차수의 모든 차시를 정렬 순서대로 조회한다. 수강 상태는 확인하지 않으므로 수료하거나 취소된 뒤에도 조회한다. */
    @RequirePermission(LessonProgressPermissions.READ)
    @Transactional(readOnly = true)
    public List<LessonProgressResponse> search(@NotNull UUID enrollmentId) {
        //1. 조회 및 접근 제어
        EnrollmentEntity enrollment = findEnrollmentOrThrow(enrollmentId);
        if (!accessChecker.canRead(enrollment)) {
            throw EnrollmentExceptions.notFound(enrollmentId);
        }

        //2. 차시와 진도 조회
        List<LessonEntity> lessons = lessonMapper.selectListByClassId(enrollment.getClassId());
        Map<UUID, LessonProgressEntity> progressByLessonId = lessonProgressMapper
                .selectListByEnrollmentId(enrollmentId).stream()
                .collect(Collectors.toMap(LessonProgressEntity::getLessonId, Function.identity()));

        //3. 응답 생성 및 반환
        return lessons.stream().map(lesson -> toResponse(lesson, progressByLessonId.get(lesson.getId()))).toList();
    }

    /** @param progress 진도 기록. 없으면 null이고 시청하지 않은 것으로 응답한다 */
    private static LessonProgressResponse toResponse(LessonEntity lesson, LessonProgressEntity progress) {
        LessonProgressResponse response = new LessonProgressResponse();
        response.setLessonId(lesson.getId());
        response.setTitle(lesson.getTitle());
        response.setSortOrder(lesson.getSortOrder());
        response.setDurationSec(lesson.getDurationSec());
        if (progress != null) {
            response.setLastPositionSec(progress.getLastPositionSec());
            response.setWatchedSec(progress.getWatchedSec());
            response.setCompleted(progress.isCompleted());
            response.setCompletedAt(progress.getCompletedAt());
        }
        return response;
    }

    /**
     * 재생 위치를 저장하고 직전 저장부터 실제로 시청한 구간을 시청 시간에 더한다. 첫 저장은 위치만 저장한다. 직전 저장에서 5초가 지나지
     * 않았으면 저장하지 않고 저장되어 있는 값을 응답한다. 시청으로 인정하지 않는 이동(건너뛰기, 되감기, 30초를 초과한 공백)도 위치는
     * 저장한다. 차시가 완료되면 수강 건의 진도율을 갱신한다.
     */
    @RequirePermission(LessonProgressPermissions.UPDATE)
    public LessonProgressUpdateResponse update(@NotNull UUID enrollmentId, @NotNull UUID lessonId,
            @Valid LessonProgressUpdateRequest request) {
        //1. 조회 및 접근 제어
        EnrollmentEntity enrollment = findEnrollmentOrThrow(enrollmentId);
        if (!accessChecker.canWrite(enrollment)) {
            throw EnrollmentExceptions.notFound(enrollmentId);
        }
        LessonEntity lesson = findLessonOrThrow(enrollment.getClassId(), lessonId);

        //2. 요청 검증
        if (!enrollment.isEnrolled()) {
            throw EnrollmentExceptions.notEnrolled(enrollmentId);
        }
        if (request.getPositionSec() > lesson.getDurationSec()) {
            throw LessonExceptions.positionExceeded(request.getPositionSec(), lesson.getDurationSec());
        }

        //3. 진도 저장
        //3.1 첫 저장. 같은 차시의 첫 저장이 겹쳐 이미 저장되었으면 0이고 아래로 이어진다
        Instant now = Instant.now();
        LessonProgressEntity created = createProgress(enrollmentId, lessonId, request, now);
        if (lessonProgressMapper.insert(created) == 1) {
            return toUpdateResponse(created, enrollment.getProgressRate());
        }
        //3.2 진도 잠금
        LessonProgressEntity progress = lessonProgressMapper.selectForUpdate(enrollmentId, lessonId);
        if (WatchTimeCalculator.isTooSoon(progress.getLastHeartbeatAt(), now)) {
            return toUpdateResponse(progress, enrollment.getProgressRate());
        }
        //3.3 시청 시간과 위치 저장
        boolean completedBefore = progress.isCompleted();
        update(request, progress, lesson, now);
        if (completedBefore || !progress.isCompleted()) {
            return toUpdateResponse(progress, enrollment.getProgressRate());
        }

        //4. 진도율 갱신. 차시가 새로 완료된 때만 한다
        BigDecimal progressRate = updateProgressRate(enrollment, now);

        //5. 수료 판정 요청
        eventPublisher.publishEvent(new LearningActivityEvent(enrollmentId));

        //6. 응답 생성 및 반환
        return toUpdateResponse(progress, progressRate);
    }

    private static LessonProgressEntity createProgress(UUID enrollmentId, UUID lessonId,
            LessonProgressUpdateRequest request, Instant now) {
        LessonProgressEntity progress = new LessonProgressEntity();
        progress.setId(UuidV7.next());
        progress.setEnrollmentId(enrollmentId);
        progress.setLessonId(lessonId);
        progress.setLastPositionSec(request.getPositionSec());
        progress.setWatchedMap(new byte[0]);
        progress.setLastHeartbeatAt(now);
        progress.setCreatedAt(now);
        progress.setUpdatedAt(now);
        return progress;
    }

    /** 한 번 완료된 차시는 되돌리지 않고 완료 일시도 유지한다. */
    private void update(LessonProgressUpdateRequest request, LessonProgressEntity progress, LessonEntity lesson,
            Instant now) {
        int fromSec = progress.getLastPositionSec();
        int toSec = request.getPositionSec();
        if (WatchTimeCalculator.isWatched(progress.getLastHeartbeatAt(), now, fromSec, toSec,
                request.getPlaybackRate())) {
            progress.setWatchedMap(WatchTimeCalculator.mark(progress.getWatchedMap(), fromSec, toSec));
            progress.setWatchedSec(WatchTimeCalculator.countWatchedSec(progress.getWatchedMap()));
        }
        if (!progress.isCompleted()
                && WatchTimeCalculator.isCompleted(progress.getWatchedSec(), lesson.getDurationSec())) {
            progress.setCompleted(true);
            progress.setCompletedAt(now);
        }
        progress.setLastPositionSec(toSec);
        progress.setLastHeartbeatAt(now);
        progress.setUpdatedAt(now);
        lessonProgressMapper.update(progress);
    }

    private BigDecimal updateProgressRate(EnrollmentEntity enrollment, Instant now) {
        BigDecimal progressRate = WatchTimeCalculator.toProgressRate(
                lessonProgressMapper.selectCompletedCount(enrollment.getId()),
                lessonMapper.selectCountByClassId(enrollment.getClassId()));
        enrollmentMapper.updateProgressRate(enrollment.getId(), progressRate, now);
        return progressRate;
    }

    private static LessonProgressUpdateResponse toUpdateResponse(LessonProgressEntity progress,
            BigDecimal progressRate) {
        LessonProgressUpdateResponse response = new LessonProgressUpdateResponse();
        response.setLastPositionSec(progress.getLastPositionSec());
        response.setWatchedSec(progress.getWatchedSec());
        response.setCompleted(progress.isCompleted());
        response.setProgressRate(progressRate);
        return response;
    }

    /** 승인된 적이 있는 수강 건과 차시마다 한 행으로 추출한다. 진도 기록이 없는 차시도 포함한다. */
    @RequirePermission(LessonProgressPermissions.EXPORT)
    @Transactional(readOnly = true)
    public ExportFile exportByClass(@NotNull UUID classId, @Valid LessonProgressExportRequest request) {
        //1. 조회 및 접근 제어
        if (!classAccessChecker.canManage(findClassOrThrow(classId))) {
            throw ClassExceptions.notFound(classId);
        }

        //2. 검색
        List<LessonProgressExportEntity> progresses = lessonProgressMapper.selectExportList(classId,
                PageQuery.forExport());

        //3. 파일 생성 및 반환
        List<List<Object>> rows = progresses.stream().map(LessonProgressService::toExportRow).toList();
        return CsvUtil.toExportFile(request.getFormat(), "lesson-progresses", EXPORT_HEADER, rows);
    }

    /** {@link #EXPORT_HEADER}와 같은 순서의 값. */
    private static List<Object> toExportRow(LessonProgressExportEntity progress) {
        return Arrays.asList(progress.getEnrollmentId(), progress.getUserName(), progress.getEmail(),
                progress.getStatus(), progress.getProgressRate(), progress.getLessonOrder(),
                progress.getLessonTitle(), progress.getDurationSec(), progress.getWatchedSec(),
                progress.isCompleted(), progress.getCompletedAt());
    }

    private ClassEntity findClassOrThrow(UUID classId) {
        ClassEntity courseClass = classMapper.selectById(classId);
        if (courseClass == null) {
            throw ClassExceptions.notFound(classId);
        }
        return courseClass;
    }

    private EnrollmentEntity findEnrollmentOrThrow(UUID enrollmentId) {
        EnrollmentEntity enrollment = enrollmentMapper.selectById(enrollmentId);
        if (enrollment == null) {
            throw EnrollmentExceptions.notFound(enrollmentId);
        }
        return enrollment;
    }

    /** 다른 차수의 차시도 없는 차시와 같은 오류이다. */
    private LessonEntity findLessonOrThrow(UUID classId, UUID lessonId) {
        LessonEntity lesson = lessonMapper.selectById(lessonId);
        if (lesson == null || !lesson.getClassId().equals(classId)) {
            throw LessonExceptions.notFound(lessonId);
        }
        return lesson;
    }
}
