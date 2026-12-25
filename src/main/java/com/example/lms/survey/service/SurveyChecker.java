package com.example.lms.survey.service;

import java.util.UUID;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import com.example.lms.survey.repository.SurveyMapper;

import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;

/**
 * 다른 모듈이 설문에 대해 묻는 판단에 답한다. 권한을 확인하지 않으며 어느 수강 건에 대해 묻는지는 묻는 쪽이 넘긴다.
 */
@Component
@Validated
@RequiredArgsConstructor
public class SurveyChecker {

    private final SurveyMapper mapper;

    /** 수료 조건 가운데 설문을 충족하는가. 수강 건의 차수에 있는 필수 설문에 모두 응답했으면 true이다. 필수 설문이 없어도 true이다. */
    @Transactional(readOnly = true)
    public boolean isRequiredAllSubmitted(@NotNull UUID enrollmentId) {
        return !mapper.existsRequiredUnsubmitted(enrollmentId);
    }
}
