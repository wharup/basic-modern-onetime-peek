package com.example.lms.classes.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import com.example.lms.classes.common.ClassExceptions;
import com.example.lms.classes.common.LessonExceptions;
import com.example.lms.classes.common.LessonPermissions;
import com.example.lms.classes.repository.ClassMapper;
import com.example.lms.classes.repository.LessonMapper;
import com.example.lms.classes.repository.LessonProgressMapper;
import com.example.lms.classes.repository.dto.ClassEntity;
import com.example.lms.classes.repository.dto.LessonEntity;
import com.example.lms.classes.service.dto.LessonCreateRequest;
import com.example.lms.classes.service.dto.LessonCreateResponse;
import com.example.lms.classes.service.dto.LessonImportRequest;
import com.example.lms.classes.service.dto.LessonResponse;
import com.example.lms.classes.service.dto.LessonUpdateRequest;
import com.example.lms.common.error.ApiException.FieldViolation;
import com.example.lms.common.error.ErrorMessages;
import com.example.lms.common.file.CsvUtil;
import com.example.lms.common.file.ImportMode;
import com.example.lms.common.file.ImportResult;
import com.example.lms.common.file.ImportResult.RowError;
import com.example.lms.common.util.UuidV7;
import com.example.lms.security.RequirePermission;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;

/**
 * 차수의 차시. 차시를 조회, 등록, 수정, 삭제하고 파일에서 가져온다. 접근 범위는 차시가 속한 차수로 판단한다. 차시마다의 학습 진도는
 * {@link LessonProgressService}가 맡는다.
 */
@Service
@Validated
@RequiredArgsConstructor
@Transactional
public class LessonService {

    private final LessonMapper lessonMapper;
    private final ClassMapper classMapper;
    private final LessonProgressMapper lessonProgressMapper;
    private final ClassAccessChecker accessChecker;
    private final LessonImportValidator importValidator;
    private final ErrorMessages errorMessages;

    /** 정렬 순서대로 모든 차시를 조회한다. 콘텐츠 경로는 그 차수의 수강생과 담당자에게만 응답한다. */
    @RequirePermission(LessonPermissions.READ)
    @Transactional(readOnly = true)
    public List<LessonResponse> search(@NotNull UUID classId) {
        //1. 조회 및 접근 제어
        ClassEntity courseClass = findClassOrThrow(classId);
        if (!accessChecker.canRead(courseClass)) {
            throw ClassExceptions.notFound(classId);
        }

        //2. 차시 조회
        List<LessonEntity> lessons = lessonMapper.selectListByClassId(classId);

        //3. 응답 생성 및 반환
        List<LessonResponse> responses = lessons.stream().map(LessonService::toResponse).toList();
        if (!accessChecker.canReadContent(courseClass)) {
            responses.forEach(response -> response.setContentUrl(null));
        }
        return responses;
    }

    @RequirePermission(LessonPermissions.CREATE)
    public LessonCreateResponse create(@NotNull UUID classId, @Valid LessonCreateRequest request) {
        //1. 조회 및 접근 제어
        ClassEntity courseClass = findClassOrThrow(classId);
        if (!accessChecker.canWrite(courseClass)) {
            throw ClassExceptions.notFound(classId);
        }

        //2. 요청 검증
        if (courseClass.isClosed()) {
            throw ClassExceptions.invalidState(classId);
        }
        if (lessonMapper.existsBySortOrder(classId, request.getSortOrder())) {
            throw LessonExceptions.duplicateSortOrder(request.getSortOrder());
        }

        //3. 생성
        LessonEntity lesson = insert(classId, request);

        //4. 응답 생성 및 반환
        LessonCreateResponse response = new LessonCreateResponse();
        response.setLessonId(lesson.getId());
        return response;
    }

