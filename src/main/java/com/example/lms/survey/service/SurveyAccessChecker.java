package com.example.lms.survey.service;

import java.util.UUID;

import org.springframework.stereotype.Component;

import com.example.lms.classes.service.ClassService;
import com.example.lms.security.Roles;
import com.example.lms.security.UserContextUtil;
import com.example.lms.survey.repository.SurveyMapper;
import com.example.lms.survey.repository.dto.SurveyEntity;

import lombok.RequiredArgsConstructor;

/**
 * 설문의 데이터 접근 판단. 현재 사용자가 이 설문을 다룰 수 있는가를 답한다. 설문 관리자는 모든 설문을(전체 범위), 운영자는 운영하는
 * 차수의 설문을(담당 범위) 다룬다. 학습자는 수강 중이거나 수료한 차수의 설문을 조회만 한다(본인 범위). 강사로 지정된 차수는 설문의
 * 접근 범위가 아니다.
 *
 * <p>판단만 하고 boolean을 반환한다. 다룰 수 없을 때의 응답(404)은 묻는 Service의 본문이 정한다. 설문 관리자에게는 차수 조회 권한이
 * 없으므로 전체 범위인지를 먼저 확인한다. 응답을 제출할 수강 건이 본인의 것인지는 수강 Service에 묻는다.
 */
@Component
@RequiredArgsConstructor
public class SurveyAccessChecker {

    private final ClassService classService;
    private final SurveyMapper surveyMapper;

    /** 이 설문과 그 문항을 조회할 수 있는가. */
    public boolean canRead(SurveyEntity survey) {
        return canSearch(survey.getClassId());
    }

    /** 이 차수의 설문 목록을 조회할 수 있는가. 설문이 아니라 차수로 묻는다. */
    public boolean canSearch(UUID classId) {
        return isInScope(classId) || surveyMapper.existsLearner(classId, UserContextUtil.getCurrentUserId());
    }

    /** 이 설문의 응답 집계를 조회하고 추출할 수 있는가. 학습자는 그 차수를 수강하더라도 조회할 수 없다. */
    public boolean canReadSummary(SurveyEntity survey) {
        return isInScope(survey.getClassId());
    }

    /** 이 설문을 수정하거나 삭제할 수 있는가. */
    public boolean canWrite(SurveyEntity survey) {
        return isInScope(survey.getClassId());
    }

    /** 이 차수에 설문을 등록할 수 있는가. 아직 설문이 없으므로 등록할 차수로 묻는다. */
    public boolean canCreate(UUID classId) {
        return isInScope(classId);
    }

    /** 설문 관리자이거나 그 차수의 운영자인가. 설문 관리자면 차수의 담당자인지 묻지 않는다. */
    private boolean isInScope(UUID classId) {
        return UserContextUtil.getCurrentUser().hasRole(Roles.SURVEY_MANAGER)
                || classService.isOperator(classId, UserContextUtil.getCurrentUserId());
    }
}
