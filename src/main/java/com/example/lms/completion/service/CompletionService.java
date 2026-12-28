package com.example.lms.completion.service;

import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import com.example.lms.classes.service.EnrollmentChecker;
import com.example.lms.classes.service.EnrollmentService;
import com.example.lms.classes.service.dto.EnrollmentProgressResponse;
import com.example.lms.completion.policy.AssignmentScore;
import com.example.lms.completion.policy.CompletionPolicies;
import com.example.lms.completion.policy.CompletionPolicy;
import com.example.lms.completion.policy.CompletionResult;
import com.example.lms.completion.policy.ExamScore;
import com.example.lms.completion.policy.LearningRecord;
import com.example.lms.learning.service.AssignmentService;
import com.example.lms.learning.service.ExamService;
import com.example.lms.learning.service.dto.AssignmentScoreResponse;
import com.example.lms.learning.service.dto.ExamScoreResponse;
import com.example.lms.security.RequireSystem;
import com.example.lms.survey.service.SurveyChecker;

import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;

/**
 * 수료 판정. 학습 활동(진도 저장, 과제 제출과 채점, 시험 제출과 채점, 설문 응답)이 저장된 직후에 시스템이 실행한다.
 *
 * 수강 건의 학습 기록을 모으고, 차수의 과정 종류에 해당하는 수료 기준({@link CompletionPolicy})으로 판정한다. 무엇을 충족해야 하는지는
 * 수료 기준이 알고, 이 클래스는 기록을 모으는 일과 수료로 변경하는 일만 한다.
 */
@Service
@Validated
@RequiredArgsConstructor
@Transactional
public class CompletionService {

    private final EnrollmentService enrollmentService;
    private final EnrollmentChecker enrollmentChecker;
    private final AssignmentService assignmentService;
    private final ExamService examService;
    private final SurveyChecker surveyChecker;

    /** 수강 중이 아니거나 없는 수강 건, 수료 기준을 충족하지 않은 수강 건은 변경하지 않고 넘어간다. */
    @RequireSystem
    public void judge(@NotNull UUID enrollmentId) {
        //1. 수강 중인 수강 건인지 확인
        if (!enrollmentChecker.isEnrolled(enrollmentId)) {
            return;
        }

        //2. 학습 기록 조회
        EnrollmentProgressResponse progress = enrollmentService.getProgress(enrollmentId);
        List<AssignmentScoreResponse> assignments = assignmentService.searchRequiredScores(enrollmentId);
        List<ExamScoreResponse> exams = examService.searchRequiredScores(enrollmentId);
        boolean surveySubmitted = surveyChecker.isRequiredAllSubmitted(enrollmentId);
        LearningRecord record = toRecord(progress, assignments, exams, surveySubmitted);

        //3. 차수의 과정 종류에 해당하는 수료 기준으로 판정
        CompletionPolicy policy = CompletionPolicies.of(progress.getCourseType(), progress.getMinProgressRate());
        CompletionResult result = policy.judge(record);
        if (!result.isSatisfied()) {
            return;
        }

        //4. 수료로 변경
        enrollmentService.complete(enrollmentId);
    }

    private static LearningRecord toRecord(EnrollmentProgressResponse progress,
            List<AssignmentScoreResponse> assignments, List<ExamScoreResponse> exams, boolean surveySubmitted) {
        List<AssignmentScore> assignmentScores = assignments.stream()
                .map(score -> new AssignmentScore(score.isSubmitted(), score.isGraded(), score.getScore(),
                        score.getMaxScore()))
                .toList();
        List<ExamScore> examScores = exams.stream()
                .map(score -> new ExamScore(score.isPassed(), score.getBestScore()))
                .toList();
        return new LearningRecord(progress.getProgressRate(), assignmentScores, examScores, surveySubmitted);
    }
}