    private LessonEntity insert(UUID classId, LessonCreateRequest request) {
        Instant now = Instant.now();
        LessonEntity lesson = new LessonEntity();
        lesson.setId(UuidV7.next());
        lesson.setClassId(classId);
        lesson.setTitle(request.getTitle().trim());
        lesson.setSortOrder(request.getSortOrder());
        lesson.setDurationSec(request.getDurationSec());
        lesson.setContentUrl(request.getContentUrl());
        lesson.setCreatedAt(now);
        lesson.setUpdatedAt(now);
        lessonMapper.insert(lesson);
        return lesson;
    }

    /** 진도 기록이 있는 차시는 재생 시간을 변경할 수 없다. 이미 저장된 시청 시간과 완료 여부가 재생 시간을 기준으로 정해졌기 때문이다. */
    @RequirePermission(LessonPermissions.UPDATE)
    public LessonResponse update(@NotNull UUID classId, @NotNull UUID lessonId, @Valid LessonUpdateRequest request) {
        //1. 조회 및 접근 제어
        ClassEntity courseClass = findClassOrThrow(classId);
        if (!accessChecker.canWrite(courseClass)) {
            throw ClassExceptions.notFound(classId);
        }
        LessonEntity lesson = findLessonOrThrow(classId, lessonId);

        //2. 요청 검증
        if (courseClass.isClosed()) {
            throw ClassExceptions.invalidState(classId);
        }
        if (request.getDurationSec() != lesson.getDurationSec() && lessonProgressMapper.existsByLessonId(lessonId)) {
            throw LessonExceptions.invalidState(lessonId);
        }
        if (request.getSortOrder() != lesson.getSortOrder()
                && lessonMapper.existsBySortOrder(classId, request.getSortOrder())) {
            throw LessonExceptions.duplicateSortOrder(request.getSortOrder());
        }

        //3. 수정
        if (update(request, lesson) == 0) {
            throw LessonExceptions.notFound(lessonId);
        }

        //4. 응답 생성 및 반환
        return toResponse(lesson);
    }

    private int update(LessonUpdateRequest request, LessonEntity lesson) {
        lesson.setTitle(request.getTitle().trim());
        lesson.setSortOrder(request.getSortOrder());
        lesson.setDurationSec(request.getDurationSec());
        lesson.setContentUrl(request.getContentUrl());
        lesson.setUpdatedAt(Instant.now());
        return lessonMapper.update(lesson);
    }

    @RequirePermission(LessonPermissions.DELETE)
    public void delete(@NotNull UUID classId, @NotNull UUID lessonId) {
        //1. 조회 및 접근 제어
        ClassEntity courseClass = findClassOrThrow(classId);
        if (!accessChecker.canWrite(courseClass)) {
            throw ClassExceptions.notFound(classId);
        }
        findLessonOrThrow(classId, lessonId);

        //2. 요청 검증
        if (courseClass.isClosed()) {
            throw ClassExceptions.invalidState(classId);
        }
        if (lessonProgressMapper.existsByLessonId(lessonId)) {
            throw LessonExceptions.invalidState(lessonId);
        }

        //3. 삭제
        if (lessonMapper.delete(lessonId) == 0) {
            throw LessonExceptions.notFound(lessonId);
        }
    }

