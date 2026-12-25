package com.example.lms.completion.service;

import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import com.example.lms.classes.service.EnrollmentChecker;
import com.example.lms.classes.service.EnrollmentService;
import com.example.lms.learning.service.AssignmentChecker;
import com.example.lms.learning.service.ExamChecker;
import com.example.lms.security.RequireSystem;
import com.example.lms.survey.service.SurveyChecker;

import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;

/**
 * 수료 판정. 학습 활동이 저장될 때마다 수강 건이 수료 조건을 모두 충족했는지 확인하고, 충족했으면 수료로 변경한다. 조건의 판단은 그 데이터를
 * 가진 모듈의 Checker가, 수강 상태의 변경은 {@link EnrollmentService}가 한다.
 *
 * <p>사용자의 요청이 아니라 시스템 처리이다. 학습 활동의 이벤트를 받은 {@code LearningActivityEventListener}가 SYSTEM 주체로 부른다.
 */
@Service
@Validated
@RequiredArgsConstructor
@Transactional
public class CompletionService {

    private final EnrollmentService enrollmentService;
    private final EnrollmentChecker enrollmentChecker;
    private final AssignmentChecker assignmentChecker;
    private final ExamChecker examChecker;
    private final SurveyChecker surveyChecker;

    /** 수강 중이 아니거나 없는 수강 건, 조건을 하나라도 충족하지 않은 수강 건은 변경하지 않고 넘어간다. */
    @RequireSystem
    public void judge(@NotNull UUID enrollmentId) {
        //1. 수료 조건 확인
        if (!isSatisfied(enrollmentId)) {
            return;
        }

        //2. 수료로 변경
        enrollmentService.complete(enrollmentId);
    }

    /** 수강 중이고 진도율이 기준 이상이며, 필수 과제를 모두 제출하고 필수 시험에 모두 합격하고 필수 설문에 모두 응답했는가. */
    private boolean isSatisfied(UUID enrollmentId) {
        return enrollmentChecker.isProgressSatisfied(enrollmentId)
                && assignmentChecker.isRequiredAllSubmitted(enrollmentId)
                && examChecker.isRequiredAllPassed(enrollmentId)
                && surveyChecker.isRequiredAllSubmitted(enrollmentId);
    }
}