    /**
     * 준비 상태의 차수에 파일의 행마다 차시를 등록한다. 검증(validate)은 행별 오류를 응답하고 저장하지 않는다. 저장(commit)은 오류
     * 행이 하나라도 있으면 한 건도 저장하지 않고 오류를 반환한다.
     */
    @RequirePermission(LessonPermissions.IMPORT)
    public ImportResult importFile(@NotNull UUID classId, @Valid LessonImportRequest request) {
        //1. 조회 및 접근 제어
        ClassEntity courseClass = findClassOrThrow(classId);
        if (!accessChecker.canWrite(courseClass)) {
            throw ClassExceptions.notFound(classId);
        }
        if (!courseClass.isDraft()) {
            throw ClassExceptions.invalidState(classId);
        }

        //2. 파일 읽기
        ImportMode mode = CsvUtil.toImportMode(request.getMode());
        List<Map<String, String>> rows = CsvUtil.read(request.getFile());
        List<LessonCreateRequest> lessons = rows.stream().map(importValidator::toCreateRequest).toList();

        //3. 행 검증
        Map<Integer, List<FieldViolation>> violationsByRow = validateRows(classId, rows, lessons);
        if (mode == ImportMode.VALIDATE) {
            return toImportResult(mode, lessons.size(), violationsByRow);
        }
        if (!violationsByRow.isEmpty()) {
            throw LessonExceptions.importFailed(violationsByRow);
        }

        //4. 생성
        lessons.forEach(lesson -> insert(classId, lesson));

        //5. 응답 생성 및 반환
        ImportResult result = toImportResult(mode, lessons.size(), violationsByRow);
        result.setCreatedCount(lessons.size());
        return result;
    }

    /** 행 번호(열 이름 행 다음이 1) → 그 행의 위반. 오류가 없는 행은 담지 않는다. 파일 안에서 정렬 순서가 중복되면 뒤에 나온 행이 오류이다. */
    private Map<Integer, List<FieldViolation>> validateRows(UUID classId, List<Map<String, String>> rows,
            List<LessonCreateRequest> lessons) {
        Map<Integer, List<FieldViolation>> violationsByRow = new LinkedHashMap<>();
        Set<Integer> sortOrders = lessonMapper.selectListByClassId(classId).stream()
                .map(LessonEntity::getSortOrder)
                .collect(Collectors.toCollection(HashSet::new));
        for (int i = 0; i < lessons.size(); i++) {
            Integer sortOrder = lessons.get(i).getSortOrder();
            List<FieldViolation> violations = new ArrayList<>(
                    importValidator.validate(rows.get(i), lessons.get(i)));
            if (sortOrder != null && !sortOrders.add(sortOrder)) {
                violations.add(importValidator.duplicateSortOrder(sortOrder));
            }
            if (!violations.isEmpty()) {
                violationsByRow.put(i + 1, violations);
            }
        }
        return violationsByRow;
    }

    private ImportResult toImportResult(ImportMode mode, int totalRows,
            Map<Integer, List<FieldViolation>> violationsByRow) {
        ImportResult result = new ImportResult();
        result.setMode(mode);
        result.setTotalRows(totalRows);
        result.setValidRows(totalRows - violationsByRow.size());
        result.setErrorRows(violationsByRow.size());
        violationsByRow.forEach((row, violations) -> violations.forEach(
                violation -> result.getErrors().add(toRowError(row, violation))));
        return result;
    }

    private RowError toRowError(int row, FieldViolation violation) {
        RowError error = new RowError();
        error.setRow(row);
        error.setField(violation.field());
        error.setReason(errorMessages.fieldError(violation.field(), violation.value(), violation.reason(),
                violation.params()).getReason());
        return error;
    }

    private ClassEntity findClassOrThrow(UUID classId) {
        ClassEntity courseClass = classMapper.selectById(classId);
        if (courseClass == null) {
            throw ClassExceptions.notFound(classId);
        }
        return courseClass;
    }

    /** 다른 차수의 차시도 없는 차시와 같은 오류이다. */
    private LessonEntity findLessonOrThrow(UUID classId, UUID lessonId) {
        LessonEntity lesson = lessonMapper.selectById(lessonId);
        if (lesson == null || !lesson.getClassId().equals(classId)) {
            throw LessonExceptions.notFound(lessonId);
        }
        return lesson;
    }

    private static LessonResponse toResponse(LessonEntity lesson) {
        LessonResponse response = new LessonResponse();
        response.setId(lesson.getId());
        response.setClassId(lesson.getClassId());
        response.setTitle(lesson.getTitle());
        response.setSortOrder(lesson.getSortOrder());
        response.setDurationSec(lesson.getDurationSec());
        response.setContentUrl(lesson.getContentUrl());
        return response;
    }
}
